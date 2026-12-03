package fr.atraxterra.dohy.client.guide;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.guide.ariane.ArianeNet;
import fr.atraxterra.dohy.guide.ariane.ArianeStep;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

/**
 * Un dialogue d'Arty ({@code UIArianeDialog} d'Ariane) : la boite du jar et son etiquette
 * « ARTY », Arty a droite avec le visage de la page, son texte qui s'ecrit lettre a lettre,
 * « APPUIE SUR UNE TOUCHE » et la fleche en bas a droite, ou les deux choix de la derniere page
 * (rouge, puis gris) ; en haut a droite, « PASSER LE DIDACTICIEL >> ».
 *
 * <p>Une touche ou un clic acheve le texte, puis passe a la page suivante ; apres la derniere, le
 * dialogue se ferme et le serveur l'apprend. Echap le ferme sans repondre ({@code /didacticiel}
 * le rouvre). Les places sont celles du jar, en pour cent de l'ecran.
 */
public class ArianeDialogScreen extends UiScreen {

    private static final int W = 480;
    private static final int H = 270;
    /** La boite (17,4 % ; 58,7 % ; 65,2 % x 30,8 % de l'ecran) et son image (1 252 x 342). */
    private static final float BOX_X = 83.6f;
    private static final float BOX_Y = 158.6f;
    private static final float BOX_W = 312.8f;
    private static final float BOX_H = 85.4f;
    /** Arty (65,2 % ; 41,6 %), le corps a la taille du jar, son image de 568 x 512 calee a droite. */
    private static final float MASCOT_W = 143.7f;
    private static final float MASCOT_H = 129.6f;
    private static final float MASCOT_X = 441.9f - MASCOT_W;
    private static final float MASCOT_Y = 112.2f;
    /** Le texte (20 % ; 67 %, sur 40 % de large) et ses lignes (3,5 %). */
    private static final float TEXT_X = 96.0f;
    private static final float TEXT_Y = 180.9f;
    private static final float TEXT_W = 192.0f;
    private static final float TEXT_SIZE = 7.0f;
    private static final float LINE = 9.45f;
    /** Le bas a droite (62 % ; 85,5 %), la fleche (63 % ; 84,75 %, 1,5 % de cote). */
    private static final float HINT_RIGHT = 297.6f;
    private static final float HINT_Y = 230.0f;
    private static final float ARROW_X = 302.4f;
    private static final float ARROW_Y = 228.8f;
    private static final float ARROW = 7.2f;
    /** Les choix : leur bas (84,75 %, 3,24 % de haut), le second finit a 64 %. */
    private static final float OPTION_Y = 228.8f;
    private static final float OPTION_H = 8.75f;
    private static final float OPTION_RIGHT = 307.2f;
    private static final float OPTION_MIN_W = 16.75f;
    /** « PASSER LE DIDACTICIEL >> » (82 % ; 3 %). */
    private static final float SKIP_X = 393.6f;
    private static final float SKIP_Y = 8.1f;
    private static final String SKIP_TEXT = "PASSER LE DIDACTICIEL >>";
    /** Lettres ecrites par seconde. */
    private static final double TYPE_SPEED = 55.0d;

