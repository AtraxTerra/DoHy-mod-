package fr.atraxterra.dohy.fallendor;

import com.mojang.serialization.MapCodec;
import fr.atraxterra.dohy.palamod.botanist.TallMachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Le broyeur de geodes de la V13 ({@code BlockMinerGeodeCracker} de JobsReborn) : deux blocs de haut,
 * comme ses boites de la V13 (le bloc du bas, puis la tete jusqu'a 32 pixels). Son modele, dessine par
 * {@code GeodeCrackerRenderer}, est tourne vers qui le pose, son foyer au dos.
 *
 * <p>Toute la machine est dans la moitie basse ({@link GeodeCrackerBlockEntity}) ; un clic sur l'une ou
 * l'autre ouvre l'etau.
 */
public class GeodeCrackerBlock extends TallMachineBlock {

    public static final MapCodec<GeodeCrackerBlock> CODEC = simpleCodec(GeodeCrackerBlock::new);

    public GeodeCrackerBlock(Properties properties) {
        super(properties, Block.box(0.0d, 0.0d, 0.0d, 16.0d, 16.0d, 16.0d),
                Block.box(1.0d, 0.0d, 1.0d, 15.0d, 16.0d, 15.0d));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected BlockEntity machine(BlockPos pos, BlockState state) {
        return new GeodeCrackerBlockEntity(pos, state);
    }
}
