package fr.atraxterra.dohy.teammate;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * « Mets 10 charbon dans le four », « prends le fer dans ce tiroir », « vide la machine », « remplis le
 * four de charbon », « qu'est-ce qu'il y a dans ce coffre ? » : ses mains dans un contenant precis, un
 * coffre, un tiroir ou une machine, de Minecraft ou d'un mod ({@link BotHands}). Le contenant est celui
 * que son proprietaire montre (« ce coffre », « la-dedans »), sinon le plus proche de ce nom autour
 * d'eux (« le four », « le tiroir de gauche », « la machine »).
 *
 * <p>Ce qu'il met vient de son sac ; s'il en manque, il va d'abord le chercher dans les coffres. Ce
 * qu'il prend reste dans son sac (« mets-le dans le four », « apporte-le-moi » ensuite), sauf s'il le
 * lui a demande pour lui (« apporte-moi le fer du four »). Jamais dans le claim d'un autre.
 */
final class BotStock extends BotErrand {

    enum Mode {
        PUT, TAKE
    }

    /** Quoi : des objets nommes, « le / les / ca » (ce dont on vient de parler), tout, ou de quoi chauffer. */
    enum Scope {
        NAMED, IT, ALL, FUEL
    }

    /**
     * Une demande comprise. {@code sure} : c'en est une a coup sur (« ... dans le four ») ; sinon, elle ne
     * vaut que si le contenant existe (« retire la torche du mur » n'en est pas une). {@code some} :
     * « du fer », une pile, pas tout.
     */
    record Request(Mode mode, Scope scope, BotWords.Wish wish, String target, boolean sure, boolean give,
                   boolean outputs, boolean some) {
    }

    /** Le contenant dont on parle : ses mots, s'il le montre (« ce », « ca »), de quel cote. */
    record Aim(List<String> words, boolean shown, String side) {
    }

    // -- Comprendre (le texte nettoye : minuscules, sans accents ni ponctuation, « l' » devenu « le ») ----------

    private static final String PUT_VERB = "(?:mets|met|mettre|remets|remettre|place|places|placer|depose|deposes"
            + "|deposer|pose|poses|poser|verse|verser|insere|inserer|ajoute|ajouter|fourre|range|ranges|ranger"
            + "|stocke|stocker|balance|envoie|envoyer|glisse|glisser)";
    private static final String TAKE_VERB = "(?:prends|prend|prendre|reprends|reprendre|recupere|recuperes"
            + "|recuperer|retire|retires|retirer|sors|sort|sortir|ressors|ressortir|enleve|enleves|enlever"
            + "|collecte|collecter|ramasse|ramasser|pique|attrape|chope|sers toi(?: en)?)";
    private static final String GIVE_VERB = "(?:apporte|apportes|apporter|ramene|ramenes|ramener|rapporte"
            + "|rapporter|donne|donnes|donner|file|passe|va chercher|va me chercher)";
    private static final String MOVE_VERB = "(?:transfere|transferer|deplace|deplacer|transvase|transvaser|bouge"
            + "|bouger|passe|passer|envoie|envoyer)";
    private static final String EMPTY_VERB = "(?:vide|vides|vider|videz|decharge|decharger|purge|purger)";
    private static final String ME = "(?: (?:moi|nous))?";
    private static final String INSIDE = "a le interieur (?:de|du|des)(?: (?:le|la|les))?";
    private static final String INTO = "(dans|dedans|" + INSIDE + "|au|aux|a la|a le|sur|vers)";
    private static final String FROM = "(dans|dedans|" + INSIDE + "|depuis|hors (?:de|du|des)|du|de la|de le|des"
            + "|de(?= (?:ce|cet|cette|ces|celui|celle|mon|ma|mes|notre) )|sur|au|aux|a la|a le)";
    private static final String DONE = "(?:la production|le resultat|les resultats|la sortie|les sorties"
            + "|les produits|ce qui est (?:pret|cuit|fini|sorti|fondu|termine)|ce qui a (?:cuit|fondu|fini)"
            + "|ce qui (?:sort|en sort|en est sorti))";
    private static final String BAG = "(?:ton|le|mon|ta|tes) (?:sac|inventaire|poches?|besace|affaires)";

    private static final Pattern OUTPUTS = Pattern.compile("^(?:" + TAKE_VERB + "|releve|releves|relever)" + ME
            + " " + DONE + " " + FROM + " (.+)$");
    private static final Pattern EMPTY_TO = Pattern.compile("^" + EMPTY_VERB + "(?: le contenu (?:de|du|des))? (.+?)"
            + " (?:dans|vers|au|aux|a la|a le) (.+)$");
    private static final Pattern MOVE = Pattern.compile("^" + MOVE_VERB + ME + " (.+?) " + FROM + " (.+?)"
            + " (?:vers|dans|jusque dans|au|aux|a la|a le) (.+)$");
    private static final Pattern FILL_WITH = Pattern.compile("^(?:remplis|remplir|alimente|alimenter|recharge"
            + "|recharger|approvisionne|approvisionner|charge|charger) (.+?) (?:avec|en) (.+)$");
    private static final Pattern FILL_OF = Pattern.compile("^(?:remplis|remplir|alimente|alimenter|recharge"
            + "|recharger|approvisionne|approvisionner|charge|charger) (.+?) (?:de la|de le|de|du|des) (.+)$");
    private static final Pattern REFUEL = Pattern.compile("^(?:recharge|recharger|alimente|alimenter|rallume"
            + "|rallumer|remets du combustible dans|mets du combustible dans) (.+)$");
    private static final Pattern PUT = Pattern.compile("^" + PUT_VERB + ME + " (.+?) " + INTO + " (.+)$");
    private static final Pattern PUT_HERE = Pattern.compile("^" + PUT_VERB + ME + " (.+?) (?:la dedans|ici dedans"
            + "|dedans|la dessus|ici|la)$");
    private static final Pattern TAKE_HERE = Pattern.compile("^(?:prends|recupere|ramasse|sers toi|vide|vider)" + ME
            + " (?:tout|ca|tout ca|tout ce qu'?il y a|ce qu'?il y a|le contenu)(?: (?:la dedans|dedans|ici|la))?$");
    private static final Pattern EMPTY = Pattern.compile("^" + EMPTY_VERB + ME + " (.+)$");
    private static final Pattern TAKE = Pattern.compile("^" + TAKE_VERB + "(" + ME + ") (.+?) " + FROM + " (.+)$");
    private static final Pattern GIVE = Pattern.compile("^" + GIVE_VERB + ME + " (.+?) " + FROM + " (.+)$");

