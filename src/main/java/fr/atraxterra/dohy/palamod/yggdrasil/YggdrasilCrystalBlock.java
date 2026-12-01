package fr.atraxterra.dohy.palamod.yggdrasil;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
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
 * Le Grand cristal d'arcanium ({@code colossal_crystal} d'Yggdrasil) : un bloc au pied du cristal,
 * dont le rendu dresse le colosse, ses chaines et ses ancres ({@code CrystalRenderer}). Il n'a pas
 * d'etat propre : tous les cristaux du serveur montrent le meme ({@link Crystal}). Un clic droit dit
 * ou il en est.
 */
public class YggdrasilCrystalBlock extends BaseEntityBlock {

    public static final MapCodec<YggdrasilCrystalBlock> CODEC = simpleCodec(YggdrasilCrystalBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 16, 14);

    public YggdrasilCrystalBlock(Properties properties) {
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
        return new YggdrasilCrystalBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player instanceof ServerPlayer server) {
            MinecraftServer minecraft = server.level().getServer();
            Crystal.Data data = Crystal.data(minecraft);
            String line = switch (data.phase()) {
                case Crystal.OVERCHARGE -> "Surcharge ! L'eveil est imminent.";
                case Crystal.ACTIVE -> {
                    MasteryConfig.Event event = MasteryConfig.crystal().event(data.event());
                    yield "Eveille : " + (event == null ? data.event() : event.name() + ". " + event.description());
                }
                case Crystal.COOLDOWN -> "Le Cristal se repose.";
                default -> "Eveil du cristal : " + (int) Math.min(data.charge(), Crystal.target(minecraft)) + " / "
                        + Crystal.target(minecraft) + ". Chaque gemme depensee a l'Atelier le charge.";
            };
            server.sendSystemMessage(Component.literal("[Cristal] ").withStyle(ChatFormatting.DARK_PURPLE)
                    .append(Component.literal(line).withStyle(ChatFormatting.LIGHT_PURPLE)));
        }
        return InteractionResult.SUCCESS;
    }

    /** Le client note qu'un cristal est la : la jauge du HUD s'affiche pres de lui. */
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (!level.isClientSide()) {
            return null;
        }
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof YggdrasilCrystalBlockEntity crystal) {
                YggdrasilCrystalBlockEntity.clientTick.accept(crystal);
            }
        };
    }
}
