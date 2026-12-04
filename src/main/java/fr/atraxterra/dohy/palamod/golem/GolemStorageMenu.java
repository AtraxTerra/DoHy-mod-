package fr.atraxterra.dohy.palamod.golem;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Le stockage du golem de Paladium ({@code StorageContainer} de GuardianGolem 6.1.0) : ses 16 cases
 * en carre de 4 x 4 (142, 68 au pas de 19), l'inventaire du joueur en dessous (98, 158 au pas de 19 ;
 * barre en 218), comme dans le jar. Les boutons du bas sont ceux de {@link GolemMainMenu}.
 */
public class GolemStorageMenu extends AbstractContainerMenu {

    public static final int STORAGE_X = 142;
    public static final int STORAGE_Y = 68;
    public static final int PLAYER_X = 98;
    public static final int PLAYER_Y = 158;
    public static final int HOTBAR_Y = 218;
    public static final int PITCH = 19;

    /** Les boutons choix et arbre ont besoin de savoir ce qui est ouvert. */
    public static final int FLAGS = 0;
    public static final int POINTS = 1;

    private final GuardianGolem golem;
    private final Container storage;
    private final ContainerData data;

    /** Cote client : un conteneur vide de la taille du stockage, que le serveur remplit. */
    public GolemStorageMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, null, new SimpleContainer(GuardianGolem.STORAGE_SLOTS));
    }

    private GolemStorageMenu(int containerId, Inventory inventory, GuardianGolem golem, Container storage) {
        super(PalaGolem.GOLEM_STORAGE_MENU.get(), containerId);
        this.golem = golem;
        this.storage = storage;
        this.data = golem == null ? new SimpleContainerData(2) : new ContainerData() {
            @Override
            public int get(int index) {
                return index == FLAGS ? GolemMainMenu.FLAG_STORAGE
                        | (GolemMenus.choicesAvailable(golem) ? GolemMainMenu.FLAG_CHOICES : 0) : golem.points();
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return 2;
            }
        };
        storage.startOpen(inventory.player);
        for (int index = 0; index < GuardianGolem.STORAGE_SLOTS; index++) {
            addSlot(new Slot(storage, index, STORAGE_X + index % 4 * PITCH, STORAGE_Y + index / 4 * PITCH) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return storage.canPlaceItem(getContainerSlot(), stack);
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, PLAYER_X + column * PITCH, PLAYER_Y + row * PITCH));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, PLAYER_X + column * PITCH, HOTBAR_Y));
        }
        addDataSlots(data);
    }

    public static void open(ServerPlayer player, GuardianGolem golem) {
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new GolemStorageMenu(id, inventory, golem,
                golem.storage()), Component.literal("Inventaire du golem")), buffer -> buffer.writeVarInt(golem.getId()));
    }

    public boolean flag(int flag) {
        return (data.get(FLAGS) & flag) != 0;
    }

    public int points() {
        return data.get(POINTS);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (golem == null || !(player instanceof ServerPlayer server) || !GolemMenus.usable(server, golem)) {
            return false;
        }
        switch (id) {
            case GolemMainMenu.BUTTON_TREE -> GolemMenus.openTree(server, golem);
            case GolemMainMenu.BUTTON_CHOICES -> {
                if (!GolemMenus.choicesAvailable(golem)) {
                    return false;
                }
                GolemMenus.openChoices(server, golem);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        int storageEnd = GuardianGolem.STORAGE_SLOTS;
        if (index < storageEnd) {
            if (!moveItemStackTo(stack, storageEnd, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, storageEnd, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return storage.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        storage.stopOpen(player);
    }
}
