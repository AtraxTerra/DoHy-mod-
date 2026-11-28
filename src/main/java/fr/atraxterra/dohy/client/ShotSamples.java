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

        // -- L'arrosoir ---------------------------------------------------------------------------
        ShotHarness.SHOTS.add(server("b1_arrosoir", 30, player -> hold(player, can())));
        ShotHarness.SHOTS.add(server("b2_arrosoir_verse", -20, player -> gesture(player, ToolAction.ACTION)));
        ShotHarness.SHOTS.add(server("b3_arrosoir_remplit", -24, player -> gesture(player, ToolAction.FILL)));

        // -- La guitare -----------------------------------------------------------------------------
        ShotHarness.SHOTS.add(server("c1_guitare", 30, player -> hold(player, new ItemStack(PalaBotanist.GUITAR.get()))));
        ShotHarness.SHOTS.add(server("c2_guitare_joue", -20, player -> gesture(player, ToolAction.ACTION)));

        // -- Le filet -------------------------------------------------------------------------------
        ShotHarness.SHOTS.add(server("d1_filet_vide", 30, player -> hold(player, net(0))));
        ShotHarness.SHOTS.add(server("d2_filet_plein", 30, player -> hold(player, net(3))));
        ShotHarness.SHOTS.add(server("d3_filet_attrape", -24, player -> gesture(player, ToolAction.GRAB)));

        // -- Vus de face (troisieme personne) ---------------------------------------------------------
        ShotHarness.SHOTS.add(client("e0_camera", 10,
                () -> Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_FRONT)));
        ShotHarness.SHOTS.add(server("e1_face_arrosoir", 30, player -> hold(player, can())));
        ShotHarness.SHOTS.add(server("e2_face_verse", -18, player -> gesture(player, ToolAction.ACTION)));
        ShotHarness.SHOTS.add(server("e3_face_guitare", 30, player -> hold(player, new ItemStack(PalaBotanist.GUITAR.get()))));
        ShotHarness.SHOTS.add(server("e4_face_filet", 30, player -> hold(player, net(3))));
        ShotHarness.SHOTS.add(client("e5_camera", 10,
                () -> Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON)));

        // -- Au sol ------------------------------------------------------------------------------------
        ShotHarness.SHOTS.add(server("f1_sol", 50, player -> {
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

        // -- Le codex : la plante en 3D ----------------------------------------------------------------
        ShotHarness.SHOTS.add(server("g0_decouvertes", 20, player -> {
            for (Mutation mutation : List.of(Mutation.IRONWHEAT, Mutation.SAND_CORAL, Mutation.PUFFBLOOM,
                    Mutation.JADE_MAW, Mutation.MOTHERROOT, Mutation.EMBER_ORCHID)) {
                BotanistCodex.discover(player, mutation);
            }
        }));
        ShotHarness.SHOTS.add(codex("g1_codex_corail", Mutation.SAND_CORAL, 3));
        ShotHarness.SHOTS.add(codex("g2_codex_orchidee_bourgeon", Mutation.EMBER_ORCHID, 2));
        ShotHarness.SHOTS.add(codex("g3_codex_racine_fanee", Mutation.MOTHERROOT, 4));
        ShotHarness.SHOTS.add(codex("g4_codex_gueule_graine", Mutation.JADE_MAW, 1));
        ShotHarness.SHOTS.add(codex("g5_codex_inconnue", Mutation.ARCANIUM, 3));
        ShotHarness.SHOTS.add(client("g6_fermer", 10, () -> Minecraft.getInstance().gui.setScreen(null)));

        // -- Les machines tombent a la pioche (survie) ------------------------------------------------
        ShotHarness.SHOTS.add(server("h1_pioche", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            player.setGameMode(GameType.SURVIVAL);
            hold(player, new ItemStack(Items.DIAMOND_PICKAXE));
            List<Block> machines = List.of(PalaBotanist.GENE_SCANNER.get(), PalaBotanist.MUTATION_CENTRIFUGE.get());
            for (int index = 0; index < machines.size(); index++) {
                Block block = machines.get(index);
                BlockPos pos = new BlockPos(X + 4 + index * 3, Y, Z + 2);
                BlockState state = block.defaultBlockState().setValue(TallMachineBlock.FACING, Direction.NORTH);
                level.setBlock(pos, state, Block.UPDATE_ALL);
                block.setPlacedBy(level, pos, state, player, new ItemStack(block.asItem()));
                boolean broken = player.gameMode.destroyBlock(pos);
                Item item = block.asItem();
                int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2.0d),
                        entity -> entity.getItem().is(item)).size();
                LOG.info("dohy-shots: {} casse = {}, objets tombes = {}", item, broken, dropped);
            }
            player.setGameMode(GameType.CREATIVE);
        }));
    }
}
