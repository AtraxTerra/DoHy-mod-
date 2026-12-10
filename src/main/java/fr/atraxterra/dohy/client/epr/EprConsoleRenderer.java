package fr.atraxterra.dohy.client.epr;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.atraxterra.dohy.nuclear.epr.EprConsole;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleBlock;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleShapes;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleState;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Le pupitre de conduite, vivant : ses sept ecrans montrent le reacteur en direct, comme ceux du
 * pupitre du RBMK de NTM, et les touches de son plan incline s'allument selon son etat.
 *
 * <ul>
 *   <li>Le grand ecran : la carte du coeur, assemblage par assemblage (sa couleur : sa puissance), une
 *       barre par grappe (sa couleur : son groupe ; sa longueur : son insertion), l'etat et la
 *       puissance en tete, le bore, le xenon, les deux familles de grappes, l'alarme en bas.</li>
 *   <li>Les six petits : les six ecrans de mesure du pupitre, leur valeur en grand ; celui de la
 *       puissance trace sa courbe.</li>
 *   <li>Les touches : vertes en marche, ambre a l'arret (et fixes en pilotage manuel), rouges en
 *       alarme ; un cadre rouge clignote autour du grand ecran pendant un arret d'urgence.</li>
 * </ul>
 *
 * <p>L'etat arrive chaque seconde ({@code EprConsoleNet.Live}) aux joueurs a moins de 32 blocs. L'image
 * des ecrans est une texture par pupitre ({@link EprConsoleDisplay}), repeinte au tick du client, pas
 * pendant le rendu ; sans etat (pupitre sans reacteur, joueur trop loin), les ecrans peints du modele
 * restent seuls. Les ecrans luisent : ils se dessinent a pleine lumiere.
 */
public class EprConsoleRenderer implements BlockEntityRenderer<EprConsoleBlockEntity, EprConsoleRenderer.State> {

    private static final int FULL_BRIGHT = 0xF000F0;
    /** Les ecrans vivants se posent un rien devant les ecrans peints. */
    private static final float LIFT = 0.04f;
    /** Une texture sert tant que son pupitre est dessine ; dix secondes apres, elle est rendue. */
    private static final long KEEP_TICKS = 200L;

    private static final int GREEN = 0xFF8CFFB0;
    private static final int AMBER = 0xFFFFE08A;
    private static final int RED = 0xFFFF8A7A;
    private static final int ALERT = 0xFFFF3B2B;

    /** Ce qu'un pupitre demande au tick du client : son etat a peindre. */
    private record Wanted(EprConsoleState state, int version, EprConsoleBlock.Etat etat, long seen) {
    }

    private static final Map<BlockPos, Wanted> WANTED = new ConcurrentHashMap<>();
    private static final Map<BlockPos, EprConsoleDisplay> DISPLAYS = new ConcurrentHashMap<>();
    private static long clock;

    public EprConsoleRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static final class State extends BlockEntityRenderState {
        BlockPos pos = BlockPos.ZERO;
        float yaw;
        float seconds;
        boolean on;
        boolean manual;
        EprConsoleBlock.Etat etat = EprConsoleBlock.Etat.ETEINT;
        Identifier texture;
    }

