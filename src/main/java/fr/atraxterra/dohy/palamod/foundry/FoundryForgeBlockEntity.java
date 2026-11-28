package fr.atraxterra.dohy.palamod.foundry;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Consumer;

/**
 * L'entite de la Fonderie ancestrale ({@code TileEntityFoundryForge}) : rien a garder, elle porte le
 * rendu du modele. Le client y accroche les etincelles du foyer ({@link #clientTick}).
 */
public class FoundryForgeBlockEntity extends BlockEntity {

    /** Pose par le client (les etincelles) ; ne fait rien cote serveur. */
    public static Consumer<FoundryForgeBlockEntity> clientTick = forge -> {
    };

    public FoundryForgeBlockEntity(BlockPos pos, BlockState state) {
        super(PalaFoundry.FORGE_TYPE.get(), pos, state);
    }
}
