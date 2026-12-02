package fr.atraxterra.dohy.client.fallendor;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Les rayons de lumiere des grottes, ceux de la V13 ({@code MinerLightShafts}) : jusqu'a six colonnes
 * de lumiere, du sol au plafond, devant le joueur, qui s'allument et s'eteignent doucement. Le shader
 * des grottes les dessine (la lumiere dans l'air et la flaque au sol).
 *
 * <p>Toutes les 1,5 a 4 secondes, tant qu'il y en a moins de six, une colonne est cherchee a 6 a 28
 * blocs devant le joueur (a 63 degres pres) : de l'air a hauteur des yeux (ou a moins de 24 blocs
 * dessous), un sol plein et un plafond a moins de 40 blocs, au moins 5 blocs de haut, a plus de 8
 * blocs d'une autre, et rien entre elle et le joueur. Elle vit de 8 a 18 secondes, plus 3,5 pour
 * s'allumer et 4,5 pour s'eteindre ; a plus de 48 blocs, elle disparait.
 */
final class CaveLightShafts {

    static final int MAX = 6;

    private static final Random RANDOM = new Random();
    private static final List<Shaft> SHAFTS = new ArrayList<>();
    private static long next;

    private CaveLightShafts() {
    }

    /** Une colonne : son centre, son sol et son plafond (y), son rayon, sa vie (en millisecondes). */
    record Shaft(double x, double z, double floor, double ceiling, float radius, long start, long end) {

        /** De 0 a 1 : 3,5 s pour s'allumer, 4,5 s pour s'eteindre, adouci. */
        float life(long now) {
            float rise = Math.min(1.0f, (now - start) / 3500.0f);
            float fall = Math.min(1.0f, Math.max(0.0f, (end - now) / 4500.0f));
            float k = Math.min(rise, fall);
            return k * k * (3.0f - 2.0f * k);
        }
    }

    static List<Shaft> shafts() {
        return SHAFTS;
    }

    static void clear() {
        SHAFTS.clear();
        next = 0L;
    }

    /** Retire les colonnes finies ou trop loin ; en cherche une nouvelle si les rayons sont allumes. */
    static void update(ClientLevel level, LocalPlayer player, Vec3 eye, float rays, long now) {
        SHAFTS.removeIf(shaft -> now > shaft.end()
                || (shaft.x() - eye.x) * (shaft.x() - eye.x) + (shaft.z() - eye.z) * (shaft.z() - eye.z) > 2304.0d);
        if (rays <= 0.01f || level == null || player == null || now < next || SHAFTS.size() >= MAX) {
            return;
        }
        next = now + 1500L + RANDOM.nextInt(2500);
        for (int attempt = 0; attempt < MAX; attempt++) {
            double angle = Math.toRadians(player.getYRot() + 90.0d) + (RANDOM.nextDouble() - 0.5d) * 2.2d;
            double distance = 6.0d + RANDOM.nextDouble() * 22.0d;
            int x = Mth.floor(eye.x + Math.cos(angle) * distance);
            int z = Mth.floor(eye.z + Math.sin(angle) * distance);
            Shaft shaft = find(level, player, eye, x, Mth.floor(eye.y), z, now);
            if (shaft != null) {
                SHAFTS.add(shaft);
                return;
            }
        }
    }

    private static Shaft find(ClientLevel level, LocalPlayer player, Vec3 eye, int x, int y, int z, long now) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int open = y;
        while (open > y - 24 && solid(level, cursor.set(x, open, z))) {
            open--;
        }
        if (solid(level, cursor.set(x, open, z))) {
            return null;
        }
        int ceiling = open;
        while (ceiling < open + 40 && !solid(level, cursor.set(x, ceiling, z))) {
            ceiling++;
        }
        int floor = open;
        while (floor > open - 40 && !solid(level, cursor.set(x, floor, z))) {
            floor--;
        }
        if (ceiling >= open + 40 || floor <= open - 40 || ceiling - floor < 5) {
            return null;
        }
        for (Shaft other : SHAFTS) {
            if (Math.abs(other.x() - x) < 8.0d && Math.abs(other.z() - z) < 8.0d) {
                return null;
            }
        }
        double sightY = Math.max(floor + 1.5d, Math.min(ceiling - 1.0d, eye.y));
        HitResult hit = level.clip(new ClipContext(eye, new Vec3(x + 0.5d, sightY, z + 0.5d),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.MISS) {
            return null;
        }
        long life = 8000L + RANDOM.nextInt(10000);
        return new Shaft(x + 0.5d, z + 0.5d, floor + 1.0d, ceiling, 1.1f + RANDOM.nextFloat() * 1.3f, now,
                now + 3500L + life + 4500L);
    }

    /** Un bloc plein, opaque : le sol et le plafond d'une colonne (la roche, pas l'eau ni les plantes). */
    private static boolean solid(ClientLevel level, BlockPos pos) {
        return level.getBlockState(pos).isSolidRender();
    }
}
