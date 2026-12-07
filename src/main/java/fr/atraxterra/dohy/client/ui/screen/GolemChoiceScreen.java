package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.ViewScreen;
import fr.atraxterra.dohy.palamod.golem.GolemChoice;
import fr.atraxterra.dohy.ui.view.MenuView;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

/**
 * Le menu des choix du golem de Paladium : celui du jar GuardianGolem 6.1.0 ({@code GuiChoice},
 * {@code GuiChoiceButton}).
 *
 * <p>Dans le jar, il couvre l'ecran : le fond « Menu Choix » a deux, trois ou quatre cartes selon la
 * categorie, ses cartes en pourcentages de l'ecran (deux : 24,5 et 51,66 % ; trois : 20,3, 40,41 et
 * 56,25 % ; quatre : en carre, 26 et 51,66 % sur 31 et 53 %), le texte de chaque option en blanc dans
 * sa carte (a 15 pixels du coin, coupe a 80 % de la largeur), l'option choisie dans sa carte claire ;
 * les categories en plaques a droite (81,5 %, une tous les 8,4 % de la hauteur), la choisie claire ;
 * les cartes d'une categorie dont la competence manque, assombries ; les trois boutons du bas.
 *
 * <p>Ici le plan de 1920 x 1080 du kit vaut l'ecran du jar. Les donnees viennent de la page du kit
 * ({@code GolemMenus.Choices}), une section par categorie : cet ecran en remplace le dessin, et le
 * choix, les onglets et le retour (effacement arriere : l'ecran du golem) passent par elle. Ce que
 * l'original n'a pas : les bulles (l'option, choisie ou non, la competence qui manque).
 */
public final class GolemChoiceScreen extends UiScreen implements ViewScreen<MenuView> {

    private static final int WIDTH = 1920;
    private static final int HEIGHT = 1080;
    private static final int LOCKED = 0xFF333333;
    /** Deux unites du plan par pixel d'interface du jar. */
    private static final float JAR = 2.0f;
    /** Les plaques des categories. */
    private static final float PLATE_X = WIDTH * 0.815f;
    private static final float PLATE_Y = HEIGHT * 0.23f;
    private static final float PLATE_STEP = HEIGHT * 0.084f;
    private static final float PLATE_W = WIDTH * 0.125f;
    private static final float PLATE_H = HEIGHT * 0.07f;
    /** Les boutons du bas : {@code width / 2 - 40}, {@code / 2}, {@code / 2 + 40} ; {@code height / 100 * 95}. */
    private static final int NAV_W = 64;
    private static final int NAV_H = 54;
    private static final int NAV_Y = 950;

    /** Une option : sa carte dans le plan, et son image. */
    private record Slot(float x, float y, float width, float height, String image, int texWidth, int texHeight) {
    }

    private record Option(String label, int state, String action, List<String> tooltip) {
    }

    private MenuView view;
    private final Map<GolemChoice, List<Option>> options = new EnumMap<>(GolemChoice.class);
    private boolean storage;
    private GolemChoice selected;

    public GolemChoiceScreen(MenuView view) {
        super(Component.literal("Menu choix"), WIDTH, HEIGHT);
        read(view);
    }

    @Override
    public Identifier viewId() {
        return view.view();
    }

    @Override
    public void accept(MenuView next) {
        read(next);
    }

    private void read(MenuView next) {
        view = next;
        options.clear();
        for (MenuView.Section section : next.sections()) {
            for (GolemChoice choice : GolemChoice.values()) {
                if (choice.label().toUpperCase(Locale.ROOT).equals(section.title())) {
                    List<Option> list = new ArrayList<>();
                    int index = 1;
                    for (MenuView.Card card : section.cards()) {
                        int bar = card.action().indexOf('|');
                        list.add(new Option(choice.option(index), card.state(),
                                bar < 0 ? card.action() : card.action().substring(0, bar), card.tooltip()));
                        index++;
                    }
                    options.put(choice, list);
                }
            }
        }
        storage = false;
        for (MenuView.Tab tab : next.tabs()) {
            storage |= "tab:golem_storage".equals(tab.action());
        }
        if (selected == null) {
            // La premiere categorie ouverte, sinon la premiere : le jar ouvre sur la premiere.
            for (GolemChoice choice : GolemChoice.values()) {
                if (selected == null && open(choice)) {
                    selected = choice;
                }
            }
            if (selected == null) {
                selected = GolemChoice.values()[0];
            }
        }
    }

