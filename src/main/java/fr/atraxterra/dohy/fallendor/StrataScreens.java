package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.underground.DoHyUnderground;
import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.util.RealClock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * L'ecran des strates, cote serveur ({@code MinerStrataViewFactory} de la V13) : ce que le joueur a
 * ouvert, ou il est, ce qu'il porte, son Filon riche ; l'action « Descendre », qui l'envoie a l'arrivee
 * d'une strate ouverte, et l'achat du Filon riche. Ouvert par le panneau des strates et par le
 * contremaitre.
 */
public final class StrataScreens {

    private StrataScreens() {
    }

    public static void open(ServerPlayer player) {
        UiNet.show(player, view(player));
    }

    public static StrataView view(ServerPlayer player) {
        FallendorData data = Fallendor.data(player);
        Inventory inventory = player.getInventory();
        int pickaxe = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            pickaxe = Math.max(pickaxe, Fallendor.godLevel(inventory.getItem(slot)));
        }
        return new StrataView(Fallendor.stratumOf(player), data.unlocked(), data.last(), pickaxe,
                has(player, DoHyUnderground.GAS_MASK.get()) ? 1 : 0, count(player, DoHyFallendor.GAS_FILTER.get()),
                pieces(player, List.of(DoHyFallendor.DIVING_HELMET.get(), DoHyFallendor.DIVING_CHESTPLATE.get(),
                        DoHyFallendor.DIVING_LEGGINGS.get(), DoHyFallendor.DIVING_BOOTS.get())),
                count(player, DoHyFallendor.OXYGEN_BOTTLE.get()),
                pieces(player, List.of(DoHyFallendor.THERMAL_HELMET.get(), DoHyFallendor.THERMAL_CHESTPLATE.get(),
                        DoHyFallendor.THERMAL_LEGGINGS.get(), DoHyFallendor.THERMAL_BOOTS.get())),
                count(player, DoHyFallendor.COOLING_CELL.get()), boost(player, data));
    }

    private static StrataView.Boost boost(ServerPlayer player, FallendorData data) {
        String reason = CaveBoost.reason(player, data);
        return new StrataView.Boost(CaveBoost.PRICE, CaveBoost.DURATION, (float) CaveBoost.DENSITY,
                CaveBoost.dailyLeft(data), (int) RealClock.minutesUntilNextDay(CaveBoost.RESET_HOUR),
                data.boostLeft(), data.boostLeft() > 0 && !CaveBoost.inCave(player), reason == null ? "" : reason);
    }

    /** « Descendre » vers une strate ouverte : {@code Fallendor.enter} verifie tout ; acheter le Filon riche. */
    public static void handle(ServerPlayer player, UiNet.Action action) {
        if ("boost".equals(action.verb())) {
            CaveBoost.buy(player);
            open(player);
            return;
        }
        if ("go".equals(action.verb())) {
            int stratum = Math.clamp(action.amount(), 0, Stratum.COUNT - 1);
            if (stratum <= Fallendor.data(player).unlocked()) {
                UiNet.close(player);
            }
            Fallendor.enter(player, stratum);
        }
    }

    /** Porte ou dans le sac (l'inventaire du joueur compte aussi ses pieces d'armure). */
    private static boolean has(ServerPlayer player, Item item) {
        return count(player, item) > 0;
    }

    private static int count(ServerPlayer player, Item item) {
        Inventory inventory = player.getInventory();
        int total = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static int pieces(ServerPlayer player, List<Item> items) {
        int pieces = 0;
        for (Item item : items) {
            if (has(player, item)) {
                pieces++;
            }
        }
        return pieces;
    }
}
