package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Le bucheron : autour de sa place, il abat les arbres (le tronc entier, du bas vers le haut, a la
 * hache s'il en a une), ramasse ce qui tombe (les pousses, les pommes, les batons), replante une
 * pousse de la meme essence sur chaque souche, et range le bois au coffre.
 *
 * <p>Un arbre n'est un arbre que s'il porte des feuilles naturelles (non persistantes : un joueur
 * ne peut pas en poser) ; une cabane en buches, sans feuilles ou avec des feuilles posees, n'est
 * jamais touchee — la regle des mods de bucheron.
 */
final class BotLumber {

    /** Le rayon autour de sa place. */
    static final int RADIUS = 10;
    /** Le minimum de feuilles naturelles contre le tronc pour que ce soit un arbre. */
    private static final int MIN_LEAVES = 6;
    /** Le plus gros arbre (les chenes noirs, les grands sapins). */
    private static final int MAX_LOGS = 200;

    private record Tree(BlockPos base, List<BlockPos> logs, Item sapling) {
    }

    private record Replant(BlockPos pos, Item sapling) {
    }

    private final BotPlayer bot;
    private final BotDig dig = new BotDig();
    private Tree tree;
    private int index;
    private int scanTimer;
    private int collectTimer;
    private ItemEntity pickup;
    /** Les souches qui ne sont pas des arbres (ou ou il ne passe pas) : il n'y revient qu'apres ce tick. */
    private final Map<Long, Long> skip = new HashMap<>();
    private final Set<Integer> ignored = new HashSet<>();
    private final List<Replant> replant = new ArrayList<>();
    /** Les arbres abattus depuis le dernier tour au coffre. */
    private int cut;

    BotLumber(BotPlayer bot) {
        this.bot = bot;
    }

    int cut() {
        return cut;
    }

    void stored() {
        cut = 0;
    }

    /** Un tick de bucheron ; vrai s'il a de quoi faire (un arbre, une pousse a planter, du bois au sol). */
    boolean tick(BotBrain brain, ServerLevel level, BlockPos center) {
        long now = level.getGameTime();
        if (tree == null && --scanTimer <= 0) {
            scanTimer = 40;
            tree = find(level, center, now);
            index = 0;
        }
        if (tree != null) {
            chop(brain, level, now);
            return true;
        }
        return plant(brain, level) || collect(brain, level, center);
    }

    // -- Abattre ---------------------------------------------------------------------------------------

    private void chop(BotBrain brain, ServerLevel level, long now) {
        // les buches deja tombees (un joueur, le feu) : on passe
        while (index < tree.logs().size() && !level.getBlockState(tree.logs().get(index)).is(BlockTags.LOGS)) {
            index++;
        }
        if (index >= tree.logs().size()) {
            felled();
            return;
        }
        Vec3 stump = Vec3.atCenterOf(tree.base());
        if (!within(stump)) {
            brain.nav().moveTo(stump, 2.0d, false);
            if (brain.nav().failures() >= 3) {
                giveUp(brain, now);
            }
            return;
        }
        brain.nav().stop();
        switch (dig.tick(bot, level, tree.logs().get(index))) {
            case DONE -> index++;
            case FAILED -> giveUp(brain, now);
            default -> {
            }
        }
    }

    /**
     * A portee de main, comme un joueur (des yeux, la portee du jeu moins une marge) : sous un petit
     * chene, le bas du feuillage l'empeche souvent d'aller jusqu'au tronc.
     */
    private boolean within(Vec3 point) {
        double reach = bot.blockInteractionRange() - 0.5d;
        return bot.getEyePosition().distanceToSqr(point) <= reach * reach;
    }

    private void giveUp(BotBrain brain, long now) {
        skip.put(tree.base().asLong(), now + 6000L);
        tree = null;
        dig.reset();
        brain.nav().forgetFailures();
        brain.nav().stop();
    }

    private void felled() {
        PlayerBots.count(bot, BotStats::tree);
        cut++;
        if (tree.sapling() != null) {
            replant.add(new Replant(tree.base(), tree.sapling()));
        }
        tree = null;
        // les feuilles tombent : un premier coup d'oeil au sol bientot
        scanTimer = 40;
        collectTimer = 60;
    }

    /** L'arbre le plus proche de lui, autour de sa place (null s'il n'y en a pas). */
    private Tree find(ServerLevel level, BlockPos center, long now) {
        skip.values().removeIf(until -> until < now);
        List<BlockPos> stumps = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -3, -RADIUS),
                center.offset(RADIUS, 4, RADIUS))) {
            if (!level.isLoaded(pos) || skip.containsKey(pos.asLong())
                    || !level.getBlockState(pos).is(BlockTags.LOGS)) {
                continue;
            }
            BlockState below = level.getBlockState(pos.below());
            if (!below.is(BlockTags.LOGS) && below.is(BlockTags.DIRT)) {
                stumps.add(pos.immutable());
            }
        }
        stumps.sort(Comparator.comparingDouble(pos -> bot.distanceToSqr(Vec3.atCenterOf(pos))));
        for (BlockPos stump : stumps) {
            Tree found = ClaimProtection.allows(bot, level, stump) ? tree(level, stump) : null;
            if (found != null) {
                return found;
            }
            // une cabane, un tronc sans feuilles : on n'y revient pas avant cinq minutes
            skip.put(stump.asLong(), now + 6000L);
        }
        return null;
    }

    /** Le tronc qui part de cette souche (les buches qui se touchent), s'il porte assez de feuilles naturelles. */
    private static Tree tree(ServerLevel level, BlockPos stump) {
        Block kind = level.getBlockState(stump).getBlock();
        List<BlockPos> logs = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        open.add(stump);
        seen.add(stump.asLong());
        int leaves = 0;
        while (!open.isEmpty() && logs.size() < MAX_LOGS) {
            BlockPos pos = open.poll();
            logs.add(pos);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos next = pos.offset(dx, dy, dz);
                        if (next.getY() < stump.getY() || next.getY() > stump.getY() + 32
                                || Math.abs(next.getX() - stump.getX()) > 7 || Math.abs(next.getZ() - stump.getZ()) > 7
                                || !seen.add(next.asLong()) || !level.isLoaded(next)) {
                            continue;
                        }
                        BlockState state = level.getBlockState(next);
                        if (state.is(kind)) {
                            open.add(next.immutable());
                        } else if (natural(state)) {
                            leaves++;
                        }
                    }
                }
            }
        }
        if (leaves < MIN_LEAVES || logs.size() >= MAX_LOGS) {
            return null;
        }
        logs.sort(Comparator.comparingInt(BlockPos::getY));
        return new Tree(stump, logs, sapling(kind));
    }

    /** Des feuilles d'arbre, pas posees par un joueur. */
    private static boolean natural(BlockState state) {
        return state.is(BlockTags.LEAVES)
                && (!state.hasProperty(LeavesBlock.PERSISTENT) || !state.getValue(LeavesBlock.PERSISTENT));
    }

    /** La pousse de cette essence : {@code oak_log} donne {@code oak_sapling} (le paletuvier : sa propagule). */
    static Item sapling(Block log) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(log);
        String wood = id.getPath().replace("stripped_", "").replaceAll("_(log|wood)$", "");
        String path = wood.equals("mangrove") ? "mangrove_propagule" : wood + "_sapling";
        Item item = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath(id.getNamespace(), path))
                .orElse(Items.AIR);
        return item == Items.AIR || !(item instanceof BlockItem) ? null : item;
    }

    // -- Replanter et ramasser -------------------------------------------------------------------------

    /** Une pousse sur une souche, s'il en a une de cette essence ; vrai s'il y va. */
    private boolean plant(BotBrain brain, ServerLevel level) {
        Iterator<Replant> spots = replant.iterator();
        while (spots.hasNext()) {
            Replant spot = spots.next();
            BlockState here = level.getBlockState(spot.pos());
            if (!here.isAir() && !here.canBeReplaced()) {
                spots.remove();
                continue;
            }
            if (BotGear.count(bot, spot.sapling()) <= 0) {
                // pas encore de pousse : elles tombent des feuilles, il les ramasse d'abord
                continue;
            }
            Vec3 at = Vec3.atCenterOf(spot.pos());
            if (!within(at)) {
                brain.nav().moveTo(at, 2.0d, false);
                if (brain.nav().failures() >= 3) {
                    brain.nav().forgetFailures();
                    spots.remove();
                }
                return true;
            }
            brain.nav().stop();
            bot.lookAt(EntityAnchorArgument.Anchor.EYES, at);
            BlockState sapling = ((BlockItem) spot.sapling()).getBlock().defaultBlockState();
            if (sapling.canSurvive(level, spot.pos()) && BotGear.take(bot, spot.sapling())) {
                level.setBlock(spot.pos(), sapling, Block.UPDATE_ALL);
                level.playSound(null, spot.pos(), sapling.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1.0f,
                        0.8f);
                bot.swing(InteractionHand.MAIN_HAND, true);
            }
            spots.remove();
            return true;
        }
        return false;
    }

    /** Ce que les arbres laissent au sol (bois, pousses, pommes, batons) : il marche dessus pour le ramasser. */
    private boolean collect(BotBrain brain, ServerLevel level, BlockPos center) {
        if (pickup != null && (!pickup.isAlive() || pickup.distanceToSqr(Vec3.atCenterOf(center)) > 16.0d * 16.0d)) {
            pickup = null;
        }
        if (pickup == null) {
            if (--collectTimer > 0) {
                return false;
            }
            collectTimer = 40;
            AABB area = new AABB(center).inflate(RADIUS, 4.0d, RADIUS);
            double nearest = Double.MAX_VALUE;
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area,
                    item -> wood(item.getItem()) && !item.hasPickUpDelay() && !ignored.contains(item.getId()))) {
                double distance = bot.distanceToSqr(item);
                if (distance < nearest) {
                    nearest = distance;
                    pickup = item;
                }
            }
            if (pickup == null) {
                return false;
            }
        }
        brain.nav().moveTo(pickup.position(), 0.3d, false);
        if (brain.nav().failures() >= 3) {
            ignored.add(pickup.getId());
            pickup = null;
            brain.nav().forgetFailures();
            brain.nav().stop();
        }
        return true;
    }

    private static boolean wood(ItemStack stack) {
        return stack.is(ItemTags.LOGS) || stack.is(ItemTags.SAPLINGS) || stack.is(Items.STICK) || stack.is(Items.APPLE);
    }
}
