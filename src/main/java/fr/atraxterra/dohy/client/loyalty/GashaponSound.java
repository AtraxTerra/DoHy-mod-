package fr.atraxterra.dohy.client.loyalty;

import fr.atraxterra.dohy.palamod.loyalty.GashaponBlockEntity;
import fr.atraxterra.dohy.palamod.loyalty.PalaLoyalty;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * La musique d'attente du Gashapon ({@code TileEntityBlockGashapon.updateIdleSound}) : une boucle au
 * volume de 0,4, posee sur la machine, qui joue tant qu'elle est la et qu'on n'en est pas trop loin.
 * Elle continue pendant un tour : le son de l'ouverture se joue par-dessus, comme dans le jar.
 */
final class GashaponSound extends AbstractTickableSoundInstance {

    /** On l'entend jusqu'a 16 blocs : on la lance a cette distance, on la coupe un peu plus loin. */
    private static final double START = 16.0d;
    private static final double STOP = 24.0d;
    /**
     * Le moteur du son appelle {@link #tick()} tant que la boucle joue. S'il ne l'a plus appelee
     * depuis ce delai (boucle perdue : trop de sons a la fois, changement de monde), on la relance.
     */
    private static final long LOST_TICKS = 40L;

    private final GashaponBlockEntity gashapon;
    private final long started;
    private long lastTick;

    private GashaponSound(GashaponBlockEntity gashapon, long now) {
        super(PalaLoyalty.GASHAPON_IDLE.get(), SoundSource.BLOCKS, RandomSource.create());
        this.gashapon = gashapon;
        this.started = now;
        this.lastTick = now;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.4f;
        BlockPos pos = gashapon.getBlockPos();
        this.x = pos.getX() + 0.5d;
        this.y = pos.getY() + 1.0d;
        this.z = pos.getZ() + 0.5d;
    }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        lastTick = minecraft.level == null ? lastTick : minecraft.level.getGameTime();
        if (gashapon.isRemoved() || gashapon.getLevel() != minecraft.level || distance(minecraft) > STOP * STOP) {
            stop();
        }
    }

    private double distance(Minecraft minecraft) {
        return minecraft.player == null ? Double.MAX_VALUE : minecraft.player.distanceToSqr(x, y, z);
    }

    /** A chaque tick du Gashapon, cote client : lance la boucle si elle ne joue pas et qu'on est pres. */
    static void keepPlaying(GashaponBlockEntity gashapon) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || gashapon.getLevel() != minecraft.level) {
            return;
        }
        long now = minecraft.level.getGameTime();
        if (gashapon.idleSound instanceof GashaponSound playing && !playing.isStopped()
                && (now - playing.lastTick < LOST_TICKS || now - playing.started < LOST_TICKS)) {
            return;
        }
        BlockPos pos = gashapon.getBlockPos();
        if (minecraft.player.distanceToSqr(pos.getX() + 0.5d, pos.getY() + 1.0d, pos.getZ() + 0.5d) > START * START) {
            return;
        }
        GashaponSound sound = new GashaponSound(gashapon, now);
        gashapon.idleSound = sound;
        minecraft.getSoundManager().play(sound);
    }
}
