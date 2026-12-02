package fr.atraxterra.dohy.fallendor;

import com.mojang.serialization.Codec;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.palamod.machine.MachineLayout;
import fr.atraxterra.dohy.palamod.machine.MachineMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Les Grottes de Fallendor (V13 de Paladium) : les blocs, l'equipement, les donnees. Voir
 * {@link Fallendor}.
 *
 * <p>L'equipement des strates suit les recettes de la V13 : le masque a gaz (celui de DoHy, deja
 * la) et ses filtres pour la strate toxique, le scaphandre et ses bouteilles d'oxygene pour la
 * strate aquatique, la combinaison thermique et ses cellules de refroidissement pour la strate
 * volcanique. Les geodes se pre-ouvrent au broyeur ou au concasseur, puis s'ouvrent d'un clic droit ;
 * leur butin donne parfois un endium tellurique, une pepite d'endium a l'etabli.
 */
public final class DoHyFallendor {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(DoHy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DoHy.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, DoHy.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DoHy.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, DoHy.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, DoHy.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, DoHy.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, DoHy.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT,
            DoHy.MOD_ID);

    // -- Les composants ---------------------------------------------------------------------------

    /** La strate d'ou vient une geode (1 Pierre a 4 Volcanique) : son butin en depend. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GEODE_STRATUM =
            COMPONENTS.registerComponentType("geode_stratum", builder -> builder
                    .persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** Le bonus de butin d'une geode pre-ouverte au concasseur muni du module de butin (+0,1). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> GEODE_BONUS =
            COMPONENTS.registerComponentType("geode_bonus", builder -> builder
                    .persistent(Codec.FLOAT).networkSynchronized(ByteBufCodecs.FLOAT));

    // -- Les blocs --------------------------------------------------------------------------------

    /**
     * Le mur de fin d'une strate : il ne cede qu'a la pioche des dieux du bon niveau (5, 15, 30, 50),
     * et tout le mur tombe d'un coup ({@link FallendorEvents}).
     */
    public static final DeferredBlock<Block> WALL = BLOCKS.registerSimpleBlock("fallendor_wall",
            properties -> properties.strength(30.0f, 3_600_000.0f).sound(SoundType.DEEPSLATE_BRICKS)
                    .mapColor(MapColor.DEEPSLATE).pushReaction(PushReaction.BLOCK));
    /**
     * Une geode, ressource de toutes les strates : la boule moussue de la V13, posee contre la roche ; elle
     * donne une geode a broyer.
     */
    public static final DeferredBlock<FallendorGeodeBlock> GEODE_BLOCK = BLOCKS.registerBlock("fallendor_geode",
            FallendorGeodeBlock::new, properties -> properties.strength(3.0f, 3.0f).requiresCorrectToolForDrops()
                    .sound(SoundType.AMETHYST).mapColor(MapColor.COLOR_GREEN).noOcclusion()
                    .pushReaction(PushReaction.DESTROY));
    /** Le concasseur de geodes de la V13, sur six cases : il pre-ouvre les geodes, avec du fuel et ses modules. */
    public static final DeferredBlock<GeodeCrusherBlock> CRUSHER = BLOCKS.registerBlock("geode_crusher",
            GeodeCrusherBlock::new, properties -> properties.strength(3.5f, 6.0f).requiresCorrectToolForDrops()
                    .sound(SoundType.WOOD).mapColor(MapColor.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GeodeCrusherBlockEntity>> CRUSHER_TYPE =
            TYPES.register("geode_crusher", () -> new BlockEntityType<>(GeodeCrusherBlockEntity::new,
                    Set.<Block>of(CRUSHER.get())));
    /**
     * Le broyeur de geodes de la V13, sur deux blocs de haut : une geode fermee dans son etau, le bouton
     * « Resserrer », deux secondes, et elle ressort pre-ouverte.
     */
    public static final DeferredBlock<GeodeCrackerBlock> CRACKER = BLOCKS.registerBlock("geode_cracker",
            GeodeCrackerBlock::new, properties -> properties.strength(3.5f, 6.0f).requiresCorrectToolForDrops()
                    .sound(SoundType.WOOD).mapColor(MapColor.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GeodeCrackerBlockEntity>> CRACKER_TYPE =
            TYPES.register("geode_cracker", () -> new BlockEntityType<>(GeodeCrackerBlockEntity::new,
                    Set.<Block>of(CRACKER.get())));
    /**
     * Le panneau des strates de la V13 : a l'arrivee de chaque strate, et ou un administrateur le pose ; un
     * clic droit ouvre l'ecran des strates. Seul le creatif le casse.
     */
    public static final DeferredBlock<StrataPanelBlock> PANEL = BLOCKS.registerBlock("strata_panel",
            StrataPanelBlock::new, properties -> properties.strength(-1.0f, 3_600_000.0f).sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD).noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StrataPanelBlockEntity>> PANEL_TYPE =
            TYPES.register("strata_panel", () -> new BlockEntityType<>(StrataPanelBlockEntity::new,
                    Set.<Block>of(PANEL.get())));
    /** Le coffre des zones secretes, celui de la V13 (incassable, pose par la grotte). */
    public static final DeferredBlock<SecretChestBlock> SECRET_CHEST = BLOCKS.registerBlock("secret_chest",
            SecretChestBlock::new, properties -> properties.strength(-1.0f, 3_600_000.0f).sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD).noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SecretChestBlockEntity>> SECRET_CHEST_TYPE =
            TYPES.register("secret_chest", () -> new BlockEntityType<>(SecretChestBlockEntity::new,
                    Set.<Block>of(SECRET_CHEST.get())));
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> CRACKER_MENU =
            MENUS.register("geode_cracker", () -> new MenuType<>(
                    (containerId, inventory) -> new MachineMenu(DoHyFallendor.CRACKER_MENU.get(), containerId,
                            inventory, MachineLayout.GEODE_CRACKER),
                    FeatureFlags.VANILLA_SET));

    // -- Les sons de la V13 (JobsReborn) --------------------------------------------------------------

    /** Le concasseur qui broie. */
    public static final DeferredHolder<SoundEvent, SoundEvent> CRUSHER_SOUND = sound("fallendor.crusher");
    /** Le broyeur qui resserre son etau. */
    public static final DeferredHolder<SoundEvent, SoundEvent> CRACKER_SOUND = sound("fallendor.cracker");
    /** L'ambiance des strates pierre, toxique et volcanique (leurs biomes). */
    public static final DeferredHolder<SoundEvent, SoundEvent> AMBIENCE_PIERRE = sound("fallendor.ambience.pierre");
    public static final DeferredHolder<SoundEvent, SoundEvent> AMBIENCE_TOXIQUE = sound("fallendor.ambience.toxique");
    public static final DeferredHolder<SoundEvent, SoundEvent> AMBIENCE_VOLCANIQUE =
            sound("fallendor.ambience.volcanique");

    public static final DeferredItem<BlockItem> WALL_ITEM = ITEMS.registerSimpleBlockItem(WALL);
    public static final DeferredItem<BlockItem> GEODE_BLOCK_ITEM = ITEMS.registerSimpleBlockItem(GEODE_BLOCK);
    public static final DeferredItem<BlockItem> CRUSHER_ITEM = ITEMS.registerSimpleBlockItem(CRUSHER);
    /** L'ecran du concasseur : trois geodes, le fuel, douze sorties, trois modules. */
    public static final DeferredHolder<MenuType<?>, MenuType<MachineMenu>> CRUSHER_MENU =
            MENUS.register("geode_crusher", () -> new MenuType<>(
                    (containerId, inventory) -> new MachineMenu(DoHyFallendor.CRUSHER_MENU.get(), containerId,
                            inventory, MachineLayout.GEODE_CRUSHER),
                    FeatureFlags.VANILLA_SET));
    /** Les modules du concasseur ({@link CrusherModule}), un par case. */
    public static final DeferredItem<CrusherModuleItem> CRUSHER_PRODUCTION = module(CrusherModule.PRODUCTION);
    public static final DeferredItem<CrusherModuleItem> CRUSHER_STORAGE = module(CrusherModule.STORAGE);
    public static final DeferredItem<CrusherModuleItem> CRUSHER_LOOT = module(CrusherModule.LOOT);
    public static final DeferredItem<BlockItem> CRACKER_ITEM = ITEMS.registerSimpleBlockItem(CRACKER);
    public static final DeferredItem<BlockItem> PANEL_ITEM = ITEMS.registerSimpleBlockItem(PANEL);
    public static final DeferredItem<BlockItem> SECRET_CHEST_ITEM = ITEMS.registerSimpleBlockItem(SECRET_CHEST);

    // -- Les geodes -------------------------------------------------------------------------------

    /** Les geodes de la V13, une par rarete ({@link GeodeRarity}) ; la commune garde l'ancien nom. */
    public static final DeferredItem<GeodeItem> GEODE = ITEMS.registerItem("geode",
            properties -> new GeodeItem(properties, GeodeRarity.COMMON));
    public static final DeferredItem<GeodeItem> GEODE_RARE = ITEMS.registerItem("geode_rare",
            properties -> new GeodeItem(properties, GeodeRarity.RARE));
    public static final DeferredItem<GeodeItem> GEODE_EPIC = ITEMS.registerItem("geode_epic",
            properties -> new GeodeItem(properties, GeodeRarity.EPIC));
    public static final DeferredItem<GeodeItem> GEODE_LEGENDARY = ITEMS.registerItem("geode_legendary",
            properties -> new GeodeItem(properties, GeodeRarity.LEGENDARY));
    /** Les geodes pre-ouvertes ({@code miner_geode_opened} de la V13) : un clic droit les ouvre. */
    public static final DeferredItem<GeodeItem> GEODE_OPENED = ITEMS.registerItem("geode_opened",
            properties -> new GeodeItem(properties, GeodeRarity.COMMON, true));
    public static final DeferredItem<GeodeItem> GEODE_RARE_OPENED = ITEMS.registerItem("geode_rare_opened",
            properties -> new GeodeItem(properties, GeodeRarity.RARE, true));
    public static final DeferredItem<GeodeItem> GEODE_EPIC_OPENED = ITEMS.registerItem("geode_epic_opened",
            properties -> new GeodeItem(properties, GeodeRarity.EPIC, true));
    public static final DeferredItem<GeodeItem> GEODE_LEGENDARY_OPENED = ITEMS.registerItem("geode_legendary_opened",
            properties -> new GeodeItem(properties, GeodeRarity.LEGENDARY, true));
    public static final DeferredItem<Item> TELLURIC_ENDIUM = ITEMS.registerItem("telluric_endium",
            properties -> new Item(properties.component(DataComponents.LORE, lore("tooltip.dohy.telluric_endium"))));

    // -- L'equipement des strates -----------------------------------------------------------------

    /** Le scaphandre : la protection du fer en mailles, plus solide. */
    public static final ArmorMaterial DIVING = new ArmorMaterial(ArmorMaterials.IRON.durability() * 2,
            ArmorMaterials.CHAINMAIL.defense(), ArmorMaterials.IRON.enchantmentValue(),
            SoundEvents.ARMOR_EQUIP_IRON, 0.0f, 0.0f, ArmorMaterials.IRON.repairIngredient(),
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "diving")));
    /** La combinaison thermique : la protection du fer, un peu de robustesse. */
    public static final ArmorMaterial THERMAL = new ArmorMaterial(ArmorMaterials.IRON.durability() * 2,
            ArmorMaterials.IRON.defense(), ArmorMaterials.IRON.enchantmentValue(),
            SoundEvents.ARMOR_EQUIP_NETHERITE, 1.0f, 0.0f, ArmorMaterials.IRON.repairIngredient(),
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "thermal")));

