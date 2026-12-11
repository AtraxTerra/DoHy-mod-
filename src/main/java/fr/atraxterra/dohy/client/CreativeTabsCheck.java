package fr.atraxterra.dohy.client;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.mixin.CreativeModeInventoryScreenInvoker;
import fr.atraxterra.dohy.mixin.CreativeModeTabAccessor;
import fr.atraxterra.dohy.mixin.CreativeModeTabsAccessor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Les onglets de l'inventaire creatif, verifies a l'ouverture de l'inventaire.
 *
 * <p>En solo, avec le modpack complet, des onglets de Berskar, de PalaMod et d'autres mods
 * s'ouvraient vides ou incomplets, sans plantage (2026-12-11). Le jeu remplit les onglets une
 * fois et garde ce contenu tant que ses parametres ne changent pas ; d'autres mods (JEI en
 * tete) remplissent aussi les onglets, a leur moment et avec leurs propres parametres. Un
 * contenu fige trop tot, ou remplace ensuite, reste donc tel quel jusqu'a la fin de la partie.
 *
 * <p>A la premiere ouverture de la session, puis chaque fois qu'un onglet a ete rempli ailleurs
 * depuis la derniere verification, on refait le remplissage du jeu lui-meme : sur le fil du
 * client, avec les memes parametres, recherche comprise. Ce qui change, ce qu'un onglet propose
 * sans le montrer (objets desactives, retires par un autre mod) et les remplissages faits hors du
 * fil du client vont au journal ; une ligne au chat le dit, une fois par session.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class CreativeTabsCheck {

    /** Le contenu de chaque onglet a la derniere verification : s'il a ete remplace depuis, on revoit. */
    private static final Map<CreativeModeTab, Collection<ItemStack>> CHECKED = new IdentityHashMap<>();
    /** Les onglets remplis hors du fil du client depuis la derniere verification, et par qui. */
    private static final Map<CreativeModeTab, String> ELSEWHERE = new ConcurrentHashMap<>();
    private static final int LISTED = 4;

    private static volatile Thread clientThread;
    private static boolean told;

    private CreativeTabsCheck() {
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        clientThread = Thread.currentThread();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CHECKED.clear();
        ELSEWHERE.clear();
        told = false;
    }

    @SubscribeEvent
    public static void onOpening(ScreenEvent.Opening event) {
        if (!(event.getNewScreen() instanceof CreativeModeInventoryScreen screen)) {
            return;
        }
        clientThread = Thread.currentThread();
        try {
            check(screen);
        } catch (RuntimeException | LinkageError e) {
            DoHy.LOGGER.error("Onglets creatifs : verification impossible", e);
        }
    }

    /** Appele par {@code CreativeModeTabBuildMixin} a la fin de chaque remplissage d'onglet. */
    public static void onBuilt(CreativeModeTab tab) {
        Thread client = clientThread;
        Thread current = Thread.currentThread();
        if (client == null || current == client) {
            return;
        }
        String where = current.getName() + ", appele par " + caller();
        if (ELSEWHERE.put(tab, where) == null) {
            DoHy.LOGGER.warn("Onglet creatif {} rempli hors du fil du client ({})", id(tab), where);
        }
    }

    private static void check(CreativeModeInventoryScreen screen) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener connection = minecraft.getConnection();
        CreativeModeTab.ItemDisplayParameters parameters = CreativeModeTabsAccessor.dohy$cachedParameters();
        if (connection == null || parameters == null || minecraft.level == null) {
            return;
        }
        boolean stale = false;
        Map<CreativeModeTab, Integer> before = new IdentityHashMap<>();
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            before.put(tab, tab.getDisplayItems().size());
            if (tab.getType() == CreativeModeTab.Type.CATEGORY && CHECKED.get(tab) != tab.getDisplayItems()) {
                stale = true;
            }
        }
        if (!stale) {
            return;
        }
        // Le remplissage du jeu, refait ici : sur ce fil, memes parametres, contenus puis recherche.
        CreativeModeTabsAccessor.dohy$setCachedParameters(null);
        ((CreativeModeInventoryScreenInvoker) screen).dohy$rebuild(connection.searchTrees(),
                connection.enabledFeatures(), parameters.hasPermissions(), minecraft.level.registryAccess());
        CreativeModeTab.ItemDisplayParameters used = CreativeModeTabsAccessor.dohy$cachedParameters();
        if (used == null) {
            used = parameters;
        }
        List<String> changed = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        int categories = 0;
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            Collection<ItemStack> items = tab.getDisplayItems();
            CHECKED.put(tab, items);
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) {
                continue;
            }
            categories++;
            int was = before.getOrDefault(tab, 0);
            if (items.size() != was) {
                String where = ELSEWHERE.get(tab);
                DoHy.LOGGER.warn("Onglet creatif {} : {} objets, {} une fois rempli de nouveau{}", id(tab), was,
                        items.size(), where == null ? "" : " (rempli avant hors du fil du client : " + where + ")");
                changed.add(id(tab) + " " + was + "->" + items.size());
            }
            Offer offer = offer(tab, used);
            if (offer == null) {
                continue;
            }
            if (offer.disabled() > 0) {
                DoHy.LOGGER.info("Onglet creatif {} : {} objets proposes mais desactives (feature flags du monde)",
                        id(tab), offer.disabled());
            }
            if (items.size() < offer.enabled()) {
                DoHy.LOGGER.warn("Onglet creatif {} : {} objets montres sur {} proposes par l'onglet lui-meme "
                        + "(retires par un autre mod ?)", id(tab), items.size(), offer.enabled());
                missing.add(id(tab) + " " + items.size() + "/" + offer.enabled());
            }
        }
        ELSEWHERE.clear();
        DoHy.LOGGER.info("Onglets creatifs verifies : {} onglets, {} remplis de nouveau, {} incomplets", categories,
                changed.size(), missing.size());
        tell(minecraft, changed, missing);
    }

    /** Ce que l'onglet propose de lui-meme : tout, et ce que les feature flags du monde laissent passer. */
    private record Offer(int offered, int enabled) {
        int disabled() {
            return offered - enabled;
        }
    }

    private static Offer offer(CreativeModeTab tab, CreativeModeTab.ItemDisplayParameters parameters) {
        int[] counts = new int[2];
        try {
            ((CreativeModeTabAccessor) tab).dohy$generator().accept(parameters, (stack, visibility) -> {
                if (stack.isEmpty() || visibility == CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY) {
                    return;
                }
                counts[0]++;
                if (stack.getItem().isEnabled(parameters.enabledFeatures())) {
                    counts[1]++;
                }
            });
        } catch (RuntimeException | LinkageError e) {
            DoHy.LOGGER.warn("Onglet creatif {} : contenu propre illisible ({})", id(tab), e.toString());
            return null;
        }
        return new Offer(counts[0], counts[1]);
    }

    private static void tell(Minecraft minecraft, List<String> changed, List<String> missing) {
        if (told || minecraft.player == null || (changed.isEmpty() && missing.isEmpty())) {
            return;
        }
        told = true;
        StringBuilder line = new StringBuilder();
        if (!changed.isEmpty()) {
            line.append("remplis de nouveau : ").append(list(changed));
        }
        if (!missing.isEmpty()) {
            line.append(line.isEmpty() ? "" : " ; ").append("incomplets : ").append(list(missing));
        }
        minecraft.player.sendSystemMessage(Component.literal("[Berskar] Onglets creatifs ")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal(line + " (details dans latest.log)").withStyle(ChatFormatting.GRAY)));
    }

    private static String list(List<String> entries) {
        int shown = Math.min(entries.size(), LISTED);
        String text = String.join(", ", entries.subList(0, shown));
        return entries.size() > shown ? text + " et " + (entries.size() - shown) + " autres" : text;
    }

    private static String caller() {
        return StackWalker.getInstance().walk(frames -> frames.map(StackWalker.StackFrame::getClassName)
                .filter(name -> !name.startsWith("net.minecraft.") && !name.startsWith("net.neoforged.")
                        && !name.startsWith("java.") && !name.startsWith("jdk.") && !name.startsWith("com.mojang.")
                        && !name.equals(CreativeTabsCheck.class.getName()))
                .findFirst().orElse("le jeu"));
    }

    private static String id(CreativeModeTab tab) {
        Identifier key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
        return key == null ? tab.getDisplayName().getString() : key.toString();
    }
}
