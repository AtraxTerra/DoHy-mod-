package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.UiContainerScreen;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.palamod.mount.MountHornItem;
import fr.atraxterra.dohy.palamod.mount.MountInventoryMenu;
import fr.atraxterra.dohy.palamod.mount.MountInventoryMenu.Cell;
import fr.atraxterra.dohy.palamod.mount.MountLevels;
import fr.atraxterra.dohy.palamod.mount.MountSpecies;
import fr.atraxterra.dohy.util.Plural;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * L'inventaire de la monture : l'ecran du jar Mount 6.1.0 ({@code UIMountInventory}), au pixel de
 * l'interface.
 *
 * <p>Le panneau est celui du jar, decoupe dans son plan de 1920 x 1080 et pose au quart : un pixel
 * d'interface pour quatre du fond, soit le dessin du jar au pixel pres a l'echelle 4 (un ecran de
 * 1080). Les places sont celles du jar, en pour cent de l'ecran, ramenees au panneau (coin en 171,
 * 95) : x = (X - 171) / 4, y = (Y - 95) / 4.
 *
 * <p>« CORNES » et sa case a gauche, au-dessus de la monture equipee (27 %, 74 %) ; « INVENTAIRE
 * MONTURE » et « VOTRE INVENTAIRE » en deux listes de quatre colonnes, six rangees entieres a la
 * fois et la septieme a demi sous le fondu du bas, comme dans le jar. La molette fait defiler la
 * liste sous la souris d'une rangee ; la barre se tire. Les cases sont celles du menu, une par place
 * possible ({@link MountInventoryMenu}) : l'ecran n'active que celles du decalage courant.
 *
 * <p>Ce que l'original n'a pas : les cases fermees (le jar ne montre que les ouvertes) portent le
 * cadenas du jar, et la bulle dit a quel niveau elles s'ouvrent ; les bulles de la corne et de la
 * monture. La croix ramene a l'accueil de la monture, comme dans le jar ; Echap ferme.
 */
public final class MountInventoryScreen extends UiContainerScreen<MountInventoryMenu> {

    public static final int WIDTH = 395;
    public static final int HEIGHT = 222;

    private static final Identifier BACKGROUND = texture("inventory");
    private static final Identifier FADE = texture("inventory_fade");
    private static final Identifier SLOT = texture("slot");
    private static final Identifier LOCKED = texture("slot_locked");
    private static final Identifier CLOSE = texture("close");
    private static final Identifier CLOSE_HOVER = texture("close_hover");

    /** Le cadre d'une case : 4 % de 1920, centre sur l'objet. */
    private static final float FRAME = 19.2f;
    /** La croix : 85,729 % et 13,61 %, 45 pixels du jar. */
    private static final float CLOSE_X = 368.75f;
    private static final float CLOSE_Y = 13.0f;
    private static final float CLOSE_SIZE = 11.25f;
    /** Les barres : 62,4 % et 86,8 % de large, de 26,85 % sur 56 % de haut ; le curseur, 30 %. */
    private static final float MOUNT_BAR_X = 256.77f;
    private static final float PLAYER_BAR_X = 373.89f;
    private static final float BAR_Y = 48.75f;
    private static final float BAR_W = 3.98f;
    private static final float BAR_H = 151.2f;
    private static final float THUMB_H = 81.0f;
    private static final int THUMB = 0xFF786F6D;
    private static final int THUMB_HOVER = 0xFF9E9E9E;
    /** Les zones qui defilent : 42 et 66,5 % de large, barre comprise ; 26,5 a 83,5 % de haut. */
    private static final float MOUNT_AREA_X = 158.85f;
    private static final float PLAYER_AREA_X = 276.45f;
    private static final float AREA_W = 103.0f;
    private static final float AREA_TOP = 47.8f;
    private static final int AREA_BOTTOM = 202;
    /** Le fondu du jar sur le bas des deux listes : (805, 813), 838 x 84 pixels du jar. */
    private static final float FADE_X = 158.5f;
    private static final float FADE_Y = 179.5f;
    private static final float FADE_W = 209.5f;
    private static final float FADE_H = 21.0f;
    /** La monture : 27 % et 74 %, 5,5 % de la hauteur par bloc, comme l'accueil. */
    private static final float MODEL_X = 86.85f;
    private static final float MODEL_Y = 176.05f;
    private static final float MODEL_SCALE = 14.85f;

    private final MountPortrait portrait = new MountPortrait();
    /** La liste dont on tire la barre, ou -1. */
    private int dragging = -1;

    public MountInventoryScreen(MountInventoryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/kit/mount/" + name + ".png");
    }

    // -- Le dessin ---------------------------------------------------------------------------

