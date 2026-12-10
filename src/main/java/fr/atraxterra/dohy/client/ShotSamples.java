package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.epr.EprScreen;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.epr.DoHyEpr;
import fr.atraxterra.dohy.nuclear.epr.Epr;
import fr.atraxterra.dohy.nuclear.epr.EprBlock;
import fr.atraxterra.dohy.nuclear.epr.EprBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
import fr.atraxterra.dohy.nuclear.epr.EprMenu;
import fr.atraxterra.dohy.nuclear.shelter.DirectRadiation;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import fr.atraxterra.dohy.nuclear.epr.EprPorts;
import org.slf4j.Logger;

/** Temporaire : la cuve de l'EPR en maillage (2026-12-10). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6400;
    private static final int Z0 = 6400;
    private static final int G = -60;
    private static final BlockPos MAIN = new BlockPos(X0, G, Z0);
    private static final BlockPos SECOND = new BlockPos(X0 + 20, G, Z0);
    private static final List<String> VERDICTS = new ArrayList<>();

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

    private static void verdict(String name, boolean ok, String detail) {
        LOG.info("dohy-shots: EPR {} {} -> {}", name, detail, ok ? "OK" : "ECHEC");
        VERDICTS.add(name + " " + (ok ? "OK" : "ECHEC"));
    }

    private static void look(ServerPlayer player, double ex, double ey, double ez, double tx, double ty, double tz) {
        double dx = tx - ex;
        double dy = ty - ey;
        double dz = tz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        command(player, String.format(Locale.ROOT, "tp %s %.3f %.3f %.3f %.2f %.2f", player.getName().getString(),
                ex, ey - 1.62d, ez, yaw, pitch));
    }

    private static void clear(ServerLevel level, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = G; y < G + 20; y++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                level.setBlock(new BlockPos(x, G - 1, z), Blocks.SMOOTH_STONE.defaultBlockState(),
                        Block.UPDATE_CLIENTS);
            }
        }
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    private static String id(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    private static EprBlockEntity reactor(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof EprBlockEntity r ? r : null;
    }

    private static int fill(EprBlockEntity r, int wanted) {
        int guard = 0;
        while (r.core().loaded() < wanted && guard++ < 6000) {
            ItemStack slot = r.getItem(EprBlockEntity.SLOT_FUEL);
            if (slot.isEmpty()) {
                r.setItem(EprBlockEntity.SLOT_FUEL, new ItemStack(item("hbm:pwr_fuel_meu"), 64));
            }
            r.serverTick();
        }
        return r.core().loaded();
    }

    /** Un tick : l'eau alimentaire pleine si {@code feed}, une turbine qui prend toute la vapeur. */
    private static void tick(EprBlockEntity r, boolean feed) {
        if (feed) {
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), EprBlockEntity.WATER);
        }
        if (r.steam() > 0) {
            r.steamTank().set(0, r.steamTank().getResource(0), 0);
        }
        r.serverTick();
    }

    private static void run(EprBlockEntity r, int ticks, boolean feed) {
        for (int i = 0; i < ticks; i++) {
            tick(r, feed);
        }
    }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void setCore(EprCore core, String name, double value) throws ReflectiveOperationException {
        field(EprCore.class, name).setDouble(core, value);
    }

    /** Comme un coeur qui a tourne des jours : la chaleur residuelle lente a l'equilibre. */
    private static void longRun(EprCore core) throws ReflectiveOperationException {
        double[] decay = (double[]) field(EprCore.class, "decay").get(core);
        decay[3] = 0.005d * EprCore.P_NOM;
    }

    private static void emptyAsg(EprBlockEntity r) throws ReflectiveOperationException {
        int[] asg = (int[]) field(EprBlockEntity.class, "asg").get(r);
        java.util.Arrays.fill(asg, 0);
    }

    private static int asgTotal(EprBlockEntity r) {
        int sum = 0;
        for (int i = 0; i < EprBlockEntity.TRAINS; i++) {
            sum += r.asg(i);
        }
        return sum;
    }

    private static void mouseAway() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            try {
                for (String name : new String[] {"xpos", "ypos"}) {
                    Field f = net.minecraft.client.MouseHandler.class.getDeclaredField(name);
                    f.setAccessible(true);
                    f.setDouble(mc.mouseHandler, 3.0d);
                }
            } catch (ReflectiveOperationException error) {
                LOG.warn("dohy-shots: souris", error);
            }
        });
    }

    /** L'onglet de surete de l'ecran ouvert (cote client). */
    private static void safetyTab() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.gui.screen() instanceof EprScreen screen) {
                screen.showSafety(true);
            } else {
                LOG.warn("dohy-shots: pas d'ecran EPR ouvert");
            }
        });
    }

    private static void open(ServerPlayer player, EprBlockEntity r) {
        player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new EprMenu(id, inventory, r),
                Component.translatable("block.dohy.epr")));
    }

    private static int count(ServerLevel level, BlockPos center, int dx, int dy0, int dy1, int dz, String... ids) {
        int n = 0;
        for (int x = -dx; x <= dx; x++) {
            for (int z = -dz; z <= dz; z++) {
                for (int y = dy0; y <= dy1; y++) {
                    String here = id(level.getBlockState(center.offset(x, y, z)));
                    for (String wanted : ids) {
                        if (here.equals(wanted)) {
                            n++;
                        }
                    }
                }
            }
        }
        return n;
    }

    /** Le HUD cache (F1) pour des captures nettes ; par reflexion, sans dependre du nom en code. */
    private static void hud(boolean hide) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            try {
                Field f = mc.options.getClass().getField("hideGui");
                f.setBoolean(mc.options, hide);
            } catch (ReflectiveOperationException error) {
                LOG.warn("dohy-shots: hideGui", error);
            }
        });
    }

    private static int insertWater(ServerLevel level, BlockPos cell, Direction side, int amount) {
        ResourceHandler<FluidResource> handler = level.getCapability(Capabilities.Fluid.BLOCK, cell, side);
        if (handler == null) {
            return -1;
        }
        try (Transaction tx = Transaction.openRoot()) {
            int in = handler.insert(FluidResource.of(Fluids.WATER), amount, tx);
            tx.commit();
            return in;
        }
    }

    private static int extractSteam(ServerLevel level, BlockPos cell, Direction side, int amount) {
        ResourceHandler<FluidResource> handler = level.getCapability(Capabilities.Fluid.BLOCK, cell, side);
        if (handler == null) {
            return -1;
        }
        try (Transaction tx = Transaction.openRoot()) {
            int out = handler.extract(0, handler.getResource(0), amount, tx);
            tx.commit();
            return out;
        }
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 60, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "difficulty peaceful");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            player.getInventory().clearContent();
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            hud(true);
            look(player, X0 + 14.5d, G + 10.0d, Z0 + 18.5d, X0 + 0.5d, G + 7.5d, Z0 - 2.0d);
        }));
        ShotHarness.SHOTS.add(server("c_pose", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            clear(level, X0 - 14, X0 + 14, Z0 - 14, Z0 + 18);
            level.setBlock(MAIN, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, Direction.SOUTH),
                    Block.UPDATE_ALL);
            player.getInventory().setItem(0, new ItemStack(DoHyEpr.EPR_ITEM.get()));
            verdict("pose", reactor(level, MAIN) != null
                    && level.getBlockState(Epr.toWorld(MAIN, Direction.SOUTH, 2, 14, 2)).is(DoHyEpr.PART.get()),
                    String.valueOf(level.getBlockState(MAIN)));
        }));
        ShotHarness.SHOTS.add(server("p_vue_avant", 60, player -> {
        }));
        ShotHarness.SHOTS.add(server("p_vue_face", 40, player -> look(player, X0 + 0.5d, G + 8.0d, Z0 + 24.5d,
                X0 + 0.5d, G + 7.5d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_vue_haut", 40, player -> look(player, X0 + 7.5d, G + 21.5d, Z0 + 9.5d,
                X0 + 0.5d, G + 13.0d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_vue_arriere", 40, player -> look(player, X0 - 12.5d, G + 10.0d, Z0 - 20.5d,
                X0 + 0.5d, G + 7.5d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_vue_socle", 40, player -> look(player, X0 + 0.5d, G + 2.0d, Z0 + 5.5d,
                X0 + 0.5d, G + 1.3d, Z0)));
        ShotHarness.SHOTS.add(server("p_tubulures", 40, player -> look(player, X0 + 7.5d, G + 10.6d, Z0 + 8.5d,
                X0 + 0.5d, G + 9.6d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_couvercle", 40, player -> look(player, X0 + 6.5d, G + 19.5d, Z0 + 5.5d,
                X0 + 0.5d, G + 12.8d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_fond", 40, player -> look(player, X0 + 6.5d, G + 2.4d, Z0 + 7.5d,
                X0 + 0.5d, G + 3.4d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("p_loin", 40, player -> look(player, X0 + 26.5d, G + 9.0d, Z0 + 30.5d,
                X0 + 0.5d, G + 7.5d, Z0 - 2.0d)));
        // Les piquages : l'eau par les quatre tubulures bleues, la vapeur par les quatre rouges
        ShotHarness.SHOTS.add(server("c_piquages", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            Direction facing = Direction.SOUTH;
            int water = 0;
            StringBuilder detail = new StringBuilder("eau");
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), 0);
            for (EprPorts.Port port : EprPorts.WATER) {
                int in = insertWater(level, Epr.toWorld(MAIN, facing, port.x(), port.y(), port.z()),
                        EprPorts.toWorld(facing, port.side()), 1000);
                water += in == 1000 ? 1 : 0;
                detail.append(' ').append(in);
            }
            Identifier hot = Identifier.parse("hbm:hotsteam");
            r.steamTank().set(0, FluidResource.of(BuiltInRegistries.FLUID.getValue(hot)), 8000);
            int steam = 0;
            detail.append(" ; vapeur");
            for (EprPorts.Port port : EprPorts.STEAM) {
                int out = extractSteam(level, Epr.toWorld(MAIN, facing, port.x(), port.y(), port.z()),
                        EprPorts.toWorld(facing, port.side()), 1500);
                steam += out == 1500 ? 1 : 0;
                detail.append(' ').append(out);
            }
            int oldWater = insertWater(level, Epr.toWorld(MAIN, facing, 0, 1, 2), EprPorts.toWorld(facing,
                    Direction.WEST), 1000);
            int oldSteam = extractSteam(level, Epr.toWorld(MAIN, facing, 4, 2, 4), EprPorts.toWorld(facing,
                    Direction.EAST), 1000);
            int wrongSide = insertWater(level, Epr.toWorld(MAIN, facing, 3, 9, 0), Direction.UP, 1000);
            detail.append(" ; anciens ").append(oldWater).append(' ').append(oldSteam).append(", dessus ")
                    .append(wrongSide).append(" ; eau ").append(r.water()).append(", vapeur ").append(r.steam());
            verdict("piquages", water == 4 && steam == 4 && oldWater == -1 && oldSteam == -1 && wrongSide == -1
                    && r.water() == 4000 && r.steam() == 2000, detail.toString());
        }));
        // La vapeur que personne ne prend sort devant les tubulures rouges
        ShotHarness.SHOTS.add(server("c_vapeur", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            fill(r, EprCore.CORE);
            r.setItem(EprBlockEntity.SLOT_BORON, new ItemStack(item("hbm:powder_boron"), 20));
            r.button(EprMenu.BUTTON_TOGGLE, player);
            run(r, 14_000, true);
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), EprBlockEntity.WATER);
            for (int i = 0; i < 80; i++) {
                r.serverTick();
            }
            verdict("vapeur", r.core().power() > 0.97d && r.vented() > 0.0d,
                    String.format(Locale.ROOT, "n=%.3f, rejet %.0f mB/t", r.core().power(), r.vented()));
            look(player, X0 + 10.5d, G + 11.0d, Z0 + 11.5d, X0 + 0.5d, G + 9.5d, Z0 - 2.0d);
        }));
        ShotHarness.SHOTS.add(server("p_vapeur", 10, player -> {
        }));
        // Le corium dans le recuperateur : les hublots luisent, de nuit
        ShotHarness.SHOTS.add(server("c_corium", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            r.button(EprMenu.BUTTON_SCRAM, player);
            try {
                field(EprCore.class, "melt").set(r.core(), EprCore.Melt.RECUPERATEUR);
                setCore(r.core(), "damage", 1.0d);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            r.updateState();
            command(player, "time set midnight");
            BlockState state = level.getBlockState(MAIN);
            verdict("corium", state.getValue(EprBlock.CORIUM), String.valueOf(state));
            look(player, X0 + 0.5d, G + 2.2d, Z0 + 5.5d, X0 + 0.5d, G + 1.4d, Z0);
        }));
        ShotHarness.SHOTS.add(server("p_hublots_nuit", 60, player -> {
        }));
        ShotHarness.SHOTS.add(server("p_nuit", 40, player -> look(player, X0 + 14.5d, G + 10.0d, Z0 + 18.5d,
                X0 + 0.5d, G + 7.5d, Z0 - 2.0d)));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            hud(false);
            command(player, "time set noon");
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}
