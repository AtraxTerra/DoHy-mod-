package fr.atraxterra.dohy.client.helios.screen;

import com.mojang.blaze3d.platform.InputConstants;
import fr.atraxterra.dohy.client.helios.Helios;
import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HudPainter;
import fr.atraxterra.dohy.client.helios.hud.HudWidget;
import fr.atraxterra.dohy.client.helios.module.HudModule;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import fr.atraxterra.dohy.client.helios.setting.ColorSetting;
import fr.atraxterra.dohy.client.helios.setting.KeyMode;
import fr.atraxterra.dohy.client.helios.setting.KeySetting;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import fr.atraxterra.dohy.client.helios.setting.Setting;
import fr.atraxterra.dohy.client.helios.setting.TextSetting;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.widget.SearchBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Le menu des modules de Helios ({@code UIHeliosMenu} du jar) : les categories a gauche avec le
 * compte des modules actifs, la recherche, les cartes des modules avec leur interrupteur, et la page
 * d'un module : sa description, son etat, ses reglages par section, l'apercu en direct de son widget,
 * « Modifier le HUD » et « Reinitialiser le module ».
 *
 * <p>Pas de profils : Paladium s'en servait pour passer d'un serveur a l'autre ; un joueur seul garde
 * une disposition. Ouvert depuis l'editeur, le menu y revient en se fermant.
 */
public final class HeliosMenuScreen extends UiScreen {

    private static final int W = 480;
    private static final int H = 280;
    private static final float SIDEBAR_WIDTH = 112.0f;
    private static final float LIST_TOP = 36.0f;
    private static final float CARD_HEIGHT = 40.0f;
    private static final float ROW_HEIGHT = 22.0f;
    private static final float COLUMN = 168.0f;
    private static final int[] PALETTE = {0xFFFFFFFF, 0xFFEF3926, 0xFFFFB800, 0xFF25E251, 0xFF2BC4C4, 0xFF2F5BEA,
        0xFFEC4FB5, 0xFF1E1D23, 0xFF000000};
    private static final float[] OPACITY = {0.25f, 0.5f, 0.85f, 1.0f};

    private final Screen parent;
    private HeliosCategory category;
    private HeliosModule module;
    private SearchBox search;
    private String query = "";
    private float listScroll;
    private float settingsScroll;
    private float listMax;
    private float settingsMax;
    /** Une touche ou un texte en cours de saisie. */
    private Setting<?, ?> capturing;
    private final StringBuilder typed = new StringBuilder();
    private NumberSetting dragging;
    private float dragLeft;
    private float dragWidth;
    private ColorSetting palette;
    private boolean confirmReset;

    private double mouseX;
    private double mouseY;
    /** Les zones cliquables de l'image : la premiere ajoutee passe devant (un interrupteur dans sa carte). */
    private final List<Region> regions = new ArrayList<>();
    private final List<Region> drawnRegions = new ArrayList<>();
    private List<Component> tip;

    private record Region(float x, float y, float w, float h, Runnable action) {
        boolean contains(double px, double py) {
            return px >= x && py >= y && px < x + w && py < y + h;
        }
    }

    private HeliosMenuScreen(HeliosModule focus, Screen parent) {
        super(Component.literal("Helios"), W, H);
        this.parent = parent;
        this.module = focus;
        if (focus != null && focus.category() != HeliosCategory.GLOBAL) {
            this.category = focus.category();
        }
    }

    /** Ouvre le menu, sur un module si {@code focus} n'est pas {@code null}. */
    public static void open(HeliosModule focus) {
        open(focus, null);
    }

    /** Ouvre le menu par-dessus {@code parent}, ou il revient en se fermant (l'editeur du HUD). */
    public static void open(HeliosModule focus, Screen parent) {
        Minecraft.getInstance().gui.setScreen(new HeliosMenuScreen(focus, parent));
    }

    @Override
    protected void build() {
        search = add(new SearchBox(300, 10, 140, 14, "Rechercher un module", 32, value -> {
            query = value.toLowerCase(Locale.ROOT).trim();
            listScroll = 0.0f;
            if (!query.isEmpty()) {
                module = null;
            }
        }));
        search.textSize = 4.0f;
        search.withValue(query);
        search.visible = module == null;
    }

    @Override
    public void removed() {
        Helios.save();
        super.removed();
    }

    @Override
    public void onClose() {
        if (parent != null) {
            minecraft.gui.setScreen(parent);
        } else {
            super.onClose();
        }
    }

    /** L'editeur du HUD, sur le widget de {@code focus} : celui d'ou vient le menu, ou un nouveau. */
    private void editHud(HeliosModule focus) {
        if (parent instanceof HeliosEditorScreen editor) {
            editor.select(focus);
            minecraft.gui.setScreen(editor);
        } else {
            HeliosEditorScreen.open(focus);
        }
    }

    /** La valeur d'un reglage telle qu'on l'ecrit, meme quand il suit le reglage global. */
    private static <T> String shown(Setting<T, ?> setting) {
        return setting.format(setting.get());
    }

    // -- Dessin ---------------------------------------------------------------------------------

