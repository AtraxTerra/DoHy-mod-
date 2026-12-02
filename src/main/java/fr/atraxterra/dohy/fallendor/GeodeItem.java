package fr.atraxterra.dohy.fallendor;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.function.Consumer;

/**
 * Une geode de la V13 ({@code ItemMinerGeode} de JobsReborn) : un objet par rarete, nomme a sa
 * couleur. Cassee dans une grotte, elle porte la strate d'ou elle vient (le composant
 * {@code dohy:geode_stratum}) : son butin en depend, comme dans la V13.
 *
 * <p>Fermee, elle se pre-ouvre au broyeur ou au concasseur de geodes ; pre-ouverte, un clic droit
 * l'ouvre ({@link GeodeLoot}). Chaque rarete a ses deux objets, la fermee et la pre-ouverte. Le
 * concasseur muni du module de butin y ajoute un bonus ({@code dohy:geode_bonus}), comme la V13.
 */
public class GeodeItem extends Item {

    private final GeodeRarity rarity;
    private final boolean opened;

    public GeodeItem(Properties properties, GeodeRarity rarity) {
        this(properties, rarity, false);
    }

    public GeodeItem(Properties properties, GeodeRarity rarity, boolean opened) {
        super(properties);
        this.rarity = rarity;
        this.opened = opened;
    }

    public GeodeRarity rarity() {
        return rarity;
    }

    /** Vrai pour une geode pre-ouverte, qui s'ouvre d'un clic droit. */
    public boolean opened() {
        return opened;
    }

    /** Vrai pour une geode fermee, celle que prennent le broyeur et le concasseur. */
    public static boolean closed(ItemStack stack) {
        return stack.getItem() instanceof GeodeItem geode && !geode.opened();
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

    /** Le bonus de butin d'une geode pre-ouverte (0,1 par passage au concasseur muni du module de butin). */
    public static float bonus(ItemStack stack) {
        Float bonus = stack.get(DoHyFallendor.GEODE_BONUS.get());
        return bonus == null || bonus < 0.0f ? 0.0f : bonus;
    }

    /** La geode avec ce bonus de butin. */
    public static ItemStack bonus(ItemStack stack, float bonus) {
        if (stack.getItem() instanceof GeodeItem && bonus > 0.0f) {
            stack.set(DoHyFallendor.GEODE_BONUS.get(), bonus);
        }
        return stack;
    }

    /** La geode fermee {@code stack} pre-ouverte : meme rarete, memes composants (sa strate). */
    public static ItemStack preopen(ItemStack stack) {
        if (!(stack.getItem() instanceof GeodeItem geode) || geode.opened()) {
            return stack;
        }
        return stack.transmuteCopy(DoHyFallendor.geode(geode.rarity(), true), stack.getCount());
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!opened) {
            return super.use(level, player, hand);
        }
        if (player instanceof ServerPlayer server) {
            GeodeLoot.open(server, player.getItemInHand(hand));
        }
        return InteractionResult.SUCCESS;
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
        if (!opened) {
            tooltip.accept(Component.translatable("tooltip.dohy.geode.crack").withStyle(ChatFormatting.GRAY));
            return;
        }
        float bonus = bonus(stack);
        if (bonus > 0.0f) {
            tooltip.accept(Component.translatable("tooltip.dohy.geode.bonus",
                    Component.literal("+" + Math.round(bonus * 100.0f) + " %").withStyle(ChatFormatting.AQUA))
                    .withStyle(ChatFormatting.GRAY));
        }
        // Le butin possible, comme la V13 : chaque palier de la strate avec sa chance par tirage.
        tooltip.accept(Component.translatable("tooltip.dohy.geode.loot", GeodeLoot.rolls(rarity))
                .withStyle(ChatFormatting.GRAY));
        List<GeodeLoot.Entry> pool = GeodeLoot.pool(stratum);
        for (int tier = 0; tier < pool.size(); tier++) {
            int weight = GeodeLoot.weight(rarity, tier);
            if (weight > 0) {
                line(tooltip, pool.get(tier), weight);
            }
        }
        if (GeodeLoot.telluric(rarity) > 0) {
            line(tooltip, GeodeLoot.TELLURIC, GeodeLoot.telluric(rarity));
        }
        tooltip.accept(Component.translatable("tooltip.dohy.geode.open").withStyle(ChatFormatting.YELLOW));
    }

    private static void line(Consumer<Component> tooltip, GeodeLoot.Entry entry, int chance) {
        entry.resolve().ifPresent(item -> {
            String count = entry.min() == entry.max() ? String.valueOf(entry.min()) : entry.min() + "-" + entry.max();
            tooltip.accept(Component.translatable("tooltip.dohy.geode.loot_entry",
                    item.getName(new ItemStack(item)).copy().withStyle(ChatFormatting.WHITE), count, chance)
                    .withStyle(ChatFormatting.DARK_GRAY));
        });
    }
}
