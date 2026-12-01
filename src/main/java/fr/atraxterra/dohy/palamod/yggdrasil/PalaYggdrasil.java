package fr.atraxterra.dohy.palamod.yggdrasil;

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
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Yggdrasil (Paladium Games, 1.11.0) : l'Atelier des maitrises et le Grand cristal d'arcanium.
 * L'atelier ({@code workbench_magic}) ouvre l'arbre des maitrises ({@link Mastery}), ou les gemmes
 * d'arcanium s'echangent contre des bonus de metier ; le cristal ({@code colossal_crystal}), au spawn,
 * se charge des gemmes depensees et s'eveille en evenement de serveur ({@link Crystal}).
 *
 * <p>Les modeles, textures, icones et sons sont ceux du jar ({@code tools/yggdrasil_assets.py}) ;
 * l'arbre, ses prix et le cristal sont dans {@code data/yggdrasil.json} ({@link MasteryConfig}). Le
 * jar ne livre aucun arbre : celui-ci est dessine pour DoHy.
 */
public final class PalaYggdrasil {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(PalaMod.NAMESPACE);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(PalaMod.NAMESPACE);
    private static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, PalaMod.NAMESPACE);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, PalaMod.NAMESPACE);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, PalaMod.NAMESPACE);

    /** L'arbre du joueur : ses gemmes, ses maitrises, ses reinitialisations ; garde a la mort. */
    public static final Supplier<AttachmentType<Mastery.State>> MASTERY = ATTACHMENTS.register(
            "yggdrasil_mastery", () -> AttachmentType.builder(() -> Mastery.State.NONE)
                    .serialize(Mastery.State.MAP_CODEC)
                    .copyOnDeath()
                    .build());

    /** Le cristal du serveur, garde sur l'overworld. */
    public static final Supplier<AttachmentType<Crystal.Data>> CRYSTAL_DATA = ATTACHMENTS.register(
            "yggdrasil_crystal", () -> AttachmentType.builder(() -> Crystal.Data.NONE)
                    .serialize(Crystal.Data.MAP_CODEC)
                    .build());

    // -- Les sons de l'atelier (ceux du jar, passes en mono) ------------------------------------

    public static final DeferredHolder<SoundEvent, SoundEvent> SEAT_IDLE = sound("yggdrasil.seat.idle");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEAT_OPEN = sound("yggdrasil.seat.open");

    // -- L'atelier et le cristal ------------------------------------------------------------------

    public static final DeferredBlock<YggdrasilSeatBlock> SEAT = BLOCKS.registerBlock("yggdrasil_seat",
            YggdrasilSeatBlock::new, properties -> properties
                    .strength(3.5f, 1200.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.WOOD)
                    .mapColor(MapColor.COLOR_BROWN)
                    .noOcclusion()
                    .lightLevel(state -> 6)
                    .pushReaction(PushReaction.BLOCK));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<YggdrasilSeatBlockEntity>> SEAT_TYPE =
            TYPES.register("yggdrasil_seat",
                    () -> new BlockEntityType<>(YggdrasilSeatBlockEntity::new, Set.<Block>of(SEAT.get())));
    public static final DeferredItem<BlockItem> SEAT_ITEM = ITEMS.registerItem("yggdrasil_seat",
            properties -> new BotanistBlockItem(SEAT.get(), properties.useBlockDescriptionPrefix()
                    .rarity(Rarity.RARE), "tooltip.palamod.yggdrasil_seat.use", "tooltip.palamod.yggdrasil_seat.gems"));

    public static final DeferredBlock<YggdrasilCrystalBlock> CRYSTAL = BLOCKS.registerBlock("yggdrasil_crystal",
            YggdrasilCrystalBlock::new, properties -> properties
                    .strength(50.0f, 3600000.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.AMETHYST)
                    .mapColor(MapColor.COLOR_PURPLE)
                    .noOcclusion()
                    .lightLevel(state -> 15)
                    .pushReaction(PushReaction.BLOCK));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<YggdrasilCrystalBlockEntity>> CRYSTAL_TYPE =
            TYPES.register("yggdrasil_crystal",
                    () -> new BlockEntityType<>(YggdrasilCrystalBlockEntity::new, Set.<Block>of(CRYSTAL.get())));
    public static final DeferredItem<BlockItem> CRYSTAL_ITEM = ITEMS.registerItem("yggdrasil_crystal",
            properties -> new BotanistBlockItem(CRYSTAL.get(), properties.useBlockDescriptionPrefix()
                    .rarity(Rarity.EPIC), "tooltip.palamod.yggdrasil_crystal.use",
                    "tooltip.palamod.yggdrasil_crystal.events"));

    /** L'ordre de l'onglet. */
    public static final List<DeferredItem<? extends Item>> ORDERED = List.of(SEAT_ITEM, CRYSTAL_ITEM);

    private PalaYggdrasil() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, name)));
    }

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TYPES.register(modBus);
        SOUNDS.register(modBus);
    }
}
