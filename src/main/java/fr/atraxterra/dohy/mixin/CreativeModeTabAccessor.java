package fr.atraxterra.dohy.mixin;

import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Ce que l'onglet propose de lui-meme, avant les ajouts et retraits des autres mods. */
@Mixin(CreativeModeTab.class)
public interface CreativeModeTabAccessor {

    @Accessor("displayItemsGenerator")
    CreativeModeTab.DisplayItemsGenerator dohy$generator();
}
