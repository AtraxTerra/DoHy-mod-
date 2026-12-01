package fr.atraxterra.dohy.palamod.loyalty;

import fr.atraxterra.dohy.palamod.PalaMod;
import fr.atraxterra.dohy.palamod.botanist.BotanistBlockItem;
import fr.atraxterra.dohy.palamod.botanist.BotanistItem;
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
 * PalaLoyalty (Paladium Games, 1.7.0) : la fidelite. Le calendrier de sept jours
 * ({@link DailyRewards}, {@code DailyRewardManager}) et le Gashapon ({@code BlockGashapon}), qu'on
 * fait tourner avec une piece doree ({@code ItemGoldCoin}, l'objet {@code gold_token}).
 *
 * <p>Les modeles, textures et sons sont ceux du jar ({@code tools/palaloyalty_assets.py}) ; les
 * recompenses, dans {@code data/loyalty.json} ({@link LoyaltyConfig}).
 */
public final class PalaLoyalty {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(PalaMod.NAMESPACE);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(PalaMod.NAMESPACE);
    private static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, PalaMod.NAMESPACE);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, PalaMod.NAMESPACE);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, PalaMod.NAMESPACE);

    /** Le calendrier de fidelite du joueur ({@code DailyRewardPlayer}) ; garde a la mort. */
    public static final Supplier<AttachmentType<DailyRewards.State>> CALENDAR = ATTACHMENTS.register(
            "loyalty_calendar", () -> AttachmentType.builder(() -> DailyRewards.State.NONE)
                    .serialize(DailyRewards.State.MAP_CODEC)
                    .copyOnDeath()
                    .build());

    // -- Les sons du Gashapon (ceux du jar, passes en mono) ---------------------------------------

    public static final DeferredHolder<SoundEvent, SoundEvent> GASHAPON_IDLE = sound("loyalty.gashapon.idle");
    public static final DeferredHolder<SoundEvent, SoundEvent> GASHAPON_OPEN_GREEN =
            sound("loyalty.gashapon.open_green");
    public static final DeferredHolder<SoundEvent, SoundEvent> GASHAPON_OPEN_BLUE =
            sound("loyalty.gashapon.open_blue");
    public static final DeferredHolder<SoundEvent, SoundEvent> GASHAPON_OPEN_PURPLE =
            sound("loyalty.gashapon.open_purple");
    public static final DeferredHolder<SoundEvent, SoundEvent> GASHAPON_OPEN_GOLD =
            sound("loyalty.gashapon.open_gold");

    // -- Le Gashapon et la piece doree ----------------------------------------------------------

    public static final DeferredBlock<GashaponBlock> GASHAPON = BLOCKS.registerBlock("gashapon",
            GashaponBlock::new, properties -> properties
                    .strength(3.5f, 1200.0f)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.METAL)
                    .mapColor(MapColor.COLOR_PINK)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GashaponBlockEntity>> GASHAPON_TYPE =
            TYPES.register("gashapon",
                    () -> new BlockEntityType<>(GashaponBlockEntity::new, Set.<Block>of(GASHAPON.get())));
    public static final DeferredItem<BlockItem> GASHAPON_ITEM = ITEMS.registerItem("gashapon",
            properties -> new BotanistBlockItem(GASHAPON.get(), properties.useBlockDescriptionPrefix(),
                    "tooltip.palamod.gashapon.use", "tooltip.palamod.gashapon.prizes"));
    public static final DeferredItem<Item> GOLD_TOKEN = ITEMS.registerItem("gold_token",
            properties -> new BotanistItem("tooltip.palamod.gold_token.use", properties.rarity(Rarity.UNCOMMON)));

    /** L'ordre de l'onglet. */
    public static final List<DeferredItem<? extends Item>> ORDERED = List.of(GASHAPON_ITEM, GOLD_TOKEN);

    private PalaLoyalty() {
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
