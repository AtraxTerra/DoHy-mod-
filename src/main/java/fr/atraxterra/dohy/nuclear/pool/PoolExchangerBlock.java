package fr.atraxterra.dohy.nuclear.pool;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * L'echangeur de piscine ({@link PoolExchangerBlockEntity}) : un bloc pose contre l'eau d'une piscine
 * de combustible, ou se branchent deux tuyaux de NTM NEXT. Clic droit : l'etat de la piscine et de
 * ses cuves ; un recipient de caloporteur en main le verse.
 */
public class PoolExchangerBlock extends BaseEntityBlock {

    public static final MapCodec<PoolExchangerBlock> CODEC = simpleCodec(PoolExchangerBlock::new);

    public PoolExchangerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PoolExchangerBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return null;
        }
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof PoolExchangerBlockEntity exchanger) {
                exchanger.serverTick();
            }
        };
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof PoolExchangerBlockEntity exchanger)) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (level.isClientSide()) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        boolean moved;
        try (Transaction transaction = Transaction.openRoot()) {
            moved = FluidUtil.interactWithFluidHandler(player, hand, pos, exchanger.tank(), transaction);
            if (moved) {
                transaction.commit();
            }
        }
        if (!moved) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        PoolReports.exchanger((ServerLevel) level, pos, exchanger, player);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (level instanceof ServerLevel server
                && level.getBlockEntity(pos) instanceof PoolExchangerBlockEntity exchanger) {
            PoolReports.exchanger(server, pos, exchanger, player);
        }
        return InteractionResult.SUCCESS;
    }
}
