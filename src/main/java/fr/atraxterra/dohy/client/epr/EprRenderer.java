package fr.atraxterra.dohy.client.epr;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.nuclear.epr.Epr;
import fr.atraxterra.dohy.nuclear.epr.EprBlock;
import fr.atraxterra.dohy.nuclear.epr.EprBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
import fr.atraxterra.dohy.nuclear.epr.EprRods;
import fr.atraxterra.dohy.nuclear.epr.EprShapes;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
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
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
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
 *
 * <p>Quand la cuve a cede, il dessine aussi la coulee du corium : de la breche du fond jusqu'au bain du
 * puits, un jet qui luit et defile vers le bas, deux filets aux dechirures, un remous ou il tombe ;
 * il s'amincit avec son debit ({@link EprBlockEntity#pourShown}). Au tick du client ({@link #tick}),
 * les levres de la breche gouttent, le bain crache, la bache bout (vapeur) ou, a sec, le puits fume.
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

    private static final Identifier POUR = Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
            "textures/block/epr/coulee.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    /** Le jet au plus fort (rayon, pixels) ; les filets des dechirures, a leur pied. */
    private static final float POUR_R = 3.0f;
    private static final float TRICKLE_R = 1.0f;
    /** La longueur de jet que couvre une image de sa texture (pixels), et sa vitesse (images par seconde). */
    private static final float POUR_TILE = 10.0f;
    private static final float POUR_SPEED = 1.8f;
    private static final int POUR_SIDES = 8;

    /** Ce qu'un reacteur en accident grave demande au tick du client : ses gouttes, sa vapeur. */
    private record Seen(float yaw, float pour, EprCore.Melt melt, long tick) {
    }

    private static final Map<BlockPos, Seen> SEEN = new ConcurrentHashMap<>();
    private static long clock;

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
        /** La coulee du corium : son debit (0 : rien), l'instant (secondes, pour la faire defiler). */
        float pour;
        float seconds;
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
        EprCore.Melt melt = epr.meltShown();
        state.pour = melt.ordinal() >= EprCore.Melt.RECUPERATEUR.ordinal() ? epr.pourShown() : 0.0f;
        state.seconds = (float) ((time % 24_000.0d) / 20.0d);
        if (melt.ordinal() >= EprCore.Melt.RECUPERATEUR.ordinal()) {
            SEEN.put(epr.getBlockPos().immutable(), new Seen(state.yaw, state.pour, melt, clock));
        }
    }

    // -- Le corium, au tick du client --------------------------------------------------------------

    /** Au tick du client : les gouttes, les crachats et la vapeur des reacteurs dessines recemment. */
    public static void tick() {
        clock++;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.isPaused()) {
            return;
        }
        RandomSource random = level.getRandom();
        Iterator<Map.Entry<BlockPos, Seen>> it = SEEN.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Seen> entry = it.next();
            Seen seen = entry.getValue();
            if (clock - seen.tick() > 40L) {
                it.remove();
                continue;
            }
            particles(level, entry.getKey(), seen, random);
        }
    }

    /** En quittant le monde. */
    public static void clear() {
        SEEN.clear();
    }

    private static void particles(ClientLevel level, BlockPos pos, Seen seen, RandomSource random) {
        float pour = seen.pour();
        float cx = EprShapes.AXIS_X;
        float cz = EprShapes.AXIS_Z;
        // les levres de la breche gouttent : beaucoup pendant la coulee, encore un peu ensuite
        int drips = pour > 0.05f ? 1 + (random.nextFloat() < pour ? 1 : 0) : random.nextInt(3) == 0 ? 1 : 0;
        for (int i = 0; i < drips; i++) {
            double a = random.nextDouble() * 2.0d * Math.PI;
            double r = EprShapes.HOLE_R + (random.nextDouble() - 0.5d) * 3.0d;
            emit(level, pos, seen.yaw(), ParticleTypes.FALLING_LAVA, cx + r * Math.sin(a), EprShapes.HOLE_Y - 0.4d,
                    cz + r * Math.cos(a), 0.0d, 0.0d, 0.0d);
        }
        // le bain crache ou le jet tombe
        if (pour > 0.0f && random.nextFloat() < 0.08f + 0.3f * pour) {
            emit(level, pos, seen.yaw(), ParticleTypes.LAVA, cx + (random.nextDouble() - 0.5d) * 6.0d,
                    EprShapes.BATH_Y + 0.5d, cz + (random.nextDouble() - 0.5d) * 6.0d, 0.0d, 0.0d, 0.0d);
        }
        double px = cx + (random.nextDouble() - 0.5d) * 30.0d;
        double pz = cz + (random.nextDouble() - 0.5d) * 30.0d;
        if (seen.melt() == EprCore.Melt.RECUPERATEUR) {
            // la bache noie le corium et bout : de la vapeur monte du puits
            if (random.nextFloat() < 0.35f) {
                emit(level, pos, seen.yaw(), ParticleTypes.CLOUD, px, 26.5d, pz, 0.0d,
                        0.04d + random.nextDouble() * 0.05d, 0.0d);
            }
        } else if (random.nextFloat() < 0.3f) {
            // a sec, le corium ronge le beton : le puits fume, une flamme parfois
            emit(level, pos, seen.yaw(), ParticleTypes.LARGE_SMOKE, px, 26.5d, pz, 0.0d, 0.03d, 0.0d);
            if (random.nextFloat() < 0.25f) {
                emit(level, pos, seen.yaw(), ParticleTypes.FLAME, cx + (random.nextDouble() - 0.5d) * 20.0d,
                        EprShapes.BATH_Y + 0.6d, cz + (random.nextDouble() - 0.5d) * 20.0d, 0.0d, 0.02d, 0.0d);
            }
        }
    }

    /** Une particule, donnee en pixels du repere de la machine (vitesse en blocs par tick), tournee. */
    private static void emit(ClientLevel level, BlockPos pos, float yaw, ParticleOptions type, double x, double y,
                             double z, double vx, double vy, double vz) {
        double rad = Math.toRadians(yaw);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double bx = (x - Epr.CONTROLLER_X * 16.0d) / 16.0d - 0.5d;
        double bz = (z - Epr.CONTROLLER_Z * 16.0d) / 16.0d - 0.5d;
        level.addParticle(type, pos.getX() + 0.5d + bx * cos + bz * sin,
                pos.getY() + (y - Epr.CONTROLLER_Y * 16.0d) / 16.0d, pos.getZ() + 0.5d - bx * sin + bz * cos,
                vx * cos + vz * sin, vy, -vx * sin + vz * cos);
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
        float pour = state.pour;
        float seconds = state.seconds;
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
        if (pour > 0.0f) {
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(POUR), (last, buffer) ->
                    pour(last, buffer, pour, seconds));
        }
        pose.popPose();
    }

    // -- La coulee du corium ------------------------------------------------------------------------

    /** Le jet du fond perce, deux filets aux dechirures (tant qu'il coule fort), et le remous du bain. */
    private static void pour(PoseStack.Pose pose, VertexConsumer buffer, float pour, float seconds) {
        float width = (float) Math.sqrt(pour);
        float sway = 0.25f * (float) Math.sin(seconds * 2.3f);
        float scroll = seconds * POUR_SPEED;
        float r = POUR_R * width;
        stream(pose, buffer, EprShapes.AXIS_X + sway, EprShapes.AXIS_Z + 0.6f * sway, r, EprShapes.POUR_TOP,
                EprShapes.BATH_Y, scroll);
        if (pour > 0.3f) {
            for (int i = 0; i < 2; i++) {
                double a = EprShapes.CRACKS[i];
                float at = EprShapes.HOLE_R + 0.5f;
                stream(pose, buffer, EprShapes.AXIS_X + at * (float) Math.sin(a), EprShapes.AXIS_Z
                        + at * (float) Math.cos(a), TRICKLE_R * width, EprShapes.HOLE_Y + 1.0f, EprShapes.BATH_Y,
                        scroll * 1.3f + 0.37f * i);
            }
        }
        splash(pose, buffer, EprShapes.AXIS_X, EprShapes.AXIS_Z, r + 1.8f * pour, EprShapes.BATH_Y + 0.12f,
                seconds * 0.4f);
    }

    /**
     * Un jet a huit pans, du haut en bas ; sa texture defile vers le bas, coupee a chaque image pour que
     * ses coordonnees restent dans l'image.
     */
    private static void stream(PoseStack.Pose pose, VertexConsumer buffer, float x, float z, float r, float top,
                               float bottom, float scroll) {
        for (int m = 0; m < POUR_SIDES; m++) {
            double a0 = 2.0d * Math.PI * m / POUR_SIDES;
            double a1 = 2.0d * Math.PI * (m + 1) / POUR_SIDES;
            float x0 = x + r * (float) Math.sin(a0);
            float z0 = z + r * (float) Math.cos(a0);
            float x1 = x + r * (float) Math.sin(a1);
            float z1 = z + r * (float) Math.cos(a1);
            float u0 = m / (float) POUR_SIDES;
            float u1 = (m + 1) / (float) POUR_SIDES;
            float y = top;
            float v = -scroll - (float) Math.floor(-scroll);
            while (y > bottom + 1.0e-3f) {
                float next = Math.max(bottom, y - (1.0f - v) * POUR_TILE);
                float vNext = v + (y - next) / POUR_TILE;
                glowing(pose, buffer, x0, next, z0, u0, vNext);
                glowing(pose, buffer, x1, next, z1, u1, vNext);
                glowing(pose, buffer, x1, y, z1, u1, v);
                glowing(pose, buffer, x0, y, z0, u0, v);
                y = next;
                v = vNext >= 1.0f - 1.0e-4f ? 0.0f : vNext;
            }
        }
    }

    /** Le remous ou le jet tombe : un octogone a plat sur le bain, qui tourne lentement. */
    private static void splash(PoseStack.Pose pose, VertexConsumer buffer, float x, float z, float r, float y,
                               float turn) {
        float[] px = new float[POUR_SIDES];
        float[] pz = new float[POUR_SIDES];
        float[] pu = new float[POUR_SIDES];
        float[] pv = new float[POUR_SIDES];
        for (int m = 0; m < POUR_SIDES; m++) {
            double a = turn + 2.0d * Math.PI * m / POUR_SIDES;
            px[m] = x + r * (float) Math.sin(a);
            pz[m] = z + r * (float) Math.cos(a);
            pu[m] = 0.5f + 0.45f * (float) Math.sin(a);
            pv[m] = 0.5f + 0.45f * (float) Math.cos(a);
        }
        for (int m = 0; m + 2 < POUR_SIDES; m += 2) {
            // vu d'en haut, dans le sens des angles : vers le haut
            glowing(pose, buffer, x, y, z, 0.5f, 0.5f);
            glowing(pose, buffer, px[m], y, pz[m], pu[m], pv[m]);
            glowing(pose, buffer, px[m + 1], y, pz[m + 1], pu[m + 1], pv[m + 1]);
            glowing(pose, buffer, px[m + 2], y, pz[m + 2], pu[m + 2], pv[m + 2]);
        }
        glowing(pose, buffer, x, y, z, 0.5f, 0.5f);
        glowing(pose, buffer, px[POUR_SIDES - 2], y, pz[POUR_SIDES - 2], pu[POUR_SIDES - 2], pv[POUR_SIDES - 2]);
        glowing(pose, buffer, px[POUR_SIDES - 1], y, pz[POUR_SIDES - 1], pu[POUR_SIDES - 1], pv[POUR_SIDES - 1]);
        glowing(pose, buffer, px[0], y, pz[0], pu[0], pv[0]);
    }

    /** Un sommet du corium : il luit, la nuit comme le jour. */
    private static void glowing(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u,
                                float v) {
        vertex(pose, buffer, x, y, z, u, v, 0xFFFFFFFF, FULL_BRIGHT);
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
        // toute la machine (les tiges en haut, la coulee en bas), quelle que soit son orientation
        BlockPos pos = epr.getBlockPos();
        return new AABB(pos.getX() - 4.0d, pos.getY(), pos.getZ() - 4.0d, pos.getX() + 5.0d,
                pos.getY() + Epr.HEIGHT, pos.getZ() + 5.0d);
    }
}
