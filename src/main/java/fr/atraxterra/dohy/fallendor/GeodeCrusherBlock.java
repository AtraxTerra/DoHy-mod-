package fr.atraxterra.dohy.fallendor;

import com.mojang.serialization.MapCodec;
import fr.atraxterra.dohy.palamod.machine.ServerTicking;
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
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/**
 * Le concasseur de geodes, la machine de la V13 ({@code BlockMinerGeodeCrusher} de JobsReborn) : trois
 * blocs de long et deux de haut, pose dans le sens du regard de qui le pose, sa face (le panneau aux
 * trois voyants) tournee vers lui. Le bloc vise porte la machine, au milieu ; les cinq autres parties
 * (devant, derriere et les trois du dessus) renvoient a elle, comme les parties de machine de la V13,
 * et prennent les formes de ses six boites. Un clic droit sur n'importe quelle partie ouvre son ecran ;
 * une geode fermee, du fuel ou un module en main, ils vont dans leurs cases. La machine
 * ({@link GeodeCrusherBlockEntity}) pre-ouvre les geodes une a une, sa roue tournant le temps du
 * travail (dessinee par {@code GeodeCrusherRenderer}). Cassee, elle rend son contenu.
 *
 * <p>Un concasseur d'avant (un seul bloc, sans ses parties) reste en place et marche : seules les
 * parties tombent quand la principale manque.
 */
public class GeodeCrusherBlock extends BaseEntityBlock {

    public static final MapCodec<GeodeCrusherBlock> CODEC = simpleCodec(GeodeCrusherBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    /** Une partie de la machine : sa case depuis la principale, vers la face et vers le haut. */
    public enum Part implements StringRepresentable {
        MAIN("main", 0, 0),
        FRONT("front", 1, 0),
        BACK("back", -1, 0),
        MAIN_TOP("main_top", 0, 1),
        FRONT_TOP("front_top", 1, 1),
        BACK_TOP("back_top", -1, 1);

        private final String name;
        private final int forward;
        private final int up;

        Part(String name, int forward, int up) {
            this.name = name;
            this.forward = forward;
            this.up = up;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        /** La case de cette partie, pour une machine dont la principale est en {@code main}. */
        public BlockPos at(BlockPos main, Direction facing) {
            return main.relative(facing, forward).above(up);
        }

        /** La case de la principale, depuis cette partie. */
        public BlockPos main(BlockPos pos, Direction facing) {
            return pos.relative(facing, -forward).below(up);
        }
    }

    /**
     * Les six boites de la V13 (en pixels, la face vers le nord) : pleines au milieu et devant, plus
     * etroites derriere (la tour de la roue) ; celles du dessus s'arretent au haut du bloc.
     */
    private static final Map<Part, Map<Direction, VoxelShape>> SHAPES = new EnumMap<>(Part.class);

    static {
        VoxelShape full = Shapes.block();
        SHAPES.put(Part.MAIN, Shapes.rotateHorizontal(full));
        SHAPES.put(Part.FRONT, Shapes.rotateHorizontal(full));
        SHAPES.put(Part.BACK, Shapes.rotateHorizontal(Block.box(2.0d, 0.0d, 0.0d, 14.0d, 16.0d, 11.0d)));
        SHAPES.put(Part.MAIN_TOP, Shapes.rotateHorizontal(full));
        SHAPES.put(Part.FRONT_TOP, Shapes.rotateHorizontal(full));
        SHAPES.put(Part.BACK_TOP, Shapes.rotateHorizontal(Block.box(2.0d, 0.0d, 0.0d, 14.0d, 7.0d, 6.0d)));
    }

    public GeodeCrusherBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH).setValue(PART, Part.MAIN));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    /** La partie principale d'une partie. */
    public static BlockPos main(BlockPos pos, BlockState state) {
        return state.getValue(PART).main(pos, state.getValue(FACING));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(PART)).get(state.getValue(FACING));
    }

    // -- Six parties ------------------------------------------------------------------------------

    /** La face vers qui le pose ; il faut la place des six parties, et personne dedans. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Direction facing = context.getHorizontalDirection().getOpposite();
        BlockState state = defaultBlockState().setValue(FACING, facing).setValue(PART, Part.MAIN);
        for (Part part : Part.values()) {
            if (part == Part.MAIN) {
                continue;
            }
            BlockPos cell = part.at(pos, facing);
            if (cell.getY() > level.getMaxY() || !level.getBlockState(cell).canBeReplaced(context)
                    || !level.isUnobstructed(state.setValue(PART, part), cell,
                    CollisionContext.placementContext(context.getPlayer()))) {
                return null;
            }
        }
        return state;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        Direction facing = state.getValue(FACING);
        for (Part part : Part.values()) {
            if (part != Part.MAIN) {
                level.setBlock(part.at(pos, facing), state.setValue(PART, part), Block.UPDATE_ALL);
            }
        }
    }

    /** Une partie sans sa principale tombe ; ses voisines la suivent. */
    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor,
                                     RandomSource random) {
        if (state.getValue(PART) != Part.MAIN) {
            BlockState main = level.getBlockState(main(pos, state));
            if (!main.is(this) || main.getValue(PART) != Part.MAIN
                    || main.getValue(FACING) != state.getValue(FACING)) {
                return Blocks.AIR.defaultBlockState();
            }
        }
        return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighbor, random);
    }

    /**
     * Casser une partie casse la machine : sa principale part, et rend l'objet (sa table de butin, la
     * principale seulement), sauf en creatif.
     */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && state.getValue(PART) != Part.MAIN) {
            BlockPos main = main(pos, state);
            if (level.getBlockState(main).is(this)) {
                level.destroyBlock(main, !player.isCreative(), player);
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

    // -- La machine -------------------------------------------------------------------------------

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == Part.MAIN ? new GeodeCrusherBlockEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        if (level.isClientSide() || state.getValue(PART) != Part.MAIN) {
            return null;
        }
        return (tickLevel, pos, tickState, entity) -> {
            if (entity instanceof ServerTicking machine) {
                machine.serverTick();
            }
        };
    }

    private static GeodeCrusherBlockEntity machine(Level level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(main(pos, state)) instanceof GeodeCrusherBlockEntity machine ? machine : null;
    }

    /**
     * Sur une partie sans la machine (la principale passe par {@code PalaMachineEvents}) : une geode
     * fermee, du fuel ou un module en main vont dans leurs cases ; sinon l'ecran s'ouvre.
     */
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        GeodeCrusherBlockEntity machine = machine(level, pos, state);
        if (machine != null && player instanceof ServerPlayer server && !player.isShiftKeyDown()
                && machine.feed(server, stack)) {
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        GeodeCrusherBlockEntity machine = machine(level, pos, state);
        if (machine != null && player instanceof ServerPlayer server && machine.canOpen(server)) {
            server.openMenu(machine);
        }
        return InteractionResult.SUCCESS;
    }
}
