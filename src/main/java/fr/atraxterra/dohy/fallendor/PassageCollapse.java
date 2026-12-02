package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.DoHy;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Le mur de fin qui s'effondre ({@code MinerPassageManager} de la V13) : frappe par une pioche des
 * dieux assez forte, il ne tombe pas d'un coup. Il gronde 24 ticks (la charge : un raclement de pierre
 * toutes les 4 ticks, de plus en plus fort et aigu, des fissures a la couleur de la strate suivante),
 * puis il cede dans un fracas (explosion, golem de fer, enclume, ses eclats) et la strate suivante
 * s'ouvre ; 10 ticks plus tard le gain d'un niveau, 10 de plus l'orbe d'experience. Le client du mineur
 * recoit la frappe ({@link Strike}) pour ses effets : fissures, tremblement, eclats, « STRATE
 * DEBLOQUEE ».
 */
@EventBusSubscriber
public final class PassageCollapse {

    /** La charge de la V13 ({@code MinerCollapseView.CHARGE}), en ticks. */
    public static final int CHARGE = 24;
    private static final int LEVEL_UP = 34;
    private static final int END = 44;

    private static final List<Collapse> COLLAPSES = new ArrayList<>();

    private PassageCollapse() {
    }

    private static final class Collapse {
        final UUID player;
        final int stratum;
        final BlockPos strike;
        final long start;
        boolean burst;
        boolean levelUp;

        Collapse(UUID player, int stratum, BlockPos strike, long start) {
            this.player = player;
            this.stratum = stratum;
            this.strike = strike;
            this.start = start;
        }
    }

