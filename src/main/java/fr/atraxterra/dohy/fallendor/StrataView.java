package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.ui.view.UiView;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * L'ecran des strates ({@code MinerStrataView} de la V13), vu par un joueur : ou il est, ce qu'il a
 * ouvert, et de quoi il est equipe. Le reste (ressources, geodes, creatures, dangers de chaque strate)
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
 */
public record StrataView(int current, int unlocked, int last, int pickaxe, int mask, int filters, int diving,
                         int oxygen, int thermal, int cells) implements UiView {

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
            },
            buffer -> new StrataView(buffer.readVarInt() - 1, buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt()));
}
