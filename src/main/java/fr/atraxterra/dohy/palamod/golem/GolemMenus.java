package fr.atraxterra.dohy.palamod.golem;

import fr.atraxterra.dohy.palamod.PalaItems;
import fr.atraxterra.dohy.palamod.equipment.PalaEquipment;
import fr.atraxterra.dohy.ui.menu.MenuController;
import fr.atraxterra.dohy.ui.view.MenuView.Card;
import fr.atraxterra.dohy.ui.view.MenuView;
import fr.atraxterra.dohy.ui.view.UiNet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Les ecrans du golem gardien. L'accueil et le stockage sont ceux de Paladium
 * ({@link GolemMainMenu}, {@link GolemStorageMenu}, depuis le 2026-12-04) ; l'arbre de
 * competences et les choix restent dans le kit d'interface, avec un onglet qui
 * ramene a l'accueil.
 */
public final class GolemMenus {

    /** Le golem que chaque joueur regarde. */
    private static final Map<UUID, GuardianGolem> GOLEMS = new ConcurrentHashMap<>();

    private GolemMenus() {
    }

    public static void openMain(ServerPlayer player, GuardianGolem golem) {
        GOLEMS.put(player.getUUID(), golem);
        UiNet.forget(player);
        GolemMainMenu.open(player, golem);
    }

    static void openTree(ServerPlayer player, GuardianGolem golem) {
        GOLEMS.put(player.getUUID(), golem);
        Tree.INSTANCE.open(player);
    }

    static void openChoices(ServerPlayer player, GuardianGolem golem) {
        GOLEMS.put(player.getUUID(), golem);
        Choices.INSTANCE.open(player);
    }

    static boolean usable(ServerPlayer player, GuardianGolem golem) {
        return golem != null && golem.isAlive() && !golem.has(GolemUpgrade.MAD_GOLEM)
                && player.distanceToSqr(golem) <= GuardianGolem.MENU_RANGE * GuardianGolem.MENU_RANGE * 4;
    }

    public static void openStorage(ServerPlayer player, GuardianGolem golem) {
        UiNet.forget(player);
        GolemStorageMenu.open(player, golem);
    }

    /** Les choix ne s'ouvrent qu'une fois une competence a choix acquise. */
    static boolean choicesAvailable(GuardianGolem golem) {
        for (GolemChoice choice : GolemChoice.values()) {
            if (golem.has(choice.gate())) {
                return true;
            }
        }
        return false;
    }

