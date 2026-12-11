package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.ViewScreen;
import fr.atraxterra.dohy.palamod.golem.GolemUpgrade;
import fr.atraxterra.dohy.ui.view.MenuView;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

/**
 * L'arbre de competences du golem de Paladium : celui du jar GuardianGolem 6.1.0
 * ({@code GuiGuardianGolemTree}, {@code GuiTreeItem}).
 *
 * <p>Dans le jar, l'arbre couvre l'ecran : un fond de lave de 640 x 1008 pixels d'interface qu'on
 * fait glisser a la souris derriere une fenetre (de 20,57 a 82,57 % de la largeur, de 23,61 a
 * 83,61 % de la hauteur), sous le cadre « Arbre de Competences ». Chaque competence est une case
 * de 22 pixels agrandie de 1,2 a sa place ({@code GuardianUpgradeItem.getX/getY}), allumee si le
 * golem l'a ; un trait la relie a celle dont elle depend, blanc si elle est acquise, noir sinon.
 * Les points de capacite s'affichent en bas a droite, les trois boutons du bas comme ailleurs.
 *
 * <p>Ici le plan de 1920 x 1080 du kit vaut l'ecran du jar a l'echelle 2 (un pixel d'interface du
 * jar, deux unites). Les donnees viennent de la page du kit ({@code GolemMenus.Tree}) : une carte par
 * competence, que cet ecran remplace ; l'achat, les onglets (choix, stockage) et le retour (effacement
 * arriere : l'ecran du golem) passent par elle. Ce que l'original n'a pas : la molette fait defiler,
 * et la bulle d'une competence dit ce qu'elle fait, son cout et pourquoi elle est fermee.
 */
public final class GolemTreeScreen extends UiScreen implements ViewScreen<MenuView> {

    private static final int WIDTH = 1920;
    private static final int HEIGHT = 1080;
    /** Deux unites du plan par pixel d'interface du jar. */
    private static final float S = 2.0f;
    /** L'ecran du jar a l'echelle 2, en pixels d'interface. */
    private static final float JAR_W = WIDTH / S;
    private static final float JAR_H = HEIGHT / S;
    /** La fenetre de l'arbre (le {@code glScissor} du jar). */
    private static final float VIEW_X = WIDTH * 0.2057f;
    private static final float VIEW_Y = HEIGHT * 0.2361f;
    private static final float VIEW_W = WIDTH * 0.62f;
    private static final float VIEW_H = HEIGHT * 0.60f;
    private static final int BACKGROUND_W = 640;
    private static final int BACKGROUND_H = 1008;
    /** Une case : 22 pixels agrandis de 1,2 ; l'icone de 13 en (5, 4) ; les traits partent du centre. */
    private static final float SLOT = 22 * 1.2f;
    private static final float ICON = 13 * 1.2f;
    private static final float CENTER = 13.0f;
    private static final int NAV_W = 64;
    private static final int NAV_H = 54;
    private static final int NAV_Y = Math.round(HEIGHT * 0.89f);
    private static final int DISABLED = 0xFF5A5A5A;

    private record Node(GolemUpgrade upgrade, int x, int y, String icon) {
    }

