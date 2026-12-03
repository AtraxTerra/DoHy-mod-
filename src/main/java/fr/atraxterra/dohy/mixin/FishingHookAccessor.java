package fr.atraxterra.dohy.mixin;

import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Le poisson qui mord : le coequipier qui peche ferre a ce moment-la, comme un joueur. */
@Mixin(FishingHook.class)
public interface FishingHookAccessor {

    @Accessor("nibble")
    int dohy$nibble();
}
