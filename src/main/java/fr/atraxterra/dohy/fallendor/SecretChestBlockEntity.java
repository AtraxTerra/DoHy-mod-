package fr.atraxterra.dohy.fallendor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.List;

/**
 * Le coffre d'une zone secrete ({@code TileEntityMinerChest} de la V13) : vingt-sept cases, que le
 * mineur vide. Comme le coffre du jeu, il compte ceux qui l'ont ouvert (les sons, et l'evenement de
 * bloc 1 qui dit au client d'ouvrir ou de refermer son couvercle).
 */
public class SecretChestBlockEntity extends BaseContainerBlockEntity {

    public static final int SIZE = 27;
    private static final int EVENT_OPENERS = 1;

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private final ContainerOpenersCounter openers = new ContainerOpenersCounter() {
        @Override
        protected void onOpen(Level level, BlockPos pos, BlockState state) {
            sound(level, pos, SoundEvents.CHEST_OPEN);
        }

        @Override
        protected void onClose(Level level, BlockPos pos, BlockState state) {
            sound(level, pos, SoundEvents.CHEST_CLOSE);
        }

        @Override
        protected void openerCountChanged(Level level, BlockPos pos, BlockState state, int previous, int current) {
            level.blockEvent(pos, state.getBlock(), EVENT_OPENERS, current);
        }

        @Override
        public boolean isOwnContainer(Player player) {
            return player.containerMenu instanceof ChestMenu menu && menu.getContainer() == SecretChestBlockEntity.this;
        }
    };

    // Cote client : le couvercle, ouvert ou non, depuis quand, et combien de temps il l'a ete.
    private boolean open;
    private long changedAt;
    private float openedFor;

    public SecretChestBlockEntity(BlockPos pos, BlockState state) {
        super(DoHyFallendor.SECRET_CHEST_TYPE.get(), pos, state);
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.dohy.secret_chest");
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return ChestMenu.threeRows(containerId, inventory, this);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
    }

    @Override
    public void startOpen(ContainerUser user) {
        if (!remove && level != null && !user.getLivingEntity().isSpectator()) {
            openers.incrementOpeners(user.getLivingEntity(), level, getBlockPos(), getBlockState(),
                    user.getContainerInteractionRange());
        }
    }

    @Override
    public void stopOpen(ContainerUser user) {
        if (!remove && level != null && !user.getLivingEntity().isSpectator()) {
            openers.decrementOpeners(user.getLivingEntity(), level, getBlockPos(), getBlockState());
        }
    }

    @Override
    public List<ContainerUser> getEntitiesWithContainerOpen() {
        return level == null ? List.of() : openers.getEntitiesWithContainerOpen(level, getBlockPos());
    }

    /** Ceux qui l'ont vraiment ouvert, toutes les 5 ticks tant qu'il l'est ({@link SecretChestBlock}). */
    void recheckOpen() {
        if (!remove && level != null) {
            openers.recheckOpeners(level, getBlockPos(), getBlockState());
        }
    }

    @Override
    public boolean triggerEvent(int id, int value) {
        if (id != EVENT_OPENERS) {
            return super.triggerEvent(id, value);
        }
        if (level != null && level.isClientSide() && value > 0 != open) {
            long now = Util.getMillis();
            if (open) {
                openedFor = (now - changedAt) / 1000.0f;
            }
            open = value > 0;
            changedAt = now;
        }
        return true;
    }

    /** Cote client : le couvercle est ouvert. */
    public boolean open() {
        return open;
    }

    /** Cote client : l'heure (ms) ou il s'est ouvert ou referme la derniere fois. */
    public long changedAt() {
        return changedAt;
    }

    /** Cote client : combien de secondes il est reste ouvert, avant de se refermer. */
    public float openedFor() {
        return openedFor;
    }

    private static void sound(Level level, BlockPos pos, SoundEvent event) {
        level.playSound(null, pos.getX() + 0.5d, pos.getY() + 0.5d, pos.getZ() + 0.5d, event, SoundSource.BLOCKS,
                0.5f, level.getRandom().nextFloat() * 0.1f + 0.9f);
    }
}
