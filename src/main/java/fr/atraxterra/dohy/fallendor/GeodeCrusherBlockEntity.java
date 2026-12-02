package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.palamod.PalaItems;
import fr.atraxterra.dohy.palamod.machine.MachineBlockEntity;
import fr.atraxterra.dohy.palamod.machine.MachineLayout;
import fr.atraxterra.dohy.palamod.machine.MachineMenu;
import fr.atraxterra.dohy.palamod.press.HandFed;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Le concasseur de geodes ({@code TileEntityMinerGeodeCrusher} de la V13), dans sa partie principale :
 * trois cases de geodes fermees, une de fuel (le charbon mixte de paladium, une charge pour seize
 * geodes), douze sorties et trois modules ({@link CrusherModule}). Tant qu'il a une geode, du fuel et
 * la place de la rendre, il en pre-ouvre une toutes les trois secondes (un peu moins avec le module de
 * production), et le module de butin ajoute 10 % au butin de chacune.
 *
 * <p>Sans le module de stockage, seules les trois premieres sorties servent ; les neuf autres sont
 * verrouillees tant qu'elles sont vides (ce qui y reste quand on retire le module se reprend). Comme
 * dans la V13, les geodes entrent par le haut et le fuel par les cotes, et rien ne sort par un
 * entonnoir. Une geode ou du fuel en main, clic droit : ils vont dans leurs cases.
 */
