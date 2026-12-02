package fr.atraxterra.dohy.client.fallendor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.fallendor.GeodeCrusherBlock;
import fr.atraxterra.dohy.fallendor.GeodeCrusherBlockEntity;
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
 * Le concasseur de geodes, avec son modele de la V13 ({@code TileEntityMinerMachineRenderer} de
 * JobsReborn) : a sa taille (trois blocs de long, deux de haut), depuis sa partie principale, sa face
 * (le panneau aux trois voyants, le bout +z du modele) vers {@code facing}. Sa roue tourne
 * (l'animation {@code on}) le temps qu'il broie, et se tait ensuite ({@code off}).
 */
public class GeodeCrusherRenderer implements BlockEntityRenderer<GeodeCrusherBlockEntity, GeodeCrusherRenderer.State> {

    public GeodeCrusherRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static final class State extends BlockEntityRenderState {
        boolean working;
        float seconds;
        float yaw;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(GeodeCrusherBlockEntity machine, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderState.extractBase(machine, state, crumbling);
        long now = machine.getLevel() == null ? 0L : machine.getLevel().getGameTime();
        state.working = machine.working(now);
        state.seconds = (now + partialTick) / 20.0f;
        BlockState block = machine.getBlockState();
        Direction facing = block.hasProperty(GeodeCrusherBlock.FACING) ? block.getValue(GeodeCrusherBlock.FACING)
                : Direction.NORTH;
        // Le modele, retourne par le repere Bedrock, a sa face vers le sud : on le tourne vers facing.
        state.yaw = -facing.toYRot();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        BedrockModel model = FallendorModels.crusher();
        if (model == null) {
            return;
        }
        int light = state.lightCoords;
        String clip = state.working ? "on" : "off";
        float seconds = state.seconds;
        pose.pushPose();
        pose.translate(0.5f, 0.0f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        // Le repere des modeles Bedrock du moteur des monstres : retourne, sol a 24 pixels.
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);
        collector.submitCustomGeometry(pose, model.renderType(FallendorModels.CRUSHER_TEXTURE), (last, buffer) -> {
            model.resetPose();
            model.animate(clip, seconds);
            model.draw(last, buffer, light, OverlayTexture.NO_OVERLAY);
        });
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(GeodeCrusherBlockEntity machine) {
        BlockPos pos = machine.getBlockPos();
        return new AABB(pos.getX() - 1.5d, pos.getY(), pos.getZ() - 1.5d, pos.getX() + 2.5d, pos.getY() + 2.3d,
                pos.getZ() + 2.5d);
    }
}
