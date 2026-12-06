package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.palamod.alchemist.CauldronCoreBlock;
import fr.atraxterra.dohy.palamod.alchemist.PalaAlchemist;
import fr.atraxterra.dohy.palamod.fluid.PalaFluids;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;

/** Temporaire : des bleuets (et des muguets, refuses) jetes dans le chaudron de l'alchimiste. */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    /** Le coeur du chaudron, sur le sol du monde plat, loin du spawn. */
    private static final BlockPos CORE = new BlockPos(300, -60, 300);
    private static long xpBefore;
    private static int levelBefore;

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

    private static void tp(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        command(player, String.format(java.util.Locale.ROOT, "tp %s %.2f %.2f %.2f %.1f %.1f",
                player.getName().getString(), x, y, z, yaw, pitch));
    }

    /** Le plancher de 7 x 7, l'anneau de 5 x 5, le coeur forme, le bassin plein d'eau angelique. */
    private static void build(ServerLevel level) {
        BlockPos.betweenClosed(CORE.offset(-4, 0, -4), CORE.offset(4, 4, 4))
                .forEach(pos -> level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_ALL));
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlock(CORE.offset(dx, 0, dz), PalaAlchemist.CAULDRON.get().defaultBlockState(),
                            Block.UPDATE_ALL);
                }
                if (Math.max(Math.abs(dx), Math.abs(dz)) == 2) {
                    level.setBlock(CORE.offset(dx, 1, dz), PalaAlchemist.CAULDRON.get().defaultBlockState(),
                            Block.UPDATE_ALL);
                }
            }
        }
        level.setBlock(CORE, PalaAlchemist.CAULDRON_CORE.get().defaultBlockState()
                .setValue(CauldronCoreBlock.FORMED, true), Block.UPDATE_ALL);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(CORE.offset(dx, 1, dz), PalaFluids.ANGELIC_WATER_BLOCK.get().defaultBlockState(),
                        Block.UPDATE_ALL);
            }
        }
    }

    private static void drop(ServerLevel level, Item item, int count, double dx) {
        ItemEntity entity = new ItemEntity(level, CORE.getX() + 0.5d + dx, CORE.getY() + 1.6d, CORE.getZ() + 0.5d,
                new ItemStack(item, count), 0.0d, 0.0d, 0.0d);
        entity.setPickUpDelay(32767);
        level.addFreshEntity(entity);
    }

    private static int remaining(ServerLevel level, Item item) {
        int count = 0;
        AABB area = new AABB(CORE).inflate(2.0d, 0.0d, 2.0d).expandTowards(0.0d, 3.0d, 0.0d);
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, area, ItemEntity::isAlive)) {
            if (entity.getItem().is(item)) {
                count += entity.getItem().getCount();
            }
        }
        return count;
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c0_depart", 40, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            command(player, "gamerule doMobSpawning false");
            player.setGameMode(GameType.SURVIVAL);
            tp(player, 300.5d, -55.5d, 309.5d, 180.0f, 28.0f);
        }));
        // Loin du chaudron (plus de 4,5 blocs) : il ne travaille pas, les fleurs flottent.
        ShotHarness.SHOTS.add(server("c1_fleurs_jetees", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            build(level);
            JobApi.grantLevels(player, Job.ALCHEMIST, 30);
            drop(level, Items.CORNFLOWER, 16, -0.6d);
            drop(level, Items.LILY_OF_THE_VALLEY, 4, 0.6d);
            LOG.info("dohy-shots: CHAUDRON forme={} alchimiste niveau {} xp {}",
                    level.getBlockState(CORE).getValue(CauldronCoreBlock.FORMED), JobApi.level(player, Job.ALCHEMIST),
                    JobApi.xp(player, Job.ALCHEMIST));
        }));
        ShotHarness.SHOTS.add(server("c2_avant", 10, player -> {
            ServerLevel level = (ServerLevel) player.level();
            xpBefore = JobApi.xp(player, Job.ALCHEMIST);
            levelBefore = JobApi.level(player, Job.ALCHEMIST);
            LOG.info("dohy-shots: AVANT bleuets={} muguets={} xp={} niveau={}", remaining(level, Items.CORNFLOWER),
                    remaining(level, Items.LILY_OF_THE_VALLEY), xpBefore, levelBefore);
        }));
        // Le joueur s'approche : le chaudron traite ce qui est dans le bassin.
        ShotHarness.SHOTS.add(server("c3_proche", 80, player ->
                tp(player, 300.5d, -57.0d, 304.2d, 180.0f, 42.0f)));
        ShotHarness.SHOTS.add(server("c4_bilan", 10, player -> {
            ServerLevel level = (ServerLevel) player.level();
            long xp = JobApi.xp(player, Job.ALCHEMIST);
            int bleuets = remaining(level, Items.CORNFLOWER);
            int muguets = remaining(level, Items.LILY_OF_THE_VALLEY);
            LOG.info("dohy-shots: BILAN bleuets restants={} (16 jetes) muguets restants={} (4 jetes) xp {} -> {} "
                    + "(+{}) niveau {} -> {}", bleuets, muguets, xpBefore, xp, xp - xpBefore, levelBefore,
                    JobApi.level(player, Job.ALCHEMIST));
            LOG.info("dohy-shots: VERDICT {}", bleuets == 0 && muguets == 4 && xp > xpBefore ? "OK" : "ECHEC");
            for (var row : fr.atraxterra.dohy.job.JobXpGuide.rows(player, Job.ALCHEMIST)) {
                if (row.title().contains("chaudron")) {
                    LOG.info("dohy-shots: GUIDE {} | {} | {}", row.title(), row.detail(), String.join(" / ",
                            row.lines()));
                }
            }
            List<String> names = new java.util.ArrayList<>();
            for (Item item : fr.atraxterra.dohy.palamod.alchemist.CauldronCoreBlockEntity.FLOWER_XP.keySet()) {
                names.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath());
            }
            LOG.info("dohy-shots: FLEURS {}", names);
        }));
    }
}
