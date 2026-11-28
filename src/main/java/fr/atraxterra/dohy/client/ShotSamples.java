package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.agri.Climate;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.screen.MenuScreen;
import fr.atraxterra.dohy.client.yggdrasil.MasteryScreen;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.palamod.botanist.BotanistLab;
import fr.atraxterra.dohy.palamod.yggdrasil.Crystal;
import fr.atraxterra.dohy.palamod.yggdrasil.Mastery;
import fr.atraxterra.dohy.palamod.yggdrasil.MasteryView;
import fr.atraxterra.dohy.palamod.yggdrasil.PalaYggdrasil;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.SpawnApi;
import fr.atraxterra.dohy.spawn.SpawnDaily;
import fr.atraxterra.dohy.ui.menu.HubController;
import fr.atraxterra.dohy.ui.view.UiNet;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Temporaire : Yggdrasil (le Grand cristal et les ateliers au spawn, l'arbre, le HUD du cristal). */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int FLOOR = 200;
    private static final BlockPos CRYSTAL = new BlockPos(22, FLOOR + 1, 22);
    private static final BlockPos SEAT = new BlockPos(16, FLOOR + 1, 17);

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
                }
            });
            return null;
        });
    }

    /** Un ecran ouvert par le serveur ; la souris va ou on le dit (maquette), une fois l'ecran ouvert. */
    private static ShotHarness.Shot serverMenu(String name, int extra, Class<?> screen, double designX, double designY,
                                               Consumer<ServerPlayer> action) {
        ShotHarness.Shot base = server(name, extra, action);
        return new ShotHarness.Shot(name, () -> {
            net.minecraft.client.gui.screens.Screen opened = base.screen().get();
            int[] parked = {0};
            ShotHarness.until = () -> {
                if (screen.isInstance(Minecraft.getInstance().gui.screen())) {
                    design(designX, designY);
                    return ++parked[0] >= 20;
                }
                return false;
            };
            return opened;
        });
    }

    private static ShotHarness.Shot client(String name, int extra, Runnable action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                action.run();
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
            }
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static void as(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    private static void look(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        command(player, String.format(Locale.ROOT, "execute in dohy:spawn run tp @a %.2f %.2f %.2f %.1f %.1f", x, y,
                z, yaw, pitch));
    }

    /** Place la souris, en pixels de la fenetre. */
    private static void cursor(double x, double y) {
        var handler = Minecraft.getInstance().mouseHandler;
        try {
            var xpos = handler.getClass().getDeclaredField("xpos");
            var ypos = handler.getClass().getDeclaredField("ypos");
            xpos.setAccessible(true);
            ypos.setAccessible(true);
            xpos.setDouble(handler, x);
            ypos.setDouble(handler, y);
        } catch (ReflectiveOperationException e) {
            LOG.warn("dohy-shots: souris non deplacee", e);
        }
    }

    /** La souris sur un point de la maquette de l'ecran ouvert (echelle et origine lues dans l'ecran). */
    private static void design(double designX, double designY) {
        if (!(Minecraft.getInstance().gui.screen() instanceof UiScreen screen)) {
            cursor(designX, designY);
            return;
        }
        try {
            float scale = field(UiScreen.class, "scale").getFloat(screen);
            float originX = field(UiScreen.class, "originX").getFloat(screen);
            float originY = field(UiScreen.class, "originY").getFloat(screen);
            int gui = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
            cursor((originX + designX * scale) * gui, (originY + designY * scale) * gui);
        } catch (ReflectiveOperationException e) {
            LOG.warn("dohy-shots: maquette illisible", e);
        }
    }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static MasteryScreen mastery() {
        return Minecraft.getInstance().gui.screen() instanceof MasteryScreen screen ? screen : null;
    }

    /** Choisit un noeud de l'ecran ouvert ({@code null} : le coeur), et regle la toile. */
    private static void select(String node, float zoom, float offsetX, float offsetY) {
        MasteryScreen screen = mastery();
        if (screen == null) {
            LOG.warn("dohy-shots: pas d'ecran des maitrises");
            return;
        }
        try {
            field(MasteryScreen.class, "selected").set(screen, node);
            if (zoom > 0.0f) {
                field(MasteryScreen.class, "zoom").setFloat(screen, zoom);
                field(MasteryScreen.class, "offsetX").setFloat(screen, offsetX);
                field(MasteryScreen.class, "offsetY").setFloat(screen, offsetY);
            }
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: choix", e);
        }
    }

    /** Ou est un noeud dans la maquette (centre de la toile 190, 187 ; zoom et decalage de l'ecran). */
    private static double[] nodeDesign(int x, int y) {
        MasteryScreen screen = mastery();
        try {
            float zoom = field(MasteryScreen.class, "zoom").getFloat(screen);
            float offsetX = field(MasteryScreen.class, "offsetX").getFloat(screen);
            float offsetY = field(MasteryScreen.class, "offsetY").getFloat(screen);
            return new double[]{12.0d + 178.0d + offsetX + x * zoom, 46.0d + 141.0d + offsetY + y * zoom};
        } catch (ReflectiveOperationException | NullPointerException e) {
            LOG.error("dohy-shots: noeud", e);
            return new double[]{4.0d, 4.0d};
        }
    }

    /** Le bouton du bas de la fiche, maintenu depuis {@code seconds} secondes. */
    private static void hold(String node, double seconds) {
        MasteryScreen screen = mastery();
        try {
            field(MasteryScreen.class, "holding").set(screen, node);
            field(MasteryScreen.class, "holdStart").setDouble(screen,
                    fr.atraxterra.dohy.client.ui.Anim.now() - seconds);
        } catch (ReflectiveOperationException | NullPointerException e) {
            LOG.error("dohy-shots: maintien", e);
        }
    }

    /** Un clic du fond de l'ecran, en unites de la maquette (methode protegee du kit). */
    private static void click(double designX, double designY) {
        MasteryScreen screen = mastery();
        try {
            Method clicked = MasteryScreen.class.getDeclaredMethod("backgroundClicked", double.class, double.class,
                    int.class);
            clicked.setAccessible(true);
            LOG.info("dohy-shots: clic {} {} = {}", designX, designY, clicked.invoke(screen, designX, designY, 0));
        } catch (ReflectiveOperationException | NullPointerException e) {
            LOG.error("dohy-shots: clic", e);
        }
    }

    private static void state(ServerPlayer player, String when) {
        Mastery.State state = Mastery.state(player);
        LOG.info("dohy-shots: {} : gemmes {}, depensees {}, cristal nourri {}, comptees {}, reinit {}, noeuds {}",
                when, state.gems(), state.spent(), state.fed(), state.earned(), state.resets(), state.unlocked());
        LOG.info("dohy-shots: {} : cristal {} ; bonus {}", when, crystal(player), Mastery.summary(player));
    }

    private static String crystal(ServerPlayer player) {
        Crystal.Data data = Crystal.data(player.level().getServer());
        return "phase " + data.phase() + ", charge " + data.charge() + " / " + Crystal.target(player.level().getServer())
                + ", evenement '" + data.event() + "', eveils " + data.today();
    }

    /** Fixe l'etat du cristal (pour ne pas attendre deux minutes de surcharge). */
    private static void setCrystal(ServerPlayer player, int phase, double charge, long millis, String event) {
        MinecraftServer server = player.level().getServer();
        Crystal.Data data = Crystal.data(server);
        server.overworld().setData(PalaYggdrasil.CRYSTAL_DATA.get(), new Crystal.Data(phase, charge,
                millis <= 0L ? 0L : System.currentTimeMillis() + millis, event, data.today(), data.day(),
                data.trickleAt(), data.milestone(), List.of()));
        LOG.info("dohy-shots: cristal fixe : {}", crystal(player));
    }

    private static void useSeat(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        BlockState state = level.getBlockState(SEAT);
        var result = state.useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(SEAT), Direction.WEST,
                SEAT, false));
        LOG.info("dohy-shots: atelier {} : clic = {}, vue ouverte = {}", state.getBlock(), result,
                UiNet.isOpen(player, MasteryView.ID));
    }

    private static void unlock(ServerPlayer player, String node) {
        Mastery.handle(player, new UiNet.Action(MasteryView.ID, "unlock", node, 0));
        LOG.info("dohy-shots: debloquer {} -> {}", node, Mastery.state(player).unlocked().contains(node));
    }

    static void register() {
        ShotHarness.SHOTS.add(server("a0_depart", 40, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            SpawnApi.enter(player);
            ShotHarness.until = () -> !SpawnApi.building() && Minecraft.getInstance().level != null
                    && Minecraft.getInstance().level.dimension() == DoHySpawn.DIMENSION;
        }));
        ShotHarness.SHOTS.add(server("a1_allee", 60, player -> {
            LOG.info("dohy-shots: cristal pose = {}, atelier pose = {}",
                    player.level().getServer().getLevel(DoHySpawn.DIMENSION).getBlockState(CRYSTAL),
                    player.level().getServer().getLevel(DoHySpawn.DIMENSION).getBlockState(SEAT));
            look(player, 4.5, FLOOR + 2.5, 36.5, -126.0f, -12.0f);
        }));
        ShotHarness.SHOTS.add(server("a2_loin", 40, player -> look(player, -2.5, FLOOR + 7.0, 52.5, -140.0f, -6.0f)));
        ShotHarness.SHOTS.add(server("a3_ateliers", 40, player -> look(player, 6.5, FLOOR + 2.6, 22.5, -90.0f, 8.0f)));
        ShotHarness.SHOTS.add(server("a4_atelier_pres", 30, player -> look(player, 12.8, FLOOR + 1.8, 17.5, -90.0f,
                18.0f)));

        // -- L'arbre : des niveaux de metier (les gemmes viennent avec), l'atelier ------------------------
        ShotHarness.SHOTS.add(server("b0_niveaux", 20, player -> {
            state(player, "avant");
            JobApi.grantLevels(player, Job.MINER, 75);
            JobApi.grantLevels(player, Job.FARMER, 40);
            JobApi.grantLevels(player, Job.HUNTER, 20);
            JobApi.grantLevels(player, Job.ALCHEMIST, 12);
            LOG.info("dohy-shots: gemmes dues {}, comptees {}", Mastery.entitled(player), Mastery.refresh(player));
            Mastery.give(player, 40, "capture");
            state(player, "apres les niveaux");
            look(player, 13.5, FLOOR + 1.0, 17.5, -90.0f, 20.0f);
        }));
        ShotHarness.SHOTS.add(serverMenu("b1_arbre", 30, MasteryScreen.class, 4.0d, 4.0d, ShotSamples::useSeat));
        ShotHarness.SHOTS.add(client("b2_noeud", 10, () -> {
            select("mineur_1", -1.0f, 0.0f, 0.0f);
            design(386.0d + 66.0d, 46.0d + 282.0d - 10.0d - 11.0d);
        }));
        ShotHarness.SHOTS.add(client("b3_maintenir", -26, () -> {
            design(386.0d + 66.0d, 46.0d + 282.0d - 10.0d - 11.0d);
            hold("mineur_1", 0.45d);
        }));
        ShotHarness.SHOTS.add(server("b4_debloque", 10, player -> {
            for (String node : List.of("mineur_1", "mineur_2a", "mineur_3a", "mineur_4", "mineur_5", "fermier_1",
                    "fermier_2a")) {
                unlock(player, node);
            }
            unlock(player, "chasseur_2a");
            state(player, "apres les deblocages");
        }));
        ShotHarness.SHOTS.add(client("b5_acquis", 10, () -> {
            select("mineur_5", 0.85f, 0.0f, 185.0f);
            design(4.0d, 4.0d);
        }));
        ShotHarness.SHOTS.add(client("b6_bulle", 10, () -> {
            select("fermier_3a", 0.55f, -90.0f, 0.0f);
            double[] at = nodeDesign(178, -48);
            design(at[0], at[1]);
        }));
        ShotHarness.SHOTS.add(client("b7_prerequis", 10, () -> {
            select("chasseur_3a", 0.6f, 0.0f, -95.0f);
            design(4.0d, 4.0d);
        }));
        ShotHarness.SHOTS.add(client("b8_coeur", 10, () -> {
            select(null, 0.0f, 0.0f, 0.0f);
            click(12.0d + 8.0d + 10.0d, 46.0d + 8.0d + 5.0d);
            design(4.0d, 4.0d);
        }));
        ShotHarness.SHOTS.add(client("b9_reinit", 10, () -> {
            click(386.0d + 60.0d, 46.0d + 282.0d - 10.0d - 11.0d);
            design(4.0d, 4.0d);
        }));
        ShotHarness.SHOTS.add(server("c0_reinit_faite", 10, player -> {
            Mastery.handle(player, new UiNet.Action(MasteryView.ID, "reset", "", 0));
            state(player, "apres la reinitialisation");
            // On repart avec deux voies pour la suite (bonus du botaniste et du mineur).
            for (String node : List.of("mineur_1", "mineur_2a", "mineur_3a", "mineur_4", "mineur_5", "fermier_1",
                    "fermier_2a")) {
                unlock(player, node);
            }
            state(player, "apres les nouveaux deblocages");
        }));
        ShotHarness.SHOTS.add(client("c1_ferme_atelier", -28, () -> Minecraft.getInstance().gui.setScreen(null)));
        ShotHarness.SHOTS.add(server("c2_atelier_libere", 30, player -> LOG.info("dohy-shots: atelier libre = {}",
                !(player.level().getBlockEntity(SEAT) instanceof
                        fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilSeatBlockEntity seat) || !seat.inUse())));
        ShotHarness.SHOTS.add(serverMenu("c3_lecture_seule", 30, MasteryScreen.class, 4.0d, 4.0d,
                player -> as(player, "maitrises")));
        ShotHarness.SHOTS.add(server("c4_lecture_refus", 10, player -> {
            Mastery.handle(player, new UiNet.Action(MasteryView.ID, "unlock", "fermier_2b", 0));
            LOG.info("dohy-shots: lecture seule, fermier_2b debloque = {}",
                    Mastery.state(player).unlocked().contains("fermier_2b"));
        }));
        ShotHarness.SHOTS.add(client("c5_ferme", 10, () -> Minecraft.getInstance().gui.setScreen(null)));

        // -- Le cristal ------------------------------------------------------------------------------
        ShotHarness.SHOTS.add(server("d0_charge", 40, player -> {
            setCrystal(player, Crystal.CHARGING, 20.0d, 0L, "");
            look(player, 8.5, FLOOR + 2.0, 30.5, -120.0f, -14.0f);
        }));
        ShotHarness.SHOTS.add(server("d1_surcharge", 40, player -> {
            setCrystal(player, Crystal.OVERCHARGE, 50.0d, 110_000L, "");
            command(player, "maitrises admin cristal etat");
        }));
        ShotHarness.SHOTS.add(server("d2_eveil", 20, player -> {
            setCrystal(player, Crystal.OVERCHARGE, 50.0d, 500L, "");
        }));
        ShotHarness.SHOTS.add(server("d3_eveil_etat", 10, player -> state(player, "apres l'eveil")));
        // Les effets : le Souffle des metiers (XP), la Floraison (pousse et mutation), la pluie (gemmes).
        ShotHarness.SHOTS.add(server("d4_souffle", 20, player -> {
            setCrystal(player, Crystal.ACTIVE, 0.0d, 20L * 60_000L, "souffle");
        }));
        ShotHarness.SHOTS.add(server("d5_effets", 20, player -> {
            long before = JobApi.xp(player, Job.MINER);
            JobApi.grant(player, Job.MINER, 1000L);
            long gained = JobApi.xp(player, Job.MINER) - before;
            LOG.info("dohy-shots: souffle : 1000 XP de Mineur donnent {} (maitrise +{} %, souffle x{})", gained,
                    Math.round(Mastery.jobXp(player, Job.MINER) * 100), Crystal.jobXpMultiplier());
            LOG.info("dohy-shots: recompense du jour 0 = {}, pousse {} = {}, mutation {}", SpawnDaily.amount(player, 0),
                    Climate.values()[0], BotanistLab.growth(player, Climate.values()[0]),
                    BotanistLab.mutationBonus(player, Climate.values()[0]));
            setCrystal(player, Crystal.ACTIVE, 0.0d, 20L * 60_000L, "floraison");
        }));
        ShotHarness.SHOTS.add(server("d6_floraison", 20, player -> LOG.info(
                "dohy-shots: floraison : pousse {} = {}, mutation {}", Climate.values()[0],
                BotanistLab.growth(player, Climate.values()[0]), BotanistLab.mutationBonus(player, Climate.values()[0]))));
        ShotHarness.SHOTS.add(server("d7_pluie", 40, player -> {
            int before = Mastery.state(player).gems();
            setCrystal(player, Crystal.ACTIVE, 0.0d, 20L * 60_000L, "pluie");
            LOG.info("dohy-shots: pluie lancee, gemmes avant {}", before);
        }));
        ShotHarness.SHOTS.add(server("d8_pluie_gemmes", 10, player -> state(player, "apres la pluie")));
        ShotHarness.SHOTS.add(server("d9_repos", 40, player -> setCrystal(player, Crystal.COOLDOWN, 3.0d,
                30L * 60_000L, "")));
        ShotHarness.SHOTS.add(server("e0_nuit", 40, player -> {
            command(player, "time set midnight");
            setCrystal(player, Crystal.CHARGING, 35.0d, 0L, "");
            look(player, -2.5, FLOOR + 7.0, 52.5, -140.0f, -6.0f);
        }));
        ShotHarness.SHOTS.add(serverMenu("e1_accueil", 40, MenuScreen.class, 4.0d, 4.0d, player -> {
            command(player, "time set noon");
            HubController.INSTANCE.open(player);
        }));
        ShotHarness.SHOTS.add(client("e2_fin", 10, () -> Minecraft.getInstance().gui.setScreen(null)));
    }
}
