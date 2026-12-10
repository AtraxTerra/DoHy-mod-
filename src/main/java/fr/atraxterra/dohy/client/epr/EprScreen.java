package fr.atraxterra.dohy.client.epr;

import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiContainerScreen;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.nuclear.epr.EprBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
import fr.atraxterra.dohy.nuclear.epr.EprFuel;
import fr.atraxterra.dohy.nuclear.epr.EprMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;

/**
 * La salle de commande de l'EPR, en deux onglets.
 *
 * <ul>
 *   <li>Conduite : la carte du coeur (241 assemblages, colores selon leur epuisement, qui luisent en
 *       bleu quand le reacteur tourne), la puissance et sa consigne, les boutons de conduite, le
 *       primaire, les grappes, le bore et le xenon.</li>
 *   <li>Surete : les quatre trains de sauvegarde (leur bache ASG, leur injection, isoler ou remettre en
 *       service), l'enceinte (la bache IRWST, l'eau du primaire, les soupapes, le rayonnement a la porte)
 *       et l'accident grave, stade par stade.</li>
 * </ul>
 * Les generateurs de vapeur restent en bas a droite dans les deux.
 */
public final class EprScreen extends UiContainerScreen<EprMenu> {

    public static final int WIDTH = 320;
    public static final int HEIGHT = 250;

    /** Les rangees du coeur de l'EPR : 241 assemblages en 17 rangees, comme le vrai. */
    static final int[] ROWS = {7, 11, 13, 15, 15, 17, 17, 17, 17, 17, 17, 17, 15, 15, 13, 11, 7};
    private static final int MAP_X = 16;
    private static final int MAP_Y = 43;
    private static final int PITCH = 6;
    private static final int CELL = 5;

    private static final int MID_X = 140;
    private static final int RIGHT_X = 226;
    private static final int CYAN = 0xFF3FD8EC;
    private static final int ORANGE = 0xFFFF9A3C;
    private static final int RED = 0xFFE5484D;

    private record Button(int id, int x, int y, int w, int h) {
        boolean over(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private static final Button MINUS_10 = new Button(EprMenu.BUTTON_MINUS_10, MID_X, 86, 18, 11);
    private static final Button MINUS_1 = new Button(EprMenu.BUTTON_MINUS_1, MID_X + 20, 86, 18, 11);
    private static final Button PLUS_1 = new Button(EprMenu.BUTTON_PLUS_1, MID_X + 40, 86, 18, 11);
    private static final Button PLUS_10 = new Button(EprMenu.BUTTON_PLUS_10, MID_X + 60, 86, 18, 11);
    private static final Button TOGGLE = new Button(EprMenu.BUTTON_TOGGLE, MID_X, 102, 78, 16);
    private static final Button SCRAM = new Button(EprMenu.BUTTON_SCRAM, MID_X, 121, 78, 18);
    private static final Button UNLOAD = new Button(EprMenu.BUTTON_UNLOAD, MID_X, 142, 78, 11);
    private static final Button[] BUTTONS = {MINUS_10, MINUS_1, PLUS_1, PLUS_10, TOGGLE, SCRAM, UNLOAD};

    /** Les onglets, apres le titre. */
    private static final Button TAB_DRIVE = new Button(-1, 142, 13, 38, 11);
    private static final Button TAB_SAFETY = new Button(-2, 183, 13, 32, 11);
    /** Les quatre trains : une colonne chacun. */
    private static final int TRAIN_X = 14;
    private static final int TRAIN_PITCH = 30;
    private static final Button[] TRAIN_BUTTONS = {
        new Button(EprMenu.BUTTON_TRAIN_1, TRAIN_X, 121, 26, 11),
        new Button(EprMenu.BUTTON_TRAIN_2, TRAIN_X + TRAIN_PITCH, 121, 26, 11),
        new Button(EprMenu.BUTTON_TRAIN_3, TRAIN_X + 2 * TRAIN_PITCH, 121, 26, 11),
        new Button(EprMenu.BUTTON_TRAIN_4, TRAIN_X + 3 * TRAIN_PITCH, 121, 26, 11)};
    private static final String[] STAGES = {"FUSION EN CUVE", "RECUPERATEUR NOYE", "RECUPERATEUR A SEC",
        "RADIER PERCE"};
    /** Pourquoi le demarrage vient d'etre refuse ({@code EprMenu.REFUSED_*}). */
    private static final String[] REFUSALS = {"", "COEUR FONDU", "COEUR ENDOMMAGE", "PRIMAIRE A REMPLIR",
        "DEUX TRAINS REQUIS", "CUVE VIDE"};

    /** Le dernier onglet ouvert, retrouve a la prochaine ouverture. */
    private static boolean remembered;
    private boolean safety = remembered;

    public EprScreen(EprMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    /** L'onglet de surete (vrai) ou de conduite. */
    public void showSafety(boolean on) {
        safety = on;
        remembered = on;
    }

    public boolean showsSafety() {
        return safety;
    }

    private EprCore.Melt melt() {
        int m = menu.get(EprMenu.MELT);
        return EprCore.Melt.values()[Math.max(0, Math.min(EprCore.Melt.values().length - 1, m))];
    }

    private int trainsOn() {
        return Integer.bitCount(menu.get(EprMenu.SAFETY) & 0xF);
    }

    private static boolean blink() {
        return (System.currentTimeMillis() / 500L) % 2L == 0L;
    }

    private EprCore.Mode mode() {
        int m = menu.get(EprMenu.MODE);
        return EprCore.Mode.values()[Math.max(0, Math.min(EprCore.Mode.values().length - 1, m))];
    }

    private EprCore.Trip trip() {
        int t = menu.get(EprMenu.TRIP);
        return EprCore.Trip.values()[Math.max(0, Math.min(EprCore.Trip.values().length - 1, t))];
    }

    private boolean flag(int bit) {
        return (menu.get(EprMenu.FLAGS) & bit) != 0;
    }

    private static String f1(double v) {
        return String.format(Locale.FRANCE, "%.1f", v);
    }

    private static String f0(double v) {
        return String.format(Locale.FRANCE, "%.0f", v);
    }

    /** Un grand nombre, milliers separes d'une espace. */
    private static String big(long v) {
        String digits = Long.toString(Math.abs(v));
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                out.append(' ');
            }
            out.append(digits.charAt(i));
        }
        return (v < 0 ? "-" : "") + out;
    }