    /** « (Le four) de gauche », « du haut » : un cote, pas un objet. */
    private static final Pattern SIDE_ONLY = Pattern.compile("^(?:la |le )?(?:gauche|droite|haut|bas|dessus|dessous"
            + "|fond|milieu|devant|derriere)$");
    /** « Tout », « ton sac », « ce qu'il y a » : tout, sans dire quoi. */
    private static final Pattern EVERYTHING = Pattern.compile("^(?:(?:tout|tous|toutes)(?: (?:ca|cela|" + BAG
            + "|ce que (?:tu as|t'?as)(?: sur toi)?|le reste|le contenu|ce qu'?il y a(?: dedans)?))?|" + BAG
            + "|le contenu|ce que (?:tu as|t'?as)(?: sur toi)?|ce qu'?il y a(?: dedans)?|le reste)$");
    /** « Mets-le », « prends ca » : ce dont on vient de parler. */
    private static final Set<String> IT_WORDS = Set.of("ca", "cela", "ceci", "lui", "leur", "y");
    /** « Du fer », « des lingots », « un peu de charbon » : une partie, pas tout. */
    private static final Pattern SOME = Pattern.compile("^(?:du|des|de la|de le|de|un peu|quelques) .*");
    private static final Pattern STRONG = Pattern.compile("^(?:dans|dedans|a le interieur .*|depuis|hors .*)$");
    private static final Pattern SHOWN = Pattern.compile("(?:^| )(?:ce|cet|cette|ces|celui|celle|ca|cela|ceci)"
            + "(?: |$)|(?:^| )(?:que je (?:regarde|vise|montre|te montre)|devant moi|la|ci)$");
    private static final Pattern FILLER = Pattern.compile("(?:^| )(?:que je (?:regarde|vise|montre|te montre)"
            + "|le plus proche|la plus proche|a cote(?: de (?:moi|toi|nous))?|pres de (?:moi|toi|nous)|juste la"
            + "|juste ici|la bas|stp|svp|merci|vite|maintenant)(?= |$)");
    private static final Pattern LEFT = side("(?:(?:de|a|sur la|du cote) )?gauche");
    private static final Pattern RIGHT = side("(?:(?:de|a|sur la|du cote) )?droite");
    private static final Pattern FRONT = side("(?:devant|en face)(?: (?:de )?(?:moi|toi|nous))?");
    private static final Pattern BACK = side("derriere(?: (?:moi|toi|nous))?");
    private static final Pattern HIGH = side("(?:du|en|au|de le) (?:haut|dessus)");
    private static final Pattern LOW = side("(?:du|en|au|de le) (?:bas|dessous)");
    /** Les mots qui ne nomment pas le contenant. */
    private static final Set<String> DROP = Set.of("le", "la", "les", "un", "une", "des", "du", "de", "ce", "cet",
            "cette", "ces", "mon", "ma", "mes", "ton", "ta", "tes", "notre", "nos", "celui", "celle", "ceux", "ca",
            "cela", "ceci", "truc", "machin", "bloc", "block", "chose", "a", "en", "au", "aux", "dedans", "qui",
            "est", "ici", "ci", "petit", "petite", "gros", "grosse", "grand", "grande");
    /** « Le conteneur » : n'importe quel contenant. */
    private static final Set<String> ANY = Set.of("conteneur", "container", "contenant", "inventaire");
    /** « Le rangement », « la reserve » : un coffre, un tiroir, une caisse. */
    private static final Set<String> STORES = Set.of("rangement", "stockage", "reserve", "stock");
    /** « La machine » : ce qui n'est pas un rangement. */
    private static final Set<String> MACHINES = Set.of("machine", "appareil", "engin");
    /** Un coffre dit sans le montrer : « apporte-moi du fer du coffre » reste l'affaire de tous les coffres. */
    private static final Set<String> CHESTS = Set.of("coffre", "tonneau", "baril", "rangement", "stockage",
            "reserve", "stock");

    /** Ou il cherche un contenant nomme, autour de son proprietaire et de lui. */
    static final int RADIUS = 12;
    static final int HEIGHT = 6;

    private static Pattern side(String regex) {
        return Pattern.compile("(?:^| )" + regex + "(?= |$)");
    }

    /** « L' » et « d' » devant un mot : « le », « de », pour que tout se decoupe par les espaces. */
    static String spaced(String text) {
        return text.replaceAll("(?<![a-z0-9'])l'", "le ").replaceAll("(?<![a-z0-9'])d'", "de ")
                .replaceAll("\\s+", " ").trim();
    }

