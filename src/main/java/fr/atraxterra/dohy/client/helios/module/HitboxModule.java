package fr.atraxterra.dohy.client.helios.module;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.ColorSetting;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Boites de collision ({@code ModuleHitbox} du jar) : le contour des boites des joueurs, des
 * monstres et des autres creatures choisis, de la couleur et de l'epaisseur voulues, et au besoin
 * un trait de deux blocs dans la direction du regard.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class HitboxModule extends HeliosModule {

    public static final HitboxModule INSTANCE = new HitboxModule();
    private static final String LOOK = "Apparence";
    private static final String ENTITIES = "Entites";
    private static final double RANGE = 64.0d;

    private final NumberSetting lineWidth;
    private final ColorSetting color;
    private final BoolSetting lookLine;
    private final BoolSetting players;
    private final BoolSetting monsters;
    private final BoolSetting creatures;

    private record Box(AABB box, Vec3 eye, Vec3 look) {
    }

    private HitboxModule() {
        super("hitbox");
        lineWidth = setting(NumberSetting.create("lineWidth", 2.0d).range(1.0d, 5.0d, 1.0d).name("Epaisseur")
                .section(LOOK).description("Epaisseur du contour des boites, 1 comme Minecraft."));
        color = setting(ColorSetting.create("color", 0xFFFFFFFF).alpha(false).name("Couleur").section(LOOK)
                .description("Couleur du contour des boites de collision."));
        lookLine = setting(BoolSetting.create("lookLine", false).name("Direction du regard").section(LOOK)
                .description("Trait qui part des yeux de l'entite dans la direction ou elle regarde."));
        players = setting(BoolSetting.create("player", true).name("Joueurs").section(ENTITIES)
                .description("Montre la boite de collision des joueurs."));
        monsters = setting(BoolSetting.create("monster", true).name("Monstres").section(ENTITIES)
                .description("Montre la boite de collision des monstres."));
        creatures = setting(BoolSetting.create("creature", true).name("Autres creatures").section(ENTITIES)
                .description("Animaux, villageois et PNJ."));
        name("Boites de collision");
        description("Affiche le contour des boites de collision des joueurs, monstres et creatures choisis.");
        category(HeliosCategory.VISUAL);
    }

    private boolean shown(Entity entity) {
        if (entity instanceof Player) {
            return players.on();
        }
        if (entity instanceof Enemy) {
            return monsters.on();
        }
        return creatures.on();
    }

    @SubscribeEvent
    public static void onSubmit(SubmitCustomGeometryEvent event) {
        HitboxModule module = INSTANCE;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer self = minecraft.player;
        if (!module.active() || level == null || self == null) {
            return;
        }
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        List<Box> boxes = new ArrayList<>();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity.isInvisible() || !module.shown(entity)) {
                continue;
            }
            if (entity == self && minecraft.options.getCameraType().isFirstPerson()) {
                continue;
            }
            if (entity.distanceToSqr(camera) > RANGE * RANGE) {
                continue;
            }
            Vec3 position = entity.getPosition(partial);
            Vec3 shift = position.subtract(entity.position()).subtract(camera);
            AABB box = entity.getBoundingBox().move(shift);
            Vec3 eye = null;
            Vec3 look = null;
            if (module.lookLine.on()) {
                eye = position.add(0.0d, living.getEyeHeight(), 0.0d).subtract(camera);
                look = entity.getViewVector(partial).scale(2.0d);
            }
            boxes.add(new Box(box, eye, look));
        }
        if (boxes.isEmpty()) {
            return;
        }
        int color = module.color.color() | 0xFF000000;
        float width = module.lineWidth.floatValue();
        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), RenderTypes.lines(),
                (pose, buffer) -> {
                    for (Box box : boxes) {
                        box(pose, buffer, box.box(), color, width);
                        if (box.eye() != null) {
                            line(pose, buffer, box.eye(), box.eye().add(box.look()), color, width);
                        }
                    }
                });
    }

    private static void box(PoseStack.Pose pose, VertexConsumer buffer, AABB box, int color, float width) {
        double x0 = box.minX;
        double y0 = box.minY;
        double z0 = box.minZ;
        double x1 = box.maxX;
        double y1 = box.maxY;
        double z1 = box.maxZ;
        double[][] edges = {
            {x0, y0, z0, x1, y0, z0}, {x0, y0, z1, x1, y0, z1}, {x0, y1, z0, x1, y1, z0}, {x0, y1, z1, x1, y1, z1},
            {x0, y0, z0, x0, y1, z0}, {x1, y0, z0, x1, y1, z0}, {x0, y0, z1, x0, y1, z1}, {x1, y0, z1, x1, y1, z1},
            {x0, y0, z0, x0, y0, z1}, {x1, y0, z0, x1, y0, z1}, {x0, y1, z0, x0, y1, z1}, {x1, y1, z0, x1, y1, z1}
        };
        for (double[] edge : edges) {
            line(pose, buffer, new Vec3(edge[0], edge[1], edge[2]), new Vec3(edge[3], edge[4], edge[5]), color, width);
        }
    }

    private static void line(PoseStack.Pose pose, VertexConsumer buffer, Vec3 from, Vec3 to, int color, float width) {
        Vec3 normal = to.subtract(from).normalize();
        buffer.addVertex(pose, (float) from.x, (float) from.y, (float) from.z).setColor(color)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z).setLineWidth(width);
        buffer.addVertex(pose, (float) to.x, (float) to.y, (float) to.z).setColor(color)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z).setLineWidth(width);
    }
}
