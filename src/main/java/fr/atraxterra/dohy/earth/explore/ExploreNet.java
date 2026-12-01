package fr.atraxterra.dohy.earth.explore;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.earth.EarthData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Les reperes des destinations du jour, pour l'atlas du client : un losange a l'ecran, sur la
 * minicarte et sur la grande carte, comme un point de passage, a la couleur de l'eloignement. Le
 * client ne les garde pas : le serveur les renvoie a la connexion et a chaque changement.
 */
@EventBusSubscriber
public final class ExploreNet {

    /** Un repere : le lieu, ou il est, sa couleur, sa dimension. */
    public record Mark(String name, int x, int y, int z, int color, String dimension) {
    }

    public record Marks(List<Mark> marks) implements CustomPacketPayload {
        public static final Type<Marks> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
                "explore_marks"));
        public static final StreamCodec<FriendlyByteBuf, Marks> STREAM_CODEC = StreamCodec.of(
                (buffer, marks) -> {
                    buffer.writeVarInt(marks.marks().size());
                    for (Mark mark : marks.marks()) {
                        buffer.writeUtf(mark.name());
                        buffer.writeVarInt(mark.x());
                        buffer.writeVarInt(mark.y());
                        buffer.writeVarInt(mark.z());
                        buffer.writeInt(mark.color());
                        buffer.writeUtf(mark.dimension());
                    }
                },
                buffer -> {
                    int count = buffer.readVarInt();
                    List<Mark> marks = new ArrayList<>(count);
                    for (int index = 0; index < count; index++) {
                        marks.add(new Mark(buffer.readUtf(), buffer.readVarInt(), buffer.readVarInt(),
                                buffer.readVarInt(), buffer.readInt(), buffer.readUtf()));
                    }
                    return new Marks(marks);
                });

        @Override
        public Type<Marks> type() {
            return TYPE;
        }
    }

    /** Sous le sol releve, le repere d'un lieu pas encore approche est pose au niveau de la mer. */
    private static final int SEA_LEVEL = 63;

    private ExploreNet() {
    }

    @SubscribeEvent
    public static void onRegister(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Marks.TYPE, Marks.STREAM_CODEC);
    }

    /** Les destinations pas encore atteintes ; une liste vide efface les reperes. */
    public static void send(ServerPlayer player) {
        EarthData earth = EarthData.get();
        if (earth == null) {
            return;
        }
        String dimension = earth.dimension().identifier().toString();
        List<Mark> marks = new ArrayList<>();
        for (ExploreData.Destination destination : Exploration.data(player).destinations()) {
            ExploreConfig.Placed placed = ExploreConfig.placed(destination.place());
            if (destination.done() || placed == null) {
                continue;
            }
            ExploreConfig.Band band = ExploreConfig.band(destination.band());
            int y = destination.y() == ExploreData.UNKNOWN ? SEA_LEVEL : destination.y();
            marks.add(new Mark(placed.place().name(), placed.x(), y, placed.z(),
                    band == null ? 0xFF2BC4C4 : band.color(), dimension));
        }
        PacketDistributor.sendToPlayer(player, new Marks(marks));
    }
}
