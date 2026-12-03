package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.farmbot.FarmBot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Les gestes du coequipier dans le monde : recolter et replanter (les memes cultures que le bot
 * de farming), ranger dans un coffre, et trouver ou poser les pieds.
 */
final class BotWork {

    private BotWork() {
    }

    // -- Les cultures ------------------------------------------------------------------------------

    /** Les cultures mures autour d'un point. */
    static List<BlockPos> ripe(ServerLevel level, BlockPos center, int radius, int height) {
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -height, -radius),
                center.offset(radius, height, radius))) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (FarmBot.kindOf(level, pos, level.getBlockState(pos)) != FarmBot.Kind.NONE) {
                found.add(pos.immutable());
            }
        }
        return found;
    }

    static boolean isRipe(ServerLevel level, BlockPos pos) {
        return FarmBot.kindOf(level, pos, level.getBlockState(pos)) != FarmBot.Kind.NONE;
    }

    /**
     * Recolte comme a la main (la casse du joueur : les metiers, les contrats et les claims la
     * voient), puis replante avec une graine de la recolte. Rend le nombre de recoltes.
     */
    static int harvest(BotPlayer bot, ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        switch (FarmBot.kindOf(level, pos, state)) {
            case CROP -> {
                if (!dig(bot, pos)) {
                    return 0;
                }
                replant(bot, level, pos, state);
                return 1;
            }
            case FRUIT -> {
                return dig(bot, pos) ? 1 : 0;
            }
            case CANE -> {
                int top = pos.getY();
                while (level.getBlockState(pos.atY(top + 1)).is(Blocks.SUGAR_CANE)) {
                    top++;
                }
                int cut = 0;
                for (int y = top; y >= pos.getY(); y--) {
                    if (dig(bot, pos.atY(y))) {
                        cut++;
                    }
                }
                return cut > 0 ? 1 : 0;
            }
            case BERRIES -> {
                pick(bot, level, pos, state);
                return 1;
            }
            default -> {
                return 0;
            }
        }
    }

    private static boolean dig(BotPlayer bot, BlockPos pos) {
        bot.swing(InteractionHand.MAIN_HAND, true);
        return bot.gameMode.destroyBlock(pos);
    }

    private static void replant(BotPlayer bot, ServerLevel level, BlockPos pos, BlockState old) {
        Block block = old.getBlock();
        Item seed = block.asItem();
        if (seed == Items.AIR || !level.getBlockState(pos).isAir()) {
            return;
        }
        BlockState fresh = block instanceof CocoaBlock ? old.setValue(CocoaBlock.AGE, 0) : block.defaultBlockState();
        if (!fresh.canSurvive(level, pos) || !BotGear.take(bot, seed)) {
            return;
        }
        level.setBlock(pos, fresh, Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.CROP_PLANTED, SoundSource.BLOCKS, 0.4f, 1.0f);
    }

    /** Les baies se cueillent sans arracher le buisson ; elles vont dans le sac. */
    private static void pick(BotPlayer bot, ServerLevel level, BlockPos pos, BlockState state) {
        bot.swing(InteractionHand.MAIN_HAND, true);
        int age = state.getValue(SweetBerryBushBlock.AGE);
        ItemStack berries = new ItemStack(Items.SWEET_BERRIES, 1 + level.getRandom().nextInt(2) + (age >= 3 ? 1 : 0));
        if (!bot.getInventory().add(berries) && !berries.isEmpty()) {
            Block.popResource(level, pos, berries);
        }
        level.setBlock(pos, state.setValue(SweetBerryBushBlock.AGE, 1), Block.UPDATE_CLIENTS);
        level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1.0f,
                0.8f + level.getRandom().nextFloat() * 0.4f);
    }

    // -- Les coffres ---------------------------------------------------------------------------------

    /** Un coffre ou un baril (ceux des mods compris) ; jamais un four ni un entonnoir. */
    static boolean storage(ServerLevel level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return entity instanceof ChestBlockEntity || entity instanceof BarrelBlockEntity
                || state.is(Tags.Blocks.CHESTS) || state.is(Tags.Blocks.BARRELS);
    }

    /** Le coffre le plus proche d'un point. */
    static BlockPos nearestStorage(ServerLevel level, BlockPos center, int radius) {
        BlockPos best = null;
        double nearest = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -3, -radius),
                center.offset(radius, 3, radius))) {
            if (!level.isLoaded(pos) || !storage(level, pos)) {
                continue;
            }
            double distance = pos.distSqr(center);
            if (distance < nearest) {
                nearest = distance;
                best = pos.immutable();
            }
        }
        return best;
    }

    /** Vide le sac dans ce coffre, sauf ce qu'il garde sur lui ; rend le nombre d'objets ranges. */
    static int store(BotPlayer bot, ServerLevel level, BlockPos pos) {
        ResourceHandler<ItemResource> handler;
        try {
            handler = level.getCapability(Capabilities.Item.BLOCK, pos, null);
        } catch (RuntimeException error) {
            handler = null;
        }
        if (handler == null) {
            return 0;
        }
        Set<Item> seeds = new HashSet<>();
        int moved = 0;
        for (int index = 0; index < BotGear.BAG; index++) {
            ItemStack stack = bot.getInventory().getItem(index);
            if (stack.isEmpty() || BotGear.keep(stack, seeds)) {
                continue;
            }
            try (Transaction transaction = Transaction.openRoot()) {
                int inserted = handler.insert(ItemResource.of(stack), stack.getCount(), transaction);
                if (inserted > 0) {
                    transaction.commit();
                    stack.shrink(inserted);
                    moved += inserted;
                }
            }
        }
        bot.getInventory().setChanged();
        if (moved > 0) {
            bot.swing(InteractionHand.MAIN_HAND, true);
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5f, 0.7f);
        }
        return moved;
    }

    // -- Ou poser les pieds ----------------------------------------------------------------------------

    /** Un endroit ou tenir debout pres d'un point : sol solide, deux blocs libres, ni lave ni feu. */
    static BlockPos safeNear(ServerLevel level, BlockPos center, int radius) {
        for (int ring = 0; ring <= radius; ring++) {
            for (int dy = 0; dy <= 3; dy++) {
                for (int sign = 1; sign >= -1; sign -= 2) {
                    for (int dx = -ring; dx <= ring; dx++) {
                        for (int dz = -ring; dz <= ring; dz++) {
                            if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                                continue;
                            }
                            BlockPos pos = center.offset(dx, dy * sign, dz);
                            if (standable(level, pos)) {
                                return pos;
                            }
                        }
                    }
                    if (dy == 0) {
                        break;
                    }
                }
            }
        }
        return null;
    }

    static boolean standable(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState below = level.getBlockState(pos.below());
        return below.isFaceSturdy(level, pos.below(), Direction.UP) && !below.is(BlockTags.FIRE)
                && !below.is(Blocks.MAGMA_BLOCK) && !below.is(Blocks.CACTUS)
                && clear(level, pos) && clear(level, pos.above());
    }

    private static boolean clear(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        FluidState fluid = state.getFluidState();
        return state.getCollisionShape(level, pos).isEmpty() && !state.is(BlockTags.FIRE)
                && !fluid.is(Fluids.LAVA) && !fluid.is(Fluids.FLOWING_LAVA);
    }

    /** Le point de reapparition du monde, au sol (son chunk charge d'abord : sinon, pas de sol). */
    static BlockPos worldSpawn(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        BlockPos spawn = overworld.getRespawnData().pos();
        overworld.getChunk(spawn.getX() >> 4, spawn.getZ() >> 4);
        BlockPos ground = overworld.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn);
        BlockPos safe = safeNear(overworld, ground, 4);
        return safe != null ? safe : ground;
    }
}
