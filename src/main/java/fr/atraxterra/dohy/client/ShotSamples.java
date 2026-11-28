package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.botanist.CodexScreen;
import fr.atraxterra.dohy.palamod.botanist.BotanistCodex;
import fr.atraxterra.dohy.palamod.botanist.Mutation;
import fr.atraxterra.dohy.palamod.botanist.NetItem;
import fr.atraxterra.dohy.palamod.botanist.PalaBotanist;
import fr.atraxterra.dohy.palamod.botanist.TallMachineBlock;
import fr.atraxterra.dohy.palamod.botanist.ToolAction;
import fr.atraxterra.dohy.palamod.botanist.WateringCanItem;
import java.lang.reflect.Field;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;

/** Temporaire : les finitions du Botaniste (outils en 3D, apercu du codex, machines a la pioche). */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    /** Le coin d'essai, sur le monde plat (herbe a y = -61). */
    private static final int X = 40;
    private static final int Y = -60;
    private static final int Z = 40;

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

    private static ShotHarness.Shot client(String name, int extra, Runnable action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                action.run();
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
            }
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static void look(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        command(player, String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
    }

    private static void cursor(double x, double y) {
        var handler = Minecraft.getInstance().mouseHandler;
        try {
            var xpos = handler.getClass().getDeclaredField("xpos");
            var ypos = handler.getClass().getDeclaredField("ypos");
            xpos.setAccessible(true);
            ypos.setAccessible(true);
            xpos.setDouble(handler, x);
            ypos.setDouble(handler, y);
        } catch (ReflectiveOperationException e) {
            LOG.warn("dohy-shots: souris non deplacee", e);
        }
    }

    private static void hold(ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    }

    private static void gesture(ServerPlayer player, String clip) {
        ToolAction.play(player.getMainHandItem(), clip, (ServerLevel) player.level());
        LOG.info("dohy-shots: geste {} sur {}", clip, player.getMainHandItem().getItem());
    }

    private static ItemStack can() {
        ItemStack stack = new ItemStack(PalaBotanist.WATERING_CAN.get());
        WateringCanItem.setCharges(stack, WateringCanItem.CAPACITY);
        return stack;
    }

    private static ItemStack net(int nibblers) {
        ItemStack stack = new ItemStack(PalaBotanist.NET.get());
        NetItem.setNibblers(stack, nibblers);
        return stack;
    }

    private static ShotHarness.Shot codex(String name, Mutation mutation, int variant) {
        return client(name, 40, () -> {
            CodexScreen screen = new CodexScreen();
            try {
                Field selected = CodexScreen.class.getDeclaredField("selected");
                selected.setAccessible(true);
                selected.set(screen, mutation);
                Field chosen = CodexScreen.class.getDeclaredField("variant");
                chosen.setAccessible(true);
                chosen.set(screen, variant);
            } catch (ReflectiveOperationException e) {
                LOG.error("dohy-shots: codex", e);
            }
            Minecraft.getInstance().gui.setScreen(screen);
            cursor(4.0d, 4.0d);
        });
    }

    static void register() {
        ShotHarness.SHOTS.add(server("a0_depart", 80, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "difficulty peaceful");
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
            command(player, "clear @a");
            command(player, String.format("fill %d %d %d %d %d %d minecraft:air", X - 6, Y, Z - 6, X + 10, Y + 6, Z + 10));
            look(player, X + 0.5, Y, Z + 0.5, 0.0f, 12.0f);
        }));
        // -- Au sol, puis dans des cadres ---------------------------------------------------------------
        ShotHarness.SHOTS.add(server("f1_sol", 60, player -> {
            hold(player, ItemStack.EMPTY);
            ServerLevel level = (ServerLevel) player.level();
            List<ItemStack> tools = List.of(can(), new ItemStack(PalaBotanist.GUITAR.get()), net(3));
            for (int index = 0; index < tools.size(); index++) {
                ItemEntity item = new ItemEntity(level, X - 0.5 + index * 1.2, Y + 0.1, Z + 3.0, tools.get(index));
                item.setDeltaMovement(0.0d, 0.0d, 0.0d);
                item.setPickUpDelay(32767);
                level.addFreshEntity(item);
            }
            look(player, X + 0.7, Y, Z + 0.4, 0.0f, 35.0f);
        }));
        ShotHarness.SHOTS.add(server("f2_sol_bas", 30, player -> look(player, X + 0.7, Y - 0.6, Z + 1.2, 0.0f, 8.0f)));
        ShotHarness.SHOTS.add(server("f3_cadres", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            List<ItemStack> tools = List.of(can(), new ItemStack(PalaBotanist.GUITAR.get()), net(3));
            for (int index = 0; index < tools.size(); index++) {
                BlockPos wall = new BlockPos(X - 2 + index * 2, Y + 1, Z + 8);
                level.setBlockAndUpdate(wall, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                net.minecraft.world.entity.decoration.ItemFrame frame = new net.minecraft.world.entity.decoration.ItemFrame(
                        level, wall.north(), Direction.NORTH);
                frame.setItem(tools.get(index), false);
                level.addFreshEntity(frame);
            }
            look(player, X + 0.5, Y, Z + 4.5, 0.0f, -4.0f);
        }));
        // L'arrosoir verse, vu de pres (premiere personne).
        ShotHarness.SHOTS.add(server("g1_arrosoir", 30, player -> {
            look(player, X + 0.5, Y, Z + 0.5, 0.0f, 12.0f);
            hold(player, can());
        }));
        ShotHarness.SHOTS.add(server("g2_verse", -22, player -> gesture(player, ToolAction.ACTION)));
    }
}
