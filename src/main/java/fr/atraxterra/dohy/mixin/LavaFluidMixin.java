package fr.atraxterra.dohy.mixin;

import fr.atraxterra.dohy.palamod.fluid.AngelicWaterLava;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * La lave qui coule sur l'eau angelique en fait de la pierre, comme sur l'eau.
 *
 * <p>{@code LavaFluid.spreadTo} ne le fait que pour l'eau de l'etiquette
 * {@code #minecraft:water} ; ailleurs, la lave remplace ce qu'elle recouvre, et
 * l'eau angelique posee sous la lave aurait ete mangee. On y ajoute l'eau
 * angelique ({@link AngelicWaterLava#quench}), avant le jeu.
 *
 * <p>Le crochet n'est pas obligatoire ({@code require = 0}) : si une version du
 * jeu change cette methode, la lave reprend simplement l'eau angelique.
 */
@Mixin(LavaFluid.class)
public abstract class LavaFluidMixin {

    @Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true, require = 0)
    private void dohy$angelicWater(LevelAccessor level, BlockPos pos, BlockState state, Direction direction,
                                   FluidState fluidState, CallbackInfo callback) {
        if (direction == Direction.DOWN && ((Fluid) (Object) this).is(FluidTags.LAVA)
                && AngelicWaterLava.quench(level, pos, state)) {
            callback.cancel();
        }
    }
}
