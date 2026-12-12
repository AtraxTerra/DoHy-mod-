package fr.atraxterra.dohy.mixin;

import fr.atraxterra.dohy.client.CreativeTabsCheck;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chaque remplissage d'onglet est signale : qui l'a demande, et depuis quel fil. */
@Mixin(CreativeModeTab.class)
public abstract class CreativeModeTabBuildMixin {

    @Inject(method = "buildContents", at = @At("RETURN"))
    private void dohy$built(CreativeModeTab.ItemDisplayParameters parameters, CallbackInfo ci) {
        CreativeTabsCheck.onBuilt((CreativeModeTab) (Object) this);
    }
}
