package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.SpawnApi;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;

/** Temporaire : le releve du terrain autour de la place du village (2026-12-09). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int X1 = 0;
    private static final int X2 = 168;
    private static final int Z1 = -36;
    private static final int Z2 = 132;

    private ShotSamples() {
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> {
                try {
                    action.accept(server.getPlayerList().getPlayers().get(0));
                } catch (Throwable t) {
                    LOG.error("dohy-shots: ECHEC serveur " + name, t);
                }
            });
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static void look(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        command(player, String.format(Locale.ROOT, "execute in dohy:spawn run tp @a %.2f %.2f %.2f %.1f %.1f", x, y,
                z, yaw, pitch));
    }

    private static ShotHarness.Shot view(String name, int extra, double x, double y, double z, float yaw,
                                         float pitch) {
        return server(name, extra, player -> look(player, x, y, z, yaw, pitch));
    }

    private static String b36(int value) {
        String s = Integer.toString(Math.max(0, Math.min(1295, value)), 36);
        return s.length() == 1 ? "0" + s : s;
    }

    /**
     * Le releve : pour chaque colonne, le sol sans feuillage (hauteur et bloc), et si un feuillage le
     * couvre. Une ligne de journal par z ; la palette des blocs a part.
     */
    private static void survey(ServerPlayer player) {
        ServerLevel spawn = player.level().getServer().getLevel(DoHySpawn.DIMENSION);
        for (int cx = X1 >> 4; cx <= X2 >> 4; cx++) {
            for (int cz = Z1 >> 4; cz <= Z2 >> 4; cz++) {
                spawn.getChunk(cx, cz);
            }
        }
        Map<String, Integer> palette = new HashMap<>();
        StringBuilder row = new StringBuilder();
        for (int z = Z1; z <= Z2; z++) {
            row.setLength(0);
            for (int x = X1; x <= X2; x++) {
                int top = spawn.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                int leaves = spawn.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                if (top < 100) {
                    row.append("-----");
                    continue;
                }
                BlockState state = spawn.getBlockState(new BlockPos(x, top, z));
                String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
                Integer index = palette.get(id);
                if (index == null) {
                    index = palette.size();
                    palette.put(id, index);
                    LOG.info("dohy-releve: P {} {}", index, id);
                }
                row.append(b36(top - 100)).append(b36(index)).append(leaves > top ? 't' : '.');
            }
            LOG.info("dohy-releve: R {} {}", z, row);
        }
        LOG.info("dohy-releve: fin {} blocs", palette.size());
    }

    static void register() {
        ShotHarness.SHOTS.add(server("v00_depart", 40, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule advance_time false");
            player.setGameMode(GameType.CREATIVE);
            SpawnApi.enter(player);
            ShotHarness.until = () -> !SpawnApi.building() && Minecraft.getInstance().level != null
                    && Minecraft.getInstance().level.dimension() == DoHySpawn.DIMENSION;
        }));
        ShotHarness.SHOTS.add(server("v01_releve", 200, player -> {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            look(player, 84.5, 206.0, 66.5, 180.0f, 4.0f);
            survey(player);
        }));
        ShotHarness.SHOTS.add(view("v02_dessus", 200, 84.5, 330.0, 48.5, 180.0f, 90.0f));
        ShotHarness.SHOTS.add(view("v03_dessus_bas", 160, 84.5, 285.0, 48.5, 180.0f, 90.0f));
        ShotHarness.SHOTS.add(view("v04_du_sud", 120, 84.5, 262.0, 126.5, 180.0f, 38.0f));
        ShotHarness.SHOTS.add(view("v05_du_nord", 120, 84.5, 262.0, -30.5, 0.0f, 38.0f));
        ShotHarness.SHOTS.add(view("v06_de_l_est", 120, 162.5, 262.0, 48.5, 90.0f, 38.0f));
        ShotHarness.SHOTS.add(view("v07_de_l_ouest", 120, 6.5, 262.0, 48.5, -90.0f, 38.0f));
        ShotHarness.SHOTS.add(view("v08_arrivee", 60, 84.5, 206.0, 66.5, 180.0f, 4.0f));
        ShotHarness.SHOTS.add(view("v09_place_ne", 80, 120.5, 230.0, 12.5, 135.0f, 24.0f));
        ShotHarness.SHOTS.add(view("v10_place_so", 80, 48.5, 230.0, 84.5, -45.0f, 24.0f));
    }
}