    /** L'etat des ecrans, d'apres ce que le serveur a envoye : comme celui que le serveur donne au mur. */
    static EprConsoleBlock.Etat etat(EprConsoleState live) {
        if (!live.linked()) {
            return EprConsoleBlock.Etat.ETEINT;
        }
        return switch (live.mode()) {
            case MARCHE -> live.flag(EprConsoleState.FLAG_BORON) ? EprConsoleBlock.Etat.ALARME
                    : EprConsoleBlock.Etat.MARCHE;
            case AU -> EprConsoleBlock.Etat.ALARME;
            default -> live.flag(EprConsoleState.FLAG_DAMAGED) ? EprConsoleBlock.Etat.ALARME
                    : EprConsoleBlock.Etat.ARRET;
        };
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(EprConsoleBlockEntity console, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderState.extractBase(console, state, crumbling);
        BlockPos pos = console.getBlockPos().immutable();
        EprConsoleState live = console.live();
        Direction facing = console.getBlockState().hasProperty(EprConsoleBlock.FACING)
                ? console.getBlockState().getValue(EprConsoleBlock.FACING) : Direction.NORTH;
        long time = console.getLevel() == null ? 0L : console.getLevel().getGameTime();
        state.pos = pos;
        state.yaw = 180.0f - facing.toYRot();
        state.seconds = (time % 24_000L + partialTick) / 20.0f;
        state.on = live.linked() && console.liveFresh();
        state.manual = live.manual() && live.mode() == EprCore.Mode.MARCHE;
        state.etat = state.on ? etat(live) : EprConsoleBlock.Etat.ETEINT;
        state.texture = null;
        if (state.on) {
            WANTED.put(pos, new Wanted(live, console.liveVersion(), state.etat, clock));
            EprConsoleDisplay display = DISPLAYS.get(pos);
            state.texture = display == null ? null : display.id();
        }
    }

    /**
     * Au tick du client : peint les images demandees, rend celles des pupitres qu'on ne dessine plus.
     * Les textures ne se touchent qu'ici, jamais pendant le rendu.
     */
    public static void tick() {
        clock++;
        Iterator<Map.Entry<BlockPos, Wanted>> wanted = WANTED.entrySet().iterator();
        while (wanted.hasNext()) {
            Map.Entry<BlockPos, Wanted> entry = wanted.next();
            Wanted want = entry.getValue();
            if (clock - want.seen() > KEEP_TICKS) {
                wanted.remove();
                EprConsoleDisplay old = DISPLAYS.remove(entry.getKey());
                if (old != null) {
                    old.release();
                }
                continue;
            }
            DISPLAYS.computeIfAbsent(entry.getKey(), EprConsoleDisplay::new)
                    .update(want.state(), want.version(), want.etat());
        }
    }

    /** En quittant le monde : toutes les textures sont rendues. */
    public static void clear() {
        WANTED.clear();
        for (EprConsoleDisplay display : DISPLAYS.values()) {
            display.release();
        }
        DISPLAYS.clear();
    }

    /** Le nombre de pupitres dont l'image est tenue a jour (pour les essais). */
    public static int displays() {
        return DISPLAYS.size();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        Identifier texture = state.texture;
        if (!state.on || texture == null) {
            return;
        }
        EprConsoleBlock.Etat etat = state.etat;
        boolean manual = state.manual;
        float seconds = state.seconds;
        pose.pushPose();
        pose.translate(0.5f, 0.0f, 0.5f);
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw));
        pose.translate(-0.5f, 0.0f, -0.5f);
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture), (last, buffer) -> {
            screens(last, buffer);
            lamps(last, buffer, etat, manual, seconds);
        });
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(EprConsoleBlockEntity console) {
        BlockPos pos = console.getBlockPos();
        return new AABB(pos.getX() - 3.0d, pos.getY(), pos.getZ() - 3.0d, pos.getX() + 4.0d,
                pos.getY() + EprConsole.HEIGHT, pos.getZ() + 4.0d);
    }

    // -- Les ecrans ----------------------------------------------------------------------------------

    /** Un pixel du repere de la machine, en blocs depuis le coin de la case de commande. */
    private static float bx(float x) {
        return (x - EprConsole.CONTROLLER_X * 16.0f) / 16.0f;
    }

    private static void screens(PoseStack.Pose pose, VertexConsumer buffer) {
        float w = EprConsolePainter.WIDTH;
        float h = EprConsolePainter.HEIGHT;
        float[] big = EprConsoleShapes.SCREEN;
        wall(pose, buffer, big[0], big[1], big[2], big[3], big[4] - LIFT, 0.0f, 0.0f, EprConsolePainter.BIG_W / w,
                EprConsolePainter.BIG_H / h, -1);
        float[] side = EprConsoleShapes.SIDE_SCREENS;
        for (int screen = 0; screen < EprConsoleState.SCREENS; screen++) {
            float u0 = (screen / 3) * EprConsolePainter.SMALL_W / w;
            float v0 = (EprConsolePainter.SMALL_Y + (screen % 3) * EprConsolePainter.SMALL_H) / h;
            wall(pose, buffer, side[screen * 4], side[screen * 4 + 1], side[screen * 4 + 2], side[screen * 4 + 3],
                    EprConsoleShapes.SIDE_Z - LIFT, u0, v0, u0 + EprConsolePainter.SMALL_W / w,
                    v0 + EprConsolePainter.SMALL_H / h, -1);
        }
    }

    /**
     * Un rectangle du mur, face a l'operateur (pixels du repere de la machine) : vu de face, la gauche
     * est du cote des grands x, et l'image s'y pose de gauche a droite.
     */
    private static void wall(PoseStack.Pose pose, VertexConsumer buffer, float x0, float y0, float x1, float y1,
                             float z, float u0, float v0, float u1, float v1, int color) {
        float zb = z / 16.0f;
        vertex(pose, buffer, bx(x1), y1 / 16.0f, zb, u0, v0, color);
        vertex(pose, buffer, bx(x1), y0 / 16.0f, zb, u0, v1, color);
        vertex(pose, buffer, bx(x0), y0 / 16.0f, zb, u1, v1, color);
        vertex(pose, buffer, bx(x0), y1 / 16.0f, zb, u1, v0, color);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v,
                               int color) {
        // la normale vers le haut : l'ecran ne s'assombrit pas selon son orientation
        buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT).setNormal(pose, 0.0f, 1.0f, 0.0f);
    }

    // -- Les voyants ---------------------------------------------------------------------------------

    private static final float WHITE_U = (EprConsolePainter.WHITE_X + 0.5f) / EprConsolePainter.WIDTH;
    private static final float WHITE_V = (EprConsolePainter.WHITE_Y + 0.5f) / EprConsolePainter.HEIGHT;

    /** Un rectangle uni du mur (un voyant, un cadre). */
    private static void plain(PoseStack.Pose pose, VertexConsumer buffer, float x0, float y0, float x1, float y1,
                              float z, int color) {
        wall(pose, buffer, x0, y0, x1, y1, z, WHITE_U, WHITE_V, WHITE_U, WHITE_V, color);
    }

    /** Un point d'un module du plan incline, donne dans son decor (u, v de 0 a 16), en blocs. */
    private static float[] onDesk(int module, float u, float v) {
        float[] desk = EprConsoleShapes.DESK;
        float run = desk[2] - desk[0];
        float rise = desk[3] - desk[1];
        float length = (float) Math.hypot(run, rise);
        float x = module * 16.0f + 15.0f - u / 16.0f * 14.0f;
        float z = desk[5] - v / 16.0f * (desk[5] - desk[4]);
        float y = desk[1] + (z - desk[0]) * rise / run;
        float lift = 0.14f;
        return new float[] {bx(x), (y + run / length * lift) / 16.0f, (z - rise / length * lift) / 16.0f};
    }

    /** Une touche du plan incline, allumee : un carre de couleur par-dessus sa peinture. */
    private static void key(PoseStack.Pose pose, VertexConsumer buffer, int module, float u, float v, float size,
                            int color) {
        float[] a = onDesk(module, u, v);
        float[] b = onDesk(module, u, v + size);
        float[] c = onDesk(module, u + size, v + size);
        float[] d = onDesk(module, u + size, v);
        vertex(pose, buffer, a[0], a[1], a[2], WHITE_U, WHITE_V, color);
        vertex(pose, buffer, b[0], b[1], b[2], WHITE_U, WHITE_V, color);
        vertex(pose, buffer, c[0], c[1], c[2], WHITE_U, WHITE_V, color);
        vertex(pose, buffer, d[0], d[1], d[2], WHITE_U, WHITE_V, color);
    }

    /**
     * Les touches et les voyants, selon l'etat : a l'arret l'ambre clignote lentement ; en marche le
     * vert reste allume (et l'ambre, fixe, dit le pilotage manuel) ; en alarme le rouge clignote vite,
     * et un cadre rouge bat autour du grand ecran.
     */
    private static void lamps(PoseStack.Pose pose, VertexConsumer buffer, EprConsoleBlock.Etat etat, boolean manual,
                              float seconds) {
        boolean alert = etat == EprConsoleBlock.Etat.ALARME;
        boolean fast = seconds % 0.5f < 0.25f;
        for (int module = 0; module < EprConsole.WIDTH; module++) {
            boolean centre = module == EprConsole.CONTROLLER_X;
            boolean green = etat == EprConsoleBlock.Etat.MARCHE
                    && (seconds * (1.0f + 0.13f * module) + module * 0.7f) % 2.3f > 0.2f;
            boolean amber = alert || manual
                    || etat == EprConsoleBlock.Etat.ARRET && (seconds + module * 0.37f) % 1.2f < 0.6f;
            boolean red = alert && fast;
            if (centre) {
                // la rangee de touches sous l'arret d'urgence : verte, ambre, rouge
                lamp(pose, buffer, module, 1.4f + 1.95f, 12.8f, 1.5f, green, GREEN);
                lamp(pose, buffer, module, 1.4f + 3.0f * 1.95f, 12.8f, 1.5f, amber, AMBER);
                lamp(pose, buffer, module, 1.4f + 5.0f * 1.95f, 12.8f, 1.5f, red, RED);
            } else {
                lamp(pose, buffer, module, 1.5f, 7.6f, 1.6f, green, GREEN);
                lamp(pose, buffer, module, 1.5f + 4.0f * 2.25f, 10.2f, 1.6f, green, GREEN);
                lamp(pose, buffer, module, 1.5f + 3.0f * 2.25f, 7.6f, 1.6f, amber, AMBER);
                lamp(pose, buffer, module, 1.5f + 2.25f, 10.2f, 1.6f, amber, AMBER);
                lamp(pose, buffer, module, 1.5f + 5.0f * 2.25f, 7.6f, 1.6f, red, RED);
                lamp(pose, buffer, module, 1.5f + 3.0f * 2.25f, 10.2f, 1.6f, red, RED);
            }
        }
        float[] big = EprConsoleShapes.SCREEN;
        float z = big[4] - 2.0f * LIFT;
        // le temoin du direct : un point qui bat chaque seconde, au coin du grand ecran
        if (seconds % 1.0f < 0.5f) {
            plain(pose, buffer, big[0] + 0.35f, big[1] + 0.35f, big[0] + 0.9f, big[1] + 0.9f, z,
                    alert ? ALERT : GREEN);
        }
        if (alert && fast) {
            float t = 0.3f;
            plain(pose, buffer, big[0], big[3] - t, big[2], big[3], z, ALERT);
            plain(pose, buffer, big[0], big[1], big[2], big[1] + t, z, ALERT);
            plain(pose, buffer, big[0], big[1], big[0] + t, big[3], z, ALERT);
            plain(pose, buffer, big[2] - t, big[1], big[2], big[3], z, ALERT);
        }
    }

    private static void lamp(PoseStack.Pose pose, VertexConsumer buffer, int module, float u, float v, float size,
                             boolean lit, int color) {
        if (lit) {
            key(pose, buffer, module, u, v, size, color);
        }
    }
}
