package fr.atraxterra.dohy.nuclear.epr;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Les paquets du pupitre de conduite : son etat, du serveur a l'ecran ouvert et aux ecrans de son
 * mur, et ses commandes, de l'ecran au serveur. Une commande ne vaut que pour le menu que le joueur a
 * ouvert. Et ceux du reacteur : ses grappes, pour les tiges qui bougent sur son couvercle.
 */
@EventBusSubscriber
public final class EprConsoleNet {

    /** L'etat du pupitre ({@link EprConsoleState}), pour l'ecran ouvert. */
    public record State(int containerId, byte[] data) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
                "epr_console_state"));
        public static final StreamCodec<FriendlyByteBuf, State> STREAM_CODEC = StreamCodec.of(
                (buffer, state) -> {
                    buffer.writeVarInt(state.containerId());
                    buffer.writeByteArray(state.data());
                },
                buffer -> new State(buffer.readVarInt(), buffer.readByteArray(EprConsoleState.SIZE)));

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    /** Le meme etat, pour les ecrans du mur : envoye chaque seconde aux joueurs proches du pupitre. */
    public record Live(BlockPos pos, byte[] data) implements CustomPacketPayload {
        public static final Type<Live> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
                "epr_console_live"));
        public static final StreamCodec<FriendlyByteBuf, Live> STREAM_CODEC = StreamCodec.of(
                (buffer, live) -> {
                    buffer.writeBlockPos(live.pos());
                    buffer.writeByteArray(live.data());
                },
                buffer -> new Live(buffer.readBlockPos(), buffer.readByteArray(EprConsoleState.SIZE)));

        @Override
        public Type<Live> type() {
            return TYPE;
        }
    }

    /** Une commande ({@code EprConsoleMenu.OP_*}), sa valeur, et le choix d'assemblages qu'elle vise. */
    public record Command(int containerId, int op, int value, byte[] cells) implements CustomPacketPayload {
        public static final Type<Command> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
                "epr_console_command"));
        public static final StreamCodec<FriendlyByteBuf, Command> STREAM_CODEC = StreamCodec.of(
                (buffer, command) -> {
                    buffer.writeVarInt(command.containerId());
                    buffer.writeVarInt(command.op());
                    buffer.writeVarInt(command.value());
                    buffer.writeByteArray(command.cells());
                },
                buffer -> new Command(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readByteArray(EprConsoleState.CELL_BYTES)));

        @Override
        public Type<Command> type() {
            return TYPE;
        }
    }

    /**
     * Les 89 grappes d'un reacteur, pour les tiges de son couvercle : leur insertion (0 sortie a 200
     * inseree, une par grappe, octet sans signe), puis leur groupe ; et l'accident grave, pour le fond
     * de cuve : le debit de la coulee du corium (0 a 255) et le stade ({@code EprCore.Melt}). Envoye aux
     * joueurs proches quand cela change (voir {@link EprBlockEntity#broadcastRods}).
     */
    public record Rods(BlockPos pos, byte[] data) implements CustomPacketPayload {
        public static final int SIZE = 2 * EprRods.COUNT + 2;
        public static final Type<Rods> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
                "epr_rods"));
        public static final StreamCodec<FriendlyByteBuf, Rods> STREAM_CODEC = StreamCodec.of(
                (buffer, rods) -> {
                    buffer.writeBlockPos(rods.pos());
                    buffer.writeByteArray(rods.data());
                },
                buffer -> new Rods(buffer.readBlockPos(), buffer.readByteArray(SIZE)));

        @Override
        public Type<Rods> type() {
            return TYPE;
        }
    }

    private EprConsoleNet() {
    }

    @SubscribeEvent
    public static void onRegister(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(State.TYPE, State.STREAM_CODEC);
        registrar.playToClient(Live.TYPE, Live.STREAM_CODEC);
        registrar.playToClient(Rods.TYPE, Rods.STREAM_CODEC);
        registrar.playToServer(Command.TYPE, Command.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player
                    && player.containerMenu instanceof EprConsoleMenu menu
                    && menu.containerId == payload.containerId()) {
                menu.command(player, payload.op(), payload.value(), payload.cells());
            }
        });
    }
}
