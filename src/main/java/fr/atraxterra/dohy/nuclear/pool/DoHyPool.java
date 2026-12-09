package fr.atraxterra.dohy.nuclear.pool;

import fr.atraxterra.dohy.DoHy;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Les piscines de combustible use : l'echangeur de piscine, et le ratelier (le fut de piscine de NTM
 * NEXT, modifie par les crochets de {@code mixin/ntm}).
 */
public final class DoHyPool {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(DoHy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DoHy.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, DoHy.MOD_ID);

    public static final DeferredBlock<PoolExchangerBlock> EXCHANGER = BLOCKS.registerBlock("pool_exchanger",
            PoolExchangerBlock::new,
            properties -> properties.mapColor(MapColor.METAL).strength(3.0f, 6.0f).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops());
    public static final DeferredItem<BlockItem> EXCHANGER_ITEM =
            ITEMS.registerSimpleBlockItem(EXCHANGER, properties -> properties);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PoolExchangerBlockEntity>> EXCHANGER_TYPE =
            TYPES.register("pool_exchanger", () -> new BlockEntityType<>(PoolExchangerBlockEntity::new,
                    Set.of(EXCHANGER.get())));

    private DoHyPool() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TYPES.register(modBus);
        modBus.addListener(DoHyPool::onCapabilities);
    }

    private static void onCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, EXCHANGER_TYPE.get(),
                (exchanger, side) -> exchanger.tank());
    }
}
