package fr.atraxterra.dohy.client.foundry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.palamod.foundry.FoundryForgeBlock;
import fr.atraxterra.dohy.palamod.foundry.FoundryForgeBlockEntity;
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
 * La Fonderie ancestrale ({@code geometry.ancestral_forge} de PalaFoundry, {@code TileEntityFoundryForgeRenderer}) :
 * le modele entier, a sa taille (cinq blocs de large), tourne avec la forge. Il n'a pas d'animation ;
 * le foyer vit par ses etincelles ({@link FoundryClient}).
 */
public class FoundryRenderer implements BlockEntityRenderer<FoundryForgeBlockEntity, FoundryRenderer.State> {

    public FoundryRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static final class State extends BlockEntityRenderState {
        float yaw;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(FoundryForgeBlockEntity forge, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderState.extractBase(forge, state, crumbling);
        state.yaw = 180.0f - facing(forge.getBlockState()).toYRot();
    }

    static Direction facing(BlockState state) {
        return state.hasProperty(FoundryForgeBlock.FACING) ? state.getValue(FoundryForgeBlock.FACING) : Direction.NORTH;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        BedrockModel model = FoundryModels.forge();
        if (model == null) {
            return;
        }
        int light = state.lightCoords;
        pose.pushPose();
        pose.translate(0.5f, 0.0f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        // Le repere des modeles Bedrock du moteur des monstres : retourne, sol a 24 pixels.
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);
        collector.submitCustomGeometry(pose, model.renderType(FoundryModels.FORGE_TEXTURE), (last, buffer) -> {
            model.resetPose();
            model.draw(last, buffer, light, OverlayTexture.NO_OVERLAY);
        });
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(FoundryForgeBlockEntity forge) {
        BlockPos pos = forge.getBlockPos();
        // Le jar : trois blocs de chaque cote, deux de haut.
        return new AABB(pos.getX() - 3.0d, pos.getY(), pos.getZ() - 3.0d, pos.getX() + 4.0d, pos.getY() + 2.0d,
                pos.getZ() + 4.0d);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
