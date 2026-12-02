package fr.atraxterra.dohy.fallendor;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Le bas du panneau des strates : rien a garder, il porte le modele de la V13 et son animation. */
public class StrataPanelBlockEntity extends BlockEntity {

    public StrataPanelBlockEntity(BlockPos pos, BlockState state) {
        super(DoHyFallendor.PANEL_TYPE.get(), pos, state);
    }
}
