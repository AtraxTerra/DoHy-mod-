package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.DoHyAttachments;
import fr.atraxterra.dohy.client.atlas.AtlasScreen;
import fr.atraxterra.dohy.client.ui.screen.MenuScreen;
import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.earth.EarthData;
import fr.atraxterra.dohy.earth.explore.ExploreConfig;
import fr.atraxterra.dohy.earth.explore.ExploreData;
import fr.atraxterra.dohy.earth.explore.ExploreMenu;
import fr.atraxterra.dohy.earth.explore.Exploration;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.ui.menu.ContractsController;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Temporaire : les contrats d'exploration et le carnet de voyage, sur la grille de la Terre. */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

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

    /** Un menu ouvert par le serveur ; la capture attend l'ecran, puis defile de {@code scroll}. */
    private static ShotHarness.Shot serverMenu(String name, int extra, double scroll, Consumer<ServerPlayer> action) {
        ShotHarness.Shot base = server(name, extra, action);
        return new ShotHarness.Shot(name, () -> {
            net.minecraft.client.gui.screens.Screen opened = base.screen().get();
            int[] parked = {0};
            ShotHarness.until = () -> {
                if (Minecraft.getInstance().gui.screen() instanceof MenuScreen) {
                    cursor(4, 4);
                    if (++parked[0] == 3 && scroll != 0) {
                        scroll(scroll);
                    }
                    return parked[0] >= 10;
                }
                return false;
            };
            return opened;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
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

    private static void scroll(double amount) {
        try {
            var screen = Minecraft.getInstance().gui.screen();
            var field = screen.getClass().getDeclaredField("content");
            field.setAccessible(true);
            Object content = field.get(screen);
            var method = content.getClass().getMethod("mouseScrolled", double.class, double.class, double.class);
            method.setAccessible(true);
            method.invoke(content, 0.0, 0.0, amount);
        } catch (Throwable t) {
            LOG.error("dohy-shots: ECHEC defilement", t);
        }
    }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    /** Sur le sol d'un monde plat, le regard tourne vers ce point. */
    private static void teleport(ServerPlayer player, int x, int z, double lookX, double lookZ) {
        ServerLevel world = player.level().getServer().overworld();
        world.getChunk(x >> 4, z >> 4);
        int y = world.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        float yaw = (float) Math.toDegrees(Math.atan2(-(lookX - x), lookZ - z));
        player.teleport(new TeleportTransition(world, new Vec3(x + 0.5d, y, z + 0.5d), Vec3.ZERO, yaw, 0.0f,
                TeleportTransition.DO_NOTHING));
        Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().player != null) {
                Minecraft.getInstance().player.setYRot(yaw);
                Minecraft.getInstance().player.setXRot(0.0f);
            }
        });
        LOG.info("dohy-shots: au point {} {} {} (pays {})", x, y, z, country(x, z));
    }

    private static String country(int x, int z) {
        EarthData earth = EarthData.get();
        EarthData.Country country = earth == null ? null : earth.countryAt(x, z);
        return country == null ? "aucun" : country.name();
    }

    private static ExploreData data(ServerPlayer player) {
        return Exploration.data(player);
    }

    private static void state(ServerPlayer player, String when) {
        ExploreData data = data(player);
        StringBuilder list = new StringBuilder();
        for (ExploreData.Destination destination : data.destinations()) {
            ExploreConfig.Placed placed = ExploreConfig.placed(destination.place());
            list.append(destination.place()).append(' ').append(destination.band()).append(' ')
                    .append(destination.distance()).append(" blocs, base ").append(destination.money())
                    .append(", paie ").append(Exploration.reward(player, destination, !data.visited(destination.place())))
                    .append(placed == null ? "" : " en " + placed.x() + " " + placed.z())
                    .append(destination.y() == ExploreData.UNKNOWN ? "" : " y " + destination.y())
                    .append(destination.done() ? " ATTEINTE" : "").append(" ; ");
        }
        LOG.info("dohy-shots: {} : jour {} (aujourd'hui {}), [{}], change {}, carnet {} (paye jusqu'a {}), "
                        + "reste {}, solde {}, XP globale {}", when, data.day(), ContractApi.today(), list,
                data.changed(), data.visitedCount(), data.paid(), Exploration.remaining(player),
                Economy.balance(player), ContractApi.data(player).globalXp());
    }

    private static ExploreConfig.Placed destination(ServerPlayer player, int index) {
        return ExploreConfig.placed(data(player).destinations().get(index).place());
    }

    private static void setDay(ServerPlayer player, long day) {
        try {
            field(ExploreData.class, "day").setLong(data(player), day);
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: jour", e);
        }
    }

    private static void visit(ServerPlayer player, ExploreConfig.Placed placed) {
        try {
            Method visit = Exploration.class.getDeclaredMethod("visit", ServerPlayer.class, ExploreData.class,
                    ExploreConfig.Placed.class, boolean.class);
            visit.setAccessible(true);
            visit.invoke(null, player, data(player), placed, true);
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: visite", e);
        }
    }

    static void register() {
        ShotHarness.SHOTS.add(server("e0_depart", 80, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            command(player, "gamemode survival @a");
            ExploreConfig.Config config = ExploreConfig.config();
            LOG.info("dohy-shots: fichier : {} lieux poses sur {} du fichier, {} par jour, rayon {}, {} $/bloc, "
                            + "minimum {}, premiere visite +{}, bandes {}, paliers {}", ExploreConfig.placed().size(),
                    config.places().size(), config.daily(), config.radius(), config.perBlock(), config.minimum(),
                    config.firstVisit(), config.bands(), config.milestones());
            state(player, "a la connexion (tirage depuis le point d'apparition)");
            // Paris : un tirage neuf depuis la, le carnet vide.
            ExploreConfig.Placed paris = ExploreConfig.placed("paris_fra");
            LOG.info("dohy-shots: Paris en {} {}, Mont Blanc {}, ile de Paques {}", paris.x(), paris.z(),
                    ExploreConfig.placed("mont_blanc_fra"), ExploreConfig.placed("ile_de_paques_chl"));
            teleport(player, paris.x() + 20, paris.z() + 10, paris.x(), paris.z() - 400);
            player.setData(DoHyAttachments.EXPLORATION.get(), new ExploreData());
            LOG.info("dohy-shots: tirage depuis Paris : {}", Exploration.refresh(player));
            state(player, "tirage depuis Paris");
            LOG.info("dohy-shots: un second appel ne retire pas : {}", Exploration.refresh(player));
        }));
        ShotHarness.SHOTS.add(server("e1_paris", 40, player -> state(player, "une seconde a Paris")));
        ShotHarness.SHOTS.add(serverMenu("e2_contrats", 30, 0, player -> ContractsController.INSTANCE.open(player)));
        ShotHarness.SHOTS.add(serverMenu("e3_contrats_bas", 30, -400,
                player -> ContractsController.INSTANCE.open(player)));
        ShotHarness.SHOTS.add(client("e4_atlas", 60, () -> Minecraft.getInstance().gui.setScreen(
                new AtlasScreen(6.0d))));
        ShotHarness.SHOTS.add(client("e5_atlas_large", 60, () -> Minecraft.getInstance().gui.setScreen(
                new AtlasScreen(40.0d))));
        ShotHarness.SHOTS.add(server("e6_proche", 60, player -> {
            player.closeContainer();
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            ExploreConfig.Placed near = destination(player, 0);
            ExploreConfig.Placed far = destination(player, 2);
            state(player, "avant la destination proche");
            teleport(player, near.x() + 10, near.z(), far.x(), far.z());
        }));
        ShotHarness.SHOTS.add(server("e7_proche_atteinte", 20, player -> state(player, "destination proche")));
        ShotHarness.SHOTS.add(serverMenu("e8_changer", 30, -400, player -> {
            LOG.info("dohy-shots: changer la destination lointaine : refus = {}",
                    ExploreMenu.act(player, "explore:change:1"));
            LOG.info("dohy-shots: changer encore : refus = {}", ExploreMenu.act(player, "explore:change:2"));
            LOG.info("dohy-shots: changer une destination atteinte : refus = {}",
                    ExploreMenu.act(player, "explore:change:0"));
            LOG.info("dohy-shots: indice faux : refus = {}", ExploreMenu.act(player, "explore:change:7"));
            state(player, "apres le changement");
            ContractsController.INSTANCE.open(player);
        }));
        ShotHarness.SHOTS.add(server("e9_approche", 80, player -> {
            player.closeContainer();
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            ExploreConfig.Placed far = destination(player, 2);
            teleport(player, far.x() - 110, far.z() + 30, far.x(), far.z());
        }));
        ShotHarness.SHOTS.add(server("e10_approche_sol", 40, player -> state(player, "a 110 blocs de l'expedition")));
        ShotHarness.SHOTS.add(server("e11_expedition", 60, player -> {
            ExploreConfig.Placed far = destination(player, 2);
            ExploreConfig.Placed mid = destination(player, 1);
            teleport(player, far.x(), far.z() - 20, mid.x(), mid.z());
        }));
        ShotHarness.SHOTS.add(server("e12_lointaine", 60, player -> {
            state(player, "expedition atteinte");
            ExploreConfig.Placed mid = destination(player, 1);
            teleport(player, mid.x() + 30, mid.z() + 30, mid.x(), mid.z() + 500);
        }));
        ShotHarness.SHOTS.add(server("e13_toutes", 20, player -> state(player, "les trois atteintes")));
        ShotHarness.SHOTS.add(serverMenu("e14_page_finie", 30, -400,
                player -> ContractsController.INSTANCE.open(player)));
        ShotHarness.SHOTS.add(server("e15_palier", 60, player -> {
            player.closeContainer();
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            state(player, "avant le palier");
            int added = 0;
            for (ExploreConfig.Placed placed : ExploreConfig.placed()) {
                if (data(player).visitedCount() >= 10) {
                    break;
                }
                if (!data(player).visited(placed.place().id())) {
                    visit(player, placed);
                    added++;
                }
            }
            LOG.info("dohy-shots: {} lieux ajoutes au carnet", added);
            state(player, "palier de 10 lieux");
        }));
        ShotHarness.SHOTS.add(server("e16_lendemain", 40, player -> {
            setDay(player, ContractApi.today() - 1);
            LOG.info("dohy-shots: lendemain, tirage : {}", Exploration.refresh(player));
            state(player, "lendemain");
            ExploreData data = data(player);
            int fresh = 0;
            for (ExploreData.Destination destination : data.destinations()) {
                if (!data.visited(destination.place())) {
                    fresh++;
                }
            }
            LOG.info("dohy-shots: lendemain : {} destinations jamais visitees sur {}", fresh,
                    data.destinations().size());
        }));
        ShotHarness.SHOTS.add(serverMenu("e17_lendemain_page", 30, -400,
                player -> ContractsController.INSTANCE.open(player)));
    }
}
