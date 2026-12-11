package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;

/** Temporaire : Twilight Forest avec Berskar, portail et dimension (2026-12-11). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceKey<Level> TWILIGHT = ResourceKey.create(Registries.DIMENSION,
            Identifier.parse("twilightforest:twilight_forest"));
    private static BlockPos pool;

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

    /** Le premier bloc libre au-dessus du sol, chunk genere au besoin. */
    private static BlockPos surface(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    private static String block(ServerLevel level, BlockPos pos) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
    }

    /** Un bassin 2x2 dans de l'herbe, des coquelicots tout autour : le portail du Crepuscule. */
    private static void buildPool(ServerLevel level, BlockPos base) {
        for (int dx = 0; dx < 4; dx++) {
            for (int dz = 0; dz < 4; dz++) {
                BlockPos column = base.offset(dx, 0, dz);
                for (int dy = 0; dy < 4; dy++) {
                    level.setBlockAndUpdate(column.above(dy), Blocks.AIR.defaultBlockState());
                }
                level.setBlockAndUpdate(column.below(2), Blocks.DIRT.defaultBlockState());
                boolean inner = dx >= 1 && dx <= 2 && dz >= 1 && dz <= 2;
                level.setBlockAndUpdate(column.below(), inner ? Blocks.WATER.defaultBlockState()
                        : Blocks.GRASS_BLOCK.defaultBlockState());
                if (!inner) {
                    level.setBlockAndUpdate(column, Blocks.POPPY.defaultBlockState());
                }
            }
        }
    }

    private static void select(String key) {
        Screen screen = Minecraft.getInstance().gui.screen();
        CreativeModeTab tab = null;
        for (CreativeModeTab candidate : CreativeModeTabs.allTabs()) {
            Identifier id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(candidate);
            if (id != null && id.toString().equals(key)) {
                tab = candidate;
            }
        }
        if (!(screen instanceof CreativeModeInventoryScreen) || tab == null) {
            LOG.info("dohy-shots: pas d'onglet {} (ecran {})", key, screen == null ? "aucun" : screen.getClass());
            return;
        }
        try {
            Field pagesField = CreativeModeInventoryScreen.class.getDeclaredField("pages");
            pagesField.setAccessible(true);
            if (pagesField.get(screen) instanceof List<?> pages) {
                for (Object page : pages) {
                    Method visible = page.getClass().getMethod("getVisibleTabs");
                    if (visible.invoke(page) instanceof List<?> tabs && tabs.contains(tab)) {
                        Method set = CreativeModeInventoryScreen.class.getDeclaredMethod("setCurrentPage",
                                page.getClass());
                        set.setAccessible(true);
                        set.invoke(screen, page);
                    }
                }
            }
            Method choose = CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", CreativeModeTab.class);
            choose.setAccessible(true);
            choose.invoke(screen, tab);
        } catch (ReflectiveOperationException e) {
            LOG.warn("dohy-shots: choix de l'onglet {} : {}", key, e.toString());
        }
        LOG.info("dohy-shots: MONTRE {} ({} objets)", key, tab.getDisplayItems().size());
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
        // 1. le bassin dans l'Overworld, vu d'un peu plus haut
        ShotHarness.SHOTS.add(server("t_bassin", 30, player -> {
            ServerLevel overworld = player.level().getServer().overworld();
            pool = surface(overworld, 64, 64);
            buildPool(overworld, pool);
            LOG.info("dohy-shots: BASSIN en {} (sous l'eau : {})", pool, block(overworld, pool.offset(1, -2, 1)));
            command(player, String.format(Locale.ROOT, "execute in minecraft:overworld run tp @a %.1f %d %.1f 0 35",
                    pool.getX() + 2.0, pool.getY() + 2, pool.getZ() - 3.5));
        }));
        // 2. le diamant jete dans l'eau
        ShotHarness.SHOTS.add(server("t_diamant", 12, player -> {
            ServerLevel overworld = player.level().getServer().overworld();
            ItemEntity diamond = new ItemEntity(overworld, pool.getX() + 1.5, pool.getY() + 0.5, pool.getZ() + 1.5,
                    new ItemStack(Items.DIAMOND));
            try {
                ItemEntity.class.getMethod("setThrower", net.minecraft.world.entity.Entity.class)
                        .invoke(diamond, player);
            } catch (ReflectiveOperationException e) {
                LOG.info("dohy-shots: pas de lanceur pour le diamant ({})", e.toString());
            }
            overworld.addFreshEntity(diamond);
        }));
        // 3. le portail est-il allume ?
        ShotHarness.SHOTS.add(server("t_portail", 8, player -> {
            ServerLevel overworld = player.level().getServer().overworld();
            StringBuilder line = new StringBuilder();
            for (int dx = 1; dx <= 2; dx++) {
                for (int dz = 1; dz <= 2; dz++) {
                    line.append(' ').append(block(overworld, pool.offset(dx, -1, dz)));
                }
            }
            LOG.info("dohy-shots: PORTAIL :{}", line);
        }));
        // 4. la foret du Crepuscule
        ShotHarness.SHOTS.add(server("t_foret", 900, player -> {
            ServerLevel twilight = player.level().getServer().getLevel(TWILIGHT);
            if (twilight == null) {
                LOG.error("dohy-shots: ECHEC pas de dimension {}", TWILIGHT.identifier());
                return;
            }
            BlockPos ground = surface(twilight, 8, 8);
            LOG.info("dohy-shots: FORET sol en {} ({})", ground, block(twilight, ground.below()));
            command(player, String.format(Locale.ROOT,
                    "execute in twilightforest:twilight_forest run tp @a 8.5 %d 8.5 45 10", ground.getY() + 1));
        }));
        ShotHarness.SHOTS.add(server("t_foret_2", 300, player -> command(player,
                "execute in twilightforest:twilight_forest run tp @a ~ ~ ~ 225 0")));
        ShotHarness.SHOTS.add(server("t_foret_haut", 600, player -> command(player,
                "execute in twilightforest:twilight_forest run tp @a ~ ~40 ~ 135 25")));
        // 5. ses onglets, et la verification des onglets de Berskar avec eux
        ShotHarness.SHOTS.add(new ShotHarness.Shot("t_inventaire", () -> new InventoryScreen(
                Minecraft.getInstance().player)));
        ShotHarness.SHOTS.add(new ShotHarness.Shot("t_onglet", () -> {
            select("twilightforest:blocks");
            return null;
        }));
        ShotHarness.SHOTS.add(new ShotHarness.Shot("fin", () -> {
            Minecraft.getInstance().gui.setScreen(null);
            Level level = Minecraft.getInstance().level;
            LOG.info("dohy-shots: FIN dans {}", level == null ? "?" : level.dimension().identifier());
            return null;
        }));
    }
}
