package fr.atraxterra.dohy.palamod.yggdrasil;

import com.mojang.serialization.MapCodec;
import fr.atraxterra.dohy.palamod.machine.ServerTicking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * L'Atelier des maitrises ({@code workbench_magic} d'Yggdrasil) : un clic droit ouvre l'arbre, et
 * c'est ici seulement qu'on debloque. Un joueur a la fois : « Cet atelier est deja utilise par... ».
 * Le modele du jar deborde un peu du bloc ; son rendu le recentre ({@code SeatRenderer}).
 */
public class YggdrasilSeatBlock extends BaseEntityBlock {

    public static final MapCodec<YggdrasilSeatBlock> CODEC = simpleCodec(YggdrasilSeatBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 15, 16);

    public YggdrasilSeatBlock(Properties properties) {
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
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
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
        return new YggdrasilSeatBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof YggdrasilSeatBlockEntity seat) {
            if (seat.busyFor(server)) {
                server.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(
                        "Cet atelier est deja utilise par " + seat.userName()).withStyle(ChatFormatting.RED)));
            } else {
                seat.take(server);
                Mastery.openAtSeat(server, pos);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** Le serveur surveille le joueur assis ; le client joue le son de l'atelier en marche. */
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return (tickLevel, pos, tickState, entity) -> {
                if (entity instanceof YggdrasilSeatBlockEntity seat) {
                    YggdrasilSeatBlockEntity.clientTick.accept(seat);
                }
            };
        }
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof ServerTicking seat) {
                seat.serverTick();
            }
        };
    }
}
