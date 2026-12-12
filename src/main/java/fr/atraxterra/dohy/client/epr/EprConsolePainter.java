package fr.atraxterra.dohy.client.epr;

import fr.atraxterra.dohy.nuclear.epr.EprConsoleState;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
import fr.atraxterra.dohy.nuclear.epr.EprRods;
import java.util.Locale;

/**
 * Ce que montrent les ecrans d'un pupitre, point par point : le grand ecran (la carte du coeur,
 * assemblage par assemblage, les grappes, la puissance, l'alarme) et les six petits (leur mesure, en
 * grand). Huit points par pixel de modele ; les textes sont ecrits avec une police de 5 x 7 points,
 * dessinee ici. Rien de Minecraft : le dessin se fait sur une toile ({@link Canvas}).
 *
 * <p>L'image : le grand ecran en haut (272 x 200), les six petits dessous, en deux colonnes de trois
 * (136 x 64 chacun) ; son dernier point est blanc, pour les voyants que le rendu allume par-dessus.
 * Rien ne s'y dessine hors de l'image : chaque texte s'arrete a sa limite.
 */
final class EprConsolePainter {

    /** La toile : un rectangle plein, d'une couleur (ARGB). */
    interface Canvas {
        void fill(int x, int y, int width, int height, int color);
    }

    static final int WIDTH = 272;
    static final int HEIGHT = 396;
    static final int BIG_W = 272;
    static final int BIG_H = 200;
    static final int SMALL_W = 136;
    static final int SMALL_H = 64;
    static final int SMALL_Y = 202;
    /** Un point blanc, pour les voyants. */
    static final int WHITE_X = WIDTH - 1;
    static final int WHITE_Y = HEIGHT - 1;

    /** Rouge, jaune, vert, bleu, violet : les cinq groupes de grappes. */
    static final int[] GROUP_COLORS = {0xFFE5484D, 0xFFF2D04B, 0xFF57D47A, 0xFF4AA3FF, 0xFFB57BFF};

    private static final int MAP_PITCH = 9;
    private static final int MAP_X = (BIG_W - EprRods.SIDE * MAP_PITCH) / 2;
    private static final int MAP_Y = 24;

    /** Par etat des ecrans : le fond, un cadre, le texte, l'accent. */
    private static final int[][] PALETTE = {
        {0xFF06080A, 0xFF0D1217, 0xFF1A222B, 0xFF1A222B},
        {0xFF08121A, 0xFF1B3144, 0xFFB7CADB, 0xFFF2B134},
        {0xFF06141C, 0xFF12404F, 0xFFD6F6FF, 0xFF46E07A},
        {0xFF1A0707, 0xFF5A1712, 0xFFFFD2C4, 0xFFEF4B3C},
    };
    private static final int WHITE = 0xFFFFFFFF;

    private static final String GLYPH_ORDER = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ.,%-+/:'";
    private static final long[] GLYPHS = {
        0x3A33AE62EL, 0x3884210C4L, 0x7C444422EL, 0x3A304111FL, 0x211F4A988L,
        0x3A3083C3FL, 0x3A317844CL, 0x08422221FL, 0x3A317462EL, 0x1910F462EL,
        0x4631FC62EL, 0x3E317C62FL, 0x3A210862EL, 0x1D318C527L, 0x7C217843FL,
        0x04217843FL, 0x7A31E862EL, 0x4631FC631L, 0x38842108EL, 0x19284211CL,
        0x452519531L, 0x7C2108421L, 0x4631AD771L, 0x4639ACE31L, 0x3A318C62EL,
        0x04217C62FL, 0x59358C62EL, 0x45257C62FL, 0x3E107043EL, 0x10842109FL,
        0x3A318C631L, 0x11518C631L, 0x2AB5AC631L, 0x462A22A31L, 0x108454631L,
        0x7C222221FL, 0x18C000000L, 0x088600000L, 0x632222263L, 0x0000F8000L,
        0x0084F9080L, 0x002222200L, 0x00C6018C0L, 0x000000886L,
    };

    private EprConsolePainter() {
    }

    /** L'echelle de puissance : rien, la moitie, la nominale, 125 %, 150 %. */
    private static final double[] POWER_AT = {0.0d, 0.5d, 1.0d, 1.25d, 1.5d};
    private static final int[] POWER_COLORS = {0xFF16222E, 0xFF1F7A9C, 0xFFB8F4FF, 0xFFFFB24A, 0xFFE5484D};

