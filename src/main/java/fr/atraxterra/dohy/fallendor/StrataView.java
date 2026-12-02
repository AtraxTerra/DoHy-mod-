package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.ui.view.UiView;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * L'ecran des strates ({@code MinerStrataView} de la V13), vu par un joueur : ou il est, ce qu'il a
 * ouvert, de quoi il est equipe, et son Filon riche. Le reste (ressources, geodes, creatures, dangers de chaque strate)
 * est dans {@link Stratum}, commun au client.
 *
 * @param current  la strate ou il se trouve, -1 hors de sa grotte
 * @param unlocked la plus profonde qu'il a ouverte
 * @param last     la derniere visitee
 * @param pickaxe  le meilleur niveau (affiche) de pioche des dieux de son sac, 0 sans
 * @param mask     1 s'il a un masque a gaz (porte ou dans le sac)
 * @param filters  ses filtres a gaz
 * @param diving   les pieces de scaphandre qu'il a (0 a 4)
 * @param oxygen   ses bouteilles d'oxygene
 * @param thermal  les pieces de combinaison thermique qu'il a (0 a 4)
 * @param cells    ses cellules de refroidissement
 * @param boost    son Filon riche
 */
public record StrataView(int current, int unlocked, int last, int pickaxe, int mask, int filters, int diving,
                         int oxygen, int thermal, int cells, Boost boost) implements UiView {

    public static final Identifier ID = UiNet.id("strata");

    @Override
    public Identifier viewId() {
        return ID;
    }

    /** L'equipement d'un danger est-il pret (de quoi tenir, recharge comprise) ? */
    public boolean ready(Stratum.Hazard hazard) {
        return switch (hazard) {
            case NONE -> true;
            case GAS -> mask > 0 && filters > 0;
            case WATER -> diving >= 4 && oxygen > 0;
            case HEAT -> thermal >= 4 && cells > 0;
        };
    }

    /**
     * Le Filon riche vu par le joueur ({@code MinerBoostView} de la V13).
     *
     * @param price    son prix, en dollars
     * @param duration les secondes de grotte d'un achat
     * @param density  les ressources en place, multipliees
     * @param daily    les secondes de boost qui restent aujourd'hui
     * @param reset    les minutes avant que le quota revienne
     * @param left     les secondes de boost qui restent, 0 sans boost
     * @param paused   en cours mais en pause : hors de sa grotte
     * @param reason   ce qui empeche d'acheter, vide s'il est disponible
     */
    public record Boost(long price, int duration, float density, int daily, int reset, int left, boolean paused,
                        String reason) {

        public boolean active() {
            return left > 0;
        }

        public boolean available() {
            return reason.isEmpty();
        }

        static final StreamCodec<RegistryFriendlyByteBuf, Boost> STREAM_CODEC = StreamCodec.of(
                (buffer, boost) -> {
                    buffer.writeVarLong(boost.price());
                    buffer.writeVarInt(boost.duration());
                    buffer.writeFloat(boost.density());
                    buffer.writeVarInt(boost.daily());
                    buffer.writeVarInt(boost.reset());
                    buffer.writeVarInt(boost.left());
                    buffer.writeBoolean(boost.paused());
                    buffer.writeUtf(boost.reason());
                },
                buffer -> new Boost(buffer.readVarLong(), buffer.readVarInt(), buffer.readFloat(), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean(), buffer.readUtf()));
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, StrataView> STREAM_CODEC = StreamCodec.of(
            (buffer, view) -> {
                buffer.writeVarInt(view.current() + 1);
                buffer.writeVarInt(view.unlocked());
                buffer.writeVarInt(view.last());
                buffer.writeVarInt(view.pickaxe());
                buffer.writeVarInt(view.mask());
                buffer.writeVarInt(view.filters());
                buffer.writeVarInt(view.diving());
                buffer.writeVarInt(view.oxygen());
                buffer.writeVarInt(view.thermal());
                buffer.writeVarInt(view.cells());
                Boost.STREAM_CODEC.encode(buffer, view.boost());
            },
            buffer -> new StrataView(buffer.readVarInt() - 1, buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), Boost.STREAM_CODEC.decode(buffer)));
}