    private static final Identifier BOX = Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
            "textures/gui/ariane/dialog.png");
    private static final Identifier ARROW_TEXTURE = Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
            "textures/gui/ariane/skip.png");

    private final ArianeNet.Dialog dialog;
    private int page;
    private double pageStart = Anim.now();
    /** La page dont le texte est acheve d'un coup (touche ou clic avant la fin). */
    private int revealed = -1;
    private boolean answered;

    public ArianeDialogScreen(ArianeNet.Dialog dialog) {
        super(Component.literal("Arty"), W, H);
        this.dialog = dialog;
    }

    @Override
    protected void build() {
    }

    private ArianeStep.Page current() {
        return dialog.pages().get(Math.min(page, dialog.pages().size() - 1));
    }

    private boolean lastPage() {
        return page >= dialog.pages().size() - 1;
    }

    /** Les lettres de la page deja ecrites. */
    private int typed() {
        String text = current().text();
        if (revealed == page) {
            return text.length();
        }
        return (int) Math.min(text.length(), (Anim.now() - pageStart) * TYPE_SPEED);
    }

    private boolean typing() {
        return typed() < current().text().length();
    }

    private boolean choosing() {
        return lastPage() && !dialog.options().isEmpty() && !typing();
    }

    /** Le monde reste visible, a peine assombri : Arty parle par-dessus. */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (minecraft.level == null) {
            super.extractBackground(graphics, mouseX, mouseY, partialTick);
        } else {
            graphics.fill(0, 0, width, height, 0x38000000);
        }
    }

    // -- Le dessin -------------------------------------------------------------------------------

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        p.image(BOX, BOX_X, BOX_Y, BOX_W, BOX_H, 0.0f, 0.0f, 1252, 342, 1252, 342, 0xFFFFFFFF);
        // Arty respire un peu
        float breath = (float) Math.sin(Anim.now() * 2.2d) * 0.8f;
        p.image(current().expression().texture(), MASCOT_X, MASCOT_Y + breath, MASCOT_W, MASCOT_H - breath, 0.0f,
                0.0f, 568, 512, 568, 512, 0xFFFFFFFF);

        String text = current().text().substring(0, typed());
        List<String> lines = g.wrap(Ui.BOLD, text, TEXT_SIZE, TEXT_W);
        for (int index = 0; index < lines.size(); index++) {
            g.text(Ui.BOLD, lines.get(index), TEXT_X, TEXT_Y + LINE * index, TEXT_SIZE, 0xFFFFFFFF);
        }

        if (choosing()) {
            options(g, mouseX, mouseY);
        } else if (!typing()) {
            g.right(Ui.PIXEL, "APPUIE SUR UNE TOUCHE", HINT_RIGHT, HINT_Y, 5.0f, 0xFFFFFFFF);
            float nudge = (float) Math.sin(Anim.now() * 6.0d) * 0.8f;
            p.image(ARROW_TEXTURE, ARROW_X + nudge, ARROW_Y, ARROW, ARROW, 0.0f, 0.0f, 35, 35, 35, 35, 0xFFFFFFFF);
        }

        if (dialog.canSkip()) {
            boolean over = overSkip(mouseX, mouseY);
            g.text(Ui.PIXEL, SKIP_TEXT, SKIP_X, SKIP_Y, 5.0f, over ? Ui.Theme.YELLOW : 0xFFFFFFFF);
            if (over) {
                p.rect(SKIP_X, SKIP_Y + 6.5f, g.width(Ui.PIXEL, SKIP_TEXT, 5.0f), 0.6f, Ui.Theme.YELLOW);
            }
        }
    }

    /**
     * Les places des choix, celles du jar : le second (gris) finit a 64 % de l'ecran, le premier
     * (rouge) a sa gauche ; chacun a la largeur de son texte. {@code x, largeur} de l'un puis de l'autre.
     */
    private float[] places() {
        float second = Math.max(OPTION_MIN_W, UiGraphics.measure(font, Ui.PIXEL,
                dialog.options().get(1).toUpperCase(Locale.ROOT), 5.0f) + 4.8f);
        float first = Math.max(OPTION_MIN_W, UiGraphics.measure(font, Ui.PIXEL,
                dialog.options().get(0).toUpperCase(Locale.ROOT), 5.0f) + 4.8f);
        float secondX = OPTION_RIGHT - second;
        return new float[] {secondX - 2.4f - first, first, secondX, second};
    }

    private void options(UiGraphics g, double mouseX, double mouseY) {
        if (dialog.options().size() < 2) {
            return;
        }
        Paint p = g.paint();
        float[] places = places();
        for (int index = 0; index < 2; index++) {
            float x = places[index * 2];
            float w = places[index * 2 + 1];
            boolean over = inside(mouseX, mouseY, x, OPTION_Y, w, OPTION_H);
            int face = index == 0 ? 0xFFEF3926 : 0xFF323232;
            p.rect(x, OPTION_Y, w, OPTION_H, over ? Paint.mix(face, 0xFFFFFFFF, 0.2f) : face);
            g.centered(Ui.PIXEL, dialog.options().get(index).toUpperCase(Locale.ROOT), x + w / 2.0f,
                    OPTION_Y + 2.0f, 5.0f, 0xFFFFFFFF);
        }
    }

    private boolean overSkip(double mouseX, double mouseY) {
        return dialog.canSkip() && inside(mouseX, mouseY, SKIP_X - 2.0f, SKIP_Y - 2.0f, 92.0f, 10.0f);
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float w, float h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    // -- Les entrees -----------------------------------------------------------------------------

    /** Acheve le texte, sinon passe a la page suivante, sinon ferme le dialogue (lu). */
    private void advance() {
        if (typing()) {
            revealed = page;
            return;
        }
        if (choosing()) {
            return;
        }
        UiScreen.click(1.6f);
        if (!lastPage()) {
            page++;
            pageStart = Anim.now();
            return;
        }
        answer(ArianeNet.READ);
    }

    private void answer(int choice) {
        if (answered) {
            return;
        }
        answered = true;
        if (minecraft.getConnection() != null) {
            ClientPacketDistributor.sendToServer(new ArianeNet.Reply(dialog.step(), choice));
        }
        onClose();
    }

    @Override
    protected boolean backgroundClicked(double mouseX, double mouseY, int button) {
        if (overSkip(mouseX, mouseY)) {
            UiScreen.click(1.0f);
            answer(ArianeNet.SKIP);
            return true;
        }
        if (choosing() && dialog.options().size() >= 2) {
            float[] places = places();
            for (int index = 0; index < 2; index++) {
                if (inside(mouseX, mouseY, places[index * 2], OPTION_Y, places[index * 2 + 1], OPTION_H)) {
                    UiScreen.click(index == 0 ? 1.4f : 0.9f);
                    answer(index);
                    return true;
                }
            }
            return true;
        }
        advance();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            return super.keyPressed(event);
        }
        if (choosing()) {
            return true;
        }
        advance();
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return true;
    }
}
