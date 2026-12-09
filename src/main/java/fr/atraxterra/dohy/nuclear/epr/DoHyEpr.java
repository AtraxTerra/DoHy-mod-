package fr.atraxterra.dohy.nuclear.epr;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Le reacteur EPR (European Pressurized Reactor, Framatome, EDF et Siemens) : un reacteur
 * a eau sous pression de troisieme generation, pour NTM NEXT. Un bloc qui se deploie en
 * 5 x 5 x 15 ({@link Epr}) ; ses parties ({@link EprPartBlock}) portent le modele.
 */
public final class DoHyEpr {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(DoHy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DoHy.MOD_ID);

    /** La commande : la porte du sas. Le beton et l'acier d'une enceinte : dur, presque insensible au souffle. */
    public static final DeferredBlock<EprBlock> EPR = BLOCKS.registerBlock("epr", EprBlock::new,
            properties -> properties.mapColor(MapColor.METAL).strength(25.0f, 1200.0f).sound(SoundType.METAL)
                    .noOcclusion().pushReaction(PushReaction.BLOCK));
    public static final DeferredBlock<EprPartBlock> PART = BLOCKS.registerBlock("epr_part", EprPartBlock::new,
            properties -> properties.mapColor(MapColor.METAL).strength(25.0f, 1200.0f).sound(SoundType.METAL)
                    .noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK).forceSolidOn());
    public static final DeferredItem<BlockItem> EPR_ITEM =
            ITEMS.registerSimpleBlockItem(EPR, properties -> properties.rarity(Rarity.EPIC));

    private DoHyEpr() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
    }
}
