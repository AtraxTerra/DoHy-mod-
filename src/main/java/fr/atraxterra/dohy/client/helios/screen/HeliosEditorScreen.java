package fr.atraxterra.dohy.client.helios.screen;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.helios.Helios;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HeliosHud;
import fr.atraxterra.dohy.client.helios.hud.HudAnchor;
import fr.atraxterra.dohy.client.helios.hud.HudPainter;
import fr.atraxterra.dohy.client.helios.hud.HudPlacement;
import fr.atraxterra.dohy.client.helios.hud.HudStyles;
import fr.atraxterra.dohy.client.helios.hud.HudWidget;
import fr.atraxterra.dohy.client.helios.module.HudModule;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * L'editeur du HUD de Helios ({@code UIHeliosHudEditor} du jar) : les widgets des modules actifs a
 * leur place, que l'on glisse (avec le magnetisme et la grille), agrandit a la molette, aligne,
 * repartit, superpose et verrouille ; un menu au clic droit, le tiroir « Ajouter un widget », les
 * calques, l'aide des raccourcis, annuler et retablir.
 *
 * <p>Les widgets se dessinent en pixels d'interface, comme en jeu ; l'habillage de l'editeur (barre
 * d'outils, panneaux, menus) dans une maquette a l'echelle de la fenetre, comme les ecrans du kit.
 *
 * <p>Ecarts avec le jar : la barre d'outils est en bas (la boussole occupe le haut de l'ecran) ; les
 * raccourcis sont fixes (les lettres suivent la disposition du clavier) ; la superposition passe par
 * Page haut et Page bas, l'alignement par Alt et les fleches ; « Reglages » ouvre la page du module dans
 * le menu, qui revient ici en se fermant.
 */
public final class HeliosEditorScreen extends Screen {

    private static final double MARGIN = 4.0d;
    private static final double GAP = 2.0d;
    private static final double MAGNET = 4.0d;
    private static final double GRID = 8.0d;
    private static final int UNDO_LIMIT = 64;
    private static final long MERGE_MILLIS = 700L;
    private static final float PREVIEW_ALPHA = 0.6f;
    private static final int BAD = 0xFFFF7A80;
    private static final int BAD_FILL = 0x665A2A30;
    private static final float BUTTON = 16.0f;
    private static final float PANEL_WIDTH = 150.0f;
    private static final float TOOLBAR_HEIGHT = 20.0f;

    private static final Identifier ICON_ADD = icon("add");
    private static final Identifier ICON_LAYERS = icon("layers");
    private static final Identifier ICON_MODULES = icon("modules");
    private static final Identifier ICON_UNDO = icon("undo");
    private static final Identifier ICON_REDO = icon("redo");
    private static final Identifier ICON_GRID = icon("grid");
    private static final Identifier ICON_MAGNET = icon("magnet");
    private static final Identifier ICON_OVERLAP = icon("overlap");
    private static final Identifier ICON_RESET = icon("reset");
    private static final Identifier ICON_EYE = icon("eye");
    private static final Identifier ICON_EYE_CLOSED = icon("eye_closed");
    private static final Identifier ICON_LOCK = icon("lock");
    private static final Identifier ICON_LOCK_OPEN = icon("lock_open");
    private static final Identifier ICON_CLOSE = icon("close");
    private static final Identifier ICON_CHEVRON = icon("chevron_right");

    private static final String[][] HINTS = {{"GLISSER", "Deplacer"}, {"MAJ", "Sans magnetisme"},
        {"MOLETTE", "Taille"}, {"CLIC DROIT", "Menu"}, {"DOUBLE-CLIC", "Reglages"}, {"F1", "Tous les raccourcis"}};
    /** L'aide des raccourcis : « # » ouvre un groupe. */
    private static final String[][] HELP_LEFT = {{"#", "Edition"}, {"Ctrl+Z", "Annuler"}, {"Ctrl+Y", "Retablir"},
        {"N", "Ajouter un widget"}, {"Suppr", "Masquer la selection"}, {"Ctrl+Maj+L", "Verrouiller la position"},
        {"L", "Calques"}, {"H", "Afficher les masques"}, {"Entree", "Reglages"}, {"Ctrl+A", "Tout selectionner"},
        {"F1", "Aide des raccourcis"}, {"#", "Position"}, {"Fleches", "Decaler d'un pixel"},
        {"Maj+Fleches", "Decaler de 8 pixels"}, {"Alt+H", "Centrer horizontalement"},
        {"Alt+V", "Centrer verticalement"}};
    private static final String[][] HELP_RIGHT = {{"Alt+Fleches", "Aligner la selection"}, {"#", "Superposition"},
        {"Page haut", "Avancer"}, {"Page bas", "Reculer"}, {"Maj+Page haut", "Premier plan"},
        {"Maj+Page bas", "Arriere-plan"}, {"#", "Apparence"}, {"Ctrl+0", "Echelle a 100 %"},
        {"Ctrl+Alt+C", "Copier l'apparence"}, {"Ctrl+Alt+V", "Coller l'apparence"}, {"#", "Affichage"},
        {"G", "Grille"}, {"M", "Magnetisme"}, {"C", "Chevauchement"}, {"Echap", "Terminer"}};
    private static final String MOUSE_HELP = "Souris : glisser pour deplacer, Maj pour placer sans magnetisme, molette "
            + "pour la taille, Ctrl pour ajouter a la selection, clic droit pour le menu, double-clic pour les "
            + "reglages. Les lettres suivent la disposition de ton clavier.";

    /** L'apparence copiee, gardee d'une ouverture a l'autre. */
    private static JsonObject clipboard;

    private enum Panel { NONE, ADD, LAYERS, HELP }

    private enum Drag { NONE, PENDING, MOVE, MARQUEE, ROW_PENDING, ROW }

    private enum Side { LEFT, CENTER_X, RIGHT, TOP, CENTER_Y, BOTTOM }

    /** Une zone cliquable de l'habillage, en unites de maquette. */
    private record Hit(float x, float y, float w, float h, Runnable click, Runnable twice, boolean sound) {
        boolean contains(double px, double py) {
            return px >= x && py >= y && px < x + w && py < y + h;
        }
    }

    /** L'etat des widgets pour annuler : leur place, leur apparence et l'etat de leur module. */
    private record Snapshot(Map<HeliosModule, JsonObject> layouts, Map<HeliosModule, Boolean> enabled) {
    }

    /** Une ligne du menu contextuel. */
    private record Item(String label, String keys, Runnable action, List<Item> children, String blocked,
                        boolean checked, boolean separated) {

        static Item of(String label, String keys, Runnable action) {
            return new Item(label, keys, action, List.of(), null, false, false);
        }

        static Item group(String label, List<Item> children) {
            return new Item(label, "", null, children, null, false, false);
        }

        Item blockedIf(boolean condition, String reason) {
            return condition ? new Item(label, keys, action, children, reason, checked, separated) : this;
        }

        Item tick(boolean value) {
            return new Item(label, keys, action, children, blocked, value, separated);
        }

        Item separate() {
            return new Item(label, keys, action, children, blocked, checked, true);
        }
    }

    private HeliosModule focus;
    private boolean opened;

    /** Les widgets dessines a cette image, de l'arriere au premier plan. */
    private final List<HudWidget> drawn = new ArrayList<>();
    /** Ceux qui, masques en jeu pour l'instant, se dessinent en apercu. */
    private final Set<HudWidget> hidden = new HashSet<>();
    private final Set<HudWidget> liveBefore = new HashSet<>();
    private final Set<HudWidget> previewed = new HashSet<>();
    private final Set<HudWidget> selection = new LinkedHashSet<>();
    private HudWidget hovered;

    private Drag drag = Drag.NONE;
    private double pressX;
    private double pressY;
    private double dragX;
    private double dragY;
    private boolean marqueeAdd;
    private final Map<HudWidget, double[]> origins = new LinkedHashMap<>();
    private final Map<HudWidget, HudPlacement> before = new HashMap<>();
    private Snapshot pressSnapshot;
    private double guideX = Double.NaN;
    private double guideY = Double.NaN;
    private boolean overlapping;
    private HudWidget rowWidget;
    private float rowPressY;
    private int rowTarget = -1;
    private final List<HudWidget> layerRows = new ArrayList<>();
    private final List<Float> rowTops = new ArrayList<>();

    private final Deque<Snapshot> undoStack = new ArrayDeque<>();
    private final Deque<Snapshot> redoStack = new ArrayDeque<>();
    private String lastMerge = "";
    private long lastMergeAt;

    /** Pixels physiques par unite de maquette, pixels d'interface par unite, et la maquette entiere. */
    private float unit = 3.0f;
    private float k = 1.0f;
    private float cw = 640.0f;
    private float ch = 360.0f;
    private double mouseX;
    private double mouseY;
    private float mx;
    private float my;
    private Panel panel = Panel.NONE;
    private float panelScroll;
    private float panelMax;
    private final float[] panelArea = new float[4];
    private Menu menu;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Hit> frameHits = new ArrayList<>();
    private final List<float[]> blockers = new ArrayList<>();
    private final List<float[]> frameBlockers = new ArrayList<>();
    private String tipTitle;
    private String tipBody;
    private String message = "";
    private long messageUntil;
    private boolean confirmReset;
    private long confirmUntil;

    private HeliosEditorScreen(HeliosModule focus) {
        super(Component.literal("Editeur de HUD"));
        this.focus = focus;
    }

    /** Ouvre l'editeur, le widget de {@code focus} selectionne s'il n'est pas {@code null}. */
    public static void open(HeliosModule focus) {
        Minecraft.getInstance().gui.setScreen(new HeliosEditorScreen(focus));
    }

    /** Au retour du menu : selectionne le widget de {@code module}. */
    public void select(HeliosModule module) {
        this.focus = module;
    }

    private static Identifier icon(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/helios/" + name + ".png");
    }

    @Override
    protected void init() {
        HeliosHud.setEditing(true);
        int gui = gui();
        float fit = Math.min(width * gui * 0.96f / 608.0f, height * gui * 0.96f / 334.0f);
        unit = fit >= 1.0f ? (float) Math.floor(fit) : Math.max(0.5f, fit);
        k = unit / gui;
        cw = width / k;
        ch = height / k;
        menu = null;
        drag = Drag.NONE;
    }

    private int gui() {
        return Math.max(1, minecraft.getWindow().getGuiScale());
    }

