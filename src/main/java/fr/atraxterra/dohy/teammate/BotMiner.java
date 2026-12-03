package fr.atraxterra.dohy.teammate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Le mineur : une mine en galeries de 1 x 2, comme un joueur qui mine pour les diamants (a la
 * hauteur choisie par son proprietaire) — une galerie principale droit devant (32 blocs), puis des
 * branches de 12 blocs de chaque cote, tous les trois blocs (deux blocs pleins entre deux branches :
 * aucun filon ne passe entre elles).
 *
 * <p>Il prend les minerais qu'il voit dans les murs, le sol et le plafond (le filon entier, a portee
 * de main), pose une torche quand il fait sombre, comble un trou sous ses pieds avec de la pierre
 * de son sac. Il ne casse jamais un bloc qui touche un liquide (la regle de Baritone : la lave ne
 * coule pas sur lui, l'eau n'inonde pas la galerie) : la galerie s'arrete la.
 */
final class BotMiner {

    /** La galerie principale, puis les branches. */
    static final int MAIN = 32;
    static final int BRANCH = 12;
    /** Une branche tous les trois blocs (deux blocs pleins entre deux). */
    static final int SPACING = 3;
    /** Au-dela, un bloc qui ne veut pas rester casse (du gravier qui tombe sans fin) : on laisse. */
    private static final int MAX_DIGS = 12;
    /** Les blocs dont il comble un trou (jamais un bloc precieux de son sac). */
    private static final Set<Item> FILLERS = Set.of(Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT,
            Items.NETHERRACK, Items.STONE, Items.DEEPSLATE, Items.TUFF, Items.ANDESITE, Items.DIORITE, Items.GRANITE,
            Items.BLACKSTONE);

    /** Une galerie droite : d'ou elle part, et vers ou. */
    private record Segment(BlockPos origin, Direction toward, int length) {
        BlockPos cell(int index) {
            return origin.relative(toward, index);
        }
    }

    private final BotPlayer bot;
    private final BotDig dig = new BotDig();
    /** Les galeries arretees (un liquide, un bloc incassable, un claim) : par leur depart et leur sens. */
    private final Set<String> blocked = new HashSet<>();
    private final Map<Long, Integer> digs = new HashMap<>();
    private final ArrayDeque<BlockPos> ores = new ArrayDeque<>();
    private boolean finished;
    /** La mine finie, il n'y regarde de nouveau qu'apres ces ticks. */
    private int idle;
    private boolean warnedTorches;

    BotMiner(BotPlayer bot) {
        this.bot = bot;
    }

    /** Le plan de la mine depuis sa place, dans le sens donne. */
    private static List<Segment> plan(BlockPos post, Direction forward) {
        List<Segment> plan = new ArrayList<>();
        plan.add(new Segment(post, forward, MAIN));
        for (int offset = SPACING; offset < MAIN; offset += SPACING) {
            BlockPos from = post.relative(forward, offset);
            plan.add(new Segment(from, forward.getCounterClockWise(), BRANCH));
            plan.add(new Segment(from, forward.getClockWise(), BRANCH));
        }
        return plan;
    }

    private static String key(Segment segment) {
        return segment.origin().asLong() + ":" + segment.toward().get3DDataValue();
    }

    /**
     * Un tick de mineur ; vrai s'il a de quoi faire. Faux quand la mine est finie (ou qu'il n'a plus
     * de pioche) : il retourne a sa place.
     */
    boolean tick(BotBrain brain, ServerLevel level, BlockPos post, Direction forward) {
        // d'abord le filon en cours : les minerais vus dans les murs
        while (!ores.isEmpty()) {
            BlockPos ore = ores.peekFirst();
            if (!ore(level.getBlockState(ore)) || touchesLiquid(level, ore)
                    || bot.getEyePosition().distanceToSqr(Vec3.atCenterOf(ore)) > 4.5d * 4.5d) {
                ores.pollFirst();
                continue;
            }
            brain.nav().stop();
            switch (dig.tick(bot, level, ore)) {
                case DONE -> {
                    ores.pollFirst();
                    PlayerBots.count(bot, BotStats::ore);
                    vein(level, ore);
                }
                case FAILED -> ores.pollFirst();
                default -> {
                }
            }
            return true;
        }
        if (finished && --idle > 0) {
            return false;
        }
        List<Segment> plan = plan(post, forward);
        for (Segment segment : plan) {
            if (blocked.contains(key(segment))) {
                continue;
            }
            if (segment != plan.get(0) && !(open(level, segment.origin()) && open(level, segment.origin().above()))) {
                // une branche dont le depart n'est pas creuse (la galerie principale s'est arretee avant)
                continue;
            }
            for (int index = 1; index <= segment.length(); index++) {
                BlockPos cell = segment.cell(index);
                if (open(level, cell) && open(level, cell.above()) && floor(level, cell)) {
                    continue;
                }
                return work(brain, level, segment, index);
            }
        }
        if (!finished) {
            finished = true;
            brain.say("J'ai fini la mine : je retourne a ma place.", true);
        }
        idle = 200;
        return false;
    }

