package fr.atraxterra.dohy.client.epr;

import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiContainerScreen;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleMenu;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleNet;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleState;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
import fr.atraxterra.dohy.nuclear.epr.EprFuel;
import fr.atraxterra.dohy.nuclear.epr.EprMenu;
import fr.atraxterra.dohy.nuclear.epr.EprRods;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Le pupitre de conduite de l'EPR, a la maniere du pupitre du RBMK de NTM.
 *
 * <ul>
 *   <li>A gauche, la carte du coeur : 241 assemblages, colores selon leur puissance (ou leur usure),
 *       une barre sur ceux qui portent une grappe (sa couleur : son groupe ; sa longueur : son
 *       insertion). Un clic choisit un assemblage, un glisser en choisit plusieurs.</li>
 *   <li>Au milieu, les grappes : tout choisir, rien, une famille, un groupe de couleur (clic droit :
 *       y ranger le choix) ; le niveau d'extraction a donner au choix, et le bouton qui l'applique.
 *       Dessous, le pilotage, automatique ou manuel, la consigne de l'un, la cible de bore de
 *       l'autre.</li>
 *   <li>A droite, la puissance et sa courbe, marche et arret, l'arret d'urgence sous son capot.</li>
 *   <li>En bas, six ecrans de mesure : un clic change la mesure, un clic droit leur donne le
 *       choix.</li>
 * </ul>
 * Le choix d'assemblages reste a l'ecran : il part avec chaque commande.
 */
public final class EprConsoleScreen extends UiContainerScreen<EprConsoleMenu> {

    public static final int WIDTH = 420;
    public static final int HEIGHT = 250;

    private static final int MAP_X = 14;
    private static final int MAP_Y = 34;
    private static final int PITCH = 11;
    private static final int CELL = 10;
    private static final int MAP_SIZE = EprRods.SIDE * PITCH;

    private static final int MID_X = 212;
    private static final int MID_W = 88;
    private static final int RIGHT_X = 310;
    private static final int RIGHT_W = 96;
    private static final int SCREEN_Y = 204;
    private static final int SCREEN_W = 62;
    private static final int SCREEN_H = 19;

    private static final int CYAN = 0xFF3FD8EC;
    private static final int ORANGE = 0xFFFF9A3C;
    private static final int RED = 0xFFE5484D;
    private static final int FACE = 0xFF4A4955;
    private static final int SHADE = 0xFF2B2A33;
    private static final int[] GROUP_COLORS = EprConsolePainter.GROUP_COLORS;
    private static final String[] REFUSALS = {"", "COEUR FONDU", "COEUR ENDOMMAGE", "PRIMAIRE A REMPLIR",
        "DEUX TRAINS REQUIS", "CUVE VIDE"};

