package fr.atraxterra.dohy.teammate;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.ui.view.UiNet;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.Util;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ce que le proprietaire dit a son coequipier : par {@code /bot} (et son menu), ou dans le chat
 * en commencant par son nom (« Gaston, recolte »). Les operateurs ont {@code /bot liste},
 * {@code /bot retirer} et {@code /bot creer} (ce dernier marche depuis la console).
 */
@EventBusSubscriber
public final class BotOrders {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    /** « Cuis », « fonds » : le four. */
    private static final Pattern COOK = Pattern.compile("(?:^| )(cuis|cuire|cuisine|cuisiner|grille|griller|fonds"
            + "|fondre|rotis|rotir)(?= |$)");
    /** La nourriture en general : « la viande », « a manger », « tout ». */
    private static final Pattern FOOD = Pattern.compile("(?:^| )(viandes?|nourriture|manger|bouffe|repas|tout)(?= |$)");
    /** « Fabrique », « craft » : sans doute ; « fais-moi » : seulement si un objet qui se fabrique suit. */
    private static final Pattern CRAFT = Pattern.compile("(?:^| )(fabrique\\w*|craft\\w*|me fabriquer|nous fabriquer"
            + "|fais moi|fais nous|me faire|nous faire)(?= |$)");
    /** Le nombre devant l'objet, dans « /bot apporte 10 iron_ingot ». */
    private static final Pattern COUNT = Pattern.compile("^\\d+\\s+");
    /** Les noms proposes a la premiere invocation (on le renomme quand on veut). */
    private static final List<String> NAMES = List.of("Gaston", "Margot", "Lucien", "Rosalie", "Leon", "Suzanne",
            "Marius", "Josette", "Firmin", "Odette", "Barnabe", "Colette");

