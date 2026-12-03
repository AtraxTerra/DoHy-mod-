package fr.atraxterra.dohy.mixin;

import fr.atraxterra.dohy.teammate.BotListener;
import fr.atraxterra.dohy.teammate.BotPlayer;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Un coequipier entre comme un joueur ({@code placeNewPlayer}), mais avec une connexion qui
 * jette tout : c'est elle que l'on substitue ici, des la creation, pour que les paquets de
 * l'arrivee (et ceux des mods a la connexion) ne passent jamais par la verification des canaux.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListBotMixin {

    @Redirect(method = "placeNewPlayer", at = @At(value = "NEW", target = "(Lnet/minecraft/server/MinecraftServer;"
            + "Lnet/minecraft/network/Connection;Lnet/minecraft/server/level/ServerPlayer;"
            + "Lnet/minecraft/server/network/CommonListenerCookie;)"
            + "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;"))
    private ServerGamePacketListenerImpl dohy$botListener(MinecraftServer server, Connection connection,
                                                          ServerPlayer player, CommonListenerCookie cookie) {
        if (player instanceof BotPlayer) {
            return new BotListener(server, connection, player, cookie);
        }
        return new ServerGamePacketListenerImpl(server, connection, player, cookie);
    }
}
