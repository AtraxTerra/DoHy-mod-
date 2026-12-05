package fr.atraxterra.dohy.teammate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * La marche du coequipier. Un joueur n'a pas de navigation : le chemin est calcule par celle d'un
 * zombie « pilote » (jamais pose dans le monde, de la meme taille qu'un joueur), puis suivi en
 * tenant les touches d'un joueur : avancer, tourner, sauter, courir. Il ouvre les portes en bois et
 * les portillons qui sont sur sa route (le chemin du pilote passe par un portillon ferme comme par
 * une porte), et les referme derriere lui, comme un joueur bien eleve.
 */
final class BotNavigator {

    /** La distance de recherche d'un chemin. */
    private static final double RANGE = 64.0d;

    private final BotPlayer bot;
    private Zombie pilot;
    /** La navigation du pilote, a soi : elle sait passer les portillons. */
    private PilotNavigation pilotNav;
    private Path path;
    private BlockPos goal;
    private boolean run;
    /** Ticks depuis le calcul du chemin : il se refait toutes les deux secondes. */
    private int age;
    private Vec3 checkFrom = Vec3.ZERO;
    private int checkTicks;
    private int stuck;
    /** Demandes de chemin de suite sans chemin complet. */
    private int failures;
    private int doorCooldown;
    /** Le dernier pas (droit sur le point) : vers ou, le plus pres atteint, depuis quand sans approcher. */
    private Vec3 stepTarget;
    private double stepBest;
    private int stepTicks;
    private int stepCooldown;
    /** Un dernier pas demande a ce tick (sinon ses touches sont relachees). */
    private boolean stepped;
    /** Les portes et portillons qu'il a ouverts en passant : il les referme une fois passe. */
    private final List<BlockPos> opened = new ArrayList<>();

    BotNavigator(BotPlayer bot) {
        this.bot = bot;
    }

    /** Va vers ce point et s'arrete a cette distance ; vrai s'il y est deja. */
    boolean moveTo(Vec3 target, double stop, boolean sprint) {
        if (bot.position().distanceToSqr(target) <= stop * stop) {
            stop();
            return true;
        }
        run = sprint;
        if (lastStep(target)) {
            return false;
        }
        BlockPos block = BlockPos.containing(target);
        boolean renew = path == null || goal == null || goal.distSqr(block) > 2.25d || age > 40 || stuck >= 2
                || path.isDone();
        if (renew) {
            compute(block);
        }
        return false;
    }

    boolean moving() {
        return path != null && !path.isDone();
    }

    int failures() {
        return failures;
    }

    void forgetFailures() {
        failures = 0;
        stuck = 0;
    }

    void stop() {
        path = null;
        goal = null;
        bot.zza = 0.0f;
        bot.xxa = 0.0f;
        bot.setSprinting(false);
        bot.setJumping(bot.isInWater() || bot.isInLava());
    }

    /**
     * Le dernier pas, droit sur le point : le chemin du pilote s'arrete a un bloc pres (assez pour
     * un coffre, pas pour la case exacte d'une galerie). Un pas qui n'approche plus (un obstacle
     * entre les deux) : retour au chemin, et cela compte comme un echec. Vrai s'il fait ce pas.
     */
    private boolean lastStep(Vec3 target) {
        double dx = target.x - bot.getX();
        double dz = target.z - bot.getZ();
        double dy = target.y - bot.getY();
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (stepCooldown > 0 || flat >= 1.5d || Math.abs(dy) >= 0.5d || !bot.onGround()) {
            stepTarget = null;
            return false;
        }
        if (stepTarget == null || stepTarget.distanceToSqr(target) > 0.01d) {
            stepTarget = target;
            stepBest = Double.MAX_VALUE;
            stepTicks = 0;
        }
        if (flat < stepBest - 0.02d) {
            stepBest = flat;
            stepTicks = 0;
        } else if (++stepTicks > 20) {
            failures++;
            stepCooldown = 60;
            stepTarget = null;
            return false;
        }
        path = null;
        goal = null;
        stepped = true;
        steer(dx, dz, dy, flat);
        bot.setSprinting(false);
        bot.zza = Math.min(bot.zza, (float) Math.max(0.3d, flat));
        return true;
    }

    private void compute(BlockPos target) {
        // en l'air (un saut), on attend de retomber : le chemin partirait du vide
        if (!bot.onGround() && !bot.isInWater() && !bot.isInLava()) {
            return;
        }
        Zombie zombie = pilot();
        age = 0;
        stuck = 0;
        goal = target;
        if (zombie == null) {
            path = null;
            failures++;
            return;
        }
        zombie.snapTo(bot.getX(), bot.getY(), bot.getZ(), bot.getYRot(), 0.0f);
        zombie.setOnGround(true);
        Path found = pilotNav.createPath(target, 1);
        if (found == null || found.getNodeCount() == 0) {
            path = null;
            failures++;
            return;
        }
        failures = found.canReach() ? 0 : failures + 1;
        path = found;
    }

    private Zombie pilot() {
        if (pilot != null && pilot.level() == bot.level()) {
            return pilot;
        }
        // sans les verifications d'apparition : en paisible, un zombie « ne peut pas apparaitre », et
        // le pilote (jamais pose dans le monde) manquait ; le coequipier ne marchait plus du tout
        Zombie fresh = EntityTypes.ZOMBIE.create(bot.level(),
                new EntitySpawnRequest(EntitySpawnReason.TRIGGERED, true));
        if (fresh == null) {
            return null;
        }
        AttributeInstance range = fresh.getAttribute(Attributes.FOLLOW_RANGE);
        if (range != null) {
            range.setBaseValue(RANGE);
        }
        fresh.getNavigation().setCanOpenDoors(true);
        // sa propre navigation, creee apres la portee : elle compte ses noeuds d'apres les 64 blocs
        pilotNav = new PilotNavigation(fresh, bot.level());
        pilotNav.setCanOpenDoors(true);
        pilot = fresh;
        return fresh;
    }

    /** Un tick de marche : les touches du coequipier vers le prochain point du chemin. */
    void tick() {
        age++;
        if (doorCooldown > 0) {
            doorCooldown--;
        }
        if (stepCooldown > 0) {
            stepCooldown--;
        }
        // arrive ou en route : ce qu'il a ouvert en passant se referme derriere lui
        closeBehind();
        if (path == null || path.isDone()) {
            if (path != null) {
                stop();
            } else if (!stepped) {
                bot.zza = 0.0f;
                bot.xxa = 0.0f;
            }
            stepped = false;
            return;
        }
        stepped = false;
        Vec3 next = path.getNextEntityPos(bot);
        double dx = next.x - bot.getX();
        double dz = next.z - bot.getZ();
        double dy = next.y - bot.getY();
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 0.45d && Math.abs(dy) < 1.0d) {
            path.advance();
            if (path.isDone()) {
                stop();
                return;
            }
            next = path.getNextEntityPos(bot);
            dx = next.x - bot.getX();
            dz = next.z - bot.getZ();
            dy = next.y - bot.getY();
            flat = Math.sqrt(dx * dx + dz * dz);
        }
        steer(dx, dz, dy, flat);
        openDoor();
        watch();
    }

    private void steer(double dx, double dz, double dy, double flat) {
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
        float turned = Mth.approachDegrees(bot.getYRot(), yaw, 45.0f);
        bot.setYRot(turned);
        bot.setYHeadRot(turned);
        bot.setXRot(Mth.approach(bot.getXRot(), 8.0f, 6.0f));
        // un virage serre se prend au pas
        bot.zza = Math.abs(Mth.wrapDegrees(yaw - turned)) > 60.0f ? 0.25f : 1.0f;
        bot.xxa = 0.0f;
        bot.setSprinting(run && flat > 2.5d && bot.getFoodData().getFoodLevel() > 6 && !bot.isInWater());
        boolean climb = dy > 0.5d && flat < 1.6d;
        boolean swim = bot.isInWater() || bot.isInLava();
        bot.setJumping(climb || swim || (bot.horizontalCollision && bot.onGround()));
    }

    /**
     * Une porte en bois ou un portillon ferme sur le chemin : il l'ouvre, comme un joueur, d'un clic
     * droit (la main vide pour le jeu : s'il ne s'ouvre pas, rien de ce qu'il tient n'est pose).
     */
    private void openDoor() {
        if (doorCooldown > 0 || path == null || path.isDone()) {
            return;
        }
        BlockPos at = path.getNextNodePos();
        for (BlockPos pos : new BlockPos[]{at, at.above()}) {
            BlockState state = bot.level().getBlockState(pos);
            if (passage(state) && !state.getValue(BlockStateProperties.OPEN)
                    && bot.distanceToSqr(Vec3.atCenterOf(pos)) < 6.25d) {
                click(pos);
                BlockState after = bot.level().getBlockState(pos);
                if (passage(after) && after.getValue(BlockStateProperties.OPEN)) {
                    BlockPos lower = after.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                            && after.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                            ? pos.below() : pos.immutable();
                    if (!opened.contains(lower)) {
                        opened.add(lower);
                    }
                }
                doorCooldown = 20;
                return;
            }
        }
    }

    /** Une porte en bois ou un portillon : ce qu'il ouvre et referme en passant. */
    private static boolean passage(BlockState state) {
        return (state.is(BlockTags.WOODEN_DOORS) || state.is(BlockTags.FENCE_GATES))
                && state.hasProperty(BlockStateProperties.OPEN);
    }

    private void click(BlockPos pos) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        bot.gameMode.useItemOn(bot, bot.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
        bot.swing(InteractionHand.MAIN_HAND, true);
    }

    /**
     * Ce qu'il a ouvert en passant, il le referme une fois passe (a deux pas) : pas sur quelqu'un qui
     * est dans le passage, ni devant un joueur qui arrive (on ne ferme pas la porte au nez des gens).
     * Trop loin deja (il courait), tant pis : il la laisse.
     */
    private void closeBehind() {
        if (opened.isEmpty() || doorCooldown > 0) {
            return;
        }
        Iterator<BlockPos> each = opened.iterator();
        while (each.hasNext()) {
            BlockPos pos = each.next();
            BlockState state = bot.level().getBlockState(pos);
            if (!passage(state) || !state.getValue(BlockStateProperties.OPEN)) {
                each.remove();
                continue;
            }
            double distance = bot.position().distanceToSqr(Vec3.atBottomCenterOf(pos));
            if (distance > 5.0d * 5.0d) {
                each.remove();
                continue;
            }
            if (distance < 2.0d * 2.0d) {
                continue;
            }
            AABB doorway = new AABB(pos).inflate(0.3d, 0.0d, 0.3d).expandTowards(0.0d, 1.0d, 0.0d);
            boolean busy = !bot.level().getEntitiesOfClass(LivingEntity.class, doorway,
                    entity -> entity != bot && entity.isAlive()).isEmpty();
            boolean coming = !bot.level().getEntitiesOfClass(Player.class, new AABB(pos).inflate(4.0d),
                    player -> player != bot && !(player instanceof BotPlayer) && !player.isSpectator()).isEmpty();
            if (busy || coming) {
                continue;
            }
            // un coup d'oeil par-dessus l'epaule (le corps continue sa marche)
            bot.setYHeadRot((float) (Mth.atan2(pos.getZ() + 0.5d - bot.getZ(), pos.getX() + 0.5d - bot.getX())
                    * Mth.RAD_TO_DEG) - 90.0f);
            click(pos);
            each.remove();
            doorCooldown = 10;
            return;
        }
    }

    /** Bloque sur place une seconde entiere : le chemin sera recalcule. */
    private void watch() {
        if (++checkTicks < 20) {
            return;
        }
        checkTicks = 0;
        Vec3 here = bot.position();
        stuck = here.distanceToSqr(checkFrom) < 0.16d ? stuck + 1 : 0;
        checkFrom = here;
    }

    /**
     * La navigation du pilote : celle d'un zombie, sauf qu'un portillon en bois ferme se franchit
     * comme une porte en bois (le coequipier l'ouvre en passant). Le zombie, lui, ne sait pas ouvrir
     * les portillons : sans cela, un enclos ferme etait un mur, et il se teleportait.
     */
    private static final class PilotNavigation extends GroundPathNavigation {

        PilotNavigation(Mob mob, Level level) {
            super(mob, level);
        }

        @Override
        protected PathFinder createPathFinder(int maxVisitedNodes) {
            nodeEvaluator = new GateEvaluator();
            return new PathFinder(nodeEvaluator, maxVisitedNodes);
        }
    }

    /** Un portillon ferme : une porte en bois fermee pour le chemin (il s'ouvre a la main). */
    private static final class GateEvaluator extends WalkNodeEvaluator {

        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            PathType type = super.getPathType(context, x, y, z);
            if (type == PathType.FENCE) {
                BlockState state = context.getBlockState(new BlockPos(x, y, z));
                if (state.is(BlockTags.FENCE_GATES) && state.hasProperty(BlockStateProperties.OPEN)
                        && !state.getValue(BlockStateProperties.OPEN)) {
                    return PathType.DOOR_WOOD_CLOSED;
                }
            }
            return type;
        }
    }
}
