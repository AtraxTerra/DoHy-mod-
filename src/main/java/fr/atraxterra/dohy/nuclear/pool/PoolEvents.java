package fr.atraxterra.dohy.nuclear.pool;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Le clic droit accroupi, la main vide, sur un ratelier : l'etat de sa piscine. */
@EventBusSubscriber
public final class PoolEvents {

    private PoolEvents() {
    }

    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || !player.isSecondaryUseActive()
                || !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
            return;
        }
        if (!PoolHeat.isRack(event.getLevel().getBlockState(event.getPos()))) {
            return;
        }
        if (event.getLevel() instanceof ServerLevel level) {
            BlockEntity rack = level.getBlockEntity(event.getPos());
            if (rack != null) {
                PoolReports.rack(level, event.getPos(), rack, player);
            }
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PoolHeat.reset();
    }
}
