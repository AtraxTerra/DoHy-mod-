package fr.atraxterra.dohy.mixin;

import fr.atraxterra.dohy.client.helios.module.GammaModule;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * L'eclairage du monde, client seulement : la luminosite de Helios (vision nocturne permanente) et
 * l'heure sans vision nocturne, une fois l'eclairage du jeu calcule.
 */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightmapRenderStateExtractorMixin {

    @Inject(method = "extract(Lnet/minecraft/client/renderer/state/LightmapRenderState;F)V", at = @At("RETURN"),
            require = 0)
    private void dohy$helios(LightmapRenderState state, float partialTick, CallbackInfo callback) {
        GammaModule.apply(state);
    }
}
