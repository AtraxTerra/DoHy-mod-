package fr.atraxterra.dohy.client.yggdrasil;

import fr.atraxterra.dohy.palamod.yggdrasil.Crystal;
import fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilCrystalBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;

/**
 * Le cristal, cote client : ce que le serveur en a envoye ({@link Crystal.Sync}), quand, et si un
 * cristal est tout pres (le HUD montre alors sa jauge). Le cristal eveille seme quelques etincelles.
 */
public final class ClientCrystal {

    /** On voit la jauge a moins de 40 blocs d'un cristal. */
    private static final double NEAR = 40.0d;

    private static volatile Crystal.Sync sync = Crystal.Sync.NONE;
    private static volatile long receivedAt;
    private static volatile long nearUntil;
    /** Le bas des barres de boss de l'image en cours (le HUD du cristal se pose dessous). */
    static int bossBottom;

    private ClientCrystal() {
    }

    static void accept(Crystal.Sync next) {
        sync = next;
        receivedAt = System.currentTimeMillis();
    }

    public static Crystal.Sync sync() {
        return sync;
    }

    /** Les secondes avant la fin de la phase, depuis l'arrivee de l'etat. */
    static int remaining() {
        long elapsed = (System.currentTimeMillis() - receivedAt) / 1000L;
        return (int) Math.max(0L, sync.remaining() - elapsed);
    }

    /** Un cristal est-il tout pres ? */
    static boolean near() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level != null && minecraft.level.getGameTime() <= nearUntil;
    }

    /** A chaque tick d'un cristal, cote client : la jauge s'affiche, l'eveil etincelle. */
    static void tick(YggdrasilCrystalBlockEntity crystal) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || crystal.getLevel() != minecraft.level) {
            return;
        }
        BlockPos pos = crystal.getBlockPos();
        double distance = minecraft.player.distanceToSqr(pos.getX() + 0.5d, pos.getY() + 4.0d, pos.getZ() + 0.5d);
        if (distance <= NEAR * NEAR) {
            nearUntil = minecraft.level.getGameTime() + 10L;
        }
        int phase = sync.phase();
        long time = minecraft.level.getGameTime();
        if (distance > 64.0d * 64.0d || (phase != Crystal.ACTIVE && phase != Crystal.OVERCHARGE)
                || time % (phase == Crystal.OVERCHARGE ? 2L : 4L) != 0L) {
            return;
        }
        RandomSource random = minecraft.level.getRandom();
        double angle = random.nextDouble() * Math.PI * 2.0d;
        double radius = 1.0d + random.nextDouble() * 2.5d;
        double x = pos.getX() + 0.5d + Math.cos(angle) * radius;
        double y = pos.getY() + 2.0d + random.nextDouble() * 7.0d;
        double z = pos.getZ() + 0.5d + Math.sin(angle) * radius;
        minecraft.level.addParticle(phase == Crystal.OVERCHARGE ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.END_ROD,
                x, y, z, 0.0d, 0.02d + random.nextDouble() * 0.04d, 0.0d);
    }
}
