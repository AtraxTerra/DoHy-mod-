package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.util.Plural;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * La discussion : ce que son proprietaire lui dit et qui n'est pas un ordre. Des questions sur lui
 * (ca va, tu fais quoi, t'es ou, ton sac, combien de fer, quoi de neuf, ton niveau...), auxquelles
 * il repond d'apres son etat reel ; la petite conversation (salut, merci, bravo, une blague), avec un
 * peu de caractere et jamais deux fois de suite la meme phrase (les « barks » qui se repetent lassent
 * vite) ; et le fil : ses propres questions (« Et toi ? », « Tu veux que je te rejoigne ? ») attendent
 * un oui ou un non un moment. Il garde les derniers echanges (le menu les montre).
 */
final class BotTalk {

    /** Une ligne du fil : de son proprietaire ou de lui, et quand (le temps du monde). */
    record Line(boolean owner, Component text, long at) {
    }

    /** Ce qu'il vient de demander : la reponse qu'il attend, un moment. */
    private enum Pending {
        NONE, MOOD, COME, FOOD
    }

    /** Les questions qu'il comprend, dans l'ordre ou il les essaie. */
    private enum Ask {
        JOKE("blague|fais moi rire|un truc drole|une histoire drole"),
        NAME("comment (tu t'?appelles|t'?appelles tu|tu t appelles)|c'?est quoi ton (pre)?nom|ton (pre)?nom"
                + "|qui es tu|t'?es qui|tu es qui|t es qui|presente toi"),
        OWNER("je suis qui|qui je suis|qui suis je|c'?est qui ton (chef|patron|maitre|proprio)"
                + "|a qui (tu es|t'?es)"),
        LEVEL("ton niveau|(t'?es|tu es) niveau|quel niveau|combien d'?(xp|experience|niveaux?)"
                + "|(t'?as|tu as|as tu) (combien d'?|de l'?|des )?(xp|experience)"),
        STAT("combien (de |d'?)(monstres?|mobs?|zombies?|creepers?|squelettes?|arbres?|minerais?"
                + "|recoltes?|poissons?|prises?|ko|fois)"),
        DANGER("(il )?y a (du|un) danger|c'?est dangereux|(il )?y a des (monstres|mobs|ennemis)|on est en securite"
                + "|(tu entends|t'?entends|entends tu) (quelque chose|des|un bruit)|des (monstres|mobs) (autour|par ici"
                + "|dans le coin)|c'?est sur ici|c'?est safe|on est tranquilles?|on risque quelque chose"),
        WHAT("c'?est quoi (ca|cela|ce (?!biome|coin|lieu)[a-z]+|cet (?!endroit)[a-z]+|cette [a-z]+|la dessus"
                + "|la bas)|qu'?est ce que c'?est"
                + "|qu est ce que c est|c'?est qui (ca|lui|celui la|celle la)|tu sais ce que c'?est"),
        SEE("qu'?est ce que tu vois|qu est ce que tu vois|tu vois quoi|que vois tu|tu vois quelque chose"
                + "|(il )?y a quoi (autour|par ici|ici|dans le coin)"
                + "|qu'?est ce qu'?il y a (autour|par ici|dans le coin)"
                + "|qu'?y a t il autour|regarde autour( de toi)?|decris (moi )?(le coin|ce que tu vois|les alentours"
                + "|ce qu'?il y a)|tu remarques quelque chose"),
        NEEDS("besoin de quoi|de quoi (as tu|tu as|t'?as) besoin|besoin de quelque chose|il te manque"
                + "|te manque t il|tu manques de"),
        WHERE("t'?es ou|t es ou|tu es ou|ou es tu|ou t'?es|ou tu es|ou est ce que tu es|(t'?es|tu es) loin"
                + "|ta position|tes coordonnees|tes coords?|ou te trouves tu|ou tu te trouves"),
        DOING("tu fais quoi|que fais tu|qu'?est ce que tu (fais|fabriques|fous)|tu (fous|fabriques) quoi"
                + "|(t'?es|tu es) (en train|occupe)|ton ordre|ta mission|ton boulot|tu bosses|tu travailles"),
        NEWS("quoi de (neuf|beau|nouveau)|du nouveau|raconte|(t'?as|tu as) fait quoi|qu'?as tu fait"
                + "|qu'?est ce que (tu as|t'?as) fait|ta journee|ton bilan|tes stats|tes statistiques"
                + "|ca avance"),
        INVENTORY("(tu as|t'?as|tu portes|tu transportes) quoi|qu'?est ce que (tu as|t'?as) (sur toi"
                + "|dans ton sac)|qu'?as tu|y a quoi dans ton sac|il y a quoi dans ton sac|ton inventaire"
                + "|dans ton sac"),
        EQUIP("ton arme|ton epee|ton armure|ton equipement|ton stuff|(t'?es|tu es) (bien )?equipe|ta hache"
                + "|ta pioche|ton bouclier|tes outils"),
        HEALTH("ta vie|tes coeurs|(t'?es|tu es) blesse|(t'?as|tu as) mal|combien de (vie|coeurs|pv)|tes pv"
                + "|ta sante"),
        HUNGER("(t'?as|tu as|as tu) faim|ta faim|tu veux manger"),
        TIME("quelle heure|l'?heure|il fait (jour|nuit)|c'?est (le jour|la nuit)"),
        WEATHER("il pleut|la meteo|quel temps|il fait (beau|moche)|l'?orage|il neige"),
        BIOME("on est ou|on est dans quel|quel biome|c'?est quoi ce biome|c'?est quoi ici"),
        HELP("tu sais faire quoi|qu'?est ce que tu sais faire|que sais tu faire|tu peux faire quoi"
                + "|qu'?est ce que tu peux faire|comment (ca marche|on fait|je fais)"),
        AGE("(t'?as|tu as) quel age|quel age|depuis quand (t'?es|tu es) la"),
        FEEL("(t'?es|tu es) (content|heureux|triste|fatigue)|tu t'?ennuies|(t'?as|tu as) peur|tu m'?aimes"
                + "|tu t'?amuses"),
        FAVORITE("prefere|preferee|preferes|preferees|(tu aimes|t'?aimes) (quoi|le|la|les|bien)"),
        HOW("ca va|comment (tu vas|vas tu|ca va)|tu vas bien|vas tu bien|la forme|en forme|bien ou quoi"
                + "|comment tu te sens|tu te sens comment|et toi");

        final Pattern pattern;

        Ask(String regex) {
            pattern = words(regex);
        }
    }

    /** Ce que son proprietaire dit de lui-meme : il y repond aussi. */
    private enum Mood {
        HUNGRY("j'?ai (faim|la dalle)|je meurs de faim"),
        TIRED("je suis (fatigue|creve|naze|epuise|mort de fatigue)|je vais (dormir|me coucher)"),
        BORED("je m'?ennuie|je sais pas quoi faire|on fait quoi"),
        SCARED("j'?ai peur"),
        SAD("je (suis|me sens) (triste|mal|seul|nul)|j'?ai pas le moral"),
        BRB("je reviens|je reviens vite|brb|je dois y aller|je m'?absente"),
        BACK("je suis (de retour|revenu|la)|me revoila|re"),
        HAPPY("je suis (content|heureux|ravi|trop content)"),
        MINING("je (vais|pars) (miner|a la mine|creuser)");

        final Pattern pattern;

        Mood(String regex) {
            pattern = words(regex);
        }
    }

    private static final Pattern GREET = words("salut|bonjour|coucou|hello|hi|yo|hey|bonsoir|wesh|slt|bjr"
            + "|bonne journee");
    private static final Pattern BYE = words("a plus|a toute|bye|au revoir|a demain|ciao|tchao|bonne nuit"
            + "|je (me deco|deco|pars|m'?en vais)");
    private static final Pattern THANKS = words("merci|thx|thanks|thank you");
    private static final Pattern PRAISE = words("bravo|bien joue|genial|super|parfait|excellent|nickel|gg"
            + "|trop bien|trop fort|(t'?es|tu es) (le meilleur|trop fort|fort|genial|top|un boss|un chef"
            + "|incroyable)");
    private static final Pattern INSULT = words("(t'?es|tu es) (nul|bete|idiot|debile|naze|stupide|con)|nul"
            + "|idiot|debile|imbecile|stupide|abruti|ta gueule|tg|ferme la");
    private static final Pattern LOVE = words("je t'?aime|je t'?adore|(t'?es|tu es) mon (pote|ami|meilleur ami)"
            + "|mon pote|bisous?|mon ami");
    private static final Pattern SORRY = words("pardon|desole|excuse moi|dsl");
    private static final Pattern LAUGH = Pattern.compile("^(lol|mdr|ptdr|xd|ha(ha)+h?|hi(hi)+|he(he)+|ah(ah)+"
            + "|ah ah)\\b");
    private static final Pattern OK = Pattern.compile("^(ok|okay|oki|d'?accord|dac|ca marche|cool|top|nice"
            + "|bien|parfait|super|bon)$");
    private static final Pattern YES = Pattern.compile("^(oui|ouais|ouai|yes|yep|ok|okay|d'?accord|vas y"
            + "|carrement|bien sur|volontiers|grave|stp|s'?il te plait|avec plaisir)\\b");
    private static final Pattern NO = Pattern.compile("^(non|nan|no|nope|pas maintenant|laisse|plus tard"
            + "|pas besoin|ca ira)\\b");
    private static final Pattern GOOD = Pattern.compile("^(bien|ca va|oui|super|nickel|tranquille|top"
            + "|tres bien|pas mal|parfait|genial|ca roule|impeccable|au top|tranquillou|niquel|cool)\\b");
    private static final Pattern BAD = Pattern.compile("^(mal|bof|pas (trop|tres|top|terrible|bien|fou)|non"
            + "|fatigue|creve|triste|ca va pas|moyen|nul|bof bof)\\b");
    /** Une vraie question (sans point d'interrogation) : ses premiers mots. */
    private static final Pattern ASKING = Pattern.compile("^(est ce|qu'?est|qu est|quoi|qui|quand|pourquoi"
            + "|comment|combien|ou |quel|quelle|quels|quelles|as tu|es tu|sais tu|vas tu|peux tu)");
    /** Une demande polie, pas une question : « tu peux me suivre ? », « tu viens ? ». */
    private static final Pattern REQUEST = words("tu peux|peux tu|tu pourrais|pourrais tu|est ce que tu peux"
            + "|tu veux bien|voudrais tu|tu voudrais|tu me suis|tu viens|tu ranges|tu manges|tu rentres");
    private static final Pattern ITEM = Pattern.compile("(?:^| )(?:combien (?:de |d'|d )|(?:t'?as|tu as|as tu"
            + "|t'?aurais|tu aurais|il te reste|t'?en as|tu en as|t en as) (?:encore )?(?:des |du |de la |de l'"
            + "|de l |un |une |de ))(.+)$");
    private static final Pattern FILLER = Pattern.compile("\\b(sur toi|dans ton sac|dans ton inventaire"
            + "|dans les coffres|dans tes coffres|en tout|encore|t'?as|tu as|il te reste|en stock|gaston)\\b");

    private static final List<String> JOKES = List.of(
            "Pourquoi les creepers n'ont pas d'amis ? Parce qu'ils explosent a chaque calin.",
            "Que dit un zombie au soleil ? Rien : il brule d'impatience.",
            "Pourquoi l'Enderman ne joue jamais a cache-cache ? Il deteste qu'on le regarde.",
            "Un diamant, c'est comme un ami : on creuse longtemps pour en trouver un vrai.",
            "Mon grand-pere etait une pioche en bois. Il a fini en baton.",
            "Pourquoi le poulet traverse le chunk ? Pour pondre de l'autre cote.",
            "J'ai demande son prix a un villageois. Il a repondu \"hmm\". Je n'ai toujours pas compris.",
            "Que dit un squelette qui rate sa cible ? \"Ca m'a fait ni chaud ni froid, je suis tout en os.\"",
            "Pourquoi les vaches ne vont jamais dans le Nether ? Elles preferent la meuh-teo d'ici.",
            "Qu'est-ce qui est vert, qui fait sssss et qui n'a plus d'amis ? Moi, si tu ne me donnes pas de pain.");

    private final BotPlayer bot;
    private final ArrayDeque<Line> lines = new ArrayDeque<>();
    private long heardAt = -100_000L;
    private Pending pending = Pending.NONE;
    private long pendingUntil;
    /** La derniere question comprise (pour « et des diamants ? »). */
    private Ask last;
    private long lastAt;
    /** La derniere phrase choisie, par sujet : pas deux fois de suite la meme. */
    private final Map<String, Integer> picked = new HashMap<>();
    /** Ses compteurs a la derniere question « quoi de neuf ? ». */
    private BotStats news;

    BotTalk(BotPlayer bot) {
        this.bot = bot;
    }

    /** Une suite de mots entiers (le texte est nettoye : minuscules, sans accents, mots separes par un espace). */
    private static Pattern words(String regex) {
        return Pattern.compile("(?<![a-z0-9'])(?:" + regex + ")(?![a-z0-9])");
    }

    /** Minuscules, sans accents, la ponctuation remplacee par des espaces (l'apostrophe gardee). */
    static String clean(String text) {
        return PlayerBots.plain(text).replace('\u2019', '\'').replaceAll("[^a-z0-9'+]+", " ").trim();
    }

    // -- Le fil ------------------------------------------------------------------------------------------

    /** Son proprietaire lui parle (le texte tel qu'il l'a ecrit). */
    void heard(String raw) {
        heardAt = bot.level().getGameTime();
        add(new Line(true, Component.literal(raw), heardAt));
    }

    /** Ce qu'il vient de dire, dans le chat ou en prive. */
    void said(Component text) {
        add(new Line(false, text, bot.level().getGameTime()));
    }

    private void add(Line line) {
        lines.addLast(line);
        while (lines.size() > 40) {
            lines.removeFirst();
        }
    }

    /** Ce message de son proprietaire n'etait pas pour lui (l'IA s'est tue) : le fil l'oublie. */
    void forget(String raw) {
        java.util.Iterator<Line> back = lines.descendingIterator();
        while (back.hasNext()) {
            Line line = back.next();
            if (line.owner() && line.text().getString().equals(raw)) {
                back.remove();
                return;
            }
        }
    }

    /** Les derniers echanges, du plus ancien au plus recent. */
    List<Line> recent(int count) {
        List<Line> all = new ArrayList<>(lines);
        return all.subList(Math.max(0, all.size() - count), all.size());
    }

    /** Depuis combien de ticks personne n'a rien dit (lui ou son proprietaire). */
    long quietFor() {
        return lines.isEmpty() ? Long.MAX_VALUE : bot.level().getGameTime() - lines.getLast().at();
    }

    // -- Comprendre --------------------------------------------------------------------------------------

    /**
     * Avant les ordres : sa reponse a ce qu'il vient de demander, une question sur lui, ce que son
     * proprietaire dit de lui-meme. Vrai s'il a repondu. Une question qu'il ne comprend pas n'est pas
     * prise pour un ordre (« t'as vu des arbres ? » ne lance pas le bucheron), sauf demande polie.
     */
    boolean answer(ServerPlayer owner, BotRecord record, String raw) {
        return answer(owner, record, raw, true);
    }

    /**
     * Seul en ligne avec lui, un message sans son nom : il ne repond qu'a ce qu'il comprend (une
     * question sur lui, la petite conversation, sa propre question en attente) ; jamais un ordre
     * (« le coffre est plein » ne le fait pas ranger), et rien s'il ne comprend pas.
     */
    void overheard(ServerPlayer owner, BotRecord record, String raw) {
        long before = heardAt;
        heard(raw);
        if (!answer(owner, record, raw, false) && !chat(owner, raw, false)
                && !BotAi.ask(bot, owner, record, raw, false)) {
            // ce n'etait pas pour lui (ou pas d'IA pour en juger) : le fil l'oublie
            lines.removeLast();
            heardAt = before;
        }
    }

    private boolean answer(ServerPlayer owner, BotRecord record, String raw, boolean named) {
        String text = clean(raw);
        if (text.isEmpty()) {
            return false;
        }
        if (pending(owner, text)) {
            return true;
        }
        // sa memoire : des lieux, des notes, des rappels (« ici c'est la mine », « rappelle-moi dans... »)
        if (bot.brain().memory().handle(owner, record, raw, named)) {
            return true;
        }
        // ce qu'il a vu de precieux en passant (« t'as vu des diamants ? »)
        if (BotSights.answer(bot.brain(), owner, record, text)) {
            return true;
        }
        // « qu'est-ce qu'il y a dans ce coffre ? », « combien de charbon dans le four ? »
        if (BotStock.answer(bot.brain(), bot, owner, text)) {
            return true;
        }
        if (raw.trim().endsWith("?") && text.matches("(ton|ta|tes) (sac|inventaire|affaires)")) {
            say(bag());
            last = Ask.INVENTORY;
            lastAt = bot.level().getGameTime();
            return true;
        }
        Ask ask = understand(text);
        if (ask == null || ask.ordinal() > Ask.STAT.ordinal()) {
            // « combien de fer ? », « t'as des diamants ? » (avant « t'as quoi ? »)
            Matcher wanted = ITEM.matcher(text);
            if (wanted.find() && item(owner, wanted.group(1))) {
                return true;
            }
        }
        if (ask != null && reply(owner, record, ask, text)) {
            last = ask;
            lastAt = bot.level().getGameTime();
            return true;
        }
        if (followUp(owner, text)) {
            return true;
        }
        for (Mood mood : Mood.values()) {
            if (mood.pattern.matcher(text).find()) {
                mood(owner, mood);
                return true;
            }
        }
        boolean question = raw.trim().endsWith("?") || ASKING.matcher(text).find();
        if (named && question && !REQUEST.matcher(text).find()) {
            // une vraie IA, si elle est branchee ; sinon, il avoue ne pas savoir
            if (BotAi.ask(bot, owner, record, raw, true)) {
                return true;
            }
            say(pick("dunno", "Bonne question... je ne sais pas.", "Aucune idee, desole.",
                    "Hmm, ca je ne sais pas.") + " Demande-moi plutot : ca va ?, tu fais quoi ?, t'es ou ?, "
                    + "ton sac ?, quoi de neuf ?");
            return true;
        }
        return false;
    }

    /** Apres les ordres : la petite conversation. Vrai s'il a repondu. */
    boolean chat(ServerPlayer owner, String raw) {
        return chat(owner, raw, true);
    }

    private boolean chat(ServerPlayer owner, String raw, boolean named) {
        String text = clean(raw);
        String name = owner.getGameProfile().name();
        if (LAUGH.matcher(text).find()) {
            boolean joke = last == Ask.JOKE && bot.level().getGameTime() - lastAt < 1200L;
            if (!named && !joke) {
                return false;
            }
            say(joke ? pick("laughJoke", "Hehe, j'en ai d'autres !", "Content que ca te plaise !",
                    "Je suis plutot drole pour un coequipier, non ?") : pick("laugh", "Hehe.", "Haha !", ":)"));
            return true;
        }
        if (THANKS.matcher(text).find()) {
            say(pick("thanks", "Avec plaisir !", "De rien !", "Quand tu veux.",
                    "C'est normal, on est une equipe."));
            return true;
        }
        if (BYE.matcher(text).find()) {
            say(text.contains("nuit") ? "Bonne nuit " + name + " ! Je veille." : pick("bye", "A plus " + name
                    + " !", "A bientot !", "Je garde la base en t'attendant."));
            return true;
        }
        if (GREET.matcher(text).find()) {
            bot.brain().greet();
            if (bot.level().isDarkOutside()) {
                say("Bonsoir " + name + " !");
            } else if (bot.getRandom().nextInt(3) == 0) {
                say("Salut " + name + ", ca va ?");
                expect(Pending.MOOD);
            } else {
                say(pick("hello", "Salut " + name + " !", "Coucou " + name + " !", "Hey " + name + " !"));
            }
            return true;
        }
        if (LOVE.matcher(text).find()) {
            say(pick("love", "Moi aussi ! T'es le meilleur coequipier.", "Pareil ! On fait une sacree equipe.",
                    "Ooh, merci !"));
            return true;
        }
        if (PRAISE.matcher(text).find()) {
            say(pick("praise", "Merci ! J'apprends du meilleur.", "Hehe, merci !", "On fait une bonne equipe !",
                    "Je fais de mon mieux."));
            return true;
        }
        if (INSULT.matcher(text).find()) {
            say(pick("insult", "Aie... je fais de mon mieux, tu sais.", "Je vais faire comme si je n'avais rien "
                    + "entendu.", "Dis-moi ce qui ne va pas, je ferai mieux.", "Moi aussi je t'aime."));
            return true;
        }
        if (SORRY.matcher(text).find()) {
            say(pick("sorry", "Pas de souci.", "Ce n'est rien.", "T'inquiete."));
            return true;
        }
        if (named && (OK.matcher(text).matches() || YES.matcher(text).find() || NO.matcher(text).find())) {
            say(pick("ok", "Ok !", "Ca marche.", "D'accord."));
            return true;
        }
        return false;
    }

    /** Il n'a pas compris. */
    void dunno() {
        say(pick("lost", "Hmm, je n'ai pas compris.", "Pardon ? Je n'ai pas saisi.",
                "Je ne suis qu'un coequipier, dis-le-moi plus simplement.") + " Un ordre (suis-moi, reste, "
                + "coupe du bois, mine, range...) ou une question (ca va ?, tu fais quoi ?, t'es ou ?).");
    }

    private static Ask understand(String text) {
        for (Ask ask : Ask.values()) {
            if (ask.pattern.matcher(text).find()) {
                return ask;
            }
        }
        return null;
    }

    // -- Ses questions a lui -----------------------------------------------------------------------------

    private void expect(Pending kind) {
        pending = kind;
        pendingUntil = bot.level().getGameTime() + 600L;
    }

    /** Sa question attend une reponse : oui, non, bien, mal. */
    private boolean pending(ServerPlayer owner, String text) {
        Pending kind = pending;
        if (kind == Pending.NONE || bot.level().getGameTime() > pendingUntil) {
            pending = Pending.NONE;
            return false;
        }
        switch (kind) {
            case MOOD -> {
                if (GOOD.matcher(text).find()) {
                    pending = Pending.NONE;
                    say(pick("good", "Tant mieux !", "Super !", "Cool, alors on continue !"));
                    if (text.contains("et toi")) {
                        how(false);
                    }
                    return true;
                }
                if (BAD.matcher(text).find()) {
                    pending = Pending.NONE;
                    say(pick("bad", "Oh... Courage, je suis la si tu as besoin.",
                            "Mince. Une pause, un peu de pain, et ca ira mieux.",
                            "Je suis la, moi. On fait une bonne equipe."));
                    return true;
                }
            }
            case COME -> {
                if (YES.matcher(text).find()) {
                    pending = Pending.NONE;
                    BotOrders.order(owner, BotOrder.FOLLOW, AfkAction.NONE);
                    return true;
                }
                if (NO.matcher(text).find()) {
                    pending = Pending.NONE;
                    say("D'accord, je reste ici.");
                    return true;
                }
            }
            case FOOD -> {
                if (YES.matcher(text).find()) {
                    pending = Pending.NONE;
                    BotOrders.fetch(owner, "a manger");
                    return true;
                }
                if (NO.matcher(text).find()) {
                    pending = Pending.NONE;
                    say("D'accord. Dis-moi si tu changes d'avis.");
                    return true;
                }
            }
            default -> {
            }
        }
        return false;
    }

    /** « Et des diamants ? » juste apres une question sur un objet. */
    private boolean followUp(ServerPlayer owner, String text) {
        if (last != Ask.STAT && last != Ask.INVENTORY || bot.level().getGameTime() - lastAt > 1200L
                || !text.startsWith("et ")) {
            return false;
        }
        String what = text.substring(3).replaceFirst("^(des|du|de la|de l'|les|le|la|l')\\s*", "");
        return !what.isEmpty() && item(owner, what);
    }

    // -- Ses reponses ------------------------------------------------------------------------------------

    private boolean reply(ServerPlayer owner, BotRecord record, Ask ask, String text) {
        if (record == null) {
            return false;
        }
        BotBrain brain = bot.brain();
        String name = owner.getGameProfile().name();
        switch (ask) {
            case JOKE -> say(pick("joke", JOKES.toArray(String[]::new)));
            case NAME -> say("Moi c'est " + record.name() + ", ton coequipier. Je te suis, je me bats, je recolte, "
                    + "je coupe du bois, je mine... et je discute.");
            case OWNER -> say(pick("owner", "Tu es " + name + ", mon chef d'equipe !", "Toi ? " + name
                    + ", le meilleur joueur du serveur.", "Mon coequipier prefere : " + name + "."));
            case LEVEL -> say(BotOrders.experience(bot) == 0 ? "Niveau 0 : pas encore d'experience." : "Je suis "
                    + "niveau " + bot.experienceLevel + " (" + BotOrders.experience(bot) + " points). Dis-moi "
                    + "\"donne-moi ton xp\" quand tu les veux.");
            case STAT -> say(stat(record, text));
            case DANGER -> say(BotSenses.danger(bot, owner));
            case WHAT -> say(BotSenses.what(bot, owner));
            case SEE -> say(BotSenses.around(bot, owner));
            case NEEDS -> needs(owner, record);
            case WHERE -> where(owner);
            case DOING -> say(doing(brain, record, owner));
            case NEWS -> say(news(brain, record, owner));
            case INVENTORY -> say(bag());
            case EQUIP -> say(equipment());
            case HEALTH -> say(health());
            case HUNGER -> hunger();
            case TIME -> say(time());
            case WEATHER -> say(weather(text));
            case BIOME -> say(biome());
            case HELP -> say("Je sais suivre, tenir ton poste AFK, garder le coin, recolter, pecher, couper du "
                    + "bois, miner, ranger au bon coffre, m'occuper de ta boite a golem, t'apporter ce que tu "
                    + "veux des coffres, mettre et prendre dans un coffre, un tiroir ou une machine (mets 10 "
                    + "charbon dans le four, vide ce coffre), ouvrir et fermer les portes, actionner un bouton ou "
                    + "un levier, m'arreter a un nombre ou a une heure (coupe 32 buches, peche 10 minutes), surveiller "
                    + "une machine (previens-moi quand le four a fini, rapporte-moi ce qui en sort), m'occuper des "
                    + "betes (nourris les vaches, tonds les moutons, trais les vaches, ramasse les oeufs), casser le "
                    + "bloc que tu regardes, aller la ou tu regardes (va la), monter en bateau avec toi, et "
                    + "discuter. Ouvre mon menu : /bot.");
            case AGE -> say(age(record));
            case FEEL -> say(feeling(record, text));
            case FAVORITE -> say(favorite(text));
            case HOW -> how(!text.contains("et toi"));
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Ca va ? D'apres sa vie et sa faim ; {@code askBack} : parfois, il retourne la question. */
    private void how(boolean askBack) {
        float health = bot.getHealth() / Math.max(1.0f, bot.getMaxHealth());
        int food = bot.getFoodData().getFoodLevel();
        if (bot.brain().knockedOut()) {
            say("Je me releve d'un KO... ca va aller.");
            return;
        }
        if (health < 0.5f) {
            say("Bof, j'ai pris des coups : " + Mth.ceil(bot.getHealth() / 2.0f) + " coeurs sur "
                    + Mth.ceil(bot.getMaxHealth() / 2.0f) + ".");
        } else if (food < 8) {
            say("J'ai un peu faim (" + food + " sur 20). Sinon ca va.");
        } else {
            say(pick("how", "Ca va bien !", "Tres bien, merci !", "Au top ! On fait quoi ?", "Ca roule !"));
        }
        if (askBack && bot.getRandom().nextInt(2) == 0) {
            say("Et toi ?");
            expect(Pending.MOOD);
        }
    }

    /** Ce qu'il fait en ce moment, d'apres son etat. */
    Component doing(BotBrain brain, BotRecord record, ServerPlayer owner) {
        Component now = doingNow(brain, record, owner);
        String goal = brain.goalProgress();
        if (goal != null) {
            // « coupe 32 buches » : ou il en est
            now = Component.empty().append(now).append(" J'en suis a " + goal + ".");
        }
        List<Component> watched = brain.watching();
        if (!watched.isEmpty()) {
            // « previens-moi quand c'est pret » : ce qu'il surveille en meme temps
            MutableComponent more = Component.empty().append(now).append(" Je surveille aussi : ");
            for (int index = 0; index < watched.size(); index++) {
                more.append(index > 0 ? ", " : "").append(watched.get(index));
            }
            now = more.append(".");
        }
        List<String> next = brain.laterLabels();
        if (next.isEmpty()) {
            return now;
        }
        return Component.empty().append(now).append(" Ensuite : " + String.join(", puis ", next) + ".");
    }

    private Component doingNow(BotBrain brain, BotRecord record, ServerPlayer owner) {
        if (brain.knockedOut()) {
            return Component.literal("Je me repose, je suis KO. Encore quelques secondes.");
        }
        if (bot.isSleeping()) {
            return Component.literal("Je dors... zzz.");
        }
        LivingEntity foe = brain.foe();
        if (foe != null && foe.isAlive()) {
            return Component.literal("Je me bats contre ").append(foe.getName()).append(" !");
        }
        Component errand = brain.errandDoing();
        if (errand != null) {
            return errand;
        }
        if (record.order() == BotOrder.SITE) {
            // le nom du bloc du chantier, dans la langue de chacun
            return brain.siteDoing();
        }
        BotStats done = record.stats();
        return Component.literal(switch (record.order()) {
            case FOLLOW -> owner == null || owner.level() != bot.level() ? "Je t'attends la ou tu m'as laisse."
                    : bot.distanceToSqr(owner) > 24.0d * 24.0d ? "Je te rejoins." : "Je te suis.";
            case POST -> switch (record.afk()) {
                case ATTACK -> "Je tape ce qui passe devant moi, a mon poste ("
                        + Plural.of(done.kills(), "monstre vaincu", "monstres vaincus") + ").";
                case FISH -> "Je peche a mon poste (" + Plural.of(done.fish(), "prise") + ").";
                case NONE -> "Je tiens ta place, connecte pour toi.";
            };
            case GUARD -> "Je garde le coin.";
            case HARVEST -> "Je m'occupe des cultures (" + Plural.of(done.harvested(), "recolte") + ").";
            case LUMBER -> "Je coupe du bois : " + Plural.of(done.trees(), "arbre abattu", "arbres abattus") + ".";
            case MINE -> "Je creuse ta mine : " + Plural.of(done.ores(), "minerai") + " pour l'instant.";
            case SITE -> "Je travaille a mon chantier.";
        });
    }

    private void where(ServerPlayer owner) {
        BlockPos pos = bot.blockPosition();
        String at = "en " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
        Level level = bot.level();
        if (owner.level() != level) {
            say("Je suis " + dimension(level) + ", " + at + " : pas dans la meme dimension que toi.");
            return;
        }
        double dx = bot.getX() - owner.getX();
        double dz = bot.getZ() - owner.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 4.0d) {
            say("Juste a cote de toi (" + at + ").");
            return;
        }
        say("A " + Math.round(distance) + " blocs " + direction(dx, dz) + " de toi, " + at + ".");
        if (distance > 48.0d) {
            say("Tu veux que je te rejoigne ?");
            expect(Pending.COME);
        }
    }

    /** La direction vers lui, vue de son proprietaire : le nord vers -Z, l'est vers +X. */
    static String direction(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        int sector = Math.floorMod(Math.round(angle / 45.0d), 8);
        return new String[]{"au nord", "au nord-est", "a l'est", "au sud-est", "au sud", "au sud-ouest",
                "a l'ouest", "au nord-ouest"}[sector];
    }

    static String dimension(Level level) {
        return dimension(level.dimension());
    }

    static String dimension(ResourceKey<Level> key) {
        String path = key.identifier().getPath();
        return switch (path) {
            case "overworld" -> "dans le monde normal";
            case "the_nether" -> "dans le Nether";
            case "the_end" -> "dans l'End";
            default -> "dans la dimension " + path.replace('_', ' ');
        };
    }

    private void needs(ServerPlayer owner, BotRecord record) {
        List<String> missing = new ArrayList<>();
        for (BotSupply.Need need : BotSupply.needs(bot, record, null)) {
            missing.add(switch (need) {
                case FOOD -> "a manger";
                case WEAPON -> "une arme";
                case ROD -> "une canne a peche";
                case SEEDS -> "des graines";
                case AXE -> "une hache";
                case PICKAXE -> "une pioche";
                case TORCH -> "des torches";
            });
        }
        if (missing.isEmpty()) {
            say(bot.getFoodData().getFoodLevel() < 10 ? "Un peu a manger, j'ai faim." : pick("noneed",
                    "Rien, j'ai tout ce qu'il me faut !", "Rien pour l'instant, merci.", "Je suis bien equipe."));
            return;
        }
        say("Il me manque " + String.join(" et ", missing) + ". Mets-en dans un coffre pres de moi, je me "
                + "servirai.");
    }

    private Component news(BotBrain brain, BotRecord record, ServerPlayer owner) {
        BotStats now = record.stats();
        List<String> done = PlayerBots.summary(news == null ? now : now.since(news));
        String when = news == null ? "Depuis mon arrivee : " : "Depuis tout a l'heure : ";
        news = now;
        MutableComponent text = Component.literal(done.isEmpty() ? "Rien de neuf. "
                : when + String.join(", ", done) + ". ");
        return text.append(doing(brain, record, owner));
    }

    private String stat(BotRecord record, String text) {
        String said = statLine(record, text);
        return said.startsWith("0 ") ? "Aucun pour l'instant." : said;
    }

    private String statLine(BotRecord record, String text) {
        BotStats done = record.stats();
        if (text.matches(".*\\b(monstres?|mobs?|zombies?|creepers?|squelettes?)\\b.*")) {
            return Plural.of(done.kills(), "monstre vaincu", "monstres vaincus") + " depuis mon arrivee.";
        }
        if (text.matches(".*\\barbres?\\b.*")) {
            return Plural.of(done.trees(), "arbre abattu", "arbres abattus") + " depuis mon arrivee.";
        }
        if (text.matches(".*\\bminerais?\\b.*")) {
            return Plural.of(done.ores(), "minerai") + " depuis mon arrivee.";
        }
        if (text.matches(".*\\brecoltes?\\b.*")) {
            return Plural.of(done.harvested(), "recolte") + " depuis mon arrivee.";
        }
        if (text.matches(".*\\b(poissons?|prises?)\\b.*")) {
            return Plural.of(done.fish(), "prise") + " a la peche depuis mon arrivee.";
        }
        return done.knockouts() == 0 ? "Jamais KO pour l'instant !" : Plural.of(done.knockouts(), "KO", "KO")
                + " depuis mon arrivee. Je me releve toujours.";
    }

    /** « Combien de fer ? », « t'as des diamants ? » : son sac et les coffres pres de lui. */
    private boolean item(ServerPlayer owner, String what) {
        String words = FILLER.matcher(what).replaceAll(" ").replaceAll("\\s+", " ").trim();
        BotWords.Wish wish = BotWords.parse(words);
        if (wish.words().isEmpty() || !(bot.level() instanceof ServerLevel level)) {
            return false;
        }
        Map<Item, Integer> carried = carried();
        Map<Item, Integer> stored = BotFetch.stock(level, BotFetch.sources(bot, level, bot.brain().home(), owner));
        Map<Item, Integer> all = new HashMap<>(stored);
        carried.forEach((item, count) -> all.merge(item, count, Integer::sum));
        Item item = BotWords.match(wish, all.keySet(), all);
        if (item == null) {
            List<Item> every = new ArrayList<>();
            BuiltInRegistries.ITEM.forEach(every::add);
            Item named = BotWords.match(wish, every, Map.of());
            if (named == null) {
                return false;
            }
            say(Component.literal("Pas de ").append(new ItemStack(named).getHoverName())
                    .append(" sur moi, ni dans les coffres pres d'ici."));
            return true;
        }
        int mine = carried.getOrDefault(item, 0);
        int there = stored.getOrDefault(item, 0);
        MutableComponent text;
        if (mine > 0) {
            text = Component.literal("J'ai ").append(BotSupply.label(ItemResource.of(item), mine)).append(" sur moi");
            if (there > 0) {
                text.append(", et " + there + " dans les coffres pres d'ici");
            }
        } else {
            text = Component.literal("Rien sur moi, mais ").append(BotSupply.label(ItemResource.of(item), there))
                    .append(" dans les coffres pres d'ici");
        }
        say(text.append("."));
        last = Ask.INVENTORY;
        lastAt = bot.level().getGameTime();
        return true;
    }

    /** Ce qu'il a sur lui, objet par objet. */
    private Map<Item, Integer> carried() {
        Map<Item, Integer> counts = new LinkedHashMap<>();
        for (int index = 0; index < bot.getInventory().getContainerSize(); index++) {
            ItemStack stack = bot.getInventory().getItem(index);
            if (!stack.isEmpty()) {
                counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        return counts;
    }

    Component bag() {
        Map<Item, Integer> counts = carried();
        if (counts.isEmpty()) {
            return Component.literal("Mon sac est vide. Donne-moi une arme et a manger, ca aide !");
        }
        List<Map.Entry<Item, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        MutableComponent text = Component.literal("Sur moi : ");
        int shown = Math.min(6, sorted.size());
        for (int index = 0; index < shown; index++) {
            if (index > 0) {
                text.append(", ");
            }
            text.append(BotSupply.label(ItemResource.of(sorted.get(index).getKey()), sorted.get(index).getValue()));
        }
        if (sorted.size() > shown) {
            text.append(" et " + Plural.of(sorted.size() - shown, "autre chose", "autres choses"));
        }
        return text.append(" (" + BotGear.used(bot) + " cases sur " + BotGear.BAG + ").");
    }

    private Component equipment() {
        ItemStack main = bot.getMainHandItem();
        ItemStack other = bot.getOffhandItem();
        MutableComponent text = Component.literal("En main : ").append(main.isEmpty() ? Component.literal("rien")
                : main.getHoverName());
        if (!other.isEmpty()) {
            text.append(", dans l'autre main : ").append(other.getHoverName());
        }
        List<Component> armor = new ArrayList<>();
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET}) {
            ItemStack piece = bot.getItemBySlot(slot);
            if (!piece.isEmpty()) {
                armor.add(piece.getHoverName());
            }
        }
        if (armor.isEmpty()) {
            return text.append(". Pas d'armure : donne-m'en une, je la mettrai.");
        }
        text.append(". Sur moi : ");
        for (int index = 0; index < armor.size(); index++) {
            text.append(index == 0 ? Component.empty() : Component.literal(", ")).append(armor.get(index));
        }
        return text.append(".");
    }

    private String health() {
        int hearts = Mth.ceil(bot.getHealth() / 2.0f);
        int max = Mth.ceil(bot.getMaxHealth() / 2.0f);
        return "J'ai " + Plural.of(hearts, "coeur") + " sur " + max + (hearts * 2 < max ? ". Un peu de pain et "
                + "ca ira mieux." : hearts == max ? ", en pleine forme." : ".");
    }

    private void hunger() {
        int food = bot.getFoodData().getFoodLevel();
        if (food >= 18) {
            say("Non, ca va (" + food + " sur 20).");
        } else if (food >= 10) {
            say("Un peu (" + food + " sur 20), je mangerai bientot.");
        } else if (BotGear.food(bot) >= 0) {
            say("Oui (" + food + " sur 20) ! J'ai de quoi manger, je m'en occupe.");
        } else {
            say("Oui (" + food + " sur 20), et je n'ai rien a manger. Tu veux que j'aille en chercher au coffre ?");
            expect(Pending.FOOD);
        }
    }

    String time() {
        long ticks = Math.floorMod(bot.level().getOverworldClockTime(), 24000L);
        int hour = (int) ((ticks / 1000L + 6L) % 24L);
        int minute = (int) (ticks % 1000L * 60L / 1000L);
        String clock = hour + "h" + (minute < 10 ? "0" : "") + minute;
        return "Il est " + clock + (bot.level().isDarkOutside() ? ", il fait nuit : attention aux monstres."
                : ", il fait jour.");
    }

    private String weather() {
        Level level = bot.level();
        if (level.isThundering()) {
            return "De l'orage ! Restons a l'abri.";
        }
        if (level.isRaining()) {
            return level.isRainingAt(bot.blockPosition().above()) ? "Il pleut, je suis trempe." : "Il pleut "
                    + "dehors.";
        }
        return pick("weather", "Il fait beau.", "Pas un nuage.", "Beau temps pour miner... enfin, sous terre.");
    }

    /** « Il pleut ? » : non, d'abord. */
    private String weather(String text) {
        String said = weather();
        return text.contains("pleut") && !bot.level().isRaining() ? "Non. " + said : said;
    }

    private Component biome() {
        BlockPos pos = bot.blockPosition();
        MutableComponent text = Component.literal("Ici, c'est : ");
        bot.level().getBiome(pos).unwrapKey().ifPresentOrElse(key -> {
            Identifier id = key.identifier();
            text.append(Component.translatable("biome." + id.getNamespace() + "." + id.getPath()));
        }, () -> text.append("je ne sais trop ou"));
        return text.append(" (en " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + ", "
                + dimension(bot.level()) + ").");
    }

    private String age(BotRecord record) {
        long minutes = record.stats().minutes();
        String online = minutes >= 60L ? Plural.of(minutes / 60L, "heure") + " en ligne" : minutes > 0L
                ? Plural.of(minutes, "minute") + " en ligne" : "a l'instant";
        if (record.created() <= 0L) {
            return "Je suis la depuis un moment (" + online + ").";
        }
        long days = (System.currentTimeMillis() - record.created()) / 86_400_000L;
        return (days <= 0 ? "Je suis arrive aujourd'hui" : "Je suis la depuis " + Plural.of(days, "jour"))
                + " (" + online + ").";
    }

    private String feeling(BotRecord record, String text) {
        if (text.contains("triste")) {
            return "Triste ? Pas avec toi.";
        }
        if (text.contains("fatigue")) {
            return bot.level().isDarkOutside() ? "Un peu, il fait nuit... Tu vas te coucher ?" : "Jamais !";
        }
        if (text.contains("ennuie")) {
            return record.order() == BotOrder.POST ? "Un peu, a garder ta place... mais c'est mon role."
                    : "Jamais avec toi.";
        }
        if (text.contains("peur")) {
            return bot.getOffhandItem().isEmpty() ? "Des creepers, oui... un bouclier m'aiderait."
                    : "Des creepers, un peu. Mais j'ai mon bouclier.";
        }
        if (text.contains("aimes")) {
            return "Bien sur ! T'es mon coequipier.";
        }
        if (text.contains("amuses")) {
            return "Oui ! Surtout quand on mine.";
        }
        boolean fine = bot.getHealth() >= bot.getMaxHealth() * 0.7f && bot.getFoodData().getFoodLevel() >= 14;
        return fine ? "Oui ! On fait une bonne equipe." : "Ca irait mieux avec un peu de pain.";
    }

    private static String favorite(String text) {
        if (text.matches(".*\\b(bloc|blocs|matiere)\\b.*")) {
            return "La pierre taillee : solide, modeste, toujours la quand il faut. Un peu comme moi.";
        }
        if (text.matches(".*\\b(nourriture|manger|plat|bouffe|repas)\\b.*")) {
            return "Le pain : simple, et ca se range bien.";
        }
        if (text.matches(".*\\b(mob|mobs|monstre|animal|animaux|bete)\\b.*")) {
            return "Les loups : fideles, et ils mordent pour toi. Pas les creepers.";
        }
        if (text.matches(".*\\b(biome|endroit|coin|paysage)\\b.*")) {
            return "Les forets : du bois a perte de vue.";
        }
        if (text.matches(".*\\b(couleur)\\b.*")) {
            return "Le vert, comme l'emeraude.";
        }
        if (text.matches(".*\\b(outil|arme)\\b.*")) {
            return "La pioche, evidemment.";
        }
        if (text.matches(".*\\b(musique|son|chanson)\\b.*")) {
            return "Le bruit d'une pioche dans la roche.";
        }
        return "J'aime creuser, couper du bois, et passer du temps avec toi.";
    }

    /** Ce que son proprietaire dit de lui-meme. */
    private void mood(ServerPlayer owner, Mood mood) {
        String name = owner.getGameProfile().name();
        switch (mood) {
            case HUNGRY -> {
                say("Je peux t'apporter a manger. Tu veux ?");
                expect(Pending.FOOD);
            }
            case TIRED -> say(pick("tired", "Va te reposer, je monte la garde.", "Bonne idee, je veille sur la "
                    + "base.", "Repose-toi " + name + ", je m'occupe de tout."));
            case BORED -> say(pick("bored", "On pourrait aller miner ? Dis-moi \"mine\" devant une paroi.",
                    "Une partie de bucheron ? Dis-moi \"coupe du bois\".", "Allons explorer, je te suis !"));
            case SCARED -> say("Je suis la. Reste pres de moi.");
            case SAD -> say(pick("sad", "Je suis la, moi. On fait une bonne equipe.", "Courage " + name
                    + ". Tu veux une blague ?", "Ca va aller. Je reste avec toi."));
            case BRB -> say(pick("brb", "D'accord, je t'attends ici.", "A tout de suite !", "Je ne bouge pas."));
            case BACK -> {
                bot.brain().greet();
                say(pick("back", "Te revoila !", "Bon retour " + name + " !", "Ah, te voila !"));
            }
            case MINING -> say("Bonne chance ! Ramene des diamants.");
            case HAPPY -> say(pick("happy", "Moi aussi !", "Tant mieux, ca fait plaisir.", "Genial !"));
        }
    }

    // -- Dire ----------------------------------------------------------------------------------------------

    private void say(String text) {
        say(Component.literal(text));
    }

    private void say(Component text) {
        bot.brain().say(text, true);
    }

    /** Une des phrases, au hasard, mais jamais la meme que la derniere fois pour ce sujet. */
    String pick(String key, String... options) {
        int previous = picked.getOrDefault(key, -1);
        int index = bot.getRandom().nextInt(options.length);
        if (options.length > 1 && index == previous) {
            index = (index + 1 + bot.getRandom().nextInt(options.length - 1)) % options.length;
        }
        picked.put(key, index);
        return options[index];
    }
}
