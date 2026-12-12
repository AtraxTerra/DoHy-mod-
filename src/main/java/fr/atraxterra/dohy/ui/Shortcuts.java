package fr.atraxterra.dohy.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Les menus qu'on ouvre d'un clic : leur nom, leur icone, une ligne qui dit ce qu'on y
 * trouve.
 *
 * <p>Une seule liste pour trois endroits : les icones du menu principal ({@code /menu}),
 * la colonne de raccourcis de l'inventaire, que le joueur compose lui-meme en y
 * glissant les icones qu'il veut, et la liste fermee des menus que le client peut
 * demander ({@code HubController#openTarget}). Un menu ajoute ici apparait donc
 * partout a la fois.
 *
 * <p>Les icones sont des textures du kit ({@code textures/gui/kit/}) : les cinq de la
 * colonne d'origine ({@code inv_*}) viennent de la maquette, les autres sont dessinees
 * par {@code tools/menu_icons.py}. L'ordre est celui de la barre laterale.
 */
public final class Shortcuts {

    /**
     * Un menu.
     *
     * @param target le nom du menu, tel que le serveur l'ouvre
     * @param label  son nom, sous l'icone
     * @param hint   ce qu'on y trouve, dans la bulle
     * @param icon   la texture du kit, sans dossier ni extension
     * @param accent la couleur du halo au survol
     */
    public record Entry(String target, String label, String hint, String icon, int accent) {
    }

    private static final Map<String, Entry> ALL = new LinkedHashMap<>();

    /** La colonne de l'inventaire avant que le joueur la change : celle d'origine. */
    public static final List<String> DEFAULT = List.of("shop", "contracts", "bank", "faction", "jobs");

    /** Les cases de la colonne. */
    public static final int SLOTS = 5;

    static {
        // Le voyage : le selecteur de serveurs, comme la boussole du hub de Paladium
        add("serveurs", "Serveurs", "Spawn, Terre, minage, Landes, en un clic", "menu_servers", 0xFF2BC4C4);
        // Le commerce
        add("shop", "Commerce", "Acheter au shop, par categorie", "inv_shop", 0xFFEF3926);
        add("sell", "Vendre", "Vendre au shop ce que tu portes", "menu_sell", 0xFFFAC400);
        add("boutique", "Boutique", "Grades, boosters, boxes", "menu_boutique", 0xFFEC4FB5);
        add("market", "Hotel des ventes", "Entre joueurs, raretes du jour", "menu_market", 0xFFB07A48);
        add("bank", "Banque", "Epargne et interets", "inv_bank", 0xFF22E558);
        add("clicker", "Clicker", "Nourris les namuus, meme deconnecte", "menu_clicker", 0xFFFAC400);
        // Les objectifs
        add("contracts", "Contrats", "Quotidiens et hebdomadaires", "inv_contracts", 0xFF2F5BEA);
        add("pass", "Pass du mois", "Un mois, 35 niveaux, une relique", "menu_pass", 0xFFEC4FB5);
        add("lucky", "Lucky Pass", "Un lancer gratuit par jour", "menu_lucky", 0xFF22E558);
        add("loyalty", "Fidelite", "Sept jours de cadeaux et le Gashapon", "menu_loyalty", 0xFFEF3926);
        add("achievements", "Succes", "Une prime par succes", "menu_achievements", 0xFFFAC400);
        add("collections", "Collections", "Recolter fait monter, 25 paliers", "menu_collections", 0xFF2BC4C4);
        add("museum", "Musee", "Des dons definitifs, un bonus par aile", "menu_museum", 0xFFB0B0B0);
        // Les metiers
        add("jobs", "Metiers", "Niveaux, deblocages, primes", "inv_jobs", 0xFFFF6F00);
        add("altar", "Boss de metier", "L'offrande a l'autel, le gardien", "menu_altar", 0xFFB45CF2);
        // Le personnage
        add("rpg", "Profil RPG", "Niveau, points de competence", "menu_rpg", 0xFFF3445D);
        add("grades", "Grade", "Heros, Legende, Divinite, Premium", "menu_grades", 0xFFFAC400);
        add("kits", "Kits", "Le kit de depart et ceux des grades", "menu_kits", 0xFFB07A48);
        add("upgrades", "Ameliorations", "Des achats definitifs, huit branches", "menu_upgrades", 0xFF22E558);
        add("pet", "Familier", "Ses competences, sa roue", "menu_pet", 0xFFFF9F1C);
        add("teammate", "Coequipier", "Un bot joueur a tes cotes", "menu_teammate", 0xFF22E558);
        // La nation
        add("faction", "Nation", "Ta nation, ses terres, son rang", "inv_faction", 0xFFEC4FB5);
        add("trixium", "Concours Trixium", "Un classement chaque mois", "menu_trixium", 0xFF2BC4C4);
        // L'aide
        add("encyclopedia", "Encyclopedie", "Tout Berskar, fiche par fiche (touche J)", "menu_encyclopedia",
                0xFFEF3926);
        add("plans", "Plans", "Des hologrammes pour batir sans erreur", "menu_plans", 0xFF4DA3F5);
    }

    private Shortcuts() {
    }

    private static void add(String target, String label, String hint, String icon, int accent) {
        ALL.put(target, new Entry(target, label, hint, icon, accent));
    }

    /** Tous les menus, dans l'ordre de la barre laterale. */
    public static List<Entry> all() {
        return List.copyOf(ALL.values());
    }

    /** Le menu de ce nom, ou {@code null}. */
    public static Entry find(String target) {
        return target == null ? null : ALL.get(target);
    }

    /** Les noms de tous les menus : ceux que le client a le droit de demander. */
    public static Set<String> targets() {
        return Set.copyOf(ALL.keySet());
    }

    /**
     * Une colonne lue d'un fichier, remise en ordre : exactement {@link #SLOTS} cases,
     * chacune un menu connu ou vide (""), et jamais deux fois le meme.
     */
    public static List<String> clean(List<String> slots) {
        List<String> result = new ArrayList<>();
        for (int index = 0; index < SLOTS; index++) {
            String target = slots != null && index < slots.size() ? slots.get(index) : "";
            result.add(target != null && ALL.containsKey(target) && !result.contains(target) ? target : "");
        }
        return result;
    }
}