    // -- Le fond -----------------------------------------------------------------------------------

    @Override
    protected void drawPanel(UiGraphics g, int mouseX, int mouseY) {
        g.panel(0, 0, WIDTH, HEIGHT);
        title(g, "REACTEUR EPR", 14, 12, 14, 126, Ui.RED, Ui.RED_SHADE);
        tabs(g, mouseX, mouseY);
        badge(g);
        for (int index = 0; index < 3; index++) {
            frame(g, menu.slots.get(index), false);
        }
        playerFrames(g, 3);
        g.text(Ui.PIXEL, "NEUF", EprMenu.FUEL_X - 1, EprMenu.FUEL_Y - 9, 4.0f, Ui.MUTED);
        g.text(Ui.PIXEL, "BORE", EprMenu.BORON_X - 1, EprMenu.FUEL_Y - 9, 4.0f, Ui.MUTED);
        g.text(Ui.PIXEL, "SORTI", EprMenu.SPENT_X - 1, EprMenu.FUEL_Y - 9, 4.0f, Ui.MUTED);

        if (safety) {
            g.section(12, 32, "section_upgrade", "TRAINS", 120);
            trains(g, mouseX, mouseY);
            g.section(MID_X, 32, "section_resources", "ENCEINTE", 80);
            containment(g);
            g.section(RIGHT_X, 32, "section_melt", "ACCIDENT", 84);
            accident(g);
        } else {
            g.section(12, 32, "section_resources", "COEUR", 120);
            coreMap(g);
            g.section(MID_X, 32, "section_fuel", "PUISSANCE", 80);
            power(g, mouseX, mouseY);
            g.section(RIGHT_X, 32, "section_craft", "PRIMAIRE", 84);
            primary(g);
        }
        steam(g);
        int refused = menu.get(EprMenu.REFUSAL);
        if (refused > 0 && refused < REFUSALS.length) {
            g.text(Ui.PIXEL, g.fit(Ui.PIXEL, "REFUS : " + REFUSALS[refused], 4.0f, 104), MID_X, 156, 4.0f, ORANGE);
        }
    }

    /** Les deux onglets ; celui de la surete rougit quand elle demande l'attention. */
    private void tabs(UiGraphics g, int mouseX, int mouseY) {
        tab(g, TAB_DRIVE, "CONDUITE", !safety, Ui.MUTED, mouseX, mouseY);
        int alert = safetyAlert();
        int color = alert == 2 ? (blink() ? RED : Ui.WHITE) : alert == 1 ? ORANGE : Ui.MUTED;
        tab(g, TAB_SAFETY, "SURETE", safety, color, mouseX, mouseY);
    }

    private static void tab(UiGraphics g, Button b, String label, boolean active, int color, int mouseX,
                            int mouseY) {
        int face = active ? 0xFF4A4955 : 0xFF2B2A33;
        g.button(b.x(), b.y(), b.w(), b.h(), face, 0xFF17161B, !active && b.over(mouseX, mouseY));
        if (active) {
            g.rect(b.x() + 3, b.y() + b.h() - 3, b.w() - 6, 1, Ui.RED);
        }
        g.centered(Ui.PIXEL, label, b.x() + b.w() / 2.0f, b.y() + 3.0f, 4.0f,
                active && color == Ui.MUTED ? Ui.WHITE : color);
    }

    /** 2 : le coeur est abime ; 1 : les secours travaillent ou trop de trains sont isoles ; 0 : rien. */
    private int safetyAlert() {
        if (melt() != EprCore.Melt.NONE || menu.get(EprMenu.DAMAGE) > 0) {
            return 2;
        }
        int bits = menu.get(EprMenu.SAFETY);
        boolean busy = (bits & (EprMenu.SAFETY_INJECTING | EprMenu.SAFETY_RELIEF | 0xF0)) != 0;
        return busy || trainsOn() < EprBlockEntity.TRAINS_TO_START ? 1 : 0;
    }

