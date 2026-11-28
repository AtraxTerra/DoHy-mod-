package fr.atraxterra.dohy.client.loyalty;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.palamod.PalaMod;
import fr.atraxterra.dohy.palamod.botanist.TallMachineBlock;
import fr.atraxterra.dohy.palamod.loyalty.GashaponBlockEntity;
import fr.atraxterra.dohy.palamod.loyalty.LoyaltyRarity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * Le Gashapon ({@code TileEntityBlockGashaponRenderer}) : le modele de PalaLoyalty, sa texture animee
 * (31 images, deux ticks chacune, comme son {@code .mcmeta}), tourne vers le joueur qui l'a pose.
 *
 * <p>Au repos, il joue son attente en boucle ({@code idle}). Quand une piece doree tombe, il joue
 * l'ouverture de la rarete du gain depuis le debut du tour, une fois, puis revient a l'attente
 * (le {@code play} du jar : {@code HOLD}, puis {@code idle} a la fin).
 *
 * <p>Le modele fait 43,5 pixels de haut et 24 de large (56 avec les lettres du jackpot) : a 0,72, il
 * tient sur ses deux blocs. Le dome est une vitre translucide : le modele est dessine en
 * translucide, comme le jar le faisait (melange active).
 */
public class GashaponRenderer implements BlockEntityRenderer<GashaponBlockEntity, GashaponRenderer.State> {

    private static final float SCALE = 0.72f;
    private static final String IDLE = "idle";
    /** Les images de la texture animee, decoupees par {@code tools/palaloyalty_assets.py}. */
    private static final Identifier[] FRAMES = new Identifier[31];
    /** Deux ticks par image ({@code frametime}). */
    private static final int FRAME_TICKS = 2;

    static {
        for (int index = 0; index < FRAMES.length; index++) {
            FRAMES[index] = Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE,
                    String.format("textures/loyalty/gashapon/frame_%02d.png", index));
        }
    }

    private static Optional<BedrockModel> model;

    public GashaponRenderer(BlockEntityRendererProvider.Context context) {
    }

    static synchronized BedrockModel model() {
        if (model == null) {
            model = Optional.ofNullable(BedrockModel.load(
                    Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "loyalty/gashapon/model.json"),
                    Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "loyalty/gashapon/animation.json")));
        }
        return model.orElse(null);
    }

    /** Au rechargement des ressources. */
    static synchronized void clear() {
        model = null;
    }

    public static final class State extends BlockEntityRenderState {
        String clip = IDLE;
        float seconds;
        float yaw;
        int frame;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(GashaponBlockEntity gashapon, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderState.extractBase(gashapon, state, crumbling);
        long gameTime = gashapon.getLevel() == null ? 0L : gashapon.getLevel().getGameTime();
        float now = gameTime + partialTick;
        LoyaltyRarity rarity = gashapon.rarity();
        BedrockModel loaded = model();
        float spun = (now - gashapon.startTick()) / 20.0f;
        if (rarity != null && loaded != null && spun < loaded.length(rarity.animation())) {
            state.clip = rarity.animation();
            state.seconds = Math.max(0.0f, spun);
        } else {
            state.clip = IDLE;
            state.seconds = now / 20.0f;
        }
        state.yaw = 180.0f - facing(gashapon.getBlockState()).toYRot();
        state.frame = (int) Math.floorMod(gameTime / FRAME_TICKS, (long) FRAMES.length);
    }

    private static Direction facing(BlockState state) {
        return state.hasProperty(TallMachineBlock.FACING) ? state.getValue(TallMachineBlock.FACING) : Direction.NORTH;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        BedrockModel loaded = model();
        if (loaded == null) {
            return;
        }
        int light = state.lightCoords;
        String clip = state.clip;
        float seconds = state.seconds;
        pose.pushPose();
        pose.translate(0.5f, 0.0f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        pose.scale(SCALE, SCALE, SCALE);
        // Le repere des modeles Bedrock du moteur des monstres : retourne, sol a 24 pixels.
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(FRAMES[state.frame]), (last, buffer) -> {
            loaded.resetPose();
            loaded.animate(clip, seconds);
            loaded.draw(last, buffer, light, OverlayTexture.NO_OVERLAY);
        });
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(GashaponBlockEntity gashapon) {
        BlockPos pos = gashapon.getBlockPos();
        // Les lettres du jackpot debordent : 56 pixels de large, jusqu'a 2,5 blocs de haut.
        return new AABB(pos.getX() - 1.0d, pos.getY(), pos.getZ() - 1.0d, pos.getX() + 2.0d, pos.getY() + 3.0d,
                pos.getZ() + 2.0d);
    }
}
