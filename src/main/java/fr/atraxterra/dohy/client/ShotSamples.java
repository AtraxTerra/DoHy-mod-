package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.GameType;
import org.slf4j.Logger;

/** Temporaire : deux onglets abimes depuis un autre fil, puis l'inventaire creatif rouvert (2026-12-11). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static final List<String> SPOILED = List.of("dohy:machines", "palamod:materials");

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

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static String id(CreativeModeTab tab) {
        Identifier key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return key == null ? "?" : key.toString();
    }

    private static CreativeModeTab tab(String key) {
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if (id(tab).equals(key)) {
                return tab;
            }
        }
        return null;
    }

    private static void counts(String when) {
        StringBuilder line = new StringBuilder();
        for (String key : SPOILED) {
            CreativeModeTab tab = tab(key);
            line.append(' ').append(key).append('=').append(tab == null ? -1 : tab.getDisplayItems().size());
        }
        LOG.info("dohy-shots: COMPTES {} :{}", when, line);
    }

    /** Comme un remplissage fait trop tot : deux onglets remplis sans feature flags, depuis un autre fil. */
    private static void spoil() {
        Minecraft minecraft = Minecraft.getInstance();
        CreativeModeTab.ItemDisplayParameters none = new CreativeModeTab.ItemDisplayParameters(FeatureFlagSet.of(),
                false, minecraft.level.registryAccess());
        Thread thread = new Thread(() -> {
            for (String key : SPOILED) {
                CreativeModeTab tab = tab(key);
                if (tab != null) {
                    tab.buildContents(none);
                }
            }
        }, "dohy-essai-onglets");
        thread.start();
        try {
            thread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        counts("apres l'abime");
    }

    private static void select(String key) {
        Screen screen = Minecraft.getInstance().gui.screen();
        CreativeModeTab tab = tab(key);
        if (!(screen instanceof CreativeModeInventoryScreen) || tab == null) {
            LOG.info("dohy-shots: pas d'ecran creatif pour {}", key);
            return;
        }
        try {
            Field pagesField = CreativeModeInventoryScreen.class.getDeclaredField("pages");
            pagesField.setAccessible(true);
            if (pagesField.get(screen) instanceof List<?> pages) {
                for (Object page : pages) {
                    Method visible = page.getClass().getMethod("getVisibleTabs");
                    if (visible.invoke(page) instanceof List<?> tabs && tabs.contains(tab)) {
                        Method set = CreativeModeInventoryScreen.class.getDeclaredMethod("setCurrentPage",
                                page.getClass());
                        set.setAccessible(true);
                        set.invoke(screen, page);
                    }
                }
            }
            Method select = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", CreativeModeTab.class);
            select.setAccessible(true);
            select.invoke(screen, tab);
        } catch (ReflectiveOperationException e) {
            LOG.warn("dohy-shots: choix de l'onglet {} : {}", key, e.toString());
        }
        LOG.info("dohy-shots: MONTRE {} ({} objets)", key, tab.getDisplayItems().size());
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 40, player -> {
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear 1000000");
            command(player, "gamerule advance_time false");
            player.setGameMode(GameType.CREATIVE);
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
        }));
        // 1. premiere ouverture : la verification tourne une premiere fois
        ShotHarness.SHOTS.add(new ShotHarness.Shot("v_ouvre", () -> {
            counts("avant la premiere ouverture");
            return new InventoryScreen(Minecraft.getInstance().player);
        }));
        // 2. fermer, puis abimer deux onglets
        ShotHarness.SHOTS.add(new ShotHarness.Shot("v_abime", () -> {
            counts("apres la premiere ouverture");
            Minecraft.getInstance().gui.setScreen(null);
            spoil();
            return null;
        }));
        // 3. rouvrir : les deux onglets doivent etre remplis de nouveau, et le chat le dire
        ShotHarness.SHOTS.add(new ShotHarness.Shot("v_rouvre", () -> new InventoryScreen(
                Minecraft.getInstance().player)));
        ShotHarness.SHOTS.add(new ShotHarness.Shot("v_machines", () -> {
            counts("apres la reouverture");
            select("dohy:machines");
            return null;
        }));
        ShotHarness.SHOTS.add(new ShotHarness.Shot("v_palamod", () -> {
            select("palamod:materials");
            return null;
        }));
        ShotHarness.SHOTS.add(new ShotHarness.Shot("v_chat", () -> {
            Minecraft.getInstance().gui.setScreen(null);
            return null;
        }));
        ShotHarness.SHOTS.add(new ShotHarness.Shot("fin", () -> {
            counts("a la fin");
            return null;
        }));
    }
}
