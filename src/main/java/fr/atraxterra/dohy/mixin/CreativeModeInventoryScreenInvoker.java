package fr.atraxterra.dohy.mixin;

import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.SessionSearchTrees;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.flag.FeatureFlagSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Le remplissage des onglets tel que l'ecran creatif le fait : contenus, puis recherche. */
@Mixin(CreativeModeInventoryScreen.class)
public interface CreativeModeInventoryScreenInvoker {

    @Invoker("tryRebuildTabContents")
    boolean dohy$rebuild(SessionSearchTrees searchTrees, FeatureFlagSet features, boolean operator,
                         HolderLookup.Provider holders);
}