public class GeodeCrusherBlockEntity extends MachineBlockEntity
        implements WorldlyContainer, MachineMenu.SlotLimits, MachineMenu.SlotLocks, HandFed {

    public static final int SLOT_INPUT = 0;
    public static final int INPUTS = 3;
    public static final int SLOT_FUEL = 3;
    public static final int SLOT_OUTPUT = 4;
    public static final int OUTPUTS = 12;
    public static final int BASE_OUTPUTS = 3;
    public static final int SLOT_MODULE = 16;
    public static final int SLOT_COUNT = 19;
    /** Trois secondes par geode, divisees par 1,1 avec le module de production (V13). */
    public static final int DURATION = 60;
    /** Les geodes d'un charbon mixte de paladium ({@code getFuelPerItem}). */
    public static final int FUEL_PER_COAL = 16;

    /** Les valeurs libres de l'ecran. */
    public static final int EXTRA_OUTPUTS = 0;
    public static final int EXTRA_FUEL = 1;
    public static final int EXTRA_BONUS = 2;

    private static final int[] TOP = {0, 1, 2};
    private static final int[] SIDES = {SLOT_FUEL};
    private static final int[] NONE = {};

    private int progress;
    private int fuel;
    private boolean working;

    public GeodeCrusherBlockEntity(BlockPos pos, BlockState state) {
        super(DoHyFallendor.CRUSHER_TYPE.get(), pos, state, SLOT_COUNT,
                Component.translatable("block.dohy.geode_crusher"));
    }

    /** Vrai pendant qu'il concasse : sa roue tourne. */
    public boolean working() {
        return working;
    }

    // -- Les modules ------------------------------------------------------------------------------

    public boolean has(CrusherModule module) {
        return items.get(SLOT_MODULE + module.ordinal()).getItem() instanceof CrusherModuleItem item
                && item.module() == module;
    }

    /** Les sorties ouvertes : trois, douze avec le module de stockage. */
    public int outputs() {
        return BASE_OUTPUTS + (has(CrusherModule.STORAGE) ? Math.round(CrusherModule.STORAGE.value()) : 0);
    }

    /** La duree d'une geode, en ticks. */
    public int duration() {
        float speed = has(CrusherModule.PRODUCTION) ? CrusherModule.PRODUCTION.value() : 0.0f;
        return Math.round(DURATION / (1.0f + speed));
    }

    /** Le bonus de butin donne a chaque geode pre-ouverte. */
    public float bonus() {
        return has(CrusherModule.LOOT) ? CrusherModule.LOOT.value() : 0.0f;
    }

    // -- Les cases --------------------------------------------------------------------------------

    public static boolean fuel(ItemStack stack) {
        return stack.is(PalaItems.PALA_MIXED_COAL.get());
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot >= SLOT_INPUT && slot < SLOT_INPUT + INPUTS) {
            return GeodeItem.closed(stack);
        }
        if (slot == SLOT_FUEL) {
            return fuel(stack);
        }
        if (slot >= SLOT_MODULE && slot < SLOT_COUNT) {
            return stack.getItem() instanceof CrusherModuleItem item && item.module().ordinal() == slot - SLOT_MODULE;
        }
        return false;
    }

    @Override
    public int slotLimit(int slot) {
        return slot >= SLOT_MODULE ? 1 : 64;
    }

    /** Une sortie fermee (sans le module de stockage) et vide. */
    @Override
    public boolean slotLocked(int slot) {
        return slot >= SLOT_OUTPUT + outputs() && slot < SLOT_MODULE && items.get(slot).isEmpty();
    }

    @Override
    protected boolean hopperMayTake(int slot) {
        return false;
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return side == Direction.UP ? TOP : side == Direction.DOWN ? NONE : SIDES;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return false;
    }

    /** Une geode fermee, du fuel ou un module en main : dans leurs cases, autant que la place le permet. */
    @Override
    public boolean feed(ServerPlayer player, ItemStack held) {
        boolean moved = false;
        if (GeodeItem.closed(held)) {
            for (int slot = SLOT_INPUT; slot < SLOT_INPUT + INPUTS && !held.isEmpty(); slot++) {
                moved |= put(player, slot, held);
            }
        } else if (fuel(held)) {
            moved = put(player, SLOT_FUEL, held);
        } else if (held.getItem() instanceof CrusherModuleItem module) {
            moved = put(player, SLOT_MODULE + module.module().ordinal(), held);
        }
        if (moved) {
            player.sendSystemMessage(Component.translatable("message.dohy.geode_crusher.fed")
                    .withStyle(ChatFormatting.GRAY), true);
        }
        return moved;
    }

    private boolean put(ServerPlayer player, int slot, ItemStack held) {
        ItemStack merged = HandFed.merge(player, items.get(slot), held, slotLimit(slot));
        if (merged == null) {
            return false;
        }
        setItem(slot, merged);
        return true;
    }

    // -- Le travail -------------------------------------------------------------------------------

    /** La premiere case de geode qui en tient une. */
    private int input() {
        for (int slot = SLOT_INPUT; slot < SLOT_INPUT + INPUTS; slot++) {
            if (GeodeItem.closed(items.get(slot))) {
                return slot;
            }
        }
        return -1;
    }

    /** La geode pre-ouverte, avec le bonus du module de butin en plus du sien. */
    private ItemStack open(ItemStack closed) {
        ItemStack opened = GeodeItem.preopen(closed.copyWithCount(1));
        float bonus = bonus();
        return bonus > 0.0f ? GeodeItem.bonus(opened, GeodeItem.bonus(opened) + bonus) : opened;
    }

    /** La place, dans les sorties ouvertes, pour cette pile ; {@link #insert} l'y range. */
    private boolean fits(ItemStack stack) {
        for (int slot = SLOT_OUTPUT; slot < SLOT_OUTPUT + outputs(); slot++) {
            ItemStack here = items.get(slot);
            if (here.isEmpty() || (ItemStack.isSameItemSameComponents(here, stack)
                    && here.getCount() + stack.getCount() <= here.getMaxStackSize())) {
                return true;
            }
        }
        return false;
    }

    private void insert(ItemStack stack) {
        for (int slot = SLOT_OUTPUT; slot < SLOT_OUTPUT + outputs(); slot++) {
            ItemStack here = items.get(slot);
            if (!here.isEmpty() && ItemStack.isSameItemSameComponents(here, stack)
                    && here.getCount() + stack.getCount() <= here.getMaxStackSize()) {
                here.grow(stack.getCount());
                return;
            }
        }
        for (int slot = SLOT_OUTPUT; slot < SLOT_OUTPUT + outputs(); slot++) {
            if (items.get(slot).isEmpty()) {
                items.set(slot, stack);
                return;
            }
        }
    }

    /** Un charbon mixte de paladium de la case de fuel : seize geodes de plus. */
    private boolean refuel() {
        if (!fuel(items.get(SLOT_FUEL))) {
            return false;
        }
        items.get(SLOT_FUEL).shrink(1);
        fuel += FUEL_PER_COAL;
        return true;
    }

    @Override
    public void serverTick() {
        if (level == null) {
            return;
        }
        int input = input();
        if (input < 0 || !fits(open(items.get(input))) || (fuel <= 0 && !refuel())) {
            if (progress != 0 || working) {
                progress = 0;
                setWorking(false);
            }
            return;
        }
        setWorking(true);
        if (progress == 0) {
            level.playSound(null, worldPosition, DoHyFallendor.CRUSHER_SOUND.get(), SoundSource.BLOCKS, 0.8f, 1.0f);
        }
        progress++;
        if (progress >= duration()) {
            insert(open(items.get(input)));
            items.get(input).shrink(1);
            fuel--;
            progress = 0;
            level.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.25f, 1.6f);
        }
        setChanged();
    }

    private void setWorking(boolean value) {
        if (working == value) {
            return;
        }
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
        return DoHyFallendor.CRUSHER_MENU.get();
    }

    @Override
    protected MachineLayout layout() {
        return MachineLayout.GEODE_CRUSHER;
    }

    @Override
    public int work() {
        return progress;
    }

    /** La duree d'une geode, meme a l'arret : l'ecran l'affiche. */
    @Override
    public int cycleDuration() {
        return duration();
    }

    /** Les sorties ouvertes, les geodes de fuel qui restent, le bonus de butin en pour cent. */
    @Override
    public int extra(int index) {
        return switch (index) {
            case EXTRA_OUTPUTS -> outputs();
            case EXTRA_FUEL -> fuel;
            case EXTRA_BONUS -> Math.round(bonus() * 100.0f);
            default -> 0;
        };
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
        fuel = Math.max(0, input.getIntOr("fuel", 0));
        working = input.getBooleanOr("working", false);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("progress", progress);
        output.putInt("fuel", fuel);
        output.putBoolean("working", working);
    }
}
