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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Temporaire : le rayonnement direct, la distance et les murs (lot du 2026-12-09). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6000;
    private static final int Z0 = 6000;
    /** Le sol du monde plat : l'herbe en -61, l'air des -60. */
    private static final int FLOOR = -61;
    private static final BlockPos POLONIUM = new BlockPos(X0, FLOOR + 1, Z0);
    private static final BlockPos SECOND = new BlockPos(X0 + 16, FLOOR + 1, Z0);
    private static final BlockPos YELLOWCAKE = new BlockPos(X0 + 60, FLOOR + 1, Z0);
    private static final double POLONIUM_RADS = 750.0d;

    private static final List<String> VERDICTS = new ArrayList<>();
    private static final double[] BY_DISTANCE = new double[17];
    private static double cube;
    private static double single;
    private static Entity cow;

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
        LOG.info("dohy-shots: DIRECT {} {} -> {}", name, detail, ok ? "OK" : "ECHEC");
        VERDICTS.add(name + " " + (ok ? "OK" : "ECHEC"));
    }

    /** Le joueur debout sur l'herbe en (x, z), tourne vers -x. */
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

    /** Ce que DoHy calcule pour le joueur : la somme des parts, et le detail des plus fortes. */
    private static double computed(ServerPlayer player, String name) {
        ServerLevel level = (ServerLevel) player.level();
        List<DirectRadiation.Source> sources = DirectRadiation.around(level, player.position());
        List<DirectRadiation.Share> shares = DirectRadiation.shares(level, sources, player,
                new int[] {Integer.MAX_VALUE});
        double total = 0.0d;
        for (DirectRadiation.Share share : shares) {
            total += share.dose();
        }
        StringBuilder detail = new StringBuilder();
        for (int i = 0; i < Math.min(4, shares.size()); i++) {
            DirectRadiation.Share share = shares.get(i);
            detail.append(String.format(Locale.ROOT, " [%s %d,%d,%d d=%.2f m=%.1f dose=%s]",
                    BuiltInRegistries.BLOCK.getKey(share.source().state().getBlock()).getPath(), share.source().x(),
                    share.source().y(), share.source().z(), share.distance(), share.mass(), fmt(share.dose())));
        }
        LOG.info("dohy-shots: DIRECT {} sources={} parts={} total={}{}", name, sources.size(), shares.size(),
                fmt(total), detail);
        return total;
    }

    /** La dose attendue d'une source a l'air libre, au meme niveau que les pieds du joueur. */
    private static double expected(double strength, Vec3 source, ServerPlayer player) {
        double sum = 0.0d;
        for (double part : new double[] {0.3d, 0.8d}) {
            Vec3 point = new Vec3(player.getX(), player.getBoundingBox().minY + part * player.getBbHeight(),
                    player.getZ());
            double r2 = point.distanceToSqr(source);
            sum += strength / Math.max(1.0d, r2);
        }
        return sum / 2.0d;
    }

    private static Vec3 center(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5d, pos.getY() + 0.5d, pos.getZ() + 0.5d);
    }

    private static void wall(ServerLevel level, int x, BlockState state) {
        for (int y = FLOOR + 1; y <= FLOOR + 4; y++) {
            for (int z = Z0 - 3; z <= Z0 + 3; z++) {
                level.setBlock(new BlockPos(x, y, z), state, Block.UPDATE_ALL);
            }
        }
    }

    private static void distance(int d) {
        ShotHarness.SHOTS.add(server("c_d" + d, 50, player -> stand(player, X0 + 0.5d + d, Z0 + 0.5d)));
        ShotHarness.SHOTS.add(server("c_d" + d + "_mesure", 0, player -> {
            double total = computed(player, "d" + d);
            double expect = expected(POLONIUM_RADS, center(POLONIUM), player);
            double geiger = hazard("fieldLastSecond", player);
            BY_DISTANCE[d] = total;
            boolean ok = Math.abs(total - expect) <= 0.05d * expect && Math.abs(geiger - total) <= 0.1d * total;
            verdict("distance_" + d, ok, "calcule=" + fmt(total) + " attendu=" + fmt(expect) + " geiger="
                    + fmt(geiger));
        }));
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
            for (String id : new String[] {"hbm:block_polonium", "hbm:block_uranium", "hbm:block_corium",
                    "hbm:vitrified_barrel", "hbm:ore_schrabidium", "hbm:block_yellowcake", "hbm:fallout",
                    "hbm:sellafield", "hbm:corium_block"}) {
                BlockState state = block(id);
                LOG.info("dohy-shots: DIRECT etat {} etanche={} densite={}", id, Shelter.sealed(state),
                        fmt(Shelter.density(state)));
            }
        }));
        ShotHarness.SHOTS.add(server("c_polonium", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            level.setBlock(POLONIUM, block("hbm:block_polonium"), Block.UPDATE_ALL);
            level.setBlock(YELLOWCAKE, block("hbm:block_yellowcake"), Block.UPDATE_ALL);
        }));
        for (int d : new int[] {1, 2, 4, 8, 16}) {
            distance(d);
        }
        ShotHarness.SHOTS.add(server("c_loi", 0, player -> {
            double ratio = BY_DISTANCE[8] / BY_DISTANCE[16];
            verdict("loi_carre", ratio > 3.7d && ratio < 4.3d, "d8/d16=" + fmt(ratio) + " d4/d8="
                    + fmt(BY_DISTANCE[4] / BY_DISTANCE[8]) + " d1/d2=" + fmt(BY_DISTANCE[1] / BY_DISTANCE[2]));
        }));

        // Un mur de beton d'un bloc entre la source et le joueur : 230 g/cm2, il en passe 1 sur 1 900.
        ShotHarness.SHOTS.add(server("c_beton", 50, player -> {
            wall((ServerLevel) player.level(), X0 + 4, block("minecraft:white_concrete"));
            stand(player, X0 + 8.5d, Z0 + 0.5d);
        }));
        ShotHarness.SHOTS.add(server("c_beton_mesure", 0, player -> {
            double total = computed(player, "beton");
            double expect = BY_DISTANCE[8] * Math.pow(10.0d, -2.3d * 100.0d / 70.0d);
            double geiger = hazard("fieldLastSecond", player);
            verdict("mur_beton", Math.abs(total - expect) <= 0.1d * expect && Math.abs(geiger - total) <= 0.15d * total,
                    "calcule=" + fmt(total) + " attendu=" + fmt(expect) + " geiger=" + fmt(geiger));
            playerCommand(player, "abri");
        }));
        ShotHarness.SHOTS.add(server("c_bois", 50, player -> wall((ServerLevel) player.level(), X0 + 4,
                Blocks.OAK_PLANKS.defaultBlockState())));
        ShotHarness.SHOTS.add(server("c_bois_mesure", 0, player -> {
            double total = computed(player, "bois");
            double expect = BY_DISTANCE[8] * Math.pow(10.0d, -0.55d * 100.0d / 70.0d);
            double geiger = hazard("fieldLastSecond", player);
            verdict("mur_bois", Math.abs(total - expect) <= 0.1d * expect && Math.abs(geiger - total) <= 0.15d * total,
                    "calcule=" + fmt(total) + " attendu=" + fmt(expect) + " geiger=" + fmt(geiger));
            wall((ServerLevel) player.level(), X0 + 4, Blocks.AIR.defaultBlockState());
        }));

        // Deux sources de part et d'autre, a la meme distance : deux fois la dose.
        ShotHarness.SHOTS.add(server("c_deux", 50, player -> ((ServerLevel) player.level()).setBlock(SECOND,
                block("hbm:block_polonium"), Block.UPDATE_ALL)));
        ShotHarness.SHOTS.add(server("c_deux_mesure", 0, player -> {
            double total = computed(player, "deux");
            double geiger = hazard("fieldLastSecond", player);
            double ratio = total / BY_DISTANCE[8];
            verdict("deux_sources", ratio > 1.95d && ratio < 2.05d && Math.abs(geiger - total) <= 0.1d * total,
                    "calcule=" + fmt(total) + " rapport=" + fmt(ratio) + " geiger=" + fmt(geiger));
            ((ServerLevel) player.level()).setBlock(SECOND, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }));

        // Une vache a 4 blocs : les creatures aussi recoivent la dose.
        ShotHarness.SHOTS.add(server("c_vache", 100, player -> {
            ServerLevel level = (ServerLevel) player.level();
            stand(player, X0 + 16.5d, Z0 + 0.5d);
            command(player, String.format(Locale.ROOT, "summon minecraft:cow %d %d %d {NoAI:1b}", X0 + 4,
                    FLOOR + 1, Z0 + 6));
            List<LivingEntity> cows = level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(X0 - 8, FLOOR, Z0 - 8, X0 + 16, FLOOR + 4, Z0 + 16),
                    entity -> BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().equals("cow"));
            cow = cows.isEmpty() ? null : cows.get(0);
            LOG.info("dohy-shots: DIRECT vache {}", cow);
        }));
        ShotHarness.SHOTS.add(server("c_vache_mesure", 0, player -> {
            double rads = cow instanceof LivingEntity living ? hazard("radiation", living) : -1.0d;
            double field = cow instanceof LivingEntity living ? hazard("fieldLastSecond", living) : -1.0d;
            verdict("vache", rads > 50.0d, "radiation=" + fmt(rads) + " champ=" + fmt(field));
            command(player, "kill @e[type=minecraft:cow]");
        }));

        // NTM n'emet plus depuis la source etanche ; une source non directe (le yellowcake) emet toujours.
        ShotHarness.SHOTS.add(server("c_poches", 0, player -> {
            ServerLevel level = (ServerLevel) player.level();
            double near = pocket(level, POLONIUM.east());
            double cake = pocket(level, YELLOWCAKE.east());
            verdict("poches", near >= 0.0d && near < 0.01d && cake > 0.05d, "a cote du polonium=" + fmt(near)
                    + " a cote du yellowcake=" + fmt(cake));
            int inside = 0;
            int outside = 0;
            Block dead = BuiltInRegistries.BLOCK.getValue(Identifier.parse("hbm:waste_earth"));
            for (int dx = -30; dx <= 30; dx++) {
                for (int dz = -30; dz <= 30; dz++) {
                    if (level.getBlockState(new BlockPos(X0 + dx, FLOOR, Z0 + dz)).getBlock() != dead) {
                        continue;
                    }
                    if (dx * dx + dz * dz <= 13 * 13) {
                        inside++;
                    } else if (dx <= 0) {
                        // Du cote -x seulement : la seconde source, posee en +16 quelques secondes, a pu
                        // faire mourir l'herbe autour d'elle.
                        outside++;
                    }
                }
            }
            verdict("vegetation", inside > 20 && outside == 0, "terre morte a moins de 13 blocs=" + inside
                    + " au-dela=" + outside);
        }));

        // Un cube de 3 x 3 x 3 blocs d'uranium contre un bloc seul : le cube se protege lui-meme.
        ShotHarness.SHOTS.add(server("c_cube", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            for (int dx = 0; dx < 3; dx++) {
                for (int dy = 0; dy < 3; dy++) {
                    for (int dz = 0; dz < 3; dz++) {
                        level.setBlock(new BlockPos(X0 + dx, FLOOR + 1 + dy, Z0 + 64 + dz),
                                block("hbm:block_uranium"), Block.UPDATE_ALL);
                    }
                }
            }
            level.setBlock(new BlockPos(X0 + 2, FLOOR + 2, Z0 + 129), block("hbm:block_uranium"), Block.UPDATE_ALL);
            stand(player, X0 + 10.5d, Z0 + 65.5d);
        }));
        ShotHarness.SHOTS.add(server("c_cube_mesure", 40, player -> {
            cube = computed(player, "cube");
            stand(player, X0 + 10.5d, Z0 + 129.5d);
        }));
        ShotHarness.SHOTS.add(server("c_seul_mesure", 0, player -> {
            single = computed(player, "seul");
            double ratio = cube / single;
            verdict("cube", ratio > 3.0d && ratio < 15.0d, "cube=" + fmt(cube) + " seul=" + fmt(single)
                    + " rapport=" + fmt(ratio) + " (27 sans ecran)");
        }));

        // Le cout : /abri (343 sections relues) et une seconde de calcul complete.
        ShotHarness.SHOTS.add(server("c_cout", 20, player -> {
            stand(player, X0 + 4.5d, Z0 + 40.5d);
            ServerLevel level = (ServerLevel) player.level();
            long start = System.nanoTime();
            for (int i = 0; i < 20; i++) {
                DirectRadiation.shares(level, DirectRadiation.around(level, player.position()), player,
                        new int[] {Integer.MAX_VALUE});
            }
            double abri = (System.nanoTime() - start) / 20.0e6d;
            double second = -1.0d;
            try {
                Method tick = DirectRadiation.class.getDeclaredMethod("tick", MinecraftServer.class, int.class);
                tick.setAccessible(true);
                start = System.nanoTime();
                for (int round = 0; round < 5; round++) {
                    for (int slot = 0; slot < 20; slot++) {
                        tick.invoke(null, level.getServer(), slot);
                    }
                }
                second = (System.nanoTime() - start) / 5.0e6d;
            } catch (ReflectiveOperationException error) {
                LOG.error("dohy-shots: tick illisible", error);
            }
            verdict("cout", second >= 0.0d && second < 20.0d, "abri=" + fmt(abri) + " ms seconde=" + fmt(second)
                    + " ms");
        }));
        ShotHarness.SHOTS.add(server("c_abri", 30, player -> {
            stand(player, X0 + 6.5d, Z0 + 0.5d);
            playerCommand(player, "abri");
        }));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> LOG.info("dohy-shots: VERDICTS {}",
                String.join(" | ", VERDICTS))));
    }
}
