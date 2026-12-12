package fr.atraxterra.dohy.client.teammate;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.atraxterra.dohy.teammate.SiteJob;
import fr.atraxterra.dohy.teammate.SiteMark;
import fr.atraxterra.dohy.teammate.SiteTool;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * La zone de l'outil de chantier, chez le client, tant que l'outil est dans le sac : le contour des
 * coins (jaune, un seul coin pose : son cube), et le chantier en cours du coequipier — son contour
 * (rouge pour creuser, bleu pour batir) et, pour batir, chaque bloc encore a poser, translucide, dans
 * une coque bleue (une coque rouge : un autre bloc a casser d'abord).
 *
 * <p>Tout se lit chez le client : l'outil porte la zone et la copie du chantier, le monde du client dit
 * ce qui est fait. Les cases se recalculent deux fois par seconde, pas a chaque image.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class SiteRenderer {

    private static final int FULL_BRIGHT = 0xF000F0;
    private static final double DRAW = 48.0d;
    /** Les cases dessinees au plus (les plus proches). */
    private static final int CELLS = 1500;

    private static final int CORNER = 0xC0FFD02E;
    private static final int ZONE = 0xB0FFFFFF;
    private static final int DIGGING = 0xC8FF4A3A;
    private static final int BUILDING = 0xC84FA3FF;
    private static final int TO_PLACE_BLOCK = 0x80FFFFFF;
    private static final int TO_PLACE_SHELL = 0x504FA3FF;
    private static final int TO_REMOVE = 0x90FF3030;

    /** Les cases a dessiner, recalculees toutes les dix images au plus. */
    private static List<Cell> cached = List.of();
    private static SiteJob cachedJob;
    private static long cachedAt = -100L;

    private record Cell(BlockPos pos, boolean replace) {
    }

    private record Quad(float x0, float y0, float z0, float x1, float y1, float z1, TextureAtlasSprite sprite,
                        int color, boolean flat) {
    }

    private SiteRenderer() {
    }

    @SubscribeEvent
    public static void onSubmit(SubmitCustomGeometryEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null) {
            return;
        }
        ItemStack tool = SiteTool.find(player);
        if (tool.isEmpty()) {
            return;
        }
        SiteMark mark = SiteTool.mark(tool);
        String dimension = level.dimension().identifier().toString();
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        TextureAtlasSprite white = minecraft.getModelManager().getBlockStateModelSet()
                .getParticleMaterial(Blocks.CONCRETE.pick(DyeColor.WHITE).defaultBlockState()).sprite();
        List<Quad> quads = new ArrayList<>();
        if (mark.dimension().equals(dimension) && mark.first().isPresent()) {
            BlockPos a = mark.first().get();
            BlockPos b = mark.second().orElse(a);
            outline(quads, a, b, camera, white, mark.complete() ? ZONE : CORNER, 0.03f);
        }
        mark.job().ifPresent(job -> {
            if (!job.dimension().equals(dimension)) {
                return;
            }
            outline(quads, job.min(), job.max(), camera, white, job.shape().builds() ? BUILDING : DIGGING, 0.045f);
            if (job.shape().builds()) {
                cells(minecraft, level, player, job, camera, white, quads);
            }
        });
        if (quads.isEmpty()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        RenderType type = RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS);
        event.getSubmitNodeCollector().submitCustomGeometry(pose, type, (last, buffer) -> {
            for (Quad quad : quads) {
                box(last, buffer, quad);
            }
        });
    }

    /** Les blocs encore a poser (les plus proches), recalcules toutes les dix images. */
    private static void cells(Minecraft minecraft, ClientLevel level, LocalPlayer player, SiteJob job, Vec3 camera,
                              TextureAtlasSprite white, List<Quad> quads) {
        long now = level.getGameTime();
        if (!job.equals(cachedJob) || now - cachedAt >= 10L || now < cachedAt) {
            cachedJob = job;
            cachedAt = now;
            List<Cell> found = new ArrayList<>();
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            Vec3 eye = player.getEyePosition();
            for (int y = job.min().getY(); y <= job.max().getY(); y++) {
                for (int x = job.min().getX(); x <= job.max().getX(); x++) {
                    for (int z = job.min().getZ(); z <= job.max().getZ(); z++) {
                        at.set(x, y, z);
                        if (at.distToCenterSqr(eye) > DRAW * DRAW) {
                            continue;
                        }
                        SiteJob.Status status = job.status(level, at);
                        if (status == SiteJob.Status.TO_PLACE || status == SiteJob.Status.TO_REPLACE) {
                            found.add(new Cell(at.immutable(), status == SiteJob.Status.TO_REPLACE));
                        }
                    }
                }
            }
            found.sort(Comparator.comparingDouble(cell -> cell.pos().distToCenterSqr(eye)));
            cached = found.size() > CELLS ? List.copyOf(found.subList(0, CELLS)) : found;
        }
        BlockState display = job.target().defaultBlockState();
        TextureAtlasSprite sprite = minecraft.getModelManager().getBlockStateModelSet().getParticleMaterial(display)
                .sprite();
        for (Cell cell : cached) {
            float x = (float) (cell.pos().getX() - camera.x);
            float y = (float) (cell.pos().getY() - camera.y);
            float z = (float) (cell.pos().getZ() - camera.z);
            if (cell.replace()) {
                quads.add(cube(x, y, z, -0.008f, white, TO_REMOVE, true));
            } else {
                quads.add(cube(x, y, z, 0.12f, sprite, TO_PLACE_BLOCK, false));
                quads.add(cube(x, y, z, 0.04f, white, TO_PLACE_SHELL, true));
            }
        }
    }

    private static Quad cube(float x, float y, float z, float inset, TextureAtlasSprite sprite, int color,
                             boolean flat) {
        return new Quad(x + inset, y + inset, z + inset, x + 1.0f - inset, y + 1.0f - inset, z + 1.0f - inset, sprite,
                color, flat);
    }

    /** Les douze aretes de la boite entre deux blocs (compris), en baguettes fines. */
    private static void outline(List<Quad> quads, BlockPos a, BlockPos b, Vec3 camera, TextureAtlasSprite white,
                                int color, float half) {
        float x0 = (float) (Math.min(a.getX(), b.getX()) - camera.x) - 0.01f;
        float y0 = (float) (Math.min(a.getY(), b.getY()) - camera.y) - 0.01f;
        float z0 = (float) (Math.min(a.getZ(), b.getZ()) - camera.z) - 0.01f;
        float x1 = (float) (Math.max(a.getX(), b.getX()) + 1 - camera.x) + 0.01f;
        float y1 = (float) (Math.max(a.getY(), b.getY()) + 1 - camera.y) + 0.01f;
        float z1 = (float) (Math.max(a.getZ(), b.getZ()) + 1 - camera.z) + 0.01f;
        for (float y : new float[]{y0, y1}) {
            for (float z : new float[]{z0, z1}) {
                quads.add(new Quad(x0, y - half, z - half, x1, y + half, z + half, white, color, true));
            }
        }
        for (float x : new float[]{x0, x1}) {
            for (float z : new float[]{z0, z1}) {
                quads.add(new Quad(x - half, y0, z - half, x + half, y1, z + half, white, color, true));
            }
        }
        for (float x : new float[]{x0, x1}) {
            for (float y : new float[]{y0, y1}) {
                quads.add(new Quad(x - half, y - half, z0, x + half, y + half, z1, white, color, true));
            }
        }
    }

    // -- Une boite --------------------------------------------------------------------------------------

    private static void box(PoseStack.Pose pose, VertexConsumer buffer, Quad quad) {
        float x0 = quad.x0();
        float y0 = quad.y0();
        float z0 = quad.z0();
        float x1 = quad.x1();
        float y1 = quad.y1();
        float z1 = quad.z1();
        TextureAtlasSprite sprite = quad.sprite();
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        boolean flat = quad.flat();
        if (flat) {
            // une couleur unie : toute la boite prend le centre de la texture
            float u = (u0 + u1) / 2.0f;
            float v = (v0 + v1) / 2.0f;
            u0 = u;
            u1 = u;
            v0 = v;
            v1 = v;
        }
        int color = quad.color();
        face(pose, buffer, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, u0, v0, u1, v1, color, 0, 1, 0);
        face(pose, buffer, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, u0, v0, u1, v1, color, 0, flat ? 1 : -1, 0);
        face(pose, buffer, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, u0, v0, u1, v1, color, 0, flat ? 1 : 0,
                flat ? 0 : 1);
        face(pose, buffer, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, u0, v0, u1, v1, color, 0, flat ? 1 : 0,
                flat ? 0 : -1);
        face(pose, buffer, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, u0, v0, u1, v1, color, flat ? 0 : 1,
                flat ? 1 : 0, 0);
        face(pose, buffer, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, u0, v0, u1, v1, color, flat ? 0 : -1,
                flat ? 1 : 0, 0);
    }

    private static void face(PoseStack.Pose pose, VertexConsumer buffer,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float u0, float v0, float u1, float v1, int color, float nx, float ny, float nz) {
        vertex(pose, buffer, ax, ay, az, u0, v0, color, nx, ny, nz);
        vertex(pose, buffer, bx, by, bz, u0, v1, color, nx, ny, nz);
        vertex(pose, buffer, cx, cy, cz, u1, v1, color, nx, ny, nz);
        vertex(pose, buffer, dx, dy, dz, u1, v0, color, nx, ny, nz);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v,
                               int color, float nx, float ny, float nz) {
        buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT).setNormal(pose, nx, ny, nz);
    }
}