    private void badge(UiGraphics g) {
        EprCore.Mode mode = mode();
        EprCore.Melt melt = melt();
        String text;
        int color;
        if (melt != EprCore.Melt.NONE) {
            text = "FUSION DU COEUR";
            color = RED;
        } else if (mode == EprCore.Mode.AU) {
            text = "ARRET D'URGENCE";
            color = RED;
        } else if (mode == EprCore.Mode.MARCHE) {
            text = flag(EprMenu.FLAG_MANUAL) ? "MARCHE MANUELLE"
                    : menu.get(EprMenu.STOP) > 0 ? "DEMARRAGE" : "EN MARCHE";
            color = Ui.GREEN;
        } else {
            text = menu.get(EprMenu.STOP) < 1000 || menu.get(EprMenu.PILOT) < 1000 ? "ARRET EN COURS" : "A L'ARRET";
            color = Ui.MUTED;
        }
        float w = g.width(Ui.PIXEL, text, 5.0f) + 10;
        int fill = color == RED ? 0xFF3A1412 : mode == EprCore.Mode.MARCHE ? 0xFF10301B : 0xFF26262C;
        g.paint().framed(WIDTH - 14 - w, 12, w, 12, 3.0f, fill, color, 1);
        g.centered(Ui.PIXEL, text, WIDTH - 14 - w / 2.0f, 15, 5.0f, color);
        String alarm = null;
        boolean red = mode == EprCore.Mode.AU;
        boolean relief = (menu.get(EprMenu.SAFETY) & EprMenu.SAFETY_RELIEF) != 0;
        if (melt != EprCore.Melt.NONE) {
            alarm = STAGES[melt.ordinal() - 1];
            red = true;
        } else if (menu.get(EprMenu.DAMAGE) > 0) {
            alarm = menu.get(EprMenu.INVENTORY) < 350 ? "COEUR DECOUVERT" : "COEUR ENDOMMAGE";
            red = true;
        } else if (mode == EprCore.Mode.AU) {
            alarm = trip().label.toUpperCase(Locale.ROOT);
        } else if (flag(EprMenu.FLAG_BORON)) {
            alarm = "BORE INSUFFISANT";
        } else if (flag(EprMenu.FLAG_SKEWED) && mode == EprCore.Mode.MARCHE) {
            alarm = "GRAPPES DESALIGNEES";
        } else if (relief) {
            alarm = "SOUPAPES DU PRESSURISEUR";
        } else if (menu.get(EprMenu.VENTED) > 0) {
            alarm = "SOUPAPES DES GV OUVERTES";
        } else if (menu.get(EprMenu.SG_LEVEL) < 300 && menu.get(EprMenu.LOADED) > 0) {
            alarm = "NIVEAU BAS DES GV";
        } else if (trainsOn() < EprBlockEntity.TRAINS_TO_START) {
            alarm = "MOINS DE DEUX TRAINS";
        }
        if (alarm != null) {
            g.right(Ui.PIXEL, g.fit(Ui.PIXEL, alarm, 4.0f, 150), WIDTH - 14, 26, 4.0f, red ? RED : ORANGE);
        }
    }

    /** La carte du coeur : 241 cases, la couleur dit l'epuisement ; elle luit quand le reacteur tourne. */
    private void coreMap(UiGraphics g) {
        Paint p = g.paint();
        int size = ROWS.length * PITCH;
        p.framed(MAP_X - 4, MAP_Y - 4, size + 7, size + 7, 4.0f, 0xFF101418, 0xFF3D4A57, 1);
        float power = Math.max(0.0f, Math.min(1.2f, menu.get(EprMenu.POWER) / 1000.0f));
        if (power > 0.01f) {
            p.glow(MAP_X + size / 2.0f, MAP_Y + size / 2.0f, 70.0f, Paint.alpha(CYAN, 0.12f + 0.25f * power));
        }
        int index = 0;
        for (int row = 0; row < ROWS.length; row++) {
            int offset = (17 - ROWS[row]) / 2;
            for (int col = 0; col < ROWS[row]; col++) {
                int x = MAP_X + (offset + col) * PITCH;
                int y = MAP_Y + row * PITCH;
                int type = menu.mapType(index);
                int color = type < 0 ? 0xFF22262B : burnupColor(menu.mapBurnup(index));
                g.rect(x, y, CELL, CELL, color);
                if (type >= 0 && EprFuel.byOrdinal(type) != null && EprFuel.byOrdinal(type).plutonium) {
                    g.rect(x + CELL - 2, y, 2, 2, 0xFFB57BFF);
                }
                index++;
            }
        }
        int loaded = menu.get(EprMenu.LOADED);
        g.text(Ui.PIXEL, loaded + "/" + EprCore.CORE + "  USURE " + f0(menu.get(EprMenu.BURNUP) / 10.0d) + " %"
                + (menu.get(EprMenu.SPENT) > 0 ? "  " + menu.get(EprMenu.SPENT) + " EPUISE(S)" : ""),
                MAP_X - 4, MAP_Y + size + 5, 3.5f, Ui.MUTED);
    }

