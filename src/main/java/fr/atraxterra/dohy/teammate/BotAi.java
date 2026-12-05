package fr.atraxterra.dohy.teammate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.util.Plural;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Une vraie IA, facultative. Ce que la discussion integree ne comprend pas part chez un modele de
 * langage : Claude (Anthropic), ou tout service compatible avec l'API d'OpenAI (OpenAI, Mistral,
 * OpenRouter...), avec la cle d'API que le proprietaire du serveur met lui-meme dans
 * {@code config/berskar-ia.toml}. Sans cle, rien ne change. La cle reste sur le serveur : la config
 * commune n'est pas envoyee aux joueurs, et la cle n'est jamais ecrite dans le journal.
 *
 * <p>Le modele connait l'etat reel du coequipier (vie, faim, ordre, sac, lieux, notes, rappels) et le
 * fil des derniers echanges ; il peut lancer un ordre d'une action entre crochets en fin de reponse
 * (« J'y vais ! [bucheron] », comme les commandes que Mindcraft fait ecrire a ses bots), et se taire
 * (« [silence] ») quand un message sans son nom ne s'adresse pas a lui. L'appel part hors du fil du
 * serveur ; la reponse revient dans le chat (ou en prive). Une question a la fois par coequipier, et
 * un plafond par jour pour tout le serveur (le cout).
 */
public final class BotAi {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.ConfigValue<String> KEY;
    public static final ModConfigSpec.ConfigValue<String> PROVIDER;
    public static final ModConfigSpec.ConfigValue<String> URL;
    public static final ModConfigSpec.ConfigValue<String> MODEL;
    public static final ModConfigSpec.BooleanValue OVERHEARD;
    public static final ModConfigSpec.BooleanValue ACTIONS;
    public static final ModConfigSpec.IntValue DAILY;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Une vraie IA pour le coequipier (facultatif) : elle repond a ce que sa discussion integree",
                "ne comprend pas, et peut lancer ses ordres. Sans cle : la discussion integree seulement.",
                "La cle reste sur le serveur : elle n'est jamais envoyee aux joueurs ni ecrite dans le journal.",
                "Le fichier se relit tout seul quand tu l'enregistres ; /bot ia montre ou ca en est.").push("ia");
        KEY = builder.comment("Ta cle d'API, chez ton fournisseur (vide : pas d'IA).").define("cle", "");
        PROVIDER = builder.comment("anthropic (Claude), openai, ou mistral ; tout autre service compatible avec",
                "l'API d'OpenAI (OpenRouter, Groq...) : openai, avec son adresse ci-dessous.")
                .define("fournisseur", "anthropic");
        URL = builder.comment("L'adresse de l'API (vide : celle du fournisseur).").define("adresse", "");
        MODEL = builder.comment("Le modele (vide : celui du fournisseur, claude-haiku-5-5 pour anthropic,",
                "mistral-small-latest pour mistral ; pour openai, mets le nom d'un modele de ton compte).")
                .define("modele", "");
        OVERHEARD = builder.comment("Seul en ligne avec lui, il repond aussi a ce que tu ecris sans son nom (l'IA se",
                "tait si ce n'est visiblement pas pour lui).").define("sans_nom", true);
        ACTIONS = builder.comment("L'IA peut lui donner un ordre (suis, reste, bucheron, mine, apporte...) quand tu",
                "le demandes avec d'autres mots que les siens.").define("actions", true);
        DAILY = builder.comment("Au plus tant de questions a l'IA par jour, pour tout le serveur (le cout).")
                .defineInRange("par_jour", 300, 0, 100_000);
        SPEC = builder.pop().build();
    }

    private static final String ANTHROPIC = "https://api.anthropic.com/v1/messages";
    private static final String OPENAI = "https://api.openai.com/v1/chat/completions";
    private static final String MISTRAL = "https://api.mistral.ai/v1/chat/completions";

    /** Les actions qu'il connait (la premiere trouvee compte). */
    private static final Set<String> KNOWN = Set.of("suis", "suivre", "reste", "rester", "poste", "garde", "garder",
            "recolte", "recolter", "bucheron", "bois", "mine", "miner", "peche", "pecher", "tape", "taper", "range",
            "ranger", "mange", "manger", "ravitaille", "golem", "xp", "experience", "apporte", "va", "affaires",
            "fabrique", "cuis", "eclaire", "ouvre", "ferme", "appuie", "actionne", "sonne", "casse", "monte",
            "descends", "extrais", "montre", "mets", "prends", "vide", "remplis", "recharge", "transfere", "coupe",
            "attends", "previens", "releve", "rapporte", "nourris", "tonds", "trais", "ramasse");
    /** Une action en fin de reponse : « [bucheron] », « [apporte: 10 fer] », « [va: la mine] ». */
    private static final Pattern ACTION = Pattern.compile("\\[\\s*([A-Za-z\u00C0-\u00FF]+)\\s*(?::\\s*([^\\]]*))?\\]");
    /** Une phrase a conditions (« si », « quand », « sauf »...) : la vraie IA plutot que des mots-cles. */
    private static final Pattern COMPLEX = Pattern.compile("(?:^| )(?:si|quand|lorsque|jusqu'?a|jusqu|tant que"
            + "|des que|sauf|sans|mais|sinon|au lieu|plutot|d'abord|avant|seulement|uniquement|chaque|toutes les"
            + "|pendant que|a moins|parce que|car|pour que)(?: |$)");
    /** « 120 64 -300 », « 120 -300 » : des coordonnees. */
    private static final Pattern COORDS = Pattern.compile("^(-?\\d{1,7})[\\s,;/]+(-?\\d{1,7})"
            + "(?:[\\s,;/]+(-?\\d{1,7}))?$");
    /** Ce qui ressemble a une cle dans un message d'erreur : jamais dans le journal. */
    private static final Pattern SECRET = Pattern.compile("(?i)(sk|key|token)[-_a-z0-9]{6,}");

    private static HttpClient http;
    /** Les coequipiers qui attendent une reponse : une question a la fois. */
    private static final Set<UUID> BUSY = new HashSet<>();
    private static LocalDate day = LocalDate.now();
    private static int used;
    /** Ce modele refuse « thinking: disabled » (Anthropic) : on ne l'envoie plus. */
    private static volatile boolean thinkingRefused;
    private static volatile String lastError = "";

    private BotAi() {
    }

    /** Essais seulement (branche temporaire) : la reponse du modele, sans cle ni reseau. */
    static volatile java.util.function.Function<String, String> TEST;

    /** Une cle et un modele (la config lue) : l'IA est branchee. */
    static boolean enabled() {
        if (TEST != null) {
            return true;
        }
        try {
            return !KEY.get().isBlank() && !model().isEmpty();
        } catch (IllegalStateException notLoaded) {
            return false;
        }
    }

    private static String provider() {
        String provider = PROVIDER.get().trim().toLowerCase(Locale.ROOT);
        return provider.equals("mistral") || provider.equals("openai") ? provider : "anthropic";
    }

    private static String url() {
        String url = URL.get().trim();
        if (!url.isEmpty()) {
            return url;
        }
        return switch (provider()) {
            case "openai" -> OPENAI;
            case "mistral" -> MISTRAL;
            default -> ANTHROPIC;
        };
    }

    static String model() {
        String model = MODEL.get().trim();
        if (!model.isEmpty()) {
            return model;
        }
        // pour openai et les services compatibles, les noms changent trop : a choisir dans son compte
        return switch (provider()) {
            case "mistral" -> "mistral-small-latest";
            case "openai" -> "";
            default -> "claude-haiku-5-5";
        };
    }

    // -- La question --------------------------------------------------------------------------------------

    /**
     * Ce que la discussion integree n'a pas compris : a l'IA, si elle est branchee. Vrai si la question
     * part (la reponse viendra dans le chat) ; faux sinon (pas de cle, il se tait, le plafond du jour) :
     * la discussion integree repond comme avant. {@code named} : son nom dit (ou en prive) ; sinon,
     * seul en ligne avec lui, un message sans son nom.
     */
    static boolean ask(BotPlayer bot, ServerPlayer owner, BotRecord record, String raw, boolean named) {
        return ask(bot, owner, record, raw, named, null);
    }

    /**
     * Une phrase longue ou a conditions (sept mots, ou quatre avec « si », « quand », « sauf »...), et l'IA
     * branchee avec ses ordres : elle la comprendra mieux que des mots-cles. Les ordres courts restent a
     * la discussion integree (tout de suite, et sans rien couter).
     */
    static boolean plans(String rest) {
        if (!enabled() || !ACTIONS.get()) {
            return false;
        }
        String text = BotTalk.clean(rest);
        Matcher polite = BotUse.POLITE.matcher(text);
        if (polite.lookingAt()) {
            text = text.substring(polite.end());
        }
        text = text.replaceAll("(?: (?:stp|svp|s'?il te plait|merci|please|vite))+$", "").trim();
        int words = text.isEmpty() ? 0 : text.split(" ").length;
        return words >= 7 || words >= 4 && COMPLEX.matcher(text).find();
    }

    /**
     * Comme {@link #ask(BotPlayer, ServerPlayer, BotRecord, String, boolean)} ; {@code fallback} : ce qu'il
     * fait si l'IA ne repond pas (en panne), a la place de « je ne sais pas ».
     */
    static boolean ask(BotPlayer bot, ServerPlayer owner, BotRecord record, String raw, boolean named,
                       Runnable fallback) {
        if (record == null || !enabled() || !named && !OVERHEARD.get()) {
            return false;
        }
        BotBrain brain = bot.brain();
        boolean privately = brain.whispering() != null;
        if (!privately && !record.talk()) {
            return false;
        }
        UUID id = bot.getUUID();
        if (BUSY.contains(id)) {
            if (named) {
                brain.say("Une seconde, je reflechis encore a ce que tu m'as dit.", true);
            }
            return named;
        }
        LocalDate today = LocalDate.now();
        if (!today.equals(day)) {
            day = today;
            used = 0;
        }
        if (used >= DAILY.get()) {
            if (used == DAILY.get()) {
                DoHy.LOGGER.info("Coequipier : plafond du jour atteint pour l'IA ({} questions)", used);
                used++;
            }
            return false;
        }
        used++;
        BUSY.add(id);
        String system = system(bot, owner, record, named);
        List<String[]> thread = thread(brain.talk());
        MinecraftServer server = owner.level().getServer();
        UUID ownerId = owner.getUUID();
        send(system, thread).whenComplete((answer, error) -> server.execute(() -> {
            BUSY.remove(id);
            deliver(server, id, ownerId, privately, named, raw, answer, error, fallback);
        }));
        return true;
    }

    /** La reponse, de retour sur le fil du serveur : la dire, lancer l'action ; en panne, la discussion integree. */
    private static void deliver(MinecraftServer server, UUID botId, UUID ownerId, boolean privately, boolean named,
                                String raw, String answer, Throwable error, Runnable fallback) {
        BotRecord record = PlayerBots.record(server, botId);
        BotPlayer bot = record == null ? null : PlayerBots.online(server, record);
        ServerPlayer owner = server.getPlayerList().getPlayer(ownerId);
        if (bot == null || owner == null || owner instanceof BotPlayer) {
            return;
        }
        BotBrain brain = bot.brain();
        if (error != null || answer == null) {
            lastError = reason(error);
            DoHy.LOGGER.warn("Coequipier : l'IA n'a pas repondu ({})", lastError);
            if (fallback != null) {
                // en panne : ce qu'il en comprend tout seul
                speak(brain, owner, privately, fallback);
            } else if (named) {
                speak(brain, owner, privately, () -> brain.talk().dunno());
            }
            return;
        }
        lastError = "";
        Reply reply = parse(answer);
        if (reply.silent()) {
            if (!named) {
                // ce n'etait pas pour lui : le fil l'oublie, comme sans IA
                brain.talk().forget(raw);
            }
            return;
        }
        speak(brain, owner, privately, () -> {
            if (!reply.text().isEmpty()) {
                brain.say(reply.text(), true);
            }
            if (reply.action() != null && ACTIONS.get()) {
                act(owner, record, reply.action(), reply.argument());
                // les suivantes, l'une apres l'autre, avec ce qu'il regarde maintenant
                BotPoint.Gaze gaze = BotPoint.gaze(owner);
                for (String[] next : reply.then()) {
                    brain.later(() -> {
                        ServerPlayer now = server.getPlayerList().getPlayer(ownerId);
                        BotRecord fresh = PlayerBots.record(server, botId);
                        if (now != null && fresh != null) {
                            act(now, fresh, next[0], next[1]);
                        }
                    }, gaze, next[1].isBlank() ? next[0] : next[0] + " " + next[1]);
                }
            }
        });
    }

    private static void speak(BotBrain brain, ServerPlayer owner, boolean privately, Runnable words) {
        if (privately) {
            brain.whisper(owner, words);
        } else {
            words.run();
        }
    }

    /** Une action entre crochets : l'ordre qui va (ses mots a lui le disent ensuite). */
    private static void act(ServerPlayer owner, BotRecord record, String action, String argument) {
        switch (action) {
            case "suis", "suivre" -> BotOrders.order(owner, BotOrder.FOLLOW, AfkAction.NONE);
            // avec un but s'il en dit un : « [bucheron: 32 buches] », « [peche: 10 minutes] »
            case "reste", "rester", "poste", "attends" ->
                    BotOrders.work(owner, BotOrder.POST, AfkAction.NONE, argument);
            case "garde", "garder" -> BotOrders.work(owner, BotOrder.GUARD, AfkAction.NONE, argument);
            case "recolte", "recolter" -> BotOrders.work(owner, BotOrder.HARVEST, AfkAction.NONE, argument);
            case "bucheron", "bois", "coupe" -> BotOrders.work(owner, BotOrder.LUMBER, AfkAction.NONE, argument);
            case "mine", "miner" -> BotOrders.work(owner, BotOrder.MINE, AfkAction.NONE, argument);
            case "peche", "pecher" -> BotOrders.work(owner, BotOrder.POST, AfkAction.FISH, argument);
            case "tape", "taper" -> BotOrders.work(owner, BotOrder.POST, AfkAction.ATTACK, argument);
            case "range", "ranger" -> BotOrders.store(owner);
            case "mange", "manger" -> BotOrders.eat(owner);
            case "ravitaille" -> BotOrders.supply(owner);
            case "golem" -> BotOrders.golem(owner);
            case "xp", "experience" -> BotOrders.xp(owner);
            case "apporte" -> {
                if (!argument.isBlank()) {
                    BotOrders.fetch(owner, "apporte-moi " + argument);
                }
            }
            case "cuis" -> BotOrders.cook(owner, "cuis " + argument);
            case "eclaire" -> BotOrders.light(owner);
            case "fabrique" -> {
                if (!argument.isBlank()) {
                    BotOrders.craft(owner, "fabrique " + argument);
                }
            }
            case "affaires" -> {
                BotPlayer bot = PlayerBots.online(owner.level().getServer(), record);
                if (bot != null && !record.mind().keep().isEmpty()) {
                    bot.brain().giveBackNow();
                } else if (bot != null) {
                    bot.brain().recoverNow();
                }
            }
            case "va" -> {
                Matcher coords = COORDS.matcher(argument.trim());
                List<BotMind.Place> found = BotMemory.find(record.mind().places(), argument);
                if (coords.matches()) {
                    // des coordonnees : x y z, ou x z
                    boolean flat = coords.group(3) == null;
                    BotOrders.goTo(owner, Integer.parseInt(coords.group(1)), flat ? null
                            : Integer.valueOf(coords.group(2)), Integer.parseInt(coords.group(flat ? 2 : 3)));
                } else if (!found.isEmpty()) {
                    BotOrders.go(owner, found.getFirst());
                } else if (BotTalk.clean(argument).matches("(?:|la|ici|la bas|labas|par la)")) {
                    // l'endroit qu'il regarde
                    BotOrders.there(owner);
                }
            }
            case "ouvre", "ferme" -> {
                BotUse.Request request = BotUse.understand(BotTalk.clean(action + " " + argument));
                BotOrders.use(owner, request != null ? request : new BotUse.Request(action.equals("ouvre")
                        ? BotUse.Act.OPEN : BotUse.Act.CLOSE, BotUse.Thing.ANY, false));
            }
            case "appuie" -> BotOrders.use(owner, new BotUse.Request(BotUse.Act.PRESS, BotUse.Thing.BUTTON, false));
            case "actionne" -> BotOrders.use(owner, new BotUse.Request(BotUse.Act.LEVER_FLIP, BotUse.Thing.LEVER,
                    false));
            case "sonne" -> BotOrders.use(owner, new BotUse.Request(BotUse.Act.RING, BotUse.Thing.BELL, false));
            case "casse" -> BotOrders.use(owner, new BotUse.Request(BotUse.Act.BREAK, BotUse.Thing.ANY, false, true));
            case "monte" -> BotOrders.ride(owner);
            case "descends" -> BotOrders.dismount(owner);
            case "extrais", "montre" -> {
                BotPlayer bot = PlayerBots.online(owner.level().getServer(), record);
                String family = BotSights.family(BotTalk.clean(argument));
                if (bot == null) {
                    return;
                }
                if (action.equals("extrais")) {
                    BotSights.mine(owner, bot, record, family == null ? "*" : family);
                } else {
                    BotSights.order(owner, bot, "montre moi " + (family == null ? "ce que tu as vu"
                            : BotTalk.clean(argument)));
                }
            }
            // ses mains dans un coffre, un tiroir, une machine : « mets: 10 charbon dans le four »
            case "mets", "prends", "vide", "remplis", "recharge", "transfere" ->
                    BotOrders.stock(owner, action + " " + argument);
            // l'elevage
            case "nourris" -> BotOrders.herd(owner, BotHerd.Job.BREED, argument);
            case "tonds" -> BotOrders.herd(owner, BotHerd.Job.SHEAR, argument);
            case "trais" -> BotOrders.herd(owner, BotHerd.Job.MILK, argument);
            case "ramasse" -> BotOrders.herd(owner, BotHerd.Job.GATHER, argument);
            // une machine a surveiller : le dire, le prendre, ou le lui apporter quand c'est pret
            case "previens" -> BotOrders.watch(owner, BotWatch.Then.TELL, argument);
            case "releve" -> BotOrders.watch(owner, BotWatch.Then.KEEP, argument);
            case "rapporte" -> BotOrders.watch(owner, BotWatch.Then.BRING, argument);
            default -> DoHy.LOGGER.debug("Coequipier : action inconnue de l'IA ({})", action);
        }
    }

    // -- Ce que le modele sait --------------------------------------------------------------------------------

    /** Qui il est, comment parler, son etat reel, ses actions. */
    private static String system(BotPlayer bot, ServerPlayer owner, BotRecord record, boolean named) {
        BotBrain brain = bot.brain();
        BotTalk talk = brain.talk();
        String name = record.name();
        String chief = owner.getGameProfile().name();
        StringBuilder text = new StringBuilder();
        text.append("Tu es ").append(name).append(", un joueur de Minecraft : le coequipier de ").append(chief)
                .append(" sur le serveur Berskar (un serveur a la Paladium). Tu joues avec lui : tu le suis, tu te ")
                .append("bats, tu recoltes, tu peches, tu coupes du bois, tu mines, tu ranges dans les coffres, tu te ")
                .append("sers des coffres, des tiroirs et des machines (y mettre, y prendre), ")
                .append("tu tiens son poste quand il est absent.\n");
        text.append("Tu parles dans le chat du jeu : une ou deux phrases courtes, en francais familier et ")
                .append("chaleureux, sans emoji, sans mise en forme, sans accents. Tu tutoies ").append(chief)
                .append(". Ne pretends jamais avoir fait ou vu ce que tu n'as pas fait ou vu ; si tu ne sais pas, ")
                .append("dis-le simplement.\n");
        text.append("Ton etat, maintenant :\n");
        text.append("- vie ").append(Math.round(bot.getHealth())).append(" sur ").append(Math.round(bot.getMaxHealth()))
                .append(", faim ").append(bot.getFoodData().getFoodLevel()).append(" sur 20, niveau ")
                .append(bot.experienceLevel).append(" ;\n");
        text.append("- ce que tu fais : ").append(talk.doing(brain, record, owner).getString()).append('\n');
        Level level = bot.level();
        String weather = !level.dimensionType().hasSkyLight() ? "pas de ciel ici" : level.isThundering() ? "orage"
                : level.isRaining() ? "pluie" : "beau temps";
        text.append("- tu es en ").append(bot.blockPosition().toShortString()).append(", ")
                .append(BotTalk.dimension(level)).append(" ; ").append(talk.time()).append(" Meteo : ")
                .append(weather).append(".\n");
        text.append("- ").append(talk.bag().getString()).append('\n');
        if (owner.level() == bot.level()) {
            text.append("- ").append(chief).append(" est a ")
                    .append(Plural.of(Math.round(Math.sqrt(bot.distanceToSqr(owner))), "bloc")).append(" de toi.\n");
        } else {
            text.append("- ").append(chief).append(" est dans une autre dimension que toi.\n");
        }
        BotMind mind = record.mind();
        if (!mind.places().isEmpty()) {
            List<String> places = new ArrayList<>();
            for (BotMind.Place place : mind.places()) {
                places.add(BotSaid.swap(place.name()) + " (" + BotMemory.near(owner, place) + " de " + chief + ")");
            }
            text.append("- les lieux que tu connais : ").append(String.join(", ", places)).append('\n');
        }
        if (!mind.keep().isEmpty()) {
            text.append("- tu gardes ses affaires, ramassees la ou il est tombe : ")
                    .append(BotRecover.count(mind.keep())).append(" (tu les lui rends des qu'il est la).\n");
        }
        if (!mind.notes().isEmpty()) {
            List<String> notes = new ArrayList<>();
            for (BotMind.Note note : mind.notes().subList(Math.max(0, mind.notes().size() - 8), mind.notes().size())) {
                notes.add(note.text());
            }
            text.append("- ce que ").append(chief).append(" t'a demande de retenir : ")
                    .append(String.join(" ; ", notes)).append('\n');
        }
        if (owner.level() == bot.level() && bot.distanceToSqr(owner) < 48.0d * 48.0d) {
            // ce qu'il voit vraiment : il en parle sans rien inventer
            text.append(BotSenses.forAi(bot, owner));
        }
        text.append(BotSights.forAi(record, owner));
        text.append(BotStock.forAi(bot, owner));
        if (ACTIONS.get()) {
            text.append("Si ").append(chief).append(" te demande clairement d'agir, termine ta reponse par une action ")
                    .append("entre crochets, ou par plusieurs dans l'ordre (six au plus) s'il en demande plusieurs ")
                    .append("a la suite ; chaque action attend la fin de la precedente : [suis] [reste] [garde] ")
                    .append("[recolte] [bucheron] [mine] [peche] [tape] ; avec un but, tu t'arretes et tu reviens ")
                    .append("quand il est atteint : [bucheron: 32 buches] [mine: 20 fer] [recolte: 64 ble] ")
                    .append("[peche: 5 poissons] [peche: 10 minutes] [reste: 2 minutes] [garde: 5 minutes] ; ")
                    .append("[range] [mange] [ravitaille] [golem] [xp] [affaires] [apporte: quantite objet] ")
                    .append("[apporte: 10 fer, 5 charbon] [va: x y z] (des coordonnees, a moins de 64 blocs de lui) ")
                    .append("[fabrique: quantite objet] [cuis: objet] [eclaire] ")
                    .append("[va: lieu connu] [va: la] (l'endroit que ").append(chief).append(" regarde) ")
                    .append("[ouvre: porte, portillon ou trappe] [ferme: ...] (celle qu'il regarde, sinon la plus ")
                    .append("proche ; [ferme: toutes les portes]) [appuie] (un bouton) [actionne] (un levier) ")
                    .append("[sonne] (une cloche) [casse] (le bloc qu'il regarde) [monte] (dans son bateau, ou le ")
                    .append("bateau ou le wagonnet qu'il regarde) [descends] [extrais: diamants] (tu mines un ")
                    .append("filon que tu as vu) [montre: diamants] (tu l'y emmenes) ")
                    .append("[mets: 10 charbon dans le four] [mets: tout dans ce coffre] (de ton sac vers un ")
                    .append("coffre, un tiroir ou une machine : celui qu'il regarde, ou nomme-le avec les mots de la ")
                    .append("liste ci-dessus, en francais, avec son cote s'il y en a plusieurs : le four de gauche) ")
                    .append("[prends: 3 fer dans le coffre] [vide: le four] (vers ton sac) [remplis: le four de ")
                    .append("charbon] [recharge: le four] (du combustible) [transfere: le fer du coffre vers le ")
                    .append("tiroir] ; une machine qui travaille, tu la surveilles de loin sans attendre devant : ")
                    .append("[previens: le four] (tu le lui dis quand elle a fini) [releve: le four] (tu prends ce ")
                    .append("qu'elle a produit des que c'est pret) [rapporte: le four] (tu le lui apportes des que ")
                    .append("c'est pret) ; les betes : [nourris: vaches] (deux par deux, elles font des petits) ")
                    .append("[tonds: moutons] [trais: 2] (le nombre de seaux de lait) [ramasse: oeufs] (ce qui ")
                    .append("traine par terre ; sans rien : tout). ")
                    .append("Reprends les quantites, les objets et les lieux exacts de sa demande. Une condition que ")
                    .append("tu ne peux pas tenir avec ces actions (attendre autre chose qu'une machine, surveiller ")
                    .append("un joueur) : dis-le-lui franchement au lieu de faire semblant. ")
                    .append("Ta phrase reste alors tres courte : l'action dit elle-meme ce que tu fais. Sans demande ")
                    .append("claire, pas d'action.\n");
        } else {
            text.append("Tu ne peux pas agir depuis cette conversation : pour un ordre, ").append(chief)
                    .append(" doit dire ton nom puis l'ordre (suis, reste, coupe du bois, mine, range...).\n");
        }
        if (!named) {
            text.append(chief).append(" n'a pas dit ton nom : s'il parle visiblement tout seul ou a quelqu'un ")
                    .append("d'autre, reponds seulement [silence].\n");
        }
        return text.toString();
    }

    /** Les derniers echanges, du plus ancien au plus recent : son proprietaire, puis lui, en alternance. */
    private static List<String[]> thread(BotTalk talk) {
        List<String[]> messages = new ArrayList<>();
        for (BotTalk.Line line : talk.recent(14)) {
            String role = line.owner() ? "user" : "assistant";
            String text = line.text().getString().trim();
            if (text.isEmpty()) {
                continue;
            }
            if (messages.isEmpty() && !line.owner()) {
                // le fil commence par son proprietaire
                continue;
            }
            if (!messages.isEmpty() && messages.getLast()[0].equals(role)) {
                messages.getLast()[1] = messages.getLast()[1] + "\n" + text;
            } else {
                messages.add(new String[]{role, text});
            }
        }
        if (messages.isEmpty() || !messages.getLast()[0].equals("user")) {
            messages.add(new String[]{"user", "..."});
        }
        return messages;
    }

    // -- L'appel ---------------------------------------------------------------------------------------------

    private static synchronized HttpClient http() {
        if (http == null) {
            http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        }
        return http;
    }

    private static CompletableFuture<String> send(String system, List<String[]> thread) {
        if (TEST != null) {
            DoHy.LOGGER.info("dohy-shots: a l'IA > {}", thread.getLast()[1]);
            String canned = TEST.apply(thread.getLast()[1]);
            return canned == null ? CompletableFuture.failedFuture(new IllegalStateException("panne d'essai"))
                    : CompletableFuture.completedFuture(canned);
        }
        String provider = provider();
        boolean anthropic = provider.equals("anthropic");
        String key = KEY.get().trim();
        String url = url();
        String model = model();
        try {
            HttpRequest request = request(anthropic, url, key, body(anthropic, model, system, thread,
                    !thinkingRefused));
            return http().sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .thenCompose(response -> {
                        if (anthropic && !thinkingRefused && response.statusCode() == 400
                                && response.body().contains("thinking")) {
                            // ce modele refuse qu'on coupe sa reflexion : sans le champ, une fois pour toutes
                            thinkingRefused = true;
                            return http().sendAsync(request(anthropic, url, key, body(true, model, system, thread,
                                    false)), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                        }
                        return CompletableFuture.completedFuture(response);
                    })
                    .thenApply(response -> read(anthropic, response));
        } catch (RuntimeException error) {
            return CompletableFuture.failedFuture(error);
        }
    }

    private static HttpRequest request(boolean anthropic, String url, String key, String body) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(25))
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (anthropic) {
            builder.header("x-api-key", key).header("anthropic-version", "2023-06-01");
        } else {
            builder.header("Authorization", "Bearer " + key);
        }
        return builder.build();
    }

    private static String body(boolean anthropic, String model, String system, List<String[]> thread,
                               boolean noThinking) {
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        JsonArray messages = new JsonArray();
        if (anthropic) {
            body.addProperty("max_tokens", noThinking ? 400 : 1600);
            body.addProperty("system", system);
            if (noThinking) {
                JsonObject thinking = new JsonObject();
                thinking.addProperty("type", "disabled");
                body.add("thinking", thinking);
            }
        } else {
            messages.add(message("system", system));
        }
        for (String[] line : thread) {
            messages.add(message(line[0], line[1]));
        }
        body.add("messages", messages);
        return body.toString();
    }

    private static JsonObject message(String role, String content) {
        JsonObject message = new JsonObject();
        message.addProperty("role", role);
        message.addProperty("content", content);
        return message;
    }

    /** Le texte de la reponse (Anthropic : le premier bloc de texte ; OpenAI : le premier choix). */
    private static String read(boolean anthropic, HttpResponse<String> response) {
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException("HTTP " + response.statusCode() + errorType(response.body()));
        }
        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        if (anthropic) {
            for (JsonElement block : json.getAsJsonArray("content")) {
                JsonObject object = block.getAsJsonObject();
                if (object.has("type") && object.get("type").getAsString().equals("text")) {
                    return object.get("text").getAsString();
                }
            }
            return "";
        }
        JsonArray choices = json.getAsJsonArray("choices");
        if (choices == null || choices.isEmpty()) {
            return "";
        }
        JsonElement content = choices.get(0).getAsJsonObject().getAsJsonObject("message").get("content");
        return content == null || content.isJsonNull() ? "" : content.getAsString();
    }

    /** « (authentication_error) » : le genre d'erreur, jamais le message entier (il peut citer la cle). */
    private static String errorType(String body) {
        try {
            JsonObject error = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("error");
            if (error != null && error.has("type") && !error.get("type").isJsonNull()) {
                return " (" + SECRET.matcher(error.get("type").getAsString()).replaceAll("***") + ")";
            }
            if (error != null && error.has("code") && !error.get("code").isJsonNull()) {
                return " (" + SECRET.matcher(error.get("code").getAsString()).replaceAll("***") + ")";
            }
        } catch (RuntimeException ignored) {
            // pas du JSON : le statut suffit
        }
        return "";
    }

    private static String reason(Throwable error) {
        Throwable cause = error;
        while (cause != null && cause.getCause() != null && (cause.getMessage() == null
                || cause instanceof java.util.concurrent.CompletionException)) {
            cause = cause.getCause();
        }
        if (cause == null) {
            return "reponse vide";
        }
        String message = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
        return SECRET.matcher(message).replaceAll("***");
    }

    // -- La reponse ------------------------------------------------------------------------------------------

    /**
     * Ce qu'il dira, l'action demandee (null sans action), les suivantes (« [va: la] [casse] » :
     * l'une apres l'autre, six en tout au plus), et s'il se tait.
     */
    record Reply(String text, String action, String argument, boolean silent, List<String[]> then) {

        Reply(String text, String action, String argument, boolean silent) {
            this(text, action, argument, silent, List.of());
        }
    }

    static Reply parse(String answer) {
        String text = answer == null ? "" : answer.trim();
        String action = null;
        String argument = "";
        boolean silent = false;
        List<String[]> then = new ArrayList<>();
        Matcher matcher = ACTION.matcher(text);
        while (matcher.find()) {
            String word = PlayerBots.plain(matcher.group(1));
            String said = matcher.group(2) == null ? "" : matcher.group(2).trim();
            if (word.equals("silence")) {
                silent = true;
            } else if (action == null && KNOWN.contains(word)) {
                action = word;
                argument = said;
            } else if (KNOWN.contains(word) && then.size() < 5) {
                then.add(new String[]{word, said});
            }
        }
        text = clean(ACTION.matcher(text).replaceAll(" "));
        return new Reply(text, action, argument, silent && action == null, List.copyOf(then));
    }

    /** Comme ses autres phrases : sans accents ni mise en forme, sur une ligne, pas trop long. */
    static String clean(String text) {
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('\u2019', '\'').replaceAll("\u00AB\\s*", "\"").replaceAll("\\s*\u00BB", "\"")
                .replace('\u201C', '"').replace('\u201D', '"').replace("\u0153", "oe").replace("\u0152", "Oe")
                .replaceAll("[*_#`~>|]", "").replaceAll("[\\p{So}\\p{Cs}\\p{Cn}]", "")
                .replaceAll("\\s+", " ").trim();
        if (plain.length() <= 280) {
            return plain;
        }
        String cut = plain.substring(0, 280);
        int end = Math.max(cut.lastIndexOf(". "), Math.max(cut.lastIndexOf("! "), cut.lastIndexOf("? ")));
        return end > 80 ? cut.substring(0, end + 1) : cut.substring(0, 277).trim() + "...";
    }

    // -- /bot ia -------------------------------------------------------------------------------------------------

    /** Ou en est l'IA : branchee ou non, le fournisseur, le modele, le compte du jour, la derniere erreur. */
    static int status(CommandSourceStack source) {
        if (!enabled()) {
            boolean keyed;
            try {
                keyed = !KEY.get().isBlank();
            } catch (IllegalStateException notLoaded) {
                keyed = false;
            }
            String why = keyed ? "il manque le nom du modele (modele) pour " + provider() : "mets une cle d'API "
                    + "(cle)";
            source.sendSuccess(() -> Component.literal("IA : non branchee : " + why + " dans config/berskar-ia.toml, "
                    + "sur le serveur (le fichier se relit tout seul).").withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        String error = lastError;
        source.sendSuccess(() -> Component.literal("IA : branchee (" + provider() + ", " + model() + "), "
                + Math.min(used, DAILY.get()) + " questions aujourd'hui sur " + DAILY.get()
                + (OVERHEARD.get() ? ", aussi sans son nom" : "") + (ACTIONS.get() ? ", avec les ordres" : "")
                + (error.isEmpty() ? "." : ". Derniere erreur : " + error + "."))
                .withStyle(ChatFormatting.GREEN), false);
        return 1;
    }
}
