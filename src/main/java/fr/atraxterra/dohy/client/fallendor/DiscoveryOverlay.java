package fr.atraxterra.dohy.client.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.hud.HudKit;
import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.fallendor.Descent;
import fr.atraxterra.dohy.fallendor.Fallendor;
import fr.atraxterra.dohy.fallendor.Stratum;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.neoforged.neoforge.client.gui.GuiLayer;
import org.joml.Matrix3x2fStack;

import java.util.Locale;

/**
 * La decouverte d'une strate, celle de la V13 ({@code UIJobsMinerDiscovery}) : a l'arrivee, en haut
 * de l'ecran, « STRATE 3 » entre deux ornements de sa couleur, puis son nom en grand, lettre par
 * lettre, chacune tombant en place en passant du blanc a la couleur de la strate ; dix secondes plus
 * tard, tout remonte et s'efface. En meme temps, le balayage revele la grotte
 * ({@link CaveWorldEffects}). Le serveur dit l'arrivee ({@link Descent.Arrival}) ; passer d'une
 * strate a l'autre par un tunnel l'ouvre aussi.
 */
public final class DiscoveryOverlay implements GuiLayer {

    private static final Identifier LEFT = texture("ornament_left");
    private static final Identifier RIGHT = texture("ornament_right");
    private static final long LIFE = 10100L;
    /** La marge du haut des textes, celle de l'ecran des strates. */
    private static final float LEAD = 0.25f;

    private static volatile int pending = -1;
    private static volatile boolean forced;
    private static int shown = -1;
    private static int seen = -1;
    private static long opened;
    private static long scan;

    private boolean loggedFailure;

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/fallendor/" + name + ".png");
    }

    /** Du serveur : le joueur vient d'arriver dans une strate. */
    public static void accept(Descent.Arrival arrival) {
        pending = arrival.stratum();
        forced = true;
    }

    /** Les secondes depuis le debut du balayage, ou -1 sans balayage. */
    static double scanSeconds(long now) {
        return scan == 0L ? -1.0d : (now - scan) / 1000.0d;
    }

    /** La couleur de la strate decouverte (le balayage), blanc sans strate. */
    static int color() {
        return shown < 0 ? 0xFFFFFFFF : Stratum.of(shown).color();
    }

    /** Hors des grottes, tout s'oublie. */
    static void clear() {
        pending = -1;
        forced = false;
        shown = -1;
        seen = -1;
        scan = 0L;
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        try {
            update();
            draw(graphics);
        } catch (Throwable error) {
            if (!loggedFailure) {
                loggedFailure = true;
                DoHy.LOGGER.error("La decouverte de strate a echoue, elle est desactivee pour cette session", error);
            }
        }
    }

    private static void update() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        long now = Util.getMillis();
        if (player == null || minecraft.level == null || minecraft.level.dimension() != Fallendor.DIMENSION) {
            if (shown >= 0 || seen >= 0 || pending >= 0) {
                clear();
            }
            return;
        }
        int here = Fallendor.stratumAt(player.getX(), player.getZ());
        boolean covered = DescentOverlay.covering() || DeathOverlay.current() != null;
        // l'arrivee dite par le serveur, ou une strate gagnee a pied par un tunnel
        if (!covered && (forced || here >= 0 && here != seen)) {
            int stratum = forced && pending >= 0 ? pending : here;
            if (stratum >= 0) {
                shown = stratum;
                opened = now;
                scan = now;
            }
            forced = false;
            pending = -1;
        }
        if (here >= 0) {
            seen = here;
        }
        if (shown >= 0 && now - opened > LIFE) {
            shown = -1;
        }
        if (scan != 0L && now - scan > 3300L) {
            scan = 0L;
        }
    }

    private static void draw(GuiGraphicsExtractor graphics) {
        if (shown < 0) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Stratum stratum = Stratum.of(shown);
        long elapsed = Util.getMillis() - opened;
        float k = graphics.guiHeight() / 1080.0f;
        float center = graphics.guiWidth() / 2.0f;
        int color = 0xFF000000 | stratum.color();
        int dark = Paint.mix(color, 0xFF000000, 0.55f);
        float out = Anim.Ease.QUART_IN.apply(progress(elapsed, 9000L, 1000L));
        float keep = 1.0f - out;
        float lift = -24.0f * out;
        float in = Anim.Ease.QUART_OUT.apply(progress(elapsed, 300L, 700L));
        float alpha = in * keep;
        HudKit.unit(minecraft);
        UiGraphics ui = new UiGraphics(graphics, minecraft.font, 0, 0);

        String label = "STRATE " + (shown + 1);
        float size = 22.0f * k;
        float half = ui.width(Ui.PIXEL, label, size) / 2.0f;
        float gap = (18.0f + 22.0f * in) * k;
        if (alpha > 0.0f) {
            ui.textShaded(Ui.PIXEL, label, center - half, (182.0f + lift) * k - LEAD * size, size,
                    Paint.alpha(0xFFFFFFFF, alpha), Paint.alpha(dark, alpha), 2.0f * k);
            blit(graphics, LEFT, 39, 30, center - half - gap - 39.0f * k, (167.0f + lift) * k, 39.0f * k, 30.0f * k,
                    Paint.alpha(color, alpha));
            blit(graphics, RIGHT, 39, 30, center + half + gap, (167.0f + lift) * k, 39.0f * k, 30.0f * k,
                    Paint.alpha(color, alpha));
        }

        String title = stratum.heading().toUpperCase(Locale.ROOT);
        float big = 76.0f * k;
        float x = center - ui.width(Ui.TITLE, title, big) / 2.0f;
        Matrix3x2fStack pose = graphics.pose();
        for (int index = 0; index < title.length(); index++) {
            String letter = String.valueOf(title.charAt(index));
            float width = ui.width(Ui.TITLE, title.substring(0, index + 1), big)
                    - ui.width(Ui.TITLE, title.substring(0, index), big);
            float p = progress(elapsed, 900L + index * 70L, 700L);
            float q = Anim.Ease.QUART_IN.apply(progress(elapsed, 8800L + index * 25L, 600L));
            float shade = Math.min(1.0f, p * 2.0f) * (1.0f - q);
            if (shade > 0.0f && !letter.equals(" ")) {
                float scale = 1.35f - 0.35f * Anim.Ease.BACK_OUT.apply(p);
                float drop = -34.0f * (1.0f - Anim.Ease.QUART_OUT.apply(p)) - 30.0f * q;
                int tone = Paint.mix(0xFFFFFFFF, color, Math.clamp((p - 0.25f) / 0.75f, 0.0f, 1.0f));
                pose.pushMatrix();
                pose.translate(x + width / 2.0f, (248.0f + drop) * k);
                pose.scale(scale, scale);
                ui.textShaded(Ui.TITLE, letter, -width / 2.0f, -38.0f * k + LEAD * big, big,
                        Paint.alpha(tone, shade), Paint.alpha(dark, shade), 6.0f * k);
                pose.popMatrix();
            }
            x += width;
        }
    }

    /** Une texture blanche de {@code width} x {@code height} pixels, teintee, etiree au rectangle. */
    static void blit(GuiGraphicsExtractor graphics, Identifier texture, int width, int height, float x, float y,
                     float w, float h, int color) {
        if (w <= 0.0f || h <= 0.0f || (color >>> 24) == 0) {
            return;
        }
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(w / width, h / height);
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0.0f, 0.0f, width, height, width, height, width,
                height, color);
        pose.popMatrix();
    }

    private static float progress(long elapsed, long start, long duration) {
        return Math.clamp((elapsed - start) / (float) duration, 0.0f, 1.0f);
    }
}