    /** Du neuf (bleu clair) a l'epuise (brun), en passant par le vert, le jaune et l'orange. */
    static int burnupColor(int level) {
        int[] stops = {0xFF7FD8FF, 0xFF57D47A, 0xFFF2D04B, 0xFFFF8A3C, 0xFF8A6A5A};
        if (level >= 15) {
            return stops[4];
        }
        float t = level / 14.0f * 3.0f;
        int i = Math.min(2, (int) t);
        return Paint.mix(stops[i], stops[i + 1], t - i);
    }

    private void power(UiGraphics g, int mouseX, int mouseY) {
        double power = menu.get(EprMenu.POWER) / 10.0d;
        g.text(Ui.TITLE, f1(power) + " %", MID_X, 44, 13.0f, Ui.WHITE);
        g.text(Ui.PIXEL, big(menu.get(EprMenu.HEAT) * 100L) + " TU/T", MID_X, 60, 4.0f, Ui.MUTED);
        Paint p = g.paint();
        int barW = 78;
        p.round(MID_X, 67, barW, 6, 2.0f, 0xFF2E2D34);
        float fill = (float) Math.min(1.1d, power / 100.0d) / 1.1f;
        p.round(MID_X, 67, Math.max(2.0f, barW * fill), 6, 2.0f, power > 105.0d ? RED : CYAN);
        float set = menu.get(EprMenu.SETPOINT) / 110.0f;
        g.rect(MID_X + Math.round(barW * set), 65, 1, 10, Ui.WHITE);
        if (flag(EprMenu.FLAG_MANUAL)) {
            // le pupitre a pris la main : la consigne attend le retour en automatique
            g.text(Ui.PIXEL, "MANUEL : AU PUPITRE", MID_X, 78, 4.0f, ORANGE);
        } else {
            g.text(Ui.PIXEL, "CONSIGNE " + menu.get(EprMenu.SETPOINT) + " %", MID_X, 78, 4.0f, Ui.TEXT);
        }
        if (!flag(EprMenu.FLAG_MANUAL) && menu.get(EprMenu.CEILING) < menu.get(EprMenu.SETPOINT)) {
            g.right(Ui.PIXEL, "MAX " + menu.get(EprMenu.CEILING) + " %", MID_X + 78, 78, 4.0f, ORANGE);
        }
        button(g, MINUS_10, "-10", 0xFF4A4955, 0xFF2B2A33, mouseX, mouseY);
        button(g, MINUS_1, "-1", 0xFF4A4955, 0xFF2B2A33, mouseX, mouseY);
        button(g, PLUS_1, "+1", 0xFF4A4955, 0xFF2B2A33, mouseX, mouseY);
        button(g, PLUS_10, "+10", 0xFF4A4955, 0xFF2B2A33, mouseX, mouseY);
        EprCore.Mode mode = mode();
        String toggle = switch (mode) {
            case MARCHE -> "ARRETER";
            case AU -> "REARMER";
            default -> "DEMARRER";
        };
        int face = mode == EprCore.Mode.MARCHE ? 0xFF6B6A75 : Ui.GREEN_DARK;
        button(g, TOGGLE, toggle, face, 0xFF22212A, mouseX, mouseY);
        button(g, SCRAM, "ARRET D'URGENCE", 0xFFC92C1B, 0xFF7E170F, mouseX, mouseY);
        if (flag(EprMenu.FLAG_REFUEL) && menu.get(EprMenu.LOADED) > 0) {
            button(g, UNLOAD, flag(EprMenu.FLAG_UNLOAD) ? "DECHARGEMENT..." : "VIDER LA CUVE", 0xFF2A8FB8,
                    0xFF175A78, mouseX, mouseY);
        } else if (flag(EprMenu.FLAG_REFUEL)) {
            g.centered(Ui.PIXEL, "CUVE OUVERTE", MID_X + 39, 145, 4.0f, CYAN);
        }
    }

    private void button(UiGraphics g, Button b, String label, int face, int shade, int mouseX, int mouseY) {
        g.button(b.x(), b.y(), b.w(), b.h(), face, shade, b.over(mouseX, mouseY));
        float size = b.h() >= 16 ? 5.0f : 4.0f;
        g.centered(Ui.PIXEL, label, b.x() + b.w() / 2.0f, b.y() + (b.h() - size) / 2.0f, size, Ui.WHITE);
    }