    /** {@code ModGuardianUpgrades} : la place de chaque competence et son icone. */
    private static final List<Node> NODES = List.of(
            new Node(GolemUpgrade.GOLEMANCY, 300, 300, "golemancie"),
            new Node(GolemUpgrade.UTILS, 300, 230, "utils"),
            new Node(GolemUpgrade.WAR, 250, 350, "war"),
            new Node(GolemUpgrade.FARMER, 350, 350, "farmer"),
            new Node(GolemUpgrade.INNOVATIVE, 300, 180, "innovative"),
            new Node(GolemUpgrade.GREEDY, 300, 140, "greedy"),
            new Node(GolemUpgrade.MECAGOLEM, 300, 100, "mecagolem"),
            new Node(GolemUpgrade.DISCREET, 325, 40, "discreet"),
            new Node(GolemUpgrade.INBOX, 275, 40, "inbox"),
            new Node(GolemUpgrade.STOCKAGE, 200, 100, "stockage"),
            new Node(GolemUpgrade.HOUSEWORK, 200, 40, "housework"),
            new Node(GolemUpgrade.WITHER_HUNTER, 400, 100, "witherhunter"),
            new Node(GolemUpgrade.FIGHTER, 200, 400, "fighter"),
            new Node(GolemUpgrade.BERSERKER, 200, 460, "berserker"),
            new Node(GolemUpgrade.FIGHTER2, 200, 520, "fighter2"),
            new Node(GolemUpgrade.ADVANCED_RESISTANCE, 200, 580, "advanced_resistance"),
            new Node(GolemUpgrade.SPECIALIZED_RESISTANCE, 200, 640, "specialized_resistance"),
            new Node(GolemUpgrade.CARNAGE, 150, 460, "carnage"),
            new Node(GolemUpgrade.ACCELERATION, 150, 520, "acceleration"),
            new Node(GolemUpgrade.LAST_BREATH, 150, 580, "last_breath"),
            new Node(GolemUpgrade.MAD_GOLEM, 150, 640, "mad_golem"),
            new Node(GolemUpgrade.MAGICIAN, 250, 460, "magician"),
            new Node(GolemUpgrade.DESYNCHRONIZATION, 250, 520, "desynchronization"),
            new Node(GolemUpgrade.PACIFICATION, 400, 400, "pacification"),
            new Node(GolemUpgrade.INDUSTRIAL_REGIME, 400, 460, "industrial_regime"),
            new Node(GolemUpgrade.IRON_MAKER, 400, 520, "iron_maker"),
            new Node(GolemUpgrade.AMETHYST_MAKER, 400, 580, "amethyst_maker"),
            new Node(GolemUpgrade.TITANE_MAKER, 400, 640, "titane_maker"),
            new Node(GolemUpgrade.PALADIUM_MAKER, 400, 700, "paladium_maker"),
            new Node(GolemUpgrade.SHIELD, 350, 460, "shield"));

    private MenuView view;
    private final Map<GolemUpgrade, MenuView.Card> cards = new EnumMap<>(GolemUpgrade.class);
    private int points;
    private boolean choices;
    private boolean storage;
    /** Le defilement du jar ({@code currentX}, {@code currentY}), en pixels d'interface du jar. */
    private float scrollX;
    private float scrollY = 150.0f;
    private boolean dragging;
    private long lastClick;

    public GolemTreeScreen(MenuView view) {
        super(Component.literal("Arbre de competences"), WIDTH, HEIGHT);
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
        cards.clear();
        for (MenuView.Section section : next.sections()) {
            for (MenuView.Card card : section.cards()) {
                for (GolemUpgrade upgrade : GolemUpgrade.values()) {
                    if (upgrade.label().equals(card.title())) {
                        cards.put(upgrade, card);
                    }
                }
            }
        }
        points = 0;
        for (MenuView.Stat stat : next.stats()) {
            if ("POINTS".equals(stat.label())) {
                try {
                    points = Integer.parseInt(stat.value().trim());
                } catch (NumberFormatException ignored) {
                    points = 0;
                }
            }
        }
        choices = false;
        storage = false;
        for (MenuView.Tab tab : next.tabs()) {
            choices |= "tab:golem_choices".equals(tab.action());
            storage |= "tab:golem_storage".equals(tab.action());
        }
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/kit/golem/" + name + ".png");
    }

    @Override
    protected void build() {
        clamp();
    }

    /** Les bornes du jar, pour son ecran a l'echelle 2. */
    private void clamp() {
        scrollX = Math.max(scrollX, -JAR_W * 0.2057f);
        scrollY = Math.max(scrollY, -200.0f - JAR_H * 0.2361f);
        scrollX = Math.min(scrollX, BACKGROUND_W - JAR_W + JAR_W * 0.1639f);
        scrollY = Math.min(scrollY, BACKGROUND_H - 200.0f - JAR_H + JAR_H * 0.1639f);
    }

    private boolean owned(GolemUpgrade upgrade) {
        MenuView.Card card = cards.get(upgrade);
        return card != null && card.state() == MenuView.DONE;
    }

