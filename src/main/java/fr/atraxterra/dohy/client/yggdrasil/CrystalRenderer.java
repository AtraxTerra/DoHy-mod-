package fr.atraxterra.dohy.client.yggdrasil;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.palamod.yggdrasil.Crystal;
import fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilCrystalBlock;
import fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilCrystalBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/**
 * Le Grand cristal d'arcanium ({@code geometry.colossal_crystal} d'Yggdrasil) : le colosse, ses
 * cristaux en orbite, ses chaines et ses ancres, et sa lente rotation ({@code idle}, 24 s).
 *
 * <p>Le modele fait 37 blocs de large (ancres comprises) sur 20 de haut : a 0,5, il tient sur le
 * parvis du spawn, les ancres a neuf blocs du pied. Il luit de lui-meme (pleine lumiere). En
 * surcharge, il tremble ; au repos apres un eveil, il pali.
 *
 * <p>Il se dessine en trois passes, comme dans le jar ({@code TileEntityYggdrasilCrystalRenderer}) :
 * <ul>
 *   <li>le metal (le collier, ses attaches, les chaines, les ancres) ;</li>
 *   <li>les cristaux (les os en {@code crystal}, et ceux en orbite), que des veines de lumiere
 *       parcourent ({@link CrystalPipelines#GLOW}) : faibles quand il se charge, plus vives a mesure,
 *       pleines et pulsees quand il s'eveille, violettes en surcharge ;</li>
 *   <li>leurs liserets (les os en {@code _outline}) : des coques retournees, dont on ne voit que le
 *       fond, faces cachees sautees ; dessinees sans ce tri, elles recouvraient les cristaux.</li>
 * </ul>
 * Et le faisceau du jar, qui monte du cristal quand sa charge avance et quand il s'eveille.
 */
public class CrystalRenderer implements BlockEntityRenderer<YggdrasilCrystalBlockEntity, CrystalRenderer.State> {

    static final float SCALE = 0.5f;
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final String IDLE = "idle";
    /** Les os du jar : les liserets d'abord, puis les cristaux, le reste est le metal. */
    private static final Predicate<String> OUTLINE = bone -> bone.endsWith("_outline");
    private static final Predicate<String> CRYSTAL = bone -> !OUTLINE.test(bone)
            && (bone.endsWith("crystal") || bone.contains("orbiting_crystal"));
    private static final Predicate<String> METAL = bone -> !OUTLINE.test(bone) && !CRYSTAL.test(bone);
    private static final Predicate<String> ALL = bone -> true;
    /** La couleur des veines (celle du jar), en surcharge, et au repos apres un eveil (le cristal pali). */
    private static final int LIGHT = 0x8CD9FF;
    private static final int LIGHT_OVERCHARGE = 0xD999FF;
    private static final int LIGHT_COOLDOWN = 0xA9A3BD;
    private static final int BEAM = 0x73BFFF;
    private static final int BEAM_OVERCHARGE = 0xBF80FF;

    /**
     * L'horloge de l'animation, en secondes : elle file deux fois plus vite pendant l'eveil, trois en
     * surcharge, et change d'allure en douceur (comme dans le jar).
     */
    private static double clock;
    private static double speed = 1.0d;
    private static long ticked = -1L;

