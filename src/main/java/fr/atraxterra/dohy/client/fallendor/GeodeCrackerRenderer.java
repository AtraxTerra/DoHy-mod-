package fr.atraxterra.dohy.client.fallendor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.fallendor.GeodeCrackerBlockEntity;
import fr.atraxterra.dohy.palamod.botanist.TallMachineBlock;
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
 * Le broyeur de geodes, avec son modele de la V13 ({@code TileEntityMinerMachineRenderer} de
 * JobsReborn) : deux blocs de haut, depuis sa moitie basse, le bout +z du modele vers {@code facing},
 * comme le concasseur et comme la V13 ({@code getRotation} est commun a ses machines) : la geode
 * fendue sort vers qui l'a pose, le levier a sa gauche, le foyer au dos. Le temps du broyage, il joue
 * l'animation {@code on} de la V13 (le levier, la geode qui se fend, la fumee) depuis l'appui sur
 * « Resserrer » ; ensuite {@code off}.
 */
public class GeodeCrackerRenderer implements BlockEntityRenderer<GeodeCrackerBlockEntity, GeodeCrackerRenderer.State> {

    public GeodeCrackerRenderer(BlockEntityRendererProvider.Context context) {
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
    public void extractRenderState(GeodeCrackerBlockEntity machine, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderState.extractBase(machine, state, crumbling);
        long now = machine.getLevel() == null ? 0L : machine.getLevel().getGameTime();
        state.working = machine.working();
        state.seconds = Math.max(0.0f, now - machine.startedAt() + partialTick) / 20.0f;
        BlockState block = machine.getBlockState();
        Direction facing = block.hasProperty(TallMachineBlock.FACING) ? block.getValue(TallMachineBlock.FACING)
                : Direction.NORTH;
        state.yaw = -facing.toYRot();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        BedrockModel model = FallendorModels.cracker();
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
        collector.submitCustomGeometry(pose, model.renderType(FallendorModels.CRACKER_TEXTURE), (last, buffer) -> {
            model.resetPose();
            model.animate(clip, seconds);
            model.draw(last, buffer, light, OverlayTexture.NO_OVERLAY);
        });
        pose.popPose();
    }

    /** Le levier deborde d'un cote, la fumee monte presque d'un bloc au-dessus de la tete. */
    @Override
    public AABB getRenderBoundingBox(GeodeCrackerBlockEntity machine) {
        BlockPos pos = machine.getBlockPos();
        return new AABB(pos.getX() - 0.5d, pos.getY(), pos.getZ() - 0.5d, pos.getX() + 1.5d, pos.getY() + 3.0d,
                pos.getZ() + 1.5d);
    }
}
