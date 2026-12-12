package fr.atraxterra.dohy.teammate;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * L'outil de chantier : on montre une zone a son coequipier.
 *
 * <ul>
 *   <li>clic droit sur un bloc : un coin, puis le coin oppose ; la zone s'affiche en contour ;</li>
 *   <li>clic droit en l'air : le menu du chantier (la hauteur, le bloc, les ordres) ;</li>
 *   <li>accroupi + clic droit en l'air : la zone s'efface.</li>
 * </ul>
 *
 * <p>Ensuite, un ordre dans le chat (« Gaston, creuse la zone », « Gaston, fais des murs en
 * pierre ») ou un clic dans le menu. Le chantier en cours de son coequipier est recopie sur l'outil
 * (l'hologramme, chez le client).
 */
public class SiteTool extends Item {

    public SiteTool(Properties properties) {
        super(properties);
    }

    /** Ce que porte cet outil. */
    public static SiteMark mark(ItemStack stack) {
        return stack.getOrDefault(DoHyTeammates.SITE.get(), SiteMark.EMPTY);
    }

    /** L'outil du joueur : celui qu'il tient, sinon le premier de son sac (vide s'il n'en a pas). */
    public static ItemStack find(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = player.getItemInHand(hand);
            if (held.getItem() instanceof SiteTool) {
                return held;
            }
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.getItem() instanceof SiteTool) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)
                || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = context.getItemInHand();
        SiteMark mark = mark(stack);
        BlockPos pos = context.getClickedPos().immutable();
        String here = level.dimension().identifier().toString();
        if (mark.first().isEmpty() || mark.complete() || !mark.dimension().equals(here)) {
            stack.set(DoHyTeammates.SITE.get(), mark.withFirst(pos, here));
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 0.6f, 1.2f);
            tell(player, "Premier coin : " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
                    + ". Clic droit sur le coin oppose.", ChatFormatting.YELLOW);
            return InteractionResult.SUCCESS;
        }
        BlockPos first = mark.first().get();
        int width = Math.abs(first.getX() - pos.getX()) + 1;
        int length = Math.abs(first.getZ() - pos.getZ()) + 1;
        int high = Math.abs(first.getY() - pos.getY()) + 1;
        if (width > SiteJob.MAX_SIDE || length > SiteJob.MAX_SIDE) {
            tell(player, "Trop grand : " + width + " x " + length + " (" + SiteJob.MAX_SIDE + " x " + SiteJob.MAX_SIDE
                    + " au plus). Choisis un autre coin.", ChatFormatting.RED);
            return InteractionResult.FAIL;
        }
        if (high > SiteJob.MAX_DEPTH) {
            tell(player, "Les deux coins sont trop loin en hauteur (" + SiteJob.MAX_DEPTH + " blocs au plus). Choisis "
                    + "un autre coin.", ChatFormatting.RED);
            return InteractionResult.FAIL;
        }
        SiteMark done = mark.withSecond(pos);
        stack.set(DoHyTeammates.SITE.get(), done);
        level.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.7f, 1.8f);
        BotRecord record = PlayerBots.of(player);
        String name = record == null ? "ton coequipier" : record.name();
        tell(player, "Zone : " + done.size() + ". Dis a " + name + " : creuse la zone, fais des murs en pierre... "
                + "ou clic droit en l'air : le menu du chantier.", ChatFormatting.GREEN);
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer server)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSecondaryUseActive()) {
            SiteMark mark = mark(stack);
            if (mark.first().isPresent()) {
                stack.set(DoHyTeammates.SITE.get(), mark.cleared());
                tell(server, "Zone effacee.", ChatFormatting.GRAY);
            }
            return InteractionResult.SUCCESS;
        }
        SiteMenu.open(server, hand);
        return InteractionResult.SUCCESS;
    }

    /**
     * Une fois par seconde : la copie du chantier de son coequipier (son hologramme) suit ce qu'il a
     * en tete — un ordre donne, un chantier fini ou arrete.
     */
    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        if (!(entity instanceof ServerPlayer player) || player.tickCount % 20 != 0) {
            return;
        }
        BotRecord record = PlayerBots.of(player);
        Optional<SiteJob> job = record == null || record.order() != BotOrder.SITE ? Optional.empty()
                : record.mind().site();
        SiteMark mark = mark(stack);
        if (!Objects.equals(mark.job(), job)) {
            stack.set(DoHyTeammates.SITE.get(), mark.withJob(job));
        }
    }

    private static void tell(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.dohy.outil_chantier.1").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.dohy.outil_chantier.2").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.dohy.outil_chantier.3").withStyle(ChatFormatting.GRAY));
        SiteMark mark = mark(stack);
        if (mark.complete()) {
            tooltip.accept(Component.translatable("tooltip.dohy.outil_chantier.zone", mark.size())
                    .withStyle(ChatFormatting.GREEN));
        } else if (mark.first().isPresent()) {
            tooltip.accept(Component.translatable("tooltip.dohy.outil_chantier.corner")
                    .withStyle(ChatFormatting.YELLOW));
        }
    }
}
