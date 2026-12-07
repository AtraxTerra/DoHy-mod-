package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.UiContainerScreen;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.palamod.golem.FoodMachineBlockEntity;
import fr.atraxterra.dohy.palamod.machine.MachineMenu;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.joml.Matrix3x2fStack;

/**
 * La machine a croquettes de Paladium : l'ecran du jar GuardianGolem 6.1.0 ({@code UIFoodMachine}).
 *
 * <p>Le mod officiel dessine dans le plan de 1920 x 1080 de Zephyr-UI : le fond de 1257 x 926, la
 * jauge de lave qui monte, le feu qui se consume, le livre de recettes, et ses cases a 61 unites
 * l'une de l'autre, quand son conteneur ({@code ContainerFoodMachine}) les range a 17 pixels
 * d'interface. Une unite du plan vaut donc 17 / 61 pixel : le fond fait 350 x 258, et chaque case du
 * menu ({@code MachineLayout.FOOD_MACHINE}) tombe sur le cadre que le fond dessine. Comme chez
 * Zephyr, l'objet d'une case prend la taille de ce cadre (50 unites, 14 pixels).
 *
 * <p>Ce que l'original n'a pas : la bulle du feu dit ce que donneront les ingredients et ce qui
 * manque (la lave, la place), celle de la jauge compte les fournees, et les cases vides disent ce
 * qu'on y pose. Le reste est celui du jar, titre compris.
 */
public final class GolemFoodScreen extends UiContainerScreen<MachineMenu> {

    /** Pixels d'interface par unite du plan de Zephyr-UI. */
    private static final float UNIT = 17.0f / 61.0f;
    public static final int WIDTH = Math.round(1257 * UNIT);
    public static final int HEIGHT = Math.round(926 * UNIT);
    /** Un objet dans le cadre de sa case : 50 unites du plan. */
    private static final float ITEM_SCALE = 50 * UNIT / 16.0f;

    private static final Identifier BACKGROUND = texture("food");
    private static final Identifier LAVA = texture("food_lava");
    private static final Identifier LAVA_BACK = texture("food_lava_back");
    private static final Identifier LAVA_FRAME = texture("food_lava_frame");
    private static final Identifier FIRE = texture("food_fire");
    private static final Identifier FIRE_EMPTY = texture("food_fire_empty");
    private static final Identifier BOOK = texture("food_book");
    private static final Identifier BOOK_HOVER = texture("food_book_hover");

    // Les noeuds de UIFoodMachine, en unites du plan, depuis le coin du fond.
    private static final float[] LAVA_BOX = {309, 328, 97, 439};
    private static final float[] LAVA_FRAME_BOX = {281, 304, 153, 485};
    private static final float[] FIRE_BOX = {715, 400, 115.5f, 142.5f};
    private static final float[] BOOK_BOX = {860, 440, 110.4f, 90};

    private static final Map<Integer, String> MEALS = Map.of(5, "En-cas", 8, "Gouter", 16, "Gros repas");
    private static final List<String> RULES = List.of("En-cas (5) : un ingredient par case",
            "Gouter (8) : deux de gouter ou de gros repas", "Gros repas (16) : un de gros repas",
            "  et un autre de gouter ou de gros repas");
    private static final Map<Integer, List<String>> HINTS = Map.of(
            FoodMachineBlockEntity.SLOT_FUEL, List.of("Lave", "Un seau de lave"),
            FoodMachineBlockEntity.SLOT_FIBERS, List.of("Fibres", "En-cas : pasteque, citrouille, canne a sucre",
                    "Gouter : verrue du Nether, pomme de terre, carotte", "Gros repas : pomme, ble"),
            FoodMachineBlockEntity.SLOT_MINERALS, List.of("Mineraux", "En-cas : pierre ou cobblestone",
                    "Gouter : gravier", "Gros repas : cobblestone moussue"),
            FoodMachineBlockEntity.SLOT_PROTEIN, List.of("Proteines", "En-cas : chair putrefiee",
                    "Gouter : boeuf, poulet, porc ou oeuf", "Gros repas : morue ou saumon"));

