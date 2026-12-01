package fr.atraxterra.dohy.mine;

import fr.atraxterra.dohy.fallendor.Fallendor;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Mourir aux Landes ou dans les Grottes de Fallendor ne fait rien perdre : l'inventaire et
 * l'experience sont rendus a la reapparition. La regle de l'ancienne Mine, reprise par les deux
 * mondes qui la remplacent.
 */
@EventBusSubscriber
public final class KeepOnDeath {

    private static final Map<UUID, Kept> KEPT = new HashMap<>();

    /** Ce qu'un joueur mort retrouve en reapparaissant, et ou il est mort. */
    private record Kept(List<ItemStack> items, int level, float progress, int total, String place) {
    }

    private KeepOnDeath() {
    }

    /** Ou la mort ne coute rien : « aux Landes », « dans les grottes » ; {@code null} ailleurs. */
    static String place(ServerPlayer player) {
        if (Landes.inLandes(player)) {
            return "aux Landes";
        }
        if (Fallendor.inFallendor(player)) {
            return "dans les grottes";
        }
        return null;
    }

    /** Inventaire et experience mis de cote, rien ne tombe. En dernier : apres un totem. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isCanceled()) {
            return;
        }
        String place = place(player);
        if (place == null) {
            return;
        }
        Inventory inventory = player.getInventory();
        List<ItemStack> copy = new ArrayList<>(inventory.getContainerSize());
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            copy.add(inventory.getItem(slot).copy());
        }
        KEPT.put(player.getUUID(), new Kept(copy, player.experienceLevel, player.experienceProgress,
                player.totalExperience, place));
        inventory.clearContent();
    }

    @SubscribeEvent
    public static void onExperience(LivingExperienceDropEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && KEPT.containsKey(player.getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Kept kept = KEPT.remove(player.getUUID());
        if (kept == null) {
            return;
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < kept.items().size() && slot < inventory.getContainerSize(); slot++) {
            inventory.setItem(slot, kept.items().get(slot));
        }
        player.experienceLevel = kept.level();
        player.experienceProgress = kept.progress();
        player.totalExperience = kept.total();
        player.sendSystemMessage(Component.literal("Mort " + kept.place() + " : rien n'est perdu.")
                .withStyle(ChatFormatting.GREEN));
    }
}
