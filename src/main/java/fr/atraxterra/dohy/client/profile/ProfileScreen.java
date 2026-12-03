package fr.atraxterra.dohy.client.profile;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.ViewScreen;
import fr.atraxterra.dohy.profile.ProfileBanner;
import fr.atraxterra.dohy.profile.ProfileData;
import fr.atraxterra.dohy.profile.ProfileView;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Le profil et la vitrine ({@code UIProfile}, {@code UIProfileBase} et {@code UIProfileShowcase} de
 * ProfileMod 7.5). Deux onglets : « Profil » (la banniere, la tete et sa pastille, le grade, le nom,
 * la nation, ou il est, le temps de jeu, les metiers et la description) et « Vitrine » (le taux de
 * completion, six badges mis en avant, six objets en vitrine). Sur son propre profil, on change la
 * banniere, la description, les badges et les objets ; les fenetres du jar (bannieres, badges,
 * objets, liste des badges) s'ouvrent par-dessus.
 *
 * <p>Les cotes viennent du jar (maquette 1920 x 1080), divisees par quatre.
 */
public final class ProfileScreen extends UiScreen implements ViewScreen<ProfileView> {

    private static final int W = 480;
    private static final int H = 270;
    private static final float PX = 40.0f;
    private static final float PY = 8.0f;
    private static final float PW = 400.0f;
    private static final float PH = 254.0f;

    private static final int WINDOW = 0xFF16171B;
    private static final int CARD = 0xFF1E1D23;
    private static final int CARD_HOVER = 0xFF26252D;
    private static final int EDGE = 0xFF2C2B36;
    private static final int DARK = 0xFF121216;
    private static final int TEXT = 0xFFE9E8EE;
    private static final int SOFT = 0xFFB4B3BE;
    private static final int MUTED = 0xFF8A8A96;
    private static final int DIM = 0xFF55556A;
    private static final int ACCENT = 0xFFEF3926;
    private static final int GREEN = 0xFF25E251;
    private static final int[] JOB_COLORS = {0xFFEF3926, 0xFF2F5BEA, 0xFFFAC400, 0xFFEC4FB5};
    private static final String[] JOB_NAMES = {"Mineur", "Chasseur", "Fermier", "Alchimiste"};

