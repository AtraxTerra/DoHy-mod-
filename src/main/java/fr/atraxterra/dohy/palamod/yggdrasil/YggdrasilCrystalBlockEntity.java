package fr.atraxterra.dohy.palamod.yggdrasil;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Consumer;

/** Le pied du Grand cristal : rien a garder, il porte le rendu et signale le cristal au HUD du client. */
public class YggdrasilCrystalBlockEntity extends BlockEntity {

    /**
     * Cote client, a chaque tick : le cristal est la (le HUD montre sa jauge pres de lui). Pose par le
     * client a son demarrage ; sur un serveur dedie, il ne fait rien.
     */
    public static Consumer<YggdrasilCrystalBlockEntity> clientTick = crystal -> {
    };

    public YggdrasilCrystalBlockEntity(BlockPos pos, BlockState state) {
        super(PalaYggdrasil.CRYSTAL_TYPE.get(), pos, state);
    }
}
