package fr.atraxterra.dohy.palamod.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.fluids.FluidInteractionRegistry;

/**
 * L'eau angelique face a la lave : comme l'eau. PalaMod en faisait un fluide de
 * {@code Material.water}, et la lave de 1.7.10 durcit au contact de tout ce qui
 * est de cette matiere : obsidienne pour une source, pierre taillee pour une
 * coulee ({@code BlockLiquid.func_149805_n}), pierre quand elle coule dessus
 * ({@code BlockDynamicLiquid}).
 *
 * <p>Dans 26.2, trois chemins y menent pour l'eau, les trois sont repris :
 * <ul>
 *   <li>une voisine qui change, l'eau posee ou qui coule contre la lave :
 *       {@code LiquidBlock.neighborChanged} lit le registre de NeoForge
 *       ({@link FluidInteractionRegistry}), ou l'eau angelique est inscrite a
 *       cote de l'eau ;</li>
 *   <li>la lave posee ou qui coule contre l'eau : {@code LiquidBlock.onPlace}
 *       garde le test du jeu ({@code shouldSpreadLiquid}, qui ne voit que
 *       {@code #minecraft:water}) ; {@code LiquidBlockMixin} y ajoute
 *       {@link #harden} ;</li>
 *   <li>la lave qui coule sur l'eau : {@code LavaFluid.spreadTo} n'en fait de la
 *       pierre que pour l'eau ; {@code LavaFluidMixin} y ajoute {@link #quench}.</li>
 * </ul>
 *
 * <p>L'eau angelique reste hors de {@code #minecraft:water} : cette etiquette la
 * ferait s'evaporer dans le Nether (le seau et {@code FluidType.isVaporizedOnPlacement}
 * n'evaporent que l'eau du jeu et ce qui porte l'etiquette), et la donnerait aux
 * eponges, aux fioles, au beton. Elle se pose donc dans le Nether comme dans
 * PalaMod, ou le seau n'evaporait que l'eau du jeu, et y fait de l'obsidienne.
 */
public final class AngelicWaterLava {

    /** {@code LevelEvent.LAVA_FIZZ} : le gresillement et la fumee de la lave qui durcit. */
    private static final int FIZZ = 1501;

    private AngelicWaterLava() {
    }

    /** Au demarrage commun : l'eau angelique a cote de l'eau dans le registre de NeoForge. */
    static void onSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> FluidInteractionRegistry.addInteraction(NeoForgeMod.LAVA_TYPE.value(),
                new FluidInteractionRegistry.InteractionInformation(PalaFluids.ANGELIC_WATER_TYPE.get(),
                        AngelicWaterLava::hardened)));
    }

    public static boolean isAngelic(FluidState state) {
        return state.getFluidType() == PalaFluids.ANGELIC_WATER_TYPE.get();
    }

    /** Ce que devient la lave : une source en obsidienne, une coulee en pierre taillee. */
    private static BlockState hardened(FluidState lava) {
        return (lava.isSource() ? Blocks.OBSIDIAN : Blocks.COBBLESTONE).defaultBlockState();
    }

    /**
     * Le test de {@code LiquidBlock.shouldSpreadLiquid}, pour l'eau angelique : la
     * lave en {@code pos} durcit si l'eau angelique la touche par-dessus ou par un
     * cote (jamais par-dessous, comme l'eau). Vrai si elle a durci.
     */
    public static boolean harden(Level level, BlockPos pos) {
        FluidState lava = level.getFluidState(pos);
        if (!lava.is(FluidTags.LAVA)) {
            return false;
        }
        for (Direction direction : LiquidBlock.POSSIBLE_FLOW_DIRECTIONS) {
            BlockPos neighbor = pos.relative(direction.getOpposite());
            if (isAngelic(level.getFluidState(neighbor))) {
                level.setBlockAndUpdate(pos, EventHooks.fireFluidPlaceBlockEvent(level, pos, pos, hardened(lava)));
                level.levelEvent(FIZZ, pos, 0);
                return true;
            }
        }
        return false;
    }

    /**
     * Le cas de {@code LavaFluid.spreadTo} vers le bas, pour l'eau angelique : la
     * lave qui coule dessus en fait de la pierre, sans la remplacer. Vrai si
     * {@code pos} etait de l'eau angelique.
     */
    public static boolean quench(LevelAccessor level, BlockPos pos, BlockState state) {
        if (!isAngelic(level.getFluidState(pos))) {
            return false;
        }
        if (state.getBlock() instanceof LiquidBlock) {
            level.setBlock(pos, EventHooks.fireFluidPlaceBlockEvent(level, pos, pos, Blocks.STONE.defaultBlockState()),
                    Block.UPDATE_ALL);
        }
        level.levelEvent(FIZZ, pos, 0);
        return true;
    }
}
