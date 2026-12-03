package fr.atraxterra.dohy.teammate;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * Le sac du coequipier, ouvert par son proprietaire comme un coffre de quatre rangees (la barre
 * d'action en premier). Il s'ouvre de loin : c'est son coequipier. L'armure, il la choisit seul
 * dans ce qu'on lui donne.
 */
final class BotBag implements Container {

    private final BotPlayer bot;
    private final UUID viewer;

    BotBag(BotPlayer bot, UUID viewer) {
        this.bot = bot;
        this.viewer = viewer;
    }

    @Override
    public int getContainerSize() {
        return BotGear.BAG;
    }

    @Override
    public boolean isEmpty() {
        for (int slot = 0; slot < BotGear.BAG; slot++) {
            if (!getItem(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot >= 0 && slot < BotGear.BAG ? bot.getInventory().getItem(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        return slot >= 0 && slot < BotGear.BAG ? bot.getInventory().removeItem(slot, count) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return slot >= 0 && slot < BotGear.BAG ? bot.getInventory().removeItemNoUpdate(slot) : ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot >= 0 && slot < BotGear.BAG) {
            bot.getInventory().setItem(slot, stack);
        }
    }

    @Override
    public void setChanged() {
        bot.getInventory().setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return player.getUUID().equals(viewer) && !bot.isRemoved()
                && bot.level().getServer().getPlayerList().getPlayer(bot.getUUID()) == bot;
    }

    @Override
    public void clearContent() {
    }
}
