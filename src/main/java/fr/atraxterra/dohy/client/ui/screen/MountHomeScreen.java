package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiElement;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.ViewScreen;
import fr.atraxterra.dohy.palamod.mount.MountHomeView;
import fr.atraxterra.dohy.palamod.mount.MountSpecies;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

/**
 * L'accueil de la monture de Paladium : l'ecran du jar Mount 6.1.0 ({@code UIMountHome}).
 *
 * <p>Sur le plan de 1920 x 1080 de Zephyr-UI, aux places du jar (en pour cent de l'ecran) : le fond
 * « MONTURE » et ses colonnes ; le nom dans son champ (14,5 %, 31,76 %) et la part d'XP dans le sien
 * (38,5 %), qu'on change au clavier (Entree pour valider) ; l'etat (la tete selon la vie, 32,5 %) ; les
 * trois hexagones niveau, XP et vie (57,8, 66,8 et 75,8 %, 5,5 % de large), remplis par le bas ; la
 * barre d'energie sous « NOURRITURE » (14,2 %, 47,96 %, 29,7 % de large) ; les competences sous
 * « STATS », une par ligne (62 %, tous les 3 %) ; les boutons rouges INVOQUER (ou DESINVOQUER),
 * NOURRIR et INVENTAIRE (77,3 %, 12,5 x 4,5 %), gris s'ils ne servent pas ; la croix (85,9 %, 13,7 %) ;
 * la monture elle-meme, a droite (72 %, 74 %).
 *
 * <p>Les donnees viennent du serveur ({@link MountHomeView}). Ce que l'original n'a pas : les bulles
 * (fiche de la monture, valeurs exactes) ; NOURRIR donne une croquette, et remplit d'un clic droit,
 * au lieu de l'ecran de nourriture du jar (les croquettes viennent du sac, comme sur Berskar).
 */
public final class MountHomeScreen extends UiScreen implements ViewScreen<MountHomeView> {

    private static final int WIDTH = 1920;
    private static final int HEIGHT = 1080;
    private static final float HEXA_W = WIDTH * 0.055f;
    private static final float HEXA_H = HEXA_W * 1.228f;
    private static final float HEXA_Y = HEIGHT * 0.3175925f;
    private static final float[] HEXA_X = {WIDTH * 0.578125f, WIDTH * 0.668125f, WIDTH * 0.758125f};
    private static final String[] HEXA = {"lvl", "xp", "hp"};
    private static final float BAR_X = WIDTH * 0.1421875f;
    private static final float BAR_Y = HEIGHT * 0.4796296f;
    private static final float BAR_W = WIDTH * 0.296875f;
    private static final float BAR_H = HEIGHT * 0.04166f;
    private static final float BUTTON_Y = HEIGHT * 0.77314f;
    private static final float BUTTON_W = WIDTH * 0.125f;
    private static final float BUTTON_H = HEIGHT * 0.045f;
    private static final float[] BUTTON_X = {WIDTH * 0.1421875f, WIDTH * 0.2821875f, WIDTH * 0.4221875f};
    private static final float CLOSE_X = WIDTH * 0.859375f;
    private static final float CLOSE_Y = HEIGHT * 0.137037f;
    private static final float CLOSE_W = WIDTH * 0.0234f;
    private static final float CLOSE_H = HEIGHT * 0.0416f;
    private static final float STATE_X = WIDTH * 0.325f;
    private static final float STATE_Y = HEIGHT * 0.335f;
    private static final float STATE_SIZE = WIDTH * 0.02f;
    private static final float SKILL_Y = HEIGHT * 0.62f;
    private static final float SKILL_STEP = HEIGHT * 0.03f;
    /** La monture : ses pieds en (72 %, 74 %), un bloc vaut 5,5 % de la hauteur. */
    private static final float MODEL_X = WIDTH * 0.72f;
    private static final float MODEL_Y = HEIGHT * 0.74f;
    private static final float MODEL_SCALE = HEIGHT * 0.055f;

    private MountHomeView view;
    private Field name;
    private Field shared;
    private LivingEntity model;
    private String modelSpecies = "";

    public MountHomeScreen(MountHomeView view) {
        super(Component.literal("Monture"), WIDTH, HEIGHT);
        this.view = view;
    }

    @Override
    public Identifier viewId() {
        return MountHomeView.ID;
    }

    @Override
    public void accept(MountHomeView next) {
        view = next;
        if (name != null && !name.focused()) {
            name.value = next.name();
        }
        if (shared != null && !shared.focused()) {
            shared.value = String.valueOf(next.shared());
        }
    }

