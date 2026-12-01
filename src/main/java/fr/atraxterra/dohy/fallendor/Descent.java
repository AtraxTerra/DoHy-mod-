package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.DoHy;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * La descente de la V13 ({@code SCPacketJobsMinerTransition}) : l'ecran du mineur se ferme sur les
 * couches de roche qui defilent, d'une couleur de strate a l'autre, et le saut se fait derriere lui,
 * {@link #CLOSE} ticks plus tard ; l'ecran se rouvre de lui-meme, a l'arrivee.
 */
@EventBusSubscriber
public final class Descent {

    /** Le temps que l'ecran se ferme, en ticks : le saut attend jusque-la. */
    public static final int CLOSE = 10;

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private record Pending(int at, Runnable jump) {
    }

    private Descent() {
    }

    /** La descente, pour le client : la couleur d'ou l'on part, et celle de la strate ou l'on va. */
    public record Transition(int from, int to) implements CustomPacketPayload {
        public static final Type<Transition> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
                "fallendor_descent"));
        public static final StreamCodec<ByteBuf, Transition> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, Transition::from, ByteBufCodecs.INT, Transition::to, Transition::new);

        @Override
        public Type<Transition> type() {
            return TYPE;
        }
    }

    /**
     * L'arrivee dans une strate ({@code SCPacketJobsMinerStratumSync}) : le client y montre sa
     * decouverte, le nom de la strate et le balayage de la grotte, une fois la descente finie.
     */
    public record Arrival(int stratum) implements CustomPacketPayload {
        public static final Type<Arrival> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
                "fallendor_arrival"));
        public static final StreamCodec<ByteBuf, Arrival> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Arrival::stratum, Arrival::new);

        @Override
        public Type<Arrival> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void onRegister(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Transition.TYPE, Transition.STREAM_CODEC)
                .playToClient(Arrival.TYPE, Arrival.STREAM_CODEC);
    }

    /** Le joueur vient d'arriver dans une strate : sa decouverte, chez lui. */
    public static void arrived(ServerPlayer player, int stratum) {
        PacketDistributor.sendToPlayer(player, new Arrival(stratum));
    }

    /** Ferme l'ecran du joueur sur la descente, puis fait {@code jump} derriere lui. */
    public static void start(ServerPlayer player, int from, int to, Runnable jump) {
        PacketDistributor.sendToPlayer(player, new Transition(from & 0xFFFFFF, to & 0xFFFFFF));
        PENDING.put(player.getUUID(), new Pending(player.level().getServer().getTickCount() + CLOSE, jump));
    }

    /** Vrai si le joueur est en train de descendre (l'ecran ferme, le saut a venir). */
    public static boolean descending(ServerPlayer player) {
        return PENDING.containsKey(player.getUUID());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        int now = event.getServer().getTickCount();
        List<Runnable> due = new ArrayList<>();
        Iterator<Map.Entry<UUID, Pending>> iterator = PENDING.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Pending> entry = iterator.next();
            if (now < entry.getValue().at()) {
                continue;
            }
            iterator.remove();
            if (event.getServer().getPlayerList().getPlayer(entry.getKey()) != null) {
                due.add(entry.getValue().jump());
            }
        }
        // apres le parcours : un saut peut lancer une autre descente
        due.forEach(Runnable::run);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PENDING.clear();
    }
}
