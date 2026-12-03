package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.util.Plural;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Un message tel que le coequipier le lit : en minuscules, sans accents ni ponctuation (comme
 * {@link BotTalk#clean}), mais en gardant pour chaque lettre sa place dans le message d'origine. Ce
 * qu'il retient (un nom de lieu, une note, un rappel) est ainsi repris tel qu'il a ete ecrit, accents
 * et majuscules compris. Et les delais dits en toutes lettres : « dans 10 min », « dans une heure et
 * demie », « dans un quart d'heure », « dans 1h30 ».
 */
final class BotSaid {

    /** Un delai trouve dans le message : sa duree, et sa place (dans le texte nettoye). */
    record Delay(long seconds, int start, int end) {
    }

    private static final String WORD = "quatorze|quarante|cinquante|soixante|quatre|quinze|treize|trente|douze|vingts"
            + "|vingt|seize|trois|deux|onze|cinq|sept|huit|neuf|cent|une|six|dix|un";
    private static final String NUMBER = "(\\d{1,4}|(?:" + WORD + ")(?: (?:et )?(?:" + WORD + ")){0,3})";
    private static final String BEFORE = "(?<![a-z0-9'])(?:dans|d'?ici|apres|sous) (?:(?:environ|a peu pres|genre"
            + "|a peine) )?";
    private static final Pattern HOURS = Pattern.compile(BEFORE + NUMBER + " ?(?:heures?|hrs?|h)(?![a-z])"
            + "(?: ?(?:et )?(?:" + NUMBER + "(?: ?(?:minutes?|mins?|mns?))?(?![a-z])|(demie?|quart)(?![a-z])))?");
    private static final Pattern PARTS = Pattern.compile(BEFORE + "(une demie? heure|un quart d'?heure"
            + "|trois quarts d'?heure)(?![a-z])");
    private static final Pattern MINUTES = Pattern.compile(BEFORE + NUMBER + " ?(?:minutes?|mins?|mns?|m)(?![a-z])"
            + "(?: ?(?:et )?" + NUMBER + " ?(?:secondes?|secs?|s)(?![a-z]))?");
    private static final Pattern SECONDS = Pattern.compile(BEFORE + NUMBER + " ?(?:secondes?|secs?|s)(?![a-z])");
    /** Des jours, des semaines : trop loin pour un rappel, mais compris (pour le dire). */
    private static final Pattern DAYS = Pattern.compile(BEFORE + NUMBER + " ?(jours?|semaines?|mois|ans?|annees?)"
            + "(?![a-z])");

    private final String raw;
    private final String text;
    private final int[] at;

    private BotSaid(String raw, String text, int[] at) {
        this.raw = raw;
        this.text = text;
        this.at = at;
    }

    /** Le message nettoye, lettre par lettre : chaque caractere garde sa place dans le message. */
    static BotSaid of(String raw) {
        StringBuilder out = new StringBuilder();
        List<Integer> places = new ArrayList<>();
        boolean gap = false;
        for (int index = 0; index < raw.length(); ) {
            int code = raw.codePointAt(index);
            String part = Normalizer.normalize(new String(Character.toChars(code)), Normalizer.Form.NFD)
                    .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replace('\u2019', '\'');
            for (int k = 0; k < part.length(); k++) {
                char c = part.charAt(k);
                if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '\'' || c == '+') {
                    if (gap && !out.isEmpty()) {
                        out.append(' ');
                        places.add(index);
                    }
                    gap = false;
                    out.append(c);
                    places.add(index);
                } else {
                    gap = true;
                }
            }
            index += Character.charCount(code);
        }
        int[] at = new int[places.size()];
        for (int index = 0; index < at.length; index++) {
            at[index] = places.get(index);
        }
        return new BotSaid(raw, out.toString(), at);
    }

    /** Le texte nettoye : minuscules, sans accents, les mots separes par un espace. */
    String text() {
        return text;
    }

    /** Ce passage du texte nettoye, tel qu'il a ete ecrit (accents, majuscules et ponctuation interieure). */
    String raw(int start, int end) {
        while (start < end && text.charAt(start) == ' ') {
            start++;
        }
        while (end > start && text.charAt(end - 1) == ' ') {
            end--;
        }
        if (start >= end) {
            return "";
        }
        int last = at[end - 1];
        return raw.substring(at[start], last + Character.charCount(raw.codePointAt(last))).trim();
    }

    // -- Les delais ----------------------------------------------------------------------------------------

    /** Le premier delai (« dans 10 minutes ») entre ces deux places du texte, ou null. */
    Delay delay(int from, int to) {
        Matcher hours = region(HOURS, from, to);
        if (hours.find()) {
            long minutes = hours.group(2) != null ? number(hours.group(2))
                    : "quart".equals(hours.group(3)) ? 15L : hours.group(3) != null ? 30L : 0L;
            return new Delay(number(hours.group(1)) * 3600L + minutes * 60L, hours.start(), hours.end());
        }
        Matcher parts = region(PARTS, from, to);
        if (parts.find()) {
            String part = parts.group(1);
            long seconds = part.startsWith("trois") ? 2700L : part.contains("quart") ? 900L : 1800L;
            return new Delay(seconds, parts.start(), parts.end());
        }
        Matcher minutes = region(MINUTES, from, to);
        if (minutes.find()) {
            long seconds = minutes.group(2) == null ? 0L : number(minutes.group(2));
            return new Delay(number(minutes.group(1)) * 60L + seconds, minutes.start(), minutes.end());
        }
        Matcher seconds = region(SECONDS, from, to);
        if (seconds.find()) {
            return new Delay(number(seconds.group(1)), seconds.start(), seconds.end());
        }
        Matcher days = region(DAYS, from, to);
        if (days.find()) {
            String unit = days.group(2);
            long day = unit.startsWith("semaine") ? 7L : unit.equals("mois") ? 30L : unit.startsWith("jour") ? 1L
                    : 365L;
            return new Delay(number(days.group(1)) * day * 86_400L, days.start(), days.end());
        }
        return null;
    }

    private Matcher region(Pattern pattern, int from, int to) {
        Matcher matcher = pattern.matcher(text);
        matcher.region(from, to);
        matcher.useTransparentBounds(true);
        return matcher;
    }

    /** Un nombre en chiffres ou en lettres : « 12 », « douze », « vingt et un », « quatre-vingt-dix ». */
    static long number(String words) {
        if (words.matches("\\d+")) {
            return Long.parseLong(words);
        }
        long total = 0L;
        String[] parts = words.split(" ");
        for (int index = 0; index < parts.length; index++) {
            String word = parts[index];
            if (word.startsWith("vingt") && index > 0 && parts[index - 1].equals("quatre")) {
                // « quatre-vingt » : 4 x 20, les quatre deja comptes
                total += 76L;
                continue;
            }
            total += switch (word) {
                case "un", "une" -> 1L;
                case "deux" -> 2L;
                case "trois" -> 3L;
                case "quatre" -> 4L;
                case "cinq" -> 5L;
                case "six" -> 6L;
                case "sept" -> 7L;
                case "huit" -> 8L;
                case "neuf" -> 9L;
                case "dix" -> 10L;
                case "onze" -> 11L;
                case "douze" -> 12L;
                case "treize" -> 13L;
                case "quatorze" -> 14L;
                case "quinze" -> 15L;
                case "seize" -> 16L;
                case "vingt", "vingts" -> 20L;
                case "trente" -> 30L;
                case "quarante" -> 40L;
                case "cinquante" -> 50L;
                case "soixante" -> 60L;
                case "cent" -> 100L;
                default -> 0L;
            };
        }
        return total;
    }

    /** « 1 heure et 30 minutes », « 10 secondes ». */
    static String duration(long seconds) {
        long hours = seconds / 3600L;
        long minutes = seconds % 3600L / 60L;
        long rest = seconds % 60L;
        List<String> parts = new ArrayList<>();
        if (hours > 0L) {
            parts.add(Plural.of(hours, "heure"));
        }
        if (minutes > 0L) {
            parts.add(Plural.of(minutes, "minute"));
        }
        if (rest > 0L && hours == 0L) {
            parts.add(Plural.of(rest, "seconde"));
        }
        if (parts.isEmpty()) {
            return "un instant";
        }
        if (parts.size() == 1) {
            return parts.getFirst();
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " et " + parts.getLast();
    }

    /** « il y a 5 minutes », « hier », « il y a 3 jours ». */
    static String ago(long millis) {
        long minutes = Math.max(0L, millis) / 60_000L;
        if (minutes < 1L) {
            return "a l'instant";
        }
        if (minutes < 60L) {
            return "il y a " + Plural.of(minutes, "minute");
        }
        long hours = minutes / 60L;
        if (hours < 24L) {
            return "il y a " + Plural.of(hours, "heure");
        }
        long days = hours / 24L;
        return days == 1L ? "hier" : "il y a " + Plural.of(days, "jour");
    }

    // -- Les noms ------------------------------------------------------------------------------------------

    private static final Pattern ARTICLE = Pattern.compile("^(?:(?:le|la|les|un|une|des|du|mon|ma|mes|ton|ta|tes"
            + "|notre|nos|votre|vos|son|sa|ses|ce|cet|cette|de la) |l'|l |de l')");

    /** La cle d'un nom (deja nettoye) : sans article, « la mine », « ta mine » et « mine » se valent. */
    static String key(String name) {
        String key = name.trim();
        for (int round = 0; round < 3; round++) {
            Matcher article = ARTICLE.matcher(key);
            if (!article.find() || article.end() >= key.length()) {
                break;
            }
            key = key.substring(article.end()).trim();
        }
        return key;
    }

    /** « a la mine », « au portail », « aux champs », « chez moi », « a Paris » : pour y aller. */
    static String to(String name) {
        String clean = of(name).text();
        if (clean.startsWith("le ")) {
            return "au " + name.substring(name.indexOf(' ') + 1).trim();
        }
        if (clean.startsWith("les ")) {
            return "aux " + name.substring(name.indexOf(' ') + 1).trim();
        }
        if (clean.startsWith("chez ")) {
            return name;
        }
        return "a " + name;
    }

    /** La premiere lettre en majuscule (le debut d'une phrase). */
    static String capital(String text) {
        return text.isEmpty() ? text : text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1);
    }

    /**
     * Un nom dit par son proprietaire, repris par le coequipier : « ma maison » devient « ta maison »,
     * « chez moi » devient « chez toi » (et inversement).
     */
    static String swap(String name) {
        BotSaid said = of(name);
        Matcher matcher = SWAP.matcher(said.text);
        if (!matcher.lookingAt()) {
            return name;
        }
        int group = matcher.group(1) != null ? 1 : 2;
        String other = switch (matcher.group(group)) {
            case "moi" -> "toi";
            case "toi" -> "moi";
            case "mon" -> "ton";
            case "ma" -> "ta";
            case "mes" -> "tes";
            case "ton" -> "mon";
            case "ta" -> "ma";
            default -> "mes";
        };
        int start = said.at[matcher.start(group)];
        int last = said.at[matcher.end(group) - 1];
        if (Character.isUpperCase(name.charAt(start))) {
            other = capital(other);
        }
        return name.substring(0, start) + other + name.substring(last + Character.charCount(name.codePointAt(last)));
    }

    private static final Pattern SWAP = Pattern.compile("(?:chez (moi|toi)|(mon|ma|mes|ton|ta|tes))(?![a-z0-9'])");
}
