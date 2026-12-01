package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.DoHy;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * La boussole de salle de la V13 ({@code SCPacketJobsMinerRoomTarget}) : le serveur dit au client ou
 * pointe la boussole (l'entree de la zone secrete ouverte, tant que son coffre n'est pas vide), ou
 * qu'il n'y a plus rien a chercher. Envoye seulement quand ca change.
 */
@EventBusSubscriber
public final class RoomGuide {

    private static final Map<UUID, Vec3> SENT = new HashMap<>();

    private RoomGuide() {
    }

    /** L'entree a trouver ; {@code present} faux : la boussole s'efface. */
    public record Target(boolean present, double x, double y, double z) implements CustomPacketPayload {
        public static final Type<Target> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
                "fallendor_room"));
        public static final Target NONE = new Target(false, 0.0d, 0.0d, 0.0d);
        public static final StreamCodec<ByteBuf, Target> STREAM_CODEC = StreamCodec.of(
                (buffer, target) -> {
                    FriendlyByteBuf out = new FriendlyByteBuf(buffer);
                    out.writeBoolean(target.present());
                    if (target.present()) {
                        out.writeDouble(target.x());
                        out.writeDouble(target.y());
                        out.writeDouble(target.z());
                    }
                },
                buffer -> {
                    FriendlyByteBuf in = new FriendlyByteBuf(buffer);
                    return in.readBoolean() ? new Target(true, in.readDouble(), in.readDouble(), in.readDouble())
                            : NONE;
                });

        @Override
        public Type<Target> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void onRegister(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Target.TYPE, Target.STREAM_CODEC);
    }

    /** Ou la boussole du joueur doit pointer ; {@code null} : nulle part. */
    static void guide(ServerPlayer player, Vec3 target) {
        UUID id = player.getUUID();
        if (Objects.equals(SENT.get(id), target)) {
            return;
        }
        if (target == null) {
            SENT.remove(id);
        } else {
            SENT.put(id, target);
        }
        PacketDistributor.sendToPlayer(player, target == null ? Target.NONE
                : new Target(true, target.x, target.y, target.z));
    }

    /** Hors de Fallendor (borne RETOUR, /spawn, la mort), la boussole s'efface. */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getFrom() == Fallendor.DIMENSION && event.getEntity() instanceof ServerPlayer player) {
            guide(player, null);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().getUUID());
    }

    static void stop() {
        SENT.clear();
    }
}