    private void primary(UiGraphics g) {
        int y = 44;
        row(g, "T MOYENNE", f1(menu.get(EprMenu.T_AVG) / 10.0d) + " C", y, Ui.TEXT);
        row(g, "CHAUDE", f1(menu.get(EprMenu.T_HOT) / 10.0d) + " C", y + 8, ORANGE);
        row(g, "FROIDE", f1(menu.get(EprMenu.T_COLD) / 10.0d) + " C", y + 16, CYAN);
        double bar = menu.get(EprMenu.PRESSURE) / 10.0d;
        row(g, "PRESSION", f1(bar) + " BAR", y + 24, bar > 160 || bar < 140 ? ORANGE : Ui.TEXT);
        row(g, "COMBUSTIBLE", menu.get(EprMenu.T_FUEL) + " C", y + 32, Ui.TEXT);

        g.section(RIGHT_X, y + 44, "section_resources", "CONDUITE", 84);
        int ry = y + 56;
        // les grappes : deux jauges, l'insertion
        g.gauge(RIGHT_X, ry, 7, 38, menu.get(EprMenu.STOP) / 1000.0f, RED);
        g.gauge(RIGHT_X + 10, ry, 7, 38, menu.get(EprMenu.PILOT) / 1000.0f, 0xFFF2D04B);
        g.text(Ui.PIXEL, "AR", RIGHT_X, ry + 40, 3.5f, Ui.MUTED);
        g.text(Ui.PIXEL, "PI", RIGHT_X + 10, ry + 40, 3.5f, Ui.MUTED);
        int tx = RIGHT_X + 22;
        g.text(Ui.PIXEL, "BORE " + menu.get(EprMenu.BORON) + " PPM", tx, ry, 4.0f, Ui.TEXT);
        g.text(Ui.PIXEL, "RESERVE " + menu.get(EprMenu.RESERVE), tx, ry + 7, 4.0f, Ui.MUTED);
        g.text(Ui.PIXEL, "XENON -" + menu.get(EprMenu.XENON) + " PCM", tx, ry + 14, 4.0f, Ui.TEXT);
        int rho = menu.get(EprMenu.RHO);
        g.text(Ui.PIXEL, "RHO " + (rho > 0 ? "+" : "") + rho + " PCM", tx, ry + 21, 4.0f,
                rho > 300 ? ORANGE : Ui.TEXT);
        int period = menu.get(EprMenu.PERIOD);
        g.text(Ui.PIXEL, period < 0 ? "PERIODE STABLE" : "PERIODE " + f0(period / 10.0d) + " S", tx, ry + 28, 4.0f,
                period >= 0 && period < 200 ? RED : Ui.MUTED);
        g.text(Ui.PIXEL, "RESIDUELLE " + big(menu.get(EprMenu.DECAY) * 10L), tx, ry + 35, 4.0f, Ui.MUTED);
    }

    private static void row(UiGraphics g, String label, String value, int y, int color) {
        g.text(Ui.PIXEL, label, RIGHT_X, y, 4.0f, Ui.MUTED);
        g.right(Ui.PIXEL, value, RIGHT_X + 84, y, 4.0f, color);
    }

    /** Les generateurs de vapeur, a droite de l'inventaire : le niveau, la vapeur, les soupapes. */
    private void steam(UiGraphics g) {
        int x = 252;
        int y = 158;
        g.text(Ui.PIXEL, "VAPEUR", x, y, 4.5f, Ui.WHITE);
        float level = menu.get(EprMenu.SG_LEVEL) / 1000.0f;
        g.gauge(x, y + 8, 8, 56, level, level < 0.3f ? ORANGE : CYAN);
        g.text(Ui.PIXEL, "EAU", x, y + 66, 3.5f, Ui.MUTED);
        int tx = x + 12;
        g.text(Ui.PIXEL, f0(level * 100.0f) + " %", tx, y + 8, 4.0f, Ui.TEXT);
        // l'eau et la vapeur arrivent a l'echelle d'avant le rendement (des entiers courts) : fois YIELD
        g.text(Ui.PIXEL, big((long) menu.unsigned(EprMenu.STEAM_RATE) * EprBlockEntity.YIELD), tx, y + 18, 4.0f,
                Ui.TEXT);
        g.text(Ui.PIXEL, "MB/T", tx, y + 24, 3.5f, Ui.MUTED);
        g.text(Ui.PIXEL, big(menu.get(EprMenu.STEAM_TANK) * 1000L * EprBlockEntity.YIELD), tx, y + 34, 4.0f,
                Ui.TEXT);
        g.text(Ui.PIXEL, "EN CUVE", tx, y + 40, 3.5f, Ui.MUTED);
        if (menu.get(EprMenu.VENTED) > 0) {
            g.text(Ui.PIXEL, "SOUPAPES", tx, y + 50, 4.0f, ORANGE);
        }
    }

    // -- La surete ---------------------------------------------------------------------------------

