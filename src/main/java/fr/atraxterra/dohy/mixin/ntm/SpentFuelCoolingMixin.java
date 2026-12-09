package fr.atraxterra.dohy.mixin.ntm;

import fr.atraxterra.dohy.nuclear.pool.PoolRack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Le refroidissement du fut de piscine de NTM NEXT, pour le ratelier de DoHy ({@link PoolRack}) : son
 * tick montre ses assemblages et le noie quand l'eau le recouvre ; un voisin noye compte comme une
 * face d'eau, et un ratelier noye en a au moins une. Le refroidissement lui-meme reste celui de NTM.
 */
@Pseudo
@Mixin(targets = "com.hbm.blockentity.machine.SpentFuelCoolingBlockEntity", remap = false)
public abstract class SpentFuelCoolingMixin {

    @Shadow
    private int waterFaces;

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void dohy$rack(CallbackInfo ci) {
        PoolRack.tick((BlockEntity) (Object) this);
    }

    @Redirect(method = "refreshWaterFaces", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/world/level/block/Block;)Z"))
    private boolean dohy$water(BlockState neighbour, Block wanted) {
        return PoolRack.water(neighbour, wanted);
    }

    @Inject(method = "refreshWaterFaces", at = @At("TAIL"))
    private void dohy$flooded(CallbackInfo ci) {
        BlockEntity drum = (BlockEntity) (Object) this;
        if (waterFaces == 0 && drum.getLevel() != null
                && PoolRack.flooded(drum.getLevel().getBlockState(drum.getBlockPos()))) {
            waterFaces = 1;
        }
    }
}
