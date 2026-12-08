package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.pool.PoolRack;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

/** Temporaire : le ratelier de piscine en 3D (2026-12-09). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6100;
    private static final int Z0 = 6100;
    private static final int G = -60;
    private static final BlockPos DRY_FULL = new BlockPos(X0 + 9, G, Z0 + 2);
    private static final BlockPos DRY_FIVE = new BlockPos(X0 + 11, G, Z0 + 2);
    private static final int[][] FILLS = {{12, 6, 3}, {12, 12, 9}, {1, 0, 12}};

    private static final List<String> VERDICTS = new ArrayList<>();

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
                    VERDICTS.add(name + " EXCEPTION");
                }
            });
            return null;
        });
    }

    private static ShotHarness.Shot client(String name, int extra, Runnable action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                action.run();
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
                VERDICTS.add(name + " EXCEPTION");
            }
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)).defaultBlockState();
    }

    private static void verdict(String name, boolean ok, String detail) {
        LOG.info("dohy-shots: PISCINE {} {} -> {}", name, detail, ok ? "OK" : "ECHEC");
        VERDICTS.add(name + " " + (ok ? "OK" : "ECHEC"));
    }

    /** L'oeil en (ex, ey, ez), le regard vers (tx, ty, tz). */
    private static void look(ServerPlayer player, double ex, double ey, double ez, double tx, double ty, double tz) {
        double dx = tx - ex;
        double dy = ty - ey;
        double dz = tz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        command(player, String.format(Locale.ROOT, "tp %s %.3f %.3f %.3f %.2f %.2f", player.getName().getString(),
                ex, ey - 1.62d, ez, yaw, pitch));
    }

    @SuppressWarnings("unchecked")
    private static ItemStack hot(String id) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(Identifier.parse("hbm:decay_heat"));
        if (type != null) {
            stack.set((DataComponentType<Boolean>) type, true);
        }
        return stack;
    }

    private static void fill(ServerLevel level, BlockPos pos, int count) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (!(entity instanceof Container inventory)) {
            verdict("inventaire " + pos.toShortString(), false, "pas de Container : " + entity);
            return;
        }
        String[] items = {"hbm:waste_uranium", "hbm:waste_plutonium", "hbm:waste_mox", "hbm:waste_thorium"};
        for (int slot = 0; slot < count; slot++) {
            inventory.setItem(slot, hot(items[slot % items.length]));
        }
        entity.setChanged();
    }

    private static int waterFaces(ServerLevel level, BlockPos pos) {
        try {
            BlockEntity entity = level.getBlockEntity(pos);
            Field field = entity.getClass().getDeclaredField("waterFaces");
            field.setAccessible(true);
            return field.getInt(entity);
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOG.error("dohy-shots: waterFaces illisible", error);
            return -1;
        }
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 40, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "difficulty peaceful");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            player.getInventory().clearContent();
            player.setGameMode(GameType.SPECTATOR);
            look(player, X0 + 6.5d, G + 5.0d, Z0 + 8.5d, X0 + 2.5d, G, Z0 + 2.5d);
        }));
        ShotHarness.SHOTS.add(server("c_construire", 100, player -> {
            ServerLevel level = (ServerLevel) player.level();
            BlockState wall = Blocks.STONE_BRICKS.defaultBlockState();
            BlockState glass = Blocks.GLASS.defaultBlockState();
            BlockState water = Blocks.WATER.defaultBlockState();
            BlockState rack = block("hbm:machine_waste_drum");
            for (int x = X0 - 1; x <= X0 + 5; x++) {
                for (int z = Z0 - 1; z <= Z0 + 5; z++) {
                    for (int y = G; y <= G + 3; y++) {
                        boolean edge = x == X0 - 1 || x == X0 + 5 || z == Z0 - 1 || z == Z0 + 5;
                        BlockPos pos = new BlockPos(x, y, z);
                        if (edge) {
                            level.setBlock(pos, z == Z0 + 5 && x > X0 - 1 && x < X0 + 5 ? glass : wall,
                                    Block.UPDATE_ALL);
                        } else if (y <= G + 2) {
                            boolean inRack = y == G && x >= X0 + 1 && x <= X0 + 3 && z >= Z0 + 1 && z <= Z0 + 3;
                            level.setBlock(pos, inRack ? rack : water, Block.UPDATE_ALL);
                        }
                    }
                }
            }
            for (int i = 0; i < 3; i++) {
                for (int k = 0; k < 3; k++) {
                    fill(level, new BlockPos(X0 + 1 + i, G, Z0 + 1 + k), FILLS[k][i]);
                }
            }
            level.setBlock(DRY_FULL, rack, Block.UPDATE_ALL);
            level.setBlock(DRY_FIVE, rack, Block.UPDATE_ALL);
            fill(level, DRY_FULL, 12);
            fill(level, DRY_FIVE, 5);
            LOG.info("dohy-shots: PISCINE construit, etat par defaut {}", rack);
        }));
        ShotHarness.SHOTS.add(server("c_verifs", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            BlockState dry = level.getBlockState(DRY_FULL);
            verdict("proprietes", dry.hasProperty(PoolRack.FILL) && dry.hasProperty(PoolRack.WATERLOGGED),
                    "etat " + dry);
            verdict("ne_cache_pas", !dry.canOcclude(), "canOcclude=" + dry.canOcclude());
            verdict("sec_plein", dry.hasProperty(PoolRack.FILL) && dry.getValue(PoolRack.FILL) == 12
                    && !dry.getValue(PoolRack.WATERLOGGED), "etat " + dry);
            BlockState five = level.getBlockState(DRY_FIVE);
            verdict("sec_cinq", five.hasProperty(PoolRack.FILL) && five.getValue(PoolRack.FILL) == 5, "etat " + five);
            int good = 0;
            StringBuilder seen = new StringBuilder();
            for (int i = 0; i < 3; i++) {
                for (int k = 0; k < 3; k++) {
                    BlockPos pos = new BlockPos(X0 + 1 + i, G, Z0 + 1 + k);
                    BlockState state = level.getBlockState(pos);
                    boolean ok = state.hasProperty(PoolRack.FILL) && state.getValue(PoolRack.FILL) == FILLS[k][i]
                            && state.getValue(PoolRack.WATERLOGGED);
                    good += ok ? 1 : 0;
                    int shown = state.hasProperty(PoolRack.FILL) ? state.getValue(PoolRack.FILL) : -1;
                    seen.append(' ').append(shown)
                            .append(state.hasProperty(PoolRack.WATERLOGGED) && state.getValue(PoolRack.WATERLOGGED)
                                    ? "n" : "s");
                }
            }
            verdict("bassin", good == 9, good + "/9 rateliers pleins comme prevu et noyes :" + seen);
            int middle = waterFaces(level, new BlockPos(X0 + 2, G, Z0 + 2));
            int corner = waterFaces(level, new BlockPos(X0 + 1, G, Z0 + 1));
            int outside = waterFaces(level, DRY_FULL);
            verdict("faces_eau", middle == 5 && corner == 5 && outside == 0,
                    "milieu=" + middle + " coin=" + corner + " a sec=" + outside);
            verdict("fluide", level.getFluidState(new BlockPos(X0 + 2, G, Z0 + 2)).isSource(),
                    "eau dans le ratelier du milieu");
        }));
        ShotHarness.SHOTS.add(server("p_sec", 40, player -> look(player, X0 + 11.6d, G + 1.9d, Z0 + 4.4d,
                X0 + 10.0d, G + 0.4d, Z0 + 2.5d)));
        ShotHarness.SHOTS.add(server("p_sec_proche", 40, player -> look(player, X0 + 10.6d, G + 1.75d, Z0 + 3.6d,
                X0 + 9.5d, G + 0.5d, Z0 + 2.5d)));
        ShotHarness.SHOTS.add(server("p_bassin_haut", 40, player -> look(player, X0 + 5.5d, G + 5.5d, Z0 + 5.5d,
                X0 + 2.5d, G + 0.5d, Z0 + 2.5d)));
        ShotHarness.SHOTS.add(server("p_bassin_dessus", 40, player -> look(player, X0 + 2.6d, G + 4.6d, Z0 + 3.9d,
                X0 + 2.5d, G + 0.5d, Z0 + 2.4d)));
        ShotHarness.SHOTS.add(server("p_bassin_cote", 40, player -> look(player, X0 + 2.5d, G + 1.3d, Z0 + 7.6d,
                X0 + 2.5d, G + 0.5d, Z0 + 2.5d)));
        ShotHarness.SHOTS.add(server("p_objet", 40, player -> {
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.getValue(
                    Identifier.parse("hbm:machine_waste_drum")), 3));
            look(player, X0 + 11.6d, G + 1.9d, Z0 + 4.4d, X0 + 10.0d, G + 0.4d, Z0 + 2.5d);
            Minecraft.getInstance().execute(() -> {
                Minecraft mc = Minecraft.getInstance();
                mc.gui.setScreen(new InventoryScreen(mc.player));
            });
        }));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            player.setGameMode(GameType.CREATIVE);
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}
