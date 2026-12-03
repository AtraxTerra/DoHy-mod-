package fr.atraxterra.dohy.client.communaute;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.ContainerStyle;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiContainerScreen;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.communaute.CommunityDepositMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Le depot d'un evenement communautaire ({@code UICommunityEventContainer}) : le nom de l'evenement,
 * la grande case du theme ou l'on pose ce qu'il demande (tout est depose d'un coup), ce que compte
 * chaque objet, « TOUT DEPOSER » (tout ce que le joueur porte), « RETOUR » vers l'ecran de
 * l'evenement, et l'inventaire.
 */
public final class CommunityDepositScreen extends UiContainerScreen<CommunityDepositMenu> {

    private static final int BUTTON_H = 14;
    private static final int BACK_X = 10;
    private static final int BACK_W = 46;
    private static final int ALL_X = 120;
    private static final int ALL_W = 48;
    private static final int BUTTON_Y = CommunityDepositMenu.DEPOSIT_Y + 1;
    /** La grande case du theme, autour de la case du depot. */
    private static final int FRAME = 40;
    private static final int WANTED_Y = 98;

    public CommunityDepositScreen(CommunityDepositMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, CommunityDepositMenu.PANEL_WIDTH, CommunityDepositMenu.PANEL_HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        topPos = ContainerStyle.top(height, imageHeight);
    }

    private Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/community/" + menu.theme() + "/" + name
                + ".png");
    }

    private static boolean inside(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    @Override
    protected void drawPanel(UiGraphics g, int mouseX, int mouseY) {
        Paint p = g.paint();
        int color = menu.color();
        ContainerStyle.window(p, imageWidth, imageHeight);
        // l'en-tete : l'embleme du theme et le nom de l'evenement, a sa couleur
        p.framed(8.0f, -15.0f, 16.0f, 16.0f, 4.0f, Paint.mix(0xFF1A1B1E, color, 0.25f), Paint.mix(0xFF1A1B1E, color,
                0.7f), 1);
        p.image(texture("icon"), 10.0f, -13.0f, 12.0f, 12.0f, 0.0f, 0.0f, 64, 64, 64, 64, 0xFFFFFFFF);
        title(g, menu.name().toUpperCase(Locale.ROOT), 28, -15, 11.0f, imageWidth - 28 - 30, color,
                Paint.mix(color, 0xFF000000, 0.6f));
        ContainerStyle.close(g, p, imageWidth, ContainerStyle.overClose(mouseX, mouseY, imageWidth));

        g.centered(Ui.PIXEL, "POSE ICI CE QUE DEMANDE L'EVENEMENT", imageWidth / 2.0f, 8.0f, 4.5f, Ui.Theme.TEXT2);
        g.centered(Ui.PIXEL, "TOUTE LA PILE EST DEPOSEE D'UN COUP", imageWidth / 2.0f, 16.0f, 4.0f, Ui.Theme.DIM);

        // la grande case du theme
        Slot deposit = menu.slots.get(0);
        boolean over = inside(mouseX, mouseY, deposit.x - 12, deposit.y - 12, FRAME, FRAME);
        p.glow(deposit.x + 8.0f, deposit.y + 8.0f, 30.0f, Paint.alpha(color, over ? 0.3f : 0.16f));
        p.image(texture(over ? "deposit_hover" : "deposit"), deposit.x - 12.0f, deposit.y - 12.0f, FRAME, FRAME, 0.0f,
                0.0f, 133, 133, 133, 133, 0xFFFFFFFF);

        // retour, tout deposer
        button(g, BACK_X, BACK_W, "RETOUR", inside(mouseX, mouseY, BACK_X, BUTTON_Y, BACK_W, BUTTON_H), false);
        button(g, ALL_X, ALL_W, "TOUT DEPOSER", inside(mouseX, mouseY, ALL_X, BUTTON_Y, ALL_W, BUTTON_H), true);

        // ce que compte chaque objet
        List<ItemStack> wanted = menu.wanted();
        int count = Math.min(wanted.size(), 6);
        float step = 26.0f;
        float x0 = imageWidth / 2.0f - (count * step) / 2.0f + 5.0f;
        for (int index = 0; index < count; index++) {
            float x = x0 + index * step;
            ContainerStyle.slot(p, x, WANTED_Y);
            g.item(wanted.get(index), x, WANTED_Y, 16.0f, false);
            int points = menu.points().get(index);
            g.centered(Ui.PIXEL, points + (points > 1 ? " PTS" : " PT"), x + 8.0f, WANTED_Y + 19.0f, 3.8f,
                    Paint.mix(color, 0xFFFFFFFF, 0.3f));
        }

        for (int index = 1; index < menu.slots.size(); index++) {
            ContainerStyle.slot(p, menu.slots.get(index));
        }
        if (menu.slots.size() > 1) {
            ContainerStyle.inventoryLabel(g, menu.slots.get(1));
        }
    }

    private void button(UiGraphics g, int x, int w, String label, boolean hovered, boolean accent) {
        Paint p = g.paint();
        int face = accent ? menu.color() : 0xFF2A2C31;
        if (hovered) {
            face = Paint.mix(face, 0xFFFFFFFF, 0.15f);
        }
        p.roundGradient(x, BUTTON_Y, w, BUTTON_H, 3.5f, Paint.mix(face, 0xFFFFFFFF, 0.1f),
                Paint.mix(face, 0xFF000000, 0.2f));
        p.outline(x, BUTTON_Y, w, BUTTON_H, 3.5f, Paint.alpha(0xFFFFFFFF, hovered ? 0.45f : 0.2f), 1);
        g.centered(Ui.WIDE, label, x + w / 2.0f, BUTTON_Y + 5.0f, 4.0f, 0xFFFFFFFF);
    }

    @Override
    protected void drawForeground(UiGraphics g, int mouseX, int mouseY) {
        if (menu.getCarried().isEmpty()) {
            Slot deposit = menu.slots.get(0);
            if (inside(mouseX, mouseY, deposit.x - 12, deposit.y - 12, FRAME, FRAME) && !deposit.hasItem()) {
                g.tooltip(List.of(Component.literal("La case du depot").withColor(menu.color()),
                        Component.literal("Pose une pile de ce que demande l'evenement :")
                                .withStyle(ChatFormatting.GRAY),
                        Component.literal("elle est deposee d'un coup (Maj + clic depuis l'inventaire)")
                                .withStyle(ChatFormatting.GRAY)));
            }
            if (inside(mouseX, mouseY, ALL_X, BUTTON_Y, ALL_W, BUTTON_H)) {
                g.tooltip(List.of(Component.literal("Tout deposer").withColor(menu.color()),
                        Component.literal("Tout ce que tu portes des objets demandes").withStyle(ChatFormatting.GRAY)));
            }
            List<ItemStack> wanted = menu.wanted();
            int count = Math.min(wanted.size(), 6);
            float step = 26.0f;
            float x0 = imageWidth / 2.0f - (count * step) / 2.0f + 5.0f;
            for (int index = 0; index < count; index++) {
                int x = Math.round(x0 + index * step);
                if (inside(mouseX, mouseY, x, WANTED_Y, 16, 16)) {
                    int points = menu.points().get(index);
                    List<Component> lines = new ArrayList<>();
                    lines.add(wanted.get(index).getHoverName().copy().withColor(menu.color()));
                    lines.add(Component.literal("Compte " + points + (points > 1 ? " points" : " point"))
                            .withStyle(ChatFormatting.GRAY));
                    g.tooltip(lines);
                }
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int x = (int) Math.floor(event.x()) - getLeftPos();
        int y = (int) Math.floor(event.y()) - getTopPos();
        if (event.button() == 0 && ContainerStyle.overClose(x, y, imageWidth)) {
            onClose();
            return true;
        }
        if (event.button() == 0 && menu.getCarried().isEmpty()) {
            if (inside(x, y, BACK_X, BUTTON_Y, BACK_W, BUTTON_H)) {
                press(CommunityDepositMenu.BUTTON_BACK);
                return true;
            }
            if (inside(x, y, ALL_X, BUTTON_Y, ALL_W, BUTTON_H)) {
                press(CommunityDepositMenu.BUTTON_ALL);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top)
                && !ContainerStyle.inHeader(mouseX, mouseY, left, top, imageWidth);
    }

    private void press(int button) {
        if (minecraft == null || minecraft.player == null || minecraft.gameMode == null) {
            return;
        }
        fr.atraxterra.dohy.client.ui.UiScreen.click(1.1f);
        if (menu.clickMenuButton(minecraft.player, button)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        }
    }
}
