package fr.atraxterra.dohy.teammate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Il surveille une machine : « previens-moi quand le four a fini », « recupere les lingots quand c'est
 * pret », « rapporte-moi ce qui sort du crusher », « surveille le four ». Il n'attend pas devant : il
 * continue ce qu'il fait, jette un oeil de temps en temps (ce qu'un entonnoir pourrait en tirer, sans
 * l'ouvrir), et quand la machine a produit et que plus rien ne sort depuis quelques secondes, il le dit,
 * le prend, ou le lui apporte. La machine est celle qu'il nomme ou qu'il montre, sinon la derniere ou il
 * a mis ou pris quelque chose (« mets le fer dans le four et rapporte-moi les lingots quand c'est pret »).
 */
final class BotWatch {

    /** Ce qu'il fait quand c'est pret : le dire, le prendre dans son sac, ou le lui apporter. */
    enum Then {
        TELL, KEEP, BRING
    }

    /**
     * Une demande comprise : quoi faire, la machine (vide : la derniere, ou celle qu'il montre), a chaque
     * fois ou une seule, et si c'en est une a coup sur (« surveille la maison » n'en est pas une).
     */
    record Request(Then then, String target, boolean repeat, boolean sure) {
    }

    /** Une machine surveillee. */
    static final class Job {
        final ServerLevel level;
        final BlockPos pos;
        final Then then;
        final boolean repeat;
        /** L'heure du jeu ou il arrete de la surveiller. */
        final long until;
        /** Ce qui etait pret au dernier coup d'oeil, et depuis combien de coups d'oeil ca n'a pas bouge. */
        int last = -1;
        int stable;
        boolean told;

        Job(ServerLevel level, BlockPos pos, Then then, boolean repeat, long until) {
            this.level = level;
            this.pos = pos;
            this.then = then;
            this.repeat = repeat;
            this.until = until;
        }
    }

    /** Au plus trois machines a la fois, une demi-heure chacune (deux heures pour « surveille »). */
    static final int MAX = 3;
    static final long ONCE = 36_000L;
    static final long LONG = 144_000L;

    private static final String WHEN = "(?:quand|des que|lorsque|une fois que)";
    private static final String DONE = "(?:fini|finie|finis|finies|termine|terminee|termines|pret|prete|prets|pretes"
            + "|cuit|cuite|cuits|cuites|fondu|fondus|fondue|broye|broyes|sorti|sortis|bon|bons|disponible"
            + "|disponibles)";
    private static final String IT_IS = "(?:c'?est|ce sera|ca a|ca aura|ca est|tout est|tout sera|tout a|il a|il aura"
            + "|il est|il sera|elle a|elle aura|elle est|elle sera|ils sont|ils seront|ils ont|elles sont"
            + "|elles seront|ca sort|il y en a|y en a)";
    private static final String OUT = "(?:ce qui (?:sort|sortira|est sorti|sera sorti|en sort)|la production"
            + "|le resultat|les resultats|les produits)";
    private static final String OF = "(?:du|de la|de le|des|de|dans|sur)";
    private static final String TAKERS = "(?:recupere|recuperes|recuperer|prends|prend|prendre|ramasse|ramasser"
            + "|releve|releves|relever|collecte|collecter|retire|retirer|sors|sortir)";
    private static final String GIVERS = "(?:apporte|apportes|apporter|ramene|ramenes|ramener|rapporte|rapporter"
            + "|donne|donnes|donner|file|passe)";
    private static final String ME = "(?: (?:moi|nous))?";

    /** « Previens-moi quand le four a fini », « dis-moi quand c'est pret (dans le four) ». */
    private static final Pattern TELL_IT = Pattern.compile("^(?:previens|avertis|dis|signale|appelle|notifie)" + ME
            + " " + WHEN + " " + IT_IS + " (?:tout )?" + DONE + "(?: (?:dans|sur|a|au|du|de la|de le) (.+))?$");
    private static final Pattern TELL_THAT = Pattern.compile("^(?:previens|avertis|dis|signale|appelle|notifie)" + ME
            + " " + WHEN + " (.+?) (?:a|aura|est|sera|ont|auront|sont|seront) (?:tout )?" + DONE + "$");
    /** « Surveille le four » : il previent a chaque fois que c'est pret. */
    private static final Pattern SURVEY = Pattern.compile("^(?:surveille|surveiller|garde un oeil sur|jette un oeil"
            + " (?:a|sur|au))" + ME + " (.+)$");
    /** « Rapporte-moi les lingots quand c'est pret », « apporte-moi le fer du four quand il est cuit ». */
    private static final Pattern BRING_WHEN = Pattern.compile("^" + GIVERS + ME + " (.+?) " + WHEN + " " + IT_IS
            + " (?:tout )?" + DONE + "(?: (?:dans|sur|a|au|du|de la|de le) (.+))?$");
    /** « Rapporte-moi ce qui sort du crusher ». */
    private static final Pattern BRING_OUT = Pattern.compile("^" + GIVERS + ME + " " + OUT + " " + OF + " (.+?)(?: "
            + WHEN + " .+)?$");
    private static final Pattern KEEP_WHEN = Pattern.compile("^" + TAKERS + ME + " (.+?) " + WHEN + " " + IT_IS
            + " (?:tout )?" + DONE + "(?: (?:dans|sur|a|au|du|de la|de le) (.+))?$");
    private static final Pattern KEEP_OUT = Pattern.compile("^" + TAKERS + ME + " " + OUT + " " + OF + " (.+?) "
            + WHEN + " .+$");
    /** « Les lingots du four », « ce qui est dans le crusher » : la machine dite avec l'objet. */
    private static final Pattern FROM = Pattern.compile("^.* (?:du|de la|de le|dans|sur) (.+)$");
    /** « A chaque fois », « tout ce qui sort », « au fur et a mesure » : pas une seule fois. */
    private static final Pattern EACH = Pattern.compile("(?:^| )(?:a chaque fois|chaque fois|tout ce qui sort"
            + "|au fur et a mesure|en continu|regulierement|toujours)(?: |$)");
    private static final Pattern STOP = Pattern.compile("^(?:arrete|arretes|stop|cesse)(?: de)? (?:surveiller"
            + "|la surveillance|de surveiller)(?: .*)?$|^ne surveille plus(?: .*)?$"
            + "|^plus besoin de surveiller(?: .*)?$");

    private BotWatch() {
    }

    /** La demande dans ces mots (le texte nettoye), ou null : ce n'en est pas une. */
    static Request understand(String cleaned) {
        String text = BotStock.spaced(cleaned);
        boolean each = EACH.matcher(text).find();
        if (each) {
            text = EACH.matcher(text).replaceAll(" ").replaceAll("\\s+", " ").trim();
        }
        Matcher match = TELL_IT.matcher(text);
        if (match.matches()) {
            return new Request(Then.TELL, match.group(1) == null ? "" : match.group(1), each, true);
        }
        match = TELL_THAT.matcher(text);
        if (match.matches()) {
            return new Request(Then.TELL, match.group(1), each, true);
        }
        match = BRING_OUT.matcher(text);
        if (match.matches()) {
            return new Request(Then.BRING, match.group(1), each, true);
        }
        match = KEEP_OUT.matcher(text);
        if (match.matches()) {
            return new Request(Then.KEEP, match.group(1), each, true);
        }
        match = BRING_WHEN.matcher(text);
        if (match.matches()) {
            return new Request(Then.BRING, machine(match.group(1), match.group(2)), each, true);
        }
        match = KEEP_WHEN.matcher(text);
        if (match.matches()) {
            return new Request(Then.KEEP, machine(match.group(1), match.group(2)), each, true);
        }
        match = SURVEY.matcher(text);
        if (match.matches()) {
            // « surveille la maison » reste l'affaire du garde : seulement si c'est une machine
            return new Request(Then.TELL, match.group(1), true, false);
        }
        return null;
    }

    /** La machine dite a la fin (« ... dans le four »), sinon avec l'objet (« les lingots du four »), ou vide. */
    private static String machine(String what, String after) {
        if (after != null) {
            return after;
        }
        Matcher from = FROM.matcher(what);
        return from.matches() ? from.group(1) : "";
    }

    /** « Arrete de surveiller ». */
    static boolean stop(String cleaned) {
        return STOP.matcher(cleaned).matches();
    }
}