    private static Identifier texture(String path) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/kit/mount/" + path + ".png");
    }

    @Override
    protected void build() {
        name = add(new Field(Math.round(WIDTH * 0.1354f), Math.round(HEIGHT * 0.31759f), Math.round(WIDTH * 0.159375f),
                Math.round(HEIGHT * 0.075925f), 16, false, value -> UiClient.send(MountHomeView.ID, "name", value, 0)));
        name.value = view.name();
        shared = add(new Field(Math.round(WIDTH * 0.3754f), Math.round(HEIGHT * 0.31759f),
                Math.round(WIDTH * 0.159375f), Math.round(HEIGHT * 0.075925f), 3, true,
                value -> UiClient.send(MountHomeView.ID, "xp", "", parse(value))));
        shared.value = String.valueOf(view.shared());
    }

    private static int parse(String value) {
        try {
            return Math.clamp(Integer.parseInt(value.strip()), 0, 100);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private boolean enabled(int button) {
        return switch (button) {
            case 0 -> view.summoned() || view.summonable();
            case 1 -> view.food() < view.maxFood() && view.croquettes() > 0;
            default -> view.summoned();
        };
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        g.texture(texture("home"), 0, 0, WIDTH, HEIGHT, 1920, 1080);

        // L'etat : la tete selon la vie.
        int state = view.hpPercent() > 75 ? 100 : view.hpPercent() > 50 ? 75 : view.hpPercent() > 25 ? 50 : 25;
        g.paint().image(texture("health_" + state), STATE_X, STATE_Y, STATE_SIZE, STATE_SIZE, 0.0f, 0.0f, 10, 10, 10,
                10, 0xFFFFFFFF);

        // Les hexagones : niveau, XP et vie, remplis par le bas.
        int[] values = {view.level(), view.xpPercent(), view.hpPercent()};
        int[] fills = {Math.min(100, view.level()), view.xpPercent(), view.hpPercent()};
        for (int index = 0; index < 3; index++) {
            float x = HEXA_X[index];
            g.paint().image(texture("hexa_" + HEXA[index] + "_empty"), x, HEXA_Y, HEXA_W, HEXA_H, 0.0f, 0.0f, 157, 193,
                    157, 193, 0xFFFFFFFF);
            float part = Math.clamp(fills[index] / 100.0f, 0.0f, 1.0f);
            if (part > 0) {
                float cut = HEXA_H * (1.0f - part);
                g.paint().image(texture("hexa_" + HEXA[index] + "_fill"), x, HEXA_Y + cut, HEXA_W, HEXA_H - cut, 0.0f,
                        193.0f * (1.0f - part), 157, Math.max(1, Math.round(193 * part)), 157, 193, 0xFFFFFFFF);
            }
            String text = index == 0 ? String.valueOf(values[index]) : values[index] + "%";
            float size = 26.0f;
            g.textShaded(Ui.BOLD, text, x + (HEXA_W - g.width(Ui.BOLD, text, size)) / 2.0f,
                    HEXA_Y + HEXA_H * 0.53f - size / 2.0f, size, 0xFFFFFFFF, 0xFF1A1A1A, 1.5f);
        }

        // L'energie.
        g.paint().rect(BAR_X, BAR_Y, BAR_W, BAR_H, 0xB3323232);
        float energy = view.maxFood() <= 0 ? 0.0f : Math.clamp(view.food() / (float) view.maxFood(), 0.0f, 1.0f);
        if (energy > 0) {
            g.paint().rect(BAR_X, BAR_Y, BAR_W * energy, BAR_H, 0xFF974B19);
            g.paint().rect(BAR_X, BAR_Y, BAR_W * energy, BAR_H / 2.0f, 0x22FFFFFF);
        }
        String food = view.food() + " / " + view.maxFood();
        float foodSize = 22.0f;
        g.textShaded(Ui.BOLD, food, BAR_X + (BAR_W - g.width(Ui.BOLD, food, foodSize)) / 2.0f,
                BAR_Y + (BAR_H - foodSize) / 2.0f, foodSize, 0xFFFFFFFF, 0xFF1A1A1A, 1.5f);

        // Les competences de l'espece.
        float y = SKILL_Y;
        for (MountHomeView.Skill skill : view.skills()) {
            g.paint().image(texture("item"), WIDTH * 0.149f, y, WIDTH * 0.01f, WIDTH * 0.01f, 0.0f, 0.0f, 161, 161, 161,
                    161, 0xFFFFFFFF);
            g.text(Ui.BODY, g.fit(Ui.BODY, skill.title() + " : " + skill.description(), 20.0f, WIDTH * 0.30f),
                    WIDTH * 0.1725f, y + 1.0f, 20.0f, 0xFFFFFFFF);
            y += SKILL_STEP;
        }

        // Les boutons du jar.
        String[] labels = {view.summoned() ? "DESINVOQUER" : "INVOQUER", "NOURRIR", "INVENTAIRE"};
        for (int index = 0; index < 3; index++) {
            button(g, BUTTON_X[index], labels[index], enabled(index),
                    inside(mouseX, mouseY, BUTTON_X[index], BUTTON_Y, BUTTON_W, BUTTON_H));
        }
        boolean overClose = inside(mouseX, mouseY, CLOSE_X, CLOSE_Y, CLOSE_W, CLOSE_H);
        g.paint().image(texture(overClose ? "close_hover" : "close"), CLOSE_X, CLOSE_Y, CLOSE_W, CLOSE_H, 0.0f, 0.0f,
                45, 45, 45, 45, 0xFFFFFFFF);
    }

    /** Un bouton rouge de Paladium-UI ({@code MountCallToActionNode}) : gris s'il ne sert pas. */
    private static void button(UiGraphics g, float x, String label, boolean enabled, boolean hovered) {
        int top = !enabled ? 0xFFB4B4B4 : hovered ? 0xFFFF847B : 0xFFEF3926;
        int bottom = !enabled ? 0xFF5B5B5B : hovered ? 0xFFDD2B1D : 0xFF92130C;
        g.paint().rect(x, BUTTON_Y, BUTTON_W, BUTTON_H, enabled ? 0xFFEF3926 : 0xFFA7A7A7);
        g.paint().gradient(x + 2.0f, BUTTON_Y + 2.0f, BUTTON_W - 4.0f, BUTTON_H - 4.0f, top, bottom);
        float size = 24.0f;
        g.textShaded(Ui.PIXEL, label, x + (BUTTON_W - g.width(Ui.PIXEL, label, size)) / 2.0f,
                BUTTON_Y + (BUTTON_H - size) / 2.0f, size, enabled ? 0xFFFFFFFF : 0xFFEFEFEF, 0xFF000000, 2.0f);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        LivingEntity entity = model();
        if (entity != null) {
            // La boite de la monture en coordonnees de l'ecran, ses pieds en (72 %, 74 %).
            float centerX = originX + MODEL_X * scale;
            float feet = originY + MODEL_Y * scale;
            float size = MODEL_SCALE * scale;
            int half = Math.round(size * 2.0f);
            int top = Math.round(feet - size * 3.5f);
            int bottom = Math.round(feet);
            float middleY = (top + bottom) / 2.0f;
            InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, Math.round(centerX) - half, top,
                    Math.round(centerX) + half, bottom, Math.round(size), 0.0625f, centerX - 40.0f, middleY, entity);
        }
    }

    /** Un exemplaire de l'espece pour le portrait, cree une fois. */
    private LivingEntity model() {
        if (minecraft == null || minecraft.level == null) {
            return null;
        }
        if (model == null || !modelSpecies.equals(view.species())) {
            modelSpecies = view.species();
            MountSpecies species = MountSpecies.byId(view.species());
            model = species.entityType().create(minecraft.level, EntitySpawnReason.LOAD);
            if (model != null) {
                // Jamais ajoutee au monde : un numero a elle, que le rendu demande (aucune entite du jeu
                // n'en a de negatif).
                model.setId(-7000 - species.ordinal());
            }
        }
        return model;
    }

    @Override
    protected void drawForeground(UiGraphics g, double mouseX, double mouseY) {
        List<Component> lines = new ArrayList<>();
        String[] titles = {"Niveau", "Experience", "Vie"};
        String[] hints = {view.level() + " / 100", view.xpPercent() + " % vers le niveau suivant",
                view.hpPercent() + " %"};
        for (int index = 0; index < 3; index++) {
            if (inside(mouseX, mouseY, HEXA_X[index], HEXA_Y, HEXA_W, HEXA_H)) {
                lines.add(Component.literal(titles[index]).withColor(0xFFFF55));
                lines.add(Component.literal(hints[index]).withColor(0xAAAAAA));
            }
        }
        if (inside(mouseX, mouseY, BAR_X, BAR_Y, BAR_W, BAR_H)) {
            lines.add(Component.literal("Energie").withColor(0xFFFF55));
            lines.add(Component.literal("Un point par bloc parcouru").withColor(0xAAAAAA));
            lines.add(Component.literal(view.croquettes() + " croquette(s) sur toi").withColor(0xAAAAAA));
        }
        String[] tips = {view.summoned() ? "La renvoyer" : view.summonable() ? "Reste immobile trois secondes"
                : "Niveau 10 requis", "Clic : une croquette · clic droit : remplir",
                view.summoned() ? "Son sac et sa corne" : "Invoque-la d'abord"};
        String[] names = {view.summoned() ? "Desinvoquer" : "Invoquer", "Nourrir", "Inventaire"};
        for (int index = 0; index < 3; index++) {
            if (inside(mouseX, mouseY, BUTTON_X[index], BUTTON_Y, BUTTON_W, BUTTON_H)) {
                lines.add(Component.literal(names[index]).withColor(0xFFFF55));
                lines.add(Component.literal(tips[index]).withColor(0xAAAAAA));
            }
        }
        if (inside(mouseX, mouseY, MODEL_X - MODEL_SCALE * 2, MODEL_Y - MODEL_SCALE * 3.5f, MODEL_SCALE * 4,
                MODEL_SCALE * 3.5f) || inside(mouseX, mouseY, STATE_X, STATE_Y, STATE_SIZE, STATE_SIZE)) {
            for (int index = 0; index < view.sheet().size(); index++) {
                lines.add(Component.literal(view.sheet().get(index)).withColor(index == 0 ? 0xFFFF55 : 0xAAAAAA));
            }
        }
        if (name.contains(mouseX, mouseY) && !name.focused()) {
            lines.add(Component.literal("Nom de la monture").withColor(0xFFFF55));
            lines.add(Component.literal("4 a 16 caracteres, Entree pour valider").withColor(0xAAAAAA));
        }
        if (shared.contains(mouseX, mouseY) && !shared.focused()) {
            lines.add(Component.literal("XP partagee").withColor(0xFFFF55));
            lines.add(Component.literal("Part de tes orbes qui va a la monture, 0 a 100 %, Entree pour valider")
                    .withColor(0xAAAAAA));
        }
        if (!lines.isEmpty()) {
            g.tooltip(lines);
        }
    }

    @Override
    protected boolean backgroundClicked(double mouseX, double mouseY, int button) {
        if (inside(mouseX, mouseY, CLOSE_X, CLOSE_Y, CLOSE_W, CLOSE_H)) {
            onClose();
            return true;
        }
        String[] verbs = {"summon", "feed", "inventory"};
        for (int index = 0; index < 3; index++) {
            if (inside(mouseX, mouseY, BUTTON_X[index], BUTTON_Y, BUTTON_W, BUTTON_H)) {
                if (enabled(index) && (button == 0 || index == 1 && button == 1)) {
                    UiScreen.click(1.0f);
                    UiClient.send(MountHomeView.ID, verbs[index], "", index == 1 && button == 1 ? 1 : 0);
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Un champ du jar ({@code TextFieldNode}) sur l'image de champ ; Entree envoie la valeur. */
    private static final class Field extends UiElement {
        private final int maxLength;
        private final boolean digits;
        private final Consumer<String> submit;
        private String value = "";

        Field(int x, int y, int width, int height, int maxLength, boolean digits, Consumer<String> submit) {
            super(x, y, width, height);
            this.maxLength = maxLength;
            this.digits = digits;
            this.submit = submit;
        }

        @Override
        public void render(UiGraphics g, double mouseX, double mouseY) {
            if (focused()) {
                g.paint().image(texture("field_focused"), x - 2.0f, y - 2.0f, width + 4.0f, height + 4.0f, 0.0f, 0.0f,
                        312, 88, 312, 88, 0xFFFFFFFF);
            } else {
                g.paint().image(texture("field"), x, y, width, height, 0.0f, 0.0f, 307, 83, 307, 83, 0xFFFFFFFF);
            }
            float size = 26.0f;
            String shown = value + (digits ? " %" : "");
            g.text(Ui.BODY, shown, x + 0.06f * width, y + (height - size) / 2.0f, size, 0xFFFFFFFF);
            if (focused() && (System.currentTimeMillis() / 500) % 2 == 0) {
                float caret = x + 0.06f * width + g.width(Ui.BODY, value, size) + 1.0f;
                g.rect(Math.round(caret), Math.round(y + height * 0.25f), 2, Math.round(height * 0.5f), 0xFFFFFFFF);
            }
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            return contains(mouseX, mouseY);
        }

        @Override
        public boolean focusable() {
            return true;
        }

        @Override
        public boolean keyPressed(int key, int modifiers) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !value.isEmpty()) {
                value = value.substring(0, value.length() - 1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                submit.accept(value);
                UiScreen.click(1.0f);
                return true;
            }
            return false;
        }

        @Override
        public boolean charTyped(String text) {
            for (char character : text.toCharArray()) {
                if ((!digits || Character.isDigit(character)) && value.length() < maxLength) {
                    value += character;
                }
            }
            return true;
        }
    }
}
