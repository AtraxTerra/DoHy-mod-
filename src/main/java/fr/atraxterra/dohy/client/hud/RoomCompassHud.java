package fr.atraxterra.dohy.client.hud;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.fallendor.Fallendor;
import fr.atraxterra.dohy.fallendor.RoomGuide;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.gui.GuiLayer;
import org.joml.Matrix3x2fStack;

/**
 * La boussole de salle de la V13 ({@code UIJobsMinerRoomCompass}) : a droite, sous la carte d'etat et
 * les effets, un losange sombre cercle de vert ou tourne la fleche vers l'entree de la zone secrete,
 * sa distance (« 12 BLOCS ») et « SALLE OUVERTE ». Le serveur dit ou elle pointe ({@link RoomGuide}) ;
 * elle apparait en fondu, et s'efface quand le coffre est vide ou la zone refermee.
 */
public final class RoomCompassHud implements GuiLayer {

    private static final Identifier COMPASS = texture("compass");
    private static final Identifier DIAMOND = texture("diamond");
    private static final Identifier RING = texture("diamond_ring");
    /** Les textures : le losange et son cercle (64 x 64), la fleche (40 x 40). */
    private static final int DIAMOND_SIDE = 64;
    private static final int ARROW_SIDE = 40;
    /** Le losange, a l'echelle des 44 pixels de la V13 en 1080p ; la fleche y fait 20 pixels sur 44. */
    private static final float SIZE = 12.0f;
    private static final float ARROW = SIZE * 20.0f / 44.0f;
    private static final int GREEN = 0xFF6FE36F;
    private static final int DARK = 0xFF1E1D23;
    private static final int SHADE = 0xFF737D96;

    private static volatile RoomGuide.Target target = RoomGuide.Target.NONE;

    private float alpha;
    private double angle;
    private boolean aimed;
    private long last;
    private boolean loggedFailure;

    /** Du serveur : ou pointer, ou plus rien. */
    public static void accept(RoomGuide.Target next) {
        target = next;
    }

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
                DoHy.LOGGER.error("La boussole de salle a echoue, elle est desactivee pour cette session", error);
            }
        }
    }

    private void draw(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        RoomGuide.Target goal = target;
        boolean shown = goal.present() && player != null && player.isAlive() && minecraft.level != null
                && minecraft.level.dimension() == Fallendor.DIMENSION && !HudKit.hidden(minecraft);
        long now = System.nanoTime();
        float frame = last == 0L ? 0.0f : Math.min(0.25f, (now - last) / 1.0e9f);
        last = now;
        // Le fondu de la V13 (0,2 de l'ecart par image a 60 images par seconde).
        alpha += ((shown ? 1.0f : 0.0f) - alpha) * (1.0f - (float) Math.pow(0.8d, frame * 60.0d));
        if (!goal.present() || player == null || alpha <= 0.01f) {
            aimed = false;
            return;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(true);
        double dx = goal.x() - Mth.lerp(partial, player.xo, player.getX());
        double dz = goal.z() - Mth.lerp(partial, player.zo, player.getZ());
        double wanted = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-dx, dz)) - player.getViewYRot(partial));
        // La fleche rattrape la direction en douceur (0,3 de l'ecart par image), sans faire le grand tour.
        angle = aimed ? angle + Mth.wrapDegrees(wanted - angle) * (1.0d - Math.pow(0.7d, frame * 60.0d)) : wanted;
        aimed = true;
        double dy = goal.y() - player.getY();
        int blocks = Math.max(1, (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz)));

        HudKit.unit(minecraft);
        UiGraphics ui = new UiGraphics(graphics, minecraft.font, 0, 0);
        float right = graphics.guiWidth() - StatusCard.MARGIN;
        float x = right - SIZE;
        float y = Math.max(StatusCard.bottom(), EffectsHud.bottom()) + 6.0f;
        shape(graphics, DIAMOND, DIAMOND_SIDE, x, y, SIZE, Paint.alpha(DARK, 0.8f * alpha));
        shape(graphics, RING, DIAMOND_SIDE, x, y, SIZE, Paint.alpha(GREEN, 0.9f * alpha));
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x + SIZE / 2.0f, y + SIZE / 2.0f);
        pose.rotate((float) Math.toRadians(angle));
        shape(graphics, COMPASS, ARROW_SIDE, -ARROW / 2.0f, -ARROW / 2.0f, ARROW, Paint.alpha(0xFFFFFFFF, alpha));
        pose.popMatrix();

        String distance = blocks + (blocks == 1 ? " BLOC" : " BLOCS");
        float text = 5.0f;
        float label = 3.4f;
        float textRight = x - 3.0f;
        ui.textShaded(Ui.WIDE, distance, textRight - ui.width(Ui.WIDE, distance, text), y + SIZE * 0.23f - text / 2.0f,
                text, Paint.alpha(0xFFFFFFFF, alpha), Paint.alpha(SHADE, alpha), 0.5f);
        String open = "SALLE OUVERTE";
        ui.textShaded(Ui.PIXEL, open, textRight - ui.width(Ui.PIXEL, open, label), y + SIZE * 0.82f - label / 2.0f,
                label, Paint.alpha(GREEN, alpha), Paint.alpha(Paint.mix(GREEN, 0xFF000000, 0.45f), alpha), 0.25f);
    }

    /** Une forme blanche teintee de {@code color}, de {@code side} pixels, dessinee en {@code size} unites. */
    private static void shape(GuiGraphicsExtractor graphics, Identifier texture, int side, float x, float y,
                              float size, int color) {
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(size / side, size / side);
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0.0f, 0.0f, side, side, side, side, side, side,
                color);
        pose.popMatrix();
    }
}