    /** Les quatre trains : la bache ASG, ce qui coule (ASG, injection), le bouton pour isoler. */
    private void trains(UiGraphics g, int mouseX, int mouseY) {
        int bits = menu.get(EprMenu.SAFETY);
        boolean injecting = (bits & EprMenu.SAFETY_INJECTING) != 0;
        for (int i = 0; i < EprBlockEntity.TRAINS; i++) {
            int x = TRAIN_X + i * TRAIN_PITCH;
            boolean on = (bits & (1 << i)) != 0;
            boolean pouring = (bits & (1 << (4 + i))) != 0;
            float level = menu.get(EprMenu.ASG_1 + i) / 1000.0f;
            g.centered(Ui.PIXEL, "TRAIN " + (i + 1), x + 13, 44, 3.5f, on ? Ui.WHITE : Ui.MUTED);
            g.gauge(x + 8, 52, 10, 44, level, !on ? Ui.DISABLED : level < 0.25f ? ORANGE : CYAN);
            g.centered(Ui.PIXEL, f0(level * 100.0f) + " %", x + 13, 99, 3.5f, on ? Ui.TEXT : Ui.MUTED);
            light(g, x + 2, 106, pouring, CYAN);
            g.text(Ui.PIXEL, "ASG", x + 9, 106, 3.5f, pouring ? CYAN : Ui.MUTED);
            light(g, x + 2, 113, on && injecting, ORANGE);
            g.text(Ui.PIXEL, "RIS", x + 9, 113, 3.5f, on && injecting ? ORANGE : Ui.MUTED);
            Button b = TRAIN_BUTTONS[i];
            button(g, b, on ? "ACTIF" : "ISOLE", on ? Ui.GREEN_DARK : 0xFF6B6A75, on ? 0xFF085A20 : 0xFF2B2A33,
                    mouseX, mouseY);
        }
        int count = trainsOn();
        g.text(Ui.PIXEL, count + " / 4 EN SERVICE", TRAIN_X, 138, 4.0f,
                count < EprBlockEntity.TRAINS_TO_START ? RED : count < 4 ? ORANGE : Ui.GREEN);
        g.text(Ui.PIXEL, "DEUX POUR DEMARRER", TRAIN_X, 145, 3.5f, Ui.MUTED);
    }

    private static void light(UiGraphics g, int x, int y, boolean on, int color) {
        g.rect(x, y, 5, 5, 0xFF0F0F12);
        g.rect(x + 1, y + 1, 3, 3, on ? color : 0xFF2E2D34);
    }

    private static void bar(UiGraphics g, int x, int y, int w, int h, float fill, int color) {
        Paint p = g.paint();
        p.round(x, y, w, h, 2.0f, 0xFF2E2D34);
        float f = Math.max(0.0f, Math.min(1.0f, fill));
        if (f > 0.0f) {
            p.round(x, y, Math.max(2.0f, w * f), h, 2.0f, color);
        }
    }

    /** L'enceinte : la bache IRWST, l'eau du primaire, l'injection, les soupapes, la porte. */
    private void containment(UiGraphics g) {
        int x = MID_X;
        float irwst = menu.get(EprMenu.IRWST) / 1000.0f;
        g.text(Ui.PIXEL, "BACHE IRWST", x, 44, 4.0f, Ui.MUTED);
        g.right(Ui.PIXEL, f0(irwst * 100.0f) + " %", x + 78, 44, 4.0f, Ui.TEXT);
        bar(g, x, 51, 78, 6, irwst, irwst < 0.25f ? ORANGE : CYAN);
        float inventory = menu.get(EprMenu.INVENTORY) / 1000.0f;
        g.text(Ui.PIXEL, "EAU PRIMAIRE", x, 63, 4.0f, Ui.MUTED);
        g.right(Ui.PIXEL, f0(inventory * 100.0f) + " %", x + 78, 63, 4.0f, Ui.TEXT);
        bar(g, x, 70, 78, 6, inventory, inventory < 0.35f ? RED : inventory < 0.9f ? ORANGE : CYAN);
        int injected = menu.get(EprMenu.INJECTED);
        g.text(Ui.PIXEL, injected > 0 ? "INJECTION " + injected + " MB/T" : "INJECTION AU REPOS", x, 83, 4.0f,
                injected > 0 ? ORANGE : Ui.MUTED);
        boolean relief = (menu.get(EprMenu.SAFETY) & EprMenu.SAFETY_RELIEF) != 0;
        g.text(Ui.PIXEL, relief ? "SOUPAPES OUVERTES" : "SOUPAPES FERMEES", x, 91, 4.0f, relief ? ORANGE : Ui.MUTED);
        int dose = menu.unsigned(EprMenu.DOSE);
        g.text(Ui.PIXEL, "A LA PORTE", x, 104, 4.0f, Ui.MUTED);
        g.text(Ui.PIXEL, big(dose), x, 111, 7.0f, dose <= 0 ? Ui.GREEN : dose < 1000 ? ORANGE : RED);
        g.text(Ui.PIXEL, "MSV/S A UN BLOC", x, 122, 3.5f, Ui.MUTED);
        boolean breached = melt() == EprCore.Melt.PERCEE;
        g.text(Ui.PIXEL, "DOUBLE ENCEINTE", x, 134, 4.0f, Ui.MUTED);
        g.text(Ui.PIXEL, breached ? "CONTOURNEE" : "ETANCHE", x, 141, 4.5f, breached ? RED : Ui.GREEN);
    }

