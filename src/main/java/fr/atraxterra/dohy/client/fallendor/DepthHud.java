package fr.atraxterra.dohy.client.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.hud.HudKit;
import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.fallendor.Fallendor;
import fr.atraxterra.dohy.fallendor.Stratum;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.neoforged.neoforge.client.gui.GuiLayer;

/**
 * La jauge de profondeur de la V13 ({@code UIJobsMinerDepth}) : a droite de l'ecran, de « SURFACE »
 * a « BEDROCK », cinquante points, ceux de la strate ou l'on est a sa couleur, un trait de couleur
 * entre deux strates ; un losange marque ou l'on est, sa profondeur (« Y -134 ») et sa strate a
 * cote. Quand on change de strate, le losange glisse en grossissant et les textes s'effacent le
 * temps du trajet. Elle n'est la que dans une caverne des grottes, ni pendant la descente ni a la
 * mort.
 */
public final class DepthHud implements GuiLayer {

    private static final Identifier ARROW = texture("depth_arrow");
    private static final Identifier DIAMOND = texture("diamond");
    private static final Identifier RING = texture("diamond_ring");
    private static final int SHADE = 0xFF737D96;
    /** Les points de la jauge, par strate : 54 sur le nombre de strates, comme la V13. */
    private static final int PER = 54 / Stratum.COUNT;
    private static final float LEAD = 0.25f;