    public static final DeferredItem<Item> GAS_FILTER = ITEMS.registerItem("gas_filter",
            properties -> new Item(properties.stacksTo(16)
                    .component(DataComponents.LORE, lore("tooltip.dohy.gas_filter"))));
    public static final DeferredItem<Item> OXYGEN_BOTTLE = ITEMS.registerItem("oxygen_bottle",
            properties -> new Item(properties.stacksTo(16)
                    .component(DataComponents.LORE, lore("tooltip.dohy.oxygen_bottle"))));
    public static final DeferredItem<Item> COOLING_CELL = ITEMS.registerItem("cooling_cell",
            properties -> new Item(properties.stacksTo(64)
                    .component(DataComponents.LORE, lore("tooltip.dohy.cooling_cell"))));

    public static final DeferredItem<Item> DIVING_HELMET = armor("diving_helmet", DIVING, ArmorType.HELMET,
            "tooltip.dohy.diving_suit", false);
    public static final DeferredItem<Item> DIVING_CHESTPLATE = armor("diving_chestplate", DIVING,
            ArmorType.CHESTPLATE, "tooltip.dohy.diving_suit", false);
    public static final DeferredItem<Item> DIVING_LEGGINGS = armor("diving_leggings", DIVING, ArmorType.LEGGINGS,
            "tooltip.dohy.diving_suit", false);
    public static final DeferredItem<Item> DIVING_BOOTS = armor("diving_boots", DIVING, ArmorType.BOOTS,
            "tooltip.dohy.diving_suit", false);
    public static final DeferredItem<Item> THERMAL_HELMET = armor("thermal_helmet", THERMAL, ArmorType.HELMET,
            "tooltip.dohy.thermal_suit", true);
    public static final DeferredItem<Item> THERMAL_CHESTPLATE = armor("thermal_chestplate", THERMAL,
            ArmorType.CHESTPLATE, "tooltip.dohy.thermal_suit", true);
    public static final DeferredItem<Item> THERMAL_LEGGINGS = armor("thermal_leggings", THERMAL,
            ArmorType.LEGGINGS, "tooltip.dohy.thermal_suit", true);
    public static final DeferredItem<Item> THERMAL_BOOTS = armor("thermal_boots", THERMAL, ArmorType.BOOTS,
            "tooltip.dohy.thermal_suit", true);

