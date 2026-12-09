package fr.atraxterra.dohy.mixin.ntm;

import fr.atraxterra.dohy.nuclear.units.RadUnits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * La barre de radiation de NTM NEXT (en bas a gauche quand on porte un compteur Geiger) en
 * millisieverts : « 35 RAD/s » devient « 350 mSv/s » ({@link RadUnits}). Deux crochets, selon que la
 * methode d'ecriture du jeu rend un entier ou rien ; un seul s'applique.
 */
@Pseudo
@Mixin(targets = "com.hbm.client.RadiationHudRenderer", remap = false)
public abstract class RadiationHudMixin {

    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = RadUnits.HUD_TEXT + "V"),
            index = 1, require = 0)
    private static String dohy$units(String text) {
        return RadUnits.convertHud(text);
    }

    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = RadUnits.HUD_TEXT + "I"),
            index = 1, require = 0)
    private static String dohy$unitsCount(String text) {
        return RadUnits.convertHud(text);
    }
}
