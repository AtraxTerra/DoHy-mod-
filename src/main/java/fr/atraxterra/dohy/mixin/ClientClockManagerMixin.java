package fr.atraxterra.dohy.mixin;

import fr.atraxterra.dohy.client.helios.module.TimeModule;
import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.WorldClock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * L'heure que voit le joueur, client seulement (module Heure de Helios) : les horloges du monde
 * gardent leur jour, mais a l'heure choisie ; le serveur n'en sait rien.
 */
@Mixin(ClientClockManager.class)
public abstract class ClientClockManagerMixin {

    @Inject(method = "getTotalTicks(Lnet/minecraft/core/Holder;)J", at = @At("RETURN"), cancellable = true,
            require = 0)
    private void dohy$heliosTime(Holder<WorldClock> clock, CallbackInfoReturnable<Long> callback) {
        if (TimeModule.overriding()) {
            callback.setReturnValue(TimeModule.override(callback.getReturnValueJ()));
        }
    }

    @Inject(method = "getPartialTick(Lnet/minecraft/core/Holder;)F", at = @At("RETURN"), cancellable = true,
            require = 0)
    private void dohy$heliosPartial(Holder<WorldClock> clock, CallbackInfoReturnable<Float> callback) {
        if (TimeModule.overriding()) {
            callback.setReturnValue(0.0f);
        }
    }
}
