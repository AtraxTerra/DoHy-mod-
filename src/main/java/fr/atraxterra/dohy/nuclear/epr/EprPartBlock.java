package fr.atraxterra.dohy.nuclear.epr;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Une partie du reacteur EPR : une des 374 cases autour de la commande ({@link EprBlock}).
 *
 * <p>Elle porte son morceau du modele (un modele par case, tourne selon {@link #FACING})
 * et ses boites de collision, et renvoie le reste a la commande : les clics, l'objet de
 * la pioche du createur. Elle ne laisse rien tomber : casser une partie casse le reacteur,
 * qui tombe en objet depuis sa commande. Une partie retiree autrement (explosion, commande)
 * fait de meme.
 */
public class EprPartBlock extends Block {

    public static final MapCodec<EprPartBlock> CODEC = simpleCodec(EprPartBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** La case dans le reacteur : x de 0 a 4, y de 0 a 14, z de 0 a 4. */
    public static final IntegerProperty X = IntegerProperty.create("x", 0, Epr.WIDTH - 1);
    public static final IntegerProperty Y = IntegerProperty.create("y", 0, Epr.HEIGHT - 1);
    public static final IntegerProperty Z = IntegerProperty.create("z", 0, Epr.DEPTH - 1);
    /**
     * Le fond de cuve perce par le corium : les cases que la breche touche ({@link EprShapes#BROKEN})
     * prennent un autre modele quand la cuve cede ({@code EprBlockEntity}).
     */
    public static final BooleanProperty PERCEE = BooleanProperty.create("percee");

    public EprPartBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(X, 0).setValue(Y, 0).setValue(Z, 0).setValue(PERCEE, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, X, Y, Z, PERCEE);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Epr.shape(state.getValue(FACING), state.getValue(X), state.getValue(Y), state.getValue(Z));
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    /** La position de la commande de cette partie. */
    public static BlockPos controllerPos(BlockPos pos, BlockState state) {
        return Epr.controllerOf(pos, state.getValue(FACING), state.getValue(X), state.getValue(Y),
                state.getValue(Z));
    }

    /** La commande, si elle est la et tournee comme la partie ; sinon {@code null}. */
    private static BlockState controllerState(LevelReader level, BlockPos controller, BlockState part) {
        BlockState state = level.getBlockState(controller);
        if (state.is(DoHyEpr.EPR.get()) && state.getValue(EprBlock.FACING) == part.getValue(FACING)) {
            return state;
        }
        return null;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos controller = controllerPos(pos, state);
        BlockState target = controllerState(level, controller, state);
        if (target == null) {
            return InteractionResult.PASS;
        }
        return target.useItemOn(stack, level, player, hand, hit.withPosition(controller));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        BlockPos controller = controllerPos(pos, state);
        BlockState target = controllerState(level, controller, state);
        if (target == null) {
            return InteractionResult.PASS;
        }
        return target.useWithoutItem(level, player, hit.withPosition(controller));
    }

    /**
     * Une partie n'a pas d'entite de bloc : NeoForge ne sait donc pas qu'un piquage vient d'apparaitre.
     * On le lui dit, pour que les tuyaux deja poses (ceux d'AE2 et de tout mod qui garde en memoire la
     * capacite de la case voisine) le voient sans attendre le rechargement du chunk.
     */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        level.invalidateCapabilities(pos);
    }

    /** Casser une partie, c'est casser le reacteur : il tombe depuis sa commande. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide()) {
            BlockPos controller = controllerPos(pos, state);
            if (controllerState(level, controller, state) != null) {
                level.destroyBlock(controller, !player.getAbilities().instabuild, player);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /** Une partie retiree sans le joueur (explosion, commande) : le reacteur tombe aussi. */
    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos,
                                               boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        // le piquage n'est plus la : un tuyau qui l'avait retenu ne doit plus y verser
        level.invalidateCapabilities(pos);
        BlockPos controller = controllerPos(pos, state);
        if (controllerState(level, controller, state) != null) {
            level.destroyBlock(controller, true);
        }
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return new ItemStack(DoHyEpr.EPR_ITEM.get());
    }
}
