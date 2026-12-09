package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.UiContainerScreen;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.palamod.golem.GolemMainMenu;
import fr.atraxterra.dohy.palamod.golem.GuardianGolem;
import fr.atraxterra.dohy.palamod.golem.PalaGolem;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * L'ecran du golem de Paladium : celui du jar GuardianGolem 6.1.0 ({@code GuiContainerGolem}).
 *
 * <p>422 x 227 pixels d'interface, le fond illustre etire dessus (titre « Golem » compris). Le golem
 * dans son cadre (pieds en 113, 173, a l'echelle 27, tourne comme dans le jar), sa barre de niveau
 * (verte, rouge et orange au niveau 40) sous son cadre a chaines, « Niveau n (xp/suivant) » dessus,
 * ses degats et sa vie a cote de l'epee et du coeur ; la case de la liste blanche et celle du
 * renommeur ; l'inventaire du joueur ; les trois boutons du bas ({@link GolemNav}).
 *
 * <p>Les cases du golem se remplissent comme on presente l'objet au golem : un clic avec une liste
 * blanche tenue a la souris en copie les noms ({@link GolemMainMenu#BUTTON_WHITELIST}), un clic avec
 * une etiquette renommee lui donne son nom ({@link GolemMainMenu#BUTTON_RENAME}). Les trois cases des
 * cosmetiques sont fermees : Berskar n'a pas les cosmetiques du golem.
 *
 * <p>Ce que l'original n'a pas : les bulles (proprietaire, chargement, nourriture, noms de la liste
 * blanche, nom du golem, vie en cours, degats exacts).
 */
public final class GolemMainScreen extends UiContainerScreen<GolemMainMenu> {

    public static final int WIDTH = 422;
    public static final int HEIGHT = 227;

    private static final int BAR_X = 151;
    private static final int BAR_Y = 65;
    private static final int BAR_W = 200;
    private static final int BAR_H = 20;
    /** Le jar coupe la barre a 157 + 1,9 pixel par pour cent. */
    private static final int BAR_START = 6;
    private static final int BAR_SPAN = 190;

    private static final int WHITELIST_X = 224;
    private static final int RENAME_X = 171;
    private static final int GOLEM_SLOTS_Y = 106;
    private static final int[] COSMETICS_X = {71, 104, 137};
    private static final int COSMETICS_Y = 201;
    private static final List<String> COSMETICS = List.of("Chapeau", "Apparence", "Particules");

    /** Le cadre du golem : pieds en 173 a l'echelle 27, comme {@code drawEntityOnScreen(113, 173, 27)}. */
    private static final int MODEL_X0 = 80;
    private static final int MODEL_Y0 = 89;
    private static final int MODEL_X1 = 146;
    private static final int MODEL_Y1 = 179;
    private static final int MODEL_SCALE = 27;

    private final GolemNav nav = new GolemNav(220);
    private final ItemStack whitelistIcon = new ItemStack(PalaGolem.WHITELIST.get());
    private final ItemStack nameTag = new ItemStack(Items.NAME_TAG);

    public GolemMainScreen(GolemMainMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        topPos = Math.max(0, (height - HEIGHT - GolemNav.OVERHANG) / 2);
        nav.place(HEIGHT, height, topPos);
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/kit/golem/" + name + ".png");
    }

    private int level() {
        return menu.value(GolemMainMenu.LEVEL);
    }

    private boolean maxLevel() {
        return level() >= GuardianGolem.MAX_LEVEL;
    }

    @Override
    protected void drawPanel(UiGraphics g, int mouseX, int mouseY) {
        g.texture(texture("main"), 0, 0, WIDTH, HEIGHT, 1590, 874);

        // La barre de niveau : la partie remplie de l'image, puis son cadre.
        int next = menu.value(GolemMainMenu.NEXT_XP);
        float done = maxLevel() ? 1.0f : next <= 0 ? 0.0f
                : Math.min(1.0f, menu.value(GolemMainMenu.SUB_XP) / (float) next);
        int shown = Math.min(BAR_W, BAR_START + Math.round(BAR_SPAN * done));
        g.raw().blit(RenderPipelines.GUI_TEXTURED, texture(maxLevel() ? "progress_full" : "progress"), BAR_X, BAR_Y,
                0.0f, 0.0f, shown, BAR_H, Math.round(697.0f * shown / BAR_W), 51, 697, 51);
        g.texture(texture("progress_frame"), BAR_X, BAR_Y - 15, 197, 40, 735, 143);

        // Les cases du golem : la liste blanche s'il en a une, l'etiquette s'il a un nom.
        if (!menu.whitelist().isEmpty()) {
            g.item(whitelistIcon, WHITELIST_X, GOLEM_SLOTS_Y, 16, false);
        }
        if (!menu.golemName().isEmpty()) {
            g.item(nameTag, RENAME_X, GOLEM_SLOTS_Y, 16, false);
        }
        for (int x : COSMETICS_X) {
            g.rect(x - 1, COSMETICS_Y - 1, 18, 18, 0xB0000000);
        }
        nav.update(menu.flag(GolemMainMenu.FLAG_STORAGE), menu.flag(GolemMainMenu.FLAG_CHOICES),
                menu.value(GolemMainMenu.POINTS));
        nav.draw(g, mouseX, mouseY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        Entity entity = minecraft.level == null ? null : minecraft.level.getEntity(menu.golemId());
        if (entity instanceof LivingEntity golem) {
            // Tourne comme dans le jar : un regard fixe, 27 pixels a gauche du centre.
            float centerX = leftPos + (MODEL_X0 + MODEL_X1) / 2.0f;
            float centerY = topPos + (MODEL_Y0 + MODEL_Y1) / 2.0f;
            InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, leftPos + MODEL_X0, topPos + MODEL_Y0,
                    leftPos + MODEL_X1, topPos + MODEL_Y1, MODEL_SCALE, 0.0625f, centerX - 27.0f, centerY, golem);
        }
    }

    @Override
    protected void drawForeground(UiGraphics g, int mouseX, int mouseY) {
        String level = maxLevel() ? "Niveau " + level() + " (Niveau max)" : "Niveau " + level() + " ("
                + menu.value(GolemMainMenu.SUB_XP) + "/" + menu.value(GolemMainMenu.NEXT_XP) + ")";
        centered(g, level, WIDTH / 10 * 6, 71);
        centered(g, String.valueOf(menu.value(GolemMainMenu.DAMAGE_HUNDREDTHS) / 100), 273, 110);
        centered(g, String.valueOf(menu.value(GolemMainMenu.HEALTH)), 320, 110);

        tip(g, mouseX, mouseY, MODEL_X0, MODEL_Y0, MODEL_X1 - MODEL_X0, MODEL_Y1 - MODEL_Y0, portrait());
        tip(g, mouseX, mouseY, 254, 104, 38, 18, List.of("Degats", String.format(Locale.ROOT, "%.2f par coup",
                menu.value(GolemMainMenu.DAMAGE_HUNDREDTHS) / 100.0f)));
        tip(g, mouseX, mouseY, 300, 104, 38, 18, List.of("Vie", menu.value(GolemMainMenu.HEALTH) + " / "
                + menu.value(GolemMainMenu.MAX_HEALTH)));
        tip(g, mouseX, mouseY, WHITELIST_X - 1, GOLEM_SLOTS_Y - 1, 18, 18, whitelistLines());
        tip(g, mouseX, mouseY, RENAME_X - 1, GOLEM_SLOTS_Y - 1, 18, 18, List.of("Renommer le golem",
                menu.golemName().isEmpty() ? "Sans nom" : "Nom : " + menu.golemName(),
                "Clique avec une etiquette renommee : le golem prend son nom"));
        for (int index = 0; index < COSMETICS_X.length; index++) {
            tip(g, mouseX, mouseY, COSMETICS_X[index] - 1, COSMETICS_Y - 1, 18, 18,
                    List.of("Cosmetique : " + COSMETICS.get(index), "Pas sur Berskar"));
        }
        nav.tooltips(g, mouseX, mouseY);
    }

    private List<String> portrait() {
        List<String> lines = new ArrayList<>();
        lines.add(menu.golemName().isEmpty() ? "Golem gardien" : menu.golemName());
        lines.add("Proprietaire : " + menu.owner());
        lines.add("Points de competence : " + menu.value(GolemMainMenu.POINTS));
        if (menu.flag(GolemMainMenu.FLAG_LOADING)) {
            lines.add("En chargement");
        }
        lines.add("Nourris-le de lingots ou de blocs (accroupi : la pile)");
        return lines;
    }

    private List<String> whitelistLines() {
        List<String> lines = new ArrayList<>();
        lines.add("Liste blanche");
        lines.add(menu.whitelist().isEmpty() ? "Personne : le golem attaque tout intrus"
                : "Epargne : " + String.join(", ", menu.whitelist()));
        lines.add("Clique avec une liste blanche : le golem copie ses noms");
        return lines;
    }

    private void centered(UiGraphics g, String text, int x, int y) {
        g.raw().text(font, Component.literal(text), x - font.width(text) / 2, y, 0xFFFFFFFF, true);
    }

    /** La case de 18 pixels autour d'un objet pose en {@code x, y}. */
    private static boolean overSlot(double mouseX, double mouseY, int x, int y) {
        return mouseX >= x - 1 && mouseX < x + 17 && mouseY >= y - 1 && mouseY < y + 17;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x() - leftPos;
        double y = event.y() - topPos;
        if (event.button() == 0 && minecraft != null && minecraft.gameMode != null) {
            int button = nav.pressed(x, y);
            if (button >= 0) {
                GolemNav.press(minecraft, menu.containerId, button);
                return true;
            }
            ItemStack carried = menu.getCarried();
            if (overSlot(x, y, WHITELIST_X, GOLEM_SLOTS_Y) && carried.is(PalaGolem.WHITELIST.get())) {
                GolemNav.press(minecraft, menu.containerId, GolemMainMenu.BUTTON_WHITELIST);
                return true;
            }
            if (overSlot(x, y, RENAME_X, GOLEM_SLOTS_Y) && carried.is(Items.NAME_TAG)) {
                GolemNav.press(minecraft, menu.containerId, GolemMainMenu.BUTTON_RENAME);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Un clic sur une case du golem ou un bouton du bas n'est pas un lancer d'objet. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        return super.hasClickedOutside(mouseX, mouseY, left, top) && !nav.inside(mouseX - left, mouseY - top);
    }
}
