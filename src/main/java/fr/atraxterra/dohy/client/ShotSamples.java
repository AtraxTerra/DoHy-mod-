package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.shelter.DirectRadiation;
import fr.atraxterra.dohy.nuclear.shelter.Shelter;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/** Temporaire : d'ou vient le surplus du Geiger avec Space et Cursed (2026-12-09, diagnostic). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6000;
    private static final int Z0 = 6000;
    private static final int FLOOR = -61;
    private static final BlockPos WASTE = new BlockPos(X0, FLOOR + 1, Z0);
    private static final BlockPos CORIUM = new BlockPos(X0, FLOOR + 1, Z0 + 64);

    private static final List<String> VERDICTS = new ArrayList<>();
    private static final double[] BY_DISTANCE = new double[17];
    private static double corium = -1.0d;

    private ShotSamples() {
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> {
                try {
                    action.accept(server.getPlayerList().getPlayers().get(0));
                } catch (Throwable t) {
                    LOG.error("dohy-shots: ECHEC serveur " + name, t);
                    VERDICTS.add(name + " EXCEPTION");
                }
            });
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static void playerCommand(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    private static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)).defaultBlockState();
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.4g", value);
    }

    private static void verdict(String name, boolean ok, String detail) {
        LOG.info("dohy-shots: ADDONS {} {} -> {}", name, detail, ok ? "OK" : "ECHEC");
        VERDICTS.add(name + " " + (ok ? "OK" : "ECHEC"));
    }

    private static void stand(ServerPlayer player, double x, double z) {
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        command(player, String.format(Locale.ROOT, "tp %s %.3f %d %.3f 90 10", player.getName().getString(), x,
                FLOOR + 1, z));
    }

    private static double hazard(String method, LivingEntity entity) {
        try {
            Method read = Class.forName("com.hbm.extprop.LivingHazards").getMethod(method, LivingEntity.class);
            return ((Number) read.invoke(null, entity)).doubleValue();
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOG.error("dohy-shots: LivingHazards." + method + " illisible", error);
            return -1.0d;
        }
    }

    private static double pocket(ServerLevel level, BlockPos pos) {
        try {
            Method read = Class.forName("com.hbm.handler.radiation.RadiationSystemNT").getMethod("getRadForCoord",
                    ServerLevel.class, BlockPos.class);
            return ((Number) read.invoke(null, level, pos)).doubleValue();
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOG.error("dohy-shots: getRadForCoord illisible", error);
            return -1.0d;
        }
    }

    /** La force que DoHy donne a ce bloc (la table des sources directes, construite au demarrage). */
    private static double strength(String id) {
        try {
            Method read = Class.forName("fr.atraxterra.dohy.nuclear.shelter.DirectSources")
                    .getDeclaredMethod("strength", BlockState.class);
            read.setAccessible(true);
            return ((Number) read.invoke(null, block(id))).doubleValue();
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOG.error("dohy-shots: DirectSources.strength illisible", error);
            return -1.0d;
        }
    }

    private static double computed(ServerPlayer player, String name) {
        ServerLevel level = (ServerLevel) player.level();
        List<DirectRadiation.Source> sources = DirectRadiation.around(level, player.position());
        List<DirectRadiation.Share> shares = DirectRadiation.shares(level, sources, player,
                new int[] {Integer.MAX_VALUE});
        double total = 0.0d;
        StringBuilder detail = new StringBuilder();
        for (DirectRadiation.Share share : shares) {
            total += share.dose();
            detail.append(String.format(Locale.ROOT, " [%s d=%.2f m=%.1f dose=%s]",
                    BuiltInRegistries.BLOCK.getKey(share.source().state().getBlock()).getPath(), share.distance(),
                    share.mass(), fmt(share.dose())));
        }
        LOG.info("dohy-shots: ADDONS {} sources={} total={}{}", name, sources.size(), fmt(total), detail);
        return total;
    }

    private static double expected(double strength, BlockPos source, ServerPlayer player) {
        Vec3 center = new Vec3(source.getX() + 0.5d, source.getY() + 0.5d, source.getZ() + 0.5d);
        double sum = 0.0d;
        for (double part : new double[] {0.3d, 0.8d}) {
            Vec3 point = new Vec3(player.getX(), player.getBoundingBox().minY + part * player.getBbHeight(),
                    player.getZ());
            sum += strength / Math.max(1.0d, point.distanceToSqr(center));
        }
        return sum / 2.0d;
    }

    private static void measure(String name, BlockPos source, double strength, int slot) {
        ShotHarness.SHOTS.add(server("c_" + name + "_mesure", 0, player -> {
            double total = computed(player, name);
            double expect = expected(strength, source, player);
            double geiger = hazard("fieldLastSecond", player);
            if (slot >= 0) {
                BY_DISTANCE[slot] = total;
            }
            boolean ok = Math.abs(total - expect) <= 0.05d * expect && Math.abs(geiger - total) <= 0.1d * total;
            verdict(name, ok, "calcule=" + fmt(total) + " attendu=" + fmt(expect) + " geiger=" + fmt(geiger));
        }));
    }

    private static void probe(ServerPlayer player, String name, BlockPos source) {
        ServerLevel level = (ServerLevel) player.level();
        double total = computed(player, name);
        double geiger = hazard("fieldLastSecond", player);
        BlockPos feet = player.blockPosition();
        double atFeet = pocket(level, feet);
        double atEyes = pocket(level, feet.above());
        double near = pocket(level, source.east());
        Shelter.Result shelter = Shelter.measure(level, player.getEyePosition(), Shelter.room(level, player));
        java.util.Map<String, Integer> blocks = new java.util.TreeMap<>();
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                for (int dy = -1; dy <= 3; dy++) {
                    BlockState state = level.getBlockState(source.offset(dx, dy, dz));
                    String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                    if (id.equals("minecraft:air") || id.equals("minecraft:grass_block")) {
                        continue;
                    }
                    blocks.merge(state.toString(), 1, Integer::sum);
                }
            }
        }
        LOG.info("dohy-shots: DIAG {} t={} geiger={} direct={} surplus={} poche_pieds={} poche_yeux={} poche_source={}"
                + " abri_ici={} abri_fuite={} murs={} blocs={}", name, level.getGameTime(), fmt(geiger), fmt(total),
                fmt(geiger - total), fmt(atFeet), fmt(atEyes), fmt(near), fmt(shelter.here()), fmt(shelter.leak()),
                shelter.walled(), blocks);
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 40, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "difficulty peaceful");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            command(player, "effect give " + player.getName().getString() + " night_vision infinite 0 true");
            player.setGameMode(GameType.CREATIVE);
            player.getInventory().clearContent();
            stand(player, X0 + 8.5d, Z0 + 0.5d);
        }));
        ShotHarness.SHOTS.add(server("c_dechets", 20, player -> {
            ((ServerLevel) player.level()).setBlock(WASTE, block("hbm:block_waste"), Block.UPDATE_ALL);
            stand(player, X0 + 8.5d, Z0 + 0.5d);
        }));
        for (int i = 0; i < 12; i++) {
            int n = i;
            ShotHarness.SHOTS.add(server("c_dechets_" + n, 40, player -> probe(player, "dechets_" + n, WASTE)));
        }
        ShotHarness.SHOTS.add(server("c_corium", 20, player -> {
            ((ServerLevel) player.level()).setBlock(CORIUM, block("hbm:block_corium"), Block.UPDATE_ALL);
            stand(player, X0 + 8.5d, Z0 + 64.5d);
        }));
        for (int i = 0; i < 12; i++) {
            int n = i;
            ShotHarness.SHOTS.add(server("c_corium_" + n, 40, player -> probe(player, "corium_" + n, CORIUM)));
        }
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> LOG.info("dohy-shots: VERDICTS diagnostic")));
    }
}
