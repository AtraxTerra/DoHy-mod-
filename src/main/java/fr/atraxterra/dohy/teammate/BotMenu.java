package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.palamod.golem.PalaGolem;
import fr.atraxterra.dohy.ui.menu.MenuController;
import fr.atraxterra.dohy.ui.view.MenuView;
import fr.atraxterra.dohy.ui.view.MenuView.Card;
import fr.atraxterra.dohy.util.Plural;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Le menu du coequipier ({@code /bot}) : qui il est et dans quel etat, ses ordres (un clic : il
 * prend son poste la ou tu te tiens), son sac, et ce qu'il a fait depuis son arrivee.
 */
public final class BotMenu extends MenuController {

    public static final BotMenu INSTANCE = new BotMenu();

    private static final int GREEN = 0xFF55FF55;
    private static final int RED = 0xFFFF5555;
    private static final int GOLD = 0xFFFFAA00;
    private static final int BLUE = 0xFF55AAFF;
    private static final int GRAY = 0xFFAAAAAA;
    /** Les objets montres des coffres : les douze plus abondants. */
    private static final int STOCK = 12;

    private BotMenu() {
        super("teammate");
    }

    @Override
    public MenuView view(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        BotRecord record = PlayerBots.of(player);
        if (record == null) {
            return empty();
        }
        BotPlayer bot = PlayerBots.online(server, record);
        boolean ko = bot != null && bot.brain().knockedOut();
        String state = bot == null ? "RENVOYE" : ko ? "KO" : "EN LIGNE";
        int accent = bot == null ? GRAY : ko ? RED : GREEN;
        int health = bot == null ? 0 : Mth.ceil(bot.getHealth());
        int max = bot == null ? 20 : Mth.ceil(bot.getMaxHealth());
        int food = bot == null ? 0 : bot.getFoodData().getFoodLevel();
        String task = record.order() == BotOrder.POST && record.afk() != AfkAction.NONE ? record.afk().label()
                : record.order().label();

        List<MenuView.Stat> stats = List.of(
                new MenuView.Stat("VIE", bot == null ? "-" : health + " / " + max, health <= 6 ? RED : GREEN),
                new MenuView.Stat("FAIM", bot == null ? "-" : food + " / 20", food < 8 ? GOLD : 0xFFFFFFFF),
                new MenuView.Stat("ORDRE", task.toUpperCase(java.util.Locale.ROOT), BLUE));

        List<String> lines = new ArrayList<>();
        if (bot != null) {
            lines.add("A " + bot.blockPosition().getX() + " " + bot.blockPosition().getY() + " "
                    + bot.blockPosition().getZ());
            lines.add("Dimension : " + bot.level().dimension().identifier().getPath());
        } else {
            lines.add("Deconnecte : /bot rappeler");
        }
        lines.add(record.skin().map(skin -> "Skin de " + skin.from()).orElse("Skin par defaut (/bot skin)"));
        BotStats done = record.stats();
        MenuView.Hero hero = new MenuView.Hero(head(record), "", record.name().toUpperCase(java.util.Locale.ROOT),
                state, accent, bot == null ? -1 : (int) (1000L * health / Math.max(1, max)),
                "VIE|" + health + " / " + max, List.of(
                new MenuView.Stat("MONSTRES", Long.toString(done.kills()), RED),
                new MenuView.Stat("RECOLTES", Long.toString(done.harvested()), GREEN),
                new MenuView.Stat("ARBRES", Long.toString(done.trees()), GREEN),
                new MenuView.Stat("MINERAIS", Long.toString(done.ores()), BLUE),
                new MenuView.Stat("PECHE", Long.toString(done.fish()), BLUE),
                new MenuView.Stat("RANGES", Long.toString(done.stored()), GOLD),
                new MenuView.Stat("EN LIGNE", hours(done.minutes()), 0xFFFFFFFF)), lines);

        List<MenuView.Section> sections = new ArrayList<>();
        List<Card> orders = new ArrayList<>();
        orders.add(order(record, BotOrder.FOLLOW, AfkAction.NONE, bot != null));
        orders.add(order(record, BotOrder.POST, AfkAction.NONE, bot != null));
        orders.add(order(record, BotOrder.POST, AfkAction.ATTACK, bot != null));
        orders.add(order(record, BotOrder.POST, AfkAction.FISH, bot != null));
        orders.add(order(record, BotOrder.GUARD, AfkAction.NONE, bot != null));
        orders.add(order(record, BotOrder.HARVEST, AfkAction.NONE, bot != null));
        orders.add(order(record, BotOrder.LUMBER, AfkAction.NONE, bot != null));
        orders.add(order(record, BotOrder.MINE, AfkAction.NONE, bot != null));
        boolean building = record.order() == BotOrder.SITE;
        orders.add(Card.of(new ItemStack(DoHyTeammates.SITE_TOOL.get()), BotOrder.SITE.label(), List.of(
                        building ? "Il y travaille" : "Creuser, batir une zone", SiteMenu.summary(player)))
                .accent(building ? GREEN : BLUE).badge(building ? "ACTUEL" : "")
                .state(bot == null ? MenuView.DISABLED : MenuView.NORMAL).action("site"));
        sections.add(new MenuView.Section("ORDRES (POSTE : LA OU TU ES)", "upgrade", MenuView.GRID, orders));

        List<Card> actions = new ArrayList<>();
        if (bot != null) {
            actions.add(Card.of(new ItemStack(Items.CHEST), "Son sac", List.of(BotGear.used(bot) + " / "
                    + BotGear.BAG + " cases", "Donne-lui armes et nourriture")).accent(GOLD).action("bag"));
            actions.add(Card.of(new ItemStack(Items.BARREL), "Ranger maintenant", List.of("Au coffre le plus",
                    "proche de lui")).accent(GOLD).action("store"));
            actions.add(Card.of(new ItemStack(Items.COOKED_BEEF), "Manger", List.of("Nourriture " + food + " / 20",
                    "Il mange seul s'il a faim")).accent(GOLD).action("eat"));
            actions.add(Card.of(new ItemStack(Items.BREAD), "Se ravitailler", List.of("Au coffre : a manger, une",
                    "arme, une canne, des graines")).accent(GOLD).action("supply"));
            actions.add(Card.of(new ItemStack(PalaGolem.CROQUETTE.get()), "Boite a golem", List.of(
                    "Sortir le metal, remettre", "des croquettes")).accent(GOLD).action("golem"));
            actions.add(Card.of(new ItemStack(Items.EXPERIENCE_BOTTLE), "Son experience", List.of(
                    "Niveau " + bot.experienceLevel + " (" + BotOrders.experience(bot) + " points)",
                    "Clic : il te la donne")).accent(GREEN).action("xp")
                    .state(BotOrders.experience(bot) > 0 ? MenuView.NORMAL : MenuView.DISABLED));
            if (!record.mind().keep().isEmpty()) {
                actions.add(Card.of(new ItemStack(Items.BUNDLE), "Tes affaires", List.of(BotRecover.count(
                        record.mind().keep()) + ", ramasses", "Clic : il te les rend")).accent(GOLD).badge("A TOI")
                        .action("keep"));
            }
            actions.add(Card.of(new ItemStack(Items.ENDER_PEARL), "Rappeler", List.of("Il vient a cote de toi",
                    "et te suit")).accent(BLUE).action("recall"));
            actions.add(Card.of(new ItemStack(Items.OAK_DOOR), "Renvoyer", List.of("Il se deconnecte",
                            "jusqu'a /bot rappeler"))
                    .accent(RED).action("dismiss").confirm("Renvoyer " + record.name() + " ?|Il quitte le serveur "
                            + "jusqu'a ce que tu le rappelles ; il garde son sac."));
        } else {
            actions.add(Card.of(new ItemStack(Items.ENDER_PEARL), "Rappeler", List.of("Il se reconnecte",
                    "a cote de toi")).accent(GREEN).action("recall"));
        }
        actions.add(Card.of(new ItemStack(record.talk() ? Items.WRITABLE_BOOK : Items.BOOK),
                        record.talk() ? "Il parle" : "Il se tait",
                        List.of(record.talk() ? "Il te repond dans le chat" : "Plus un mot dans le chat",
                                "Clic : changer"))
                .accent(GRAY).action("talk").state(record.talk() ? MenuView.DONE : MenuView.NORMAL));
        BotMind.Chatter chatter = record.mind().chatter();
        actions.add(Card.of(new ItemStack(Items.BELL), "Bavard : " + chatter.label().toLowerCase(
                        java.util.Locale.ROOT), List.of(chatter.hint(), "Clic : changer")).accent(GRAY)
                .action("chatter").state(chatter == BotMind.Chatter.QUIET ? MenuView.NORMAL : MenuView.DONE));
        sections.add(new MenuView.Section("ACTIONS", "craft", MenuView.GRID, actions));
        if (bot != null && bot.level() instanceof ServerLevel level) {
            List<Card> stock = stock(player, bot, level);
            if (!stock.isEmpty()) {
                sections.add(new MenuView.Section("DANS LES COFFRES (CLIC : IL TE L'APPORTE)", "resources",
                        MenuView.GRID, stock));
            }
        }

        List<BotMind.Place> places = record.mind().places();
        if (!places.isEmpty()) {
            List<Card> spots = new ArrayList<>();
            for (int index = 0; index < places.size(); index++) {
                BotMind.Place place = places.get(index);
                ItemStack icon = new ItemStack(place.pos().dimension().equals(Level.NETHER) ? Items.NETHERRACK
                        : place.pos().dimension().equals(Level.END) ? Items.END_STONE : Items.COMPASS);
                Card card = Card.of(icon, BotSaid.capital(place.name()), List.of(BotMemory.near(player, place),
                        bot != null ? "Clic : il y va" : "")).accent(BLUE);
                spots.add(bot != null ? card.action("go:" + index) : card.state(MenuView.DISABLED));
            }
            sections.add(new MenuView.Section("SES LIEUX (CLIC : IL Y VA)", "resources", MenuView.GRID, spots));
        }

        sections.add(new MenuView.Section("LUI PARLER", "resources", MenuView.TEXT, List.of(Card.of(ItemStack.EMPTY, "",
                List.of("Dans le chat, commence par son nom : " + record.name() + ", suis-moi.",
                        "- suis, viens : il te suit et se bat avec toi",
                        "- reste : il garde ta place, connecte pour toi (le remplacant AFK)",
                        "- tape : il frappe ce qui passe devant lui (une ferme a monstres)",
                        "- peche : il peche devant lui (une canne dans son sac)",
                        "- garde : il defend le coin ; recolte : il recolte, replante et range",
                        "- bucheron (coupe du bois) : il abat les arbres autour, replante et range le bois",
                        "- mine (creuse) : une galerie droit devant toi et des branches, les minerais au coffre",
                        "- le chantier (l'outil de chantier, deux coins) : creuse la zone (sur 5 de profondeur), "
                                + "fais un sol en planches, fais des murs de 4 de haut en pierre, remplis la zone de "
                                + "terre, fais une piece en briques ; arrete le chantier",
                        "- range, mange, sac",
                        "- ravitaille-toi : il prend au coffre ce qui lui manque (seul aussi, sans objet "
                                + "enchante, renomme ou rare)",
                        "- golem : il vide ta boite a golem au coffre et y remet des croquettes (seul aussi)",
                        "- xp : il te donne l'experience de sa ferme AFK ou de sa mine",
                        "- fabrique 16 torches, fais-moi une pioche en fer : il le fabrique (son sac, les coffres, "
                                + "une table de craft) et te l'apporte ; seul, ses torches et ses outils en pierre",
                        "- cuis la viande, fonds le fer : au four le plus proche, et il te l'apporte quand c'est "
                                + "cuit ; seul, sa viande crue quand il n'a rien d'autre a manger",
                        "- eclaire le coin : des torches la ou il fait sombre autour de toi (plus de monstres) ; "
                                + "accroupis-toi pres de lui : il te salue de meme",
                        "- quand tu meurs, il va ramasser tes affaires et te les rend ; rends-moi mes affaires, "
                                + "va chercher mes affaires",
                        "- apporte-moi 10 fer (du pain, une pile de pierre, tout le charbon...) : il va le "
                                + "chercher dans les coffres et te l'apporte ; /bot apporte <objet>",
                        "- et des questions : ca va ?, tu fais quoi ?, t'es ou ?, ton sac ?, combien de fer ?, "
                                + "quoi de neuf ?, t'as faim ?, une blague... (seul en ligne avec lui, sans son nom : "
                                + "il repond a ce qu'il comprend ; /msg " + record.name() + " : en prive)",
                        "- parle moins, parle plus : ses remarques (un diamant, la nuit, tes blessures) ; "
                                + "tais-toi, tu peux parler",
                        "- sa memoire : ici c'est la mine (un lieu), va a la mine, ou est la mine ? ; retiens que "
                                + "le portail est derriere la ferme ; rappelle-moi dans 10 min de sortir le pain ; "
                                + "tes lieux, tes notes, mes rappels, oublie la mine, annule les rappels",
                        BotAi.enabled() ? "- une vraie IA est branchee (" + BotAi.model() + ") : elle repond a ce "
                                + "qu'il ne comprend pas, et peut lancer ses ordres"
                                : "- une vraie IA (facultative) : une cle d'API dans config/berskar-ia.toml, sur le "
                                + "serveur",
                        "/bot nom <nom>, /bot skin <pseudo Minecraft>, /bot renvoyer",
                        "! Il reste connecte quand tu pars et revient au demarrage du serveur : "
                                + "tes chunks restent charges autour de lui.")))));
        return new MenuView(id(), "Coequipier", record.name() + " \u00B7 " + Plural.of(done.knockouts(), "KO", "KO"),
                stats, sections, true).withHero(hero);
    }