    /** Creuser la case suivante d'une galerie, depuis la case d'avant. */
    private boolean work(BotBrain brain, ServerLevel level, Segment segment, int index) {
        finished = false;
        BlockPos cell = segment.cell(index);
        BlockPos stand = segment.cell(index - 1);
        Vec3 at = Vec3.atBottomCenterOf(stand);
        if (bot.position().distanceToSqr(at) > 0.8d * 0.8d) {
            brain.nav().moveTo(at, 0.4d, false);
            if (brain.nav().failures() >= 3) {
                // la case d'avant n'est pas atteignable (une branche au-dela d'une galerie arretee)
                brain.nav().forgetFailures();
                brain.nav().stop();
                stop(segment, null);
            }
            return true;
        }
        brain.nav().stop();
        torch(level, stand);
        for (BlockPos block : new BlockPos[]{cell.above(), cell}) {
            if (open(level, block)) {
                continue;
            }
            if (liquid(level.getBlockState(block)) || touchesLiquid(level, block)) {
                stop(segment, liquidName(level, block));
                return true;
            }
            if (digs.getOrDefault(block.asLong(), 0) >= MAX_DIGS) {
                stop(segment, null);
                return true;
            }
            boolean wasOre = ore(level.getBlockState(block));
            switch (dig.tick(bot, level, block)) {
                case DONE -> {
                    // un bloc qui revient (du gravier qui tombe) se compte : au-dela de douze, on laisse
                    digs.merge(block.asLong(), 1, Integer::sum);
                    if (wasOre) {
                        PlayerBots.count(bot, BotStats::ore);
                    }
                    look(level, block);
                }
                case FAILED -> stop(segment, null);
                default -> {
                }
            }
            return true;
        }
        // la case est ouverte : un sol sous les pieds (un trou comble)
        if (!floor(level, cell) && !bridge(level, cell.below())) {
            stop(segment, "un trou");
        }
        return true;
    }

    private void stop(Segment segment, String why) {
        blocked.add(key(segment));
        dig.reset();
        if (why != null) {
            bot.brain().say("Il y a " + why + " devant : j'arrete cette galerie.", true);
        }
    }

    // -- Les minerais -----------------------------------------------------------------------------------

    /** Un minerai (le tag des minerais, ceux des mods compris, ou un bloc nomme « _ore »). */
    private static boolean ore(BlockState state) {
        if (state.isAir()) {
            return false;
        }
        return state.is(Tags.Blocks.ORES)
                || BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_ore");
    }

    /** Les minerais autour d'un bloc qu'il vient de casser : a prendre avant d'avancer. */
    private void look(ServerLevel level, BlockPos opened) {
        for (Direction side : Direction.values()) {
            BlockPos next = opened.relative(side);
            if (ore(level.getBlockState(next)) && !ores.contains(next)) {
                ores.addLast(next.immutable());
            }
        }
    }

    /** Le filon continue : les memes minerais touchant celui-ci. */
    private void vein(ServerLevel level, BlockPos mined) {
        if (ores.size() < 16) {
            look(level, mined);
        }
    }

    // -- La securite ------------------------------------------------------------------------------------

    private static boolean open(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    private static boolean floor(ServerLevel level, BlockPos cell) {
        BlockPos below = cell.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    private static boolean liquid(BlockState state) {
        return !state.getFluidState().isEmpty();
    }

    /** Un bloc qui touche un liquide : le casser ferait couler la lave (ou l'eau) dans la galerie. */
    private static boolean touchesLiquid(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            if (liquid(level.getBlockState(pos.relative(side)))) {
                return true;
            }
        }
        return false;
    }

    private static String liquidName(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockState state = level.getBlockState(pos.relative(side));
            if (liquid(state)) {
                return state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) ? "de la lave" : "de l'eau";
            }
        }
        return liquid(level.getBlockState(pos)) ? "un liquide" : "un obstacle";
    }

    /** Combler un trou sous ses pieds avec de la pierre de son sac ; faux s'il n'en a pas (ou sur un liquide). */
    private boolean bridge(ServerLevel level, BlockPos hole) {
        BlockState here = level.getBlockState(hole);
        if (liquid(here) || !here.canBeReplaced()) {
            return false;
        }
        int slot = BotGear.find(bot, stack -> FILLERS.contains(stack.getItem()));
        if (slot < 0) {
            return false;
        }
        Item item = bot.getInventory().getItem(slot).getItem();
        Block block = ((net.minecraft.world.item.BlockItem) item).getBlock();
        BotGear.remove(bot, item, 1);
        level.setBlock(hole, block.defaultBlockState(), Block.UPDATE_ALL);
        level.playSound(null, hole, block.defaultBlockState().getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1.0f,
                0.8f);
        bot.swing(InteractionHand.MAIN_HAND, true);
        return true;
    }

    /** Une torche a ses pieds quand il fait trop sombre (les monstres apparaissent sous 1), tous les sept blocs. */
    private void torch(ServerLevel level, BlockPos stand) {
        if (level.getMaxLocalRawBrightness(stand) >= 8 || !level.getBlockState(stand).isAir()) {
            return;
        }
        BlockState torch = Blocks.TORCH.defaultBlockState();
        if (!torch.canSurvive(level, stand)) {
            return;
        }
        if (BotGear.remove(bot, Items.TORCH, 1) <= 0) {
            if (!warnedTorches) {
                warnedTorches = true;
                bot.brain().say("Je n'ai plus de torches : je mine dans le noir.", true);
            }
            return;
        }
        warnedTorches = false;
        level.setBlock(stand, torch, Block.UPDATE_ALL);
        level.playSound(null, stand, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0f, 1.0f);
    }
}