    private record Button(int id, int x, int y, int w, int h) {
        boolean over(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    // les identifiants negatifs sont a cet ecran ; les autres sont les boutons du reacteur
    private static final int ALL = -1;
    private static final int NONE = -2;
    private static final int PILOTS = -3;
    private static final int STOPS = -4;
    private static final int APPLY = -5;
    private static final int AUTO = -6;
    private static final int MANUAL = -7;
    private static final int LID = -8;
    private static final int LINK = -9;
    private static final int MAP_MODE = -10;
    private static final int LEVEL_DOWN_10 = -11;
    private static final int LEVEL_DOWN_1 = -12;
    private static final int LEVEL_UP_1 = -13;
    private static final int LEVEL_UP_10 = -14;
    private static final int TUNE_0 = -15;
    private static final int TUNE_1 = -16;
    private static final int TUNE_2 = -17;
    private static final int TUNE_3 = -18;

    private static final Button B_ALL = new Button(ALL, MID_X, 44, 43, 11);
    private static final Button B_NONE = new Button(NONE, MID_X + 45, 44, 43, 11);
    private static final Button B_PILOTS = new Button(PILOTS, MID_X, 57, 43, 11);
    private static final Button B_STOPS = new Button(STOPS, MID_X + 45, 57, 43, 11);
    private static final int GROUP_Y = 71;
    private static final Button SLIDER = new Button(0, MID_X, 97, MID_W, 8);
    private static final Button[] LEVEL_STEPS = {
        new Button(LEVEL_DOWN_10, MID_X, 108, 20, 11), new Button(LEVEL_DOWN_1, MID_X + 23, 108, 20, 11),
        new Button(LEVEL_UP_1, MID_X + 45, 108, 20, 11), new Button(LEVEL_UP_10, MID_X + 68, 108, 20, 11)};
    private static final Button B_APPLY = new Button(APPLY, MID_X, 122, MID_W, 13);
    private static final Button B_AUTO = new Button(AUTO, MID_X, 151, 43, 11);
    private static final Button B_MANUAL = new Button(MANUAL, MID_X + 45, 151, 43, 11);
    private static final Button[] TUNE = {
        new Button(TUNE_0, MID_X, 174, 20, 11), new Button(TUNE_1, MID_X + 23, 174, 20, 11),
        new Button(TUNE_2, MID_X + 45, 174, 20, 11), new Button(TUNE_3, MID_X + 68, 174, 20, 11)};
    private static final Button B_TOGGLE = new Button(EprMenu.BUTTON_TOGGLE, RIGHT_X, 107, RIGHT_W, 13);
    private static final Button B_LID = new Button(LID, RIGHT_X, 123, RIGHT_W, 20);
    private static final Button B_LINK = new Button(LINK, RIGHT_X + RIGHT_W - 28, 186, 28, 10);
    private static final Button B_MAP_MODE = new Button(MAP_MODE, MAP_X + MAP_SIZE - 62, 228, 58, 11);

    /** Le choix d'assemblages, et ce qu'un glisser y peint. */
    private final boolean[] selected = new boolean[EprCore.CORE];
    private boolean painting;
    private boolean paintValue;
    /** Le niveau d'extraction a appliquer au choix (0 : en bas, 100 : sortie). */
    private int level = 100;
    private long typedAt;
    private long lidOpenUntil;
    /** La carte : la puissance (faux) ou l'usure. */
    private static boolean burnupMap;

    public EprConsoleScreen(EprConsoleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    // -- Ce que le test lit et fait ------------------------------------------------------------------

    public boolean isSelected(int assembly) {
        return selected[assembly];
    }

    /** Choisit un assemblage, ou le lache. */
    public void select(int assembly, boolean on) {
        selected[assembly] = on;
    }

    public int selectedCount() {
        int count = 0;
        for (boolean b : selected) {
            count += b ? 1 : 0;
        }
        return count;
    }

    public int level() {
        return level;
    }

    public void setLevel(int percent) {
        level = Math.max(0, Math.min(100, percent));
    }

    /** Choisit les grappes d'un groupe de couleur, et elles seules. */
    public void selectGroup(int group) {
        for (int i = 0; i < EprCore.CORE; i++) {
            int rod = EprRods.rodAt(i);
            selected[i] = rod >= 0 && menu.state().group(rod) == group;
        }
    }

    /** Choisit toutes les grappes, une famille (pilotage ou arret), ou rien. */
    public void selectRods(boolean pilots, boolean stops) {
        for (int i = 0; i < EprCore.CORE; i++) {
            int rod = EprRods.rodAt(i);
            selected[i] = rod >= 0 && (EprRods.pilot(rod) ? pilots : stops);
        }
    }

    /** Envoie une commande du pupitre, avec le choix du moment. */
    public void send(int op, int value) {
        ClientPacketDistributor.sendToServer(new EprConsoleNet.Command(menu.containerId, op, value,
                EprConsoleState.pack(selected)));
    }

    // -- Les lectures ------------------------------------------------------------------------------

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

    private boolean manual() {
        return flag(EprMenu.FLAG_MANUAL);
    }

    /** Les grappes obeissent a l'operateur : en marche, en pilotage manuel. */
    private boolean driving() {
        return menu.linked() && manual() && mode() == EprCore.Mode.MARCHE;
    }

    private boolean lidOpen() {
        return System.currentTimeMillis() < lidOpenUntil;
    }

    private static boolean blink() {
        return (System.currentTimeMillis() / 500L) % 2L == 0L;
    }

    private static String f1(double v) {
        return String.format(Locale.FRANCE, "%.1f", v);
    }

    private static String f0(double v) {
        return String.format(Locale.FRANCE, "%.0f", v);
    }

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

    /** La case de la carte sous la souris, ou -1. */
    private int mapIndex(double mx, double my) {
        int column = (int) Math.floor((mx - MAP_X) / PITCH);
        int row = (int) Math.floor((my - MAP_Y) / PITCH);
        if (mx < MAP_X || my < MAP_Y || (mx - MAP_X) % PITCH >= CELL || (my - MAP_Y) % PITCH >= CELL) {
            return -1;
        }
        return EprRods.assembly(row, column);
    }

    private static Button groupButton(int group) {
        return new Button(group, MID_X + group * 18, GROUP_Y, 16, 13);
    }

    private static Button screenButton(int screen) {
        return new Button(screen, MID_X + (screen % 3) * (SCREEN_W + 4), SCREEN_Y + (screen / 3) * (SCREEN_H + 2),
                SCREEN_W, SCREEN_H);
    }

    /** Ce qu'affiche un ecran de mesure, pour les assemblages qu'on lui a donnes. */
    public String readout(int screen) {
        return menu.state().readout(screen);
    }

    // -- Le fond -----------------------------------------------------------------------------------

    @Override
    protected void drawPanel(UiGraphics g, int mouseX, int mouseY) {
        g.panel(0, 0, WIDTH, HEIGHT);
        title(g, "PUPITRE EPR", 14, 12, 14, 130, Ui.RED, Ui.RED_SHADE);
        badge(g);
        coreMap(g, mouseX, mouseY);
        g.section(MID_X, 32, "section_resources", "GRAPPES", MID_W);
        rods(g, mouseX, mouseY);
        g.section(MID_X, 139, "section_craft", "PILOTAGE", MID_W);
        steering(g, mouseX, mouseY);
        g.section(RIGHT_X, 32, "section_fuel", "PUISSANCE", RIGHT_W);
        power(g, mouseX, mouseY);
        for (int s = 0; s < EprConsoleBlockEntity.SCREENS; s++) {
            readoutScreen(g, s, mouseX, mouseY);
        }
    }

    private void badge(UiGraphics g) {
        EprCore.Mode mode = mode();
        boolean melted = menu.get(EprMenu.MELT) > 0;
        String text;
        int color;
        if (!menu.linked()) {
            text = "PAS DE REACTEUR";
            color = Ui.MUTED;
        } else if (melted) {
            text = "FUSION DU COEUR";
            color = RED;
        } else if (mode == EprCore.Mode.AU) {
            text = "ARRET D'URGENCE";
            color = RED;
        } else if (mode == EprCore.Mode.MARCHE) {
            text = manual() ? "MARCHE MANUELLE" : menu.get(EprMenu.STOP) > 0 ? "DEMARRAGE" : "EN MARCHE";
            color = Ui.GREEN;
        } else {
            text = menu.get(EprMenu.STOP) < 1000 || menu.get(EprMenu.PILOT) < 1000 ? "ARRET EN COURS" : "A L'ARRET";
            color = Ui.MUTED;
        }
        float w = g.width(Ui.PIXEL, text, 5.0f) + 10;
        int fill = color == RED ? 0xFF3A1412 : color == Ui.GREEN ? 0xFF10301B : 0xFF26262C;
        g.paint().framed(WIDTH - 14 - w, 12, w, 12, 3.0f, fill, color, 1);
        g.centered(Ui.PIXEL, text, WIDTH - 14 - w / 2.0f, 15, 5.0f, color);
        String alarm = null;
        boolean red = false;
        int refused = menu.get(EprMenu.REFUSAL);
        if (!menu.linked()) {
            alarm = null;
        } else if (melted || menu.get(EprMenu.DAMAGE) > 0) {
            alarm = melted ? "ACCIDENT GRAVE : VOIR LA SALLE DE COMMANDE" : "COEUR ENDOMMAGE";
            red = true;
        } else if (mode == EprCore.Mode.AU) {
            alarm = trip().label.toUpperCase(Locale.ROOT);
            red = true;
        } else if (refused > 0 && refused < REFUSALS.length) {
            alarm = "REFUS : " + REFUSALS[refused];
        } else if (flag(EprMenu.FLAG_BORON)) {
            alarm = "BORE INSUFFISANT";
        } else if (flag(EprMenu.FLAG_SKEWED) && mode == EprCore.Mode.MARCHE) {
            alarm = "GRAPPES DESALIGNEES";
        } else if (menu.get(EprMenu.SG_LEVEL) < 300 && menu.get(EprMenu.LOADED) > 0) {
            alarm = "NIVEAU BAS DES GV";
        }
        if (alarm != null) {
            g.right(Ui.PIXEL, g.fit(Ui.PIXEL, alarm, 4.0f, 190), WIDTH - 14, 26, 4.0f, red ? RED : ORANGE);
        }
    }

    private void coreMap(UiGraphics g, int mouseX, int mouseY) {
        Paint p = g.paint();
        p.framed(MAP_X - 4, MAP_Y - 4, MAP_SIZE + 7, MAP_SIZE + 7, 4.0f, 0xFF101418, 0xFF3D4A57, 1);
        if (!menu.linked()) {
            g.centered(Ui.PIXEL, "PAS DE REACTEUR A PORTEE", MAP_X + MAP_SIZE / 2.0f, MAP_Y + MAP_SIZE / 2.0f - 6,
                    5.0f, Ui.MUTED);
            g.centered(Ui.PIXEL, "POSE LE PUPITRE A MOINS DE " + EprConsoleBlockEntity.RANGE + " BLOCS D'UN EPR",
                    MAP_X + MAP_SIZE / 2.0f, MAP_Y + MAP_SIZE / 2.0f + 4, 3.5f, Ui.MUTED);
            return;
        }
        for (int index = 0; index < EprCore.CORE; index++) {
            int x = MAP_X + EprRods.column(index) * PITCH;
            int y = MAP_Y + EprRods.row(index) * PITCH;
            int type = menu.state().fuelType(index);
            int color = type < 0 ? 0xFF22262B : burnupMap ? EprScreen.burnupColor(menu.state().burnup(index))
                    : EprConsolePainter.powerColor(menu.state().power(index) / EprCore.P_ASSEMBLY);
            g.rect(x, y, CELL, CELL, color);
            int rod = EprRods.rodAt(index);
            if (rod >= 0) {
                // la grappe : une barre qui descend du haut, a la couleur de son groupe
                int fill = (int) Math.round(menu.state().rod(rod) * (CELL - 2));
                g.rect(x + 1, y + 1, 3, CELL - 2, 0xFF0B0D10);
                g.rect(x + 1, y + 1, 3, fill, GROUP_COLORS[menu.state().group(rod)]);
                int wanted = (int) Math.round(menu.state().rodDemand(rod) * (CELL - 2));
                if (wanted != fill) {
                    g.rect(x + 1, y + Math.min(CELL - 2, wanted), 3, 1, Ui.WHITE);
                }
                if (EprRods.pilot(rod)) {
                    g.rect(x + CELL - 3, y + 1, 2, 2, Ui.WHITE);
                }
            }
            if (selected[index]) {
                g.border(x - 1, y - 1, CELL + 2, CELL + 2, 1, Ui.WHITE);
            }
        }
        int rods = 0;
        for (int k = 0; k < EprRods.COUNT; k++) {
            rods += selected[EprRods.assemblyOf(k)] ? 1 : 0;
        }
        g.text(Ui.PIXEL, "CHOIX : " + selectedCount() + ", DONT " + rods + " GRAPPE" + (rods > 1 ? "S" : ""),
                MAP_X - 4, 231, 4.0f, selectedCount() > 0 ? Ui.TEXT : Ui.MUTED);
        button(g, B_MAP_MODE, burnupMap ? "USURE" : "PUISSANCE", FACE, SHADE, mouseX, mouseY);
    }

    private void button(UiGraphics g, Button b, String label, int face, int shade, int mouseX, int mouseY) {
        g.button(b.x(), b.y(), b.w(), b.h(), face, shade, b.over(mouseX, mouseY));
        float size = b.h() >= 13 ? 5.0f : 4.0f;
        g.centered(Ui.PIXEL, label, b.x() + b.w() / 2.0f, b.y() + (b.h() - size) / 2.0f, size, Ui.WHITE);
    }

    private void rods(UiGraphics g, int mouseX, int mouseY) {
        button(g, B_ALL, "TOUTES", FACE, SHADE, mouseX, mouseY);
        button(g, B_NONE, "AUCUNE", FACE, SHADE, mouseX, mouseY);
        button(g, B_PILOTS, "PILOTAGE", FACE, SHADE, mouseX, mouseY);
        button(g, B_STOPS, "ARRET", FACE, SHADE, mouseX, mouseY);
        for (int group = 0; group < EprRods.GROUPS; group++) {
            Button b = groupButton(group);
            g.button(b.x(), b.y(), b.w(), b.h(), GROUP_COLORS[group], Paint.mix(GROUP_COLORS[group], 0xFF000000, 0.45f),
                    b.over(mouseX, mouseY));
        }
        boolean driving = driving();
        g.text(Ui.PIXEL, "EXTRACTION", MID_X, 88, 4.0f, Ui.MUTED);
        g.right(Ui.PIXEL, level + " %", MID_X + MID_W, 87, 5.0f,
                System.currentTimeMillis() - typedAt < 1500L ? CYAN : Ui.WHITE);
        Paint p = g.paint();
        p.round(SLIDER.x(), SLIDER.y(), SLIDER.w(), SLIDER.h(), 2.0f, 0xFF2E2D34);
        p.round(SLIDER.x(), SLIDER.y(), Math.max(2.0f, SLIDER.w() * level / 100.0f), SLIDER.h(), 2.0f,
                driving ? CYAN : Ui.DISABLED);
        String[] steps = {"-10", "-1", "+1", "+10"};
        for (int i = 0; i < LEVEL_STEPS.length; i++) {
            button(g, LEVEL_STEPS[i], steps[i], FACE, SHADE, mouseX, mouseY);
        }
        if (driving) {
            button(g, B_APPLY, "APPLIQUER", Ui.GREEN_DARK, 0xFF085A20, mouseX, mouseY);
        } else {
            g.button(B_APPLY.x(), B_APPLY.y(), B_APPLY.w(), B_APPLY.h(), 0xFF35343C, 0xFF232228, false);
            g.centered(Ui.PIXEL, !menu.linked() ? "PAS DE REACTEUR" : manual() ? "A L'ARRET" : "AUTOMATIQUE",
                    B_APPLY.x() + B_APPLY.w() / 2.0f, B_APPLY.y() + 4.0f, 4.0f, Ui.MUTED);
        }
    }

    private void steering(UiGraphics g, int mouseX, int mouseY) {
        boolean manual = manual();
        button(g, B_AUTO, "AUTO", manual ? FACE : Ui.GREEN_DARK, manual ? SHADE : 0xFF085A20, mouseX, mouseY);
        button(g, B_MANUAL, "MANUEL", manual ? 0xFFB8741A : FACE, manual ? 0xFF6E430C : SHADE, mouseX, mouseY);
        String[] steps = manual ? new String[] {"-50", "-5", "+5", "+50"} : new String[] {"-10", "-1", "+1", "+10"};
        if (manual) {
            g.text(Ui.PIXEL, "BORE CIBLE", MID_X, 166, 4.0f, Ui.MUTED);
            g.right(Ui.PIXEL, menu.state().boronTarget() + " PPM", MID_X + MID_W, 165, 5.0f, Ui.WHITE);
        } else {
            g.text(Ui.PIXEL, "CONSIGNE", MID_X, 166, 4.0f, Ui.MUTED);
            g.right(Ui.PIXEL, menu.get(EprMenu.SETPOINT) + " %", MID_X + MID_W, 165, 5.0f, Ui.WHITE);
        }
        for (int i = 0; i < TUNE.length; i++) {
            button(g, TUNE[i], steps[i], FACE, SHADE, mouseX, mouseY);
        }
        g.text(Ui.PIXEL, "BORE " + menu.get(EprMenu.BORON), MID_X, 189, 4.0f, Ui.TEXT);
        g.right(Ui.PIXEL, "RES. " + menu.get(EprMenu.RESERVE), MID_X + MID_W, 189, 4.0f, Ui.MUTED);
        int margin = menu.state().margin();
        g.text(Ui.PIXEL, "MARGE D'ARRET " + big(margin) + " PCM", MID_X, 196, 4.0f, margin < 1000 ? ORANGE : Ui.MUTED);
    }

    private void power(UiGraphics g, int mouseX, int mouseY) {
        double power = menu.get(EprMenu.POWER) / 10.0d;
        g.text(Ui.TITLE, f1(power) + " %", RIGHT_X, 44, 13.0f, Ui.WHITE);
        g.right(Ui.PIXEL, big(menu.get(EprMenu.HEAT) * 100L) + " TU/T", RIGHT_X + RIGHT_W, 59, 4.0f, Ui.MUTED);
        // la courbe : deux minutes et demie, la plus recente a droite
        Paint p = g.paint();
        int gy = 67;
        int gh = 36;
        p.framed(RIGHT_X, gy, RIGHT_W, gh, 2.0f, 0xFF101418, 0xFF3D4A57, 1);
        int line = gy + gh - 2 - Math.round((gh - 4) * 1000.0f / 1200.0f);
        g.rect(RIGHT_X + 1, line, RIGHT_W - 2, 1, 0xFF2C3A47);
        for (int i = 0; i < RIGHT_W - 4; i++) {
            int value = menu.state().history(i);
            int h = Math.round((gh - 4) * Math.min(1200, value) / 1200.0f);
            if (h > 0) {
                // la courbe : un trait clair sur un fond sombre, rouge au-dessus de 105 %
                int x = RIGHT_X + RIGHT_W - 3 - i;
                g.rect(x, gy + gh - 2 - h, 1, h, value > 1050 ? 0xFF5A1712 : 0xFF14505C);
                g.rect(x, gy + gh - 2 - h, 1, Math.min(2, h), value > 1050 ? RED : CYAN);
            }
        }
        EprCore.Mode mode = mode();
        String toggle = switch (mode) {
            case MARCHE -> "ARRETER";
            case AU -> "REARMER";
            default -> "DEMARRER";
        };
        button(g, B_TOGGLE, toggle, mode == EprCore.Mode.MARCHE ? 0xFF6B6A75 : Ui.GREEN_DARK, 0xFF22212A, mouseX,
                mouseY);
        // l'arret d'urgence sous son capot : un clic l'ouvre, un second fait tomber les grappes
        if (lidOpen()) {
            g.button(B_LID.x(), B_LID.y(), B_LID.w(), B_LID.h(), 0xFFC92C1B, 0xFF7E170F, B_LID.over(mouseX, mouseY));
            g.centered(Ui.PIXEL, "ARRET D'URGENCE", B_LID.x() + B_LID.w() / 2.0f, B_LID.y() + 7.5f, 5.0f, Ui.WHITE);
        } else {
            p.framed(B_LID.x(), B_LID.y(), B_LID.w(), B_LID.h(), 3.0f, 0xFF3A3320, 0xFFE3B326, 1);
            for (int i = 0; i < 8; i++) {
                g.rect(B_LID.x() + 4 + i * 12, B_LID.y() + 2, 6, 2, 0xFFE3B326);
                g.rect(B_LID.x() + 4 + i * 12, B_LID.y() + B_LID.h() - 4, 6, 2, 0xFFE3B326);
            }
            g.centered(Ui.PIXEL, "AU : OUVRIR LE CAPOT", B_LID.x() + B_LID.w() / 2.0f, B_LID.y() + 8.0f, 4.0f,
                    B_LID.over(mouseX, mouseY) ? Ui.WHITE : 0xFFE3B326);
        }
        int y = 147;
        row(g, "T MOYENNE", f1(menu.get(EprMenu.T_AVG) / 10.0d) + " C", y, Ui.TEXT);
        double bar = menu.get(EprMenu.PRESSURE) / 10.0d;
        row(g, "PRESSION", f1(bar) + " BAR", y + 7, bar > 160 || bar < 140 ? ORANGE : Ui.TEXT);
        int period = menu.get(EprMenu.PERIOD);
        row(g, "PERIODE", period < 0 || period >= 9990 ? "STABLE" : f0(period / 10.0d) + " S", y + 14,
                period >= 0 && period < 200 ? RED : Ui.TEXT);
        int rho = menu.get(EprMenu.RHO);
        row(g, "REACTIVITE", (rho > 0 ? "+" : "") + rho + " PCM", y + 21, rho > 300 ? ORANGE : Ui.TEXT);
        row(g, "PLUS CHARGE", big(menu.get(EprMenu.HOTTEST)) + " TU/T", y + 28,
                menu.get(EprMenu.HOTTEST) > EprCore.P_ASSEMBLY_LIMIT ? (blink() ? RED : ORANGE) : Ui.TEXT);
        g.text(Ui.PIXEL, menu.linked() ? "LIE A " + menu.state().distance() + " BLOCS" : "AUCUN REACTEUR",
                RIGHT_X, 189, 4.0f, Ui.MUTED);
        button(g, B_LINK, "LIER", FACE, SHADE, mouseX, mouseY);
    }

    private static void row(UiGraphics g, String label, String value, int y, int color) {
        g.text(Ui.PIXEL, label, RIGHT_X, y, 4.0f, Ui.MUTED);
        g.right(Ui.PIXEL, value, RIGHT_X + RIGHT_W, y, 4.0f, color);
    }

    private void readoutScreen(UiGraphics g, int screen, int mouseX, int mouseY) {
        Button b = screenButton(screen);
        int kind = menu.state().screenKind(screen);
        boolean on = kind != EprConsoleBlockEntity.KIND_OFF && menu.linked();
        g.paint().framed(b.x(), b.y(), b.w(), b.h(), 2.0f, on ? 0xFF0B1418 : 0xFF0C0D0F,
                b.over(mouseX, mouseY) ? Ui.WHITE : 0xFF3D4A57, 1);
        g.text(Ui.PIXEL, (screen + 1) + " " + EprConsoleState.kindLabel(kind), b.x() + 3, b.y() + 3, 3.5f,
                on ? CYAN : Ui.DISABLED);
        if (on) {
            g.right(Ui.PIXEL, g.fit(Ui.PIXEL, readout(screen), 5.0f, b.w() - 6), b.x() + b.w() - 3, b.y() + 10, 5.0f,
                    Ui.WHITE);
        }
    }

    // -- Le premier plan ---------------------------------------------------------------------------

    private static void tipOf(UiGraphics g, int mouseX, int mouseY, Button b, List<String> lines) {
        tip(g, mouseX, mouseY, b.x(), b.y(), b.w(), b.h(), lines);
    }

    @Override
    protected void drawForeground(UiGraphics g, int mouseX, int mouseY) {
        int index = menu.linked() ? mapIndex(mouseX, mouseY) : -1;
        if (index >= 0) {
            List<String> lines = new ArrayList<>();
            lines.add("Assemblage " + (index + 1) + " (rangee " + (EprRods.row(index) + 1) + ", colonne "
                    + (EprRods.column(index) + 1) + ")");
            int type = menu.state().fuelType(index);
            EprFuel fuel = type < 0 ? null : EprFuel.byOrdinal(type);
            if (fuel == null) {
                lines.add("Position vide");
            } else {
                int burn = menu.state().burnup(index);
                lines.add(fuel.id.toUpperCase(Locale.ROOT) + ", " + (burn >= 15 ? "epuise"
                        : "usure " + f0(burn * 100.0d / 15.0d) + " %") + ", " + big(menu.state().power(index))
                        + " TU/t");
            }
            int rod = EprRods.rodAt(index);
            if (rod >= 0) {
                lines.add("Grappe " + (EprRods.pilot(rod) ? "de pilotage" : "d'arret") + ", groupe "
                        + EprRods.groupName(menu.state().group(rod)));
                int now = EprConsoleState.extraction(menu.state().rod(rod));
                int wanted = EprConsoleState.extraction(menu.state().rodDemand(rod));
                lines.add("Extraite a " + now + " %" + (wanted != now && manual() ? ", demandee a " + wanted + " %"
                        : ""));
            } else {
                lines.add("Pas de grappe");
            }
            lines.add("Clic : choisir ; glisser : en choisir plusieurs");
            tip(g, mouseX, mouseY, mouseX, mouseY, 1, 1, lines);
        }
        tipOf(g, mouseX, mouseY, B_ALL, List.of("Choisir toutes les grappes", "Les 89 grappes de commande"));
        tipOf(g, mouseX, mouseY, B_NONE, List.of("Ne plus rien choisir"));
        tipOf(g, mouseX, mouseY, B_PILOTS, List.of("Choisir les grappes de pilotage", "36 grappes, 2 500 pcm",
                "Un point blanc sur la carte"));
        tipOf(g, mouseX, mouseY, B_STOPS, List.of("Choisir les grappes d'arret", "53 grappes, 7 500 pcm"));
        for (int group = 0; group < EprRods.GROUPS; group++) {
            tipOf(g, mouseX, mouseY, groupButton(group), List.of("Groupe " + EprRods.groupName(group),
                    "Clic : choisir ses grappes", "Clic droit : y ranger les grappes choisies"));
        }
        tipOf(g, mouseX, mouseY, SLIDER, List.of("Niveau d'extraction", "0 % : la grappe en bas ; 100 % : sortie",
                "Clic sur la barre, les boutons, ou les chiffres du clavier"));
        tipOf(g, mouseX, mouseY, B_APPLY, List.of("Appliquer le niveau aux grappes choisies",
                "En marche et en pilotage manuel seulement", "Les grappes vont a 2 % par seconde",
                "Une grappe desalignee de sa famille deforme la carte de puissance"));
        tipOf(g, mouseX, mouseY, B_AUTO, List.of("Pilotage automatique", "La regulation tient la consigne :",
                "grappes de pilotage, bore, rampe de 1 % par seconde"));
        tipOf(g, mouseX, mouseY, B_MANUAL, List.of("Pilotage manuel", "Les grappes et le bore sont a toi",
                "Les protections restent : arret d'urgence a 109 %,", "periode courte, assemblage trop charge..."));
        tipOf(g, mouseX, mouseY, B_TOGGLE, List.of("Marche / arret", "En automatique, le demarrage se fait seul",
                "En manuel : sors les grappes d'arret, puis dilue le bore", "Apres un arret d'urgence : rearmer"));
        tipOf(g, mouseX, mouseY, B_LID, List.of("Arret d'urgence", "Un clic ouvre le capot, un second fait tomber",
                "toutes les grappes en deux secondes"));
        tipOf(g, mouseX, mouseY, B_LINK, List.of("Lier le pupitre", "Passe au reacteur EPR suivant a portee ("
                + EprConsoleBlockEntity.RANGE + " blocs)", "L'outil de liaison du RBMK de NTM le fait aussi"));
        tipOf(g, mouseX, mouseY, B_MAP_MODE, List.of("La carte", "La puissance de chaque assemblage, ou son usure"));
        tip(g, mouseX, mouseY, RIGHT_X, 67, RIGHT_W, 36, List.of("Puissance, deux minutes et demie",
                "Le trait : 100 %"));
        for (int s = 0; s < EprConsoleBlockEntity.SCREENS; s++) {
            tipOf(g, mouseX, mouseY, screenButton(s), List.of("Ecran de mesure " + (s + 1),
                    "Clic : changer de mesure", "Clic droit : mesurer les assemblages choisis",
                    "(rien de choisi : tout le coeur)"));
        }
    }

    // -- La souris, le clavier ---------------------------------------------------------------------

    private void click(boolean loud) {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                    loud ? SoundEvents.ANVIL_LAND : SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
        }
    }

    private void reactorButton(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    /** Le bouton d'accord : la consigne en automatique, la cible de bore en manuel. */
    private void tune(int which) {
        if (manual()) {
            int[] steps = {-50, -5, 5, 50};
            send(EprConsoleMenu.OP_BORON, Math.max(0, Math.min((int) EprCore.BORON_MAX,
                    menu.state().boronTarget() + steps[which])));
        } else {
            reactorButton(EprMenu.BUTTON_MINUS_10 + which);
        }
    }

    /** Applique le niveau au choix : le bouton, ou Entree. */
    public void apply() {
        if (driving()) {
            send(EprConsoleMenu.OP_EXTRACT, level);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x() - getLeftPos();
        double y = event.y() - getTopPos();
        int button = event.button();
        if (button != 0 && button != 1) {
            return super.mouseClicked(event, doubleClick);
        }
        for (int group = 0; group < EprRods.GROUPS; group++) {
            if (groupButton(group).over(x, y)) {
                if (button == 0) {
                    selectGroup(group);
                } else {
                    send(EprConsoleMenu.OP_GROUP, group);
                }
                click(false);
                return true;
            }
        }
        for (int s = 0; s < EprConsoleBlockEntity.SCREENS; s++) {
            if (screenButton(s).over(x, y)) {
                send(button == 0 ? EprConsoleMenu.OP_SCREEN_KIND : EprConsoleMenu.OP_SCREEN_ASSIGN, s);
                click(false);
                return true;
            }
        }
        if (button != 0) {
            return super.mouseClicked(event, doubleClick);
        }
        int index = menu.linked() ? mapIndex(x, y) : -1;
        if (index >= 0) {
            paintValue = !selected[index];
            selected[index] = paintValue;
            painting = true;
            return true;
        }
        if (SLIDER.over(x, y)) {
            setLevel((int) Math.round((x - SLIDER.x()) * 100.0d / (SLIDER.w() - 1)));
            return true;
        }
        Button hit = null;
        for (Button b : new Button[] {B_ALL, B_NONE, B_PILOTS, B_STOPS, B_APPLY, B_AUTO, B_MANUAL, B_TOGGLE, B_LID,
            B_LINK, B_MAP_MODE, LEVEL_STEPS[0], LEVEL_STEPS[1], LEVEL_STEPS[2], LEVEL_STEPS[3], TUNE[0], TUNE[1],
            TUNE[2], TUNE[3]}) {
            if (b.over(x, y)) {
                hit = b;
                break;
            }
        }
        if (hit == null) {
            return super.mouseClicked(event, doubleClick);
        }
        boolean loud = false;
        switch (hit.id()) {
            case ALL -> selectRods(true, true);
            case NONE -> selectRods(false, false);
            case PILOTS -> selectRods(true, false);
            case STOPS -> selectRods(false, true);
            case APPLY -> apply();
            case AUTO -> send(EprConsoleMenu.OP_MANUAL, 0);
            case MANUAL -> send(EprConsoleMenu.OP_MANUAL, 1);
            case LINK -> send(EprConsoleMenu.OP_LINK, 0);
            case MAP_MODE -> burnupMap = !burnupMap;
            case LEVEL_DOWN_10 -> setLevel(level - 10);
            case LEVEL_DOWN_1 -> setLevel(level - 1);
            case LEVEL_UP_1 -> setLevel(level + 1);
            case LEVEL_UP_10 -> setLevel(level + 10);
            case TUNE_0, TUNE_1, TUNE_2, TUNE_3 -> tune(TUNE_0 - hit.id());
            case LID -> {
                if (lidOpen()) {
                    reactorButton(EprMenu.BUTTON_SCRAM);
                    lidOpenUntil = 0L;
                    loud = true;
                } else {
                    lidOpenUntil = System.currentTimeMillis() + 4000L;
                }
            }
            default -> reactorButton(hit.id());
        }
        click(loud);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (painting && menu.linked()) {
            int index = mapIndex(event.x() - getLeftPos(), event.y() - getTopPos());
            if (index >= 0) {
                selected[index] = paintValue;
            }
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        painting = false;
        return super.mouseReleased(event);
    }

    /** Les chiffres du clavier ecrivent le niveau, Entree l'applique, Retour efface un chiffre. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        int digit = event.getDigit();
        long now = System.currentTimeMillis();
        if (digit >= 0 && digit <= 9) {
            setLevel(now - typedAt < 1500L ? level * 10 + digit : digit);
            typedAt = now;
            return true;
        }
        if (event.key() == 259) {
            setLevel(level / 10);
            typedAt = now;
            return true;
        }
        if (event.isConfirmation()) {
            apply();
            click(false);
            return true;
        }
        return super.keyPressed(event);
    }
}
