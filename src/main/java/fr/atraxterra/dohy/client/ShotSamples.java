package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.shell.Nav;
import fr.atraxterra.dohy.client.ui.shell.Shell;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.faction.FactionApi;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.job.JobsController;
import fr.atraxterra.dohy.palamod.PalaItems;
import fr.atraxterra.dohy.ui.menu.HubController;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

/** Temporaire : la barre laterale en rubriques, page par page, et des clics dans la barre. */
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

    /** Attend l'ecran de la vue {@code expected}, souris garee dans un coin. */
    private static void await(String expected) {
        int[] parked = {0};
        ShotHarness.until = () -> {
            var screen = Minecraft.getInstance().gui.screen();
            if (screen instanceof UiScreen ui && ui.viewId() != null && ui.viewId().getPath().equals(expected)) {
                cursor(4, 4);
                if (++parked[0] == 12) {
                    LOG.info("dohy-shots: ECRAN {} ({}) nation={} pastilles contrats={} pass={} hdv={} kits={}",
                            expected, screen.getClass().getSimpleName(), Nav.flag("nation"), Nav.badge("contrats"),
                            Nav.badge("pass"), Nav.badge("hdv"), Nav.badge("kits"));
                }
                return parked[0] >= 12;
            }
            return false;
        };
    }

    /** Une page ouverte par le serveur, comme la barre laterale la demande (verbe nav). */
    private static ShotHarness.Shot page(String name, String target, String expected) {
        ShotHarness.Shot base = server(name, 10, player -> HubController.openTarget(player, target));
        return new ShotHarness.Shot(name, () -> {
            base.screen().get();
            await(expected);
            return null;
        });
    }

    private static ShotHarness.Shot opened(String name, String expected, Consumer<ServerPlayer> action) {
        ShotHarness.Shot base = server(name, 10, action);
        return new ShotHarness.Shot(name, () -> {
            base.screen().get();
            await(expected);
            return null;
        });
    }

    /** Un clic dans la coque de l'ecran ouvert, en unites de la coque, puis l'ecran qu'il ouvre. */
    private static ShotHarness.Shot click(String name, float x, float y, String expected) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = 10;
            var screen = Minecraft.getInstance().gui.screen();
            try {
                var field = screen.getClass().getDeclaredField("shell");
                field.setAccessible(true);
                Shell shell = (Shell) field.get(screen);
                boolean hit = shell.click(x, y);
                LOG.info("dohy-shots: CLIC ({}, {}) sur {} : {}", x, y, ((UiScreen) screen).viewId(), hit);
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC clic " + name, t);
            }
            await(expected);
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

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

    static void register() {
        ShotHarness.SHOTS.add(server("m00_joueur", 40, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            command(player, "gamemode survival @a");
            Economy.set(player, 1_254_300L);
            JobApi.grantLevels(player, Job.MINER, 12);
            JobApi.grantLevels(player, Job.FARMER, 4);
            player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.WHEAT, 64));
            player.getInventory().add(new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
            LOG.info("dohy-shots: JOUEUR solde {}", Economy.balance(player));
        }));
        // Sans nation : la rubrique Nation n'a que « Ma nation » et le concours.
        ShotHarness.SHOTS.add(page("m01_accueil", "hub", "hub"));
        ShotHarness.SHOTS.add(page("m02_acheter", "shop", "shop"));
        ShotHarness.SHOTS.add(page("m03_vendre", "sell", "sell"));
        ShotHarness.SHOTS.add(page("m04_hdv", "market", "auction"));
        ShotHarness.SHOTS.add(page("m05_banque", "bank", "bank"));
        ShotHarness.SHOTS.add(page("m06_contrats", "contracts", "contracts"));
        ShotHarness.SHOTS.add(page("m07_collections", "collections", "collections"));
        ShotHarness.SHOTS.add(page("m08_succes", "achievements", "achievements"));
        ShotHarness.SHOTS.add(page("m09_metiers", "jobs", "jobs"));
        ShotHarness.SHOTS.add(opened("m10_metier_mineur", "jobs",
                player -> JobsController.openDetail(player, Job.MINER)));
        ShotHarness.SHOTS.add(page("m11_grade", "grades", "grades"));
        ShotHarness.SHOTS.add(page("m12_trixium", "trixium", "trixium"));
        ShotHarness.SHOTS.add(page("m13_ma_nation", "faction", "faction_edit"));
        ShotHarness.SHOTS.add(page("m14_encyclopedie", "encyclopedia", "encyclopedie"));
        // Une page de nation demandee sans nation : le serveur renvoie a la fondation.
        ShotHarness.SHOTS.add(page("m15_territoire_sans", "faction_claims", "faction_edit"));
        // Avec une nation : ses neuf pages dans la barre, plus de rangee d'onglets.
        ShotHarness.SHOTS.add(opened("m20_nation", "faction", player -> {
            player.getInventory().add(new ItemStack(PalaItems.PALADIUM_INGOT.get(), 64));
            player.getInventory().add(new ItemStack(PalaItems.PALADIUM_INGOT.get(), 64));
            LOG.info("dohy-shots: NATION refus = {}", FactionApi.create(player, "Testeurs", "", List.of(), 3));
            HubController.openTarget(player, "faction");
        }));
        // Rubrique Nation ouverte (membre) : Vue d'ensemble a 114.8, une page tous les 10.4.
        ShotHarness.SHOTS.add(click("m21_clic_territoire", 50.0f, 130.4f, "faction_claims"));
        ShotHarness.SHOTS.add(click("m22_clic_technologies", 50.0f, 161.6f, "faction_tree"));
        ShotHarness.SHOTS.add(click("m23_clic_trixium", 50.0f, 213.6f, "trixium"));
        // Une rubrique fermee : Commerce (42.7) ouvre sa premiere page.
        ShotHarness.SHOTS.add(click("m24_clic_commerce", 50.0f, 49.0f, "shop"));
        // Rubrique Commerce ouverte : Acheter a 56.0 ; l'hotel des ventes a 87.2.
        ShotHarness.SHOTS.add(click("m25_clic_hdv", 50.0f, 92.4f, "auction"));
        // Objectifs, sous les six pages du commerce (122.5).
        ShotHarness.SHOTS.add(click("m26_clic_objectifs", 50.0f, 129.0f, "contracts"));
        ShotHarness.SHOTS.add(page("m27_guerre", "faction_diplomacy", "faction_diplomacy"));
        ShotHarness.SHOTS.add(page("m28_economie", "faction_bank", "faction_bank"));
        ShotHarness.SHOTS.add(click("m29_clic_accueil", 50.0f, 34.0f, "hub"));
    }
}
