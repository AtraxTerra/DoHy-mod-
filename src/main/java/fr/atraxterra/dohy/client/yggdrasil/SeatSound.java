package fr.atraxterra.dohy.client.yggdrasil;

import fr.atraxterra.dohy.palamod.yggdrasil.PalaYggdrasil;
import fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilSeatBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * L'atelier en marche : le son du jar ({@code idle}, 18 s) en boucle, pose sur l'atelier, tant qu'un
 * joueur s'en sert et qu'on n'en est pas trop loin. L'ouverture ({@code open}) se joue une fois,
 * par le serveur, quand le joueur s'installe.
 */
final class SeatSound extends AbstractTickableSoundInstance {

    private static final double START = 12.0d;
    private static final double STOP = 18.0d;
    /** Plus appelee depuis ce delai (boucle perdue) : on la relance. */
    private static final long LOST_TICKS = 40L;

    private final YggdrasilSeatBlockEntity seat;
    private final long started;
    private long lastTick;

    private SeatSound(YggdrasilSeatBlockEntity seat, long now) {
        super(PalaYggdrasil.SEAT_IDLE.get(), SoundSource.BLOCKS, RandomSource.create());
        this.seat = seat;
        this.started = now;
        this.lastTick = now;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.45f;
        BlockPos pos = seat.getBlockPos();
        this.x = pos.getX() + 0.5d;
        this.y = pos.getY() + 1.0d;
        this.z = pos.getZ() + 0.5d;
    }

    @Override
    public void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        lastTick = minecraft.level == null ? lastTick : minecraft.level.getGameTime();
        if (seat.isRemoved() || !seat.inUse() || seat.getLevel() != minecraft.level
                || minecraft.player == null || minecraft.player.distanceToSqr(x, y, z) > STOP * STOP) {
            stop();
        }
    }

    /** A chaque tick de l'atelier, cote client : la boucle, s'il sert et qu'on est pres. */
    static void keepPlaying(YggdrasilSeatBlockEntity seat) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || seat.getLevel() != minecraft.level
                || !seat.inUse()) {
            return;
        }
        long now = minecraft.level.getGameTime();
        if (seat.loopSound instanceof SeatSound playing && !playing.isStopped()
                && (now - playing.lastTick < LOST_TICKS || now - playing.started < LOST_TICKS)) {
            return;
        }
        BlockPos pos = seat.getBlockPos();
        if (minecraft.player.distanceToSqr(pos.getX() + 0.5d, pos.getY() + 1.0d, pos.getZ() + 0.5d) > START * START) {
            return;
        }
        SeatSound sound = new SeatSound(seat, now);
        seat.loopSound = sound;
        minecraft.getSoundManager().play(sound);
    }
}