    public CrystalRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static final class State extends BlockEntityRenderState {
        float seconds;
        float yaw;
        float shakeX;
        float shakeZ;
        int tint = 0xFFFFFFFF;
        /** La couleur des veines, et leur force dans l'alpha (la moitie de la force). */
        int glow = 0x33FFFFFF;
        /** Le faisceau : sa force (rien sous 0,01), sa couleur, sa hauteur et sa largeur, en blocs. */
        float beam;
        int beamColor;
        float beamHeight;
        float beamWidth;
        /** Le travers du faisceau, a l'horizontale, face a la camera. */
        float acrossX;
        float acrossZ;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(YggdrasilCrystalBlockEntity crystal, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderState.extractBase(crystal, state, crumbling);
        long gameTime = crystal.getLevel() == null ? 0L : crystal.getLevel().getGameTime();
        float now = gameTime + partialTick;
        Crystal.Sync sync = ClientCrystal.sync();
        int phase = sync.phase();
        boolean awake = phase == Crystal.ACTIVE;
        boolean overcharge = phase == Crystal.OVERCHARGE;
        long millis = Util.getMillis();
        advance(millis, overcharge ? 3.0d : awake ? 2.0d : 1.0d);
        state.seconds = (float) clock;
        state.yaw = 180.0f - facing(crystal.getBlockState()).toYRot();
        if (overcharge) {
            state.shakeX = 0.035f * (float) Math.sin(now * 1.7f);
            state.shakeZ = 0.035f * (float) Math.cos(now * 2.3f);
        } else {
            state.shakeX = 0.0f;
            state.shakeZ = 0.0f;
        }
        state.tint = phase == Crystal.COOLDOWN ? 0xFFA9A3BD : 0xFFFFFFFF;
        // La charge : rien au repos, sa part de la cible en se chargeant, pleine sinon.
        float progress = phase == Crystal.COOLDOWN ? 0.0f : phase == Crystal.CHARGING
                ? Math.clamp(sync.charge() / (float) Math.max(1, sync.target()), 0.0f, 1.0f) : 1.0f;
        float power = overcharge ? 0.9f : awake ? 0.8f + 0.1f * (float) Math.sin(millis / 420.0d)
                : 0.2f + 0.6f * progress;
        int light = overcharge ? LIGHT_OVERCHARGE : phase == Crystal.COOLDOWN ? LIGHT_COOLDOWN : LIGHT;
        state.glow = alpha(light, Math.min(1.6f, power));
        // Le faisceau : plein a l'eveil, vacillant en surcharge, au carre de la charge sinon.
        float beam = awake ? 0.9f + 0.05f * (float) Math.sin(millis / 600.0d)
                : overcharge ? 0.7f + 0.15f * (float) Math.sin(millis / 420.0d) : progress * progress * 0.55f;
        state.beam = Math.min(1.2f, beam);
        state.beamColor = alpha(overcharge ? BEAM_OVERCHARGE : BEAM, state.beam);
        state.beamHeight = (awake ? 170.0f : 110.0f) * SCALE;
        state.beamWidth = (awake ? 7.0f : 4.5f) * SCALE;
        BlockPos pos = crystal.getBlockPos();
        double dx = pos.getX() + 0.5d - camera.x;
        double dz = pos.getZ() + 0.5d - camera.z;
        double length = Math.max(0.01d, Math.hypot(dx, dz));
        state.acrossX = (float) (dz / length);
        state.acrossZ = (float) (-dx / length);
    }

    /** L'horloge avance du temps ecoule (au plus un dixieme de seconde), a l'allure qui rejoint la cible. */
    private static void advance(long millis, double target) {
        if (ticked < 0L) {
            ticked = millis;
        }
        long elapsed = Math.min(100L, Math.max(0L, millis - ticked));
        if (elapsed == 0L) {
            return;
        }
        ticked = millis;
        speed += (target - speed) * Math.min(1.0d, elapsed / 900.0d);
        clock = (clock + elapsed * speed / 1000.0d) % 86_400.0d;
    }

    /** Une couleur RGB et une force (0 a 2) rangee dans l'alpha, pour les shaders. */
    private static int alpha(int rgb, float power) {
        int alpha = Math.clamp(Math.round(power * 0.5f * 255.0f), 0, 255);
        return alpha << 24 | (rgb & 0xFFFFFF);
    }

    private static Direction facing(BlockState state) {
        return state.hasProperty(YggdrasilCrystalBlock.FACING) ? state.getValue(YggdrasilCrystalBlock.FACING)
                : Direction.NORTH;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        BedrockModel model = YggdrasilModels.crystal();
        if (model == null) {
            return;
        }
        float seconds = state.seconds;
        int tint = state.tint;
        boolean shaded = CrystalPipelines.active();
        // Sans les shaders : les cristaux a la texture, mais les liserets toujours tries.
        RenderType crystals = shaded ? CrystalPipelines.glow()
                : RenderTypes.entityCutoutCull(YggdrasilModels.CRYSTAL_TEXTURE);
        int glow = shaded ? state.glow : 0xFFFFFFFF;
        int outline = shaded ? 0x00FFFFFF : 0xFFFFFFFF;
        pose.pushPose();
        pose.translate(0.5f + state.shakeX, 0.0f, 0.5f + state.shakeZ);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        pose.scale(SCALE, SCALE, SCALE);
        // Le repere des modeles Bedrock du moteur des monstres : retourne, sol a 24 pixels.
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);
        collector.submitCustomGeometry(pose, model.renderType(YggdrasilModels.CRYSTAL_TEXTURE),
                (last, buffer) -> pass(model, seconds, METAL, last, buffer, tint));
        collector.submitCustomGeometry(pose, crystals,
                (last, buffer) -> pass(model, seconds, CRYSTAL, last, buffer, glow));
        collector.submitCustomGeometry(pose, crystals,
                (last, buffer) -> pass(model, seconds, OUTLINE, last, buffer, outline));
        pose.popPose();
        if (shaded && state.beam >= 0.01f) {
            beam(state, pose, collector);
        }
    }

    /** Une passe : la pose de l'animation, les seuls os retenus, dans la couleur donnee. */
    private static void pass(BedrockModel model, float seconds, Predicate<String> bones, PoseStack.Pose last,
                             VertexConsumer buffer, int color) {
        model.resetPose();
        model.animate(IDLE, seconds);
        model.setDrawn(bones);
        model.draw(last, buffer, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
        model.setDrawn(ALL);
    }

    /** Le faisceau : un rectangle vertical tourne vers la camera, du coeur du cristal vers le ciel. */
    private static void beam(State state, PoseStack pose, SubmitNodeCollector collector) {
        float bottom = 14.0f * SCALE;
        float top = bottom + state.beamHeight;
        float x = state.acrossX * state.beamWidth * 0.5f;
        float z = state.acrossZ * state.beamWidth * 0.5f;
        int color = state.beamColor;
        pose.pushPose();
        pose.translate(0.5f, 0.0f, 0.5f);
        collector.submitCustomGeometry(pose, CrystalPipelines.beam(), (last, buffer) -> {
            buffer.addVertex(last, -x, bottom, -z).setUv(-1.0f, 0.0f).setColor(color);
            buffer.addVertex(last, x, bottom, z).setUv(1.0f, 0.0f).setColor(color);
            buffer.addVertex(last, x, top, z).setUv(1.0f, 1.0f).setColor(color);
            buffer.addVertex(last, -x, top, -z).setUv(-1.0f, 1.0f).setColor(color);
        });
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(YggdrasilCrystalBlockEntity crystal) {
        BlockPos pos = crystal.getBlockPos();
        // Les ancres a 9 blocs du pied, le sommet a 10 blocs de haut, le faisceau jusqu'a 92.
        return new AABB(pos.getX() - 10.0d, pos.getY(), pos.getZ() - 10.0d, pos.getX() + 11.0d, pos.getY() + 93.0d,
                pos.getZ() + 11.0d);
    }

    /** On le voit de loin : c'est le monument du parvis. */
    @Override
    public int getViewDistance() {
        return 160;
    }
}
