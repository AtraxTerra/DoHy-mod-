package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.epr.EprConsoleRenderer;
import fr.atraxterra.dohy.client.epr.EprConsoleScreen;
import fr.atraxterra.dohy.client.epr.EprScreen;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.epr.DoHyEpr;
import fr.atraxterra.dohy.nuclear.epr.Epr;
import fr.atraxterra.dohy.nuclear.epr.EprBlock;
import fr.atraxterra.dohy.nuclear.epr.EprBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprConsole;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleBlock;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleMenu;
import fr.atraxterra.dohy.nuclear.epr.EprConsolePartBlock;
import fr.atraxterra.dohy.nuclear.epr.EprLink;
import fr.atraxterra.dohy.nuclear.epr.EprRods;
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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import fr.atraxterra.dohy.nuclear.epr.EprPorts;
import org.slf4j.Logger;

/** Temporaire : le pupitre de conduite de l'EPR (2026-12-10). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6400;
    private static final int Z0 = 6400;
    private static final int G = -60;
    private static final BlockPos MAIN = new BlockPos(X0, G, Z0);
    private static final BlockPos DESK = new BlockPos(X0, G, Z0 + 12);
    private static final BlockPos FAR = new BlockPos(X0 + 70, G, Z0 + 12);
    private static final List<String> VERDICTS = new ArrayList<>();
    private static double targetBefore;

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

    private static EprConsoleBlockEntity console(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof EprConsoleBlockEntity c ? c : null;
    }

    /** L'etat des ecrans du mur : celui de toutes les parties, ou null si elles ne sont pas d'accord. */
    private static EprConsoleBlock.Etat wall(ServerLevel level, BlockPos pos, Direction facing) {
        EprConsoleBlock.Etat found = null;
        int parts = 0;
        for (int x = 0; x < EprConsole.WIDTH; x++) {
            for (int y = 0; y < EprConsole.HEIGHT; y++) {
                for (int z = 0; z < EprConsole.DEPTH; z++) {
                    if (!EprConsole.exists(x, y, z) || EprConsole.isController(x, y, z)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(EprConsole.toWorld(pos, facing, x, y, z));
                    if (!state.is(DoHyEpr.CONSOLE_PART.get())) {
                        return null;
                    }
                    EprConsoleBlock.Etat etat = state.getValue(EprConsolePartBlock.ETAT);
                    if (found != null && found != etat) {
                        return null;
                    }
                    found = etat;
                    parts++;
                }
            }
        }
        return parts == 19 ? found : null;
    }

    private static void client(Consumer<EprConsoleScreen> action) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.gui.screen() instanceof EprConsoleScreen screen) {
                action.accept(screen);
            } else {
                LOG.warn("dohy-shots: pas de pupitre ouvert");
                VERDICTS.add("ecran ABSENT");
            }
        });
    }

    private static void ticks(EprConsoleBlockEntity c, int count) {
        for (int i = 0; i < count; i++) {
            c.serverTick();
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
            look(player, X0 + 6.5d, G + 4.2d, Z0 + 19.5d, X0 + 0.5d, G + 1.6d, Z0 + 11.5d);
        }));
        ShotHarness.SHOTS.add(server("c_pose", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            clear(level, X0 - 14, X0 + 14, Z0 - 14, Z0 + 24);
            // un pupitre loin de tout reacteur : il reste eteint
            level.setBlock(FAR, DoHyEpr.CONSOLE.get().defaultBlockState().setValue(EprConsoleBlock.FACING,
                    Direction.SOUTH), Block.UPDATE_ALL);
            EprConsoleBlockEntity far = console(level, FAR);
            ticks(far, 40);
            verdict("eteint", far.reactor() == null && far.link() == null
                    && wall(level, FAR, Direction.SOUTH) == EprConsoleBlock.Etat.ETEINT,
                    far.status().getString() + " ; mur " + wall(level, FAR, Direction.SOUTH));
            level.setBlock(MAIN, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, Direction.SOUTH),
                    Block.UPDATE_ALL);
            EprBlockEntity r = reactor(level, MAIN);
            r.serverTick();
            level.setBlock(DESK, DoHyEpr.CONSOLE.get().defaultBlockState().setValue(EprConsoleBlock.FACING,
                    Direction.SOUTH), Block.UPDATE_ALL);
            EprConsoleBlockEntity c = console(level, DESK);
            ticks(c, 40);
            player.getInventory().setItem(0, new ItemStack(DoHyEpr.CONSOLE_ITEM.get()));
            player.getInventory().setItem(1, new ItemStack(DoHyEpr.EPR_ITEM.get()));
            verdict("pose", c != null && MAIN.equals(c.link()) && c.reactor() == r
                    && wall(level, DESK, Direction.SOUTH) == EprConsoleBlock.Etat.ARRET
                    && level.getBlockState(DESK.above()).isAir(),
                    c.status().getString() + " ; mur " + wall(level, DESK, Direction.SOUTH));
        }));
        ShotHarness.SHOTS.add(server("p_pupitre", 60, player -> {
        }));
        ShotHarness.SHOTS.add(server("p_pupitre_face", 40, player -> look(player, X0 + 0.5d, G + 2.4d, Z0 + 17.0d,
                X0 + 0.5d, G + 1.5d, Z0 + 11.5d)));
        ShotHarness.SHOTS.add(server("p_pupitre_dos", 40, player -> look(player, X0 - 5.5d, G + 4.0d, Z0 + 6.5d,
                X0 + 0.5d, G + 1.5d, Z0 + 11.5d)));
        ShotHarness.SHOTS.add(server("p_ensemble", 40, player -> look(player, X0 + 9.5d, G + 6.0d, Z0 + 23.5d,
                X0 + 0.5d, G + 5.0d, Z0 + 2.0d)));
        // L'outil de liaison du RBMK de NTM : il retient le reacteur, puis lie le pupitre
        ShotHarness.SHOTS.add(server("c_outil", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            ItemStack tool = new ItemStack(item("hbm:rbmk_tool"));
            EprConsoleBlockEntity far = console(level, FAR);
            String empty = EprLink.use(level, tool, null, FAR).getString();
            String saved = EprLink.use(level, tool, MAIN, null).getString();
            String tooFar = EprLink.use(level, tool, null, FAR).getString();
            EprConsoleBlockEntity c = console(level, DESK);
            String linked = EprLink.use(level, tool, null, DESK).getString();
            verdict("outil", EprLink.isTool(tool) && far.link() == null && MAIN.equals(c.link())
                    && linked.contains("lie au reacteur") && tooFar.contains("impossible")
                    && empty.contains("d'abord"), empty + " | " + saved + " | " + tooFar + " | " + linked);
        }));
        // Le pupitre ouvert, a l'arret, le coeur charge
        ShotHarness.SHOTS.add(server("c_ouvrir", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            fill(r, EprCore.CORE);
            r.setItem(EprBlockEntity.SLOT_BORON, new ItemStack(item("hbm:powder_boron"), 40));
            run(r, 200, true);
            EprConsoleBlockEntity c = console(level, DESK);
            // le pupitre ne reste ouvert qu'a huit blocs
            look(player, X0 + 0.5d, G + 2.4d, Z0 + 15.5d, X0 + 0.5d, G + 1.5d, Z0 + 11.5d);
            player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new EprConsoleMenu(id, inventory, c),
                    Component.translatable("block.dohy.epr_console")));
            mouseAway();
        }));
        ShotHarness.SHOTS.add(server("s_pupitre_arret", 20, player -> client(screen ->
                verdict("ecran", screen.getMenu().linked() && screen.getMenu().get(EprMenu.LOADED) == EprCore.CORE
                        && screen.getMenu().state().distance() == 12 && !screen.readout(0).isEmpty(),
                        "lie " + screen.getMenu().linked() + ", " + screen.getMenu().get(EprMenu.LOADED)
                        + " assemblages, a " + screen.getMenu().state().distance() + " blocs, ecran 1 : "
                        + screen.readout(0)))));
        // En automatique : rien ne change, le demarrage se fait seul ; les ecrans du mur le montrent
        ShotHarness.SHOTS.add(server("c_auto", 80, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            EprConsoleBlockEntity c = console(level, DESK);
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            r.button(EprMenu.BUTTON_TOGGLE, player);
            run(r, 14_000, true);
            ticks(c, 20);
            verdict("auto", r.core().power() > 0.97d && !r.core().manual() && r.core().rodsAligned()
                    && r.core().stopBank() == 0.0d && wall(level, DESK, Direction.SOUTH) == EprConsoleBlock.Etat.MARCHE,
                    String.format(Locale.ROOT, "n=%.3f, pilotage %.3f, arret %.3f, mur %s", r.core().power(),
                            r.core().pilot(), r.core().stopBank(), wall(level, DESK, Direction.SOUTH)));
            look(player, X0 + 3.0d, G + 3.2d, Z0 + 16.5d, X0 + 0.5d, G + 1.9d, Z0 + 11.5d);
        }));
        ShotHarness.SHOTS.add(server("p_pupitre_marche", 60, player -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                EprConsoleBlockEntity seen = mc.level != null
                        && mc.level.getBlockEntity(DESK) instanceof EprConsoleBlockEntity c ? c : null;
                verdict("vivant", seen != null && seen.live().linked() && seen.live().total() > 970
                        && seen.liveVersion() > 0 && EprConsoleRenderer.displays() >= 1,
                        seen == null ? "pas de pupitre cote client" : "lie " + seen.live().linked() + ", "
                                + seen.live().total() + " pour mille, etat no " + seen.liveVersion() + ", "
                                + EprConsoleRenderer.displays() + " image(s), ecran 1 : " + seen.live().readout(0));
            });
        }));
        ShotHarness.SHOTS.add(server("p_pupitre_ecran", 40, player -> look(player, X0 + 0.5d, G + 2.6d, Z0 + 14.6d,
                X0 + 0.5d, G + 2.0d, Z0 + 11.5d)));
        ShotHarness.SHOTS.add(server("c_rouvrir", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprConsoleBlockEntity c = console(level, DESK);
            look(player, X0 + 0.5d, G + 2.4d, Z0 + 15.5d, X0 + 0.5d, G + 1.5d, Z0 + 11.5d);
            player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new EprConsoleMenu(id, inventory, c),
                    Component.translatable("block.dohy.epr_console")));
            mouseAway();
        }));
        ShotHarness.SHOTS.add(server("s_pupitre_marche", 30, player -> {
        }));
        // Le passage en manuel, par le reseau, depuis l'ecran
        ShotHarness.SHOTS.add(server("c_manuel", 30, player -> client(screen ->
                screen.send(EprConsoleMenu.OP_MANUAL, 1))));
        ShotHarness.SHOTS.add(server("c_centre", 30, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            verdict("manuel", r.core().manual() && r.core().mode() == EprCore.Mode.MARCHE,
                    "manuel " + r.core().manual() + ", " + r.core().mode());
            // la grappe du centre, en bas : choisie a l'ecran, niveau 0, appliquer
            client(screen -> {
                screen.selectRods(false, false);
                screen.select(EprRods.assembly(8, 8), true);
                screen.setLevel(0);
                screen.apply();
            });
        }));
        ShotHarness.SHOTS.add(server("c_ombre", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            int rod = EprRods.rodAt(EprRods.assembly(8, 8));
            double asked = r.core().rodDemand(rod);
            run(r, 1_200, true);
            targetBefore = r.core().boronTarget();
            int centre = EprRods.assembly(8, 8);
            double ratio = r.core().assemblyPower(centre) / r.core().assemblyPower(0);
            verdict("ombre", asked == 1.0d && r.core().rod(rod) == 1.0d && !r.core().rodsAligned()
                    && ratio > 0.45d && ratio < 0.6d && r.core().mode() == EprCore.Mode.MARCHE,
                    String.format(Locale.ROOT, "demande %.2f, grappe %.2f, centre %.0f TU/t, bord %.0f (rapport %.3f),"
                            + " n=%.3f", asked, r.core().rod(rod), r.core().assemblyPower(centre),
                            r.core().assemblyPower(0), ratio, r.core().power()));
        }));
        ShotHarness.SHOTS.add(server("s_pupitre_manuel", 30, player -> {
        }));
        // Les groupes, les ecrans de mesure, le bore : par le reseau
        ShotHarness.SHOTS.add(server("c_commandes", 30, player -> client(screen -> {
            screen.send(EprConsoleMenu.OP_GROUP, EprRods.VIOLET);
            screen.send(EprConsoleMenu.OP_SCREEN_ASSIGN, 0);
            screen.send(EprConsoleMenu.OP_SCREEN_KIND, 5);
            screen.send(EprConsoleMenu.OP_BORON, screen.getMenu().state().boronTarget() - 5);
        })));
        ShotHarness.SHOTS.add(server("c_commandes2", 30, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            EprConsoleBlockEntity c = console(level, DESK);
            int centre = EprRods.assembly(8, 8);
            int rod = EprRods.rodAt(centre);
            double moved = targetBefore - r.core().boronTarget();
            verdict("commandes", r.core().group(rod) == EprRods.VIOLET && c.cell(0, centre) && !c.cell(0, 0)
                    && c.kind(5) == EprConsoleBlockEntity.KIND_POWER && Math.abs(moved - 5.0d) < 1.0d,
                    "groupe " + EprRods.groupName(r.core().group(rod)) + ", ecran 1 sur le centre " + c.cell(0, centre)
                            + ", ecran 6 : " + c.kind(5) + String.format(Locale.ROOT, ", bore %.1f, cible %.1f"
                            + " (avant %.1f)", r.core().boron(), r.core().boronTarget(), targetBefore));
            // la sauvegarde : le reacteur et le pupitre relus
            CompoundTag saved = r.saveWithoutMetadata(level.registryAccess());
            EprBlockEntity copy = new EprBlockEntity(MAIN, level.getBlockState(MAIN));
            copy.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
            CompoundTag desk = c.saveWithoutMetadata(level.registryAccess());
            EprConsoleBlockEntity again = new EprConsoleBlockEntity(DESK, level.getBlockState(DESK));
            again.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), desk));
            verdict("sauvegarde", copy.core().manual() && Math.abs(copy.core().rod(rod) - 1.0d) < 1.0e-6d
                    && copy.core().group(rod) == EprRods.VIOLET && !copy.core().rodsAligned()
                    && Math.abs(copy.core().boronTarget() - r.core().boronTarget()) < 1.0e-9d
                    && MAIN.equals(again.link()) && again.kind(5) == EprConsoleBlockEntity.KIND_POWER
                    && again.cell(0, centre) && !again.cell(0, 0),
                    "manuel " + copy.core().manual() + ", grappe " + copy.core().rod(rod) + ", lien " + again.link());
        }));
        ShotHarness.SHOTS.add(server("s_pupitre_ecrans", 30, player -> {
        }));
        // L'arret d'urgence, depuis le pupitre
        ShotHarness.SHOTS.add(server("c_au", 30, player -> {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId,
                    EprMenu.BUTTON_SCRAM));
        }));
        ShotHarness.SHOTS.add(server("c_au2", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, MAIN);
            EprConsoleBlockEntity c = console(level, DESK);
            run(r, 60, true);
            ticks(c, 20);
            verdict("arret d'urgence", r.core().mode() == EprCore.Mode.AU && r.core().rodsIn()
                    && r.core().trip() == EprCore.Trip.MANUEL
                    && wall(level, DESK, Direction.SOUTH) == EprConsoleBlock.Etat.ALARME,
                    r.core().mode() + " " + r.core().trip() + ", grappes en bas " + r.core().rodsIn() + ", mur "
                            + wall(level, DESK, Direction.SOUTH));
        }));
        ShotHarness.SHOTS.add(server("s_pupitre_au", 30, player -> {
        }));
        // Casser une partie rend le pupitre entier
        ShotHarness.SHOTS.add(server("c_nuit", 60, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            command(player, "time set midnight");
            look(player, X0 + 3.5d, G + 3.2d, Z0 + 16.5d, X0 + 0.5d, G + 1.8d, Z0 + 11.5d);
        }));
        ShotHarness.SHOTS.add(server("p_pupitre_alarme_nuit", 40, player -> {
        }));
        ShotHarness.SHOTS.add(server("c_casse", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            command(player, "time set noon");
            level.destroyBlock(EprConsole.toWorld(FAR, Direction.SOUTH, 4, 2, 1), true);
            int left = count(level, FAR, 6, 0, 3, 3, "dohy:epr_console", "dohy:epr_console_part");
            int drops = 0;
            AABB box = new AABB(FAR.getX() - 6.0d, FAR.getY() - 2.0d, FAR.getZ() - 6.0d, FAR.getX() + 7.0d,
                    FAR.getY() + 6.0d, FAR.getZ() + 7.0d);
            for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box)) {
                drops += e.getItem().is(DoHyEpr.CONSOLE_ITEM.get()) ? e.getItem().getCount() : 0;
            }
            verdict("casse", left == 0 && drops == 1, left + " bloc(s) restant(s), " + drops + " objet(s)");
        }));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            hud(false);
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}
