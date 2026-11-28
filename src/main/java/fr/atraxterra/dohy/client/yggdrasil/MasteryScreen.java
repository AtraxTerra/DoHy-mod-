package fr.atraxterra.dohy.client.yggdrasil;

import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Popup;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.ViewScreen;
import fr.atraxterra.dohy.palamod.PalaMod;
import fr.atraxterra.dohy.palamod.yggdrasil.MasteryView;
import fr.atraxterra.dohy.util.MoneyFormat;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * L'Atelier des maitrises ({@code YggdrasilScreen} d'Yggdrasil) : l'arbre sur une toile qu'on attrape
 * pour la deplacer et qu'on zoome a la molette, et la fiche du noeud choisi.
 *
 * <p>Au milieu, le coeur ; autour, une voie par metier, ses noeuds relies a angle droit. Un noeud a
 * la forme de son palier (losange, carre au quatrieme, etoile au cinquieme), la couleur de sa voie
 * une fois acquis, et un cadenas tant qu'il n'est pas ouvert. La fiche dit son palier, son cout, ses
 * prerequis ; on le debloque en maintenant le bouton (« MAINTENIR POUR DEBLOQUER... »). La fiche du
 * coeur dit les gemmes, les bonus actifs et la reinitialisation, qui rend toutes les gemmes
 * depensees. Ouvert ailleurs qu'a un atelier, l'arbre est en lecture seule.
 *
 * <p>Les icones, le cadenas, la coche et les formes des noeuds sont les images du jar ; le reste est
 * dessine au style du kit.
 */
public class MasteryScreen extends UiScreen implements ViewScreen<MasteryView> {

    private static final int W = 540;
    private static final int H = 340;
    private static final float MARGIN = 18.0f;
    private static final float CLOSE_X = W - 30.0f;
    private static final float CLOSE_Y = 11.0f;
    private static final float CLOSE_SIZE = 16.0f;
    /** Les gemmes, en haut a droite. */
    private static final float CHIP_W = 124.0f;
    private static final float CHIP_H = 20.0f;
    private static final float CHIP_X = CLOSE_X - 8.0f - CHIP_W;
    private static final float CHIP_Y = 9.0f;
    /** La toile de l'arbre. */
    private static final float CANVAS_X = 12.0f;
    private static final float CANVAS_Y = 46.0f;
    private static final float CANVAS_W = 356.0f;
    private static final float CANVAS_H = 282.0f;
    /** La fiche. */
    private static final float PANEL_X = 376.0f;
    private static final float PANEL_Y = 46.0f;
    private static final float PANEL_W = 152.0f;
    private static final float PANEL_H = 282.0f;
    private static final float PAD = 10.0f;
    private static final float BUTTON_H = 22.0f;
    /** VUE D'ENSEMBLE, en haut a gauche de la toile. */
    private static final float OVERVIEW_X = CANVAS_X + 8.0f;
    private static final float OVERVIEW_Y = CANVAS_Y + 8.0f;
    private static final float OVERVIEW_W = 72.0f;
    private static final float OVERVIEW_H = 13.0f;

    private static final float MIN_ZOOM = 0.3f;
    private static final float MAX_ZOOM = 1.6f;
    /** Le coeur, et les noeuds selon leur palier, en unites de l'arbre. */
    private static final float CORE_SIZE = 46.0f;
    /** Le temps de maintien du bouton DEBLOQUER, en secondes. */
    private static final double HOLD_SECONDS = 0.8d;

    private static final int BACKGROUND = 0xFF121318;
    private static final int CANVAS = 0xFF0A0B0F;
    private static final int PANEL = 0xFF17181D;
    private static final int VIOLET = 0xFFB98BFF;
    private static final int LOCKED_FILL = 0xFF1B1C22;
    private static final int LOCKED_EDGE = 0xFF3A3C45;
    private static final int GREEN = 0xFF2DC80E;
    private static final int RED = 0xFFE5484D;

    private static final Identifier GEM = texture("gem");
    private static final Identifier LOCK = texture("lock");

    /** Le zoom et la place de la toile, gardes d'une ouverture a l'autre. */
    private static float savedZoom = -1.0f;
    private static float savedX;
    private static float savedY;

    /** Le noeud choisi ; {@code null} : le coeur. */
    private String selected;
    private MasteryView view;
    private float zoom;
    private float offsetX;
    private float offsetY;
    /** La toile attrapee : ou, et si elle a bouge (sinon, c'est un clic). */
    private boolean dragging;
    private boolean moved;
    private double pressX;
    private double pressY;
    private double dragged;
    /** Le bouton DEBLOQUER maintenu : pour quel noeud, depuis quand. */
    private String holding;
    private double holdStart;
    /** Le noeud demande, en attendant la reponse du serveur. */
    private String pending;
    /** Le dernier noeud acquis, et quand : il s'illumine un instant. */
    private String flash;
    private double flashAt;
    private final double opened = Anim.now();

