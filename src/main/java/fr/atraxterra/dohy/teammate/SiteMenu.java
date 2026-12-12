package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.ui.menu.MenuController;
import fr.atraxterra.dohy.ui.view.MenuView;
import fr.atraxterra.dohy.ui.view.MenuView.Card;
import fr.atraxterra.dohy.util.Plural;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Le menu du chantier (clic droit en l'air avec l'outil, la carte « Chantier » du coequipier,
 * {@code /bot chantier}) : la zone et sa hauteur, le bloc a poser, les ordres (creuser, sol, murs,
 * remplir, piece creuse) avec ce que chacun demande, et le chantier en cours.
 */
public final class SiteMenu extends MenuController {

    public static final SiteMenu INSTANCE = new SiteMenu();

    private static final int GREEN = 0xFF55FF55;
    private static final int RED = 0xFFE0533D;
    private static final int GOLD = 0xFFFFAA00;
    private static final int BLUE = 0xFF55AAFF;
    private static final int GRAY = 0xFFAAAAAA;
    /** Les blocs proposes : les plus abondants de son sac et des coffres. */
    private static final int BLOCKS = 11;

    /** La main qui tient l'outil, par joueur (le menu ouvert d'un clic droit en l'air). */
    private static final Map<UUID, InteractionHand> HANDS = new ConcurrentHashMap<>();

    private SiteMenu() {
        super("teammate_site");
    }

    public static void open(ServerPlayer player, InteractionHand hand) {
        HANDS.put(player.getUUID(), hand);
        INSTANCE.open(player);
    }

    /** L'outil ouvert : celui de la main notee, sinon celui que trouve {@link SiteTool#find}. */
    private static ItemStack tool(ServerPlayer player) {
        InteractionHand hand = HANDS.get(player.getUUID());
        if (hand != null && player.getItemInHand(hand).getItem() instanceof SiteTool) {
            return player.getItemInHand(hand);
        }
        return SiteTool.find(player);
    }

    @Override
    public MenuView view(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        BotRecord record = PlayerBots.of(player);
        BotPlayer bot = record == null ? null : PlayerBots.online(server, record);
        String name = record == null ? "ton coequipier" : record.name();
        ItemStack tool = tool(player);
        SiteMark mark = SiteTool.mark(tool);
        Item block = chosen(player, mark);

        List<MenuView.Stat> stats = List.of(
                new MenuView.Stat("ZONE", mark.size().toUpperCase(Locale.ROOT), mark.complete() ? GREEN : GRAY),
                new MenuView.Stat("HAUTEUR", mark.height() == 0 ? "AUTO" : String.valueOf(mark.height()), BLUE),
                new MenuView.Stat("BLOC", block == null ? "-" : BotSite.name(block).toUpperCase(Locale.ROOT), GOLD));

        List<MenuView.Section> sections = new ArrayList<>();
        if (tool.isEmpty()) {
            List<Card> cards = new ArrayList<>();
            cards.add(Card.of(new ItemStack(DoHyTeammates.SITE_TOOL.get()), "Outil de chantier", List.of(
                    "Baton, ficelle, lingot de fer", "Clic droit sur deux coins")).accent(GOLD));
            if (bot != null) {
                cards.add(Card.of(new ItemStack(Items.CRAFTING_TABLE), name + " le fabrique", List.of(
                        "Avec son sac et les coffres", "Il te l'apporte")).accent(GREEN).action("craft"));
            }
            sections.add(new MenuView.Section("IL TE FAUT L'OUTIL", "craft", MenuView.GRID, cards));
            sections.add(help(name));
            return new MenuView(id(), "Chantier", name, stats, sections, true);
        }

        BotRecord current = record;
        SiteJob job = current != null && current.order() == BotOrder.SITE ? current.mind().site().orElse(null) : null;
        if (job != null && bot != null) {
            String doing = bot.brain().siteDoing();
            List<Card> now = new ArrayList<>();
            now.add(Card.of(new ItemStack(job.shape().icon()), job.shape().label(), List.of(job.size(),
                    doing.length() > 60 ? doing.substring(0, 57) + "..." : doing)).accent(GREEN).badge("EN COURS"));
            now.add(Card.of(new ItemStack(Items.BARRIER), "Arreter", List.of("Il laisse le chantier",
                    "la ou il en est")).accent(RED).action("stop").confirm("Arreter le chantier ?|" + name
                    + " laisse tout la ou il en est et revient te suivre."));
            sections.add(new MenuView.Section("EN COURS", "upgrade", MenuView.GRID, now));
        }

        List<Card> zone = new ArrayList<>();
        zone.add(Card.of(new ItemStack(DoHyTeammates.SITE_TOOL.get()), mark.complete() ? "Zone " + mark.size()
                : mark.first().isPresent() ? "Un coin pose" : "Pas de zone", corners(mark)).accent(mark.complete()
                ? GREEN : GRAY));
        zone.add(Card.of(new ItemStack(Items.LADDER), "Plus haut", List.of("Hauteur ou profondeur",
                mark.height() == 0 ? "Auto : celle des coins" : "Maintenant : " + mark.height())).accent(BLUE)
                .action("height:1").state(mark.height() >= SiteJob.MAX_DEPTH ? MenuView.DISABLED : MenuView.NORMAL));
        zone.add(Card.of(new ItemStack(Items.SCAFFOLDING), "Moins haut", List.of("A 0 : auto (celle",
                "des coins, ou par defaut)")).accent(BLUE).action("height:-1")
                .state(mark.height() <= 0 ? MenuView.DISABLED : MenuView.NORMAL));
        if (mark.first().isPresent()) {
            zone.add(Card.of(new ItemStack(Items.BUCKET), "Effacer la zone", List.of("Les deux coins",
                    "(accroupi + clic droit en l'air)")).accent(GRAY).action("clear"));
        }
        sections.add(new MenuView.Section("LA ZONE (CLIC DROIT SUR DEUX COINS)", "resources", MenuView.GRID, zone));

        sections.add(new MenuView.Section("LES ORDRES A " + name.toUpperCase(Locale.ROOT), "upgrade", MenuView.GRID,
                orders(player, bot, mark, block)));

        List<Card> blocks = blocks(player, bot, mark, block);
        if (!blocks.isEmpty()) {
            sections.add(new MenuView.Section("LE BLOC A POSER (SAC ET COFFRES)", "resources", MenuView.GRID,
                    blocks));
        }
        sections.add(help(name));
        return new MenuView(id(), "Chantier", name + " - " + (mark.complete() ? "zone " + mark.size()
                : "pas de zone"), stats, sections, true);
    }

