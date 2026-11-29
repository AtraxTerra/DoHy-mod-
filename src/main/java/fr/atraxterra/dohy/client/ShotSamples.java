package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.screen.MenuScreen;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.faction.FactionApi;
import fr.atraxterra.dohy.faction.market.WorldMarketMenu;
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

/** Temporaire : le tour des menus avant leur epuration. */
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

    /** Un ecran ouvert par le serveur ; la capture attend l'ecran, puis defile de {@code scroll}. */
    private static ShotHarness.Shot serverScreen(String name, double scroll, Consumer<ServerPlayer> action) {
        ShotHarness.Shot base = server(name, 20, action);
        return new ShotHarness.Shot(name, () -> {
            net.minecraft.client.gui.screens.Screen opened = base.screen().get();
            int[] parked = {0};
            ShotHarness.until = () -> {
                var screen = Minecraft.getInstance().gui.screen();
                if (screen instanceof UiScreen) {
                    cursor(4, 4);
                    if (++parked[0] == 4 && scroll != 0 && screen instanceof MenuScreen) {
                        scroll(scroll);
                    }
                    return parked[0] >= 12;
                }
                return false;
            };
            return opened;
        });
    }

    private static ShotHarness.Shot page(String name, String target, double scroll) {
        return serverScreen(name, scroll, player -> HubController.openTarget(player, target));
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

    private static void scroll(double amount) {
        try {
            var screen = Minecraft.getInstance().gui.screen();
            var field = MenuScreen.class.getDeclaredField("content");
            field.setAccessible(true);
            Object content = field.get(screen);
            var method = content.getClass().getMethod("mouseScrolled", double.class, double.class, double.class);
            method.setAccessible(true);
            method.invoke(content, 0.0, 0.0, amount);
        } catch (Throwable t) {
            LOG.error("dohy-shots: ECHEC defilement", t);
        }
    }

    /** Les pages de la barre laterale, dans son ordre ; les longues aussi defilees. */
    private static final List<String> PAGES = List.of("hub", "shop", "sell", "boutique", "market", "bank", "clicker",
            "pass", "contracts", "jobs", "collections", "museum", "altar", "achievements", "grades", "kits", "upgrades",
            "rpg", "pet", "faction", "trixium", "encyclopedia", "plans");

    static void register() {
        ShotHarness.SHOTS.add(server("m00_joueur", 40, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            command(player, "gamemode survival @a");
            Economy.set(player, 1_254_300L);
            JobApi.grantLevels(player, Job.MINER, 12);
            JobApi.grantLevels(player, Job.FARMER, 4);
            LOG.info("dohy-shots: JOUEUR solde {}", Economy.balance(player));
        }));
        int number = 1;
        for (String target : PAGES) {
            String prefix = String.format(java.util.Locale.ROOT, "m%02d_%s", number++, target);
            ShotHarness.SHOTS.add(page(prefix + "_a", target, 0));
            ShotHarness.SHOTS.add(page(prefix + "_b", target, -5));
            ShotHarness.SHOTS.add(page(prefix + "_c", target, -4000));
        }
        ShotHarness.SHOTS.add(serverScreen("m40_metier_a", 0, player -> JobsController.openDetail(player, Job.MINER)));
        ShotHarness.SHOTS.add(serverScreen("m40_metier_c", -4000, player -> JobsController.openDetail(player, Job.MINER)));
        ShotHarness.SHOTS.add(serverScreen("m41_nation_a", 0, player -> {
            player.getInventory().add(new ItemStack(PalaItems.PALADIUM_INGOT.get(), 64));
            player.getInventory().add(new ItemStack(PalaItems.PALADIUM_INGOT.get(), 64));
            LOG.info("dohy-shots: NATION refus = {}", FactionApi.create(player, "Testeurs", "", List.of(), 3));
            HubController.openTarget(player, "faction");
        }));
        ShotHarness.SHOTS.add(page("m41_nation_b", "faction", -5));
        ShotHarness.SHOTS.add(page("m41_nation_c", "faction", -4000));
        ShotHarness.SHOTS.add(serverScreen("m42_marche_a", 0, WorldMarketMenu.INSTANCE::open));
        ShotHarness.SHOTS.add(serverScreen("m42_marche_c", -4000, WorldMarketMenu.INSTANCE::open));
    }
}
