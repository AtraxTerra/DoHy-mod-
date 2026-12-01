package fr.atraxterra.dohy.client.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.ViewScreen;
import fr.atraxterra.dohy.fallendor.Creature;
import fr.atraxterra.dohy.fallendor.GeodeRarity;
import fr.atraxterra.dohy.fallendor.Resource;
import fr.atraxterra.dohy.fallendor.Stratum;
import fr.atraxterra.dohy.fallendor.StrataView;
import fr.atraxterra.dohy.util.MoneyFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * L'ecran des strates de la V13 ({@code UIJobsMinerStrata} de JobsReborn) : a gauche, la coupe de la
 * grotte, ses cinq strates peintes l'une sous l'autre (les bandes du jar), ouvertes ou fermees ; a
 * droite, la strate choisie : ce qui l'ouvre, ses minerais, ses geodes, ses creatures, l'equipement
 * qui protege de ses dangers, et le bouton pour y descendre. Sous la coupe, le boost de grotte (le
 * Filon riche) : ce qu'il fait, ce qu'il coute, ou il en est.
 */
public class StrataScreen extends UiScreen implements ViewScreen<StrataView> {

    private static final int W = 470;
    private static final int H = 334;
    private static final float MARGIN = 18.0f;
    private static final float CLOSE_X = W - 30.0f;
    private static final float CLOSE_Y = 11.0f;
    private static final float CLOSE_SIZE = 16.0f;
    /** La coupe : le ciel, puis les cinq bandes (200 x 25, la volcanique 21), deux pixels entre elles. */
    private static final int CUT_X = 18;
    private static final int CUT_Y = 54;
    private static final int CUT_W = 200;
    private static final int SKY_H = 12;
    private static final int BAND_H = 25;
    private static final int LAST_BAND_H = 21;
    private static final int GAP = 2;
    /** La fiche de la strate choisie. */
    private static final float CARD_X = 232.0f;
    private static final float CARD_Y = 54.0f;
    private static final float CARD_W = 220.0f;
    private static final float CARD_H = 262.0f;
    private static final float BUTTON_X = CARD_X + 10.0f;
    private static final float BUTTON_Y = CARD_Y + CARD_H - 28.0f;
    private static final float BUTTON_W = CARD_W - 20.0f;
    private static final float BUTTON_H = 18.0f;
    /** Le Filon riche, sous la coupe, aligne sur le bas de la fiche. */
    private static final float BOOST_X = CUT_X;
    private static final float BOOST_Y = CARD_Y + CARD_H - 48.0f;
    private static final float BOOST_W = CUT_W;
    private static final float BOOST_H = 48.0f;
    /** Les couleurs du boost de la V13 : actif, en pause, disponible, empeche. */
    private static final int PURPLE = 0xFFC084FC;
    private static final int AMBER = 0xFFFFB31A;
    private static final int GREY = 0xFFA3A2AD;
    private static final int REFUSED = 0xFFFF6B5C;

