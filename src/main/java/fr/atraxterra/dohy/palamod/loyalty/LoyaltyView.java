package fr.atraxterra.dohy.palamod.loyalty;

import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.ui.view.UiView;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * L'ecran de fidelite ({@code UIDailyReward}, envoye par {@code BBPacketDailyRewardView}) : ou en est
 * le cycle et ce que donne chaque jour. Les objets partent tels quels : le client ecrit leurs noms
 * dans la langue du joueur.
 *
 * @param day           le dernier jour ouvert
 * @param claimed       les jours reclames, un bit par jour
 * @param minutesToNext les minutes avant le prochain jour
 * @param daysLeft      les jours avant la fin du cycle
 */
public record LoyaltyView(int day, int claimed, long minutesToNext, int daysLeft, List<Slot> slots)
        implements UiView {

    public static final Identifier ID = UiNet.id("loyalty");

    /** Un jour : son icone, l'argent et les objets donnes. */
    public record Slot(ItemStack icon, long money, List<ItemStack> items) {
    }

    @Override
    public Identifier viewId() {
        return ID;
    }

    public boolean claimed(int dayNumber) {
        return dayNumber >= 1 && dayNumber <= 31 && (claimed & (1 << (dayNumber - 1))) != 0;
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, LoyaltyView> STREAM_CODEC = StreamCodec.of(
            (buffer, view) -> {
                buffer.writeVarInt(view.day);
                buffer.writeVarInt(view.claimed);
                buffer.writeVarLong(view.minutesToNext);
                buffer.writeVarInt(view.daysLeft);
                buffer.writeVarInt(view.slots.size());
                for (Slot slot : view.slots) {
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, slot.icon());
                    buffer.writeVarLong(slot.money());
                    buffer.writeVarInt(slot.items().size());
                    for (ItemStack stack : slot.items()) {
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, stack);
                    }
                }
            },
            buffer -> {
                int day = buffer.readVarInt();
                int claimed = buffer.readVarInt();
                long minutes = buffer.readVarLong();
                int left = buffer.readVarInt();
                int count = Math.min(31, buffer.readVarInt());
                List<Slot> slots = new ArrayList<>();
                for (int index = 0; index < count; index++) {
                    ItemStack icon = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
                    long money = buffer.readVarLong();
                    int items = Math.min(16, buffer.readVarInt());
                    List<ItemStack> stacks = new ArrayList<>();
                    for (int item = 0; item < items; item++) {
                        stacks.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer));
                    }
                    slots.add(new Slot(icon, money, List.copyOf(stacks)));
                }
                return new LoyaltyView(day, claimed, minutes, left, List.copyOf(slots));
            });
}
