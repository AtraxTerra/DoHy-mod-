package fr.atraxterra.dohy.client.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.fallendor.DoHyFallendor;
import fr.atraxterra.dohy.fallendor.Fallendor;
import fr.atraxterra.dohy.fallendor.PassageCollapse;
import fr.atraxterra.dohy.fallendor.Stratum;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.GuiLayer;
import org.joml.Matrix3x2fStack;

/**
 * Le mur qui s'effondre, cote client ({@code MinerPassageRenderer}, {@code JobsMinerClientPassageListener}
 * et {@code UIJobsMinerPassage} de la V13) : la camera tremble de plus en plus pendant la charge, se
 * resserre un peu, puis secoue fort quand le mur cede ; « STRATE DEBLOQUEE » et le nom de la strate
 * s'affichent alors, sur une lueur de sa couleur. Devant un mur qu'on peut casser, « CLIC GAUCHE » sous
 * le viseur. Les fissures et les eclats sont des particules du serveur ({@link PassageCollapse}).
 */
@EventBusSubscriber(Dist.CLIENT)
public final class PassageEffects {

    /** La charge (24 ticks), puis la banniere : 3,6 secondes, son fondu sur les 600 dernieres. */
    private static final long CHARGE = PassageCollapse.CHARGE * 50L;
    private static final long BANNER = 3600L;
    private static final long FADE = 600L;
    private static final long POP = 450L;
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
            "textures/gui/fallendor/glow.png");
    private static final Identifier DIAMOND = Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
            "textures/gui/fallendor/diamond.png");

    private static volatile PassageCollapse.Strike strike;
    private static volatile long strikeAt;

    private PassageEffects() {
    }

    /** Du serveur : le mur vient d'etre frappe. */
    public static void accept(PassageCollapse.Strike next) {
        strike = next;
        strikeAt = Util.getMillis();
    }

    /** Les millisecondes depuis la frappe, ou -1 sans frappe en cours (ni banniere). */
    private static long elapsed() {
        if (strike == null) {
            return -1L;
        }
        long elapsed = Util.getMillis() - strikeAt;
        if (elapsed > CHARGE + BANNER) {
            strike = null;
            return -1L;
        }
        return elapsed;
    }

    /** Les millisecondes depuis la frappe, ou -1 : la lueur, l'eclair et l'onde ({@link CaveWorldEffects}). */
    static long strikeElapsed() {
        return elapsed();
    }

    /** La couleur de la strate qui s'ouvre. */
    static int strikeColor() {
        PassageCollapse.Strike current = strike;
        return current == null ? 0xFFFFFFFF : current.color();
    }

    /** Le tremblement : il monte pendant la charge, culmine quand le mur cede, puis s'eteint. */
    private static float shake(long elapsed) {
        if (elapsed < 0L) {
            return 0.0f;
        }
        if (elapsed < CHARGE) {
            float charge = elapsed / (float) CHARGE;
            return 0.15f + 0.5f * charge * charge;
        }
        return 1.6f * (float) Math.exp(-(elapsed - CHARGE) / 380.0d);
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float shake = shake(elapsed());
        if (shake < 0.01f) {
            return;
        }
        double t = Util.getMillis() / 50.0d + event.getPartialTick();
        float yaw = (float) (Math.sin(t * 6.1d) * 0.6d + Math.sin(t * 9.7d + 1.3d) * 0.4d);
        float pitch = (float) (Math.sin(t * 7.3d + 0.7d) * 0.6d + Math.sin(t * 11.3d + 2.1d) * 0.4d);
        float roll = (float) (Math.sin(t * 5.3d + 2.9d) * 0.7d + Math.sin(t * 8.7d) * 0.3d);
        event.setYaw(event.getYaw() + yaw * shake * 1.2f);
        event.setPitch(event.getPitch() + pitch * shake * 0.9f);
        event.setRoll(event.getRoll() + roll * shake * 1.1f);
    }

    /** Le champ de vision se resserre pendant la charge, et s'ouvre d'un coup quand le mur cede. */
    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        long elapsed = elapsed();
        if (elapsed < 0L) {
            return;
        }
        float factor = elapsed < CHARGE ? 1.0f - 0.04f * elapsed / CHARGE
                : 1.0f + 0.08f * (float) Math.exp(-(elapsed - CHARGE) / 250.0d);
        event.setFOV(event.getFOV() * factor);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        strike = null;
    }

    /** « STRATE DEBLOQUEE » et le nom de la strate, sur une lueur de sa couleur. */
    public static final class Banner implements GuiLayer {
        private boolean loggedFailure;

        @Override
        public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
            try {
                draw(graphics);
            } catch (Throwable error) {
                if (!loggedFailure) {
                    loggedFailure = true;
                    DoHy.LOGGER.error("La banniere du mur effondre a echoue, elle est desactivee", error);
                }
            }
        }

        private void draw(GuiGraphicsExtractor graphics) {
            PassageCollapse.Strike shown = strike;
            long t = elapsed() - CHARGE;
            Minecraft minecraft = Minecraft.getInstance();
            if (shown == null || t < 0L || minecraft.gui.hud.isHidden()) {
                return;
            }
            float pop = Anim.Ease.BACK_OUT.apply(Math.min(1.0f, t / (float) POP));
            float alpha = 1.0f - Anim.Ease.QUAD_IN.apply(Math.max(0.0f, Math.min(1.0f, (t - (BANNER - FADE))
                    / (float) FADE)));
            if (alpha <= 0.01f) {
                return;
            }
            // la mise en page de la V13, sur un ecran de 1080 de haut
            float scale = graphics.guiHeight() / 1080.0f;
            UiGraphics ui = new UiGraphics(graphics, minecraft.font, 0, 0);
            int color = 0xFF000000 | shown.color();
            String name = shown.name().toUpperCase(java.util.Locale.ROOT);
            float nameSize = 72.0f * scale;
            float labelSize = 24.0f * scale;
            float width = ui.width(Ui.TITLE, name, nameSize);
            Matrix3x2fStack pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(graphics.guiWidth() / 2.0f, graphics.guiHeight() * 300.0f / 1080.0f);
            pose.scale(Math.max(0.01f, pop), Math.max(0.01f, pop));
            shape(graphics, GLOW, 128, -width * 0.9f, -170.0f * scale, width * 1.8f, 340.0f * scale,
                    Paint.alpha(color, 0.55f * alpha));
            String label = "STRATE DEBLOQUEE";
            ui.textShaded(Ui.PIXEL, label, -ui.width(Ui.PIXEL, label, labelSize) / 2.0f,
                    -46.0f * scale - labelSize / 2.0f, labelSize, Paint.alpha(0xFFFFFFFF, alpha),
                    Paint.alpha(0xFF000000, 0.6f * alpha), labelSize / 12.0f);
            int shade = Paint.mix(color, 0xFF000000, 0.55f);
            ui.textShaded(Ui.TITLE, name, -width / 2.0f, 12.0f * scale - nameSize / 2.0f, nameSize,
                    Paint.alpha(color, alpha), Paint.alpha(shade, alpha), 6.0f * scale);
            float side = 28.0f * scale;
            float y = 12.0f * scale - side / 2.0f;
            int tint = Paint.alpha(color, alpha);
            shape(graphics, DIAMOND, 64, -width / 2.0f - 24.0f * scale - side, y, side, side, tint);
            shape(graphics, DIAMOND, 64, width / 2.0f + 24.0f * scale, y, side, side, tint);
            pose.popMatrix();
        }
    }

    /** « CLIC GAUCHE » sous le viseur, devant un mur de fin que la pioche en main peut faire tomber. */
    public static final class Hint implements GuiLayer {
        private boolean loggedFailure;

        @Override
        public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
            try {
                draw(graphics);
            } catch (Throwable error) {
                if (!loggedFailure) {
                    loggedFailure = true;
                    DoHy.LOGGER.error("L'aide du mur de fin a echoue, elle est desactivee", error);
                }
            }
        }

        private void draw(GuiGraphicsExtractor graphics) {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            if (player == null || minecraft.level == null || minecraft.level.dimension() != Fallendor.DIMENSION
                    || minecraft.gui.hud.isHidden() || minecraft.gui.screen() != null || elapsed() >= 0L
                    || !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
                return;
            }
            BlockPos pos = hit.getBlockPos();
            if (!minecraft.level.getBlockState(pos).is(DoHyFallendor.WALL.get())) {
                return;
            }
            int k = Fallendor.wallStratum(pos);
            if (k < 0 || Fallendor.godLevel(player.getMainHandItem()) < Stratum.of(k).wall()) {
                return;
            }
            UiGraphics ui = new UiGraphics(graphics, minecraft.font, 0, 0);
            Paint paint = new Paint(graphics, fr.atraxterra.dohy.client.hud.HudKit.unit(minecraft));
            String text = "CLIC GAUCHE";
            float size = 4.0f;
            float width = ui.width(Ui.PIXEL, text, size) + 8.0f;
            float x = graphics.guiWidth() / 2.0f - width / 2.0f;
            float y = graphics.guiHeight() / 2.0f + 9.0f;
            int color = 0xFF000000 | Stratum.of(k + 1).color();
            paint.framed(x, y, width, size + 5.0f, 3.0f, Paint.alpha(0xFF121216, 0.8f), Paint.alpha(color, 0.9f), 1);
            ui.centered(Ui.PIXEL, text, graphics.guiWidth() / 2.0f, y + 2.6f, size, 0xFFFFFFFF);
        }
    }

    /** Une texture blanche teintee, de {@code side} pixels, dessinee en {@code w} x {@code h} unites. */
    private static void shape(GuiGraphicsExtractor graphics, Identifier texture, int side, float x, float y, float w,
                              float h, int color) {
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(w / side, h / side);
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0.0f, 0.0f, side, side, side, side, side, side,
                color);
        pose.popMatrix();
    }
}
