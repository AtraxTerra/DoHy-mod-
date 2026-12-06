package fr.atraxterra.dohy.client;

import appeng.api.inventories.InternalInventory;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartItem;
import appeng.api.parts.PartHelper;
import appeng.blockentity.AEBaseInvBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.agri.AgriMachineBlockEntity;
import fr.atraxterra.dohy.agri.DoHyAgri;
import fr.atraxterra.dohy.agri.machine.BigMachines;
import fr.atraxterra.dohy.compat.ae2.Ae2Cells;
import fr.atraxterra.dohy.contract.ActiveContract;
import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.contract.ContractConfig;
import fr.atraxterra.dohy.contract.ContractData;
import fr.atraxterra.dohy.contract.ContractType;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.guide.DoHyGuide;
import fr.atraxterra.dohy.guide.EncyclopediaMenu;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.guide.plan.Blueprint;
import fr.atraxterra.dohy.guide.plan.Blueprints;
import fr.atraxterra.dohy.guide.plan.PlanData;
import fr.atraxterra.dohy.guide.plan.PlanItem;
import fr.atraxterra.dohy.guide.plan.PlanMenu;
import fr.atraxterra.dohy.palamod.achievement.AchievementMenu;
import fr.atraxterra.dohy.palamod.achievement.Achievements;
import fr.atraxterra.dohy.ui.menu.ContractsController;
import fr.atraxterra.dohy.ui.menu.MenuController;
import fr.atraxterra.dohy.ui.view.UiNet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Temporaire : AE2 dans la progression (plan du reseau ME, succes, contrats a livrer), en jeu. */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    /** Le plan du biogenerateur, regard au nord : il s'etend vers le nord et l'est. */
    private static final BlockPos ANCHOR_BIOGEN = new BlockPos(400, -60, 300);
    /** Le plan de la chambre a vibrations, a cote. */
    private static final BlockPos ANCHOR_FUEL = new BlockPos(410, -60, 300);
    private static final int NORTH = Direction.NORTH.get2DDataValue();
    private static final String[] AE2_ACHIEVEMENTS = {"dohy.ae2.meteorite", "dohy.ae2.processors",
            "dohy.ae2.network", "dohy.ae2.cell.first", "dohy.ae2.cell.all"};

    private static long balanceBefore;
    private static BlockPos terminalPos;
    private static final java.util.Set<String> DONE_BEFORE = new java.util.HashSet<>();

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

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    /** Un clic sur une carte d'un menu, comme le client l'envoie. */
    private static void click(ServerPlayer player, MenuController menu, String key) {
        menu.handle(player, new UiNet.Action(menu.id(), "card", key, 0));
    }

    private static Blueprint blueprint() {
        return Blueprints.get("reseau_me");
    }

    private static PlanData anchored(int variant, BlockPos anchor) {
        return new PlanData("reseau_me", variant, java.util.Optional.of(
                new PlanData.Anchor("minecraft:overworld", anchor, NORTH)));
    }

    private static String census(ServerLevel level, PlanData data) {
        return PlanMenu.census(level, data).toString();
    }

    /** Pose les blocs exiges d'un plan, comme le joueur les poserait. */
    private static void build(ServerLevel level, PlanData data) {
        Blueprint.Variant variant = blueprint().variant(data.variant());
        PlanData.Anchor anchor = data.anchor().orElseThrow();
        for (Blueprint.Cell cell : variant.cells()) {
            Blueprint.Expect expect = cell.expect();
            if (!expect.required()) {
                continue;
            }
            BlockPos pos = Blueprint.place(anchor.pos(), anchor.quarter(), cell.x(), cell.y(), cell.z());
            BlockState state = expect.block().defaultBlockState();
            if (expect.block() == DoHyAgri.BIOGENERATOR.get()) {
                // Comme a la pose a la main : deploye, tourne vers le joueur (au sud).
                state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)
                        .setValue(BigMachines.FORMED, true);
            }
            level.setBlock(pos, state, Block.UPDATE_ALL);
        }
    }

    private static BlockPos cellOf(PlanData data, String blockId) {
        Blueprint.Variant variant = blueprint().variant(data.variant());
        PlanData.Anchor anchor = data.anchor().orElseThrow();
        for (Blueprint.Cell cell : variant.cells()) {
            if (cell.expect().required() && cell.expect().block() != null
                    && BuiltInRegistries.BLOCK.getKey(cell.expect().block()).toString().equals(blockId)) {
                return Blueprint.place(anchor.pos(), anchor.quarter(), cell.x(), cell.y(), cell.z());
            }
        }
        return null;
    }

    private static String network(ServerLevel level, BlockPos drive) {
        if (drive == null || !(level.getBlockEntity(drive) instanceof DriveBlockEntity be)) {
            return "pas de lecteur en " + drive;
        }
        var node = be.getMainNode();
        return "alimente=" + node.isPowered() + " en ligne=" + node.isOnline();
    }

    private static boolean online(ServerLevel level, BlockPos drive) {
        return drive != null && level.getBlockEntity(drive) instanceof DriveBlockEntity be
                && be.getMainNode().isOnline();
    }

    private static ContractConfig.Entry entry(String id) {
        for (ContractConfig.Entry entry : ContractConfig.config().daily().pool()) {
            if (entry.id().equals(id)) {
                return entry;
            }
        }
        return null;
    }

    private static ActiveContract daily(ServerPlayer player, String id) {
        for (ActiveContract contract : ContractApi.data(player).daily()) {
            if (contract.id().equals(id)) {
                return contract;
            }
        }
        return null;
    }

    private static int count(ServerPlayer player, Item item) {
        int total = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    static void register() {
        ShotHarness.SHOTS.add(server("p0_depart", 80, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            player.setGameMode(GameType.SURVIVAL);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            command(player, "gamerule doMobSpawning false");
            player.getInventory().clearContent();
            tp(player, 405.5d, -60.0d, 309.5d, 180.0f, 22.0f);
            Blueprint blueprint = blueprint();
            if (blueprint == null) {
                LOG.info("dohy-shots: PLAN reseau_me absent");
                return;
            }
            for (Blueprint.Variant variant : blueprint.variants()) {
                LOG.info("dohy-shots: PLAN variante {} : {} blocs, {} x {} x {}, materiel {}", variant.label(),
                        variant.required(), variant.width(), variant.depth(), variant.height(),
                        variant.materials().keySet().stream().map(Blueprint.Expect::label).toList());
            }
            ContractConfig.Entry silicon = entry("deliver_silicon");
            ContractConfig.Entry processors = entry("deliver_processors");
            LOG.info("dohy-shots: CONTRATS {} quotidiens, livrer silicium={} processeurs={}",
                    ContractConfig.config().daily().pool().size(), silicon != null && silicon.available(),
                    processors != null && processors.available());
        }));
        ShotHarness.SHOTS.add(server("p1_menu_plan", 40, player -> {
            command(player, "fill 394 -60 294 416 -55 302 air");
            player.getInventory().setItem(0, PlanItem.of("reseau_me", 0));
            player.getInventory().setSelectedSlot(0);
            PlanMenu.open(player, InteractionHand.MAIN_HAND);
            click(player, PlanMenu.INSTANCE, "var:1");
            LOG.info("dohy-shots: MENU plan ouvert, variante {}", PlanItem.data(player.getMainHandItem()).variant());
        }));
        ShotHarness.SHOTS.add(server("p2_hologramme", 60, player -> {
            UiNet.close(player);
            ServerLevel level = (ServerLevel) player.level();
            // Le plan du biogenerateur en main, celui de la chambre dans le sac : les deux se dessinent.
            ItemStack biogen = PlanItem.of("reseau_me", 1);
            biogen.set(DoHyGuide.PLAN_DATA.get(), anchored(1, ANCHOR_BIOGEN));
            ItemStack fuel = PlanItem.of("reseau_me", 0);
            fuel.set(DoHyGuide.PLAN_DATA.get(), anchored(0, ANCHOR_FUEL));
            player.getInventory().setItem(0, biogen);
            player.getInventory().setItem(1, fuel);
            LOG.info("dohy-shots: HOLOGRAMME avant : biogenerateur {} ; chambre {}",
                    census(level, anchored(1, ANCHOR_BIOGEN)), census(level, anchored(0, ANCHOR_FUEL)));
        }));
        ShotHarness.SHOTS.add(server("p3_bati", 240, player -> {
            ServerLevel level = (ServerLevel) player.level();
            PlanData biogenPlan = anchored(1, ANCHOR_BIOGEN);
            PlanData fuelPlan = anchored(0, ANCHOR_FUEL);
            build(level, biogenPlan);
            build(level, fuelPlan);
            BlockPos controller = cellOf(biogenPlan, "dohy:biogenerator");
            if (controller != null && level.getBlockEntity(controller) instanceof AgriMachineBlockEntity machine) {
                int taken = machine.insert(new ItemStack(Items.WHEAT, 64));
                LOG.info("dohy-shots: BATI biogenerateur nourri de {} bles", taken);
            } else {
                LOG.info("dohy-shots: BATI pas de biogenerateur en {}", controller);
            }
            BlockPos chamber = cellOf(fuelPlan, "ae2:vibration_chamber");
            if (chamber != null && level.getBlockEntity(chamber) instanceof AEBaseInvBlockEntity be) {
                InternalInventory inventory = be.getInternalInventory();
                ItemStack left = inventory.addItems(new ItemStack(Items.COAL, 32));
                LOG.info("dohy-shots: BATI chambre nourrie de {} charbons", 32 - left.getCount());
            } else {
                LOG.info("dohy-shots: BATI pas de chambre en {}", chamber);
            }
            LOG.info("dohy-shots: BATI apres : biogenerateur {} ; chambre {}", census(level, biogenPlan),
                    census(level, fuelPlan));
        }));
        ShotHarness.SHOTS.add(server("p4_reseau", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            PlanData biogenPlan = anchored(1, ANCHOR_BIOGEN);
            PlanData fuelPlan = anchored(0, ANCHOR_FUEL);
            BlockPos driveB = cellOf(biogenPlan, "ae2:drive");
            BlockPos driveF = cellOf(fuelPlan, "ae2:drive");
            BlockPos controller = cellOf(biogenPlan, "dohy:biogenerator");
            String biogen = controller != null && level.getBlockEntity(controller) instanceof AgriMachineBlockEntity m
                    ? m.fuelReport() : "absent";
            LOG.info("dohy-shots: RESEAU biogenerateur : {} ; {}", network(level, driveB), biogen);
            LOG.info("dohy-shots: RESEAU chambre a vibrations : {}", network(level, driveF));
            Map<Blueprint.Status, Integer> b = PlanMenu.census(level, biogenPlan);
            Map<Blueprint.Status, Integer> f = PlanMenu.census(level, fuelPlan);
            boolean complete = b.getOrDefault(Blueprint.Status.CORRECT, 0) == blueprint().variant(1).required()
                    && f.getOrDefault(Blueprint.Status.CORRECT, 0) == blueprint().variant(0).required()
                    && !b.containsKey(Blueprint.Status.WRONG) && !f.containsKey(Blueprint.Status.WRONG);
            LOG.info("dohy-shots: VERDICT plan {}", complete && online(level, driveB) && online(level, driveF)
                    ? "OK" : "ECHEC");
        }));
        ShotHarness.SHOTS.add(server("p5_borne", 80, player -> {
            ServerLevel level = (ServerLevel) player.level();
            Achievements.check(player);
            balanceBefore = Economy.balance(player);
            DONE_BEFORE.clear();
            for (fr.atraxterra.dohy.palamod.achievement.Achievement each : Achievements.catalogue()) {
                if (Achievements.data(player).isDone(each.id())) {
                    DONE_BEFORE.add(each.id());
                }
            }
            // Les objets des succes, dans le sac (les plans restent en cases 0 et 1).
            String[] ids = {"ae2:sky_stone_block", "ae2:silicon_press", "ae2:logic_processor",
                    "ae2:calculation_processor", "ae2:engineering_processor", "ae2:drive", "ae2:terminal"};
            int slot = 9;
            for (String id : ids) {
                player.getInventory().setItem(slot++, new ItemStack(item(id)));
            }
            for (Ae2Cells.Tier tier : Ae2Cells.TIERS) {
                player.getInventory().setItem(slot++, new ItemStack(tier.cell().get()));
            }
            // Une borne sur un cable, sur le lecteur du biogenerateur, tournee vers le joueur.
            BlockPos drive = cellOf(anchored(1, ANCHOR_BIOGEN), "ae2:drive");
            terminalPos = drive.above();
            tp(player, terminalPos.getX() + 0.5d, -60.0d, terminalPos.getZ() + 2.5d, 180.0f, 10.0f);
            IPart cable = PartHelper.setPart(level, terminalPos, null, player,
                    (IPartItem<?>) item("ae2:fluix_glass_cable"));
            IPart terminal = PartHelper.setPart(level, terminalPos, Direction.SOUTH, player,
                    (IPartItem<?>) item("ae2:terminal"));
            LOG.info("dohy-shots: BORNE cable={} borne={}", cable != null, terminal != null);
        }));
        // Le client doit d'abord recevoir le bloc de cable, sinon il refuse d'ouvrir la borne.
        ShotHarness.SHOTS.add(server("p5b_borne_ouverte", 80, player -> {
            ServerLevel level = (ServerLevel) player.level();
            IPart terminal = PartHelper.getPart(level, terminalPos, Direction.SOUTH);
            if (terminal != null) {
                terminal.onUseWithoutItem(player, Vec3.atCenterOf(terminalPos));
            }
            LOG.info("dohy-shots: BORNE ecran serveur {}", player.containerMenu.getClass().getName());
        }));
        ShotHarness.SHOTS.add(server("p6_attente", 160, player ->
                LOG.info("dohy-shots: ATTENTE borne en ligne vue={} ecran {}",
                        Achievements.data(player).counter(Achievements.AE2_ONLINE_TERMINAL),
                        player.containerMenu.getClass().getName())));
        ShotHarness.SHOTS.add(server("p7_succes", 60, player -> {
            player.closeContainer();
            Achievements.check(player);
            List<String> missing = new ArrayList<>();
            for (String id : AE2_ACHIEVEMENTS) {
                if (!Achievements.data(player).isDone(id)) {
                    missing.add(id);
                }
            }
            // Les primes de tous les succes valides depuis la borne (le solde peut en valider d'autres).
            long expected = 0L;
            List<String> fresh = new ArrayList<>();
            for (fr.atraxterra.dohy.palamod.achievement.Achievement each : Achievements.catalogue()) {
                if (Achievements.data(player).isDone(each.id()) && !DONE_BEFORE.contains(each.id())) {
                    fresh.add(each.id());
                    expected += each.reward();
                }
            }
            long gained = Economy.balance(player) - balanceBefore;
            LOG.info("dohy-shots: SUCCES manquants {} ; nouveaux {} ; argent gagne {} (attendu {})", missing, fresh,
                    gained, expected);
            LOG.info("dohy-shots: VERDICT succes {}", missing.isEmpty() && gained == expected ? "OK" : "ECHEC");
            AchievementMenu.INSTANCE.open(player);
            click(player, AchievementMenu.INSTANCE, "cat5");
        }));
        ShotHarness.SHOTS.add(server("p8_contrats", 60, player -> {
            UiNet.close(player);
            ContractApi.rollIfDue(player);
            ContractData data = ContractApi.data(player);
            List<ActiveContract> chosen = new ArrayList<>();
            chosen.add(ActiveContract.of(entry("deliver_silicon"), false));
            chosen.add(ActiveContract.of(entry("deliver_processors"), false));
            chosen.add(ActiveContract.of(entry("smelt"), false));
            data.setDaily(chosen);
            data.setDailyPeriod(ContractApi.today());
            for (int slot = 9; slot < 36; slot++) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
            }
            player.getInventory().setItem(9, new ItemStack(item("ae2:silicon"), 40));
            balanceBefore = Economy.balance(player);
            ContractsController.INSTANCE.open(player);
            LOG.info("dohy-shots: CONTRATS poses : {}", data.daily().stream().map(ActiveContract::id).toList());
        }));
        ShotHarness.SHOTS.add(server("p9_livraison", 60, player -> {
            Item silicon = item("ae2:silicon");
            String refusalEmpty = ContractApi.deliver(player, "deliver_processors");
            click(player, ContractsController.INSTANCE, "deliver:deliver_silicon");
            ActiveContract first = daily(player, "deliver_silicon");
            LOG.info("dohy-shots: LIVRAISON 40 silicium : {} / {}, reste en main {}", first.progress(), first.amount(),
                    count(player, silicon));
            player.getInventory().setItem(10, new ItemStack(silicon, 30));
            click(player, ContractsController.INSTANCE, "deliver:deliver_silicon");
            ActiveContract second = daily(player, "deliver_silicon");
            long reward = ContractApi.rewardFor(player, second);
            long afterSilicon = Economy.balance(player) - balanceBefore;
            LOG.info("dohy-shots: LIVRAISON +30 silicium : {} / {} fait={}, silicium restant {} (attendu 6), "
                            + "argent {} (attendu {})", second.progress(), second.amount(), second.done(),
                    count(player, silicon), afterSilicon, reward);
            player.getInventory().setItem(11, new ItemStack(item("ae2:logic_processor"), 5));
            player.getInventory().setItem(12, new ItemStack(item("ae2:calculation_processor"), 5));
            player.getInventory().setItem(13, new ItemStack(item("ae2:engineering_processor"), 6));
            player.getInventory().setItem(14, new ItemStack(Items.REDSTONE, 7));
            click(player, ContractsController.INSTANCE, "deliver:deliver_processors");
            ActiveContract processors = daily(player, "deliver_processors");
            String refusalDone = ContractApi.deliver(player, "deliver_silicon");
            String refusalOther = ContractApi.deliver(player, "smelt");
            long total = Economy.balance(player) - balanceBefore;
            LOG.info("dohy-shots: LIVRAISON processeurs : {} / {} fait={}, restants {} {} {}, redstone {}",
                    processors.progress(), processors.amount(), processors.done(),
                    count(player, item("ae2:logic_processor")), count(player, item("ae2:calculation_processor")),
                    count(player, item("ae2:engineering_processor")), count(player, Items.REDSTONE));
            LOG.info("dohy-shots: LIVRAISON refus : sac vide '{}' ; deja rempli '{}' ; pas a livrer '{}' ; "
                    + "argent total {}", refusalEmpty, refusalDone, refusalOther, total);
            boolean ok = second.done() && processors.done() && count(player, silicon) == 6
                    && afterSilicon == reward && total == 2 * reward && count(player, Items.REDSTONE) == 7
                    && refusalEmpty != null && refusalDone != null && refusalOther != null
                    && daily(player, "smelt").kind() == ContractType.SMELT;
            LOG.info("dohy-shots: VERDICT contrats {}", ok ? "OK" : "ECHEC");
            ContractsController.INSTANCE.open(player);
        }));
        ShotHarness.SHOTS.add(server("p10_fiche", 60, player -> {
            UiNet.close(player);
            EncyclopediaMenu.openEntry(player, "ae2");
        }));
        ShotHarness.SHOTS.add(server("p11_vue", 60, player -> {
            UiNet.close(player);
            tp(player, 405.5d, -60.0d, 309.5d, 180.0f, 22.0f);
            LOG.info("dohy-shots: VUE fin, borne en {}", terminalPos);
        }));
    }
}
