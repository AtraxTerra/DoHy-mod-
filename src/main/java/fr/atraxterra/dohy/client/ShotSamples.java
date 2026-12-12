package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.spawn.SpawnApi;
import fr.atraxterra.dohy.teammate.BotOrder;
import fr.atraxterra.dohy.teammate.BotPlayer;
import fr.atraxterra.dohy.teammate.BotRecord;
import fr.atraxterra.dohy.teammate.DoHyTeammates;
import fr.atraxterra.dohy.teammate.PlayerBots;
import fr.atraxterra.dohy.teammate.SiteMark;
import fr.atraxterra.dohy.teammate.SiteMenu;
import fr.atraxterra.dohy.ui.view.UiNet;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Temporaire : le chantier du coequipier (2026-12-12). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String BOT = "Gaston";

    private ShotSamples() {
    }

    private static ServerPlayer owner(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!(player instanceof BotPlayer)) {
                return player;
            }
        }
        return server.getPlayerList().getPlayers().get(0);
    }

    private static ServerPlayer bot(MinecraftServer server) {
        return server.getPlayerList().getPlayerByName(BOT);
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> {
                try {
                    action.accept(owner(server));
                } catch (Throwable t) {
                    LOG.error("dohy-shots: ECHEC serveur " + name, t);
                }
            });
            return null;
        });
    }

    private static ShotHarness.Shot client(String name, int extra, Function<Minecraft, Screen> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                return action.apply(Minecraft.getInstance());
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
                return null;
            }
        });
    }

    /** Un message dans le chat, envoye par le client comme un joueur l'ecrit. */
    private static ShotHarness.Shot say(String name, int extra, String text) {
        return client(name, extra, minecraft -> {
            minecraft.player.connection.sendChat(text);
            LOG.info("dohy-shots: dit : {}", text);
            return null;
        });
    }

    private static ShotHarness.Shot click(String name, int extra, String view, String key) {
        return client(name, extra, minecraft -> {
            UiClient.send(UiNet.id(view), "card", key, 0);
            return null;
        });
    }

    /** Attend (au plus 5 minutes) qu'un test sur le serveur soit vrai. */
    private static void until(Predicate<ServerPlayer> test) {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        ShotHarness.until = () -> {
            try {
                return server.submit(() -> test.test(owner(server))).get(2, TimeUnit.SECONDS);
            } catch (Exception e) {
                return false;
            }
        };
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                command);
    }

    /** Une commande tapee par le joueur lui-meme (/bot ...). */
    private static void as(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    private static void check(String what, long expected, long actual) {
        LOG.info("dohy-shots: ATTENDU {} : {} (vu {}) -> {}", what, expected, actual,
                expected == actual ? "OK" : "ECHEC");
    }

    private static void check(String what, boolean ok, String detail) {
        LOG.info("dohy-shots: ATTENDU {} : {} -> {}", what, detail, ok ? "OK" : "ECHEC");
    }

    private static int count(ServerLevel level, BlockPos a, BlockPos b, Predicate<BlockState> test) {
        int found = 0;
        for (BlockPos pos : BlockPos.betweenClosed(a, b)) {
            if (test.test(level.getBlockState(pos))) {
                found++;
            }
        }
        return found;
    }

    private static int inChest(ServerLevel level, BlockPos pos, net.minecraft.world.item.Item item) {
        if (!(level.getBlockEntity(pos) instanceof Container container)) {
            return -1;
        }
        int total = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void chest(ServerPlayer player, BlockPos pos, String item, int stacks) {
        command(player, "setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " chest");
        for (int slot = 0; slot < stacks; slot++) {
            command(player, "item replace block " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " container."
                    + slot + " with " + item + " 64");
        }
    }

    /** L'outil de chantier en main, avec cette zone. */
    private static void tool(ServerPlayer player, BlockPos a, BlockPos b) {
        ItemStack stack = new ItemStack(DoHyTeammates.SITE_TOOL.get());
        stack.set(DoHyTeammates.SITE.get(), SiteMark.EMPTY.withFirst(a, "minecraft:overworld").withSecond(b));
        player.getInventory().setItem(0, stack);
        player.getInventory().setSelectedSlot(0);
    }

    private static void look(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        player.teleportTo(player.level(), x, y, z, Set.of(), yaw, pitch, false);
    }

    private static BotRecord record(ServerPlayer player) {
        return PlayerBots.of(player);
    }

    private static boolean idle(ServerPlayer player) {
        BotRecord record = record(player);
        return record != null && record.order() != BotOrder.SITE;
    }

    private static String order(ServerPlayer player) {
        BotRecord record = record(player);
        return record == null ? "aucun" : record.order().name();
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 80, player -> {
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear 1000000");
            command(player, "gamerule advance_time false");
            command(player, "difficulty peaceful");
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
            SpawnApi.leave(player);
            ServerLevel overworld = player.level().getServer().overworld();
            player.teleportTo(overworld, 40.5, -60.0, -8.5, Set.of(), 0.0f, 20.0f, false);
            // les chunks des essais restent charges (les commandes ne touchent qu'un monde charge)
            command(player, "forceload add 16 -16 96 32");
        }));
        ShotHarness.SHOTS.add(server("c_monde", 60, player -> {
            ServerLevel level = player.level();
            // 1. un bloc de roche de 16 x 8 x 16 pose sur le sol (le monde est plat)
            command(player, "fill 20 -60 0 35 -53 15 stone");
            chest(player, new BlockPos(22, -52, 2), "minecraft:bread", 0);
            // dans la zone : un coffre plein et une source d'eau (dans un coin du fond)
            command(player, "setblock 26 -55 6 chest");
            command(player, "item replace block 26 -55 6 container.0 with diamond 1");
            command(player, "setblock 29 -56 9 water");
            // 2. les murs : un coffre de pierre
            chest(player, new BlockPos(38, -60, 3), "minecraft:cobblestone", 2);
            // 4. le trou a combler, et un coffre de terre
            command(player, "fill 60 -63 0 63 -61 3 air");
            chest(player, new BlockPos(58, -60, 1), "minecraft:dirt", 1);
            // 5. la piece : des briques
            chest(player, new BlockPos(68, -60, 2), "minecraft:bricks", 3);
            look(player, 22.5, -52.0, 3.5, 0.0f, 20.0f);
            check("monde pret : le bloc de roche", level.getBlockState(new BlockPos(30, -55, 12)).is(Blocks.STONE),
                    level.getBlockState(new BlockPos(30, -55, 12)).toString());
            check("monde pret : coffre dans la zone", level.getBlockState(new BlockPos(26, -55, 6)).is(Blocks.CHEST),
                    "coffre");
            check("monde pret : le trou", level.getBlockState(new BlockPos(61, -62, 1)).isAir(), "air");
        }));
        ShotHarness.SHOTS.add(server("c_invoque", 80, player -> as(player, "bot invoquer " + BOT)));
        ShotHarness.SHOTS.add(server("c_equipe", 40, player -> {
            ServerPlayer bot = bot(player.level().getServer());
            check("coequipier connecte", bot != null, bot == null ? "absent" : bot.getGameProfile().name());
            if (bot != null) {
                bot.getInventory().add(new ItemStack(Items.NETHERITE_PICKAXE));
                bot.getInventory().add(new ItemStack(Items.NETHERITE_SHOVEL));
                bot.getInventory().add(new ItemStack(Items.BREAD, 16));
            }
        }));

        // -- 1. creuser : 6 x 6 sur 4 de profondeur dans la roche, au coffre ------------------------------
        ShotHarness.SHOTS.add(server("s10_zone_creuser", 20, player -> {
            tool(player, new BlockPos(24, -53, 4), new BlockPos(29, -53, 9));
            look(player, 22.5, -52.0, 2.5, -30.0f, 35.0f);
        }));
        ShotHarness.SHOTS.add(say("s11_ordre_creuser", 60, BOT + ", creuse la zone sur 4 de profondeur"));
        ShotHarness.SHOTS.add(server("s12_creuse_en_cours", 300, player -> check("ordre chantier",
                "SITE".equals(order(player)), order(player))));
        ShotHarness.SHOTS.add(server("s13_creuse_fini", 60, player -> until(ShotSamples::idle)));
        ShotHarness.SHOTS.add(server("s14_verif_creuse", 10, player -> {
            ServerLevel level = player.level();
            BlockPos a = new BlockPos(24, -56, 4);
            BlockPos b = new BlockPos(29, -53, 9);
            check("blocs creuses (144 - eau - coffre - 3 contre l'eau)", 139L, count(level, a, b, BlockState::isAir));
            check("coffre plein laisse", level.getBlockState(new BlockPos(26, -55, 6)).is(Blocks.CHEST), "coffre");
            check("eau laissee", !level.getFluidState(new BlockPos(29, -56, 9)).isEmpty(), "eau");
            int cobble = inChest(level, new BlockPos(22, -52, 2), Items.COBBLESTONE);
            check("butin au coffre (pierre)", cobble >= 120, cobble + " pierres");
            check("ordre apres le chantier", "FOLLOW".equals(order(player)), order(player));
            look(player, 23.5, -51.0, 1.5, -35.0f, 50.0f);
        }));

        // -- 2. les murs : l'outil clique sur deux coins, puis le chat ----------------------------------
        ShotHarness.SHOTS.add(server("s20_coins_murs", 30, player -> {
            look(player, 43.5, -60.0, -4.5, 0.0f, 25.0f);
            ItemStack stack = new ItemStack(DoHyTeammates.SITE_TOOL.get());
            player.getInventory().setItem(0, stack);
            player.getInventory().setSelectedSlot(0);
            ServerLevel level = player.level();
            for (BlockPos corner : new BlockPos[]{new BlockPos(40, -61, 0), new BlockPos(46, -61, 6)}) {
                player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(corner).add(0, 0.5, 0), Direction.UP, corner, false));
            }
            SiteMark mark = player.getMainHandItem().getOrDefault(DoHyTeammates.SITE.get(), SiteMark.EMPTY);
            check("zone par l'outil", mark.complete() && "7 x 7".equals(mark.size()), mark.size());
        }));
        ShotHarness.SHOTS.add(server("s21_menu_chantier", 60, player -> SiteMenu.INSTANCE.open(player)));
        ShotHarness.SHOTS.add(client("s22_ferme", 10, minecraft -> {
            minecraft.gui.setScreen(null);
            return null;
        }));
        ShotHarness.SHOTS.add(say("s23_ordre_murs", 120, BOT + ", fais des murs de 3 de haut en pierre"));
        ShotHarness.SHOTS.add(server("s24_murs_fini", 60, player -> until(ShotSamples::idle)));
        ShotHarness.SHOTS.add(server("s25_verif_murs", 10, player -> {
            ServerLevel level = player.level();
            int walls = 0;
            int inside = 0;
            for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(40, -60, 0), new BlockPos(46, -58, 6))) {
                boolean edge = pos.getX() == 40 || pos.getX() == 46 || pos.getZ() == 0 || pos.getZ() == 6;
                BlockState state = level.getBlockState(pos);
                if (edge && state.is(Blocks.COBBLESTONE)) {
                    walls++;
                } else if (!edge && state.isAir()) {
                    inside++;
                }
            }
            check("murs en pierre (24 x 3)", 72L, walls);
            check("dedans vide (5 x 5 x 3)", 75L, inside);
            ServerPlayer bot = bot(level.getServer());
            boolean out = bot != null && (bot.getX() < 40 || bot.getX() > 47 || bot.getZ() < 0 || bot.getZ() > 7);
            check("le coequipier n'est pas enferme", out, bot == null ? "absent"
                    : String.format("%.1f %.1f %.1f", bot.getX(), bot.getY(), bot.getZ()));
            look(player, 43.5, -57.0, -5.5, 0.0f, 30.0f);
        }));

        // -- 3. le sol : le bloc choisi dans le menu, l'ordre d'un clic ---------------------------------
        ShotHarness.SHOTS.add(server("s30_zone_sol", 20, player -> {
            tool(player, new BlockPos(50, -61, 0), new BlockPos(54, -61, 4));
            ServerPlayer bot = bot(player.level().getServer());
            if (bot != null) {
                bot.getInventory().add(new ItemStack(Items.OAK_PLANKS, 32));
            }
            look(player, 52.5, -60.0, -3.5, 0.0f, 30.0f);
            SiteMenu.INSTANCE.open(player);
        }));
        ShotHarness.SHOTS.add(click("s31_bloc_planches", 30, "teammate_site", "block:minecraft:oak_planks"));
        ShotHarness.SHOTS.add(click("s32_ordre_sol", 20, "teammate_site", "shape:FLOOR"));
        ShotHarness.SHOTS.add(client("s33_ferme", 10, minecraft -> {
            minecraft.gui.setScreen(null);
            return null;
        }));
        ShotHarness.SHOTS.add(server("s34_sol_fini", 60, player -> until(ShotSamples::idle)));
        ShotHarness.SHOTS.add(server("s35_verif_sol", 10, player -> {
            ServerLevel level = player.level();
            check("sol en planches (5 x 5)", 25L, count(level, new BlockPos(50, -61, 0), new BlockPos(54, -61, 4),
                    state -> state.is(Blocks.OAK_PLANKS)));
        }));

        // -- 4. combler un trou : la commande, les coins sur le bord ------------------------------------
        ShotHarness.SHOTS.add(server("s40_trou", 30, player -> {
            tool(player, new BlockPos(59, -61, -1), new BlockPos(64, -61, 4));
            look(player, 61.5, -59.0, -3.5, 0.0f, 45.0f);
            as(player, "bot chantier remplis terre");
        }));
        ShotHarness.SHOTS.add(server("s41_trou_comble", 60, player -> until(ShotSamples::idle)));
        ShotHarness.SHOTS.add(server("s42_verif_trou", 10, player -> {
            ServerLevel level = player.level();
            BlockPos a = new BlockPos(60, -63, 0);
            BlockPos b = new BlockPos(63, -61, 3);
            // la terre au jour se couvre d'herbe (les blocs voisins la gagnent) : elle compte
            check("trou comble de terre (4 x 4 x 3)", 48L, count(level, a, b,
                    state -> state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK)));
            check("plus de vide dans le trou", 0L, count(level, a, b, BlockState::isAir));
        }));

        // -- 5. la piece creuse : sol, murs, plafond, porte de son cote --------------------------------
        ShotHarness.SHOTS.add(server("s50_zone_piece", 20, player -> {
            tool(player, new BlockPos(70, -61, 0), new BlockPos(75, -61, 5));
            look(player, 72.5, -60.0, 9.5, 180.0f, 10.0f);
        }));
        ShotHarness.SHOTS.add(say("s51_ordre_piece", 200, BOT + ", fais une piece de 4 de haut en briques"));
        ShotHarness.SHOTS.add(say("s51b_tu_fais_quoi", 60, BOT + ", tu fais quoi ?"));
        ShotHarness.SHOTS.add(server("s52_piece_finie", 60, player -> until(ShotSamples::idle)));
        ShotHarness.SHOTS.add(server("s53_verif_piece", 10, player -> {
            ServerLevel level = player.level();
            int shell = 0;
            int shellWanted = 0;
            int empty = 0;
            int emptyWanted = 0;
            for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(70, -61, 0), new BlockPos(75, -57, 5))) {
                boolean door = pos.getX() == 72 && pos.getZ() == 5 && (pos.getY() == -60 || pos.getY() == -59);
                boolean edge = pos.getX() == 70 || pos.getX() == 75 || pos.getZ() == 0 || pos.getZ() == 5;
                boolean block = !door && (pos.getY() == -61 || pos.getY() == -57 || edge);
                BlockState state = level.getBlockState(pos);
                if (block) {
                    shellWanted++;
                    if (state.is(Blocks.BRICKS)) {
                        shell++;
                    }
                } else {
                    emptyWanted++;
                    if (state.isAir()) {
                        empty++;
                    }
                }
            }
            check("piece : sol, murs et plafond en briques", shellWanted, shell);
            check("piece : dedans et porte vides", emptyWanted, empty);
            look(player, 72.5, -59.0, 9.5, 180.0f, 5.0f);
        }));

        // -- 6. pas de verre : il attend, et s'arrete quand on le lui dit ------------------------------
        ShotHarness.SHOTS.add(server("s60_zone_verre", 10, player -> tool(player, new BlockPos(80, -61, 0),
                new BlockPos(84, -61, 4))));
        ShotHarness.SHOTS.add(say("s61_ordre_verre", 200, BOT + ", fais des murs en verre"));
        ShotHarness.SHOTS.add(server("s62_attend", 10, player -> {
            check("il attend le verre (toujours au chantier)", "SITE".equals(order(player)), order(player));
            check("rien de pose sans verre", 0L, count(player.level(), new BlockPos(80, -60, 0),
                    new BlockPos(84, -58, 4), state -> state.is(Blocks.GLASS)));
        }));
        ShotHarness.SHOTS.add(say("s63_arrete", 60, BOT + ", arrete le chantier"));
        ShotHarness.SHOTS.add(server("s64_arrete", 10, player -> check("chantier arrete", "FOLLOW".equals(
                order(player)), order(player))));

        // -- 7. les autres ordres restent les memes : « creuse » seul, « vide le coffre » ---------------
        ShotHarness.SHOTS.add(say("s70_creuse_seul", 60, BOT + ", creuse"));
        ShotHarness.SHOTS.add(server("s71_mineur", 10, player -> check("creuse seul : le mineur", "MINE".equals(
                order(player)), order(player))));
        ShotHarness.SHOTS.add(say("s72_suis", 60, BOT + ", suis-moi"));
        ShotHarness.SHOTS.add(say("s73_vide_coffre", 60, BOT + ", vide le coffre"));
        ShotHarness.SHOTS.add(server("s74_verif_ordres", 10, player -> check("vide le coffre : pas un chantier",
                "FOLLOW".equals(order(player)), order(player))));
    }

}
