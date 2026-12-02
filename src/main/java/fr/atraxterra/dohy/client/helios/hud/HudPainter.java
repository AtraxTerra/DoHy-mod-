package fr.atraxterra.dohy.client.helios.hud;

import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

/**
 * Le pinceau des widgets ({@code HudPainter} du jar), en pixels d'interface : le jar dessine dans
 * une maquette de 1920 x 1080, deux unites par pixel d'interface a l'echelle 2 ; ses cotes sont
 * divisees par deux ici (cran des coins 2, bordures 1 et 2, ligne de texte 10).
 */
public final class HudPainter {

    /** La hauteur d'une ligne de texte (20 unites du jar). */
    public static final float LINE = 10.0f;
    /** La marge interieure d'un widget (8 unites du jar). */
    public static final float PAD = 4.0f;
    /** Le cran des coins (4 unites du jar). */
    public static final float NOTCH = 2.0f;

    private static final float TRUE_TYPE_SIZE = 7.0f;
    /** Les seize couleurs des codes « \u00A7 » du jeu, de 0 a f. */
    private static final int[] LEGACY = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00,
        0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

    private final GuiGraphicsExtractor graphics;
    private final Font font;
    private final Paint paint;
    private final UiGraphics ui;
    private final float unit;
    /** Les cotes du widget en cours, a l'echelle 1 (son contenu s'y range). */
    private float boundsWidth;
    private float boundsHeight;

    public HudPainter(GuiGraphicsExtractor graphics, float unit) {
        this.graphics = graphics;
        this.font = Minecraft.getInstance().font;
        this.unit = unit;
        this.paint = new Paint(graphics, unit);
        this.ui = new UiGraphics(graphics, font, 0, 0);
    }

    /** Le meme pinceau dans un repere agrandi de {@code scale} : les filets restent nets. */
    public HudPainter scaled(float scale) {
        return new HudPainter(graphics, unit * scale);
    }

    void bounds(float width, float height) {
        this.boundsWidth = width;
        this.boundsHeight = height;
    }

    public float boundsWidth() {
        return boundsWidth;
    }

    public float boundsHeight() {
        return boundsHeight;
    }

    public GuiGraphicsExtractor graphics() {
        return graphics;
    }

    public Paint paint() {
        return paint;
    }

    public UiGraphics ui() {
        return ui;
    }

    public Matrix3x2fStack pose() {
        return graphics.pose();
    }

    // -- Formes ---------------------------------------------------------------------------------

    /** Un rectangle aux coins crantes de {@code n} (le {@code notch} du jar) : trois rectangles. */
    public void notch(float x, float y, float width, float height, float n, int color) {
        if (width <= 0.0f || height <= 0.0f || (color >>> 24) == 0) {
            return;
        }
        if (n <= 0.0f || width <= n * 2.0f || height <= n * 2.0f) {
            paint.rect(x, y, width, height, color);
            return;
        }
        paint.rect(x + n, y, width - n * 2.0f, height, color);
        paint.rect(x, y + n, n, height - n * 2.0f, color);
        paint.rect(x + width - n, y + n, n, height - n * 2.0f, color);
    }

    /** Le cadre d'un rectangle crante, de {@code stroke} d'epaisseur ({@code frame} du jar). */
    public void frame(float x, float y, float width, float height, float n, float stroke, int color) {
        if (stroke <= 0.0f || (color >>> 24) == 0) {
            return;
        }
        paint.rect(x + n, y, width - n * 2.0f, stroke, color);
        paint.rect(x + n, y + height - stroke, width - n * 2.0f, stroke, color);
        paint.rect(x, y + n, stroke, height - n * 2.0f, color);
        paint.rect(x + width - stroke, y + n, stroke, height - n * 2.0f, color);
        if (n > 0.0f) {
            // les marches des crans
            paint.rect(x + n - stroke, y + n - stroke, stroke, stroke, color);
            paint.rect(x + width - n, y + n - stroke, stroke, stroke, color);
            paint.rect(x + n - stroke, y + height - n, stroke, stroke, color);
            paint.rect(x + width - n, y + height - n, stroke, stroke, color);
        }
    }

    /** Le fond d'un widget et sa bordure, selon son apparence ({@code panel} du jar). */
    public void panel(float x, float y, float width, float height, HudAppearance appearance, float alpha) {
        float n = appearance.notched() ? NOTCH : 0.0f;
        if (appearance.hasBackground()) {
            notch(x, y, width, height, n, appearance.background(alpha));
        }
        float stroke = appearance.borderValue().stroke();
        if (stroke > 0.0f) {
            frame(x, y, width, height, n, stroke, appearance.accent(alpha));
        }
    }

