package fr.atraxterra.dohy.fallendor;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/**
 * Un module du concasseur de geodes ({@code miner_upgrade} de la V13) : il se pose dans sa case du
 * concasseur, un seul par type.
 */
public class CrusherModuleItem extends Item {

    private final CrusherModule module;

    public CrusherModuleItem(Properties properties, CrusherModule module) {
        super(properties);
        this.module = module;
    }

    public CrusherModule module() {
        return module;
    }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(module.format());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.dohy.crusher_module.value",
                Component.literal(module.label()).withStyle(ChatFormatting.WHITE),
                Component.literal(module.bonus()).withStyle(module.format())).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.dohy.crusher_module." + module.id())
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.dohy.crusher_module.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
