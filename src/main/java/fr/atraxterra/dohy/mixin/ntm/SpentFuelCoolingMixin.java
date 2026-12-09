package fr.atraxterra.dohy.mixin.ntm;

import fr.atraxterra.dohy.nuclear.pool.PoolRack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Le refroidissement du fut de piscine de NTM NEXT, pour le ratelier de DoHy ({@link PoolRack}) : son
 * tick montre ses assemblages et le noie quand l'eau le recouvre ; un voisin noye compte comme une
 * face d'eau, et un ratelier noye en a au moins une. Le refroidissement lui-meme reste celui de NTM,
 * sauf que les crayons RBMK tendent vers la temperature de l'eau de la piscine, pas vers 20 degres.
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

    @ModifyArg(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lcom/hbm/items/machine/RBMKRodItem;provideHeat(Lnet/minecraft/world/level/Level;"
                    + "Lnet/minecraft/world/item/ItemStack;DD)D"), index = 2)
    private double dohy$poolWater(double ntm) {
        return PoolRack.rodTarget((BlockEntity) (Object) this, ntm);
    }

    @Inject(method = "refreshWaterFaces", at = @At("TAIL"))
    private void dohy$water(CallbackInfo ci) {
        BlockEntity drum = (BlockEntity) (Object) this;
        if (drum.getLevel() != null) {
            waterFaces = PoolRack.waterFaces(drum.getLevel(), drum.getBlockPos(), waterFaces);
        }
    }
}