    private static MenuView empty() {
        List<Card> cards = List.of(Card.of(new ItemStack(Items.PLAYER_HEAD), "Invoquer un coequipier", List.of(
                        "Un joueur qui joue avec toi", "Il suit, se bat, recolte, reste AFK"))
                .accent(GREEN).action("summon"));
        List<Card> about = List.of(Card.of(ItemStack.EMPTY, "", List.of(
                "Un vrai joueur de plus sur le serveur : dans la liste TAB, dans le chat, avec sa vitrine.",
                "- il te suit et se bat avec toi, mange quand il a faim, s'equipe de ce que tu lui donnes",
                "- il tient un poste quand tu pars : les chunks restent charges et les monstres apparaissent "
                        + "autour de lui comme autour d'un joueur",
                "- il recolte, replante, peche, et range dans le coffre le plus proche",
                "- il se ravitaille seul au coffre : a manger, une arme, une canne, des graines",
                "- il s'occupe de ta boite a golem : le metal au coffre, des croquettes dedans",
                "- il t'apporte ce que tu lui demandes, pris dans les coffres (apporte-moi 10 fer)",
                "- a zero point de vie, il est KO : il se releve plus loin et garde tout son sac",
                "/bot invoquer <nom> pour choisir son nom.")));
        return new MenuView(INSTANCE.id(), "Coequipier", "Un bot joueur", List.of(), List.of(
                new MenuView.Section("TON COEQUIPIER", "upgrade", MenuView.GRID, cards),
                new MenuView.Section("CE QU'IL FAIT", "resources", MenuView.TEXT, about)), true);
    }