    // -- Le Filon riche -----------------------------------------------------------------------------

    /** L'icone du Filon riche dans les effets en cours, a la duree qui lui reste ({@link CaveBoost}). */
    public static final DeferredHolder<MobEffect, CaveBoost.Marker> FILON_RICHE =
            EFFECTS.register("filon_riche", CaveBoost.Marker::new);

    // -- Les donnees ------------------------------------------------------------------------------

    /** La grotte du joueur : son emplacement, sa progression, ses ressources, ses reserves. */
    public static final Supplier<AttachmentType<FallendorData>> DATA = ATTACHMENTS.register("fallendor",
            () -> AttachmentType.builder(FallendorData::new)
                    .serialize(FallendorData.MAP_CODEC, data -> !data.isEmpty())
                    .copyOnDeath()
                    .build());

    /** Le prochain emplacement libre, garde sur la dimension. */
    public static final Supplier<AttachmentType<Integer>> NEXT_SLOT = ATTACHMENTS.register("fallendor_next_slot",
            () -> AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT.fieldOf("next"), value -> value > 0)
                    .build());

    // -- L'onglet ---------------------------------------------------------------------------------

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("fallendor",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + DoHy.MOD_ID + ".fallendor"))
                    .icon(() -> new ItemStack(GEODE.get()))
                    .displayItems((parameters, output) -> ordered().forEach(item -> output.accept(item.get())))
                    .build());

    private DoHyFallendor() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        ATTACHMENTS.register(modBus);
        TYPES.register(modBus);
        SOUNDS.register(modBus);
        COMPONENTS.register(modBus);
        MENUS.register(modBus);
        EFFECTS.register(modBus);
    }

    /** La geode fermee d'une rarete. */
    public static GeodeItem geode(GeodeRarity rarity) {
        return geode(rarity, false);
    }

    /** La geode d'une rarete, fermee ou pre-ouverte. */
    public static GeodeItem geode(GeodeRarity rarity, boolean opened) {
        return switch (rarity) {
            case COMMON -> opened ? GEODE_OPENED.get() : GEODE.get();
            case RARE -> opened ? GEODE_RARE_OPENED.get() : GEODE_RARE.get();
            case EPIC -> opened ? GEODE_EPIC_OPENED.get() : GEODE_EPIC.get();
            case LEGENDARY -> opened ? GEODE_LEGENDARY_OPENED.get() : GEODE_LEGENDARY.get();
        };
    }

    /** Le module de ce type. */
    public static CrusherModuleItem module(int ordinal) {
        return switch (CrusherModule.values()[ordinal]) {
            case PRODUCTION -> CRUSHER_PRODUCTION.get();
            case STORAGE -> CRUSHER_STORAGE.get();
            case LOOT -> CRUSHER_LOOT.get();
        };
    }

    private static DeferredItem<CrusherModuleItem> module(CrusherModule module) {
        return ITEMS.registerItem("crusher_module_" + module.id(),
                properties -> new CrusherModuleItem(properties.stacksTo(16), module));
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                Identifier.fromNamespaceAndPath(DoHy.MOD_ID, name)));
    }

    /** Vrai pour une piece du scaphandre. */
    public static boolean diving(ItemStack stack) {
        return stack.is(DIVING_HELMET.get()) || stack.is(DIVING_CHESTPLATE.get()) || stack.is(DIVING_LEGGINGS.get())
                || stack.is(DIVING_BOOTS.get());
    }

    private static List<Supplier<? extends Item>> ordered() {
        return new ArrayList<>(List.of(GEODE, GEODE_RARE, GEODE_EPIC, GEODE_LEGENDARY, GEODE_OPENED, GEODE_RARE_OPENED,
                GEODE_EPIC_OPENED, GEODE_LEGENDARY_OPENED, TELLURIC_ENDIUM, CRACKER_ITEM, CRUSHER_ITEM,
                CRUSHER_PRODUCTION, CRUSHER_STORAGE, CRUSHER_LOOT, GAS_FILTER, OXYGEN_BOTTLE, COOLING_CELL,
                DIVING_HELMET, DIVING_CHESTPLATE, DIVING_LEGGINGS, DIVING_BOOTS, THERMAL_HELMET, THERMAL_CHESTPLATE,
                THERMAL_LEGGINGS, THERMAL_BOOTS, GEODE_BLOCK_ITEM, WALL_ITEM, PANEL_ITEM,
                SECRET_CHEST_ITEM));
    }

    private static DeferredItem<Item> armor(String name, ArmorMaterial material, ArmorType type, String tooltip,
                                            boolean fireproof) {
        return ITEMS.registerItem(name, properties -> {
            Item.Properties shaped = properties.humanoidArmor(material, type)
                    .component(DataComponents.LORE, lore(tooltip));
            return new Item(fireproof ? shaped.fireResistant() : shaped);
        });
    }

    private static ItemLore lore(String key) {
        return new ItemLore(List.of(Component.translatable(key)
                .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY))));
    }
}