    private boolean open(GolemChoice choice) {
        List<Option> list = options.get(choice);
        return list != null && !list.isEmpty() && list.get(0).state() != MenuView.DISABLED;
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/kit/golem/" + name + ".png");
    }

    /** Les cartes de la disposition a {@code count} options, en pourcentages de l'ecran du jar. */
    private static List<Slot> slots(int count) {
        float width = WIDTH * 0.1932f;
        float height = HEIGHT * 0.39f;
        float top = HEIGHT * 0.36f;
        return switch (count) {
            case 2 -> List.of(new Slot(WIDTH * 0.245f, top, width, height, "choice_2_1", 370, 423),
                    new Slot(WIDTH * 0.5166f, top, width, height, "choice_2_2", 369, 423));
            case 3 -> List.of(new Slot(WIDTH * 0.203f, top, width, height, "choice_3_1", 370, 423),
                    new Slot(WIDTH * 0.4041f, top, WIDTH * 0.1541f, height, "choice_3_2", 294, 424),
                    new Slot(WIDTH * 0.5625f, top, width, height, "choice_3_3", 370, 423));
            default -> {
                float small = HEIGHT * 0.21f;
                yield List.of(new Slot(WIDTH * 0.26f, HEIGHT * 0.31f, width, small, "choice_4_1", 370, 223),
                        new Slot(WIDTH * 0.5166f, HEIGHT * 0.31f, width, small, "choice_4_2", 371, 229),
                        new Slot(WIDTH * 0.26f, HEIGHT * 0.53f, width, small, "choice_4_3", 370, 225),
                        new Slot(WIDTH * 0.5166f, HEIGHT * 0.53f, width, small, "choice_4_4", 370, 229));
            }
        };
    }

    @Override
    protected void build() {
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private int hoveredOption(double mouseX, double mouseY) {
        List<Slot> slots = slots(selected.options());
        for (int index = 0; index < slots.size(); index++) {
            Slot slot = slots.get(index);
            if (inside(mouseX, mouseY, slot.x(), slot.y(), slot.width(), slot.height())) {
                return index;
            }
        }
        return -1;
    }

    private GolemChoice hoveredPlate(double mouseX, double mouseY) {
        GolemChoice[] all = GolemChoice.values();
        for (int index = 0; index < all.length; index++) {
            if (inside(mouseX, mouseY, PLATE_X, PLATE_Y + PLATE_STEP * index, PLATE_W, PLATE_H)) {
                return all[index];
            }
        }
        return null;
    }

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        g.texture(texture("choice_" + selected.options()), 0, 0, WIDTH, HEIGHT, 1920, 1080);
        List<Slot> slots = slots(selected.options());
        List<Option> list = options.getOrDefault(selected, List.of());
        boolean unlocked = open(selected);
        int hover = hoveredOption(mouseX, mouseY);
        for (int index = 0; index < slots.size(); index++) {
            Slot slot = slots.get(index);
            Option option = index < list.size() ? list.get(index) : null;
            boolean lit = unlocked && (index == hover || option != null && option.state() == MenuView.DONE);
            g.paint().image(texture(slot.image() + (lit ? "_hover" : "")), slot.x(), slot.y(), slot.width(),
                    slot.height(), 0.0f, 0.0f, slot.texWidth(), slot.texHeight(), slot.texWidth(), slot.texHeight(),
                    unlocked ? 0xFFFFFFFF : LOCKED);
            // Le texte du jar : la police du jeu, blanche, a 15 pixels du coin, coupee a 80 % de la carte.
            float y = slot.y() + 15 * JAR;
            for (FormattedText line : font.getSplitter().splitLines(selected.option(index + 1),
                    Math.round(slot.width() * 0.8f / JAR), Style.EMPTY)) {
                jarText(g, line.getString(), slot.x() + 15 * JAR, y, unlocked ? 0xFFFFFFFF : 0xFF8A8A8A);
                y += font.lineHeight * JAR;
            }
        }
        GolemChoice plate = hoveredPlate(mouseX, mouseY);
        GolemChoice[] all = GolemChoice.values();
        for (int index = 0; index < all.length; index++) {
            GolemChoice choice = all[index];
            float y = PLATE_Y + PLATE_STEP * index;
            boolean lit = choice == selected || choice == plate;
            g.paint().image(texture(lit ? "choice_slot_hover" : "choice_slot"), PLATE_X, y, PLATE_W, PLATE_H, 0.0f,
                    0.0f, 239, 77, 239, 77, 0xFFFFFFFF);
            String label = choice.label();
            jarText(g, label, PLATE_X + (PLATE_W - font.width(label) * JAR) / 2.0f,
                    y + (PLATE_H - font.lineHeight * JAR) / 2.0f + JAR, open(choice) ? 0xFFFFFFFF : 0xFF9A9A9A);
        }
        for (Button button : buttons()) {
            boolean hovered = inside(mouseX, mouseY, button.x(), NAV_Y, NAV_W, NAV_H);
            g.texture(texture("nav_" + button.icon() + (hovered ? "_hover" : "")), button.x(), NAV_Y, NAV_W, NAV_H,
                    button.texW(), button.texH());
        }
    }