    public MasteryScreen(MasteryView view) {
        super(Component.literal("Atelier des maitrises"), W, H);
        this.view = view;
        if (savedZoom > 0.0f) {
            zoom = savedZoom;
            offsetX = savedX;
            offsetY = savedY;
            clamp();
        } else {
            fit();
        }
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "textures/gui/yggdrasil/" + name + ".png");
    }

    private static Identifier shape(int tier, String part) {
        return texture((tier >= 5 ? "star" : tier == 4 ? "square" : "simple") + "_" + part);
    }

    private static float size(int tier) {
        return tier >= 5 ? 40.0f : tier == 4 ? 34.0f : 28.0f;
    }

    @Override
    public Identifier viewId() {
        return MasteryView.ID;
    }

    @Override
    public void accept(MasteryView next) {
        for (MasteryView.Branch branch : next.branches()) {
            for (MasteryView.Node node : branch.nodes()) {
                MasteryView.Node before = view.node(node.id());
                if (node.unlocked() && before != null && !before.unlocked()) {
                    flash = node.id();
                    flashAt = Anim.now();
                }
            }
        }
        this.view = next;
        this.pending = null;
        if (selected != null && next.node(selected) == null) {
            selected = null;
        }
    }

    @Override
    protected void build() {
    }

    @Override
    protected float lift() {
        return 6.0f * (1.0f - Anim.easeOut(Anim.progress(opened, 0.25d)));
    }

    @Override
    public void removed() {
        savedZoom = zoom;
        savedX = offsetX;
        savedY = offsetY;
        super.removed();
    }

    // -- La toile : zoom et deplacement ---------------------------------------------------------

    private float centerX() {
        return CANVAS_X + CANVAS_W / 2.0f + offsetX;
    }

    private float centerY() {
        return CANVAS_Y + CANVAS_H / 2.0f + offsetY;
    }

    private float screenX(int x) {
        return centerX() + x * zoom;
    }

    private float screenY(int y) {
        return centerY() + y * zoom;
    }

    /** Les bornes de l'arbre, coeur compris, en unites de l'arbre : {minX, minY, maxX, maxY}. */
    private float[] bounds() {
        float[] bounds = {-CORE_SIZE / 2.0f, -CORE_SIZE / 2.0f, CORE_SIZE / 2.0f, CORE_SIZE / 2.0f};
        for (MasteryView.Branch branch : view.branches()) {
            for (MasteryView.Node node : branch.nodes()) {
                float half = size(node.tier()) / 2.0f;
                bounds[0] = Math.min(bounds[0], node.x() - half);
                bounds[1] = Math.min(bounds[1], node.y() - half);
                bounds[2] = Math.max(bounds[2], node.x() + half);
                bounds[3] = Math.max(bounds[3], node.y() + half);
            }
        }
        return bounds;
    }

    /** VUE D'ENSEMBLE : tout l'arbre dans la toile. */
    private void fit() {
        float[] bounds = bounds();
        float width = bounds[2] - bounds[0] + 60.0f;
        float height = bounds[3] - bounds[1] + 60.0f;
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, Math.min(CANVAS_W / width, CANVAS_H / height)));
        offsetX = -(bounds[0] + bounds[2]) / 2.0f * zoom;
        offsetY = -(bounds[1] + bounds[3]) / 2.0f * zoom;
    }

    /** L'arbre reste en vue : on ne le pousse pas hors de la toile. */
    private void clamp() {
        float[] bounds = bounds();
        float keep = 40.0f;
        float minX = -bounds[2] * zoom - CANVAS_W / 2.0f + keep;
        float maxX = -bounds[0] * zoom + CANVAS_W / 2.0f - keep;
        float minY = -bounds[3] * zoom - CANVAS_H / 2.0f + keep;
        float maxY = -bounds[1] * zoom + CANVAS_H / 2.0f - keep;
        offsetX = Math.max(Math.min(minX, maxX), Math.min(Math.max(minX, maxX), offsetX));
        offsetY = Math.max(Math.min(minY, maxY), Math.min(Math.max(minY, maxY), offsetY));
    }

    /** Zoome autour du point (x, y) de la toile : ce qui est sous la souris y reste. */
    private void zoomAt(double x, double y, float factor) {
        float next = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * factor));
        if (next == zoom) {
            return;
        }
        double treeX = (x - centerX()) / zoom;
        double treeY = (y - centerY()) / zoom;
        zoom = next;
        offsetX = (float) (x - CANVAS_X - CANVAS_W / 2.0f - treeX * zoom);
        offsetY = (float) (y - CANVAS_Y - CANVAS_H / 2.0f - treeY * zoom);
        clamp();
    }

    private static boolean inCanvas(double x, double y) {
        return x >= CANVAS_X && x < CANVAS_X + CANVAS_W && y >= CANVAS_Y && y < CANVAS_Y + CANVAS_H;
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float w, float h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    /** Le noeud sous ce point de la toile, ou {@code null} ; le coeur rend « ». */
    private String nodeAt(double x, double y) {
        if (!inCanvas(x, y)) {
            return null;
        }
        String found = null;
        for (MasteryView.Branch branch : view.branches()) {
            for (MasteryView.Node node : branch.nodes()) {
                float half = size(node.tier()) * zoom / 2.0f;
                // Un losange, un carre ou une etoile : un disque un peu plus large les couvre.
                if (Math.hypot(x - screenX(node.x()), y - screenY(node.y())) <= half * 0.9f) {
                    found = node.id();
                }
            }
        }
        if (found == null && Math.hypot(x - centerX(), y - centerY()) <= CORE_SIZE * zoom / 2.0f) {
            return "";
        }
        return found;
    }

    // -- L'etat d'un noeud -------------------------------------------------------------------------

    private enum NodeState {
        UNLOCKED, AVAILABLE, REQUIREMENTS, LOCKED
    }

    private static NodeState state(MasteryView.Node node) {
        if (node.unlocked()) {
            return NodeState.UNLOCKED;
        }
        if (!node.parentsMet()) {
            return NodeState.LOCKED;
        }
        return node.requirementsMet() ? NodeState.AVAILABLE : NodeState.REQUIREMENTS;
    }

    /** Pourquoi le noeud ne se debloque pas maintenant, ou {@code null}. */
    private String refusal(MasteryView.Node node) {
        if (node.unlocked()) {
            return "MAITRISE ACQUISE";
        }
        if (!node.parentsMet()) {
            return "DEBLOQUE D'ABORD";
        }
        if (!node.requirementsMet()) {
            return "PREREQUIS NON REMPLIS";
        }
        if (view.gems() < node.price()) {
            return "GEMMES MANQUANTES";
        }
        if (!view.atelier()) {
            return "A L'ATELIER DES MAITRISES";
        }
        return null;
    }

    private String parentNames(MasteryView.Node node) {
        List<String> names = new ArrayList<>();
        for (String parent : node.parents()) {
            MasteryView.Node found = view.node(parent);
            names.add(found == null ? parent : found.name());
        }
        return String.join(" ou ", names);
    }

    // -- Le dessin -------------------------------------------------------------------------------

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        p.shadow(6, 10, W - 12, H - 8, 18, Paint.alpha(0xFF000000, 0.6f));
        p.framed(0, 0, W, H, 8.0f, BACKGROUND, Ui.Theme.EDGE, 1);
        p.roundGradient(1, 1, W - 2, 40, 7.0f, 0xFF221A38, BACKGROUND);
        g.textShaded(Ui.TITLE, "ATELIER DES MAITRISES", MARGIN, 10, 14, 0xFFFFFFFF, 0xFF2A1A52, 1.0f);
        g.text(Ui.BODY, view.atelier() ? "Depense tes gemmes d'arcanium pour renforcer tes metiers"
                        : "Lecture seule : on debloque a l'Atelier des maitrises, au spawn", MARGIN, 28, 5.5f,
                view.atelier() ? Ui.Theme.TEXT2 : Ui.Theme.YELLOW);
        gems(g);
        boolean closeHovered = inside(mouseX, mouseY, CLOSE_X, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE);
        p.framed(CLOSE_X, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE, 4.0f, closeHovered ? Ui.RED : 0xFF2A2C31, Ui.Theme.LINE2, 1);
        g.texture(Ui.CLOSE, Math.round(CLOSE_X + 4), Math.round(CLOSE_Y + 4), 8, 8, 32, 32);

        String hovered = popup == null && !dragging ? nodeAt(mouseX, mouseY) : null;
        canvas(g, hovered, mouseX, mouseY);
        panel(g, mouseX, mouseY);
        holdTick(mouseX, mouseY);
        if (hovered != null && !hovered.isEmpty()) {
            g.tooltip(tooltip(view.node(hovered)));
        }
    }

    /** « TES GEMMES » et leur nombre. */
    private void gems(UiGraphics g) {
        Paint p = g.paint();
        p.framed(CHIP_X, CHIP_Y, CHIP_W, CHIP_H, 5.0f, 0xFF1A1530, Paint.mix(0xFF1A1530, VIOLET, 0.45f), 1);
        p.image(GEM, CHIP_X + 5.0f, CHIP_Y + 3.0f, 14.0f, 14.0f, 0.0f, 0.0f, 64, 64, 64, 64, 0xFFFFFFFF);
        g.text(Ui.WIDE, "TES GEMMES", CHIP_X + 24.0f, CHIP_Y + 7.5f, 4.5f, Ui.Theme.MUTED);
        g.right(Ui.TITLE, String.valueOf(view.gems()), CHIP_X + CHIP_W - 7.0f, CHIP_Y + 4.5f, 10.0f, 0xFFE9DDFF);
    }

    private void canvas(UiGraphics g, String hovered, double mouseX, double mouseY) {
        Paint p = g.paint();
        p.framed(CANVAS_X - 1, CANVAS_Y - 1, CANVAS_W + 2, CANVAS_H + 2, 6.0f, CANVAS, Ui.Theme.EDGE, 1);
        g.scissor((int) CANVAS_X, (int) CANVAS_Y, (int) CANVAS_W, (int) CANVAS_H);
        // Une trame de points qui suit la toile : on voit qu'elle bouge.
        float step = 18.0f;
        float startX = CANVAS_X + ((centerX() - CANVAS_X) % step + step) % step;
        float startY = CANVAS_Y + ((centerY() - CANVAS_Y) % step + step) % step;
        int dot = Paint.alpha(0xFFFFFFFF, 0.05f);
        for (float x = startX; x < CANVAS_X + CANVAS_W; x += step) {
            for (float y = startY; y < CANVAS_Y + CANVAS_H; y += step) {
                p.rect(x, y, 1.0f, 1.0f, dot);
            }
        }
        p.glow(centerX(), centerY(), 120.0f * zoom + 30.0f, Paint.alpha(VIOLET, 0.10f));

        float line = Math.max(1.0f, 2.2f * zoom);
        for (MasteryView.Branch branch : view.branches()) {
            for (MasteryView.Node node : branch.nodes()) {
                NodeState state = state(node);
                int color = switch (state) {
                    case UNLOCKED -> branch.color();
                    case AVAILABLE, REQUIREMENTS -> Paint.alpha(branch.color(), 0.45f);
                    case LOCKED -> 0xFF26282F;
                };
                if (node.parents().isEmpty()) {
                    link(p, centerX(), centerY(), screenX(node.x()), screenY(node.y()), line, color);
                    continue;
                }
                for (String parent : node.parents()) {
                    MasteryView.Node from = view.node(parent);
                    if (from != null) {
                        int linkColor = node.unlocked() && from.unlocked() ? branch.color()
                                : from.unlocked() ? Paint.alpha(branch.color(), 0.45f) : 0xFF26282F;
                        link(p, screenX(from.x()), screenY(from.y()), screenX(node.x()), screenY(node.y()), line,
                                linkColor);
                    }
                }
            }
        }
        for (MasteryView.Branch branch : view.branches()) {
            for (MasteryView.Node node : branch.nodes()) {
                node(g, branch, node, node.id().equals(hovered));
            }
            label(g, branch);
        }
        core(g, "".equals(hovered));
        g.endScissor();

        // Par-dessus la toile : la vue d'ensemble, les gestes, le zoom.
        boolean overview = inside(mouseX, mouseY, OVERVIEW_X, OVERVIEW_Y, OVERVIEW_W, OVERVIEW_H);
        p.framed(OVERVIEW_X, OVERVIEW_Y, OVERVIEW_W, OVERVIEW_H, 3.5f, overview ? 0xFF2A2C31 : 0xE0141519,
                Ui.Theme.LINE2, 1);
        g.centered(Ui.PIXEL, "VUE D'ENSEMBLE", OVERVIEW_X + OVERVIEW_W / 2.0f, OVERVIEW_Y + 4.0f, 4.6f,
                overview ? Ui.Theme.TEXT : Ui.Theme.TEXT2);
        g.text(Ui.PIXEL, "Attrape pour bouger  ·  Scroll pour zoomer", CANVAS_X + 8.0f,
                CANVAS_Y + CANVAS_H - 10.0f, 4.5f, Ui.Theme.DIM);
        g.right(Ui.PIXEL, Math.round(zoom * 100.0f) + " %", CANVAS_X + CANVAS_W - 8.0f, CANVAS_Y + CANVAS_H - 10.0f,
                4.5f, Ui.Theme.DIM);
        if (!view.atelier()) {
            String text = "LECTURE SEULE  ·  DEBLOQUE A L'ATELIER, AU SPAWN";
            float width = g.width(Ui.PIXEL, text, 4.6f) + 14.0f;
            float x = CANVAS_X + CANVAS_W - 8.0f - width;
            p.framed(x, OVERVIEW_Y, width, OVERVIEW_H, 3.5f, 0xE0241E0A, Paint.alpha(Ui.Theme.YELLOW, 0.5f), 1);
            g.centered(Ui.PIXEL, text, x + width / 2.0f, OVERVIEW_Y + 4.0f, 4.6f, Ui.Theme.YELLOW);
        }
        if (view.branches().isEmpty()) {
            g.centered(Ui.BODY, "Aucun arbre : data/dohy/yggdrasil.json manque", CANVAS_X + CANVAS_W / 2.0f,
                    CANVAS_Y + CANVAS_H / 2.0f + 30.0f, 6.0f, Ui.Theme.MUTED);
        }
    }

    /** Un lien a angle droit : le long du plus grand ecart, un coude au milieu, puis l'autre. */
    private static void link(Paint p, float x1, float y1, float x2, float y2, float width, int color) {
        float half = width / 2.0f;
        if (Math.abs(y1 - y2) < 0.5f) {
            p.rect(Math.min(x1, x2) - half, y1 - half, Math.abs(x2 - x1) + width, width, color);
        } else if (Math.abs(x1 - x2) < 0.5f) {
            p.rect(x1 - half, Math.min(y1, y2) - half, width, Math.abs(y2 - y1) + width, color);
        } else if (Math.abs(x2 - x1) >= Math.abs(y2 - y1)) {
            float middle = (x1 + x2) / 2.0f;
            p.rect(Math.min(x1, middle) - half, y1 - half, Math.abs(middle - x1) + width, width, color);
            p.rect(middle - half, Math.min(y1, y2) - half, width, Math.abs(y2 - y1) + width, color);
            p.rect(Math.min(middle, x2) - half, y2 - half, Math.abs(x2 - middle) + width, width, color);
        } else {
            float middle = (y1 + y2) / 2.0f;
            p.rect(x1 - half, Math.min(y1, middle) - half, width, Math.abs(middle - y1) + width, color);
            p.rect(Math.min(x1, x2) - half, middle - half, Math.abs(x2 - x1) + width, width, color);
            p.rect(x2 - half, Math.min(middle, y2) - half, width, Math.abs(y2 - middle) + width, color);
        }
    }

    private void node(UiGraphics g, MasteryView.Branch branch, MasteryView.Node node, boolean hovered) {
        Paint p = g.paint();
        float size = size(node.tier()) * zoom;
        float cx = screenX(node.x());
        float cy = screenY(node.y());
        if (cx + size < CANVAS_X || cx - size > CANVAS_X + CANVAS_W || cy + size < CANVAS_Y
                || cy - size > CANVAS_Y + CANVAS_H) {
            return;
        }
        float left = cx - size / 2.0f;
        float top = cy - size / 2.0f;
        int color = branch.color();
        NodeState state = state(node);
        boolean affordable = view.gems() >= node.price();
        float pulse = Anim.pulse(1.4d);
        int fill;
        int edge;
        int stroke;
        switch (state) {
            case UNLOCKED -> {
                p.glow(cx, cy, size * 0.9f, Paint.alpha(color, 0.28f));
                fill = color;
                edge = Paint.mix(color, 0xFFFFFFFF, 0.45f);
                stroke = Paint.alpha(0xFFFFFFFF, 0.85f);
            }
            case AVAILABLE -> {
                if (affordable) {
                    p.glow(cx, cy, size * 0.85f, Paint.alpha(color, 0.10f + 0.12f * pulse));
                }
                fill = Paint.mix(color, 0xFF000000, 0.62f);
                edge = affordable ? Paint.mix(color, 0xFFFFFFFF, 0.1f + 0.25f * pulse) : Paint.mix(color, 0xFF000000, 0.2f);
                stroke = Paint.alpha(color, 0.9f);
            }
            case REQUIREMENTS -> {
                fill = 0xFF202127;
                edge = Paint.mix(color, LOCKED_EDGE, 0.6f);
                stroke = Paint.alpha(0xFFFFFFFF, 0.15f);
            }
            default -> {
                fill = LOCKED_FILL;
                edge = LOCKED_EDGE;
                stroke = Paint.alpha(0xFFFFFFFF, 0.08f);
            }
        }
        if (hovered) {
            fill = Paint.mix(fill, 0xFFFFFFFF, 0.10f);
        }
        boolean chosen = node.id().equals(selected);
        if (chosen) {
            float ring = size * 1.28f;
            p.image(shape(node.tier(), "edge"), cx - ring / 2.0f, cy - ring / 2.0f, ring, ring, 0.0f, 0.0f, 64, 64, 64,
                    64, Paint.alpha(0xFFFFFFFF, 0.55f + 0.3f * pulse));
        }
        float flashing = node.id().equals(flash) ? 1.0f - Anim.progress(flashAt, 0.9d) : 0.0f;
        if (flashing > 0.0f) {
            p.glow(cx, cy, size * (1.0f + flashing), Paint.alpha(0xFFFFFFFF, 0.6f * flashing));
        }
        p.image(shape(node.tier(), "fill"), left, top, size, size, 0.0f, 0.0f, 64, 64, 64, 64, fill);
        p.image(shape(node.tier(), "edge"), left, top, size, size, 0.0f, 0.0f, 64, 64, 64, 64, edge);
        p.image(shape(node.tier(), "stroke"), left, top, size, size, 0.0f, 0.0f, 64, 64, 64, 64, stroke);
        float icon = size * (node.tier() >= 4 ? 0.46f : 0.5f);
        g.item(node.icon(), cx - icon / 2.0f, cy - icon / 2.0f, icon, false);
        if (state == NodeState.LOCKED || state == NodeState.REQUIREMENTS) {
            // L'icone s'efface sous la forme, et le cadenas dit qu'il n'est pas ouvert.
            p.image(shape(node.tier(), "fill"), left, top, size, size, 0.0f, 0.0f, 64, 64, 64, 64,
                    Paint.alpha(fill, 0.6f));
            float lock = size * 0.32f;
            p.image(LOCK, cx + size * 0.18f, cy + size * 0.14f, lock, lock, 0.0f, 0.0f, 32, 32, 32, 32,
                    state == NodeState.LOCKED ? 0xFF8A8C96 : Paint.mix(color, 0xFFFFFFFF, 0.3f));
        } else if (state == NodeState.UNLOCKED) {
            float badge = size * 0.3f;
            p.dot(cx + size * 0.3f, cy + size * 0.3f, badge / 2.0f + 0.5f, 0xFF0E1A0B);
            p.check(cx + size * 0.3f, cy + size * 0.3f, badge * 0.8f, GREEN);
        }
        if (node.id().equals(pending) || node.id().equals(holding)) {
            p.glow(cx, cy, size, Paint.alpha(color, 0.25f + 0.25f * pulse));
        }
    }

    /** « LA VOIE DU MINEUR », au bout de la voie, au-dela de son dernier noeud. */
    private void label(UiGraphics g, MasteryView.Branch branch) {
        if (branch.nodes().isEmpty() || zoom < 0.38f) {
            return;
        }
        MasteryView.Node last = branch.nodes().get(0);
        for (MasteryView.Node node : branch.nodes()) {
            if (Math.abs(node.x()) + Math.abs(node.y()) > Math.abs(last.x()) + Math.abs(last.y())) {
                last = node;
            }
        }
        String text = branch.name().toUpperCase(Locale.ROOT);
        float textSize = Math.max(4.0f, Math.min(7.0f, 7.5f * zoom));
        float gap = (size(last.tier()) / 2.0f + 12.0f) * zoom;
        float x = screenX(last.x());
        float y = screenY(last.y());
        int color = Paint.mix(branch.color(), 0xFFFFFFFF, 0.2f);
        if (Math.abs(last.x()) >= Math.abs(last.y())) {
            float textY = y - textSize / 2.0f;
            if (last.x() > 0) {
                g.text(Ui.WIDE, text, x + gap, textY, textSize, color);
            } else {
                g.right(Ui.WIDE, text, x - gap, textY, textSize, color);
            }
        } else {
            g.centered(Ui.WIDE, text, x, last.y() < 0 ? y - gap - textSize : y + gap, textSize, color);
        }
    }

    /** Le coeur : la gemme, au milieu de tout. */
    private void core(UiGraphics g, boolean hovered) {
        Paint p = g.paint();
        float size = CORE_SIZE * zoom;
        float cx = centerX();
        float cy = centerY();
        float pulse = Anim.pulse(2.2d);
        p.glow(cx, cy, size * 1.1f, Paint.alpha(VIOLET, 0.18f + 0.1f * pulse));
        int fill = hovered ? 0xFF261D45 : 0xFF1A1430;
        p.round(cx - size / 2.0f, cy - size / 2.0f, size, size, size / 2.0f, fill);
        p.outline(cx - size / 2.0f, cy - size / 2.0f, size, size, size / 2.0f,
                selected == null ? Paint.mix(VIOLET, 0xFFFFFFFF, 0.3f * pulse) : Paint.mix(VIOLET, 0xFF000000, 0.3f),
                selected == null ? 2 : 1);
        float gem = size * 0.62f;
        p.image(GEM, cx - gem / 2.0f, cy - gem / 2.0f, gem, gem, 0.0f, 0.0f, 64, 64, 64, 64, 0xFFFFFFFF);
        if (zoom >= 0.5f) {
            float textSize = Math.max(3.8f, Math.min(5.5f, 5.0f * zoom));
            g.centered(Ui.WIDE, view.coreName().toUpperCase(Locale.ROOT), cx, cy + size / 2.0f + 4.0f * zoom, textSize,
                    Paint.mix(VIOLET, 0xFFFFFFFF, 0.35f));
        }
    }

    // -- La fiche --------------------------------------------------------------------------------

    private void panel(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        p.framed(PANEL_X, PANEL_Y, PANEL_W, PANEL_H, 6.0f, PANEL, Ui.Theme.EDGE, 1);
        MasteryView.Node node = selected == null ? null : view.node(selected);
        if (node == null) {
            corePanel(g, mouseX, mouseY);
            return;
        }
        MasteryView.Branch branch = view.branchOf(node.id());
        int color = branch == null ? VIOLET : branch.color();
        float x = PANEL_X + PAD;
        float w = PANEL_W - 2 * PAD;
        float y = PANEL_Y + PAD;
        g.text(Ui.WIDE, g.fit(Ui.WIDE, (branch == null ? "" : branch.name()).toUpperCase(Locale.ROOT), 4.6f, w), x, y,
                4.6f, Paint.mix(color, 0xFFFFFFFF, 0.2f));
        y += 11.0f;
        int tile = Paint.mix(PANEL, color, 0.22f);
        p.framed(x, y, 28.0f, 28.0f, 5.0f, tile, Paint.mix(tile, color, 0.55f), 1);
        g.item(node.icon(), x + 5.0f, y + 5.0f, 18.0f, false);
        List<String> name = g.wrap(Ui.TITLE, node.name(), 8.0f, w - 34.0f);
        for (int index = 0; index < Math.min(2, name.size()); index++) {
            g.text(Ui.TITLE, name.get(index), x + 34.0f, y + 1.0f + index * 9.5f, 8.0f, Ui.Theme.TEXT);
        }
        String tier = "PALIER " + node.tier();
        float chipY = y + (name.size() > 1 ? 21.0f : 13.0f);
        float chipW = g.width(Ui.WIDE, tier, 4.2f) + 8.0f;
        p.framed(x + 34.0f, chipY, chipW, 9.0f, 2.5f, Paint.mix(PANEL, color, 0.15f), Paint.alpha(color, 0.6f), 1);
        g.text(Ui.WIDE, tier, x + 38.0f, chipY + 2.5f, 4.2f, Paint.mix(color, 0xFFFFFFFF, 0.3f));
        y += 36.0f;

        for (String line : limit(g.wrap(Ui.BODY, node.description(), 5.8f, w), 5)) {
            g.text(Ui.BODY, line, x, y, 5.8f, Ui.Theme.TEXT2);
            y += 8.0f;
        }
        y += 6.0f;
        g.text(Ui.WIDE, "PREREQUIS", x, y, 4.4f, Ui.Theme.MUTED);
        y += 9.0f;
        boolean anything = false;
        for (String requirement : node.requirements()) {
            boolean met = node.requirementsMet();
            mark(p, x + 3.0f, y + 3.0f, met);
            g.text(Ui.BODY, g.fit(Ui.BODY, requirement, 5.5f, w - 10.0f), x + 9.0f, y, 5.5f, met ? Ui.Theme.TEXT2 : RED);
            y += 8.5f;
            anything = true;
        }
        if (!node.parents().isEmpty()) {
            boolean met = node.parentsMet();
            mark(p, x + 3.0f, y + 3.0f, met);
            List<String> lines = g.wrap(Ui.BODY, (met ? "Relie a " : "Debloque d'abord ") + parentNames(node), 5.5f,
                    w - 10.0f);
            for (String line : limit(lines, 2)) {
                g.text(Ui.BODY, line, x + 9.0f, y, 5.5f, met ? Ui.Theme.TEXT2 : RED);
                y += 8.0f;
            }
            y += 0.5f;
            anything = true;
        }
        if (!anything) {
            g.text(Ui.BODY, "Aucun", x, y, 5.5f, Ui.Theme.DIM);
        }

        // Le cout, puis le bouton.
        float costY = PANEL_Y + PANEL_H - PAD - BUTTON_H - 22.0f;
        g.text(Ui.WIDE, "COUT", x, costY + 4.0f, 4.4f, Ui.Theme.MUTED);
        float priceX = x + g.width(Ui.WIDE, "COUT", 4.4f) + 8.0f;
        p.image(GEM, priceX, costY, 13.0f, 13.0f, 0.0f, 0.0f, 64, 64, 64, 64, 0xFFFFFFFF);
        g.text(Ui.TITLE, String.valueOf(node.price()), priceX + 16.0f, costY + 1.5f, 10.0f, 0xFFE9DDFF);
        if (!node.unlocked()) {
            boolean enough = view.gems() >= node.price();
            g.right(Ui.PIXEL, "TU AS " + view.gems(), x + w, costY + 4.5f, 4.6f, enough ? GREEN : RED);
        }
        button(g, node, x, PANEL_Y + PANEL_H - PAD - BUTTON_H, w, mouseX, mouseY, color);
    }

    private static List<String> limit(List<String> lines, int count) {
        if (lines.size() <= count) {
            return lines;
        }
        List<String> cut = new ArrayList<>(lines.subList(0, count));
        cut.set(count - 1, cut.get(count - 1) + "...");
        return cut;
    }

    private static void mark(Paint p, float cx, float cy, boolean met) {
        if (met) {
            p.check(cx, cy, 6.0f, GREEN);
        } else {
            p.cross(cx, cy, 5.5f, RED);
        }
    }

    /** DEBLOQUER (maintenu), MAITRISE ACQUISE, ou la raison du refus. */
    private void button(UiGraphics g, MasteryView.Node node, float x, float y, float w, double mouseX, double mouseY,
                        int color) {
        Paint p = g.paint();
        float middle = x + w / 2.0f;
        String refusal = refusal(node);
        if (node.unlocked()) {
            p.framed(x, y, w, BUTTON_H, 4.0f, 0xFF10200C, Paint.alpha(GREEN, 0.6f), 1);
            float width = g.width(Ui.WIDE, "MAITRISE ACQUISE", 5.0f) + 10.0f;
            p.check(middle - width / 2.0f + 3.0f, y + BUTTON_H / 2.0f, 6.0f, GREEN);
            g.text(Ui.WIDE, "MAITRISE ACQUISE", middle - width / 2.0f + 10.0f, y + BUTTON_H / 2.0f - 2.5f, 5.0f, GREEN);
            return;
        }
        if (node.id().equals(pending)) {
            p.framed(x, y, w, BUTTON_H, 4.0f, Paint.mix(color, 0xFF000000, 0.5f), Paint.alpha(color, 0.8f), 1);
            g.centered(Ui.WIDE, "...", middle, y + BUTTON_H / 2.0f - 2.5f, 5.0f,
                    Paint.alpha(0xFFFFFFFF, 0.5f + 0.5f * Anim.pulse(0.5d)));
            return;
        }
        if (refusal != null) {
            p.framed(x, y, w, BUTTON_H, 4.0f, 0xFF1D1E23, Ui.Theme.LINE2, 1);
            g.centered(Ui.PIXEL, refusal, middle, y + BUTTON_H / 2.0f - 2.5f, 4.8f,
                    "GEMMES MANQUANTES".equals(refusal) || "PREREQUIS NON REMPLIS".equals(refusal) ? RED : Ui.Theme.DIM);
            return;
        }
        boolean over = inside(mouseX, mouseY, x, y, w, BUTTON_H);
        float progress = node.id().equals(holding) ? (float) Math.min(1.0d, (Anim.now() - holdStart) / HOLD_SECONDS)
                : 0.0f;
        p.shadow(x + 1, y + 2, w - 2, BUTTON_H, 5, Paint.alpha(0xFF000000, 0.4f));
        p.roundGradient(x, y, w, BUTTON_H, 4.0f, over ? Paint.mix(color, 0xFFFFFFFF, 0.15f) : color,
                Paint.mix(color, 0xFF000000, 0.45f));
        if (progress > 0.0f) {
            p.round(x, y, w * progress, BUTTON_H, 4.0f, Paint.alpha(0xFFFFFFFF, 0.35f));
        }
        p.outline(x, y, w, BUTTON_H, 4.0f, Paint.alpha(0xFFFFFFFF, over ? 0.45f : 0.25f), 1);
        String label = progress > 0.0f || over ? "MAINTENIR POUR DEBLOQUER..." : "DEBLOQUER";
        float size = progress > 0.0f || over ? 5.0f : 7.0f;
        g.centered(Ui.TITLE, label, middle, y + BUTTON_H / 2.0f - size / 2.0f, size, 0xFFFFFFFF);
    }

    /** La fiche du coeur : les gemmes, les bonus, d'ou viennent les gemmes, la reinitialisation. */
    private void corePanel(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        float x = PANEL_X + PAD;
        float w = PANEL_W - 2 * PAD;
        float y = PANEL_Y + PAD;
        g.text(Ui.WIDE, "COEUR DE L'ATELIER", x, y, 4.6f, Paint.mix(VIOLET, 0xFFFFFFFF, 0.2f));
        y += 11.0f;
        p.image(GEM, x, y, 22.0f, 22.0f, 0.0f, 0.0f, 64, 64, 64, 64, 0xFFFFFFFF);
        String count = String.valueOf(view.gems());
        g.text(Ui.TITLE, count, x + 27.0f, y + 2.0f, 13.0f, 0xFFE9DDFF);
        g.text(Ui.WIDE, view.gems() > 1 ? "GEMMES" : "GEMME", x + 30.0f + g.width(Ui.TITLE, count, 13.0f), y + 7.0f,
                4.6f, Ui.Theme.MUTED);
        y += 26.0f;
        g.text(Ui.BODY, view.unlockedCount() + " / " + view.total() + " maitrises  ·  " + view.spent()
                + (view.spent() > 1 ? " depensees" : " depensee"), x, y, 5.5f, Ui.Theme.TEXT2);
        y += 13.0f;
        g.text(Ui.WIDE, "TES BONUS", x, y, 4.4f, Ui.Theme.MUTED);
        y += 9.0f;
        List<String> bonuses = view.bonuses();
        if (bonuses.isEmpty()) {
            g.text(Ui.BODY, "Aucun pour l'instant", x, y, 5.5f, Ui.Theme.DIM);
            y += 8.0f;
        } else {
            int shown = Math.min(bonuses.size(), 6);
            for (int index = 0; index < shown; index++) {
                String line = bonuses.get(index);
                if (index == shown - 1 && bonuses.size() > shown) {
                    line = "+" + (bonuses.size() - shown + 1) + " autres";
                }
                g.text(Ui.BODY, g.fit(Ui.BODY, line, 5.5f, w), x, y, 5.5f, 0xFFD9CCFF);
                y += 8.0f;
            }
        }
        y += 6.0f;
        g.text(Ui.WIDE, "LES GEMMES", x, y, 4.4f, Ui.Theme.MUTED);
        y += 9.0f;
        for (String line : limit(g.wrap(Ui.BODY, "Une tous les 5 niveaux de metier, une tous les 10 paliers de donjon "
                + "conquis, deux par gardien vaincu, et la pluie d'arcanium du Grand cristal.", 5.0f, w), 4)) {
            g.text(Ui.BODY, line, x, y, 5.0f, Ui.Theme.MUTED);
            y += 7.0f;
        }

        // La reinitialisation, en bas.
        float buttonY = PANEL_Y + PANEL_H - PAD - BUTTON_H;
        List<String> about = limit(g.wrap(Ui.BODY, "Reinitialiser l'arbre te rend toutes les gemmes d'arcanium "
                + "depensees pour repartir sur une nouvelle voie.", 5.0f, w), 3);
        float aboutY = buttonY - 12.0f - about.size() * 7.0f;
        for (int index = 0; index < about.size(); index++) {
            g.text(Ui.BODY, about.get(index), x, aboutY + index * 7.0f, 5.0f, Ui.Theme.MUTED);
        }
        String price = view.resetPrice() <= 0 ? "GRATUITE" : MoneyFormat.exact(view.resetPrice()) + " $";
        String detail = view.resetLimit() > 0 ? price + "  ·  " + view.resets() + " / " + view.resetLimit() : price;
        g.text(Ui.PIXEL, detail, x, buttonY - 9.0f, 4.6f, view.resetPrice() <= 0 ? GREEN : 0xFFE8B13A);
        String refusal = resetRefusal();
        if (refusal != null) {
            p.framed(x, buttonY, w, BUTTON_H, 4.0f, 0xFF1D1E23, Ui.Theme.LINE2, 1);
            g.centered(Ui.PIXEL, refusal, x + w / 2.0f, buttonY + BUTTON_H / 2.0f - 2.5f, 4.8f, Ui.Theme.DIM);
            return;
        }
        boolean over = inside(mouseX, mouseY, x, buttonY, w, BUTTON_H);
        p.shadow(x + 1, buttonY + 2, w - 2, BUTTON_H, 5, Paint.alpha(0xFF000000, 0.4f));
        p.roundGradient(x, buttonY, w, BUTTON_H, 4.0f, over ? 0xFFF25B4A : Ui.Theme.RED, Ui.Theme.RED_DD);
        p.outline(x, buttonY, w, BUTTON_H, 4.0f, Paint.alpha(0xFFFFFFFF, over ? 0.45f : 0.25f), 1);
        g.centered(Ui.TITLE, "REINITIALISER", x + w / 2.0f, buttonY + BUTTON_H / 2.0f - 3.5f, 7.0f, 0xFFFFFFFF);
    }

    /** Pourquoi la reinitialisation ne se peut pas, ou {@code null}. */
    private String resetRefusal() {
        if (view.unlockedCount() == 0) {
            return "RIEN A REINITIALISER";
        }
        if (view.resetLimit() > 0 && view.resets() >= view.resetLimit()) {
            return "LIMITE ATTEINTE";
        }
        if (!view.atelier()) {
            return "A L'ATELIER DES MAITRISES";
        }
        return null;
    }

    private List<Component> tooltip(MasteryView.Node node) {
        List<Component> lines = new ArrayList<>();
        if (node == null) {
            return lines;
        }
        MasteryView.Branch branch = view.branchOf(node.id());
        int color = branch == null ? VIOLET : branch.color();
        lines.add(Component.literal(node.name()).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(color & 0xFFFFFF))));
        lines.add(Component.literal(node.description()));
        lines.add(Component.literal("Palier " + node.tier() + "  ·  " + node.price()
                + (node.price() > 1 ? " gemmes" : " gemme")).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xD9CCFF))));
        String status = switch (state(node)) {
            case UNLOCKED -> "Maitrise acquise";
            case AVAILABLE -> view.gems() >= node.price() ? (view.atelier() ? "Clic : la fiche, puis maintenir pour debloquer"
                    : "A debloquer a l'Atelier des maitrises") : "Gemmes manquantes";
            case REQUIREMENTS -> "Prerequis : " + String.join(", ", node.requirements());
            case LOCKED -> "Debloque d'abord " + parentNames(node);
        };
        lines.add(Component.literal(status).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(
                state(node) == NodeState.UNLOCKED ? 0x2DC80E : state(node) == NodeState.AVAILABLE ? 0xC1C1C1 : 0xE5484D))));
        return lines;
    }

    // -- Les entrees -----------------------------------------------------------------------------

    /** Le bouton du bas de la fiche. */
    private float buttonX() {
        return PANEL_X + PAD;
    }

    private float buttonY() {
        return PANEL_Y + PANEL_H - PAD - BUTTON_H;
    }

    private float buttonW() {
        return PANEL_W - 2 * PAD;
    }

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
        if (inside(mouseX, mouseY, buttonX(), buttonY(), buttonW(), BUTTON_H)) {
            MasteryView.Node node = selected == null ? null : view.node(selected);
            if (node != null) {
                if (refusal(node) == null && !node.id().equals(pending)) {
                    holding = node.id();
                    holdStart = Anim.now();
                    UiScreen.click(0.9f);
                }
            } else if (resetRefusal() == null) {
                UiScreen.click(0.9f);
                String price = view.resetPrice() <= 0 ? "gratuite" : MoneyFormat.exact(view.resetPrice()) + " $";
                openPopup(new Popup(new ItemStack(Items.AMETHYST_SHARD), "Reinitialiser l'arbre ?",
                        view.spent() + (view.spent() > 1 ? " gemmes rendues" : " gemme rendue") + "  ·  " + price,
                        "REINITIALISER", true, () -> UiClient.send(MasteryView.ID, "reset", "", 0)));
            }
            return true;
        }
        if (inside(mouseX, mouseY, OVERVIEW_X, OVERVIEW_Y, OVERVIEW_W, OVERVIEW_H)) {
            UiScreen.click(1.1f);
            fit();
            return true;
        }
        if (inCanvas(mouseX, mouseY)) {
            dragging = true;
            moved = false;
            dragged = 0.0d;
            pressX = mouseX;
            pressY = mouseY;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging) {
            offsetX += (float) (dragX / scale);
            offsetY += (float) (dragY / scale);
            dragged += Math.abs(dragX / scale) + Math.abs(dragY / scale);
            if (dragged > 3.0d) {
                moved = true;
            }
            clamp();
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        holding = null;
        if (dragging) {
            dragging = false;
            if (!moved) {
                String hit = nodeAt(pressX, pressY);
                if (hit != null) {
                    String next = hit.isEmpty() ? null : hit;
                    if (next == null ? selected != null : !next.equals(selected)) {
                        UiScreen.click(1.2f);
                    }
                    selected = next;
                }
            }
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (popup == null && scrollY != 0.0d) {
            double x = designX(mouseX);
            double y = designY(mouseY);
            if (inCanvas(x, y)) {
                zoomAt(x, y, scrollY > 0.0d ? 1.15f : 1.0f / 1.15f);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** Le bouton maintenu : on le lache, on sort du bouton, ou la jauge est pleine et la demande part. */
    private void holdTick(double mouseX, double mouseY) {
        if (holding == null) {
            return;
        }
        MasteryView.Node node = view.node(holding);
        if (node == null || !holding.equals(selected) || refusal(node) != null
                || !inside(mouseX, mouseY, buttonX(), buttonY(), buttonW(), BUTTON_H)) {
            holding = null;
            return;
        }
        if (Anim.now() - holdStart >= HOLD_SECONDS) {
            pending = holding;
            holding = null;
            UiScreen.click(1.5f);
            UiClient.send(MasteryView.ID, "unlock", node.id(), 0);
        }
    }
}
