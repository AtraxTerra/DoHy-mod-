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
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.slf4j.Logger;

/** Temporaire : la surete de l'EPR (2026-12-09). */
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
            look(player, X0 + 0.5d, G + 2.0d, Z0 + 6.0d, X0 + 0.5d, G + 1.5d, Z0);
        }));
        // Quatre trains, il en faut deux pour demarrer ; puis pleine puissance.
        ShotHarness.SHOTS.add(server("c_trains", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            clear(level, X0 - 12, X0 + 32, Z0 - 12, Z0 + 12);
            level.setBlock(MAIN, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, Direction.SOUTH),
                    Block.UPDATE_ALL);
            EprBlockEntity r = reactor(level, MAIN);
            int loaded = fill(r, EprCore.CORE);
            r.setItem(EprBlockEntity.SLOT_BORON, new ItemStack(item("hbm:powder_boron"), 20));
            open(player, r);
            for (int id : new int[] {EprMenu.BUTTON_TRAIN_2, EprMenu.BUTTON_TRAIN_3, EprMenu.BUTTON_TRAIN_4}) {
                player.containerMenu.clickMenuButton(player, id);
            }
            int isolated = r.trainsOn();
            player.containerMenu.clickMenuButton(player, EprMenu.BUTTON_TOGGLE);
            EprCore.Mode refusedMode = r.core().mode();
            int code = r.data().get(EprMenu.REFUSAL);
            for (int id : new int[] {EprMenu.BUTTON_TRAIN_2, EprMenu.BUTTON_TRAIN_3, EprMenu.BUTTON_TRAIN_4}) {
                player.containerMenu.clickMenuButton(player, id);
            }
            player.containerMenu.clickMenuButton(player, EprMenu.BUTTON_TOGGLE);
            EprCore.Mode started = r.core().mode();
            run(r, 14_000, true);
            verdict("trains", loaded == EprCore.CORE && isolated == 1 && refusedMode == EprCore.Mode.ARRET
                    && code == EprMenu.REFUSED_TRAINS && started == EprCore.Mode.MARCHE && r.trainsOn() == 4
                    && r.core().power() > 0.97d,
                    String.format(Locale.ROOT, "1 train : %s (refus %d) ; 4 trains : %s, n=%.3f, bache %.0f, ASG %d",
                            refusedMode, code, started, r.core().power(), r.core().irwst(), asgTotal(r)));
        }));
        ShotHarness.SHOTS.add(server("p_surete_marche", 20, player -> {
            mouseAway();
            safetyTab();
        }));
        // Perte de l'eau alimentaire : arret d'urgence, les baches ASG prennent le relais.
        ShotHarness.SHOTS.add(server("c_asg", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            try {
                longRun(r.core());
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            int before = asgTotal(r);
            int trip = -1;
            boolean relief = false;
            double lowest = 1.0d;
            for (int i = 0; i < 6_000; i++) {
                tick(r, false);
                if (trip < 0 && r.core().mode() == EprCore.Mode.AU) {
                    trip = i;
                }
                relief |= r.core().reliefOpen();
                if (trip >= 0) {
                    lowest = Math.min(lowest, r.sgLevel());
                }
            }
            int used = before - asgTotal(r);
            verdict("asg", r.core().trip() == EprCore.Trip.NIVEAU_GV && used > 100_000 && lowest > 0.2d && !relief
                    && r.core().inventory() >= EprCore.PRIMARY_MB - 1.0d && r.core().damage() == 0.0d,
                    String.format(Locale.ROOT, "AU %s apres %d ticks, ASG verse %d mB, GV au plus bas %.0f %%, "
                            + "soupapes %s, primaire %.0f %%", r.core().trip(), trip, used, lowest * 100.0d, relief,
                            r.core().inventory() / EprCore.PRIMARY_MB * 100.0d));
        }));
        ShotHarness.SHOTS.add(server("p_surete_asg", 20, player -> mouseAway()));
        // Les baches ASG vides, les GV a sec : les soupapes du pressuriseur, l'injection de securite.
        ShotHarness.SHOTS.add(server("c_gave", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            try {
                emptyAsg(r);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), 0);
            int opened = -1;
            int firstInjection = -1;
            double maxInjected = 0.0d;
            double lowest = 1.0d;
            int i = 0;
            for (; i < 120_000; i++) {
                tick(r, false);
                if (opened < 0 && r.core().reliefOpen()) {
                    opened = i;
                }
                if (r.core().injected() > 0.0d && firstInjection < 0) {
                    firstInjection = i;
                }
                maxInjected = Math.max(maxInjected, r.core().injected());
                lowest = Math.min(lowest, r.core().inventory() / EprCore.PRIMARY_MB);
                if (firstInjection >= 0 && i > firstInjection + 2_000) {
                    break;
                }
            }
            verdict("gave", opened >= 0 && firstInjection >= 0 && r.core().damage() == 0.0d
                    && r.core().irwst() < EprCore.IRWST_MB && lowest > 0.5d,
                    String.format(Locale.ROOT, "soupapes apres %d ticks, injection apres %d (%.0f mB/t au plus), "
                            + "primaire au plus bas %.0f %%, bache %.0f mB, gaines %.0f C", opened, firstInjection,
                            maxInjected, lowest * 100.0d, r.core().irwst(), r.core().tCore()));
        }));
        ShotHarness.SHOTS.add(server("p_surete_gave", 20, player -> mouseAway()));
        // La bache vide : le coeur se decouvre et fond dans la cuve.
        ShotHarness.SHOTS.add(server("c_fusion", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            try {
                setCore(r.core(), "irwst", 0.0d);
                setCore(r.core(), "inventory", 0.3d * EprCore.PRIMARY_MB);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            int damaged = -1;
            int i = 0;
            for (; i < 120_000 && r.core().melt() == EprCore.Melt.NONE; i++) {
                tick(r, false);
                if (damaged < 0 && r.core().damage() > 0.0d) {
                    damaged = i;
                }
            }
            r.updateState();
            BlockState state = level.getBlockState(MAIN);
            String refusal = String.valueOf(r.refusal());
            verdict("fusion", r.core().melt() == EprCore.Melt.CUVE && r.core().damage() >= 1.0d
                    && state.getValue(EprBlock.ETAT) == EprBlock.Etat.ALARME && !state.getValue(EprBlock.CORIUM)
                    && refusal.contains("fondu") && r.coreRads() == EprBlockEntity.CONTAINED_RADS,
                    String.format(Locale.ROOT, "gaines oxydees apres %d ticks, fondu apres %d ; %s ; %s",
                            damaged, i, state, refusal));
        }));
        ShotHarness.SHOTS.add(server("p_surete_cuve", 20, player -> mouseAway()));
        // La cuve cede : le corium dans le recuperateur, noye par la bache (remplie).
        ShotHarness.SHOTS.add(server("c_recuperateur", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            r.core().fillIrwst(EprCore.IRWST_MB);
            int i = 0;
            for (; i < 8_000 && r.core().melt() == EprCore.Melt.CUVE; i++) {
                tick(r, false);
            }
            run(r, 200, false);
            r.updateState();
            BlockState state = level.getBlockState(MAIN);
            double strength = DirectRadiation.containerStrength(level, MAIN);
            verdict("recuperateur", r.core().melt() == EprCore.Melt.RECUPERATEUR && state.getValue(EprBlock.CORIUM)
                    && Math.abs(strength - r.directRads()) < 1.0e-6d && strength >= EprBlockEntity.CONTAINED_RADS
                    && r.core().pressure() < 2.0d && !r.core().reliefOpen(),
                    String.format(Locale.ROOT, "cuve cedee apres %d ticks ; %s ; porte %.1f RAD/s ; bache %.0f mB",
                            i, state, strength, r.core().irwst()));
        }));
        ShotHarness.SHOTS.add(server("p_surete_corium", 20, player -> mouseAway()));
        ShotHarness.SHOTS.add(server("p_hublots_nuit", 80, player -> {
            player.closeContainer();
            command(player, "time set midnight");
            look(player, X0 + 0.5d, G + 2.2d, Z0 + 5.0d, X0 + 0.5d, G + 1.4d, Z0);
        }));
        // La bache vide : le recuperateur a sec, le radier ronge, puis perce.
        ShotHarness.SHOTS.add(server("c_percee", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            try {
                setCore(r.core(), "irwst", 0.0d);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            int i = 0;
            for (; i < 16_000 && r.core().melt() != EprCore.Melt.PERCEE; i++) {
                tick(r, false);
            }
            run(r, 40, false);
            BlockPos below = Epr.toWorld(MAIN, Direction.SOUTH, 2, -2, 2);
            int corium = count(level, below, 2, -1, 1, 2, "hbm:block_corium", "hbm:block_corium_cobble");
            verdict("percee", r.core().melt() == EprCore.Melt.PERCEE && corium >= 9
                    && r.directRads() >= EprBlockEntity.BREACH_RADS,
                    String.format(Locale.ROOT, "radier perce apres %d ticks, %d bloc(s) de corium dessous, "
                            + "porte %.0f RAD/s", i, corium, r.directRads()));
            look(player, X0 + 7.5d, G + 6.0d, Z0 + 9.0d, X0 + 0.5d, G + 2.0d, Z0 - 2.0d);
        }));
        ShotHarness.SHOTS.add(server("p_percee_nuit", 40, player -> {
        }));
        // Casser le reacteur fondu : rien ne tombe, le corium reste, le radon s'echappe.
        ShotHarness.SHOTS.add(server("c_casse", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            command(player, "time set noon");
            level.destroyBlock(MAIN, true);
            int eprs = 0;
            for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(MAIN).inflate(10, 20, 10))) {
                if (BuiltInRegistries.ITEM.getKey(drop.getItem().getItem()).toString().equals("dohy:epr")) {
                    eprs += drop.getItem().getCount();
                }
            }
            BlockPos pad = Epr.toWorld(MAIN, Direction.SOUTH, 2, 0, 2);
            int corium = count(level, pad, 1, 0, 0, 1, "hbm:block_corium", "hbm:block_corium_cobble");
            int radon = count(level, pad, 3, 0, 5, 3, "hbm:gas_radon_dense");
            boolean gone = !level.getBlockState(MAIN).is(DoHyEpr.EPR.get())
                    && !level.getBlockState(Epr.toWorld(MAIN, Direction.SOUTH, 2, 7, 2)).is(DoHyEpr.PART.get());
            verdict("casse", gone && eprs == 0 && corium == 9 && radon > 0,
                    "EPR au sol " + eprs + ", corium " + corium + " sur 9, radon " + radon);
            look(player, X0 + 6.5d, G + 5.0d, Z0 + 6.0d, X0 + 0.5d, G, Z0 - 2.0d);
        }));
        ShotHarness.SHOTS.add(server("p_casse", 20, player -> {
        }));
        // Le rayonnement par la porte : les assemblages sortis, chauds.
        ShotHarness.SHOTS.add(server("c_rayonnement", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            level.setBlock(SECOND, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, Direction.SOUTH),
                    Block.UPDATE_ALL);
            EprBlockEntity r = reactor(level, SECOND);
            double empty = DirectRadiation.containerStrength(level, SECOND);
            r.setItem(EprBlockEntity.SLOT_SPENT, new ItemStack(item("hbm:pwr_fuel_hot_meu"), 4));
            double one = DirectRadiation.itemRads(new ItemStack(item("hbm:pwr_fuel_hot_meu")));
            double fuel = DirectRadiation.containerStrength(level, SECOND);
            double damaged;
            try {
                setCore(r.core(), "damage", 0.5d);
                damaged = DirectRadiation.containerStrength(level, SECOND);
                setCore(r.core(), "damage", 0.0d);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            r.setItem(EprBlockEntity.SLOT_SPENT, ItemStack.EMPTY);
            verdict("rayonnement", empty == 0.0d && Math.abs(fuel - 4.0d * one) < 1.0e-6d
                    && Math.abs(damaged - fuel - 0.5d * EprBlockEntity.DAMAGED_RADS) < 1.0e-6d,
                    String.format(Locale.ROOT, "intact et vide %.2f ; un assemblage chaud %.2f RAD/s, quatre a la "
                            + "porte %.2f ; coeur degrade a 50 %% en plus %.2f", empty, one, fuel, damaged));
        }));
        // TMI : coeur decouvert, degrade, renoye a temps ; il faut vider la cuve pour repartir.
        ShotHarness.SHOTS.add(server("c_tmi", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, SECOND);
            fill(r, EprCore.CORE);
            r.setItem(EprBlockEntity.SLOT_BORON, new ItemStack(item("hbm:powder_boron"), 20));
            r.button(EprMenu.BUTTON_TOGGLE, player);
            run(r, 8_000, true);
            r.button(EprMenu.BUTTON_SCRAM, player);
            try {
                longRun(r.core());
                emptyAsg(r);
                setCore(r.core(), "irwst", 0.0d);
                setCore(r.core(), "inventory", 0.2d * EprCore.PRIMARY_MB);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), 0);
            int i = 0;
            for (; i < 120_000 && r.core().damage() < 0.1d; i++) {
                tick(r, false);
            }
            double damage = r.core().damage();
            r.core().fillIrwst(EprCore.IRWST_MB);
            run(r, 2_400, true);
            String refused = String.valueOf(r.refusal());
            boolean saved = r.core().melt() == EprCore.Melt.NONE && r.core().inventory() >= 0.9d * EprCore.PRIMARY_MB
                    && r.core().tCore() < 400.0d;
            r.button(EprMenu.BUTTON_TOGGLE, player);
            run(r, 100, true);
            r.setItem(EprBlockEntity.SLOT_FUEL, ItemStack.EMPTY);
            r.button(EprMenu.BUTTON_UNLOAD, player);
            int out = 0;
            int hot = 0;
            for (int k = 0; k < 4_000 && r.core().loaded() > 0; k++) {
                tick(r, true);
                ItemStack spent = r.getItem(EprBlockEntity.SLOT_SPENT);
                if (!spent.isEmpty()) {
                    out += spent.getCount();
                    if (BuiltInRegistries.ITEM.getKey(spent.getItem()).getPath().startsWith("pwr_fuel_hot_")) {
                        hot += spent.getCount();
                    }
                    r.setItem(EprBlockEntity.SLOT_SPENT, ItemStack.EMPTY);
                }
            }
            verdict("tmi", damage >= 0.1d && saved && refused.contains("endommage") && out == EprCore.CORE
                    && hot == EprCore.CORE && r.core().damage() == 0.0d && r.startBlocker() == EprMenu.REFUSED_EMPTY,
                    String.format(Locale.ROOT, "degrade a %.0f %% apres %d ticks, renoye (gaines %.0f C) ; %s ; "
                            + "%d sortis dont %d chauds, degats %.2f", damage * 100.0d, i, r.core().tCore(), refused,
                            out, hot, r.core().damage()));
        }));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            player.closeContainer();
            command(player, "time set noon");
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}
