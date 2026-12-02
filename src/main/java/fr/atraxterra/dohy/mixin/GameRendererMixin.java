package fr.atraxterra.dohy.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.atraxterra.dohy.client.helios.module.ViewBobbingModule;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Le balancement minimal de Helios, client seulement : la camera ne balance plus, la main si. Le
 * jeu balance les deux par la meme methode ; on la laisse faire pendant le dessin de la main.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Unique
    private static boolean dohy$hand;

    @Inject(method = "renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;FLorg/joml/Matrix4fc;)V",
            at = @At("HEAD"), require = 0)
    private void dohy$handStart(CameraRenderState camera, float partialTick, Matrix4fc projection,
                                CallbackInfo callback) {
        dohy$hand = true;
    }

    @Inject(method = "renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;FLorg/joml/Matrix4fc;)V",
            at = @At("RETURN"), require = 0)
    private void dohy$handEnd(CameraRenderState camera, float partialTick, Matrix4fc projection,
                              CallbackInfo callback) {
        dohy$hand = false;
    }

    @Inject(method = "bobView(Lnet/minecraft/client/renderer/state/level/CameraRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void dohy$stillCamera(CameraRenderState camera, PoseStack pose, CallbackInfo callback) {
        if (!dohy$hand && ViewBobbingModule.stillCamera()) {
            callback.cancel();
        }
    }
}