    /** Ce qu'il y a dans les coffres autour de lui (le plus abondant d'abord) : un clic, il l'apporte. */
    private static List<Card> stock(ServerPlayer player, BotPlayer bot, ServerLevel level) {
        List<Card> cards = new ArrayList<>();
        Map<Item, Integer> stock = BotFetch.stock(level, BotFetch.sources(bot, level, bot.brain().home(), player));
        for (Map.Entry<Item, Integer> entry : stock.entrySet()) {
            if (cards.size() >= STOCK) {
                break;
            }
            ItemStack icon = new ItemStack(entry.getKey());
            cards.add(Card.of(icon, MenuView.text(icon.getHoverName()), List.of("x" + entry.getValue(),
                            icon.getMaxStackSize() > 1 ? "Clic : une pile" : "Clic : il te l'apporte"))
                    .accent(BLUE).action("fetch:" + BuiltInRegistries.ITEM.getKey(entry.getKey())));
        }
        return cards;
    }

    private static Card order(BotRecord record, BotOrder order, AfkAction afk, boolean online) {
        boolean current = record.order() == order && (order != BotOrder.POST || record.afk() == afk);
        String title = order == BotOrder.POST && afk != AfkAction.NONE ? afk.label() : order.label();
        String hint = order == BotOrder.POST && afk != AfkAction.NONE ? afk.hint() : order.hint();
        ItemStack icon = new ItemStack(order == BotOrder.POST && afk != AfkAction.NONE ? afk.icon() : order.icon());
        Card card = Card.of(icon, title, List.of(hint, order.usesPost() ? "Poste : la ou tu es" : ""))
                .accent(current ? GREEN : BLUE)
                .badge(current ? "ACTUEL" : "")
                .state(!online ? MenuView.DISABLED : current ? MenuView.DONE : MenuView.NORMAL);
        return online ? card.action("order:" + order.name() + ":" + afk.name()) : card;
    }

