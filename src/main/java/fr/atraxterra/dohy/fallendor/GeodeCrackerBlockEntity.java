package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.palamod.machine.MachineBlockEntity;
import fr.atraxterra.dohy.palamod.machine.MachineLayout;
import fr.atraxterra.dohy.palamod.machine.MachineMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Le broyeur de geodes ({@code TileEntityMinerGeodeCracker} de la V13) : une case, celle de l'etau,
 * qui ne prend qu'une geode fermee. Le bouton « Resserrer » de l'ecran le lance ; deux secondes plus
 * tard, la geode est pre-ouverte, avec sa rarete et sa strate.
 *
 * <p>Comme dans la V13, la case est verrouillee pendant le broyage, et le travail s'arrete si la geode
 * n'est plus la. L'etat de travail part au client pour l'animation du modele.
 */
public class GeodeCrackerBlockEntity extends MachineBlockEntity
        implements MachineMenu.Buttons, MachineMenu.SlotLocks {

    public static final int SLOT_GEODE = 0;
    public static final int SLOT_COUNT = 1;
    /** Le bouton « Resserrer ». */
    public static final int BUTTON_CRACK = 0;
    /** Le broyage : deux secondes, comme dans la V13 ({@code getDuration}). */
    public static final int DURATION = 40;

    private int progress;
    private boolean working;
    /** L'heure du monde ou le broyage a commence : l'animation du client en part. */
    private long startedAt;

    public GeodeCrackerBlockEntity(BlockPos pos, BlockState state) {
        super(DoHyFallendor.CRACKER_TYPE.get(), pos, state, SLOT_COUNT,
                Component.translatable("block.dohy.geode_cracker"));
    }

    public boolean working() {
        return working;
    }

    public long startedAt() {
        return startedAt;
    }

    // -- La case ----------------------------------------------------------------------------------

    /** Une seule geode dans l'etau, pour la main comme pour un entonnoir. */
    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == SLOT_GEODE && GeodeItem.closed(stack);
    }

    /** Un entonnoir ne reprend que la geode pre-ouverte : la fermee attend le bouton. */
    @Override
    protected boolean hopperMayTake(int slot) {
        return !working && !GeodeItem.closed(items.get(slot));
    }

    @Override
    public boolean slotLocked(int slot) {
        return working;
    }

    // -- Le travail -------------------------------------------------------------------------------

    @Override
    public boolean pressButton(ServerPlayer player, int id) {
        if (id != BUTTON_CRACK || working || !GeodeItem.closed(items.get(SLOT_GEODE)) || level == null) {
            return false;
        }
        progress = 0;
        startedAt = level.getGameTime();
        setWorking(true);
        level.playSound(null, worldPosition, DoHyFallendor.CRACKER_SOUND.get(), SoundSource.BLOCKS, 0.8f, 1.0f);
        return true;
    }

    @Override
    public void serverTick() {
        if (!working || level == null) {
            return;
        }
        ItemStack geode = items.get(SLOT_GEODE);
        if (!GeodeItem.closed(geode)) {
            progress = 0;
            setWorking(false);
            return;
        }
        progress++;
        if (progress < DURATION) {
            setChanged();
            return;
        }
        items.set(SLOT_GEODE, GeodeItem.preopen(geode));
        progress = 0;
        setWorking(false);
        level.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.35f, 1.4f);
    }

    private void setWorking(boolean value) {
        working = value;
        setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    // -- L'ecran ----------------------------------------------------------------------------------

    @Override
    protected MenuType<MachineMenu> menuType() {
        return DoHyFallendor.CRACKER_MENU.get();
    }

    @Override
    protected MachineLayout layout() {
        return MachineLayout.GEODE_CRACKER;
    }

    @Override
    public int work() {
        return progress;
    }

    /** La duree du broyage pendant qu'il tourne, zero sinon : l'ecran y lit l'etat de l'etau. */
    @Override
    public int cycleDuration() {
        return working ? DURATION : 0;
    }

    // -- Sauvegarde et envoi ----------------------------------------------------------------------

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        progress = Math.max(0, input.getIntOr("progress", 0));
        working = input.getBooleanOr("working", false);
        startedAt = input.getLongOr("started_at", 0L);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("progress", progress);
        output.putBoolean("working", working);
        output.putLong("started_at", startedAt);
    }
}
