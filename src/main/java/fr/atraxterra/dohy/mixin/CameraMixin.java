package fr.atraxterra.dohy.mixin;

import fr.atraxterra.dohy.client.fallendor.DeathOverlay;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * La camera de la mort dans les grottes ({@link DeathOverlay#camera}), client seulement : une fois la
 * camera placee sur le joueur, elle est replacee la ou la mort la veut, en vue subjective (le joueur
 * ne se dessine pas, il est cache derriere elle).
 *
 * <p>Le crochet n'est pas obligatoire ({@code require = 0}) : si une version du jeu change cette
 * methode, la mort garde la vue du joueur au lieu d'empecher le jeu de demarrer.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    public abstract Vec3 position();

    /** Les cameras de voyage de Helios ({@code /camera}) : la vue part de la camera, le joueur se voit. */
    @Inject(method = "alignWithEntity(F)V", at = @At("RETURN"), require = 0)
    private void dohy$heliosCamera(float partialTicks, CallbackInfo callback) {
        double[] shot = fr.atraxterra.dohy.client.helios.module.CameraModule.pose();
        if (shot == null) {
            return;
        }
        detached = true;
        setPosition(shot[0], shot[1], shot[2]);
        setRotation((float) shot[3], (float) shot[4]);
    }

    @Inject(method = "alignWithEntity(F)V", at = @At("RETURN"), require = 0)
    private void dohy$deathCamera(float partialTicks, CallbackInfo callback) {
        double[] pose = DeathOverlay.camera(position());
        if (pose == null) {
            return;
        }
        detached = false;
        setPosition(pose[0], pose[1], pose[2]);
        setRotation((float) pose[3], (float) pose[4]);
    }
}
