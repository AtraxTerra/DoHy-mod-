package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.mine.Landes;
import fr.atraxterra.dohy.ui.menu.MenuController;
import fr.atraxterra.dohy.ui.view.MenuView;
import fr.atraxterra.dohy.ui.view.MenuView.Card;
import fr.atraxterra.dohy.ui.view.UiNet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;

/**
 * Le contremaitre du spawn (borne MINE) : les cinq strates des Grottes de Fallendor, ouvertes ou
 * non, ce qu'il faut pour y descendre, et les Landes.
 */
public final class ForemanMenu extends MenuController {

    public static final ForemanMenu INSTANCE = new ForemanMenu();

    private ForemanMenu() {
        super("foreman");
    }

    @Override
    public MenuView view(ServerPlayer player) {
        FallendorData data = Fallendor.data(player);
        int pickaxe = bestGodLevel(player);

        List<Card> strata = new ArrayList<>();
        for (Stratum stratum : Stratum.values()) {
            int index = stratum.ordinal();
            boolean open = index <= data.unlocked();
            List<String> lines = new ArrayList<>();
            lines.add(stratum.hazard().need());
            if (open) {
                lines.add(stratum.wall() > 0 ? "Mur du fond : pioche niv. " + stratum.wall() : "La plus profonde");
            } else {
                Stratum before = Stratum.of(index - 1);
                lines.add("Fermee : mur de la strate " + (index) + ", pioche niv. " + before.wall());
            }
            List<String> tooltip = new ArrayList<>();
            tooltip.add("Ressources : " + String.join(", ", stratum.resourceNames()));
            tooltip.add("Et les autres minerais, plus rares");
            tooltip.add("Creatures : 10 XP de Mineur chacune");
            tooltip.add("Mourir ici ne fait rien perdre");
            Card card = Card.of(new ItemStack(stratum.icon()), stratum.title(), lines).accent(stratum.color())
                    .tooltip(tooltip);
            if (open) {
                card = card.action("go:" + index + "|descendre").badge(index == data.last() ? "DERNIERE" : "");
            } else {
                card = card.state(MenuView.DISABLED);
            }
            strata.add(card);
        }

        // L'ecran des strates de la V13 : la carte des strates, et ce que chaque strate contient.
        strata.add(Card.of(new ItemStack(DoHyFallendor.PANEL_ITEM.get()), "Panneau des strates",
                        List.of("Minerais, geodes, creatures", "et l'equipement de chacune"))
                .accent(0xFF5FD8E8).action("strata|voir"));

        List<Card> landes = new ArrayList<>();
        if (Landes.inLandes(player)) {
            landes.add(Card.of(new ItemStack(Items.COMPASS), "Retour au spawn", List.of("", "ou /spawn"))
                    .accent(0xFFFF5A4A).action("leave|rentrer"));
        } else {
            landes.add(Card.of(new ItemStack(Items.OAK_SAPLING), "Les Landes", List.of(
                            "Monde de farm, biomes varies",
                            "Remise a neuf a " + Landes.nextResetHour() + " h"))
                    .accent(0xFF22E558).action("landes|y aller")
                    .tooltip(List.of("Bois, minerais, salles a spawner du Chasseur",
                            "Mourir aux Landes ne fait rien perdre",
                            "Sortie : la borne RETOUR ou /spawn")));
        }

        List<Card> gear = new ArrayList<>();
        gear.add(Card.of(new ItemStack(fr.atraxterra.dohy.underground.DoHyUnderground.GAS_MASK.get()),
                "Masque a gaz", List.of("Strate toxique", "Filtre : " + reserve(data.filter())))
                .accent(Stratum.TOXIQUE.color()));
        gear.add(Card.of(new ItemStack(DoHyFallendor.DIVING_HELMET.get()), "Scaphandre",
                List.of("Strate aquatique", "Oxygene : " + reserve(data.oxygen())))
                .accent(Stratum.AQUATIQUE.color()));
        gear.add(Card.of(new ItemStack(DoHyFallendor.THERMAL_HELMET.get()), "Combinaison thermique",
                List.of("Strate volcanique", "Refroidissement : " + reserve(data.cooling())))
                .accent(Stratum.VOLCANIQUE.color()));
        gear.add(Card.of(new ItemStack(DoHyFallendor.CRACKER_ITEM.get()), "Broyeur de geodes",
                List.of("Une geode a la fois", "Elle ressort pre-ouverte"))
                .accent(0xFFC77B3B));
        gear.add(Card.of(new ItemStack(DoHyFallendor.CRUSHER_ITEM.get()), "Concasseur de geodes",
                List.of("Pre-ouvre les geodes", "Fuel : charbon mixte"))
                .accent(0xFF9B6BFF)
                .tooltip(List.of("Une geode pre-ouverte, clic droit : son butin",
                        "Parfois un endium tellurique : une pepite d'endium")));

        List<MenuView.Stat> stats = List.of(
                new MenuView.Stat("MINEUR", "NIV. " + JobApi.level(player, Job.MINER), 0xFFFFFFFF),
                new MenuView.Stat("PIOCHE DES DIEUX", pickaxe > 0 ? "NIV. " + pickaxe : "AUCUNE",
                        pickaxe > 0 ? 0xFFFAC400 : 0xFFB8BCC6),
                new MenuView.Stat("STRATE", (data.unlocked() + 1) + " / " + Stratum.COUNT, 0xFF5FD8E8));
        List<MenuView.Section> sections = new ArrayList<>();
        sections.add(new MenuView.Section("GROTTES DE FALLENDOR", "resources", MenuView.GRID, strata));
        sections.add(new MenuView.Section("LES LANDES", "upgrade", MenuView.GRID, landes));
        sections.add(new MenuView.Section("EQUIPEMENT", "resources", MenuView.GRID, gear));
        if (data.hasSecret()) {
            long left = Math.max(0L, data.secretUntil() - System.currentTimeMillis()) / 1000L;
            sections.add(new MenuView.Section("ZONE SECRETE", "resources", MenuView.GRID, List.of(
                    Card.of(new ItemStack(Items.CHEST), "Un coffre t'attend", List.of(
                            "Strate " + Stratum.of(data.secretStratum() & 7).title(),
                            "Se referme dans " + Fallendor.clock((int) left)))
                            .accent(0xFFEC4FB5))));
        }
        return new MenuView(id(), "Contremaitre", "", stats, sections, true);
    }

    private static String reserve(int seconds) {
        return seconds > 0 ? Fallendor.clock(seconds) + " en cours" : "a remplacer";
    }

    /** Le meilleur niveau de pioche des dieux du sac. */
    private static int bestGodLevel(ServerPlayer player) {
        int best = 0;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            best = Math.max(best, Fallendor.godLevel(inventory.getItem(slot)));
        }
        return best;
    }

    @Override
    protected void card(ServerPlayer player, String key, int button) {
        if (key.startsWith("go:")) {
            int stratum;
            try {
                stratum = Integer.parseInt(key.substring(3));
            } catch (NumberFormatException error) {
                return;
            }
            UiNet.close(player);
            Fallendor.enter(player, Math.clamp(stratum, 0, Stratum.COUNT - 1));
        } else if ("strata".equals(key)) {
            StrataScreens.open(player);
        } else if ("landes".equals(key)) {
            UiNet.close(player);
            Landes.enter(player);
        } else if ("leave".equals(key)) {
            UiNet.close(player);
            Landes.leave(player);
        }
    }
}
