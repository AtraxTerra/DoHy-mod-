package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.screen.KitInventoryScreen;
import fr.atraxterra.dohy.faction.event.FactionEventMenu;
import fr.atraxterra.dohy.fallendor.ForemanMenu;
import fr.atraxterra.dohy.farmland.FarmlandMenu;
import fr.atraxterra.dohy.grade.Grades;
import fr.atraxterra.dohy.grade.PlayerGrade;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.spawn.ServerSelector;
import fr.atraxterra.dohy.spawn.SpawnPortals;
import fr.atraxterra.dohy.ui.Shortcuts;
import fr.atraxterra.dohy.ui.menu.HubController;
import fr.atraxterra.dohy.ui.view.MenuView;
import fr.atraxterra.dohy.ui.view.UiNet;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Temporaire : le selecteur de serveurs (2026-12-12). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static Vec3 home;
    private static Vec3 before;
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

    /** Un clic sur une carte du selecteur, envoye comme le client l'envoie. */
    private static ShotHarness.Shot click(String name, int extra, String key, String dimension) {
        return client(name, extra, minecraft -> {
            UiClient.send(UiNet.id("serveurs"), "card", key, 0);
            if (dimension != null) {
                ShotHarness.until = () -> minecraft.level != null
                        && minecraft.level.dimension().identifier().toString().equals(dimension);
            }
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static List<MenuView.Card> cards(ServerPlayer player) {
        List<MenuView.Card> all = new java.util.ArrayList<>();
        for (MenuView.Section section : ServerSelector.INSTANCE.view(player).sections()) {
            all.addAll(section.cards());
        }
        return all;
    }

    private static void dump(String step, ServerPlayer player) {
        MenuView view = ServerSelector.INSTANCE.view(player);
        StringBuilder stats = new StringBuilder();
        for (MenuView.Stat stat : view.stats()) {
            stats.append(stat.label()).append('=').append(stat.value()).append("; ");
        }
        LOG.info("dohy-shots: {} TETE {}", step, stats);
        for (MenuView.Section section : view.sections()) {
            for (MenuView.Card card : section.cards()) {
                LOG.info("dohy-shots: {} CARTE [{}] {} | {} | etat {} | pastille '{}' | action '{}' | bulle {}",
                        step, section.title(), card.title(), card.lines(), card.state(), card.badge(), card.action(),
                        card.tooltip());
            }
        }
    }

    private static void expect(String step, ServerPlayer player, String title, int state, String badge,
                               String action) {
        MenuView.Card found = null;
        for (MenuView.Card card : cards(player)) {
            if (card.title().equals(title)) {
                found = card;
            }
        }
        boolean ok = found != null && found.state() == state && (badge == null || found.badge().equals(badge))
                && found.action().equals(action);
        LOG.info("dohy-shots: ATTENDU {} {} : etat {} pastille '{}' action '{}' -> {}", step, title, state,
                badge == null ? "*" : badge, action, ok ? "OK" : "ECHEC (" + (found == null ? "absente"
                        : "etat " + found.state() + " pastille '" + found.badge() + "' action '" + found.action()
                        + "'") + ")");
    }

    private static void stat(String step, ServerPlayer player, String label, String value) {
        for (MenuView.Stat stat : ServerSelector.INSTANCE.view(player).stats()) {
            if (stat.label().equals(label)) {
                LOG.info("dohy-shots: ATTENDU {} tete {} = {} -> {}", step, label, value,
                        stat.value().equals(value) ? "OK" : "ECHEC (" + stat.value() + ")");
                return;
            }
        }
        LOG.info("dohy-shots: ATTENDU {} tete {} -> ECHEC (absente)", step, label);
    }

    private static void where(String step, ServerPlayer player, String dimension, Vec3 near) {
        String now = player.level().dimension().identifier().toString();
        boolean ok = now.equals(dimension) && (near == null || player.position().distanceTo(near) < 2.0d);
        LOG.info("dohy-shots: LIEU {} : {} {} (attendu {}{}) -> {}", step, now, player.blockPosition(), dimension,
                near == null ? "" : " pres de " + near, ok ? "OK" : "ECHEC");
    }

    private static void open(String step, ServerPlayer player, Identifier view) {
        LOG.info("dohy-shots: ECRAN {} : {} -> {}", step, view, UiNet.isOpen(player, view) ? "OK" : "ECHEC");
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

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 60, player -> {
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear 1000000");
            command(player, "gamerule advance_time false");
            player.setGameMode(GameType.SURVIVAL);
            Grades.set(player, PlayerGrade.NONE);
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
            LOG.info("dohy-shots: CATALOGUE {} menus, serveurs en tete : {}", Shortcuts.all().size(),
                    Shortcuts.all().get(0).target().equals("serveurs") ? "OK" : "ECHEC");
            // un nouveau venu arrive au spawn : on le met sur Terre, la ou commence l'essai
            LOG.info("dohy-shots: depart dans {}", player.level().dimension().identifier());
            fr.atraxterra.dohy.spawn.SpawnApi.leave(player);
        }));
        ShotHarness.SHOTS.add(server("c_terre", 60, player -> {
            home = player.position();
            where("depart", player, "minecraft:overworld", null);
        }));
        // 1. le /menu : l'icone Serveurs en tete ; sa texture existe
        ShotHarness.SHOTS.add(server("s01_menu", 80, player -> HubController.INSTANCE.open(player)));
        ShotHarness.SHOTS.add(client("s01b_texture", 10, minecraft -> {
            boolean present = minecraft.getResourceManager().getResource(Ui.texture("menu_servers")).isPresent();
            LOG.info("dohy-shots: TEXTURE menu_servers -> {}", present ? "OK" : "ECHEC");
            return null;
        }));
        // 2. /serveurs sur Terre, sans grade
        ShotHarness.SHOTS.add(server("s02_terre", 80, player -> {
            MinecraftServer server = player.level().getServer();
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "serveurs");
            open("commande", player, ServerSelector.INSTANCE.id());
            dump("terre", player);
            stat("terre", player, "TU ES", "TERRE");
            stat("terre", player, "ACCES", "PAR LE SPAWN");
            expect("terre", player, "Spawn", MenuView.NORMAL, "", "go:spawn");
            expect("terre", player, "Terre", MenuView.DONE, "ICI", "");
            expect("terre", player, "Minage", MenuView.NORMAL, "SPAWN", "go:minage");
            expect("terre", player, "Landes", MenuView.NORMAL, "SPAWN", "go:landes");
            expect("terre", player, "Farmland", MenuView.NORMAL, "SPAWN", "go:farmland");
            expect("terre", player, "Arrakis", MenuView.DISABLED, "", "");
            expect("terre", player, "Donjons", MenuView.NORMAL, "SPAWN", "go:donjons");
            expect("terre", player, "Warzone", MenuView.NORMAL, null, "go:warzone");
            expect("terre", player, "Nether", MenuView.NORMAL, "", "");
        }));
        // 3. le minage sans grade : d'abord le spawn (construit a la premiere visite)
        ShotHarness.SHOTS.add(click("s03_minage_sans_grade", 120, "go:minage", "dohy:spawn"));
        // 4. au spawn : les guichets
        ShotHarness.SHOTS.add(server("s04_spawn", 60, player -> {
            where("spawn", player, "dohy:spawn", null);
            ServerSelector.INSTANCE.open(player);
            dump("spawn", player);
            stat("spawn", player, "TU ES", "SPAWN");
            expect("spawn", player, "Spawn", MenuView.DONE, "ICI", "");
            expect("spawn", player, "Terre", MenuView.NORMAL, "", "go:terre");
            expect("spawn", player, "Minage", MenuView.NORMAL, "", "go:minage");
            expect("spawn", player, "Landes", MenuView.NORMAL, "", "go:landes");
            expect("spawn", player, "Farmland", MenuView.NORMAL, "", "go:farmland");
            expect("spawn", player, "Donjons", MenuView.NORMAL, "", "go:donjons");
        }));
        // 5. le minage au spawn : le contremaitre
        ShotHarness.SHOTS.add(click("s05_contremaitre", 60, "go:minage", null));
        ShotHarness.SHOTS.add(server("s05b_verif", 10, player -> open("minage au spawn", player,
                ForemanMenu.INSTANCE.id())));
        // 6. les donjons, la farmland, la warzone, depuis le selecteur
        ShotHarness.SHOTS.add(server("s06_selecteur", 30, player -> ServerSelector.INSTANCE.open(player)));
        ShotHarness.SHOTS.add(click("s06b_donjons", 40, "go:donjons", null));
        ShotHarness.SHOTS.add(server("s06c_verif", 10, player -> {
            open("donjons au spawn", player, SpawnPortals.INSTANCE.id());
            ServerSelector.INSTANCE.open(player);
        }));
        ShotHarness.SHOTS.add(click("s06d_farmland", 40, "go:farmland", null));
        ShotHarness.SHOTS.add(server("s06e_verif", 10, player -> {
            open("farmland au spawn", player, FarmlandMenu.INSTANCE.id());
            ServerSelector.INSTANCE.open(player);
        }));
        ShotHarness.SHOTS.add(server("s06f_bulle", 20, player -> {
            String tooltip = "";
            for (MenuView.Card card : cards(player)) {
                if (card.title().equals("Warzone")) {
                    tooltip = String.join(" ", card.tooltip());
                }
            }
            LOG.info("dohy-shots: BULLE warzone sans nation : {} -> {}", tooltip,
                    tooltip.contains("fonder") ? "OK" : "ECHEC");
        }));
        ShotHarness.SHOTS.add(click("s06g_warzone", 40, "go:warzone", null));
        ShotHarness.SHOTS.add(server("s06h_verif", 10, player -> {
            LOG.info("dohy-shots: ECRAN warzone sans nation : events {} (la fondation attendue) -> {}",
                    UiNet.isOpen(player, FactionEventMenu.INSTANCE.id()) ? "ouverts" : "non",
                    UiNet.isOpen(player, FactionEventMenu.INSTANCE.id()) ? "ECHEC" : "OK");
            ServerSelector.INSTANCE.open(player);
        }));
        // 7. la Terre depuis le spawn : le passeur, au bloc pres
        ShotHarness.SHOTS.add(click("s07_terre_depuis_spawn", 60, "go:terre", "minecraft:overworld"));
        ShotHarness.SHOTS.add(server("s07b_verif", 10, player -> where("terre depuis le spawn", player,
                "minecraft:overworld", home)));
        // 8. grade Heros : le minage, les Landes et la farmland en direct
        ShotHarness.SHOTS.add(server("s08_heros", 80, player -> {
            Grades.set(player, PlayerGrade.HEROS);
            ServerSelector.INSTANCE.open(player);
            dump("heros", player);
            stat("heros", player, "ACCES", "DIRECT");
            expect("heros", player, "Minage", MenuView.NORMAL, "DIRECT", "go:minage");
            expect("heros", player, "Landes", MenuView.NORMAL, "DIRECT", "go:landes");
            expect("heros", player, "Farmland", MenuView.NORMAL, "DIRECT", "go:farmland");
            expect("heros", player, "Donjons", MenuView.NORMAL, "SPAWN", "go:donjons");
            before = player.position();
        }));
        // 9. le minage en direct (trois secondes sans bouger, puis la grotte creusee)
        ShotHarness.SHOTS.add(click("s09_minage_direct", 100, "go:minage", "dohy:fallendor"));
        ShotHarness.SHOTS.add(server("s10_grotte", 80, player -> {
            where("grotte", player, "dohy:fallendor", null);
            ServerSelector.INSTANCE.open(player);
            dump("grotte", player);
            stat("grotte", player, "TU ES", "MINAGE");
            expect("grotte", player, "Minage", MenuView.DONE, "ICI", "");
            expect("grotte", player, "Terre", MenuView.NORMAL, "", "go:terre");
            expect("grotte", player, "Spawn", MenuView.NORMAL, "", "go:spawn");
        }));
        // 11. la Terre depuis la grotte : la ou l'on etait avant /minage
        ShotHarness.SHOTS.add(click("s11_terre_depuis_grotte", 60, "go:terre", "minecraft:overworld"));
        ShotHarness.SHOTS.add(server("s11b_verif", 10, player -> {
            where("terre depuis la grotte", player, "minecraft:overworld", before);
            ServerSelector.INSTANCE.open(player);
            before = player.position();
        }));
        // 12. les Landes en direct, puis la Terre
        ShotHarness.SHOTS.add(click("s12_landes_direct", 100, "go:landes", "dohy:landes"));
        ShotHarness.SHOTS.add(server("s12b_verif", 20, player -> {
            where("landes", player, "dohy:landes", null);
            ServerSelector.INSTANCE.open(player);
            expect("landes", player, "Landes", MenuView.DONE, "ICI", "");
            expect("landes", player, "Terre", MenuView.NORMAL, "", "go:terre");
        }));
        ShotHarness.SHOTS.add(click("s13_terre_depuis_landes", 60, "go:terre", "minecraft:overworld"));
        ShotHarness.SHOTS.add(server("s13b_verif", 10, player -> where("terre depuis les Landes", player,
                "minecraft:overworld", before)));
        // 14. dans le Nether : la Terre passe par le portail, le spawn se rejoint
        ShotHarness.SHOTS.add(server("s14_nether", 80, player -> {
            player.setGameMode(GameType.CREATIVE);
            command(player, "execute in minecraft:the_nether run tp " + player.getScoreboardName() + " 0 120 0");
        }));
        ShotHarness.SHOTS.add(server("s14b_selecteur", 60, player -> {
            where("nether", player, "minecraft:the_nether", null);
            ServerSelector.INSTANCE.open(player);
            dump("nether", player);
            stat("nether", player, "TU ES", "NETHER");
            expect("nether", player, "Terre", MenuView.DISABLED, "", "");
            expect("nether", player, "Spawn", MenuView.NORMAL, "", "go:spawn");
            expect("nether", player, "Minage", MenuView.NORMAL, "DIRECT", "go:minage");
            expect("nether", player, "Nether", MenuView.DONE, "ICI", "");
        }));
        // 15. retour sur Terre ; la palette de l'inventaire avec un menu de plus
        ShotHarness.SHOTS.add(server("s15_retour", 40, player -> {
            command(player, "execute in minecraft:overworld run tp " + player.getScoreboardName() + " "
                    + home.x + " " + home.y + " " + home.z);
            player.setGameMode(GameType.SURVIVAL);
            player.closeContainer();
        }));
        ShotHarness.SHOTS.add(client("s15b_inventaire", 30, minecraft -> {
            inventory = new KitInventoryScreen(minecraft.player);
            return inventory;
        }));
        ShotHarness.SHOTS.add(client("s15c_palette", 40, minecraft -> {
            inventory.mouseClicked(at(inventory, 142 + 6.5d, -17 + 6.5d), false);
            inventory.mouseReleased(at(inventory, 142 + 6.5d, -17 + 6.5d));
            return null;
        }));
        // 16. chaque menu du catalogue s'ouvre sans erreur, le selecteur compris
        ShotHarness.SHOTS.add(server("s16_cibles", 60, player -> {
            player.closeContainer();
            int failures = 0;
            for (Shortcuts.Entry entry : Shortcuts.all()) {
                try {
                    HubController.openTarget(player, entry.target());
                } catch (Throwable t) {
                    failures++;
                    LOG.error("dohy-shots: ECHEC ouverture " + entry.target(), t);
                }
            }
            HubController.openTarget(player, "serveurs");
            open("cible serveurs", player, ServerSelector.INSTANCE.id());
            LOG.info("dohy-shots: CIBLES {} ouvertes, {} echecs", Shortcuts.all().size(), failures);
        }));
        ShotHarness.SHOTS.add(server("fin", 20, player -> player.closeContainer()));
    }
}
