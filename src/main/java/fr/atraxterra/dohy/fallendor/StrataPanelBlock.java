package fr.atraxterra.dohy.fallendor;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Le panneau des strates de la V13 ({@code BlockMinerPanel} de JobsReborn) : un chevalet ou sont
 * peintes les couches de la grotte, son cristal flottant au-dessus. Un clic droit ouvre l'ecran des
 * strates ({@link StrataScreens}). Il se dresse a l'arrivee de chaque strate de la grotte du joueur
 * ({@code CaveBuilder}), et un administrateur peut en poser un ailleurs (au spawn, pres du
 * contremaitre) ; seul le creatif le casse.
 *
 * <p>Trois cases de haut, comme le corps du chevalet (38 pixels dans la V13) : la case posee porte le
 * modele ({@link StrataPanelBlockEntity}, dessine par {@code StrataPanelRenderer}), les deux du dessus
 * ne font que le tenir et ouvrir l'ecran. Le tableau regarde vers qui le pose.
 */
public class StrataPanelBlock extends BaseEntityBlock {

    public static final MapCodec<StrataPanelBlock> CODEC = simpleCodec(StrataPanelBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    /** Une case du panneau, depuis le bas. */
    public enum Part implements StringRepresentable {
        BOTTOM("bottom", 0),
        MIDDLE("middle", 1),
        TOP("top", 2);

        private final String name;
        private final int up;

        Part(String name, int up) {
            this.name = name;
            this.up = up;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        public int up() {
            return up;
        }
    }

    private static final VoxelShape BODY = Block.box(1.0d, 0.0d, 1.0d, 15.0d, 16.0d, 15.0d);
    /** Le haut du chevalet : 38,5 pixels en tout, et ses deux bras. */
    private static final VoxelShape HEAD = Block.box(2.0d, 0.0d, 2.0d, 14.0d, 6.5d, 14.0d);

    public StrataPanelBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH).setValue(PART, Part.BOTTOM));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    /** La case du bas d'un panneau, depuis l'une de ses cases. */
    public static BlockPos base(BlockPos pos, BlockState state) {
        return pos.below(state.getValue(PART).up());
    }

    /** Le panneau entier, tourne vers {@code facing}, depuis sa case du bas. */
    public static void place(Level level, BlockPos base, Direction facing, Block block) {
        BlockState state = block.defaultBlockState().setValue(FACING, facing);
        for (Part part : Part.values()) {
            level.setBlock(base.above(part.up()), state.setValue(PART, part), Block.UPDATE_ALL);
        }
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(PART) == Part.TOP ? HEAD : BODY;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        for (int up = 1; up < Part.values().length; up++) {
            BlockPos cell = pos.above(up);
            if (cell.getY() > level.getMaxY() || !level.getBlockState(cell).canBeReplaced(context)) {
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(PART, Part.BOTTOM);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        for (Part part : Part.values()) {
            if (part != Part.BOTTOM) {
                level.setBlock(pos.above(part.up()), state.setValue(PART, part), Block.UPDATE_ALL);
            }
        }
    }

    /** Une case sans le bas du panneau tombe ; le bas sans ses cases du dessus aussi. */
    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor,
                                     RandomSource random) {
        if (direction.getAxis().isVertical()) {
            int up = state.getValue(PART).up();
            boolean partner = direction == Direction.UP ? up < Part.TOP.up() : up > Part.BOTTOM.up();
            if (partner && !(neighbor.is(this) && neighbor.getValue(FACING) == state.getValue(FACING)
                    && neighbor.getValue(PART).up() == up + (direction == Direction.UP ? 1 : -1))) {
                return Blocks.AIR.defaultBlockState();
            }
        }
        return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
    }

    /** Casser une case casse le panneau : l'objet tombe une fois, depuis le bas (sauf en creatif). */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && state.getValue(PART) != Part.BOTTOM) {
            BlockPos base = base(pos, state);
            if (level.getBlockState(base).is(this)) {
                level.destroyBlock(base, !player.isCreative(), player);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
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
        return state.getValue(PART) == Part.BOTTOM ? new StrataPanelBlockEntity(pos, state) : null;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player instanceof ServerPlayer server) {
            StrataScreens.open(server);
        }
        return InteractionResult.SUCCESS;
    }
}
