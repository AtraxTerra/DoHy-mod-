package fr.atraxterra.dohy.fallendor;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/**
 * Une geode de la V13 ({@code ItemMinerGeode} de JobsReborn) : un objet par rarete, nomme a sa
 * couleur. Cassee dans une grotte, elle porte la strate d'ou elle vient (le composant
 * {@code dohy:geode_stratum}) : son butin en depend, comme dans la V13.
 */
public class GeodeItem extends Item {

    private final GeodeRarity rarity;

    public GeodeItem(Properties properties, GeodeRarity rarity) {
        super(properties);
        this.rarity = rarity;
    }

    public GeodeRarity rarity() {
        return rarity;
    }

    /** La strate d'une geode (1 Pierre a 4 Volcanique), ou -1 si elle n'en porte pas. */
    public static int stratum(ItemStack stack) {
        Integer stratum = stack.get(DoHyFallendor.GEODE_STRATUM.get());
        return stratum == null || stratum < 0 || stratum >= Stratum.COUNT ? -1 : stratum;
    }

    /** La geode de la strate {@code k}. */
    public static ItemStack stamp(ItemStack stack, int k) {
        if (stack.getItem() instanceof GeodeItem && k >= 0 && k < Stratum.COUNT) {
            stack.set(DoHyFallendor.GEODE_STRATUM.get(), k);
        }
        return stack;
    }

    /**
     * L'endium tellurique qu'en tire le concasseur : une geode commune ou rare en donne un comme avant,
     * une epique deux, une legendaire trois (en moyenne 1 a 1,4 par geode, de la Pierre a la strate
     * volcanique).
     */
    public int telluric() {
        return switch (rarity) {
            case COMMON, RARE -> 1;
            case EPIC -> 2;
            case LEGENDARY -> 3;
        };
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(rarity.format());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.dohy.geode.rarity",
                Component.literal(rarity.label()).withStyle(rarity.format())).withStyle(ChatFormatting.GRAY));
        int stratum = stratum(stack);
        if (stratum >= 0) {
            tooltip.accept(Component.translatable("tooltip.dohy.geode.stratum",
                    Component.literal(Stratum.of(stratum).title()).withStyle(ChatFormatting.WHITE))
                    .withStyle(ChatFormatting.GRAY));
        }
        tooltip.accept(Component.translatable("tooltip.dohy.geode.crush", telluric()).withStyle(ChatFormatting.GRAY));
    }
}