    /** L'accident grave : les gaines, le coeur degrade, les stades, ce qu'il reste a faire. */
    private void accident(UiGraphics g) {
        int x = RIGHT_X;
        int tCore = menu.get(EprMenu.T_CORE);
        int damage = menu.get(EprMenu.DAMAGE);
        EprCore.Melt melt = melt();
        row(g, "GAINES", big(tCore) + " C", 44, tCore > 2000 ? RED : tCore > 1200 ? ORANGE : Ui.TEXT);
        row(g, "COEUR DEGRADE", f0(damage / 10.0d) + " %", 52, damage > 0 ? RED : Ui.TEXT);
        bar(g, x, 60, 84, 5, damage / 1000.0f, RED);
        for (int i = 0; i < STAGES.length; i++) {
            EprCore.Melt stage = EprCore.Melt.values()[i + 1];
            int y = 72 + i * 10;
            boolean current = melt == stage;
            boolean passed = melt.ordinal() > stage.ordinal();
            int lamp = current ? (blink() ? RED : 0xFF7A1D1A) : passed ? 0xFF5A2A28 : 0xFF2E2D34;
            g.rect(x, y, 6, 6, 0xFF0F0F12);
            g.rect(x + 1, y + 1, 4, 4, lamp);
            g.text(Ui.PIXEL, STAGES[i], x + 9, y + 1, 4.0f, current ? Ui.WHITE : passed ? Ui.MUTED : Ui.DISABLED);
        }
        String note;
        int color;
        switch (melt) {
            case NONE -> {
                if (menu.get(EprMenu.INVENTORY) < 350) {
                    note = "COEUR A NU : DE L'EAU !";
                    color = RED;
                } else if (damage > 0) {
                    note = "VIDEZ LA CUVE";
                    color = ORANGE;
                } else {
                    note = "COEUR SOUS L'EAU";
                    color = Ui.GREEN;
                }
            }
            case CUVE -> {
                double left = Math.max(0.0d, EprCore.VESSEL_SECONDS - menu.get(EprMenu.MELT_TIME));
                note = "CEDE DANS " + f0(left) + " S";
                color = RED;
            }
            case RECUPERATEUR -> {
                note = "CORIUM RETENU";
                color = ORANGE;
            }
            case A_SEC -> {
                note = "RADIER RONGE A " + f0(menu.get(EprMenu.EROSION) / 10.0d) + " %";
                color = RED;
            }
            default -> {
                note = "RADON, RETOMBEES";
                color = RED;
            }
        }
        g.text(Ui.PIXEL, g.fit(Ui.PIXEL, note, 4.5f, 84), x, 116, 4.5f, color);
        if (melt == EprCore.Melt.A_SEC) {
            bar(g, x, 125, 84, 4, menu.get(EprMenu.EROSION) / 1000.0f, RED);
        } else if (melt == EprCore.Melt.RECUPERATEUR) {
            g.text(Ui.PIXEL, "GARDEZ LA BACHE PLEINE", x, 125, 3.5f, Ui.MUTED);
        }
    }

    // -- Le premier plan ---------------------------------------------------------------------------

    @Override
    protected void drawForeground(UiGraphics g, int mouseX, int mouseY) {
        tip(g, mouseX, mouseY, TAB_DRIVE.x(), TAB_DRIVE.y(), TAB_DRIVE.w(), TAB_DRIVE.h(), List.of("Conduite",
                "Le coeur, la puissance, le primaire"));
        tip(g, mouseX, mouseY, TAB_SAFETY.x(), TAB_SAFETY.y(), TAB_SAFETY.w(), TAB_SAFETY.h(), List.of("Surete",
                "Les quatre trains de sauvegarde, l'enceinte, l'accident grave"));
        tip(g, mouseX, mouseY, 252, 166, 8, 56, List.of("Generateurs de vapeur",
                "Eau " + big(menu.get(EprMenu.WATER) * 1000L * EprBlockEntity.YIELD) + " / "
                        + big(EprBlockEntity.WATER) + " mB",
                "Arret d'urgence sous 25 %", "Les baches ASG les alimentent sous 30 %"));
        if (safety) {
            safetyTips(g, mouseX, mouseY);
            return;
        }
        int index = mapIndex(mouseX, mouseY);
        if (index >= 0) {
            int type = menu.mapType(index);
            List<String> lines = new ArrayList<>();
            lines.add("Assemblage " + (index + 1));
            if (type < 0 || EprFuel.byOrdinal(type) == null) {
                lines.add("Position vide");
            } else {
                EprFuel fuel = EprFuel.byOrdinal(type);
                lines.add("Combustible " + fuel.id.toUpperCase(Locale.ROOT) + (fuel.plutonium ? " (plutonium)" : ""));
                int level = menu.mapBurnup(index);
                lines.add(level >= 15 ? "Epuise : a decharger" : "Epuisement " + f0(level * 100.0d / 15.0d) + " %");
            }
            tip(g, mouseX, mouseY, mouseX, mouseY, 1, 1, lines);
        }
        tip(g, mouseX, mouseY, TOGGLE.x(), TOGGLE.y(), TOGGLE.w(), TOGGLE.h(), List.of("Marche / arret",
                "Demarrer : grappes d'arret, puis approche par dilution",
                "Arreter : les grappes descendent", "Apres un arret d'urgence : rearmer"));
        tip(g, mouseX, mouseY, SCRAM.x(), SCRAM.y(), SCRAM.w(), SCRAM.h(), List.of("Arret d'urgence",
                "Toutes les grappes tombent en deux secondes"));
        tip(g, mouseX, mouseY, MID_X, 64, 78, 20, List.of("Puissance et consigne",
                "La regulation suit la consigne a 1 % par seconde",
                "En pilotage manuel (le pupitre), elle attend",
                "Plafond : 2 500 TU/t par assemblage charge, ici " + menu.get(EprMenu.CEILING) + " %"));
        tip(g, mouseX, mouseY, RIGHT_X, 100, 18, 40, List.of("Grappes inserees",
                "AR : grappes d'arret (7 500 pcm)", "PI : grappes de pilotage (2 500 pcm)"));
        if (flag(EprMenu.FLAG_REFUEL)) {
            tip(g, mouseX, mouseY, UNLOAD.x(), UNLOAD.y(), UNLOAD.w(), UNLOAD.h(), List.of("Vider la cuve",
                    "Sort tous les assemblages, un toutes les demi-secondes",
                    "Ceux qui ont servi sortent chauds : en piscine !"));
        }
    }

