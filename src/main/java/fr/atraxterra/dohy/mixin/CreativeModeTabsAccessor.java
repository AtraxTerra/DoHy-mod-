package fr.atraxterra.dohy.mixin;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Les parametres du dernier remplissage des onglets creatifs. Le jeu ne remplit de nouveau
 * les onglets que si ces parametres changent : les oublier force un remplissage complet.
 */
@Mixin(CreativeModeTabs.class)
public interface CreativeModeTabsAccessor {

    @Accessor("CACHED_PARAMETERS")
    static CreativeModeTab.ItemDisplayParameters dohy$cachedParameters() {
        throw new AssertionError();
    }

    @Accessor("CACHED_PARAMETERS")
    static void dohy$setCachedParameters(CreativeModeTab.ItemDisplayParameters parameters) {
        throw new AssertionError();
    }
}