    /**
     * La frappe, pour le client : ou le coup est tombe, le mur (ses deux coins), la couleur et le nom de
     * la strate qui s'ouvre.
     */
    public record Strike(BlockPos at, BlockPos from, BlockPos to, int color, String name)
            implements CustomPacketPayload {
        public static final Type<Strike> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
                "fallendor_collapse"));
        public static final StreamCodec<ByteBuf, Strike> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Strike::at, BlockPos.STREAM_CODEC, Strike::from, BlockPos.STREAM_CODEC,
                Strike::to, ByteBufCodecs.INT, Strike::color, ByteBufCodecs.STRING_UTF8, Strike::name, Strike::new);

        @Override
        public Type<Strike> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void onRegister(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Strike.TYPE, Strike.STREAM_CODEC);
    }

    /** Le coin du bas a l'ouest et celui du haut a l'est du mur de fin de la strate {@code k}. */
    static BlockPos[] wall(CaveShape shape, int k) {
        int z = shape.wallZ(k);
        int floor = shape.tunnelFloor(k, z);
        return new BlockPos[] {new BlockPos(shape.cx - CaveShape.TUNNEL, floor, z),
                new BlockPos(shape.cx + CaveShape.TUNNEL, floor + CaveShape.TUNNEL_HEIGHT - 1, z)};
    }

    /** Vrai si le mur de la strate {@code k} de ce joueur est deja en train de ceder. */
    static boolean collapsing(ServerPlayer player, int k) {
        for (Collapse collapse : COLLAPSES) {
            if (collapse.player.equals(player.getUUID()) && collapse.stratum == k) {
                return true;
            }
        }
        return false;
    }

    /** Le mur de la strate {@code k}, frappe en {@code at} : il se met a gronder. */
    static void strike(ServerLevel level, ServerPlayer player, int k, BlockPos at) {
        CaveShape shape = Fallendor.shape(player);
        if (shape == null || k < 0 || k >= Stratum.COUNT - 1 || collapsing(player, k)) {
            return;
        }
        COLLAPSES.add(new Collapse(player.getUUID(), k, at.immutable(), level.getGameTime()));
        play(level, at, SoundEvents.ANVIL_LAND, 0.5f, 1.0f);
        play(level, at, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.6f, 0.45f);
        play(level, at, SoundEvents.ENDER_DRAGON_GROWL, 0.7f, 0.5f);
        BlockPos[] wall = wall(shape, k);
        Stratum next = Stratum.of(k + 1);
        PacketDistributor.sendToPlayer(player, new Strike(at.immutable(), wall[0], wall[1], next.color() & 0xFFFFFF,
                next.title()));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (COLLAPSES.isEmpty()) {
            return;
        }
        ServerLevel level = event.getServer().getLevel(Fallendor.DIMENSION);
        if (level == null) {
            COLLAPSES.clear();
            return;
        }
        Iterator<Collapse> iterator = COLLAPSES.iterator();
        while (iterator.hasNext()) {
            Collapse collapse = iterator.next();
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(collapse.player);
            long t = level.getGameTime() - collapse.start;
            if (player == null || !Fallendor.inFallendor(player)) {
                // parti avant que le mur ne cede : il reste debout, un autre coup le refera gronder
                if (!collapse.burst) {
                    iterator.remove();
                    continue;
                }
            }
            if (t < CHARGE) {
                if (t % 4 == 0) {
                    play(level, collapse.strike, SoundEvents.STONE_BREAK, 0.6f + 0.06f * t, 0.4f + 0.015f * t);
                    cracks(level, collapse, t);
                }
                continue;
            }
            if (!collapse.burst) {
                collapse.burst = true;
                burst(level, collapse);
                if (player != null) {
                    Fallendor.openWall(level, player, collapse.stratum);
                }
            }
            if (t >= LEVEL_UP && !collapse.levelUp) {
                collapse.levelUp = true;
                play(level, collapse.strike, SoundEvents.PLAYER_LEVELUP, 0.75f, 1.0f);
            }
            if (t >= END) {
                play(level, collapse.strike, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.0f);
                iterator.remove();
            }
        }
    }

    /** Les fissures de la charge : des eclats de la couleur de la strate suivante sur la face du mur. */
    private static void cracks(ServerLevel level, Collapse collapse, long t) {
        CaveShape shape = CaveShape.of(CaveShape.slotOf(collapse.strike.getX()));
        BlockPos[] wall = wall(shape, collapse.stratum);
        int color = Stratum.of(collapse.stratum + 1).color() & 0xFFFFFF;
        RandomSource random = level.getRandom();
        int count = 4 + (int) t;
        for (int index = 0; index < count; index++) {
            double x = wall[0].getX() + random.nextDouble() * (wall[1].getX() - wall[0].getX() + 1);
            double y = wall[0].getY() + random.nextDouble() * (wall[1].getY() - wall[0].getY() + 1);
            level.sendParticles(new DustParticleOptions(color, 1.6f), x, y, wall[0].getZ() - 0.05d, 1, 0.0d, 0.0d,
                    0.0d, 0.0d);
        }
        // et des etincelles, de plus en plus nombreuses : la roche se fend
        for (int index = 0; index < 1 + t / 6; index++) {
            double x = wall[0].getX() + random.nextDouble() * (wall[1].getX() - wall[0].getX() + 1);
            double y = wall[0].getY() + random.nextDouble() * (wall[1].getY() - wall[0].getY() + 1);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, wall[0].getZ() - 0.1d, 3, 0.1d, 0.1d, 0.0d, 0.2d);
        }
    }

    /** Le mur cede : ses eclats, la poussiere, et le fracas de la V13. */
    private static void burst(ServerLevel level, Collapse collapse) {
        CaveShape shape = CaveShape.of(CaveShape.slotOf(collapse.strike.getX()));
        BlockPos[] wall = wall(shape, collapse.stratum);
        BlockParticleOption rock = new BlockParticleOption(ParticleTypes.BLOCK,
                DoHyFallendor.WALL.get().defaultBlockState());
        for (int x = wall[0].getX(); x <= wall[1].getX(); x++) {
            for (int y = wall[0].getY(); y <= wall[1].getY(); y++) {
                level.sendParticles(rock, x + 0.5d, y + 0.5d, wall[0].getZ() + 0.5d, 12, 0.4d, 0.4d, 0.4d, 0.25d);
            }
        }
        double cx = (wall[0].getX() + wall[1].getX() + 1) / 2.0d;
        double cy = (wall[0].getY() + wall[1].getY() + 1) / 2.0d;
        level.sendParticles(ParticleTypes.EXPLOSION, cx, cy, wall[0].getZ() + 0.5d, 3, 1.2d, 1.2d, 0.3d, 0.0d);
        level.sendParticles(ParticleTypes.POOF, cx, cy, wall[0].getZ() - 0.5d, 40, 1.5d, 1.5d, 0.6d, 0.05d);
        play(level, collapse.strike, SoundEvents.GENERIC_EXPLODE.value(), 3.0f, 0.5f);
        play(level, collapse.strike, SoundEvents.IRON_GOLEM_DEATH, 1.4f, 0.55f);
        play(level, collapse.strike, SoundEvents.ANVIL_LAND, 1.2f, 0.3f);
    }

    private static void play(ServerLevel level, BlockPos at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.getX() + 0.5d, at.getY() + 0.5d, at.getZ() + 0.5d, sound, SoundSource.BLOCKS, volume,
                pitch);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        COLLAPSES.clear();
    }
}