    /**
     * La ou les demandes dans ces mots (deux pour « vide le four dans le coffre » : prendre, puis
     * mettre), ou vide : ce n'en est pas une.
     */
    static List<Request> understand(String cleaned) {
        String text = spaced(cleaned);
        Matcher match = OUTPUTS.matcher(text);
        if (match.matches()) {
            return List.of(new Request(Mode.TAKE, Scope.ALL, BotWords.parse(""), match.group(2),
                    STRONG.matcher(match.group(1)).matches(), false, true, false));
        }
        match = EMPTY_TO.matcher(text);
        if (match.matches()) {
            if (match.group(1).matches(BAG + "|tout|tout ca")) {
                // « vide ton sac dans le coffre »
                return List.of(new Request(Mode.PUT, Scope.ALL, BotWords.parse(""), match.group(2), true, false,
                        false, false));
            }
            if (match.group(2).matches(BAG)) {
                // « vide le coffre dans ton sac »
                return List.of(new Request(Mode.TAKE, Scope.ALL, BotWords.parse(""), match.group(1), true, false,
                        false, false));
            }
            return List.of(new Request(Mode.TAKE, Scope.ALL, BotWords.parse(""), match.group(1), false, false,
                    false, false), new Request(Mode.PUT, Scope.IT, BotWords.parse(""), match.group(2), false,
                    false, false, false));
        }
        match = MOVE.matcher(text);
        if (match.matches() && !match.group(1).startsWith("toi")) {
            return List.of(what(Mode.TAKE, match.group(1), match.group(3), false, false),
                    new Request(Mode.PUT, Scope.IT, BotWords.parse(""), match.group(4), false, false, false, false));
        }
        match = FILL_WITH.matcher(text);
        if (!match.matches()) {
            match = FILL_OF.matcher(text);
        }
        if (match.matches() && !SIDE_ONLY.matcher(match.group(2)).matches()) {
            // (« recharge le four de gauche » : « de gauche » n'est pas ce qu'on y met)
            return several(Mode.PUT, match.group(2), match.group(1), false, false);
        }
        match = PUT.matcher(text);
        if (match.matches() && match.group(3).matches(BAG)) {
            // « mets ca dans ton sac » : rien a ranger nulle part
            return List.of();
        }
        if (match.matches() && !match.group(1).startsWith("toi") && !match.group(1).equals("te")) {
            Request request = what(Mode.PUT, match.group(1), match.group(3), STRONG.matcher(match.group(2)).matches(),
                    false);
            if (text.startsWith("rang") && request.scope() == Scope.ALL && !SHOWN.matcher(match.group(3)).find()
                    && generic(aim(match.group(3)))) {
                // « range tout dans les coffres » : son rangement habituel, coffre par coffre
                return List.of();
            }
            return request.scope() == Scope.NAMED ? several(Mode.PUT, match.group(1), match.group(3),
                    request.sure(), false) : List.of(request);
        }
        match = PUT_HERE.matcher(text);
        if (match.matches() && !match.group(1).startsWith("toi") && !match.group(1).equals("te")) {
            return List.of(what(Mode.PUT, match.group(1), "ca", false, false));
        }
        match = TAKE_HERE.matcher(text);
        if (match.matches()) {
            return List.of(new Request(Mode.TAKE, Scope.ALL, BotWords.parse(""), "ca", false, false, false, false));
        }
        match = TAKE.matcher(text);
        if (match.matches()) {
            return several(Mode.TAKE, match.group(2), match.group(4), STRONG.matcher(match.group(3)).matches(),
                    !match.group(1).isEmpty());
        }
        match = GIVE.matcher(text);
        if (match.matches()) {
            Aim aim = aim(match.group(3));
            if (!aim.shown() && generic(aim)) {
                // « apporte-moi du fer du coffre » : dans tous les coffres, comme avant
                return List.of();
            }
            return List.of(what(Mode.TAKE, match.group(1), match.group(3), false, true));
        }
        match = REFUEL.matcher(text);
        if (match.matches()) {
            return List.of(new Request(Mode.PUT, Scope.FUEL, BotWords.parse(""), match.group(1), false, false, false,
                    false));
        }
        match = EMPTY.matcher(text);
        if (match.matches() && !match.group(1).matches(BAG + ".*")) {
            return List.of(new Request(Mode.TAKE, Scope.ALL, BotWords.parse(""), match.group(1), false, false, false,
                    false));
        }
        return List.of();
    }

    /**
     * « 10 fer et 5 charbon », « le fer, l'or et le cuivre » : une demande par objet (quatre au plus),
     * l'une apres l'autre ; un seul objet : une seule demande.
     */
    private static List<Request> several(Mode mode, String what, String target, boolean sure, boolean give) {
        String[] parts = what.split(" ?, ?| et (?:aussi )?");
        if (parts.length > 1 && parts.length <= 4) {
            List<Request> requests = new ArrayList<>();
            for (String part : parts) {
                Request request = what(mode, part.trim(), target, sure, give);
                if (request.scope() != Scope.NAMED) {
                    requests.clear();
                    break;
                }
                requests.add(request);
            }
            if (!requests.isEmpty()) {
                return requests;
            }
        }
        return List.of(what(mode, what, target, sure, give));
    }

    /** La demande pour ces objets-la : nommes, tout, ou « le / les / ca / en ». */
    private static Request what(Mode mode, String what, String target, boolean sure, boolean give) {
        BotWords.Wish said = BotWords.parse(what);
        List<String> words = new ArrayList<>(said.words());
        words.removeAll(IT_WORDS);
        BotWords.Wish wish = new BotWords.Wish(said.count(), said.stacks(), said.all(), words);
        Scope scope = Scope.NAMED;
        if (words.isEmpty()) {
            scope = EVERYTHING.matcher(what).matches() || wish.all() ? Scope.ALL : Scope.IT;
        }
        return new Request(mode, scope, wish, target, sure, give, false, SOME.matcher(what).matches());
    }

    /** Un coffre dit en general (« le coffre », « les coffres », « un rangement »), sans autre precision. */
    private static boolean generic(Aim aim) {
        if (!aim.side().isEmpty()) {
            return false;
        }
        for (String word : aim.words()) {
            if (!CHESTS.contains(BotWords.singular(word))) {
                return false;
            }
        }
        return true;
    }

    /** « Ce coffre », « le four de gauche », « la machine que je regarde » : ses mots, montre ou non, le cote. */
    static Aim aim(String target) {
        String text = spaced(target);
        boolean shown = SHOWN.matcher(text).find();
        String side = "";
        Pattern[] sides = {LEFT, RIGHT, FRONT, BACK, HIGH, LOW};
        String[] names = {"gauche", "droite", "devant", "derriere", "haut", "bas"};
        for (int index = 0; index < sides.length; index++) {
            Matcher matcher = sides[index].matcher(text);
            if (matcher.find()) {
                side = names[index];
                text = (text.substring(0, matcher.start()) + " " + text.substring(matcher.end())).trim();
                break;
            }
        }
        text = FILLER.matcher(text).replaceAll(" ").replaceAll("\\s+", " ").trim();
        if (text.endsWith(" la") || text.equals("la")) {
            text = text.substring(0, text.length() - 2).trim();
        }
        List<String> words = new ArrayList<>();
        for (String word : BotWords.split(text)) {
            if (!DROP.contains(word)) {
                words.add(word);
            }
        }
        return new Aim(words, shown, side);
    }

    // -- Le contenant dont on parle ------------------------------------------------------------------------------

