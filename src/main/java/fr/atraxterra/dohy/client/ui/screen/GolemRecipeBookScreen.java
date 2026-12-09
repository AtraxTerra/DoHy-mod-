package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

/**
 * Le livre de recettes de la machine a croquettes : celui du jar GuardianGolem 6.1.0
 * ({@code GuiRecipeBook}), ses sept pages et ses deux fleches.
 *
 * <p>L'original pose ses pages sur tout l'ecran et ses fleches a 37 % et 60 % de la largeur, a 78 %
 * de la hauteur, en carres de 25 pixels d'interface. Ici la page est recadree sur son dessin
 * (1257 x 925 de l'image de 1920 x 1080) et mise a l'echelle comme les ecrans du kit ; les fleches
 * gardent leur place dans l'image. Echap ou la touche d'inventaire ramene a la machine, ouverte.
 */
public final class GolemRecipeBookScreen extends UiScreen {

    private static final int WIDTH = 1257;
    private static final int HEIGHT = 925;
    /** Le coin de la page recadree dans l'image de 1920 x 1080. */
    private static final int CROP_X = 332;
    private static final int CROP_Y = 78;
    private static final int PAGES = 7;
    /** Un carre de 25 pixels d'interface a l'echelle 3, dans l'image de 1920 x 1080. */
    private static final int ARROW = 75;
    private static final int ARROW_Y = Math.round(1080 * 0.78f) - CROP_Y;
    private static final int LEFT_X = Math.round(1920 * 0.37f) - CROP_X;
    private static final int RIGHT_X = Math.round(1920 * 0.60f) - CROP_X;

    private final Screen parent;
    private int page;

    public GolemRecipeBookScreen(Screen parent) {
        super(Component.literal("Livre de recettes"), WIDTH, HEIGHT);
        this.parent = parent;
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/kit/golem/" + name + ".png");
    }

    @Override
    protected void build() {
    }

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        g.texture(texture("book_" + page), 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
        if (page > 0) {
            g.texture(texture(over(mouseX, mouseY, LEFT_X) ? "book_left_hover" : "book_left"), LEFT_X, ARROW_Y,
                    ARROW, ARROW, 79, 82);
        }
        if (page < PAGES - 1) {
            g.texture(texture(over(mouseX, mouseY, RIGHT_X) ? "book_right_hover" : "book_right"), RIGHT_X,
                    ARROW_Y, ARROW, ARROW, 54, 71);
        }
    }

    private static boolean over(double mouseX, double mouseY, int x) {
        return mouseX >= x && mouseX < x + ARROW && mouseY >= ARROW_Y && mouseY < ARROW_Y + ARROW;
    }

    @Override
    protected boolean backgroundClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && page > 0 && over(mouseX, mouseY, LEFT_X)) {
            turn(-1);
            return true;
        }
        if (button == 0 && page < PAGES - 1 && over(mouseX, mouseY, RIGHT_X)) {
            turn(1);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            turn(scrollY < 0 ? 1 : -1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void turn(int step) {
        int next = Math.max(0, Math.min(PAGES - 1, page + step));
        if (next != page) {
            page = next;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0f));
        }
    }

    /** Retour a la machine, dont le menu est reste ouvert. */
    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
