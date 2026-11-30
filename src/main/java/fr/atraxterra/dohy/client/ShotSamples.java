package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.SpawnApi;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;

/** Temporaire : le spawn du village (Gendry's Tavern), vu sous tous les angles. */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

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

    /** Ce que le journal doit dire : le sol et les blocs de quelques reperes de la place. */
    private static void survey(ServerPlayer player) {
        ServerLevel spawn = player.level().getServer().getLevel(DoHySpawn.DIMENSION);
        int[][] points = {{84, 66}, {84, 46}, {84, 27}, {58, 68}, {110, 68}, {66, 42}, {100, 47}, {66, 56},
                {61, 70}, {84, 100}, {84, 130}, {0, 0}, {-30, -10}, {54, 8}, {120, 40}, {60, 24}, {112, 26},
                {56, 46}};
        for (int[] point : points) {
            int top = spawn.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, point[0], point[1]) - 1;
            BlockPos pos = new BlockPos(point[0], top, point[1]);
            LOG.info("dohy-shots: sol en {} {} : y {} = {} ; au-dessus {}", point[0], point[1], top,
                    spawn.getBlockState(pos), spawn.getBlockState(pos.above()));
        }
        for (int y = 204; y <= 212; y++) {
            LOG.info("dohy-shots: colonne arrivee y {} = {}", y, spawn.getBlockState(new BlockPos(84, y, 66)));
        }
        LOG.info("dohy-shots: joueur en {} {} {}", player.getX(), player.getY(), player.getZ());
    }

    static void register() {
        ShotHarness.SHOTS.add(server("v00_depart", 40, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            player.setGameMode(GameType.CREATIVE);
            SpawnApi.enter(player);
            ShotHarness.until = () -> !SpawnApi.building() && Minecraft.getInstance().level != null
                    && Minecraft.getInstance().level.dimension() == DoHySpawn.DIMENSION;
        }));
        ShotHarness.SHOTS.add(server("v01_arrivee", 160, player -> {
            survey(player);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            look(player, 84.5, 206.0, 66.5, 180.0f, 4.0f);
        }));
        ShotHarness.SHOTS.add(view("v02_place_haut", 120, 84.5, 246.0, 112.5, 180.0f, 34.0f));
        ShotHarness.SHOTS.add(view("v03_vue_ouest", 120, 18.5, 238.0, 46.5, -90.0f, 26.0f));
        ShotHarness.SHOTS.add(view("v04_halle", 60, 84.5, 206.2, 38.5, 180.0f, 6.0f));
        ShotHarness.SHOTS.add(view("v05_box", 40, 84.5, 206.2, 27.5, 90.0f, 6.0f));
        ShotHarness.SHOTS.add(view("v06_tableaux", 40, 84.5, 206.2, 31.5, 180.0f, -4.0f));
        ShotHarness.SHOTS.add(view("v07_etals_ouest", 40, 73.5, 206.6, 68.5, 90.0f, 6.0f));
        ShotHarness.SHOTS.add(view("v08_etals_est", 40, 95.5, 206.6, 68.5, -90.0f, 6.0f));
        ShotHarness.SHOTS.add(view("v09_autel", 40, 79.5, 206.6, 42.5, 90.0f, 8.0f));
        ShotHarness.SHOTS.add(view("v10_fonderie", 40, 79.5, 206.6, 56.5, 90.0f, 8.0f));
        ShotHarness.SHOTS.add(view("v11_cristal", 40, 87.5, 206.6, 47.5, -90.0f, -6.0f));
        ShotHarness.SHOTS.add(view("v12_receleur", 40, 60.6, 199.0, 70.5, -90.0f, 4.0f));
        ShotHarness.SHOTS.add(view("v13_ponton", 60, 84.5, 206.2, 79.5, 0.0f, 4.0f));
        ShotHarness.SHOTS.add(view("v14_carte", 120, 84.5, 224.0, 126.5, 0.0f, 38.0f));
        ShotHarness.SHOTS.add(view("v15_taverne", 60, 62.5, 207.5, 30.5, 155.0f, 0.0f));
        ShotHarness.SHOTS.add(view("v16_ile_loin", 240, 170.5, 236.0, 170.5, 135.0f, 14.0f));
        ShotHarness.SHOTS.add(view("v17_dessous", 200, 20.5, 120.0, 190.5, 180.0f, -22.0f));
        ShotHarness.SHOTS.add(view("v18_sortie_est", 60, 104.5, 206.6, 26.5, -90.0f, 4.0f));
        ShotHarness.SHOTS.add(view("v19_sortie_ouest", 60, 62.5, 206.6, 46.5, 90.0f, 10.0f));
        ShotHarness.SHOTS.add(view("v20_escalier_est", 60, 108.5, 207.6, 26.5, -90.0f, -12.0f));
        ShotHarness.SHOTS.add(view("v21_ponton_bois", 60, 84.5, 214.0, 96.5, 180.0f, 12.0f));
        // Noel : le 5 decembre, le decor se pose a la verification suivante, la neige cinq secondes apres
        ShotHarness.SHOTS.add(server("w00_noel", 40, player -> {
            try {
                java.lang.reflect.Field day = fr.atraxterra.dohy.noel.AdventCalendar.class
                        .getDeclaredField("forcedDay");
                day.setAccessible(true);
                day.set(null, java.time.LocalDate.of(2026, 12, 5));
            } catch (ReflectiveOperationException e) {
                LOG.error("dohy-shots: jour force", e);
            }
            ServerLevel spawn = player.level().getServer().getLevel(DoHySpawn.DIMENSION);
            ShotHarness.until = () -> spawn.getData(DoHySpawn.CHRISTMAS.get()).snowed();
            look(player, 84.5, 206.0, 66.5, 180.0f, 4.0f);
        }));
        ShotHarness.SHOTS.add(view("w01_noel_arrivee", 80, 84.5, 206.0, 66.5, 180.0f, 4.0f));
        ShotHarness.SHOTS.add(view("w02_noel_sapin", 60, 84.5, 207.0, 62.5, -110.0f, -14.0f));
        ShotHarness.SHOTS.add(view("w03_noel_haut", 120, 84.5, 246.0, 112.5, 180.0f, 34.0f));
    }
}
