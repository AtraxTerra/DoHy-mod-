package fr.atraxterra.dohy.mixin;

import fr.atraxterra.dohy.teammate.PlayerBots;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/**
 * Passer la nuit : les coequipiers (bots joueurs) ne comptent pas parmi ceux qui doivent dormir.
 * Sans cela, un joueur seul avec son coequipier n'etait qu'un sur deux a dormir, et la nuit ne
 * passait plus (comme les mods qui ignorent les faux joueurs de Carpet pour le sommeil).
 */
@Mixin(SleepStatus.class)
public abstract class SleepStatusMixin {

    @ModifyVariable(method = "update", at = @At("HEAD"), argsOnly = true)
    private List<ServerPlayer> dohy$sansCoequipiers(List<ServerPlayer> players) {
        return PlayerBots.withoutBots(players);
    }

    @ModifyVariable(method = "areEnoughDeepSleeping", at = @At("HEAD"), argsOnly = true)
    private List<ServerPlayer> dohy$sansCoequipiersEndormis(List<ServerPlayer> players) {
        return PlayerBots.withoutBots(players);
    }
}