    @Override
    protected void drawPanel(UiGraphics g, int mouseX, int mouseY) {
        // Une case fermee qui garde un objet ne peut plus en rendre : la liste se raccourcit d'autant.
        menu.scrollMount(menu.mountOffset());
        Paint p = g.paint();
        g.texture(BACKGROUND, 0, 0, WIDTH, HEIGHT, 1580, 888);
        for (Slot slot : menu.slots) {
            if (slot.isActive() && slot instanceof Cell cell) {
                frame(p, slot.x, slot.y, cell.locked() && !slot.hasItem());
            }
        }
        thumb(p, MOUNT_BAR_X, menu.mountOffset(), menu.maxMountOffset(), mouseX, mouseY);
        thumb(p, PLAYER_BAR_X, menu.playerOffset(), MountInventoryMenu.MAX_OFFSET, mouseX, mouseY);
        boolean over = overClose(mouseX, mouseY);
        p.image(over ? CLOSE_HOVER : CLOSE, CLOSE_X, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE, 0, 0, 45, 45, 45, 45,
                0xFFFFFFFF);
    }

    /** Le cadre du jar ({@code barn/container/slot}), ou son cadenas ({@code inventory/slot_locked}). */
    private static void frame(Paint p, float x, float y, boolean locked) {
        float left = x + 8.0f - FRAME / 2.0f;
        float top = y + 8.0f - FRAME / 2.0f;
        if (locked) {
            p.image(LOCKED, left, top, FRAME, FRAME, 0, 0, 88, 88, 88, 88, 0xFFFFFFFF);
        } else {
            p.image(SLOT, left, top, FRAME, FRAME, 0, 0, 112, 112, 112, 112, 0xFFFFFFFF);
        }
    }

    /** Le curseur de la barre, seulement quand la liste a plus de six rangees. */
    private static void thumb(Paint p, float x, int offset, int max, int mouseX, int mouseY) {
        if (max <= 0) {
            return;
        }
        float top = thumbTop(offset, max);
        boolean over = mouseX >= x && mouseX < x + BAR_W && mouseY >= top && mouseY < top + THUMB_H;
        p.rect(x, top, BAR_W, THUMB_H, over ? THUMB_HOVER : THUMB);
    }

    private static float thumbTop(int offset, int max) {
        return BAR_Y + (BAR_H - THUMB_H) * offset / Math.max(1, max);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        portrait.draw(graphics, menu.species(), getLeftPos() + MODEL_X, getTopPos() + MODEL_Y, MODEL_SCALE, horn());
    }

    /** La corne posee dans la case, sur la monture du portrait ({@code setHornType}). */
    private int horn() {
        MountHornItem.Tier tier = menu.species().hasHorn()
                ? MountHornItem.tierOf(menu.getSlot(MountInventoryMenu.HORN).getItem()) : null;
        return tier == null ? 0 : tier.id();
    }

    @Override
    protected void drawForeground(UiGraphics g, int mouseX, int mouseY) {
        Paint p = g.paint();
        // La rangee suivante de chaque liste, a demi sous le fondu : la zone du jar s'arrete a 83,5 %.
        g.scissor(0, 0, WIDTH, AREA_BOTTOM);
        int row = menu.mountOffset() + MountInventoryMenu.VISIBLE;
        int below = MountInventoryMenu.GRID_Y + MountInventoryMenu.VISIBLE * MountInventoryMenu.PITCH;
        if (row < menu.mountRows()) {
            for (int column = 0; column < MountInventoryMenu.COLUMNS; column++) {
                int cell = row * MountInventoryMenu.COLUMNS + column;
                if (cell < menu.shownCells()) {
                    int x = MountInventoryMenu.MOUNT_X + column * MountInventoryMenu.PITCH;
                    ItemStack stack = menu.mountItem(cell);
                    frame(p, x, below, cell >= menu.openCells() && stack.isEmpty());
                    g.item(stack, x, below, 16.0f, true);
                }
            }
        }
        row = menu.playerOffset() + MountInventoryMenu.VISIBLE;
        if (row < MountInventoryMenu.ROWS && minecraft != null && minecraft.player != null) {
            for (int column = 0; column < MountInventoryMenu.COLUMNS; column++) {
                int x = MountInventoryMenu.PLAYER_X + column * MountInventoryMenu.PITCH;
                frame(p, x, below, false);
                g.item(minecraft.player.getInventory().getItem(row * MountInventoryMenu.COLUMNS + column), x, below,
                        16.0f, true);
            }
        }
        g.endScissor();
        // Le fondu passe sur la rangee du dessous.
        g.raw().nextStratum();
        p.image(FADE, FADE_X, FADE_Y, FADE_W, FADE_H, 0, 0, 838, 84, 838, 84, 0xFFFFFFFF);
        tips(g, mouseX, mouseY);
    }

