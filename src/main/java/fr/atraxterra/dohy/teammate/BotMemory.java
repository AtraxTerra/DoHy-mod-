package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.util.Plural;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sa memoire : ce que son proprietaire lui apprend dans le chat, gardee d'une connexion a l'autre.
 * Des lieux (« ici c'est la mine » : il dit ou c'est, et y va), des notes (« retiens que le portail
 * est derriere la ferme ») et des rappels (« rappelle-moi dans 10 minutes de sortir le pain »), donnes
 * a l'heure reelle, meme apres un redemarrage du serveur. Tout se dit dans le chat du serveur, comme
 * a un joueur ; ce qu'il retient est repris tel que son proprietaire l'a ecrit.
 */
final class BotMemory {

    static final int PLACES = 20;
    static final int NOTES = 20;
    static final int REMINDERS = 10;
    /** Un rappel au plus tard dans vingt-quatre heures. */
    private static final long LONGEST = 24L * 3600L;
    /** « Oublie ca » : ce qu'il vient de retenir, pendant cinq minutes. */
    private static final long UNDO = 6000L;

    // -- Les phrases (sur le texte nettoye : minuscules, sans accents ni ponctuation) --------------------------

    /** « ok », « bon », « stp » : avant la demande. */
    private static final Pattern FILLER = Pattern.compile("(?:(?:ok|okay|bon|alors|eh|hey|et|stp|svp|s'?il te plait"
            + "|please|euh) )+");
    /** « tu peux », « peux-tu » : une demande polie (un point d'interrogation n'en fait pas une question). */
    private static final Pattern ASKED = Pattern.compile("(?:est ce que |est ce qu')?(?:tu peux|peux tu|tu pourrais"
            + "|pourrais tu|tu veux bien|voudrais tu|tu voudrais|tu pourras|pourras tu) ");
    /** « stp », « merci » : apres la demande. */
    private static final Pattern THANKS = Pattern.compile("(?: (?:stp|svp|s'?il te plait|merci|please|steuplait))+$");

    private static final String KEEP = "(?:retiens|retenir|note|noter|memorise|memoriser|enregistre|enregistrer)";
    private static final String HERE = "(?:cet endroit|ce coin|ce lieu|cette position|ici)";
    private static final String CLEAR = "(?:oublie|oublier|efface|effacer|supprime|supprimer)";
    private static final String CANCEL_VERB = "(?:annule|annuler|oublie|oublier|efface|effacer|supprime|supprimer"
            + "|retire|enleve|vire|arrete|stoppe)";
    private static final String ARTICLES = "(?:(?:le|la|les|mon|ma|mes|ton|ta|tes|notre|nos|chez|au|aux) |l')";

    /** Un lieu nomme sans hesiter : « retiens, ici c'est la mine », « cet endroit s'appelle la base ». */
    private static final Pattern NAME_HERE = Pattern.compile("(?:" + KEEP + "(?: bien)?(?: que| qu')? ?(?:ici|la"
            + "|cet endroit|ce coin) (?:c'?est|c est)|" + KEEP + " " + HERE + "(?: comme| sous le nom(?: de)?"
            + "| en tant que)?|(?:cet endroit|ce coin|ce lieu|ici) (?:s'?appelle|se nomme|sera|on l'?appelle)"
            + "|(?:appelle|nomme|baptise) " + HERE + "|on (?:appelle|nomme) " + HERE + ") (.+)");
    /** « Ici c'est la mine » : un lieu seulement avec un article (« ici c'est beau » n'en est pas un). */
    private static final Pattern HERE_IS = Pattern.compile("(?:ici|la) (?:c'?est|c est) (" + ARTICLES + ".+)");
    /** « C'est quoi ici ? » : le lieu nomme le plus proche, s'il y en a un tout pres. */
    private static final Pattern HERE_WHAT = Pattern.compile("(?:ici|la|cet endroit|ce coin) (?:c'?est|c est"
            + "|s'?appelle) (?:quoi|comment)|c'?est quoi ici|on est ou(?: la| ici)?|ou (?:est ce qu'?on est|on est"
            + "|sommes nous)|c'?est ou ici");
    /** « Ou est la mine ? », « c'est ou la base ? », « la mine c'est ou ? » */
    private static final Pattern WHERE = Pattern.compile("(?<![a-z'])(?:ou (?:est|sont|se trouve|se trouvent|etait"
            + "|c'?est|c est)|c'?est ou|c est ou) (.+)|^(.+?) (?:c'?est ou|c est ou|est ou|sont ou|se trouve ou"
            + "|il est ou|elle est ou)$");
    /** « Va a la mine », « retourne a la base », « rentre chez moi » : un lieu qu'il connait. */
    private static final Pattern GO = Pattern.compile("(?:va|vas|aller|allez|rends toi|te rendre|retourne|retourne toi"
            + "|retourner|file|cours|pars|rentre|rentrer|reviens|revenir|direction|go|viens|venir|rejoins|on va"
            + "|on retourne|on rentre|allons|retournons)(?: (a la|a l'|au|aux|a|en|vers|dans|sur|jusqu'?a"
            + "|jusqu'?au|jusqu'?aux|pres de|pres du|devant))? (.+)");