    private static final int BACKGROUND = 0xFF151418;
    private static final int CARD = 0xFF1E1D22;
    private static final int GREEN = 0xFF2DC80E;
    private static final int GREEN_DARK = 0xFF1B7A08;
    private static final String[] BANDS = {"plaine", "pierre", "toxique", "aquatique", "volcanique"};
    private static final Identifier SKY = texture("space");
    private static final Identifier LOCK = Ui.texture("spawner_lock");
    private static final Identifier BOLT = Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
            "textures/gui/fallendor/boost.png");

    private StrataView view;
    private int selected;
    private final double opened = Anim.now();
    /** Quand la vue est arrivee : le boost s'ecoule d'ici jusqu'a la suivante. */
    private long received = Util.getMillis();

    public StrataScreen(StrataView view) {
        super(Component.literal("Strates"), W, H);
        this.view = view;
        this.selected = Math.clamp(view.current() >= 0 ? view.current() : Math.min(view.last(), view.unlocked()), 0,
                Stratum.COUNT - 1);
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/fallendor/strata/" + name + ".png");
    }

    @Override
    public Identifier viewId() {
        return StrataView.ID;
    }

    @Override
    public void accept(StrataView next) {
        this.view = next;
        this.received = Util.getMillis();
    }

    @Override
    protected void build() {
    }

    @Override
    protected float lift() {
        return 6.0f * (1.0f - Anim.easeOut(Anim.progress(opened, 0.25d)));
    }

    // -- La mise en page --------------------------------------------------------------------------

    private static int bandY(int stratum) {
        return CUT_Y + SKY_H + GAP + stratum * (BAND_H + GAP);
    }

    private static int bandH(int stratum) {
        return stratum == Stratum.COUNT - 1 ? LAST_BAND_H : BAND_H;
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float w, float h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private int hoveredBand(double mouseX, double mouseY) {
        for (int stratum = 0; stratum < Stratum.COUNT; stratum++) {
            if (inside(mouseX, mouseY, CUT_X, bandY(stratum), CUT_W, bandH(stratum))) {
                return stratum;
            }
        }
        return -1;
    }

    private boolean open(int stratum) {
        return stratum <= view.unlocked();
    }

    // -- Le dessin --------------------------------------------------------------------------------

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        p.shadow(6, 10, W - 12, H - 8, 18, Paint.alpha(0xFF000000, 0.6f));
        p.framed(0, 0, W, H, 8.0f, BACKGROUND, Ui.Theme.EDGE, 1);
        p.roundGradient(1, 1, W - 2, 44, 7.0f, 0xFF102028, BACKGROUND);
        g.textShaded(Ui.TITLE, "STRATES DE FALLENDOR", MARGIN, 11, 16, 0xFFFFFFFF, 0xFF0B2A36, 1.0f);
        g.text(Ui.BODY, "Ta grotte, ses cinq strates : clique une strate pour la voir", MARGIN, 30, 5.5f,
                Ui.Theme.TEXT2);
        boolean closeHovered = inside(mouseX, mouseY, CLOSE_X, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE);
        p.framed(CLOSE_X, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE, 4.0f, closeHovered ? Ui.RED : 0xFF2A2C31, Ui.Theme.LINE2, 1);
        g.texture(Ui.CLOSE, Math.round(CLOSE_X + 4), Math.round(CLOSE_Y + 4), 8, 8, 32, 32);

        List<Component> tooltip = cut(g, mouseX, mouseY);
        List<Component> details = card(g, mouseX, mouseY);
        List<Component> boost = boost(g, mouseX, mouseY);
        if (tooltip.isEmpty()) {
            tooltip = details.isEmpty() ? boost : details;
        }
        if (!tooltip.isEmpty()) {
            g.tooltip(tooltip);
        }
    }

    /** La coupe de la grotte : rend la bulle de la strate survolee. */
    private List<Component> cut(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        g.texture(SKY, CUT_X, CUT_Y, CUT_W, SKY_H, 416, 26);
        int hovered = hoveredBand(mouseX, mouseY);
        for (int stratum = 0; stratum < Stratum.COUNT; stratum++) {
            Stratum here = Stratum.of(stratum);
            int y = bandY(stratum);
            int h = bandH(stratum);
            g.texture(texture(BANDS[stratum]), CUT_X, y, CUT_W, h, 416, stratum == Stratum.COUNT - 1 ? 43 : 52);
            if (!open(stratum)) {
                g.rect(CUT_X, y, CUT_W, h, 0xB0000000);
            } else if (stratum == hovered && stratum != selected) {
                g.rect(CUT_X, y, CUT_W, h, 0x30FFFFFF);
            }
            if (stratum == selected) {
                g.border(CUT_X - 1, y - 1, CUT_W + 2, h + 2, 1, 0xFF000000 | here.color());
            }
            String label = here.title().toUpperCase(Locale.ROOT);
            g.textShaded(Ui.WIDE, label, CUT_X + 6, y + h / 2.0f - 3.0f, 6.0f, 0xFFFFFFFF, 0xC0000000, 0.8f);
            float right = CUT_X + CUT_W - 6;
            if (!open(stratum)) {
                g.texture(LOCK, Math.round(right - 9), y + h / 2 - 5, 10, 10, 32, 32, 0xFFE0E0E0);
            } else {
                p.dot(right - 4.0f, y + h / 2.0f, 5.0f, 0xC0000000);
                p.check(right - 4.0f, y + h / 2.0f, 6.0f, GREEN);
            }
            if (stratum == view.current()) {
                float tagW = g.width(Ui.PIXEL, "TU ES ICI", 4.5f) + 8;
                p.round(right - 14 - tagW, y + h / 2.0f - 4.5f, tagW, 9, 2.5f, 0xFFFAC400);
                g.text(Ui.PIXEL, "TU ES ICI", right - 10 - tagW, y + h / 2.0f - 2.5f, 4.5f, 0xFF1A1A1A);
            }
        }
        int bottom = bandY(Stratum.COUNT - 1) + LAST_BAND_H;
        g.text(Ui.BODY, "Pioche des dieux : " + (view.pickaxe() > 0 ? "niv. " + view.pickaxe() : "aucune"),
                CUT_X, bottom + 10, 5.5f, view.pickaxe() > 0 ? Ui.Theme.TEXT : Ui.Theme.MUTED);
        g.text(Ui.BODY, "Strates ouvertes : " + (view.unlocked() + 1) + " / " + Stratum.COUNT, CUT_X, bottom + 20,
                5.5f, Ui.Theme.TEXT);
        g.wrapped(Ui.BODY, "Le mur du fond de chaque strate ne cede qu'a la pioche des dieux du bon niveau ; la "
                + "strate suivante reste ouverte pour de bon.", CUT_X, bottom + 34, 5.0f, CUT_W, 7.5f,
                Ui.Theme.MUTED, 4);
        if (hovered < 0) {
            return List.of();
        }
        Stratum here = Stratum.of(hovered);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("Strate " + here.title()).withColor(here.color() & 0xFFFFFF));
        lines.add(open(hovered) ? Component.literal("Ouverte : clique pour la voir").withStyle(ChatFormatting.GREEN)
                : Component.literal("Fermee").withStyle(ChatFormatting.RED));
        return lines;
    }

    /** La fiche de la strate choisie : rend la bulle de ce qui est survole. */
    private List<Component> card(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        Stratum here = Stratum.of(selected);
        int accent = 0xFF000000 | here.color();
        boolean open = open(selected);
        p.framed(CARD_X, CARD_Y, CARD_W, CARD_H, 6.0f, CARD, Ui.Theme.EDGE, 1);
        g.scissor(Math.round(CARD_X), Math.round(CARD_Y), Math.round(CARD_W), 2);
        p.round(CARD_X, CARD_Y, CARD_W, CARD_H, 6.0f, accent);
        g.endScissor();
        float x = CARD_X + 10;
        float y = CARD_Y + 9;
        g.textShaded(Ui.TITLE, "STRATE " + here.title().toUpperCase(Locale.ROOT), x, y, 10.0f, accent,
                Paint.mix(accent, 0xFF000000, 0.6f), 0.7f);
        tag(g, open ? "OUVERTE" : "FERMEE", CARD_X + CARD_W - 10, y + 1, open ? GREEN : Ui.RED, true);
        List<Component> tooltip = new ArrayList<>();
        y += 17;
        // Ce qui l'ouvre : le mur du fond de la strate d'avant.
        if (open) {
            g.text(Ui.BODY, here.wall() > 0 ? "Mur du fond : pioche des dieux niv. " + here.wall()
                    : "La strate la plus profonde", x, y, 5.5f, Ui.Theme.TEXT2);
        } else {
            Stratum before = Stratum.of(selected - 1);
            boolean met = view.pickaxe() >= before.wall();
            g.text(Ui.BODY, "Casse le mur du fond de la strate " + before.title(), x, y, 5.5f, Ui.Theme.TEXT2);
            g.text(Ui.BODY, "Pioche des dieux niv. " + before.wall(), x, y + 8, 5.5f, met ? GREEN : Ui.RED);
            if (tag(g, "OBLIGATOIRE", CARD_X + CARD_W - 10, y + 7, 0xFFEF3926, true)
                    && inside(mouseX, mouseY, CARD_X + CARD_W - 60, y + 6, 50, 10)) {
                tooltip = List.of(Component.literal("Obligatoire").withStyle(ChatFormatting.RED),
                        Component.literal("Pour ouvrir le passage vers cette strate").withStyle(ChatFormatting.GRAY));
            }
            y += 8;
        }
        y += 14;
        // Les minerais, avec leur part des ressources de la strate.
        section(g, "MINERAIS", x, y);
        y += 10;
        float cell = 25.0f;
        int column = 0;
        for (Map.Entry<Resource, Integer> entry : here.resourceChances()) {
            float ix = x + column * cell;
            ItemStack icon = new ItemStack(entry.getKey().state(here.deepslate()).getBlock().asItem());
            g.item(icon, ix + 4, y, 12, false);
            g.centered(Ui.PIXEL, entry.getValue() + "%", ix + 10, y + 14, 4.5f, Ui.Theme.MUTED);
            if (inside(mouseX, mouseY, ix, y, cell, 20)) {
                tooltip = List.of(Component.literal(entry.getKey().label()).withStyle(ChatFormatting.YELLOW),
                        Component.literal(entry.getValue() + " % des ressources, " + entry.getKey().xp()
                                + " XP de Mineur").withStyle(ChatFormatting.GRAY));
            }
            column++;
            if (column == 8) {
                column = 0;
                y += 22;
            }
        }
        y += column == 0 ? 2 : 24;
        // Les geodes : la chance de chaque rarete dans cette strate.
        if (here.resourceChances().stream().anyMatch(entry -> entry.getKey() == Resource.GEODE)) {
            section(g, "GEODES", x, y);
            y += 10;
            float gx = x;
            for (GeodeRarity rarity : GeodeRarity.values()) {
                int weight = rarity.weight(selected);
                if (weight <= 0) {
                    continue;
                }
                p.round(gx, y + 1, 5, 5, 1.0f, 0xFF000000 | rarity.color());
                String text = rarity.label() + " " + weight + "%";
                g.text(Ui.BODY, text, gx + 7, y, 5.0f, Ui.Theme.TEXT);
                gx += 7 + g.width(Ui.BODY, text, 5.0f) + 8;
            }
            y += 14;
        }
        // Les creatures qui arrivent pres du mineur.
        section(g, "CREATURES", x, y);
        y += 10;
        StringBuilder mobs = new StringBuilder();
        for (Map.Entry<Creature, Integer> entry : here.creatureChances()) {
            if (!mobs.isEmpty()) {
                mobs.append(" \u00B7 ");
            }
            mobs.append(entry.getKey().name()).append(' ').append(entry.getValue()).append('%');
        }
        int lines = g.wrapped(Ui.BODY, mobs.toString(), x, y, 5.0f, CARD_W - 20, 7.0f, Ui.Theme.TEXT, 2);
        y += Math.max(1, lines) * 7.0f + 6;
        // L'equipement qui protege de ses dangers.
        section(g, "EQUIPEMENT", x, y);
        if (here.hazard() != Stratum.Hazard.NONE) {
            tag(g, "RECOMMANDE", CARD_X + CARD_W - 10, y - 1, 0xFFFAC400, true);
            if (inside(mouseX, mouseY, CARD_X + CARD_W - 60, y - 2, 50, 10)) {
                tooltip = List.of(Component.literal("Recommande").withStyle(ChatFormatting.GOLD),
                        Component.literal("N'empeche pas d'entrer dans la strate,").withStyle(ChatFormatting.GRAY),
                        Component.literal("mais protege de ses dangers").withStyle(ChatFormatting.GRAY));
            }
        }
        y += 10;
        g.text(Ui.BODY, here.hazard().need(), x, y, 5.5f, Ui.Theme.TEXT);
        y += 8;
        if (here.hazard() != Stratum.Hazard.NONE) {
            boolean ready = view.ready(here.hazard());
            g.text(Ui.BODY, (ready ? "Equipement pret" : "Equipement manquant") + " : " + gear(here.hazard()), x, y,
                    5.0f, ready ? GREEN : Ui.RED);
        }
        // Descendre.
        boolean current = selected == view.current();
        boolean active = open && !current;
        boolean hovered = inside(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H);
        int face = active ? (hovered ? 0xFF35D916 : GREEN) : 0xFF3A3B40;
        p.round(BUTTON_X, BUTTON_Y + 2, BUTTON_W, BUTTON_H, 3.0f, active ? GREEN_DARK : 0xFF26272B);
        p.round(BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H, 3.0f, face);
        g.centered(Ui.WIDE, current ? "TU Y ES" : open ? "DESCENDRE" : "PAS ENCORE OUVERTE",
                BUTTON_X + BUTTON_W / 2.0f, BUTTON_Y + 6, 6.0f, active ? 0xFFFFFFFF : Ui.Theme.MUTED);
        return tooltip;
    }

    // -- Le Filon riche -------------------------------------------------------------------------------

    /** Les secondes de boost qui restent, comptees ici depuis la vue ; rien ne s'ecoule en pause. */
    private int boostLeft() {
        StrataView.Boost boost = view.boost();
        if (!boost.active() || boost.paused()) {
            return boost.left();
        }
        return (int) Math.max(0L, boost.left() - (Util.getMillis() - received) / 1000L);
    }

    /** On peut l'acheter, d'apres la derniere vue. */
    private boolean buyable() {
        return view.boost().available() && !view.boost().active();
    }

    /** La ligne d'etat de la V13 : actif, en pause, ce qu'il donne, ou ce qui l'empeche. */
    private String boostStatus() {
        StrataView.Boost boost = view.boost();
        if (boost.active()) {
            if (boostLeft() <= 0) {
                return "BOOST TERMINE";
            }
            return boost.paused() ? "EN PAUSE : HORS DE TA GROTTE" : "BOOST ACTIF";
        }
        if (boost.available()) {
            return ("Minerais x" + density(boost.density()) + " pendant " + minutes(boost.duration() / 60))
                    .toUpperCase(Locale.ROOT);
        }
        return boost.reason().toUpperCase(Locale.ROOT);
    }

    private int boostColor() {
        StrataView.Boost boost = view.boost();
        if (boost.active()) {
            return boostLeft() <= 0 ? GREY : boost.paused() ? AMBER : PURPLE;
        }
        return boost.available() ? GREY : REFUSED;
    }

    /** Le Filon riche ({@code UIJobsMinerStrata}, « BOOST DE GROTTE ») : rend sa bulle s'il est survole. */
    private List<Component> boost(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        StrataView.Boost boost = view.boost();
        int left = boostLeft();
        int color = boostColor();
        boolean hovered = inside(mouseX, mouseY, BOOST_X, BOOST_Y, BOOST_W, BOOST_H);
        p.framed(BOOST_X, BOOST_Y, BOOST_W, BOOST_H, 5.0f, hovered && buyable() ? 0xFF26252C : CARD,
                Paint.alpha(color, 0.6f), 1);
        p.round(BOOST_X + 7, BOOST_Y + 8, 24, 32, 4.0f, Paint.alpha(color, 0.16f));
        g.texture(BOLT, Math.round(BOOST_X + 13), Math.round(BOOST_Y + 15), 12, 18, 24, 36, color);
        g.text(Ui.WIDE, "BOOST DE GROTTE", BOOST_X + 38, BOOST_Y + 9, 6.0f, 0xFFFFFFFF);
        g.text(Ui.PIXEL, boostStatus(), BOOST_X + 38, BOOST_Y + 20, 4.5f, color);
        float right = BOOST_X + BOOST_W - 8;
        if (boost.active() && left > 0) {
            float barX = BOOST_X + 38;
            float barW = right - 34 - barX;
            p.round(barX, BOOST_Y + 34, barW, 3, 1.5f, 0xFF2A2931);
            p.round(barX, BOOST_Y + 34, barW * Math.min(1.0f, left / (float) Math.max(1, boost.duration())), 3, 1.5f,
                    color);
            g.right(Ui.WIDE, clock(left), right, BOOST_Y + 32, 5.5f, color);
        } else {
            g.text(Ui.BODY, "Cout : " + MoneyFormat.exact(boost.price()) + " $", BOOST_X + 38, BOOST_Y + 33, 5.0f,
                    Ui.Theme.MUTED);
            if (buyable()) {
                float w = 46;
                p.round(right - w, BOOST_Y + 30 + 1.5f, w, 11, 2.5f, Paint.alpha(PURPLE, 0.45f));
                p.round(right - w, BOOST_Y + 30, w, 11, 2.5f, hovered ? 0xFFD0A2FF : PURPLE);
                g.centered(Ui.WIDE, "ACTIVER", right - w / 2.0f, BOOST_Y + 33, 5.0f, 0xFF1A1030);
            }
        }
        if (!hovered) {
            return List.of();
        }
        String density = "x" + density(boost.density());
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("FILON RICHE").withColor(PURPLE & 0xFFFFFF).withStyle(ChatFormatting.BOLD));
        lines.add(Component.literal("Ta grotte contient " + density + " minerais : moins de trajet entre")
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("deux coups de pioche. Les geodes ne changent pas.")
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("Une fleche t'indique la salle secrete la plus proche.")
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("Le temps ne s'ecoule que dans ta grotte.").withStyle(ChatFormatting.GRAY));
        lines.add(row("Duree", minutes(boost.duration() / 60), 0xFFFFFF));
        lines.add(row("Minerais", density, 0xFFFFFF));
        lines.add(row("Reste aujourd'hui", minutes(boost.daily() / 60), boost.daily() > 0 ? 0xFFFFFF : 0xFF6B5C));
        if (boost.active() && left > 0) {
            lines.add(row("Temps restant", clock(left), PURPLE & 0xFFFFFF));
            lines.add(Component.literal(boost.paused() ? "En pause : hors de ta grotte" : "Boost actif")
                    .withColor((boost.paused() ? AMBER : PURPLE) & 0xFFFFFF));
        }
        lines.add(row("Cout", MoneyFormat.exact(boost.price()) + " $", 0xFFFFFF));
        if (buyable()) {
            lines.add(Component.literal("Clique pour l'activer").withStyle(ChatFormatting.GREEN));
        } else if (!boost.active()) {
            lines.add(Component.literal(boost.reason()).withColor(0xFF5A5A));
        }
        return lines;
    }

    private static Component row(String label, String value, int color) {
        return Component.literal(label + " : ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(value).withColor(color));
    }

    /** « 2 », « 1,5 ». */
    private static String density(float density) {
        return density == Math.rint(density) ? String.valueOf((int) density)
                : String.valueOf(density).replace('.', ',');
    }

    /** « 30 min », « 1 h », « 2 h 15 ». */
    private static String minutes(long minutes) {
        if (minutes < 60) {
            return Math.max(minutes, 0L) + " min";
        }
        long hours = minutes / 60;
        long rest = minutes % 60;
        return rest == 0 ? hours + " h" : hours + " h " + (rest < 10 ? "0" : "") + rest;
    }

    /** « 24:13 ». */
    private static String clock(int seconds) {
        return seconds / 60 + ":" + String.format(Locale.ROOT, "%02d", seconds % 60);
    }

    /** Ce que le joueur a, pour l'equipement d'un danger. */
    private String gear(Stratum.Hazard hazard) {
        return switch (hazard) {
            case NONE -> "";
            case GAS -> (view.mask() > 0 ? "masque" : "pas de masque") + ", " + view.filters() + " filtre"
                    + (view.filters() > 1 ? "s" : "");
            case WATER -> view.diving() + "/4 pieces, " + view.oxygen() + " bouteille" + (view.oxygen() > 1 ? "s" : "");
            case HEAT -> view.thermal() + "/4 pieces, " + view.cells() + " cellule" + (view.cells() > 1 ? "s" : "");
        };
    }

    private static void section(UiGraphics g, String label, float x, float y) {
        g.text(Ui.WIDE, label, x, y, 5.0f, Ui.Theme.MUTED);
    }

    /** Une etiquette coloree, alignee a droite sur {@code right} ; rend vrai. */
    private static boolean tag(UiGraphics g, String text, float right, float y, int color, boolean filled) {
        float w = g.width(Ui.PIXEL, text, 4.5f) + 8;
        if (filled) {
            g.paint().round(right - w, y - 1, w, 9, 2.5f, Paint.alpha(color, 0.25f));
        }
        g.text(Ui.PIXEL, text, right - w + 4, y + 1, 4.5f, color);
        return true;
    }

    // -- Les entrees ------------------------------------------------------------------------------

    @Override
    protected boolean backgroundClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        if (inside(mouseX, mouseY, CLOSE_X, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE)) {
            UiScreen.click(1.0f);
            onClose();
            return true;
        }
        int band = hoveredBand(mouseX, mouseY);
        if (band >= 0) {
            selected = band;
            UiScreen.click(1.0f);
            return true;
        }
        if (inside(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H) && open(selected)
                && selected != view.current()) {
            UiScreen.click(1.2f);
            UiClient.send(StrataView.ID, "go", "", selected);
            return true;
        }
        if (inside(mouseX, mouseY, BOOST_X, BOOST_Y, BOOST_W, BOOST_H)) {
            if (buyable()) {
                UiScreen.click(1.2f);
                UiClient.send(StrataView.ID, "boost", "", 0);
            } else {
                UiScreen.click(0.7f);
            }
            return true;
        }
        return false;
    }
}
