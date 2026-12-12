package fr.atraxterra.dohy.client.ui.shell;

import fr.atraxterra.dohy.client.ui.Ui;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * La navigation de la barre laterale, sur deux niveaux : sept rubriques toujours
 * visibles, et les pages de la rubrique ouverte, depliees dessous.
 *
 * <p>Avant, vingt et une entrees s'alignaient sous six intertitres, et la nation
 * ajoutait neuf onglets en haut de ses pages : on ne savait plus ou chercher. Une
 * rubrique fermee ne montre que son nom ; un clic ouvre sa premiere page et deplie
 * les autres. Les onglets qui menent d'un menu a l'autre (ceux du commerce et de la
 * nation) sont devenus ces pages : la rangee d'onglets en haut d'une page ne garde que
 * les filtres (categories, ailes du musee, metiers).
 *
 * <p>Chaque page demande au serveur d'ouvrir son menu (verbe {@code nav}) ; le serveur
 * verifie le nom contre sa propre liste. Les pastilles (contrats restants, pass a
 * recuperer...) arrivent du serveur avec chaque vue ({@code UiNet.Nav}), et avec elles
 * les drapeaux ({@code @nation} : le joueur a une nation).
 */
public final class Nav {

    /**
     * Une page : sa cle (celle de sa pastille), son libelle, le menu que le serveur ouvre,
     * et l'onglet qu'elle remplace ({@code tab:chemin}, vide si aucun). Une page de la
     * nation ne se montre qu'a ses membres.
     */
    public record Item(String key, String label, String target, String tab, boolean nation) {
    }

    /** Une rubrique : son icone et ses pages ; avec une seule page, c'est une entree simple. */
    public record Section(String key, String label, Supplier<ItemStack> icon, List<Item> items) {

        public boolean single() {
            return items.size() == 1;
        }
    }

    public static final List<Section> SECTIONS = List.of(
            new Section("accueil", "Accueil", () -> ItemStack.EMPTY, List.of(page("accueil", "Accueil", "hub"))),
            // Le selecteur de serveurs : les lieux du jeu, comme la boussole du hub de Paladium.
            new Section("serveurs", "Serveurs", () -> new ItemStack(Items.COMPASS),
                    List.of(page("serveurs", "Serveurs", "serveurs"))),
            // Le commerce : ses quatre onglets sont ses pages (« Acheter » et « Vendre » disent
            // ce qu'on y fait), puis la banque et le clicker, l'argent qui travaille.
            new Section("commerce", "Commerce", () -> new ItemStack(Items.EMERALD), List.of(
                    tab("acheter", "Acheter", "shop", "shop"),
                    tab("vendre", "Vendre", "sell", "sell"),
                    tab("boutique", "Boutique", "boutique", "boutique"),
                    tab("hdv", "Hotel des ventes", "market", "auction"),
                    page("banque", "Banque", "bank"),
                    page("clicker", "Clicker", "clicker"))),
            // Ce qui se termine et se recompense : le jour, le mois, la collection.
            new Section("objectifs", "Objectifs", () -> new ItemStack(Items.WRITABLE_BOOK), List.of(
                    page("contrats", "Contrats", "contracts"),
                    page("pass", "Pass du mois", "pass"),
                    page("succes", "Succes", "achievements"),
                    page("collections", "Collections", "collections"),
                    page("musee", "Musee", "museum"))),
            new Section("metiers", "Metiers", () -> new ItemStack(Items.IRON_PICKAXE), List.of(
                    page("metiers", "Mes metiers", "jobs"),
                    page("boss", "Boss de metier", "altar"))),
            new Section("personnage", "Personnage", () -> new ItemStack(Items.TOTEM_OF_UNDYING), List.of(
                    page("rpg", "Profil RPG", "rpg"),
                    page("grade", "Grade", "grades"),
                    page("kits", "Kits", "kits"),
                    page("ameliorations", "Ameliorations", "upgrades"),
                    page("familier", "Familier", "pet"),
                    page("coequipier", "Coequipier", "teammate"))),
            // La nation : ses neuf onglets sont ses pages (les membres seuls les voient), puis le
            // concours Trixium.
            new Section("nation", "Nation", () -> new ItemStack(Items.BANNER.pick(DyeColor.RED)), List.of(
                    tab("faction", "Vue d'ensemble", "faction", "faction"),
                    nation("territoire", "Territoire", "faction_claims"),
                    nation("organisation", "Organisation", "faction_organisation"),
                    nation("diplomatie", "Diplomatie", "faction_diplomacy"),
                    nation("technologies", "Technologies", "faction_tree"),
                    nation("entreprises", "Entreprises", "faction_enterprises"),
                    nation("economie", "Economie", "faction_bank"),
                    nation("events", "Events", "faction_events"),
                    nation("classement", "Classement", "faction_ranking"),
                    page("trixium", "Concours Trixium", "trixium"))),
            new Section("aide", "Aide", () -> new ItemStack(Items.KNOWLEDGE_BOOK), List.of(
                    page("encyclopedie", "Encyclopedie", "encyclopedia"),
                    page("plans", "Plans", "plans"))));

    /** Les vues rattachees a une page ; les autres (machines, enclos) s'ouvrent en panneau. */
    private static final Map<String, String> VIEWS = new HashMap<>();