    @Override
    protected void drawBackground(UiGraphics ui, double mx, double my) {
        this.mouseX = mx;
        this.mouseY = my;
        regions.clear();
        tip = null;
        search.visible = module == null;
        Paint paint = ui.paint();
        paint.shadow(2.0f, 4.0f, W - 4.0f, H - 2.0f, 10.0f, 0x80000000);
        paint.framed(0.0f, 0.0f, W, H, 4.0f, HeliosStyle.WINDOW, HeliosStyle.EDGE, 1);
        paint.round(1.0f, 1.0f, SIDEBAR_WIDTH, H - 2.0f, 3.5f, HeliosStyle.SIDEBAR);
        paint.rect(SIDEBAR_WIDTH - 4.0f, 1.0f, 5.0f, H - 2.0f, HeliosStyle.SIDEBAR);
        paint.rect(SIDEBAR_WIDTH + 1.0f, 2.0f, 0.5f, H - 4.0f, HeliosStyle.LINE);
        close(paint);
        sidebar(ui, paint);
        if (module != null) {
            page(ui, paint, module);
        } else {
            list(ui, paint);
        }
        drawnRegions.clear();
        drawnRegions.addAll(regions);
    }

    @Override
    protected void drawForeground(UiGraphics ui, double mx, double my) {
        if (tip != null && capturing == null && dragging == null) {
            ui.tooltip(tip);
        }
    }

    private boolean hover(float x, float y, float w, float h) {
        return mouseX >= x && mouseY >= y && mouseX < x + w && mouseY < y + h;
    }

    private void region(float x, float y, float w, float h, Runnable action) {
        regions.add(new Region(x, y, w, h, action));
    }

    private static List<Component> tip(String title, String body) {
        return List.of(Component.literal(title), Component.literal(body));
    }

    private void sidebar(UiGraphics ui, Paint paint) {
        ui.textShaded(Ui.TITLE, "HELIOS", 12.0f, 11.0f, 9.0f, HeliosStyle.WHITE, 0x66000000, 0.6f);
        ui.text(Ui.BODY, "Modules de confort", 12.0f, 24.0f, 3.4f, HeliosStyle.MUTED);
        float y = 38.0f;
        y = nav(ui, paint, null, "Tous les modules", y);
        for (HeliosCategory value : HeliosCategory.values()) {
            if (value != HeliosCategory.GLOBAL && !modules(value).isEmpty()) {
                y = nav(ui, paint, value, value.label(), y);
            }
        }
        float buttonWidth = SIDEBAR_WIDTH - 16.0f;
        button(ui, paint, 8.0f, H - 52.0f, buttonWidth, 18.0f, "APPARENCE GLOBALE", false,
                module == HudModule.INSTANCE, () -> {
                    module = HudModule.INSTANCE;
                    settingsScroll = 0.0f;
                    palette = null;
                    confirmReset = false;
                });
        if (hover(8.0f, H - 52.0f, buttonWidth, 18.0f)) {
            tip = tip("Apparence globale", "L'apparence que suivent tous tes widgets, tant qu'un module ne la "
                    + "change pas pour lui.");
        }
        button(ui, paint, 8.0f, H - 28.0f, buttonWidth, 18.0f, "MODIFIER LE HUD", true, false, () -> editHud(null));
        if (hover(8.0f, H - 28.0f, buttonWidth, 18.0f)) {
            tip = tip("Modifier le HUD", "Place tes widgets a l'ecran, change leur taille et leur ordre.");
        }
    }

    private float nav(UiGraphics ui, Paint paint, HeliosCategory value, String label, float y) {
        boolean selected = category == value && module != HudModule.INSTANCE && query.isEmpty();
        boolean hovered = hover(6.0f, y, SIDEBAR_WIDTH - 12.0f, 16.0f);
        if (selected || hovered) {
            paint.round(6.0f, y, SIDEBAR_WIDTH - 12.0f, 16.0f, 2.0f, selected ? HeliosStyle.CARD : 0x661E1D23);
        }
        if (selected) {
            paint.rect(6.0f, y + 3.0f, 1.5f, 10.0f, HeliosStyle.ACCENT);
        }
        List<HeliosModule> list = modules(value);
        int on = 0;
        for (HeliosModule item : list) {
            if (item.active()) {
                on++;
            }
        }
        ui.text(Ui.BOLD, label, 12.0f, y + 5.5f, 4.2f, selected ? HeliosStyle.WHITE : HeliosStyle.SOFT);
        ui.right(Ui.BODY, on + " / " + list.size(), SIDEBAR_WIDTH - 11.0f, y + 5.8f, 3.4f, HeliosStyle.MUTED);
        region(6.0f, y, SIDEBAR_WIDTH - 12.0f, 16.0f, () -> {
            category = value;
            module = null;
            listScroll = 0.0f;
            palette = null;
            capturing = null;
            query = "";
            search.withValue("");
        });
        return y + 17.0f;
    }

