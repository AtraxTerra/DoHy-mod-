package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.UiContainerScreen;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.palamod.golem.GolemBoxBlockEntity;
import fr.atraxterra.dohy.palamod.golem.GolemMetal;
import fr.atraxterra.dohy.palamod.machine.MachineMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * La boite a golem de Paladium : l'ecran du jar GuardianGolem 6.1.0 ({@code GuiBoxContainer}).
 *
 * <p>452 x 254 pixels d'interface, le fond illustre etire dessus (titre « Boite a Golem » compris),
 * les cases de {@code ContainerBox} ({@code MachineLayout.GOLEM_BOX}) : les trois mini golems dans
 * leurs cadres, les croquettes (case a croquette tant qu'elle est vide) et les sorties dessinees a
 * 2 pixels de leur objet, l'inventaire a droite au pas de 19. Les boutons du jar : une croix au-dessus
 * de chaque mini golem, qui le rend ({@link GolemBoxBlockEntity#BUTTON_TAKE}), et les quatre metaux
 * ({@link GolemBoxBlockEntity#BUTTON_METAL}) : sombre si les golems ne savent pas le faire, en
 * survol pour celui qui est choisi.
 *
 * <p>Ce que l'original n'a pas : les bulles (ce que rend chaque metal, le temps avant la prochaine
 * production, ce qu'on pose dans une case vide).
 */
public final class GolemBoxScreen extends UiContainerScreen<MachineMenu> {

    public static final int WIDTH = 452;
    public static final int HEIGHT = 254;

    private static final int DISABLED = 0xFF4D4D4D;
    /** Les croix du jar, au-dessus des trois mini golems. */
    private static final int[] TAKE_X = {108, 174, 237};
    private static final int TAKE_Y = 70;
    private static final int TAKE_SIZE = 15;
    /** Les metaux du jar, dans l'ordre de {@link GolemMetal} : fer, amethyste, titane, paladium. */
    private static final int[][] METALS = {{280, 75}, {325, 75}, {280, 105}, {325, 105}};
    private static final int METAL_W = 30;
    private static final int METAL_H = 20;
    private static final String[] METAL_NAMES = {"iron", "amethyst", "titane", "paladium"};
    private static final int[][] METAL_SIZES = {{124, 70}, {124, 70}, {122, 70}, {124, 69}};
    private static final List<String> METAL_LABELS = List.of("Fer", "Amethyste", "Titane", "Paladium");

    public GolemBoxScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/kit/golem/box" + name + ".png");
    }

    private int chosen() {
        return menu.extra(0);
    }

    private int available() {
        return menu.extra(1);
    }

    @Override
    protected void drawPanel(UiGraphics g, int mouseX, int mouseY) {
        g.texture(texture(""), 0, 0, WIDTH, HEIGHT, 1590, 874);
        for (int index = GolemBoxBlockEntity.FIRST_CROQUETTE; index < GolemBoxBlockEntity.SLOT_COUNT; index++) {
            Slot slot = menu.slots.get(index);
            boolean food = index < GolemBoxBlockEntity.FIRST_OUTPUT && !slot.hasItem();
            g.texture(texture(food ? "_slot_food" : "_slot"), slot.x - 2, slot.y - 2, 20, 20, 121, 122);
        }
        for (int golem = 0; golem < GolemBoxBlockEntity.GOLEM_SLOTS; golem++) {
            boolean enabled = menu.slots.get(golem).hasItem();
            boolean hovered = enabled && inside(mouseX, mouseY, TAKE_X[golem], TAKE_Y, TAKE_SIZE, TAKE_SIZE);
            Identifier cross = texture(hovered ? "_close_hover" : "_close");
            if (enabled) {
                g.texture(cross, TAKE_X[golem], TAKE_Y, TAKE_SIZE, TAKE_SIZE, 130, 133);
            } else {
                g.texture(cross, TAKE_X[golem], TAKE_Y, TAKE_SIZE, TAKE_SIZE, 130, 133, DISABLED);
            }
        }
        for (int metal = 0; metal < METALS.length; metal++) {
            boolean enabled = metal <= available();
            boolean lit = enabled && (metal == chosen()
                    || inside(mouseX, mouseY, METALS[metal][0], METALS[metal][1], METAL_W, METAL_H));
            Identifier image = texture("_" + METAL_NAMES[metal] + (lit ? "_hover" : ""));
            if (enabled) {
                g.texture(image, METALS[metal][0], METALS[metal][1], METAL_W, METAL_H,
                        METAL_SIZES[metal][0], METAL_SIZES[metal][1]);
            } else {
                g.texture(image, METALS[metal][0], METALS[metal][1], METAL_W, METAL_H,
                        METAL_SIZES[metal][0], METAL_SIZES[metal][1], DISABLED);
            }
        }
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x() - getLeftPos();
        double y = event.y() - getTopPos();
        if (event.button() == 0 && minecraft != null && minecraft.gameMode != null) {
            for (int golem = 0; golem < GolemBoxBlockEntity.GOLEM_SLOTS; golem++) {
                if (menu.slots.get(golem).hasItem() && inside(x, y, TAKE_X[golem], TAKE_Y, TAKE_SIZE, TAKE_SIZE)) {
                    press(GolemBoxBlockEntity.BUTTON_TAKE + golem);
                    return true;
                }
            }
            for (int metal = 0; metal < METALS.length; metal++) {
                if (metal <= available() && inside(x, y, METALS[metal][0], METALS[metal][1], METAL_W, METAL_H)) {
                    press(GolemBoxBlockEntity.BUTTON_METAL + metal);
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void press(int id) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    @Override
    protected void drawForeground(UiGraphics g, int mouseX, int mouseY) {
        int hovered = hoveredSlot(mouseX, mouseY, GolemBoxBlockEntity.FIRST_OUTPUT);
        if (hovered >= 0 && !menu.slots.get(hovered).hasItem()) {
            tip(g, mouseX, mouseY, mouseX, mouseY, 1, 1, hovered < GolemBoxBlockEntity.GOLEM_SLOTS
                    ? List.of("Mini golem", "Le tien, avec la competence Golem en boite")
                    : List.of("Croquettes", "Un mini golem en mange une a chaque production"));
        }
        for (int golem = 0; golem < GolemBoxBlockEntity.GOLEM_SLOTS; golem++) {
            if (menu.slots.get(golem).hasItem()) {
                tip(g, mouseX, mouseY, TAKE_X[golem], TAKE_Y, TAKE_SIZE, TAKE_SIZE,
                        List.of("Reprendre ce mini golem"));
            }
        }
        for (int metal = 0; metal < METALS.length; metal++) {
            String yield = GolemMetal.of(metal).yield().getCount() + " par mini golem, toutes les 8 minutes";
            tip(g, mouseX, mouseY, METALS[metal][0], METALS[metal][1], METAL_W, METAL_H, metal <= available()
                    ? List.of(METAL_LABELS.get(metal) + (metal == chosen() ? " (choisi)" : ""), yield, timer())
                    : List.of(METAL_LABELS.get(metal), yield, "Un mini golem doit savoir le faire"));
        }
    }

    /** Le temps avant la prochaine production. */
    private String timer() {
        if (available() < 0 || menu.duration() <= 0) {
            return "Aucun mini golem en boite";
        }
        int left = Math.max(0, menu.duration() - menu.work()) / 20;
        return String.format(Locale.ROOT, "Prochaine production dans %d:%02d", left / 60, left % 60);
    }
}