    static {
        VIEWS.put("hub", "accueil");
        VIEWS.put("serveurs", "serveurs");
        VIEWS.put("shop", "acheter");
        VIEWS.put("sell", "vendre");
        VIEWS.put("boutique", "boutique");
        VIEWS.put("crate", "boutique");
        VIEWS.put("auction", "hdv");
        VIEWS.put("bank", "banque");
        VIEWS.put("clicker", "clicker");
        VIEWS.put("pass", "pass");
        VIEWS.put("contracts", "contrats");
        VIEWS.put("jobs", "metiers");
        VIEWS.put("job_detail", "metiers");
        VIEWS.put("collections", "collections");
        VIEWS.put("museum", "musee");
        VIEWS.put("autel", "boss");
        VIEWS.put("achievements", "succes");
        VIEWS.put("upgrades", "ameliorations");
        VIEWS.put("grades", "grade");
        VIEWS.put("kits", "kits");
        VIEWS.put("rpg", "rpg");
        VIEWS.put("pet", "familier");
        VIEWS.put("teammate", "coequipier");
        VIEWS.put("trixium", "trixium");
        VIEWS.put("encyclopedie", "encyclopedie");
        VIEWS.put("plan", "plans");
        // La guerre se lit aussi sans nation ; un membre y voit l'onglet Diplomatie allume.
        VIEWS.put("guerre", "faction");
        VIEWS.put("absence", "faction");
        VIEWS.put("chest_explorer", "faction");
        // Les pages de la nation ; une page de detail suit l'onglet allume de sa rangee.
        VIEWS.put("faction_claims", "territoire");
        VIEWS.put("faction_organisation", "organisation");
        VIEWS.put("faction_diplomacy", "diplomatie");
        VIEWS.put("faction_tree", "technologies");
        VIEWS.put("faction_enterprises", "entreprises");
        VIEWS.put("faction_bank", "economie");
        VIEWS.put("faction_events", "events");
        VIEWS.put("faction_ranking", "classement");
    }

    private static Map<String, String> badges = Map.of();
    private static int level = -1;

    private Nav() {
    }

    private static Item page(String key, String label, String target) {
        return new Item(key, label, target, "", false);
    }

    /** Une page qui tient lieu de l'onglet {@code tab:chemin} d'une rangee. */
    private static Item tab(String key, String label, String target, String path) {
        return new Item(key, label, target, "tab:" + path, false);
    }

    /** Une page de la nation : son menu porte le nom de son onglet. */
    private static Item nation(String key, String label, String path) {
        return new Item(key, label, path, "tab:" + path, true);
    }

    /** La page d'une vue, ou {@code null} : la vue s'ouvre alors en panneau, sans barre laterale. */
    public static Item of(Identifier view) {
        if (view == null) {
            return null;
        }
        String path = view.getPath();
        String key = VIEWS.get(path);
        if (key == null && (path.equals("faction") || path.startsWith("faction_"))) {
            key = "faction";
        }
        return key == null ? null : find(key);
    }

    public static Item find(String key) {
        for (Section section : SECTIONS) {
            for (Item item : section.items()) {
                if (item.key().equals(key)) {
                    return item;
                }
            }
        }
        return null;
    }

    /** La rubrique d'une page. */
    public static Section sectionOf(Item item) {
        for (Section section : SECTIONS) {
            if (section.items().contains(item)) {
                return section;
            }
        }
        return null;
    }

    /** La page d'une rubrique qui tient lieu de l'onglet {@code action}, ou {@code null}. */
    public static Item byTab(Section section, String action) {
        if (section == null || action == null || action.isEmpty()) {
            return null;
        }
        for (Item item : section.items()) {
            if (item.tab().equals(action)) {
                return item;
            }
        }
        return null;
    }

    /** Les pages a montrer : celles de la nation, a ses seuls membres. */
    public static List<Item> visible(Section section, boolean member) {
        List<Item> out = new ArrayList<>();
        for (Item item : section.items()) {
            if (!item.nation() || member) {
                out.add(item);
            }
        }
        return out;
    }

    /** Le libelle d'une page ; sans nation, la vue d'ensemble est « Ma nation » (la fonder). */
    public static String label(Item item, boolean member) {
        return item.key().equals("faction") && !member ? "Ma nation" : item.label();
    }

    /** L'etat recu du serveur. */
    public static void accept(Map<String, String> received, int globalLevel) {
        badges = Map.copyOf(received);
        level = globalLevel;
    }

    public static String badge(String key) {
        return badges.getOrDefault(key, "");
    }

    /** Un drapeau du serveur, sans pastille : {@code nation} quand le joueur a une nation. */
    public static boolean flag(String name) {
        return badges.containsKey("@" + name);
    }

    /** La couleur d'une pastille : jaune pour « pret », vert pour l'aide, rouge sinon. */
    public static int badgeColor(String key) {
        return switch (key) {
            case "boss" -> Ui.Theme.YELLOW;
            case "encyclopedie", "plans" -> Ui.Theme.GREEN;
            default -> Ui.Theme.RED;
        };
    }

    /** Le niveau global, ou -1 s'il n'est pas encore connu. */
    public static int level() {
        return level;
    }
}
