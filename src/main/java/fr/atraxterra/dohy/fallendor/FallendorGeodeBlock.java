package fr.atraxterra.dohy.fallendor;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/**
 * La geode de grotte de la V13 ({@code BlockMinerGeode} de JobsReborn) : une boule de pierre moussue
 * posee contre la roche, au sol, au plafond ou sur une paroi, comme une grappe d'amethyste. Elle a
 * deux tailles, la grande (douze pixels) et la petite (huit), et une rarete ({@link GeodeRarity},
 * sa texture), tirees a la pose ; dans l'eau de la strate aquatique, elle y baigne. Sa roche partie,
 * elle tombe. Cassee, elle donne la geode de sa rarete.
 */
public class FallendorGeodeBlock extends Block implements SimpleWaterloggedBlock {

    public static final MapCodec<FallendorGeodeBlock> CODEC = simpleCodec(FallendorGeodeBlock::new);
    /** D'ou elle pointe : la roche qui la porte est de l'autre cote. */
    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
    public static final BooleanProperty LARGE = BooleanProperty.create("large");
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final EnumProperty<GeodeRarity> RARITY = EnumProperty.create("rarity", GeodeRarity.class);

    /** Les formes, pointees vers le nord (posees contre la case du sud), puis tournees. */
    private static final Map<Direction, VoxelShape> SHAPE_LARGE = Shapes.rotateAll(Block.boxZ(12.0d, 4.0d, 16.0d));
    private static final Map<Direction, VoxelShape> SHAPE_SMALL = Shapes.rotateAll(Block.boxZ(8.0d, 8.0d, 16.0d));

    public FallendorGeodeBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.UP).setValue(LARGE, true)
                .setValue(WATERLOGGED, false).setValue(RARITY, GeodeRarity.COMMON));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LARGE, WATERLOGGED, RARITY);
    }

    /** La geode qui pointe vers {@code facing} (sa roche est de l'autre cote), dans l'eau ou non. */
    public BlockState attached(Direction facing, boolean large, boolean water, GeodeRarity rarity) {
        return defaultBlockState().setValue(FACING, facing).setValue(LARGE, large).setValue(WATERLOGGED, water)
                .setValue(RARITY, rarity);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(LARGE) ? SHAPE_LARGE : SHAPE_SMALL).get(state.getValue(FACING));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos support = pos.relative(facing.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level, support, facing);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor,
                                     RandomSource random) {
        if (state.getValue(WATERLOGGED)) {
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        if (direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        boolean water = context.getLevel().getFluidState(context.getClickedPos()).is(Fluids.WATER);
        return attached(context.getClickedFace(), true, water, GeodeRarity.COMMON);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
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