    /**
     * Une case fermee qui garde un objet : l'objet assombri, et le cadenas du jar seul (sans son
     * cadre) dans le coin. Apres l'objet, que le jeu dessine apres le premier plan de l'ecran.
     */
    @Override
    protected void extractSlot(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY) {
        super.extractSlot(graphics, slot, mouseX, mouseY);
        if (slot instanceof Cell cell && cell.locked() && slot.hasItem()) {
            graphics.nextStratum();
            graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x99101014);
            graphics.blit(RenderPipelines.GUI_TEXTURED, LOCKED, slot.x + 10, slot.y - 1, 21.0f, 20.0f, 7, 8, 42, 48,
                    88, 88);
        }
    }

    /** Les bulles : une case fermee vide, la corne vide, la monture. */
    private void tips(UiGraphics g, int mouseX, int mouseY) {
        MountSpecies species = menu.species();
        Slot hovered = hovered(mouseX, mouseY);
        if (hovered instanceof Cell cell && !hovered.hasItem()) {
            if (cell.list() == MountInventoryMenu.LIST_HORN) {
                tip(g, mouseX, mouseY, mouseX, mouseY, 1, 1, species.hasHorn()
                        ? List.of("Corne", "Amethyste, titane ou paladium", "Monte, clic droit maintenu : il mine")
                        : List.of("Corne", "Seul le Dancarok porte une corne"));
            } else if (cell.list() == MountInventoryMenu.LIST_MOUNT && cell.locked()) {
                int level = MountLevels.slotLevel(species, cell.cell());
                tip(g, mouseX, mouseY, mouseX, mouseY, 1, 1, List.of("Case fermee", level > 0
                        ? "S'ouvre au niveau " + level + " (ta monture : " + menu.level() + ")"
                        : species.label() + " : " + Plural.of(species.slotsAtMax(), "case") + " au plus"));
            }
            return;
        }
        if (hovered == null && MountPortrait.inside(mouseX, mouseY, MODEL_X, MODEL_Y, MODEL_SCALE)) {
            tip(g, mouseX, mouseY, mouseX, mouseY, 1, 1, List.of(menu.mountName(),
                    species.label() + " · niveau " + menu.level(),
                    Plural.of(menu.openCells(), "case ouverte", "cases ouvertes") + " sur " + species.slotsAtMax()));
        }
    }

    /** La case active sous la souris, ou null. */
    private Slot hovered(int mouseX, int mouseY) {
        for (Slot slot : menu.slots) {
            if (slot.isActive() && mouseX >= slot.x - 1 && mouseX < slot.x + 17 && mouseY >= slot.y - 1
                    && mouseY < slot.y + 17) {
                return slot;
            }
        }
        return null;
    }

    // -- La souris ---------------------------------------------------------------------------

    private boolean overClose(double x, double y) {
        return x >= CLOSE_X && x < CLOSE_X + CLOSE_SIZE && y >= CLOSE_Y && y < CLOSE_Y + CLOSE_SIZE;
    }

    /** La liste dont la barre est sous la souris (un pixel de marge), ou -1. */
    private int bar(double x, double y) {
        if (y < BAR_Y || y >= BAR_Y + BAR_H) {
            return -1;
        }
        if (x >= MOUNT_BAR_X - 1.0f && x < MOUNT_BAR_X + BAR_W + 1.0f && menu.maxMountOffset() > 0) {
            return MountInventoryMenu.LIST_MOUNT;
        }
        if (x >= PLAYER_BAR_X - 1.0f && x < PLAYER_BAR_X + BAR_W + 1.0f) {
            return MountInventoryMenu.LIST_PLAYER;
        }
        return -1;
    }

    /** Le decalage qui met le milieu du curseur sous la souris. */
    private void drag(int list, double y) {
        int max = list == MountInventoryMenu.LIST_MOUNT ? menu.maxMountOffset() : MountInventoryMenu.MAX_OFFSET;
        double ratio = (y - BAR_Y - THUMB_H / 2.0d) / (BAR_H - THUMB_H);
        int offset = (int) Math.round(Math.clamp(ratio, 0.0d, 1.0d) * max);
        if (list == MountInventoryMenu.LIST_MOUNT) {
            menu.scrollMount(offset);
        } else {
            menu.scrollPlayer(offset);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x() - leftPos;
        double y = event.y() - topPos;
        if (event.button() == 0 && minecraft != null && minecraft.gameMode != null) {
            if (overClose(x, y)) {
                GolemNav.press(minecraft, menu.containerId, MountInventoryMenu.BUTTON_HOME);
                return true;
            }
            int list = bar(x, y);
            if (list >= 0) {
                dragging = list;
                drag(list, y);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging >= 0) {
            drag(dragging, event.y() - topPos);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging >= 0) {
            dragging = -1;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double x = mouseX - leftPos;
        double y = mouseY - topPos;
        if (scrollY != 0.0d && y >= AREA_TOP && y < AREA_BOTTOM) {
            int step = scrollY > 0 ? -1 : 1;
            if (x >= MOUNT_AREA_X && x < MOUNT_AREA_X + AREA_W) {
                menu.scrollMount(menu.mountOffset() + step);
                return true;
            }
            if (x >= PLAYER_AREA_X && x < PLAYER_AREA_X + AREA_W) {
                menu.scrollPlayer(menu.playerOffset() + step);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
