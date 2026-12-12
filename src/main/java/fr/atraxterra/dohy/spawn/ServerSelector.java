package fr.atraxterra.dohy.spawn;

import fr.atraxterra.dohy.arrakis.DoHyArrakis;
import fr.atraxterra.dohy.arrakis.ShuttleMenu;
import fr.atraxterra.dohy.faction.event.FactionEventKind;
import fr.atraxterra.dohy.faction.event.FactionEventMenu;
import fr.atraxterra.dohy.faction.event.FactionEvents;
import fr.atraxterra.dohy.fallendor.Fallendor;
import fr.atraxterra.dohy.fallendor.ForemanMenu;
import fr.atraxterra.dohy.farmland.Farmland;
import fr.atraxterra.dohy.farmland.FarmlandMenu;
import fr.atraxterra.dohy.grade.GradeCommand;
import fr.atraxterra.dohy.grade.GradeTools;
import fr.atraxterra.dohy.grade.Grades;
import fr.atraxterra.dohy.mine.Landes;
import fr.atraxterra.dohy.mine.LegacyMine;
import fr.atraxterra.dohy.palamod.dimminer.DimMinerManager;
import fr.atraxterra.dohy.palamod.dimminer.PalaDimMiner;
import fr.atraxterra.dohy.palamod.dungeon.DungeonManager;
import fr.atraxterra.dohy.palamod.dungeon.ReturnPoint;
import fr.atraxterra.dohy.ui.menu.MenuController;
import fr.atraxterra.dohy.ui.view.MenuView;
import fr.atraxterra.dohy.ui.view.MenuView.Card;
import fr.atraxterra.dohy.ui.view.UiNet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Le selecteur de serveurs, comme la boussole du hub de Paladium : une carte par lieu du jeu,
 * qui s'y trouve, et un clic pour y aller ({@code /serveurs}, l'icone du menu, la barre
 * laterale, la colonne de l'inventaire).
 *
 * <p>Chez Paladium, le minage, la farmland ou la warzone sont des serveurs a part ; ici ce sont
 * les dimensions d'un seul monde. Le selecteur n'ouvre aucun passage nouveau :
 * <ul>
 *   <li>au spawn, une carte ouvre le guichet qui mene au lieu (le contremaitre pour le minage et
 *       les Landes, le gardien des donjons pour les donjons et la farmland, le pilote pour
 *       Arrakis), comme un clic sur son PNJ ;</li>
 *   <li>ailleurs, les lieux qu'un grade rejoint en direct ({@code /minage}, {@code /landes},
 *       {@code /farmland}) partent par la commande du grade, avec son refus et son attente ;
 *       sans le grade, et pour les autres lieux, on passe par le spawn ;</li>
 *   <li>la Terre, c'est le passeur : la ou l'on etait avant le spawn, depuis le spawn ou depuis
 *       un lieu ou l'on est descendu du spawn ;</li>
 *   <li>la warzone ouvre l'ecran des events de faction, deja ouvert de partout par la nation.</li>
 * </ul>
 * Le Nether, l'End, le Twilight Forest, la dimension du Mineur et l'espace gardent leurs portails
 * et leurs fusees : leurs cartes disent seulement qui y est, et comment on y va.
 */
public final class ServerSelector extends MenuController {

    public static final ServerSelector INSTANCE = new ServerSelector();