    private void safetyTips(UiGraphics g, int mouseX, int mouseY) {
        for (int i = 0; i < EprBlockEntity.TRAINS; i++) {
            int x = TRAIN_X + i * TRAIN_PITCH;
            long asg = Math.round(menu.get(EprMenu.ASG_1 + i) / 1000.0d * EprBlockEntity.ASG_MB);
            tip(g, mouseX, mouseY, x, 42, 26, 76, List.of("Train de sauvegarde " + (i + 1),
                    "Bache ASG " + big(asg) + " / " + big(EprBlockEntity.ASG_MB) + " mB",
                    "ASG : " + big(EprBlockEntity.ASG_RATE) + " mB/t aux generateurs de vapeur sous 30 %",
                    "RIS : " + f0(EprCore.RIS_RATE / EprBlockEntity.TRAINS) + " mB/t d'eau boree au primaire",
                    "Remplie par l'eau alimentaire au-dessus de 50 %"));
            Button b = TRAIN_BUTTONS[i];
            tip(g, mouseX, mouseY, b.x(), b.y(), b.w(), b.h(), List.of("Isoler / remettre en service",
                    "Un train isole (entretien) ne verse plus rien",
                    "Chacun suffit seul ; il en faut deux pour demarrer"));
        }
        tip(g, mouseX, mouseY, MID_X, 42, 78, 16, List.of("Bache de l'enceinte (IRWST)",
                big(Math.round(menu.get(EprMenu.IRWST) / 1000.0d * EprCore.IRWST_MB)) + " / "
                        + big(Math.round(EprCore.IRWST_MB)) + " mB d'eau boree a 2 500 ppm",
                "L'injection de securite y puise ; elle noie le recuperateur",
                "Remplie par l'eau alimentaire au-dessus de 50 %"));
        tip(g, mouseX, mouseY, MID_X, 61, 78, 16, List.of("Eau du primaire",
                big(Math.round(menu.get(EprMenu.INVENTORY) / 1000.0d * EprCore.PRIMARY_MB)) + " / "
                        + big(Math.round(EprCore.PRIMARY_MB)) + " mB",
                "Sous 90 % : l'injection de securite", "Sous 35 % : le coeur se decouvre"));
        tip(g, mouseX, mouseY, MID_X, 81, 78, 16, List.of("Soupapes du pressuriseur",
                "Elles s'ouvrent a 176 bar : l'eau du primaire part en vapeur",
                "dans l'enceinte, l'injection la remplace (gave-ouvert)"));
        tip(g, mouseX, mouseY, MID_X, 102, 78, 26, List.of("Rayonnement a la porte",
                "A un bloc : les assemblages sortis, le coeur abime",
                "1 RAD = 10 mSv ; il baisse avec le carre de la distance"));
        tip(g, mouseX, mouseY, MID_X, 132, 78, 16, List.of("Double enceinte",
                "Beton precontraint et liner d'acier, coque de beton arme",
                "Elle retient tout, sauf si le radier cede"));
        tip(g, mouseX, mouseY, RIGHT_X, 70, 84, 40, List.of("L'accident grave",
                "A 2 800 degres le coeur fond ; 5 minutes plus tard la cuve cede",
                "Le corium s'etale dans le recuperateur, la bache le noie",
                "A sec, il ronge le radier : 10 minutes pour le percer"));
    }

    private int mapIndex(int mouseX, int mouseY) {
        int index = 0;
        for (int row = 0; row < ROWS.length; row++) {
            int offset = (17 - ROWS[row]) / 2;
            int y = MAP_Y + row * PITCH;
            if (mouseY >= y && mouseY < y + PITCH) {
                int col = (mouseX - MAP_X) / PITCH - offset;
                if (mouseX >= MAP_X && col >= 0 && col < ROWS[row]) {
                    return index + col;
                }
                return -1;
            }
            index += ROWS[row];
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x() - getLeftPos();
        double y = event.y() - getTopPos();
        if (event.button() == 0 && minecraft != null && minecraft.gameMode != null) {
            if (TAB_DRIVE.over(x, y) || TAB_SAFETY.over(x, y)) {
                boolean next = TAB_SAFETY.over(x, y);
                if (next != safety) {
                    showSafety(next);
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(),
                            1.2f));
                }
                return true;
            }
            for (Button b : safety ? TRAIN_BUTTONS : BUTTONS) {
                if (b == UNLOAD && !flag(EprMenu.FLAG_REFUEL)) {
                    continue;
                }
                if (b.over(x, y)) {
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, b.id());
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                            b == SCRAM ? SoundEvents.ANVIL_LAND : SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
