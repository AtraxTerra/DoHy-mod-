package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * Se coucher : son proprietaire dort pres de lui, il va au lit libre le plus proche et s'y
 * couche, comme un joueur (le lit le compte comme occupe). Il se leve avec lui. Pas de lit libre :
 * il reste debout, et la nuit passe quand meme (il ne compte pas parmi ceux qui doivent dormir).
 */
final class BotBed extends BotErrand {

    /** Le rayon ou il cherche un lit, autour de lui. */
    static final int RADIUS = 16;
    static final int HEIGHT = 4;
    /** Un lit se prend a trois blocs au plus (la regle du jeu) : il s'en approche a deux. */
    private static final double BEDSIDE = 2.0d;

    private final BlockPos bed;

    private BotBed(BotPlayer bot, ServerLevel level, BlockPos bed) {
        super(bot, level, 600);
        this.bed = bed;
    }

    /** Le lit libre le plus proche (sa tete), ou null. Les lits n'ont pas d'entite : on regarde les blocs. */
    static BotBed plan(BotPlayer bot, ServerLevel level) {
        BlockPos center = bot.blockPosition();
        BlockPos best = null;
        double nearest = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -HEIGHT, -RADIUS),
                center.offset(RADIUS, HEIGHT, RADIUS))) {
            if (!level.isLoaded(pos) || !level.getBlockState(pos).is(BlockTags.BEDS) || !free(level, pos)) {
                continue;
            }
            double distance = pos.distSqr(center);
            if (distance < nearest && ClaimProtection.allows(bot, level, pos)) {
                nearest = distance;
                best = pos.immutable();
            }
        }
        return best == null ? null : new BotBed(bot, level, best);
    }

    /** La tete d'un lit, que personne n'occupe. */
    private static boolean free(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD
                && !state.getValue(BedBlock.OCCUPIED);
    }

    @Override
    Component doing() {
        return Component.literal("Je vais me coucher, comme toi.");
    }

    @Override
    protected boolean tick(BotBrain brain) {
        if (!free(level, bed)) {
            return false;
        }
        Reach reach = approach(brain, bed, BEDSIDE);
        if (reach == Reach.WALKING) {
            return true;
        }
        if (reach == Reach.ARRIVED && bot.startSleepInBed(bed).right().isPresent()) {
            brain.say("Bonne nuit !", false);
        }
        return false;
    }
}