    private void close(Paint paint) {
        float x = W - 22.0f;
        float y = 10.0f;
        boolean hovered = hover(x, y, 14.0f, 14.0f);
        paint.round(x, y, 14.0f, 14.0f, 2.0f, hovered ? HeliosStyle.ACCENT : HeliosStyle.CARD);
        paint.cross(x + 7.0f, y + 7.0f, 6.0f, HeliosStyle.WHITE);
        region(x, y, 14.0f, 14.0f, this::onClose);
        if (hovered) {
            tip = tip("Fermer", parent instanceof HeliosEditorScreen ? "Revient a l'editeur du HUD (Echap)."
                    : "Revient au jeu (Echap).");
        }
    }

    private List<HeliosModule> modules(HeliosCategory value) {
        List<HeliosModule> list = new ArrayList<>();
        for (HeliosModule item : Helios.modules()) {
            if (item.category() == HeliosCategory.GLOBAL) {
                continue;
            }
            if (value == null || item.category() == value) {
                list.add(item);
            }
        }
        return list;
    }

    // -- La liste des modules -------------------------------------------------------------------

    private void list(UiGraphics ui, Paint paint) {
        boolean searching = !query.isEmpty();
        String title = searching ? "RECHERCHE" : category == null ? "TOUS LES MODULES"
                : category.label().toUpperCase(Locale.ROOT);
        ui.text(Ui.BOLD, title, SIDEBAR_WIDTH + 12.0f, 13.5f, 6.0f, HeliosStyle.WHITE);
        List<HeliosModule> list = new ArrayList<>();
        for (HeliosModule item : modules(searching ? null : category)) {
            if (!searching || item.name().toLowerCase(Locale.ROOT).contains(query)
                    || item.description().toLowerCase(Locale.ROOT).contains(query)) {
                list.add(item);
            }
        }
        float left = SIDEBAR_WIDTH + 10.0f;
        float width = (W - left - 10.0f - 6.0f) / 2.0f;
        float top = LIST_TOP;
        float bottom = H - 8.0f;
        if (list.isEmpty()) {
            ui.centered(Ui.BOLD, "AUCUN MODULE NE CORRESPOND", left + width + 3.0f, 110.0f, 5.0f, HeliosStyle.SOFT);
            ui.centered(Ui.BODY, "Essaie un autre mot ou une autre categorie.", left + width + 3.0f, 120.0f, 3.6f,
                    HeliosStyle.MUTED);
            return;
        }
        int rows = (list.size() + 1) / 2;
        listMax = Math.max(0.0f, rows * (CARD_HEIGHT + 6.0f) - 6.0f - (bottom - top));
        listScroll = Math.max(0.0f, Math.min(listMax, listScroll));
        ui.scissor((int) left, (int) top, (int) (W - left - 8.0f), (int) (bottom - top));
        boolean showCategory = searching || category == null;
        for (int index = 0; index < list.size(); index++) {
            float x = left + (index % 2) * (width + 6.0f);
            float y = top + (index / 2) * (CARD_HEIGHT + 6.0f) - listScroll;
            if (y + CARD_HEIGHT < top || y > bottom) {
                continue;
            }
            card(ui, paint, list.get(index), x, y, width, top, bottom, showCategory);
        }
        ui.endScissor();
        scrollbar(paint, W - 6.0f, top, bottom - top, listScroll, listMax);
    }

    private void card(UiGraphics ui, Paint paint, HeliosModule item, float x, float y, float width, float top,
                      float bottom, boolean showCategory) {
        boolean area = mouseY >= top && mouseY < bottom;
        boolean hovered = area && hover(x, y, width, CARD_HEIGHT);
        paint.framed(x, y, width, CARD_HEIGHT, 3.0f, hovered ? HeliosStyle.CARD_HOVER : HeliosStyle.CARD,
                item.active() ? 0xFF2F3A33 : HeliosStyle.EDGE, 1);
        if (item.active()) {
            paint.rect(x + 0.5f, y + 6.0f, 1.5f, CARD_HEIGHT - 12.0f, HeliosStyle.GREEN);
        }
        float categoryWidth = 0.0f;
        if (showCategory) {
            String label = item.category().label();
            categoryWidth = ui.width(Ui.BODY, label, 3.0f) + 4.0f;
            ui.right(Ui.BODY, label, x + width - 8.0f, y + 7.0f, 3.0f, HeliosStyle.DIM);
        }
        float tagWidth = item.isAddition() ? ui.width(Ui.BOLD, "AJOUT DE DOHY", 2.8f) + 9.0f : 0.0f;
        String name = ui.fit(Ui.BOLD, item.name(), 4.8f, width - 16.0f - categoryWidth - tagWidth);
        ui.text(Ui.BOLD, name, x + 8.0f, y + 6.5f, 4.8f, HeliosStyle.WHITE);
        if (item.isAddition()) {
            tag(ui, paint, "AJOUT DE DOHY", x + 8.0f + ui.width(Ui.BOLD, name, 4.8f) + 4.0f, y + 6.2f,
                    HeliosStyle.YELLOW);
        }
        List<String> lines = ui.wrap(Ui.BODY, item.description(), 3.3f, width - 40.0f);
        for (int line = 0; line < Math.min(2, lines.size()); line++) {
            String text = lines.get(line);
            if (line == 1 && lines.size() > 2) {
                text = ui.fit(Ui.BODY, text + "...", 3.3f, width - 40.0f);
            }
            ui.text(Ui.BODY, text, x + 8.0f, y + 16.0f + line * 5.5f, 3.3f, HeliosStyle.MUTED);
        }
        float switchX = x + width - 26.0f;
        float switchY = y + CARD_HEIGHT - 15.0f;
        toggle(paint, switchX, switchY, item.active(), item.locked());
        if (area) {
            region(switchX - 3.0f, switchY - 3.0f, 24.0f, 15.0f, () -> item.setEnabled(!item.enabled()));
            region(x, y, width, CARD_HEIGHT, () -> {
                module = item;
                settingsScroll = 0.0f;
                palette = null;
                confirmReset = false;
            });
            if (hover(switchX - 3.0f, switchY - 3.0f, 24.0f, 15.0f)) {
                tip = tip(item.name(), item.active() ? "Clic : desactiver le module." : "Clic : activer le module.");
            }
        }
    }

