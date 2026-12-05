package fr.atraxterra.dohy.teammate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * Ce que son proprietaire montre du regard, comme on pointe du doigt : le bloc qu'il vise
 * (« ouvre ca », « casse ce bloc », « va la »), ou le vehicule qu'il regarde (« monte dans ce
 * bateau »). Le regard porte a quarante-huit blocs ; un mur l'arrete.
 */
final class BotPoint {

    /** Jusqu'ou porte le regard. */
    static final double RANGE = 48.0d;

    private BotPoint() {
    }

    /** Le bloc qu'il regarde (null : le ciel, ou plus loin que la portee). */
    static BlockHitResult block(ServerPlayer owner) {
        HitResult hit = owner.pick(RANGE, 1.0f, false);
        return hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? block : null;
    }

    /** L'entite qu'il regarde parmi celles qui conviennent, devant le premier bloc qui cache la vue. */
    static Entity entity(ServerPlayer owner, Predicate<Entity> wanted) {
        Vec3 eye = owner.getEyePosition();
        double range = RANGE;
        BlockHitResult wall = block(owner);
        if (wall != null) {
            range = Math.min(range, wall.getLocation().distanceTo(eye) + 0.25d);
        }
        Vec3 end = eye.add(owner.getLookAngle().scale(range));
        Entity best = null;
        double nearest = Double.MAX_VALUE;
        for (Entity entity : owner.level().getEntities(owner, new AABB(eye, end).inflate(1.0d),
                found -> found != owner && wanted.test(found))) {
            AABB box = entity.getBoundingBox().inflate(0.3d);
            Optional<Vec3> hit = box.clip(eye, end);
            double distance = box.contains(eye) ? 0.0d : hit.map(eye::distanceToSqr).orElse(Double.MAX_VALUE);
            if (distance < nearest) {
                nearest = distance;
                best = entity;
            }
        }
        return best;
    }

    /**
     * L'endroit montre pour s'y tenir (« va la ») : sur le bloc vise s'il regarde le sol, devant la
     * face visee sinon (un mur, un coffre), puis le sol sur le plus proche (null : rien ou se tenir).
     */
    static BlockPos spot(ServerLevel level, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        BlockPos at = hit.getDirection() == Direction.UP ? pos.above() : pos.relative(hit.getDirection());
        return BotWork.safeNear(level, at, 2);
    }

    /** Un vehicule ou l'on s'assied : un bateau, un radeau, un wagonnet. */
    static boolean vehicle(Entity entity) {
        return entity instanceof AbstractBoat || entity instanceof Minecart;
    }

    /** Les places d'un vehicule : deux dans un bateau, une dans un bateau a coffre ou un wagonnet. */
    static int seats(Entity vehicle) {
        return vehicle instanceof AbstractBoat && !(vehicle instanceof AbstractChestBoat) ? 2 : 1;
    }

    /** Il reste une place dans ce vehicule. */
    static boolean free(Entity vehicle) {
        return vehicle.isAlive() && vehicle.getPassengers().size() < seats(vehicle);
    }

    /** Son nom, pour le dire : « le bateau », « le radeau », « le wagonnet ». */
    static String name(Entity vehicle) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.getType()).getPath();
        return id.contains("raft") ? "le radeau" : vehicle instanceof Minecart ? "le wagonnet" : "le bateau";
    }
}
