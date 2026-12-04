package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.UiContainerScreen;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.palamod.golem.GolemMainMenu;
import fr.atraxterra.dohy.palamod.golem.GolemStorageMenu;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/**
 * Le stockage du golem de Paladium : l'ecran du jar GuardianGolem 6.1.0 ({@code GuiStorageContainer}).
 *
 * <p>356 x 257 pixels d'interface, le fond illustre etire dessus (titre « Golem » compris), les 16
 * cases en carre de 4 x 4 et l'inventaire du joueur au pas de 19, comme {@code StorageContainer} ;
 * les trois boutons du bas ({@link GolemNav}), centres sur 150 comme dans le jar. Sur un ecran trop
 * court pour eux (1080 pixels a l'echelle 4), ils remontent sur le bas du fond.
 */
public final class GolemStorageScreen extends UiContainerScreen<GolemStorageMenu> {

    public static final int WIDTH = 356;
    public static final int HEIGHT = 257;

    private final GolemNav nav = new GolemNav(150);

    public GolemStorageScreen(GolemStorageMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        topPos = Math.max(0, (height - HEIGHT - GolemNav.OVERHANG) / 2);
        nav.place(HEIGHT, height, topPos);
    }

    @Override
    protected void drawPanel(UiGraphics g, int mouseX, int mouseY) {
        g.texture(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/kit/golem/storage.png"), 0, 0,
                WIDTH, HEIGHT, 1257, 926);
        nav.update(true, menu.flag(GolemMainMenu.FLAG_CHOICES), menu.points());
        nav.draw(g, mouseX, mouseY);
    }

    @Override
    protected void drawForeground(UiGraphics g, int mouseX, int mouseY) {
        nav.tooltips(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && minecraft != null && minecraft.gameMode != null) {
            int button = nav.pressed(event.x() - leftPos, event.y() - topPos);
            if (button == GolemMainMenu.BUTTON_STORAGE) {
                return true;
            }
            if (button >= 0) {
                GolemNav.press(minecraft, menu.containerId, button);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Un clic sur un bouton du bas n'est pas un lancer d'objet. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top) && !nav.inside(mouseX - left, mouseY - top);
    }
}