    /** Une description en deux lignes au plus, coupee aux espaces. */
    static List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > width && lines.isEmpty()) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append(word);
        }
        lines.add(line.toString());
        return lines;
    }

    /**
     * Les pages du golem, en onglets : chacune reverifie que le golem est a portee. Le stockage n'est
     * la qu'avec Stockeur, comme le bouton de l'ecran du golem ; l'arbre et le menu des choix de
     * Paladium ({@code GolemTreeScreen}, {@code GolemChoiceScreen}) lisent ces onglets.
     */
    private static List<MenuView.Tab> tabs(String active, GuardianGolem golem) {
        List<MenuView.Tab> tabs = new ArrayList<>();
        tabs.add(new MenuView.Tab("Golem", "tab:golem_main", "golem_main".equals(active), ""));
        tabs.add(new MenuView.Tab("Arbre", "tab:golem_tree", "golem_tree".equals(active), ""));
        tabs.add(new MenuView.Tab("Comportement", "tab:golem_choices", "golem_choices".equals(active), ""));
        if (golem != null && golem.has(GolemUpgrade.STOCKAGE)) {
            tabs.add(new MenuView.Tab("Stockage", "tab:golem_storage", false, ""));
        }
        return tabs;
    }

    /** Les controleurs du golem verifient tous que le golem est la et a portee. */
    private abstract static class GolemScreen extends MenuController {
        GolemScreen(String path) {
            super(path);
        }

        GuardianGolem golem(ServerPlayer player) {
            GuardianGolem golem = GOLEMS.get(player.getUUID());
            return usable(player, golem) ? golem : null;
        }

        @Override
        protected void back(ServerPlayer player) {
            Main.INSTANCE.open(player);
        }
    }

    // -- Accueil ---------------------------------------------------------------

    /**
     * L'onglet « Golem » des pages du kit : il rouvre l'ecran de Paladium ({@link GolemMainMenu}),
     * qui montre ce que montrait l'ancienne page (niveau, XP, vie, degats, points, proprietaire,
     * liste blanche, chargement) et ouvre les autres pages.
     */
    public static final class Main extends GolemScreen {
        public static final Main INSTANCE = new Main();

        private Main() {
            super("golem_main");
        }

        @Override
        public void open(ServerPlayer player) {
            GuardianGolem golem = golem(player);
            if (golem == null) {
                UiNet.close(player);
                return;
            }
            openMain(player, golem);
        }

        @Override
        public MenuView view(ServerPlayer player) {
            return new MenuView(id(), "Golem gardien", "", List.of(), List.of(), false)
                    .withTabs(tabs("golem_main", golem(player)));
        }

        @Override
        protected void card(ServerPlayer player, String key, int button) {
        }
    }

    // -- Stockage ----------------------------------------------------------

    /** L'onglet « Stockage » des pages du kit et le bouton de l'arbre : le stockage de Paladium. */
    public static final class StorageTab extends GolemScreen {
        public static final StorageTab INSTANCE = new StorageTab();

        private StorageTab() {
            super("golem_storage");
        }

        @Override
        public void open(ServerPlayer player) {
            GuardianGolem golem = golem(player);
            if (golem == null || !golem.has(GolemUpgrade.STOCKAGE)) {
                UiNet.close(player);
                return;
            }
            openStorage(player, golem);
        }

        @Override
        public MenuView view(ServerPlayer player) {
            return new MenuView(id(), "Stockage du golem", "", List.of(), List.of(), true);
        }

        @Override
        protected void card(ServerPlayer player, String key, int button) {
        }
    }

    // -- Arbre -------------------------------------------------------------

    public static final class Tree extends GolemScreen {
        public static final Tree INSTANCE = new Tree();

        private Tree() {
            super("golem_tree");
        }

        @Override
        public MenuView view(ServerPlayer player) {
            GuardianGolem golem = GOLEMS.get(player.getUUID());
            if (golem == null) {
                return new MenuView(id(), "Arbre", "", List.of(), List.of(), true);
            }
            List<MenuView.Section> sections = new ArrayList<>();
            for (GolemUpgrade.Branch branch : GolemUpgrade.Branch.values()) {
                List<Card> cards = new ArrayList<>();
                for (GolemUpgrade upgrade : GolemUpgrade.values()) {
                    if (upgrade.branch() != branch) {
                        continue;
                    }
                    boolean owned = golem.has(upgrade);
                    boolean buyable = golem.canBuy(upgrade);
                    List<String> tooltip = new ArrayList<>();
                    tooltip.add(upgrade.description());
                    if (upgrade.parent() != null) {
                        tooltip.add("Pre-requis : " + upgrade.parent().label());
                    }
                    Card card = Card.of(new ItemStack(iconItem(upgrade)), upgrade.label(), List.of(
                                    upgrade.cost() + " point" + (upgrade.cost() > 1 ? "s" : ""),
                                    owned ? "Acquise" : buyable ? "Disponible" : "Indisponible"))
                            .badge(String.valueOf(upgrade.cost())).tooltip(tooltip);
                    if (owned) {
                        card = card.state(MenuView.DONE);
                    } else if (buyable) {
                        card = card.accent(0xFFFAC400).action("buy:" + upgrade.name() + "|acheter");
                    } else {
                        card = card.state(MenuView.DISABLED);
                    }
                    cards.add(card);
                }
                if (!cards.isEmpty()) {
                    sections.add(new MenuView.Section(branchName(branch), "upgrade", MenuView.GRID, cards));
                }
            }
            List<MenuView.Stat> stats = List.of(new MenuView.Stat("POINTS", String.valueOf(golem.points()),
                    0xFF22E558));
            return new MenuView(id(), "Arbre du golem", "Un point par niveau du golem", stats,
                    sections, true).withTabs(tabs("golem_tree", golem));
        }

        private static String branchName(GolemUpgrade.Branch branch) {
            return switch (branch.ordinal()) {
                case 0 -> "RACINE";
                case 1 -> "BRANCHE UTILITAIRE";
                case 2 -> "BRANCHE GUERRE";
                default -> "BRANCHE FERMIER";
            };
        }

        @Override
        protected void card(ServerPlayer player, String key, int button) {
            GuardianGolem golem = golem(player);
            if (golem == null) {
                UiNet.close(player);
                return;
            }
            if (!key.startsWith("buy:")) {
                return;
            }
            GolemUpgrade upgrade;
            try {
                upgrade = GolemUpgrade.valueOf(key.substring(4));
            } catch (IllegalArgumentException unknown) {
                return;
            }
            if (golem.has(upgrade)) {
                return;
            }
            if (!golem.canManage(player) || !golem.buy(upgrade)) {
                failure(player);
                return;
            }
            success(player);
            if (upgrade == GolemUpgrade.MAD_GOLEM) {
                UiNet.close(player);
            }
        }
    }

    /** {@code ModGuardianUpgrades} : les icones de l'original, au plus proche. */
    static Item iconItem(GolemUpgrade upgrade) {
        return switch (upgrade) {
            case GOLEMANCY -> Items.GOLDEN_APPLE;
            case UTILS -> Items.NETHER_STAR;
            case WAR -> Items.DIAMOND_SWORD;
            case FARMER -> Items.DIAMOND_HOE;
            case INNOVATIVE -> Items.BOOK;
            case GREEDY -> Items.COOKED_BEEF;
            case MECAGOLEM -> Items.REDSTONE;
            case DISCREET -> Items.ENDER_PEARL;
            case INBOX -> PalaGolem.MINI_GOLEM.get();
            case STOCKAGE -> Items.CHEST;
            case HOUSEWORK -> Items.PAPER;
            case WITHER_HUNTER -> Items.WITHER_SKELETON_SKULL;
            case FIGHTER -> PalaEquipment.PALADIUM_SWORD.get();
            case BERSERKER -> Items.GOLDEN_CARROT;
            case FIGHTER2 -> PalaEquipment.GREEN_PALADIUM_SWORD.get();
            case ADVANCED_RESISTANCE -> PalaEquipment.PALADIUM_CHESTPLATE.get();
            case SPECIALIZED_RESISTANCE -> Items.POTION;
            case CARNAGE -> Items.FEATHER;
            case ACCELERATION -> PalaItems.SPEED_ORB.get();
            case LAST_BREATH -> Items.TOTEM_OF_UNDYING;
            case MAD_GOLEM -> Items.TNT;
            case MAGICIAN -> Items.BOW;
            case DESYNCHRONIZATION -> Items.PLAYER_HEAD;
            case PACIFICATION -> Items.WOODEN_HOE;
            case INDUSTRIAL_REGIME -> PalaGolem.CROQUETTE.get();
            case IRON_MAKER -> Items.IRON_INGOT;
            case AMETHYST_MAKER -> PalaItems.AMETHYST_INGOT.get();
            case TITANE_MAKER -> PalaItems.TITANE_INGOT.get();
            case PALADIUM_MAKER -> PalaItems.PALADIUM_INGOT.get();
            case SHIELD -> Items.SHIELD;
        };
    }

    // -- Choix ---------------------------------------------------------------

    public static final class Choices extends GolemScreen {
        public static final Choices INSTANCE = new Choices();

        private Choices() {
            super("golem_choices");
        }

        @Override
        public MenuView view(ServerPlayer player) {
            GuardianGolem golem = GOLEMS.get(player.getUUID());
            List<MenuView.Section> sections = new ArrayList<>();
            if (golem != null) {
                // Toutes les categories, comme le menu de Paladium : celles dont la competence manque
                // sont fermees (cartes grisees, sans action).
                for (GolemChoice choice : GolemChoice.values()) {
                    boolean open = golem.has(choice.gate());
                    List<Card> cards = new ArrayList<>();
                    for (int option = 1; option <= choice.options(); option++) {
                        boolean active = open && golem.choice(choice) == option;
                        Card card = Card.of(new ItemStack(active ? Items.EMERALD : Items.FLINT),
                                        active ? "Option " + option + " · choisie" : "Option " + option,
                                        wrap(choice.option(option), 34))
                                .tooltip(List.of(choice.option(option), !open
                                        ? "Il faut la competence " + choice.gate().label()
                                        : active ? "Choisi" : "Clic : choisir"));
                        String action = "choice:" + choice.name() + ":" + option + "|choisir";
                        cards.add(!open ? card.state(MenuView.DISABLED) : active ? card.state(MenuView.DONE)
                                : card.accent(0xFF2F5BEA).action(action));
                    }
                    sections.add(new MenuView.Section(choice.label().toUpperCase(Locale.ROOT), "craft",
                            MenuView.GRID, cards));
                }
            }
            return new MenuView(id(), "Choix du golem", "", List.of(), sections, true)
                    .withTabs(tabs("golem_choices", golem));
        }

        @Override
        protected void card(ServerPlayer player, String key, int button) {
            GuardianGolem golem = golem(player);
            if (golem == null) {
                UiNet.close(player);
                return;
            }
            String[] parts = key.split(":");
            if (parts.length != 3 || !parts[0].equals("choice")) {
                return;
            }
            GolemChoice choice;
            int option;
            try {
                choice = GolemChoice.valueOf(parts[1]);
                option = Integer.parseInt(parts[2]);
            } catch (IllegalArgumentException malformed) {
                return;
            }
            if (golem.has(choice.gate()) && option >= 1 && option <= choice.options() && golem.canManage(player)) {
                golem.setChoice(choice, option);
            }
        }
    }
}
