package fr.atraxterra.dohy.fallendor;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Le concasseur de geodes : une geode en main, clic droit, elle est broyee en endium tellurique ;
 * accroupi, toute la pile y passe. L'endium tellurique donne un fragment d'endium a l'etabli.
 */
public class GeodeCrusherBlock extends HorizontalDirectionalBlock {

    public static final MapCodec<GeodeCrusherBlock> CODEC = simpleCodec(GeodeCrusherBlock::new);

    public GeodeCrusherBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** La bouche du concasseur face a qui le pose. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(DoHyFallendor.GEODE.get())) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (level instanceof ServerLevel server) {
            int count = player.isShiftKeyDown() ? stack.getCount() : 1;
            if (!player.getAbilities().instabuild) {
                stack.shrink(count);
            }
            ItemStack result = new ItemStack(DoHyFallendor.TELLURIC_ENDIUM.get(), count);
            if (!player.getInventory().add(result)) {
                player.drop(result, false);
            }
            server.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.9f, 0.8f);
            server.sendParticles(ParticleTypes.ENCHANTED_HIT, pos.getX() + 0.5d,
                    pos.getY() + 1.05d, pos.getZ() + 0.5d, 12, 0.25d, 0.1d, 0.25d, 0.05d);
            if (player instanceof ServerPlayer target) {
                target.sendSystemMessage(Component.literal(count + " geode" + (count > 1 ? "s broyees" : " broyee")
                        + " : " + count + " endium tellurique.").withStyle(ChatFormatting.LIGHT_PURPLE), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player instanceof ServerPlayer target) {
            target.sendSystemMessage(Component.literal("Une geode en main, clic droit : elle est broyee. "
                    + "Accroupi : toute la pile.").withStyle(ChatFormatting.GRAY), true);
        }
        return InteractionResult.SUCCESS;
    }
}