    private static List<String> corners(SiteMark mark) {
        List<String> lines = new ArrayList<>();
        mark.first().ifPresent(pos -> lines.add("A " + pos.getX() + " " + pos.getY() + " " + pos.getZ()));
        mark.second().ifPresent(pos -> lines.add("B " + pos.getX() + " " + pos.getY() + " " + pos.getZ()));
        if (lines.isEmpty()) {
            lines.add("Clic droit sur un bloc,");
            lines.add("puis sur le coin oppose");
        }
        return lines;
    }

    /** Le bloc a poser : celui choisi ici, sinon celui qu'il a en main (null sans l'un ni l'autre). */
    private static Item chosen(ServerPlayer player, SiteMark mark) {
        if (!mark.block().isEmpty()) {
            Identifier id = Identifier.tryParse(mark.block());
            Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item != null && BotSite.buildable(item)) {
                return item;
            }
        }
        for (InteractionHand hand : InteractionHand.values()) {
            Item item = player.getItemInHand(hand).getItem();
            if (BotSite.buildable(item)) {
                return item;
            }
        }
        return null;
    }

    /** Une carte par forme : ce qu'elle fera dans cette zone, avec la hauteur choisie. */
    private static List<Card> orders(ServerPlayer player, BotPlayer bot, SiteMark mark, Item block) {
        List<Card> cards = new ArrayList<>();
        ServerLevel level = player.level();
        boolean here = mark.complete() && BotSite.sameWorld(level, mark);
        for (SiteJob.Shape shape : SiteJob.Shape.values()) {
            List<String> lines = new ArrayList<>();
            int state = MenuView.NORMAL;
            String plan = null;
            if (!mark.complete()) {
                lines.add(hint(shape));
                lines.add("Montre d'abord la zone");
                state = MenuView.DISABLED;
            } else {
                SiteJob.Plan result = SiteJob.plan(mark, shape, mark.height(), false, block == null ? ""
                        : BuiltInRegistries.ITEM.getKey(block).toString(), player.blockPosition(), level.getMinY(),
                        level.getMaxY());
                if (result.refusal() != null) {
                    lines.add(result.refusal().length() > 30 ? result.refusal().substring(0, 27) + "..."
                            : result.refusal());
                    state = MenuView.DISABLED;
                    plan = result.refusal();
                } else {
                    SiteJob job = result.job();
                    lines.add(job.size());
                    if (here) {
                        int[] counts = BotSite.count(level, job);
                        int work = shape.builds() ? counts[1] : counts[0];
                        lines.add(work == 0 ? "Rien a faire" : shape.builds() ? Plural.of(work, "bloc") + " a poser"
                                : Plural.of(work, "bloc") + " a creuser");
                        if (work == 0) {
                            state = MenuView.DONE;
                        }
                    }
                    if (shape.builds() && block == null) {
                        lines.set(lines.size() - 1, "Choisis le bloc plus bas");
                        state = MenuView.DISABLED;
                    }
                }
            }
            if (bot == null) {
                state = MenuView.DISABLED;
            }
            Card card = Card.of(new ItemStack(shape.icon()), shape.label(), lines)
                    .accent(shape.builds() ? BLUE : RED).state(state);
            if (plan != null) {
                card = card.tooltip(wrap(plan));
            }
            cards.add(state == MenuView.NORMAL ? card.action("shape:" + shape.name()) : card);
        }
        return cards;
    }

    /** Une phrase en lignes de 36 caracteres au plus (une bulle d'aide). */
    private static List<String> wrap(String text) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > 36) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append(word);
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        return lines;
    }

    private static String hint(SiteJob.Shape shape) {
        return switch (shape) {
            case DIG -> "Tout, au coffre";
            case FLOOR -> "Le sol clique refait";
            case WALLS -> "Le tour, sur le sol";
            case FILL -> "Les vides, un trou";
            case ROOM -> "Sol, murs, plafond";
        };
    }

    /** Les blocs a batir sous la main : les plus abondants, celui choisi en tete. */
    private static List<Card> blocks(ServerPlayer player, BotPlayer bot, SiteMark mark, Item block) {
        List<Card> cards = new ArrayList<>();
        Map<Item, Integer> stock = bot != null && bot.level() instanceof ServerLevel level
                ? BotSite.stock(bot, level, player) : Map.of();
        List<Map.Entry<Item, Integer>> sorted = new ArrayList<>(stock.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        if (block != null && !stock.containsKey(block)) {
            sorted.addFirst(Map.entry(block, 0));
        }
        for (Map.Entry<Item, Integer> entry : sorted) {
            if (cards.size() >= BLOCKS) {
                break;
            }
            Item item = entry.getKey();
            boolean selected = item == block && !mark.block().isEmpty();
            ItemStack icon = new ItemStack(item);
            cards.add(Card.of(icon, MenuView.text(icon.getHoverName()), List.of(entry.getValue() > 0
                            ? "x" + entry.getValue() + " sous la main" : "Dans ton inventaire",
                            selected ? "Choisi" : "Clic : le choisir"))
                    .accent(selected ? GREEN : GOLD).state(selected ? MenuView.DONE : MenuView.NORMAL)
                    .action("block:" + BuiltInRegistries.ITEM.getKey(item)));
        }
        return cards;
    }

    private static MenuView.Section help(String name) {
        return new MenuView.Section("LUI PARLER", "resources", MenuView.TEXT, List.of(Card.of(ItemStack.EMPTY, "",
                List.of("Avec l'outil : clic droit sur un coin, puis sur le coin oppose ; la zone s'affiche.",
                        "Puis dans le chat, son nom d'abord :",
                        "- " + name + ", creuse la zone (sur 5 de profondeur) : tout ce qui est dedans, au coffre",
                        "- " + name + ", fais un sol en planches : le sol clique, refait",
                        "- " + name + ", fais des murs de 4 de haut en pierre : le tour de la zone, sur le sol",
                        "- " + name + ", remplis la zone de terre : les vides (un trou se comble jusqu'au fond)",
                        "- " + name + ", fais une piece de 4 de haut en briques : sol, murs, plafond, et une porte "
                                + "de ton cote",
                        "- avec ca : le bloc que tu tiens ; arrete le chantier : il laisse tout la",
                        "Les coins sont des blocs cliques : creuser descend a partir d'eux, un sol les remplace, "
                                + "les murs et la piece se dressent dessus. Deux coins a des hauteurs differentes "
                                + "donnent la hauteur (ou la profondeur).",
                        "! Il prend les blocs dans son sac et les coffres pres du chantier, et range ce qu'il "
                                + "creuse au coffre le plus proche. Jamais un bloc contre de l'eau ou de la lave, "
                                + "ni un coffre ou une machine, ni dans le claim d'un autre.")))));
    }

    @Override
    protected void card(ServerPlayer player, String key, int button) {
        ItemStack tool = tool(player);
        SiteMark mark = SiteTool.mark(tool);
        if (key.startsWith("height:") && !tool.isEmpty()) {
            int step = key.endsWith("-1") ? -1 : 1;
            tool.set(DoHyTeammates.SITE.get(), mark.withHeight(mark.height() + step));
            return;
        }
        if (key.startsWith("block:") && !tool.isEmpty()) {
            String id = key.substring("block:".length());
            Identifier parsed = Identifier.tryParse(id);
            Optional<Item> item = parsed == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(parsed);
            if (item.isPresent() && BotSite.buildable(item.get())) {
                tool.set(DoHyTeammates.SITE.get(), mark.withBlock(id));
            }
            return;
        }
        if (key.startsWith("shape:")) {
            SiteJob.Shape shape = SiteJob.Shape.byName(key.substring("shape:".length()));
            BotSite.order(player, shape, 0, false, null, false);
            return;
        }
        switch (key) {
            case "clear" -> {
                if (!tool.isEmpty()) {
                    tool.set(DoHyTeammates.SITE.get(), mark.cleared());
                }
            }
            case "stop" -> BotSite.stop(player);
            case "craft" -> BotOrders.craft(player, "fabrique un outil de chantier");
            default -> {
            }
        }
    }

    /** Ou en est la zone, en une ligne (la carte du coequipier). */
    static String summary(ServerPlayer player) {
        SiteMark mark = SiteTool.mark(SiteTool.find(player));
        BlockPos first = mark.first().orElse(null);
        return mark.complete() ? "Zone " + mark.size() : first != null ? "Un coin pose" : "Montre une zone";
    }
}
