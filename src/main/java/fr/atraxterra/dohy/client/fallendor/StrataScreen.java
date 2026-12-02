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
import fr.atraxterra.dohy.fallendor.DoHyFallendor;
import fr.atraxterra.dohy.fallendor.GeodeRarity;
import fr.atraxterra.dohy.fallendor.Resource;
import fr.atraxterra.dohy.fallendor.Stratum;
import fr.atraxterra.dohy.fallendor.StrataView;
import fr.atraxterra.dohy.underground.DoHyUnderground;
import fr.atraxterra.dohy.util.MoneyFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * L'ecran des strates de la V13 ({@code UIJobsMinerStrata} de JobsReborn 1.111.1), refait d'apres la
 * capture du joueur et les mesures du jar.
 *
 * <ul>
 *   <li>a gauche, la fiche de la strate choisie : « STRATE 1 », sa bande, son nom en grand, sa
 *       description, puis une liste qui defile : les prerequis (« ACCESSIBLE A TOUS », ou le mur a
 *       percer et la pioche qu'il faut), l'equipement conseille contre ses dangers, le boost de grotte
 *       (le Filon riche), les minerais en losanges, les geodes, les creatures ; en bas, « SE TELEPORTER
 *       au point d'acces central » ;</li>
 *   <li>a droite, la carte : le ciel et les cinq bandes de la grotte (la strate choisie en couleur,
 *       les autres presque eteintes), leurs losanges relies en pointilles, l'etiquette rouge de la
 *       strate choisie, l'anneau qui bat sur celle ou se trouve le joueur, les chaines et le cadenas
 *       de celles qu'il n'a pas encore ouvertes.</li>
 * </ul>
 */
public class StrataScreen extends UiScreen implements ViewScreen<StrataView> {

    /**
     * Les mesures sont celles du jar, en pixels d'un ecran de 1920 x 1080 ou le fond de l'ecran fait
     * 1704 x 944 : {@code S} les ramene a la maquette, 600 unites de large.
     */
    private static final float S = 600.0f / 1704.0f;
    private static final int W = 600;
    private static final int H = 332;
    private static final int COUNT = Stratum.COUNT;
    /** Les polices de la V13 se posent en haut d'une ligne d'une fois et demie leur taille. */
    private static final float LEAD = 0.25f;

    // -- La fiche, a gauche : 472 x 888, a 28 du bord du fond
    private static final float PANEL_X = 28 * S;
    private static final float PANEL_Y = 28 * S;
    private static final float PANEL_W = 472 * S;
    /** La liste qui defile s'arrete a 800 de la fiche ; sa barre de defilement est a 486. */
    private static final float LIST_BOTTOM = PANEL_Y + 800 * S;
    private static final float LIST_RIGHT = PANEL_X + 500 * S;
    private static final float SCROLL_X = PANEL_X + 486 * S;
    /** « SE TELEPORTER » : 462 x 54, a 5 et 829 de la fiche, et ses liserets de 5 pixels. */
    private static final float BUTTON_X = PANEL_X + 5 * S;
    private static final float BUTTON_Y = PANEL_Y + 829 * S;
    private static final float BUTTON_W = 462 * S;
    private static final float BUTTON_H = 54 * S;
    private static final float EDGE = 5 * S;

    // -- La carte, a droite : 1166 x 944, apres un trait de 10
    private static final float SEPARATOR_X = 528 * S;
    private static final float MAP_X = 538 * S;
    private static final float MAP_W = 1166 * S;
    /** Le ciel fait 70 pixels, puis chaque strate 874 / 5. */
    private static final float SKY = 70 * S;
    private static final float BAND = 874.0f / COUNT * S;
    /** Les peintures des bandes partent de 24 du bord du fond, sur 1680 : la carte en montre la droite. */
    private static final float ART_X = 24 * S;
    private static final float ART_W = 1680 * S;
    /** Les losanges : leur abscisse depuis le bord du fond, leur hauteur sur 200 de bande. */
    private static final float[] NODE_X = {866, 788, 908, 825, 884};
    private static final float[] NODE_Y = {123, 80, 85, 89, 83};
    private static final float CLOSE_X = 1653 * S;
    private static final float CLOSE_Y = 29 * S;
    private static final float CLOSE_SIZE = 24 * S;

    // -- Les couleurs de la V13
    private static final int BACKGROUND = 0xFF1E1D23;
    private static final int BORDER = 0xFF40404D;
    private static final int MAP = 0xFF15151B;
    private static final int HEADER = 0xFF44434F;
    private static final int HEADER_SHADE = 0xFF2C2B36;
    private static final int ROW = 0xFF272731;
    private static final int GREEN = 0xFF53AE10;
    private static final int GREEN_SHADE = 0xFF3F8A0A;
    private static final int RED = 0xFFEF3926;
    private static final int GLOW_RED = 0xFFE80400;
    private static final int BLUE = 0xFF58A6FF;
    private static final int AMBER = 0xFFFFB31A;
    private static final int LABEL = 0xFFBBBAC0;
    private static final int LIGHT = 0xFFD2D2D6;
    private static final int MUTED = 0xFF8B8A96;
    private static final int DASH = 0xFF3A393F;
    private static final int TILE = 0xFF3A3A44;
    private static final int TILE_HOVER = 0xFF4C4C58;
    private static final int CARD_SHADE = 0xFF17171E;
    private static final int CARD_HOVER = 0xFF2E2E39;
    private static final int TRACK = 0xFF2C2B36;
    private static final int THUMB_HOVER = 0xFFB4B4BE;
    private static final int ARROW_LINE = 0xFF8F2217;
    /** Les couleurs du boost de la V13 : actif, en pause, disponible, empeche. */
    private static final int PURPLE = 0xFFC084FC;
    private static final int GREY = 0xFFA3A2AD;
    private static final int REFUSED = 0xFFFF6B5C;
    /** Les boutons de Paladium : la face, le liseret du haut, celui du bas, ceux des cotes. */
    private static final int[] BUTTON_RED = {0xFFEF3926, 0xFFFF847B, 0xFF92130C, 0xFFDD2B1D};
    private static final int[] BUTTON_GREEN = {0xFF25E251, 0xFF7FFF7B, 0xFF34920C, 0xFF57BE13};
    private static final int[] BUTTON_GREY = {0xFFA7A7A7, 0xFFD9D9D9, 0xFF5B5B5B, 0xFFB4B4B4};

    private static final String[] BANDS = {"plaine", "pierre", "toxique", "aquatique", "volcanique"};
    private static final Identifier SPACE = texture("strata/map_space");
    private static final Identifier SEPARATOR = texture("strata/separator");
    private static final Identifier VIGNETTE = texture("vignette");
    private static final Identifier CHAINS = texture("strata/chains");
    private static final Identifier LOCK = texture("strata/lock");
    private static final Identifier CHECK = texture("strata/check");
    private static final Identifier TAG = texture("strata/tag_point");
    private static final Identifier ARROW = texture("strata/arrow");
    private static final Identifier DIAMOND = texture("diamond");
    private static final Identifier RING = texture("diamond_ring");
    private static final Identifier GLOW = texture("glow");
    private static final Identifier BOLT = texture("boost");

    /** Un prerequis ou une piece d'equipement : son nom, rempli ou non, son objet, sa bulle. */
    private record Row(String label, boolean met, Item icon, List<Component> tip) {
    }

    /** Une case de la grille des minerais ou des geodes : son objet, son nom, sa chance, sa bulle. */
    private record Tile(ItemStack icon, String name, String chance, List<Component> tip) {
    }

    private StrataView view;
    private int selected;
    private final double opened = Anim.now();
    /** Quand la vue est arrivee : le boost s'ecoule d'ici jusqu'a la suivante. */
    private long received = Util.getMillis();
    /** Les animations de la carte : l'eclat de chaque bande, sa selection et son survol (0 a 1). */
    private final float[] fade = new float[COUNT];
    private final float[] chosen = new float[COUNT];
    private final float[] hover = new float[COUNT];
    private long frame = Util.getMillis();
    /** La largeur de l'etiquette rouge : celle du plus long nom de strate. */
    private float tagWidth = 293 * S;
    /** La liste de la fiche : son haut, ou elle en est, la hauteur de ce qu'elle contient. */
    private float listTop = LIST_BOTTOM;
    private float scroll;
    private float content;
    private boolean dragging;
    private float grab;
    /** Le bouton d'achat du Filon riche, la ou la liste l'a dessine ; sa largeur est nulle s'il n'y est pas. */
    private float buyX;
    private float buyY;
    private float buyW;
    private float buyH;

    public StrataScreen(StrataView view) {
        super(Component.literal("Strates"), W, H);
        this.view = view;
        this.selected = Math.clamp(view.current() >= 0 ? view.current() : Math.min(view.last(), view.unlocked()), 0,
                COUNT - 1);
        for (int stratum = 0; stratum < COUNT; stratum++) {
            fade[stratum] = stratum == selected ? 1.0f : 0.1f;
            chosen[stratum] = stratum == selected ? 1.0f : 0.0f;
        }
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/fallendor/" + name + ".png");
    }

    private static Identifier band(int stratum) {
        return texture("strata/map_" + BANDS[stratum]);
    }

    /** Le portrait d'une creature, rendu depuis son modele par tools/fallendor_assets.py. */
    private static Identifier portrait(Creature creature) {
        return texture("mobs/" + creature.dungeon().name().toLowerCase(Locale.ROOT) + "_"
                + creature.kind().name().toLowerCase(Locale.ROOT));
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

    private static float bandTop(int stratum) {
        return SKY + stratum * BAND;
    }

    /** La peinture d'une bande deborde de 40 pixels sur la suivante (un fondu), sauf la derniere. */
    private static float artHeight(int stratum) {
        return (stratum == COUNT - 1 ? 200 : 240) * BAND / 200.0f;
    }

    private static float nodeX(int stratum) {
        return NODE_X[stratum] * S;
    }

    private static float nodeY(int stratum) {
        return bandTop(stratum) + NODE_Y[stratum] * BAND / 200.0f;
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float w, float h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private static boolean overClose(double mouseX, double mouseY) {
        return inside(mouseX, mouseY, CLOSE_X - EDGE, CLOSE_Y - EDGE, CLOSE_SIZE + 2 * EDGE, CLOSE_SIZE + 2 * EDGE);
    }

    private int hoveredBand(double mouseX, double mouseY) {
        if (overClose(mouseX, mouseY)) {
            return -1;
        }
        for (int stratum = 0; stratum < COUNT; stratum++) {
            if (inside(mouseX, mouseY, MAP_X, bandTop(stratum), MAP_W, BAND)) {
                return stratum;
            }
        }
        return -1;
    }

    private boolean open(int stratum) {
        return stratum <= view.unlocked();
    }

    private static int accent(Stratum stratum) {
        return 0xFF000000 | stratum.color();
    }

    /** L'acceleration des survols de la V13 (QUART_INOUT, 150 ms). */
    private static float ease(float t) {
        return t < 0.5f ? 8.0f * t * t * t * t : 1.0f - (float) Math.pow(-2.0f * t + 2.0f, 4) / 2.0f;
    }

    /** Les bandes s'allument et s'eteignent, les losanges se choisissent et se survolent. */
    private void animate(double mouseX, double mouseY) {
        long now = Util.getMillis();
        float seconds = Math.min(0.1f, (now - frame) / 1000.0f);
        frame = now;
        float light = 1.0f - (float) Math.pow(0.6d, seconds * 60.0f);
        float pick = 1.0f - (float) Math.pow(0.5d, seconds * 60.0f);
        int over = hoveredBand(mouseX, mouseY);
        for (int stratum = 0; stratum < COUNT; stratum++) {
            fade[stratum] += ((stratum == selected ? 1.0f : 0.1f) - fade[stratum]) * light;
            chosen[stratum] += ((stratum == selected ? 1.0f : 0.0f) - chosen[stratum]) * pick;
            float step = seconds / 0.15f;
            hover[stratum] = stratum == over ? Math.min(1.0f, hover[stratum] + step)
                    : Math.max(0.0f, hover[stratum] - step);
        }
    }

    // -- Le dessin --------------------------------------------------------------------------------

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        animate(mouseX, mouseY);
        Paint p = g.paint();
        p.shadow(6, 10, W - 12, H - 8, 18, Paint.alpha(0xFF000000, 0.6f));
        p.round(0, 0, W, H, 3.0f, BACKGROUND);
        p.rect(SEPARATOR_X, 0, 10 * S, H, BORDER);
        List<Component> tooltip = map(g, mouseX, mouseY);
        List<Component> side = panel(g, mouseX, mouseY);
        if (!side.isEmpty()) {
            tooltip = side;
        }
        boolean closeHovered = overClose(mouseX, mouseY);
        bevel(p, CLOSE_X, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE, BUTTON_RED, closeHovered ? 1.0f : 0.0f);
        p.cross(CLOSE_X + CLOSE_SIZE / 2.0f, CLOSE_Y + CLOSE_SIZE / 2.0f, 14 * S, 0xFFFFFFFF);
        p.outline(0, 0, W, H, 3.0f, BORDER, 1);
        if (!tooltip.isEmpty()) {
            g.tooltip(tooltip);
        }
    }

    /** Une forme posee en son centre, carree. */
    private static void centered(Paint p, Identifier texture, int side, float cx, float cy, float size, int color) {
        p.image(texture, cx - size / 2.0f, cy - size / 2.0f, size, size, 0, 0, side, side, side, side, color);
    }

    /** Un rectangle aux coins rognes de la V13 ({@code NotchedRectNode}), son ombre dessous. */
    private static void notched(Paint p, float x, float y, float w, float h, int face, int shade) {
        if (shade != 0) {
            notch(p, x, y + EDGE, w, h, shade);
        }
        notch(p, x, y, w, h, face);
    }

    private static void notch(Paint p, float x, float y, float w, float h, int color) {
        p.rect(x + EDGE, y, w - 2 * EDGE, h, color);
        p.rect(x, y + EDGE, EDGE, h - 2 * EDGE, color);
        p.rect(x + w - EDGE, y + EDGE, EDGE, h - 2 * EDGE, color);
    }

    /** Un bouton de Paladium ({@code ButtonNode}) : sa face et ses liserets, eclaircis au survol. */
    private static void bevel(Paint p, float x, float y, float w, float h, int[] colors, float hovered) {
        float light = 0.18f * hovered;
        p.rect(x, y, w, h, Paint.mix(colors[0], 0xFFFFFFFF, light));
        p.rect(x, y - EDGE, w, EDGE, Paint.mix(colors[1], 0xFFFFFFFF, light));
        p.rect(x, y + h, w, EDGE, Paint.mix(colors[2], 0xFFFFFFFF, light));
        p.rect(x - EDGE, y, EDGE, h, Paint.mix(colors[3], 0xFFFFFFFF, light));
        p.rect(x + w, y, EDGE, h, Paint.mix(colors[3], 0xFFFFFFFF, light));
    }

    /** Un nom coupe a la largeur donnee : « BUISSON.. » comme dans la V13. */
    private static String fit(UiGraphics g, String text, float size, float width) {
        if (g.width(Ui.PIXEL, text, size) <= width) {
            return text;
        }
        String cut = text;
        while (cut.length() > 1 && g.width(Ui.PIXEL, cut + "..", size) > width) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut.trim() + "..";
    }

    // -- La carte ---------------------------------------------------------------------------------

    /** La carte des strates : rend la bulle d'une strate fermee survolee. */
    private List<Component> map(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        float names = 0.0f;
        for (Stratum stratum : Stratum.values()) {
            names = Math.max(names, g.width(Ui.WIDE, stratum.label().toUpperCase(Locale.ROOT), 37 * S));
        }
        tagWidth = Math.max(293 * S, names + 37 * S);
        p.rect(MAP_X, 0, MAP_W, H, MAP);
        g.scissor((int) Math.ceil(MAP_X), 0, (int) MAP_W, H);
        p.image(SPACE, ART_X, 0, ART_W, 105 * S, 0, 0, 960, 60, 960, 60, 0xFFFFFFFF);
        for (int stratum = 0; stratum < COUNT; stratum++) {
            int tall = stratum == COUNT - 1 ? 100 : 120;
            p.image(band(stratum), ART_X, bandTop(stratum), ART_W, artHeight(stratum), 0, 0, 960, tall, 960, tall,
                    Paint.alpha(0xFFFFFFFF, fade[stratum]));
        }
        for (int stratum = 2; stratum < COUNT; stratum++) {
            p.image(SEPARATOR, ART_X, bandTop(stratum), ART_W, 48 * BAND / 200.0f, 0, 0, 960, 24, 960, 24,
                    0xFFFFFFFF);
        }
        p.image(VIGNETTE, MAP_X, 0, MAP_W, H, 0, 0, 480, 270, 480, 270, 0xFFFFFFFF);
        dashes(p);
        for (int stratum = 0; stratum < COUNT; stratum++) {
            node(g, stratum);
        }
        g.endScissor();
        int over = hoveredBand(mouseX, mouseY);
        if (over <= 0 || open(over)) {
            return List.of();
        }
        Stratum before = Stratum.of(over - 1);
        return tip("STRATE " + Stratum.of(over).label().toUpperCase(Locale.ROOT), accent(Stratum.of(over)),
                colored("Verrouillee", AMBER),
                gray("Perce le mur du fond de la strate " + over + " avec la pioche"),
                gray("des dieux niv. " + before.wall() + " pour l'ouvrir."));
    }

    /** Les pointilles d'un losange au suivant, sous les losanges. */
    private static void dashes(Paint p) {
        float dot = 3.5f * S;
        float step = 10.0f * S;
        float carry = 0.0f;
        for (int stratum = 0; stratum < COUNT - 1; stratum++) {
            float x0 = nodeX(stratum);
            float y0 = nodeY(stratum);
            float dx = nodeX(stratum + 1) - x0;
            float dy = nodeY(stratum + 1) - y0;
            float length = (float) Math.sqrt(dx * dx + dy * dy);
            float at = carry;
            while (at < length) {
                float t = at / length;
                p.rect(x0 + dx * t - dot / 2.0f, y0 + dy * t - dot / 2.0f, dot, dot, DASH);
                at += step;
            }
            carry = at - length;
        }
    }

    /**
     * Le losange d'une strate ({@code MinerStratumNode}) : l'etiquette rouge de la strate choisie (sombre
     * au survol), son halo et ses anneaux, l'anneau qui bat la ou est le joueur, « STRATE » et son nom ;
     * une strate fermee a ses chaines et son cadenas.
     */
    private void node(UiGraphics g, int stratum) {
        Paint p = g.paint();
        boolean locked = !open(stratum);
        float over = ease(hover[stratum]);
        float pick = chosen[stratum];
        float lit = Math.max(over, pick);
        float cx = nodeX(stratum);
        float cy = nodeY(stratum);
        float shift = locked ? 0.0f : pick;
        float textX = cx + (85.0f + 20.4f * shift) * S;
        float tagX = cx + (76.0f + 9.5f * shift) * S;
        float ribbon = Math.max(over * 0.9f, pick);
        int text = Paint.mix(0xFF15151B, 0xFFFFFFFF, locked ? 0.45f + 0.25f * lit : 0.6f + 0.4f * lit);
        if (ribbon > 0.0f) {
            int color = Paint.alpha(Paint.mix(BACKGROUND, RED, shift), 0.85f * ribbon);
            p.image(TAG, tagX - 34.45f * S, cy - 34.5f * S, 34.45f * S, 68.9f * S, 0, 0, 32, 64, 32, 64, color);
            p.rect(tagX, cy - 34.5f * S, tagWidth, 68.9f * S, color);
        }
        if (!locked) {
            if (stratum == view.current()) {
                float phase = (Util.getMillis() % 1800L) / 1800.0f;
                float size = (52.0f + 44.0f * (1.0f - (float) Math.pow(1.0f - phase, 3))) * S;
                centered(p, RING, 64, cx, cy, size, Paint.alpha(RED, 0.9f * (1.0f - phase)));
            }
            if (pick > 0.0f) {
                centered(p, GLOW, 128, cx, cy, 150 * S, Paint.alpha(GLOW_RED, 0.85f * pick));
                centered(p, RING, 64, cx, cy, 64.8f * (0.8f + 0.2f * pick) * S, Paint.alpha(RED, 0.73f * pick));
            }
            int face = Paint.mix(Paint.mix(BACKGROUND, 0xFFFFFFFF, over), RED, pick);
            centered(p, DIAMOND, 64, cx, cy, 48.6f * S, Paint.alpha(face, 0.46f - 0.28f * over * (1.0f - pick)));
            centered(p, RING, 64, cx, cy, 48.6f * S,
                    Paint.alpha(Paint.mix(0xFF8A8A8A, 0xFFFFFFFF, over), 0.58f + 0.22f * over));
            int core = Paint.mix(Paint.mix(0xFF49484D, 0xFFFFFFFF, over), RED, pick);
            centered(p, DIAMOND, 64, cx, cy, 23.5f * S, Paint.alpha(core, 1.0f - 0.05f * over));
        }
        float small = 18 * S;
        float large = 37 * S;
        String name = Stratum.of(stratum).label().toUpperCase(Locale.ROOT);
        g.text(Ui.WIDE, "STRATE", textX, cy - 33 * S + LEAD * small, small, text);
        g.text(Ui.WIDE, name, textX + 2 * S, cy - 20.2f * S + LEAD * large, large, text);
        g.text(Ui.WIDE, name, textX, cy - 20.2f * S + LEAD * large, large, text);
        if (locked) {
            float k = 874.0f / COUNT / 200.0f;
            g.scissor((int) Math.ceil(MAP_X), Math.round(bandTop(stratum)), (int) MAP_W,
                    Math.round(artHeight(stratum)));
            p.image(CHAINS, cx - 1008.6f * k * S, cy - 176.0f * k * S, 2017.2f * k * S, 362.3f * k * S, 0, 0, 1008,
                    181, 1008, 181, Paint.alpha(0xFFFFFFFF, 0.75f + 0.15f * over));
            g.endScissor();
            p.image(LOCK, cx - 20.35f * S, cy - 21.164f * S, 40.7f * S, 42.328f * S, 0, 0, 48, 50, 48, 50,
                    Paint.mix(LIGHT, 0xFFFFFFFF, over));
        }
    }

    // -- La fiche ---------------------------------------------------------------------------------

    /** La fiche de la strate choisie : rend la bulle de ce qui est survole. */
    private List<Component> panel(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        Stratum here = Stratum.of(selected);
        boolean open = open(selected);
        float x = PANEL_X;
        // « STRATE 1 » : l'espace de la police large est etroit, le chiffre est pose a part.
        float label = 14 * S;
        float ly = PANEL_Y + 5.5f * S + LEAD * label;
        g.text(Ui.WIDE, "STRATE", x, ly, label, LABEL);
        g.text(Ui.WIDE, String.valueOf(selected + 1), x + g.width(Ui.WIDE, "STRATE", label) + 0.45f * label, ly, label,
                LABEL);
        // Sa bande : le milieu de la peinture de la carte, assombri et sous cadenas si elle est fermee.
        float top = PANEL_Y + 48 * S;
        float wide = PANEL_W;
        float tall = 128 * S;
        int painted = selected == COUNT - 1 ? 100 : 120;
        p.image(band(selected), x, top, wide, tall, 295.625f, 0, 369, 100, 960, painted, 0xFFFFFFFF);
        if (!open) {
            p.rect(x, top, wide, tall, Paint.alpha(0xFF000000, 0.55f));
        }
        float corner = 6 * S;
        p.rect(x, top, corner, corner, BACKGROUND);
        p.rect(x + wide - corner, top, corner, corner, BACKGROUND);
        p.rect(x, top + tall - corner, corner, corner, BACKGROUND);
        p.rect(x + wide - corner, top + tall - corner, corner, corner, BACKGROUND);
        if (!open) {
            p.image(LOCK, x + 215.65f * S, PANEL_Y + 90.8f * S, 40.7f * S, 42.4f * S, 0, 0, 48, 50, 48, 50,
                    0xFFFFFFFF);
        }
        // Son nom en grand, sa description.
        float big = 32 * S;
        List<String> title = g.wrap(Ui.TITLE, here.heading().toUpperCase(Locale.ROOT), big, wide);
        for (int line = 0; line < title.size(); line++) {
            g.text(Ui.TITLE, title.get(line), x, PANEL_Y + (182 + 40 * line) * S + LEAD * big, big, 0xFFFFFFFF);
        }
        float body = 13 * S;
        List<String> text = g.wrap(Ui.BODY, here.description(), body, wide);
        float below = 200 + 40 * title.size();
        for (int line = 0; line < text.size(); line++) {
            g.text(Ui.BODY, text.get(line), x, PANEL_Y + (below + 19 * line) * S + LEAD * body, body, GREY);
        }
        listTop = PANEL_Y + (float) Math.ceil((below + 19 * text.size() + 17) / 4.0f) * 4 * S;
        List<Component> tooltip = list(g, mouseX, mouseY, here, open);
        List<Component> button = button(g, mouseX, mouseY, open);
        return tooltip.isEmpty() ? button : tooltip;
    }

    /** Un intertitre de la liste : la barre grise aux coins rognes, son mot. */
    private static void header(UiGraphics g, String label, float x, float y) {
        notched(g.paint(), x, y, PANEL_W, 30 * S, HEADER, HEADER_SHADE);
        float size = 16 * S;
        float ty = y + 3 * S + LEAD * size;
        g.text(Ui.WIDE, label, x + 12 * S + S, ty, size, 0xFFFFFFFF);
        g.text(Ui.WIDE, label, x + 12 * S, ty, size, 0xFFFFFFFF);
    }

    /** Une ligne de prerequis ou d'equipement : verte et cochee si elle est remplie. */
    private static float row(UiGraphics g, Row row, float x, float y) {
        Paint p = g.paint();
        notched(p, x, y, PANEL_W, 34 * S, row.met() ? GREEN : ROW, row.met() ? GREEN_SHADE : 0);
        float size = 14 * S;
        float textX = x + 16 * S;
        if (row.icon() != null) {
            g.item(new ItemStack(row.icon()), x + 12 * S, y + 5 * S, 24 * S, false);
            textX = x + 46 * S;
        }
        int color = row.met() || row.icon() != null ? 0xFFFFFFFF : MUTED;
        g.text(Ui.WIDE, row.label(), textX, y + 6.5f * S + LEAD * size, size, color);
        if (row.met()) {
            p.image(CHECK, x + 442 * S, y + 11 * S, 14 * S, 12 * S, 0, 0, 56, 48, 56, 48, 0xFFFFFFFF);
        } else if (row.icon() == null) {
            p.image(LOCK, x + 441 * S, y + 9.5f * S, 14 * S, 15 * S, 0, 0, 48, 50, 48, 50, MUTED);
        }
        return y + (row.met() ? 50 : 46) * S;
    }

    /** La liste qui defile : prerequis, equipement, boost, minerais, geodes, creatures. */
    private List<Component> list(UiGraphics g, double mouseX, double mouseY, Stratum here, boolean open) {
        Paint p = g.paint();
        float x = PANEL_X;
        float shown = LIST_BOTTOM - listTop;
        boolean inList = inside(mouseX, mouseY, 0, listTop, LIST_RIGHT, shown);
        List<Component> tooltip = List.of();
        buyW = 0.0f;
        g.scissor(0, (int) Math.ceil(listTop), (int) Math.ceil(LIST_RIGHT), (int) Math.floor(shown));
        float y = listTop - scroll;

        // Ce qui ouvre la strate.
        header(g, "PREREQUIS", x, y);
        y += 46 * S;
        for (Row row : requirements(here, open)) {
            if (inList && inside(mouseX, mouseY, x, y, PANEL_W, 34 * S)) {
                tooltip = row.tip();
            }
            y = row(g, row, x, y);
        }
        y += 12 * S;

        // L'equipement qui protege de ses dangers.
        List<Row> gear = gear(here);
        if (!gear.isEmpty()) {
            header(g, "RECOMMANDE", x, y);
            y += 46 * S;
            for (Row row : gear) {
                if (inList && inside(mouseX, mouseY, x, y, PANEL_W, 34 * S)) {
                    tooltip = row.tip();
                }
                y = row(g, row, x, y);
            }
            y += 12 * S;
        }

        // Le Filon riche.
        List<Component> boost = boost(g, mouseX, mouseY, x, y, inList);
        if (!boost.isEmpty()) {
            tooltip = boost;
        }
        y += 130 * S;

        // Les minerais et les geodes, en losanges.
        List<Tile> ores = ores(here);
        if (!ores.isEmpty()) {
            header(g, "MINERAIS", x, y);
            List<Component> hit = tiles(g, ores, mouseX, mouseY, x, y + 50 * S, inList);
            if (!hit.isEmpty()) {
                tooltip = hit;
            }
            y += (50 + (ores.size() + 5) / 6 * 108 + 7) * S;
        }
        List<Tile> geodes = geodes(here);
        if (!geodes.isEmpty()) {
            header(g, "GEODES", x, y);
            List<Component> hit = tiles(g, geodes, mouseX, mouseY, x, y + 50 * S, inList);
            if (!hit.isEmpty()) {
                tooltip = hit;
            }
            y += (50 + (geodes.size() + 5) / 6 * 108 + 7) * S;
        }

        // Les creatures qui arrivent pres du mineur.
        List<Map.Entry<Creature, Integer>> mobs = here.creatureChances();
        if (!mobs.isEmpty()) {
            header(g, "MOBS", x, y);
            for (int index = 0; index < mobs.size(); index++) {
                Map.Entry<Creature, Integer> entry = mobs.get(index);
                float cx = x + index % 4 * 121 * S;
                float cy = y + (46 + index / 4 * 112) * S;
                boolean hovered = inList && inside(mouseX, mouseY, cx, cy, 109 * S, 100 * S);
                if (hovered) {
                    p.rect(cx, cy + 6 * S, 109 * S, 100 * S, CARD_SHADE);
                }
                p.rect(cx, cy, 109 * S, 100 * S, hovered ? CARD_HOVER : ROW);
                p.image(portrait(entry.getKey()), cx + 31.5f * S, cy + 16 * S, 46 * S, 46 * S, 0, 0, 64, 64, 64, 64,
                        0xFFFFFFFF);
                String name = entry.getKey().name().toUpperCase(Locale.ROOT);
                float size = 12 * S;
                g.centered(Ui.PIXEL, fit(g, name, size, 97 * S), cx + 54.5f * S, cy + 77.5f * S + LEAD * size, size,
                        LIGHT);
                if (hovered) {
                    tooltip = tip(name, accent(here), row("Apparition", entry.getValue() + " %", 0xFFFFFF));
                }
            }
            y += (46 + (mobs.size() + 3) / 4 * 112 + 7) * S;
        }
        g.endScissor();

        content = y + scroll - listTop;
        scroll = Math.clamp(scroll, 0.0f, Math.max(0.0f, content - shown));
        if (content > shown) {
            float thumb = Math.max(80 * S, shown * shown / content);
            float at = listTop + (shown - thumb) * (scroll / Math.max(1.0f, content - shown));
            boolean hot = dragging || inside(mouseX, mouseY, SCROLL_X - 8 * S, at, 16 * S, thumb);
            p.rect(SCROLL_X - 2 * S, listTop, 4 * S, shown, TRACK);
            p.rect(SCROLL_X - 2 * S, at, 4 * S, thumb, hot ? THUMB_HOVER : MUTED);
        }
        return tooltip;
    }

    /** Ce qui ouvre la strate choisie. */
    private List<Row> requirements(Stratum here, boolean open) {
        int accent = accent(here);
        if (selected == 0) {
            return List.of(new Row("ACCESSIBLE A TOUS", true, null, tip("ACCESSIBLE A TOUS", accent,
                    colored("Rempli", GREEN), gray("La premiere strate est ouverte a tous les mineurs."))));
        }
        Stratum before = Stratum.of(selected - 1);
        boolean pickaxe = open || view.pickaxe() >= before.wall();
        String wall = "PERCER LE MUR DE LA STRATE " + selected;
        String tool = "PIOCHE DES DIEUX NIV. " + before.wall();
        return List.of(
                new Row(wall, open, null, tip(wall, accent, status(open),
                        gray("Obligatoire pour ouvrir le passage vers cette strate."),
                        gray("Le mur du fond de la strate " + selected + " ne cede qu'a la pioche des dieux."))),
                new Row(tool, pickaxe, null, tip(tool, accent, status(pickaxe),
                        gray("Obligatoire pour ouvrir le passage vers cette strate."),
                        gray("Ta pioche des dieux : " + (view.pickaxe() > 0 ? "niv. " + view.pickaxe() : "aucune")))));
    }

    private static Component status(boolean met) {
        return met ? colored("Rempli", GREEN) : colored("Manquant", RED);
    }

    /** L'equipement conseille contre les dangers de la strate, et ce que le joueur en a. */
    private List<Row> gear(Stratum here) {
        int accent = accent(here);
        String need = here.hazard().need();
        return switch (here.hazard()) {
            case NONE -> List.of();
            case GAS -> List.of(
                    gear("MASQUE A GAZ", DoHyUnderground.GAS_MASK.get(), view.mask() > 0, accent, need),
                    gear("FILTRES A GAZ (" + view.filters() + ")", DoHyFallendor.GAS_FILTER.get(), view.filters() > 0,
                            accent, need));
            case WATER -> List.of(
                    gear("SCAPHANDRE (" + view.diving() + "/4)", DoHyFallendor.DIVING_HELMET.get(), view.diving() >= 4,
                            accent, need),
                    gear("BOUTEILLES D'OXYGENE (" + view.oxygen() + ")", DoHyFallendor.OXYGEN_BOTTLE.get(),
                            view.oxygen() > 0, accent, need));
            case HEAT -> List.of(
                    gear("COMBINAISON THERMIQUE (" + view.thermal() + "/4)", DoHyFallendor.THERMAL_CHESTPLATE.get(),
                            view.thermal() >= 4, accent, need),
                    gear("CELLULES DE REFROIDISSEMENT (" + view.cells() + ")", DoHyFallendor.COOLING_CELL.get(),
                            view.cells() > 0, accent, need));
        };
    }

    private static Row gear(String label, Item item, boolean met, int accent, String need) {
        return new Row(label, met, item, tip(label, accent,
                met ? colored("Equipement pret", GREEN) : colored("Conseille", BLUE),
                gray("N'empeche pas d'entrer dans la strate, mais protege de ses dangers."), gray(need)));
    }

    /** Les minerais de la strate, des plus frequents aux plus rares, avec leur chance et leur experience. */
    private List<Tile> ores(Stratum here) {
        List<Tile> tiles = new ArrayList<>();
        for (Map.Entry<Resource, Float> entry : here.resourceShares()) {
            Resource resource = entry.getKey();
            if (resource == Resource.GEODE) {
                continue;
            }
            String name = resource.label().toUpperCase(Locale.ROOT);
            String chance = percent(entry.getValue());
            tiles.add(new Tile(new ItemStack(resource.state(here.deepslate()).getBlock().asItem()), name, chance,
                    tip(name, accent(here), row("Apparition", chance.replace("%", " %"), 0xFFFFFF),
                            row("XP de Mineur", String.valueOf(resource.xp()), 0xFFFFFF))));
        }
        return tiles;
    }

    /** Les geodes de la strate : la part de chaque rarete dans ses ressources. */
    private List<Tile> geodes(Stratum here) {
        float share = 0.0f;
        for (Map.Entry<Resource, Float> entry : here.resourceShares()) {
            if (entry.getKey() == Resource.GEODE) {
                share = entry.getValue();
            }
        }
        int total = 0;
        for (GeodeRarity rarity : GeodeRarity.values()) {
            total += rarity.weight(selected);
        }
        List<Tile> tiles = new ArrayList<>();
        if (share <= 0 || total <= 0) {
            return tiles;
        }
        for (GeodeRarity rarity : GeodeRarity.values()) {
            int weight = rarity.weight(selected);
            if (weight <= 0) {
                continue;
            }
            String chance = percent(share * weight / (float) total);
            String name = rarity.label().toUpperCase(Locale.ROOT);
            tiles.add(new Tile(new ItemStack(DoHyFallendor.geode(rarity)), name, chance,
                    tip("GEODE " + name, 0xFF000000 | rarity.color(), row("Apparition", chance.replace("%", " %"),
                            0xFFFFFF), row("Parmi les geodes", weight * 100 / total + " %", 0xFFFFFF))));
        }
        return tiles;
    }

    /** « 12% », « 1,4% ». */
    private static String percent(float value) {
        if (value >= 10.0f || value == Math.rint(value)) {
            return Math.round(value) + "%";
        }
        return String.format(Locale.ROOT, "%.1f", value).replace('.', ',') + "%";
    }

    /** Une grille de losanges ({@code MinerOreNode}), six par rangee : rend la bulle de la case survolee. */
    private List<Component> tiles(UiGraphics g, List<Tile> tiles, double mouseX, double mouseY, float x, float y,
                                  boolean inList) {
        Paint p = g.paint();
        List<Component> tooltip = List.of();
        float side = 70 * S;
        for (int index = 0; index < tiles.size(); index++) {
            Tile tile = tiles.get(index);
            float tx = x + (1 + index % 6 * 80) * S;
            float ty = y + index / 6 * 108 * S;
            float cx = tx + side / 2.0f;
            float cy = ty + side / 2.0f;
            boolean hovered = inList && inside(mouseX, mouseY, tx, ty, side, 90 * S);
            if (hovered) {
                centered(p, GLOW, 128, cx, cy, 140 * S, Paint.alpha(0xFFFFFFFF, 0.28f));
            }
            centered(p, DIAMOND, 64, cx, cy, side, hovered ? TILE_HOVER : TILE);
            if (hovered) {
                centered(p, RING, 64, cx, cy, side, Paint.alpha(0xFFFFFFFF, 0.7f));
                float size = 15 * S;
                g.centered(Ui.PIXEL, tile.chance(), cx + 0.5f * S, cy - size / 2.0f + S, size, 0x80000000);
                g.centered(Ui.PIXEL, tile.chance(), cx, cy - size / 2.0f, size, 0xFFFFFFFF);
                tooltip = tile.tip();
            } else {
                g.item(tile.icon(), cx - 14 * S, cy - 14 * S, 28 * S, false);
            }
            float size = 11 * S;
            g.centered(Ui.PIXEL, fit(g, tile.name(), size, 72 * S), cx, ty + 80 * S + LEAD * size, size,
                    Paint.alpha(0xFFFFFFFF, hovered ? 1.0f : 0.6f));
        }
        return tooltip;
    }

    /** « SE TELEPORTER au point d'acces central », ou ce qui l'empeche. */
    private List<Component> button(UiGraphics g, double mouseX, double mouseY, boolean open) {
        Paint p = g.paint();
        boolean current = selected == view.current();
        boolean active = open && !current;
        boolean hovered = open && inside(mouseX, mouseY, BUTTON_X - EDGE, BUTTON_Y - EDGE, BUTTON_W + 2 * EDGE,
                BUTTON_H + 2 * EDGE);
        bevel(p, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H, !open ? BUTTON_GREY : current ? BUTTON_GREEN : BUTTON_RED,
                hovered ? 1.0f : 0.0f);
        String title = current ? "STRATE ACTUELLE" : open ? "SE TELEPORTER" : "VERROUILLEE";
        String sub = current ? "TU ES ICI" : open ? "AU POINT D'ACCES CENTRAL" : "REMPLIS LES PREREQUIS OBLIGATOIRES";
        float big = 19 * S;
        float small = 11 * S;
        float ty = BUTTON_Y + 8 * S + LEAD * big;
        g.text(Ui.PIXEL, title, BUTTON_X + 15 * S + S, ty + S, big, Paint.alpha(0xFF000000, 0.4f));
        g.text(Ui.PIXEL, title, BUTTON_X + 15 * S, ty, big, 0xFFFFFFFF);
        g.text(Ui.BODY, sub, BUTTON_X + 15 * S, BUTTON_Y + 30 * S + LEAD * small, small, 0xFFFFFFFF);
        if (active) {
            p.rect(BUTTON_X + 413 * S, BUTTON_Y + 15 * S, S, 24 * S, ARROW_LINE);
            p.image(ARROW, BUTTON_X + 435 * S, BUTTON_Y + 16.5f * S, 12 * S, 21 * S, 0, 0, 24, 42, 24, 42, 0xFFFFFFFF);
        }
        return List.of();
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
                return "Boost termine";
            }
            return boost.paused() ? "En pause : hors de ta grotte" : "Boost actif";
        }
        if (boost.available()) {
            return "Minerais x" + density(boost.density()) + " pendant " + minutes(boost.duration() / 60);
        }
        return boost.reason();
    }

    private int boostColor() {
        StrataView.Boost boost = view.boost();
        if (boost.active()) {
            return boostLeft() <= 0 ? GREY : boost.paused() ? AMBER : PURPLE;
        }
        return boost.available() ? GREY : REFUSED;
    }

    /**
     * Le boost de grotte de la V13 (« BOOST DE GROTTE ») : l'eclair, « FILON RICHE », son etat, et a
     * droite le temps qui reste ou le bouton d'achat a son prix. Rend sa bulle s'il est survole.
     */
    private List<Component> boost(UiGraphics g, double mouseX, double mouseY, float x, float y, boolean inList) {
        Paint p = g.paint();
        StrataView.Boost boost = view.boost();
        header(g, "BOOST DE GROTTE", x, y);
        float top = y + 46 * S;
        float tall = 60 * S;
        notched(p, x, top, PANEL_W, tall, ROW, 0);
        int left = boostLeft();
        boolean running = boost.active() && left > 0;
        int color = boostColor();
        p.image(BOLT, x + 16 * S, top + 18 * S, 16 * S, 24 * S, 0, 0, 24, 36, 24, 36, running ? PURPLE : MUTED);
        float name = 14 * S;
        float small = 11 * S;
        g.text(Ui.WIDE, "FILON RICHE", x + 48 * S, top + 10.5f * S + LEAD * name, name, 0xFFFFFFFF);
        g.text(Ui.BODY, boostStatus(), x + 48 * S, top + 35.5f * S + LEAD * small, small, color);
        float right = x + 456 * S;
        float middle = top + 30 * S;
        if (running) {
            g.right(Ui.WIDE, clock(left), right, middle - name / 2.0f, name, PURPLE);
        } else {
            String price = MoneyFormat.exact(boost.price()) + " $";
            float size = 16 * S;
            float icon = size * 2.0f / 3.0f;
            buyW = 10 * S + icon + 6 * S + g.width(Ui.PIXEL, price, size) + 10 * S;
            buyH = 30 * S;
            buyX = right - buyW;
            buyY = middle - buyH / 2.0f;
            boolean hot = buyable() && inList && inside(mouseX, mouseY, buyX - EDGE, buyY - EDGE, buyW + 2 * EDGE,
                    buyH + 2 * EDGE);
            bevel(p, buyX, buyY, buyW, buyH, buyable() ? BUTTON_RED : BUTTON_GREY, hot ? 1.0f : 0.0f);
            p.image(BOLT, buyX + 10 * S, middle - size / 2.0f, icon, size, 0, 0, 24, 36, 24, 36, 0xFFFFFFFF);
            float tx = buyX + 10 * S + icon + 6 * S;
            g.text(Ui.PIXEL, price, tx + S, middle - size / 2.0f + S, size, Paint.alpha(0xFF000000, 0.4f));
            g.text(Ui.PIXEL, price, tx, middle - size / 2.0f, size, 0xFFFFFFFF);
        }
        if (!inList || !inside(mouseX, mouseY, x, top, PANEL_W, tall)) {
            return List.of();
        }
        String density = "x" + density(boost.density());
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("FILON RICHE").withColor(PURPLE & 0xFFFFFF).withStyle(ChatFormatting.BOLD));
        lines.add(gray("Ta grotte contient " + density + " minerais : moins de trajet entre"));
        lines.add(gray("deux coups de pioche. Les geodes ne changent pas."));
        lines.add(gray("Une fleche t'indique la salle secrete la plus proche."));
        lines.add(gray("Le temps ne s'ecoule que dans ta grotte."));
        lines.add(row("Duree", minutes(boost.duration() / 60), 0xFFFFFF));
        lines.add(row("Minerais", density, 0xFFFFFF));
        lines.add(row("Reste aujourd'hui", minutes(boost.daily() / 60), boost.daily() > 0 ? 0xFFFFFF : 0xFF6B5C));
        if (running) {
            lines.add(row("Temps restant", clock(left), PURPLE & 0xFFFFFF));
            lines.add(colored(boost.paused() ? "En pause : hors de ta grotte" : "Boost actif",
                    boost.paused() ? AMBER : PURPLE));
        }
        lines.add(row("Cout", MoneyFormat.exact(boost.price()) + " $", 0xFFFFFF));
        if (buyable()) {
            lines.add(Component.literal("Clique sur le prix pour l'activer").withStyle(ChatFormatting.GREEN));
        } else if (!boost.active()) {
            lines.add(colored(boost.reason(), 0xFFFF5A5A));
        }
        return lines;
    }

    // -- Les bulles -------------------------------------------------------------------------------

    private static List<Component> tip(String title, int accent, Component... lines) {
        List<Component> out = new ArrayList<>();
        out.add(Component.literal(title).withColor(accent & 0xFFFFFF).withStyle(ChatFormatting.BOLD));
        out.addAll(List.of(lines));
        return out;
    }

    private static Component gray(String text) {
        return Component.literal(text).withStyle(ChatFormatting.GRAY);
    }

    private static Component colored(String text, int color) {
        return Component.literal(text).withColor(color & 0xFFFFFF);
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

    // -- Les entrees ------------------------------------------------------------------------------

    @Override
    protected boolean backgroundClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        if (overClose(mouseX, mouseY)) {
            UiScreen.click(1.0f);
            onClose();
            return true;
        }
        int band = hoveredBand(mouseX, mouseY);
        if (band >= 0) {
            if (band != selected) {
                selected = band;
                scroll = 0.0f;
            }
            UiScreen.click(1.0f);
            return true;
        }
        float shown = LIST_BOTTOM - listTop;
        boolean inList = inside(mouseX, mouseY, 0, listTop, LIST_RIGHT, shown);
        if (inList && buyW > 0.0f && inside(mouseX, mouseY, buyX - EDGE, buyY - EDGE, buyW + 2 * EDGE,
                buyH + 2 * EDGE)) {
            if (buyable()) {
                UiScreen.click(1.2f);
                UiClient.send(StrataView.ID, "boost", "", 0);
            } else {
                UiScreen.click(0.7f);
            }
            return true;
        }
        if (content > shown && inside(mouseX, mouseY, SCROLL_X - 8 * S, listTop, 16 * S, shown)) {
            float thumb = Math.max(80 * S, shown * shown / content);
            float at = listTop + (shown - thumb) * (scroll / Math.max(1.0f, content - shown));
            grab = mouseY >= at && mouseY < at + thumb ? (float) mouseY - at : thumb / 2.0f;
            dragging = true;
            drag(mouseY);
            return true;
        }
        if (inside(mouseX, mouseY, BUTTON_X - EDGE, BUTTON_Y - EDGE, BUTTON_W + 2 * EDGE, BUTTON_H + 2 * EDGE)
                && open(selected) && selected != view.current()) {
            UiScreen.click(1.2f);
            UiClient.send(StrataView.ID, "go", "", selected);
            return true;
        }
        return false;
    }

    /** La barre de defilement tiree : le haut de son curseur suit la souris. */
    private void drag(double mouseY) {
        float shown = LIST_BOTTOM - listTop;
        float thumb = Math.max(80 * S, shown * shown / content);
        float room = Math.max(1.0f, shown - thumb);
        float at = Math.clamp((float) mouseY - grab - listTop, 0.0f, room);
        scroll = at / room * Math.max(0.0f, content - shown);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging) {
            drag(designY(event.y()));
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        return super.mouseReleased(event);
    }

    /** La molette sur la liste la fait defiler. */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double x = designX(mouseX);
        double y = designY(mouseY);
        if (inside(x, y, 0, listTop, LIST_RIGHT, LIST_BOTTOM - listTop)) {
            float max = Math.max(0.0f, content - (LIST_BOTTOM - listTop));
            scroll = (float) Math.clamp(scroll - scrollY * 36.0d * S, 0.0d, max);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
