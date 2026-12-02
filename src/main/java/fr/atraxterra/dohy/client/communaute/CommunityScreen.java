package fr.atraxterra.dohy.client.communaute;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.ViewScreen;
import fr.atraxterra.dohy.communaute.CommunityView;
import fr.atraxterra.dohy.util.MoneyFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * L'ecran d'un evenement communautaire ({@code UICommunityEvent} de PalaCommunityEvent) : le nom de
 * l'evenement aux couleurs de son theme, sa consigne et ses dates ; la progression de la communaute
 * et ses grands paliers, a reclamer d'un clic ; la progression du joueur et ses paliers, petits et
 * grands en alternance, donnes d'eux-memes ; ce que demande le PNJ, et le bouton du depot.
 *
 * <p>Chaque palier montre ses recompenses l'une apres l'autre, trois secondes chacune, et son seuil
 * au-dessus de lui, comme dans le jar. Le fond, l'embleme et les cases sont les images du theme
 * (celles du jar, {@code tools/community_assets.py}) ; un theme sans fond dans le jar a un degrade
 * a sa couleur.
 */
public class CommunityScreen extends UiScreen implements ViewScreen<CommunityView> {

    private static final int W = 480;
    private static final int H = 292;
    private static final float MARGIN = 18.0f;
    private static final float CLOSE_X = W - 30.0f;
    private static final float CLOSE_Y = 11.0f;
    private static final float CLOSE_SIZE = 16.0f;
    /** Les deux barres : leur debut, leur fin, leur hauteur. */
    private static final float BAR_X0 = MARGIN + 8.0f;
    private static final float BAR_X1 = W - MARGIN - 8.0f;
    private static final float BAR_H = 8.0f;
    private static final float COMMUNITY_Y = 88.0f;
    private static final float PERSONAL_Y = 158.0f;
    /** Les paliers : les grands, les petits. */
    private static final float BIG = 24.0f;
    private static final float SMALL = 19.0f;
    /** Le bas : ce que demande le PNJ, et le depot. */
    private static final float WANTED_Y = 206.0f;
    private static final float CARD_W = 76.0f;
    private static final float CARD_H = 46.0f;
    private static final float DEPOSIT_W = 136.0f;
    private static final float DEPOSIT_H = 62.0f;
    private static final float DEPOSIT_X = W - MARGIN - DEPOSIT_W;
    private static final float DEPOSIT_Y = 212.0f;
    /** Les images du jar : le fond (1 040 x 597), l'embleme (64), les cases (133 et 128). */
    private static final int BG_W = 1040;
    private static final int BG_H = 597;

    private static final int BACKGROUND = 0xFF141317;
    private static final int GREEN = 0xFF2DC80E;

    /** Les themes qui ont un fond (le jar en laisse trois vides), lus une fois. */
    private static final Map<String, Boolean> BACKGROUNDS = new HashMap<>();

    private CommunityView view;
    private final double opened = Anim.now();
    /** Les paliers communs dont la demande est partie, en attendant la reponse du serveur. */
    private final List<String> pending = new ArrayList<>();

    public CommunityScreen(CommunityView view) {
        super(Component.literal("Evenement communautaire"), W, H);
        this.view = view;
    }

    private static Identifier texture(String theme, String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/community/" + theme + "/" + name + ".png");
    }

    private static boolean hasBackground(String theme) {
        return BACKGROUNDS.computeIfAbsent(theme, key -> Minecraft.getInstance().getResourceManager()
                .getResource(texture(key, "background")).isPresent());
    }

    @Override
    public Identifier viewId() {
        return CommunityView.ID;
    }

    @Override
    public void accept(CommunityView next) {
        this.view = next;
        pending.clear();
    }

    @Override
    protected void build() {
    }

    @Override
    protected float lift() {
        return 6.0f * (1.0f - Anim.easeOut(Anim.progress(opened, 0.25d)));
    }

