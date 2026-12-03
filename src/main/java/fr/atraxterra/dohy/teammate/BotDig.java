package fr.atraxterra.dohy.teammate;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Casser un bloc comme un joueur : le meilleur outil du sac en main (la plus grande vitesse de
 * casse, comme les mods d'outil automatique), le temps qu'il faut (les fissures se voient), puis
 * la casse du joueur (les claims, les metiers, l'usure de l'outil et les objets la voient).
 */
final class BotDig {

    enum Result {
        WORKING, DONE, FAILED
    }

    private BlockPos pos;
    private float progress;
    private int ticks;

    void reset() {
        pos = null;
        progress = 0.0f;
        ticks = 0;
    }

    /** Un tick de casse de ce bloc (un autre bloc qu'au tick d'avant : on recommence). */
    Result tick(BotPlayer bot, ServerLevel level, BlockPos target) {
        BlockState state = level.getBlockState(target);
        if (state.isAir()) {
            clear(bot, level);
            return Result.DONE;
        }
        if (!target.equals(pos)) {
            clear(bot, level);
            pos = target.immutable();
            if (!BotGear.toolFor(bot, state)) {
                // il faudrait un outil qui le recolte (une pioche pour un minerai) : il n'en a pas
                reset();
                return Result.FAILED;
            }
        }
        if (ticks % 10 == 9) {
            // un combat a pu lui remettre son arme en main : l'outil revient
            BotGear.toolFor(bot, state);
        }
        float speed = state.getDestroyProgress(bot, level, target);
        if (speed <= 0.0f) {
            clear(bot, level);
            return Result.FAILED;
        }
        bot.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(target));
        progress += speed;
        if (ticks++ % 4 == 0) {
            bot.swing(InteractionHand.MAIN_HAND, true);
        }
        if (progress < 1.0f) {
            level.destroyBlockProgress(bot.getId(), target, Math.min(9, (int) (progress * 10.0f)));
            return Result.WORKING;
        }
        clear(bot, level);
        return bot.gameMode.destroyBlock(target) ? Result.DONE : Result.FAILED;
    }

    private void clear(BotPlayer bot, ServerLevel level) {
        if (pos != null) {
            level.destroyBlockProgress(bot.getId(), pos, -1);
        }
        reset();
    }
}
