package fr.atraxterra.dohy.palamod.foundry;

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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Une partie de la Fonderie ancestrale ({@code BlockFoundryForgePart} du jar) : une case du modele
 * autour du bloc de la forge. Elle ne se voit pas (le rendu de la forge dessine tout) mais porte la
 * collision du modele dans sa case, et renvoie le reste a la forge : un clic ouvre l'ecran, la
 * pioche du createur donne la forge. Elle ne lache rien : casser une partie casse la forge, qui
 * tombe depuis son bloc.
 */
public class FoundryForgePartBlock extends Block {

    public static final MapCodec<FoundryForgePartBlock> CODEC = simpleCodec(FoundryForgePartBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** La case dans la forge : dx + 2 (0 a 4), dy (0 ou 1), dz + 1 (0 a 2). */
    public static final IntegerProperty DX = IntegerProperty.create("dx", 0, 4);
    public static final IntegerProperty DY = IntegerProperty.create("dy", 0, 1);
    public static final IntegerProperty DZ = IntegerProperty.create("dz", 0, 2);

    public FoundryForgePartBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(DX, 2).setValue(DY, 1).setValue(DZ, 1));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, DX, DY, DZ);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return FoundryShape.shape(state.getValue(FACING), state.getValue(DX) - 2, state.getValue(DY),
                state.getValue(DZ) - 1);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    /** La position du bloc de la forge. */
    public static BlockPos forgePos(BlockPos pos, BlockState state) {
        return FoundryShape.forgeOf(pos, state.getValue(FACING), state.getValue(DX) - 2, state.getValue(DY),
                state.getValue(DZ) - 1);
    }

    /** La forge de cette partie, si elle est la et tournee comme elle ; sinon {@code null}. */
    private static BlockState forgeState(LevelReader level, BlockPos pos, BlockState state) {
        BlockState forge = level.getBlockState(forgePos(pos, state));
        if (forge.is(PalaFoundry.FORGE.get()) && forge.getValue(FoundryForgeBlock.FACING) == state.getValue(FACING)) {
            return forge;
        }
        return null;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        BlockState forge = forgeState(level, pos, state);
        if (forge == null) {
            return InteractionResult.PASS;
        }
        BlockPos target = forgePos(pos, state);
        return forge.useItemOn(stack, level, player, hand, hit.withPosition(target));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        BlockState forge = forgeState(level, pos, state);
        if (forge == null) {
            return InteractionResult.PASS;
        }
        BlockPos target = forgePos(pos, state);
        return forge.useWithoutItem(level, player, hit.withPosition(target));
    }

    /** Casser une partie, c'est casser la forge : elle tombe depuis son bloc. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && forgeState(level, pos, state) != null) {
            level.destroyBlock(forgePos(pos, state), !player.getAbilities().instabuild, player);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /** Une partie retiree sans le joueur (explosion, commande) : la forge tombe aussi. */
    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (forgeState(level, pos, state) != null) {
            level.destroyBlock(forgePos(pos, state), true);
        }
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return new ItemStack(PalaFoundry.FORGE_ITEM.get());
    }
}
