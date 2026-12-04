package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import fr.atraxterra.dohy.util.Plural;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * « Eclaire le coin » : des torches la ou il fait sombre, autour de son proprietaire (douze blocs),
 * pour que les monstres n'y apparaissent plus. Une torche eclaire assez a six pas (en comptant
 * comme un joueur, bloc par bloc) : il en pose ou il n'y en a pas deja une, au sol, du plus proche au
 * plus loin, avec les torches de son sac (vingt-quatre au plus), et jamais dans le claim d'un autre.
 */
final class BotLight extends BotErrand {

    private static final int RADIUS = 12;
    private static final int MAX = 24;
    /** Assez sombre pour une torche : moins de huit de lumiere des blocs. */
    private static final int DARK = 8;

    private final List<BlockPos> spots;
    private int index;
    private int placed;
    private int pause;

    private BotLight(BotPlayer bot, ServerLevel level, List<BlockPos> spots) {
        super(bot, level, 2400);
        this.spots = spots;
    }

    /** Les endroits a eclairer autour de ce point : la course, ou null (il dit pourquoi). */
    static BotLight plan(BotBrain brain, BotPlayer bot, ServerLevel level, BlockPos center) {
        int torches = BotGear.count(bot, Items.TORCH);
        if (torches <= 0) {
            brain.say("Je n'ai pas de torches. Donne-m'en, ou dis-moi : fabrique des torches.", true);
            return null;
        }
        List<BlockPos> dark = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -3, -RADIUS),
                center.offset(RADIUS, 3, RADIUS))) {
            if (spot(bot, level, pos)) {
                dark.add(pos.immutable());
            }
        }
        dark.sort((a, b) -> Double.compare(a.distSqr(center), b.distSqr(center)));
        List<BlockPos> chosen = new ArrayList<>();
        for (BlockPos pos : dark) {
            if (chosen.size() >= Math.min(torches, MAX)) {
                break;
            }
            boolean lit = false;
            for (BlockPos torch : chosen) {
                if (torch.distManhattan(pos) <= 14 - DARK) {
                    lit = true;
                    break;
                }
            }
            if (!lit) {
                chosen.add(pos);
            }
        }
        if (chosen.isEmpty()) {
            brain.say("C'est deja bien eclaire par ici.", true);
            return null;
        }
        // du plus proche au suivant le plus proche : un tour, pas des allers-retours
        List<BlockPos> path = new ArrayList<>();
        BlockPos at = bot.blockPosition();
        while (!chosen.isEmpty()) {
            BlockPos next = chosen.getFirst();
            for (BlockPos pos : chosen) {
                if (pos.distSqr(at) < next.distSqr(at)) {
                    next = pos;
                }
            }
            chosen.remove(next);
            path.add(next);
            at = next;
        }
        brain.say("J'eclaire le coin : " + Plural.of(path.size(), "torche") + ".", true);
        return new BotLight(bot, level, path);
    }

    /** Un sol ou une torche tient, sombre, libre, dans son coin. */
    private static boolean spot(BotPlayer bot, ServerLevel level, BlockPos pos) {
        BlockState here = level.getBlockState(pos);
        return here.isAir() && level.getBrightness(LightLayer.BLOCK, pos) < DARK
                && Blocks.TORCH.defaultBlockState().canSurvive(level, pos)
                && level.getFluidState(pos.below()).isEmpty() && ClaimProtection.allows(bot, level, pos);
    }

    @Override
    Component doing() {
        return Component.literal("J'eclaire le coin (" + placed + " torches posees).");
    }

    @Override
    protected boolean tick(BotBrain brain) {
        if (pause > 0) {
            pause--;
            return true;
        }
        if (index >= spots.size() || BotGear.count(bot, Items.TORCH) <= 0) {
            brain.say(placed > 0 ? "Voila, " + Plural.of(placed, "torche posee", "torches posees") + "."
                    : "Je n'ai rien pu poser.", true);
            return false;
        }
        BlockPos spot = spots.get(index);
        Reach reach = approach(brain, spot, 4.0d);
        if (reach == Reach.WALKING) {
            return true;
        }
        index++;
        if (reach == Reach.ARRIVED && spot(bot, level, spot)) {
            level.setBlock(spot, Blocks.TORCH.defaultBlockState(), 3);
            BotGear.remove(bot, Items.TORCH, 1);
            level.playSound(null, spot, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0f, 1.0f);
            bot.swing(InteractionHand.MAIN_HAND, true);
            placed++;
            pause = 4;
        }
        return true;
    }
}
