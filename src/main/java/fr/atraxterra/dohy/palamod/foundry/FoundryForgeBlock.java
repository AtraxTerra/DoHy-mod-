package fr.atraxterra.dohy.palamod.foundry;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/**
 * La Fonderie ancestrale ({@code BlockFoundryForge} de PalaFoundry) : le bloc du milieu, au sol, qui
 * porte l'entite de bloc et le rendu du modele. Posee, elle se deploie sur cinq blocs de large et
 * trois de profondeur ({@link FoundryShape}) ; il lui faut la place, sinon la pose est refusee
 * (« Pas assez de place pour poser la Fonderie ancestrale », le message du jar). Un clic droit,
 * sur elle ou sur une de ses parties, ouvre l'ecran de la forge ({@link Foundry}).
 *
 * <p>{@link #FACING} est la direction ou regarde sa face avant : vers le joueur qui la pose.
 */
public class FoundryForgeBlock extends BaseEntityBlock {

    public static final MapCodec<FoundryForgeBlock> CODEC = simpleCodec(FoundryForgeBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    public FoundryForgeBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        if (!FoundryShape.fits(context.getLevel(), context.getClickedPos(), facing)) {
            if (context.getPlayer() instanceof ServerPlayer player) {
                player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(
                        "Pas assez de place pour poser la Fonderie ancestrale : 5 x 3 au sol, 2 de haut")
                        .withStyle(ChatFormatting.RED)));
            }
            return null;
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    /** Posee par un joueur : ses parties prennent leurs cases. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide()) {
            placeParts(level, pos, state.getValue(FACING));
        }
    }

    static void placeParts(Level level, BlockPos pos, Direction facing) {
        for (Map.Entry<BlockPos, BlockState> part : FoundryShape.parts(pos, facing).entrySet()) {
            level.setBlock(part.getKey(), part.getValue(), Block.UPDATE_ALL);
        }
    }

    /** La forge retiree (cassee, explosee, commande) : ses parties disparaissent avec elle. */
    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        Direction facing = state.getValue(FACING);
        for (Map.Entry<BlockPos, BlockState> part : FoundryShape.parts(pos, facing).entrySet()) {
            BlockState current = level.getBlockState(part.getKey());
            if (current.is(PalaFoundry.PART.get()) && current.getValue(FoundryForgePartBlock.FACING) == facing
                    && current.getValue(FoundryForgePartBlock.DX).equals(part.getValue().getValue(FoundryForgePartBlock.DX))
                    && current.getValue(FoundryForgePartBlock.DY).equals(part.getValue().getValue(FoundryForgePartBlock.DY))
                    && current.getValue(FoundryForgePartBlock.DZ).equals(part.getValue().getValue(FoundryForgePartBlock.DZ))) {
                level.setBlock(part.getKey(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FoundryShape.shape(state.getValue(FACING), 0, 0, 0);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FoundryForgeBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player instanceof ServerPlayer server) {
            Foundry.open(server, pos);
        }
        return InteractionResult.SUCCESS;
    }

    /** Le client fait monter les etincelles et la fumee du foyer. */
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (!level.isClientSide()) {
            return null;
        }
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof FoundryForgeBlockEntity forge) {
                FoundryForgeBlockEntity.clientTick.accept(forge);
            }
        };
    }
}
