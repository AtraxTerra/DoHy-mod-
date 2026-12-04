package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.palamod.golem.GolemMainMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

/**
 * Les trois boutons du bas des ecrans du golem ({@code GuiTexturedButton} de GuardianGolem 6.1.0) :
 * l'arbre, les choix (l'icone « menu » du jar) et le stockage, 32 x 27 pixels, 40 pixels l'un de
 * l'autre, a cheval sur le bas du fond. Le stockage n'est la qu'avec la competence Stockeur, comme
 * dans le jar ; les choix sont grises tant qu'aucune competence a choix n'est acquise. Le nombre de
 * points a depenser est en pastille sur l'arbre.
 */
final class GolemNav {

    static final int WIDTH = 32;
    static final int HEIGHT = 27;
    /** Les boutons debordent sous le fond de 22 pixels (le jar les pose a 5 pixels de son bas). */
    static final int OVERHANG = HEIGHT - 5;
    private static final int DISABLED = 0xFF5A5A5A;

    private record Button(int id, String icon, int texWidth, int texHeight, int offset) {
    }

    private static final Button TREE = new Button(GolemMainMenu.BUTTON_TREE, "tree", 124, 93, -40);
    private static final Button CHOICES = new Button(GolemMainMenu.BUTTON_CHOICES, "menu", 124, 95, 0);
    private static final Button STORAGE = new Button(GolemMainMenu.BUTTON_STORAGE, "inventory", 124, 103, 40);

    private final int centerX;
    private int y;
    private boolean storage;
    private boolean choices;
    private int points;

    /** {@code centerX} : la place du bouton des choix (celui du milieu), comme dans le jar. */
    GolemNav(int centerX) {
        this.centerX = centerX;
    }

    /** La hauteur des boutons : celle du jar, ou plus haut si l'ecran est trop court pour eux. */
    void place(int panelHeight, int screenHeight, int topPos) {
        y = Math.min(panelHeight - 5, screenHeight - topPos - HEIGHT);
    }

    void update(boolean storage, boolean choices, int points) {
        this.storage = storage;
        this.choices = choices;
        this.points = points;
    }

    private List<Button> buttons() {
        List<Button> list = new ArrayList<>(List.of(TREE, CHOICES));
        if (storage) {
            list.add(STORAGE);
        }
        return list;
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/kit/golem/nav_" + name + ".png");
    }

    private boolean over(Button button, double mouseX, double mouseY) {
        int x = centerX + button.offset();
        return mouseX >= x && mouseX < x + WIDTH && mouseY >= y && mouseY < y + HEIGHT;
    }

    private boolean enabled(Button button) {
        return button != CHOICES || choices;
    }

    void draw(UiGraphics g, int mouseX, int mouseY) {
        for (Button button : buttons()) {
            int x = centerX + button.offset();
            boolean hovered = enabled(button) && over(button, mouseX, mouseY);
            Identifier image = texture(button.icon() + (hovered ? "_hover" : ""));
            if (enabled(button)) {
                g.texture(image, x, y, WIDTH, HEIGHT, button.texWidth(), button.texHeight());
            } else {
                g.texture(image, x, y, WIDTH, HEIGHT, button.texWidth(), button.texHeight(), DISABLED);
            }
            if (button == TREE && points > 0) {
                String text = String.valueOf(points);
                float size = 4.6f;
                float width = Math.max(9.0f, g.width(Ui.BOLD, text, size) + 5.0f);
                float left = x + WIDTH - width + 2.0f;
                g.paint().round(left, y - 2.0f, width, 9.0f, 4.5f, 0xFFFAC400);
                g.centered(Ui.BOLD, text, left + width / 2.0f, y + 0.4f, size, 0xFF2B1A00);
            }
        }
    }

    void tooltips(UiGraphics g, int mouseX, int mouseY) {
        for (Button button : buttons()) {
            if (!over(button, mouseX, mouseY)) {
                continue;
            }
            List<String> lines = button == TREE ? List.of("Arbre de competences", points > 0
                    ? points + (points > 1 ? " points" : " point") + " a depenser" : "Un point par niveau du golem")
                    : button == CHOICES ? List.of("Choix du golem", choices ? "Reglages de ses competences"
                    : "Aucune competence a choix pour l'instant")
                    : List.of("Stockage du golem", "16 cases (competence Stockeur)");
            List<Component> components = new ArrayList<>();
            for (int index = 0; index < lines.size(); index++) {
                components.add(Component.literal(lines.get(index)).withColor(index == 0 ? 0xFFFF55 : 0xAAAAAA));
            }
            g.tooltip(components);
        }
    }

    /** Le bouton sous la souris (coordonnees du fond), ou -1. */
    int pressed(double mouseX, double mouseY) {
        for (Button button : buttons()) {
            if (enabled(button) && over(button, mouseX, mouseY)) {
                return button.id();
            }
        }
        return -1;
    }

    /** Un clic dans la rangee des boutons n'est pas un lancer d'objet. */
    boolean inside(double mouseX, double mouseY) {
        return mouseX >= centerX - 40 && mouseX < centerX + 40 + WIDTH && mouseY >= y && mouseY < y + HEIGHT;
    }

    static void press(Minecraft minecraft, int containerId, int id) {
        minecraft.gameMode.handleInventoryButtonClick(containerId, id);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }
}
