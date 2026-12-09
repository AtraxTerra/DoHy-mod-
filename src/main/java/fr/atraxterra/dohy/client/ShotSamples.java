package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.SpawnApi;
import java.util.Locale;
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

/** Temporaire : la place ronde du village et son terraforming (2026-12-09). */
public final class ShotSamples {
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
        return server(name, extra, player -> {
            Minecraft.getInstance().execute(() -> {
                if (Minecraft.getInstance().gui.screen() != null) {
                    Minecraft.getInstance().gui.setScreen(null);
                }
            });
            look(player, x, y, z, yaw, pitch);
        });
    }

    private static String at(ServerLevel spawn, int x, int y, int z) {
        BlockState state = spawn.getBlockState(new BlockPos(x, y, z));
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }

    /** Ce que le journal doit dire : quelques reperes de la place et de ses abords. */
    private static void survey(ServerPlayer player) {
        ServerLevel spawn = player.level().getServer().getLevel(DoHySpawn.DIMENSION);
        int[][] points = {{84, 48}, {84, 80}, {84, 66}, {106, 57}, {93, 70}, {75, 26}, {56, 48}, {112, 48},
                {102, 12}, {84, 13}, {58, 76}, {100, 81}, {95, 77}, {66, 70}, {116, 48}, {120, 48}, {50, 63},
                {118, 21}, {64, 17}, {84, 95}};
        for (int[] point : points) {
            int top = spawn.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, point[0], point[1]) - 1;
            LOG.info("dohy-shots: PLACE sol en {} {} : y {} = {} ; dessus {}", point[0], point[1], top,
                    at(spawn, point[0], top, point[1]), at(spawn, point[0], top + 1, point[1]));
        }
        LOG.info("dohy-shots: PLACE cristal {} ; socle {} ; eau {} ; ancre {} ; atelier {}",
                at(spawn, 84, 207, 48), at(spawn, 84, 206, 48), at(spawn, 82, 205, 48), at(spawn, 93, 206, 48),
                at(spawn, 106, 207, 57));
    }

    static void register() {
        ShotHarness.SHOTS.add(server("v00_depart", 40, player -> {
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule advance_time false");
            player.setGameMode(GameType.CREATIVE);
            SpawnApi.enter(player);
            ShotHarness.until = () -> !SpawnApi.building() && Minecraft.getInstance().level != null
                    && Minecraft.getInstance().level.dimension() == DoHySpawn.DIMENSION;
        }));
        ShotHarness.SHOTS.add(server("v01_arrivee", 200, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            look(player, 84.5, 206.0, 80.5, 180.0f, 2.0f);
            survey(player);
        }));
        ShotHarness.SHOTS.add(view("v02_dessus", 200, 84.5, 320.0, 50.5, 180.0f, 90.0f));
        ShotHarness.SHOTS.add(view("v03_du_sud_haut", 120, 84.5, 246.0, 118.5, 180.0f, 30.0f));
        ShotHarness.SHOTS.add(view("v04_du_nord_est", 120, 136.5, 240.0, -6.5, 135.0f, 26.0f));
        ShotHarness.SHOTS.add(view("v05_de_l_ouest", 120, 20.5, 236.0, 50.5, -90.0f, 24.0f));
        ShotHarness.SHOTS.add(view("v06_cristal", 80, 84.5, 209.0, 70.5, 180.0f, -4.0f));
        ShotHarness.SHOTS.add(view("v07_halle", 60, 102.5, 207.6, 34.5, 180.0f, 4.0f));
        ShotHarness.SHOTS.add(view("v08_autel", 60, 84.5, 207.6, 30.5, 180.0f, 6.0f));
        ShotHarness.SHOTS.add(view("v09_bastion", 60, 76.5, 211.0, 66.5, 120.0f, 14.0f));
        ShotHarness.SHOTS.add(view("v10_jardin", 60, 86.5, 209.0, 70.5, -60.0f, 12.0f));
        ShotHarness.SHOTS.add(view("v11_sortie_ouest", 60, 66.5, 208.0, 62.5, 90.0f, 14.0f));
        ShotHarness.SHOTS.add(view("v12_escalier_ne", 60, 104.5, 207.6, 26.5, -110.0f, 0.0f));
        ShotHarness.SHOTS.add(view("v13_carriere", 60, 96.5, 207.6, 48.5, -90.0f, 2.0f));
        ShotHarness.SHOTS.add(view("v14_commerce", 60, 72.5, 207.6, 48.5, 90.0f, 2.0f));
        ShotHarness.SHOTS.add(view("v15_atelier", 60, 101.5, 208.0, 62.5, -35.0f, 22.0f));
        ShotHarness.SHOTS.add(view("v16_vers_le_sud", 60, 84.5, 212.0, 58.5, 0.0f, 12.0f));
        ShotHarness.SHOTS.add(view("v17_taverne", 60, 66.5, 207.6, 28.5, 160.0f, 0.0f));
        ShotHarness.SHOTS.add(view("v18_du_sud_ouest", 120, 30.5, 236.0, 112.5, -135.0f, 24.0f));
        ShotHarness.SHOTS.add(view("v19_du_sud_est", 120, 128.5, 238.0, 104.5, 135.0f, 26.0f));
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
            look(player, 84.5, 206.0, 80.5, 180.0f, 2.0f);
        }));
        ShotHarness.SHOTS.add(view("w01_noel_arrivee", 80, 84.5, 206.0, 80.5, 180.0f, 2.0f));
        ShotHarness.SHOTS.add(view("w02_noel_sapin", 60, 84.5, 208.0, 74.5, -70.0f, -6.0f));
        ShotHarness.SHOTS.add(view("w03_noel_haut", 120, 84.5, 246.0, 118.5, 180.0f, 30.0f));
    }
}
