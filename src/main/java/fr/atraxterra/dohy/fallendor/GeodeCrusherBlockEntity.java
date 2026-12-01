package fr.atraxterra.dohy.fallendor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * La partie principale du concasseur : jusqu'a quand sa roue tourne (l'animation {@code on} de son
 * modele de la V13), envoye aux joueurs qui le voient.
 */
public class GeodeCrusherBlockEntity extends BlockEntity {

    private long workingUntil;

    public GeodeCrusherBlockEntity(BlockPos pos, BlockState state) {
        super(DoHyFallendor.CRUSHER_TYPE.get(), pos, state);
    }

    /** La roue tourne jusqu'au tick {@code until} du monde. */
    public void work(long until) {
        workingUntil = Math.max(workingUntil, until);
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Vrai tant que la roue tourne. */
    public boolean working(long now) {
        return now < workingUntil;
    }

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
        workingUntil = input.getLongOr("working_until", 0L);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putLong("working_until", workingUntil);
    }
}