    private boolean buyable(GolemUpgrade upgrade) {
        MenuView.Card card = cards.get(upgrade);
        return card != null && card.action().startsWith("buy:");
    }

    /** La case sous la souris (coordonnees du plan), ou {@code null}. */
    private Node hovered(double mouseX, double mouseY) {
        if (!inView(mouseX, mouseY)) {
            return null;
        }
        for (Node node : NODES) {
            float x = (node.x() - scrollX) * S;
            float y = (node.y() - scrollY) * S;
            if (mouseX >= x && mouseX < x + SLOT * S && mouseY >= y && mouseY < y + SLOT * S) {
                return node;
            }
        }
        return null;
    }

    private static boolean inView(double mouseX, double mouseY) {
        return mouseX >= VIEW_X && mouseX < VIEW_X + VIEW_W && mouseY >= VIEW_Y && mouseY < VIEW_Y + VIEW_H;
    }

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        g.scissor(Math.round(VIEW_X), Math.round(VIEW_Y), Math.round(VIEW_W), Math.round(VIEW_H));
        g.texture(texture("tree_background"), Math.round(-scrollX * S), Math.round((-200.0f - scrollY) * S),
                Math.round(BACKGROUND_W * S), Math.round(BACKGROUND_H * S), 1500, 2250);
        for (Node node : NODES) {
            GolemUpgrade parent = node.upgrade().parent();
            for (Node other : NODES) {
                if (other.upgrade() == parent) {
                    line(g, node, other, owned(node.upgrade()) ? 0xFFFFFFFF : 0xFF000000);
                }
            }
        }
        Node hover = hovered(mouseX, mouseY);
        for (Node node : NODES) {
            float x = (node.x() - scrollX) * S;
            float y = (node.y() - scrollY) * S;
            String slot = "tree_slot" + (owned(node.upgrade()) ? "" : "_off") + (node == hover ? "_hover" : "");
            g.paint().image(texture(slot), x, y, SLOT * S, SLOT * S, 0.0f, 0.0f, 156, 156, 156, 156, 0xFFFFFFFF);
            int iconSize = "war".equals(node.icon()) ? 20 : 16;
            g.paint().image(texture("icon_" + node.icon()), x + 5 * 1.2f * S, y + 4 * 1.2f * S, ICON * S, ICON * S,
                    0.0f, 0.0f, iconSize, iconSize, iconSize, iconSize, 0xFFFFFFFF);
        }
        g.endScissor();

