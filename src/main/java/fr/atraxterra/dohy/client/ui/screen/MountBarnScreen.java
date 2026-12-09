package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.ViewScreen;
import fr.atraxterra.dohy.palamod.mount.MountBarnView;
import fr.atraxterra.dohy.palamod.mount.MountBarnView.Mount;
import fr.atraxterra.dohy.palamod.mount.MountHomeView;
import fr.atraxterra.dohy.palamod.mount.MountSpecies;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * L'enclos de la monture : l'« ETABLE » du jar Mount 6.1.0 ({@code UIBarn}).
 *
 * <p>Sur le plan de 1920 x 1080 de Zephyr-UI, aux places du jar (en pour cent de l'ecran) : le fond
 * et ses intitules ; la liste des montures (3,28 a 34,53 % de large, 24,72 a 87,04 % de haut, une
 * ligne tous les 7,592 %), chacune avec l'icone de son espece, son nom, sa tete selon la vie, son
 * niveau et trois boutons (recuperer la gemme, soigner, equiper), la ligne choisie sur l'image du
 * jar ; la barre qui la fait defiler (36,15 %) ; la fiche de la monture choisie (40,42 %, encadree
 * de blanc) et celle de la monture equipee (68,8 %), ou « AUCUNE » ; le bouton « DEPOSER UNE
 * MONTURE » et le compte (8,28 %, 89 %) ; la croix.
 *
 * <p>Une fiche ({@code UIBarnMountInfoNode}), en pour cent de sa taille : le nom, l'icone et la
 * description de l'espece, la tete selon la vie, la monture elle-meme, les hexagones niveau, XP et
 * vie ; puis les capacites et trois boutons, ou, en soin, les bandages (moins, plus), la barre de vie
 * (la part que rendront les bandages en clair), la duree, et SOIGNER (le temps qui reste, en soin).
 *
 * <p>Les donnees et les actions viennent du serveur ({@link MountBarnView}) ; le choix, le mode soin
 * et le nombre de bandages restent a l'ecran, comme dans le jar. Ce que l'original n'a pas : les
 * bulles (fiche de la monture, raison d'un bouton gris, couveuse et montures en soin).
 */
public final class MountBarnScreen extends UiScreen implements ViewScreen<MountBarnView> {

    private static final int WIDTH = 1920;
    private static final int HEIGHT = 1080;

    // La liste (ScrollableArea), ses lignes, et la barre (ScrollArea : le curseur fait 45,185 %).
    private static final float LIST_X = WIDTH * 0.0328125f;
    private static final float LIST_Y = HEIGHT * 0.2472f;
    private static final float LIST_W = WIDTH * 0.3125f;
    private static final float LIST_H = HEIGHT * 0.62317f;
    private static final float ROW_TOP = HEIGHT * 0.001f;
    private static final float ROW_H = HEIGHT * 0.07592f;
    private static final float BAR_X = WIDTH * 0.361458f;
    private static final float BAR_Y = HEIGHT * 0.2685f;
    private static final float BAR_W = WIDTH * 0.0083f;
    private static final float BAR_H = HEIGHT * 0.59166f;
    private static final float THUMB_H = HEIGHT * 0.45185f;
    private static final float SCROLL_STEP = ROW_H / 2.0f;

    // Les fiches (UIBarnMountInfoNode), et le cadre blanc de celle de la monture choisie.
    private static final float NODE_W = WIDTH * 0.23904f;
    private static final float NODE_H = HEIGHT * 0.69638f;
    private static final float NODE_Y = HEIGHT * 0.1638f;
    private static final float SELECTED_X = WIDTH * 0.40416f;
    private static final float EQUIPPED_X = WIDTH * 0.68802f;
    private static final float FRAME_RIGHT = WIDTH * 0.6432f;
    private static final float FRAME_BOTTOM = HEIGHT * 0.86018f;
    private static final float FRAME = WIDTH * 0.005f;

    // DEPOSER UNE MONTURE (UIBarn$1), la croix, et le bord des boutons du jar (0,4629 % de haut).
    private static final float DEPOSIT_X = WIDTH * 0.0828f;
    private static final float DEPOSIT_Y = HEIGHT * 0.89f;
    private static final float DEPOSIT_W = WIDTH * 0.21093f;
    private static final float DEPOSIT_H = HEIGHT * 0.0472f;
    private static final float STROKE = HEIGHT * 0.004629f;
    private static final float CLOSE_X = WIDTH * 0.94218f;
    private static final float CLOSE_Y = HEIGHT * 0.0574f;
    private static final float CLOSE_W = WIDTH * 0.0234f;
    private static final float CLOSE_H = HEIGHT * 0.0416f;

    private static final String[] HEXA = {"lvl", "xp", "hp"};
    private static final String[] ICONS = {"gem", "heal", "mount"};
    private static final int[][] ICON_SIZES = {{15, 14}, {15, 16}, {15, 13}};

    private MountBarnView view;
    /** Quand la vue est arrivee : les soins se decomptent depuis. */
    private long received = System.currentTimeMillis();
    /** La monture choisie (son identifiant), le mode soin et ses bandages : a l'ecran, comme dans le jar. */
    private String selectedId = "";
    private boolean healing;
    private int bandage = 1;
    private float scroll;
    private boolean draggingBar;
    private final MountPortrait selectedPortrait = new MountPortrait();
    private final MountPortrait equippedPortrait = new MountPortrait();

    public MountBarnScreen(MountBarnView view) {
        super(Component.literal("Etable"), WIDTH, HEIGHT);
        this.view = view;
    }

    @Override
    public Identifier viewId() {
        return MountBarnView.ID;
    }

    @Override
    public void accept(MountBarnView next) {
        view = next;
        received = System.currentTimeMillis();
        if (selected() == null) {
            selectedId = "";
            healing = false;
        }
        scroll = Math.clamp(scroll, 0.0f, maxScroll());
    }

    private static Identifier texture(String path) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/kit/mount/" + path + ".png");
    }

    @Override
    protected void build() {
    }

    // -- L'etat -----------------------------------------------------------------------------

    private Mount selected() {
        for (Mount mount : view.mounts()) {
            if (!selectedId.isEmpty() && mount.id().equals(selectedId)) {
                return mount;
            }
        }
        return null;
    }

    private void select(Mount mount, boolean heal) {
        if (!mount.id().equals(selectedId)) {
            bandage = 1;
        }
        selectedId = mount.id();
        healing = heal;
    }

    private float maxScroll() {
        return Math.max(0.0f, ROW_TOP + view.mounts().size() * ROW_H - LIST_H);
    }

    /** Ce qui reste d'un soin, decompte depuis l'arrivee de la vue. */
    private long careLeft(Mount mount) {
        return Math.max(0L, mount.careLeft() - (System.currentTimeMillis() - received));
    }

    /** Les bandages utiles : au-dela, la monture serait plus que soignee ({@code UIBarnMountInfoNode}). */
    private static int useful(Mount mount) {
        float step = Math.max(0.1f, mount.maxHealth() * 0.1f);
        return Math.max(1, (int) Math.ceil((mount.maxHealth() - mount.health()) / step));
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    // -- Le dessin --------------------------------------------------------------------------

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        g.texture(texture("barn"), 0, 0, WIDTH, HEIGHT, 1920, 1080);

        // La liste, coupee a sa zone.
        g.scissor(Math.round(LIST_X), Math.round(LIST_Y), Math.round(LIST_W), Math.round(LIST_H));
        boolean overList = inside(mouseX, mouseY, LIST_X, LIST_Y, LIST_W, LIST_H);
        for (int index = 0; index < view.mounts().size(); index++) {
            float y = LIST_Y + ROW_TOP + index * ROW_H - scroll;
            if (y + ROW_H < LIST_Y || y > LIST_Y + LIST_H) {
                continue;
            }
            Mount mount = view.mounts().get(index);
            row(g, mount, y, overList && inside(mouseX, mouseY, LIST_X, y, LIST_W, ROW_H), mouseX, mouseY);
        }
        g.endScissor();
        float max = maxScroll();
        if (max > 0) {
            float top = BAR_Y + (BAR_H - THUMB_H) * scroll / max;
            boolean over = draggingBar || inside(mouseX, mouseY, BAR_X, top, BAR_W, THUMB_H);
            p.rect(BAR_X, top, BAR_W, THUMB_H, over ? 0xFF9E9E9E : 0xFF786F6D);
        }

        // Les fiches : la monture choisie, encadree de blanc ; l'equipee.
        Mount chosen = selected();
        if (chosen == null) {
            nothing(g, SELECTED_X, "MONTURE SELECTIONNEE");
        } else {
            info(g, SELECTED_X, chosen, false, mouseX, mouseY);
        }
        p.rect(SELECTED_X, NODE_Y, FRAME_RIGHT - SELECTED_X, FRAME, 0xFFFFFFFF);
        p.rect(SELECTED_X, FRAME_BOTTOM - FRAME, FRAME_RIGHT - SELECTED_X, FRAME, 0xFFFFFFFF);
        p.rect(SELECTED_X, NODE_Y + FRAME, FRAME, FRAME_BOTTOM - NODE_Y - FRAME * 2.0f, 0xFFFFFFFF);
        p.rect(FRAME_RIGHT - FRAME, NODE_Y + FRAME, FRAME, FRAME_BOTTOM - NODE_Y - FRAME * 2.0f, 0xFFFFFFFF);
        Mount equipped = view.equippedMount();
        if (equipped == null) {
            nothing(g, EQUIPPED_X, "MONTURE EQUIPEE");
        } else {
            info(g, EQUIPPED_X, equipped, true, mouseX, mouseY);
        }

        // DEPOSER UNE MONTURE, et le compte de l'enclos.
        boolean full = view.mounts().size() >= view.capacity();
        MountButton.draw(p, DEPOSIT_X, DEPOSIT_Y, DEPOSIT_W, DEPOSIT_H, STROKE, !full,
                inside(mouseX, mouseY, DEPOSIT_X, DEPOSIT_Y, DEPOSIT_W, DEPOSIT_H));
        g.textShaded(Ui.PIXEL, "DEPOSER UNE MONTURE", DEPOSIT_X + (DEPOSIT_W - g.width(Ui.PIXEL,
                "DEPOSER UNE MONTURE", 20.0f)) / 2.0f, DEPOSIT_Y + DEPOSIT_H * 0.12f, 20.0f, 0xFFFFFFFF, 0xFF000000,
                2.0f);
        String count = String.format(Locale.ROOT, "%02d/%02d MONTURES", view.mounts().size(), view.capacity());
        g.textShaded(Ui.BOLD, count, DEPOSIT_X + (DEPOSIT_W - g.width(Ui.BOLD, count, 14.0f)) / 2.0f,
                DEPOSIT_Y + DEPOSIT_H * 0.62f, 14.0f, 0xFFFFFFFF, 0xFF000000, 1.0f);

        boolean overClose = inside(mouseX, mouseY, CLOSE_X, CLOSE_Y, CLOSE_W, CLOSE_H);
        p.image(texture(overClose ? "close_hover" : "close"), CLOSE_X, CLOSE_Y, CLOSE_W, CLOSE_H, 0.0f, 0.0f, 45, 45,
                45, 45, 0xFFFFFFFF);
    }

    /** « AUCUNE » sur deux lignes, au milieu de la fiche ({@code drawFullyCenteredString}). */
    private static void nothing(UiGraphics g, float nodeX, String second) {
        float center = nodeX + NODE_W / 2.0f;
        float size = 26.0f;
        g.centered(Ui.BOLD, "AUCUNE", center, HEIGHT * 0.5f - size - 2.0f, size, 0xFFFFFFFF);
        g.centered(Ui.BOLD, second, center, HEIGHT * 0.5f + 2.0f, size, 0xFFFFFFFF);
    }

    /** Une ligne de la liste ({@code UIBarnMountItemNode}) : colonnes a 9,5 % puis tous les 18,7 %. */
    private void row(UiGraphics g, Mount mount, float y, boolean hovered, double mouseX, double mouseY) {
        Paint p = g.paint();
        if (mount.id().equals(selectedId)) {
            p.image(texture("barn_row"), LIST_X, y, LIST_W, ROW_H, 0.0f, 0.0f, 600, 94, 600, 94, 0xFFFFFFFF);
        } else {
            p.rect(LIST_X, y, LIST_W, ROW_H, hovered ? 0x66000000 : 0x33000000);
        }
        float column = LIST_X + LIST_W * 0.095f;
        float step = LIST_W * 0.187f;
        float icon = LIST_W * 0.05f;
        float middle = y + ROW_H / 2.0f;
        p.image(texture("species_" + MountSpecies.byId(mount.species()).id()), column - icon / 2.0f,
                middle - icon / 2.0f, icon, icon, 0.0f, 0.0f, 42, 42, 42, 42, 0xFFFFFFFF);
        float size = 19.0f;
        String name = g.fit(Ui.BOLD, mount.name().toUpperCase(Locale.ROOT), size, step * 1.25f);
        g.centered(Ui.BOLD, name, column + step, middle - size / 2.0f, size, 0xFFFFFFFF);
        p.image(texture("health_" + mount.state()), column + step * 2.0f - icon / 2.0f, middle - icon / 2.0f, icon,
                icon, 0.0f, 0.0f, 10, 10, 10, 10, 0xFFFFFFFF);
        g.centered(Ui.BOLD, String.valueOf(mount.level()), column + step * 3.0f, middle - size / 2.0f, size,
                0xFFFFFFFF);
        float button = ROW_H * 0.35f;
        float buttonY = y + ROW_H * 0.325f;
        for (int index = 0; index < 3; index++) {
            float x = rowButtonX(index);
            iconButton(g, index, x, buttonY, button, ROW_H * 0.07f, rowEnabled(mount, index),
                    inside(mouseX, mouseY, x, buttonY, button, button));
        }
    }

    /** Les trois boutons d'une ligne : recuperer (60 % de haut avant), soigner, equiper (60 % apres). */
    private static float rowButtonX(int index) {
        return LIST_X + LIST_W * (0.095f + 0.187f * 4.0f) + (index - 1) * ROW_H * 0.6f;
    }

    private boolean rowEnabled(Mount mount, int button) {
        return switch (button) {
            case 0 -> mount.owned() && !mount.inCare();
            case 1 -> mount.owned();
            default -> mount.owned() && !mount.inCare() && view.equippedMount() == null;
        };
    }

    /** Un bouton a icone ({@code MountIconCallToActionNode}) : l'icone au quart, assombrie s'il est gris. */
    private static void iconButton(UiGraphics g, int icon, float x, float y, float size, float stroke,
                                   boolean enabled, boolean hovered) {
        MountButton.draw(g.paint(), x, y, size, size, stroke, enabled, hovered);
        int[] source = ICON_SIZES[icon];
        g.paint().image(texture(ICONS[icon]), x + size / 4.0f, y + size / 4.0f, size / 2.0f, size / 2.0f, 0.0f, 0.0f,
                source[0], source[1], source[0], source[1], enabled ? 0xFFFFFFFF : 0xFF8A8A8A);
    }

    /** Un bouton de texte ({@code MountTextCallToActionNode}) : police pixel, blanche, ombre noire. */
    private static void textButton(UiGraphics g, String text, float x, float y, float width, float height,
                                   boolean enabled, boolean hovered) {
        MountButton.draw(g.paint(), x, y, width, height, STROKE, enabled, hovered);
        float size = Math.min(24.0f, height * 0.6f);
        g.textShaded(Ui.PIXEL, text, x + (width - g.width(Ui.PIXEL, text, size)) / 2.0f, y + (height - size) / 2.0f,
                size, enabled ? 0xFFFFFFFF : 0xFFEFEFEF, 0xFF000000, 2.0f);
    }

    /** Une fiche ({@code UIBarnMountInfoNode}) : la monture choisie ({@code equipped} faux) ou l'equipee. */
    private void info(UiGraphics g, float nodeX, Mount mount, boolean equipped, double mouseX, double mouseY) {
        Paint p = g.paint();
        float w = NODE_W;
        float h = NODE_H;
        float top = NODE_Y;
        // Le nom, jusqu'a la tete de l'etat : la police reduit avant de couper.
        float nameSize = 36.0f;
        while (nameSize > 22.0f && g.width(Ui.TITLE, mount.name(), nameSize) > w * 0.46f) {
            nameSize -= 1.0f;
        }
        g.text(Ui.TITLE, g.fit(Ui.TITLE, mount.name(), nameSize, w * 0.46f), nodeX + w * 0.40f,
                top + h * 0.15f - 6.0f + (36.0f - nameSize) / 2.0f, nameSize, 0xFFFFFFFF);
        p.image(texture("health_" + mount.state()), nodeX + w * 0.87f, top + h * 0.16f, w * 0.07f, w * 0.07f, 0.0f,
                0.0f, 10, 10, 10, 10, 0xFFFFFFFF);
        MountSpecies species = MountSpecies.byId(mount.species());
        p.image(texture("species_" + species.id()), nodeX + w * 0.40f, top + h * 0.23f, w * 0.09f, w * 0.09f, 0.0f,
                0.0f, 42, 42, 42, 42, 0xFFFFFFFF);
        float line = 17.0f;
        List<String> description = g.wrap(Ui.BOLD, species.description().toUpperCase(Locale.ROOT), 16.0f, w * 0.45f);
        for (int index = 0; index < description.size() && index < 2; index++) {
            g.text(Ui.BOLD, description.get(index), nodeX + w * 0.50f, top + h * 0.23f + 2.0f + index * line, 16.0f,
                    0xFFFFFFFF);
        }

        // Les hexagones : niveau, XP et vie, remplis par le bas (MountHexaProgressNode).
        int[] values = {mount.level(), mount.xpPercent(), mount.hpPercent()};
        float[] xs = {0.05f, 0.415f, 0.78f};
        float hexaW = w * 0.17f;
        float hexaH = hexaW * 1.228f;
        for (int index = 0; index < 3; index++) {
            float x = nodeX + w * xs[index];
            float y = top + h * 0.35f;
            p.image(texture("hexa_" + HEXA[index] + "_empty"), x, y, hexaW, hexaH, 0.0f, 0.0f, 157, 193, 157, 193,
                    0xFFFFFFFF);
            float part = Math.clamp(Math.min(100, values[index]) / 100.0f, 0.0f, 1.0f);
            if (part > 0) {
                float cut = hexaH * (1.0f - part);
                p.image(texture("hexa_" + HEXA[index] + "_fill"), x, y + cut, hexaW, hexaH - cut, 0.0f,
                        193.0f * (1.0f - part), 157, Math.max(1, Math.round(193 * part)), 157, 193, 0xFFFFFFFF);
            }
            String text = index == 0 ? String.valueOf(values[index]) : values[index] + "%";
            float size = 20.0f;
            g.textShaded(Ui.BOLD, text, x + (hexaW - g.width(Ui.BOLD, text, size)) / 2.0f,
                    y + hexaH * 0.53f - size / 2.0f, size, 0xFFFFFFFF, 0xFF1A1A1A, 1.5f);
        }

        if (equipped || !healing) {
            // Les capacites, puis les trois boutons.
            p.image(texture("stats"), nodeX + w * 0.05f, top + h * 0.58f, w * 0.12f, w * 0.12f, 0.0f, 0.0f, 40, 40,
                    40, 40, 0xFFFFFFFF);
            g.text(Ui.PIXEL, "CAPACITES", nodeX + w * 0.20f, top + h * 0.60f, 24.0f, 0xFFFFFFFF);
            List<MountHomeView.Skill> skills = mount.skills();
            for (int index = 0; index < skills.size(); index++) {
                MountHomeView.Skill skill = skills.get(index);
                float y = top + h * (0.69f + index * 0.03f);
                p.image(texture("item"), nodeX + w * 0.08f, y, w * 0.06f, w * 0.06f, 0.0f, 0.0f, 161, 161, 161, 161,
                        0xFFFFFFFF);
                g.text(Ui.BODY, g.fit(Ui.BODY, skill.title() + " : " + skill.description(), 16.0f, w * 0.75f),
                        nodeX + w * 0.20f, y + (w * 0.06f - 16.0f) / 2.0f, 16.0f, 0xFFFFFFFF);
            }
            float size = w * 0.10f;
            for (int index = 0; index < 3; index++) {
                float x = infoButtonX(nodeX, index);
                float y = top + h * 0.90f;
                iconButton(g, index, x, y, size, w * 0.02f, infoEnabled(mount, equipped, index),
                        inside(mouseX, mouseY, x, y, size, size));
            }
            return;
        }

        // Les soins : les bandages, la vie (la part que rendront les bandages en clair), la duree.
        boolean care = mount.inCare();
        g.text(Ui.PIXEL, "BANDAGES", nodeX + w * 0.05f, top + h * 0.55f, 20.0f, 0xFFFFFFFF);
        float small = w * 0.07f;
        float buttonY = top + h * 0.54f;
        textButton(g, "-", nodeX + w * 0.47f, buttonY, small, small, !care && bandage > 1,
                inside(mouseX, mouseY, nodeX + w * 0.47f, buttonY, small, small));
        textButton(g, "+", nodeX + w * 0.85f, buttonY, small, small, !care && canAdd(mount),
                inside(mouseX, mouseY, nodeX + w * 0.85f, buttonY, small, small));
        float icon = w * 0.17f;
        p.image(texture("bandage"), nodeX + w * 0.61f, top + h * 0.509f, icon, icon, 0.0f, 0.0f, 71, 71, 71, 71,
                0xFFFFFFFF);
        String count = String.valueOf(bandage);
        float countSize = 30.0f;
        g.textShaded(Ui.BOLD, count, nodeX + w * 0.61f + (icon - g.width(Ui.BOLD, count, countSize)) / 2.0f,
                top + h * 0.509f + (icon - countSize) / 2.0f, countSize, 0xFFFFFFFF, 0xFF000000, 2.0f);

        p.image(texture("health"), nodeX + w * 0.05f, top + h * 0.65f, w * 0.12f, w * 0.12f, 0.0f, 0.0f, 40, 40, 40,
                40, 0xFFFFFFFF);
        g.text(Ui.PIXEL, "SANTE", nodeX + w * 0.20f, top + h * 0.67f, 24.0f, 0xFFFFFFFF);
        float barX = nodeX + w * 0.05f;
        float barY = top + h * 0.75f;
        float barW = w * 0.90f;
        float barH = h * 0.05f;
        float shade = h * 0.01f;
        float max = Math.max(1, mount.maxHealth());
        float now = Math.clamp(mount.health() / max, 0.0f, 1.0f);
        float after = care ? now : Math.clamp((mount.health() + max * 0.1f * bandage) / max, 0.0f, 1.0f);
        bar(p, barX, barY, barW, barH, shade, 1.0f, 0xFF323232);
        bar(p, barX, barY, barW, barH, shade, after, 0xFFFF7B7B);
        bar(p, barX, barY, barW, barH, shade, now, 0xFFFF3939);
        String duration = care ? "SOIN EN COURS" : hours(view.careMs() * bandage) + " POUR SOIGNER";
        g.centered(Ui.BOLD, duration, nodeX + w / 2.0f, top + h * 0.87f, 16.0f, 0xFFFFFFFF);
        float healX = nodeX + w * 0.03f;
        float healY = top + h * 0.91f;
        textButton(g, care ? clock(careLeft(mount)) : "SOIGNER", healX, healY, w * 0.94f, h * 0.07f,
                !care && mount.owned(), inside(mouseX, mouseY, healX, healY, w * 0.94f, h * 0.07f));
    }

    /** Une barre de vie du jar : le plein, et une ligne plus sombre dessous (20 %). */
    private static void bar(Paint p, float x, float y, float width, float height, float shade, float part, int color) {
        if (part <= 0) {
            return;
        }
        p.rect(x, y, width * part, height, color);
        p.rect(x, y + height, width * part, shade, Paint.mix(color, 0xFF000000, 0.2f));
    }

    /** Les boutons d'une fiche : recuperer (51 %), soigner (68 %), equiper ou desequiper (85 %). */
    private static float infoButtonX(float nodeX, int index) {
        return nodeX + NODE_W * (index == 0 ? 0.51f : index == 1 ? 0.68f : 0.85f);
    }

    private boolean infoEnabled(Mount mount, boolean equipped, int button) {
        if (equipped) {
            return button == 2;
        }
        return rowEnabled(mount, button);
    }

    private boolean canAdd(Mount mount) {
        return bandage < view.bandages() && bandage < useful(mount);
    }

    /** {@code 5400000 x bandages} : « 1h30 », « 3h ». */
    private static String hours(long millis) {
        long minutes = millis / 60_000L;
        long rest = minutes % 60;
        return minutes / 60 + "h" + (rest == 0 ? "" : String.format(Locale.ROOT, "%02d", rest));
    }

    /** {@code combinationFormatter} : « 01:29:59 ». */
    private static String clock(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        // Les montures des fiches : pieds a 30 % et 30 %, 10 % de la largeur de la fiche par bloc.
        Mount chosen = selected();
        if (chosen != null) {
            portrait(graphics, selectedPortrait, SELECTED_X, chosen);
        }
        Mount equipped = view.equippedMount();
        if (equipped != null) {
            portrait(graphics, equippedPortrait, EQUIPPED_X, equipped);
        }
    }

    private void portrait(GuiGraphicsExtractor graphics, MountPortrait portrait, float nodeX, Mount mount) {
        float x = nodeX + NODE_W * 0.30f;
        float y = NODE_Y + NODE_H * 0.30f;
        portrait.draw(graphics, MountSpecies.byId(mount.species()), originX + x * scale, originY + y * scale,
                NODE_W * 0.10f * scale, 0);
    }

    // -- Les bulles -------------------------------------------------------------------------

    @Override
    protected void drawForeground(UiGraphics g, double mouseX, double mouseY) {
        List<Component> lines = new ArrayList<>();
        Mount hovered = rowAt(mouseX, mouseY);
        if (hovered != null) {
            String[] names = {"Recuperer la gemme", "Soigner la monture", "Equiper la monture"};
            int button = rowButtonAt(hovered, mouseX, mouseY);
            if (button >= 0) {
                tip(lines, names[button], reason(hovered, false, button));
            } else {
                sheet(lines, hovered);
            }
        }
        Mount chosen = selected();
        if (chosen != null) {
            infoTips(lines, SELECTED_X, chosen, false, mouseX, mouseY);
        }
        Mount equipped = view.equippedMount();
        if (equipped != null) {
            infoTips(lines, EQUIPPED_X, equipped, true, mouseX, mouseY);
        }
        if (inside(mouseX, mouseY, DEPOSIT_X, DEPOSIT_Y, DEPOSIT_W, DEPOSIT_H)) {
            tip(lines, "Deposer une monture", "La gemme tenue en main, sinon la premiere de l'inventaire");
            lines.add(Component.literal("Une gemme sauvage est apprivoisee").withColor(0xAAAAAA));
            lines.add(Component.literal("Couveuse : " + (view.incubator() ? "oui" : "non") + " · en soin : "
                    + view.inCare() + " / " + view.maxInCare()).withColor(0xAAAAAA));
        }
        if (!lines.isEmpty()) {
            g.tooltip(lines);
        }
    }

    private void infoTips(List<Component> lines, float nodeX, Mount mount, boolean equipped, double mouseX,
                          double mouseY) {
        float w = NODE_W;
        float h = NODE_H;
        if (inside(mouseX, mouseY, nodeX + w * 0.05f, NODE_Y + h * 0.15f, w * 0.90f, h * 0.20f)) {
            sheet(lines, mount);
        }
        if (equipped || !healing) {
            String[] names = {"Recuperer la gemme", "Soigner la monture", equipped ? "Desequiper la monture"
                    : "Equiper la monture"};
            float size = w * 0.10f;
            for (int index = 0; index < 3; index++) {
                if (inside(mouseX, mouseY, infoButtonX(nodeX, index), NODE_Y + h * 0.90f, size, size)) {
                    tip(lines, names[index], reason(mount, equipped, index));
                }
            }
            return;
        }
        float small = w * 0.07f;
        if (inside(mouseX, mouseY, nodeX + w * 0.47f, NODE_Y + h * 0.54f, small, small)) {
            tip(lines, "Retirer un bandage", mount.inCare() ? "Deja en soin" : bandage <= 1 ? "Un bandage au moins"
                    : "");
        }
        if (inside(mouseX, mouseY, nodeX + w * 0.85f, NODE_Y + h * 0.54f, small, small)) {
            String why = mount.inCare() ? "Deja en soin" : bandage >= view.bandages()
                    ? "Tu n'as que " + view.bandages() + " bandage(s)"
                    : bandage >= useful(mount) ? "Elle ne peut pas etre soignee davantage" : "";
            tip(lines, "Ajouter un bandage", why);
        }
        if (inside(mouseX, mouseY, nodeX + w * 0.03f, NODE_Y + h * 0.91f, w * 0.94f, h * 0.07f)) {
            tip(lines, "Soigner", "Un bandage : +10 % de vie, 1 h 30");
            lines.add(Component.literal("Une couveuse dans l'enclos (" + (view.incubator() ? "oui" : "non")
                    + "), deux montures en soin au plus (" + view.inCare() + ")").withColor(0xAAAAAA));
        }
    }

    /** Pourquoi un bouton est gris, ou rien. */
    private String reason(Mount mount, boolean equipped, int button) {
        if (equipped) {
            return switch (button) {
                case 0 -> "Pas la gemme d'une monture equipee";
                case 1 -> "Pas de soin pour une monture equipee";
                default -> "Elle retourne dans l'enclos";
            };
        }
        if (!mount.owned()) {
            return "Cette monture ne vous appartient pas";
        }
        if (button != 1 && mount.inCare()) {
            return "En soin : " + clock(careLeft(mount));
        }
        if (button == 2 && view.equippedMount() != null) {
            return "Une monture est deja equipee";
        }
        return "";
    }

    private static void tip(List<Component> lines, String title, String hint) {
        lines.add(Component.literal(title).withColor(0xFFFF55));
        if (!hint.isEmpty()) {
            lines.add(Component.literal(hint).withColor(0xAAAAAA));
        }
    }

    private static void sheet(List<Component> lines, Mount mount) {
        for (int index = 0; index < mount.sheet().size(); index++) {
            lines.add(Component.literal(mount.sheet().get(index)).withColor(index == 0 ? 0xFFFF55 : 0xAAAAAA));
        }
    }

    // -- La souris ----------------------------------------------------------------------------

    /** La ligne sous la souris, dans la zone de la liste. */
    private Mount rowAt(double mouseX, double mouseY) {
        if (!inside(mouseX, mouseY, LIST_X, LIST_Y, LIST_W, LIST_H)) {
            return null;
        }
        int index = (int) Math.floor((mouseY - LIST_Y - ROW_TOP + scroll) / ROW_H);
        return index >= 0 && index < view.mounts().size() ? view.mounts().get(index) : null;
    }

    private int rowButtonAt(Mount mount, double mouseX, double mouseY) {
        float y = LIST_Y + ROW_TOP + view.mounts().indexOf(mount) * ROW_H - scroll + ROW_H * 0.325f;
        float size = ROW_H * 0.35f;
        for (int index = 0; index < 3; index++) {
            if (inside(mouseX, mouseY, rowButtonX(index), y, size, size)) {
                return index;
            }
        }
        return -1;
    }

    @Override
    protected boolean backgroundClicked(double mouseX, double mouseY, int button) {
        if (inside(mouseX, mouseY, CLOSE_X, CLOSE_Y, CLOSE_W, CLOSE_H)) {
            onClose();
            return true;
        }
        if (button != 0) {
            return false;
        }
        float max = maxScroll();
        if (max > 0 && inside(mouseX, mouseY, BAR_X - 4.0f, BAR_Y, BAR_W + 8.0f, BAR_H)) {
            draggingBar = true;
            dragBar(mouseY);
            return true;
        }
        Mount hovered = rowAt(mouseX, mouseY);
        if (hovered != null) {
            int action = rowButtonAt(hovered, mouseX, mouseY);
            if (action < 0) {
                UiScreen.click(1.0f);
                select(hovered, false);
            } else if (rowEnabled(hovered, action)) {
                UiScreen.click(1.0f);
                act(hovered, action);
            }
            return true;
        }
        if (inside(mouseX, mouseY, DEPOSIT_X, DEPOSIT_Y, DEPOSIT_W, DEPOSIT_H)) {
            if (view.mounts().size() < view.capacity()) {
                UiScreen.click(1.0f);
                UiClient.send(MountBarnView.ID, "deposit", "", 0);
            }
            return true;
        }
        Mount chosen = selected();
        if (chosen != null && infoClicked(SELECTED_X, chosen, false, mouseX, mouseY)) {
            return true;
        }
        Mount equipped = view.equippedMount();
        return equipped != null && infoClicked(EQUIPPED_X, equipped, true, mouseX, mouseY);
    }

    /** Un bouton d'une ligne ou d'une fiche : recuperer, soigner (le mode soin), equiper. */
    private void act(Mount mount, int action) {
        switch (action) {
            case 0 -> UiClient.send(MountBarnView.ID, "withdraw", "", mount.index());
            case 1 -> select(mount, true);
            default -> UiClient.send(MountBarnView.ID, "equip", "", mount.index());
        }
    }

    private boolean infoClicked(float nodeX, Mount mount, boolean equipped, double mouseX, double mouseY) {
        float w = NODE_W;
        float h = NODE_H;
        if (equipped || !healing) {
            float size = w * 0.10f;
            for (int index = 0; index < 3; index++) {
                if (inside(mouseX, mouseY, infoButtonX(nodeX, index), NODE_Y + h * 0.90f, size, size)) {
                    if (infoEnabled(mount, equipped, index)) {
                        UiScreen.click(1.0f);
                        if (equipped) {
                            UiClient.send(MountBarnView.ID, "unequip", "", 0);
                        } else {
                            act(mount, index);
                        }
                    }
                    return true;
                }
            }
            return false;
        }
        float small = w * 0.07f;
        boolean care = mount.inCare();
        if (inside(mouseX, mouseY, nodeX + w * 0.47f, NODE_Y + h * 0.54f, small, small)) {
            if (!care && bandage > 1) {
                UiScreen.click(1.0f);
                bandage--;
            }
            return true;
        }
        if (inside(mouseX, mouseY, nodeX + w * 0.85f, NODE_Y + h * 0.54f, small, small)) {
            if (!care && canAdd(mount)) {
                UiScreen.click(1.0f);
                bandage++;
            }
            return true;
        }
        if (inside(mouseX, mouseY, nodeX + w * 0.03f, NODE_Y + h * 0.91f, w * 0.94f, h * 0.07f)) {
            if (!care && mount.owned()) {
                UiScreen.click(1.0f);
                UiClient.send(MountBarnView.ID, "heal", String.valueOf(mount.index()), bandage);
            }
            return true;
        }
        return false;
    }

    private void dragBar(double mouseY) {
        float max = maxScroll();
        float ratio = (float) ((mouseY - BAR_Y - THUMB_H / 2.0f) / Math.max(1.0f, BAR_H - THUMB_H));
        scroll = Math.clamp(ratio, 0.0f, 1.0f) * max;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingBar) {
            dragBar(designY(event.y()));
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingBar = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double x = designX(mouseX);
        double y = designY(mouseY);
        if (scrollY != 0.0d && inside(x, y, LIST_X, LIST_Y, BAR_X + BAR_W - LIST_X, LIST_H)) {
            scroll = Math.clamp(scroll - (float) Math.signum(scrollY) * SCROLL_STEP, 0.0f, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
