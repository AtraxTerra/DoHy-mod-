package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.epr.DoHyEpr;
import fr.atraxterra.dohy.nuclear.epr.Epr;
import fr.atraxterra.dohy.nuclear.epr.EprBlock;
import fr.atraxterra.dohy.nuclear.epr.EprBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
import fr.atraxterra.dohy.nuclear.epr.EprMenu;
import fr.atraxterra.dohy.nuclear.epr.EprPorts;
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
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.slf4j.Logger;

/** Temporaire : la salle de commande de l'EPR (2026-12-09). */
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

    private static EprBlockEntity reactor(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof EprBlockEntity r ? r : null;
    }

    /** Charge la cuve par la case des assemblages neufs, comme un entonnoir. */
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

    /** Fait tourner le reacteur, l'eau toujours pleine et une turbine qui prend toute la vapeur. */
    private static void run(EprBlockEntity r, int ticks, boolean feed, boolean turbine) {
        for (int i = 0; i < ticks; i++) {
            if (feed) {
                r.waterTank().set(0, FluidResource.of(Fluids.WATER), EprBlockEntity.WATER);
            }
            if (turbine && r.steam() > 0) {
                r.steamTank().set(0, r.steamTank().getResource(0), 0);
            }
            r.serverTick();
        }
    }

    /** Un coeur en trois tiers d'epuisement, des assemblages de MOX : une carte qui parle. */
    private static void batches(EprBlockEntity r) {
        try {
            java.lang.reflect.Field types = EprCore.class.getDeclaredField("types");
            java.lang.reflect.Field burnup = EprCore.class.getDeclaredField("burnup");
            types.setAccessible(true);
            burnup.setAccessible(true);
            int[] t = (int[]) types.get(r.core());
            double[] b = (double[]) burnup.get(r.core());
            for (int i = 0; i < EprCore.CORE; i++) {
                int third = (i * 7 + i / 17) % 3;
                b[i] = third == 0 ? 0.02d : third == 1 ? 0.34d : 0.66d;
                if (i % 11 == 5) {
                    t[i] = fr.atraxterra.dohy.nuclear.epr.EprFuel.MOX.ordinal();
                }
            }
        } catch (ReflectiveOperationException error) {
            LOG.error("dohy-shots: tiers", error);
        }
    }

    /** La souris dans un coin : pas de bulle sur les captures. */
    private static void mouseAway() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            try {
                for (String name : new String[] {"xpos", "ypos"}) {
                    Field field = net.minecraft.client.MouseHandler.class.getDeclaredField(name);
                    field.setAccessible(true);
                    field.setDouble(mc.mouseHandler, 3.0d);
                }
            } catch (ReflectiveOperationException error) {
                LOG.warn("dohy-shots: souris", error);
            }
        });
    }

    private static void open(ServerPlayer player, EprBlockEntity r) {
        player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new EprMenu(id, inventory, r),
                Component.translatable("block.dohy.epr")));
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
            player.getInventory().clearContent();
            player.setGameMode(GameType.CREATIVE);
            look(player, X0 + 0.5d, G + 2.0d, Z0 + 4.0d, X0 + 0.5d, G + 1.0d, Z0);
        }));
        ShotHarness.SHOTS.add(server("c_marche", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            clear(level, X0 - 12, X0 + 12, Z0 - 12, Z0 + 12);
            level.setBlock(MAIN, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, Direction.SOUTH),
                    Block.UPDATE_ALL);
            EprBlockEntity r = reactor(level, MAIN);
            int loaded = fill(r, EprCore.CORE);
            batches(r);
            r.setItem(EprBlockEntity.SLOT_BORON, new ItemStack(item("hbm:powder_boron"), 20));
            r.setItem(EprBlockEntity.SLOT_FUEL, new ItemStack(item("hbm:pwr_fuel_meu"), 12));
            r.button(EprMenu.BUTTON_TOGGLE, player);
            run(r, 14_000, true, true);
            verdict("marche", loaded == EprCore.CORE && r.core().power() > 0.97d && r.core().power() < 1.03d,
                    String.format(Locale.ROOT, "n=%.3f bore=%.0f pilote=%.2f", r.core().power(), r.core().boron(),
                            r.core().pilot()));
            open(player, r);
        }));
        ShotHarness.SHOTS.add(server("p_salle_marche", 20, player -> mouseAway()));
        ShotHarness.SHOTS.add(server("c_consigne", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            boolean b1 = player.containerMenu.clickMenuButton(player, EprMenu.BUTTON_MINUS_10);
            boolean b2 = player.containerMenu.clickMenuButton(player, EprMenu.BUTTON_MINUS_10);
            boolean b3 = player.containerMenu.clickMenuButton(player, EprMenu.BUTTON_PLUS_1);
            double set = r.core().setpoint();
            run(r, 2_400, true, true);
            verdict("consigne", b1 && b2 && b3 && Math.abs(set - 0.81d) < 1.0e-6d
                    && Math.abs(r.core().power() - 0.81d) < 0.02d,
                    String.format(Locale.ROOT, "consigne %.2f, n=%.3f, menu %s", set, r.core().power(),
                            player.containerMenu.getClass().getSimpleName()));
        }));
        ShotHarness.SHOTS.add(server("c_au", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            player.containerMenu.clickMenuButton(player, EprMenu.BUTTON_SCRAM);
            run(r, 60, true, true);
            verdict("bouton_au", r.core().mode() == EprCore.Mode.AU && r.core().trip() == EprCore.Trip.MANUEL
                    && r.core().stopBank() > 0.999d, r.core().mode() + " " + r.core().trip());
        }));
        ShotHarness.SHOTS.add(server("p_salle_au", 20, player -> mouseAway()));
        ShotHarness.SHOTS.add(server("c_vider", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            player.containerMenu.clickMenuButton(player, EprMenu.BUTTON_TOGGLE);
            run(r, 1_800, true, true);
            boolean open = r.core().canRefuel();
            player.containerMenu.clickMenuButton(player, EprMenu.BUTTON_UNLOAD);
            int out = 0;
            for (int i = 0; i < 3_000 && r.core().loaded() > 0; i++) {
                run(r, 1, true, true);
                ItemStack spent = r.getItem(EprBlockEntity.SLOT_SPENT);
                if (!spent.isEmpty()) {
                    out += spent.getCount();
                    r.setItem(EprBlockEntity.SLOT_SPENT, ItemStack.EMPTY);
                }
            }
            verdict("vider", open && r.core().loaded() == 0 && out == EprCore.CORE,
                    "ouverte " + open + ", sortis " + out + ", restent " + r.core().loaded());
            r.setItem(EprBlockEntity.SLOT_FUEL, new ItemStack(item("hbm:pwr_fuel_mox"), 24));
            run(r, 260, true, true);
        }));
        ShotHarness.SHOTS.add(server("p_salle_cuve", 20, player -> mouseAway()));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            player.closeContainer();
            command(player, "time set noon");
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}