    private void tag(UiGraphics ui, Paint paint, String text, float x, float y, int color) {
        float width = ui.width(Ui.BOLD, text, 2.8f) + 5.0f;
        paint.round(x, y, width, 6.0f, 1.5f, Paint.alpha(color, 0.18f));
        ui.text(Ui.BOLD, text, x + 2.5f, y + 1.6f, 2.8f, color);
    }

    private void toggle(Paint paint, float x, float y, boolean on, boolean locked) {
        int track = locked ? HeliosStyle.DIM : on ? HeliosStyle.GREEN : HeliosStyle.OFF;
        paint.round(x, y, 18.0f, 9.0f, 4.5f, track);
        paint.dot(on ? x + 13.5f : x + 4.5f, y + 4.5f, 3.3f, HeliosStyle.WHITE);
    }

    private void scrollbar(Paint paint, float x, float top, float height, float scroll, float max) {
        if (max <= 0.0f) {
            return;
        }
        float thumb = Math.max(14.0f, height * height / (height + max));
        float y = top + (height - thumb) * (scroll / max);
        paint.round(x, top, 2.0f, height, 1.0f, HeliosStyle.LINE);
        paint.round(x, y, 2.0f, thumb, 1.0f, HeliosStyle.DIM);
    }

    // -- La page d'un module --------------------------------------------------------------------

    private void page(UiGraphics ui, Paint paint, HeliosModule item) {
        float left = SIDEBAR_WIDTH + 12.0f;
        boolean backHover = hover(left - 2.0f, 9.0f, 40.0f, 14.0f);
        ui.text(Ui.BOLD, "< RETOUR", left, 13.0f, 4.0f, backHover ? HeliosStyle.WHITE : HeliosStyle.SOFT);
        region(left - 2.0f, 9.0f, 40.0f, 14.0f, this::back);
        String title = item.name().toUpperCase(Locale.ROOT);
        String fitted = ui.fit(Ui.BOLD, title, 7.0f, COLUMN - (item.isAddition() ? 40.0f : 0.0f));
        ui.text(Ui.BOLD, fitted, left, 28.0f, 7.0f, HeliosStyle.WHITE);
        if (item.isAddition()) {
            tag(ui, paint, "AJOUT DE DOHY", left + ui.width(Ui.BOLD, fitted, 7.0f) + 5.0f, 29.0f, HeliosStyle.YELLOW);
            if (hover(left, 26.0f, COLUMN, 12.0f)) {
                tip = tip("Ajout de DoHy", "Helios n'a pas ce module : DoHy l'ajoute.");
            }
        }
        List<String> lines = ui.wrap(Ui.BODY, item.description(), 3.7f, COLUMN);
        float y = 41.0f;
        for (int index = 0; index < Math.min(5, lines.size()); index++) {
            ui.text(Ui.BODY, lines.get(index), left, y, 3.7f, HeliosStyle.SOFT);
            y += 6.0f;
        }
        y += 4.0f;
        // l'etat
        if (item.locked()) {
            ui.text(Ui.BOLD, "TOUJOURS ACTIF", left, y + 2.0f, 4.0f, HeliosStyle.GREEN);
        } else {
            toggle(paint, left, y, item.active(), false);
            ui.text(Ui.BOLD, item.active() ? "MODULE ACTIVE" : "MODULE DESACTIVE", left + 23.0f, y + 2.6f, 4.0f,
                    item.active() ? HeliosStyle.GREEN : HeliosStyle.MUTED);
            region(left - 1.0f, y - 2.0f, 90.0f, 13.0f, () -> item.setEnabled(!item.enabled()));
            if (hover(left - 1.0f, y - 2.0f, 90.0f, 13.0f)) {
                tip = tip(item.name(), item.active() ? "Clic : desactiver le module." : "Clic : activer le module.");
            }
        }
        y += 15.0f;
        String hint = hint(item);
        if (!hint.isEmpty()) {
            List<String> hintLines = ui.wrap(Ui.BODY, hint, 3.5f, COLUMN);
            for (int index = 0; index < Math.min(2, hintLines.size()); index++) {
                ui.text(Ui.BODY, hintLines.get(index), left, y, 3.5f, HeliosStyle.LIGHT);
                y += 5.5f;
            }
            y += 4.0f;
        }
        HudWidget widget = item.widget();
        if (widget != null) {
            String label = widget.placement() == null ? "PLACER DANS LE HUD" : "MODIFIER LE HUD";
            button(ui, paint, left, y, 110.0f, 16.0f, label, true, false, () -> {
                item.setEnabled(true);
                editHud(item);
            });
            if (hover(left, y, 110.0f, 16.0f)) {
                tip = tip(label.charAt(0) + label.substring(1).toLowerCase(Locale.ROOT),
                        "Ouvre l'editeur du HUD, ce widget selectionne.");
            }
            y += 22.0f;
        }
        float resetY = H - 22.0f;
        if (widget != null) {
            preview(ui, paint, widget, left, y, COLUMN, resetY - y - 6.0f);
        }
        reset(ui, item, left, resetY);
        settings(ui, paint, item);
    }