    /**
     * Un anneau de {@code from} a {@code to} (fractions d'un tour, depuis midi, dans le sens des
     * aiguilles) : des segments tournes, assez fins pour paraitre lisses a la taille d'un objet.
     */
    public void ring(float cx, float cy, float outer, float inner, float from, float to, int color) {
        float a = Math.max(0.0f, Math.min(1.0f, from));
        float b = Math.max(0.0f, Math.min(1.0f, to));
        if (b <= a || (color >>> 24) == 0) {
            return;
        }
        int segments = Math.max(6, Math.round(72 * (b - a)));
        float thickness = outer - inner;
        float middle = (outer + inner) / 2.0f;
        double step = (b - a) * Math.PI * 2.0d / segments;
        float length = (float) (middle * step) + 0.6f;
        Matrix3x2fStack pose = graphics.pose();
        for (int index = 0; index < segments; index++) {
            double angle = (a * Math.PI * 2.0d) + step * (index + 0.5d);
            pose.pushMatrix();
            pose.translate(cx, cy);
            pose.rotate((float) angle);
            paint.rect(-length / 2.0f, -outer, length, thickness, color);
            pose.popMatrix();
        }
    }

    // -- Texte ----------------------------------------------------------------------------------

    /** La largeur d'un texte dans la police de l'apparence (les codes § ne comptent pas). */
    public float width(HudStyles.Font face, String text) {
        if (text == null || text.isEmpty()) {
            return 0.0f;
        }
        return switch (face) {
            case MINECRAFT -> font.width(Component.literal(text));
            case MONTSERRAT -> ui.width(Ui.BOLD, strip(text), TRUE_TYPE_SIZE);
            case PIXEL -> ui.width(Ui.PIXEL, strip(text), TRUE_TYPE_SIZE);
        };
    }

    /**
     * Une ligne de texte posee dans une ligne de {@link #LINE} de haut, a gauche de {@code x}, au
     * centre ou a droite selon {@code align}. Les codes § de couleur du jar sont gardes.
     */
    public void text(HudStyles.Font face, String text, float x, float y, int color, boolean shadow,
                     HudStyles.Align align) {
        if (text == null || text.isEmpty() || (color >>> 24) < 4) {
            return;
        }
        float width = width(face, text);
        float left = switch (align) {
            case LEFT -> x;
            case CENTER -> x - width / 2.0f;
            case RIGHT -> x - width;
        };
        Matrix3x2fStack pose = graphics.pose();
        if (face == HudStyles.Font.MINECRAFT) {
            pose.pushMatrix();
            pose.translate(left, y + 1.0f);
            graphics.text(font, Component.literal(text), 0, 0, color, shadow);
            pose.popMatrix();
            return;
        }
        FontDescription description = face == HudStyles.Font.PIXEL ? Ui.PIXEL : Ui.BOLD;
        if (shadow) {
            colored(description, text, left + 0.6f, y + 2.1f, (color & 0xFF000000) | 0x3F3F3F);
        }
        colored(description, text, left, y + 1.5f, color);
    }

    /** Un petit texte en police pixel (les {@code PIXEL_NES 12} du jar : degres, CPS). */
    public void small(String text, float x, float y, int color, HudStyles.Align align) {
        float size = 4.5f;
        float width = ui.width(Ui.PIXEL, text, size);
        float left = switch (align) {
            case LEFT -> x;
            case CENTER -> x - width / 2.0f;
            case RIGHT -> x - width;
        };
        ui.text(Ui.PIXEL, text, left, y, size, color);
    }

    public float smallWidth(String text) {
        return ui.width(Ui.PIXEL, text, 4.5f);
    }

    /** Coupe un texte trop long et finit par « ... ». */
    public String ellipsis(HudStyles.Font face, String text, float maxWidth) {
        if (width(face, text) <= maxWidth) {
            return text;
        }
        String cut = text;
        while (cut.length() > 1 && width(face, cut + "...") > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "...";
    }

    /** Un texte TrueType qui garde les couleurs § du jar, morceau par morceau. */
    private void colored(FontDescription face, String text, float x, float y, int color) {
        if (text.indexOf('§') < 0) {
            ui.text(face, text, x, y, TRUE_TYPE_SIZE, color);
            return;
        }
        int current = color;
        float cursor = x;
        StringBuilder run = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            char c = text.charAt(index);
            if (c == '\u00A7' && index + 1 < text.length()) {
                if (!run.isEmpty()) {
                    ui.text(face, run.toString(), cursor, y, TRUE_TYPE_SIZE, current);
                    cursor += ui.width(face, run.toString(), TRUE_TYPE_SIZE);
                    run.setLength(0);
                }
                char code = Character.toLowerCase(text.charAt(++index));
                int digit = Character.digit(code, 16);
                current = code == 'r' ? color : digit < 0 ? current : (color & 0xFF000000) | LEGACY[digit];
                continue;
            }
            run.append(c);
        }
        if (!run.isEmpty()) {
            ui.text(face, run.toString(), cursor, y, TRUE_TYPE_SIZE, current);
        }
    }

    public static String strip(String text) {
        if (text == null || text.indexOf('§') < 0) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char c = text.charAt(index);
            if (c == '\u00A7' && index + 1 < text.length()) {
                index++;
                continue;
            }
            out.append(c);
        }
        return out.toString();
    }

    // -- Objets ---------------------------------------------------------------------------------

    public void item(ItemStack stack, float x, float y, float size, boolean decorations) {
        if (stack != null && !stack.isEmpty()) {
            ui.item(stack, x, y, size, decorations);
        }
    }
}
