package fr.atraxterra.dohy.client.fallendor;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.fallendor.SecretChestBlock;
import fr.atraxterra.dohy.fallendor.SecretChestBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Le coffre secret, avec son modele de la V13 ({@code TileEntityMinerChestRenderer}) : sa serrure (le
 * cote -z du modele) vers {@code facing}. Ouvert, il joue {@code oppening} deux fois et demie plus vite
 * que son fichier (le couvercle se leve, des bulles s'en echappent) et garde sa derniere image ;
 * referme, il revient au repos en 0,35 seconde, comme dans la V13.
 */
public class SecretChestRenderer implements BlockEntityRenderer<SecretChestBlockEntity, SecretChestRenderer.State> {

    private static final String CLIP = "oppening";
    private static final float SPEED = 2.5f;
    private static final float CLOSING = 0.35f;

    public SecretChestRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static final class State extends BlockEntityRenderState {
        float seconds;
        float weight;
        boolean bubbles;
        float yaw;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SecretChestBlockEntity chest, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderState.extractBase(chest, state, crumbling);
        float since = (Util.getMillis() - chest.changedAt()) / 1000.0f;
        if (chest.open()) {
            state.seconds = since * SPEED;
            state.weight = 1.0f;
            state.bubbles = true;
        } else if (chest.changedAt() != 0L && since < CLOSING) {
            // le couvercle redescend de la ou il en etait ; les bulles ne reviennent pas
            state.seconds = chest.openedFor() * SPEED;
            state.weight = 1.0f - since / CLOSING;
            state.bubbles = false;
        } else {
            state.seconds = 0.0f;
            state.weight = 0.0f;
            state.bubbles = false;
        }
        BlockState block = chest.getBlockState();
        Direction facing = block.hasProperty(SecretChestBlock.FACING) ? block.getValue(SecretChestBlock.FACING)
                : Direction.NORTH;
        // La serrure est du cote -z du modele : un demi-tour de plus que les machines.
        state.yaw = 180.0f - facing.toYRot();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        BedrockModel model = FallendorModels.chest();
        if (model == null) {
            return;
        }
        int light = state.lightCoords;
        float seconds = state.seconds;
        float weight = state.weight;
        boolean bubbles = state.bubbles;
        pose.pushPose();
        pose.translate(0.5f, 0.0f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        // Le repere des modeles Bedrock du moteur des monstres : retourne, sol a 24 pixels.
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);
        collector.submitCustomGeometry(pose, model.renderType(FallendorModels.CHEST_TEXTURE), (last, buffer) -> {
            model.resetPose();
            model.setVisible("bubbles", bubbles);
            if (weight > 0.0f) {
                model.animate(CLIP, seconds, weight);
            }
            model.draw(last, buffer, light, OverlayTexture.NO_OVERLAY);
        });
        pose.popPose();
    }

    /** Les bulles montent au-dessus du couvercle ouvert. */
    @Override
    public AABB getRenderBoundingBox(SecretChestBlockEntity chest) {
        BlockPos pos = chest.getBlockPos();
        return new AABB(pos.getX() - 0.5d, pos.getY(), pos.getZ() - 0.5d, pos.getX() + 1.5d, pos.getY() + 2.5d,
                pos.getZ() + 1.5d);
    }
}