    /** Le contenant de la demande : celui qu'il montre, sinon le plus proche de ce nom. Null : aucun. */
    static BlockPos find(BotPlayer bot, ServerLevel level, ServerPlayer owner, String target) {
        Aim aim = aim(target);
        BlockHitResult hit = owner.level() == level ? BotPoint.block(owner) : null;
        BlockPos pointed = hit == null ? null : BotChests.main(level, hit.getBlockPos());
        if (pointed != null && !BotHands.holds(level, pointed)) {
            pointed = null;
        }
        if (aim.words().isEmpty() && aim.side().isEmpty()) {
            // « ca », « la-dedans », « ce truc » : ce qu'il montre, rien d'autre
            return pointed;
        }
        if (pointed != null && aim.side().isEmpty() && !Double.isNaN(match(level, pointed, aim.words(), true))) {
            // il le montre, et c'en est un
            return pointed;
        }
        List<BlockPos> candidates = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        if (owner.level() == level) {
            holders(level, owner.blockPosition(), seen, candidates);
        }
        holders(level, bot.blockPosition(), seen, candidates);
        if (pointed != null && seen.add(pointed.asLong())) {
            candidates.add(pointed);
        }
        Vec3 from = owner.level() == level ? owner.getEyePosition() : bot.getEyePosition();
        for (int pass = 0; pass < 2; pass++) {
            BlockPos best = null;
            double top = Double.NEGATIVE_INFINITY;
            double nearest = Double.MAX_VALUE;
            for (BlockPos pos : candidates) {
                double score = match(level, pos, aim.words(), pass == 1);
                if (Double.isNaN(score) || !aim.side().isEmpty() && !aim.side().equals(side(owner, pos))) {
                    continue;
                }
                // derriere lui, c'est moins « le four » que celui qu'il a devant lui
                double distance = Math.sqrt(pos.distToCenterSqr(from)) * (ahead(owner, pos) ? 1.0d : 1.6d);
                if (score > top + 0.5d || score > top - 0.5d && distance < nearest) {
                    top = Math.max(top, score);
                    nearest = distance;
                    best = pos;
                }
            }
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    /** Les contenants autour d'un point (les chunks deja charges), un coffre double une seule fois. */
    private static void holders(ServerLevel level, BlockPos center, Set<Long> seen, List<BlockPos> into) {
        for (int chunkX = (center.getX() - RADIUS) >> 4; chunkX <= (center.getX() + RADIUS) >> 4; chunkX++) {
            for (int chunkZ = (center.getZ() - RADIUS) >> 4; chunkZ <= (center.getZ() + RADIUS) >> 4; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (BlockPos pos : List.copyOf(chunk.getBlockEntitiesPos())) {
                    if (Math.abs(pos.getX() - center.getX()) > RADIUS || Math.abs(pos.getZ() - center.getZ()) > RADIUS
                            || Math.abs(pos.getY() - center.getY()) > HEIGHT) {
                        continue;
                    }
                    BlockPos main = BotChests.main(level, pos);
                    if (!seen.contains(main.asLong()) && BotHands.holds(level, main)) {
                        seen.add(main.asLong());
                        into.add(main.immutable());
                    }
                }
            }
        }
    }

    /**
     * Ces mots designent-ils ce contenant ? NaN : non. {@code loose} : « le coffre » vaut alors pour tout
     * rangement (un tiroir, une caisse), faute de vrai coffre.
     */
    private static double match(ServerLevel level, BlockPos pos, List<String> words, boolean loose) {
        boolean storage = BotWork.storage(level, pos);
        List<String> named = new ArrayList<>();
        for (String word : words) {
            String single = BotWords.singular(word);
            if (ANY.contains(single)) {
                continue;
            }
            if (MACHINES.contains(single)) {
                if (storage) {
                    return Double.NaN;
                }
                continue;
            }
            if (STORES.contains(single) || loose && single.equals("coffre")) {
                if (!storage) {
                    return Double.NaN;
                }
                continue;
            }
            named.add(word);
        }
        return named.isEmpty() ? 5.0d : BotWords.score(named, level.getBlockState(pos).getBlock());
    }

    /** De quel cote de son proprietaire : gauche, droite, devant, derriere (ou haut, bas s'il est bien au-dessus). */
    private static String side(ServerPlayer owner, BlockPos pos) {
        Vec3 middle = Vec3.atCenterOf(pos);
        double dy = middle.y - owner.getEyeY();
        double flat = Math.sqrt(Mth.square(middle.x - owner.getX()) + Mth.square(middle.z - owner.getZ()));
        if (Math.abs(dy) > 1.5d && Math.abs(dy) > flat) {
            return dy > 0.0d ? "haut" : "bas";
        }
        float turn = turn(owner, middle);
        if (Math.abs(turn) <= 45.0f) {
            return "devant";
        }
        if (Math.abs(turn) >= 135.0f) {
            return "derriere";
        }
        return turn > 0.0f ? "droite" : "gauche";
    }

    private static boolean ahead(ServerPlayer owner, BlockPos pos) {
        return Math.abs(turn(owner, Vec3.atCenterOf(pos))) <= 75.0f;
    }

    /** De combien il devrait tourner la tete pour le voir : negatif a gauche, positif a droite. */
    private static float turn(ServerPlayer owner, Vec3 middle) {
        float yaw = (float) (Mth.atan2(-(middle.x - owner.getX()), middle.z - owner.getZ()) * Mth.RAD_TO_DEG);
        return Mth.wrapDegrees(yaw - owner.getYRot());
    }

    /** Il ne trouve pas le contenant : ce qu'il en dit. */
    static String missing(Request request) {
        Aim aim = aim(request.target());
        if (aim.words().isEmpty()) {
            return "Montre-moi lequel : regarde le coffre ou la machine, et redis-le-moi.";
        }
        return "Je ne vois pas de \"" + String.join(" ", aim.words()) + "\" par ici. Montre-le-moi en le regardant.";
    }

    // -- La demande -------------------------------------------------------------------------------------------------

    private enum Phase {
        COLLECT, GO
    }

    private final Mode mode;
    private final BlockPos target;
    /** Ce qu'il met : l'objet, et combien au plus. */
    private final Map<Item, Integer> loads;
    /** Ce qu'il prend, et combien au plus en tout. */
    private final Predicate<ItemStack> wanted;
    private final int count;
    private final boolean outputs;
    private final boolean give;
    /** Les coffres ou prendre d'abord ce qui lui manque. */
    private final List<BlockPos> stops;
    private Phase phase;
    private int index;
    private boolean served;
    private int linger;
    private BotHands.Session session;

    private BotStock(BotPlayer bot, ServerLevel level, Mode mode, BlockPos target, Map<Item, Integer> loads,
                     Predicate<ItemStack> wanted, int count, boolean outputs, boolean give, List<BlockPos> stops) {
        super(bot, level, 2400);
        this.mode = mode;
        this.target = target;
        this.loads = loads;
        this.wanted = wanted;
        this.count = count;
        this.outputs = outputs;
        this.give = give;
        this.stops = stops;
        this.phase = stops.isEmpty() ? Phase.GO : Phase.COLLECT;
    }

    /** La course qui releve ce qu'une machine a produit (il la surveillait) ; {@code give} : pour le lui apporter. */
    static BotStock outputs(BotPlayer bot, ServerLevel level, BlockPos target, boolean give) {
        return new BotStock(bot, level, Mode.TAKE, target, Map.of(), stack -> true, Integer.MAX_VALUE, true, give,
                List.of());
    }

    /** La course pour cette demande, vers ce contenant ; null s'il n'y a rien a faire (il dit pourquoi). */
    static BotStock plan(BotBrain brain, BotPlayer bot, ServerLevel level, ServerPlayer owner, Request request,
                         BlockPos target) {
        MutableComponent name = name(level, target);
        if (!BotChests.usable(bot, level, target) || level.getBlockState(target).is(BotHands.HANDS_OFF)) {
            brain.say(Component.empty().append(name).append(" : ce n'est pas a nous, je n'y touche pas."), true);
            return null;
        }
        return request.mode() == Mode.PUT ? putting(brain, bot, level, owner, request, target, name)
                : taking(brain, bot, level, request, target, name);
    }

    private static BotStock putting(BotBrain brain, BotPlayer bot, ServerLevel level, ServerPlayer owner,
                                    Request request, BlockPos target, MutableComponent name) {
        BotWords.Wish wish = request.wish();
        Map<Item, Integer> loads = new LinkedHashMap<>();
        List<BlockPos> stops = new ArrayList<>();
        Map<Item, Integer> bag = new LinkedHashMap<>();
        Set<Item> seeds = new HashSet<>();
        Set<Item> kept = new HashSet<>();
        for (int slot = 0; slot < BotGear.BAG; slot++) {
            ItemStack stack = bot.getInventory().getItem(slot);
            if (!stack.isEmpty()) {
                bag.merge(stack.getItem(), stack.getCount(), Integer::sum);
                if (BotGear.keep(stack, seeds)) {
                    kept.add(stack.getItem());
                }
            }
        }
        switch (request.scope()) {
            case ALL -> {
                bag.forEach((item, amount) -> {
                    if (!kept.contains(item)) {
                        loads.put(item, amount);
                    }
                });
                if (loads.isEmpty()) {
                    brain.say("Je n'ai rien a y mettre : il ne me reste que ce que je garde sur moi.", true);
                    return null;
                }
            }
            case IT -> {
                for (Map.Entry<Item, Integer> entry : brain.recent().entrySet()) {
                    int have = bag.getOrDefault(entry.getKey(), 0);
                    if (have > 0) {
                        loads.put(entry.getKey(), Math.min(have, wish.count() > 0 ? wish.count() : entry.getValue()));
                    }
                }
                if (loads.isEmpty()) {
                    brain.say("Je mets quoi ? Dis-moi par exemple : mets 10 charbon dans le four.", true);
                    return null;
                }
            }
            case FUEL -> {
                Item fuel = fuel(bot, level, bag);
                if (fuel == null) {
                    brain.say("Je n'ai rien qui brule sur moi.", true);
                    return null;
                }
                loads.put(fuel, wish.precise() ? wish.amount(64) : bag.get(fuel));
            }
            case NAMED -> {
                List<BlockPos> chests = new ArrayList<>(BotFetch.sources(bot, level, brain.home(), owner));
                chests.remove(target);
                Map<Item, Integer> stock = BotFetch.stock(level, chests);
                Item item = BotWords.match(wish, bag.keySet(), bag);
                if (item == null) {
                    Map<Item, Integer> everything = new LinkedHashMap<>(stock);
                    bag.forEach((key, value) -> everything.merge(key, value, Integer::sum));
                    item = BotWords.match(wish, everything.keySet(), everything);
                }
                if (item == null) {
                    brain.say("Je n'ai pas de \"" + wish.text() + "\" sur moi, et je n'en trouve pas dans les coffres "
                            + "pres d'ici.", true);
                    return null;
                }
                int max = new ItemStack(item).getMaxStackSize();
                int inBag = bag.getOrDefault(item, 0);
                // sans nombre : tout ce qu'il en a sur lui ; rien sur lui : une pile des coffres
                int amount = wish.precise() && !wish.all() ? wish.amount(max) : inBag > 0 ? inBag
                        : Math.min(max, stock.getOrDefault(item, max));
                int missing = Math.min(amount - inBag, BotGear.room(bot, new ItemStack(item)));
                for (BlockPos chest : chests) {
                    if (missing <= 0) {
                        break;
                    }
                    for (Map.Entry<ItemResource, Integer> entry : BotChests.contents(level, chest).entrySet()) {
                        if (entry.getKey().is(item) && !stops.contains(chest)) {
                            stops.add(chest);
                            missing -= entry.getValue();
                        }
                    }
                }
                loads.put(item, amount);
                if (inBag > 0 && !wish.precise() && BotWork.storage(level, target)) {
                    for (Item sort : sorts(wish, item, bag.keySet())) {
                        loads.put(sort, bag.get(sort));
                    }
                }
            }
            default -> {
                return null;
            }
        }
        brain.say(Component.literal(stops.isEmpty() ? "Je mets ca dans " : "Je vais chercher ca, puis je le mets dans ")
                .append(name).append(" : ").append(labels(loads, bag, stops.isEmpty())).append("."), true);
        return new BotStock(bot, level, Mode.PUT, target, loads, stack -> false, 0, false, false, stops);
    }

    /** De quoi chauffer : du charbon d'abord, puis ce qui brule et qu'il ne garde pas (ni outil, ni pousse). */
    private static Item fuel(BotPlayer bot, ServerLevel level, Map<Item, Integer> bag) {
        for (Item item : List.of(Items.COAL, Items.CHARCOAL)) {
            if (bag.containsKey(item)) {
                return item;
            }
        }
        Set<Item> seeds = new HashSet<>();
        Item best = null;
        for (int slot = 0; slot < BotGear.BAG; slot++) {
            ItemStack stack = bot.getInventory().getItem(slot);
            if (!stack.isEmpty() && !BotGear.keep(stack, seeds) && level.fuelValues().isFuel(stack)
                    && (best == null || bag.get(stack.getItem()) > bag.get(best))) {
                best = stack.getItem();
            }
        }
        return best;
    }

    /**
     * Sans nombre, dans un rangement : les autres sortes de la meme chose parmi ceux-la (« la laine » : de
     * toutes les couleurs, « les buches » : de tous les bois), jamais une autre forme du materiau (« le
     * fer » reste les lingots, pas le fer brut) ni un outil.
     */
    private static List<Item> sorts(BotWords.Wish wish, Item item, Collection<Item> among) {
        List<Item> sorts = new ArrayList<>();
        for (Item other : among) {
            if (other != item && BotWords.counts(wish.words(), other) && BotWords.alike(item, other)) {
                sorts.add(other);
            }
        }
        return sorts;
    }

    private static BotStock taking(BotBrain brain, BotPlayer bot, ServerLevel level, Request request,
                                   BlockPos target, MutableComponent name) {
        BotWords.Wish wish = request.wish();
        boolean readable = BotHands.readable(level, target);
        Map<Item, Integer> inside = new LinkedHashMap<>();
        BotHands.contents(level, target).forEach((resource, amount) -> inside.merge(resource.getItem(), amount,
                Integer::sum));
        if (readable && inside.isEmpty()) {
            brain.say(Component.empty().append(name).append(" : c'est vide."), true);
            return null;
        }
        Predicate<ItemStack> wanted;
        int count = Integer.MAX_VALUE;
        MutableComponent what;
        switch (request.scope()) {
            case IT -> {
                Set<Item> recent = brain.recent().keySet();
                if (recent.isEmpty()) {
                    brain.say("Je prends quoi ? Dis-moi par exemple : prends le fer dans le coffre.", true);
                    return null;
                }
                wanted = stack -> recent.contains(stack.getItem());
                count = wish.count() > 0 ? wish.count() : Integer.MAX_VALUE;
                what = Component.literal("ca");
            }
            case NAMED -> {
                Item item = readable ? BotWords.match(wish, inside.keySet(), inside) : null;
                if (readable && item == null) {
                    brain.say(Component.literal("Il n'y a pas de \"" + wish.text() + "\" dans ").append(name)
                            .append("."), true);
                    return null;
                }
                List<String> words = wish.words();
                int max = item == null ? 64 : new ItemStack(item).getMaxStackSize();
                count = wish.precise() && !wish.all() ? wish.amount(max) : request.some() ? max : Integer.MAX_VALUE;
                List<Item> sorts = item != null && count == Integer.MAX_VALUE && BotWork.storage(level, target)
                        ? sorts(wish, item, inside.keySet()) : List.of();
                // un ecran qu'il ne voit pas d'ici : il verra bien en l'ouvrant
                wanted = item != null ? stack -> stack.is(item) || sorts.contains(stack.getItem())
                        : stack -> !Double.isNaN(BotWords.score(words, stack.getItem()));
                if (!sorts.isEmpty()) {
                    Map<Item, Integer> all = new LinkedHashMap<>();
                    all.put(item, inside.get(item));
                    sorts.forEach(sort -> all.put(sort, inside.get(sort)));
                    what = labels(all);
                } else {
                    what = item == null ? Component.literal(wish.text())
                            : count == Integer.MAX_VALUE ? new ItemStack(item).getHoverName().copy()
                            : BotSupply.label(ItemResource.of(item), Math.min(count, inside.getOrDefault(item, count)));
                }
            }
            default -> {
                wanted = stack -> true;
                what = Component.literal(request.outputs() ? "ce qui est pret" : "tout");
            }
        }
        if (BotGear.used(bot) >= BotGear.BAG && inside.keySet().stream().noneMatch(item -> BotGear.room(bot,
                new ItemStack(item)) > 0)) {
            brain.say("Mon sac est plein : je ne peux rien prendre de plus. Dis-moi range, ou vide-le (/bot sac).",
                    true);
            return null;
        }
        brain.say(Component.literal("Je prends ca dans ").append(name).append(" : ").append(what).append("."), true);
        return new BotStock(bot, level, Mode.TAKE, target, Map.of(), wanted, count, request.outputs(),
                request.give(), List.of());
    }

    // -- La course ---------------------------------------------------------------------------------------------------

    @Override
    Component doing() {
        return Component.literal(mode == Mode.PUT ? "Je vais mettre des affaires dans " : "Je vais me servir dans ")
                .append(name(level, target)).append(".");
    }

    @Override
    protected boolean tick(BotBrain brain) {
        if (phase == Phase.COLLECT) {
            collect(brain);
            return true;
        }
        if (session != null) {
            if (--linger > 0 && !session.lost()) {
                return true;
            }
            session.close();
            session = null;
            return false;
        }
        Reach reach = approach(brain, target);
        if (reach == Reach.WALKING) {
            return true;
        }
        MutableComponent name = name(level, target);
        if (reach == Reach.STUCK) {
            brain.say(Component.literal("Je n'arrive pas jusqu'a ").append(name).append("."), true);
            return false;
        }
        session = BotHands.holds(level, target) ? BotHands.open(bot, level, target) : null;
        if (session == null) {
            brain.say(Component.empty().append(name).append(" ne s'ouvre pas pour moi (verrouille, ou pas a nous)."),
                    true);
            return false;
        }
        // la derniere machine ou il a mis les mains : « previens-moi quand c'est pret »
        brain.lastHolder(level, target);
        if (mode == Mode.PUT) {
            put(brain, name);
        } else {
            take(brain, name);
        }
        linger = LINGER;
        return true;
    }

    /** Ce qui lui manque, pris d'abord dans les coffres (comme pour « apporte-moi »). */
    private void collect(BotBrain brain) {
        if (served) {
            if (--linger <= 0) {
                BotChests.close(bot);
                served = false;
                index++;
            }
            return;
        }
        Map.Entry<Item, Integer> load = loads.entrySet().iterator().next();
        int missing = load.getValue() - BotGear.count(bot, load.getKey());
        if (index >= stops.size() || missing <= 0) {
            phase = Phase.GO;
            brain.nav().forgetFailures();
            return;
        }
        BlockPos chest = stops.get(index);
        Reach reach = approach(brain, chest);
        if (reach == Reach.WALKING) {
            return;
        }
        if (reach == Reach.STUCK || !BotWork.storage(level, chest) || !BotChests.usable(bot, level, chest)) {
            index++;
            return;
        }
        BotChests.open(bot, level, chest);
        for (ItemResource resource : BotChests.contents(level, chest).keySet()) {
            if (missing > 0 && resource.is(load.getKey())) {
                missing -= BotChests.take(bot, level, chest, resource, missing);
            }
        }
        served = true;
        linger = LINGER;
    }

    private void put(BotBrain brain, MutableComponent name) {
        Map<Item, Integer> moved = new LinkedHashMap<>();
        boolean lacking = false;
        boolean refused = false;
        for (Map.Entry<Item, Integer> load : loads.entrySet()) {
            int have = BotGear.count(bot, load.getKey());
            int want = Math.min(have, load.getValue());
            lacking |= have < load.getValue();
            if (want <= 0) {
                continue;
            }
            int put = session.put(load.getKey(), want);
            if (put > 0) {
                moved.put(load.getKey(), put);
            }
            refused |= put < want;
        }
        if (moved.isEmpty()) {
            brain.say(Component.empty().append(name).append(lacking && !refused ? " : je n'ai plus rien de ca sur moi."
                    : " n'en veut pas, ou c'est plein : je garde tout sur moi."), true);
            return;
        }
        level.playSound(null, target, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5f, 0.7f);
        brain.recent(moved);
        MutableComponent text = Component.literal("C'est mis dans ").append(name).append(" : ")
                .append(labels(moved)).append(".");
        if (refused) {
            text.append(" Le reste ne rentre pas : je le garde.");
        } else if (lacking) {
            text.append(" Je n'en avais pas plus.");
        }
        brain.say(text, true);
        brain.soon();
    }

    private void take(BotBrain brain, MutableComponent name) {
        Map<Item, Integer> got = session.take(wanted, count, outputs);
        if (got.isEmpty()) {
            String why = BotGear.used(bot) >= BotGear.BAG ? "Mon sac est plein : je n'ai rien pu prendre dans "
                    : outputs ? "Rien de pret a prendre dans " : "Je n'ai rien trouve a prendre dans ";
            brain.say(Component.literal(why).append(name).append("."), true);
            return;
        }
        level.playSound(null, target, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5f, 1.0f);
        brain.recent(got);
        if (give) {
            Map.Entry<Item, Integer> first = got.entrySet().iterator().next();
            brain.say(Component.literal("J'ai pris dans ").append(name).append(" : ").append(labels(got)).append("."),
                    true);
            brain.next(() -> brain.deliver(first.getKey(), first.getValue()), "te l'apporter");
            return;
        }
        brain.say(Component.literal("J'ai pris dans ").append(name).append(" : ").append(labels(got))
                .append(". C'est dans mon sac."), true);
        brain.soon();
    }

    @Override
    void cancel(BotBrain brain) {
        if (session != null) {
            session.close();
            session = null;
        }
        super.cancel(brain);
    }

    // -- Ses mots ---------------------------------------------------------------------------------------------------

    /**
     * Le nom du contenant, tel que le joueur le lit dans son inventaire (le nom de son objet : un tiroir
     * de Storage Drawers n'a pas de nom de bloc) ; a defaut, celui du bloc.
     */
    static MutableComponent name(ServerLevel level, BlockPos pos) {
        Block block = level.getBlockState(pos).getBlock();
        Item item = block.asItem();
        return item == Items.AIR ? block.getName() : new ItemStack(item).getHoverName().copy();
    }

    /** « Charbon x10, Fer brut x3 » (quatre sortes au plus, puis « et 2 autres »). */
    static MutableComponent labels(Map<Item, Integer> items) {
        MutableComponent text = Component.empty();
        int shown = 0;
        for (Map.Entry<Item, Integer> entry : items.entrySet()) {
            if (shown == 4) {
                text.append(" et " + (items.size() - 4) + (items.size() - 4 > 1 ? " autres" : " autre"));
                break;
            }
            text.append(shown++ > 0 ? ", " : "").append(BotSupply.label(ItemResource.of(entry.getKey()),
                    entry.getValue()));
        }
        return text;
    }

    /** Ce qu'il va mettre : pas plus que ce qu'il a sur lui, sauf s'il va en chercher. */
    private static MutableComponent labels(Map<Item, Integer> loads, Map<Item, Integer> bag, boolean fromBag) {
        Map<Item, Integer> shown = new LinkedHashMap<>();
        loads.forEach((item, amount) -> shown.put(item, fromBag ? Math.min(amount, bag.getOrDefault(item, amount))
                : amount));
        return labels(shown);
    }

    // -- « Qu'est-ce qu'il y a dans ce coffre ? » -------------------------------------------------------------------

    private static final Pattern WHAT_INSIDE = Pattern.compile("^(?:dis moi |tu (?:sais|vois) |regarde |montre moi )?"
            + "(?:qu'?est ce qu'?il (?:y a|reste)|qu'? ?y a t il|il (?:y a|reste) quoi|y a quoi|ce qu'?il y a|quoi)"
            + " (?:dans|dedans|" + INSIDE + ")(?: (.+))?$");
    private static final Pattern CONTAINS = Pattern.compile("^(?:dis moi |tu sais )?(?:que contient|qu'?est ce que"
            + " contient|ce que contient|le contenu (?:de|du|des)) (.+)$");
    private static final Pattern HOW_MANY = Pattern.compile("^(?:il (?:y a|reste) |y a |reste t il |il y en a )?"
            + "combien (?:de la |de le |de |du |des )?(.+?) (?:il y a |y a t il |il reste |reste t il |est ce qu'?il"
            + " (?:y a|reste) )?(?:dans|dedans|au|aux|a la|a le|sur) (.+)$");
    private static final Pattern IS_THERE = Pattern.compile("^(?:est ce qu'?)?(?:il (?:y a|reste)|y a t il|y a"
            + "|reste t il) (?:encore )?(?:de la |de le |de |du |des )(.+?) (?:dans|dedans|au|aux|a la|a le) (.+)$");

    /**
     * « Qu'est-ce qu'il y a dans ce coffre ? », « combien de charbon dans le four ? », « il reste du fer
     * dans le tiroir ? » : il regarde et repond. Faux si ce n'est pas une question sur un contenant.
     */
    static boolean answer(BotBrain brain, BotPlayer bot, ServerPlayer owner, String cleaned) {
        if (!(bot.level() instanceof ServerLevel level)) {
            return false;
        }
        String text = spaced(cleaned);
        String item = null;
        String target = null;
        Matcher match = HOW_MANY.matcher(text);
        if (!match.matches()) {
            match = IS_THERE.matcher(text);
        }
        if (match.matches()) {
            item = match.group(1);
            target = match.group(2);
        } else {
            match = WHAT_INSIDE.matcher(text);
            if (!match.matches()) {
                match = CONTAINS.matcher(text);
            }
            if (!match.matches()) {
                return false;
            }
            target = match.group(1) == null ? "ca" : match.group(1);
        }
        BlockPos pos = find(bot, level, owner, target);
        if (pos == null) {
            return false;
        }
        MutableComponent name = name(level, pos);
        if (!BotChests.usable(bot, level, pos)) {
            brain.say(Component.empty().append(name).append(" : ce n'est pas a nous, je ne regarde pas dedans."), true);
            return true;
        }
        if (!BotHands.readable(level, pos)) {
            brain.say(Component.literal("Je ne vois pas dans ").append(name).append(" d'ici : il faut l'ouvrir. "
                    + "Dis-moi ce que tu veux que j'y mette ou que j'y prenne."), true);
            return true;
        }
        Map<Item, Integer> inside = new LinkedHashMap<>();
        BotHands.contents(level, pos).forEach((resource, amount) -> inside.merge(resource.getItem(), amount,
                Integer::sum));
        MutableComponent gauges = BotHands.gauges(level, pos);
        if (item != null) {
            BotWords.Wish wish = BotWords.parse(item);
            Item found = BotWords.match(wish, inside.keySet(), inside);
            if (found == null) {
                brain.say(Component.literal("Pas de \"" + wish.text() + "\" dans ").append(name).append("."), true);
            } else {
                brain.say(Component.literal("Dans ").append(name).append(" : ").append(BotSupply.label(
                        ItemResource.of(found), inside.get(found))).append("."), true);
            }
            return true;
        }
        if (inside.isEmpty()) {
            brain.say(Component.empty().append(name).append(" : c'est vide").append(gauges).append("."), true);
            return true;
        }
        List<Map.Entry<Item, Integer>> sorted = new ArrayList<>(inside.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        Map<Item, Integer> ordered = new LinkedHashMap<>();
        sorted.forEach(entry -> ordered.put(entry.getKey(), entry.getValue()));
        brain.say(Component.literal("Dans ").append(name).append(" : ").append(labels(ordered)).append(gauges)
                .append("."), true);
        return true;
    }

    /** Ce qu'il y a dedans, en quelques mots (« 3 sortes d'objets : Charbon x12, ... ») ; « vide » sinon. */
    static MutableComponent summary(ServerLevel level, BlockPos pos) {
        Map<Item, Integer> inside = new LinkedHashMap<>();
        BotHands.contents(level, pos).forEach((resource, amount) -> inside.merge(resource.getItem(), amount,
                Integer::sum));
        if (inside.isEmpty()) {
            return Component.literal("vide").append(BotHands.gauges(level, pos));
        }
        List<Map.Entry<Item, Integer>> sorted = new ArrayList<>(inside.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        Map<Item, Integer> top = new LinkedHashMap<>();
        for (Map.Entry<Item, Integer> entry : sorted.subList(0, Math.min(3, sorted.size()))) {
            top.put(entry.getKey(), entry.getValue());
        }
        MutableComponent text = labels(top);
        if (sorted.size() > 3) {
            text.append(" et " + (sorted.size() - 3) + (sorted.size() - 3 > 1 ? " autres sortes" : " autre sorte"));
        }
        return text.append(BotHands.gauges(level, pos));
    }

    /** Pour l'IA : les contenants autour, ce qu'ils contiennent, ou ils sont (huit au plus, les plus proches). */
    static String forAi(BotPlayer bot, ServerPlayer owner) {
        if (!(bot.level() instanceof ServerLevel level) || owner.level() != level) {
            return "";
        }
        List<BlockPos> found = new ArrayList<>();
        holders(level, owner.blockPosition(), new HashSet<>(), found);
        found.removeIf(pos -> !BotChests.usable(bot, level, pos));
        Vec3 from = owner.getEyePosition();
        found.sort((a, b) -> Double.compare(a.distToCenterSqr(from), b.distToCenterSqr(from)));
        if (found.isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder("- coffres et machines pres de ").append(owner.getGameProfile().name())
                .append(" (ou ils sont par rapport a lui, ce qu'ils contiennent) : ");
        BlockHitResult hit = BotPoint.block(owner);
        BlockPos pointed = hit == null ? null : BotChests.main(level, hit.getBlockPos());
        for (int index = 0; index < Math.min(8, found.size()); index++) {
            BlockPos pos = found.get(index);
            text.append(index > 0 ? " ; " : "").append(name(level, pos).getString()).append(" (")
                    .append(side(owner, pos)).append(", ").append(Math.round(Math.sqrt(pos.distToCenterSqr(from))))
                    .append(" blocs").append(pos.equals(pointed) ? ", il le regarde" : "").append(") : ")
                    .append(BotHands.readable(level, pos) ? summary(level, pos).getString() : "ferme");
        }
        return text.append('\n').toString();
    }
}
