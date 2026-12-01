package fr.atraxterra.dohy.earth.explore;

import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.ui.view.MenuView;
import fr.atraxterra.dohy.ui.view.MenuView.Card;
import fr.atraxterra.dohy.util.MoneyFormat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Les contrats d'exploration dans la page Contrats : EXPLORATION, les trois destinations du jour
 * (une ligne chacune : le lieu, son pays, ou il est d'ici, ce qu'il paie ; clic droit pour en
 * changer une fois par jour), et CARNET DE VOYAGE (les lieux visites, le prochain palier, les
 * derniers lieux). Rien sans carte de la Terre.
 */
public final class ExploreMenu {

    private static final String CHANGE = "explore:change:";

    private ExploreMenu() {
    }

    /** Les deux sections, ou aucune hors d'une carte de la Terre. */
    public static List<MenuView.Section> sections(ServerPlayer player) {
        if (!Exploration.active()) {
            return List.of();
        }
        Exploration.refresh(player);
        ExploreData data = Exploration.data(player);
        int[] origin = Exploration.origin(player, data);
        List<Card> destinations = new ArrayList<>();
        List<ExploreData.Destination> drawn = data.day() == ContractApi.today() ? data.destinations() : List.of();
        for (int index = 0; index < drawn.size(); index++) {
            Card card = card(player, data, drawn.get(index), index, origin);
            if (card != null) {
                destinations.add(card);
            }
        }
        if (destinations.isEmpty()) {
            destinations.add(Card.of(new ItemStack(Items.COMPASS), "Aucune destination", List.of(
                    "Le tirage se fait sur la carte de la Terre", "Rends-toi dans le monde, puis reviens ici"))
                    .state(MenuView.DISABLED));
        }
        return List.of(
                new MenuView.Section("EXPLORATION", "resources", MenuView.ROWS, destinations),
                new MenuView.Section("CARNET DE VOYAGE", "upgrade", MenuView.GRID, carnet(data)));
    }

    private static Card card(ServerPlayer player, ExploreData data, ExploreData.Destination destination, int index,
                             int[] origin) {
        ExploreConfig.Placed placed = ExploreConfig.placed(destination.place());
        if (placed == null) {
            return null;
        }
        ExploreConfig.Band band = ExploreConfig.band(destination.band());
        int color = band == null ? 0xFF2BC4C4 : band.color();
        String country = Exploration.country(placed);
        String head = (band == null ? "" : band.label() + "  ·  ") + (country.isEmpty() ? "" : country + "  ·  ");
        List<String> tooltip = new ArrayList<>();
        tooltip.add("x " + placed.x() + "   z " + placed.z());
        if (destination.done()) {
            return Card.of(Exploration.icon(destination.band()), placed.place().name(), List.of(
                            head + "atteinte", "Recompense versee"))
                    .accent(color).badge("ATTEINTE").progress(1, 1).state(MenuView.DONE).tooltip(tooltip);
        }
        boolean first = !data.visited(destination.place());
        long reward = Exploration.reward(player, destination, first);
        double now = origin == null ? destination.distance() : placed.distance(origin[0], origin[1]);
        String where = origin == null ? Exploration.distance(destination.distance())
                : Exploration.where(placed, origin[0], origin[1]);
        tooltip.add("Repere sur l'atlas (M) et a l'ecran");
        tooltip.add("Atteinte a " + ExploreConfig.config().radius() + " blocs du lieu");
        boolean change = data.changed() != ContractApi.today();
        if (!change) {
            tooltip.add("Destination deja changee aujourd'hui");
        }
        Card card = Card.of(Exploration.icon(destination.band()), placed.place().name(), List.of(
                        head + where,
                        "Recompense " + MoneyFormat.exact(reward) + (first ? "  ·  premiere visite" : "")))
                .accent(color)
                .badge(MoneyFormat.shortForm(reward) + " $")
                .progress(Math.max(0L, Math.round(destination.distance() - now)), Math.max(1, destination.distance()))
                .tooltip(tooltip);
        return change ? card.right(CHANGE + index + "|changer de destination") : card;
    }

    /** Le carnet : combien de lieux, le prochain palier, les derniers lieux. */
    private static List<Card> carnet(ExploreData data) {
        int count = data.visitedCount();
        int total = ExploreConfig.placed().size();
        List<Card> cards = new ArrayList<>();
        cards.add(Card.of(new ItemStack(Items.MAP), Exploration.places(count) + " au carnet", List.of(
                        "Sur " + Exploration.places(total) + " de la carte",
                        "Tout lieu passe a " + ExploreConfig.config().radius() + " blocs y entre"))
                .accent(0xFFFAC400).progress(count, Math.max(1, total)));

        ExploreConfig.Milestone next = null;
        List<String> ladder = new ArrayList<>();
        for (ExploreConfig.Milestone milestone : ExploreConfig.config().milestones()) {
            boolean paid = milestone.places() <= data.paid();
            ladder.add((paid ? "✔ " : "") + Exploration.places(milestone.places()) + " : "
                    + MoneyFormat.exact(milestone.money()));
            if (!paid && next == null) {
                next = milestone;
            }
        }
        if (next != null) {
            cards.add(Card.of(new ItemStack(Items.EMERALD), "Palier " + Exploration.places(next.places()), List.of(
                            count + " / " + next.places(), "Prime " + MoneyFormat.exact(next.money())))
                    .accent(0xFFB65BD9).badge(MoneyFormat.shortForm(next.money()) + " $")
                    .progress(count, next.places()).tooltip(ladder));
        } else if (!ladder.isEmpty()) {
            cards.add(Card.of(new ItemStack(Items.EMERALD), "Tous les paliers", List.of("Le carnet a tout paye",
                    "Continue pour le plaisir")).accent(0xFFB65BD9).state(MenuView.DONE).tooltip(ladder));
        }

        List<String> latest = new ArrayList<>();
        for (String id : data.latest(2)) {
            ExploreConfig.Placed placed = ExploreConfig.placed(id);
            if (placed != null) {
                String country = Exploration.country(placed);
                latest.add(placed.place().name() + (country.isEmpty() ? "" : "  ·  " + country));
            }
        }
        if (latest.isEmpty()) {
            cards.add(Card.of(new ItemStack(Items.PAINTING), "Derniers lieux", List.of("Aucun lieu encore",
                    "Passe pres d'une ville, d'un site")).state(MenuView.DISABLED));
        } else {
            cards.add(Card.of(new ItemStack(Items.PAINTING), "Derniers lieux", latest).accent(0xFF2BC4C4));
        }
        return cards;
    }

    /** Vrai si la cle est celle d'une carte de l'exploration. */
    public static boolean handles(String key) {
        return key.startsWith(CHANGE);
    }

    /** Le clic droit d'une destination : en changer. Rend le refus, ou {@code null}. */
    public static String act(ServerPlayer player, String key) {
        if (!key.startsWith(CHANGE)) {
            return "Action inconnue";
        }
        try {
            return Exploration.change(player, Integer.parseInt(key.substring(CHANGE.length())));
        } catch (NumberFormatException error) {
            return "Action inconnue";
        }
    }
}