    /** Un texte a la police du jeu, a la taille du jar (un pixel du jar, deux unites), ombre comprise. */
    private void jarText(UiGraphics g, String text, float x, float y, int color) {
        Matrix3x2fStack pose = g.raw().pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(JAR, JAR);
        g.raw().text(font, Component.literal(text), 0, 0, color, true);
        pose.popMatrix();
    }

    private record Button(String icon, int texW, int texH, int x, String action) {
    }

    private List<Button> buttons() {
        List<Button> list = new ArrayList<>();
        list.add(new Button("tree", 124, 93, WIDTH / 2 - 80, "tab:golem_tree"));
        list.add(new Button("menu", 124, 95, WIDTH / 2, ""));
        if (storage) {
            list.add(new Button("inventory", 124, 103, WIDTH / 2 + 80, "tab:golem_storage"));
        }
        return list;
    }

    @Override
    protected void drawForeground(UiGraphics g, double mouseX, double mouseY) {
        int hover = hoveredOption(mouseX, mouseY);
        List<Option> list = options.getOrDefault(selected, List.of());
        if (hover >= 0 && hover < list.size()) {
            Option option = list.get(hover);
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(selected.label() + " : option " + (hover + 1)).withColor(0xFFFF55));
            lines.add(Component.literal(option.label()).withColor(0xFFFFFF));
            String state = option.state() == MenuView.DONE ? "Choisi" : option.state() == MenuView.DISABLED
                    ? "Il faut la competence " + selected.gate().label() : "Clic : choisir";
            lines.add(Component.literal(state).withColor(option.state() == MenuView.DISABLED ? 0xFF5555 : 0x55FF55));
            g.tooltip(lines);
            return;
        }
        GolemChoice plate = hoveredPlate(mouseX, mouseY);
        if (plate != null) {
            g.tooltip(List.of(Component.literal(plate.label()).withColor(0xFFFF55),
                    Component.literal(open(plate) ? plate.options() + " options" : "Il faut la competence "
                            + plate.gate().label()).withColor(open(plate) ? 0xAAAAAA : 0xFF5555)));
            return;
        }
        for (Button button : buttons()) {
            if (inside(mouseX, mouseY, button.x(), NAV_Y, NAV_W, NAV_H)) {
                String title = "tab:golem_tree".equals(button.action()) ? "Arbre de competences"
                        : button.action().isEmpty() ? "Menu des choix" : "Stockage du golem";
                String hint = button.action().isEmpty() ? "Effacement arriere : l'ecran du golem" : "Ouvrir";
                g.tooltip(List.of(Component.literal(title).withColor(0xFFFF55),
                        Component.literal(hint).withColor(0xAAAAAA)));
            }
        }
    }

    @Override
    protected boolean backgroundClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        for (Button nav : buttons()) {
            if (inside(mouseX, mouseY, nav.x(), NAV_Y, NAV_W, NAV_H)) {
                if (!nav.action().isEmpty()) {
                    UiScreen.click(1.0f);
                    UiClient.send(view.view(), "card", nav.action(), 0);
                }
                return true;
            }
        }
        GolemChoice plate = hoveredPlate(mouseX, mouseY);
        if (plate != null) {
            if (plate != selected) {
                selected = plate;
                UiScreen.click(1.0f);
            }
            return true;
        }
        int hover = hoveredOption(mouseX, mouseY);
        List<Option> list = options.getOrDefault(selected, List.of());
        if (hover >= 0 && hover < list.size()) {
            Option option = list.get(hover);
            if (!option.action().isEmpty()) {
                UiScreen.click(1.0f);
                UiClient.send(view.view(), "card", option.action(), 0);
            }
            return true;
        }
        return false;
    }

    /** L'effacement arriere ramene a l'ecran du golem, comme dans les pages du kit. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_BACKSPACE) {
            UiClient.send(view.view(), "back", "", 0);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
