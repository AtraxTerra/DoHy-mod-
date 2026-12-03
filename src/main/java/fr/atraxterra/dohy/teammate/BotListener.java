package fr.atraxterra.dohy.teammate;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;

import java.util.Set;

/**
 * Le cote serveur de la connexion d'un coequipier. Tout ce que le jeu et les mods lui envoient
 * est jete avant meme la verification des canaux de NeoForge (un client sans canaux s'y verrait
 * refuser chaque paquet de mod). Un renvoi ({@code /kick}) le deconnecte pour de bon ; l'arret du
 * serveur, non : il revient au prochain demarrage.
 */
public final class BotListener extends ServerGamePacketListenerImpl {

    public BotListener(MinecraftServer server, Connection connection, ServerPlayer player,
                       CommonListenerCookie cookie) {
        super(server, connection, player, cookie);
    }

    @Override
    public void send(Packet<?> packet) {
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener listener) {
    }

    @Override
    public void send(CustomPacketPayload payload) {
    }

    @Override
    public void send(CustomPacketPayload payload, ChannelFutureListener listener) {
    }

    @Override
    public boolean hasChannel(Identifier channel) {
        return false;
    }

    @Override
    public boolean hasChannel(CustomPacketPayload.Type<?> type) {
        return false;
    }

    @Override
    public boolean hasChannel(CustomPacketPayload payload) {
        return false;
    }

    @Override
    public void disconnect(Component reason) {
        disconnect(new DisconnectionDetails(reason));
    }

    @Override
    public void disconnect(DisconnectionDetails details) {
        PlayerBots.dropped(player, details.reason());
    }

    /** Un teleport : la position est prise tout de suite, et les chunks suivent le coequipier. */
    @Override
    public void teleport(PositionMoveRotation position, Set<Relative> relatives) {
        super.teleport(position, relatives);
        resetPosition();
        if (player.level().getPlayerByUUID(player.getUUID()) != null) {
            player.level().getChunkSource().move(player);
        }
    }
}
