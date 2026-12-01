package fr.atraxterra.dohy.client.loyalty;

import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.ViewScreen;
import fr.atraxterra.dohy.palamod.PalaMod;
import fr.atraxterra.dohy.palamod.loyalty.DailyRewards;
import fr.atraxterra.dohy.palamod.loyalty.LoyaltyView;
import fr.atraxterra.dohy.util.MoneyFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Le calendrier de fidelite ({@code UIDailyReward} de PalaLoyalty) : « Connecte-toi 7 jours
 * d'affilee pour recuperer des recompenses exclusives ». La progression du cycle, puis les sept
 * jours : six cartes, et la grande carte du septieme jour sur son motif. Chaque carte a le ruban de
 * son etat (vert : a recuperer, gris : deja recupere, rouge : pas encore ouvert), son gain, et en
 * bas son bouton « RECUPERER », « DEJA RECUPERE » ou le compte a rebours (« DISPONIBLE DANS »,
 * {@code %dh:%02dmin}).
 *
 * <p>Les rubans, le cadenas et le motif sont les images du jar ; le reste est dessine au style du kit.
 * Les objets arrivent tels quels du serveur : leurs noms s'ecrivent ici, dans la langue du joueur.
 */
public class DailyRewardScreen extends UiScreen implements ViewScreen<LoyaltyView> {

    private static final int W = 470;
    private static final int H = 334;
    private static final float MARGIN = 18.0f;
    private static final float CLOSE_X = W - 30.0f;
    private static final float CLOSE_Y = 11.0f;
    private static final float CLOSE_SIZE = 16.0f;
    /** La barre de progression, et le compteur a sa droite. */
    private static final float BAR_Y = 63.0f;
    private static final float BAR_H = 9.0f;
    private static final float BAR_W = W - 2 * MARGIN - 46.0f;
    /** Les six cartes, sur trois colonnes. */
    private static final float GRID_Y = 92.0f;
    private static final float CARD_W = 138.0f;
    private static final float CARD_H = 72.0f;
    private static final float COLUMN_GAP = 10.0f;
    private static final float ROW_GAP = 13.0f;
    /** La carte du septieme jour, sur toute la largeur. */
    private static final float LAST_Y = GRID_Y + 2 * (CARD_H + ROW_GAP);
    private static final float LAST_W = W - 2 * MARGIN;
    private static final float LAST_H = 60.0f;
    /** Les rubans : 180 x 52 (508 x 52 pour le septieme jour), reduits. */
    private static final float RIBBON_SCALE = 0.4667f;
    private static final float RIBBON_H = 52 * RIBBON_SCALE;
    /** Le bas d'une carte : bouton, etat ou compte a rebours. */
    private static final float ACTION_H = 14.0f;

    private static final int BACKGROUND = 0xFF151418;
    private static final int CARD = 0xFF1E1D22;
    private static final int GREEN = 0xFF2DC80E;
    private static final int GREEN_DARK = 0xFF1B7A08;
    private static final int GOLD = 0xFFE8B13A;

    private static final Identifier RIBBON_GRAY = texture("ribbon_gray");
    private static final Identifier RIBBON_GREEN = texture("ribbon_green");
    private static final Identifier RIBBON_RED = texture("ribbon_red");
    private static final Identifier RIBBON_LAST_GRAY = texture("ribbon_day7");
    private static final Identifier RIBBON_LAST_GREEN = texture("ribbon_day7_green");
    private static final Identifier RIBBON_LAST_RED = texture("ribbon_day7_red");
    private static final Identifier LOCKED = texture("locked");
    private static final Identifier PATTERN = texture("day7_pattern");

    /** L'etat d'un jour, et la couleur de son ruban. */
    private enum DayState {
        CLAIMABLE, CLAIMED, LOCKED, TOO_LATE
    }

    private LoyaltyView view;
    /** Quand la vue est arrivee : le compte a rebours en part. */
    private long received = System.currentTimeMillis();
    /** Les jours dont la demande est partie, en attendant la reponse du serveur. */
    private int pending;
    /** Le dernier jour recupere, et quand : sa carte s'illumine un instant. */
    private int flashDay;
    private double flashAt;
    private final double opened = Anim.now();

