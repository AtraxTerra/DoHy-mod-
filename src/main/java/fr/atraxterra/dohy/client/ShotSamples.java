package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.epr.DoHyEpr;
import fr.atraxterra.dohy.nuclear.epr.EprBlock;
import fr.atraxterra.dohy.nuclear.epr.EprBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
import fr.atraxterra.dohy.nuclear.epr.EprMenu;
import fr.atraxterra.dohy.nuclear.epr.EprRods;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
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
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.slf4j.Logger;

/** Temporaire : le nouveau modele de l'EPR et ses grappes animees (2026-12-10). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6400;
    private static final int Z0 = 6400;
    private static final int G = -60;
    private static final BlockPos O = new BlockPos(X0, G, Z0);
    private static final Direction EPR_FACING = Direction.NORTH;

    private static final List<String> VERDICTS = new ArrayList<>();
    private static volatile long serverTicks;
    private static volatile boolean feeding;
    private static volatile Sampler sampler;
    private static volatile boolean warmed;
    /** Les grappes du serveur, copiees a chaque tick du serveur (on ne lit pas son monde d'ailleurs). */
    private static volatile double[] serverRods;
    private static volatile String serverState = "";
    private static boolean hooked;
    /** Une grappe d'arret et une de pilotage, pour suivre les deux familles. */
    private static int stopRod = -1;
    private static int pilotRod = -1;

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

    /** Une capture dont l'action se fait cote client, a l'ouverture. */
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
                X0 + ex, G + ey - 1.62d, Z0 + ez, yaw, pitch));
    }

    private static void clear(ServerLevel level, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = G; y < G + 22; y++) {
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

    // -- L'EPR ------------------------------------------------------------------------------------

    /** Le reacteur cote serveur : a n'appeler que sur le fil du serveur. */
    private static EprBlockEntity serverReactor() {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        return server == null ? null : server.overworld().getBlockEntity(O) instanceof EprBlockEntity r ? r : null;
    }

    private static double serverRod(int k) {
        double[] rods = serverRods;
        return rods == null ? -9.0d : rods[k];
    }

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

    private static void warm(EprBlockEntity r, int ticks) {
        for (int i = 0; i < ticks; i++) {
            feed(r);
            r.serverTick();
        }
    }

    /** L'ecart le plus grand entre les grappes vues du client et celles du serveur. */
    private static double gap() {
        EprBlockEntity c = clientReactor();
        double[] rods = serverRods;
        if (rods == null || c == null || !c.rodsKnown()) {
            return 9.0d;
        }
        double time = Minecraft.getInstance().level.getGameTime();
        double worst = 0.0d;
        for (int k = 0; k < EprRods.COUNT; k++) {
            worst = Math.max(worst, Math.abs(c.rodShown(k, time) - rods[k]));
        }
        return worst;
    }

    /** A n'appeler que sur le fil du client. */
    private static String rods() {
        EprBlockEntity c = clientReactor();
        if (serverRods == null || c == null) {
            return "pas de reacteur";
        }
        double time = Minecraft.getInstance().level.getGameTime();
        return String.format(Locale.ROOT, "arret %.3f (client %.3f), pilotage %.3f (client %.3f), %s",
                serverRod(stopRod), c.rodShown(stopRod, time), serverRod(pilotRod), c.rodShown(pilotRod, time),
                serverState);
    }

    /** Sur le fil du serveur. */
    private static String serverRods(EprBlockEntity r) {
        return String.format(Locale.ROOT, "arret %.3f, pilotage %.3f, %s, n=%.3f", r.core().rod(stopRod),
                r.core().rod(pilotRod), r.core().mode(), r.core().power());
    }

    /** Ce que le client montre d'une grappe d'arret pendant une chute, tick par tick. */
    private static final class Sampler {
        final String name;
        int ticks;
        int middle;
        double worst;
        double first = -1.0d;
        double last;
        final Set<Long> distinct = new HashSet<>();

        Sampler(String name) {
            this.name = name;
        }

        void sample() {
            EprBlockEntity c = clientReactor();
            if (serverRods == null || c == null || !c.rodsKnown()) {
                return;
            }
            ticks++;
            double shown = c.rodShown(stopRod, Minecraft.getInstance().level.getGameTime());
            if (first < 0.0d) {
                first = shown;
            }
            last = shown;
            if (shown > 0.15d && shown < 0.85d) {
                middle++;
            }
            distinct.add(Math.round(shown * 1000.0d));
            worst = Math.max(worst, Math.abs(shown - serverRod(stopRod)));
        }

        String report() {
            return String.format(Locale.ROOT, "%s : %d ticks, de %.3f a %.3f, %d ticks a mi-course, %d valeurs "
                    + "differentes, ecart au serveur %.3f au plus", name, ticks, first, last, middle, distinct.size(),
                    worst);
        }
    }

    static void onServerTick(ServerTickEvent.Post event) {
        serverTicks++;
        if (event.getServer().overworld().getBlockEntity(O) instanceof EprBlockEntity r) {
            if (feeding) {
                feed(r);
            }
            double[] rods = new double[EprRods.COUNT];
            for (int k = 0; k < rods.length; k++) {
                rods[k] = r.core().rod(k);
            }
            serverRods = rods;
            serverState = String.format(Locale.ROOT, "%s, n=%.3f", r.core().mode(), r.core().power());
        }
    }

    static void onClientTick(ClientTickEvent.Post event) {
        Sampler s = sampler;
        if (s != null) {
            s.sample();
        }
    }

    private static void hook() {
        if (!hooked) {
            hooked = true;
            NeoForge.EVENT_BUS.addListener(ShotSamples::onServerTick);
            NeoForge.EVENT_BUS.addListener(ShotSamples::onClientTick);
        }
        for (int k = 0; k < EprRods.COUNT; k++) {
            if (EprRods.pilot(k) && pilotRod < 0) {
                pilotRod = k;
            } else if (!EprRods.pilot(k) && stopRod < 0) {
                stopRod = k;
            }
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
            option("fov", 55);
            option("fovEffectScale", 0.0d);
            mouseAway();
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
            view(player, -10.0d, 12.0d, -14.0d, 0.5d, 7.5d, 2.5d);
        }));
        ShotHarness.SHOTS.add(server("c_chantier", 120, player -> {
            ServerLevel level = (ServerLevel) player.level();
            clear(level, X0 - 20, X0 + 20, Z0 - 20, Z0 + 20);
            level.setBlock(O, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, EPR_FACING),
                    Block.UPDATE_ALL);
            EprBlockEntity r = serverReactor();
            int loaded = fill(r, EprCore.CORE);
            r.setItem(EprBlockEntity.SLOT_BORON, new ItemStack(item("hbm:powder_boron"), 40));
            warm(r, 200);
            feeding = true;
            verdict("pose", loaded == EprCore.CORE && r.core().rodsIn(), loaded + " assemblages, grappes en bas "
                    + r.core().rodsIn() + ", grappe d'arret " + stopRod + ", de pilotage " + pilotRod);
            view(player, -10.0d, 12.0d, -14.0d, 0.5d, 7.5d, 2.5d);
        }));
        // Le nouveau modele : le socle carre, les couleurs de NTM NEXT
        ShotHarness.SHOTS.add(server("g_ensemble", 60, player -> view(player, -10.0d, 12.0d, -14.0d, 0.5d, 7.5d,
                2.5d)));
        ShotHarness.SHOTS.add(server("g_socle", 60, player -> view(player, -4.6d, 4.2d, -5.4d, 0.5d, 1.0d, 2.5d)));
        ShotHarness.SHOTS.add(server("g_dos", 60, player -> view(player, 11.0d, 10.0d, 15.0d, 0.5d, 7.5d, 2.5d)));
        // Les grappes, toutes en bas : leurs bouts de couleur posent sur les bouchons
        ShotHarness.SHOTS.add(server("c_couvercle", 40, player -> view(player, -2.4d, 17.4d, -1.4d, 0.5d, 14.6d,
                2.5d)));
        ShotHarness.SHOTS.add(client("g_arret", 20, () -> {
            EprBlockEntity c = clientReactor();
            double gap = gap();
            verdict("paquets", c != null && c.rodsKnown() && gap < 0.006d, "le client connait les grappes "
                    + (c != null && c.rodsKnown()) + ", ecart au serveur " + String.format(Locale.ROOT, "%.4f", gap)
                    + " ; " + rods());
        }));
        // Le demarrage : les grappes d'arret sortent d'abord (50 s pour toute la course)
        ShotHarness.SHOTS.add(server("c_demarrage", 20, player -> {
            EprBlockEntity r = serverReactor();
            r.button(EprMenu.BUTTON_TOGGLE, player);
            int waited = 0;
            while (r.core().rod(stopRod) > 0.98d && waited < 8000) {
                warm(r, 1);
                waited++;
            }
            note("demarrage", "les grappes d'arret bougent apres " + waited + " ticks hors du monde ; "
                    + r.core().mode());
        }, () -> serverRods != null && serverRod(stopRod) < 0.5d && serverRod(stopRod) >= 0.0d));
        ShotHarness.SHOTS.add(client("g_montee", 0, () -> {
            double gap = gap();
            verdict("montee", gap < 0.03d, String.format(Locale.ROOT, "ecart au serveur %.4f ; ", gap) + rods());
        }));
        // La montee en puissance, hors du monde : les grappes de pilotage entrent dans leur bande
        ShotHarness.SHOTS.add(server("c_marche", 20, player -> {
            EprBlockEntity r = serverReactor();
            int ticks = 0;
            while ((r.core().rod(stopRod) > 0.001d || r.core().rod(pilotRod) > 0.6d) && ticks < 24000) {
                warm(r, 1);
                ticks++;
            }
            note("marche", ticks + " ticks hors du monde ; " + serverRods(r));
            warmed = true;
        }, () -> warmed && gap() < 0.01d));
        ShotHarness.SHOTS.add(client("g_marche", 0, () -> {
            double gap = gap();
            verdict("marche", gap < 0.03d, String.format(Locale.ROOT, "ecart au serveur %.4f ; ", gap) + rods());
        }));
        ShotHarness.SHOTS.add(server("c_vue_haute", 30, player -> view(player, -1.5d, 22.0d, -1.0d, 0.5d, 14.6d,
                2.5d)));
        ShotHarness.SHOTS.add(client("g_marche_dessus", 0, () -> note("marche, dessus", rods())));
        ShotHarness.SHOTS.add(server("c_retour", 30, player -> view(player, -2.4d, 17.4d, -1.4d, 0.5d, 14.6d,
                2.5d)));
        // L'arret d'urgence : tout tombe en deux secondes ; la capture se prend en pleine chute
        ShotHarness.SHOTS.add(server("g_chute", -18, player -> {
            sampler = new Sampler("chute");
            serverReactor().button(EprMenu.BUTTON_SCRAM, player);
        }));
        ShotHarness.SHOTS.add(client("g_apres", 40, () -> note("apres la chute", rods())));
        ShotHarness.SHOTS.add(client("fin", 0, () -> {
            Sampler s = sampler;
            sampler = null;
            verdict("chute", s != null && s.middle >= 8 && s.distinct.size() >= 15 && s.worst < 0.2d
                    && s.last > 0.99d, s == null ? "rien" : s.report());
            double gap = gap();
            verdict("apres", gap < 0.006d, String.format(Locale.ROOT, "ecart au serveur %.4f ; ", gap) + rods());
            LOG.info("dohy-shots: VERDICTS {}", VERDICTS);
        }));
    }
}