    private void back() {
        module = null;
        palette = null;
        capturing = null;
        confirmReset = false;
    }

    private void reset(UiGraphics ui, HeliosModule item, float x, float y) {
        String label = confirmReset ? "CONFIRMER LA REINITIALISATION" : "REINITIALISER LE MODULE";
        float width = ui.width(Ui.BOLD, label, 3.8f) + 4.0f;
        boolean hovered = hover(x - 2.0f, y, width, 14.0f);
        if (confirmReset && !hover(x - 12.0f, y - 12.0f, width + 24.0f, 34.0f)) {
            confirmReset = false;
            label = "REINITIALISER LE MODULE";
        }
        ui.text(Ui.BOLD, label, x, y + 4.0f, 3.8f, hovered || confirmReset ? HeliosStyle.ACCENT : HeliosStyle.MUTED);
        region(x - 2.0f, y, width, 14.0f, () -> {
            if (confirmReset) {
                item.reset();
                confirmReset = false;
                palette = null;
            } else {
                confirmReset = true;
            }
        });
        if (hovered) {
            tip = tip("Reinitialiser le module", "Remet ses reglages, son etat et sa place a l'ecran par defaut.");
        }
    }

    /** Une phrase sur la touche du module, ou sur ce qu'il fait a l'ecran. */
    private static String hint(HeliosModule item) {
        if (item == HudModule.INSTANCE) {
            return "Chaque module peut remplacer ces reglages pour lui seul, dans sa propre page.";
        }
        for (Setting<?, ?> setting : item.settings()) {
            if (setting instanceof KeySetting key) {
                if (key.isNone()) {
                    return "Aucune touche : choisis-en une dans " + key.name() + ".";
                }
                String name = key.format(key.get());
                return switch (key.mode()) {
                    case HOLD -> "Maintiens " + name + " pour l'utiliser.";
                    case TOGGLE -> "Appuie sur " + name + " pour l'allumer, encore pour l'eteindre.";
                    case PRESS -> "Appuie sur " + name + " pour l'utiliser.";
                };
            }
        }
        return item.widget() == null ? "Ce module n'affiche rien a l'ecran : il agit sur le jeu." : "";
    }

    private void preview(UiGraphics ui, Paint paint, HudWidget widget, float x, float y, float width, float height) {
        if (height < 30.0f) {
            return;
        }
        ui.text(Ui.BOLD, "APERCU EN DIRECT", x, y, 3.6f, HeliosStyle.MUTED);
        float boxY = y + 7.0f;
        float boxHeight = height - 7.0f;
        paint.framed(x, boxY, width, boxHeight, 3.0f, HeliosStyle.DARK, HeliosStyle.EDGE, 1);
        double w = widget.screenWidth(true);
        double h = widget.screenHeight(true);
        if (w <= 0.0d || h <= 0.0d) {
            return;
        }
        float fit = (float) Math.min(1.5d, Math.min((width - 12.0f) / w, (boxHeight - 12.0f) / h));
        float drawX = x + (width - (float) w * fit) / 2.0f;
        float drawY = boxY + (boxHeight - (float) h * fit) / 2.0f;
        Matrix3x2fStack pose = ui.raw().pose();
        pose.pushMatrix();
        pose.translate(drawX, drawY);
        pose.scale(fit, fit);
        widget.draw(new HudPainter(ui.raw(), unit() * fit), 0.0d, 0.0d, w, h, 1.0f, true);
        pose.popMatrix();
        ui.raw().nextStratum();
    }

    // -- Les reglages ---------------------------------------------------------------------------

