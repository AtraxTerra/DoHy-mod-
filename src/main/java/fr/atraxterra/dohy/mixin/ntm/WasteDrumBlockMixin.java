package fr.atraxterra.dohy.mixin.ntm;

import fr.atraxterra.dohy.nuclear.pool.PoolRack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Le fut de piscine de NTM NEXT devient le ratelier de DoHy ({@link PoolRack}) : il ne cache plus ses
 * voisins, se noie comme un escalier (seau, eponge, pose dans l'eau) et porte le nombre de ses
 * cases pleines. Le reste du bloc (son menu, ses bulles, son refroidissement) est celui de NTM.
 */
@Pseudo
@Mixin(targets = "com.hbm.blocks.machine.WasteDrumBlock", remap = false)
public abstract class WasteDrumBlockMixin extends Block implements SimpleWaterloggedBlock {

    private WasteDrumBlockMixin(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void dohy$defaults(BlockBehaviour.Properties properties, CallbackInfo ci) {
        registerDefaultState(PoolRack.defaults(defaultBlockState()));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        PoolRack.prepare(this.properties);
        builder.add(PoolRack.WATERLOGGED, PoolRack.FILL);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return PoolRack.placement(defaultBlockState(), context);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return PoolRack.fluid(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
                                     Direction direction, BlockPos neighborPos, BlockState neighbor,
                                     RandomSource random) {
        PoolRack.shapeUpdate(state, level, ticks, pos);
        return state;
    }
}
