package fr.atraxterra.dohy.mixin;

import fr.atraxterra.dohy.palamod.fluid.AngelicWaterLava;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * La lave posee ou qui coule contre l'eau angelique durcit, comme contre l'eau.
 *
 * <p>{@code LiquidBlock.onPlace} garde, dans 26.2, le test du jeu
 * ({@code shouldSpreadLiquid}) au lieu du registre de NeoForge : seule l'eau de
 * l'etiquette {@code #minecraft:water} y fait durcir la lave. On y ajoute l'eau
 * angelique ({@link AngelicWaterLava#harden}) ; faux rendu, comme le jeu, quand
 * la lave a durci et n'a donc plus a couler.
 *
 * <p>Le crochet n'est pas obligatoire ({@code require = 0}) : si une version de
 * NeoForge fait passer {@code onPlace} par son registre et retire ce test, le
 * registre, ou l'eau angelique est inscrite, prend le relais.
 */
@Mixin(LiquidBlock.class)
public abstract class LiquidBlockMixin {

    @Inject(method = "shouldSpreadLiquid", at = @At("HEAD"), cancellable = true, require = 0)
    private void dohy$angelicWater(Level level, BlockPos pos, BlockState state,
                                   CallbackInfoReturnable<Boolean> callback) {
        if (AngelicWaterLava.harden(level, pos)) {
            callback.setReturnValue(false);
        }
    }
}