    private BotOrders() {
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        LiteralCommandNode<CommandSourceStack> root = event.getDispatcher().register(Commands.literal("bot")
                .executes(context -> menu(context.getSource().getPlayerOrException()))
                .then(Commands.literal("invoquer")
                        .executes(context -> summon(context.getSource().getPlayerOrException(), null))
                        .then(Commands.argument("nom", StringArgumentType.word())
                                .executes(context -> summon(context.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(context, "nom")))))
                .then(Commands.literal("renvoyer")
                        .executes(context -> dismiss(context.getSource().getPlayerOrException())))
                .then(Commands.literal("rappeler")
                        .executes(context -> recall(context.getSource().getPlayerOrException())))
                .then(Commands.literal("suis").executes(context -> order(context.getSource().getPlayerOrException(),
                        BotOrder.FOLLOW, AfkAction.NONE)))
                .then(Commands.literal("reste").executes(context -> order(context.getSource().getPlayerOrException(),
                        BotOrder.POST, AfkAction.NONE)))
                .then(Commands.literal("tape").executes(context -> order(context.getSource().getPlayerOrException(),
                        BotOrder.POST, AfkAction.ATTACK)))
                .then(Commands.literal("peche").executes(context -> order(context.getSource().getPlayerOrException(),
                        BotOrder.POST, AfkAction.FISH)))
                .then(Commands.literal("garde").executes(context -> order(context.getSource().getPlayerOrException(),
                        BotOrder.GUARD, AfkAction.NONE)))
                .then(Commands.literal("recolte").executes(context -> order(
                        context.getSource().getPlayerOrException(), BotOrder.HARVEST, AfkAction.NONE)))
                .then(Commands.literal("bucheron").executes(context -> order(
                        context.getSource().getPlayerOrException(), BotOrder.LUMBER, AfkAction.NONE)))
                .then(Commands.literal("mine").executes(context -> order(
                        context.getSource().getPlayerOrException(), BotOrder.MINE, AfkAction.NONE)))
                .then(Commands.literal("range").executes(context -> store(context.getSource().getPlayerOrException())))
                .then(Commands.literal("ravitaille")
                        .executes(context -> supply(context.getSource().getPlayerOrException())))
                .then(Commands.literal("golem")
                        .executes(context -> golem(context.getSource().getPlayerOrException())))
                .then(Commands.literal("xp").executes(context -> xp(context.getSource().getPlayerOrException())))
                .then(Commands.literal("eclaire")
                        .executes(context -> light(context.getSource().getPlayerOrException())))
                .then(Commands.literal("four").then(Commands.argument("objet", StringArgumentType.greedyString())
                        .executes(context -> cook(context.getSource().getPlayerOrException(), "cuis "
                                + StringArgumentType.getString(context, "objet")) ? 1 : 0)))
                .then(Commands.literal("fabrique").then(Commands.argument("objet", StringArgumentType.greedyString())
                        .executes(context -> craft(context.getSource().getPlayerOrException(), "fabrique "
                                + StringArgumentType.getString(context, "objet")) ? 1 : 0)))
                .then(Commands.literal("affaires").executes(context -> belongings(
                        context.getSource().getPlayerOrException())))
                .then(Commands.literal("apporte")
                        .executes(context -> fetch(context.getSource().getPlayerOrException(), ""))
                        .then(Commands.argument("objet", StringArgumentType.greedyString())
                                .suggests((context, builder) -> suggest(context.getSource(), builder))
                                .executes(context -> fetch(context.getSource().getPlayerOrException(),
                                        StringArgumentType.getString(context, "objet")))))
                .then(Commands.literal("mange").executes(context -> eat(context.getSource().getPlayerOrException())))
                .then(Commands.literal("sac").executes(context -> bag(context.getSource().getPlayerOrException())))
                .then(Commands.literal("parle").executes(context -> talk(context.getSource().getPlayerOrException())))
                .then(Commands.literal("remarques").executes(context -> chatter(
                        context.getSource().getPlayerOrException(), null)))
                .then(Commands.literal("nom").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(context -> rename(context.getSource().getPlayerOrException(),
                                StringArgumentType.getString(context, "nom")))))
                .then(Commands.literal("skin").then(Commands.argument("pseudo", StringArgumentType.word())
                        .executes(context -> skin(context.getSource().getPlayerOrException(),
                                StringArgumentType.getString(context, "pseudo")))))
                .then(Commands.literal("ia").executes(context -> BotAi.status(context.getSource())))
                .then(Commands.literal("liste").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(context -> list(context.getSource())))
                .then(Commands.literal("retirer").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("nom", StringArgumentType.word())
                                .executes(context -> remove(context.getSource(),
                                        StringArgumentType.getString(context, "nom")))))
                .then(Commands.literal("creer").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("nom", StringArgumentType.word())
                                .then(Commands.argument("proprietaire", StringArgumentType.word())
                                        .executes(context -> create(context.getSource(),
                                                StringArgumentType.getString(context, "nom"),
                                                StringArgumentType.getString(context, "proprietaire")))))));
        event.getDispatcher().register(Commands.literal("coequipier")
                .executes(context -> menu(context.getSource().getPlayerOrException()))
                .redirect(root));
    }

    // -- Le menu et l'invocation ---------------------------------------------------------------------

    static int menu(ServerPlayer player) {
        if (player instanceof BotPlayer) {
            return 0;
        }
        BotMenu.INSTANCE.open(player);
        return 1;
    }

    /** Invoque son coequipier (le premier, ou celui qu'on avait renvoye), ou le fait venir s'il est la. */
    static int summon(ServerPlayer owner, String wanted) {
        if (owner instanceof BotPlayer) {
            return 0;
        }
        MinecraftServer server = owner.level().getServer();
        BotRecord mine = PlayerBots.of(owner);
        if (mine != null) {
            return recall(owner);
        }
        String name = wanted == null ? freeName(server) : wanted;
        String refusal = refuse(server, name, null, owner);
        if (refusal != null) {
            return fail(owner, refusal);
        }
        UUID id = UUIDUtil.createOfflinePlayerUUID(name);
        if (server.getPlayerList().getPlayer(id) != null || PlayerBots.book(server).find(id) != null) {
            id = UUID.randomUUID();
        }
        String ownerName = owner.getGameProfile().name();
        BotRecord record = BotRecord.fresh(id, name, owner.getUUID(), ownerName, System.currentTimeMillis());
        PlayerBots.save(server, record);
        BotPlayer bot = PlayerBots.spawn(server, record, owner.level(), beside(owner), owner.getYRot());
        if (bot == null) {
            PlayerBots.forget(server, id);
            return fail(owner, "La connexion du coequipier a echoue (voir le journal du serveur).");
        }
        bot.brain().say("Salut " + ownerName + " ! Je te suis. Parle-moi en commencant par mon nom : un ordre "
                + "(suis, reste, coupe du bois, mine, range...) ou une question (ca va ?, tu fais quoi ?).", true);
        owner.sendSystemMessage(Component.literal("Ton coequipier " + name + " est arrive. ")
                .withStyle(ChatFormatting.GREEN)
                .append(Component.literal("[menu]").withStyle(Style.EMPTY.withColor(ChatFormatting.YELLOW)
                        .withClickEvent(new ClickEvent.RunCommand("/bot")))));
        return 1;
    }

    /** Le fait revenir : connecte s'il etait renvoye, a cote de soi, et il suit. */
    static int recall(ServerPlayer owner) {
        MinecraftServer server = owner.level().getServer();
        BotRecord mine = PlayerBots.of(owner);
        if (mine == null) {
            return fail(owner, "Tu n'as pas encore de coequipier : /bot invoquer.");
        }
        PlayerBots.update(server, mine.id(), record -> record.withActive(true).withOrder(BotOrder.FOLLOW,
                Optional.empty(), record.postYaw(), AfkAction.NONE));
        BotPlayer bot = PlayerBots.online(server, mine);
        if (bot == null) {
            BotRecord fresh = PlayerBots.record(server, mine.id());
            bot = fresh == null ? null : PlayerBots.spawn(server, fresh, owner.level(), beside(owner),
                    owner.getYRot());
            if (bot == null) {
                return fail(owner, "La connexion du coequipier a echoue (voir le journal du serveur).");
            }
        } else {
            Vec3 spot = beside(owner);
            bot.teleportTo(owner.level(), spot.x, spot.y, spot.z, java.util.Set.of(), owner.getYRot(), 0.0f, false);
        }
        bot.brain().reset();
        bot.brain().say("Me voila !", true);
        return 1;
    }

    /** Le renvoie : il se deconnecte (et ne revient pas au demarrage) jusqu'a ce qu'on le rappelle. */
    static int dismiss(ServerPlayer owner) {
        MinecraftServer server = owner.level().getServer();
        BotRecord mine = PlayerBots.of(owner);
        if (mine == null) {
            return fail(owner, "Tu n'as pas de coequipier.");
        }
        PlayerBots.update(server, mine.id(), record -> record.withActive(false));
        BotPlayer bot = PlayerBots.online(server, mine);
        if (bot != null) {
            bot.brain().say("A plus tard ! Rappelle-moi avec /bot rappeler.", true);
            PlayerBots.disconnect(bot, "Renvoye");
        }
        return 1;
    }

    // -- Les ordres --------------------------------------------------------------------------------------

    /**
     * Un ordre. Ceux qui tiennent un poste le prennent la ou se tient le proprietaire, tourne
     * comme lui : on se place a l'endroit voulu (devant l'eau, devant la ferme), puis on donne l'ordre.
     */
    static int order(ServerPlayer owner, BotOrder order, AfkAction afk) {
        MinecraftServer server = owner.level().getServer();
        BotRecord mine = PlayerBots.of(owner);
        BotPlayer bot = mine == null ? null : PlayerBots.online(server, mine);
        if (bot == null) {
            return fail(owner, mine == null ? "Tu n'as pas de coequipier : /bot invoquer."
                    : mine.name() + " n'est pas connecte : /bot rappeler.");
        }
        Optional<GlobalPos> post = order.usesPost()
                ? Optional.of(GlobalPos.of(owner.level().dimension(), owner.blockPosition())) : Optional.empty();
        float yaw = owner.getYRot();
        PlayerBots.update(server, mine.id(), record -> record.withOrder(order, post, yaw, afk));
        bot.brain().reset();
        bot.brain().say(ack(order, afk), true);
        return 1;
    }

    private static String ack(BotOrder order, AfkAction afk) {
        return switch (order) {
            case FOLLOW -> "D'accord, je te suis.";
            case GUARD -> "Je garde le coin.";
            case HARVEST -> "Je m'occupe des cultures autour d'ici, et je range dans le coffre le plus proche.";
            case LUMBER -> "J'abats les arbres autour d'ici, je replante et je range le bois au coffre.";
            case MINE -> "Je creuse une galerie droit devant toi, avec des branches tous les trois blocs. Je prends "
                    + "les minerais et je range au coffre pres d'ici.";
            case POST -> switch (afk) {
                case ATTACK -> "Je reste ici et je tape ce qui passe devant moi.";
                case FISH -> "Je m'installe pour pecher.";
                case NONE -> "Je reste ici, connecte pour toi.";
            };
        };
    }

    /** « Va a la mine » : il va a ce lieu qu'il connait, et y reste (son poste, tourne comme il arrive). */
    static int go(ServerPlayer owner, BotMind.Place place) {
        MinecraftServer server = owner.level().getServer();
        BotRecord mine = PlayerBots.of(owner);
        BotPlayer bot = mine == null ? null : PlayerBots.online(server, mine);
        if (bot == null) {
            return fail(owner, mine == null ? "Tu n'as pas de coequipier : /bot invoquer."
                    : mine.name() + " n'est pas connecte : /bot rappeler.");
        }
        if (server.getLevel(place.pos().dimension()) == null) {
            bot.brain().say("Je ne peux plus aller " + BotSaid.to(BotSaid.swap(place.name())) + " : sa dimension "
                    + "n'existe plus.", true);
            return 0;
        }
        float yaw = bot.getYRot();
        PlayerBots.update(server, mine.id(), record -> record.withOrder(BotOrder.POST, Optional.of(place.pos()), yaw,
                AfkAction.NONE));
        bot.brain().reset();
        bot.brain().say(bot.brain().talk().pick("go", "J'y vais !", "En route !", "D'accord, j'y vais.") + " Je "
                + "t'attends " + BotSaid.to(BotSaid.swap(place.name())) + ".", true);
        return 1;
    }

    /** Le lieu de ce rang dans sa memoire (le menu). */
    static int go(ServerPlayer owner, int index) {
        BotRecord mine = PlayerBots.of(owner);
        if (mine == null || index < 0 || index >= mine.mind().places().size()) {
            return 0;
        }
        return go(owner, mine.mind().places().get(index));
    }

    static int store(ServerPlayer owner) {
        BotPlayer bot = mine(owner);
        if (bot == null) {
            return 0;
        }
        bot.brain().say("Je range mes affaires.", false);
        bot.brain().storeNow();
        return 1;
    }

    /** Il prend tout de suite au coffre ce qui lui manque (il le fait aussi seul). */
    static int supply(ServerPlayer owner) {
        BotPlayer bot = mine(owner);
        if (bot == null) {
            return 0;
        }
        bot.brain().supplyNow();
        return 1;
    }

    /**
     * « Cuis la viande », « fonds le fer » : au four, et il te l'apporte quand c'est cuit. Faux si ce n'est
     * pas une demande de cuisson.
     */
    static boolean cook(ServerPlayer owner, String text) {
        String plain = PlayerBots.plain(text).replace('-', ' ').replaceAll("\\s+", " ").trim();
        Matcher verb = COOK.matcher(plain);
        if (!verb.find()) {
            return false;
        }
        String rest = (plain.substring(0, verb.start()) + " " + plain.substring(verb.end()))
                .replaceAll("(?:^| )(fais|faire|fait|peux|tu)(?= |$)", " ").trim();
        boolean food = FOOD.matcher(rest).find() || rest.isEmpty() && !verb.group(1).startsWith("fond");
        BotPlayer bot = mine(owner);
        if (bot != null) {
            bot.brain().smelt(BotWords.parse(rest), food);
        }
        return true;
    }

    /**
     * « Fabrique 16 torches » : il le fabrique (son sac, les coffres, une table de craft) et te
     * l'apporte. Faux si ce n'est pas une demande de fabrication (on laisse parler le reste).
     */
    static boolean craft(ServerPlayer owner, String text) {
        String plain = PlayerBots.plain(text).replace('-', ' ').replaceAll("\\s+", " ").trim();
        Matcher verb = CRAFT.matcher(plain);
        if (!verb.find()) {
            return false;
        }
        boolean sure = verb.group(1).startsWith("fabriqu") || verb.group(1).startsWith("craft");
        BotWords.Wish wish = BotWords.parse(plain.substring(0, verb.start()) + " " + plain.substring(verb.end()));
        List<Item> candidates = BotCraft.candidates(owner.level().getServer(), wish);
        if (candidates.isEmpty()) {
            if (sure && !wish.words().isEmpty()) {
                BotPlayer bot = mine(owner);
                if (bot != null) {
                    bot.brain().say("Je ne sais pas fabriquer \"" + wish.text() + "\".", true);
                }
                return true;
            }
            return false;
        }
        BotPlayer bot = mine(owner);
        if (bot != null) {
            bot.brain().craft(wish, candidates);
        }
        return true;
    }

    /** Des torches la ou il fait sombre, autour de toi. */
    static int light(ServerPlayer owner) {
        BotPlayer bot = mine(owner);
        if (bot == null) {
            return 0;
        }
        bot.brain().light();
        return 1;
    }

    /** Tes affaires, ramassees la ou tu es tombe : il te les rend (ou va les chercher). */
    static int belongings(ServerPlayer owner) {
        BotPlayer bot = mine(owner);
        if (bot == null) {
            return 0;
        }
        BotRecord record = PlayerBots.of(owner);
        if (record != null && !record.mind().keep().isEmpty()) {
            bot.brain().giveBackNow();
        } else {
            bot.brain().recoverNow();
        }
        return 1;
    }

    /** « Apporte-moi 10 fer » : il va le chercher dans les coffres (ou son sac) et te l'apporte. */
    static int fetch(ServerPlayer owner, String text) {
        BotPlayer bot = mine(owner);
        if (bot == null) {
            return 0;
        }
        bot.brain().fetch(text);
        return 1;
    }

    /** Une carte du menu : une pile de cet objet. */
    static int fetch(ServerPlayer owner, Item item) {
        BotPlayer bot = mine(owner);
        if (bot == null) {
            return 0;
        }
        bot.brain().fetch(item);
        return 1;
    }

    /** Ce qu'il y a dans les coffres autour de lui : les identifiants, apres un nombre s'il y en a un. */
    private static CompletableFuture<Suggestions> suggest(CommandSourceStack source, SuggestionsBuilder builder) {
        if (!(source.getEntity() instanceof ServerPlayer owner) || owner instanceof BotPlayer) {
            return builder.buildFuture();
        }
        BotRecord record = PlayerBots.of(owner);
        BotPlayer bot = record == null ? null : PlayerBots.online(owner.level().getServer(), record);
        if (bot == null || !(bot.level() instanceof ServerLevel level)) {
            return builder.buildFuture();
        }
        Matcher number = COUNT.matcher(builder.getRemaining());
        SuggestionsBuilder after = number.find() ? builder.createOffset(builder.getStart() + number.end()) : builder;
        List<String> ids = new ArrayList<>();
        for (Item item : BotFetch.stock(level, BotFetch.sources(bot, level, bot.brain().home(), owner)).keySet()) {
            ids.add(BuiltInRegistries.ITEM.getKey(item).getPath());
        }
        return SharedSuggestionProvider.suggest(ids, after);
    }

    /**
     * Son experience (une ferme AFK, la mine) : il te la donne, en orbes a tes pieds — elles reparent
     * au passage ce qui a Raccommodage, comme toutes les orbes.
     */
    static int xp(ServerPlayer owner) {
        BotPlayer bot = mine(owner);
        if (bot == null) {
            return 0;
        }
        int points = experience(bot);
        if (points <= 0) {
            bot.brain().say("Je n'ai pas d'experience a te donner.", true);
            return 1;
        }
        int level = bot.experienceLevel;
        bot.experienceLevel = 0;
        bot.experienceProgress = 0.0f;
        bot.totalExperience = 0;
        ExperienceOrb.award(owner.level(), owner.position(), points);
        bot.brain().say("Tiens, mon experience : " + points + " points (j'etais niveau " + level + ").", true);
        return 1;
    }

    /**
     * Ses points d'experience, d'apres son niveau et sa barre, comme le jeu les compte (le total que
     * garde le jeu ignore les niveaux donnes par /xp).
     */
    static int experience(Player player) {
        int points = Math.round(player.experienceProgress * player.getXpNeededForNextLevel());
        for (int level = 0; level < player.experienceLevel; level++) {
            points += level >= 30 ? 112 + (level - 30) * 9 : level >= 15 ? 37 + (level - 15) * 5 : 7 + level * 2;
        }
        return points;
    }

    /** Il va tout de suite a la boite a golem, si elle a besoin de lui (il y va aussi seul). */
    static int golem(ServerPlayer owner) {
        BotPlayer bot = mine(owner);
        if (bot == null) {
            return 0;
        }
        bot.brain().golemNow();
        return 1;
    }

    static int eat(ServerPlayer owner) {
        BotPlayer bot = mine(owner);
        if (bot == null) {
            return 0;
        }
        if (!bot.getFoodData().needsFood()) {
            bot.brain().say("Merci, je n'ai pas faim.", true);
            return 1;
        }
        bot.brain().eat();
        return 1;
    }

    static int bag(ServerPlayer owner) {
        BotPlayer bot = mine(owner);
        if (bot == null) {
            return 0;
        }
        UiNet.forget(owner);
        BotBag bag = new BotBag(bot, owner.getUUID());
        owner.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new ChestMenu(MenuType.GENERIC_9x4, id,
                inventory, bag, 4), Component.literal("Sac de " + bot.getGameProfile().name())));
        return 1;
    }

    static int talk(ServerPlayer owner) {
        BotRecord mine = PlayerBots.of(owner);
        if (mine == null) {
            return fail(owner, "Tu n'as pas de coequipier.");
        }
        return talk(owner, !mine.talk());
    }

    /** Il parle dans le chat, ou se tait (il obeit toujours, et repond toujours en prive). */
    static int talk(ServerPlayer owner, boolean talk) {
        MinecraftServer server = owner.level().getServer();
        BotRecord mine = PlayerBots.of(owner);
        if (mine == null) {
            return fail(owner, "Tu n'as pas de coequipier.");
        }
        BotPlayer bot = PlayerBots.online(server, mine);
        if (bot != null && !talk && mine.talk()) {
            bot.brain().say("D'accord, je me tais. Dis-moi \"tu peux parler\" quand tu veux.", true);
        }
        PlayerBots.update(server, mine.id(), record -> record.withTalk(talk));
        if (bot != null && talk && !mine.talk()) {
            bot.brain().refresh();
            bot.brain().say("Je reparle !", true);
        }
        owner.sendSystemMessage(Component.literal(mine.name() + (talk ? " parle dans le chat." : " se tait."))
                .withStyle(ChatFormatting.GRAY));
        return 1;
    }

    /** Combien il parle de lui-meme : ce reglage, ou le suivant (null : le clic du menu, /bot remarques). */
    static int chatter(ServerPlayer owner, BotMind.Chatter value) {
        MinecraftServer server = owner.level().getServer();
        BotRecord mine = PlayerBots.of(owner);
        if (mine == null) {
            return fail(owner, "Tu n'as pas de coequipier.");
        }
        BotMind.Chatter chatter = value != null ? value : mine.mind().chatter().next();
        PlayerBots.update(server, mine.id(), record -> record.withMind(record.mind().withChatter(chatter)));
        BotPlayer bot = PlayerBots.online(server, mine);
        if (bot != null) {
            bot.brain().refresh();
            bot.brain().say(switch (chatter) {
                case QUIET -> "D'accord, je ne dirai plus rien de moi-meme. Je reponds quand tu me parles.";
                case SOME -> "D'accord, je te dirai ce qui se passe.";
                case OFTEN -> "D'accord, je te dirai aussi ce qui me passe par la tete.";
            }, true);
        }
        return 1;
    }

    static int rename(ServerPlayer owner, String name) {
        MinecraftServer server = owner.level().getServer();
        BotRecord mine = PlayerBots.of(owner);
        if (mine == null) {
            return fail(owner, "Tu n'as pas de coequipier.");
        }
        String refusal = refuse(server, name, mine.id(), owner);
        if (refusal != null) {
            return fail(owner, refusal);
        }
        PlayerBots.update(server, mine.id(), record -> record.withName(name));
        BotPlayer bot = PlayerBots.online(server, mine);
        if (bot != null) {
            PlayerBots.reconnect(bot);
        }
        owner.sendSystemMessage(Component.literal("Ton coequipier s'appelle maintenant " + name + ".")
                .withStyle(ChatFormatting.GREEN));
        return 1;
    }

    /**
     * Copie le skin d'un compte Minecraft (sa propriete signee, comme une tete de joueur) : la
     * recherche se fait hors du fil du serveur, puis il se reconnecte avec.
     */
    static int skin(ServerPlayer owner, String pseudo) {
        MinecraftServer server = owner.level().getServer();
        BotRecord mine = PlayerBots.of(owner);
        if (mine == null) {
            return fail(owner, "Tu n'as pas de coequipier.");
        }
        if (!NAME.matcher(pseudo).matches()) {
            return fail(owner, "Ce pseudo n'est pas valide.");
        }
        owner.sendSystemMessage(Component.literal("Recherche du skin de " + pseudo + "...")
                .withStyle(ChatFormatting.GRAY));
        UUID ownerId = owner.getUUID();
        CompletableFuture.supplyAsync(() -> lookup(server, pseudo), Util.ioPool())
                .thenAcceptAsync(found -> {
                    ServerPlayer asker = server.getPlayerList().getPlayer(ownerId);
                    if (found.isEmpty()) {
                        if (asker != null) {
                            fail(asker, "Aucun skin trouve pour " + pseudo
                                    + " (compte inconnu ou serveur hors ligne).");
                        }
                        return;
                    }
                    PlayerBots.update(server, mine.id(), record -> record.withSkin(found));
                    BotRecord fresh = PlayerBots.record(server, mine.id());
                    BotPlayer bot = fresh == null ? null : PlayerBots.online(server, fresh);
                    if (bot != null) {
                        PlayerBots.reconnect(bot);
                    }
                    if (asker != null) {
                        asker.sendSystemMessage(Component.literal(mine.name() + " porte maintenant le skin de "
                                + pseudo + ".").withStyle(ChatFormatting.GREEN));
                    }
                }, server);
        return 1;
    }

    private static Optional<BotRecord.Skin> lookup(MinecraftServer server, String pseudo) {
        try {
            Optional<GameProfile> found = server.services().profileResolver().fetchByName(pseudo);
            if (found.isEmpty()) {
                return Optional.empty();
            }
            GameProfile profile = found.get();
            if (!profile.properties().containsKey("textures")) {
                var result = server.services().sessionService().fetchProfile(profile.id(), true);
                if (result != null) {
                    profile = result.profile();
                }
            }
            for (Property property : profile.properties().get("textures")) {
                return Optional.of(new BotRecord.Skin(pseudo, property.value(),
                        property.signature() == null ? "" : property.signature()));
            }
        } catch (RuntimeException error) {
            DoHy.LOGGER.warn("Coequipier : skin de {} introuvable ({})", pseudo, error.toString());
        }
        return Optional.empty();
    }

    // -- Les operateurs -----------------------------------------------------------------------------------

    static int list(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        List<BotRecord> bots = PlayerBots.book(server).bots();
        if (bots.isEmpty()) {
            source.sendSuccess(() -> Component.literal("Aucun coequipier."), false);
            return 0;
        }
        for (BotRecord record : bots) {
            BotPlayer bot = PlayerBots.online(server, record);
            String where = bot == null ? (record.active() ? "attendu" : "renvoye")
                    : bot.level().dimension().identifier() + " " + bot.blockPosition().toShortString();
            List<String> done = PlayerBots.summary(record.stats());
            source.sendSuccess(() -> Component.literal(record.name() + " (a " + record.ownerName() + ") : "
                    + record.order().label() + ", " + where + (done.isEmpty() ? "" : " ; " + String.join(", ", done))),
                    false);
        }
        return bots.size();
    }

    static int remove(CommandSourceStack source, String name) {
        MinecraftServer server = source.getServer();
        BotRecord record = PlayerBots.book(server).named(name);
        if (record == null) {
            source.sendFailure(Component.literal("Aucun coequipier nomme " + name + "."));
            return 0;
        }
        BotPlayer bot = PlayerBots.online(server, record);
        PlayerBots.forget(server, record.id());
        if (bot != null) {
            PlayerBots.disconnect(bot, "Retire");
        }
        source.sendSuccess(() -> Component.literal("Coequipier " + name + " retire."), true);
        return 1;
    }

    /** Un coequipier pour un joueur donne, la ou est la source (au point de depart depuis la console). */
    static int create(CommandSourceStack source, String name, String ownerName) {
        MinecraftServer server = source.getServer();
        ServerPlayer onlineOwner = server.getPlayerList().getPlayerByName(ownerName);
        UUID owner = onlineOwner != null ? onlineOwner.getUUID()
                : server.services().nameToIdCache().get(ownerName).map(NameAndId::id)
                .orElseGet(() -> NameAndId.createOffline(ownerName).id());
        if (PlayerBots.book(server).ofOwner(owner) != null) {
            source.sendFailure(Component.literal(ownerName + " a deja un coequipier."));
            return 0;
        }
        String refusal = refuse(server, name, null, null);
        if (refusal != null) {
            source.sendFailure(Component.literal(refusal));
            return 0;
        }
        BotRecord record = BotRecord.fresh(UUIDUtil.createOfflinePlayerUUID(name), name, owner, ownerName,
                System.currentTimeMillis());
        PlayerBots.save(server, record);
        ServerLevel level = source.getLevel();
        Vec3 at = source.getEntity() != null ? source.getPosition()
                : Vec3.atBottomCenterOf(BotWork.worldSpawn(server));
        if (source.getEntity() == null) {
            level = server.overworld();
        }
        BotPlayer bot = PlayerBots.spawn(server, record, level, at, 0.0f);
        if (bot == null) {
            PlayerBots.forget(server, record.id());
            source.sendFailure(Component.literal("La connexion a echoue (voir le journal)."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Coequipier " + name + " cree pour " + ownerName + "."), true);
        return 1;
    }

    // -- Le chat -----------------------------------------------------------------------------------------------

    /** « Gaston, recolte » : le reste du message (en minuscules, sans accents) apres son nom. */
    static void chat(ServerPlayer owner, UUID id, String rest, String raw) {
        MinecraftServer server = owner.level().getServer();
        BotRecord record = PlayerBots.record(server, id);
        BotPlayer bot = record == null ? null : PlayerBots.online(server, record);
        if (bot == null) {
            return;
        }
        BotTalk talk = bot.brain().talk();
        talk.heard(raw);
        // une question sur lui (« t'as vu des arbres ? » ne lance pas le bucheron), sa reponse a ce qu'il
        // vient de demander, ce que son proprietaire dit de lui-meme : avant les ordres
        if (talk.answer(owner, record, raw)) {
            return;
        }
        // ses reglages : combien il parle de lui-meme, se taire
        if (has(rest, "parle moins", "moins bavard", "arrete tes remarques", "arrete de commenter")) {
            chatter(owner, record.mind().chatter() == BotMind.Chatter.OFTEN ? BotMind.Chatter.SOME
                    : BotMind.Chatter.QUIET);
            return;
        }
        if (has(rest, "parle plus", "plus bavard", "raconte moi des trucs", "papote", "dis moi ce que tu vois")) {
            chatter(owner, record.mind().chatter() == BotMind.Chatter.QUIET ? BotMind.Chatter.SOME
                    : BotMind.Chatter.OFTEN);
            return;
        }
        if (has(rest, "tais toi", "tais-toi", "chut", "silence")) {
            talk(owner, false);
            return;
        }
        if (has(rest, "tu peux parler", "reparle", "parle a nouveau")) {
            talk(owner, true);
            return;
        }
        // « eclaire le coin » : des torches la ou il fait sombre (avant « coin » de « garde le coin »)
        if (has(rest, "eclaire", "pose des torches", "mets des torches", "torches partout", "allume le coin")) {
            bot.brain().light();
            return;
        }
        // « cuis la viande », « fonds le fer », « fabrique 16 torches » : avant « donne-moi », « mine »...
        if (cook(owner, rest) || craft(owner, rest)) {
            return;
        }
        // ses affaires, la ou il est tombe : avant « va chercher » (un objet des coffres)
        if (has(rest, "mes affaires", "mon stuff", "mes trucs", "mon inventaire")) {
            if (has(rest, "rend", "redonne", "donne", "rapporte", "ramene", "file")) {
                bot.brain().giveBackNow();
            } else {
                bot.brain().recoverNow();
            }
            return;
        }
        // « donne-moi ton experience » avant « donne-moi 10 fer » (mais une fiole d'experience est un objet)
        boolean experience = (has(rest, "experience") || rest.matches("(?s).*\\bxp\\b.*"))
                && !has(rest, "fiole", "bouteille");
        if (experience) {
            xp(owner);
        } else if (has(rest, "apporte", "ramene", "donne-moi", "donne moi", "file-moi", "passe-moi", "il me faut",
                "j'ai besoin", "j ai besoin")) {
            fetch(owner, rest);
        } else if (has(rest, "ravitaille", "sers-toi", "sers toi", "va te servir", "chercher a manger")) {
            supply(owner);
        } else if (has(rest, "va chercher")) {
            fetch(owner, rest);
        } else if (has(rest, "reste", "attends", "stop", "afk", "bouge pas")) {
            order(owner, BotOrder.POST, AfkAction.NONE);
        } else if (has(rest, "peche")) {
            order(owner, BotOrder.POST, AfkAction.FISH);
        } else if (has(rest, "tape", "frappe", "attaque")) {
            order(owner, BotOrder.POST, AfkAction.ATTACK);
        } else if (has(rest, "garde", "protege", "surveille")) {
            order(owner, BotOrder.GUARD, AfkAction.NONE);
        } else if (has(rest, "recolte", "champ", "culture")) {
            order(owner, BotOrder.HARVEST, AfkAction.NONE);
        } else if (has(rest, "bucheron", "coupe", "abats", "arbre")) {
            order(owner, BotOrder.LUMBER, AfkAction.NONE);
        } else if (has(rest, "mine", "creuse", "minerai", "galerie")) {
            order(owner, BotOrder.MINE, AfkAction.NONE);
        } else if (has(rest, "golem", "boite", "croquette")) {
            golem(owner);
        } else if (has(rest, "range", "coffre", "depose")) {
            store(owner);
        } else if (has(rest, "mange")) {
            eat(owner);
        } else if (has(rest, "sac", "inventaire")) {
            bag(owner);
        } else if (has(rest, "suis", "suit", "suivre", "viens", "venir", "ici", "avec moi")) {
            order(owner, BotOrder.FOLLOW, AfkAction.NONE);
        } else if (!talk.chat(owner, raw) && !bot.brain().memory().unknown(raw)
                && !BotAi.ask(bot, owner, record, raw, true)) {
            // ni un ordre, ni la petite conversation (salut, merci, bravo...), ni un lieu, ni l'IA
            talk.dunno();
        }
    }

    /** Seul en ligne avec lui, un message sans son nom : la conversation seulement, jamais un ordre. */
    static void overheard(ServerPlayer owner, UUID id, String raw) {
        MinecraftServer server = owner.level().getServer();
        BotRecord record = PlayerBots.record(server, id);
        BotPlayer bot = record == null ? null : PlayerBots.online(server, record);
        if (bot != null) {
            bot.brain().talk().overheard(owner, record, raw);
        }
    }

    /** En prive (un message prive) : il comprend de meme, et repond en prive. */
    static void whisper(ServerPlayer owner, UUID id, String raw) {
        MinecraftServer server = owner.level().getServer();
        BotRecord record = PlayerBots.record(server, id);
        BotPlayer bot = record == null ? null : PlayerBots.online(server, record);
        if (bot != null) {
            bot.brain().whisper(owner, () -> chat(owner, id, PlayerBots.plain(raw), raw));
        }
    }

    private static boolean has(String text, String... words) {
        for (String word : words) {
            if (text.contains(word)) {
                return true;
            }
        }
        return false;
    }

    // -- Les noms ------------------------------------------------------------------------------------------------

    /** Pourquoi ce nom ne va pas (null s'il va) : la forme d'un pseudo, et personne de connecte ne le porte. */
    static String refuse(MinecraftServer server, String name, UUID self, ServerPlayer owner) {
        if (!NAME.matcher(name).matches()) {
            return "Un nom de 3 a 16 lettres, chiffres ou _ .";
        }
        if (owner != null && owner.getGameProfile().name().equalsIgnoreCase(name)) {
            return "C'est ton propre nom.";
        }
        BotRecord taken = PlayerBots.book(server).named(name);
        if (taken != null && !taken.id().equals(self)) {
            return "Un autre coequipier s'appelle deja " + name + ".";
        }
        ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        if (player != null && !player.getUUID().equals(self)) {
            return "Un joueur connecte s'appelle deja " + name + ".";
        }
        // pas de recherche dans le cache des pseudos : hors ligne, elle invente un joueur pour
        // n'importe quel nom ; en ligne, elle interroge Mojang depuis le fil du serveur
        return null;
    }

    private static String freeName(MinecraftServer server) {
        for (String name : NAMES) {
            if (refuse(server, name, null, null) == null) {
                return name;
            }
        }
        return "Coequipier" + (1 + server.overworld().getRandom().nextInt(999));
    }

    // -- Petits outils -----------------------------------------------------------------------------------------

    private static BotPlayer mine(ServerPlayer owner) {
        MinecraftServer server = owner.level().getServer();
        BotRecord record = PlayerBots.of(owner);
        BotPlayer bot = record == null ? null : PlayerBots.online(server, record);
        if (bot == null) {
            fail(owner, record == null ? "Tu n'as pas de coequipier : /bot invoquer."
                    : record.name() + " n'est pas connecte : /bot rappeler.");
        }
        return bot;
    }

    /** A cote du proprietaire, sur un sol sur. */
    static Vec3 beside(ServerPlayer owner) {
        BlockPos side = owner.blockPosition().relative(owner.getDirection().getClockWise());
        BlockPos safe = BotWork.safeNear(owner.level(), side, 2);
        return safe != null ? Vec3.atBottomCenterOf(safe) : owner.position();
    }

    private static int fail(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.RED));
        return 0;
    }
}
