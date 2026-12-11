package fr.atraxterra.dohy.nuclear.epr;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * L'outil de liaison du pupitre du RBMK de NTM NEXT ({@code hbm:rbmk_tool}) lie aussi le pupitre de
 * l'EPR, du meme geste : un clic droit sur le reacteur retient sa position, un clic droit sur le
 * pupitre le lie. La position est gardee dans l'outil, sous une cle a nous ; rien de NTM n'est lu ni
 * change.
 */
@EventBusSubscriber
public final class EprLink {

    private static final Identifier TOOL = Identifier.fromNamespaceAndPath("hbm", "rbmk_tool");
    private static final String KEY = "dohy_epr";

    private EprLink() {
    }

    /** L'objet est l'outil de liaison de NTM. */
    public static boolean isTool(ItemStack stack) {
        return !stack.isEmpty() && TOOL.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    /** La commande du reacteur EPR dont ce bloc fait partie, ou {@code null}. */
    static BlockPos reactorAt(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(DoHyEpr.EPR.get())) {
            return pos;
        }
        return state.is(DoHyEpr.PART.get()) ? EprPartBlock.controllerPos(pos, state) : null;
    }

    /** La commande du pupitre dont ce bloc fait partie, ou {@code null}. */
    static BlockPos consoleAt(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(DoHyEpr.CONSOLE.get())) {
            return pos;
        }
        return state.is(DoHyEpr.CONSOLE_PART.get()) ? EprConsolePartBlock.controllerPos(pos, state) : null;
    }

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!isTool(event.getItemStack())) {
            return;
        }
        Level level = event.getLevel();
        BlockPos reactor = reactorAt(level, event.getPos());
        BlockPos console = reactor == null ? consoleAt(level, event.getPos()) : null;
        if (reactor == null && console == null) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player) {
            player.sendSystemMessage(use(level, event.getItemStack(), reactor, console), true);
        }
    }

    /** Le geste lui-meme : retenir le reacteur, ou lier le pupitre ; rend ce qu'il faut en dire. */
    public static Component use(Level level, ItemStack tool, BlockPos reactor, BlockPos console) {
        if (reactor != null) {
            CompoundTag data = tool.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            CompoundTag at = new CompoundTag();
            at.putInt("x", reactor.getX());
            at.putInt("y", reactor.getY());
            at.putInt("z", reactor.getZ());
            data.put(KEY, at);
            tool.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
            return Component.literal("Reacteur EPR retenu (" + reactor.toShortString()
                    + ") : clic droit sur le pupitre pour le lier.").withStyle(ChatFormatting.AQUA);
        }
        CompoundTag data = tool.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag at = data.getCompoundOrEmpty(KEY);
        if (at.isEmpty()) {
            return Component.literal("Clic droit d'abord sur le reacteur EPR, puis sur le pupitre.")
                    .withStyle(ChatFormatting.GOLD);
        }
        BlockPos saved = new BlockPos(at.getIntOr("x", 0), at.getIntOr("y", 0), at.getIntOr("z", 0));
        if (level.getBlockEntity(console) instanceof EprConsoleBlockEntity entity && entity.link(saved)) {
            return Component.literal("Pupitre lie au reacteur EPR (" + saved.toShortString() + ").")
                    .withStyle(ChatFormatting.GREEN);
        }
        return Component.literal("Liaison impossible : le reacteur retenu n'est plus la, ou a plus de "
                + EprConsoleBlockEntity.RANGE + " blocs du pupitre.").withStyle(ChatFormatting.RED);
    }
}
