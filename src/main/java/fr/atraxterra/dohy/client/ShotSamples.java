package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.client.ui.ShortcutPrefs;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.screen.KitInventoryScreen;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.ui.Shortcuts;
import fr.atraxterra.dohy.ui.menu.HubController;
import fr.atraxterra.dohy.ui.view.UiNet;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.slf4j.Logger;

/** Temporaire : les icones du /menu et la colonne de l'inventaire au choix (2026-12-11). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static KitInventoryScreen inventory;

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

    private static ShotHarness.Shot client(String name, int extra, Function<Minecraft, Screen> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                return action.apply(Minecraft.getInstance());
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
                return null;
            }
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(Object target, String name) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int pos(KitInventoryScreen screen, String name) {
        try {
            java.lang.reflect.Field field = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class
                    .getDeclaredField(name);
            field.setAccessible(true);
            return field.getInt(screen);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static MouseButtonEvent at(KitInventoryScreen screen, double x, double y) {
        return new MouseButtonEvent(pos(screen, "leftPos") + x, pos(screen, "topPos") + y, new MouseButtonInfo(0, 0));
    }

    private static void tap(KitInventoryScreen screen, double x, double y) {
        screen.mouseClicked(at(screen, x, y), false);
        screen.mouseReleased(at(screen, x, y));
    }

    private static void drag(KitInventoryScreen screen, double x0, double y0, double x1, double y1, boolean release) {
        screen.mouseClicked(at(screen, x0, y0), false);
        for (int step = 1; step <= 8; step++) {
            double x = x0 + (x1 - x0) * step / 8.0d;
            double y = y0 + (y1 - y0) * step / 8.0d;
            screen.mouseDragged(at(screen, x, y), (x1 - x0) / 8.0d, (y1 - y0) / 8.0d);
        }
        if (release) {
            screen.mouseReleased(at(screen, x1, y1));
        }
    }

    /** Le centre d'une case de la colonne, en coordonnees du panneau. */
    private static double slotX() {
        return 188 + 14;
    }

    private static double slotY(int index) {
        return -2 + index * 33 + 14;
    }

    /** Le centre d'une vignette de la palette. */
    private static double cellX(KitInventoryScreen screen, String target) {
        int index = indexOf(target);
        int paletteX = field(screen, "paletteX");
        return paletteX + 5 + (index % 5) * 22 + 10;
    }

    private static double cellY(String target) {
        return -17 + 5 + 12 + (indexOf(target) / 5) * 22 + 10;
    }

    private static int indexOf(String target) {
        List<Shortcuts.Entry> all = Shortcuts.all();
        for (int index = 0; index < all.size(); index++) {
            if (all.get(index).target().equals(target)) {
                return index;
            }
        }
        throw new IllegalArgumentException(target);
    }

    private static void expect(String step, KitInventoryScreen screen, List<String> wanted) {
        List<String> slots = field(screen, "slots");
        List<String> saved = ShortcutPrefs.slots();
        boolean ok = slots.equals(wanted) && saved.equals(wanted);
        LOG.info("dohy-shots: COLONNE {} : {} (fichier {}) attendu {} -> {}", step, slots, saved, wanted,
                ok ? "OK" : "ECHEC");
    }

    /** Place la souris (pour le survol) en coordonnees du panneau. */
    private static void mouse(KitInventoryScreen screen, double x, double y) {
        Minecraft minecraft = Minecraft.getInstance();
        double scale = minecraft.getWindow().getGuiScale();
        try {
            for (String name : List.of("xpos", "ypos")) {
                java.lang.reflect.Field field = minecraft.mouseHandler.getClass().getDeclaredField(name);
                field.setAccessible(true);
                field.setDouble(minecraft.mouseHandler,
                        (name.equals("xpos") ? pos(screen, "leftPos") + x : pos(screen, "topPos") + y) * scale);
            }
        } catch (ReflectiveOperationException e) {
            LOG.info("dohy-shots: souris non placee ({})", e.toString());
        }
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 40, player -> {
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear 1000000");
            command(player, "gamerule advance_time false");
            player.setGameMode(GameType.SURVIVAL);
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
            // les menus que le client pouvait deja demander sont toujours la
            List<String> before = List.of("shop", "contracts", "bank", "faction", "jobs", "trixium", "clicker",
                    "encyclopedia", "pass", "sell", "boutique", "market", "collections", "museum", "altar",
                    "achievements", "upgrades", "rpg", "plans", "lucky", "grades", "kits", "pet", "teammate");
            LOG.info("dohy-shots: CATALOGUE {} menus, anciens presents : {}", Shortcuts.all().size(),
                    Shortcuts.targets().containsAll(before) ? "OK" : "ECHEC");
        }));
        // 1. le menu principal : les icones en tete
        ShotHarness.SHOTS.add(server("m1_menu", 80, player -> HubController.INSTANCE.open(player)));
        // 2. l'inventaire, colonne d'origine, la souris sur le premier raccourci
        ShotHarness.SHOTS.add(client("m2_inventaire", 30, minecraft -> {
            for (Shortcuts.Entry entry : Shortcuts.all()) {
                if (minecraft.getResourceManager().getResource(Ui.texture(entry.icon())).isEmpty()) {
                    LOG.error("dohy-shots: ECHEC icone absente {}", entry.icon());
                }
            }
            if (minecraft.getResourceManager().getResource(Ui.texture("icon_edit")).isEmpty()) {
                LOG.error("dohy-shots: ECHEC icone absente icon_edit");
            }
            LOG.info("dohy-shots: ICONES verifiees");
            inventory = new KitInventoryScreen(minecraft.player);
            return inventory;
        }));
        ShotHarness.SHOTS.add(client("m2b_survol", 20, minecraft -> {
            expect("depart", inventory, Shortcuts.DEFAULT);
            mouse(inventory, slotX(), slotY(1));
            return null;
        }));
        // 3. le crayon : la palette s'ouvre ; la souris sur le pass
        ShotHarness.SHOTS.add(client("m3_palette", 30, minecraft -> {
            tap(inventory, 142 + 6.5d, -17 + 6.5d);
            LOG.info("dohy-shots: EDITION {} palette x={} gauche={} largeur={}", (boolean) field(inventory, "editing"),
                    (int) field(inventory, "paletteX"), pos(inventory, "leftPos"),
                    minecraft.getWindow().getGuiScaledWidth());
            mouse(inventory, cellX(inventory, "pass"), cellY("pass"));
            return null;
        }));
        // 4. le pass, pris dans la palette et tenu au-dessus de la banque
        ShotHarness.SHOTS.add(client("m4_glisse", 20, minecraft -> {
            mouse(inventory, 300, 150);
            drag(inventory, cellX(inventory, "pass"), cellY("pass"), slotX(), slotY(2), false);
            return null;
        }));
        // 5. lache : le pass remplace la banque ; puis les autres gestes
        ShotHarness.SHOTS.add(client("m5_compose", 30, minecraft -> {
            inventory.mouseReleased(at(inventory, slotX(), slotY(2)));
            expect("pass sur la banque", inventory, List.of("shop", "contracts", "pass", "faction", "jobs"));
            drag(inventory, slotX(), slotY(0), slotX(), slotY(4), true);
            expect("echange 0 et 4", inventory, List.of("jobs", "contracts", "pass", "faction", "shop"));
            drag(inventory, slotX(), slotY(3), 50, 100, true);
            expect("nation hors de la colonne", inventory, List.of("jobs", "contracts", "pass", "", "shop"));
            tap(inventory, cellX(inventory, "loyalty"), cellY("loyalty"));
            expect("clic fidelite", inventory, List.of("jobs", "contracts", "pass", "loyalty", "shop"));
            tap(inventory, cellX(inventory, "pass"), cellY("pass"));
            expect("clic pass (deja la)", inventory, List.of("jobs", "contracts", "", "loyalty", "shop"));
            tap(inventory, 214, slotY(4) - 14);
            expect("croix de la case 4", inventory, List.of("jobs", "contracts", "", "loyalty", ""));
            drag(inventory, cellX(inventory, "jobs"), cellY("jobs"), slotX(), slotY(2), true);
            expect("metiers deplaces", inventory, List.of("", "contracts", "jobs", "loyalty", ""));
            int paletteX = field(inventory, "paletteX");
            tap(inventory, paletteX + 59, 118.5d);
            expect("par defaut", inventory, Shortcuts.DEFAULT);
            drag(inventory, cellX(inventory, "museum"), cellY("museum"), slotX(), slotY(2), true);
            tap(inventory, cellX(inventory, "loyalty"), cellY("loyalty"));
            expect("pleine : rien", inventory, List.of("shop", "contracts", "museum", "faction", "jobs"));
            tap(inventory, 214, slotY(3) - 14);
            tap(inventory, cellX(inventory, "loyalty"), cellY("loyalty"));
            expect("musee et fidelite", inventory, List.of("shop", "contracts", "museum", "loyalty", "jobs"));
            mouse(inventory, slotX(), slotY(2));
            return null;
        }));
        // 6. le crayon referme la palette : la colonne composee
        ShotHarness.SHOTS.add(client("m6_perso", 30, minecraft -> {
            tap(inventory, 142 + 6.5d, -17 + 6.5d);
            try {
                Path file = minecraft.gameDirectory.toPath().resolve("dohy_ui").resolve("raccourcis.json");
                LOG.info("dohy-shots: FICHIER {} : {}", file, Files.readString(file).replace('\n', ' '));
            } catch (java.io.IOException e) {
                LOG.error("dohy-shots: ECHEC fichier", e);
            }
            mouse(inventory, slotX(), slotY(3));
            return null;
        }));
        // 7. rouvert : la meme colonne ; un clic sur la fidelite l'ouvre
        ShotHarness.SHOTS.add(client("m7_rouvert", 30, minecraft -> {
            inventory = new KitInventoryScreen(minecraft.player);
            return inventory;
        }));
        ShotHarness.SHOTS.add(client("m8_fidelite", 60, minecraft -> {
            expect("rouvert", inventory, List.of("shop", "contracts", "museum", "loyalty", "jobs"));
            tap(inventory, slotX(), slotY(3));
            return null;
        }));
        // 9. une icone du menu principal : le musee
        ShotHarness.SHOTS.add(server("m9_menu", 40, player -> HubController.INSTANCE.open(player)));
        ShotHarness.SHOTS.add(client("m9b_musee", 60, minecraft -> {
            UiClient.send(UiNet.id("hub"), "card", "museum", 0);
            return null;
        }));
        // 10. chaque menu du catalogue s'ouvre sans erreur
        ShotHarness.SHOTS.add(server("m10_cibles", 60, player -> {
            int failures = 0;
            for (Shortcuts.Entry entry : Shortcuts.all()) {
                try {
                    HubController.openTarget(player, entry.target());
                } catch (Throwable t) {
                    failures++;
                    LOG.error("dohy-shots: ECHEC ouverture " + entry.target(), t);
                }
            }
            LOG.info("dohy-shots: CIBLES {} ouvertes, {} echecs", Shortcuts.all().size(), failures);
        }));
        ShotHarness.SHOTS.add(server("fin", 20, player -> player.closeContainer()));
    }
}
