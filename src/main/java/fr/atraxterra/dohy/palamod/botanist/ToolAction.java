package fr.atraxterra.dohy.palamod.botanist;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * Le dernier geste d'un outil du botaniste ({@code animate} de JobsReborn) : l'animation que son
 * modele 3D joue, et quand elle a commence (le temps de jeu du serveur). L'arrosoir verse
 * ({@code action}) ou se remplit ({@code fill}), la guitare joue ({@code action}), le filet attrape
 * ({@code grab}).
 *
 * <p>Porte par l'objet et envoye avec lui, il ne se sauvegarde pas : la main du joueur et celles que
 * voient les autres le jouent toutes, sans paquet de plus.
 */
public record ToolAction(String clip, long tick) {

    public static final String ACTION = "action";
    public static final String FILL = "fill";
    public static final String GRAB = "grab";

    public static final StreamCodec<ByteBuf, ToolAction> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ToolAction::clip,
            ByteBufCodecs.VAR_LONG, ToolAction::tick,
            ToolAction::new);

    /** L'outil joue {@code clip} a partir de maintenant. */
    public static void play(ItemStack stack, String clip, ServerLevel level) {
        if (!stack.isEmpty()) {
            stack.set(PalaBotanist.TOOL_ACTION.get(), new ToolAction(clip, level.getGameTime()));
        }
    }
}
