package fr.atraxterra.dohy.mixin.ntm;

import fr.atraxterra.dohy.nuclear.units.RadUnits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** L'affichage de la combinaison HEV de NTM NEXT en millisieverts, comme la barre de radiation. */
@Pseudo
@Mixin(targets = "com.hbm.client.ArmorHevHudRenderer", remap = false)
public abstract class HevHudMixin {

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
