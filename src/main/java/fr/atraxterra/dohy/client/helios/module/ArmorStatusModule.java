package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HudAnchor;
import fr.atraxterra.dohy.client.helios.hud.HudRow;
import fr.atraxterra.dohy.client.helios.hud.HudStyles;
import fr.atraxterra.dohy.client.helios.hud.ListWidget;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.Choice;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Armure ({@code ModuleArmorStatus} du jar) : l'objet en main (combien dans la pile, dans
 * l'inventaire), les fleches quand on tient un arc, et chaque piece d'armure avec son usure, en
 * jaune sous la moitie, en rouge sous le quart.
 */
public final class ArmorStatusModule extends HeliosModule {

    public static final ArmorStatusModule INSTANCE = new ArmorStatusModule();
    private static final String EQUIPMENT = "Equipement";

    public enum Quantity implements Choice {
        NONE("Aucune"),
        STACK("Pile en main"),
        INVENTORY("Inventaire"),
        BOTH("Pile et inventaire");

        private final String label;

        Quantity(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    public enum Durability implements Choice {
        NONE("Aucune"),
        VALUE("Valeur"),
        PERCENTAGE("Pourcentage"),
        BAR("Barre");

        private final String label;

        Durability(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    private final BoolSetting heldItem;
    private final BoolSetting ammo;
    private final BoolSetting helmet;
    private final BoolSetting chestplate;
    private final BoolSetting leggings;
    private final BoolSetting boots;
    private final ChoiceSetting<Quantity> quantity;
    private final ChoiceSetting<Durability> durability;

    private ArmorStatusModule() {
        super("armorstatus");
        heldItem = setting(BoolSetting.create("showHeldItem", true).name("Objet en main").section(EQUIPMENT)
                .description("Montre l'objet que tu tiens en main avec ton armure."));
        ammo = setting(BoolSetting.create("showAmmo", true).name("Munitions").section(EQUIPMENT)
                .description("Montre les fleches qu'il te reste dans ton inventaire quand tu tiens un arc."));
        helmet = setting(BoolSetting.create("showHelmet", true).name("Casque").section(EQUIPMENT)
                .description("Montre ton casque et son usure."));
        chestplate = setting(BoolSetting.create("showChestplate", true).name("Plastron").section(EQUIPMENT)
                .description("Montre ton plastron et son usure."));
        leggings = setting(BoolSetting.create("showLeggings", true).name("Jambieres").section(EQUIPMENT)
                .description("Montre tes jambieres et leur usure."));
        boots = setting(BoolSetting.create("showBoots", true).name("Bottes").section(EQUIPMENT)
                .description("Montre tes bottes et leur usure."));
        quantity = setting(ChoiceSetting.create("quantityType", Quantity.INVENTORY).name("Quantite")
                .description("Montre combien tu as de l'objet en main, dans ta pile ou dans tout ton inventaire."));
        durability = setting(ChoiceSetting.create("durabilityType", Durability.VALUE).name("Durabilite")
                .description("Montre l'usure de chaque piece en valeur, en pourcentage ou en barre sous l'objet."));
        name("Armure");
        description("Affiche ton equipement, son usure et combien il te reste de l'objet que tu tiens.");
        category(HeliosCategory.OBJECTS);
        widget(ListWidget.create(this::current).preview(this::preview).maxRows(6))
                .anchor(HudAnchor.LEFT)
                .hiddenReason("Aucun equipement a afficher.")
                .exclude(HudStyles.Part.ICON);
    }

    private List<HudRow> current() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return List.of();
        }
        ItemStack held = player.getMainHandItem();
        int inventory = held.isEmpty() ? 0 : count(player, stack -> ItemStack.isSameItemSameComponents(stack, held));
        int arrows = !held.isEmpty() && (held.getItem() instanceof BowItem || held.getItem() instanceof CrossbowItem)
                ? count(player, stack -> stack.is(ItemTags.ARROWS)) : -1;
        return rows(held, inventory, arrows, new ItemStack[]{player.getItemBySlot(EquipmentSlot.HEAD),
            player.getItemBySlot(EquipmentSlot.CHEST), player.getItemBySlot(EquipmentSlot.LEGS),
            player.getItemBySlot(EquipmentSlot.FEET)});
    }

    private List<HudRow> preview() {
        ItemStack helmetStack = new ItemStack(Items.DIAMOND_HELMET);
        helmetStack.setDamageValue(40);
        ItemStack chestStack = new ItemStack(Items.DIAMOND_CHESTPLATE);
        chestStack.setDamageValue(300);
        ItemStack legsStack = new ItemStack(Items.DIAMOND_LEGGINGS);
        legsStack.setDamageValue(380);
        ItemStack bootsStack = new ItemStack(Items.DIAMOND_BOOTS);
        bootsStack.setDamageValue(100);
        return rows(new ItemStack(Items.GOLDEN_APPLE, 12), 47, 64,
                new ItemStack[]{helmetStack, chestStack, legsStack, bootsStack});
    }

    private List<HudRow> rows(ItemStack held, int inventory, int arrows, ItemStack[] armor) {
        List<HudRow> list = new ArrayList<>();
        if (heldItem.on() && !held.isEmpty()) {
            String text = held.isDamageableItem() ? "" : quantity(held.getCount(), inventory);
            list.add(row(held, text));
        }
        if (arrows >= 0 && ammo.on()) {
            list.add(HudRow.create(arrows == 0 ? "§c0" : formatCount(arrows)).item(new ItemStack(Items.ARROW))
                    .key("ammo"));
        }
        BoolSetting[] shown = {helmet, chestplate, leggings, boots};
        for (int index = 0; index < armor.length; index++) {
            if (!armor[index].isEmpty() && shown[index].on()) {
                list.add(row(armor[index], ""));
            }
        }
        return list;
    }

    private HudRow row(ItemStack stack, String text) {
        if (!stack.isDamageableItem()) {
            return HudRow.create(text).item(stack);
        }
        boolean written = durability.is(Durability.VALUE) || durability.is(Durability.PERCENTAGE);
        return HudRow.create(written ? durability(stack) : "").item(stack).durabilityBar(durability.is(Durability.BAR));
    }

    private String durability(ItemStack stack) {
        int max = stack.getMaxDamage();
        int left = max - stack.getDamageValue();
        float ratio = max <= 0 ? 1.0f : left / (float) max;
        String color = ratio <= 0.25f ? "§c" : ratio <= 0.5f ? "§e" : "";
        return color + (durability.is(Durability.VALUE) ? String.valueOf(left) : Math.round(ratio * 100.0f) + " %");
    }

    private String quantity(int stack, int inventory) {
        return switch (quantity.get()) {
            case NONE -> "";
            case STACK -> formatCount(stack);
            case INVENTORY -> formatCount(inventory);
            case BOTH -> formatCount(stack) + " / " + formatCount(inventory);
        };
    }

    private static String formatCount(int count) {
        return count >= 10000 ? count / 1000 + "k" : String.valueOf(count);
    }

    private static int count(LocalPlayer player, Predicate<ItemStack> filter) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (!stack.isEmpty() && filter.test(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }
}
