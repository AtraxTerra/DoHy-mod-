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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * La marche du coequipier. Un joueur n'a pas de navigation : le chemin est calcule par celle d'un
 * zombie « pilote » (jamais pose dans le monde, de la meme taille qu'un joueur), puis suivi en
 * tenant les touches d'un joueur : avancer, tourner, sauter, courir, grimper. Il ouvre les portes en
 * bois et les portillons qui sont sur sa route (le chemin du pilote passe par un portillon ferme
 * comme par une porte), les referme derriere lui, comme un joueur bien eleve, et monte ou descend
 * les echelles, les lianes et les echafaudages.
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
    /** Avant de refermer : un instant apres avoir ouvert (pas de battement), ou apres en avoir ferme un. */
    private int shutCooldown;
    /** Arrete en travers d'un passage qu'il a ouvert : les ticks qu'il lui reste pour s'en ecarter. */
    private int aside;
    /** Le dernier pas (droit sur le point) : vers ou, le plus pres atteint, depuis quand sans approcher. */
    private Vec3 stepTarget;
    private double stepBest;
    private int stepTicks;
    private int stepCooldown;
    /** Un dernier pas demande a ce tick (sinon ses touches sont relachees). */
    private boolean stepped;
    /** Accroupi pour descendre un echafaudage (debout dessus, on y tient comme sur un plancher). */
    private boolean descend;
    /** Arrete sur une echelle : il s'y tient accroupi, comme un joueur, sans glisser. */
    private boolean grip;
    /** Les portes et portillons qu'il a ouverts en passant : il les referme une fois passe. */
    private final List<BlockPos> opened = new ArrayList<>();

    BotNavigator(BotPlayer bot) {
        this.bot = bot;
    }

    /** Va vers ce point et s'arrete a cette distance ; vrai s'il y est deja. */
    boolean moveTo(Vec3 target, double stop, boolean sprint) {
        // pendu a une echelle, ou tout juste sorti en haut (encore en l'air) : pas arrive, sauf si le point
        // est sur l'echelle meme (il s'y tient) ; sinon, en s'arretant la, il la lacherait
        boolean hanging = climbing()
                && !bot.level().getBlockState(BlockPos.containing(target)).is(BlockTags.CLIMBABLE);
        if (bot.position().distanceToSqr(target) <= stop * stop && !hanging) {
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

    /**
     * Pendu a une echelle (une liane, un echafaudage), ou tout juste sorti par le haut et pas encore
     * retombe sur ses pieds : s'arreter la, il lacherait l'echelle, ou retomberait dans le puits.
     */
    boolean climbing() {
        if (bot.onGround() || bot.isInWater() || bot.isInLava() || bot.isPassenger()) {
            return false;
        }
        return bot.onClimbable() || bot.level().getBlockState(bot.blockPosition().below()).is(BlockTags.CLIMBABLE);
    }

    /** Accroupi : pour descendre un echafaudage, ou pour se tenir a l'echelle a l'arret. */
    boolean crouching() {
        return descend || grip && bot.onClimbable() && !bot.onGround() && !onScaffolding();
    }

    /** Dans un echafaudage, ou debout dessus. */
    private boolean onScaffolding() {
        BlockPos feet = bot.blockPosition();
        return bot.level().getBlockState(feet).is(Blocks.SCAFFOLDING)
                || bot.level().getBlockState(feet.below()).is(Blocks.SCAFFOLDING);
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
        descend = false;
        grip = bot.onClimbable() && !bot.onGround();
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
            fr.atraxterra.dohy.DoHy.LOGGER.info("dohy-shots: nav dernier pas rate vers {} depuis {}, echecs {}", target, bot.position(), failures);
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
        // en l'air (un saut), on attend de retomber : le chemin partirait du vide (pendu a une echelle, il
        // part de la ou il est)
        if (!bot.onGround() && !bot.isInWater() && !bot.isInLava() && !bot.onClimbable()) {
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
            fr.atraxterra.dohy.DoHy.LOGGER.info("dohy-shots: nav sans chemin vers {} depuis {} ({}), echecs {}", target, bot.position(),
                    found == null ? "null" : "vide", failures);
            return;
        }
        failures = found.canReach() ? 0 : failures + 1;
        if (!found.canReach()) {
            fr.atraxterra.dohy.DoHy.LOGGER.info("dohy-shots: nav partiel vers {} depuis {} : {} noeuds, fin {}, echecs {}, sol {}", target,
                    bot.position(), found.getNodeCount(), found.getNode(found.getNodeCount() - 1), failures, bot.onGround());
        }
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
        if (shutCooldown > 0) {
            shutCooldown--;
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
                descend = false;
                stepAside();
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
        if (flat < 0.45d && Math.abs(dy) < 1.0d && level(dy)) {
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

    /**
     * Pendu a l'echelle, une sortie de cote juste apres ce point : il descend (ou monte) d'abord a sa
     * hauteur, les pieds au ras du sol de la sortie. Sinon, poussant vers elle, sa tete heurte le haut
     * de l'ouverture, et contre un mur, sur une echelle, on grimpe.
     */
    private boolean level(double dy) {
        if (!bot.onClimbable() || bot.onGround()) {
            return true;
        }
        int index = path.getNextNodeIndex();
        return index + 1 >= path.getNodeCount() || path.getNode(index + 1).y != path.getNode(index).y
                || dy > -0.05d && dy < 0.3d;
    }

    private void steer(double dx, double dz, double dy, double flat) {
        descend = false;
        grip = false;
        boolean onLadder = bot.onClimbable() && !bot.onGround();
        if (flat < 0.35d && (Math.abs(dy) >= 0.5d || onLadder && Math.abs(dy) >= 0.1d)) {
            boolean hanging = bot.onClimbable() && (dy > 0.0d || !bot.onGround());
            boolean scaffold = dy < 0.0d && onScaffolding();
            if (hanging || scaffold || dy < 0.0d && !bot.onGround()) {
                // droit dessus ou dessous, sur une echelle : il monte en sautant, ou se laisse glisser,
                // sans avancer (il tomberait de l'echelle) ; un echafaudage se descend accroupi. Au bord
                // du puits, encore sur ses pieds, il avance jusqu'a y entrer.
                bot.setSprinting(false);
                if (flat > 0.15d) {
                    // pas encore au milieu : il s'y place d'un pas de cote (a moitie sous le plafond du
                    // couloir d'a cote, sa tete s'y cognerait), et ne saute qu'une fois place
                    slide(dx, dz, flat);
                } else {
                    bot.zza = 0.0f;
                    bot.xxa = 0.0f;
                }
                if (hanging) {
                    // tenu a l'echelle : il ne file pas de cote
                    bot.setDeltaMovement(bot.getDeltaMovement().multiply(0.6d, 1.0d, 0.6d));
                }
                bot.setJumping(dy > 0.0d && (flat <= 0.15d || !bot.onGround()));
                descend = scaffold;
                return;
            }
        }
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

    /** Un petit pas droit vers ce point, de cote s'il le faut, sans se tourner. */
    private void slide(double dx, double dz, double flat) {
        double yaw = Math.toRadians(bot.getYRot());
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        double scale = Math.min(1.0d, flat * 2.0d) / flat;
        bot.zza = (float) ((dz * cos - dx * sin) * scale);
        bot.xxa = (float) ((dx * cos + dz * sin) * scale);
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
        BlockPos feet = bot.blockPosition();
        // le prochain point du chemin, ou la case ou il est deja (on l'a refermee devant lui, le battant
        // d'une porte est au bord de son bloc) si son chemin la traverse encore
        for (BlockPos pos : new BlockPos[]{at, at.above(), feet, feet.above()}) {
            BlockState state = bot.level().getBlockState(pos);
            if (passage(state) && !state.getValue(BlockStateProperties.OPEN)
                    && bot.distanceToSqr(Vec3.atCenterOf(pos)) < 6.25d
                    && (pos.getX() != feet.getX() || pos.getZ() != feet.getZ() || barred(state, pos))) {
                click(pos);
                fr.atraxterra.dohy.DoHy.LOGGER.info("dohy-shots: nav ouvre {} depuis {}", pos.toShortString(), bot.position());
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
                shutCooldown = 6;
                aside = 15;
                return;
            }
        }
    }

    /** Ferme, ce battant est-il encore en travers de son chemin ? */
    private boolean barred(BlockState state, BlockPos pos) {
        AABB panel = panel(state, pos);
        return panel != null && ahead(panel);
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
     * Ce qu'il a ouvert en passant, il le referme derriere lui, des que le battant ne le touche plus et
     * que son chemin n'y passe plus. Une porte : pas sur quelqu'un qui est dans le passage, ni au nez d'un
     * joueur qui arrive. Un portillon : meme avec des betes qui s'y pressent et quelqu'un a quelques pas
     * (un enclos ne reste pas ouvert) ; seulement pas sur un joueur qui est juste devant. Ouvert sans y
     * passer (on l'a arrete devant, il a servi la bete par-dessus la barriere) : il le referme aussi.
     * Trop loin deja (il courait), tant pis.
     */
    private void closeBehind() {
        if (opened.isEmpty() || shutCooldown > 0) {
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
            AABB doorway = new AABB(pos).inflate(0.3d, 0.0d, 0.3d).expandTowards(0.0d, 1.0d, 0.0d);
            AABB panel = panel(state, pos);
            if (panel != null && (bot.getBoundingBox().intersects(panel) || ahead(panel))) {
                continue;
            }
            boolean gate = state.is(BlockTags.FENCE_GATES);
            boolean busy = !bot.level().getEntitiesOfClass(LivingEntity.class, doorway,
                    entity -> entity != bot && entity.isAlive() && (!gate || entity instanceof Player)).isEmpty();
            boolean coming = !bot.level().getEntitiesOfClass(Player.class, new AABB(pos).inflate(gate ? 1.5d : 4.0d),
                    player -> player != bot && !(player instanceof BotPlayer) && !player.isSpectator()).isEmpty();
            if (busy || coming) {
                continue;
            }
            // un coup d'oeil par-dessus l'epaule (le corps continue sa marche)
            bot.setYHeadRot((float) (Mth.atan2(pos.getZ() + 0.5d - bot.getZ(), pos.getX() + 0.5d - bot.getX())
                    * Mth.RAD_TO_DEG) - 90.0f);
            click(pos);
            fr.atraxterra.dohy.DoHy.LOGGER.info("dohy-shots: nav referme {} depuis {}", pos.toShortString(), bot.position());
            each.remove();
            doorCooldown = 10;
            shutCooldown = 10;
            return;
        }
    }

    /**
     * La ou sera le battant une fois referme, un peu elargi, et sur toute la hauteur du passage (la moitie
     * du haut d'une porte, un saut) ; null s'il ne barre rien.
     */
    private AABB panel(BlockState state, BlockPos pos) {
        VoxelShape shape = state.setValue(BlockStateProperties.OPEN, false).getCollisionShape(bot.level(), pos);
        return shape.isEmpty() ? null : shape.bounds().move(pos).inflate(0.1d, 1.0d, 0.1d);
    }

    /**
     * Doit-il encore franchir ce battant : la suite de son chemin le traverse (le battant d'une porte est au
     * bord de son bloc : au milieu du bloc, il ne l'a pas encore passe), ou son dernier pas, droit dessus.
     */
    private boolean ahead(AABB panel) {
        Vec3 from = bot.position().add(0.0d, 0.5d, 0.0d);
        if (path != null && !path.isDone()) {
            for (int index = path.getNextNodeIndex(); index < path.getNodeCount(); index++) {
                Node node = path.getNode(index);
                Vec3 to = new Vec3(node.x + 0.5d, node.y + 0.5d, node.z + 0.5d);
                if (panel.contains(to) || panel.clip(from, to).isPresent()) {
                    return true;
                }
                from = to;
            }
            return false;
        }
        return stepped && stepTarget != null && panel.clip(from, stepTarget.add(0.0d, 0.5d, 0.0d)).isPresent();
    }

    /**
     * Arrete en travers d'un passage qu'il vient d'ouvrir (il suivait quelqu'un qui s'est arrete juste
     * derriere) : un pas de plus du cote ou il est deja, pour pouvoir le refermer. Quelques ticks par
     * ouverture, pas plus : si on le veut la (son poste), il y reste.
     */
    private void stepAside() {
        if (aside <= 0 || opened.isEmpty()) {
            return;
        }
        for (BlockPos pos : opened) {
            BlockState state = bot.level().getBlockState(pos);
            AABB panel = passage(state) && state.getValue(BlockStateProperties.OPEN) ? panel(state, pos) : null;
            if (panel == null || !bot.getBoundingBox().intersects(panel)) {
                continue;
            }
            aside--;
            fr.atraxterra.dohy.DoHy.LOGGER.info("dohy-shots: nav s'ecarte de {} depuis {} (reste {})", pos.toShortString(), bot.position(), aside);
            // le battant est mince dans le sens ou l'on passe
            if (panel.getXsize() < panel.getZsize()) {
                slide(bot.getX() >= (panel.minX + panel.maxX) / 2.0d ? 0.3d : -0.3d, 0.0d, 0.3d);
            } else {
                slide(0.0d, bot.getZ() >= (panel.minZ + panel.maxZ) / 2.0d ? 0.3d : -0.3d, 0.3d);
            }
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

    /**
     * Le chemin du pilote : un portillon ferme est une porte en bois fermee (il s'ouvre a la main), et
     * une echelle, une liane ou un echafaudage se monte et se descend case par case, comme un joueur :
     * le zombie ne sait pas grimper, et sans cela un puits a echelle etait un mur (il se teleportait).
     */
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

        @Override
        public int getNeighbors(Node[] nodes, Node node) {
            int count = super.getNeighbors(nodes, node);
            BlockPos here = new BlockPos(node.x, node.y, node.z);
            if (climbable(here) && clear(here.above()) && clear(here.above(2))) {
                if (climbable(here.above()) || scaffold(here)) {
                    // les pieds dans l'echelle : la case du dessus, la tete passe (en haut d'un
                    // echafaudage, il tient debout dessus)
                    count = add(nodes, count, climb(node, here.above(), 0.0f));
                } else {
                    // en haut de l'echelle ou de la liane : la sortie, un cran plus haut, d'un pas de cote
                    // (jamais la case vide au-dessus : il n'y tient pas, il retomberait dans le puits)
                    for (Direction side : Direction.Plane.HORIZONTAL) {
                        BlockPos exit = here.above().relative(side);
                        if (walkable(exit) && clear(exit.above())) {
                            count = add(nodes, count, climb(node, exit, 0.0f));
                        }
                    }
                }
            }
            // une echelle sous ses pieds : il descend dedans
            if (climbable(here.below())) {
                count = add(nodes, count, climb(node, here.below(), 0.0f));
            }
            // a cote, le haut d'une echelle (un puits) : il y entre, pour descendre (le zombie, lui, n'y
            // voit qu'un trou trop profond) ; un detour coute moins cher que d'y tomber en traversant la piece
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos beside = here.relative(side);
                if (climbable(beside.below()) && clear(beside.above())) {
                    count = add(nodes, count, climb(node, beside, 8.0f));
                }
            }
            return count;
        }

        /** Ajoute ce voisin, s'il y en a un, s'il reste de la place et s'il n'y est pas deja. */
        private static int add(Node[] nodes, int count, Node node) {
            if (node == null || count >= nodes.length || listed(nodes, count, node)) {
                return count;
            }
            nodes[count] = node;
            return count + 1;
        }

        private static boolean listed(Node[] nodes, int count, Node node) {
            for (int index = 0; index < count; index++) {
                if (nodes[index] == node) {
                    return true;
                }
            }
            return false;
        }

        private boolean climbable(BlockPos pos) {
            return currentContext.getBlockState(pos).is(BlockTags.CLIMBABLE);
        }

        private boolean scaffold(BlockPos pos) {
            return currentContext.getBlockState(pos).is(Blocks.SCAFFOLDING);
        }

        /** On y tient debout : un sol dessous, rien a hauteur des pieds. */
        private boolean walkable(BlockPos pos) {
            return getPathType(currentContext, pos.getX(), pos.getY(), pos.getZ()) == PathType.WALKABLE;
        }

        /** On y passe : une echelle, ou rien qui arrete un joueur. */
        private boolean clear(BlockPos pos) {
            BlockState state = currentContext.getBlockState(pos);
            return state.is(BlockTags.CLIMBABLE) || state.getCollisionShape(currentContext.level(), pos).isEmpty();
        }

        /** La case voisine en haut ou en bas, si elle se grimpe (ou s'il en sort la tete), sinon null. */
        private Node climb(Node from, BlockPos pos, float malus) {
            if (!clear(pos)) {
                return null;
            }
            Node next = getNode(pos.getX(), pos.getY(), pos.getZ());
            if (next.closed) {
                return null;
            }
            next.type = PathType.WALKABLE;
            next.costMalus = Math.max(next.costMalus, malus);
            return isNeighborValid(next, from) ? next : null;
        }
    }
}