    private void settings(UiGraphics ui, Paint paint, HeliosModule item) {
        float left = SIDEBAR_WIDTH + 192.0f;
        float width = W - left - 10.0f;
        float top = 34.0f;
        float bottom = H - 8.0f;
        List<Setting<?, ?>> list = new ArrayList<>();
        for (Setting<?, ?> setting : item.settings()) {
            if (setting.isVisible()) {
                list.add(setting);
            }
        }
        ui.text(Ui.BOLD, "REGLAGES", left, 14.0f, 4.4f, HeliosStyle.WHITE);
        if (list.isEmpty()) {
            ui.text(Ui.BODY, "Ce module n'a pas de reglage.", left, top + 4.0f, 3.6f, HeliosStyle.MUTED);
            return;
        }
        float height = 0.0f;
        String section = null;
        for (Setting<?, ?> setting : list) {
            if (!setting.section().equals(section)) {
                section = setting.section();
                height += 12.0f;
            }
            height += ROW_HEIGHT + (setting == palette ? 14.0f : 0.0f);
        }
        settingsMax = Math.max(0.0f, height - (bottom - top));
        settingsScroll = Math.max(0.0f, Math.min(settingsMax, settingsScroll));
        ui.scissor((int) left - 2, (int) top, (int) width + 4, (int) (bottom - top));
        float y = top - settingsScroll;
        section = null;
        for (Setting<?, ?> setting : list) {
            if (!setting.section().equals(section)) {
                section = setting.section();
                if (y + 12.0f > top && y < bottom) {
                    String label = section.toUpperCase(Locale.ROOT);
                    float labelWidth = ui.width(Ui.BOLD, label, 3.4f);
                    ui.text(Ui.BOLD, label, left, y + 4.0f, 3.4f, HeliosStyle.MUTED);
                    paint.rect(left + labelWidth + 4.0f, y + 5.5f, width - labelWidth - 4.0f, 0.5f, HeliosStyle.LINE);
                }
                y += 12.0f;
            }
            float rowHeight = ROW_HEIGHT + (setting == palette ? 14.0f : 0.0f);
            if (y + rowHeight > top && y < bottom) {
                row(ui, paint, setting, left, y, width, top, bottom);
            }
            y += rowHeight;
        }
        ui.endScissor();
        scrollbar(paint, W - 6.0f, top, bottom - top, settingsScroll, settingsMax);
    }

    private void row(UiGraphics ui, Paint paint, Setting<?, ?> setting, float x, float y, float width, float top,
                     float bottom) {
        boolean inside = mouseY >= top && mouseY < bottom;
        boolean hovered = inside && hover(x - 2.0f, y, width + 4.0f, ROW_HEIGHT - 2.0f);
        if (hovered) {
            paint.round(x - 2.0f, y, width + 4.0f, ROW_HEIGHT - 2.0f, 2.0f, 0x661E1D23);
        }
        float controlWidth = 74.0f;
        float labelWidth = width - controlWidth - 12.0f;
        ui.text(Ui.BOLD, ui.fit(Ui.BOLD, setting.name(), 4.0f, labelWidth), x, y + 3.5f, 4.0f, HeliosStyle.TEXT);
        String under = setting.isInherited() ? "Comme le reglage global" : setting.description();
        if (!under.isEmpty()) {
            ui.text(Ui.BODY, ui.fit(Ui.BODY, under, 3.1f, labelWidth), x, y + 10.5f, 3.1f,
                    setting.isInherited() ? HeliosStyle.DIM : HeliosStyle.MUTED);
        }
        if (hovered && !setting.description().isEmpty()) {
            tip = tip(setting.name(), setting.description());
        }
        float cx = x + width - controlWidth - 8.0f;
        float cy = y + 4.0f;
        control(ui, paint, setting, cx, cy, controlWidth, inside);
        if (!setting.isDefault()) {
            float rx = x + width - 6.0f;
            boolean resetHover = inside && hover(rx - 1.0f, cy, 8.0f, 10.0f);
            ui.text(Ui.BOLD, "x", rx + 0.5f, cy + 2.8f, 3.6f, resetHover ? HeliosStyle.ACCENT : HeliosStyle.DIM);
            if (inside) {
                region(rx - 1.0f, cy, 8.0f, 10.0f, () -> {
                    setting.reset();
                    if (setting == palette) {
                        palette = null;
                    }
                });
            }
            if (resetHover) {
                tip = tip("Remettre par defaut", setting.isInherited() ? "Suit de nouveau le reglage global."
                        : "Valeur par defaut : " + setting.defaultLabel() + ".");
            }
        }
    }