        String total = "Points de capacite : " + points;
        float size = 16.0f;
        g.textShaded(Ui.PIXEL, total, WIDTH - g.width(Ui.PIXEL, total, size) - 6.0f, HEIGHT - 26.0f, size,
                0xFFFFFFFF, 0xFF3F3F3F, 1.0f);
        g.texture(texture("tree_frame"), 0, 0, WIDTH, HEIGHT, 1920, 1080);
        nav(g, mouseX, mouseY);
    }

    /** Un trait d'un pixel du jar entre les centres de deux cases. */
    private void line(UiGraphics g, Node from, Node to, int color) {
        float x0 = (from.x() - scrollX + CENTER) * S;
        float y0 = (from.y() - scrollY + CENTER) * S;
        float x1 = (to.x() - scrollX + CENTER) * S;
        float y1 = (to.y() - scrollY + CENTER) * S;
        Matrix3x2fStack pose = g.raw().pose();
        pose.pushMatrix();
        pose.translate(x0, y0);
        pose.rotate((float) Math.atan2(y1 - y0, x1 - x0));
        g.paint().rect(0.0f, -S / 2.0f, (float) Math.hypot(x1 - x0, y1 - y0), S, color);
        pose.popMatrix();
    }

    private record Button(String icon, int texW, int texH, int x, String action) {
    }

    private List<Button> buttons() {
        List<Button> list = new ArrayList<>();
        list.add(new Button("tree", 124, 93, WIDTH / 2 - 112, ""));
        list.add(new Button("menu", 124, 95, WIDTH / 2 - 32, "tab:golem_choices"));
        if (storage) {
            list.add(new Button("inventory", 124, 103, WIDTH / 2 + 48, "tab:golem_storage"));
        }
        return list;
    }

    private static boolean over(Button button, double mouseX, double mouseY) {
        return mouseX >= button.x() && mouseX < button.x() + NAV_W && mouseY >= NAV_Y && mouseY < NAV_Y + NAV_H;
    }

    private boolean enabled(Button button) {
        return !"tab:golem_choices".equals(button.action()) || choices;
    }

    private void nav(UiGraphics g, double mouseX, double mouseY) {
        for (Button button : buttons()) {
            boolean hover = enabled(button) && over(button, mouseX, mouseY);
            Identifier image = texture("nav_" + button.icon() + (hover ? "_hover" : ""));
            if (enabled(button)) {
                g.texture(image, button.x(), NAV_Y, NAV_W, NAV_H, button.texW(), button.texH());
            } else {
                g.texture(image, button.x(), NAV_Y, NAV_W, NAV_H, button.texW(), button.texH(), DISABLED);
            }
        }
    }

    @Override
    protected void drawForeground(UiGraphics g, double mouseX, double mouseY) {
        Node node = hovered(mouseX, mouseY);
        if (node != null) {
            g.tooltip(tooltip(node.upgrade()));
            return;
        }
        for (Button button : buttons()) {
            if (over(button, mouseX, mouseY)) {
                String title = button.action().isEmpty() ? "Arbre de competences"
                        : "tab:golem_choices".equals(button.action()) ? "Choix du golem" : "Stockage du golem";
                String hint = button.action().isEmpty() ? "Effacement arriere : l'ecran du golem"
                        : enabled(button) ? "Ouvrir" : "Aucune competence a choix pour l'instant";
                g.tooltip(List.of(Component.literal(title).withColor(0xFFFF55),
                        Component.literal(hint).withColor(0xAAAAAA)));
            }
        }
    }

    private List<Component> tooltip(GolemUpgrade upgrade) {
        List<Component> lines = new ArrayList<>();
        MenuView.Card card = cards.get(upgrade);
        lines.add(Component.literal(upgrade.label()).withColor(0xFFFF55));
        lines.add(Component.literal(upgrade.description()).withColor(0xAAAAAA));
        lines.add(Component.literal(upgrade.cost() + (upgrade.cost() > 1 ? " points" : " point"))
                .withColor(0xFFD24A));
        if (owned(upgrade)) {
            lines.add(Component.literal("Acquise").withColor(0x55FF55));
        } else if (buyable(upgrade)) {
            lines.add(Component.literal("Clic : l'acheter").withColor(0x55FF55));
        } else if (upgrade.parent() != null && !owned(upgrade.parent())) {
            lines.add(Component.literal("Il faut d'abord : " + upgrade.parent().label()).withColor(0xFF5555));
        } else if (card != null && card.lines().size() > 1) {
            lines.add(Component.literal(card.lines().get(1)).withColor(0xFF5555));
        }
        return lines;
    }

    @Override
    protected boolean backgroundClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        for (Button nav : buttons()) {
            if (over(nav, mouseX, mouseY)) {
                if (enabled(nav) && !nav.action().isEmpty()) {
                    UiScreen.click(1.0f);
                    UiClient.send(view.view(), "card", nav.action(), 0);
                }
                return true;
            }
        }
        Node node = hovered(mouseX, mouseY);
        if (node != null) {
            long now = System.currentTimeMillis();
            if (buyable(node.upgrade()) && now - lastClick > 250) {
                lastClick = now;
                UiScreen.click(1.0f);
                UiClient.send(view.view(), "card", "buy:" + node.upgrade().name(), 0);
            }
            return true;
        }
        if (inView(mouseX, mouseY)) {
            dragging = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging) {
            scrollX -= (float) (dragX / scale / S);
            scrollY -= (float) (dragY / scale / S);
            clamp();
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollAmountX, double scrollAmount) {
        if (scrollAmount != 0) {
            scrollY -= (float) scrollAmount * 30.0f;
            clamp();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollAmountX, scrollAmount);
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
