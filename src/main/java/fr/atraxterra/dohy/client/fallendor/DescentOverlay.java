package fr.atraxterra.dohy.client.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.fallendor.Descent;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.GuiLayer;
import org.joml.Matrix3x2fStack;

/**
 * La descente de la V13 ({@code MinerTransitionRenderer}, son shader {@code transition.fsh}), a la
 * maniere du kit : l'ecran se ferme en une demi-seconde sur les couches de roche des strates qui
 * remontent a toute vitesse (on tombe), teintees de la couleur d'arrivee, de la poussiere qui file et
 * le vignettage du jar ; il se rouvre sur l'arrivee. Le saut se fait cote serveur derriere l'ecran ferme
 * ({@link Descent#CLOSE}).
 */
@EventBusSubscriber(Dist.CLIENT)
public final class DescentOverlay implements GuiLayer {

    private static final long CLOSE = Descent.CLOSE * 50L;
    private static final long FALL = 1700L;
    private static final long OPEN = 600L;
    private static final String[] BANDS = {"plaine", "pierre", "toxique", "aquatique", "volcanique"};
    private static final int[] BAND_HEIGHTS = {52, 52, 52, 52, 43};
    private static final int BAND_WIDTH = 416;
    private static final Identifier VIGNETTE = Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
            "textures/gui/fallendor/vignette.png");
    private static final int DUST = 70;

    private static volatile Descent.Transition transition;
    private static volatile long startedAt;

    private static boolean loggedFailure;

    /** Du serveur : la descente commence. */
    public static void accept(Descent.Transition next) {
        transition = next;
        startedAt = Util.getMillis();
    }

    /** Fermee, l'ecran couvre tout : rien d'autre ne se lit derriere. */
    public static boolean covering() {
        return cover(Util.getMillis() - startedAt) > 0.0f && transition != null;
    }

    private static float cover(long elapsed) {
        if (elapsed < 0L) {
            return 0.0f;
        }
        if (elapsed < CLOSE) {
            return Anim.easeInOut(elapsed / (float) CLOSE);
        }
        if (elapsed < FALL) {
            return 1.0f;
        }
        return 1.0f - Anim.easeInOut((elapsed - FALL) / (float) OPEN);
    }

    private static Identifier band(int index) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/fallendor/strata/" + BANDS[index] + ".png");
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        paint(graphics);
    }

    /**
     * Par-dessus un ecran aussi : en changeant de dimension, le jeu ouvre « Chargement du terrain... »,
     * que la descente doit couvrir.
     */
    @SubscribeEvent
    public static void onScreen(ScreenEvent.Render.Post event) {
        if (transition != null) {
            paint(event.getGuiGraphics());
        }
    }

    private static void paint(GuiGraphicsExtractor graphics) {
        try {
            draw(graphics);
        } catch (Throwable error) {
            if (!loggedFailure) {
                loggedFailure = true;
                DoHy.LOGGER.error("La descente vers les strates a echoue, elle est desactivee", error);
            }
        }
    }

    private static void draw(GuiGraphicsExtractor graphics) {
        Descent.Transition shown = transition;
        long elapsed = Util.getMillis() - startedAt;
        if (shown == null || elapsed > FALL + OPEN) {
            transition = null;
            return;
        }
        float cover = cover(elapsed);
        if (cover <= 0.0f) {
            return;
        }
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        graphics.fill(0, 0, width, height, Paint.alpha(0xFF0E0D10, cover));
        // les couches, a la largeur de l'ecran, qui remontent : on tombe de plus en plus vite
        float seconds = elapsed / 1000.0f;
        float total = 0.0f;
        for (int index = 0; index < BANDS.length; index++) {
            total += width * BAND_HEIGHTS[index] / (float) BAND_WIDTH;
        }
        float scroll = (seconds * seconds * 0.55f + seconds * 0.9f) * height;
        int tint = Paint.alpha(Paint.mix(0xFFFFFFFF, 0xFF000000 | shown.to(), 0.3f), cover);
        float y = -(scroll % total);
        while (y < height) {
            for (int index = 0; index < BANDS.length && y < height; index++) {
                float bandHeight = width * BAND_HEIGHTS[index] / (float) BAND_WIDTH;
                if (y + bandHeight > 0.0f) {
                    blit(graphics, band(index), BAND_WIDTH, BAND_HEIGHTS[index], 0.0f, y, width, bandHeight, tint);
                }
                y += bandHeight;
            }
        }
        // la profondeur : le fond s'assombrit, plus fort au milieu de la chute
        float depth = 0.35f + 0.25f * (float) Math.sin(Math.min(1.0f, elapsed / (float) FALL) * Math.PI);
        graphics.fill(0, 0, width, height, Paint.alpha(0xFF000000, depth * cover));
        // la poussiere qui file vers le haut, et quelques eclats de la couleur d'arrivee
        for (int index = 0; index < DUST; index++) {
            float x = hash(index, 1) * width;
            float speed = 0.9f + 1.4f * hash(index, 2);
            float dy = (hash(index, 3) * height - seconds * speed * height) % height;
            float py = dy < 0.0f ? dy + height : dy;
            float size = hash(index, 4) < 0.15f ? 1.5f : 1.0f;
            int color = hash(index, 5) < 0.2f ? 0xFF000000 | shown.to() : 0xFFFFFFFF;
            float twinkle = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(seconds * 6.0f + index));
            graphics.fill(Math.round(x), Math.round(py), Math.round(x + size), Math.round(py + size * 3.0f),
                    Paint.alpha(color, 0.55f * twinkle * cover));
        }
        blit(graphics, VIGNETTE, 480, 270, 0.0f, 0.0f, width, height, Paint.alpha(0xFFFFFFFF, cover));
    }

    private static float hash(int index, int salt) {
        long value = index * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
        value ^= value >>> 31;
        value *= 0xBF58476D1CE4E5B9L;
        value ^= value >>> 29;
        return (value >>> 40) / (float) (1L << 24);
    }

    /** Une texture de {@code tw} x {@code th} pixels, etiree sur {@code w} x {@code h} unites. */
    private static void blit(GuiGraphicsExtractor graphics, Identifier texture, int tw, int th, float x, float y,
                             float w, float h, int color) {
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(w / tw, h / th);
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0.0f, 0.0f, tw, th, tw, th, tw, th, color);
        pose.popMatrix();
    }
}
