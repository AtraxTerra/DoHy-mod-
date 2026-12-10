package fr.atraxterra.dohy.palamod.golem;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;

import java.util.function.Consumer;

/**
 * {@code ItemMiniGolem} : le golem en petit, pour la boite a golem. Pose au sol,
 * il redevient un golem — a celui qui le pose, en pleine vie, apres son
 * chargement.
 *
 * <p><b>Ecart</b> (demande du joueur, 2026-12-06) : il ne s'use plus en boite. Plus de
 * barre ni de ligne « Productions : x / 144 » ; l'usure reste dans ses donnees, sans
 * effet, pour les mondes deja joues.
 */
public class MiniGolemItem extends Item {

    public MiniGolemItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        GolemData data = stack.get(PalaGolem.GOLEM_DATA.get());
        Player player = context.getPlayer();
        if (data == null || player == null || context.getLevel().getBlockState(context.getClickedPos()).is(Blocks.BEDROCK)) {
            return InteractionResult.PASS;
        }
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = context.getClickedPos().above();
        GuardianGolem golem = PalaGolem.GUARDIAN_GOLEM.get().create(level, EntitySpawnReason.SPAWN_ITEM_USE);
        if (golem == null) {
            return InteractionResult.FAIL;
        }
        golem.load(data);
        golem.setOwner(player);
        golem.snapTo(pos.getX() + 0.5d, pos.getY(), pos.getZ() + 0.5d, player.getYRot() + 180.0f, 0.0f);
        golem.startLoading();
        level.addFreshEntity(golem);
        stack.consume(1, player);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        GolemData data = stack.get(PalaGolem.GOLEM_DATA.get());
        if (data == null) {
            return;
        }
        GuardianStoneItem.describe(data, tooltip);
        if (!data.has(GolemUpgrade.INBOX)) {
            tooltip.accept(Component.translatable("item.palamod.mini_golem.no_inbox").withStyle(ChatFormatting.RED));
        }
    }
}