    private static final ResourceKey<Level> TWILIGHT = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath("twilightforest", "twilight_forest"));
    private static final String SPACE_MOD = "hbmspace";

    /** Les lieux qu'on rejoint d'un clic, dans l'ordre des cartes. */
    enum Place {
        SPAWN("spawn", "Spawn", 0xFFFAC400),
        EARTH("terre", "Terre", 0xFF22E558),
        MINING("minage", "Minage", 0xFF5FD8E8),
        LANDES("landes", "Landes", 0xFF2BC4C4),
        FARMLAND("farmland", "Farmland", 0xFF8FD14F),
        ARRAKIS("arrakis", "Arrakis", 0xFFFF9A3C),
        DUNGEONS("donjons", "Donjons", 0xFFC77DFF),
        WARZONE("warzone", "Warzone", 0xFFEF3826);

        final String id;
        final String title;
        final int accent;

        Place(String id, String title, int accent) {
            this.id = id;
            this.title = title;
            this.accent = accent;
        }

        static Place byId(String id) {
            for (Place place : values()) {
                if (place.id.equals(id)) {
                    return place;
                }
            }
            return null;
        }
    }

    /** Ce que fait un clic, d'ou est le joueur. */
    enum Route {
        /** Au spawn : le guichet du lieu, comme son PNJ. */
        DESK,
        /** Ailleurs, avec le grade : la commande du grade. */
        GRADE,
        /** Ailleurs, sans passage direct : d'abord le spawn. */
        SPAWN_FIRST,
        /** Le lieu se rejoint d'ici tel quel (le spawn, le passeur, l'ecran des events). */
        DIRECT
    }

    private ServerSelector() {
        super("serveurs");
    }

    @Override
    public MenuView view(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        List<MenuView.Stat> stats = List.of(
                new MenuView.Stat("TU ES", where(player), 0xFFFFFFFF),
                new MenuView.Stat("EN LIGNE", String.valueOf(server.getPlayerCount()), 0xFF22E558),
                new MenuView.Stat("ACCES", Grades.can(player, GradeCommand.MINAGE) ? "DIRECT" : "PAR LE SPAWN",
                        0xFFFAC400));
        List<Card> places = new ArrayList<>();
        for (Place place : Place.values()) {
            places.add(card(player, place));
        }
        return new MenuView(id(), "Serveurs", "", stats, List.of(
                new MenuView.Section("SERVEURS", "resources", MenuView.GRID, places),
                new MenuView.Section("PAR PORTAIL", "craft", MenuView.GRID, portals(player))), false);
    }

    @Override
    protected void card(ServerPlayer player, String key, int button) {
        if (!key.startsWith("go:")) {
            return;
        }
        Place place = Place.byId(key.substring(3));
        if (place == null || here(player, place) || refusal(player, place) != null) {
            return;
        }
        go(player, place);
    }

    // -- Les cartes ----------------------------------------------------------------------------

    private static Card card(ServerPlayer player, Place place) {
        boolean here = here(player, place);
        Card card = Card.of(icon(place), place.title, List.of(line(player, place), who(player, place)))
                .accent(place.accent);
        if (here) {
            return card.badge("ICI").state(MenuView.DONE);
        }
        String refusal = refusal(player, place);
        if (refusal != null) {
            return card.state(MenuView.DISABLED).tooltip(List.of(refusal));
        }
        Route route = route(player, place);
        String badge = switch (route) {
            case GRADE -> "DIRECT";
            case SPAWN_FIRST -> "SPAWN";
            default -> "";
        };
        if (place == Place.WARZONE) {
            badge = nextEventBadge();
        }
        return card.action("go:" + place.id).badge(badge).tooltip(hint(player, place, route));
    }

    private static ItemStack icon(Place place) {
        return new ItemStack(switch (place) {
            case SPAWN -> Items.BEACON;
            case EARTH -> Items.GRASS_BLOCK;
            case MINING -> Items.IRON_PICKAXE;
            case LANDES -> Items.OAK_SAPLING;
            case FARMLAND -> Items.BONE;
            case ARRAKIS -> Items.SAND;
            case DUNGEONS -> Items.SPAWNER;
            case WARZONE -> Items.IRON_SWORD;
        });
    }

    /** La premiere ligne : ce qu'on y trouve. */
    private static String line(ServerPlayer player, Place place) {
        return switch (place) {
            case SPAWN -> "Shops, banque, box, guichets";
            case EARTH -> "Ta nation, tes claims, tes pays";
            case MINING -> "Les Grottes de Fallendor";
            case LANDES -> "Remise a neuf dans " + until(Landes.minutesUntilReset());
            case FARMLAND -> "Les creatures du Chasseur";
            case ARRAKIS -> DoHyArrakis.available() ? "L'epice, l'eau, les sietchs" : "Sans NTM NEXT Space";
            case DUNGEONS -> "Quatre donjons, cent paliers";
            case WARZONE -> nextEventLine();
        };
    }

    /** La seconde ligne : qui y est. */
    private static String who(ServerPlayer player, Place place) {
        return who(player, count(player.level().getServer(), viewer -> here(viewer, place)), here(player, place));
    }

    private static String who(ServerPlayer player, int count, boolean here) {
        if (here) {
            int others = count - 1;
            return others <= 0 ? "Tu y es" : "Tu y es, avec " + others + (others > 1 ? " autres" : " autre");
        }
        return count == 0 ? "Personne" : count + (count > 1 ? " joueurs" : " joueur");
    }

    /** L'infobulle : ce que fait le clic. */
    private static List<String> hint(ServerPlayer player, Place place, Route route) {
        return switch (route) {
            case DESK -> List.of("Clic : " + desk(place) + ".");
            case GRADE -> List.of("Clic : direct, grade " + command(place).grade().label()
                    + " (/" + command(place).command() + ").");
            case SPAWN_FIRST -> command(place) != null
                    ? List.of("Clic : au spawn d'abord, puis " + desk(place) + ".",
                            "Direct avec le grade " + command(place).grade().label() + " (/" + command(place).command()
                                    + ").")
                    : List.of("Clic : au spawn d'abord, puis " + desk(place) + ".");
            case DIRECT -> switch (place) {
                case SPAWN -> List.of("Clic : la plateforme du spawn.", "/spawn ou le passeur pour revenir.");
                case EARTH -> List.of("Clic : le passeur, la ou tu etais avant le spawn.");
                // comme la carte du gardien des donjons : sans nation, l'ecran des events mene a sa fondation
                default -> fr.atraxterra.dohy.faction.FactionApi.has(player)
                        ? List.of("Clic : les events de faction, leur heure et leur arene.")
                        : List.of("Les events se jouent en nation.", "Clic : fonder la tienne.");
            };
        };
    }

    /** Le guichet du spawn qui mene au lieu. */
    private static String desk(Place place) {
        return switch (place) {
            case MINING -> "le contremaitre (MINE) et ses strates";
            case LANDES -> "les Landes, comme chez le contremaitre";
            case FARMLAND -> "la farmland, chez le gardien des donjons";
            case ARRAKIS -> "la navette du pilote (NAVETTE)";
            case DUNGEONS -> "le gardien des donjons (DONJONS)";
            default -> "le lieu";
        };
    }

    /** Les lieux des portails et des fusees : qui y est, et comment on y va. */
    private static List<Card> portals(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        List<Card> cards = new ArrayList<>();
        cards.add(portal(player, new ItemStack(Items.NETHERRACK), "Nether", "Un portail d'obsidienne",
                viewer -> viewer.level().dimension() == Level.NETHER));
        cards.add(portal(player, new ItemStack(Items.ENDER_EYE), "End", "Un portail de l'End",
                viewer -> viewer.level().dimension() == Level.END));
        if (server.getLevel(TWILIGHT) != null) {
            ItemStack scale = new ItemStack(BuiltInRegistries.ITEM.getOptional(
                    Identifier.fromNamespaceAndPath("twilightforest", "naga_scale")).orElse(Items.SPRUCE_SAPLING));
            cards.add(portal(player, scale, "Twilight Forest", "Fleurs, eau et un diamant",
                    viewer -> viewer.level().dimension() == TWILIGHT));
        }
        if (server.getLevel(PalaDimMiner.DIMENSION) != null) {
            ItemStack obsidian = new ItemStack(PalaDimMiner.WITHERED_OBSIDIAN.get());
            cards.add(portal(player, obsidian.isEmpty() ? new ItemStack(Items.CRYING_OBSIDIAN) : obsidian,
                    "Dim. du Mineur", "Portail wither, Mineur 90", DimMinerManager::inDimension));
        }
        if (DoHyArrakis.available()) {
            cards.add(portal(player, new ItemStack(Items.FIREWORK_ROCKET), "Espace", "Fusees, bases de lancement",
                    ServerSelector::inSpace));
        }
        return cards;
    }

    private static Card portal(ServerPlayer player, ItemStack icon, String title, String how,
                               Predicate<ServerPlayer> inside) {
        boolean here = inside.test(player);
        Card card = Card.of(icon, title, List.of(how, who(player, count(player.level().getServer(), inside), here)))
                .accent(0xFF8A8F98);
        return here ? card.badge("ICI").state(MenuView.DONE) : card;
    }

    // -- Ou est le joueur ----------------------------------------------------------------------

    static boolean here(ServerPlayer player, Place place) {
        return switch (place) {
            case SPAWN -> SpawnApi.inSpawn(player);
            case EARTH -> player.level().dimension() == Level.OVERWORLD;
            case MINING -> Fallendor.inFallendor(player);
            case LANDES -> Landes.inLandes(player);
            case FARMLAND -> Farmland.inFarmland(player);
            case ARRAKIS -> DoHyArrakis.onArrakis(player);
            case DUNGEONS -> DungeonManager.inDimension(player);
            case WARZONE -> FactionEvents.inWarzone(player);
        };
    }

    /** Les lieux qu'on rejoint du spawn et d'ou l'on y remonte par une borne RETOUR. */
    private static boolean belowSpawn(ServerPlayer player) {
        return Fallendor.inFallendor(player) || Landes.inLandes(player) || LegacyMine.inLegacyMine(player)
                || Farmland.inFarmland(player) || DoHyArrakis.onArrakis(player);
    }

    /**
     * Les lieux qu'on ne quitte que par leur propre chemin : un donjon, une arene, le Twilight
     * Forest, la dimension du Mineur, l'espace. Aucune commande de grade n'en part non plus.
     */
    private static boolean elsewhere(ServerPlayer player) {
        return DungeonManager.inDimension(player) || FactionEvents.inWarzone(player)
                || player.level().dimension() == TWILIGHT || DimMinerManager.inDimension(player) || inSpace(player);
    }

    private static boolean inSpace(ServerPlayer player) {
        return player.level().dimension().identifier().getNamespace().equals(SPACE_MOD)
                && !DoHyArrakis.onArrakis(player);
    }

    private static int count(MinecraftServer server, Predicate<ServerPlayer> inside) {
        int count = 0;
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            if (inside.test(viewer)) {
                count++;
            }
        }
        return count;
    }

    /** Le lieu du joueur, en tete de l'ecran. */
    private static String where(ServerPlayer player) {
        for (Place place : Place.values()) {
            if (here(player, place)) {
                return place.title.toUpperCase(Locale.ROOT);
            }
        }
        ResourceKey<Level> dimension = player.level().dimension();
        if (dimension == Level.NETHER) {
            return "NETHER";
        }
        if (dimension == Level.END) {
            return "END";
        }
        if (dimension == TWILIGHT) {
            return "TWILIGHT";
        }
        if (DimMinerManager.inDimension(player)) {
            return "DIM. DU MINEUR";
        }
        if (inSpace(player)) {
            return "ESPACE";
        }
        return dimension.identifier().getPath().toUpperCase(Locale.ROOT);
    }

    // -- Ce que fait le clic -------------------------------------------------------------------

    /** La commande de grade qui mene au lieu en direct ; {@code null} s'il n'y en a pas. */
    private static GradeCommand command(Place place) {
        return switch (place) {
            case MINING -> GradeCommand.MINAGE;
            case LANDES -> GradeCommand.LANDES;
            case FARMLAND -> GradeCommand.FARMLAND;
            default -> null;
        };
    }

    static Route route(ServerPlayer player, Place place) {
        if (place == Place.SPAWN || place == Place.EARTH || place == Place.WARZONE) {
            return Route.DIRECT;
        }
        if (SpawnApi.inSpawn(player)) {
            return Route.DESK;
        }
        GradeCommand command = command(place);
        return command != null && Grades.can(player, command) ? Route.GRADE : Route.SPAWN_FIRST;
    }

    /** Pourquoi le lieu ne se rejoint pas d'ici ; {@code null} s'il se rejoint. */
    static String refusal(ServerPlayer player, Place place) {
        if (place == Place.WARZONE) {
            return null;
        }
        if (place == Place.ARRAKIS && !DoHyArrakis.available()) {
            return "NTM NEXT Space n'est pas installe sur ce serveur.";
        }
        if (elsewhere(player)) {
            return leaveFirst(player);
        }
        if (place == Place.EARTH) {
            return earthRefusal(player);
        }
        Route route = route(player, place);
        if ((route == Route.SPAWN_FIRST || place == Place.SPAWN) && !SpawnApi.reachable(player)) {
            return leaveFirst(player);
        }
        return null;
    }

    /** La Terre : le passeur, depuis le spawn et les lieux du dessous, s'il ramene sur Terre. */
    private static String earthRefusal(ServerPlayer player) {
        if (!SpawnApi.inSpawn(player) && !belowSpawn(player)) {
            return leaveFirst(player);
        }
        ReturnPoint point = player.getData(DoHySpawn.RETURN.get());
        if (point.isNone() || point.dimension().equals(Level.OVERWORLD.identifier().toString())) {
            return null;
        }
        if (point.dimension().equals(Level.NETHER.identifier().toString())) {
            return "Tu viens du Nether : le passeur t'y ramene.";
        }
        if (point.dimension().equals(Level.END.identifier().toString())) {
            return "Tu viens de l'End : le passeur t'y ramene.";
        }
        return "Le passeur te ramene d'ou tu viens, pas sur Terre.";
    }

    /** D'ou l'on ne part que par son propre chemin. */
    private static String leaveFirst(ServerPlayer player) {
        if (DungeonManager.inDimension(player)) {
            return "Termine ton donjon d'abord.";
        }
        if (FactionEvents.inWarzone(player)) {
            return "Attends la fin de l'event.";
        }
        ResourceKey<Level> dimension = player.level().dimension();
        if (dimension == Level.NETHER || dimension == Level.END) {
            return "Reprends ton portail.";
        }
        if (dimension == TWILIGHT) {
            return "Reprends le portail du Twilight Forest.";
        }
        if (DimMinerManager.inDimension(player)) {
            return "Reprends le portail wither.";
        }
        if (inSpace(player)) {
            return "Reprends ta fusee.";
        }
        return "On ne part pas d'ici.";
    }

    private static void go(ServerPlayer player, Place place) {
        Route route = route(player, place);
        switch (route) {
            case DESK -> {
                switch (place) {
                    case MINING -> ForemanMenu.INSTANCE.open(player);
                    case LANDES -> {
                        // la carte « Les Landes » du contremaitre fait exactement cela
                        UiNet.close(player);
                        Landes.enter(player);
                    }
                    case FARMLAND -> FarmlandMenu.INSTANCE.open(player);
                    case ARRAKIS -> ShuttleMenu.INSTANCE.open(player);
                    case DUNGEONS -> SpawnPortals.INSTANCE.open(player);
                    default -> {
                    }
                }
            }
            case GRADE -> {
                UiNet.close(player);
                GradeTools.run(player, command(place));
            }
            case SPAWN_FIRST -> {
                UiNet.close(player);
                SpawnApi.enter(player);
                if (SpawnApi.inSpawn(player)) {
                    player.sendSystemMessage(Component.literal("Ici : " + desk(place) + ", ou /serveurs.")
                            .withStyle(ChatFormatting.GRAY));
                }
            }
            case DIRECT -> {
                switch (place) {
                    case SPAWN -> {
                        UiNet.close(player);
                        SpawnApi.enter(player);
                    }
                    case EARTH -> {
                        UiNet.close(player);
                        SpawnApi.sendBack(player);
                    }
                    case WARZONE -> FactionEventMenu.INSTANCE.open(player);
                    default -> {
                    }
                }
            }
        }
    }

    // -- Les heures ----------------------------------------------------------------------------

    /** Le prochain event de faction, ou {@code null} s'il n'y en a pas de prevu. */
    private static FactionEventKind nextEvent(ZonedDateTime now) {
        FactionEventKind soonest = null;
        ZonedDateTime soonestTime = null;
        for (FactionEventKind kind : FactionEventKind.values()) {
            if (!kind.ready()) {
                continue;
            }
            ZonedDateTime at = kind.next(now);
            if (soonestTime == null || at.isBefore(soonestTime)) {
                soonest = kind;
                soonestTime = at;
            }
        }
        return soonest;
    }

    private static String nextEventLine() {
        FactionEventKind kind = nextEvent(FactionEvents.now());
        return kind == null ? "Les arenes des events" : "Prochain : " + kind.label();
    }

    /** L'heure du prochain event : « 21 H », ou « SAM. 21 H » un autre jour. */
    private static String nextEventBadge() {
        ZonedDateTime now = FactionEvents.now();
        FactionEventKind kind = nextEvent(now);
        if (kind == null) {
            return "";
        }
        ZonedDateTime at = kind.next(now);
        String hour = at.getHour() + " H" + (at.getMinute() == 0 ? ""
                : " " + String.format(Locale.ROOT, "%02d", at.getMinute()));
        if (at.toLocalDate().equals(now.toLocalDate())) {
            return hour;
        }
        String day = at.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.FRENCH)
                .replace(".", "").toUpperCase(Locale.ROOT);
        return day + ". " + hour;
    }

    /** « 2 h 05 », « 3 j 4 h », « 12 min » : comme l'agenda de l'accueil. */
    private static String until(long minutes) {
        long days = minutes / 1440L;
        long hours = minutes / 60L % 24L;
        if (days > 0) {
            return days + " j " + hours + " h";
        }
        if (hours > 0) {
            return hours + " h " + String.format(Locale.ROOT, "%02d", minutes % 60L);
        }
        return Math.max(1L, minutes) + " min";
    }
}