    // -- Les chiffres ----------------------------------------------------------------------------

    /** « 12 450 » : les milliers separes par une espace. */
    static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }

    private static String percent(double value) {
        return value >= 10.0d || value == Math.floor(value) ? Math.round(Math.floor(value)) + " %"
                : String.format(Locale.ROOT, "%.1f %%", value).replace('.', ',');
    }

    private static float barX(int percent) {
        return BAR_X0 + (BAR_X1 - BAR_X0) * Math.clamp(percent, 0, 100) / 100.0f;
    }

    /** Un palier commun se reclame : la communaute et le joueur y sont, et il ne l'est pas deja. */
    private boolean claimable(CommunityView.Step step) {
        return !step.done() && !pending.contains(step.id()) && view.communityPercent() >= step.percent()
                && view.personalPercent() >= step.required();
    }

    /** La recompense montree d'un palier : chacune trois secondes, a tour de role. */
    private static ItemStack shown(CommunityView.Step step) {
        if (step.items().isEmpty()) {
            return ItemStack.EMPTY;
        }
        int index = (int) ((System.currentTimeMillis() / 3000L) % step.items().size());
        return step.items().get(index);
    }

    // -- Le dessin -------------------------------------------------------------------------------

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        int color = view.color();
        p.shadow(6, 10, W - 12, H - 8, 18, Paint.alpha(0xFF000000, 0.6f));
        p.framed(0, 0, W, H, 8.0f, BACKGROUND, Paint.alpha(color, 0.55f), 1);
        backdrop(p);
        header(g, mouseX, mouseY);

        // La communaute : le village et les depots de tous ; ses paliers se reclament.
        section(g, "PROGRESSION DE LA COMMUNAUTE", COMMUNITY_Y - 30.0f, view.community(), view.total(),
                view.communityPercent());
        bar(p, COMMUNITY_Y, view.communityPercent());
        g.text(Ui.PIXEL, "LE VILLAGE " + number(view.village()) + "  \u00B7  LES JOUEURS "
                + number(Math.max(0, view.community() - view.village())), BAR_X0, COMMUNITY_Y + 18.0f, 4.5f,
                Ui.Theme.DIM);
        g.right(Ui.PIXEL, "LE VILLAGE APPORTE SA PART CHAQUE JOUR", BAR_X1, COMMUNITY_Y + 18.0f, 4.5f,
                Ui.Theme.DIM);

        // Le joueur : ses paliers lui sont donnes des qu'il les atteint.
        section(g, "TA PROGRESSION", PERSONAL_Y - 30.0f, view.progress(), view.perPlayer(), view.personalPercent());
        bar(p, PERSONAL_Y, view.personalPercent());
        String below = view.progress() >= view.perPlayer() ? "OBJECTIF ATTEINT : CE QUE TU DEPOSES ENCORE VA AU VILLAGE"
                : "TES PALIERS TE SONT DONNES DES QUE TU LES ATTEINS";
        g.text(Ui.PIXEL, below, BAR_X0, PERSONAL_Y + 18.0f, 4.5f, Ui.Theme.DIM);

        List<Component> tooltip = null;
        for (CommunityView.Step step : view.commonSteps()) {
            boolean over = node(g, step, barX(step.percent()), COMMUNITY_Y, BIG, true, mouseX, mouseY,
                    number((long) view.total() * step.percent() / 100L));
            if (over) {
                tooltip = commonTooltip(step);
            }
        }
        for (int index = 0; index < view.playerSteps().size(); index++) {
            CommunityView.Step step = view.playerSteps().get(index);
            boolean big = index % 2 == 1 || index == view.playerSteps().size() - 1;
            boolean over = node(g, step, barX(step.percent()), PERSONAL_Y, big ? BIG : SMALL, big, mouseX, mouseY,
                    number((long) view.perPlayer() * step.percent() / 100L));
            if (over) {
                tooltip = personalTooltip(step);
            }
        }
        List<Component> bottom = wanted(g, mouseX, mouseY);
        if (bottom != null) {
            tooltip = bottom;
        }
        List<Component> deposit = depositButton(g, mouseX, mouseY);
        if (deposit != null) {
            tooltip = deposit;
        }
        if (tooltip != null) {
            g.tooltip(tooltip);
        }
    }

    /** Le fond du theme, en filigrane ; sans fond, un degrade a la couleur du theme. */
    private void backdrop(Paint p) {
        float x = 1.0f;
        float y = 1.0f;
        float w = W - 2.0f;
        float h = H - 2.0f;
        if (hasBackground(view.theme())) {
            // couvrir le panneau sans deformer : on coupe les cotes de l'image
            int regionW = Math.round(BG_H * w / h);
            int u = Math.max(0, (BG_W - regionW) / 2);
            p.image(texture(view.theme(), "background"), x, y, w, h, u, 0.0f, Math.min(BG_W, regionW), BG_H, BG_W,
                    BG_H, 0x2EFFFFFF);
        } else {
            p.roundGradient(x, y, w, h, 7.0f, Paint.alpha(view.color(), 0.10f), Paint.alpha(view.color(), 0.02f));
        }
        p.roundGradient(x, y, w, 50.0f, 7.0f, Paint.alpha(view.titleShadow(), 0.85f), Paint.alpha(BACKGROUND, 0.0f));
    }

    private void header(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        float iconX = MARGIN;
        float iconY = 10.0f;
        float iconSize = 32.0f;
        p.framed(iconX - 2, iconY - 2, iconSize + 4, iconSize + 4, 6.0f, Paint.alpha(0xFF000000, 0.45f),
                Paint.alpha(view.color(), 0.8f), 1);
        p.image(texture(view.theme(), "icon"), iconX + 4, iconY + 4, iconSize - 8, iconSize - 8, 0.0f, 0.0f, 64, 64,
                64, 64, view.titleColor());
        float textX = iconX + iconSize + 10.0f;
        g.textShaded(Ui.TITLE, view.name().toUpperCase(Locale.ROOT), textX, 11.0f, 14.0f, view.titleColor(),
                view.titleShadow(), 1.2f);
        g.text(Ui.BODY, g.fit(Ui.BODY, view.instructions(), 5.5f, CLOSE_X - textX - 120.0f), textX, 30.0f, 5.5f,
                Ui.Theme.TEXT2);
        String left = view.daysLeft() > 1 ? "ENCORE " + view.daysLeft() + " JOURS" : "DERNIER JOUR";
        g.right(Ui.WIDE, left, CLOSE_X - 8.0f, 14.0f, 5.0f, view.daysLeft() > 3 ? Ui.Theme.TEXT : Ui.Theme.YELLOW);
        g.right(Ui.PIXEL, view.dates().toUpperCase(Locale.ROOT), CLOSE_X - 8.0f, 24.0f, 4.5f, Ui.Theme.MUTED);
        g.right(Ui.PIXEL, view.npc().toUpperCase(Locale.ROOT) + " T'ATTEND AU SPAWN", CLOSE_X - 8.0f, 32.0f, 4.5f,
                Ui.Theme.DIM);
        boolean closeHovered = inside(mouseX, mouseY, CLOSE_X, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE);
        p.framed(CLOSE_X, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE, 4.0f, closeHovered ? Ui.RED : 0xFF2A2C31, Ui.Theme.LINE2, 1);
        g.texture(Ui.CLOSE, Math.round(CLOSE_X + 4), Math.round(CLOSE_Y + 4), 8, 8, 32, 32);
    }

    /** L'intitule d'une progression, et a droite ou elle en est : « 4 600 / 5 000  92 % ». */
    private void section(UiGraphics g, String label, float y, long value, long goal, double percent) {
        g.text(Ui.WIDE, label, MARGIN, y, 5.0f, Ui.Theme.MUTED);
        String count = number(Math.min(value, goal)) + " / " + number(goal);
        String share = percent(percent);
        float shareW = g.width(Ui.TITLE, share, 8.0f);
        g.right(Ui.TITLE, share, W - MARGIN, y - 2.0f, 8.0f, percent >= 100.0d ? GREEN : view.titleColor());
        g.right(Ui.BOLD, count, W - MARGIN - shareW - 8.0f, y - 0.5f, 5.5f, Ui.Theme.TEXT2);
    }

    /** Une barre : le creux, puis le plein a la couleur du theme, sa lumiere en haut. */
    private void bar(Paint p, float y, double percent) {
        float w = BAR_X1 - BAR_X0;
        p.framed(BAR_X0 - 1, y - 1, w + 2, BAR_H + 2, 4.0f, Paint.alpha(0xFF000000, 0.55f), Ui.Theme.LINE2, 1);
        float fill = (float) (w * Math.min(100.0d, percent) / 100.0d);
        if (fill > 0.5f) {
            p.roundGradient(BAR_X0, y, fill, BAR_H, 3.5f, Paint.mix(view.color(), 0xFFFFFFFF, 0.25f), view.color());
            p.round(BAR_X0, y, fill, 2.0f, 1.0f, Paint.alpha(0xFFFFFFFF, 0.25f));
        }
    }

    /**
     * Un palier sur sa barre : sa case (celle du theme pour les grands, la commune pour les petits),
     * sa recompense du moment, son seuil au-dessus ; vrai si la souris est dessus.
     */
    private boolean node(UiGraphics g, CommunityView.Step step, float cx, float barY, float size, boolean big,
                         double mouseX, double mouseY, String threshold) {
        Paint p = g.paint();
        float x = cx - size / 2.0f;
        float y = barY + BAR_H / 2.0f - size / 2.0f;
        boolean over = inside(mouseX, mouseY, x, y, size, size);
        boolean common = !step.id().isEmpty();
        boolean ready = common && claimable(step);
        if (ready) {
            p.glow(cx, y + size / 2.0f, size * 0.9f, Paint.alpha(view.color(), 0.25f + 0.25f * Anim.pulse(1.4d)));
        }
        Identifier frame = big ? texture(view.theme(), over ? "deposit_hover" : "deposit")
                : texture("common", over ? "step_hover" : "step");
        int frameSize = big ? 133 : 128;
        p.image(frame, x, y, size, size, 0.0f, 0.0f, frameSize, frameSize, frameSize, frameSize, 0xFFFFFFFF);
        float itemSize = size * 0.62f;
        g.item(shown(step), cx - itemSize / 2.0f, y + size / 2.0f - itemSize / 2.0f, itemSize, false);
        if (step.done()) {
            p.round(x + 1, y + 1, size - 2, size - 2, 2.0f, Paint.alpha(0xFF000000, 0.5f));
            p.check(cx, y + size / 2.0f, size * 0.38f, GREEN);
        }
        g.centered(Ui.BOLD, threshold, cx, y - 8.0f, big ? 5.0f : 4.5f, step.done() ? Ui.Theme.DIM : Ui.Theme.TEXT);
        return over;
    }

    private List<Component> rewardLines(CommunityView.Step step) {
        List<Component> lines = new ArrayList<>();
        ItemStack current = shown(step);
        for (ItemStack stack : step.items()) {
            ChatFormatting style = stack == current ? ChatFormatting.YELLOW : ChatFormatting.WHITE;
            lines.add(Component.literal(" \u00B7 ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.literal(stack.getCount() + " x ").withStyle(style))
                    .append(stack.getHoverName().copy().withStyle(style)));
        }
        if (step.money() > 0L) {
            lines.add(Component.literal(" \u00B7 ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.literal(MoneyFormat.exact(step.money()) + " $").withStyle(ChatFormatting.GREEN)));
        }
        return lines;
    }

    private List<Component> commonTooltip(CommunityView.Step step) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("Palier des " + step.percent() + " % de la communaute")
                .withColor(view.titleColor()));
        lines.addAll(rewardLines(step));
        if (step.done() || pending.contains(step.id())) {
            lines.add(Component.literal("Deja recupere").withStyle(ChatFormatting.GRAY));
        } else if (view.communityPercent() < step.percent()) {
            lines.add(Component.literal("La communaute en est a " + percent(view.communityPercent()))
                    .withStyle(ChatFormatting.RED));
        } else if (view.personalPercent() < step.required()) {
            lines.add(Component.literal("Il te faut " + step.required() + " % de ta progression (tu en es a "
                    + percent(view.personalPercent()) + ")").withStyle(ChatFormatting.RED));
        } else {
            lines.add(Component.literal(view.atSpawn() ? "Clic : recuperer" : "A recuperer au spawn, aupres de "
                    + view.npc()).withStyle(ChatFormatting.GREEN));
        }
        if (step.required() > 0 && !step.done()) {
            lines.add(Component.literal("Demande " + step.required() + " % de ta progression personnelle")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    private List<Component> personalTooltip(CommunityView.Step step) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("Palier des " + step.percent() + " % de ta progression")
                .withColor(view.titleColor()));
        lines.addAll(rewardLines(step));
        if (step.done()) {
            lines.add(Component.literal("Donne").withStyle(ChatFormatting.GRAY));
        } else {
            long goal = (long) view.perPlayer() * step.percent() / 100L;
            lines.add(Component.literal("A " + number(goal) + " points (encore " + number(Math.max(0L,
                    goal - view.progress())) + ")").withStyle(ChatFormatting.GOLD));
        }
        return lines;
    }

    /** « CE QUE DEMANDE LA BOULANGERE » : une carte par objet, ce qu'il compte et combien on en porte. */
    private List<Component> wanted(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        g.text(Ui.WIDE, "CE QUE DEMANDE " + view.npc().toUpperCase(Locale.ROOT), MARGIN, WANTED_Y - 10.0f, 5.0f,
                Ui.Theme.MUTED);
        List<Component> tooltip = null;
        float x = MARGIN;
        float y = WANTED_Y + 6.0f;
        int shown = Math.min(view.targets().size(), 4);
        for (int index = 0; index < shown; index++) {
            CommunityView.Target target = view.targets().get(index);
            boolean over = inside(mouseX, mouseY, x, y, CARD_W, CARD_H);
            p.framed(x, y, CARD_W, CARD_H, 5.0f, over ? 0xFF24232A : 0xFF1C1B21,
                    target.carried() > 0 ? Paint.alpha(view.color(), 0.6f) : Ui.Theme.EDGE, 1);
            g.item(target.icon(), x + 8.0f, y + 8.0f, 18.0f, false);
            String points = target.points() > 1 ? target.points() + " POINTS" : "1 POINT";
            g.text(Ui.WIDE, points, x + 31.0f, y + 10.0f, 4.5f, view.titleColor());
            g.text(Ui.PIXEL, "LA PIECE", x + 31.0f, y + 17.0f, 4.0f, Ui.Theme.DIM);
            String carried = target.carried() > 0 ? "x" + number(target.carried()) + " SUR TOI" : "AUCUN SUR TOI";
            g.text(Ui.PIXEL, g.fit(Ui.PIXEL, carried, 4.5f, CARD_W - 14.0f), x + 8.0f, y + 33.0f, 4.5f,
                    target.carried() > 0 ? Ui.Theme.TEXT : Ui.Theme.DIM);
            if (over) {
                tooltip = List.of(target.icon().getHoverName().copy().withColor(view.titleColor()),
                        Component.literal("Compte " + target.points() + (target.points() > 1 ? " points" : " point"))
                                .withStyle(ChatFormatting.GRAY),
                        Component.literal(target.carried() > 0 ? "Tu en portes " + number(target.carried())
                                + " : " + number((long) target.carried() * target.points()) + " points"
                                : "Tu n'en portes pas").withStyle(ChatFormatting.DARK_GRAY));
            }
            x += CARD_W + 6.0f;
        }
        return tooltip;
    }

    /** Le depot : la case du theme et « DEPOSER » ; il ne s'ouvre qu'au spawn. */
    private List<Component> depositButton(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        boolean over = inside(mouseX, mouseY, DEPOSIT_X, DEPOSIT_Y, DEPOSIT_W, DEPOSIT_H);
        boolean open = view.atSpawn();
        int face = open ? (over ? Paint.mix(view.color(), 0xFFFFFFFF, 0.15f) : view.color()) : 0xFF2A2930;
        p.shadow(DEPOSIT_X + 1, DEPOSIT_Y + 3, DEPOSIT_W - 2, DEPOSIT_H, 6, Paint.alpha(0xFF000000, 0.45f));
        p.roundGradient(DEPOSIT_X, DEPOSIT_Y, DEPOSIT_W, DEPOSIT_H, 6.0f, Paint.mix(face, 0xFFFFFFFF, 0.12f),
                Paint.mix(face, 0xFF000000, 0.25f));
        p.outline(DEPOSIT_X, DEPOSIT_Y, DEPOSIT_W, DEPOSIT_H, 6.0f, Paint.alpha(0xFFFFFFFF, over ? 0.5f : 0.25f), 1);
        float slot = 40.0f;
        float slotX = DEPOSIT_X + 11.0f;
        float slotY = DEPOSIT_Y + (DEPOSIT_H - slot) / 2.0f;
        p.image(texture(view.theme(), over && open ? "deposit_hover" : "deposit"), slotX, slotY, slot, slot, 0.0f,
                0.0f, 133, 133, 133, 133, 0xFFFFFFFF);
        p.image(texture(view.theme(), "icon"), slotX + 8.0f, slotY + 8.0f, slot - 16.0f, slot - 16.0f, 0.0f, 0.0f,
                64, 64, 64, 64, open ? 0xFFFFFFFF : 0x88FFFFFF);
        float textX = slotX + slot + 9.0f;
        g.textShaded(Ui.TITLE, "DEPOSER", textX, DEPOSIT_Y + 18.0f, 9.0f, open ? 0xFFFFFFFF : Ui.Theme.MUTED,
                0x66000000, 0.8f);
        g.text(Ui.PIXEL, open ? "AUPRES DE " + view.npc().toUpperCase(Locale.ROOT) : "AU SPAWN SEULEMENT", textX,
                DEPOSIT_Y + 34.0f, 4.5f, open ? 0xEEFFFFFF : Ui.Theme.DIM);
        if (!over) {
            return null;
        }
        return List.of(Component.literal(open ? "Ouvrir le depot" : "Les depots se font au spawn, aupres de "
                + view.npc() + " (/spawn)").withStyle(open ? ChatFormatting.GREEN : ChatFormatting.RED));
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
        if (inside(mouseX, mouseY, DEPOSIT_X, DEPOSIT_Y, DEPOSIT_W, DEPOSIT_H)) {
            UiScreen.click(1.1f);
            UiClient.send(CommunityView.ID, "deposit", "", 0);
            return true;
        }
        for (CommunityView.Step step : view.commonSteps()) {
            float cx = barX(step.percent());
            float y = COMMUNITY_Y + BAR_H / 2.0f - BIG / 2.0f;
            if (inside(mouseX, mouseY, cx - BIG / 2.0f, y, BIG, BIG) && !step.done()
                    && !pending.contains(step.id())) {
                // le serveur dit pourquoi, si ce palier n'est pas a reclamer
                if (claimable(step)) {
                    pending.add(step.id());
                }
                UiScreen.click(1.2f);
                UiClient.send(CommunityView.ID, "claim", step.id(), 0);
                return true;
            }
        }
        return false;
    }
}