    @Override
    public void removed() {
        HeliosHud.setEditing(false);
        Helios.save();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // -- Les widgets ----------------------------------------------------------------------------

    /** Les widgets a dessiner : ceux en jeu, et les apercus de ceux masques pour l'instant. */
    private void collect() {
        drawn.clear();
        hidden.clear();
        List<HudWidget> all = new ArrayList<>();
        for (HeliosModule module : Helios.modules()) {
            HudWidget widget = module.widget();
            if (widget == null || !module.active()) {
                continue;
            }
            if (widget.shownInGame()) {
                all.add(widget);
                continue;
            }
            // a l'ouverture, et quand un widget se masque pendant qu'on le place, son apercu reste
            if (!opened || liveBefore.contains(widget)) {
                previewed.add(widget);
            }
            if (previewed.contains(widget)) {
                all.add(widget);
                hidden.add(widget);
            }
        }
        liveBefore.clear();
        for (HudWidget widget : all) {
            if (!hidden.contains(widget)) {
                liveBefore.add(widget);
            }
        }
        HeliosHud.settle(all, width, height, hidden::contains);
        all.sort(Comparator.comparingInt(HudWidget::layer));
        drawn.addAll(all);
        opened = true;
        if (drag != Drag.MOVE) {
            selection.retainAll(drawn);
        }
    }

    private void applyFocus() {
        if (focus == null) {
            return;
        }
        HudWidget widget = focus.widget();
        focus = null;
        if (widget == null || !widget.module().active()) {
            return;
        }
        if (!drawn.contains(widget)) {
            previewed.add(widget);
            collect();
        }
        selection.clear();
        selection.add(widget);
    }

    private double[] rectOf(HudWidget widget) {
        return HeliosHud.rect(widget, width, height, hidden.contains(widget));
    }

    private HudWidget widgetAt(double x, double y) {
        for (int index = drawn.size() - 1; index >= 0; index--) {
            HudWidget widget = drawn.get(index);
            if (widget.contains(x, y)) {
                return widget;
            }
        }
        return null;
    }

    /** Tous les widgets des modules actifs, de l'arriere au premier plan. */
    private static List<HudWidget> ordered() {
        List<HudWidget> list = new ArrayList<>();
        for (HeliosModule module : Helios.modules()) {
            if (module.widget() != null && module.active()) {
                list.add(module.widget());
            }
        }
        list.sort(Comparator.comparingInt(HudWidget::layer));
        return list;
    }

    private static void restack(List<HudWidget> order) {
        for (int index = 0; index < order.size(); index++) {
            if (order.get(index).layer() != index) {
                order.get(index).setLayer(index);
            }
        }
    }

    /** Les widgets des modules actifs que rien ne montre en jeu pour l'instant. */
    private static List<HudWidget> masked() {
        List<HudWidget> list = new ArrayList<>();
        for (HeliosModule module : Helios.modules()) {
            HudWidget widget = module.widget();
            if (widget != null && module.active() && !widget.shownInGame()) {
                list.add(widget);
            }
        }
        return list;
    }

    private List<HudWidget> movable() {
        List<HudWidget> list = new ArrayList<>();
        for (HudWidget widget : selection) {
            if (!widget.locked()) {
                list.add(widget);
            }
        }
        return list;
    }

    /** Le rectangle qui englobe des widgets : gauche, haut, largeur, hauteur. */
    private double[] box(Collection<HudWidget> widgets) {
        double left = Double.MAX_VALUE;
        double top = Double.MAX_VALUE;
        double right = -Double.MAX_VALUE;
        double bottom = -Double.MAX_VALUE;
        for (HudWidget widget : widgets) {
            double[] r = rectOf(widget);
            left = Math.min(left, r[0]);
            top = Math.min(top, r[1]);
            right = Math.max(right, r[0] + r[2]);
            bottom = Math.max(bottom, r[1] + r[3]);
        }
        return new double[]{left, top, right - left, bottom - top};
    }

    private void place(HudWidget widget, double left, double top, double w, double h) {
        double x = Math.max(0.0d, Math.min(width - w, left));
        double y = Math.max(0.0d, Math.min(height - h, top));
        widget.place(HudPlacement.free(x, y, w, h, 0.0d, 0.0d, width, height));
    }

    // -- Annuler --------------------------------------------------------------------------------

    private static Snapshot capture() {
        Map<HeliosModule, JsonObject> layouts = new HashMap<>();
        Map<HeliosModule, Boolean> enabled = new HashMap<>();
        for (HeliosModule module : Helios.modules()) {
            if (module.widget() != null) {
                layouts.put(module, module.widget().save());
                enabled.put(module, module.enabled());
            }
        }
        return new Snapshot(layouts, enabled);
    }

    private static void apply(Snapshot snapshot) {
        for (Map.Entry<HeliosModule, JsonObject> entry : snapshot.layouts().entrySet()) {
            entry.getKey().widget().load(entry.getValue());
            entry.getKey().setEnabled(snapshot.enabled().get(entry.getKey()));
        }
        Helios.dirty();
    }

    /** Garde l'etat avant un changement ; {@code merge} reunit les petits pas d'un meme geste. */
    private void remember(String merge) {
        long now = Util.getMillis();
        if (!merge.isEmpty() && merge.equals(lastMerge) && now - lastMergeAt < MERGE_MILLIS) {
            lastMergeAt = now;
            return;
        }
        lastMerge = merge;
        lastMergeAt = now;
        push(capture());
    }

    private void remember() {
        remember("");
    }

    private void push(Snapshot snapshot) {
        undoStack.push(snapshot);
        while (undoStack.size() > UNDO_LIMIT) {
            undoStack.removeLast();
        }
        redoStack.clear();
    }

    private void undo() {
        if (undoStack.isEmpty()) {
            say("Rien a annuler.");
            return;
        }
        redoStack.push(capture());
        apply(undoStack.pop());
        lastMerge = "";
        say("Modification annulee.");
    }

    private void redo() {
        if (redoStack.isEmpty()) {
            say("Rien a retablir.");
            return;
        }
        undoStack.push(capture());
        apply(redoStack.pop());
        lastMerge = "";
        say("Modification retablie.");
    }

    private void say(String text) {
        message = text;
        messageUntil = Util.getMillis() + 2400L;
    }

    // -- Rendu ----------------------------------------------------------------------------------

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x59000000);
        if (!Helios.grid()) {
            return;
        }
        int gui = gui();
        Paint paint = new Paint(graphics, gui);
        float line = 1.0f / gui;
        for (int x = 0; x <= width; x += (int) GRID) {
            paint.rect(x, 0.0f, line, height, x % 32 == 0 ? 0x2EFFFFFF : 0x14FFFFFF);
        }
        for (int y = 0; y <= height; y += (int) GRID) {
            paint.rect(0.0f, y, width, line, y % 32 == 0 ? 0x2EFFFFFF : 0x14FFFFFF);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.mx = mouseX / k;
        this.my = mouseY / k;
        collect();
        applyFocus();
        if (drag == Drag.NONE || drag == Drag.MARQUEE) {
            hovered = menu != null || covered(mx, my) ? null : widgetAt(mouseX, mouseY);
        }
        canvas(graphics);
        graphics.nextStratum();
        chrome(graphics);
    }

