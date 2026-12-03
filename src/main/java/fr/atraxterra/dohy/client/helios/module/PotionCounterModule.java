package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HudAnchor;
import fr.atraxterra.dohy.client.helios.hud.TextWidget;
import fr.atraxterra.dohy.client.helios.setting.Choice;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.PotionContents;

/**
 * Compteur de potions ({@code ModulePotionCounter} du jar) : les potions de l'inventaire, toutes ou
 * seulement celles de soin instantane.
 */
public final class PotionCounterModule extends HeliosModule {

    public static final PotionCounterModule INSTANCE = new PotionCounterModule();

    public enum Filter implements Choice {
        ALL("Toutes"),
        HEALING("Soin instantane");

        private final String label;

        Filter(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    private final ChoiceSetting<Filter> filter;

    private PotionCounterModule() {
        super("potioncounter");
        filter = setting(ChoiceSetting.create("filter", Filter.ALL).name("Potions comptees")
                .description("Choisit les potions que le compteur prend en compte."));
        name("Compteur de potions");
        description("Affiche le nombre de potions de chaque type que tu as dans ton inventaire.");
        category(HeliosCategory.OBJECTS);
        widget(TextWidget.create(this::format).preview(() -> "12 potions")).anchor(HudAnchor.TOP_LEFT);
    }

    private String format() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return "";
        }
        int count = 0;
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (counted(stack)) {
                count += stack.getCount();
            }
        }
        return count + (count > 1 ? " potions" : " potion");
    }

    private boolean counted(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof PotionItem)) {
            return false;
        }
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null || !contents.hasEffects()) {
            return false;
        }
        if (filter.is(Filter.ALL)) {
            return true;
        }
        for (MobEffectInstance effect : contents.getAllEffects()) {
            if (effect.getEffect().equals(MobEffects.INSTANT_HEALTH)) {
                return true;
            }
        }
        return false;
    }
}
