package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.economy.price.Prices;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.shop.ShopController;
import fr.atraxterra.dohy.ui.menu.CollectionsController;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.slf4j.Logger;

/** Temporaire : l'onglet Crepuscule du shop et l'XP du Chasseur (2026-12-11). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static long money;
    private static long hunter;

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

    private static ItemStack stack(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)), count);
    }

    /** Une creature du Crepuscule, tuee par le joueur ; l'XP du Chasseur avant et apres. */
    private static void kill(ServerPlayer player, String id) {
        ServerLevel level = (ServerLevel) player.level();
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(id));
        BlockPos at = player.blockPosition().relative(player.getDirection(), 4);
        Entity entity = type.spawn(level, at, EntitySpawnReason.COMMAND);
        long before = JobApi.xp(player, Job.HUNTER);
        if (entity instanceof LivingEntity living) {
            for (int hit = 0; hit < 40 && living.isAlive(); hit++) {
                living.invulnerableTime = 0;
                living.hurtServer(level, level.damageSources().playerAttack(player), 50.0f);
            }
            LOG.info("dohy-shots: CHASSE {} vivant={} XP du Chasseur {} -> {} (+{}), niveau {}", id,
                    living.isAlive(), before, JobApi.xp(player, Job.HUNTER), JobApi.xp(player, Job.HUNTER) - before,
                    JobApi.level(player, Job.HUNTER));
        } else {
            LOG.error("dohy-shots: ECHEC pas de {} ({})", id, entity);
        }
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 40, player -> {
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear 1000000");
            command(player, "gamerule advance_time false");
            player.setGameMode(GameType.SURVIVAL);
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
        }));
        // 1. les prix du catalogue, puis le shop ouvert
        ShotHarness.SHOTS.add(server("b_shop", 60, player -> {
            for (String id : List.of("twilightforest:twilight_oak_log", "twilightforest:raven_feather",
                    "twilightforest:naga_scale", "twilightforest:fiery_tears", "twilightforest:ironwood_ingot")) {
                LOG.info("dohy-shots: PRIX {} : {}", id, Prices.book().entry(Identifier.parse(id))
                        .map(Object::toString).orElse("aucun"));
            }
            ShopController.open(player);
        }));
        // 2. vendre ce qu'un chasseur rapporte de la Foret
        ShotHarness.SHOTS.add(server("b_vente", 40, player -> {
            player.closeContainer();
            money = Economy.balance(player);
            player.getInventory().add(stack("twilightforest:raven_feather", 10));
            player.getInventory().add(stack("twilightforest:naga_scale", 1));
            player.getInventory().add(stack("twilightforest:ironwood_ingot", 2));
            asPlayer(player, "sellall crepuscule");
            LOG.info("dohy-shots: VENTE argent {} -> {} (+{}), lingots de bois de fer gardes : {}", money,
                    Economy.balance(player), Economy.balance(player) - money,
                    player.getInventory().countItem(BuiltInRegistries.ITEM.getValue(
                            Identifier.parse("twilightforest:ironwood_ingot"))));
        }));
        // 3. la chasse : un cerf (des le niveau 0), un kobold (niveau 20 : rien encore), une Naga
        ShotHarness.SHOTS.add(server("b_chasse", 40, player -> {
            hunter = JobApi.xp(player, Job.HUNTER);
            kill(player, "twilightforest:deer");
            kill(player, "twilightforest:kobold");
            kill(player, "twilightforest:naga");
        }));
        // 4. les collections, avec l'onglet du Crepuscule
        ShotHarness.SHOTS.add(server("b_collections", 60, player -> {
            LOG.info("dohy-shots: CHASSE total +{} XP", JobApi.xp(player, Job.HUNTER) - hunter);
            CollectionsController.INSTANCE.open(player);
        }));
        ShotHarness.SHOTS.add(server("fin", 20, player -> player.closeContainer()));
    }
}
