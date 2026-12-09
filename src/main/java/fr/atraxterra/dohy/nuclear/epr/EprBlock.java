package fr.atraxterra.dohy.nuclear.epr;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Le reacteur EPR : le bloc qu'on pose, la porte du sas au pied de la face avant. Il se
 * deploie en 5 x 5 x 15 ({@link Epr}) : le radier et son recuperateur de corium, le puits
 * et la cuve, la foret des mecanismes de grappes, les quatre generateurs de vapeur et
 * leurs pompes, le pressuriseur et le pont polaire.
 *
 * <p>Ce bloc est la commande : les parties lui renvoient les clics. Le casser, ou casser
 * n'importe quelle partie, rend le reacteur entier en objet.
 */
public class EprBlock extends Block {

    public static final MapCodec<EprBlock> CODEC = simpleCodec(EprBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    public EprBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Epr.shape(state.getValue(FACING), Epr.CONTROLLER_X, Epr.CONTROLLER_Y, Epr.CONTROLLER_Z);
    }

    /** Tourne vers le joueur ; refuse la pose (et dit pourquoi) si la place manque. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        if (!Epr.fits(context.getLevel(), context.getClickedPos(), facing)) {
            if (!context.getLevel().isClientSide() && context.getPlayer() instanceof ServerPlayer player) {
                player.sendSystemMessage(Epr.noRoom(), true);
            }
            return null;
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    /** Pose : les parties le rejoignent. Si une case s'est remplie entre-temps, la pose est annulee. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level.isClientSide() || oldState.is(state.getBlock())) {
            return;
        }
        Direction facing = state.getValue(FACING);
        if (Epr.fits(level, pos, facing)) {
            Epr.placeParts(level, pos, facing);
        } else {
            level.destroyBlock(pos, true);
        }
    }

    /** La commande est partie : ses parties aussi, sans rien faire tomber. */
    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos,
                                               boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        Epr.removeParts(level, pos, state.getValue(FACING));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer server) {
            server.sendSystemMessage(Component.literal("Reacteur EPR : 4 boucles, 155 bar, 4590 MW thermiques. ")
                    .withStyle(ChatFormatting.GOLD)
                    .append(Component.literal("Cuve, generateurs de vapeur et pompes en place.")
                            .withStyle(ChatFormatting.GRAY)), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
