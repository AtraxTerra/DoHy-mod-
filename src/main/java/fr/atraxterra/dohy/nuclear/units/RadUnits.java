package fr.atraxterra.dohy.nuclear.units;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Les doses de radiation en millisieverts : ce que NTM NEXT et ses addons affichent en RAD (RAD/s,
 * RAD) ou en sieverts (Sv/s, Sv, NTM: Cursed) s'affiche en mSv/s et en mSv.
 *
 * <p>Le RAD de NTM est le rad : 0,01 gray. Pour les rayons gamma (facteur de ponderation 1), un rad
 * fait 10 millisieverts ; c'est aussi la conversion de NTM: Cursed, dont le compteur Geiger divise les
 * RAD par 100 pour donner des sieverts. Les seuils de NTM tombent juste : 200 RAD (premiers signes du
 * mal des rayons) font 2 000 mSv, 1 000 RAD (la mort) font 10 000 mSv, soit 10 Sv.
 *
 * <p>Les valeurs ne changent pas dans le jeu, NTM compte toujours en RAD : seul l'affichage change.
 * Les textes de DoHy sont ecrits en mSv ({@link #rate(double)}) ; ceux des autres mods (compteur
 * Geiger, dosimetre, infobulles, barre de radiation) sont convertis a l'affichage
 * ({@link #convert(String)}, {@link #convert(Component)}), un nombre suivi de son unite.
 */
public final class RadUnits {

    /** Un RAD de NTM, en millisieverts. */
    public static final double MSV_PER_RAD = 10.0d;

    /** Un sievert, en millisieverts. */
    private static final double MSV_PER_SV = 1000.0d;

    /**
     * L'ecriture d'un texte a l'ecran (sans son type de retour), que visent les crochets de la barre de
     * radiation de NTM ({@code mixin.ntm}).
     */
    public static final String HUD_TEXT = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text("
            + "Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)";

    /** Les textes de la barre de radiation de NTM convertis depuis le lancement (pour les essais en jeu). */
    public static volatile long hudConverted;

    /**
     * Un nombre (signe, decimales au point ou a la virgule, exposant) puis son unite : RAD/s^2, RAD/s,
     * RAD, Sv/s, Sv. Pas une lettre ni un chiffre juste avant le nombre ou juste apres l'unite ; un
     * « mSv » deja converti ne correspond pas (le « m » colle a l'unite).
     */
    private static final Pattern DOSE = Pattern.compile(
            "(?<![\\p{L}\\p{N}_.,])([<>+\\-]?)(\\d+(?:[.,]\\d+)?(?:[eE][+\\-]?\\d+)?)( ?)(RAD/s\\^2|RAD/s|RAD|Sv/s|Sv)"
                    + "(?![\\p{L}\\p{N}_])");

    private RadUnits() {
    }

    /**
     * Une dose par seconde de NTM (en RAD/s), en francais : « 0 mSv/s », « moins de 0,1 mSv/s »,
     * « 5,60 mSv/s », « 259 mSv/s », « 12 500 mSv/s ».
     */
    public static String rate(double rads) {
        return amount(rads) + " mSv/s";
    }

    /** Une dose de NTM (en RAD), en francais : « 2 000 mSv ». */
    public static String dose(double rads) {
        return amount(rads) + " mSv";
    }

    private static String amount(double rads) {
        double msv = rads * MSV_PER_RAD;
        if (!(msv >= 1.0e-4d)) {
            return "0";
        }
        if (msv < 0.1d) {
            return "moins de 0,1";
        }
        if (msv < 100.0d) {
            return String.format(Locale.ROOT, "%.2f", msv).replace('.', ',');
        }
        return grouped(Math.round(msv));
    }

    /** « 12 500 », l'espace en separateur des milliers. */
    private static String grouped(long value) {
        String digits = Long.toString(Math.abs(value));
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                out.append(' ');
            }
            out.append(digits.charAt(i));
        }
        return (value < 0 ? "-" : "") + out;
    }

    /** Un texte de la barre de radiation de NTM, converti (et compte). */
    public static String convertHud(String text) {
        String out = convert(text);
        if (!out.equals(text)) {
            hudConverted++;
        }
        return out;
    }

    /** Le texte peut contenir une dose : il a une de ces unites (test rapide avant le motif). */
    private static boolean mayHold(String text) {
        return text != null && (text.contains("RAD") || text.contains("Sv"));
    }

    /** « 3.500 RAD/s » devient « 35.0 mSv/s », « >1000 RAD/s » devient « >10000 mSv/s ». */
    public static String convert(String text) {
        if (!mayHold(text)) {
            return text;
        }
        Matcher matcher = DOSE.matcher(text);
        StringBuilder out = new StringBuilder();
        int last = 0;
        boolean found = false;
        while (matcher.find()) {
            found = true;
            out.append(text, last, matcher.start()).append(replacement(matcher));
            last = matcher.end();
        }
        if (!found) {
            return text;
        }
        return out.append(text, last, text.length()).toString();
    }

    /**
     * Le meme texte, ses doses converties, en gardant le style de chaque morceau (couleurs, survol,
     * clic). Un nombre et son unite peuvent etre dans deux morceaux (l'infobulle de NTM ecrit le nombre
     * puis l'unite traduite) : la valeur convertie prend la place du nombre, dans son style.
     */
    public static Component convert(Component component) {
        if (component == null || !mayHold(component.getString())) {
            return component;
        }
        List<String> texts = new ArrayList<>();
        List<Style> styles = new ArrayList<>();
        component.visit((style, text) -> {
            if (!text.isEmpty()) {
                texts.add(text);
                styles.add(style);
            }
            return Optional.empty();
        }, Style.EMPTY);
        String joined = String.join("", texts);
        Matcher matcher = DOSE.matcher(joined);
        List<int[]> spans = new ArrayList<>();
        List<String> replacements = new ArrayList<>();
        while (matcher.find()) {
            spans.add(new int[] {matcher.start(), matcher.end()});
            replacements.add(replacement(matcher));
        }
        if (spans.isEmpty()) {
            return component;
        }
        MutableComponent out = Component.empty();
        int offset = 0;
        int next = 0;
        for (int i = 0; i < texts.size(); i++) {
            String text = texts.get(i);
            int start = offset;
            int end = offset + text.length();
            StringBuilder piece = new StringBuilder();
            int position = start;
            while (position < end) {
                while (next < spans.size() && spans.get(next)[1] <= position) {
                    next++;
                }
                if (next < spans.size() && spans.get(next)[0] <= position) {
                    // Dans une dose : son remplacement va dans le morceau ou elle commence.
                    if (spans.get(next)[0] == position) {
                        piece.append(replacements.get(next));
                    }
                    position = Math.min(end, spans.get(next)[1]);
                    continue;
                }
                int stop = next < spans.size() ? Math.min(end, spans.get(next)[0]) : end;
                piece.append(text, position - start, stop - start);
                position = stop;
            }
            if (!piece.isEmpty()) {
                out.append(Component.literal(piece.toString()).setStyle(styles.get(i)));
            }
            offset = end;
        }
        return out;
    }

    private static String replacement(Matcher matcher) {
        String sign = matcher.group(1);
        String number = matcher.group(2);
        String unit = matcher.group(4);
        char separator = number.indexOf(',') >= 0 ? ',' : '.';
        double value;
        try {
            value = Double.parseDouble(number.replace(',', '.'));
        } catch (NumberFormatException error) {
            return matcher.group();
        }
        boolean sievert = unit.startsWith("Sv");
        double msv = value * (sievert ? MSV_PER_SV : MSV_PER_RAD);
        boolean whole = number.indexOf('.') < 0 && number.indexOf(',') < 0 && number.indexOf('e') < 0
                && number.indexOf('E') < 0;
        String suffix = unit.equals("RAD/s^2") ? "mSv/s^2" : unit.endsWith("/s") ? "mSv/s" : "mSv";
        return sign + format(msv, whole, separator) + matcher.group(3) + suffix;
    }

    /** Trois chiffres utiles a peu pres ; un entier reste un entier (« 35 » donne « 350 »). */
    private static String format(double value, boolean whole, char separator) {
        double size = Math.abs(value);
        String text;
        if (whole && size >= 1.0d && size < 1.0e9d) {
            text = Long.toString(Math.round(value));
        } else if (size == 0.0d) {
            text = "0";
        } else if (size >= 1.0e9d || size < 0.01d) {
            text = String.format(Locale.ROOT, "%.2e", value);
        } else if (size >= 100.0d) {
            text = Long.toString(Math.round(value));
        } else if (size >= 10.0d) {
            text = String.format(Locale.ROOT, "%.1f", value);
        } else {
            text = String.format(Locale.ROOT, "%.2f", value);
        }
        return separator == ',' ? text.replace('.', ',') : text;
    }
}