    private double cursor = -1.0d;
    private double from;
    private int stratum = -1;
    private long changed;
    private long last;
    private boolean loggedFailure;

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/fallendor/" + name + ".png");
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        try {
            draw(graphics, deltaTracker);
        } catch (Throwable error) {
            if (!loggedFailure) {
                loggedFailure = true;
                DoHy.LOGGER.error("La jauge de profondeur a echoue, elle est desactivee pour cette session", error);
            }
        }
    }

    private void draw(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        long now = Util.getMillis();
        float frame = last == 0L ? 0.0f : Math.min(0.25f, (now - last) / 1000.0f);
        last = now;
        if (player == null || minecraft.level == null || minecraft.level.dimension() != Fallendor.DIMENSION
                || minecraft.gui.hud.isHidden() || DescentOverlay.covering() || DeathOverlay.current() != null) {
            return;
        }
        int here = Fallendor.stratumAt(player.getX(), player.getZ());
        if (here < 0) {
            return;
        }
        if (here != stratum) {
            changed = stratum < 0 ? 0L : now;
            from = cursor;
            stratum = here;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(true);
        double y = Mth.lerp(partial, player.yo, player.getY());
        int top = Fallendor.caveTop(here);
        double span = Math.max(1, top - Fallendor.caveBottom(here));
        double local = Math.clamp((top - y) / span, 0.0d, 1.0d);
        double target = (here + local) / Stratum.COUNT;
        long elapsed = now - changed;
        float travel = progress(elapsed, 0L, 600L);
        if (cursor < 0.0d) {
            cursor = target;
        } else if (travel < 1.0f) {
            cursor = from + (target - from) * Anim.Ease.QUAD_IN_OUT.apply(travel);
        } else {
            // le losange suit le joueur, a 0,3 de l'ecart par image a 60 images par seconde
            cursor += (target - cursor) * (1.0d - Math.pow(0.7d, frame * 60.0d));
        }
        float hide = elapsed < 600L ? travel : 1.0f - progress(elapsed, 600L, 400L);
        float grow = elapsed < 600L ? 1.0f + 0.6f * travel
                : 1.0f + 0.6f * (1.0f - Anim.Ease.BACK_OUT.apply(progress(elapsed, 600L, 400L)));
        float shown = 1.0f - hide;
        int depth = (int) Math.round(here * span + local * span);

        HudKit.unit(minecraft);
        UiGraphics ui = new UiGraphics(graphics, minecraft.font, 0, 0);
        Paint paint = new Paint(graphics, HudKit.unit(minecraft));
        float k = graphics.guiHeight() / 1080.0f;
        // la jauge tient a 80 pixels du bord droit, son milieu un peu sous celui de l'ecran
        float right = graphics.guiWidth();
        float middle = graphics.guiHeight() / 2.0f;
        int color = 0xFF000000 | Stratum.of(here).color();
        int dots = Stratum.COUNT * PER;
        float gauge = x(right, 1840.0f, k);
        float firstY = dotY(middle, 0, k);
        float lastY = dotY(middle, dots - 1, k);
        float at = firstY + 3.0f * k + (float) cursor * (lastY - firstY);

        float label = 12.0f * k;
        ui.textShaded(Ui.WIDE, "SURFACE", gauge - ui.width(Ui.WIDE, "SURFACE", label) / 2.0f,
                firstY - 12.0f * k - label + LEAD * label, label, 0xFFFFFFFF, SHADE, k);
        ui.textShaded(Ui.WIDE, "BEDROCK", gauge - ui.width(Ui.WIDE, "BEDROCK", label) / 2.0f,
                lastY + 18.0f * k + LEAD * label, label, 0xFFFFFFFF, SHADE, k);
        for (int index = 0; index < dots; index++) {
            int band = index / PER;
            paint.rect(x(right, 1837.0f, k), dotY(middle, index, k), 6.0f * k, 6.0f * k,
                    band == here ? color : Paint.alpha(0xFFFFFFFF, 0.35f));
        }
        for (int band = 1; band < Stratum.COUNT; band++) {
            paint.rect(x(right, 1831.0f, k), dotY(middle, band * PER, k) - 4.0f * k, 18.0f * k, 3.0f * k,
                    0xFF000000 | Stratum.of(band).color());
        }

        float textRight = x(right, 1791.0f - 8.0f * hide, k);
        if (shown > 0.0f) {
            String deep = "Y -" + depth;
            float big = 24.0f * k;
            ui.textShaded(Ui.TITLE, deep, textRight - ui.width(Ui.TITLE, deep, big), at - 23.0f * k + LEAD * big, big,
                    Paint.alpha(0xFFFFFFFF, shown), Paint.alpha(SHADE, shown), 3.0f * k);
            String name = "Strate " + Stratum.of(here).label();
            float small = 13.0f * k;
            ui.textShaded(Ui.PIXEL, name, textRight - ui.width(Ui.PIXEL, name, small), at + 18.0f * k + LEAD * small,
                    small, Paint.alpha(color, shown), Paint.alpha(Paint.mix(color, 0xFF000000, 0.45f), shown), k);
        }
        DiscoveryOverlay.blit(graphics, ARROW, 24, 36, x(right, 1799.0f, k), at - 9.0f * k, 12.0f * k, 18.0f * k,
                color);

        double phase = (now % 1800L) / 1800.0d;
        float breath = (float) (1.0d + 0.06d * Math.sin(now / 420.0d));
        float outer = 18.0f * grow * breath * k;
        float inner = 8.65f * grow * breath * k;
        float pulse = outer * (1.0f + 0.7f * Anim.Ease.QUART_OUT.apply((float) phase));
        shape(graphics, RING, gauge, at, pulse, pulse, Paint.alpha(color, (float) (0.55d * (1.0d - phase))));
        shape(graphics, DIAMOND, gauge, at, outer, outer, Paint.alpha(color, 0.22f));
        DiscoveryOverlay.blit(graphics, DIAMOND, 64, 64, gauge - outer * 0.8f, at - outer * 0.92f, outer * 1.6f,
                outer * 1.1f, Paint.alpha(0xFFFFFFFF, 0.12f));
        shape(graphics, RING, gauge, at, outer, outer, Paint.alpha(0xFFFFFFFF, 0.55f));
        shape(graphics, DIAMOND, gauge, at, inner, inner, color);
        shape(graphics, DIAMOND, gauge, at, inner * 0.42f, inner * 0.42f, Paint.alpha(0xFFFFFFFF, 0.85f));
    }

    /** Un losange (ou son anneau) centre, de rayons {@code rx} et {@code ry}. */
    private static void shape(GuiGraphicsExtractor graphics, Identifier texture, float cx, float cy, float rx, float ry,
                              int color) {
        DiscoveryOverlay.blit(graphics, texture, 64, 64, cx - rx, cy - ry, rx * 2.0f, ry * 2.0f, color);
    }

    /** Une abscisse de la V13 (1920 de large), comptee depuis le bord droit. */
    private static float x(float right, float x, float k) {
        return right - (1920.0f - x) * k;
    }

    /** Un point de la jauge : 11 pixels de pas a partir de 330,5, le milieu de l'ecran a 540. */
    private static float dotY(float middle, int index, float k) {
        return middle + (330.5f + index * 11.0f - 540.0f) * k;
    }

    private static float progress(long elapsed, long start, long duration) {
        return Math.clamp((elapsed - start) / (float) duration, 0.0f, 1.0f);
    }
}