    /** La carte de l'accueil : son coequipier (et son etat), ou l'invitation a en invoquer un. */
    public static Card hubCard(ServerPlayer player) {
        BotRecord record = PlayerBots.of(player);
        if (record == null) {
            return Card.of(new ItemStack(Items.PLAYER_HEAD), "Coequipier", List.of("Un bot joueur", "",
                    "Invoque-le")).accent(GREEN).action("teammate");
        }
        BotPlayer bot = PlayerBots.online(player.level().getServer(), record);
        String task = record.order() == BotOrder.POST && record.afk() != AfkAction.NONE ? record.afk().label()
                : record.order().label();
        return Card.of(head(record), record.name(), List.of(bot == null ? "Renvoye" : task, "",
                        bot == null ? "/bot rappeler" : Mth.ceil(bot.getHealth()) + " PV"))
                .accent(bot == null ? GRAY : GREEN).action("teammate")
                .badge(bot != null && bot.brain().knockedOut() ? "KO" : "");
    }

    private static ItemStack head(BotRecord record) {
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(PlayerBots.profile(record)));
        return head;
    }

    private static String hours(long minutes) {
        return minutes >= 60L ? minutes / 60L + " H " + minutes % 60L : minutes + " MIN";
    }

    @Override
    protected void card(ServerPlayer player, String key, int button) {
        if (key.startsWith("fetch:")) {
            Identifier id = Identifier.tryParse(key.substring("fetch:".length()));
            Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item != null && item != Items.AIR) {
                BotOrders.fetch(player, item);
            }
            return;
        }
        if (key.startsWith("go:")) {
            try {
                BotOrders.go(player, Integer.parseInt(key.substring("go:".length())));
            } catch (NumberFormatException ignored) {
                // une carte d'un autre temps : rien
            }
            return;
        }
        if (key.startsWith("order:")) {
            String[] parts = key.split(":");
            if (parts.length == 3) {
                BotOrders.order(player, BotOrder.byName(parts[1]), AfkAction.byName(parts[2]));
            }
            return;
        }
        switch (key) {
            case "summon" -> BotOrders.summon(player, null);
            case "bag" -> BotOrders.bag(player);
            case "store" -> BotOrders.store(player);
            case "eat" -> BotOrders.eat(player);
            case "supply" -> BotOrders.supply(player);
            case "golem" -> BotOrders.golem(player);
            case "xp" -> BotOrders.xp(player);
            case "keep" -> BotOrders.belongings(player);
            case "recall" -> BotOrders.recall(player);
            case "dismiss" -> BotOrders.dismiss(player);
            case "talk" -> BotOrders.talk(player);
            case "chatter" -> BotOrders.chatter(player, null);
            case "site" -> SiteMenu.INSTANCE.open(player);
            default -> {
            }
        }
    }
}
