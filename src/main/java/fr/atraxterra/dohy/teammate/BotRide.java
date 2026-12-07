package fr.atraxterra.dohy.teammate;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Monter dans un bateau, un radeau ou un wagonnet : il y va (a la nage s'il le faut) et s'assied.
 * Avec son proprietaire deja a bord (« monte avec moi », ou de lui-meme quand il le suit), il prend
 * la place de derriere : la barre reste a son proprietaire, et il descend quand il descend.
 */
final class BotRide extends BotErrand {

    private final Entity vehicle;
    /** Il monte pour voyager avec son proprietaire (il descendra avec lui). */
    private final boolean together;
    /** Les essais pour s'asseoir : qui vient de descendre attend trois secondes avant de remonter. */
    private int tries;

    BotRide(BotPlayer bot, ServerLevel level, Entity vehicle, boolean together) {
        super(bot, level, 600);
        this.vehicle = vehicle;
        this.together = together;
    }

    @Override
    boolean valid() {
        return super.valid() && vehicle.isAlive() && vehicle.level() == level;
    }

    @Override
    Component doing() {
        return Component.literal("Je monte dans " + BotPoint.name(vehicle) + ".");
    }

    @Override
    protected boolean tick(BotBrain brain) {
        if (bot.getVehicle() == vehicle) {
            return false;
        }
        if (!BotPoint.free(vehicle)) {
            brain.say("Il n'y a plus de place pour moi dans " + BotPoint.name(vehicle) + ".", true);
            return false;
        }
        Vec3 at = vehicle.position();
        double distance = bot.distanceToSqr(at);
        if (distance > 24.0d * 24.0d) {
            // il s'eloigne (on rame deja) : il le rejoindra autrement
            return false;
        }
        BotNavigator nav = brain.nav();
        if (distance > 2.2d * 2.2d) {
            nav.moveTo(at, 1.2d, false);
            if (nav.failures() >= 3) {
                nav.forgetFailures();
                nav.stop();
                brain.say("Je n'arrive pas jusqu'" + BotPoint.name(vehicle).replaceFirst("^le ", "au ") + ".", true);
                return false;
            }
            return true;
        }
        nav.stop();
        if (bot.isPassenger()) {
            bot.stopRiding();
        }
        if (bot.startRiding(vehicle)) {
            brain.boarded(together);
            if (!together) {
                brain.say(brain.talk().pick("board", "Je suis installe.", "Bien assis !", "Je suis a bord."), true);
            }
            return false;
        }
        if (++tries < 80) {
            // il vient de descendre d'un vehicule : le jeu le fait attendre un peu
            return true;
        }
        brain.say("Je n'arrive pas a monter dans " + BotPoint.name(vehicle) + ".", true);
        return false;
    }
}