    /** Du bleu sombre (rien) au bleu clair (la nominale), puis a l'orange (125 %) et au rouge (150 %). */
    static int powerColor(double ratio) {
        double r = Math.max(0.0d, Math.min(1.5d, ratio));
        int i = 0;
        while (i < POWER_AT.length - 2 && r > POWER_AT[i + 1]) {
            i++;
        }
        double f = (r - POWER_AT[i]) / (POWER_AT[i + 1] - POWER_AT[i]);
        int out = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = POWER_COLORS[i] >> shift & 0xFF;
            int b = POWER_COLORS[i + 1] >> shift & 0xFF;
            out |= (int) Math.round(a + (b - a) * f) << shift;
        }
        return out;
    }

    /** Peint toute l'image, pour un etat du pupitre et un etat de ses ecrans (0 eteint a 3 alarme). */
    static void paint(Canvas image, EprConsoleState state, int etat) {
        int[] colors = PALETTE[Math.max(0, Math.min(PALETTE.length - 1, etat))];
        image.fill(0, 0, WIDTH, HEIGHT, colors[0]);
        big(image, state, colors, etat == 3);
        for (int screen = 0; screen < EprConsoleState.SCREENS; screen++) {
            small(image, state, screen, colors);
        }
        image.fill(WHITE_X, WHITE_Y, 1, 1, WHITE);
    }

    // -- Le grand ecran ------------------------------------------------------------------------------

    private static String head(EprConsoleState state) {
        // quatorze lettres au plus : la puissance s'ecrit a droite
        if (state.flag(EprConsoleState.FLAG_DAMAGED)) {
            return "COEUR ABIME";
        }
        return switch (state.mode()) {
            case AU -> "ARRET URGENCE";
            case MARCHE -> state.manual() ? "MARCHE MANU." : state.stopBank() > 0.0d ? "DEMARRAGE" : "EN MARCHE";
            default -> state.stopBank() < 1.0d || state.pilotBank() < 1.0d ? "MISE A L'ARRET" : "A L'ARRET";
        };
    }

    private static String alarm(EprConsoleState state) {
        if (state.mode() == EprCore.Mode.AU) {
            return state.trip().label.toUpperCase(Locale.ROOT);
        }
        if (state.flag(EprConsoleState.FLAG_BORON)) {
            return "BORE INSUFFISANT";
        }
        if (state.flag(EprConsoleState.FLAG_SKEWED) && state.mode() == EprCore.Mode.MARCHE) {
            return "GRAPPES DESALIGNEES";
        }
        return "";
    }

    private static void big(Canvas image, EprConsoleState state, int[] colors, boolean alert) {
        int frame = colors[1];
        int ink = colors[2];
        int accent = colors[3];
        // l'en-tete : l'etat a gauche, la puissance a droite
        String power = String.format(Locale.ROOT, "%.1f %%", state.total() / 10.0d);
        text(image, BIG_W - 6 - width(power, 2), 5, power, WHITE, 2, BIG_W);
        text(image, 6, 5, head(state), accent, 2, BIG_W - 14 - width(power, 2));
        // la carte du coeur
        for (int index = 0; index < EprCore.CORE; index++) {
            int x = MAP_X + EprRods.column(index) * MAP_PITCH;
            int y = MAP_Y + EprRods.row(index) * MAP_PITCH;
            boolean loaded = state.fuelType(index) >= 0;
            image.fill(x, y, MAP_PITCH - 1, MAP_PITCH - 1, loaded
                    ? powerColor(state.power(index) / EprCore.P_ASSEMBLY) : frame);
            int rod = EprRods.rodAt(index);
            if (rod >= 0) {
                // la grappe : une barre qui descend du haut, a la couleur de son groupe
                int fill = (int) Math.round(state.rod(rod) * (MAP_PITCH - 3));
                image.fill(x + 1, y + 1, 3, MAP_PITCH - 3, 0xFF0B0D10);
                if (fill > 0) {
                    image.fill(x + 1, y + 1, 3, fill, GROUP_COLORS[state.group(rod)]);
                }
            }
        }
        // a gauche : le bore, le xenon, le combustible, le plus charge
        int y = MAP_Y + 2;
        y = pair(image, 4, y, "BORE", state.boron() + "", ink, accent);
        y = pair(image, 4, y, "XENON", "-" + state.xenon(), ink, accent);
        y = pair(image, 4, y, "COMB.", state.fuelTemperature() + " C", ink, accent);
        y = pair(image, 4, y, "MAX", state.hottest() + "", ink, accent);
        pair(image, 4, y, "MARGE", state.margin() + "", ink, accent);
        // a droite : les deux familles de grappes, leur insertion
        int gx = MAP_X + EprRods.SIDE * MAP_PITCH + 8;
        gauge(image, gx, MAP_Y + 2, state.stopBank(), "AR", frame, GROUP_COLORS[EprRods.ROUGE], ink);
        gauge(image, gx + 20, MAP_Y + 2, state.pilotBank(), "PI", frame, GROUP_COLORS[EprRods.BLEU],
                ink);
        text(image, gx, MAP_Y + 118, state.manual() ? "MANU" : "AUTO", accent, 1, BIG_W);
        text(image, gx, MAP_Y + 128, state.manual() ? state.boronTarget() + "" : state.setpoint() + " %", ink, 1,
                BIG_W);
        // l'alarme, en bas
        String alarm = alarm(state);
        if (!alarm.isEmpty()) {
            image.fill(0, BIG_H - 12, BIG_W, 12, alert ? 0xFF7E170F : frame);
            text(image, 6, BIG_H - 10, alarm, WHITE, 1, BIG_W - 6);
        }
    }

    /** Un nom et sa valeur, l'un sous l'autre ; rend la ligne suivante. */
    private static int pair(Canvas image, int x, int y, String label, String value, int ink, int accent) {
        text(image, x, y, label, accent, 1, MAP_X - 2);
        text(image, x, y + 9, value, ink, 1, MAP_X - 2);
        return y + 23;
    }

    /** Une jauge debout : l'insertion d'une famille de grappes, du haut vers le bas. */
    private static void gauge(Canvas image, int x, int y, double fill, String label, int frame, int color,
                              int ink) {
        int height = 96;
        image.fill(x, y, 12, height, frame);
        int filled = (int) Math.round(Math.max(0.0d, Math.min(1.0d, fill)) * (height - 2));
        if (filled > 0) {
            image.fill(x + 1, y + 1, 10, filled, color);
        }
        text(image, x, y + height + 4, label, ink, 1, BIG_W);
    }

    // -- Les petits ecrans ---------------------------------------------------------------------------

    private static void small(Canvas image, EprConsoleState state, int screen, int[] colors) {
        int x0 = (screen / 3) * SMALL_W;
        int y0 = SMALL_Y + (screen % 3) * SMALL_H;
        int kind = state.screenKind(screen);
        text(image, x0 + SMALL_W - 10, y0 + 5, String.valueOf(screen + 1), colors[1], 1, x0 + SMALL_W);
        if (kind == EprConsoleState.KIND_OFF) {
            return;
        }
        text(image, x0 + 5, y0 + 5, EprConsoleState.kindLabel(kind), colors[3], 1, x0 + SMALL_W - 12);
        String value = state.readout(screen);
        int cut = value.lastIndexOf(' ');
        String unit = cut > 0 && !Character.isDigit(value.charAt(value.length() - 1)) ? value.substring(cut + 1) : "";
        String number = unit.isEmpty() ? value : value.substring(0, cut);
        int scale = width(number, 3) <= SMALL_W - 10 ? 3 : 2;
        text(image, x0 + 5, y0 + 19, number, WHITE, scale, x0 + SMALL_W - 2);
        text(image, x0 + SMALL_W - 5 - width(unit, 1), y0 + 33, unit, colors[2], 1, x0 + SMALL_W);
        if (kind == EprConsoleState.KIND_POWER) {
            // la courbe de puissance du coeur, la plus recente a droite
            for (int i = 0; i < SMALL_W - 10 && i < EprConsoleState.HISTORY; i++) {
                int h = Math.min(14, state.history(i) * 14 / 1100);
                if (h > 0) {
                    image.fill(x0 + SMALL_W - 6 - i, y0 + SMALL_H - 4 - h, 1, h, colors[3]);
                }
            }
        } else {
            image.fill(x0 + 5, y0 + SMALL_H - 6, SMALL_W - 10, 1, colors[1]);
        }
    }

    // -- La police -----------------------------------------------------------------------------------

    static int width(String text, int scale) {
        return text.isEmpty() ? 0 : (text.length() * 6 - 1) * scale;
    }

    /** Ecrit un texte (majuscules, chiffres, quelques signes), sans depasser {@code limit}. */
    private static void text(Canvas image, int x, int y, String text, int color, int scale, int limit) {
        int at = x;
        for (int i = 0; i < text.length(); i++) {
            if (at + 5 * scale > limit) {
                return;
            }
            int glyph = GLYPH_ORDER.indexOf(Character.toUpperCase(text.charAt(i)));
            if (glyph >= 0) {
                long bits = GLYPHS[glyph];
                for (int row = 0; row < 7; row++) {
                    for (int column = 0; column < 5; column++) {
                        if ((bits >> (row * 5 + column) & 1L) != 0L) {
                            image.fill(at + column * scale, y + row * scale, scale, scale, color);
                        }
                    }
                }
            }
            at += 6 * scale;
        }
    }
}