    private static final Identifier ADD = Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/profile/add.png");
    private static final Identifier EDIT = Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
            "textures/gui/profile/edit.png");

    private enum Popup { NONE, BANNER, BADGE, ITEM, LIST }

    private record Region(float x, float y, float w, float h, Runnable action) {
        boolean contains(double px, double py) {
            return px >= x && py >= y && px < x + w && py < y + h;
        }
    }

    private ProfileView view;
    private final List<Region> regions = new ArrayList<>();
    private final List<Region> drawnRegions = new ArrayList<>();
    private double mouseX;
    private double mouseY;
    private List<Component> tip;
    private ItemStack itemTip = ItemStack.EMPTY;

    private Popup popup = Popup.NONE;
    private int popupSlot;
    private String chosen = "";
    private float popupScroll;
    private float popupMax;

    private boolean editing;
    private final StringBuilder draft = new StringBuilder();
    private long opened = Util.getMillis();

    public ProfileScreen(ProfileView view) {
        super(Component.literal("Profil"), W, H);
        this.view = view;
    }

    @Override
    public void accept(ProfileView next) {
        this.view = next;
        if (!next.self()) {
            editing = false;
            popup = Popup.NONE;
        }
    }

    @Override
    public Identifier viewId() {
        return ProfileView.ID;
    }

    @Override
    protected void build() {
    }

    private static <T> T itemOf(List<T> list, int index, T fallback) {
        return index >= 0 && index < list.size() ? list.get(index) : fallback;
    }

    private boolean hover(float x, float y, float w, float h) {
        return mouseX >= x && mouseY >= y && mouseX < x + w && mouseY < y + h;
    }

    private void region(float x, float y, float w, float h, Runnable action) {
        regions.add(new Region(x, y, w, h, action));
    }

    private static List<Component> lines(String title, String body) {
        return body == null || body.isEmpty() ? List.of(Component.literal(title))
                : List.of(Component.literal(title), Component.literal(body));
    }

    private void send(String verb, String argument, int amount) {
        UiClient.send(ProfileView.ID, verb, argument, amount);
    }

    // -- Dessin ---------------------------------------------------------------------------------

    @Override
    protected void drawBackground(UiGraphics ui, double mx, double my) {
        boolean blocked = popup != Popup.NONE;
        this.mouseX = blocked ? -1.0e6d : mx;
        this.mouseY = blocked ? -1.0e6d : my;
        regions.clear();
        tip = null;
        itemTip = ItemStack.EMPTY;
        Paint paint = ui.paint();
        paint.shadow(PX + 3.0f, PY + 5.0f, PW - 6.0f, PH - 4.0f, 12.0f, 0x99000000);
        paint.framed(PX, PY, PW, PH, 5.0f, WINDOW, EDGE, 1);
        header(ui, paint);
        if (view.tab() == 1) {
            showcase(ui, paint);
        } else {
            profile(ui, paint);
        }
        if (popup != Popup.NONE) {
            this.mouseX = mx;
            this.mouseY = my;
            regions.clear();
            tip = null;
            itemTip = ItemStack.EMPTY;
            ui.raw().nextStratum();
            popup(ui, paint);
        }
        drawnRegions.clear();
        drawnRegions.addAll(regions);
    }

    @Override
    protected void drawForeground(UiGraphics ui, double mx, double my) {
        if (!itemTip.isEmpty()) {
            ui.tooltip(itemTip);
        } else if (tip != null) {
            ui.tooltip(tip);
        }
    }

    private void header(UiGraphics ui, Paint paint) {
        float x = PX + 12.0f;
        x = tab(ui, paint, "PROFIL", x, 0);
        tab(ui, paint, "VITRINE", x + 6.0f, 1);
        String who = view.self() ? "TON PROFIL" : "PROFIL DE " + view.name().toUpperCase(Locale.ROOT);
        ui.right(Ui.BOLD, who, PX + PW - 30.0f, PY + 11.0f, 3.8f, MUTED);
        float closeX = PX + PW - 22.0f;
        float closeY = PY + 7.0f;
        boolean hovered = hover(closeX, closeY, 13.0f, 13.0f);
        paint.round(closeX, closeY, 13.0f, 13.0f, 2.5f, hovered ? ACCENT : CARD);
        paint.cross(closeX + 6.5f, closeY + 6.5f, 5.5f, 0xFFFFFFFF);
        region(closeX, closeY, 13.0f, 13.0f, this::onClose);
        paint.rect(PX + 1.0f, PY + 24.0f, PW - 2.0f, 0.5f, EDGE);
    }

    private float tab(UiGraphics ui, Paint paint, String label, float x, int index) {
        boolean active = view.tab() == index;
        float width = ui.width(Ui.BOLD, label, 4.6f) + 14.0f;
        boolean hovered = hover(x, PY + 6.0f, width, 18.0f);
        ui.centered(Ui.BOLD, label, x + width / 2.0f, PY + 11.5f, 4.6f, active ? 0xFFFFFFFF : hovered ? SOFT : MUTED);
        if (active) {
            paint.round(x + 4.0f, PY + 21.5f, width - 8.0f, 2.0f, 1.0f, ACCENT);
        }
        if (!active) {
            region(x, PY + 6.0f, width, 18.0f, () -> {
                editing = false;
                send("tab", "", index);
            });
        }
        return x + width;
    }

    // -- L'onglet Profil -------------------------------------------------------------------------

    private void profile(UiGraphics ui, Paint paint) {
        double time = (Util.getMillis() - opened) / 1000.0d;
        float bx = PX + 12.0f;
        float by = PY + 30.0f;
        float bw = PW - 24.0f;
        float bh = 70.0f;
        BannerArt.draw(ui, ProfileBanner.of(view.banner()), bx, by, bw, bh, time);
        paint.outline(bx, by, bw, bh, 3.0f, Paint.alpha(0xFF000000, 0.35f), 1);
        if (view.self()) {
            float ex = bx + bw - 20.0f;
            float ey = by + 6.0f;
            boolean hovered = hover(ex, ey, 14.0f, 14.0f);
            paint.round(ex, ey, 14.0f, 14.0f, 3.0f, hovered ? Paint.alpha(ACCENT, 0.9f) : 0xB3121216);
            paint.image(EDIT, ex + 3.5f, ey + 3.0f, 7.0f, 8.0f, 0.0f, 0.0f, 70, 80, 70, 80, 0xFFFFFFFF);
            region(ex, ey, 14.0f, 14.0f, () -> openPopup(Popup.BANNER, 0, view.banner()));
            if (hovered) {
                tip = lines("Modifier la banniere", "Change le theme de ta banniere.");
            }
        }
        // la tete et sa pastille
        float hx = PX + 24.0f;
        float hy = PY + 72.0f;
        paint.round(hx, hy, 58.0f, 58.0f, 5.0f, 0xFF222127);
        head(ui, Math.round(hx + 3.0f), Math.round(hy + 3.0f), 52);
        paint.dot(hx + 54.0f, hy + 4.0f, 6.5f, 0xFF222127);
        paint.dot(hx + 54.0f, hy + 4.0f, 4.2f, GREEN);
        // le grade, le nom, la nation
        float nx = hx + 66.0f;
        float ny = by + bh + 6.0f;
        if (!view.grade().isEmpty()) {
            float gw = ui.width(Ui.BOLD, view.grade(), 3.4f) + 7.0f;
            paint.round(nx, ny + 1.5f, gw, 8.0f, 2.0f, Paint.alpha(view.gradeColor(), 0.22f));
            ui.text(Ui.BOLD, view.grade(), nx + 3.5f, ny + 3.8f, 3.4f, view.gradeColor());
            nx += gw + 4.0f;
        }
        ui.text(Ui.BOLD, view.name(), nx, ny, 10.0f, 0xFFFFFFFF);
        float after = nx + ui.width(Ui.BOLD, view.name(), 10.0f) + 5.0f;
        if (!view.nation().isEmpty()) {
            ui.text(Ui.BODY, ui.fit(Ui.BODY, view.nation(), 4.4f, PX + PW - 140.0f - after), after, ny + 4.6f, 4.4f,
                    Paint.alpha(view.nationColor(), 0.85f));
        }
        // en ligne, le temps de jeu
        float ly = ny + 16.0f;
        float lx = hx + 66.0f;
        paint.dot(lx + 2.5f, ly + 2.2f, 2.0f, GREEN);
        String online = "En ligne";
        ui.text(Ui.BODY, online, lx + 7.0f, ly, 4.2f, Paint.alpha(0xFFFFFFFF, 0.6f));
        float px = lx + 7.0f + ui.width(Ui.BODY, online, 4.2f) + 2.5f;
        ui.text(Ui.BOLD, view.place(), px, ly, 4.2f, 0xFFFFFFFF);
        float tx = px + ui.width(Ui.BOLD, view.place(), 4.2f) + 12.0f;
        ui.text(Ui.BODY, "Temps de jeu", tx, ly, 4.2f, Paint.alpha(0xFFFFFFFF, 0.6f));
        ui.text(Ui.BOLD, played(view.playTicks()), tx + ui.width(Ui.BODY, "Temps de jeu", 4.2f) + 2.5f, ly, 4.2f,
                0xFFFFFFFF);
        jobs(ui, paint, PX + PW - 128.0f, by + bh + 4.0f);
        description(ui, paint, PX + 24.0f, PY + 142.0f, PW - 48.0f, PH - 146.0f);
    }

    private void head(UiGraphics ui, int x, int y, int size) {
        var connection = minecraft.getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(view.uuid());
        PlayerFaceExtractor.extractRenderState(ui.raw(), info == null ? DefaultPlayerSkin.getDefaultSkin()
                : info.getSkin(), x, y, size);
    }

    /** « 03J 12H 05M », comme le jar. */
    private static String played(long ticks) {
        long minutes = ticks / 1200L;
        return String.format(Locale.ROOT, "%02dJ %02dH %02dM", minutes / 1440L, minutes % 1440L / 60L,
                minutes % 60L);
    }

    private void jobs(UiGraphics ui, Paint paint, float x, float y) {
        ItemStack[] icons = {new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.BOW), new ItemStack(Items.WHEAT),
            new ItemStack(Items.BLAZE_POWDER)};
        for (int index = 0; index < Math.min(4, view.jobs().length); index++) {
            float tx = x + (index % 2) * 60.0f;
            float ty = y + (index / 2) * 17.0f;
            boolean hovered = hover(tx, ty, 56.0f, 14.0f);
            paint.round(tx, ty, 56.0f, 14.0f, 3.0f, hovered ? CARD_HOVER : CARD);
            paint.rect(tx, ty + 3.0f, 1.2f, 8.0f, JOB_COLORS[index]);
            ui.item(icons[index], tx + 4.0f, ty + 2.5f, 9.0f, false);
            ui.text(Ui.BOLD, "NIV. " + view.jobs()[index], tx + 16.0f, ty + 5.0f, 3.8f, 0xFFFFFFFF);
            if (hovered) {
                tip = lines(JOB_NAMES[index], "Niveau " + view.jobs()[index] + ".");
            }
        }
    }

    private void description(UiGraphics ui, Paint paint, float x, float y, float w, float h) {
        paint.framed(x, y, w, h, 4.0f, editing ? 0xFF1A191F : CARD, editing ? Paint.alpha(ACCENT, 0.8f) : EDGE, 1);
        ui.text(Ui.BOLD, "DESCRIPTION", x + 8.0f, y + 7.0f, 3.6f, MUTED);
        float size = 4.6f;
        float lineHeight = 6.6f;
        float textWidth = w - 16.0f;
        if (editing) {
            String shown = draft + (System.currentTimeMillis() / 500L % 2L == 0L ? "_" : " ");
            float ty = y + 17.0f;
            for (String line : layout(ui, shown, size, textWidth)) {
                ui.text(Ui.BODY, line, x + 8.0f, ty, size, TEXT);
                ty += lineHeight;
            }
            ui.right(Ui.BODY, draft.length() + " / " + ProfileData.DESCRIPTION_MAX, x + w - 8.0f, y + 7.0f, 3.4f,
                    draft.length() >= ProfileData.DESCRIPTION_MAX ? ACCENT : DIM);
            ui.text(Ui.BODY, "Entree : nouvelle ligne. Echap : annuler.", x + 8.0f, y + h - 12.0f, 3.4f, DIM);
            button(ui, paint, x + w - 120.0f, y + h - 16.0f, 52.0f, 12.0f, "ANNULER", false, () -> editing = false);
            button(ui, paint, x + w - 64.0f, y + h - 16.0f, 56.0f, 12.0f, "VALIDER", true, this::saveDescription);
            return;
        }
        String text = view.description();
        if (text.isEmpty()) {
            ui.text(Ui.BODY, view.self() ? "Ecris quelques mots sur toi : clique le crayon." : "Aucune description.",
                    x + 8.0f, y + 17.0f, size, DIM);
        } else {
            float ty = y + 17.0f;
            for (String line : layout(ui, text, size, textWidth)) {
                if (ty + lineHeight > y + h - 4.0f) {
                    break;
                }
                ui.text(Ui.BODY, line, x + 8.0f, ty, size, Paint.alpha(0xFFFFFFFF, 0.75f));
                ty += lineHeight;
            }
        }
        if (view.self()) {
            float ex = x + w - 18.0f;
            float ey = y + 5.0f;
            boolean hovered = hover(ex, ey, 12.0f, 12.0f);
            paint.round(ex, ey, 12.0f, 12.0f, 2.5f, hovered ? ACCENT : 0xFF2A2931);
            paint.image(EDIT, ex + 3.0f, ey + 2.5f, 6.0f, 7.0f, 0.0f, 0.0f, 70, 80, 70, 80, 0xFFFFFFFF);
            region(ex, ey, 12.0f, 12.0f, this::startEditing);
            region(x, y, w, h, this::startEditing);
            if (hovered) {
                tip = lines("Modifier la description", "Quelques mots sur toi, " + ProfileData.DESCRIPTION_MAX
                        + " lettres au plus.");
            }
        }
    }

    /** Le texte coupe a la largeur, les retours a la ligne gardes. */
    private static List<String> layout(UiGraphics ui, String text, float size, float width) {
        List<String> out = new ArrayList<>();
        for (String paragraph : text.split("\n", -1)) {
            if (paragraph.isEmpty()) {
                out.add("");
                continue;
            }
            out.addAll(ui.wrap(Ui.BODY, paragraph, size, width));
        }
        return out;
    }

    private void startEditing() {
        editing = true;
        draft.setLength(0);
        draft.append(view.description());
    }

    private void saveDescription() {
        editing = false;
        send("description", draft.toString(), 0);
    }

    // -- L'onglet Vitrine ------------------------------------------------------------------------

    private void showcase(UiGraphics ui, Paint paint) {
        float x = PX + 12.0f;
        float y = PY + 30.0f;
        float w = PW - 24.0f;
        // le taux de completion
        paint.framed(x, y, w, 108.0f, 4.0f, CARD, EDGE, 1);
        ui.text(Ui.BOLD, "TAUX DE COMPLETION", x + 10.0f, y + 9.0f, 3.8f, MUTED);
        float barWidth = 126.0f;
        progress(ui, paint, x + 10.0f, y + 22.0f, barWidth, "Succes valides", view.done(), view.total());
        progress(ui, paint, x + 10.0f, y + 46.0f, barWidth, "Etapes remplies", view.steps(), view.stepsTotal());
        ui.text(Ui.BOLD, String.valueOf(view.done()), x + 10.0f, y + 74.0f, 12.0f, 0xFFFFFFFF);
        ui.text(Ui.BODY, view.done() > 1 ? "badges" : "badge", x + 12.0f + ui.width(Ui.BOLD,
                String.valueOf(view.done()), 12.0f), y + 81.0f, 4.4f, MUTED);
        ui.text(Ui.BODY, "sur " + view.total() + " succes", x + 10.0f, y + 92.0f, 3.6f, DIM);
        // les badges mis en avant
        float right = x + 156.0f;
        ui.text(Ui.BOLD, "BADGES MIS EN AVANT", right, y + 9.0f, 3.8f, MUTED);
        ui.text(Ui.BODY, "mis en avant par " + view.name(), right, y + 16.0f, 3.4f, DIM);
        float caseSize = 30.0f;
        float gap = 5.0f;
        for (int slot = 0; slot < ProfileData.SLOTS; slot++) {
            float cx = right + slot * (caseSize + gap);
            float cy = y + 26.0f;
            ProfileView.Badge badge = itemOf(view.featured(), slot, ProfileView.Badge.EMPTY);
            boolean hovered = hover(cx, cy, caseSize, caseSize);
            paint.framed(cx, cy, caseSize, caseSize, 4.0f, hovered && view.self() ? 0xFF1B1A21 : DARK,
                    badge.isEmpty() ? EDGE : Paint.alpha(ACCENT, 0.7f), 1);
            if (!badge.isEmpty()) {
                ui.item(badge.icon(), cx + 5.0f, cy + 5.0f, 20.0f, false);
                if (hovered) {
                    tip = List.of(Component.literal(badge.name()), Component.literal(badge.category()),
                            Component.literal(badge.description()));
                }
            } else if (view.self()) {
                paint.image(ADD, cx + 10.0f, cy + 10.0f, 10.0f, 10.0f, 0.0f, 0.0f, 100, 100, 100, 100,
                        hovered ? 0xFFFFFFFF : DIM);
            }
            if (view.self()) {
                int index = slot;
                region(cx, cy, caseSize, caseSize, () -> openPopup(Popup.BADGE, index, badge.id()));
                if (hovered && badge.isEmpty()) {
                    tip = lines("Mettre un badge en avant", "Choisis un de tes succes valides.");
                }
            }
        }
        button(ui, paint, right, y + 66.0f, 104.0f, 14.0f, "VOIR TOUS LES BADGES", false,
                () -> openPopup(Popup.LIST, 0, ""));
        // la vitrine
        float vy = y + 114.0f;
        float vh = PH - (vy - PY) - 8.0f;
        paint.framed(x, vy, w, vh, 4.0f, CARD, EDGE, 1);
        ui.text(Ui.BOLD, "VITRINE", x + 10.0f, vy + 9.0f, 3.8f, MUTED);
        ui.text(Ui.BODY, view.self() ? "Six objets a montrer : clique une case pour en choisir un de ton inventaire."
                : "Les objets que " + view.name() + " met en avant.", x + 46.0f, vy + 9.2f, 3.4f, DIM);
        float itemSize = 50.0f;
        float itemGap = (w - 20.0f - ProfileData.SLOTS * itemSize) / (ProfileData.SLOTS - 1);
        for (int slot = 0; slot < ProfileData.SLOTS; slot++) {
            float cx = x + 10.0f + slot * (itemSize + itemGap);
            float cy = vy + 22.0f;
            ItemStack stack = itemOf(view.showcase(), slot, ItemStack.EMPTY);
            boolean hovered = hover(cx, cy, itemSize, itemSize);
            paint.framed(cx, cy, itemSize, itemSize, 5.0f, hovered && view.self() ? 0xFF1B1A21 : DARK,
                    stack.isEmpty() ? EDGE : 0xFF3A3946, 1);
            if (!stack.isEmpty()) {
                paint.glow(cx + itemSize / 2.0f, cy + itemSize / 2.0f, itemSize * 0.45f, 0x18FFFFFF);
                ui.item(stack, cx + 9.0f, cy + 9.0f, 32.0f, false);
                if (hovered) {
                    itemTip = stack;
                }
            } else if (view.self()) {
                paint.image(ADD, cx + 19.0f, cy + 19.0f, 12.0f, 12.0f, 0.0f, 0.0f, 100, 100, 100, 100,
                        hovered ? 0xFFFFFFFF : DIM);
            }
            if (view.self()) {
                int index = slot;
                region(cx, cy, itemSize, itemSize, () -> openPopup(Popup.ITEM, index, ""));
                if (hovered && stack.isEmpty()) {
                    tip = lines("Mettre un objet en vitrine", "Tu le gardes : la vitrine en montre une copie.");
                }
            }
        }
    }

    private void progress(UiGraphics ui, Paint paint, float x, float y, float width, String label, long value,
                          long total) {
        float ratio = total <= 0L ? 0.0f : Math.min(1.0f, value / (float) total);
        ui.text(Ui.BOLD, label, x, y, 4.4f, 0xFFFFFFFF);
        ui.right(Ui.BOLD, Math.round(ratio * 100.0f) + " %", x + width, y, 4.4f, 0xFFFFFFFF);
        paint.round(x, y + 8.0f, width, 6.0f, 3.0f, DARK);
        if (ratio > 0.0f) {
            paint.round(x + 1.0f, y + 9.0f, Math.max(4.0f, (width - 2.0f) * ratio), 4.0f, 2.0f, GREEN);
        }
        ui.right(Ui.BODY, value + " / " + total, x + width, y + 16.5f, 3.2f, DIM);
    }

    private void button(UiGraphics ui, Paint paint, float x, float y, float w, float h, String label, boolean primary,
                        Runnable action) {
        boolean hovered = hover(x, y, w, h);
        int face = primary ? (hovered ? 0xFF3FD52C : 0xFF2DB51D) : hovered ? CARD_HOVER : 0xFF25242C;
        paint.round(x, y, w, h, 3.0f, face);
        if (!primary) {
            paint.outline(x, y, w, h, 3.0f, EDGE, 1);
        }
        ui.centered(Ui.BOLD, label, x + w / 2.0f, y + (h - 3.8f) / 2.0f, 3.8f, 0xFFFFFFFF);
        region(x, y, w, h, action);
    }

    // -- Les fenetres ---------------------------------------------------------------------------

    private void openPopup(Popup kind, int slot, String current) {
        popup = kind;
        popupSlot = slot;
        chosen = current == null ? "" : current;
        popupScroll = 0.0f;
        editing = false;
    }

    private void popup(UiGraphics ui, Paint paint) {
        paint.round(PX, PY, PW, PH, 5.0f, 0xB3000000);
        float w = 300.0f;
        float h = 196.0f;
        float x = (W - w) / 2.0f;
        float y = (H - h) / 2.0f;
        paint.shadow(x + 3.0f, y + 5.0f, w - 6.0f, h - 4.0f, 12.0f, 0xCC000000);
        paint.framed(x, y, w, h, 5.0f, WINDOW, EDGE, 1);
        String title;
        String subtitle;
        switch (popup) {
            case BANNER -> {
                title = "BANNIERES";
                subtitle = "Change le theme de ta banniere.";
            }
            case BADGE -> {
                title = "BADGES";
                subtitle = "Choisis un badge pour le mettre en avant.";
            }
            case ITEM -> {
                title = "VITRINE";
                subtitle = "Choisis un objet de ton inventaire a mettre en avant.";
            }
            default -> {
                title = "LISTE DES BADGES DE " + view.name().toUpperCase(Locale.ROOT);
                subtitle = view.done() + " succes valides sur " + view.total() + ".";
            }
        }
        ui.text(Ui.BOLD, title, x + 10.0f, y + 9.0f, 5.6f, 0xFFFFFFFF);
        ui.text(Ui.BODY, subtitle, x + 10.0f, y + 18.0f, 3.8f, MUTED);
        float closeX = x + w - 20.0f;
        boolean closeHover = hover(closeX, y + 7.0f, 12.0f, 12.0f);
        paint.round(closeX, y + 7.0f, 12.0f, 12.0f, 2.5f, closeHover ? ACCENT : CARD);
        paint.cross(closeX + 6.0f, y + 13.0f, 5.0f, 0xFFFFFFFF);
        region(closeX, y + 7.0f, 12.0f, 12.0f, () -> popup = Popup.NONE);
        float top = y + 28.0f;
        float bottom = y + h - (popup == Popup.LIST ? 8.0f : 26.0f);
        switch (popup) {
            case BANNER -> banners(ui, paint, x + 10.0f, top, w - 20.0f, bottom - top);
            case BADGE -> badgeGrid(ui, paint, x + 10.0f, top, w - 20.0f, bottom - top, true);
            case ITEM -> items(ui, paint, x + 10.0f, top, w - 20.0f, bottom - top);
            default -> badgeGrid(ui, paint, x + 10.0f, top, w - 20.0f, bottom - top, false);
        }
        if (popup == Popup.LIST) {
            return;
        }
        float by = y + h - 20.0f;
        boolean canClear = popup == Popup.BADGE ? !itemOf(view.featured(), popupSlot, ProfileView.Badge.EMPTY)
                .isEmpty() : popup == Popup.ITEM && !itemOf(view.showcase(), popupSlot, ItemStack.EMPTY).isEmpty();
        if (canClear) {
            button(ui, paint, x + 10.0f, by, 60.0f, 13.0f, "RETIRER", false, () -> {
                send(popup == Popup.BADGE ? "badge" : "item", "", popupSlot);
                popup = Popup.NONE;
            });
        }
        boolean ready = !chosen.isEmpty();
        if (ready) {
            button(ui, paint, x + w - 74.0f, by, 64.0f, 13.0f, "VALIDER", true, this::validate);
        } else {
            paint.round(x + w - 74.0f, by, 64.0f, 13.0f, 3.0f, 0xFF1B1C1F);
            ui.centered(Ui.BOLD, "VALIDER", x + w - 42.0f, by + 4.6f, 3.8f, DIM);
        }
    }

    private void validate() {
        switch (popup) {
            case BANNER -> send("banner", chosen, 0);
            case BADGE -> send("badge", chosen, popupSlot);
            case ITEM -> send("item", chosen, popupSlot);
            default -> {
            }
        }
        popup = Popup.NONE;
    }

    private void scrollArea(float content, float height) {
        popupMax = Math.max(0.0f, content - height);
        popupScroll = Math.max(0.0f, Math.min(popupMax, popupScroll));
    }

    private void scrollbar(Paint paint, float x, float top, float height) {
        if (popupMax <= 0.0f) {
            return;
        }
        float thumb = Math.max(12.0f, height * height / (height + popupMax));
        float y = top + (height - thumb) * (popupScroll / popupMax);
        paint.round(x, top, 1.5f, height, 0.75f, EDGE);
        paint.round(x, y, 1.5f, thumb, 0.75f, DIM);
    }

    private void banners(UiGraphics ui, Paint paint, float x, float y, float w, float h) {
        double time = (Util.getMillis() - opened) / 1000.0d;
        int columns = 3;
        float gap = 6.0f;
        float cw = (w - gap * (columns - 1)) / columns;
        float ch = 26.0f;
        float rowHeight = ch + 12.0f;
        ProfileBanner[] all = ProfileBanner.values();
        int rows = (all.length + columns - 1) / columns;
        scrollArea(rows * rowHeight, h);
        ui.scissor((int) x - 1, (int) y, (int) w + 2, (int) h);
        for (int index = 0; index < all.length; index++) {
            ProfileBanner banner = all[index];
            float cx = x + (index % columns) * (cw + gap);
            float cy = y + (index / columns) * rowHeight - popupScroll;
            if (cy + rowHeight < y || cy > y + h) {
                continue;
            }
            boolean open = banner.unlocked(view.done());
            boolean selected = banner.id().equals(chosen);
            boolean hovered = mouseY >= y && mouseY < y + h && hover(cx, cy, cw, ch);
            BannerArt.draw(ui, banner, cx, cy, cw, ch, time);
            if (!open) {
                paint.rect(cx, cy, cw, ch, 0xB3000000);
                ui.centered(Ui.BOLD, banner.badges() + " BADGES", cx + cw / 2.0f, cy + ch / 2.0f - 2.0f, 3.6f,
                        SOFT);
            }
            paint.outline(cx, cy, cw, ch, 2.0f, selected ? ACCENT : hovered && open ? 0xCCFFFFFF : EDGE,
                    selected ? 2 : 1);
            ui.text(Ui.BOLD, banner.label(), cx, cy + ch + 3.0f, 3.6f, open ? TEXT : DIM);
            if (banner.id().equals(view.banner())) {
                ui.right(Ui.BODY, "actuelle", cx + cw, cy + ch + 3.0f, 3.2f, MUTED);
            }
            if (mouseY >= y && mouseY < y + h) {
                if (open) {
                    region(cx, cy, cw, ch, () -> chosen = banner.id());
                } else if (hovered) {
                    tip = lines(banner.label(), "S'ouvre a " + banner.badges() + " succes valides (tu en as "
                            + view.done() + ").");
                }
            }
        }
        ui.endScissor();
        scrollbar(paint, x + w + 3.0f, y, h);
    }

    /** Les badges : ceux a choisir (valides seulement), ou la liste de tous. */
    private void badgeGrid(UiGraphics ui, Paint paint, float x, float y, float w, float h, boolean picking) {
        List<ProfileView.Badge> list = new ArrayList<>();
        for (ProfileView.Badge badge : view.badges()) {
            if (!picking || badge.done()) {
                list.add(badge);
            }
        }
        if (list.isEmpty()) {
            ui.centered(Ui.BOLD, "AUCUN SUCCES VALIDE", x + w / 2.0f, y + h / 2.0f - 6.0f, 4.6f, SOFT);
            ui.centered(Ui.BODY, "Les succes (/succes) que tu valides deviennent des badges.", x + w / 2.0f,
                    y + h / 2.0f + 2.0f, 3.6f, MUTED);
            return;
        }
        float cell = 26.0f;
        int columns = (int) Math.floor((w + 2.0f) / (cell + 2.0f));
        int rows = (list.size() + columns - 1) / columns;
        scrollArea(rows * (cell + 2.0f), h);
        boolean area = mouseY >= y && mouseY < y + h;
        ui.scissor((int) x - 1, (int) y, (int) w + 2, (int) h);
        for (int index = 0; index < list.size(); index++) {
            ProfileView.Badge badge = list.get(index);
            float cx = x + (index % columns) * (cell + 2.0f);
            float cy = y + (index / columns) * (cell + 2.0f) - popupScroll;
            if (cy + cell < y || cy > y + h) {
                continue;
            }
            boolean hovered = area && hover(cx, cy, cell, cell);
            boolean selected = picking && badge.id().equals(chosen);
            paint.framed(cx, cy, cell, cell, 3.0f, hovered ? 0xFF1B1A21 : DARK,
                    selected ? ACCENT : badge.done() ? 0xFF3A3946 : EDGE, selected ? 2 : 1);
            ui.item(badge.icon(), cx + 5.0f, cy + 5.0f, 16.0f, false);
        }
        // les objets se dessinent apres les formes : le voile des succes a valider passe devant eux
        ui.raw().nextStratum();
        for (int index = 0; index < list.size(); index++) {
            ProfileView.Badge badge = list.get(index);
            float cx = x + (index % columns) * (cell + 2.0f);
            float cy = y + (index / columns) * (cell + 2.0f) - popupScroll;
            if (cy + cell < y || cy > y + h) {
                continue;
            }
            boolean hovered = area && hover(cx, cy, cell, cell);
            if (!badge.done()) {
                paint.round(cx + 1.0f, cy + 1.0f, cell - 2.0f, cell - 2.0f, 2.5f, 0xB3121216);
            }
            if (hovered) {
                String state = badge.done() ? " \u00B7 valide" : " \u00B7 a valider";
                tip = List.of(Component.literal(badge.name()), Component.literal(badge.category() + state),
                        Component.literal(badge.description()));
            }
            if (picking && area) {
                region(cx, cy, cell, cell, () -> chosen = badge.id());
            }
        }
        ui.endScissor();
        scrollbar(paint, x + w + 3.0f, y, h);
    }

    private void items(UiGraphics ui, Paint paint, float x, float y, float w, float h) {
        List<ProfileView.Slot> list = view.inventory();
        if (list.isEmpty()) {
            ui.centered(Ui.BOLD, "TON INVENTAIRE EST VIDE", x + w / 2.0f, y + h / 2.0f - 6.0f, 4.6f, SOFT);
            return;
        }
        float cell = 26.0f;
        int columns = (int) Math.floor((w + 2.0f) / (cell + 2.0f));
        int rows = (list.size() + columns - 1) / columns;
        scrollArea(rows * (cell + 2.0f), h);
        boolean area = mouseY >= y && mouseY < y + h;
        ui.scissor((int) x - 1, (int) y, (int) w + 2, (int) h);
        for (int index = 0; index < list.size(); index++) {
            ProfileView.Slot slot = list.get(index);
            float cx = x + (index % columns) * (cell + 2.0f);
            float cy = y + (index / columns) * (cell + 2.0f) - popupScroll;
            if (cy + cell < y || cy > y + h) {
                continue;
            }
            String key = String.valueOf(slot.slot());
            boolean hovered = area && hover(cx, cy, cell, cell);
            boolean selected = key.equals(chosen);
            paint.framed(cx, cy, cell, cell, 3.0f, hovered ? 0xFF1B1A21 : DARK, selected ? ACCENT : EDGE,
                    selected ? 2 : 1);
            ui.item(slot.stack(), cx + 5.0f, cy + 5.0f, 16.0f, false);
            if (hovered) {
                itemTip = slot.stack();
            }
            if (area) {
                region(cx, cy, cell, cell, () -> chosen = key);
            }
        }
        ui.endScissor();
        scrollbar(paint, x + w + 3.0f, y, h);
    }

    // -- Entrees --------------------------------------------------------------------------------

    @Override
    protected boolean backgroundClicked(double x, double y, int button) {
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
        if (editing && !(x >= PX + 24.0f && x < PX + PW - 24.0f && y >= PY + 142.0f && y < PY + PH - 4.0f)) {
            editing = false;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double screenX, double screenY, double scrollX, double scrollY) {
        if (popup != Popup.NONE) {
            popupScroll = (float) Math.max(0.0d, Math.min(popupMax, popupScroll - scrollY * 12.0d));
            return true;
        }
        return super.mouseScrolled(screenX, screenY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (editing) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                editing = false;
            } else if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && event.hasControlDown()) {
                saveDescription();
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                long breaks = draft.chars().filter(c -> c == '\n').count();
                if (breaks + 1 < ProfileData.DESCRIPTION_LINES && draft.length() < ProfileData.DESCRIPTION_MAX) {
                    draft.append('\n');
                }
            } else if (key == GLFW.GLFW_KEY_BACKSPACE && !draft.isEmpty()) {
                draft.setLength(draft.length() - 1);
            }
            return true;
        }
        if (popup != Popup.NONE) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                popup = Popup.NONE;
            } else if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && !chosen.isEmpty()
                    && popup != Popup.LIST) {
                validate();
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (editing) {
            String add = event.codepointAsString();
            if (draft.length() + add.length() <= ProfileData.DESCRIPTION_MAX && add.chars().noneMatch(
                    c -> Character.isISOControl(c) || c == '§')) {
                draft.append(add);
            }
            return true;
        }
        return super.charTyped(event);
    }
}