    private void control(UiGraphics ui, Paint paint, Setting<?, ?> setting, float x, float y, float width,
                         boolean inside) {
        int valueColor = setting.isInherited() ? HeliosStyle.MUTED : HeliosStyle.WHITE;
        if (setting instanceof BoolSetting bool) {
            toggle(paint, x + width - 18.0f, y + 0.5f, bool.on(), false);
            if (inside) {
                region(x + width - 22.0f, y - 2.0f, 24.0f, 14.0f, bool::toggle);
            }
        } else if (setting instanceof ChoiceSetting<?> choice) {
            paint.round(x, y, width, 10.0f, 2.0f, HeliosStyle.CARD);
            boolean leftHover = inside && hover(x, y, width / 2.0f, 10.0f);
            boolean rightHover = inside && hover(x + width / 2.0f, y, width / 2.0f, 10.0f);
            ui.text(Ui.BOLD, "<", x + 3.0f, y + 3.0f, 3.6f, leftHover ? HeliosStyle.ACCENT : HeliosStyle.MUTED);
            ui.right(Ui.BOLD, ">", x + width - 3.0f, y + 3.0f, 3.6f, rightHover ? HeliosStyle.ACCENT
                    : HeliosStyle.MUTED);
            String label = ui.fit(Ui.BOLD, shown(choice), 3.6f, width - 16.0f);
            ui.centered(Ui.BOLD, label, x + width / 2.0f, y + 3.0f, 3.6f, valueColor);
            if (inside) {
                region(x, y, width / 2.0f, 10.0f, choice::previous);
                region(x + width / 2.0f, y, width / 2.0f, 10.0f, choice::next);
            }
        } else if (setting instanceof NumberSetting number) {
            float bar = width - 24.0f;
            float ratio = (float) number.ratio();
            boolean active = dragging == number;
            paint.round(x, y + 4.0f, bar, 2.0f, 1.0f, HeliosStyle.OFF);
            paint.round(x, y + 4.0f, bar * ratio, 2.0f, 1.0f, setting.isInherited() ? HeliosStyle.DIM
                    : HeliosStyle.ACCENT);
            paint.dot(x + bar * ratio, y + 5.0f, active ? 3.2f : 2.6f, HeliosStyle.WHITE);
            ui.right(Ui.BOLD, ui.fit(Ui.BOLD, shown(number), 3.4f, 22.0f), x + width, y + 3.0f, 3.4f, valueColor);
            if (inside) {
                region(x - 3.0f, y, bar + 6.0f, 10.0f, () -> {
                    dragging = number;
                    dragLeft = x;
                    dragWidth = bar;
                    number.ratio((mouseX - x) / bar);
                });
            }
        } else if (setting instanceof ColorSetting color) {
            int value = color.color();
            paint.framed(x, y, 10.0f, 10.0f, 2.0f, value | 0xFF000000, HeliosStyle.EDGE, 1);
            if ((value >>> 24) < 0xFF) {
                paint.rect(x + 5.0f, y + 1.0f, 4.0f, 8.0f, HeliosStyle.DARK);
                paint.rect(x + 5.0f, y + 1.0f, 4.0f, 8.0f, value);
            }
            ui.text(Ui.BOLD, ui.fit(Ui.BOLD, shown(color), 3.4f, width - 14.0f), x + 14.0f, y + 3.0f, 3.4f,
                    valueColor);
            if (inside) {
                region(x, y, width, 10.0f, () -> palette = palette == color ? null : color);
            }
            if (palette == color) {
                swatches(paint, color, x + width - swatchesWidth(color), y + 14.0f, inside);
            }
        } else if (setting instanceof TextSetting text) {
            boolean editing = capturing == text;
            paint.framed(x, y, width, 10.0f, 2.0f, HeliosStyle.DARK, editing ? HeliosStyle.ACCENT : HeliosStyle.EDGE,
                    1);
            String value = editing ? typed + (System.currentTimeMillis() / 500L % 2L == 0L ? "_" : "")
                    : shown(text);
            ui.text(Ui.BODY, ui.fit(Ui.BODY, value, 3.4f, width - 6.0f), x + 3.0f, y + 3.2f, 3.4f,
                    editing ? HeliosStyle.WHITE : valueColor);
            if (inside) {
                region(x, y, width, 10.0f, () -> {
                    capturing = text;
                    typed.setLength(0);
                    typed.append(text.get());
                });
            }
        } else if (setting instanceof KeySetting key) {
            boolean listening = capturing == key;
            boolean modes = key.modeList().size() > 1;
            float keyWidth = modes ? width - 30.0f : width;
            paint.framed(x, y, keyWidth, 10.0f, 2.0f, listening ? HeliosStyle.CARD_HOVER : HeliosStyle.CARD,
                    listening ? HeliosStyle.ACCENT : HeliosStyle.EDGE, 1);
            String label = listening ? "Appuie sur une touche" : key.format(key.get());
            ui.centered(Ui.BOLD, ui.fit(Ui.BOLD, label, 3.4f, keyWidth - 4.0f), x + keyWidth / 2.0f, y + 3.0f, 3.4f,
                    listening ? HeliosStyle.ACCENT : key.isNone() ? HeliosStyle.MUTED : HeliosStyle.WHITE);
            if (inside) {
                region(x, y, keyWidth, 10.0f, () -> capturing = key);
                if (hover(x, y, keyWidth, 10.0f)) {
                    tip = tip(key.name(), listening ? "Echap : annuler. Retour arriere : aucune touche. Les boutons "
                            + "du milieu et de cote de la souris marchent aussi." : "Clic : choisir une autre touche.");
                }
            }
            if (modes) {
                float modeX = x + keyWidth + 2.0f;
                paint.round(modeX, y, 28.0f, 10.0f, 2.0f, HeliosStyle.CARD);
                ui.centered(Ui.BOLD, ui.fit(Ui.BOLD, key.mode().label(), 3.0f, 26.0f), modeX + 14.0f, y + 3.3f, 3.0f,
                        HeliosStyle.SOFT);
                if (inside) {
                    region(modeX, y, 28.0f, 10.0f, key::cycleMode);
                    if (hover(modeX, y, 28.0f, 10.0f)) {
                        tip = tip("Mode de la touche", "Maintenir : actif tant que la touche est tenue. Basculer : "
                                + "un appui l'allume, le suivant l'eteint. Appuyer : agit a chaque appui.");
                    }
                }
            }
        }
    }

