package fr.atraxterra.dohy.client.yggdrasil;

import com.mojang.blaze3d.vertex.PoseStack;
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
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Le Grand cristal d'arcanium ({@code geometry.colossal_crystal} d'Yggdrasil) : le colosse, ses
 * cristaux en orbite, ses chaines et ses ancres, et sa lente rotation ({@code idle}, 24 s).
 *
 * <p>Le modele fait 37 blocs de large (ancres comprises) sur 20 de haut : a 0,5, il tient sur le
 * parvis du spawn, les ancres a neuf blocs du pied. Il luit de lui-meme (pleine lumiere). En
 * surcharge, il tremble ; au repos apres un eveil, il pali.
 */
public class CrystalRenderer implements BlockEntityRenderer<YggdrasilCrystalBlockEntity, CrystalRenderer.State> {

    static final float SCALE = 0.5f;
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final String IDLE = "idle";

    public CrystalRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static final class State extends BlockEntityRenderState {
        float seconds;
        float yaw;
        float shakeX;
        float shakeZ;
        int tint = 0xFFFFFFFF;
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
        state.seconds = now / 20.0f;
        state.yaw = 180.0f - facing(crystal.getBlockState()).toYRot();
        int phase = ClientCrystal.sync().phase();
        if (phase == Crystal.OVERCHARGE) {
            state.shakeX = 0.035f * (float) Math.sin(now * 1.7f);
            state.shakeZ = 0.035f * (float) Math.cos(now * 2.3f);
        } else {
            state.shakeX = 0.0f;
            state.shakeZ = 0.0f;
        }
        state.tint = phase == Crystal.COOLDOWN ? 0xFFA9A3BD : 0xFFFFFFFF;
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
        pose.pushPose();
        pose.translate(0.5f + state.shakeX, 0.0f, 0.5f + state.shakeZ);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        pose.scale(SCALE, SCALE, SCALE);
        // Le repere des modeles Bedrock du moteur des monstres : retourne, sol a 24 pixels.
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);
        collector.submitCustomGeometry(pose, model.renderType(YggdrasilModels.CRYSTAL_TEXTURE), (last, buffer) -> {
            model.resetPose();
            model.animate(IDLE, seconds);
            model.draw(last, buffer, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, tint);
        });
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(YggdrasilCrystalBlockEntity crystal) {
        BlockPos pos = crystal.getBlockPos();
        // Les ancres a 9 blocs du pied, le sommet a 10 blocs de haut.
        return new AABB(pos.getX() - 10.0d, pos.getY(), pos.getZ() - 10.0d, pos.getX() + 11.0d, pos.getY() + 11.0d,
                pos.getZ() + 11.0d);
    }

    /** On le voit de loin : c'est le monument du parvis. */
    @Override
    public int getViewDistance() {
        return 160;
    }
}
