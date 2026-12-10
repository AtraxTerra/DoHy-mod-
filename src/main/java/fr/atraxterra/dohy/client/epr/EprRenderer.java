package fr.atraxterra.dohy.client.epr;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.nuclear.epr.Epr;
import fr.atraxterra.dohy.nuclear.epr.EprBlock;
import fr.atraxterra.dohy.nuclear.epr.EprBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprRods;
import fr.atraxterra.dohy.nuclear.epr.EprShapes;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Les tiges des grappes, sur le couvercle de l'EPR : une par mecanisme, elles montent et descendent
 * avec leurs grappes (12 pixels de course au-dessus des bouchons, la grappe sortie en haut), un bout de
 * la couleur de leur groupe, comme les grappes du RBMK de NTM NEXT. Au demarrage elles sortent en
 * cinquante secondes ; a l'arret d'urgence elles tombent en deux.
 *
 * <p>Les grappes arrivent du serveur ({@code EprConsoleNet.Rods}, aux joueurs a moins de 64 blocs) ;
 * le client glisse d'un envoi a l'autre ({@link EprBlockEntity#rodShown}). Les tiges se dessinent dans
 * le repere de la machine, tourne selon {@code facing}, avec la matiere {@code tige} du modele : une
 * image blanche ou l'eclairage du modele est cuit, rangee par la direction de la normale, que chaque
 * face teinte (l'acier poli de la tige, la couleur du bout). La lumiere est celle du couvercle.
 */
public class EprRenderer implements BlockEntityRenderer<EprBlockEntity, EprRenderer.State> {

    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
            "textures/block/epr/tige.png");
    /** La couleur des bouts, par groupe : celles des grappes du RBMK de NTM NEXT. */
    private static final int[] TIPS = {0xFFB44240, 0xFFCDC033, 0xFF307A30, 0xFF2A339B, 0xFF892FD7};
    /** La tige : l'acier poli des goujons. */
    private static final int SHAFT = 0xFFA7A7AE;
    private static final float SHAFT_R = 0.42f;
    private static final float TIP_R = 0.62f;
    private static final float TIP_H = 1.0f;
    /** La tige commence dans son bouchon, ou on ne la voit pas. */
    private static final float HIDDEN = 1.5f;

    // Les six cotes d'une tige, ceux de son mecanisme (un plat face a l'avant) : x = r sin a, z = r cos a.
    private static final float[] SIN = new float[6];
    private static final float[] COS = new float[6];
    // La place de chaque normale dans l'image de la matiere (comme face_uv dans tools/epr_assets.py).
    private static final float[] SIDE_U = new float[6];
    private static final float SIDE_V = uvV(0.0d);
    private static final float TOP_U = uvU(0.0d);
    private static final float TOP_V = uvV(90.0d);
    private static final float BOTTOM_V = uvV(-90.0d);

    static {
        for (int m = 0; m < 6; m++) {
            double corner = Math.toRadians(30.0d + 60.0d * m);
            SIN[m] = (float) Math.sin(corner);
            COS[m] = (float) Math.cos(corner);
            double side = Math.toRadians(60.0d + 60.0d * m);
            SIDE_U[m] = uvU(Math.toDegrees(Math.atan2(Math.sin(side), -Math.cos(side))));
        }
    }

    public EprRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static final class State extends BlockEntityRenderState {
        float yaw;
        int light;
        /** Le haut de chaque tige (pixels), sous son bout. */
        final float[] tops = new float[EprRods.COUNT];
        final int[] tips = new int[EprRods.COUNT];
    }

    /** u dans l'image d'une matiere : sa longitude, de -180 a 270 degres. */
    private static float uvU(double longitude) {
        return (float) ((longitude + 180.0d) / 450.0d);
    }

    /** v : sa latitude, de 90 (en haut) a -90, sans sortir de l'image. */
    private static float uvV(double latitude) {
        return (float) Math.max(0.001d, Math.min(0.999d, (90.0d - latitude) / 180.0d));
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(EprBlockEntity epr, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderState.extractBase(epr, state, crumbling);
        Direction facing = epr.getBlockState().hasProperty(EprBlock.FACING)
                ? epr.getBlockState().getValue(EprBlock.FACING) : Direction.NORTH;
        Level level = epr.getLevel();
        state.yaw = 180.0f - facing.toYRot();
        double time = level == null ? 0.0d : level.getGameTime() + partialTick;
        for (int k = 0; k < EprRods.COUNT; k++) {
            state.tops[k] = EprShapes.CRDM_TOP + EprShapes.ROD_TRAVEL * (1.0f - epr.rodShown(k, time));
            state.tips[k] = TIPS[epr.rodGroup(k)];
        }
        if (level != null) {
            BlockPos controller = epr.getBlockPos();
            int middle = Epr.WIDTH / 2;
            state.light = brightest(level, Epr.toWorld(controller, facing, middle, Epr.HEIGHT - 1, middle),
                    Epr.toWorld(controller, facing, middle, Epr.HEIGHT, middle));
        }
    }

    /** La lumiere du couvercle : le plus clair, bloc par bloc, de sa case et de celle du dessus. */
    private static int brightest(Level level, BlockPos head, BlockPos above) {
        int block = Math.max(level.getBrightness(LightLayer.BLOCK, head),
                level.getBrightness(LightLayer.BLOCK, above));
        int sky = Math.max(level.getBrightness(LightLayer.SKY, head), level.getBrightness(LightLayer.SKY, above));
        return block << 4 | sky << 20;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        float[] tops = state.tops.clone();
        int[] tips = state.tips.clone();
        int light = state.light;
        pose.pushPose();
        pose.translate(0.5f, 0.0f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        pose.translate(-0.5f, 0.0f, -0.5f);
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), (last, buffer) -> {
            for (int k = 0; k < EprRods.COUNT; k++) {
                float x = EprShapes.AXIS_X + EprShapes.RODS[2 * k + 1] * EprShapes.CRDM_PITCH;
                float z = EprShapes.AXIS_Z + EprShapes.RODS[2 * k] * EprShapes.CRDM_PITCH;
                rod(last, buffer, x, z, tops[k], tips[k], light);
            }
        });
        pose.popPose();
    }

    /** Une tige : l'acier poli qui sort du bouchon, puis le bout de couleur, ferme dessus et dessous. */
    private static void rod(PoseStack.Pose pose, VertexConsumer buffer, float x, float z, float top, int tip,
                            int light) {
        sides(pose, buffer, x, z, SHAFT_R, EprShapes.CRDM_TOP - HIDDEN, top, SHAFT, light);
        sides(pose, buffer, x, z, TIP_R, top, top + TIP_H, tip, light);
        cap(pose, buffer, x, z, TIP_R, top + TIP_H, true, tip, light);
        cap(pose, buffer, x, z, TIP_R, top, false, tip, light);
    }

    private static void sides(PoseStack.Pose pose, VertexConsumer buffer, float x, float z, float r, float y0,
                              float y1, int color, int light) {
        for (int m = 0; m < 6; m++) {
            int n = (m + 1) % 6;
            float u = SIDE_U[m];
            vertex(pose, buffer, x + r * SIN[m], y0, z + r * COS[m], u, SIDE_V, color, light);
            vertex(pose, buffer, x + r * SIN[n], y0, z + r * COS[n], u, SIDE_V, color, light);
            vertex(pose, buffer, x + r * SIN[n], y1, z + r * COS[n], u, SIDE_V, color, light);
            vertex(pose, buffer, x + r * SIN[m], y1, z + r * COS[m], u, SIDE_V, color, light);
        }
    }

    /** Un hexagone plat, en deux quadrilateres : vers le haut dans le sens des angles, vers le bas a l'envers. */
    private static void cap(PoseStack.Pose pose, VertexConsumer buffer, float x, float z, float r, float y,
                            boolean up, int color, int light) {
        float v = up ? TOP_V : BOTTOM_V;
        int[][] quads = up ? new int[][] {{0, 1, 2, 3}, {0, 3, 4, 5}} : new int[][] {{3, 2, 1, 0}, {5, 4, 3, 0}};
        for (int[] quad : quads) {
            for (int m : quad) {
                vertex(pose, buffer, x + r * SIN[m], y, z + r * COS[m], TOP_U, v, color, light);
            }
        }
    }

    /** Un sommet, donne en pixels du repere de la machine (depuis le coin de la case de commande). */
    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u,
                               float v, int color, int light) {
        // la normale vers le haut : l'eclairage est deja dans l'image, le jeu n'y ajoute rien
        buffer.addVertex(pose, (x - Epr.CONTROLLER_X * 16.0f) / 16.0f, (y - Epr.CONTROLLER_Y * 16.0f) / 16.0f,
                        (z - Epr.CONTROLLER_Z * 16.0f) / 16.0f)
                .setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, 0.0f, 1.0f, 0.0f);
    }

    @Override
    public boolean shouldRenderOffScreen() {
        // les tiges sont quatorze blocs au-dessus de la commande, souvent dans une autre tranche de monde
        return true;
    }

    @Override
    public int getViewDistance() {
        return EprBlockEntity.ROD_WATCH;
    }

    @Override
    public AABB getRenderBoundingBox(EprBlockEntity epr) {
        // le haut de la machine, quelle que soit son orientation autour de la commande
        BlockPos pos = epr.getBlockPos();
        return new AABB(pos.getX() - 4.0d, pos.getY() + Epr.HEIGHT - 2.0d, pos.getZ() - 4.0d, pos.getX() + 5.0d,
                pos.getY() + Epr.HEIGHT, pos.getZ() + 5.0d);
    }
}
