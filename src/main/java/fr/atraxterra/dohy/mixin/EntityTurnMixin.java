package fr.atraxterra.dohy.mixin;

import fr.atraxterra.dohy.client.helios.module.FreelookModule;
import fr.atraxterra.dohy.client.helios.module.ZoomModule;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * La souris du joueur, client seulement (Helios) : en camera libre elle tourne la camera et non le
 * joueur ; pendant un zoom elle ralentit d'autant que la vue se rapproche.
 *
 * <p>Crochets facultatifs ({@code require = 0}) : si le jeu change, la souris redevient celle du jeu.
 */
@Mixin(Entity.class)
public abstract class EntityTurnMixin {

    @ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private double dohy$zoomYaw(double yRot) {
        return (Object) this == Minecraft.getInstance().player ? yRot * ZoomModule.turnScale() : yRot;
    }

    @ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), ordinal = 1, argsOnly = true, require = 0)
    private double dohy$zoomPitch(double xRot) {
        return (Object) this == Minecraft.getInstance().player ? xRot * ZoomModule.turnScale() : xRot;
    }

    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void dohy$freelook(double yRot, double xRot, CallbackInfo callback) {
        if (FreelookModule.turn((Entity) (Object) this, yRot, xRot)) {
            callback.cancel();
        }
    }
}