    private boolean covered(float x, float y) {
        for (float[] r : frameBlockers) {
            if (x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3]) {
                return true;
            }
        }
        return false;
    }

    private void canvas(GuiGraphicsExtractor graphics) {
        int gui = gui();
        float px = 1.0f / gui;
        float thick = Math.max(1, gui / 2) * px;
        HudPainter painter = new HudPainter(graphics, gui);
        Paint paint = new Paint(graphics, gui);
        for (HudWidget widget : drawn) {
            boolean preview = hidden.contains(widget);
            double[] r = rectOf(widget);
            widget.draw(painter, r[0], r[1], r[2], r[3], preview ? PREVIEW_ALPHA : 1.0f, preview);
            graphics.nextStratum();
        }
        boolean moving = drag == Drag.MOVE;
        for (HudWidget widget : drawn) {
            float x = (float) widget.left();
            float y = (float) widget.top();
            float w = (float) widget.width();
            float h = (float) widget.height();
            boolean selected = selection.contains(widget);
            if (hidden.contains(widget)) {
                dashed(paint, x, y, w, h, Paint.alpha(HeliosStyle.LIGHT, 0.8f), px);
            }
            if (moving && overlapping && origins.containsKey(widget)) {
                paint.rect(x, y, w, h, BAD_FILL);
                frame(paint, x, y, w, h, BAD, thick);
            } else if (selected) {
                frame(paint, x - thick, y - thick, w + 2.0f * thick, h + 2.0f * thick, HeliosStyle.ACCENT, thick);
            } else if (widget == hovered) {
                frame(paint, x, y, w, h, 0x99FFFFFF, px);
            }
            if (widget.locked()) {
                paint.dot(x + w - 3.0f, y + 3.0f, 2.8f, 0xE0121216);
                paint.image(ICON_LOCK, x + w - 5.0f, y + 1.0f, 4.0f, 4.0f, 0.0f, 0.0f, 24, 24, 24, 24,
                        HeliosStyle.YELLOW);
            }
        }
        if (moving) {
            if (!Double.isNaN(guideX)) {
                paint.rect((float) guideX, 0.0f, px, height, Paint.alpha(HeliosStyle.ACCENT, 0.9f));
            }
            if (!Double.isNaN(guideY)) {
                paint.rect(0.0f, (float) guideY, width, px, Paint.alpha(HeliosStyle.ACCENT, 0.9f));
            }
        }
        if (drag == Drag.MARQUEE) {
            float x = (float) Math.min(pressX, dragX);
            float y = (float) Math.min(pressY, dragY);
            float w = (float) Math.abs(dragX - pressX);
            float h = (float) Math.abs(dragY - pressY);
            paint.rect(x, y, w, h, Paint.alpha(HeliosStyle.ACCENT, 0.12f));
            frame(paint, x, y, w, h, Paint.alpha(HeliosStyle.ACCENT, 0.8f), px);
        }
    }

    private static void frame(Paint paint, float x, float y, float w, float h, int color, float t) {
        paint.rect(x, y, w, t, color);
        paint.rect(x, y + h - t, w, t, color);
        paint.rect(x, y + t, t, h - 2.0f * t, color);
        paint.rect(x + w - t, y + t, t, h - 2.0f * t, color);
    }

    private static void dashed(Paint paint, float x, float y, float w, float h, int color, float px) {
        paint.dashes(x, y, w, 2.0f, 1.5f, color);
        paint.dashes(x, y + h - px, w, 2.0f, 1.5f, color);
        paint.dashesV(x, y, h, 2.0f, 1.5f, color);
        paint.dashesV(x + w - px, y, h, 2.0f, 1.5f, color);
    }

    // -- L'habillage ----------------------------------------------------------------------------

    private boolean inside(float x, float y, float w, float h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private void tip(String title, String body) {
        tipTitle = title;
        tipBody = body;
    }

    private void chrome(GuiGraphicsExtractor graphics) {
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(k, k);
        UiGraphics ui = new UiGraphics(graphics, font, (int) mouseX, (int) mouseY);
        Paint paint = new Paint(graphics, unit);
        hits.clear();
        blockers.clear();
        tipTitle = null;
        tipBody = null;
        if (drag != Drag.MOVE) {
            selectionTag(ui, paint);
            toolbar(ui, paint);
            hints(ui, paint);
        } else if (overlapping) {
            overlapHint(ui, paint);
        }
        flash(ui, paint);
        if (panel != Panel.NONE) {
            graphics.nextStratum();
            switch (panel) {
                case ADD -> addPanel(ui, paint);
                case LAYERS -> layersPanel(ui, paint);
                case HELP -> helpPanel(ui, paint);
                default -> {
                }
            }
        }
        if (menu != null) {
            graphics.nextStratum();
            menu.draw(ui, paint);
        }
        if (tipTitle != null && drag == Drag.NONE) {
            graphics.nextStratum();
            tooltip(ui, paint);
        }
        pose.popMatrix();
        frameHits.clear();
        frameHits.addAll(hits);
        frameBlockers.clear();
        frameBlockers.addAll(blockers);
    }

    /** Le nom et l'echelle du widget selectionne, au-dessus de lui. */
    private void selectionTag(UiGraphics ui, Paint paint) {
        if (selection.size() != 1) {
            return;
        }
        HudWidget widget = selection.iterator().next();
        String text = widget.module().name() + "   " + Math.round(widget.scale() * 100.0f) + " %";
        float size = 3.6f;
        float w = ui.width(Ui.BOLD, text, size) + 8.0f + (widget.locked() ? 7.0f : 0.0f);
        float x = (float) (widget.left() / k);
        float y = (float) (widget.top() / k) - 11.0f;
        if (y < 2.0f) {
            y = (float) ((widget.top() + widget.height()) / k) + 3.0f;
        }
        x = Math.max(2.0f, Math.min(cw - w - 2.0f, x));
        paint.round(x, y, w, 9.0f, 2.0f, 0xE6121216);
        float tx = x + 4.0f;
        if (widget.locked()) {
            paint.image(ICON_LOCK, tx, y + 2.0f, 5.0f, 5.0f, 0.0f, 0.0f, 24, 24, 24, 24, HeliosStyle.YELLOW);
            tx += 7.0f;
        }
        ui.text(Ui.BOLD, text, tx, y + (9.0f - size) / 2.0f, size, HeliosStyle.WHITE);
    }

    private void toolbar(UiGraphics ui, Paint paint) {
        String done = "TERMINER";
        float doneWidth = ui.width(Ui.BOLD, done, 4.0f) + 14.0f;
        float step = BUTTON + 2.0f;
        float separator = 7.0f;
        float width = 2.0f + 3 * step + separator + 2 * step + separator + 3 * step + separator + step + separator
                + doneWidth + 2.0f;
        float x = (cw - width) / 2.0f;
        float y = ch - 34.0f;
        paint.shadow(x + 2.0f, y + 3.0f, width - 4.0f, TOOLBAR_HEIGHT - 3.0f, 6.0f, 0x66000000);
        paint.framed(x, y, width, TOOLBAR_HEIGHT, 4.0f, HeliosStyle.SIDEBAR, HeliosStyle.EDGE, 1);
        blockers.add(new float[]{x, y, width, TOOLBAR_HEIGHT});
        float bx = x + 2.0f;
        float by = y + 2.0f;
        bx = button(paint, bx, by, ICON_ADD, panel == Panel.ADD, true, "Ajouter un widget",
                "Ouvre le tiroir des modules inactifs a poser a l'ecran.", "N", () -> toggle(Panel.ADD));
        bx = button(paint, bx, by, ICON_LAYERS, panel == Panel.LAYERS, true, "Calques",
                "Tous tes widgets actifs, du premier plan a l'arriere-plan, et ceux masques pour l'instant.", "L",
                () -> toggle(Panel.LAYERS));
        bx = button(paint, bx, by, ICON_MODULES, false, true, "Tous les modules",
                "Les reglages des modules et l'apparence globale.", "", () -> HeliosMenuScreen.open(null, this));
        bx = separator(paint, bx, by);
        bx = button(paint, bx, by, ICON_UNDO, false, !undoStack.isEmpty(), "Annuler",
                "Annule la derniere modification.", "Ctrl+Z", this::undo);
        bx = button(paint, bx, by, ICON_REDO, false, !redoStack.isEmpty(), "Retablir",
                "Retablit la modification annulee.", "Ctrl+Y", this::redo);
        bx = separator(paint, bx, by);
        bx = button(paint, bx, by, ICON_GRID, Helios.grid(), true, "Grille",
                "Affiche une grille de 8 pixels et y aligne les widgets.", "G", this::toggleGrid);
        bx = button(paint, bx, by, ICON_MAGNET, Helios.snap(), true, "Magnetisme",
                "Aligne sur les bords, le centre et les autres widgets. Maj le coupe le temps d'un glisser.", "M",
                this::toggleSnap);
        bx = button(paint, bx, by, ICON_OVERLAP, HudModule.INSTANCE.overlap(), true, "Chevauchement",
                "Allume, un widget peut se poser sur un autre. Eteint, il revient a sa derniere place libre.", "C",
                this::toggleOverlap);
        bx = separator(paint, bx, by);
        boolean confirming = confirmReset && Util.getMillis() < confirmUntil;
        bx = button(paint, bx, by, ICON_RESET, confirming, true,
                confirming ? "Confirmer la reinitialisation" : "Reinitialiser",
                "Remet la selection, ou tout le HUD si rien n'est selectionne, a sa place d'origine.", "",
                this::resetClicked);
        bx = separator(paint, bx, by);
        boolean hover = inside(bx, by, doneWidth, BUTTON);
        paint.round(bx, by, doneWidth, BUTTON, 3.0f, hover ? HeliosStyle.ACCENT_HOVER : HeliosStyle.ACCENT);
        ui.centered(Ui.BOLD, done, bx + doneWidth / 2.0f, by + (BUTTON - 4.0f) / 2.0f, 4.0f, HeliosStyle.WHITE);
        hits.add(new Hit(bx, by, doneWidth, BUTTON, () -> onClose(), null, true));
        if (hover) {
            tip("Terminer", "Enregistre et revient au jeu. (Echap)");
        }
    }

    private float button(Paint paint, float x, float y, Identifier icon, boolean on, boolean enabled, String title,
                         String body, String keys, Runnable action) {
        boolean hover = inside(x, y, BUTTON, BUTTON);
        if (on) {
            paint.round(x, y, BUTTON, BUTTON, 3.0f, Paint.alpha(HeliosStyle.ACCENT, 0.22f));
        } else if (hover && enabled) {
            paint.round(x, y, BUTTON, BUTTON, 3.0f, HeliosStyle.CARD_HOVER);
        }
        int tint = !enabled ? HeliosStyle.DIM : on ? HeliosStyle.ACCENT : hover ? HeliosStyle.WHITE : HeliosStyle.SOFT;
        paint.image(icon, x + 3.0f, y + 3.0f, 10.0f, 10.0f, 0.0f, 0.0f, 24, 24, 24, 24, tint);
        hits.add(new Hit(x, y, BUTTON, BUTTON, action, null, true));
        if (hover) {
            tip(title, keys.isEmpty() ? body : body + " (" + keys + ")");
        }
        return x + BUTTON + 2.0f;
    }

    private static float separator(Paint paint, float x, float y) {
        paint.rect(x + 2.5f, y + 3.0f, 0.5f, BUTTON - 6.0f, HeliosStyle.EDGE);
        return x + 7.0f;
    }

    private void hints(UiGraphics ui, Paint paint) {
        float keySize = 2.9f;
        float size = 3.3f;
        float total = 0.0f;
        for (String[] hint : HINTS) {
            total += ui.width(Ui.BOLD, hint[0], keySize) + 6.0f + 3.0f + ui.width(Ui.BODY, hint[1], size) + 9.0f;
        }
        total -= 9.0f;
        float x = (cw - total) / 2.0f;
        float y = ch - 11.0f;
        paint.round(x - 5.0f, y - 1.5f, total + 10.0f, 10.0f, 3.0f, 0xB3121216);
        blockers.add(new float[]{x - 5.0f, y - 1.5f, total + 10.0f, 10.0f});
        for (String[] hint : HINTS) {
            float keyWidth = ui.width(Ui.BOLD, hint[0], keySize) + 6.0f;
            paint.round(x, y + 0.5f, keyWidth, 6.0f, 1.5f, HeliosStyle.RAISED);
            ui.text(Ui.BOLD, hint[0], x + 3.0f, y + 0.5f + (6.0f - keySize) / 2.0f, keySize, HeliosStyle.WHITE);
            x += keyWidth + 3.0f;
            ui.text(Ui.BODY, hint[1], x, y + 0.5f + (6.0f - size) / 2.0f, size, HeliosStyle.SOFT);
            x += ui.width(Ui.BODY, hint[1], size) + 9.0f;
        }
    }

    /** Pendant un glisser qui chevauche : ce qui se passera au lacher. */
    private void overlapHint(UiGraphics ui, Paint paint) {
        double[] r = box(origins.keySet());
        String first = "RELACHER";
        String second = "revient au dernier endroit libre";
        String third = "C : autoriser le chevauchement";
        float size = 3.4f;
        float w = ui.width(Ui.BOLD, first, size) + 3.0f + ui.width(Ui.BODY, second, size) + 10.0f;
        w = Math.max(w, ui.width(Ui.BODY, third, 3.1f) + 10.0f);
        float h = 16.0f;
        float x = (float) ((r[0] + r[2] / 2.0d) / k) - w / 2.0f;
        float y = (float) (r[1] / k) - h - 3.0f;
        if (y < 2.0f) {
            y = (float) ((r[1] + r[3]) / k) + 3.0f;
        }
        x = Math.max(2.0f, Math.min(cw - w - 2.0f, x));
        paint.framed(x, y, w, h, 3.0f, 0xFF2A1416, 0xFF5A2A30, 1);
        ui.text(Ui.BOLD, first, x + 5.0f, y + 3.0f, size, BAD);
        ui.text(Ui.BODY, second, x + 5.0f + ui.width(Ui.BOLD, first, size) + 3.0f, y + 3.0f, size, HeliosStyle.TEXT);
        ui.text(Ui.BODY, third, x + 5.0f, y + 9.0f, 3.1f, HeliosStyle.MUTED);
    }

    private void flash(UiGraphics ui, Paint paint) {
        long left = messageUntil - Util.getMillis();
        if (message.isEmpty() || left <= 0L) {
            return;
        }
        float alpha = Math.min(1.0f, left / 300.0f);
        float size = 3.8f;
        float w = ui.width(Ui.BODY, message, size) + 12.0f;
        float x = (cw - w) / 2.0f;
        float y = drag == Drag.MOVE ? ch - 20.0f : ch - 50.0f;
        paint.round(x, y, w, 11.0f, 3.0f, Paint.alpha(0xF0121216, alpha));
        ui.text(Ui.BODY, message, x + 6.0f, y + (11.0f - size) / 2.0f, size, Paint.alpha(HeliosStyle.TEXT, alpha));
    }

    private void tooltip(UiGraphics ui, Paint paint) {
        float titleSize = 4.0f;
        float bodySize = 3.5f;
        float lineHeight = 5.0f;
        List<String> lines = tipBody == null || tipBody.isEmpty() ? List.of()
                : ui.wrap(Ui.BODY, tipBody, bodySize, 130.0f);
        float w = ui.width(Ui.BOLD, tipTitle, titleSize);
        for (String line : lines) {
            w = Math.max(w, ui.width(Ui.BODY, line, bodySize));
        }
        w += 10.0f;
        float h = 8.0f + titleSize + (lines.isEmpty() ? 0.0f : 2.5f + lines.size() * lineHeight);
        float x = mx + 8.0f;
        float y = my - h - 4.0f;
        if (x + w > cw - 2.0f) {
            x = mx - 8.0f - w;
        }
        if (y < 2.0f) {
            y = my + 12.0f;
        }
        x = Math.max(2.0f, Math.min(cw - w - 2.0f, x));
        y = Math.max(2.0f, Math.min(ch - h - 2.0f, y));
        paint.shadow(x + 2.0f, y + 3.0f, w - 4.0f, h - 3.0f, 6.0f, 0x80000000);
        paint.framed(x, y, w, h, 3.0f, HeliosStyle.SIDEBAR, HeliosStyle.EDGE, 1);
        ui.text(Ui.BOLD, tipTitle, x + 5.0f, y + 4.0f, titleSize, HeliosStyle.WHITE);
        float ty = y + 4.0f + titleSize + 2.5f;
        for (String line : lines) {
            ui.text(Ui.BODY, line, x + 5.0f, ty, bodySize, HeliosStyle.SOFT);
            ty += lineHeight;
        }
    }

    // -- Les panneaux ---------------------------------------------------------------------------

    private void toggle(Panel value) {
        panel = panel == value ? Panel.NONE : value;
        panelScroll = 0.0f;
        menu = null;
    }

    /** Le cadre d'un panneau : a droite, ou au centre ; rend gauche, haut, largeur, hauteur. */
    private float[] panelFrame(UiGraphics ui, Paint paint, String title, String subtitle, float w, float h,
                               boolean right) {
        float x = right ? cw - w - 8.0f : (cw - w) / 2.0f;
        float y = right ? 8.0f : (ch - h) / 2.0f;
        paint.shadow(x + 3.0f, y + 4.0f, w - 6.0f, h - 4.0f, 10.0f, 0x99000000);
        paint.framed(x, y, w, h, 4.0f, HeliosStyle.WINDOW, HeliosStyle.EDGE, 1);
        blockers.add(new float[]{x, y, w, h});
        ui.text(Ui.BOLD, title, x + 8.0f, y + 8.0f, 5.0f, HeliosStyle.WHITE);
        if (subtitle != null) {
            List<String> lines = ui.wrap(Ui.BODY, subtitle, 3.2f, w - 16.0f);
            for (int index = 0; index < Math.min(2, lines.size()); index++) {
                ui.text(Ui.BODY, lines.get(index), x + 8.0f, y + 16.0f + index * 4.8f, 3.2f, HeliosStyle.MUTED);
            }
        }
        float closeX = x + w - 16.0f;
        float closeY = y + 6.0f;
        boolean hover = inside(closeX, closeY, 10.0f, 10.0f);
        if (hover) {
            paint.round(closeX, closeY, 10.0f, 10.0f, 2.0f, HeliosStyle.CARD_HOVER);
        }
        paint.image(ICON_CLOSE, closeX + 2.0f, closeY + 2.0f, 6.0f, 6.0f, 0.0f, 0.0f, 24, 24, 24, 24,
                hover ? HeliosStyle.WHITE : HeliosStyle.MUTED);
        hits.add(new Hit(closeX, closeY, 10.0f, 10.0f, () -> panel = Panel.NONE, null, true));
        return new float[]{x, y, w, h};
    }

    /** La zone qui defile d'un panneau, et sa hauteur de contenu. */
    private void scrollArea(float x, float y, float w, float h, float content) {
        panelArea[0] = x;
        panelArea[1] = y;
        panelArea[2] = w;
        panelArea[3] = h;
        panelMax = Math.max(0.0f, content - h);
        panelScroll = Math.max(0.0f, Math.min(panelMax, panelScroll));
    }

    private void scrollbar(Paint paint, float x, float top, float height) {
        if (panelMax <= 0.0f) {
            return;
        }
        float thumb = Math.max(12.0f, height * height / (height + panelMax));
        float y = top + (height - thumb) * (panelScroll / panelMax);
        paint.round(x, top, 1.5f, height, 0.75f, HeliosStyle.LINE);
        paint.round(x, y, 1.5f, thumb, 0.75f, HeliosStyle.DIM);
    }

    private void addPanel(UiGraphics ui, Paint paint) {
        List<HeliosModule> inactive = new ArrayList<>();
        for (HeliosModule module : Helios.modules()) {
            if (module.widget() != null && !module.active()) {
                inactive.add(module);
            }
        }
        inactive.sort(Comparator.comparing(HeliosModule::name));
        float[] f = panelFrame(ui, paint, "AJOUTER UN WIDGET", "Ajoute un module inactif a sa place par defaut.",
                PANEL_WIDTH, ch - 56.0f, true);
        float left = f[0] + 6.0f;
        float width = f[2] - 14.0f;
        float top = f[1] + 28.0f;
        float bottom = f[1] + f[3] - 6.0f;
        if (inactive.isEmpty()) {
            List<String> lines = ui.wrap(Ui.BOLD, "TOUS LES MODULES SONT DEJA A L'ECRAN", 4.0f, width - 4.0f);
            float y = top + 6.0f;
            for (String line : lines) {
                ui.text(Ui.BOLD, line, left + 2.0f, y, 4.0f, HeliosStyle.SOFT);
                y += 6.0f;
            }
            ui.wrapped(Ui.BODY, "Selectionne un widget et appuie sur Suppr pour le retirer. Il revient ici.",
                    left + 2.0f, y + 2.0f, 3.4f, width - 4.0f, 5.0f, HeliosStyle.MUTED, 4);
            return;
        }
        float rowHeight = 27.0f;
        scrollArea(left, top, width, bottom - top, inactive.size() * (rowHeight + 3.0f) - 3.0f);
        boolean area = my >= top && my < bottom;
        ui.scissor((int) left - 1, (int) top, (int) width + 2, (int) (bottom - top));
        float y = top - panelScroll;
        for (HeliosModule module : inactive) {
            if (y + rowHeight > top && y < bottom) {
                boolean hover = area && inside(left, y, width, rowHeight);
                paint.round(left, y, width, rowHeight, 2.5f, hover ? HeliosStyle.CARD_HOVER : HeliosStyle.CARD);
                float buttonX = left + width - 34.0f;
                ui.text(Ui.BOLD, ui.fit(Ui.BOLD, module.name(), 4.0f, buttonX - left - 8.0f), left + 5.0f, y + 4.5f,
                        4.0f, HeliosStyle.WHITE);
                List<String> lines = ui.wrap(Ui.BODY, module.description(), 3.0f, width - 10.0f);
                for (int index = 0; index < Math.min(2, lines.size()); index++) {
                    String line = index == 1 && lines.size() > 2 ? ui.fit(Ui.BODY, lines.get(index) + "...", 3.0f,
                            width - 10.0f) : lines.get(index);
                    ui.text(Ui.BODY, line, left + 5.0f, y + 12.0f + index * 4.6f, 3.0f, HeliosStyle.MUTED);
                }
                boolean buttonHover = area && inside(buttonX, y + 3.0f, 30.0f, 8.0f);
                paint.round(buttonX, y + 3.0f, 30.0f, 8.0f, 2.0f, buttonHover ? HeliosStyle.ACCENT_HOVER
                        : HeliosStyle.ACCENT);
                ui.centered(Ui.BOLD, "AJOUTER", buttonX + 15.0f, y + 5.4f, 3.2f, HeliosStyle.WHITE);
                if (area) {
                    hits.add(new Hit(buttonX, y + 3.0f, 30.0f, 8.0f, () -> add(module), null, true));
                    hits.add(new Hit(left, y, width, rowHeight, null, () -> add(module), false));
                }
                if (buttonHover) {
                    tip(module.name(), "Active le module et pose son widget a sa place par defaut.");
                }
            }
            y += rowHeight + 3.0f;
        }
        ui.endScissor();
        scrollbar(paint, left + width + 3.0f, top, bottom - top);
    }

    private void add(HeliosModule module) {
        remember();
        module.setEnabled(true);
        module.widget().place(null);
        previewed.add(module.widget());
        selection.clear();
        selection.add(module.widget());
        say("Widget ajoute : " + module.name() + ".");
    }

    private void layersPanel(UiGraphics ui, Paint paint) {
        float[] f = panelFrame(ui, paint, "CALQUES",
                "Tous tes widgets actifs, du premier plan a l'arriere-plan, et ceux masques pour l'instant.",
                PANEL_WIDTH, ch - 56.0f, true);
        float left = f[0] + 6.0f;
        float width = f[2] - 14.0f;
        float top = f[1] + 30.0f;
        float bottom = f[1] + f[3] - 6.0f;
        List<HudWidget> order = ordered();
        List<HudWidget> front = new ArrayList<>();
        List<HudWidget> masked = new ArrayList<>();
        for (int index = order.size() - 1; index >= 0; index--) {
            HudWidget widget = order.get(index);
            if (widget.shownInGame()) {
                front.add(widget);
            } else {
                masked.add(widget);
            }
        }
        layerRows.clear();
        layerRows.addAll(front);
        rowTops.clear();
        float row = 12.0f;
        float maskedRow = 16.0f;
        float content = 10.0f + Math.max(1, front.size()) * (row + 1.0f) + 14.0f
                + Math.max(1, masked.size()) * (maskedRow + 1.0f);
        scrollArea(left, top, width, bottom - top, content);
        boolean area = my >= top && my < bottom;
        ui.scissor((int) left - 1, (int) top, (int) width + 2, (int) (bottom - top));
        float y = top - panelScroll;
        ui.text(Ui.BOLD, "A L'ECRAN, DU PREMIER PLAN A L'ARRIERE", left, y + 2.0f, 3.0f, HeliosStyle.MUTED);
        y += 10.0f;
        if (front.isEmpty()) {
            ui.text(Ui.BODY, "Aucun widget a l'ecran.", left + 2.0f, y + 3.0f, 3.4f, HeliosStyle.DIM);
            y += row + 1.0f;
        }
        for (HudWidget widget : front) {
            rowTops.add(y);
            layerRow(ui, paint, widget, left, y, width, row, false, area);
            y += row + 1.0f;
        }
        rowTops.add(y - 1.0f);
        if (drag == Drag.ROW && !rowTops.isEmpty()) {
            int best = 0;
            for (int index = 1; index < rowTops.size(); index++) {
                if (Math.abs(my - rowTops.get(index)) < Math.abs(my - rowTops.get(best))) {
                    best = index;
                }
            }
            rowTarget = best;
            paint.rect(left, rowTops.get(best) - 0.75f, width, 1.0f, HeliosStyle.ACCENT);
        }
        y += 4.0f;
        ui.text(Ui.BOLD, "MASQUES POUR L'INSTANT", left, y + 2.0f, 3.0f, HeliosStyle.MUTED);
        y += 10.0f;
        if (masked.isEmpty()) {
            ui.text(Ui.BODY, "Aucun widget masque.", left + 2.0f, y + 3.0f, 3.4f, HeliosStyle.DIM);
        }
        for (HudWidget widget : masked) {
            layerRow(ui, paint, widget, left, y, width, maskedRow, true, area);
            y += maskedRow + 1.0f;
        }
        ui.endScissor();
        scrollbar(paint, left + width + 3.0f, top, bottom - top);
    }

    private void layerRow(UiGraphics ui, Paint paint, HudWidget widget, float x, float y, float w, float h,
                          boolean isMasked, boolean area) {
        boolean hover = area && inside(x, y, w, h);
        boolean selected = selection.contains(widget);
        int face = selected ? Paint.mix(HeliosStyle.CARD, HeliosStyle.ACCENT, 0.22f)
                : hover ? HeliosStyle.CARD_HOVER : HeliosStyle.CARD;
        paint.round(x, y, w, h, 2.0f, face);
        if (selected) {
            paint.rect(x, y + 2.0f, 1.0f, h - 4.0f, HeliosStyle.ACCENT);
        }
        float textX = x + 5.0f;
        if (isMasked) {
            boolean shown = previewed.contains(widget);
            boolean eyeHover = area && inside(x + 2.0f, y + (h - 9.0f) / 2.0f, 9.0f, 9.0f);
            paint.image(shown ? ICON_EYE : ICON_EYE_CLOSED, x + 3.5f, y + (h - 6.0f) / 2.0f, 6.0f, 6.0f, 0.0f, 0.0f,
                    24, 24, 24, 24, eyeHover ? HeliosStyle.WHITE : shown ? HeliosStyle.ACCENT : HeliosStyle.DIM);
            if (area) {
                hits.add(new Hit(x + 2.0f, y + (h - 9.0f) / 2.0f, 9.0f, 9.0f, () -> togglePreview(widget), null,
                        true));
            }
            if (eyeHover) {
                tip(shown ? "Apercu affiche" : "Masque en jeu", shown ? "Clic : retirer l'apercu de l'editeur."
                        : "Clic : afficher l'apercu pour le placer.");
            }
            textX = x + 13.0f;
        }
        String name = widget.module().name();
        ui.text(Ui.BOLD, ui.fit(Ui.BOLD, name, 3.7f, w - (textX - x) - 14.0f), textX,
                y + (isMasked ? 2.6f : (h - 3.7f) / 2.0f), 3.7f, HeliosStyle.TEXT);
        if (isMasked) {
            String reason = widget.hiddenReason().isEmpty() ? "Rien a afficher pour l'instant."
                    : widget.hiddenReason();
            ui.text(Ui.BODY, ui.fit(Ui.BODY, reason, 2.9f, w - (textX - x) - 14.0f), textX, y + 9.4f, 2.9f,
                    HeliosStyle.MUTED);
        }
        float lockX = x + w - 11.0f;
        float lockY = y + (h - 9.0f) / 2.0f;
        boolean lockHover = area && inside(lockX, lockY, 9.0f, 9.0f);
        paint.image(widget.locked() ? ICON_LOCK : ICON_LOCK_OPEN, lockX + 1.5f, lockY + 1.5f, 6.0f, 6.0f, 0.0f, 0.0f,
                24, 24, 24, 24, widget.locked() ? HeliosStyle.YELLOW : lockHover ? HeliosStyle.WHITE
                        : HeliosStyle.DIM);
        if (area) {
            hits.add(new Hit(lockX, lockY, 9.0f, 9.0f, () -> lockOne(widget), null, true));
            Runnable press = isMasked ? () -> pickMasked(widget) : () -> rowPress(widget);
            hits.add(new Hit(x, y, w, h, press, () -> openSettings(widget), false));
        }
        if (lockHover) {
            tip(widget.locked() ? "Position verrouillee" : "Position libre", widget.locked()
                    ? "Clic : deverrouiller." : "Clic : verrouiller sa place.");
        } else if (hover && !isMasked && drag == Drag.NONE) {
            tip(name, "Clic : selectionner. Double-clic : reglages. Glisser : reordonner.");
        }
    }

    private void rowPress(HudWidget widget) {
        if (ctrlDown()) {
            if (!selection.remove(widget)) {
                selection.add(widget);
            }
        } else {
            selection.clear();
            selection.add(widget);
        }
        rowWidget = widget;
        rowPressY = my;
        rowTarget = -1;
        drag = Drag.ROW_PENDING;
    }

    private void pickMasked(HudWidget widget) {
        previewed.add(widget);
        selection.clear();
        selection.add(widget);
    }

    private void togglePreview(HudWidget widget) {
        if (!previewed.remove(widget)) {
            previewed.add(widget);
        } else {
            selection.remove(widget);
        }
    }

    private void lockOne(HudWidget widget) {
        remember();
        widget.setLocked(!widget.locked());
    }

    private void endRow() {
        if (rowWidget == null || rowTarget < 0) {
            return;
        }
        int from = layerRows.indexOf(rowWidget);
        if (from < 0 || rowTarget == from || rowTarget == from + 1 || rowTarget > layerRows.size()) {
            return;
        }
        remember();
        List<HudWidget> order = ordered();
        order.remove(rowWidget);
        if (rowTarget == 0) {
            order.add(order.indexOf(layerRows.get(0)) + 1, rowWidget);
        } else {
            order.add(order.indexOf(layerRows.get(rowTarget - 1)), rowWidget);
        }
        restack(order);
    }

    private void helpPanel(UiGraphics ui, Paint paint) {
        float w = 330.0f;
        List<String> mouse = ui.wrap(Ui.BODY, MOUSE_HELP, 3.3f, w - 20.0f);
        float h = 22.0f + Math.max(helpHeight(HELP_LEFT), helpHeight(HELP_RIGHT)) + 6.0f + mouse.size() * 4.8f + 8.0f;
        float[] f = panelFrame(ui, paint, "RACCOURCIS", null, w, h, false);
        float y = f[1] + 22.0f;
        float leftEnd = helpColumn(ui, paint, HELP_LEFT, f[0] + 10.0f, y, w / 2.0f - 16.0f);
        float rightEnd = helpColumn(ui, paint, HELP_RIGHT, f[0] + w / 2.0f + 4.0f, y, w / 2.0f - 14.0f);
        float bottom = Math.max(leftEnd, rightEnd) + 4.0f;
        paint.rect(f[0] + 10.0f, bottom - 2.0f, w - 20.0f, 0.5f, HeliosStyle.LINE);
        ui.wrapped(Ui.BODY, MOUSE_HELP, f[0] + 10.0f, bottom + 2.0f, 3.3f, w - 20.0f, 4.8f, HeliosStyle.SOFT, 4);
    }

    private static float helpHeight(String[][] rows) {
        float height = 0.0f;
        for (String[] row : rows) {
            height += row[0].equals("#") ? 9.0f : 8.0f;
        }
        return height;
    }

    private float helpColumn(UiGraphics ui, Paint paint, String[][] rows, float x, float y, float width) {
        for (String[] row : rows) {
            if (row[0].equals("#")) {
                ui.text(Ui.BOLD, row[1].toUpperCase(java.util.Locale.ROOT), x, y + 2.5f, 3.2f, HeliosStyle.MUTED);
                y += 9.0f;
                continue;
            }
            float keyWidth = ui.width(Ui.BOLD, row[0], 3.0f) + 6.0f;
            paint.round(x, y, keyWidth, 6.5f, 1.5f, HeliosStyle.RAISED);
            ui.text(Ui.BOLD, row[0], x + 3.0f, y + 1.75f, 3.0f, HeliosStyle.WHITE);
            ui.text(Ui.BODY, ui.fit(Ui.BODY, row[1], 3.4f, width - keyWidth - 4.0f), x + keyWidth + 4.0f, y + 1.5f,
                    3.4f, HeliosStyle.TEXT);
            y += 8.0f;
        }
        return y;
    }

    // -- Le menu contextuel ---------------------------------------------------------------------

    private final class Menu {

        private static final float ROW = 11.0f;
        private static final float SIZE = 3.7f;

        private final float x0;
        private final float y0;
        private final List<Item> items;
        private int open = -1;
        private final List<Hit> rows = new ArrayList<>();
        private final List<float[]> boxes = new ArrayList<>();
        private final float[][] anchors;

        Menu(float x, float y, List<Item> items) {
            this.x0 = x;
            this.y0 = y;
            this.items = items;
            this.anchors = new float[items.size()][];
        }

        void draw(UiGraphics ui, Paint paint) {
            rows.clear();
            boxes.clear();
            column(ui, paint, items, x0, y0, true, 0.0f);
            if (open >= 0 && open < items.size() && anchors[open] != null) {
                float[] anchor = anchors[open];
                column(ui, paint, items.get(open).children(), anchor[0], anchor[1], false, anchor[2]);
            }
            for (float[] box : boxes) {
                blockers.add(box);
            }
        }

        private void column(UiGraphics ui, Paint paint, List<Item> list, float x, float y, boolean main,
                            float flipX) {
            float w = 92.0f;
            float h = 4.0f;
            for (Item item : list) {
                float keys = item.keys().isEmpty() ? 0.0f : ui.width(Ui.BOLD, item.keys(), 3.0f) + 8.0f;
                w = Math.max(w, ui.width(Ui.BODY, item.label(), SIZE) + keys + 24.0f);
                h += ROW + (item.separated() ? 5.0f : 0.0f);
            }
            if (main) {
                x = Math.max(2.0f, Math.min(cw - w - 2.0f, x));
            } else if (x + w > cw - 2.0f) {
                x = Math.max(2.0f, flipX - w);
            }
            y = Math.max(2.0f, Math.min(ch - h - 2.0f, y));
            paint.shadow(x + 2.0f, y + 3.0f, w - 4.0f, h - 3.0f, 6.0f, 0x80000000);
            paint.framed(x, y, w, h, 3.0f, HeliosStyle.WINDOW, HeliosStyle.EDGE, 1);
            boxes.add(new float[]{x, y, w, h});
            float rowY = y + 2.0f;
            for (int index = 0; index < list.size(); index++) {
                Item item = list.get(index);
                if (item.separated()) {
                    paint.rect(x + 5.0f, rowY + 2.25f, w - 10.0f, 0.5f, HeliosStyle.LINE);
                    rowY += 5.0f;
                }
                boolean enabled = item.blocked() == null;
                boolean parent = !item.children().isEmpty();
                boolean hover = inside(x + 2.0f, rowY, w - 4.0f, ROW);
                if (main && hover) {
                    open = parent && enabled ? index : -1;
                }
                if (hover && enabled || main && parent && open == index) {
                    paint.round(x + 2.0f, rowY, w - 4.0f, ROW, 2.0f, HeliosStyle.CARD_HOVER);
                }
                if (item.checked()) {
                    paint.check(x + 6.5f, rowY + ROW / 2.0f, 4.0f, HeliosStyle.ACCENT);
                }
                int color = !enabled ? HeliosStyle.DIM : hover ? HeliosStyle.WHITE : HeliosStyle.TEXT;
                ui.text(Ui.BODY, item.label(), x + 11.0f, rowY + (ROW - SIZE) / 2.0f, SIZE, color);
                if (parent) {
                    paint.image(ICON_CHEVRON, x + w - 10.0f, rowY + 2.5f, 6.0f, 6.0f, 0.0f, 0.0f, 24, 24, 24, 24,
                            color);
                    if (main) {
                        anchors[index] = new float[]{x + w - 2.0f, rowY - 2.0f, x + 2.0f};
                    }
                } else if (!item.keys().isEmpty()) {
                    ui.right(Ui.BOLD, item.keys(), x + w - 6.0f, rowY + (ROW - 3.0f) / 2.0f, 3.0f, HeliosStyle.MUTED);
                }
                if (hover && !enabled) {
                    tip(item.label(), item.blocked());
                }
                if (!enabled) {
                    String reason = item.blocked();
                    rows.add(new Hit(x + 2.0f, rowY, w - 4.0f, ROW, () -> say(reason), null, false));
                } else if (parent) {
                    int target = index;
                    rows.add(new Hit(x + 2.0f, rowY, w - 4.0f, ROW, () -> open = target, null, false));
                } else {
                    Runnable action = item.action();
                    rows.add(new Hit(x + 2.0f, rowY, w - 4.0f, ROW, () -> {
                        menu = null;
                        action.run();
                    }, null, true));
                }
                rowY += ROW;
            }
        }

        Hit hit(float x, float y) {
            for (int index = rows.size() - 1; index >= 0; index--) {
                if (rows.get(index).contains(x, y)) {
                    return rows.get(index);
                }
            }
            return null;
        }

        boolean contains(float x, float y) {
            for (float[] box : boxes) {
                if (x >= box[0] && y >= box[1] && x < box[0] + box[2] && y < box[1] + box[3]) {
                    return true;
                }
            }
            return false;
        }
    }

    private List<Item> widgetItems() {
        List<HudWidget> list = new ArrayList<>(selection);
        HudWidget first = list.get(0);
        boolean single = list.size() == 1;
        List<Item> items = new ArrayList<>();
        items.add(Item.of("Reglages...", "Entree", () -> openSettings(first))
                .blockedIf(!single, "Selectionne un seul widget."));
        if (single && hidden.contains(first)) {
            items.add(Item.of("Retirer l'apercu", "", () -> togglePreview(first)));
        }
        items.add(Item.of("Premier plan", "Maj+Page haut", () -> raise(true)).separate());
        items.add(Item.of("Avancer", "Page haut", () -> raise(false)));
        items.add(Item.of("Reculer", "Page bas", () -> lower(false)));
        items.add(Item.of("Arriere-plan", "Maj+Page bas", () -> lower(true)));
        List<Item> anchorItems = new ArrayList<>();
        HudPlacement placement = first.placement();
        for (HudAnchor anchor : HudAnchor.values()) {
            anchorItems.add(Item.of(anchor.label(), "", () -> anchor(first, anchor))
                    .tick(placement != null && placement.anchor() == anchor));
        }
        items.add(Item.group("Ancrage", anchorItems).blockedIf(!single, "Selectionne un seul widget.").separate());
        items.add(Item.group("Centrer", List.of(Item.of("Horizontalement", "Alt+H", () -> center(true)),
                Item.of("Verticalement", "Alt+V", () -> center(false)))));
        items.add(Item.group("Aligner", List.of(Item.of("A gauche", "Alt+Gauche", () -> align(Side.LEFT)),
                Item.of("Au centre", "", () -> align(Side.CENTER_X)),
                Item.of("A droite", "Alt+Droite", () -> align(Side.RIGHT)),
                Item.of("En haut", "Alt+Haut", () -> align(Side.TOP)).separate(),
                Item.of("Au milieu", "", () -> align(Side.CENTER_Y)),
                Item.of("En bas", "Alt+Bas", () -> align(Side.BOTTOM))))
                .blockedIf(list.size() < 2, "Selectionne au moins deux widgets."));
        items.add(Item.group("Repartir", List.of(Item.of("Horizontalement", "", () -> distribute(true)),
                Item.of("Verticalement", "", () -> distribute(false))))
                .blockedIf(list.size() < 3, "Selectionne au moins trois widgets."));
        boolean normal = true;
        boolean global = true;
        boolean unlocked = false;
        boolean fixed = false;
        for (HudWidget widget : list) {
            normal &= !widget.appearance().has(HudStyles.Part.SCALE)
                    || Math.abs(widget.appearance().scale().value() - 1.0d) < 1.0e-6d;
            global &= widget.appearance().isDefault();
            unlocked |= !widget.locked();
            fixed |= widget.module().locked();
        }
        items.add(Item.of("Echelle a 100 %", "Ctrl+0", this::resetScale)
                .blockedIf(normal, "La selection est deja a 100 %.").separate());
        items.add(Item.group("Apparence", List.of(Item.of("Copier l'apparence", "Ctrl+Alt+C", this::copyAppearance),
                Item.of("Coller l'apparence", "Ctrl+Alt+V", this::pasteAppearance)
                        .blockedIf(clipboard == null, "Copie d'abord l'apparence d'un widget."),
                Item.of("Revenir a l'apparence globale", "", this::globalAppearance)
                        .blockedIf(global, "La selection suit deja l'apparence globale."))));
        items.add(Item.of(unlocked ? "Verrouiller la position" : "Deverrouiller la position", "Ctrl+Maj+L",
                this::toggleLock).separate());
        items.add(Item.of("Masquer", "Suppr", this::hide).blockedIf(fixed, "Ce module ne peut pas etre desactive."));
        items.add(Item.of("Remettre par defaut", "", this::resetSelection));
        return items;
    }

    private List<Item> canvasItems() {
        List<HudWidget> masked = masked();
        boolean allShown = !masked.isEmpty() && previewed.containsAll(masked);
        List<Item> items = new ArrayList<>();
        items.add(Item.of("Ajouter un widget", "N", () -> toggle(Panel.ADD)));
        items.add(Item.of("Calques", "L", () -> toggle(Panel.LAYERS)));
        items.add(Item.of("Afficher les masques", "H", this::togglePreviews).tick(allShown)
                .blockedIf(masked.isEmpty(), "Tous les widgets actifs sont visibles a l'ecran."));
        items.add(Item.of("Coller l'apparence sur la selection", "Ctrl+Alt+V", this::pasteAppearance)
                .blockedIf(clipboard == null, "Copie d'abord l'apparence d'un widget.")
                .blockedIf(selection.isEmpty(), "Selectionne d'abord un ou plusieurs widgets."));
        items.add(Item.of("Tout selectionner", "Ctrl+A", this::selectAll));
        items.add(Item.of("Grille", "G", this::toggleGrid).tick(Helios.grid()).separate());
        items.add(Item.of("Magnetisme", "M", this::toggleSnap).tick(Helios.snap()));
        items.add(Item.of("Chevauchement", "C", this::toggleOverlap).tick(HudModule.INSTANCE.overlap()));
        items.add(Item.of("Annuler", "Ctrl+Z", this::undo).blockedIf(undoStack.isEmpty(), "Rien a annuler.")
                .separate());
        items.add(Item.of("Retablir", "Ctrl+Y", this::redo).blockedIf(redoStack.isEmpty(), "Rien a retablir."));
        items.add(Item.of("Remettre tout le HUD par defaut", "", this::resetAll).separate());
        items.add(Item.of("Aide des raccourcis", "F1", () -> toggle(Panel.HELP)));
        return items;
    }

    // -- Les actions ----------------------------------------------------------------------------

    private boolean needSelection() {
        if (selection.isEmpty()) {
            say("Selectionne d'abord un ou plusieurs widgets.");
            return false;
        }
        return true;
    }

    private void openSettings(HudWidget widget) {
        menu = null;
        HeliosMenuScreen.open(widget.module(), this);
    }

    private void selectAll() {
        selection.clear();
        selection.addAll(drawn);
        say(drawn.isEmpty() ? "Aucun widget a l'ecran." : drawn.size() + " widgets selectionnes.");
    }

    private void toggleGrid() {
        Helios.setGrid(!Helios.grid());
        say(Helios.grid() ? "Grille affichee." : "Grille masquee.");
    }

    private void toggleSnap() {
        Helios.setSnap(!Helios.snap());
        say(Helios.snap() ? "Magnetisme active." : "Magnetisme coupe.");
    }

    private void toggleOverlap() {
        HudModule.INSTANCE.setOverlap(!HudModule.INSTANCE.overlap());
        say(HudModule.INSTANCE.overlap() ? "Chevauchement autorise." : "Chevauchement refuse.");
    }

    private void togglePreviews() {
        List<HudWidget> masked = masked();
        if (masked.isEmpty()) {
            say("Tous les widgets actifs sont visibles a l'ecran.");
            return;
        }
        if (previewed.containsAll(masked)) {
            previewed.removeAll(masked);
            selection.removeAll(masked);
            say("Apercus des widgets masques retires.");
        } else {
            previewed.addAll(masked);
            say("Apercus des widgets masques affiches.");
        }
    }

    private void nudge(int dx, int dy) {
        if (!needSelection()) {
            return;
        }
        List<HudWidget> list = movable();
        if (list.isEmpty()) {
            say("La position est verrouillee.");
            return;
        }
        remember("nudge");
        for (HudWidget widget : list) {
            double[] r = rectOf(widget);
            place(widget, r[0] + dx, r[1] + dy, r[2], r[3]);
        }
    }

    private void center(boolean horizontal) {
        if (!needSelection()) {
            return;
        }
        List<HudWidget> list = movable();
        if (list.isEmpty()) {
            say("La position est verrouillee.");
            return;
        }
        double[] box = box(list);
        double dx = horizontal ? (width - box[2]) / 2.0d - box[0] : 0.0d;
        double dy = horizontal ? 0.0d : (height - box[3]) / 2.0d - box[1];
        remember();
        for (HudWidget widget : list) {
            double[] r = rectOf(widget);
            place(widget, r[0] + dx, r[1] + dy, r[2], r[3]);
        }
    }

    private void align(Side side) {
        if (selection.size() < 2) {
            say("Selectionne au moins deux widgets.");
            return;
        }
        List<HudWidget> list = movable();
        if (list.isEmpty()) {
            say("La position est verrouillee.");
            return;
        }
        double[] box = box(selection);
        remember();
        for (HudWidget widget : list) {
            double[] r = rectOf(widget);
            double x = switch (side) {
                case LEFT -> box[0];
                case CENTER_X -> box[0] + (box[2] - r[2]) / 2.0d;
                case RIGHT -> box[0] + box[2] - r[2];
                default -> r[0];
            };
            double y = switch (side) {
                case TOP -> box[1];
                case CENTER_Y -> box[1] + (box[3] - r[3]) / 2.0d;
                case BOTTOM -> box[1] + box[3] - r[3];
                default -> r[1];
            };
            place(widget, x, y, r[2], r[3]);
        }
    }

    private void distribute(boolean horizontal) {
        if (selection.size() < 3) {
            say("Selectionne au moins trois widgets.");
            return;
        }
        List<HudWidget> list = new ArrayList<>(selection);
        int axis = horizontal ? 0 : 1;
        list.sort(Comparator.comparingDouble(widget -> rectOf(widget)[axis]));
        double[] box = box(list);
        double sum = 0.0d;
        for (HudWidget widget : list) {
            sum += rectOf(widget)[axis + 2];
        }
        double gap = (box[axis + 2] - sum) / (list.size() - 1);
        remember();
        double cursor = box[axis];
        for (HudWidget widget : list) {
            double[] r = rectOf(widget);
            if (!widget.locked()) {
                place(widget, horizontal ? cursor : r[0], horizontal ? r[1] : cursor, r[2], r[3]);
            }
            cursor += r[axis + 2] + gap;
        }
    }

    private void anchor(HudWidget widget, HudAnchor anchor) {
        double[] r = rectOf(widget);
        remember();
        widget.place(new HudPlacement(anchor, Math.round(r[0] - anchor.x() * (width - r[2])),
                Math.round(r[1] - anchor.y() * (height - r[3]))));
        say("Ancre : " + anchor.label() + ".");
    }

    private void raise(boolean all) {
        if (!needSelection()) {
            return;
        }
        remember();
        List<HudWidget> order = ordered();
        if (all) {
            List<HudWidget> picked = new ArrayList<>();
            for (HudWidget widget : order) {
                if (selection.contains(widget)) {
                    picked.add(widget);
                }
            }
            order.removeAll(picked);
            order.addAll(picked);
        } else {
            for (int index = order.size() - 2; index >= 0; index--) {
                if (selection.contains(order.get(index)) && !selection.contains(order.get(index + 1))) {
                    Collections.swap(order, index, index + 1);
                }
            }
        }
        restack(order);
    }

    private void lower(boolean all) {
        if (!needSelection()) {
            return;
        }
        remember();
        List<HudWidget> order = ordered();
        if (all) {
            List<HudWidget> picked = new ArrayList<>();
            for (HudWidget widget : order) {
                if (selection.contains(widget)) {
                    picked.add(widget);
                }
            }
            order.removeAll(picked);
            order.addAll(0, picked);
        } else {
            for (int index = 1; index < order.size(); index++) {
                if (selection.contains(order.get(index)) && !selection.contains(order.get(index - 1))) {
                    Collections.swap(order, index, index - 1);
                }
            }
        }
        restack(order);
    }

    /** Change l'echelle en gardant le centre du widget a sa place. */
    private void rescale(HudWidget widget, double value) {
        boolean preview = hidden.contains(widget);
        double[] r = rectOf(widget);
        double cx = r[0] + r[2] / 2.0d;
        double cy = r[1] + r[3] / 2.0d;
        NumberSetting scale = widget.appearance().scale();
        scale.set(value);
        double w = widget.contentWidth(preview) * widget.scale();
        double h = widget.contentHeight(preview) * widget.scale();
        place(widget, cx - w / 2.0d, cy - h / 2.0d, w, h);
    }

    private void resetScale() {
        if (!needSelection()) {
            return;
        }
        List<HudWidget> list = new ArrayList<>();
        for (HudWidget widget : selection) {
            if (widget.appearance().has(HudStyles.Part.SCALE)
                    && Math.abs(widget.appearance().scale().value() - 1.0d) > 1.0e-6d) {
                list.add(widget);
            }
        }
        if (list.isEmpty()) {
            say("La selection est deja a 100 %.");
            return;
        }
        remember();
        for (HudWidget widget : list) {
            rescale(widget, 1.0d);
        }
    }

    private void copyAppearance() {
        if (!needSelection()) {
            return;
        }
        HudWidget widget = selection.iterator().next();
        clipboard = widget.appearance().save();
        say("Apparence de " + widget.module().name() + " copiee.");
    }

    private void pasteAppearance() {
        if (clipboard == null) {
            say("Copie d'abord l'apparence d'un widget.");
            return;
        }
        if (!needSelection()) {
            return;
        }
        remember();
        for (HudWidget widget : selection) {
            widget.appearance().paste(clipboard);
        }
        say("Apparence collee.");
    }

    private void globalAppearance() {
        if (!needSelection()) {
            return;
        }
        remember();
        for (HudWidget widget : selection) {
            widget.appearance().reset();
        }
        Helios.dirty();
        say("La selection suit de nouveau l'apparence globale.");
    }

    private void toggleLock() {
        if (!needSelection()) {
            return;
        }
        boolean lock = false;
        for (HudWidget widget : selection) {
            lock |= !widget.locked();
        }
        remember();
        for (HudWidget widget : selection) {
            widget.setLocked(lock);
        }
        say(lock ? "Position verrouillee." : "Position libre.");
    }

    private void hide() {
        if (!needSelection()) {
            return;
        }
        for (HudWidget widget : selection) {
            if (widget.module().locked()) {
                say("Ce module ne peut pas etre desactive.");
                return;
            }
        }
        remember();
        for (HudWidget widget : new ArrayList<>(selection)) {
            widget.module().setEnabled(false);
        }
        selection.clear();
        say("Retire de l'ecran : N pour le remettre.");
    }

    private void resetSelection() {
        if (!needSelection()) {
            return;
        }
        remember();
        for (HudWidget widget : selection) {
            widget.resetLayout();
        }
        say("Remis a sa place d'origine. Ctrl+Z pour annuler.");
    }

    private void resetAll() {
        remember();
        for (HeliosModule module : Helios.modules()) {
            if (module.widget() != null) {
                module.widget().resetLayout();
            }
        }
        say("Tout le HUD est a sa place d'origine. Ctrl+Z pour annuler.");
    }

    private void resetClicked() {
        long now = Util.getMillis();
        if (!confirmReset || now > confirmUntil) {
            confirmReset = true;
            confirmUntil = now + 3000L;
            say(selection.isEmpty() ? "Clique encore pour remettre tout le HUD a sa place d'origine."
                    : "Clique encore pour remettre la selection a sa place d'origine.");
            return;
        }
        confirmReset = false;
        if (selection.isEmpty()) {
            resetAll();
        } else {
            resetSelection();
        }
    }

    // -- Glisser --------------------------------------------------------------------------------

    private void beginMove() {
        origins.clear();
        before.clear();
        for (HudWidget widget : selection) {
            if (!widget.locked()) {
                origins.put(widget, rectOf(widget));
                before.put(widget, widget.placement());
            }
        }
        if (origins.isEmpty()) {
            say("La position est verrouillee.");
            drag = Drag.NONE;
            return;
        }
        pressSnapshot = capture();
        menu = null;
        drag = Drag.MOVE;
    }

    private void updateMove(double x, double y) {
        double left = Double.MAX_VALUE;
        double top = Double.MAX_VALUE;
        double right = -Double.MAX_VALUE;
        double bottom = -Double.MAX_VALUE;
        for (double[] r : origins.values()) {
            left = Math.min(left, r[0]);
            top = Math.min(top, r[1]);
            right = Math.max(right, r[0] + r[2]);
            bottom = Math.max(bottom, r[1] + r[3]);
        }
        double w = right - left;
        double h = bottom - top;
        double[] snapped = snap(left + x - pressX, top + y - pressY, w, h, shiftDown());
        double nextLeft = Math.max(0.0d, Math.min(width - w, snapped[0]));
        double nextTop = Math.max(0.0d, Math.min(height - h, snapped[1]));
        double dx = nextLeft - left;
        double dy = nextTop - top;
        for (Map.Entry<HudWidget, double[]> entry : origins.entrySet()) {
            double[] r = entry.getValue();
            place(entry.getKey(), r[0] + dx, r[1] + dy, r[2], r[3]);
        }
        overlapping = !HudModule.INSTANCE.overlap() && collides(dx, dy);
    }

    private boolean collides(double dx, double dy) {
        for (double[] r : origins.values()) {
            double left = r[0] + dx;
            double top = r[1] + dy;
            for (HudWidget other : drawn) {
                if (origins.containsKey(other)) {
                    continue;
                }
                double[] o = rectOf(other);
                if (left < o[0] + o[2] && left + r[2] > o[0] && top < o[1] + o[3] && top + r[3] > o[1]) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Le magnetisme (bords et centre de l'ecran, bords et centres des autres widgets), puis la grille. */
    private double[] snap(double left, double top, double w, double h, boolean free) {
        guideX = Double.NaN;
        guideY = Double.NaN;
        if (free) {
            return new double[]{left, top};
        }
        double outX = left;
        double outY = top;
        if (Helios.snap()) {
            List<double[]> xs = new ArrayList<>();
            List<double[]> ys = new ArrayList<>();
            xs.add(new double[]{MARGIN, 0.0d});
            xs.add(new double[]{width - MARGIN, w});
            xs.add(new double[]{width / 2.0d, w / 2.0d});
            ys.add(new double[]{MARGIN, 0.0d});
            ys.add(new double[]{height - MARGIN, h});
            ys.add(new double[]{height / 2.0d, h / 2.0d});
            for (HudWidget other : drawn) {
                if (origins.containsKey(other)) {
                    continue;
                }
                double[] o = rectOf(other);
                lines(xs, o[0], o[2], w);
                lines(ys, o[1], o[3], h);
            }
            double[] bestX = nearest(xs, left);
            if (bestX != null) {
                outX = left + bestX[1];
                guideX = bestX[0];
            }
            double[] bestY = nearest(ys, top);
            if (bestY != null) {
                outY = top + bestY[1];
                guideY = bestY[0];
            }
        }
        if (Helios.grid()) {
            if (Double.isNaN(guideX)) {
                outX = Math.round(outX / GRID) * GRID;
            }
            if (Double.isNaN(guideY)) {
                outY = Math.round(outY / GRID) * GRID;
            }
        }
        return new double[]{outX, outY};
    }

    /** Les lignes d'un autre widget : ses bords et son centre, et ses cotes a deux pixels d'ecart. */
    private static void lines(List<double[]> out, double start, double size, double own) {
        out.add(new double[]{start, 0.0d});
        out.add(new double[]{start + size, own});
        out.add(new double[]{start + size / 2.0d, own / 2.0d});
        out.add(new double[]{start, own});
        out.add(new double[]{start + size, 0.0d});
        out.add(new double[]{start - GAP, own});
        out.add(new double[]{start + size + GAP, 0.0d});
    }

    /** La ligne la plus proche a moins de {@link #MAGNET} : {ligne, decalage}, ou {@code null}. */
    private static double[] nearest(List<double[]> candidates, double start) {
        double[] best = null;
        double distance = MAGNET + 1.0e-6d;
        for (double[] candidate : candidates) {
            double shift = candidate[0] - (start + candidate[1]);
            if (Math.abs(shift) < distance) {
                distance = Math.abs(shift);
                best = new double[]{candidate[0], shift};
            }
        }
        return best;
    }

    private void endMove() {
        if (overlapping && !HudModule.INSTANCE.overlap()) {
            for (Map.Entry<HudWidget, HudPlacement> entry : before.entrySet()) {
                entry.getKey().place(entry.getValue());
            }
            say("Chevauchement : le widget revient a sa derniere place libre.");
        } else if (pressSnapshot != null) {
            push(pressSnapshot);
            lastMerge = "";
        }
        pressSnapshot = null;
        overlapping = false;
        guideX = Double.NaN;
        guideY = Double.NaN;
        origins.clear();
        before.clear();
    }

    private void cancelMove() {
        for (Map.Entry<HudWidget, HudPlacement> entry : before.entrySet()) {
            entry.getKey().place(entry.getValue());
        }
        pressSnapshot = null;
        overlapping = false;
        guideX = Double.NaN;
        guideY = Double.NaN;
        origins.clear();
        before.clear();
        drag = Drag.NONE;
    }

    private void endMarquee() {
        double left = Math.min(pressX, dragX);
        double top = Math.min(pressY, dragY);
        double right = Math.max(pressX, dragX);
        double bottom = Math.max(pressY, dragY);
        if (right - left < 2.0d && bottom - top < 2.0d) {
            return;
        }
        if (!marqueeAdd) {
            selection.clear();
        }
        for (HudWidget widget : drawn) {
            double[] r = rectOf(widget);
            if (r[0] < right && r[0] + r[2] > left && r[1] < bottom && r[1] + r[3] > top) {
                selection.add(widget);
            }
        }
    }

    private boolean shiftDown() {
        Window window = minecraft.getWindow();
        return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_SHIFT)
                || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    private boolean ctrlDown() {
        Window window = minecraft.getWindow();
        return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)
                || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL)
                || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_SUPER)
                || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SUPER);
    }

    // -- Entrees --------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x();
        double y = event.y();
        float cx = (float) (x / k);
        float cy = (float) (y / k);
        int button = event.button();
        if (drag != Drag.NONE) {
            return true;
        }
        if (menu != null) {
            Hit hit = menu.hit(cx, cy);
            if (hit == null) {
                menu = null;
                if (button == 1 && !covered(cx, cy)) {
                    return mouseClicked(event, false);
                }
            } else if (button == 0 && hit.click() != null) {
                if (hit.sound()) {
                    UiScreen.click(1.0f);
                }
                hit.click().run();
            }
            return true;
        }
        for (Hit hit : frameHits) {
            if (hit.contains(cx, cy)) {
                if (button == 0) {
                    if (doubleClick && hit.twice() != null) {
                        hit.twice().run();
                    } else if (hit.click() != null) {
                        if (hit.sound()) {
                            UiScreen.click(1.0f);
                        }
                        hit.click().run();
                    }
                }
                return true;
            }
        }
        if (covered(cx, cy)) {
            return true;
        }
        if (panel == Panel.HELP) {
            panel = Panel.NONE;
            return true;
        }
        HudWidget target = widgetAt(x, y);
        if (button == 1) {
            if (target != null && !selection.contains(target)) {
                selection.clear();
                selection.add(target);
            }
            menu = new Menu(cx, cy, target != null ? widgetItems() : canvasItems());
            return true;
        }
        if (button != 0) {
            return true;
        }
        if (target != null) {
            if (doubleClick) {
                openSettings(target);
                return true;
            }
            if (event.hasControlDown()) {
                if (!selection.remove(target)) {
                    selection.add(target);
                }
            } else if (!selection.contains(target)) {
                selection.clear();
                selection.add(target);
            }
            if (selection.contains(target)) {
                drag = Drag.PENDING;
                pressX = x;
                pressY = y;
                dragX = x;
                dragY = y;
            }
            return true;
        }
        marqueeAdd = event.hasControlDown();
        if (!marqueeAdd) {
            selection.clear();
        }
        drag = Drag.MARQUEE;
        pressX = x;
        pressY = y;
        dragX = x;
        dragY = y;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        double x = event.x();
        double y = event.y();
        dragX = x;
        dragY = y;
        switch (drag) {
            case PENDING -> {
                if (Math.abs(x - pressX) + Math.abs(y - pressY) >= 2.0d) {
                    beginMove();
                    if (drag == Drag.MOVE) {
                        updateMove(x, y);
                    }
                }
            }
            case MOVE -> updateMove(x, y);
            case ROW_PENDING -> {
                if (Math.abs(y / k - rowPressY) >= 3.0d) {
                    drag = Drag.ROW;
                }
            }
            default -> {
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        switch (drag) {
            case MOVE -> endMove();
            case MARQUEE -> endMarquee();
            case ROW -> endRow();
            default -> {
            }
        }
        drag = Drag.NONE;
        rowWidget = null;
        rowTarget = -1;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        float cx = (float) (x / k);
        float cy = (float) (y / k);
        if (menu != null || drag == Drag.MOVE || scrollY == 0.0d) {
            return true;
        }
        if (panel != Panel.NONE && panel != Panel.HELP && cx >= panelArea[0] && cy >= panelArea[1]
                && cx < panelArea[0] + panelArea[2] && cy < panelArea[1] + panelArea[3]) {
            panelScroll = (float) Math.max(0.0d, Math.min(panelMax, panelScroll - scrollY * 12.0d));
            return true;
        }
        if (covered(cx, cy)) {
            return true;
        }
        HudWidget target = widgetAt(x, y);
        List<HudWidget> list = new ArrayList<>();
        if (target != null && selection.contains(target)) {
            list.addAll(selection);
        } else if (target != null) {
            list.add(target);
        } else {
            list.addAll(selection);
        }
        list.removeIf(widget -> !widget.appearance().has(HudStyles.Part.SCALE));
        if (list.isEmpty()) {
            return true;
        }
        remember("scale" + list.hashCode());
        double step = scrollY > 0.0d ? 0.05d : -0.05d;
        for (HudWidget widget : list) {
            rescale(widget, widget.appearance().scale().value() + step);
        }
        say("Echelle : " + Math.round(list.get(0).scale() * 100.0f) + " %");
        return true;
    }

    /** La lettre que tape la touche, selon la disposition du clavier ; 0 si ce n'en est pas une. */
    private static char letter(KeyEvent event) {
        String name = GLFW.glfwGetKeyName(event.key(), event.scancode());
        if (name != null && name.length() == 1) {
            return Character.toLowerCase(name.charAt(0));
        }
        int key = event.key();
        if (key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z) {
            return (char) ('a' + key - GLFW.GLFW_KEY_A);
        }
        return 0;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        boolean ctrl = event.hasControlDown();
        boolean shift = event.hasShiftDown();
        boolean alt = event.hasAltDown();
        char c = letter(event);
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (drag == Drag.MOVE) {
                cancelMove();
            } else if (menu != null) {
                menu = null;
            } else if (panel != Panel.NONE) {
                panel = Panel.NONE;
            } else if (!selection.isEmpty()) {
                selection.clear();
            } else {
                onClose();
            }
            return true;
        }
        if (drag == Drag.MOVE) {
            if (!ctrl && !alt && c == 'c') {
                toggleOverlap();
                return true;
            }
            return true;
        }
        menu = null;
        if (ctrl && alt) {
            if (c == 'c') {
                copyAppearance();
                return true;
            }
            if (c == 'v') {
                pasteAppearance();
                return true;
            }
        }
        if (ctrl && !alt) {
            if (shift && c == 'l') {
                toggleLock();
                return true;
            }
            if (c == 'z') {
                undo();
                return true;
            }
            if (c == 'y') {
                redo();
                return true;
            }
            if (c == 'a') {
                selectAll();
                return true;
            }
            if (key == GLFW.GLFW_KEY_0 || key == GLFW.GLFW_KEY_KP_0) {
                resetScale();
                return true;
            }
        }
        if (alt && !ctrl) {
            switch (key) {
                case GLFW.GLFW_KEY_LEFT -> align(Side.LEFT);
                case GLFW.GLFW_KEY_RIGHT -> align(Side.RIGHT);
                case GLFW.GLFW_KEY_UP -> align(Side.TOP);
                case GLFW.GLFW_KEY_DOWN -> align(Side.BOTTOM);
                default -> {
                    if (c == 'h') {
                        center(true);
                    } else if (c == 'v') {
                        center(false);
                    } else {
                        return super.keyPressed(event);
                    }
                }
            }
            return true;
        }
        if (ctrl) {
            return super.keyPressed(event);
        }
        int amount = shift ? 8 : 1;
        switch (key) {
            case GLFW.GLFW_KEY_LEFT -> nudge(-amount, 0);
            case GLFW.GLFW_KEY_RIGHT -> nudge(amount, 0);
            case GLFW.GLFW_KEY_UP -> nudge(0, -amount);
            case GLFW.GLFW_KEY_DOWN -> nudge(0, amount);
            case GLFW.GLFW_KEY_PAGE_UP -> raise(shift);
            case GLFW.GLFW_KEY_PAGE_DOWN -> lower(shift);
            case GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_BACKSPACE -> hide();
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (selection.size() == 1) {
                    openSettings(selection.iterator().next());
                } else {
                    say(selection.isEmpty() ? "Selectionne d'abord un widget." : "Selectionne un seul widget.");
                }
            }
            case GLFW.GLFW_KEY_F1 -> toggle(Panel.HELP);
            default -> {
                switch (c) {
                    case 'n' -> toggle(Panel.ADD);
                    case 'l' -> toggle(Panel.LAYERS);
                    case 'h' -> togglePreviews();
                    case 'g' -> toggleGrid();
                    case 'm' -> toggleSnap();
                    case 'c' -> toggleOverlap();
                    default -> {
                        return super.keyPressed(event);
                    }
                }
            }
        }
        return true;
    }
}
