package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.SpawnApi;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * L'ascenseur des grottes de la V13 ({@code MinerElevatorManager}) : la cage du spawn, a cote du
 * contremaitre. Qui y entre lit « Descente vers les Grottes de Fallendor... » ; une seconde plus tard,
 * il descend a sa derniere strate, derriere l'ecran de la descente ({@link Descent}). Une grotte pas
 * encore creusee l'est d'abord, comme par le contremaitre. Ressortir de la cage avant la seconde annule
 * le depart ; il faut en sortir pour repartir.
 */
@EventBusSubscriber
public final class Elevator {

    /** Le depart, une seconde apres l'entree (la V13 attend 1 000 ms). */
    private static final int DEPART = 20;

    private static final Map<UUID, Integer> INSIDE = new HashMap<>();
    private static final Set<UUID> GONE = new HashSet<>();
    private static MinecraftServer cached;
    private static BlockPos center;

    private Elevator() {
    }

    /** L'interieur de la cage : ses 3 x 3 cases, trois de haut. */
    public static AABB cage(BlockPos at) {
        return new AABB(at.getX() - 1, at.getY(), at.getZ() - 1, at.getX() + 2, at.getY() + 3, at.getZ() + 2);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 2 != 0) {
            return;
        }
        ServerLevel spawn = server.getLevel(DoHySpawn.DIMENSION);
        List<ServerPlayer> players = spawn == null ? List.of() : spawn.players();
        if (players.isEmpty()) {
            INSIDE.clear();
            GONE.clear();
            return;
        }
        if (cached != server) {
            // le village ou l'ancien dessin : un regard sur le disque, une fois par serveur
            cached = server;
            center = SpawnApi.elevator(server);
        }
        AABB cage = cage(center);
        int now = server.getTickCount();
        Set<UUID> inside = new HashSet<>();
        for (ServerPlayer player : players) {
            if (player.isSpectator() || !cage.contains(player.position())) {
                continue;
            }
            UUID id = player.getUUID();
            inside.add(id);
            if (GONE.contains(id)) {
                continue;
            }
            Integer since = INSIDE.putIfAbsent(id, now);
            if (since == null) {
                Fallendor.bar(player, "Descente vers les Grottes de Fallendor...", ChatFormatting.AQUA);
                spawn.playSound(null, player.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.7f,
                        0.8f);
            } else if (now - since >= DEPART) {
                GONE.add(id);
                depart(spawn, player);
            }
        }
        INSIDE.keySet().retainAll(inside);
        GONE.retainAll(inside);
    }

    /** La descente : vers la derniere strate, derriere l'ecran ; la grotte creusee d'abord s'il le faut. */
    private static void depart(ServerLevel spawn, ServerPlayer player) {
        spawn.playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.8f, 0.6f);
        if (!Fallendor.ready(player) || Descent.descending(player)) {
            Fallendor.enterLast(player);
            return;
        }
        FallendorData data = Fallendor.data(player);
        Stratum target = Stratum.of(Math.min(data.last(), data.unlocked()));
        Descent.start(player, Stratum.PLAINE.color(), target.color(), () -> Fallendor.enterLast(player));
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        INSIDE.clear();
        GONE.clear();
        cached = null;
        center = null;
    }
}
