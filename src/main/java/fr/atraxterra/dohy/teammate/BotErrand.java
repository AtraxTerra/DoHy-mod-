package fr.atraxterra.dohy.teammate;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Une course hors de son ordre : des haltes, une a une (un coffre ou se servir, une boite a golem,
 * son proprietaire a rejoindre). Le combat et le repas passent avant ; un nouvel ordre, un KO ou
 * un changement de dimension l'annulent. Une course finie, il reprend son ordre (son poste, sa
 * recolte) la ou il l'avait laisse.
 */
abstract class BotErrand {

    /** Il reste une demi-seconde devant le coffre ouvert : on le voit se servir. */
    static final int LINGER = 10;
    /** A portee de main d'un bloc (le centre du bloc, depuis ses pieds). */
    static final double REACH = 3.5d;

    enum Reach {
        WALKING, ARRIVED, STUCK
    }

    protected final BotPlayer bot;
    protected final ServerLevel level;
    private final int limit;
    private int age;

    BotErrand(BotPlayer bot, ServerLevel level, int limit) {
        this.bot = bot;
        this.level = level;
        this.limit = limit;
    }

    ServerLevel level() {
        return level;
    }

    /** La course tient-elle encore ? Par defaut, tant qu'il est dans la dimension ou elle a commence. */
    boolean valid() {
        return bot.level() == level;
    }

    /** Un tick de course ; faux quand elle est finie (ou trop longue : il abandonne). */
    final boolean step(BotBrain brain) {
        if (++age > limit) {
            cancel(brain);
            return false;
        }
        return tick(brain);
    }

    /** Un tick ; faux quand c'est fini. */
    protected abstract boolean tick(BotBrain brain);

    /** Ce qu'il fait, en une phrase (« tu fais quoi ? ») ; null : rien a en dire. */
    Component doing() {
        return null;
    }

    /** La course s'arrete avant la fin (KO, nouvel ordre, trop longue) : le couvercle retombe. */
    void cancel(BotBrain brain) {
        BotChests.close(bot);
    }

    /**
     * Vers un bloc : ARRIVED a portee de main (il le regarde), STUCK sans chemin (trois essais). A
     * plus de 48 blocs (il vient de rejoindre son proprietaire au loin), il y revient d'un coup,
     * comme a son poste.
     */
    protected Reach approach(BotBrain brain, BlockPos pos) {
        return approach(brain, pos, REACH);
    }

    /** Vers un bloc, jusqu'a cette distance (un lit se prend de plus pres). */
    protected Reach approach(BotBrain brain, BlockPos pos, double reach) {
        Vec3 middle = Vec3.atCenterOf(pos);
        BotNavigator nav = brain.nav();
        if (bot.level() != level || bot.distanceToSqr(middle) > 48.0d * 48.0d) {
            brain.teleportNear(level, pos);
            return Reach.WALKING;
        }
        if (bot.distanceToSqr(middle) > reach * reach) {
            nav.moveTo(middle, 2.0d, false);
            if (nav.failures() >= 3) {
                nav.forgetFailures();
                nav.stop();
                return Reach.STUCK;
            }
            return Reach.WALKING;
        }
        nav.stop();
        bot.lookAt(EntityAnchorArgument.Anchor.EYES, middle);
        return Reach.ARRIVED;
    }
}