    public DailyRewardScreen(LoyaltyView view) {
        super(Component.literal("Fidelite"), W, H);
        this.view = view;
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "textures/gui/loyalty/" + name + ".png");
    }

    @Override
    public Identifier viewId() {
        return LoyaltyView.ID;
    }

    @Override
    public void accept(LoyaltyView next) {
        for (int day = 1; day <= days(next); day++) {
            if (next.claimed(day) && !view.claimed(day)) {
                flashDay = day;
                flashAt = Anim.now();
            }
        }
        this.view = next;
        this.received = System.currentTimeMillis();
        this.pending = 0;
    }

    @Override
    protected void build() {
    }

    @Override
    protected float lift() {
        return 6.0f * (1.0f - Anim.easeOut(Anim.progress(opened, 0.25d)));
    }

    // -- L'etat ----------------------------------------------------------------------------------

    /** Les jours du cycle : sept, ou moins si le serveur en donne moins (la mise en page en tient sept). */
    private static int days(LoyaltyView view) {
        return Math.min(7, view.slots().size());
    }

    private DayState state(int day) {
        if (view.claimed(day) || (pending & (1 << (day - 1))) != 0) {
            return DayState.CLAIMED;
        }
        if (day <= view.day()) {
            return DayState.CLAIMABLE;
        }
        // Un jour s'ouvre a chaque nouveau jour de connexion ; le cycle finit dans daysLeft jours.
        return day - view.day() < view.daysLeft() ? DayState.LOCKED : DayState.TOO_LATE;
    }

    /** Les minutes avant le prochain jour, depuis l'arrivee de la vue. */
    private long minutesToNext() {
        long elapsed = (System.currentTimeMillis() - received) / 60000L;
        return Math.max(0L, view.minutesToNext() - elapsed);
    }

    /** Le compte a rebours d'un jour pas encore ouvert : {@code 3h:12min}, ou {@code 2j 03h}. */
    private String countdown(int day) {
        long minutes = minutesToNext() + (long) Math.max(0, day - view.day() - 1) * 1440L;
        if (minutes < 1440L) {
            return String.format("%dh:%02dmin", minutes / 60L, minutes % 60L);
        }
        return String.format("%dj %02dh", minutes / 1440L, (minutes % 1440L) / 60L);
    }

    private int claimedCount() {
        int count = 0;
        for (int day = 1; day <= days(view); day++) {
            if (state(day) == DayState.CLAIMED) {
                count++;
            }
        }
        return count;
    }

    // -- Le dessin -------------------------------------------------------------------------------

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        p.shadow(6, 10, W - 12, H - 8, 18, Paint.alpha(0xFF000000, 0.6f));
        p.framed(0, 0, W, H, 8.0f, BACKGROUND, Ui.Theme.EDGE, 1);
        p.roundGradient(1, 1, W - 2, 44, 7.0f, 0xFF2B2310, BACKGROUND);
        g.textShaded(Ui.TITLE, "FIDELITE", MARGIN, 11, 16, 0xFFFFFFFF, 0xFF3A2A06, 1.0f);
        g.text(Ui.BODY, "Connecte-toi 7 jours d'affilee pour recuperer des recompenses exclusives", MARGIN, 30, 5.5f,
                Ui.Theme.TEXT2);
        boolean closeHovered = inside(mouseX, mouseY, CLOSE_X, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE);
        p.framed(CLOSE_X, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE, 4.0f, closeHovered ? Ui.RED : 0xFF2A2C31, Ui.Theme.LINE2, 1);
        g.texture(Ui.CLOSE, Math.round(CLOSE_X + 4), Math.round(CLOSE_Y + 4), 8, 8, 32, 32);

        progress(g);

        int days = days(view);
        int hoveredDay = 0;
        for (int day = 1; day <= days; day++) {
            boolean last = day == days;
            float x = cardX(day, last);
            float y = cardY(day, last);
            float w = last ? LAST_W : CARD_W;
            float h = last ? LAST_H : CARD_H;
            boolean over = inside(mouseX, mouseY, x, y, w, h);
            if (over) {
                hoveredDay = day;
            }
            card(g, day, last, x, y, w, h, over, mouseX, mouseY);
        }
        if (hoveredDay > 0) {
            g.tooltip(tooltip(hoveredDay));
        }
    }

    /** « TA PROGRESSION » : un segment par jour, et le nombre de jours recuperes. */
    private void progress(UiGraphics g) {
        Paint p = g.paint();
        int days = Math.max(1, days(view));
        g.text(Ui.WIDE, "TA PROGRESSION", MARGIN, 52, 5.0f, Ui.Theme.MUTED);
        String right;
        if (claimedCount() >= days) {
            right = "TOUT EST RECUPERE  ·  UN NOUVEAU CYCLE COMMENCE DEMAIN";
        } else {
            int left = Math.max(0, view.daysLeft());
            right = "FIN DU CYCLE DANS " + left + (left > 1 ? " JOURS" : " JOUR");
        }
        g.right(Ui.PIXEL, right, MARGIN + BAR_W, 53, 5.0f, Ui.Theme.DIM);
        float gap = 3.0f;
        float segment = (BAR_W - gap * (days - 1)) / days;
        float pulse = Anim.pulse(1.2d);
        for (int day = 1; day <= days; day++) {
            float x = MARGIN + (day - 1) * (segment + gap);
            int color = switch (state(day)) {
                case CLAIMED -> GREEN;
                case CLAIMABLE -> Paint.mix(Ui.Theme.YELLOW, 0xFFFFE680, pulse);
                case LOCKED -> Ui.Theme.LINE2;
                case TOO_LATE -> Ui.Theme.EDGE;
            };
            p.round(x, BAR_Y, segment, BAR_H, 3.0f, color);
            g.centered(Ui.PIXEL, DailyRewards.roman(day), x + segment / 2.0f, BAR_Y + 2.0f, 4.5f,
                    state(day) == DayState.LOCKED || state(day) == DayState.TOO_LATE ? Ui.Theme.MUTED : 0xFF14240F);
        }
        String count = claimedCount() + "/" + days;
        g.right(Ui.TITLE, count, W - MARGIN, BAR_Y - 1.0f, 10.0f, claimedCount() >= days ? GREEN : Ui.Theme.TEXT);
    }

    private static float cardX(int day, boolean last) {
        return last ? MARGIN : MARGIN + ((day - 1) % 3) * (CARD_W + COLUMN_GAP);
    }

    private static float cardY(int day, boolean last) {
        return last ? LAST_Y : GRID_Y + ((day - 1) / 3) * (CARD_H + ROW_GAP);
    }

    /** Le bouton d'une carte (ou la place de son etat). */
    private static float actionX(boolean last, float x, float w) {
        return last ? x + w - 148.0f : x + 10.0f;
    }

    private static float actionY(boolean last, float y) {
        return last ? y + 32.0f : y + 51.0f;
    }

    private static float actionW(boolean last, float w) {
        return last ? 132.0f : w - 20.0f;
    }

    private void card(UiGraphics g, int day, boolean last, float x, float y, float w, float h, boolean over,
                      double mouseX, double mouseY) {
        Paint p = g.paint();
        DayState state = state(day);
        LoyaltyView.Slot slot = view.slots().get(day - 1);
        int border = switch (state) {
            case CLAIMABLE -> Paint.alpha(GREEN, 0.55f + 0.35f * Anim.pulse(1.6d));
            case CLAIMED, LOCKED, TOO_LATE -> last ? Paint.alpha(GOLD, 0.6f) : Ui.Theme.EDGE;
        };
        if (state == DayState.CLAIMABLE) {
            p.shadow(x, y + 2, w, h, 10, Paint.alpha(GREEN, 0.16f));
        }
        p.framed(x, y, w, h, 5.0f, over ? Paint.mix(CARD, 0xFFFFFFFF, 0.04f) : CARD, border, 1);
        if (last) {
            p.image(PATTERN, x + 2, y + 2, w - 4, h - 4, 0.0f, 0.0f, 546, 86, 546, 86,
                    state == DayState.CLAIMED ? 0x66FFFFFF : 0xD0FFFFFF);
        }
        float flash = day == flashDay ? 1.0f - Anim.progress(flashAt, 0.7d) : 0.0f;
        if (flash > 0.0f) {
            p.round(x, y, w, h, 5.0f, Paint.alpha(GREEN, 0.35f * flash));
        }

        // Le gain : l'icone, puis une ligne par chose donnee.
        float iconSize = last ? 24.0f : 20.0f;
        float iconX = x + (last ? 18.0f : 12.0f);
        float iconY = y + (last ? 24.0f : 24.0f);
        p.round(iconX - 3, iconY - 3, iconSize + 6, iconSize + 6, 4.0f, Paint.alpha(0xFF000000, 0.35f));
        g.item(slot.icon(), iconX, iconY, iconSize, false);
        List<String> lines = lines(slot);
        float textX = iconX + iconSize + 9.0f;
        float textW = last ? actionX(true, x, w) - textX - 12.0f : x + w - 8.0f - textX;
        float size = last ? 6.0f : 5.5f;
        float step = last ? 9.0f : 8.5f;
        int shown = Math.min(lines.size(), last ? 3 : 2);
        float textY = iconY + iconSize / 2.0f - (shown * step) / 2.0f + 1.0f;
        for (int index = 0; index < shown; index++) {
            String line = lines.get(index);
            if (index == shown - 1 && lines.size() > shown) {
                line = line + "  (+" + (lines.size() - shown) + ")";
            }
            g.text(Ui.BODY, g.fit(Ui.BODY, line, size, textW), textX, textY + index * step, size,
                    index == 0 ? Ui.Theme.TEXT : Ui.Theme.TEXT2);
        }

        // Ce qui a ete recupere s'efface.
        if (state == DayState.CLAIMED) {
            p.round(x + 1, y + 1, w - 2, h - 2, 4.0f, Paint.alpha(BACKGROUND, 0.55f));
        }
        action(g, day, state, last, actionX(last, x, w), actionY(last, y), actionW(last, w), mouseX, mouseY);
        ribbon(g, day, state, last, x, y, w);
    }

    /** Le ruban du jour, a cheval sur le haut de la carte, et « JOUR I ». */
    private void ribbon(UiGraphics g, int day, DayState state, boolean last, float x, float y, float w) {
        Paint p = g.paint();
        Identifier texture = switch (state) {
            case CLAIMABLE -> last ? RIBBON_LAST_GREEN : RIBBON_GREEN;
            case CLAIMED -> last ? RIBBON_LAST_GRAY : RIBBON_GRAY;
            case LOCKED, TOO_LATE -> last ? RIBBON_LAST_RED : RIBBON_RED;
        };
        int textureW = last ? 508 : 180;
        float ribbonW = textureW * RIBBON_SCALE;
        float ribbonX = x + w / 2.0f - ribbonW / 2.0f;
        float ribbonY = y - 7.0f;
        p.image(texture, ribbonX, ribbonY, ribbonW, RIBBON_H, 0.0f, 0.0f, textureW, 52, textureW, 52, 0xFFFFFFFF);
        String label = "JOUR " + DailyRewards.roman(day);
        g.textShaded(Ui.TITLE, label, x + w / 2.0f - g.width(Ui.TITLE, label, 7.0f) / 2.0f,
                ribbonY + RIBBON_H / 2.0f - 4.5f, 7.0f, 0xFFFFFFFF, 0x99000000, 0.6f);
    }

    /** Le bas de la carte : « RECUPERER », « DEJA RECUPERE », ou quand le jour s'ouvrira. */
    private void action(UiGraphics g, int day, DayState state, boolean last, float x, float y, float w,
                        double mouseX, double mouseY) {
        Paint p = g.paint();
        float h = last ? 16.0f : ACTION_H;
        float middle = x + w / 2.0f;
        switch (state) {
            case CLAIMABLE -> {
                boolean over = inside(mouseX, mouseY, x, y, w, h);
                p.shadow(x + 1, y + 2, w - 2, h, 5, Paint.alpha(0xFF000000, 0.4f));
                p.roundGradient(x, y, w, h, 4.0f, over ? 0xFF4BE52B : GREEN, over ? 0xFF2DB012 : GREEN_DARK);
                p.outline(x, y, w, h, 4.0f, Paint.alpha(0xFFFFFFFF, over ? 0.45f : 0.25f), 1);
                g.centered(Ui.TITLE, "RECUPERER", middle, y + h / 2.0f - 3.5f, 7.0f, 0xFFFFFFFF);
            }
            case CLAIMED -> {
                String text = "DEJA RECUPERE";
                float width = g.width(Ui.WIDE, text, 5.0f) + 10.0f;
                p.check(middle - width / 2.0f + 3.0f, y + h / 2.0f, 6.0f, GREEN);
                g.text(Ui.WIDE, text, middle - width / 2.0f + 10.0f, y + h / 2.0f - 2.5f, 5.0f, Ui.Theme.MUTED);
            }
            case LOCKED -> {
                String prefix = "DISPONIBLE DANS ";
                String time = countdown(day);
                float prefixW = g.width(Ui.PIXEL, prefix, 5.0f);
                float timeW = g.width(Ui.BOLD, time, 5.5f);
                float total = 8.0f + 5.0f + prefixW + timeW;
                float left = middle - total / 2.0f;
                p.round(x, y, w, h, 4.0f, Paint.alpha(0xFF000000, 0.3f));
                p.image(LOCKED, left, y + h / 2.0f - 4.7f, 8.0f, 9.3f, 0.0f, 0.0f, 54, 63, 54, 63, 0xFFFFFFFF);
                g.text(Ui.PIXEL, prefix, left + 13.0f, y + h / 2.0f - 2.5f, 5.0f, Ui.Theme.DIM);
                g.text(Ui.BOLD, time, left + 13.0f + prefixW, y + h / 2.0f - 3.0f, 5.5f, Ui.Theme.TEXT2);
            }
            case TOO_LATE -> {
                p.round(x, y, w, h, 4.0f, Paint.alpha(0xFF000000, 0.3f));
                g.centered(Ui.PIXEL, "HORS DELAI POUR CE CYCLE", middle, y + h / 2.0f - 2.5f, 5.0f, Ui.Theme.DIM);
            }
        }
    }

    /** Les lignes d'un gain : l'argent, puis les objets ({@code 16 x Lingot de paladium}). */
    private static List<String> lines(LoyaltyView.Slot slot) {
        List<String> lines = new ArrayList<>();
        if (slot.money() > 0) {
            lines.add(MoneyFormat.exact(slot.money()) + " $");
        }
        for (ItemStack stack : slot.items()) {
            String name = stack.getHoverName().getString();
            lines.add(stack.getCount() > 1 ? stack.getCount() + " x " + name : name);
        }
        if (lines.isEmpty()) {
            lines.add("Une surprise");
        }
        return lines;
    }

    private List<Component> tooltip(int day) {
        LoyaltyView.Slot slot = view.slots().get(day - 1);
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.literal("Jour " + DailyRewards.roman(day)).withStyle(ChatFormatting.GOLD));
        if (slot.money() > 0) {
            tooltip.add(Component.literal(MoneyFormat.exact(slot.money()) + " $").withStyle(ChatFormatting.YELLOW));
        }
        for (ItemStack stack : slot.items()) {
            tooltip.add(Component.literal(stack.getCount() > 1 ? stack.getCount() + " x " : "")
                    .append(stack.getHoverName()).withStyle(ChatFormatting.WHITE));
        }
        tooltip.add(switch (state(day)) {
            case CLAIMABLE -> Component.literal("Clic : recuperer").withStyle(ChatFormatting.GREEN);
            case CLAIMED -> Component.literal("Deja recupere").withStyle(ChatFormatting.GRAY);
            case LOCKED -> Component.literal("Disponible dans " + countdown(day)).withStyle(ChatFormatting.RED);
            case TOO_LATE -> Component.literal("Ce cycle finira avant ce jour").withStyle(ChatFormatting.DARK_GRAY);
        });
        return tooltip;
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float w, float h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    // -- Les entrees -----------------------------------------------------------------------------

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
        int days = days(view);
        for (int day = 1; day <= days; day++) {
            boolean last = day == days;
            float x = cardX(day, last);
            float y = cardY(day, last);
            float w = last ? LAST_W : CARD_W;
            float h = last ? LAST_H : CARD_H;
            // Toute la carte d'un jour a recuperer est un bouton (le bouton du bas en est la cible visible).
            if (state(day) == DayState.CLAIMABLE && inside(mouseX, mouseY, x, y, w, h)) {
                claim(day);
                return true;
            }
        }
        return false;
    }

    /** Entree ou Espace : le premier jour a recuperer. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_SPACE) {
            for (int day = 1; day <= days(view); day++) {
                if (state(day) == DayState.CLAIMABLE) {
                    claim(day);
                    return true;
                }
            }
        }
        return super.keyPressed(event);
    }

    private void claim(int day) {
        pending |= 1 << (day - 1);
        UiScreen.click(1.2f);
        UiClient.send(LoyaltyView.ID, "claim", "", day);
    }
}
