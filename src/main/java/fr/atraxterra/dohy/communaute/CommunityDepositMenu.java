package fr.atraxterra.dohy.communaute;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Le depot d'un evenement communautaire ({@code ContainerCommunityEvent}) : une seule case, ou ne
 * va que ce que l'evenement demande, et l'inventaire du joueur. Une pile posee dans la case est
 * deposee aussitot, toute entiere ({@code CommunityEventSlot.onSlotChanged}) ; un clic en tenant
 * Maj l'y envoie depuis l'inventaire ({@code transferStackInSlot}).
 *
 * <p>Deux boutons ({@link #clickMenuButton}) : {@link #BUTTON_BACK} revient a l'ecran de
 * l'evenement, {@link #BUTTON_ALL} depose tout ce que le joueur porte des objets demandes.
 */
public class CommunityDepositMenu extends AbstractContainerMenu {

    public static final int BUTTON_BACK = 0;
    public static final int BUTTON_ALL = 1;

    /** La taille du panneau, en pixels d'interface. */
    public static final int PANEL_WIDTH = 176;
    public static final int PANEL_HEIGHT = 214;
    /** La case du depot, au centre du haut du panneau. */
    public static final int DEPOSIT_X = 80;
    public static final int DEPOSIT_Y = 62;
    /** L'inventaire du joueur. */
    public static final int PLAYER_X = 8;
    public static final int PLAYER_Y = 132;

    private final Container deposit = new SimpleContainer(1);
    private final Player player;
    /** Les objets demandes et ce qu'ils comptent (le serveur les envoie a l'ouverture). */
    private final List<ItemStack> wanted;
    private final List<Integer> points;
    private final String theme;
    private final String name;
    private final int color;

    /** Cote client : ce que demande l'evenement vient du serveur. */
    public CommunityDepositMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readUtf(), buffer.readUtf(), buffer.readInt(), readWanted(buffer));
    }

    private CommunityDepositMenu(int containerId, Inventory inventory, String theme, String name, int color,
                                 Wanted wanted) {
        super(DoHyCommunaute.DEPOSIT_MENU.get(), containerId);
        this.player = inventory.player;
        this.theme = theme;
        this.name = name;
        this.color = color;
        this.wanted = wanted.items();
        this.points = wanted.points();
        addSlot(new DepositSlot(deposit, DEPOSIT_X, DEPOSIT_Y));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, PLAYER_X + column * 18, PLAYER_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, PLAYER_X + column * 18, PLAYER_Y + 58));
        }
    }

    private record Wanted(List<ItemStack> items, List<Integer> points) {
    }

    private static Wanted readWanted(RegistryFriendlyByteBuf buffer) {
        int count = Math.min(16, buffer.readVarInt());
        List<ItemStack> items = new ArrayList<>();
        List<Integer> points = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            items.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer));
            points.add(buffer.readVarInt());
        }
        return new Wanted(List.copyOf(items), List.copyOf(points));
    }

    /** Ouvre le depot de l'evenement en cours. */
    public static void open(ServerPlayer player, CommunityEvents.Edition edition) {
        CommunityEvent event = edition.event();
        List<ItemStack> items = new ArrayList<>();
        List<Integer> points = new ArrayList<>();
        for (CommunityEvent.Target target : event.targets()) {
            target.item().ifPresent(item -> {
                items.add(new ItemStack(item));
                points.add(target.points());
            });
        }
        Wanted wanted = new Wanted(List.copyOf(items), List.copyOf(points));
        player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new CommunityDepositMenu(id, inventory,
                event.theme(), event.name(), event.color(), wanted), Component.literal(event.name())), buffer -> {
                    buffer.writeUtf(event.theme());
                    buffer.writeUtf(event.name());
                    buffer.writeInt(event.color());
                    buffer.writeVarInt(wanted.items().size());
                    for (int index = 0; index < wanted.items().size(); index++) {
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, wanted.items().get(index));
                        buffer.writeVarInt(wanted.points().get(index));
                    }
                });
    }

    // -- Ce que l'ecran lit ----------------------------------------------------------------------

    public String theme() {
        return theme;
    }

    public String name() {
        return name;
    }

    public int color() {
        return color;
    }

    public List<ItemStack> wanted() {
        return wanted;
    }

    public List<Integer> points() {
        return points;
    }

    /** Ce que compte un objet ici ; 0 s'il n'est pas demande. */
    public int pointsOf(ItemStack stack) {
        for (int index = 0; index < wanted.size(); index++) {
            if (!stack.isEmpty() && ItemStack.isSameItem(stack, wanted.get(index))) {
                return points.get(index);
            }
        }
        return 0;
    }

    // -- Le depot --------------------------------------------------------------------------------

    /** La case du depot : n'accepte que ce que l'evenement demande, et le depose aussitot. */
    private final class DepositSlot extends Slot {

        DepositSlot(Container container, int x, int y) {
            super(container, 0, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return pointsOf(stack) > 0;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            ItemStack stack = getItem();
            if (!stack.isEmpty() && player instanceof ServerPlayer server
                    && CommunityEvents.deposit(server, stack) > 0) {
                set(ItemStack.EMPTY);
            }
        }
    }

    @Override
    public boolean clickMenuButton(Player clicker, int id) {
        if (!(clicker instanceof ServerPlayer server)) {
            return true;
        }
        if (id == BUTTON_BACK) {
            CommunityScreens.open(server);
            return true;
        }
        if (id == BUTTON_ALL) {
            CommunityEvents.depositAll(server);
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player clicker, int index) {
        Slot slot = slots.get(index);
        if (index == 0 || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        if (pointsOf(stack) <= 0) {
            return ItemStack.EMPTY;
        }
        Slot target = slots.get(0);
        if (target.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack moved = stack.copy();
        slot.set(ItemStack.EMPTY);
        target.set(moved);
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player clicker) {
        return clicker.isAlive();
    }

    /** Ce qui n'a pas pu etre depose (pas au spawn, l'evenement fini) revient au joueur. */
    @Override
    public void removed(Player clicker) {
        super.removed(clicker);
        clearContainer(clicker, deposit);
    }
}
