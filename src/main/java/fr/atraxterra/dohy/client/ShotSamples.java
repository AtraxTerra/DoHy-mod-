package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.slf4j.Logger;

/** Temporaire : les onglets de l'inventaire creatif, tous, et ceux de Berskar en image (2026-12-11). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int SLOTS = 40;

    /** Les onglets a montrer, dans l'ordre : leur page (ou -1), l'onglet. */
    private static final List<Object[]> QUEUE = new ArrayList<>();
    private static int next;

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

    private static Object call(Object target, String name, Object... args) {
        Class<?> type = target instanceof Class<?> c ? c : target.getClass();
        for (Class<?> k = type; k != null; k = k.getSuperclass()) {
            for (Method m : k.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                    try {
                        m.setAccessible(true);
                        return m.invoke(target instanceof Class<?> ? null : target, args);
                    } catch (ReflectiveOperationException | IllegalArgumentException e) {
                        LOG.warn("dohy-shots: appel {}.{} : {}", k.getSimpleName(), name, e.toString());
                    }
                }
            }
        }
        return null;
    }

    private static Object field(Object target, String name) {
        Class<?> type = target instanceof Class<?> c ? c : target.getClass();
        for (Class<?> k = type; k != null; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target instanceof Class<?> ? null : target);
            } catch (NoSuchFieldException e) {
                // la classe mere
            } catch (ReflectiveOperationException e) {
                LOG.warn("dohy-shots: champ {} : {}", name, e.toString());
            }
        }
        return null;
    }

    private static String id(CreativeModeTab tab) {
        Identifier key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return key == null ? "?" : key.toString();
    }

    private static String title(CreativeModeTab tab) {
        Object name = call(tab, "getDisplayName");
        return name instanceof Component c ? c.getString() : String.valueOf(name);
    }

    /** Tous les onglets, ce qu'ils contiennent, ou ils sont : dans le journal. */
    private static void inventory() {
        Minecraft mc = Minecraft.getInstance();
        Class<?> tabs;
        try {
            tabs = Class.forName("net.minecraft.world.item.CreativeModeTabs");
        } catch (ClassNotFoundException e) {
            LOG.warn("dohy-shots: pas de CreativeModeTabs");
            return;
        }
        boolean op = mc.player.canUseGameMasterBlocks();
        Object rebuilt = call(tabs, "tryRebuildTabContents", mc.level.enabledFeatures(), op, mc.level.registryAccess());
        LOG.info("dohy-shots: ONGLETS reconstruits {}", rebuilt);
        Object all = call(tabs, "allTabs");
        Object shown = call(tabs, "tabs");
        List<?> list = all instanceof List<?> l ? l : List.of();
        List<?> displayed = shown instanceof List<?> l ? l : List.of();
        LOG.info("dohy-shots: ONGLETS {} en tout, {} affiches", list.size(), displayed.size());
        Map<String, List<String>> owners = new HashMap<>();
        for (Object o : list) {
            CreativeModeTab tab = (CreativeModeTab) o;
            Object items = call(tab, "getDisplayItems");
            Object search = call(tab, "getSearchTabDisplayItems");
            int count = items instanceof Collection<?> c ? c.size() : -1;
            int empty = 0;
            if (items instanceof Collection<?> c) {
                for (Object s : c) {
                    ItemStack stack = (ItemStack) s;
                    if (stack.isEmpty()) {
                        empty++;
                    }
                    owners.computeIfAbsent(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                            k -> new ArrayList<>()).add(id(tab));
                }
            }
            Object icon = call(tab, "getIconItem");
            String iconId = icon instanceof ItemStack s ? (s.isEmpty() ? "VIDE" : BuiltInRegistries.ITEM.getKey(
                    s.getItem()).toString()) : "?";
            LOG.info("dohy-shots: ONGLET {} '{}' type={} rang={} colonne={} affiche={} droite={} objets={} "
                    + "recherche={} vides={} icone={}", id(tab), title(tab), call(tab, "getType"), call(tab, "row"),
                    call(tab, "column"), call(tab, "shouldDisplay"), call(tab, "isAlignedRight"), count,
                    search instanceof Collection<?> c ? c.size() : -1, empty, iconId);
        }
        int shared = 0;
        for (Map.Entry<String, List<String>> e : owners.entrySet()) {
            if (e.getValue().size() > 1 && (e.getKey().startsWith("dohy:") || e.getKey().startsWith("palamod:"))) {
                shared++;
                if (shared <= 40) {
                    LOG.info("dohy-shots: PARTAGE {} dans {}", e.getKey(), e.getValue());
                }
            }
        }
        LOG.info("dohy-shots: PARTAGES objets de Berskar dans plusieurs onglets : {}", shared);
    }

    /** Les pages de l'ecran creatif (NeoForge) et les onglets de chacune ; remplit la file. */
    private static void pages(Screen screen) {
        Object pages = field(screen, "pages");
        LOG.info("dohy-shots: PAGES {}", pages instanceof List<?> l ? l.size() : "?");
        QUEUE.clear();
        next = 0;
        if (pages instanceof List<?> list) {
            for (int p = 0; p < list.size(); p++) {
                Object page = list.get(p);
                Object visible = call(page, "getVisibleTabs");
                if (visible instanceof List<?> tabs) {
                    StringBuilder line = new StringBuilder();
                    for (Object o : tabs) {
                        CreativeModeTab tab = (CreativeModeTab) o;
                        line.append(String.format(Locale.ROOT, " %s[col %s, %s]", id(tab), call(page, "getColumn",
                                tab), Boolean.TRUE.equals(call(page, "isTop", tab)) ? "haut" : "bas"));
                        String key = id(tab);
                        boolean ours = key.startsWith("dohy:") || key.startsWith("palamod:");
                        if (ours || (p > 0 && tabs.indexOf(o) == 0)) {
                            QUEUE.add(new Object[] {p, tab});
                        }
                    }
                    LOG.info("dohy-shots: PAGE {} :{}", p, line);
                }
            }
        }
    }

    private static void select(Screen screen, Object[] entry) {
        int page = (Integer) entry[0];
        CreativeModeTab tab = (CreativeModeTab) entry[1];
        Object pages = field(screen, "pages");
        if (pages instanceof List<?> list && page >= 0 && page < list.size()) {
            call(screen, "setCurrentPage", list.get(page));
        }
        call(screen, "selectTab", tab);
        Object selected = field(CreativeModeInventoryScreen.class, "selectedTab");
        LOG.info("dohy-shots: MONTRE page {} onglet {} '{}' (choisi : {})", page, id(tab), title(tab),
                selected instanceof CreativeModeTab s ? id(s) : selected);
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
        ShotHarness.SHOTS.add(new ShotHarness.Shot("c_inventaire", () -> {
            inventory();
            // comme la touche de l'inventaire : l'ecran du jeu bascule de lui-meme sur le creatif
            return new InventoryScreen(Minecraft.getInstance().player);
        }));
        ShotHarness.SHOTS.add(new ShotHarness.Shot("o_creatif", () -> {
            Screen screen = Minecraft.getInstance().gui.screen();
            LOG.info("dohy-shots: ECRAN {}", screen == null ? "aucun" : screen.getClass().getName());
            if (screen instanceof CreativeModeInventoryScreen) {
                pages(screen);
            }
            return null;
        }));
        for (int i = 1; i <= SLOTS; i++) {
            String name = String.format(Locale.ROOT, "o_%02d", i);
            ShotHarness.SHOTS.add(new ShotHarness.Shot(name, () -> {
                Screen screen = Minecraft.getInstance().gui.screen();
                if (screen instanceof CreativeModeInventoryScreen && next < QUEUE.size()) {
                    select(screen, QUEUE.get(next++));
                } else {
                    ShotHarness.extraWait = -29;
                }
                return null;
            }));
        }
        ShotHarness.SHOTS.add(new ShotHarness.Shot("fin", () -> {
            LOG.info("dohy-shots: FIN {} onglet(s) montre(s)", Math.min(next, QUEUE.size()));
            return null;
        }));
    }
}
