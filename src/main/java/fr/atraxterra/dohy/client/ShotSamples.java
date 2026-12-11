package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.museum.MuseumApi;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.slf4j.Logger;

/** Temporaire : les succes des boss du Crepuscule et l'aile des trophees (2026-12-11). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static final List<String> BOSSES = List.of("naga", "lich", "minoshroom", "hydra", "knight_phantom",
            "ur_ghast", "alpha_yeti", "snow_queen");
    private static long money;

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

    private static void asPlayer(ServerPlayer player, String command) {
        player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    /** Les succes du Crepuscule valides, lus dans les donnees du joueur. */
    private static String done(ServerPlayer player) {
        StringBuilder line = new StringBuilder();
        try {
            Class<?> achievements = Class.forName("fr.atraxterra.dohy.palamod.achievement.Achievements");
            Object data = achievements.getMethod("data", ServerPlayer.class).invoke(null, player);
            Method isDone = data.getClass().getDeclaredMethod("isDone", String.class);
            isDone.setAccessible(true);
            for (String boss : BOSSES) {
                line.append(' ').append(boss).append('=').append(isDone.invoke(data, "dohy.twilight." + boss));
            }
            line.append(" all=").append(isDone.invoke(data, "dohy.twilight.all"));
        } catch (ReflectiveOperationException e) {
            line.append(" ? ").append(e);
        }
        return line.toString();
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 40, player -> {
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear 1000000");
            command(player, "gamerule advance_time false");
            player.setGameMode(GameType.CREATIVE);
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
        }));
        // 1. une Naga, tuee par le joueur : la statistique du jeu doit suffire
        ShotHarness.SHOTS.add(server("a_naga", 60, player -> {
            money = Economy.balance(player);
            ServerLevel level = (ServerLevel) player.level();
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("twilightforest:naga"));
            BlockPos at = player.blockPosition().relative(player.getDirection(), 6);
            Entity naga = type.spawn(level, at, EntitySpawnReason.COMMAND);
            if (!(naga instanceof LivingEntity living)) {
                LOG.error("dohy-shots: ECHEC pas de Naga ({})", naga);
                return;
            }
            for (int hit = 0; hit < 40 && living.isAlive(); hit++) {
                living.invulnerableTime = 0;
                living.hurtServer(level, level.damageSources().playerAttack(player), 50.0f);
            }
            LOG.info("dohy-shots: NAGA vivante={} tuees par le joueur={} argent={}", living.isAlive(),
                    player.getStats().getValue(Stats.ENTITY_KILLED.get(type)), money);
        }));
        // 2. les sept autres trophees dans le sac
        ShotHarness.SHOTS.add(server("a_trophees", 300, player -> {
            LOG.info("dohy-shots: SUCCES apres la Naga :{} argent={} (+{})", done(player), Economy.balance(player),
                    Economy.balance(player) - money);
            for (String boss : BOSSES.subList(1, BOSSES.size())) {
                player.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.getValue(
                        Identifier.parse("twilightforest:" + boss + "_trophy"))));
            }
        }));
        ShotHarness.SHOTS.add(server("a_succes", 60, player -> {
            LOG.info("dohy-shots: SUCCES apres les trophees :{} argent={} (+{})", done(player),
                    Economy.balance(player), Economy.balance(player) - money);
            asPlayer(player, "succes");
        }));
        // 3. les huit trophees donnes au musee
        ShotHarness.SHOTS.add(server("a_musee", 60, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            double before = player.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
            int given = 0;
            for (String boss : BOSSES) {
                if (MuseumApi.donate(player, Identifier.parse("twilightforest:" + boss + "_trophy"))) {
                    given++;
                }
            }
            LOG.info("dohy-shots: MUSEE {} dons, aile complete={} robustesse {} -> {}", given,
                    MuseumApi.donatedIn(player, "crepuscule"), before,
                    player.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
            asPlayer(player, "museum");
        }));
        ShotHarness.SHOTS.add(server("fin", 20, player -> LOG.info("dohy-shots: FIN robustesse {} argent={}",
                player.getAttributeValue(Attributes.ARMOR_TOUGHNESS), Economy.balance(player))));
    }
}
