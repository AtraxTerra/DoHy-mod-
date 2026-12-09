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
 * La salle de commande de l'EPR : la carte du coeur (241 assemblages, colores selon leur
 * epuisement, qui luisent en bleu quand le reacteur tourne), la puissance et sa consigne, les
 * boutons de conduite, le primaire, les grappes, le bore et le xenon, les generateurs de vapeur.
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

    public EprScreen(EprMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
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
        title(g, "REACTEUR EPR", 14, 12, 14, 150, Ui.RED, Ui.RED_SHADE);
        badge(g);
        for (int index = 0; index < 3; index++) {
            frame(g, menu.slots.get(index), false);
        }
        playerFrames(g, 3);
        g.text(Ui.PIXEL, "NEUF", EprMenu.FUEL_X - 1, EprMenu.FUEL_Y - 9, 4.0f, Ui.MUTED);
        g.text(Ui.PIXEL, "BORE", EprMenu.BORON_X - 1, EprMenu.FUEL_Y - 9, 4.0f, Ui.MUTED);
        g.text(Ui.PIXEL, "SORTI", EprMenu.SPENT_X - 1, EprMenu.FUEL_Y - 9, 4.0f, Ui.MUTED);

        g.section(12, 32, "section_resources", "COEUR", 120);
        coreMap(g);
        g.section(MID_X, 32, "section_fuel", "PUISSANCE", 80);
        power(g, mouseX, mouseY);
        g.section(RIGHT_X, 32, "section_craft", "PRIMAIRE", 84);
        primary(g);
        steam(g);
    }

    private void badge(UiGraphics g) {
        EprCore.Mode mode = mode();
        String text;
        int color;
        if (mode == EprCore.Mode.AU) {
            text = "ARRET D'URGENCE";
            color = RED;
        } else if (mode == EprCore.Mode.MARCHE) {
            text = menu.get(EprMenu.STOP) > 0 ? "DEMARRAGE" : "EN MARCHE";
            color = Ui.GREEN;
        } else {
            text = menu.get(EprMenu.STOP) < 1000 || menu.get(EprMenu.PILOT) < 1000 ? "ARRET EN COURS" : "A L'ARRET";
            color = Ui.MUTED;
        }
        float w = g.width(Ui.PIXEL, text, 5.0f) + 10;
        int fill = mode == EprCore.Mode.AU ? 0xFF3A1412 : mode == EprCore.Mode.MARCHE ? 0xFF10301B : 0xFF26262C;
        g.paint().framed(WIDTH - 14 - w, 12, w, 12, 3.0f, fill, color, 1);
        g.centered(Ui.PIXEL, text, WIDTH - 14 - w / 2.0f, 15, 5.0f, color);
        String alarm = null;
        if (mode == EprCore.Mode.AU) {
            alarm = trip().label.toUpperCase(Locale.ROOT);
        } else if (flag(EprMenu.FLAG_BORON)) {
            alarm = "BORE INSUFFISANT";
        } else if (menu.get(EprMenu.VENTED) > 0) {
            alarm = "SOUPAPES OUVERTES";
        } else if (menu.get(EprMenu.SG_LEVEL) < 300 && menu.get(EprMenu.LOADED) > 0) {
            alarm = "NIVEAU BAS DES GV";
        }
        if (alarm != null) {
            g.right(Ui.PIXEL, g.fit(Ui.PIXEL, alarm, 4.0f, 150), WIDTH - 14, 26, 4.0f,
                    mode == EprCore.Mode.AU ? RED : ORANGE);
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
        g.text(Ui.PIXEL, "CONSIGNE " + menu.get(EprMenu.SETPOINT) + " %", MID_X, 78, 4.0f, Ui.TEXT);
        if (menu.get(EprMenu.CEILING) < menu.get(EprMenu.SETPOINT)) {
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
        g.text(Ui.PIXEL, big(menu.unsigned(EprMenu.STEAM_RATE)), tx, y + 18, 4.0f, Ui.TEXT);
        g.text(Ui.PIXEL, "MB/T", tx, y + 24, 3.5f, Ui.MUTED);
        g.text(Ui.PIXEL, big(menu.get(EprMenu.STEAM_TANK) * 1000L), tx, y + 34, 4.0f, Ui.TEXT);
        g.text(Ui.PIXEL, "EN CUVE", tx, y + 40, 3.5f, Ui.MUTED);
        if (menu.get(EprMenu.VENTED) > 0) {
            g.text(Ui.PIXEL, "SOUPAPES", tx, y + 50, 4.0f, ORANGE);
        }
    }

    // -- Le premier plan ---------------------------------------------------------------------------

    @Override
    protected void drawForeground(UiGraphics g, int mouseX, int mouseY) {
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
                "Plafond : 2 500 TU/t par assemblage charge, ici " + menu.get(EprMenu.CEILING) + " %"));
        tip(g, mouseX, mouseY, RIGHT_X, 100, 18, 40, List.of("Grappes inserees",
                "AR : grappes d'arret (7 500 pcm)", "PI : grappes de pilotage (2 500 pcm)"));
        if (flag(EprMenu.FLAG_REFUEL)) {
            tip(g, mouseX, mouseY, UNLOAD.x(), UNLOAD.y(), UNLOAD.w(), UNLOAD.h(), List.of("Vider la cuve",
                    "Sort tous les assemblages, un toutes les demi-secondes",
                    "Ceux qui ont servi sortent chauds : en piscine !"));
        }
        tip(g, mouseX, mouseY, 252, 166, 8, 56, List.of("Generateurs de vapeur",
                "Eau " + big(menu.get(EprMenu.WATER) * 1000L) + " / " + big(EprBlockEntity.WATER) + " mB",
                "Arret d'urgence sous 25 %"));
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
            for (Button b : BUTTONS) {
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