    /** « Retiens que le portail est derriere la ferme », « note : le code est 1234 ». */
    private static final Pattern NOTE = Pattern.compile("(?:" + KEEP + "(?: bien)?(?: ca| ceci| cela)?(?: que| qu')?"
            + "|(?:souviens toi|rappelle toi|n'?oublie pas|noublie pas|oublie pas|garde en tete|garde en memoire)"
            + "(?: bien)?(?: que| qu')) ?(.+)");
    /** Ce qui ne fait pas une note (« retiens bien », « note ca »). */
    private static final Pattern EMPTY = Pattern.compile("(?:bien|ca|ceci|cela|ca bien|que|qu'|le|la|les|un|une"
            + "|tout|ok|moi|toi|stp|svp|merci)");
    /** « Tu te souviens du code ? » : ses notes et ses lieux qui en parlent. */
    private static final Pattern RECALL = Pattern.compile("(?:tu te souviens|te souviens tu|tu t'?en souviens"
            + "|tu te rappelles|tu te rappelle|te rappelles tu)(?: (?:de|du|des|d'|que|qu'|a propos de|a propos du))?"
            + " ?(.*)");

    private static final Pattern FORGET_NOTES = Pattern.compile(CLEAR + "(?: toutes?)?(?: (?:tes|les|mes))? (?:tout"
            + "|notes|ta memoire|tes souvenirs|ce que je t'?ai dit)|vide (?:ta memoire|tes notes)");
    private static final Pattern FORGET_PLACES = Pattern.compile(CLEAR + "(?: tous)?(?: (?:tes|les|mes|nos))?"
            + " (?:lieux|endroits)");
    private static final Pattern UNDO_THAT = Pattern.compile("(?:non )?" + CLEAR + " (?:ca|cela|ceci|la derniere"
            + "|le dernier|ce que je viens de (?:dire|te dire))");
    private static final Pattern FORGET_NOTE = Pattern.compile(CLEAR + " (?:que|qu'|la note|les notes)(?: (?:sur"
            + "|de|du|des|qui parle de|qui parlent de|a propos de))? ?(.+)");
    private static final Pattern FORGET_PLACE = Pattern.compile(CLEAR + "(?: le lieu| l'endroit| le nom)? (.+)");

    /** « Rappelle-moi », « previens-moi », « fais-moi penser » : un rappel, avec un delai. */
    private static final Pattern REMIND = Pattern.compile("(?<![a-z'])(?:rappelle moi|rappelle nous|rappelle le moi"
            + "|rappelles moi|fais moi penser|previens moi|me rappeler|me prevenir|me faire penser|tu me rappelles"
            + "|tu me previens|dis moi)(?![a-z])");
    private static final Pattern CANCEL = Pattern.compile(CANCEL_VERB + "(?: tous)?(?: (?:tes|les|mes|le|mon|ton|ce))?"
            + " rappels?(?: (?:de|du|des|d'|pour|sur|a propos de|qui dit) ?(.+))?");
    /** Ce qui relie le rappel au delai : « de sortir le pain », « qu'il faut manger ». */
    private static final Pattern LINK = Pattern.compile(" *(?:(?:de|que|pour|a|afin de|et|qu'il faut|il faut) |d'"
            + "|qu')?");

    private static final Pattern LIST_PLACES = Pattern.compile("(?<![a-z'])(?:(?:tes|les|mes|nos) (?:lieux|endroits)"
            + "|quels? (?:lieux|endroits)|(?:tu connais|connais tu) (?:quels|des|quoi comme) (?:lieux|endroits))"
            + "(?![a-z])");
    private static final Pattern LIST_NOTES = Pattern.compile("(?<![a-z'])(?:(?:tes|les|mes|nos) notes|ta memoire"
            + "|tes souvenirs|(?:qu'?est ce que|qu est ce que|quoi) (?:je t'?ai|je t ai) (?:dit|demande de retenir"
            + "|appris)|(?:qu'?est ce que|qu est ce que) (?:tu as|t'?as) (?:retenu|note)|(?:tu as|t'?as) (?:retenu"
            + "|note) quoi|qu'?as tu retenu|ce que (?:tu as retenu|je t'?ai dit))(?![a-z])");
    private static final Pattern LIST_REMINDERS = Pattern.compile("(?<![a-z'])(?:(?:tes|les|mes|nos) rappels"
            + "|quels? rappels?|(?:j'?ai|y a t il|il y a) (?:des|quels) rappels)(?![a-z])");

    /** Ce qui n'est pas un lieu : lui (« ou est ce que tu es »), une question, une negation. */
    private static final Pattern NOT_PLACE = Pattern.compile("(?:tu|toi|te|ce que|ce qu'|quoi|ou|comment|qui|quel"
            + "|quelle|quels|quelles|lequel|laquelle|combien|pourquoi|pas)(?: .*)?|t'.*");
    /** Un nom de lieu dit avec son article : « la mine », « au portail », « chez moi ». */
    private static final Pattern ARTICLED = Pattern.compile(ARTICLES + ".+");

