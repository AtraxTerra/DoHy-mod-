package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import fr.atraxterra.dohy.util.Plural;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Le chantier du coequipier : la zone montree a l'outil de chantier, creusee ou batie comme un
 * joueur le ferait.
 *
 * <ul>
 *   <li><b>Creuser</b> : chaque bloc de la zone, du haut vers le bas, au meilleur outil et au temps du
 *       jeu ({@link BotDig}) ; le butin au coffre le plus proche quand son sac se remplit, et a la fin
 *       (comme le mineur). Jamais un bloc qui touche un liquide (la regle de Baritone), ni un bloc
 *       incassable, ni un coffre ou une machine, ni dans le claim d'un autre.</li>
 *   <li><b>Batir</b> (sol, murs, remplir, piece creuse) : le bloc choisi, pris dans son sac puis dans
 *       les coffres pres du chantier, pose du bas vers le haut contre un bloc qui le tient (comme un
 *       joueur : un clic droit sur une face) ; un autre bloc a la place du bon est d'abord casse. Une
 *       piece est d'abord videe, puis batie, avec une porte de deux de haut du cote de son
 *       proprietaire.</li>
 * </ul>
 *
 * <p>Il ne casse et ne pose que ce qu'il voit, a portee de main (4,5 blocs, comme un joueur), debout
 * sur un sol sur. Le chantier se relit dans le monde : apres un redemarrage, il reprend ou il en est.
 */
final class BotSite {

    enum Result {
        WORKING, WAITING, DONE
    }

    private enum Phase {
        DIG, PLACE
    }

    /** A portee de main : des yeux au centre du bloc (un joueur atteint 4,5). */
    private static final double REACH = 4.3d;
    /** Un bloc qui ne veut pas rester casse (du gravier qui retombe sans fin) : on laisse. */
    private static final int MAX_DIGS = 12;
    /** Le monde se relit toutes les cinq secondes (un joueur a pu casser ou poser). */
    private static final int RESCAN = 100;
    /** Une case hors de portee pour l'instant : elle se retente apres ces ticks, trois fois au plus. */
    private static final int LATER = 200;
    /** Un bloc pose tous les quatre ticks au plus, comme la main d'un joueur. */
    private static final int PLACE_PAUSE = 4;

    private final BotPlayer bot;
    private final BotDig dig = new BotDig();
    private SiteJob job;
    private Phase phase;
    private final List<BlockPos> todo = new ArrayList<>();
    private int rescan;
    /** Les cases laissees, et pourquoi. */
    private final Map<Long, String> left = new HashMap<>();
    private final Map<Long, Integer> digs = new HashMap<>();
    /** Les cases hors de portee pour l'instant : jusqu'a quand, et combien de fois. */
    private final Map<Long, Long> later = new HashMap<>();
    private final Map<Long, Integer> tries = new HashMap<>();
    private BlockPos target;
    private BlockPos stand;
    private BlockPos standFor;
    /** Arrive a sa place : les ticks qu'il prend pour s'y mettre bien au milieu. */
    private int settle;
    private final Set<Long> badStands = new HashSet<>();
    private int dug;
    private int placed;
    private int total;
    private int pause;
    private long progressAt;
    private boolean rescued;
    /** Il attend le bloc a poser (rien dans son sac ni dans les coffres) jusqu'a ce tick. */
    private long waitUntil;
    private long toldMissing = -100_000L;
    private int missing;
    /** Il lui faut un outil qu'il n'a pas (une pioche pour la pierre). */
    private boolean needsTool;
    private long toldTool = -100_000L;
    /** Le chantier fini, le butin est au coffre (ou il n'y a rien a ranger). */
    private boolean stored;

    BotSite(BotPlayer bot) {
        this.bot = bot;
    }

    SiteJob job() {
        return job;
    }

    /** Le bloc qu'il pose (il le garde sur lui, il ne part pas au coffre) ; l'air sans chantier a batir. */
    Item material() {
        return job == null || !job.shape().builds() ? Items.AIR : job.item();
    }

    /** Une pioche lui manque (le ravitaillement va en chercher une). */
    boolean needsTool() {
        return needsTool;
    }

    boolean stored() {
        return stored;
    }

    void markStored() {
        stored = true;
    }

    /** Le chantier qu'il a en tete : un autre que le precedent, tout recommence. */
    void load(SiteJob value, ServerLevel level) {
        if (value.equals(job)) {
            return;
        }
        job = value;
        phase = job.shape() == SiteJob.Shape.DIG || job.shape() == SiteJob.Shape.ROOM ? Phase.DIG : Phase.PLACE;
        todo.clear();
        left.clear();
        digs.clear();
        later.clear();
        tries.clear();
        badStands.clear();
        target = null;
        stand = null;
        dug = 0;
        placed = 0;
        rescan = 0;
        stored = false;
        needsTool = false;
        progressAt = level.getGameTime();
        rescued = false;
        int[] counts = count(level, job);
        total = Math.max(1, counts[0] + counts[1]);
    }

    // -- Le tick ------------------------------------------------------------------------------------------

    Result tick(BotBrain brain, ServerLevel level) {
        long now = level.getGameTime();
        if (pause > 0) {
            pause--;
            return Result.WORKING;
        }
        if (now < waitUntil) {
            brain.nav().stop();
            progressAt = now;
            return Result.WAITING;
        }
        // loin de la zone (il vient de rejoindre son proprietaire au loin) : il y revient d'un coup
        BlockPos center = job.center();
        if (bot.distanceToSqr(Vec3.atCenterOf(center)) > 64.0d * 64.0d) {
            BlockPos spot = BotWork.safeNear(level, center.above(), 6);
            brain.teleportNear(level, spot != null ? spot : center.above());
            return Result.WORKING;
        }
        if (--rescan <= 0 || todo.isEmpty()) {
            scan(level);
            if (todo.isEmpty()) {
                // plus rien a faire dans cette phase (ce qui attendait n'est plus a faire non plus)
                later.clear();
                if (phase == Phase.DIG && job.shape().builds()) {
                    phase = Phase.PLACE;
                    scan(level);
                }
                if (todo.isEmpty()) {
                    return Result.DONE;
                }
            }
        }
        if (target != null && !wanted(level, target)) {
            todo.remove(target);
            target = null;
        }
        if (target == null) {
            target = pick(level, now);
            stand = null;
            if (target == null) {
                return stalled(brain, level, now);
            }
        }
        return phase == Phase.DIG || job.status(level, target) == SiteJob.Status.TO_REPLACE
                ? dig(brain, level, target, now) : place(brain, level, target, now);
    }

