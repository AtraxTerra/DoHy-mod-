package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.epr.DoHyEpr;
import fr.atraxterra.dohy.nuclear.epr.Epr;
import fr.atraxterra.dohy.nuclear.epr.EprBlock;
import fr.atraxterra.dohy.nuclear.epr.EprBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
import fr.atraxterra.dohy.nuclear.epr.EprPartBlock;
import fr.atraxterra.dohy.nuclear.epr.EprShapes;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.slf4j.Logger;

/** Temporaire : l'accident grave de l'EPR, le fond perce, la coulee et le corium repandu (2026-12-10). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6400;
    private static final int Z0 = 6400;
    private static final int G = -60;
    /** Le sol : six couches de terre ; le reacteur pose dessus. */
    private static final int GROUND = 6;
    private static final BlockPos O = new BlockPos(X0, G + GROUND, Z0);
    private static final Direction EPR_FACING = Direction.NORTH;
    /** La tranchee, a l'ouest, contre le bord du corium : on y voit le dessous. */
    private static final int TRENCH_X = X0 - 4;

    private static final List<String> VERDICTS = new ArrayList<>();
    private static volatile boolean feeding;
    private static volatile String serverMelt = "NONE";
    private static volatile double serverVessel = -1.0d;
    private static boolean hooked;

    private ShotSamples() {
    }

    // -- L'outillage des captures ------------------------------------------------------------------

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return server(name, extra, action, null);
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action,
            BooleanSupplier until) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            if (until != null) {
                ShotHarness.until = until;
            }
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

    private static ShotHarness.Shot client(String name, int extra, Runnable action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                action.run();
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
                VERDICTS.add(name + " EXCEPTION");
            }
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

    private static void note(String name, String detail) {
        LOG.info("dohy-shots: NOTE {} : {}", name, detail);
    }

    /** Le joueur regarde un point depuis un autre, en blocs comptes depuis la commande de l'EPR. */
    private static void view(ServerPlayer player, double ex, double ey, double ez, double tx, double ty, double tz) {
        double dx = tx - ex;
        double dy = ty - ey;
        double dz = tz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        command(player, String.format(Locale.ROOT, "tp %s %.3f %.3f %.3f %.2f %.2f", player.getName().getString(),
                O.getX() + ex, O.getY() + ey - 1.62d, O.getZ() + ez, yaw, pitch));
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    private static String id(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    private static void hud(boolean hide) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.gui.hud.isHidden() != hide) {
                mc.gui.hud.toggle();
            }
        });
    }

    private static void option(String name, Object value) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            try {
                Object options = Minecraft.class.getField("options").get(mc);
                Object option = options.getClass().getMethod(name).invoke(options);
                option.getClass().getMethod("set", Object.class).invoke(option, value);
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("dohy-shots: option " + name, e);
            }
        });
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

    private static void closeScreen() {
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
    }

    private static void set(Object target, String name, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("champ " + name, e);
        }
    }

    // -- L'EPR ------------------------------------------------------------------------------------

    /** Sur le fil du serveur. */
    private static EprBlockEntity serverReactor() {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        return server == null ? null : server.overworld().getBlockEntity(O) instanceof EprBlockEntity r ? r : null;
    }

    /** Sur le fil du client. */
    private static EprBlockEntity clientReactor() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getBlockEntity(O) instanceof EprBlockEntity r ? r : null;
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

    private static void feed(EprBlockEntity r) {
        r.waterTank().set(0, FluidResource.of(Fluids.WATER), EprBlockEntity.WATER);
        if (r.steam() > 0) {
            r.steamTank().set(0, r.steamTank().getResource(0), 0);
        }
    }

    /** Les parties au fond perce, parmi celles que la breche touche. */
    private static int broken(ServerLevel level) {
        int count = 0;
        int[] cells = EprShapes.BROKEN;
        for (int i = 0; i + 2 < cells.length; i += 3) {
            BlockState state = level.getBlockState(Epr.toWorld(O, EPR_FACING, cells[i], cells[i + 1], cells[i + 2]));
            if (state.is(DoHyEpr.PART.get()) && state.getValue(EprPartBlock.PERCEE)) {
                count++;
            }
        }
        return count;
    }

    /** Le corium de NTM dans une boite : coulant, fige, concasse. */
    private static int[] corium(ServerLevel level, BlockPos a, BlockPos b) {
        int[] out = new int[3];
        for (BlockPos at : BlockPos.betweenClosed(a, b)) {
            String id = id(level.getBlockState(at));
            if (id.equals("hbm:corium_block")) {
                out[0]++;
            } else if (id.equals("hbm:block_corium")) {
                out[1]++;
            } else if (id.equals("hbm:block_corium_cobble")) {
                out[2]++;
            }
        }
        return out;
    }

    private static String coriumText(int[] c) {
        return c[0] + " coulant(s), " + c[1] + " fige(s), " + c[2] + " concasse(s)";
    }

    static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().overworld().getBlockEntity(O) instanceof EprBlockEntity r) {
            if (feeding) {
                feed(r);
            }
            serverMelt = r.core().melt().name();
            serverVessel = r.vesselSeconds();
        }
    }

    private static void hook() {
        if (!hooked) {
            hooked = true;
            NeoForge.EVENT_BUS.addListener(ShotSamples::onServerTick);
        }
    }

    // -- Le scenario -------------------------------------------------------------------------------

    static void register() {
        hook();
        ShotHarness.SHOTS.add(server("c_depart", 60, player -> {
            closeScreen();
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear 1000000");
            command(player, "difficulty peaceful");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            command(player, String.format(Locale.ROOT, "forceload add %d %d %d %d", X0 - 24, Z0 - 24, X0 + 24,
                    Z0 + 24));
            player.getInventory().clearContent();
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            hud(true);
            option("fov", 60);
            option("fovEffectScale", 0.0d);
            mouseAway();
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
            view(player, -9.0d, 9.0d, -11.0d, 0.5d, 4.0d, 2.5d);
        }));
        // Le terrain : six couches de terre sous un tapis d'herbe, une tranchee a l'ouest
        ShotHarness.SHOTS.add(server("c_chantier", 140, player -> {
            ServerLevel level = (ServerLevel) player.level();
            for (int x = X0 - 14; x <= X0 + 14; x++) {
                for (int z = Z0 - 12; z <= Z0 + 16; z++) {
                    for (int y = G; y < G + 24; y++) {
                        BlockState fill = y < G + GROUND - 1 ? Blocks.DIRT.defaultBlockState()
                                : y == G + GROUND - 1 ? Blocks.GRASS_BLOCK.defaultBlockState()
                                : Blocks.AIR.defaultBlockState();
                        level.setBlock(new BlockPos(x, y, z), fill, Block.UPDATE_CLIENTS);
                    }
                }
            }
            for (int z = Z0 - 3; z <= Z0 + 7; z++) {
                for (int y = G + 1; y < G + GROUND; y++) {
                    level.setBlock(new BlockPos(TRENCH_X, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    level.setBlock(new BlockPos(TRENCH_X - 1, y, z), Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_CLIENTS);
                }
            }
            level.setBlock(O, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, EPR_FACING),
                    Block.UPDATE_ALL);
            EprBlockEntity r = serverReactor();
            int loaded = fill(r, EprCore.CORE);
            for (int i = 0; i < 200; i++) {
                feed(r);
                r.serverTick();
            }
            feeding = true;
            verdict("pose", loaded == EprCore.CORE && broken(level) == 0, loaded + " assemblages, parties percees "
                    + broken(level) + " ; " + EprShapes.BROKEN.length / 3 + " cases a percer");
            view(player, -9.0d, 9.0d, -11.0d, 0.5d, 4.0d, 2.5d);
        }));
        ShotHarness.SHOTS.add(server("g_avant", 40, player -> view(player, -5.2d, 3.1d, -3.4d, 0.5d, 1.9d, 2.5d)));
        // La fonte : le coeur fondu dans la cuve, qui cede quatre secondes plus tard
        ShotHarness.SHOTS.add(server("c_fonte", 0, player -> {
            EprBlockEntity r = serverReactor();
            set(r.core(), "melt", EprCore.Melt.CUVE);
            set(r.core(), "meltSeconds", EprCore.VESSEL_SECONDS - 4.0d);
            note("fonte", "coeur fondu dans la cuve, rupture dans 4 s");
        }, () -> "RECUPERATEUR".equals(serverMelt) && serverVessel >= 0.0d));
        ShotHarness.SHOTS.add(client("g_rupture", -14, () -> note("rupture", "la cuve a cede")));
        ShotHarness.SHOTS.add(server("c_coulee", 160, player -> {
            ServerLevel level = (ServerLevel) player.level();
            int parts = broken(level);
            verdict("fond perce", parts == EprShapes.BROKEN.length / 3, parts + " parties percees sur "
                    + EprShapes.BROKEN.length / 3);
        }));
        ShotHarness.SHOTS.add(client("g_coulee", 0, () -> {
            EprBlockEntity c = clientReactor();
            verdict("coulee", c != null && c.meltShown() == EprCore.Melt.RECUPERATEUR && c.pourShown() > 0.9f,
                    c == null ? "pas de reacteur" : "le client voit " + c.meltShown() + ", debit "
                    + String.format(Locale.ROOT, "%.2f", c.pourShown()) + ", cuve cedee depuis "
                    + String.format(Locale.ROOT, "%.0f s", serverVessel));
        }));
        ShotHarness.SHOTS.add(server("g_coulee_bas", 40, player -> view(player, 0.5d, 2.05d, -2.4d, 0.5d, 1.95d,
                2.5d)));
        ShotHarness.SHOTS.add(server("c_nuit", 40, player -> command(player, "time set 18000")));
        ShotHarness.SHOTS.add(server("g_coulee_nuit", 0, player -> view(player, -5.2d, 3.1d, -3.4d, 0.5d, 1.9d,
                2.5d)));
        ShotHarness.SHOTS.add(server("g_dessous_nuit", 30, player -> view(player, 0.5d, 2.05d, -2.4d, 0.5d, 1.95d,
                2.5d)));
        // Le corium se repand sous le reacteur : la coulee avancee a 140 s
        ShotHarness.SHOTS.add(server("c_etale", 80, player -> {
            command(player, "time set noon");
            set(serverReactor(), "vesselSeconds", 140.0d);
        }));
        ShotHarness.SHOTS.add(server("g_etale", 30, player -> {
            ServerLevel level = (ServerLevel) player.level();
            BlockPos center = Epr.toWorld(O, EPR_FACING, 2, -1, 2);
            int[] under = corium(level, center.offset(-4, -1, -4), center.offset(4, 0, 4));
            int[] trench = corium(level, new BlockPos(TRENCH_X - 1, G, Z0 - 3), new BlockPos(TRENCH_X, G + GROUND,
                    Z0 + 7));
            int ring = 0;
            for (BlockPos at : BlockPos.betweenClosed(center.offset(-4, 0, -4), center.offset(4, 0, 4))) {
                boolean outside = Math.abs(at.getX() - center.getX()) > 2 || Math.abs(at.getZ() - center.getZ()) > 2;
                if (outside && id(level.getBlockState(at)).startsWith("hbm:") && id(level.getBlockState(at))
                        .contains("corium")) {
                    ring++;
                }
            }
            int total = under[0] + under[1] + under[2];
            verdict("repandu", total >= 38 && ring >= 10, "sous le reacteur : " + coriumText(under) + " ; dans la"
                    + " tranchee : " + coriumText(trench) + " ; " + ring + " case(s) au-dela du socle");
            view(player, -7.5d, 6.5d, -6.0d, 0.5d, 0.0d, 2.5d);
        }));
        ShotHarness.SHOTS.add(server("g_etale_haut", 30, player -> view(player, -3.5d, 9.0d, -5.5d, 0.5d, -0.5d,
                2.5d)));
        ShotHarness.SHOTS.add(server("g_tranchee", 30, player -> view(player, -6.8d, 1.8d, -1.5d, -3.6d, -1.6d,
                2.5d)));
        // NTM fait figer son corium : on attend une minute
        ShotHarness.SHOTS.add(client("c_fige", 20, () -> {
            long end = Minecraft.getInstance().level.getGameTime() + 1200L;
            ShotHarness.until = () -> Minecraft.getInstance().level.getGameTime() >= end;
        }));
        ShotHarness.SHOTS.add(server("g_fige", 30, player -> {
            ServerLevel level = (ServerLevel) player.level();
            BlockPos center = Epr.toWorld(O, EPR_FACING, 2, -1, 2);
            int[] under = corium(level, center.offset(-4, -1, -4), center.offset(4, 0, 4));
            int[] trench = corium(level, new BlockPos(TRENCH_X - 1, G, Z0 - 3), new BlockPos(TRENCH_X, G + GROUND,
                    Z0 + 7));
            note("fige", "apres une minute, sous le reacteur : " + coriumText(under) + " ; dans la tranchee : "
                    + coriumText(trench));
            view(player, -6.8d, 1.8d, -1.5d, -3.6d, -1.6d, 2.5d);
        }));
        // La coulee finit : un filet a 290 s
        ShotHarness.SHOTS.add(server("c_mince", 60, player -> set(serverReactor(), "vesselSeconds", 290.0d)));
        ShotHarness.SHOTS.add(server("g_mince", 0, player -> view(player, 0.5d, 2.05d, -2.4d, 0.5d, 1.95d, 2.5d)));
        ShotHarness.SHOTS.add(client("v_mince", 0, () -> {
            EprBlockEntity c = clientReactor();
            verdict("filet", c != null && c.pourShown() > 0.1f && c.pourShown() < 0.4f, c == null ? "rien"
                    : String.format(Locale.ROOT, "debit vu du client %.2f a %.0f s", c.pourShown(), serverVessel));
        }));
        // Le recuperateur a sec, puis le radier perce
        ShotHarness.SHOTS.add(server("c_sec", 40, player -> {
            EprBlockEntity r = serverReactor();
            // plus d'eau alimentaire : elle remplirait la bache de l'enceinte
            feeding = false;
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), 0);
            set(r.core(), "irwst", 0.0d);
            set(r.core(), "erosion", 0.995d);
            note("a sec", "bache videe, radier presque ronge");
        }, () -> "PERCEE".equals(serverMelt)));
        ShotHarness.SHOTS.add(server("g_percee", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            BlockPos center = Epr.toWorld(O, EPR_FACING, 2, -1, 2);
            int[] deep = corium(level, center.offset(-1, -4, -1), center.offset(1, -2, 1));
            int[] plume = corium(level, center.offset(0, -12, 0), center.offset(0, -5, 0));
            verdict("percee", deep[1] + deep[2] >= 10, "de 3 a 5 blocs sous le socle : " + coriumText(deep)
                    + " ; sous eux, le coeur qui s'enfonce : " + coriumText(plume));
            view(player, -6.8d, 1.8d, -1.5d, -3.6d, -1.6d, 2.5d);
        }));
        ShotHarness.SHOTS.add(server("g_fumee", 40, player -> view(player, -9.0d, 9.0d, -11.0d, 0.5d, 4.0d,
                2.5d)));
        ShotHarness.SHOTS.add(client("fin", 0, () -> LOG.info("dohy-shots: VERDICTS {}", VERDICTS)));
    }
}
