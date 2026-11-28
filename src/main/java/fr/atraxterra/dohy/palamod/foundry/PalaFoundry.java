package fr.atraxterra.dohy.palamod.foundry;

import fr.atraxterra.dohy.palamod.PalaMod;
import fr.atraxterra.dohy.palamod.botanist.BotanistBlockItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.Set;

/**
 * PalaFoundry (Paladium Games, 1.5.0) : la Fonderie ancestrale. Une forge de cinq blocs de large,
 * au spawn ; son ecran fait defiler les recettes, et un rituel de cinq secondes fond jusqu'a six
 * ingredients en un objet unique, annonce a tout le serveur ({@link Foundry}).
 *
 * <p>Le modele, l'ecran, les sons et la cinematique d'ouverture sont ceux du jar
 * ({@code tools/palafoundry_assets.py}) ; les recettes sont dans {@code data/foundry.json}
 * ({@link FoundryConfig}). Le jar n'en livre aucune : celles-ci sont dessinees pour DoHy, et chacune
 * attend une maitrise d'Yggdrasil.
 */
public final class PalaFoundry {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(PalaMod.NAMESPACE);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(PalaMod.NAMESPACE);
    private static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, PalaMod.NAMESPACE);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, PalaMod.NAMESPACE);

    // -- Les sons de l'ecran (ceux du jar) ----------------------------------------------------------

    /** La cinematique d'ouverture. */
    public static final DeferredHolder<SoundEvent, SoundEvent> OPEN = sound("foundry.open");
    /** La musique de la fonderie, en boucle tant que l'ecran est ouvert. */
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC = sound("foundry.music");
    /** D'une recette a l'autre : quatre souffles. */
    public static final DeferredHolder<SoundEvent, SoundEvent> NAVIGATE = sound("foundry.navigate");
    /** Le rituel de la forge. */
    public static final DeferredHolder<SoundEvent, SoundEvent> FORGE_SOUND = sound("foundry.forge");
    /** L'objet forge : l'annonce, pour tout le serveur. */
    public static final DeferredHolder<SoundEvent, SoundEvent> RECOVER = sound("foundry.recover");

    // -- La forge et ses parties ------------------------------------------------------------------

    public static final DeferredBlock<FoundryForgeBlock> FORGE = BLOCKS.registerBlock("foundry_forge",
            FoundryForgeBlock::new, properties -> properties
                    .strength(8.0f, 1200.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.DEEPSLATE_BRICKS)
                    .mapColor(MapColor.COLOR_BLACK)
                    .noOcclusion()
                    .lightLevel(state -> 10)
                    .pushReaction(PushReaction.BLOCK));
    public static final DeferredBlock<FoundryForgePartBlock> PART = BLOCKS.registerBlock("foundry_forge_part",
            FoundryForgePartBlock::new, properties -> properties
                    .strength(8.0f, 1200.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.DEEPSLATE_BRICKS)
                    .mapColor(MapColor.COLOR_BLACK)
                    .noOcclusion()
                    .lightLevel(state -> 4)
                    .pushReaction(PushReaction.BLOCK));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FoundryForgeBlockEntity>> FORGE_TYPE =
            TYPES.register("foundry_forge",
                    () -> new BlockEntityType<>(FoundryForgeBlockEntity::new, Set.<Block>of(FORGE.get())));
    public static final DeferredItem<BlockItem> FORGE_ITEM = ITEMS.registerItem("foundry_forge",
            properties -> new BotanistBlockItem(FORGE.get(), properties.useBlockDescriptionPrefix()
                    .rarity(Rarity.EPIC), "tooltip.palamod.foundry_forge.use", "tooltip.palamod.foundry_forge.size"));

    /** L'ordre de l'onglet. */
    public static final List<DeferredItem<? extends Item>> ORDERED = List.of(FORGE_ITEM);

    private PalaFoundry() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, name)));
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TYPES.register(modBus);
        SOUNDS.register(modBus);
    }
}