    private final BotPlayer bot;
    /** « Oublie ca » : defaire ce qu'il vient de retenir. */
    private Runnable undo;
    private String undone;
    private long undoUntil;

    BotMemory(BotPlayer bot) {
        this.bot = bot;
    }

    // -- Comprendre ---------------------------------------------------------------------------------------------

    /**
     * Ce que son proprietaire lui apprend, ou lui demande de sa memoire : vrai s'il a repondu. Sans son
     * nom ({@code named} faux, seul en ligne avec lui) : seulement ce qui s'adresse clairement a lui,
     * jamais un ordre (« va a la mine »), et un lieu seulement avec « retiens » (« ici c'est la mine »
     * peut se dire pour soi).
     */
    boolean handle(ServerPlayer owner, BotRecord record, String raw, boolean named) {
        if (record == null) {
            return false;
        }
        BotSaid said = BotSaid.of(raw);
        String text = said.text();
        int from = skip(FILLER, text, 0);
        boolean asked = false;
        Matcher request = ASKED.matcher(text);
        request.region(from, text.length());
        if (request.lookingAt()) {
            asked = true;
            from = skip(FILLER, text, request.end());
        }
        int to = text.length();
        Matcher thanks = THANKS.matcher(text);
        thanks.region(from, to);
        if (thanks.find()) {
            to = thanks.start();
        }
        if (from >= to) {
            return false;
        }
        boolean question = raw.trim().endsWith("?") && !asked;
        BotMind mind = record.mind();

        // les rappels (avant « oublie... » : « oublie mon rappel »)
        Matcher cancel = match(CANCEL, text, from, to);
        if (cancel != null) {
            String all = text.substring(from, to);
            cancel(mind, cancel.group(1), all.contains("rappels") || all.contains(" tous"));
            return true;
        }
        if (find(LIST_REMINDERS, text, from, to)) {
            listReminders(mind);
            return true;
        }
        Matcher remind = REMIND.matcher(text);
        remind.region(from, to);
        if (remind.find()) {
            BotSaid.Delay delay = said.delay(from, to);
            if (delay != null) {
                remind(said, mind, from, to, remind.start(), remind.end(), delay);
                return true;
            }
            String after = text.substring(remind.end(), to).trim();
            if (!remind.group().equals("dis moi") && after.matches("(?:de |que |qu'|d').*")) {
                say("Dans combien de temps ? Dis par exemple : rappelle-moi dans 10 minutes " + after + ".");
                return true;
            }
        }

        // oublier
        if (match(FORGET_NOTES, text, from, to) != null) {
            forgetNotes(mind);
            return true;
        }
        if (match(FORGET_PLACES, text, from, to) != null) {
            forgetPlaces(mind);
            return true;
        }
        if (match(UNDO_THAT, text, from, to) != null) {
            if (undo != null && bot.level().getGameTime() <= undoUntil) {
                undo.run();
                say("D'accord, j'oublie " + undone + ".");
                undo = null;
                return true;
            }
            if (named) {
                say("Oublier quoi ? Dis par exemple : oublie la mine, oublie tes notes, annule les rappels.");
                return true;
            }
            return false;
        }
        Matcher forgetNote = match(FORGET_NOTE, text, from, to);
        if (forgetNote != null) {
            return forgetNote(mind, forgetNote.group(1), named);
        }

        // les lieux : le nommer (« ici c'est la mine »), ou verifier (« ici c'est la mine ? »)
        Matcher name = match(NAME_HERE, text, from, to);
        boolean bare = name == null;
        if (bare) {
            name = match(HERE_IS, text, from, to);
        }
        if (name != null && !NOT_PLACE.matcher(name.group(1)).matches()) {
            if (question) {
                if (where(owner, mind, name.group(1), named, true)) {
                    return true;
                }
            } else if (!bare || named) {
                name(owner, mind, said.raw(name.start(1), name.end(1)));
                return true;
            }
        }
        if (match(HERE_WHAT, text, from, to) != null && here(owner, mind)) {
            return true;
        }

        // les notes
        Matcher note = match(NOTE, text, from, to);
        if (note != null && !EMPTY.matcher(note.group(1)).matches()) {
            note(mind, said.raw(note.start(1), note.end(1)));
            return true;
        }
        Matcher forget = match(FORGET_PLACE, text, from, to);
        if (forget != null && forgetPlace(mind, forget.group(1), named)) {
            return true;
        }

        // ce qu'il sait
        if (find(LIST_PLACES, text, from, to)) {
            listPlaces(owner, mind);
            return true;
        }
        if (find(LIST_NOTES, text, from, to)) {
            listNotes(mind);
            return true;
        }
        Matcher where = WHERE.matcher(text);
        where.region(from, to);
        if (where.find()) {
            String place = where.group(1) != null ? where.group(1) : where.group(2);
            place = place.replaceFirst("^ce (?:que|qu') ?(?:se trouve|se trouvent|est|sont|c'?est|il y a)? ?", "");
            if (where(owner, mind, place, named, false)) {
                return true;
            }
        }
        Matcher recall = match(RECALL, text, from, to);
        if (recall != null) {
            recall(owner, mind, recall.group(1).trim());
            return true;
        }

        // y aller : seulement si on lui parle (son nom, en prive)
        if (named) {
            Matcher go = match(GO, text, from, to);
            if (go != null) {
                List<BotMind.Place> found = find(mind.places(), go.group(2));
                if (found.size() == 1) {
                    BotOrders.go(owner, found.getFirst());
                    return true;
                }
                if (found.size() > 1) {
                    say("Lequel ? " + names(found) + ".");
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * En dernier (ni un ordre, ni la conversation) : « va au chateau », un lieu qu'il ne connait pas.
     * Vrai s'il a repondu.
     */
    boolean unknown(String raw) {
        BotSaid said = BotSaid.of(raw);
        String text = said.text();
        int from = skip(FILLER, text, 0);
        Matcher request = ASKED.matcher(text);
        request.region(from, text.length());
        if (request.lookingAt()) {
            from = skip(FILLER, text, request.end());
        }
        Matcher go = match(GO, text, from, text.length());
        if (go == null) {
            return false;
        }
        // « au chateau » : le chateau ; « a la base » : la base
        String article = go.group(1) == null ? "" : switch (go.group(1)) {
            case "au", "jusqu'au", "jusquau", "pres du" -> "le ";
            case "aux", "jusqu'aux", "jusquaux" -> "les ";
            case "a la" -> "la ";
            case "a l'" -> "l'";
            default -> "";
        };
        String name = article + said.raw(go.start(2), go.end(2));
        if (!ARTICLED.matcher(article + go.group(2)).matches()) {
            return false;
        }
        say("Je ne connais pas \"" + name + "\". Quand tu y seras, dis-moi : ici c'est " + name + ".");
        return true;
    }

    // -- Les lieux ----------------------------------------------------------------------------------------------

    /** Retient l'endroit ou se tient son proprietaire sous ce nom (un nom deja connu : le lieu a bouge). */
    private void name(ServerPlayer owner, BotMind mind, String name) {
        if (name.length() > 40) {
            say("Un nom plus court, s'il te plait : 40 lettres au plus.");
            return;
        }
        String key = BotSaid.key(BotSaid.of(name).text());
        GlobalPos pos = GlobalPos.of(owner.level().dimension(), owner.blockPosition());
        List<BotMind.Place> places = new ArrayList<>(mind.places());
        boolean moved = places.removeIf(place -> key(place).equals(key));
        if (!moved && places.size() >= PLACES) {
            say("Je connais deja " + PLACES + " lieux, c'est mon maximum. Fais-m'en oublier un : oublie la mine, "
                    + "par exemple.");
            return;
        }
        BotMind.Place place = new BotMind.Place(name, pos);
        places.add(place);
        update(next -> next.withPlaces(places));
        remember("ce lieu", () -> update(next -> next.withPlaces(next.places().stream()
                .filter(other -> !other.equals(place)).toList())));
        String said = BotSaid.swap(name);
        if (moved) {
            say("D'accord : " + said + ", c'est ici maintenant.");
        } else if (mind.places().isEmpty()) {
            say("Retenu : ici, c'est " + said + ". Dis-moi \"va " + BotSaid.to(name) + "\" pour m'y envoyer, ou "
                    + "\"ou est " + name + " ?\".");
        } else {
            say(bot.brain().talk().pick("place", "Retenu : ici, c'est " + said + ".", "C'est note : " + said + ".",
                    "D'accord, je m'en souviendrai : " + said + "."));
        }
    }

    /**
     * Ou est ce lieu, vu de son proprietaire ; {@code here} : « ici c'est la mine ? », il dit si
     * c'est bien la. Vrai s'il a repondu (un lieu inconnu : seulement si on lui parle, et dit avec un
     * article ; « ou est ce que tu es ? » n'est pas pour lui).
     */
    private boolean where(ServerPlayer owner, BotMind mind, String name, boolean named, boolean here) {
        String wanted = name.trim();
        List<BotMind.Place> found = find(mind.places(), wanted);
        if (!found.isEmpty()) {
            if (here) {
                BotMind.Place place = found.getFirst();
                boolean there = owner.level().dimension().equals(place.pos().dimension())
                        && distance(owner, place.pos().pos()) <= 16.0d;
                say(there ? "Oui, c'est " + BotSaid.swap(place.name()) + "." : "Non. " + line(owner, place));
                return true;
            }
            for (BotMind.Place place : found.subList(0, Math.min(3, found.size()))) {
                say(line(owner, place));
            }
            return true;
        }
        String key = BotSaid.key(wanted);
        if (key.matches("nord|sud|est|ouest")) {
            say((key.endsWith("est") ? "L'" : "Le ") + key + " ? " + compass(owner, key) + ".");
            return true;
        }
        if (key.matches("spawn|point de spawn|point de depart|point d'apparition|depart|apparition")) {
            BlockPos spawn = owner.level().getServer().overworld().getRespawnData().pos();
            say(line(owner, new BotMind.Place("le point de depart du monde", GlobalPos.of(Level.OVERWORLD, spawn))));
            return true;
        }
        // « ou sont les diamants ? » : ce qu'il a vu en passant
        BotRecord record = bot.brain().record();
        if (!here && record != null && BotSights.where(bot.brain(), owner, record, BotTalk.clean(wanted))) {
            return true;
        }
        if (!named || NOT_PLACE.matcher(wanted).matches()) {
            return false;
        }
        if (here) {
            say("Je ne sais pas, tu ne m'as pas encore montre " + BotSaid.swap(wanted) + ". Si c'est ici, dis-moi : "
                    + "ici c'est " + wanted + ".");
            return true;
        }
        if (!ARTICLED.matcher(wanted).matches()) {
            return false;
        }
        say("Je ne connais pas \"" + wanted + "\". Quand tu y seras, dis-moi : ici c'est " + wanted + ".");
        return true;
    }

    /** « C'est quoi ici ? » : le lieu nomme a moins de vingt-quatre blocs, s'il y en a un. */
    private boolean here(ServerPlayer owner, BotMind mind) {
        BotMind.Place near = null;
        double best = 24.0d;
        for (BotMind.Place place : mind.places()) {
            if (owner.level().dimension().equals(place.pos().dimension())) {
                double distance = distance(owner, place.pos().pos());
                if (distance <= best) {
                    best = distance;
                    near = place;
                }
            }
        }
        if (near == null) {
            return false;
        }
        say(best <= 6.0d ? "Ici, c'est " + BotSaid.swap(near.name()) + "." : line(owner, near));
        return true;
    }

    private boolean forgetPlace(BotMind mind, String name, boolean named) {
        List<BotMind.Place> found = find(mind.places(), name);
        if (found.size() == 1) {
            BotMind.Place place = found.getFirst();
            update(next -> next.withPlaces(next.places().stream().filter(other -> !other.equals(place)).toList()));
            say("D'accord, j'oublie " + BotSaid.swap(place.name()) + ".");
            return true;
        }
        if (found.size() > 1) {
            say("Lequel ? " + names(found) + ".");
            return true;
        }
        // « oublie les diamants » : ce qu'il a vu en passant
        BotRecord record = bot.brain().record();
        if (record != null && BotSights.forget(bot.brain(), bot, record, BotTalk.clean(name))) {
            return true;
        }
        if (!named || NOT_PLACE.matcher(name).matches() || !ARTICLED.matcher(name).matches()) {
            return false;
        }
        say("Je ne connais pas de lieu \"" + name + "\".");
        return true;
    }

    private void forgetPlaces(BotMind mind) {
        if (mind.places().isEmpty()) {
            say("Je ne connais aucun lieu.");
            return;
        }
        int count = mind.places().size();
        update(next -> next.withPlaces(List.of()));
        say("D'accord, j'oublie " + (count == 1 ? "le lieu que je connaissais." : "les " + count + " lieux."));
    }

    private void listPlaces(ServerPlayer owner, BotMind mind) {
        List<BotMind.Place> places = mind.places();
        if (places.isEmpty()) {
            say("Je ne connais encore aucun lieu. Quand tu es quelque part, dis-moi : ici c'est la mine (ou la "
                    + "base, la ferme...).");
            return;
        }
        List<String> parts = new ArrayList<>();
        for (BotMind.Place place : places.subList(0, Math.min(8, places.size()))) {
            parts.add(BotSaid.swap(place.name()) + " (" + near(owner, place) + ")");
        }
        say("Je connais " + Plural.of(places.size(), "lieu", "lieux") + " : " + String.join(", ", parts)
                + (places.size() > 8 ? " et " + (places.size() - 8) + " autres" : "") + ".");
    }

    /**
     * Les lieux qui portent ce nom : le meme nom sans article d'abord ; sinon un nom qui le contient
     * (« la mine » pour « la grande mine »), ou par lequel il commence (« la mine de fer »). Pas un mot
     * pris au milieu : « va chercher du bois » n'envoie pas au lieu « le bois ».
     */
    static List<BotMind.Place> find(List<BotMind.Place> places, String name) {
        String wanted = BotSaid.key(BotSaid.of(name).text());
        if (wanted.isEmpty()) {
            return List.of();
        }
        List<BotMind.Place> exact = places.stream().filter(place -> key(place).equals(wanted)).toList();
        if (!exact.isEmpty()) {
            return exact;
        }
        return places.stream().filter(place -> {
            String key = key(place);
            return (" " + key + " ").contains(" " + wanted + " ") || wanted.startsWith(key + " ");
        }).toList();
    }

    private static String key(BotMind.Place place) {
        return BotSaid.key(BotSaid.of(place.name()).text());
    }

    /** « La mine : a 120 blocs au nord de toi, en 10 64 -200. » */
    static String line(ServerPlayer owner, BotMind.Place place) {
        BlockPos pos = place.pos().pos();
        String at = "en " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
        String name = BotSaid.capital(BotSaid.swap(place.name()));
        if (!owner.level().dimension().equals(place.pos().dimension())) {
            return name + " : " + BotTalk.dimension(place.pos().dimension()) + ", " + at + ".";
        }
        double distance = distance(owner, pos);
        if (distance <= 6.0d) {
            return name + " : tu y es (" + at + ").";
        }
        return name + " : a " + Math.round(distance) + " blocs " + BotTalk.direction(pos.getX() + 0.5d - owner.getX(),
                pos.getZ() + 0.5d - owner.getZ()) + " de toi, " + at + ".";
    }

    /** En quelques mots : « ici », « 120 blocs au nord », « dans le Nether ». */
    static String near(ServerPlayer owner, BotMind.Place place) {
        BlockPos pos = place.pos().pos();
        if (!owner.level().dimension().equals(place.pos().dimension())) {
            return BotTalk.dimension(place.pos().dimension());
        }
        double distance = distance(owner, pos);
        return distance <= 6.0d ? "ici" : Math.round(distance) + " blocs " + BotTalk.direction(pos.getX() + 0.5d
                - owner.getX(), pos.getZ() + 0.5d - owner.getZ());
    }

    private static double distance(ServerPlayer owner, BlockPos pos) {
        double dx = pos.getX() + 0.5d - owner.getX();
        double dz = pos.getZ() + 0.5d - owner.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** « Le nord ? Devant toi. » : d'apres la ou regarde son proprietaire. */
    private static String compass(ServerPlayer owner, String key) {
        double tx = key.equals("est") ? 1.0d : key.equals("ouest") ? -1.0d : 0.0d;
        double tz = key.equals("sud") ? 1.0d : key.equals("nord") ? -1.0d : 0.0d;
        double yaw = Math.toRadians(owner.getYRot());
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double ahead = fx * tx + fz * tz;
        if (ahead > 0.7d) {
            return "Devant toi";
        }
        if (ahead < -0.7d) {
            return "Derriere toi";
        }
        return fx * tz - fz * tx > 0.0d ? "A ta droite" : "A ta gauche";
    }

    private static String names(List<BotMind.Place> places) {
        List<String> names = new ArrayList<>();
        for (BotMind.Place place : places.subList(0, Math.min(5, places.size()))) {
            names.add(BotSaid.swap(place.name()));
        }
        return String.join(", ", names);
    }

    // -- Les notes ----------------------------------------------------------------------------------------------

    private void note(BotMind mind, String text) {
        if (text.length() > 200) {
            say("C'est un peu long pour moi : 200 lettres au plus.");
            return;
        }
        List<BotMind.Note> notes = new ArrayList<>(mind.notes());
        String clean = BotSaid.of(text).text();
        notes.removeIf(note -> BotSaid.of(note.text()).text().equals(clean));
        boolean full = notes.size() >= NOTES;
        if (full) {
            notes.removeFirst();
        }
        BotMind.Note note = new BotMind.Note(text, System.currentTimeMillis());
        notes.add(note);
        update(next -> next.withNotes(notes));
        remember("cette note", () -> update(next -> next.withNotes(next.notes().stream()
                .filter(other -> !other.equals(note)).toList())));
        say(full ? "Retenu (j'oublie la plus ancienne de mes " + NOTES + " notes)." : bot.brain().talk().pick("note",
                "Retenu !", "C'est note.", "Je m'en souviendrai.", "D'accord, je retiens."));
    }

    private void listNotes(BotMind mind) {
        List<BotMind.Note> notes = mind.notes();
        if (notes.isEmpty()) {
            say("Tu ne m'as rien demande de retenir. Dis-moi par exemple : retiens que le portail est derriere la "
                    + "ferme.");
            return;
        }
        long now = System.currentTimeMillis();
        int shown = Math.min(5, notes.size());
        List<String> parts = new ArrayList<>();
        for (BotMind.Note note : notes.subList(notes.size() - shown, notes.size())) {
            parts.add("\"" + note.text() + "\" (" + BotSaid.ago(now - note.at()) + ")");
        }
        say("Tu m'as dit : " + String.join(" ; ", parts) + (notes.size() > shown ? " ; et "
                + Plural.of(notes.size() - shown, "plus ancienne", "plus anciennes") + "." : "."));
    }

    /** « Tu te souviens du code ? » : les notes et les lieux qui en parlent ; sans sujet, ses notes. */
    private void recall(ServerPlayer owner, BotMind mind, String about) {
        if (about.matches("(?:de )?(?:moi|nous|toi)")) {
            say(bot.brain().talk().pick("me", "Bien sur ! Comment t'oublier ?", "Evidemment, " + owner.getGameProfile()
                    .name() + " !", "Toujours."));
            return;
        }
        Set<String> wanted = words(about);
        if (wanted.isEmpty()) {
            listNotes(mind);
            return;
        }
        List<String> found = new ArrayList<>();
        for (BotMind.Note note : mind.notes().reversed()) {
            if (found.size() < 3 && words(note.text()).containsAll(wanted)) {
                found.add("\"" + note.text() + "\"");
            }
        }
        List<BotMind.Place> places = find(mind.places(), about);
        if (found.isEmpty() && places.isEmpty()) {
            say("Non, tu ne m'as rien dit sur \"" + about + "\".");
            return;
        }
        if (!found.isEmpty()) {
            say("Oui : " + String.join(" ; ", found) + ".");
        }
        for (BotMind.Place place : places.subList(0, Math.min(2, places.size()))) {
            say(line(owner, place));
        }
    }

    private boolean forgetNote(BotMind mind, String about, boolean named) {
        Set<String> wanted = words(about);
        List<BotMind.Note> gone = mind.notes().stream().filter(note -> !wanted.isEmpty()
                && words(note.text()).containsAll(wanted)).toList();
        if (gone.isEmpty()) {
            if (!named) {
                return false;
            }
            say("Je n'ai pas de note sur \"" + about + "\".");
            return true;
        }
        update(next -> next.withNotes(next.notes().stream().filter(note -> !gone.contains(note)).toList()));
        say(gone.size() == 1 ? "D'accord, j'oublie \"" + gone.getFirst().text() + "\"." : "D'accord, j'oublie ces "
                + gone.size() + " notes.");
        return true;
    }

    private void forgetNotes(BotMind mind) {
        if (mind.notes().isEmpty()) {
            say("Je n'ai rien note.");
            return;
        }
        int count = mind.notes().size();
        update(next -> next.withNotes(List.of()));
        say("D'accord, j'oublie " + (count == 1 ? "ma note" : "mes " + count + " notes")
                + (mind.places().isEmpty() ? "." : ". Je garde les lieux (oublie tes lieux, pour eux aussi)."));
    }

    /** Les mots qui comptent (trois lettres et plus, sans article), pour chercher dans les notes. */
    private static Set<String> words(String text) {
        Set<String> words = new HashSet<>();
        for (String word : BotSaid.of(text).text().split(" ")) {
            String bare = word.replaceFirst("^(?:l|d|qu|j|t|s|n|m|c)'", "");
            if (bare.length() >= 3 && !bare.matches("les|des|une|que|qui|est|pour|dans|sur|avec|mon|ton|son|mes"
                    + "|tes|ses|nos|vos|leur|elle|ils|tout|tous|bien|quoi|dit|fait")) {
                words.add(bare);
            }
        }
        return words;
    }

    // -- Les rappels ----------------------------------------------------------------------------------------------

    /** « Rappelle-moi dans 10 minutes de sortir le pain » : le rappel est ce qui reste, hors verbe et delai. */
    private void remind(BotSaid said, BotMind mind, int from, int to, int verbStart, int verbEnd,
                        BotSaid.Delay delay) {
        if (delay.seconds() <= 0L) {
            say("Dans combien de temps ? Dis par exemple : rappelle-moi dans 10 minutes.");
            return;
        }
        if (delay.seconds() > LONGEST) {
            say("Je ne retiens pas les rappels de plus de 24 heures, desole.");
            return;
        }
        if (mind.reminders().size() >= REMINDERS) {
            say("J'ai deja " + REMINDERS + " rappels, c'est mon maximum. Dis \"annule les rappels\" pour faire de la "
                    + "place.");
            return;
        }
        // le plus long des morceaux autour du verbe et du delai
        int[][] spans = verbStart < delay.start() ? new int[][]{{verbStart, verbEnd}, {delay.start(), delay.end()}}
                : new int[][]{{delay.start(), delay.end()}, {verbStart, verbEnd}};
        String text = said.text();
        int bestStart = 0;
        int bestEnd = 0;
        int cursor = from;
        for (int index = 0; index <= spans.length; index++) {
            int end = index < spans.length ? Math.max(cursor, spans[index][0]) : Math.max(cursor, to);
            int start = cursor;
            Matcher link = LINK.matcher(text);
            link.region(start, end);
            if (link.lookingAt()) {
                start = link.end();
            }
            if (text.substring(start, end).trim().length() > text.substring(bestStart, bestEnd).trim().length()) {
                bestStart = start;
                bestEnd = end;
            }
            if (index < spans.length) {
                cursor = Math.max(cursor, spans[index][1]);
            }
        }
        String what = bestEnd > bestStart ? said.raw(bestStart, bestEnd) : "";
        if (what.length() > 120) {
            what = what.substring(0, 120).trim();
        }
        BotMind.Reminder reminder = new BotMind.Reminder(what, System.currentTimeMillis() + delay.seconds() * 1000L);
        List<BotMind.Reminder> reminders = new ArrayList<>(mind.reminders());
        reminders.add(reminder);
        reminders.sort(Comparator.comparingLong(BotMind.Reminder::due));
        update(next -> next.withReminders(reminders));
        remember("ce rappel", () -> update(next -> next.withReminders(next.reminders().stream()
                .filter(other -> !other.equals(reminder)).toList())));
        String in = BotSaid.duration(delay.seconds());
        say(what.isEmpty() ? "D'accord, je te previens dans " + in + "." : "D'accord, dans " + in
                + ", je te rappelle : " + what + ".");
    }

    private void listReminders(BotMind mind) {
        List<BotMind.Reminder> reminders = mind.reminders();
        if (reminders.isEmpty()) {
            say("Aucun rappel. Dis-moi par exemple : rappelle-moi dans 10 minutes de sortir le pain du four.");
            return;
        }
        long now = System.currentTimeMillis();
        List<String> parts = new ArrayList<>();
        for (BotMind.Reminder reminder : reminders) {
            // a la minute pres, au-dela d'une minute (« dans 15 minutes », pas « 14 minutes et 58 secondes »)
            long seconds = Math.max(1L, (reminder.due() - now + 999L) / 1000L);
            String in = "dans " + BotSaid.duration(seconds >= 60L ? (seconds + 59L) / 60L * 60L : seconds);
            parts.add((reminder.text().isEmpty() ? "sans texte" : reminder.text()) + " (" + in + ")");
        }
        say((reminders.size() == 1 ? "Un rappel : " : Plural.of(reminders.size(), "rappel") + " : ")
                + String.join(" ; ", parts) + ".");
    }

    /** « Annule les rappels », « annule le rappel du pain » ; {@code all} : tous. */
    private void cancel(BotMind mind, String about, boolean all) {
        List<BotMind.Reminder> reminders = mind.reminders();
        if (reminders.isEmpty()) {
            say("Je n'ai aucun rappel.");
            return;
        }
        List<BotMind.Reminder> gone;
        if (about != null) {
            Set<String> wanted = words(about);
            gone = reminders.stream().filter(reminder -> !wanted.isEmpty()
                    && words(reminder.text()).containsAll(wanted)).toList();
            if (gone.isEmpty()) {
                say("Je n'ai pas de rappel sur \"" + about + "\".");
                return;
            }
        } else if (all || reminders.size() == 1) {
            gone = reminders;
        } else {
            say("Lequel ? J'en ai " + reminders.size() + ". Dis \"annule le rappel du pain\", ou \"annule les "
                    + "rappels\" pour tous.");
            return;
        }
        update(next -> next.withReminders(next.reminders().stream().filter(reminder -> !gone.contains(reminder))
                .toList()));
        say(gone.size() == 1 ? "Rappel annule." : Plural.of(gone.size(), "rappel annule", "rappels annules") + ".");
    }

    /**
     * Une fois par seconde : les rappels arrives a l'heure, a son proprietaire connecte (et la depuis
     * quelques secondes). Dans le chat, ou en prive s'il se tait ; avec un son de cloche.
     */
    void tick(BotBrain brain, BotRecord record, ServerPlayer owner) {
        List<BotMind.Reminder> reminders = record.mind().reminders();
        if (reminders.isEmpty() || owner == null || owner.tickCount < 100) {
            return;
        }
        long now = System.currentTimeMillis();
        List<BotMind.Reminder> due = reminders.stream().filter(reminder -> reminder.due() <= now).toList();
        if (due.isEmpty()) {
            return;
        }
        update(next -> next.withReminders(next.reminders().stream().filter(reminder -> !due.contains(reminder))
                .toList()));
        String name = owner.getGameProfile().name();
        for (BotMind.Reminder reminder : due) {
            boolean late = now - reminder.due() > 120_000L;
            String text = reminder.text().isEmpty() ? name + ", c'est l'heure ! Tu m'avais demande de te prevenir."
                    : name + ", c'est l'heure" + (late ? " (avec un peu de retard)" : "") + " : " + reminder.text()
                    + " !";
            if (record.talk()) {
                brain.say(text, true);
            } else {
                brain.whisper(owner, () -> brain.say(text, true));
            }
        }
        owner.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_BELL, SoundSource.PLAYERS,
                owner.getX(), owner.getEyeY(), owner.getZ(), 1.0f, 1.2f, owner.getRandom().nextLong()));
    }

    // -- Petits outils --------------------------------------------------------------------------------------------

    private void update(UnaryOperator<BotMind> change) {
        PlayerBots.update(bot.level().getServer(), bot.getUUID(),
                record -> record.withMind(change.apply(record.mind())));
        bot.brain().refresh();
    }

    /** « Oublie ca » le defera, pendant quelques minutes. */
    private void remember(String what, Runnable forget) {
        undo = forget;
        undone = what;
        undoUntil = bot.level().getGameTime() + UNDO;
    }

    private void say(String text) {
        bot.brain().say(text, true);
    }

    private static int skip(Pattern pattern, String text, int from) {
        Matcher matcher = pattern.matcher(text);
        matcher.region(from, text.length());
        return matcher.lookingAt() ? matcher.end() : from;
    }

    /** Toute la demande (entre la politesse avant et apres) suit cette forme. */
    private static Matcher match(Pattern pattern, String text, int from, int to) {
        Matcher matcher = pattern.matcher(text);
        matcher.region(from, to);
        return matcher.matches() ? matcher : null;
    }

    private static boolean find(Pattern pattern, String text, int from, int to) {
        Matcher matcher = pattern.matcher(text);
        matcher.region(from, to);
        return matcher.find();
    }
}
