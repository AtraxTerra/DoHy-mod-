package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.loyalty.DailyRewardScreen;
import fr.atraxterra.dohy.client.ui.screen.MenuScreen;
import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.palamod.botanist.TallMachineBlock;
import fr.atraxterra.dohy.palamod.loyalty.DailyRewards;
import fr.atraxterra.dohy.palamod.loyalty.GashaponBlockEntity;
import fr.atraxterra.dohy.palamod.loyalty.LoyaltyConfig;
import fr.atraxterra.dohy.palamod.loyalty.LoyaltyRarity;
import fr.atraxterra.dohy.palamod.loyalty.PalaLoyalty;
import fr.atraxterra.dohy.ui.menu.HubController;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Temporaire : PalaLoyalty (le Gashapon et ses tirages, le calendrier de fidelite, l'accueil). */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    /** Le coin d'essai, sur le monde plat (herbe a y = -61). */
    private static final int X = 40;
    private static final int Y = -60;
    private static final int Z = 40;
    private static final BlockPos GASHAPON = new BlockPos(X + 2, Y, Z + 4);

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

    /** Un ecran ouvert par le serveur ; la souris va ou on le dit, une fois l'ecran ouvert. */
    private static ShotHarness.Shot serverMenu(String name, int extra, Class<?> screen, double mouseX, double mouseY,
                                               Consumer<ServerPlayer> action) {
        ShotHarness.Shot base = server(name, extra, action);
        return new ShotHarness.Shot(name, () -> {
            net.minecraft.client.gui.screens.Screen opened = base.screen().get();
            // Un ecran qui s'ouvre recentre la souris : on la replace a chaque tick pendant une seconde.
            int[] parked = {0};
            ShotHarness.until = () -> {
                if (screen.isInstance(Minecraft.getInstance().gui.screen())) {
                    cursor(mouseX, mouseY);
                    return ++parked[0] >= 20;
                }
                return false;
            };
            return opened;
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

    /** Place la souris (en pixels de la fenetre), pour qu'aucune bulle ne cache l'ecran, ou pour en montrer une. */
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

    /** Pose une machine comme un joueur : la partie basse, puis la haute ({@code setPlacedBy}). */
    private static void place(ServerPlayer player, Block block, BlockPos pos, BlockState state) {
        ServerLevel level = (ServerLevel) player.level();
        level.setBlock(pos, state, Block.UPDATE_ALL);
        block.setPlacedBy(level, pos, state, player, new ItemStack(block.asItem()));
    }

    /** Un tour force, d'une rarete donnee (la methode du Gashapon est du paquet de la fidelite). */
    private static void spin(ServerPlayer player, LoyaltyRarity rarity, long money, List<LoyaltyConfig.Entry> items) {
        try {
            GashaponBlockEntity gashapon = (GashaponBlockEntity) player.level().getBlockEntity(GASHAPON);
            Method start = GashaponBlockEntity.class.getDeclaredMethod("start", ServerPlayer.class,
                    LoyaltyConfig.Prize.class);
            start.setAccessible(true);
            start.invoke(gashapon, player, new LoyaltyConfig.Prize(rarity, 1,
                    Identifier.withDefaultNamespace("chest"), money, items));
            LOG.info("dohy-shots: tour {} lance", rarity);
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: tour", e);
        }
    }

    private static LoyaltyConfig.Entry entry(String id, int count) {
        return new LoyaltyConfig.Entry(Identifier.parse(id), count);
    }

    private static int tokens(ServerPlayer player) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(PalaLoyalty.GOLD_TOKEN.get())) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static void calendar(ServerPlayer player, int day, long cycleStart, int claimed) {
        long today = ContractApi.today();
        player.setData(PalaLoyalty.CALENDAR.get(), new DailyRewards.State(day, cycleStart, today, claimed));
        LOG.info("dohy-shots: calendrier jour {} depuis {} (aujourd'hui {}), recuperes {}", day, cycleStart, today,
                Integer.toBinaryString(claimed));
    }

    private static void fidelite(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "fidelite");
    }

    /**
     * L'ecran du calendrier (470 x 334) en x4 sur 1920 x 1080 : echelle 0,75, origine (63,75 ; 9,75) en
     * unites de l'interface, soit 255 + 3 x, 39 + 3 y en pixels de la fenetre.
     */
    private static double cx(double designX) {
        return 255.0d + 3.0d * designX;
    }

    private static double cy(double designY) {
        return 39.0d + 3.0d * designY;
    }

    static void register() {
        ShotHarness.SHOTS.add(server("a0_depart", 80, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "difficulty peaceful");
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            command(player, "clear @a");
            look(player, X + 2.5, Y, Z + 8.5, 180.0f, 8.0f);
        }));
        ShotHarness.SHOTS.add(server("a1_terrain", 20, player -> {
            command(player, String.format("fill %d %d %d %d %d %d minecraft:air", X - 4, Y, Z - 4, X + 12, Y + 6,
                    Z + 12));
            command(player, String.format("fill %d %d %d %d %d %d minecraft:grass_block", X - 4, Y - 1, Z - 4, X + 12,
                    Y - 1, Z + 12));
        }));

        // -- Le Gashapon --------------------------------------------------------------------------
        ShotHarness.SHOTS.add(server("b1_gashapon", 60, player -> {
            Block gashapon = PalaLoyalty.GASHAPON.get();
            place(player, gashapon, GASHAPON, gashapon.defaultBlockState()
                    .setValue(TallMachineBlock.FACING, Direction.SOUTH));
            look(player, X + 2.5, Y, Z + 8.5, 180.0f, 8.0f);
        }));
        ShotHarness.SHOTS.add(server("b2_pres", 30, player -> look(player, X + 2.5, Y + 0.2, Z + 6.6, 180.0f, 10.0f)));
        ShotHarness.SHOTS.add(server("b3_trois_quarts", 30, player -> look(player, X + 5.3, Y + 0.4, Z + 7.3, 135.0f,
                12.0f)));
        ShotHarness.SHOTS.add(server("b4_dos", 30, player -> look(player, X + 2.5, Y + 0.4, Z - 0.6, 0.0f, 10.0f)));

        // Un vrai tour : une piece doree en main, en survie, un clic droit.
        ShotHarness.SHOTS.add(server("c1_tour", -6, player -> {
            look(player, X + 2.5, Y, Z + 8.5, 180.0f, 8.0f);
            player.setGameMode(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PalaLoyalty.GOLD_TOKEN.get(), 3));
            int before = tokens(player);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(GASHAPON), Direction.SOUTH, GASHAPON, false);
            var result = player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(),
                    InteractionHand.MAIN_HAND, hit);
            LOG.info("dohy-shots: clic = {}, pieces {} -> {}", result, before, tokens(player));
        }));
        // Un second clic pendant le tour : refuse (« Ce gashapon est deja utilise »).
        ShotHarness.SHOTS.add(server("c2_deja_utilise", -20, player -> {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(GASHAPON), Direction.SOUTH, GASHAPON, false);
            var result = player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(),
                    InteractionHand.MAIN_HAND, hit);
            LOG.info("dohy-shots: second clic = {}, pieces {}", result, tokens(player));
        }));
        ShotHarness.SHOTS.add(server("c3_tour_fini", 40, player -> LOG.info("dohy-shots: pieces {}", tokens(player))));
        // Sans piece : refuse (« Il te faut une piece doree »).
        ShotHarness.SHOTS.add(server("c4_sans_piece", -10, player -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(GASHAPON), Direction.SOUTH, GASHAPON, false);
            var result = player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                    hit);
            LOG.info("dohy-shots: clic sans piece = {}", result);
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }));

        // Les quatre ouvertures, une par rarete, au milieu de l'animation puis apres l'annonce.
        ShotHarness.SHOTS.add(server("d1_commune", -8, player -> spin(player, LoyaltyRarity.COMMON, 5000L,
                List.of())));
        ShotHarness.SHOTS.add(server("d1b_commune_fin", 45, player -> {
        }));
        ShotHarness.SHOTS.add(server("d2_rare", -8, player -> spin(player, LoyaltyRarity.RARE, 0L,
                List.of(entry("palamod:crate_key_amethyst", 1)))));
        ShotHarness.SHOTS.add(server("d2b_rare_fin", 45, player -> {
        }));
        ShotHarness.SHOTS.add(server("d3_epique", -8, player -> spin(player, LoyaltyRarity.EPIC, 0L,
                List.of(entry("palamod:endium_nugget", 1)))));
        ShotHarness.SHOTS.add(server("d3b_epique_fin", 45, player -> {
        }));
        ShotHarness.SHOTS.add(server("d4_legendaire", -10, player -> spin(player, LoyaltyRarity.LEGENDARY, 0L,
                List.of(entry("palamod:crate_key_saharia", 1)))));
        ShotHarness.SHOTS.add(server("d4b_legendaire_suite", -18, player -> {
        }));
        ShotHarness.SHOTS.add(server("d4c_jackpot", 30, player -> {
        }));

        // -- Le calendrier --------------------------------------------------------------------------
        long today = ContractApi.today();
        // Jour III ouvert, le I recupere : II et III a recuperer, IV a VII a venir.
        ShotHarness.SHOTS.add(serverMenu("e1_calendrier", 30, DailyRewardScreen.class, 4.0d, 4.0d, player -> {
            calendar(player, 3, ContractApi.today() - 2, 0b0000001);
            fidelite(player);
        }));
        // La souris sur le bouton du jour III : survol et bulle.
        ShotHarness.SHOTS.add(serverMenu("e2_survol", 30, DailyRewardScreen.class, cx(18 + 2 * 148 + 69),
                cy(92 + 51 + 7), DailyRewards::open));
        // Le jour III recupere, l'ecran ouvert : la carte s'illumine et passe au gris.
        ShotHarness.SHOTS.add(server("e3_recupere", -25, player -> DailyRewards.claim(player, 3)));
        ShotHarness.SHOTS.add(server("e4_apres", 20, player -> LOG.info("dohy-shots: pieces apres le jour III {}",
                tokens(player))));
        // Le septieme jour a recuperer, la souris sur son bouton.
        ShotHarness.SHOTS.add(serverMenu("e5_septieme", 30, DailyRewardScreen.class, cx(18 + 434 - 148 + 66),
                cy(262 + 32 + 8), player -> {
                    calendar(player, 7, ContractApi.today() - 6, 0b0111111);
                    DailyRewards.open(player);
                }));
        // Tout recupere.
        ShotHarness.SHOTS.add(serverMenu("e6_tout", 30, DailyRewardScreen.class, 4.0d, 4.0d, player -> {
            calendar(player, 7, ContractApi.today() - 6, 0b1111111);
            DailyRewards.open(player);
        }));
        // Un cycle qui finit dans deux jours : le jour III a venir, IV a VII hors delai.
        ShotHarness.SHOTS.add(serverMenu("e7_hors_delai", 30, DailyRewardScreen.class, 4.0d, 4.0d, player -> {
            calendar(player, 2, ContractApi.today() - 12, 0b0000001);
            DailyRewards.open(player);
        }));
        ShotHarness.SHOTS.add(client("e8_fermer", 10, () -> Minecraft.getInstance().gui.setScreen(null)));

        // -- L'accueil, et l'ouverture a la connexion ---------------------------------------------
        ShotHarness.SHOTS.add(serverMenu("f1_accueil", 40, MenuScreen.class, 4.0d, 4.0d, player -> {
            calendar(player, 4, ContractApi.today() - 3, 0b0000011);
            HubController.INSTANCE.open(player);
        }));
        ShotHarness.SHOTS.add(client("f2_fermer", 10, () -> Minecraft.getInstance().gui.setScreen(null)));
        // Comme a la connexion : l'ecran s'ouvre de lui-meme trois secondes plus tard.
        ShotHarness.SHOTS.add(new ShotHarness.Shot("g1_connexion", () -> {
            ShotHarness.Shot base = server("g1_connexion", 20, player -> {
                calendar(player, 5, ContractApi.today() - 4, 0b0000111);
                try {
                    Field pending = DailyRewards.class.getDeclaredField("PENDING");
                    pending.setAccessible(true);
                    @SuppressWarnings("unchecked")
                    Map<UUID, Integer> map = (Map<UUID, Integer>) pending.get(null);
                    map.put(player.getUUID(), player.tickCount + 60);
                    LOG.info("dohy-shots: ouverture a la connexion dans 60 ticks");
                } catch (ReflectiveOperationException e) {
                    LOG.error("dohy-shots: connexion", e);
                }
            });
            base.screen().get();
            int[] parked = {0};
            ShotHarness.until = () -> {
                if (Minecraft.getInstance().gui.screen() instanceof DailyRewardScreen) {
                    cursor(4.0d, 4.0d);
                    return ++parked[0] >= 20;
                }
                return false;
            };
            return null;
        }));
        LOG.info("dohy-shots: jour des contrats {}", today);
    }
}