    public GolemFoodScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/kit/golem/" + name + ".png");
    }

    @Override
    protected void drawPanel(UiGraphics g, int mouseX, int mouseY) {
        GuiGraphicsExtractor graphics = g.raw();
        image(graphics, BACKGROUND, 0, 0, 1257, 926, 1257, 926, 0, 1);
        float lava = menu.tankGoal() <= 0 ? 0 : Math.min(1.0f, menu.tank() / (float) menu.tankGoal());
        // La jauge monte du bas : le fond, puis la lave sur sa hauteur, puis le cadre dore.
        image(graphics, LAVA_BACK, LAVA_BOX[0], LAVA_BOX[1], LAVA_BOX[2], LAVA_BOX[3], 1, 1, 0, 1);
        image(graphics, LAVA, LAVA_BOX[0], LAVA_BOX[1], LAVA_BOX[2], LAVA_BOX[3], 97, 439, 1 - lava, 1);
        image(graphics, LAVA_FRAME, LAVA_FRAME_BOX[0], LAVA_FRAME_BOX[1], LAVA_FRAME_BOX[2], LAVA_FRAME_BOX[3],
                153, 485, 0, 1);
        // Le feu plein, voile par le haut tant que la fournee cuit (fireTick / 7 dans l'original).
        image(graphics, FIRE, FIRE_BOX[0], FIRE_BOX[1], FIRE_BOX[2], FIRE_BOX[3], 77, 95, 0, 1);
        float burn = burning();
        if (burn > 0) {
            image(graphics, FIRE_EMPTY, FIRE_BOX[0], FIRE_BOX[1], FIRE_BOX[2], FIRE_BOX[3], 77, 95, 0, burn);
        }
        image(graphics, inside(mouseX, mouseY, BOOK_BOX) ? BOOK_HOVER : BOOK, BOOK_BOX[0], BOOK_BOX[1],
                BOOK_BOX[2], BOOK_BOX[3], 184, 150, 0, 1);
    }

    /** Ce que le feu voile : 1 quand la fournee part, 0 quand elle sort (et a l'arret). */
    private float burning() {
        int work = menu.work();
        int duration = menu.duration();
        return work <= 0 || duration <= 0 ? 0 : Math.max(0, Math.min(1, 1 - work / (float) duration));
    }

    /**
     * Une image dans un noeud du plan : la bande verticale {@code from}..{@code to} (de 0 en haut a 1
     * en bas), etiree sur la meme bande du noeud.
     */
    private static void image(GuiGraphicsExtractor graphics, Identifier texture, float x, float y, float width,
                              float height, int textureWidth, int textureHeight, float from, float to) {
        int top = Math.round(textureHeight * from);
        int bottom = Math.round(textureHeight * to);
        if (bottom <= top) {
            return;
        }
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x * UNIT, (y + height * top / textureHeight) * UNIT);
        pose.scale(width * UNIT / textureWidth, height * UNIT / textureHeight);
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0.0f, top, textureWidth, bottom - top,
                textureWidth, bottom - top, textureWidth, textureHeight);
        pose.popMatrix();
    }

    private static boolean inside(double mouseX, double mouseY, float[] box) {
        return mouseX >= box[0] * UNIT && mouseX < (box[0] + box[2]) * UNIT
                && mouseY >= box[1] * UNIT && mouseY < (box[1] + box[3]) * UNIT;
    }

    /** Les objets a la taille des cadres du fond, comme les fait Zephyr-UI. */
    @Override
    protected void extractSlot(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY) {
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(slot.x + 8.0f, slot.y + 8.0f);
        pose.scale(ITEM_SCALE, ITEM_SCALE);
        pose.translate(-(slot.x + 8.0f), -(slot.y + 8.0f));
        super.extractSlot(graphics, slot, mouseX, mouseY);
        pose.popMatrix();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && minecraft != null
                && inside(event.x() - getLeftPos(), event.y() - getTopPos(), BOOK_BOX)) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0f));
            minecraft.gui.setScreen(new GolemRecipeBookScreen(this));
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    protected void drawForeground(UiGraphics g, int mouseX, int mouseY) {
        int hovered = hoveredSlot(mouseX, mouseY, FoodMachineBlockEntity.SLOT_COUNT);
        if (hovered >= 0 && !menu.slots.get(hovered).hasItem() && HINTS.containsKey(hovered)) {
            tip(g, mouseX, mouseY, mouseX, mouseY, 1, 1, HINTS.get(hovered));
        }
        tip(g, mouseX, mouseY, Math.round(LAVA_FRAME_BOX[0] * UNIT), Math.round(LAVA_FRAME_BOX[1] * UNIT),
                Math.round(LAVA_FRAME_BOX[2] * UNIT), Math.round(LAVA_FRAME_BOX[3] * UNIT),
                List.of("Lave", menu.tank() / FoodMachineBlockEntity.PER_BATCH + " fournees",
                        "Un seau de lave : 40 fournees, 50 seaux au plus"));
        tip(g, mouseX, mouseY, Math.round(FIRE_BOX[0] * UNIT), Math.round(FIRE_BOX[1] * UNIT),
                Math.round(FIRE_BOX[2] * UNIT), Math.round(FIRE_BOX[3] * UNIT), status());
        tip(g, mouseX, mouseY, Math.round(BOOK_BOX[0] * UNIT), Math.round(BOOK_BOX[1] * UNIT),
                Math.round(BOOK_BOX[2] * UNIT), Math.round(BOOK_BOX[3] * UNIT), List.of("Livre de recettes"));
    }

    /** Ce que donneront les trois ingredients, ce qui l'empeche, et les recettes. */
    private List<String> status() {
        int batch = FoodMachineBlockEntity.batch(menu.slots.get(FoodMachineBlockEntity.SLOT_FIBERS).getItem(),
                menu.slots.get(FoodMachineBlockEntity.SLOT_MINERALS).getItem(),
                menu.slots.get(FoodMachineBlockEntity.SLOT_PROTEIN).getItem());
        java.util.ArrayList<String> lines = new java.util.ArrayList<>();
        if (batch == 0) {
            lines.add("Un ingredient par case");
        } else {
            lines.add(MEALS.get(batch) + " : " + batch + " croquettes");
            boolean room = false;
            for (int slot = FoodMachineBlockEntity.FIRST_OUTPUT; slot < FoodMachineBlockEntity.SLOT_COUNT; slot++) {
                room |= FoodMachineBlockEntity.fits(menu.slots.get(slot).getItem(), batch);
            }
            if (menu.tank() < FoodMachineBlockEntity.PER_BATCH) {
                lines.add("Il faut de la lave");
            } else if (!room) {
                lines.add("Sortie pleine");
            }
        }
        lines.addAll(RULES);
        return lines;
    }
}
