package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.epr.DoHyEpr;
import fr.atraxterra.dohy.nuclear.epr.Epr;
import fr.atraxterra.dohy.nuclear.epr.EprBlock;
import fr.atraxterra.dohy.nuclear.epr.EprBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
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

/** Temporaire : le reacteur EPR, le coeur et la vapeur (2026-12-09). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6300;
    private static final int Z0 = 6300;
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
            player.setGameMode(GameType.SPECTATOR);
            look(player, X0 + 0.5d, G + 8.0d, Z0 + 19.0d, X0 + 0.5d, G + 7.2d, Z0 - 2.0d);
        }));
        ShotHarness.SHOTS.add(server("c_coeur", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            clear(level, X0 - 12, X0 + 40, Z0 - 12, Z0 + 12);
            level.setBlock(MAIN, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, Direction.SOUTH),
                    Block.UPDATE_ALL);
            EprBlockEntity r = reactor(level, MAIN);
            EprCore core = r.core();
            int loaded = fill(r, EprCore.CORE);
            verdict("chargement", loaded == EprCore.CORE, loaded + " assemblages, bore " + Math.round(core.boron())
                    + " ppm, marge " + Math.round(core.marginWith(null)) + " pcm");
            // le bore par la case de bore
            r.setItem(EprBlockEntity.SLOT_BORON, new ItemStack(item("hbm:powder_boron"), 10));
            for (int i = 0; i < 20; i++) {
                r.serverTick();
            }
            verdict("bore", Math.abs(core.reserve() - 500.0d) < 1.0d, "reserve " + core.reserve() + " ppm");
            // le demarrage, jusqu'a pleine puissance
            String said = r.toggle();
            run(r, 12_000, true, true);
            boolean full = core.power() > 0.97d && core.power() < 1.03d;
            verdict("pleine_puissance", full && Math.abs(core.tAvg() - 307.5d) < 1.0d
                    && Math.abs(core.tHot() - 319.8d) < 1.0d && Math.abs(core.tCold() - 295.2d) < 1.0d,
                    String.format(Locale.ROOT, "%s ; n=%.3f Tmoy=%.1f Tch=%.1f Tfr=%.1f p=%.1f bore=%.0f pilote=%.2f",
                            said, core.power(), core.tAvg(), core.tHot(), core.tCold(), core.pressure(),
                            core.boron(), core.pilot()));
            r.steamTank().set(0, r.steamTank().getResource(0), 0);
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), EprBlockEntity.WATER);
            r.serverTick();
            int steam = r.steam();
            verdict("vapeur", steam > 19_000 && steam < 22_000 && BuiltInRegistries.FLUID.getKey(
                    r.steamTank().getResource(0).getFluid()).toString().equals("hbm:hotsteam"),
                    steam + " mB de vapeur dense en un tick");
            r.updateState();
            verdict("voyants_marche", level.getBlockState(MAIN).getValue(EprBlock.ETAT) == EprBlock.Etat.MARCHE,
                    "etat " + level.getBlockState(MAIN).getValue(EprBlock.ETAT));
        }));
        ShotHarness.SHOTS.add(server("c_piquages", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            Direction facing = Direction.SOUTH;
            // la vapeur, par la vanne du coin (4, 2, 4), face est dans le repere de la machine
            BlockPos steamCell = Epr.toWorld(MAIN, facing, 4, 2, 4);
            Direction steamSide = EprPorts.toWorld(facing, Direction.EAST);
            ResourceHandler<FluidResource> steam = level.getCapability(Capabilities.Fluid.BLOCK, steamCell, steamSide);
            r.steamTank().set(0, FluidResource.of(BuiltInRegistries.FLUID.getValue(Identifier.parse("hbm:hotsteam"))),
                    5000);
            int taken = 0;
            if (steam != null) {
                try (Transaction tx = Transaction.openRoot()) {
                    taken = steam.extract(0, steam.getResource(0), 3000, tx);
                    tx.commit();
                }
            }
            ResourceHandler<FluidResource> wrongFace = level.getCapability(Capabilities.Fluid.BLOCK, steamCell,
                    Direction.UP);
            verdict("piquage_vapeur", taken == 3000 && r.steam() == 2000 && wrongFace == null,
                    "pris " + taken + " mB, reste " + r.steam() + ", dessus " + wrongFace);
            // l'eau, par le piquage du flanc gauche (0, 1, 2), face ouest
            BlockPos waterCell = Epr.toWorld(MAIN, facing, 0, 1, 2);
            Direction waterSide = EprPorts.toWorld(facing, Direction.WEST);
            ResourceHandler<FluidResource> water = level.getCapability(Capabilities.Fluid.BLOCK, waterCell, waterSide);
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), 1000);
            int poured = 0;
            int lava = 0;
            if (water != null) {
                try (Transaction tx = Transaction.openRoot()) {
                    poured = water.insert(FluidResource.of(Fluids.WATER), 4000, tx);
                    lava = water.insert(FluidResource.of(Fluids.LAVA), 1000, tx);
                    tx.commit();
                }
            }
            verdict("piquage_eau", poured == 4000 && lava == 0 && r.water() == 5000,
                    "verse " + poured + " mB, lave " + lava + ", eau " + r.water());
            // les objets, par le radier (case (1, 0, 3))
            BlockPos baseCell = Epr.toWorld(MAIN, facing, 1, 0, 3);
            ResourceHandler<ItemResource> items = level.getCapability(Capabilities.Item.BLOCK, baseCell, Direction.UP);
            r.setItem(EprBlockEntity.SLOT_FUEL, ItemStack.EMPTY);
            int put = 0;
            if (items != null) {
                try (Transaction tx = Transaction.openRoot()) {
                    put = items.insert(ItemResource.of(new ItemStack(item("hbm:pwr_fuel_mox"))), 2, tx);
                    tx.commit();
                }
            }
            verdict("objets_radier", put == 2 && r.getItem(EprBlockEntity.SLOT_FUEL).getCount() == 2,
                    "mis " + put + ", case " + r.getItem(EprBlockEntity.SLOT_FUEL));
            r.setItem(EprBlockEntity.SLOT_FUEL, ItemStack.EMPTY);
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), EprBlockEntity.WATER);
        }));
        ShotHarness.SHOTS.add(server("p_marche_nuit", 60, player -> {
            command(player, "time set midnight");
            look(player, X0 + 0.5d, G + 2.0d, Z0 + 5.0d, X0 + 0.5d, G + 0.8d, Z0);
        }));
        ShotHarness.SHOTS.add(server("c_purge", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            run(r, 200, true, false);
            verdict("purge", r.steam() == EprBlockEntity.STEAM && r.vented() > 10_000,
                    "vapeur " + r.steam() + ", rejetee " + Math.round(r.vented()) + " mB/t");
            command(player, "time set noon");
            look(player, X0 + 9.5d, G + 15.0d, Z0 + 12.5d, X0 + 0.5d, G + 13.0d, Z0 - 2.0d);
        }));
        ShotHarness.SHOTS.add(server("p_purge", 10, player -> {
            ServerLevel level = (ServerLevel) player.level();
            run(reactor(level, MAIN), 2, true, false);
        }));
        ShotHarness.SHOTS.add(server("c_pea", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            EprCore core = r.core();
            run(r, 200, true, true);
            int ticks = 0;
            while (core.mode() == EprCore.Mode.MARCHE && ticks < 4000) {
                run(r, 1, false, true);
                ticks++;
            }
            verdict("perte_eau", core.mode() == EprCore.Mode.AU && core.trip() == EprCore.Trip.NIVEAU_GV,
                    "arret apres " + ticks + " ticks, " + core.trip() + ", eau "
                    + Math.round(r.sgLevel() * 100) + " %");
            run(r, 60, true, true);
            r.updateState();
            verdict("chute", core.power() < 0.08d && core.stopBank() > 0.999d && core.pilot() > 0.999d
                    && level.getBlockState(MAIN).getValue(EprBlock.ETAT) == EprBlock.Etat.ALARME,
                    String.format(Locale.ROOT, "n=%.4f residuelle=%.0f TU/t", core.power(), core.decayHeat()));
        }));
        ShotHarness.SHOTS.add(server("p_alarme", 40, player -> look(player, X0 + 0.5d, G + 2.0d, Z0 + 5.0d,
                X0 + 0.5d, G + 0.8d, Z0)));
        ShotHarness.SHOTS.add(server("c_rechargement", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            EprCore core = r.core();
            String rearm = r.toggle();
            run(r, 1600, true, true);
            boolean open = core.canRefuel();
            // un assemblage a moitie use sort chaud
            try {
                Field field = EprCore.class.getDeclaredField("burnup");
                field.setAccessible(true);
                double[] burnup = (double[]) field.get(core);
                burnup[0] = 0.5d;
                burnup[1] = 1.0d;
            } catch (ReflectiveOperationException error) {
                LOG.error("dohy-shots: burnup", error);
            }
            boolean out = r.discharge(0);
            ItemStack spent = r.getItem(EprBlockEntity.SLOT_SPENT);
            verdict("decharge", open && out && BuiltInRegistries.ITEM.getKey(spent.getItem()).toString()
                    .equals("hbm:pwr_fuel_hot_meu"), rearm + " ; ouverte " + open + ", sorti " + spent);
            r.setItem(EprBlockEntity.SLOT_SPENT, ItemStack.EMPTY);
            int before = core.loaded();
            run(r, 20, true, true);
            verdict("epuise_sorti", core.loaded() == before - 1
                    && r.getItem(EprBlockEntity.SLOT_SPENT).getCount() == 1,
                    before + " -> " + core.loaded() + ", case " + r.getItem(EprBlockEntity.SLOT_SPENT));
        }));
        ShotHarness.SHOTS.add(server("c_casse", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            level.setBlock(SECOND, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, Direction.SOUTH),
                    Block.UPDATE_ALL);
            EprBlockEntity r = reactor(level, SECOND);
            int loaded = fill(r, 30);
            level.destroyBlock(Epr.toWorld(SECOND, Direction.SOUTH, 3, 5, 2), true);
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(SECOND).inflate(10, 20, 10));
            int fuel = 0;
            int eprs = 0;
            for (ItemEntity drop : drops) {
                String id = BuiltInRegistries.ITEM.getKey(drop.getItem().getItem()).toString();
                if (id.equals("hbm:pwr_fuel_meu")) {
                    fuel += drop.getItem().getCount();
                } else if (id.equals("dohy:epr")) {
                    eprs += drop.getItem().getCount();
                }
            }
            verdict("casse_rend", eprs == 1 && fuel >= loaded, loaded + " charges ; au sol " + eprs + " EPR, "
                    + fuel + " assemblages");
        }));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            command(player, "time set noon");
            player.setGameMode(GameType.CREATIVE);
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}