    private static float swatchesWidth(ColorSetting color) {
        return PALETTE.length * 11.0f - 2.0f + (color.hasAlpha() ? 4.0f + OPACITY.length * 11.0f : 0.0f);
    }

    private void swatches(Paint paint, ColorSetting color, float x, float y, boolean inside) {
        float size = 9.0f;
        for (int index = 0; index < PALETTE.length; index++) {
            int base = PALETTE[index];
            int chosen = color.hasAlpha() ? (color.color() & 0xFF000000) | (base & 0xFFFFFF) : base;
            float sx = x + index * (size + 2.0f);
            paint.framed(sx, y, size, size, 2.0f, base, HeliosStyle.EDGE, 1);
            if (inside) {
                region(sx, y, size, size, () -> color.set(chosen));
            }
        }
        if (!color.hasAlpha()) {
            return;
        }
        for (int index = 0; index < OPACITY.length; index++) {
            float sx = x + PALETTE.length * (size + 2.0f) + 4.0f + index * 11.0f;
            int alpha = Math.round(OPACITY[index] * 255.0f);
            paint.framed(sx, y, size, size, 2.0f, HeliosStyle.DARK, HeliosStyle.EDGE, 1);
            int shade = (alpha << 24) | (color.color() & 0xFFFFFF);
            paint.round(sx + 1.0f, y + 1.0f, size - 2.0f, size - 2.0f, 1.5f, shade);
            if (inside) {
                region(sx, y, size, size, () -> color.set((alpha << 24) | (color.color() & 0xFFFFFF)));
            }
        }
    }

    private void button(UiGraphics ui, Paint paint, float x, float y, float w, float h, String label, boolean primary,
                        boolean selected, Runnable action) {
        boolean hovered = hover(x, y, w, h);
        int face = primary ? (hovered ? HeliosStyle.ACCENT_HOVER : HeliosStyle.ACCENT)
                : selected ? HeliosStyle.RAISED : hovered ? HeliosStyle.CARD_HOVER : HeliosStyle.CARD;
        paint.round(x, y, w, h, 2.5f, face);
        if (!primary) {
            paint.outline(x, y, w, h, 2.5f, HeliosStyle.EDGE, 1);
        }
        ui.centered(Ui.BOLD, label, x + w / 2.0f, y + (h - 4.0f) / 2.0f, 4.0f, HeliosStyle.WHITE);
        region(x, y, w, h, action);
    }

    // -- Entrees --------------------------------------------------------------------------------

    @Override
    protected boolean backgroundClicked(double x, double y, int button) {
        if (capturing instanceof KeySetting key) {
            // le clic gauche et le clic droit annulent ; les autres boutons de la souris se choisissent
            if (button >= 2) {
                key.set(InputConstants.Type.MOUSE.getOrCreate(button));
            }
            capturing = null;
            return true;
        }
        if (capturing instanceof TextSetting text) {
            text.set(typed.toString());
            capturing = null;
        }
        if (button != 0) {
            return false;
        }
        for (Region region : drawnRegions) {
            if (region.contains(x, y)) {
                UiScreen.click(1.0f);
                region.action().run();
                return true;
            }
        }
        palette = null;
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging != null) {
            dragging.ratio((designX(event.x()) - dragLeft) / dragWidth);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = null;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double screenX, double screenY, double scrollX, double scrollY) {
        if (designX(screenX) < SIDEBAR_WIDTH) {
            return super.mouseScrolled(screenX, screenY, scrollX, scrollY);
        }
        if (module != null) {
            settingsScroll = (float) Math.max(0.0d, Math.min(settingsMax, settingsScroll - scrollY * 12.0d));
        } else {
            listScroll = (float) Math.max(0.0d, Math.min(listMax, listScroll - scrollY * 14.0d));
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (capturing instanceof KeySetting key) {
            if (event.key() == GLFW.GLFW_KEY_BACKSPACE || event.key() == GLFW.GLFW_KEY_DELETE) {
                key.set(InputConstants.UNKNOWN);
            } else if (event.key() != GLFW.GLFW_KEY_ESCAPE) {
                key.set(InputConstants.getKey(event));
            }
            capturing = null;
            return true;
        }
        if (capturing instanceof TextSetting text) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                capturing = null;
            } else if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
                text.set(typed.toString());
                capturing = null;
            } else if (event.key() == GLFW.GLFW_KEY_BACKSPACE && !typed.isEmpty()) {
                typed.setLength(typed.length() - 1);
            }
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_ESCAPE && module != null && parent == null) {
            back();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (capturing instanceof TextSetting text) {
            String add = event.codepointAsString();
            if (typed.length() + add.length() <= text.maxLength() && add.chars().noneMatch(Character::isISOControl)) {
                typed.append(add);
            }
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