    /** Toutes les cases de la phase en cours qui demandent du travail, d'apres le monde. */
    private void scan(ServerLevel level) {
        todo.clear();
        rescan = RESCAN;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = job.min().getY(); y <= job.max().getY(); y++) {
            for (int x = job.min().getX(); x <= job.max().getX(); x++) {
                for (int z = job.min().getZ(); z <= job.max().getZ(); z++) {
                    at.set(x, y, z);
                    if (!left.containsKey(at.asLong()) && wanted(level, at)) {
                        todo.add(at.immutable());
                    }
                }
            }
        }
    }

    private boolean wanted(ServerLevel level, BlockPos pos) {
        SiteJob.Status status = job.status(level, pos);
        return phase == Phase.DIG ? status == SiteJob.Status.TO_DIG
                : status == SiteJob.Status.TO_PLACE || status == SiteJob.Status.TO_REPLACE;
    }

    /**
     * La prochaine case : d'abord ce qu'il atteint sans bouger (et voit), puis la plus proche ; en
     * creusant, le haut d'abord, en batissant, le bas d'abord (un bloc pose doit tenir contre un autre).
     */
    private BlockPos pick(ServerLevel level, long now) {
        Vec3 eyes = bot.getEyePosition();
        // en batissant, couche par couche : la plus basse qui reste d'abord, toute entiere (un trou se
        // comble a plat, sans colonne pleine a cote d'un puits qu'il ne verrait plus)
        int floor = Integer.MAX_VALUE;
        if (phase == Phase.PLACE) {
            for (BlockPos pos : todo) {
                if (!left.containsKey(pos.asLong())) {
                    floor = Math.min(floor, pos.getY());
                }
            }
        }
        List<BlockPos> ranked = new ArrayList<>();
        Map<BlockPos, Double> scores = new HashMap<>();
        for (BlockPos pos : todo) {
            Long until = later.get(pos.asLong());
            if (until != null && until > now || phase == Phase.PLACE && pos.getY() != floor) {
                continue;
            }
            double distance = eyes.distanceToSqr(Vec3.atCenterOf(pos));
            int layer = phase == Phase.DIG ? job.max().getY() - pos.getY() : pos.getY() - job.min().getY();
            scores.put(pos, distance + layer * 6.0d);
            ranked.add(pos);
        }
        ranked.sort((a, b) -> Double.compare(scores.get(a), scores.get(b)));
        // ce qu'il atteint d'ici, sans bouger
        int checked = 0;
        for (BlockPos pos : ranked) {
            if (eyes.distanceToSqr(Vec3.atCenterOf(pos)) > REACH * REACH) {
                continue;
            }
            if (++checked > 24) {
                break;
            }
            if (reachable(level, pos) && ready(level, pos)) {
                return pos;
            }
        }
        // sinon la mieux placee qui a un endroit ou se tenir (une case pas encore prete attend son tour)
        int tried = 0;
        for (BlockPos pos : ranked) {
            if (!ready(level, pos)) {
                continue;
            }
            if (++tried > 8) {
                break;
            }
            if (findStand(level, pos) != null) {
                return pos;
            }
            postpone(pos, now);
        }
        return null;
    }

    /**
     * Une case a poser l'est-elle deja ? Contre un bloc qui la tienne, et pas au-dessus d'une case du
     * chantier encore vide (on remplit un trou du fond vers le haut : sinon, il resterait des poches
     * d'air sous ce qu'il a pose, hors de sa vue).
     */
    private boolean ready(ServerLevel level, BlockPos pos) {
        if (phase == Phase.DIG) {
            return true;
        }
        if (pending(level, pos.below())) {
            return false;
        }
        return job.status(level, pos) == SiteJob.Status.TO_REPLACE || support(level, pos) != null;
    }

    /** Hors de portee pour l'instant : on y revient plus tard (trois fois, puis on laisse). */
    private void postpone(BlockPos pos, long now) {
        long key = pos.asLong();
        int count = tries.merge(key, 1, Integer::sum);
        if (count > 3) {
            left.put(key, "hors de portee");
            todo.remove(pos);
            later.remove(key);
            return;
        }
        later.put(key, now + LATER);
    }

    /**
     * Rien a sa portee : une seule fois, il se rapproche d'un coup de ce qui reste (le fond d'un trou
     * sans echelle, l'autre cote d'un mur) ; au bout de deux minutes sans rien faire, il laisse le reste.
     */
    private Result stalled(BotBrain brain, ServerLevel level, long now) {
        brain.nav().stop();
        if (todo.isEmpty()) {
            return Result.WORKING;
        }
        if (needsTool) {
            // il attend une pioche (le ravitaillement en cherche une, ou en fabrique une en pierre)
            progressAt = now;
            return Result.WAITING;
        }
        if (!rescued && now - progressAt > 300) {
            rescued = true;
            BlockPos near = todo.getFirst();
            BlockPos spot = BotWork.safeNear(level, near.above(), 4);
            if (spot != null) {
                later.clear();
                brain.teleportNear(level, spot);
            }
            return Result.WORKING;
        }
        if (now - progressAt > 2400) {
            for (BlockPos pos : todo) {
                left.putIfAbsent(pos.asLong(), "hors de portee");
            }
            todo.clear();
            later.clear();
        }
        return Result.WORKING;
    }

    // -- Casser -----------------------------------------------------------------------------------------

    private Result dig(BotBrain brain, ServerLevel level, BlockPos cell, long now) {
        String refusal = refusal(level, cell);
        if (refusal == null && digs.getOrDefault(cell.asLong(), 0) >= MAX_DIGS) {
            refusal = "du gravier qui retombe sans fin";
        }
        if (refusal != null) {
            leave(cell, refusal);
            return Result.WORKING;
        }
        if (!reachable(level, cell)) {
            return approach(brain, level, cell, now);
        }
        brain.nav().stop();
        switch (dig.tick(bot, level, cell)) {
            case DONE -> {
                dug++;
                digs.merge(cell.asLong(), 1, Integer::sum);
                progressAt = now;
                rescued = false;
                needsTool = false;
                // du gravier a pu retomber dans la case : il la recreuse ; sinon, a la suivante (en
                // remplacant un bloc, la case est maintenant a poser)
                if (phase == Phase.DIG && !wanted(level, cell)) {
                    todo.remove(cell);
                    target = null;
                }
                pause = 2;
            }
            case FAILED -> {
                BlockState state = level.getBlockState(cell);
                if (state.requiresCorrectToolForDrops() && state.getDestroySpeed(level, cell) >= 0.0f) {
                    // la pierre sans pioche ne donne rien : il en cherche une au coffre et revient
                    needsTool = true;
                    brain.wantSupply();
                    if (now - toldTool > 6000L) {
                        toldTool = now;
                        brain.say("Il me faut une pioche pour creuser ici : je vais voir dans les coffres.", true);
                    }
                    later.put(cell.asLong(), now + 200);
                    target = null;
                } else {
                    leave(cell, "je n'arrive pas a le casser");
                }
            }
            default -> {
            }
        }
        return Result.WORKING;
    }

    /** Pourquoi il ne casse pas ce bloc (null s'il le peut). */
    private String refusal(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getDestroySpeed(level, pos) < 0.0f) {
            return "incassable";
        }
        if (!ClaimProtection.allows(bot, level, pos)) {
            return "dans le claim d'un autre";
        }
        if (state.is(BotHands.HANDS_OFF)) {
            return "a ne pas toucher";
        }
        if (level.getBlockEntity(pos) != null) {
            return "un coffre ou une machine";
        }
        for (Direction side : Direction.values()) {
            if (!level.getFluidState(pos.relative(side)).isEmpty()) {
                return "contre de l'eau ou de la lave";
            }
        }
        return null;
    }

    private void leave(BlockPos cell, String why) {
        left.put(cell.asLong(), why);
        todo.remove(cell);
        target = null;
        stand = null;
        dig.reset();
    }

    // -- Poser ------------------------------------------------------------------------------------------

    private Result place(BotBrain brain, ServerLevel level, BlockPos cell, long now) {
        if (!ClaimProtection.allows(bot, level, cell)) {
            leave(cell, "dans le claim d'un autre");
            return Result.WORKING;
        }
        Item item = job.item();
        if (!(item instanceof BlockItem blockItem)) {
            return Result.DONE;
        }
        int slot = BotGear.find(bot, stack -> stack.is(item));
        if (slot < 0) {
            return supply(brain, level, now);
        }
        BlockPos support = support(level, cell);
        if (support == null) {
            postpone(cell, now);
            target = null;
            return Result.WORKING;
        }
        if (!reachable(level, cell)) {
            return approach(brain, level, cell, now);
        }
        brain.nav().stop();
        BotGear.select(bot, BotGear.toHotbar(bot, slot, 6));
        ItemStack stack = bot.getMainHandItem();
        if (!stack.is(item)) {
            return Result.WORKING;
        }
        Direction face = Direction.getNearest(cell.subtract(support), Direction.UP);
        Vec3 hit = Vec3.atCenterOf(support).add(face.getStepX() * 0.5d, face.getStepY() * 0.5d,
                face.getStepZ() * 0.5d);
        bot.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, hit);
        BlockPlaceContext context = new BlockPlaceContext(bot, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(hit, face, support, false));
        InteractionResult result = context.canPlace() ? blockItem.place(context) : InteractionResult.FAIL;
        if (result.consumesAction() && level.getBlockState(cell).is(job.target())) {
            bot.swing(InteractionHand.MAIN_HAND, true);
            placed++;
            missing = Math.max(0, missing - 1);
            progressAt = now;
            rescued = false;
            todo.remove(cell);
            target = null;
            pause = PLACE_PAUSE;
        } else {
            // quelqu'un dans la case, ou le bloc ne tient pas la : plus tard
            postpone(cell, now);
            target = null;
        }
        return Result.WORKING;
    }

    /**
     * Le bloc a poser lui manque : une course aux coffres pres du chantier, ou il attend (et le dit)
     * qu'on en mette.
     */
    private Result supply(BotBrain brain, ServerLevel level, long now) {
        Item item = job.item();
        int need = Math.max(1, remaining(level));
        List<BlockPos> having = new ArrayList<>();
        for (BlockPos chest : chests(level, brain.ownerOnline())) {
            for (ItemResource resource : BotChests.contents(level, chest).keySet()) {
                if (resource.getItem() == item && !BotGear.precious(resource.toStack(1))) {
                    having.add(chest);
                    break;
                }
            }
        }
        if (having.isEmpty()) {
            missing = need;
            waitUntil = now + 600L;
            target = null;
            if (now - toldMissing > 6000L) {
                toldMissing = now;
                brain.say(Component.literal("Il me manque ").append(new ItemStack(item).getHoverName())
                        .append(" pour finir (encore " + need + ") : mets-en dans un coffre pres du chantier, je "
                                + "reprends tout seul."), true);
            }
            return Result.WAITING;
        }
        brain.begin(new Fetch(bot, level, having, item, need));
        return Result.WORKING;
    }

    /** Combien il reste a poser (le monde relu : ce que la phase de pose demande encore). */
    private int remaining(ServerLevel level) {
        if (phase != Phase.PLACE) {
            return count(level, job)[1];
        }
        int count = 0;
        for (BlockPos pos : todo) {
            if (!left.containsKey(pos.asLong())) {
                count++;
            }
        }
        return count;
    }

    /** Un bloc contre lequel poser (un joueur clique sur une face) : dessous d'abord, puis les cotes. */
    private static BlockPos support(ServerLevel level, BlockPos cell) {
        BlockPos below = cell.below();
        if (solid(level, below)) {
            return below;
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = cell.relative(side);
            if (solid(level, next)) {
                return next;
            }
        }
        BlockPos above = cell.above();
        return solid(level, above) ? above : null;
    }

    private static boolean solid(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && !state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    // -- Ou se tenir ------------------------------------------------------------------------------------

    /**
     * D'ici, il atteint cette case et la voit (rien entre ses yeux et elle), sans s'y tenir lui-meme ;
     * il ne casse pas le bloc sous ses pieds s'il tomberait de haut (ni s'il faut le remplacer).
     */
    private boolean reachable(ServerLevel level, BlockPos cell) {
        if (!bot.onGround() && !bot.isInWater() && !bot.onClimbable()) {
            return false;
        }
        Vec3 eyes = bot.getEyePosition();
        if (eyes.distanceToSqr(Vec3.atCenterOf(cell)) > REACH * REACH || !sees(level, eyes, cell)) {
            return false;
        }
        SiteJob.Status status = job.status(level, cell);
        BlockPos under = BlockPos.containing(bot.getX(), bot.getY() - 0.2d, bot.getZ());
        if (status == SiteJob.Status.TO_PLACE) {
            return !bot.getBoundingBox().intersects(new AABB(cell));
        }
        if (status == SiteJob.Status.TO_REPLACE && flat(bot.position(), cell) > 1.6d) {
            // un bloc a remplacer se casse de tout pres : le trou qu'il laisse se voit, il y pose aussitot
            return false;
        }
        if (cell.equals(under)) {
            return status == SiteJob.Status.TO_DIG && drop(level, cell) <= 2;
        }
        return true;
    }

    /**
     * Il voit la case : rien de solide entre ses yeux et elle (il ne creuse pas a travers un mur). Un
     * joueur voit le dessus d'un bloc du sol sans en voir le centre : on vise le centre, puis le
     * milieu de chaque face tournee vers ses yeux.
     */
    private boolean sees(ServerLevel level, Vec3 eyes, BlockPos cell) {
        Vec3 center = Vec3.atCenterOf(cell);
        if (clear(level, eyes, center, cell)) {
            return true;
        }
        for (Direction face : Direction.values()) {
            Vec3 point = center.add(face.getStepX() * 0.49d, face.getStepY() * 0.49d, face.getStepZ() * 0.49d);
            double toward = (eyes.x - point.x) * face.getStepX() + (eyes.y - point.y) * face.getStepY()
                    + (eyes.z - point.z) * face.getStepZ();
            if (toward > 0.0d && clear(level, eyes, point, cell)) {
                return true;
            }
        }
        return false;
    }

    private boolean clear(ServerLevel level, Vec3 eyes, Vec3 point, BlockPos cell) {
        BlockHitResult hit = level.clip(new ClipContext(eyes, point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                bot));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(cell);
    }

    /** Combien il tomberait s'il cassait ce bloc sous ses pieds (au-dela du bloc lui-meme). */
    private static int drop(ServerLevel level, BlockPos cell) {
        int fall = 0;
        BlockPos.MutableBlockPos at = cell.mutable();
        while (fall < 4) {
            at.move(Direction.DOWN);
            if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty()) {
                break;
            }
            fall++;
        }
        return fall;
    }

    /** Un endroit ou se tenir pour atteindre cette case (et la voir), le plus proche de lui. */
    private BlockPos findStand(ServerLevel level, BlockPos cell) {
        SiteJob.Status status = job.status(level, cell);
        boolean placing = status == SiteJob.Status.TO_PLACE;
        double reach = (REACH - 0.45d) * (REACH - 0.45d);
        Vec3 middle = Vec3.atCenterOf(cell);
        BlockPos best = null;
        double top = Double.MAX_VALUE;
        for (int dy = -3; dy <= 3; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockPos spot = cell.offset(dx, dy, dz);
                    if (badStands.contains(spot.asLong()) || !BotWork.standable(level, spot)) {
                        continue;
                    }
                    Vec3 eyes = new Vec3(spot.getX() + 0.5d, spot.getY() + 1.62d, spot.getZ() + 0.5d);
                    if (eyes.distanceToSqr(middle) > reach) {
                        continue;
                    }
                    if (placing && (spot.equals(cell) || spot.above().equals(cell))) {
                        continue;
                    }
                    if (spot.below().equals(cell) && (status != SiteJob.Status.TO_DIG || drop(level, cell) > 2)) {
                        continue;
                    }
                    if (status == SiteJob.Status.TO_REPLACE && (Math.abs(dx) > 1 || Math.abs(dz) > 1)) {
                        continue;
                    }
                    if (!sees(level, eyes, cell)) {
                        continue;
                    }
                    double score = bot.position().distanceToSqr(Vec3.atBottomCenterOf(spot));
                    if (phase == Phase.PLACE && (pending(level, spot) || pending(level, spot.above()))) {
                        // la ou un bloc doit aller : il se generait lui-meme
                        score += 64.0d;
                    }
                    if (phase == Phase.PLACE && pending(level, spot.below())) {
                        // debout sur un bloc a remplacer : il ne pourrait pas le changer sous ses pieds
                        score += 32.0d;
                    }
                    if (job.shape() == SiteJob.Shape.WALLS && inside(spot)) {
                        // les murs se montent de l'exterieur : il ne s'enferme pas dedans
                        score += 256.0d;
                    }
                    if (score < top) {
                        top = score;
                        best = spot;
                    }
                }
            }
        }
        return best;
    }

    /** Une case du chantier encore a poser (pas une case laissee). */
    private boolean pending(ServerLevel level, BlockPos pos) {
        if (left.containsKey(pos.asLong())) {
            return false;
        }
        SiteJob.Status status = job.status(level, pos);
        return status == SiteJob.Status.TO_PLACE || status == SiteJob.Status.TO_REPLACE;
    }

    /** La distance a plat entre lui et le milieu d'une case. */
    private static double flat(Vec3 from, BlockPos cell) {
        double dx = cell.getX() + 0.5d - from.x;
        double dz = cell.getZ() + 0.5d - from.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Strictement a l'interieur du tour de la zone. */
    private boolean inside(BlockPos pos) {
        return pos.getX() > job.min().getX() && pos.getX() < job.max().getX() && pos.getZ() > job.min().getZ()
                && pos.getZ() < job.max().getZ();
    }

    private Result approach(BotBrain brain, ServerLevel level, BlockPos cell, long now) {
        if (stand == null || !cell.equals(standFor) || !BotWork.standable(level, stand)) {
            stand = findStand(level, cell);
            standFor = cell;
            settle = 0;
            if (stand == null) {
                postpone(cell, now);
                target = null;
                return Result.WORKING;
            }
        }
        Vec3 spot = Vec3.atBottomCenterOf(stand);
        BotNavigator nav = brain.nav();
        if (bot.position().distanceToSqr(spot) < 0.36d && bot.onGround()) {
            // arrive, et toujours hors d'atteinte : un bout de lui depasse sur la case a poser, il se met
            // bien au milieu ; sinon cet endroit ne va pas, il en cherche un autre
            if (++settle < 20 && bot.position().distanceToSqr(spot) > 0.0025d) {
                nav.moveTo(spot, 0.04d, false);
                return Result.WORKING;
            }
            settle = 0;
            badStands.add(stand.asLong());
            stand = null;
            return Result.WORKING;
        }
        if (bot.position().distanceToSqr(spot) > 48.0d * 48.0d) {
            brain.teleportNear(level, stand);
            return Result.WORKING;
        }
        nav.moveTo(spot, 0.2d, false);
        if (nav.failures() >= 3) {
            nav.forgetFailures();
            nav.stop();
            badStands.add(stand.asLong());
            stand = null;
        }
        return Result.WORKING;
    }

    /** Les coffres pres du chantier, de lui et de son proprietaire, du plus proche de lui. */
    private List<BlockPos> chests(ServerLevel level, ServerPlayer owner) {
        int radius = Math.max(job.width(), job.length()) / 2 + 16;
        List<BlockPos> found = new ArrayList<>(BotChests.around(bot, level, job.center(), radius, 12));
        Set<Long> seen = new HashSet<>();
        found.forEach(pos -> seen.add(pos.asLong()));
        for (BlockPos pos : BotFetch.sources(bot, level, bot.blockPosition(), owner)) {
            if (seen.add(pos.asLong())) {
                found.add(pos);
            }
        }
        found.sort((a, b) -> Double.compare(bot.distanceToSqr(Vec3.atCenterOf(a)),
                bot.distanceToSqr(Vec3.atCenterOf(b))));
        return found;
    }

    // -- Ce qu'il en dit ------------------------------------------------------------------------------------

    /** « Tu fais quoi ? » (le nom du bloc dans la langue de chacun). */
    Component doing() {
        if (job == null) {
            return Component.literal("Je travaille a mon chantier.");
        }
        if (missing > 0 && waitUntil > bot.level().getGameTime()) {
            return Component.literal("J'attends ").append(label(job.item()))
                    .append(" pour finir le chantier (il en faut encore " + missing + ").");
        }
        String progress = " : " + progress() + ".";
        return switch (job.shape()) {
            case DIG -> Component.literal("Je creuse la zone (" + job.size() + ")" + progress);
            case FLOOR -> Component.literal("Je refais le sol en ").append(label(job.item())).append(progress);
            case WALLS -> Component.literal("Je monte les murs en ").append(label(job.item())).append(progress);
            case FILL -> Component.literal("Je remplis la zone de ").append(label(job.item())).append(progress);
            case ROOM -> phase == Phase.DIG ? Component.literal("Je vide la piece" + progress)
                    : Component.literal("Je batis la piece en ").append(label(job.item())).append(progress);
        };
    }

    /** « 120 blocs sur 288 » (vide sans chantier). */
    String progress() {
        return job == null ? "" : Plural.of(Math.min(total, dug + placed), "bloc") + " sur " + total;
    }

    /** Ce qu'il dit a la fin : ce qu'il a fait, et ce qu'il a laisse (et pourquoi). */
    Component summary() {
        MutableComponent done = switch (job.shape()) {
            case DIG -> Component.literal("J'ai fini de creuser la zone : " + Plural.of(dug, "bloc creuse",
                    "blocs creuses") + ".");
            case FLOOR -> Component.literal("Le sol est fait : " + Plural.of(placed, "bloc pose", "blocs poses")
                    + " (").append(label(job.item())).append(").");
            case WALLS -> Component.literal("Les murs sont montes : " + Plural.of(placed, "bloc pose", "blocs poses")
                    + " (").append(label(job.item())).append(").");
            case FILL -> Component.literal("C'est rempli : " + Plural.of(placed, "bloc pose", "blocs poses")
                    + " (").append(label(job.item())).append(").");
            case ROOM -> Component.literal("La piece est prete, la porte de ton cote : " + Plural.of(placed,
                    "bloc pose", "blocs poses") + " (").append(label(job.item())).append(").");
        };
        if (left.isEmpty()) {
            return done;
        }
        Map<String, Integer> why = new LinkedHashMap<>();
        left.values().forEach(reason -> why.merge(reason, 1, Integer::sum));
        List<String> parts = new ArrayList<>();
        why.forEach((reason, count) -> parts.add(reason + " (" + count + ")"));
        return done.append(" J'en ai laisse " + left.size() + " : " + String.join(", ", parts) + ".");
    }

    /** Ce que demande un chantier dans le monde : a creuser, a poser. */
    static int[] count(ServerLevel level, SiteJob job) {
        int toDig = 0;
        int toPlace = 0;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = job.min().getY(); y <= job.max().getY(); y++) {
            for (int x = job.min().getX(); x <= job.max().getX(); x++) {
                for (int z = job.min().getZ(); z <= job.max().getZ(); z++) {
                    at.set(x, y, z);
                    switch (job.status(level, at)) {
                        case TO_DIG -> toDig++;
                        case TO_PLACE -> toPlace++;
                        case TO_REPLACE -> {
                            toDig++;
                            toPlace++;
                        }
                        default -> {
                        }
                    }
                }
            }
        }
        return new int[]{toDig, toPlace};
    }

    // -- La course aux coffres ------------------------------------------------------------------------------

    /** Le bloc a poser, pris dans les coffres pres du chantier (le plus proche d'abord). */
    static final class Fetch extends BotErrand {

        private final List<BlockPos> chests;
        private final Item item;
        private int wanted;
        private int got;
        private int index;
        private boolean served;
        private int linger;

        Fetch(BotPlayer bot, ServerLevel level, List<BlockPos> chests, Item item, int wanted) {
            super(bot, level, 1200);
            this.chests = chests;
            this.item = item;
            this.wanted = wanted;
        }

        @Override
        Component doing() {
            return Component.literal("Je vais chercher ").append(new ItemStack(item).getHoverName())
                    .append(" pour le chantier.");
        }

        @Override
        protected boolean tick(BotBrain brain) {
            if (served) {
                if (--linger > 0) {
                    return true;
                }
                BotChests.close(bot);
                served = false;
                index++;
                return true;
            }
            if (wanted <= 0 || index >= chests.size() || BotGear.room(bot, new ItemStack(item)) <= 0) {
                BotChests.close(bot);
                if (got > 0) {
                    brain.say(Component.literal("Je me suis servi au coffre : ")
                            .append(BotSupply.label(ItemResource.of(item), got)).append("."), false);
                }
                return false;
            }
            BlockPos chest = chests.get(index);
            Reach reach = approach(brain, chest);
            if (reach == Reach.WALKING) {
                return true;
            }
            if (reach == Reach.STUCK || !BotWork.storage(level, chest) || !BotChests.usable(bot, level, chest)) {
                index++;
                return true;
            }
            BotChests.open(bot, level, chest);
            for (ItemResource resource : BotChests.contents(level, chest).keySet()) {
                if (wanted <= 0) {
                    break;
                }
                if (resource.getItem() == item && !BotGear.precious(resource.toStack(1))) {
                    int took = BotChests.take(bot, level, chest, resource, wanted);
                    wanted -= took;
                    got += took;
                }
            }
            served = true;
            linger = LINGER;
            return true;
        }
    }

    // -- Les ordres -------------------------------------------------------------------------------------

    /** « Creuse la zone sur 3 de profondeur », « fais des murs en pierre » : la demande comprise. */
    record Request(SiteJob.Shape shape, int height, boolean down, BotWords.Wish material, boolean held,
                   boolean stop, boolean craftLike) {
    }

    private static final Pattern STOP = Pattern.compile("(?:^| )(?:arrete|arreter|arretes|stoppe|stop|annule|"
            + "abandonne|laisse tomber|oublie|termine) (?:le |ton |ce |la |cette |les )?(?:chantier|zone|travaux)"
            + "(?: |$)");
    private static final Pattern ZONE = Pattern.compile("(?:^| )(?:la |le |cette |ce |ta |ton |ma |mon |un |une |"
            + "toute la |tout le )?(zone|chantier|selection|trou|tranchee|fosse)(?: |$)");
    private static final Pattern DIG = Pattern.compile("(?:^| )(creuse|creuser|creuses|vide|vider|deblaie|"
            + "deblayer|excave|excaver|terrasse|terrasser|degage|degager|rase|raser|aplanis|aplanir|nettoie|"
            + "nettoyer|enleve|enlever|retire|retirer)(?: |$)");
    private static final Pattern FILL = Pattern.compile("(?:^| )(remplis|remplir|remplit|comble|combler|bouche|"
            + "boucher|rebouche|reboucher)(?: |$)");
    private static final Pattern FLOOR = Pattern.compile("(?:^| )(?:un |le |du |des |ce |mon |ton |son |ma |une |"
            + "les )(sol|sols|plancher|dallage|parquet|carrelage)(?: |$)");
    private static final Pattern WALLS = Pattern.compile("(?:^| )(?:un |le |les |des |ce |ces |mon |ton |une |la |"
            + "mes |tes )(murs?|muret|murets|muraille|murailles|enceinte|rempart|remparts|palissade)(?: |$)");
    private static final Pattern ROOM = Pattern.compile("(?:^| )(?:une |la |ma |ta |cette |un |le )(pieces?|salle|"
            + "cabane|chambre|abri|maisonnette)(?: creuse| creux| vide)?(?: |$)");
    /** Batir : « monte un mur » (pas « monte sur le mur »). */
    private static final Pattern BUILD = Pattern.compile("(?:^| )(fais|fait|faire|faites|construis|construit|"
            + "construire|batis|batir|bati|monte(?! (?:sur|dans|a|au|en|avec|la haut))|monter|eleve|elever|dresse|"
            + "dresser|refais|refaire|cree|creer|bricole)(?: |$)");
    /** « Pose du parquet », « mets un plancher ». */
    private static final Pattern LAY = Pattern.compile("(?:^| )(?:pose|poser|mets|mettre) (?:un |du |le |des )"
            + "(plancher|parquet|carrelage|dallage)(?: |$)");
    private static final Pattern CRAFT = Pattern.compile("(?:^| )(fabrique\\w*|craft\\w*)(?: |$)");
    private static final Pattern FOR_ME = Pattern.compile("(?:^| )(?:fais|fait) (?:moi|nous)(?: |$)");
    private static final String NUMBER = "(\\d{1,2}|un|une|deux|trois|quatre|cinq|six|sept|huit|neuf|dix|onze|"
            + "douze|treize|quatorze|quinze|seize|vingt|trente)";
    private static final Pattern HEIGHT = Pattern.compile("(?:(?:de|sur|a) )?" + NUMBER + " (?:blocs? |cases? )?"
            + "(?:de )?(haut|hauteur|profondeur|profond|profonds|profonde)(?: |$)");
    private static final Pattern HEIGHT_AFTER = Pattern.compile("(?:^| )(haut|hauteur|profondeur|profond) (?:de )?"
            + NUMBER + "(?: |$)");
    private static final Pattern HEIGHT_NOUN = Pattern.compile("(?:murs?|muret|muraille|enceinte|pieces?|salle|"
            + "cabane|trou|fosse) de " + NUMBER + "(?: |$)");
    private static final Pattern HELD = Pattern.compile("(?:^| )(?:avec|en|de) (?:ca|cela|ce bloc|celui la|"
            + "celui ci|ceux la|ce que je tiens|le bloc que je tiens|ce que j'ai en main)(?: |$)");
    private static final Pattern NOISE = Pattern.compile("(?:^| )(?:stp|svp|s'?il te plait|merci|peux tu|tu peux|"
            + "pourrais tu|tu pourrais|veux tu|tu veux|autour|tout autour|partout|dedans|dessus|ici|la bas|"
            + "complet|complete|complets|entier|entiere|creux|creuse|vide|bien|vite|maintenant|moi|nous|"
            + "dans|toute|tout|cette|cet)(?= |$)");
    private static final Map<String, Integer> WORDS = Map.ofEntries(Map.entry("un", 1), Map.entry("une", 1),
            Map.entry("deux", 2), Map.entry("trois", 3), Map.entry("quatre", 4), Map.entry("cinq", 5),
            Map.entry("six", 6), Map.entry("sept", 7), Map.entry("huit", 8), Map.entry("neuf", 9),
            Map.entry("dix", 10), Map.entry("onze", 11), Map.entry("douze", 12), Map.entry("treize", 13),
            Map.entry("quatorze", 14), Map.entry("quinze", 15), Map.entry("seize", 16), Map.entry("vingt", 20),
            Map.entry("trente", 30));

    private static int number(String token) {
        if (token.matches("\\d{1,2}")) {
            return Integer.parseInt(token);
        }
        return WORDS.getOrDefault(token, 0);
    }

    /** La demande de chantier de ce message (null : ce n'en est pas une). */
    static Request understand(String said) {
        String text = " " + BotTalk.clean(said).replace('\'', ' ').replace('-', ' ').replaceAll("\\s+", " ")
                .trim() + " ";
        if (CRAFT.matcher(text).find()) {
            return null;
        }
        if (STOP.matcher(text).find()) {
            return new Request(null, 0, false, null, false, true, false);
        }
        boolean build = BUILD.matcher(text).find();
        boolean zone = ZONE.matcher(text).find();
        SiteJob.Shape shape = null;
        Matcher room = ROOM.matcher(text);
        Matcher walls = WALLS.matcher(text);
        Matcher floor = FLOOR.matcher(text);
        if (room.find() && build) {
            shape = SiteJob.Shape.ROOM;
        } else if (walls.find() && build) {
            shape = SiteJob.Shape.WALLS;
        } else if (floor.find() && build || LAY.matcher(text).find()) {
            shape = SiteJob.Shape.FLOOR;
        } else if (FILL.matcher(text).find() && zone) {
            shape = SiteJob.Shape.FILL;
        } else if (DIG.matcher(text).find() && zone) {
            shape = SiteJob.Shape.DIG;
        }
        if (shape == null) {
            return null;
        }
        // la hauteur (ou la profondeur), puis ce qu'il reste : le bloc
        int height = 0;
        boolean down = false;
        String rest = text;
        Matcher size = HEIGHT.matcher(rest);
        if (size.find()) {
            height = number(size.group(1));
            down = size.group(2).startsWith("profond");
            rest = rest.substring(0, size.start()) + " " + rest.substring(size.end());
        } else {
            Matcher after = HEIGHT_AFTER.matcher(rest);
            if (after.find()) {
                height = number(after.group(2));
                down = after.group(1).startsWith("profond");
                rest = rest.substring(0, after.start()) + " " + rest.substring(after.end());
            } else {
                Matcher noun = HEIGHT_NOUN.matcher(rest);
                if (noun.find()) {
                    height = number(noun.group(1));
                    rest = rest.substring(0, noun.start() + noun.group().indexOf(" de ")) + " "
                            + rest.substring(noun.end());
                }
            }
        }
        boolean held = HELD.matcher(rest).find();
        rest = HELD.matcher(rest).replaceAll(" ");
        for (Pattern words : List.of(STOP, ZONE, DIG, FILL, LAY, FLOOR, WALLS, ROOM, BUILD, FOR_ME)) {
            rest = words.matcher(rest).replaceAll(" ");
        }
        rest = NOISE.matcher(rest).replaceAll(" ");
        BotWords.Wish material = BotWords.parse(rest.replaceAll("\\s+", " ").trim());
        return new Request(shape, height, down, material, held, false, FOR_ME.matcher(text).find());
    }

    /**
     * Dans le chat : une demande de chantier (« creuse la zone », « fais des murs en pierre »,
     * « arrete le chantier »). Vrai si c'en etait une (sinon, on laisse parler le reste).
     */
    static boolean chat(ServerPlayer owner, BotPlayer bot, String rest) {
        Request request = understand(rest);
        if (request == null) {
            return false;
        }
        if (request.stop()) {
            stop(owner);
            return true;
        }
        // « fais-moi un mur » sans zone : sans doute un objet a fabriquer (un muret de pierre)
        if (request.craftLike() && !SiteTool.mark(SiteTool.find(owner)).complete()) {
            return false;
        }
        order(owner, request.shape(), request.height(), request.down(), request.material(), request.held());
        return true;
    }

    /** Le chantier de cette forme dans la zone de son outil ; 1 s'il s'y met. */
    static int order(ServerPlayer owner, SiteJob.Shape shape, int height, boolean down, BotWords.Wish material,
                     boolean held) {
        MinecraftServer server = owner.level().getServer();
        BotRecord record = PlayerBots.of(owner);
        BotPlayer bot = record == null ? null : PlayerBots.online(server, record);
        if (bot == null) {
            return fail(owner, record == null ? "Tu n'as pas de coequipier : /bot invoquer."
                    : record.name() + " n'est pas connecte : /bot rappeler.");
        }
        BotBrain brain = bot.brain();
        ItemStack tool = SiteTool.find(owner);
        if (tool.isEmpty()) {
            brain.say("Montre-moi la zone avec l'outil de chantier (un baton, une ficelle et un lingot de fer ; "
                    + "ou dis-moi : fabrique un outil de chantier).", true);
            return 0;
        }
        SiteMark mark = SiteTool.mark(tool);
        if (!mark.complete()) {
            brain.say("Montre-moi la zone : clic droit sur deux coins avec l'outil de chantier.", true);
            return 0;
        }
        Identifier where = Identifier.tryParse(mark.dimension());
        ServerLevel level = where == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, where));
        if (level == null) {
            brain.say("Je ne trouve plus le monde de cette zone : montre-m'en une autre.", true);
            return 0;
        }
        String block = "";
        Item item = Items.AIR;
        if (shape.builds()) {
            item = material(owner, bot, level, mark, material, held);
            if (item == null) {
                return 0;
            }
            block = BuiltInRegistries.ITEM.getKey(item).toString();
        }
        int rise = height > 0 ? height : mark.height();
        SiteJob.Plan plan = SiteJob.plan(mark, shape, rise, down, block, owner.blockPosition(), level.getMinY(),
                level.getMaxY());
        if (plan.refusal() != null) {
            brain.say(plan.refusal(), true);
            return 0;
        }
        SiteJob job = plan.job();
        int[] counts = count(level, job);
        if (counts[0] + counts[1] == 0) {
            brain.say(shape == SiteJob.Shape.FILL ? "Il n'y a rien a remplir dans cette zone." : shape.builds()
                    ? "C'est deja fait : tout y est." : "Il n'y a rien a creuser dans cette zone.", true);
            return 0;
        }
        GlobalPos post = GlobalPos.of(owner.level().dimension(), owner.blockPosition());
        float yaw = owner.getYRot();
        PlayerBots.update(server, record.id(), saved -> saved.withOrder(BotOrder.SITE, Optional.of(post), yaw,
                AfkAction.NONE).withMind(saved.mind().withSite(Optional.of(job))));
        tool.set(DoHyTeammates.SITE.get(), mark.withJob(Optional.of(job)));
        brain.reset();
        brain.refresh();
        MutableComponent start = switch (shape) {
            case DIG -> Component.literal("Je creuse la zone (" + job.size() + ", " + Plural.of(counts[0], "bloc")
                    + "). Les blocs vont au coffre le plus proche.");
            case FLOOR -> Component.literal("Je refais le sol en ").append(label(item)).append(" (" + job.size() + ", "
                    + Plural.of(counts[1], "bloc") + ").");
            case WALLS -> Component.literal("Je monte les murs en ").append(label(item)).append(" (" + job.size()
                    + ", " + Plural.of(counts[1], "bloc") + ").");
            case FILL -> Component.literal("Je remplis la zone de ").append(label(item)).append(" ("
                    + Plural.of(counts[1], "bloc") + ").");
            case ROOM -> Component.literal("Je construis la piece en ").append(label(item)).append(" (" + job.size()
                    + "), la porte de ton cote (" + Plural.of(counts[1], "bloc") + ").");
        };
        if (shape.builds()) {
            int have = BotGear.count(bot, item) + stocked(bot, level, job, owner, item);
            start.append(have >= counts[1] ? " Je prends ce qu'il faut dans mon sac et les coffres pres d'ici."
                    : " J'en ai " + have + " sous la main, il en faut " + counts[1] + " : mets le reste dans un coffre "
                    + "pres du chantier.");
        }
        brain.say(start, true);
        return 1;
    }

    /** Combien il y en a dans les coffres pres du chantier, de lui et de son proprietaire. */
    private static int stocked(BotPlayer bot, ServerLevel level, SiteJob job, ServerPlayer owner, Item item) {
        BotSite probe = new BotSite(bot);
        probe.job = job;
        int count = 0;
        for (BlockPos chest : probe.chests(level, owner)) {
            for (Map.Entry<ItemResource, Integer> entry : BotChests.contents(level, chest).entrySet()) {
                if (entry.getKey().getItem() == item) {
                    count += entry.getValue();
                }
            }
        }
        return count;
    }

    /**
     * Le bloc a poser : celui que dit son proprietaire (parmi ce qu'il a sous la main, sinon n'importe
     * quel bloc du jeu), celui qu'il tient (« avec ca »), celui choisi dans le menu, ou celui qu'il a en
     * main. Null (et il dit pourquoi) s'il n'y en a pas.
     */
    private static Item material(ServerPlayer owner, BotPlayer bot, ServerLevel level, SiteMark mark,
                                 BotWords.Wish wish, boolean held) {
        BotBrain brain = bot.brain();
        if (held) {
            Item hand = heldBlock(owner);
            if (hand == null) {
                brain.say("Tiens le bloc dans ta main (l'outil dans l'autre), et redis-le-moi.", true);
            }
            return hand;
        }
        if (wish != null && !wish.words().isEmpty()) {
            Map<Item, Integer> counts = stock(bot, level, owner);
            Item found = BotWords.match(wish, counts.keySet(), counts);
            if (found == null) {
                List<Item> all = new ArrayList<>();
                for (Item item : BuiltInRegistries.ITEM) {
                    if (buildable(item)) {
                        all.add(item);
                    }
                }
                found = BotWords.match(wish, all, Map.of());
            }
            if (found == null) {
                brain.say("Je ne connais pas de bloc \"" + wish.text() + "\".", true);
            }
            return found;
        }
        if (!mark.block().isEmpty()) {
            Identifier id = Identifier.tryParse(mark.block());
            Item chosen = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (chosen != null && buildable(chosen)) {
                return chosen;
            }
        }
        Item hand = heldBlock(owner);
        if (hand == null) {
            brain.say("Avec quel bloc ? Dis-le-moi (fais des murs en pierre), tiens-le en main, ou choisis-le dans "
                    + "le menu du chantier.", true);
        }
        return hand;
    }

    private static Item heldBlock(ServerPlayer owner) {
        for (InteractionHand hand : InteractionHand.values()) {
            Item item = owner.getItemInHand(hand).getItem();
            if (buildable(item)) {
                return item;
            }
        }
        return null;
    }

    /**
     * Un bloc a batir : un bloc simple qui arrete les pas (une dalle, un escalier, une barriere
     * comptent ; ni torche, ni fleur, ni rail), ni porte, ni lit, ni coffre ou machine.
     */
    static boolean buildable(Item item) {
        if (!(item instanceof BlockItem blockItem)) {
            return false;
        }
        Block block = blockItem.getBlock();
        if (block == Blocks.AIR || block instanceof DoorBlock || block instanceof BedBlock
                || block instanceof DoublePlantBlock || block instanceof EntityBlock || block instanceof LiquidBlock) {
            return false;
        }
        try {
            return !block.defaultBlockState().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        } catch (RuntimeException error) {
            // un bloc de mod qui veut un vrai monde pour sa forme : on le laisse proposer
            return true;
        }
    }

    /** Les blocs a batir qu'il a sous la main : son sac, les coffres pres de lui et de son proprietaire. */
    static Map<Item, Integer> stock(BotPlayer bot, ServerLevel level, ServerPlayer owner) {
        Map<Item, Integer> found = new LinkedHashMap<>();
        for (int slot = 0; slot < BotGear.BAG; slot++) {
            ItemStack stack = bot.getInventory().getItem(slot);
            if (buildable(stack.getItem())) {
                found.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        if (bot.level() == level) {
            BotBrain brain = bot.brain();
            for (BlockPos chest : BotFetch.sources(bot, level, brain.home(), owner)) {
                for (Map.Entry<ItemResource, Integer> entry : BotChests.contents(level, chest).entrySet()) {
                    Item item = entry.getKey().getItem();
                    if (buildable(item)) {
                        found.merge(item, entry.getValue(), Integer::sum);
                    }
                }
            }
        }
        if (owner != null) {
            for (int slot = 0; slot < owner.getInventory().getContainerSize(); slot++) {
                ItemStack stack = owner.getInventory().getItem(slot);
                if (buildable(stack.getItem())) {
                    found.putIfAbsent(stack.getItem(), 0);
                }
            }
        }
        return found;
    }

    /** « Arrete le chantier » : il laisse tout la ou il en est, et revient te suivre. */
    static int stop(ServerPlayer owner) {
        MinecraftServer server = owner.level().getServer();
        BotRecord record = PlayerBots.of(owner);
        BotPlayer bot = record == null ? null : PlayerBots.online(server, record);
        if (bot == null) {
            return fail(owner, record == null ? "Tu n'as pas de coequipier : /bot invoquer."
                    : record.name() + " n'est pas connecte : /bot rappeler.");
        }
        if (record.order() != BotOrder.SITE) {
            bot.brain().say("Je n'ai pas de chantier en cours.", true);
            return 0;
        }
        String where = bot.brain().siteProgress();
        float yaw = bot.getYRot();
        PlayerBots.update(server, record.id(), saved -> saved.withOrder(BotOrder.FOLLOW, Optional.empty(), yaw,
                AfkAction.NONE).withMind(saved.mind().withSite(Optional.empty())));
        bot.brain().reset();
        bot.brain().refresh();
        bot.brain().say("J'arrete le chantier" + (where.isEmpty() ? "." : " : j'en etais a " + where + "."), true);
        return 1;
    }

    private static int fail(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.RED));
        return 0;
    }

    static MutableComponent label(Item item) {
        return new ItemStack(item).getHoverName().copy();
    }

    /** Sa dimension, d'apres son identifiant (null si elle n'existe plus). */
    static ServerLevel level(MinecraftServer server, SiteJob job) {
        Identifier id = Identifier.tryParse(job.dimension());
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    /** Pour la carte du menu : il y a un monde ou cette zone se trouve. */
    static boolean sameWorld(Level level, SiteMark mark) {
        return level.dimension().identifier().toString().equals(mark.dimension());
    }
}
