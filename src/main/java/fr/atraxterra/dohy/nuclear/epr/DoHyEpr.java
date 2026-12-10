package fr.atraxterra.dohy.nuclear.epr;

import fr.atraxterra.dohy.DoHy;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;

/**
 * Le reacteur EPR (European Pressurized Reactor, Framatome, EDF et Siemens) : un reacteur
 * a eau sous pression de troisieme generation, pour NTM NEXT. Un bloc qui se deploie en
 * 5 x 5 x 15 ({@link Epr}) ; ses parties ({@link EprPartBlock}) portent le modele. Et son pupitre de
 * conduite ({@link EprConsoleBlock}), un second multibloc, a la maniere du pupitre du RBMK de NTM.
 */
public final class DoHyEpr {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(DoHy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DoHy.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, DoHy.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, DoHy.MOD_ID);

    /** La commande : la porte du sas. Le beton et l'acier d'une enceinte : dur, presque insensible au souffle. */
    public static final DeferredBlock<EprBlock> EPR = BLOCKS.registerBlock("epr", EprBlock::new,
            properties -> properties.mapColor(MapColor.METAL).strength(25.0f, 1200.0f).sound(SoundType.METAL)
                    .noOcclusion().pushReaction(PushReaction.BLOCK));
    public static final DeferredBlock<EprPartBlock> PART = BLOCKS.registerBlock("epr_part", EprPartBlock::new,
            properties -> properties.mapColor(MapColor.METAL).strength(25.0f, 1200.0f).sound(SoundType.METAL)
                    .noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK).forceSolidOn());
    public static final DeferredItem<BlockItem> EPR_ITEM =
            ITEMS.registerSimpleBlockItem(EPR, properties -> properties.rarity(Rarity.EPIC));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EprBlockEntity>> EPR_TYPE =
            TYPES.register("epr", () -> new BlockEntityType<>(EprBlockEntity::new, Set.of(EPR.get())));
    /** La salle de commande. */
    public static final DeferredHolder<MenuType<?>, MenuType<EprMenu>> MENU =
            MENUS.register("epr", () -> new MenuType<>(EprMenu::new, FeatureFlags.VANILLA_SET));

    /** Le pupitre de conduite : sa commande (le module de l'arret d'urgence), ses parties, son menu. */
    public static final DeferredBlock<EprConsoleBlock> CONSOLE = BLOCKS.registerBlock("epr_console",
            EprConsoleBlock::new, properties -> properties.mapColor(MapColor.METAL).strength(5.0f, 12.0f)
                    .sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.BLOCK));
    public static final DeferredBlock<EprConsolePartBlock> CONSOLE_PART = BLOCKS.registerBlock("epr_console_part",
            EprConsolePartBlock::new, properties -> properties.mapColor(MapColor.METAL).strength(5.0f, 12.0f)
                    .sound(SoundType.METAL).noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK));
    public static final DeferredItem<BlockItem> CONSOLE_ITEM =
            ITEMS.registerSimpleBlockItem(CONSOLE, properties -> properties.rarity(Rarity.RARE));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EprConsoleBlockEntity>> CONSOLE_TYPE =
            TYPES.register("epr_console", () -> new BlockEntityType<>(EprConsoleBlockEntity::new,
                    Set.of(CONSOLE.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<EprConsoleMenu>> CONSOLE_MENU =
            MENUS.register("epr_console", () -> new MenuType<>(EprConsoleMenu::new, FeatureFlags.VANILLA_SET));

    private DoHyEpr() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TYPES.register(modBus);
        MENUS.register(modBus);
        modBus.addListener(DoHyEpr::onCapabilities);
    }

    /**
     * Ce que le reacteur offre aux autres mods : ses cases par la porte et le radier (entonnoirs,
     * convoyeurs de NTM, bus d'AE2), son eau et sa vapeur par ses piquages ({@link EprPorts}).
     */
    private static void onCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, EPR_TYPE.get(), (reactor, side) ->
                side == null ? VanillaContainerWrapper.of(reactor) : new WorldlyContainerWrapper(reactor, side));
        event.registerBlock(Capabilities.Fluid.BLOCK,
                (level, pos, state, entity, side) -> EprPorts.fluid(level, pos, state, side), PART.get());
        event.registerBlock(Capabilities.Item.BLOCK,
                (level, pos, state, entity, side) -> EprPorts.items(level, pos, state, side), PART.get());
    }
}
