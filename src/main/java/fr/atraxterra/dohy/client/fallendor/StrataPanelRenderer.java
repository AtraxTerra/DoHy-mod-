package fr.atraxterra.dohy.client.fallendor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.fallendor.StrataPanelBlock;
import fr.atraxterra.dohy.fallendor.StrataPanelBlockEntity;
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
 * Le panneau des strates, avec son modele de la V13 : le chevalet aux couches peintes, son tableau (le
 * cote -z du modele) vers {@code facing}, et l'animation {@code idle} en boucle (le cristal qui tourne
 * et flotte, ses eclats).
 */
public class StrataPanelRenderer implements BlockEntityRenderer<StrataPanelBlockEntity, StrataPanelRenderer.State> {

    public StrataPanelRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static final class State extends BlockEntityRenderState {
        float seconds;
        float yaw;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(StrataPanelBlockEntity panel, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderState.extractBase(panel, state, crumbling);
        long now = panel.getLevel() == null ? 0L : panel.getLevel().getGameTime();
        state.seconds = (now + partialTick) / 20.0f;
        BlockState block = panel.getBlockState();
        Direction facing = block.hasProperty(StrataPanelBlock.FACING) ? block.getValue(StrataPanelBlock.FACING)
                : Direction.NORTH;
        // Le tableau est du cote -z du modele : un demi-tour de plus que les machines.
        state.yaw = 180.0f - facing.toYRot();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        BedrockModel model = FallendorModels.panel();
        if (model == null) {
            return;
        }
        int light = state.lightCoords;
        float seconds = state.seconds;
        pose.pushPose();
        pose.translate(0.5f, 0.0f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        // Le repere des modeles Bedrock du moteur des monstres : retourne, sol a 24 pixels.
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);
        collector.submitCustomGeometry(pose, model.renderType(FallendorModels.PANEL_TEXTURE), (last, buffer) -> {
            model.resetPose();
            model.animate("idle", seconds);
            model.draw(last, buffer, light, OverlayTexture.NO_OVERLAY);
        });
        pose.popPose();
    }

    /** Le chevalet deborde un peu des cotes ; le cristal flotte a plus de quatre blocs. */
    @Override
    public AABB getRenderBoundingBox(StrataPanelBlockEntity panel) {
        BlockPos pos = panel.getBlockPos();
        return new AABB(pos.getX() - 0.5d, pos.getY(), pos.getZ() - 0.5d, pos.getX() + 1.5d, pos.getY() + 4.6d,
                pos.getZ() + 1.5d);
    }
}
