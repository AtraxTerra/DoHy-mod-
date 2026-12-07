package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.contract.ActiveContract;
import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.contract.ContractConfig;
import fr.atraxterra.dohy.contract.ContractData;
import fr.atraxterra.dohy.contract.ContractType;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.economy.price.Prices;
import fr.atraxterra.dohy.guide.EncyclopediaMenu;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.guide.plan.Blueprint;
import fr.atraxterra.dohy.guide.plan.Blueprints;
import fr.atraxterra.dohy.guide.plan.PlanData;
import fr.atraxterra.dohy.guide.plan.PlanMenu;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.mine.Landes;
import fr.atraxterra.dohy.noel.DoHyNoel;
import fr.atraxterra.dohy.noel.NewYear;
import fr.atraxterra.dohy.palamod.achievement.AchievementMenu;
import fr.atraxterra.dohy.palamod.achievement.Achievements;
import fr.atraxterra.dohy.palamod.alchemist.CauldronCoreBlock;
import fr.atraxterra.dohy.palamod.alchemist.PalaAlchemist;
import fr.atraxterra.dohy.palamod.fluid.PalaFluids;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.SpawnChristmas;
import fr.atraxterra.dohy.ui.menu.ContractsController;
import fr.atraxterra.dohy.ui.menu.MenuController;
import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.util.RealClock;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * Temporaire : le lot du 2026-12-07. Le muguet dans le chaudron ; les Landes preparees a cote (la
 * duree des ticks) ; les explosions de NTM sous les protections ; NTM dans la progression (plan
 * bati, courant, succes, contrats) ; le Nouvel An (horloge decalee). NTM n'est pas dans la
 * compilation de DoHy : ses classes s'appellent par reflexion.
 */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    // Le chaudron : son coeur sur le sol du monde plat.
    private static final BlockPos CORE = new BlockPos(300, -60, 300);
    private static long xpBefore;

    // Les ticks du serveur : le plus long, et ceux de plus d'une demi-seconde.
    private static volatile long tickStart;
    private static volatile long maxTick;
    private static volatile int slowTicks;
    private static long windowStart;
    private static boolean listening;
    private static long remiseAt;
    // Le fil du serveur, echantillonne pendant un tick de plus de 0,8 s : qui le bloque.
    private static volatile Thread serverThread;
    private static volatile boolean inTick;
    private static volatile boolean sampling;

    // Les explosions : un cube de pierre a la surface, un autre dans la dimension du spawn.
    private static final BlockPos BLAST = new BlockPos(500, -57, 300);
    private static final BlockPos SPAWN_BLAST = new BlockPos(3000, 120, 3000);

    // NTM : le plan, les succes, les contrats.
    private static final BlockPos PLAN_ANCHOR = new BlockPos(600, -60, 300);
    private static final String[] NTM_ACHIEVEMENTS = {"dohy.ntm.power", "dohy.ntm.oil", "dohy.ntm.pile",
            "dohy.ntm.rbmk", "dohy.ntm.fusion"};
    private static final List<String> DONE_BEFORE = new ArrayList<>();
    private static long balanceBefore;

    // Le Nouvel An.
    private static long yearBalance;

    private ShotSamples() {
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return serverUntil(name, extra, null, action);
    }

    /** Une capture qui attend {@code until} (s'il est donne), apres l'action sur le serveur. */
    private static ShotHarness.Shot serverUntil(String name, int extra, BooleanSupplier until,
                                                Consumer<ServerPlayer> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            ShotHarness.until = until;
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

    private static void tp(ServerPlayer player, String dimension, double x, double y, double z, float yaw,
                           float pitch) {
        command(player, String.format(java.util.Locale.ROOT, "execute in %s run tp %s %.2f %.2f %.2f %.1f %.1f",
                dimension, player.getName().getString(), x, y, z, yaw, pitch));
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    private static void click(ServerPlayer player, MenuController menu, String key) {
        menu.handle(player, new UiNet.Action(menu.id(), "card", key, 0));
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

    // -- Le chaudron ---------------------------------------------------------------------------------

    private static void cauldron(ServerLevel level) {
        BlockPos.betweenClosed(CORE.offset(-4, 0, -4), CORE.offset(4, 4, 4))
                .forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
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

    // -- Les ticks et les Landes ----------------------------------------------------------------------------

    private static void listen() {
        if (listening) {
            return;
        }
        listening = true;
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> {
            serverThread = Thread.currentThread();
            tickStart = System.nanoTime();
            inTick = true;
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            inTick = false;
            long took = System.nanoTime() - tickStart;
            if (took > maxTick) {
                maxTick = took;
            }
            if (took > 500_000_000L) {
                slowTicks++;
            }
        });
        Thread sampler = new Thread(ShotSamples::sample, "dohy-shots-echantillons");
        sampler.setDaemon(true);
        sampler.start();
    }

    private static void sample() {
        long lastLog = 0L;
        int logged = 0;
        while (true) {
            try {
                Thread.sleep(200L);
            } catch (InterruptedException e) {
                return;
            }
            Thread thread = serverThread;
            long now = System.nanoTime();
            if (!sampling || thread == null || !inTick || now - tickStart < 800_000_000L || now - lastLog < 700_000_000L
                    || logged > 40) {
                continue;
            }
            lastLog = now;
            logged++;
            StringBuilder text = new StringBuilder();
            StackTraceElement[] stack = thread.getStackTrace();
            for (int i = 0; i < Math.min(stack.length, 60); i++) {
                text.append("\n    at ").append(stack[i]);
            }
            LOG.info("dohy-shots: GEL tick de {} ms en cours, fil du serveur :{}", (now - tickStart) / 1_000_000L, text);
        }
    }

    private static void window() {
        maxTick = 0L;
        slowTicks = 0;
        windowStart = System.nanoTime();
    }

    private static String windowReport() {
        return String.format(java.util.Locale.ROOT, "tick le plus long %d ms, %d tick(s) de plus de 500 ms, en %.1f s",
                maxTick / 1_000_000L, slowTicks, (System.nanoTime() - windowStart) / 1.0e9d);
    }

    private static Object landes(String field) throws ReflectiveOperationException {
        Field f = Landes.class.getDeclaredField(field);
        f.setAccessible(true);
        return f.get(null);
    }

    private static long landesPeriod() throws ReflectiveOperationException {
        Method method = Landes.class.getDeclaredMethod("period");
        method.setAccessible(true);
        return (long) method.invoke(null);
    }

    private static Object fieldOf(String name) {
        try {
            return landes(name);
        } catch (ReflectiveOperationException e) {
            return "illisible";
        }
    }

    private static boolean landesReady() {
        try {
            return (long) landes("preparing") == Long.MIN_VALUE && landes("arrival") != null
                    && (long) landes("arrivalPeriod") == landesPeriod();
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static String landesState() {
        try {
            return "tranche " + landesPeriod() + ", en preparation " + ((long) landes("preparing") != Long.MIN_VALUE)
                    + " (essai " + landes("probe") + "), plateforme " + landes("arrival") + " de la tranche "
                    + landes("arrivalPeriod");
        } catch (ReflectiveOperationException e) {
            return "illisible : " + e;
        }
    }

    // -- Les explosions de NTM ---------------------------------------------------------------------------

    private static void cube(ServerLevel level, BlockPos center) {
        BlockPos.betweenClosed(center.offset(-3, -3, -3), center.offset(3, 3, 3))
                .forEach(pos -> level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL));
    }

    private static int stones(ServerLevel level, BlockPos center) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, -3, -3), center.offset(3, 3, 3))) {
            if (level.getBlockState(pos).is(Blocks.STONE)) {
                count++;
            }
        }
        return count;
    }

    /** Une explosion « standard » de NTM ({@code ComposableExplosion}), comme celle d'une mine. */
    private static String ntmBlast(ServerLevel level, BlockPos at, float size) {
        try {
            ClassLoader loader = BuiltInRegistries.BLOCK.getValue(Identifier.parse("hbm:cable")).getClass()
                    .getClassLoader();
            Class<?> type = Class.forName("com.hbm.explosion.vanillant.ComposableExplosion", true, loader);
            Object blast = type.getConstructor(Level.class, double.class, double.class, double.class, float.class,
                    Entity.class).newInstance(level, at.getX() + 0.5d, at.getY() + 0.5d, at.getZ() + 0.5d, size, null);
            type.getMethod("standard").invoke(blast);
            Object result = type.getMethod("explode").invoke(blast);
            return "explosion faite (" + result + ")";
        } catch (Throwable t) {
            LOG.error("dohy-shots: EXPLOSION en echec", t);
            Throwable cause = t instanceof java.lang.reflect.InvocationTargetException wrapped ? wrapped.getCause() : t;
            return "ECHEC " + cause;
        }
    }

    // -- La centrale NTM ------------------------------------------------------------------------------------

    private static PlanData ntmPlan() {
        return new PlanData("centrale_ntm", 0, Optional.of(new PlanData.Anchor("minecraft:overworld", PLAN_ANCHOR,
                Direction.NORTH.get2DDataValue())));
    }

    private static Method assembled(Block block) {
        try {
            return block.getClass().getMethod("placeAssembled", LevelAccessor.class, BlockPos.class, Direction.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /**
     * Le plan bati comme le joueur le ferait : les machines de NTM posees face a lui (il regarde vers
     * l'avant du plan), puis les cables.
     */
    private static void buildNtm(ServerLevel level, PlanData data) throws ReflectiveOperationException {
        Blueprint.Variant variant = Blueprints.get("centrale_ntm").variant(0);
        PlanData.Anchor anchor = data.anchor().orElseThrow();
        Direction facing = Direction.from2DDataValue(anchor.quarter()).getOpposite();
        for (int pass = 0; pass < 2; pass++) {
            for (Blueprint.Cell cell : variant.cells()) {
                if (!cell.expect().required()) {
                    continue;
                }
                BlockPos pos = Blueprint.place(anchor.pos(), anchor.quarter(), cell.x(), cell.y(), cell.z());
                Block block = cell.expect().block();
                Method method = assembled(block);
                if (pass == 0 && method != null) {
                    method.invoke(block, level, pos, facing);
                } else if (pass == 1 && method == null) {
                    level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
    }

    private static BlockPos ntmCell(PlanData data, String id) {
        Blueprint.Variant variant = Blueprints.get("centrale_ntm").variant(0);
        PlanData.Anchor anchor = data.anchor().orElseThrow();
        for (Blueprint.Cell cell : variant.cells()) {
            if (cell.expect().required() && cell.expect().block() != null
                    && BuiltInRegistries.BLOCK.getKey(cell.expect().block()).toString().equals(id)) {
                return Blueprint.place(anchor.pos(), anchor.quarter(), cell.x(), cell.y(), cell.z());
            }
        }
        return null;
    }

    private static Object field(Object target, String name) {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field f = type.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException ignored) {
                // la classe du dessus
            } catch (ReflectiveOperationException e) {
                return "illisible " + e;
            }
        }
        return "absent";
    }

    private static Object call(Object target, String name) {
        try {
            return target.getClass().getMethod(name).invoke(target);
        } catch (ReflectiveOperationException e) {
            return "absent " + e;
        }
    }

    /** Met une pile dans la case d'une machine de NTM (son inventaire {@code inventory}). */
    private static String slot(BlockEntity be, int slot, ItemStack stack) {
        Object inventory = field(be, "inventory");
        for (String name : new String[] {"set", "setItem", "setStackInSlot"}) {
            try {
                inventory.getClass().getMethod(name, int.class, ItemStack.class).invoke(inventory, slot, stack);
                be.setChanged();
                return name + " sur " + inventory.getClass().getSimpleName();
            } catch (NoSuchMethodException ignored) {
                // le nom suivant
            } catch (ReflectiveOperationException e) {
                return "echec " + e;
            }
        }
        return "pas d'inventaire (" + inventory + ")";
    }

    private static String around(ServerLevel level, BlockPos anchor) {
        StringBuilder text = new StringBuilder();
        for (BlockPos pos : BlockPos.betweenClosed(anchor.offset(-3, 0, -12), anchor.offset(3, 2, 2))) {
            var key = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
            if (key.getNamespace().equals("hbm")) {
                text.append(' ').append(key.getPath()).append('@').append(pos.getX() - anchor.getX()).append(',')
                        .append(pos.getY() - anchor.getY()).append(',').append(pos.getZ() - anchor.getZ());
            }
        }
        return text.toString();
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

    // -- Le Nouvel An -----------------------------------------------------------------------------------------

    private static void clock(LocalDateTime target) {
        try {
            Field f = NewYear.class.getDeclaredField("forcedShift");
            f.setAccessible(true);
            f.set(null, target == null ? null : Duration.between(LocalDateTime.now(RealClock.zone()), target));
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: horloge", e);
        }
    }

    private static LocalDateTime yearNow() {
        try {
            Method method = NewYear.class.getDeclaredMethod("now");
            method.setAccessible(true);
            return (LocalDateTime) method.invoke(null);
        } catch (ReflectiveOperationException e) {
            return LocalDateTime.MIN;
        }
    }

    private static boolean giftNow(ServerPlayer player, boolean tell) {
        try {
            Method method = NewYear.class.getDeclaredMethod("gift", ServerPlayer.class, LocalDateTime.class,
                    boolean.class);
            method.setAccessible(true);
            return (boolean) method.invoke(null, player, yearNow(), tell);
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: cadeau", e);
            return false;
        }
    }

    private static int rockets(ServerLevel level, BlockPos foot) {
        return level.getEntitiesOfClass(FireworkRocketEntity.class, new AABB(foot).inflate(40.0d, 80.0d, 40.0d))
                .size();
    }

    static void register() {
        // ---------------------------------------------------------------- le muguet
        ShotHarness.SHOTS.add(server("m0_depart", 40, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "difficulty peaceful");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            player.setGameMode(GameType.CREATIVE);
            player.getInventory().clearContent();
            tp(player, "minecraft:overworld", 300.5d, -55.5d, 309.5d, 180.0f, 28.0f);
            listen();
        }));
        ShotHarness.SHOTS.add(server("m1_fleurs_jetees", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            player.setGameMode(GameType.SURVIVAL);
            cauldron(level);
            JobApi.grantLevels(player, Job.ALCHEMIST, 30);
            drop(level, Items.LILY_OF_THE_VALLEY, 16, -0.6d);
            drop(level, Items.WITHER_ROSE, 4, 0.6d);
            xpBefore = JobApi.xp(player, Job.ALCHEMIST);
            LOG.info("dohy-shots: CHAUDRON forme={} alchimiste niveau {} xp {} ; muguets={} roses={}",
                    level.getBlockState(CORE).getValue(CauldronCoreBlock.FORMED), JobApi.level(player, Job.ALCHEMIST),
                    xpBefore, remaining(level, Items.LILY_OF_THE_VALLEY), remaining(level, Items.WITHER_ROSE));
        }));
        ShotHarness.SHOTS.add(server("m2_proche", 80, player ->
                tp(player, "minecraft:overworld", 300.5d, -57.0d, 304.2d, 180.0f, 42.0f)));
        ShotHarness.SHOTS.add(server("m3_bilan", 10, player -> {
            ServerLevel level = (ServerLevel) player.level();
            long xp = JobApi.xp(player, Job.ALCHEMIST);
            int muguets = remaining(level, Items.LILY_OF_THE_VALLEY);
            int roses = remaining(level, Items.WITHER_ROSE);
            LOG.info("dohy-shots: MUGUET restants={} (16 jetes) roses restantes={} (4 jetees, temoin) xp {} -> {} (+{})",
                    muguets, roses, xpBefore, xp, xp - xpBefore);
            LOG.info("dohy-shots: VERDICT muguet {}", muguets == 0 && roses == 4 && xp > xpBefore ? "OK" : "ECHEC");
            for (var row : fr.atraxterra.dohy.job.JobXpGuide.rows(player, Job.ALCHEMIST)) {
                if (row.title().contains("chaudron")) {
                    LOG.info("dohy-shots: GUIDE {} | {} | {}", row.title(), row.detail(), String.join(" / ",
                            row.lines()));
                }
            }
            player.setGameMode(GameType.CREATIVE);
        }));

        // ---------------------------------------------------------------- les Landes
        ShotHarness.SHOTS.add(serverUntil("l0_landes_demarrage", 20, ShotSamples::landesReady, player -> {
            command(player, "fallendor admin landes info");
            LOG.info("dohy-shots: LANDES au demarrage : {}", landesState());
        }));
        ShotHarness.SHOTS.add(server("l1_remise", 10, player -> {
            sampling = true;
            LOG.info("dohy-shots: LANDES avant la remise : {}", landesState());
            window();
            remiseAt = System.nanoTime();
            command(player, "fallendor admin landes remise");
        }));
        ShotHarness.SHOTS.add(serverUntil("l2_preparee", 10, ShotSamples::landesReady, player ->
                LOG.info("dohy-shots: LANDES remise faite, attente de la plateforme : {}", landesState())));
        // La plateforme posee, on attend que son ticket se rende et que ses chunks se dechargent.
        ShotHarness.SHOTS.add(server("l3_plateforme_posee", 500, player ->
                LOG.info("dohy-shots: LANDES zone neuve preparee en {} s ; {} ; {}",
                        String.format(java.util.Locale.ROOT, "%.1f", (System.nanoTime() - remiseAt) / 1.0e9d),
                        windowReport(), landesState())));
        ShotHarness.SHOTS.add(server("l3b_entree", 10, player -> {
            ServerLevel level = Landes.level(player.level().getServer());
            BlockPos pad;
            try {
                pad = (BlockPos) landes("arrival");
            } catch (ReflectiveOperationException e) {
                pad = BlockPos.ZERO;
            }
            LOG.info("dohy-shots: LANDES avant l'entree : chunk de la plateforme charge={} ticket tenu={}",
                    level.getChunkSource().getChunkNow(pad.getX() >> 4, pad.getZ() >> 4) != null, fieldOf("holding"));
            window();
            remiseAt = System.nanoTime();
            long start = System.nanoTime();
            Landes.enter(player);
            LOG.info("dohy-shots: LANDES entree demandee en {} ms, aux Landes={}", (System.nanoTime() - start) / 1_000_000L,
                    Landes.inLandes(player));
        }));
        ShotHarness.SHOTS.add(serverUntil("l3c_arrivee", 120, () -> {
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            return server != null && !server.getPlayerList().getPlayers().isEmpty()
                    && Landes.inLandes(server.getPlayerList().getPlayers().get(0));
        }, player -> LOG.info("dohy-shots: LANDES attente de l'arrivee (plateforme dechargee)")));
        ShotHarness.SHOTS.add(server("l4_attente", 10, player -> {
            LOG.info("dohy-shots: LANDES apres l'entree, arrivee {} s apres la demande (chunks autour du joueur) : {}",
                    String.format(java.util.Locale.ROOT, "%.1f", (System.nanoTime() - remiseAt) / 1.0e9d),
                    windowReport());
            tp(player, "minecraft:overworld", 300.5d, -55.5d, 309.5d, 180.0f, 28.0f);
        }));
        // Une remise, puis la demande des Landes une seconde apres, pendant la preparation.
        ShotHarness.SHOTS.add(server("l5_demande_pendant", 10, player -> {
            command(player, "fallendor admin landes remise");
            window();
            remiseAt = System.nanoTime();
        }));
        ShotHarness.SHOTS.add(server("l6_demande", 10, player -> {
            LOG.info("dohy-shots: LANDES demande pendant la preparation : {}", landesState());
            Landes.enter(player);
            LOG.info("dohy-shots: LANDES apres la demande : aux Landes={}", Landes.inLandes(player));
        }));
        ShotHarness.SHOTS.add(serverUntil("l7_arrivee", 60, () -> {
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            return server != null && !server.getPlayerList().getPlayers().isEmpty()
                    && Landes.inLandes(server.getPlayerList().getPlayers().get(0));
        }, player -> LOG.info("dohy-shots: LANDES en attente de l'arrivee : {}", landesState())));
        ShotHarness.SHOTS.add(server("l8_bilan", 10, player -> {
            LOG.info("dohy-shots: LANDES arrivee {} s apres la remise ; {} ; joueur aux Landes={} en {}",
                    String.format(java.util.Locale.ROOT, "%.1f", (System.nanoTime() - remiseAt) / 1.0e9d),
                    windowReport(), Landes.inLandes(player), player.blockPosition());
            // La reference : l'ancienne methode, un essai charge d'un coup sur le fil du serveur, plus loin.
            ServerLevel level = Landes.level(player.level().getServer());
            int x = 9_900_000 + level.getRandom().nextInt(4000) * 16;
            int z = 40_000;
            long start = System.nanoTime();
            level.getChunk(x >> 4, z >> 4);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            LOG.info("dohy-shots: LANDES reference, un chunk neuf charge d'un coup (l'ancienne methode) : {} ms, sol "
                    + "a {}", (System.nanoTime() - start) / 1_000_000L, y);
            tp(player, "minecraft:overworld", 500.5d, -50.0d, 330.5d, 180.0f, 20.0f);
            sampling = false;
        }));

        // ---------------------------------------------------------------- les explosions de NTM
        ShotHarness.SHOTS.add(server("e1_explosion_surface", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            cube(level, BLAST);
            int before = stones(level, BLAST);
            String result = ntmBlast(level, BLAST, 5.0f);
            LOG.info("dohy-shots: EXPLOSION surface : {} ; pierres {} -> {}", result, before, stones(level, BLAST));
            ServerLevel spawn = player.level().getServer().getLevel(DoHySpawn.DIMENSION);
            spawn.setChunkForced(SPAWN_BLAST.getX() >> 4, SPAWN_BLAST.getZ() >> 4, true);
            spawn.getChunk(SPAWN_BLAST.getX() >> 4, SPAWN_BLAST.getZ() >> 4);
            cube(spawn, SPAWN_BLAST);
            int spawnBefore = stones(spawn, SPAWN_BLAST);
            String spawnResult = ntmBlast(spawn, SPAWN_BLAST, 5.0f);
            LOG.info("dohy-shots: EXPLOSION spawn (protege) : {} ; pierres {} -> {}", spawnResult, spawnBefore,
                    stones(spawn, SPAWN_BLAST));
        }));
        ShotHarness.SHOTS.add(server("e2_bilan", 10, player -> {
            ServerLevel level = (ServerLevel) player.level();
            ServerLevel spawn = player.level().getServer().getLevel(DoHySpawn.DIMENSION);
            int surface = stones(level, BLAST);
            int protectedStones = stones(spawn, SPAWN_BLAST);
            LOG.info("dohy-shots: EXPLOSION bilan : surface {} / 343, spawn {} / 343", surface, protectedStones);
            LOG.info("dohy-shots: VERDICT explosions {}", surface < 343 && protectedStones == 343 ? "OK" : "ECHEC");
        }));

        // ---------------------------------------------------------------- NTM : le plan
        ShotHarness.SHOTS.add(server("n0_ntm_depart", 20, player -> {
            Blueprint blueprint = Blueprints.get("centrale_ntm");
            if (blueprint == null) {
                LOG.info("dohy-shots: PLAN centrale_ntm absent");
                return;
            }
            for (Blueprint.Variant variant : blueprint.variants()) {
                StringBuilder cells = new StringBuilder();
                for (Blueprint.Cell cell : variant.cells()) {
                    cells.append(' ').append(cell.expect().required() ? "*" : "").append(cell.x()).append(',')
                            .append(cell.y()).append(',').append(cell.z());
                }
                LOG.info("dohy-shots: PLAN variante {} : {} blocs exiges, {} cases, {} x {} x {}, materiel {} ;{}",
                        variant.label(), variant.required(), variant.cells().size(), variant.width(), variant.depth(),
                        variant.height(), variant.materials().entrySet().stream()
                                .map(e -> e.getKey().label() + " x" + e.getValue()).toList(), cells);
            }
            ContractConfig.Entry steel = entry("deliver_steel");
            ContractConfig.Entry polymer = entry("deliver_polymer");
            LOG.info("dohy-shots: CONTRATS {} quotidiens, acier={} polymere={}",
                    ContractConfig.config().daily().pool().size(), steel != null && steel.available(),
                    polymer != null && polymer.available());
            for (String id : new String[] {"hbm:ingot_steel", "hbm:ingot_polymer"}) {
                LOG.info("dohy-shots: PRIX {} : {}", id, Prices.book().entry(Identifier.parse(id)));
            }
            List<String> unknown = new ArrayList<>();
            for (String id : new String[] {"hbm:machine_wood_burner", "hbm:cable", "hbm:machine_battery_socket",
                    "hbm:machine_well", "hbm:machine_pumpjack", "hbm:machine_refinery", "hbm:ingot_polymer",
                    "hbm:pile_brick", "hbm:pile_rod_mk2_nu", "hbm:pile_rod_mk2_pu239", "hbm:rbmk_fuel_rod",
                    "hbm:rbmk_fuel_rod_moderated", "hbm:rbmk_console", "hbm:machine_industrial_turbine",
                    "hbm:machine_supercomputer", "hbm:fusion_torus", "hbm:fusion_klystron", "hbm:fusion_plasma_forge",
                    "hbm:ingot_steel", "hbm:battery_pack_battery_redstone"}) {
                if (item(id) == Items.AIR) {
                    unknown.add(id);
                }
            }
            LOG.info("dohy-shots: OBJETS NTM inconnus : {}", unknown);
            tp(player, "minecraft:overworld", 600.5d, -55.0d, 306.5d, 180.0f, 30.0f);
        }));
        ShotHarness.SHOTS.add(server("n1_plan_bati", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            command(player, "fill 590 -60 285 610 -52 305 air");
            PlanData data = ntmPlan();
            LOG.info("dohy-shots: PLAN avant : {}", PlanMenu.census(level, data));
            try {
                buildNtm(level, data);
            } catch (Throwable t) {
                LOG.error("dohy-shots: PLAN construction", t);
            }
            LOG.info("dohy-shots: PLAN apres : {} ; blocs de NTM :{}", PlanMenu.census(level, data),
                    around(level, PLAN_ANCHOR));
            BlockPos burner = ntmCell(data, "hbm:machine_wood_burner");
            BlockPos socket = ntmCell(data, "hbm:machine_battery_socket");
            BlockEntity burnerBe = burner == null ? null : level.getBlockEntity(burner);
            BlockEntity socketBe = socket == null ? null : level.getBlockEntity(socket);
            if (burnerBe == null || socketBe == null) {
                LOG.info("dohy-shots: PLAN machines absentes : generateur {} socle {}", burnerBe, socketBe);
                return;
            }
            if (!Boolean.TRUE.equals(field(burnerBe, "isOn"))) {
                call(burnerBe, "togglePower");
            }
            LOG.info("dohy-shots: PLAN charbon : {} ; batterie : {} ; allume={}",
                    slot(burnerBe, 0, new ItemStack(Items.COAL, 32)),
                    slot(socketBe, 0, new ItemStack(item("hbm:battery_pack_battery_redstone"))),
                    field(burnerBe, "isOn"));
        }));
        ShotHarness.SHOTS.add(server("n2_courant", 300, player -> {
            ServerLevel level = (ServerLevel) player.level();
            PlanData data = ntmPlan();
            BlockPos burner = ntmCell(data, "hbm:machine_wood_burner");
            BlockPos socket = ntmCell(data, "hbm:machine_battery_socket");
            BlockEntity burnerBe = level.getBlockEntity(burner);
            BlockEntity socketBe = level.getBlockEntity(socket);
            LOG.info("dohy-shots: COURANT (debut) generateur power={} burnTime={} socle {}", field(burnerBe, "power"),
                    field(burnerBe, "burnTime"), call(socketBe, "getPower"));
        }));
        ShotHarness.SHOTS.add(server("n3_courant_bilan", 10, player -> {
            ServerLevel level = (ServerLevel) player.level();
            PlanData data = ntmPlan();
            BlockEntity burnerBe = level.getBlockEntity(ntmCell(data, "hbm:machine_wood_burner"));
            BlockEntity socketBe = level.getBlockEntity(ntmCell(data, "hbm:machine_battery_socket"));
            Object power = call(socketBe, "getPower");
            Map<Blueprint.Status, Integer> census = PlanMenu.census(level, data);
            int required = Blueprints.get("centrale_ntm").variant(0).required();
            LOG.info("dohy-shots: COURANT generateur power={} burnTime={} allume={} ; socle {} / {} ; plan {}",
                    field(burnerBe, "power"), field(burnerBe, "burnTime"), field(burnerBe, "isOn"), power,
                    call(socketBe, "getMaxPower"), census);
            boolean complete = census.getOrDefault(Blueprint.Status.CORRECT, 0) == required
                    && !census.containsKey(Blueprint.Status.WRONG);
            LOG.info("dohy-shots: VERDICT plan {} ; courant {}", complete ? "OK" : "ECHEC",
                    power instanceof Long charge && charge > 0L ? "OK" : "ECHEC");
        }));

        // ---------------------------------------------------------------- NTM : succes et contrats
        ShotHarness.SHOTS.add(server("n4_succes_objets", 200, player -> {
            Achievements.check(player);
            balanceBefore = Economy.balance(player);
            DONE_BEFORE.clear();
            for (var each : Achievements.catalogue()) {
                if (Achievements.data(player).isDone(each.id())) {
                    DONE_BEFORE.add(each.id());
                }
            }
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().clearContent();
            String[] ids = {"hbm:machine_wood_burner", "hbm:cable", "hbm:machine_battery_socket", "hbm:machine_well",
                    "hbm:machine_refinery", "hbm:ingot_polymer", "hbm:pile_brick", "hbm:pile_rod_mk2_nu",
                    "hbm:pile_rod_mk2_pu239", "hbm:rbmk_fuel_rod", "hbm:rbmk_console", "hbm:machine_industrial_turbine",
                    "hbm:machine_supercomputer", "hbm:fusion_torus", "hbm:fusion_klystron", "hbm:fusion_plasma_forge"};
            int slot = 9;
            for (String id : ids) {
                player.getInventory().setItem(slot++, new ItemStack(item(id)));
            }
        }));
        ShotHarness.SHOTS.add(server("n5_succes", 60, player -> {
            Achievements.check(player);
            List<String> missing = new ArrayList<>();
            for (String id : NTM_ACHIEVEMENTS) {
                if (!Achievements.data(player).isDone(id)) {
                    missing.add(id);
                }
            }
            long expected = 0L;
            List<String> fresh = new ArrayList<>();
            for (var each : Achievements.catalogue()) {
                if (Achievements.data(player).isDone(each.id()) && !DONE_BEFORE.contains(each.id())) {
                    fresh.add(each.id());
                    expected += each.reward();
                }
            }
            long gained = Economy.balance(player) - balanceBefore;
            LOG.info("dohy-shots: SUCCES NTM manquants {} ; nouveaux {} ; argent gagne {} (attendu {})", missing,
                    fresh, gained, expected);
            LOG.info("dohy-shots: VERDICT succes {}", missing.isEmpty() && gained == expected ? "OK" : "ECHEC");
            AchievementMenu.INSTANCE.open(player);
            click(player, AchievementMenu.INSTANCE, "cat5");
        }));
        ShotHarness.SHOTS.add(server("n6_contrats", 60, player -> {
            UiNet.close(player);
            ContractApi.rollIfDue(player);
            ContractData data = ContractApi.data(player);
            List<ActiveContract> chosen = new ArrayList<>();
            chosen.add(ActiveContract.of(entry("deliver_steel"), false));
            chosen.add(ActiveContract.of(entry("deliver_polymer"), false));
            chosen.add(ActiveContract.of(entry("smelt"), false));
            data.setDaily(chosen);
            data.setDailyPeriod(ContractApi.today());
            player.getInventory().clearContent();
            player.getInventory().setItem(9, new ItemStack(item("hbm:ingot_steel"), 40));
            balanceBefore = Economy.balance(player);
            ContractsController.INSTANCE.open(player);
            LOG.info("dohy-shots: CONTRATS poses : {}", data.daily().stream().map(ActiveContract::id).toList());
        }));
        ShotHarness.SHOTS.add(server("n7_livraison", 60, player -> {
            Item steel = item("hbm:ingot_steel");
            Item polymer = item("hbm:ingot_polymer");
            String refusalEmpty = ContractApi.deliver(player, "deliver_polymer");
            click(player, ContractsController.INSTANCE, "deliver:deliver_steel");
            ActiveContract first = daily(player, "deliver_steel");
            LOG.info("dohy-shots: LIVRAISON 40 acier : {} / {}, reste {}", first.progress(), first.amount(),
                    count(player, steel));
            player.getInventory().setItem(10, new ItemStack(steel, 30));
            click(player, ContractsController.INSTANCE, "deliver:deliver_steel");
            ActiveContract second = daily(player, "deliver_steel");
            long reward = ContractApi.rewardFor(player, second);
            long afterSteel = Economy.balance(player) - balanceBefore;
            LOG.info("dohy-shots: LIVRAISON +30 acier : {} / {} fait={}, acier restant {} (attendu 6), argent {} "
                    + "(attendu {})", second.progress(), second.amount(), second.done(), count(player, steel),
                    afterSteel, reward);
            player.getInventory().setItem(11, new ItemStack(polymer, 16));
            player.getInventory().setItem(12, new ItemStack(Items.REDSTONE, 7));
            click(player, ContractsController.INSTANCE, "deliver:deliver_polymer");
            ActiveContract plastic = daily(player, "deliver_polymer");
            String refusalDone = ContractApi.deliver(player, "deliver_steel");
            String refusalOther = ContractApi.deliver(player, "smelt");
            long total = Economy.balance(player) - balanceBefore;
            LOG.info("dohy-shots: LIVRAISON polymere : {} / {} fait={}, polymere restant {}, redstone {}",
                    plastic.progress(), plastic.amount(), plastic.done(), count(player, polymer),
                    count(player, Items.REDSTONE));
            LOG.info("dohy-shots: LIVRAISON refus : sac vide '{}' ; deja rempli '{}' ; pas a livrer '{}' ; argent "
                    + "total {}", refusalEmpty, refusalDone, refusalOther, total);
            boolean ok = second.done() && plastic.done() && count(player, steel) == 6 && afterSteel == reward
                    && total == 2 * reward && count(player, Items.REDSTONE) == 7 && refusalEmpty != null
                    && refusalDone != null && refusalOther != null
                    && daily(player, "smelt").kind() == ContractType.SMELT;
            LOG.info("dohy-shots: VERDICT contrats {}", ok ? "OK" : "ECHEC");
            ContractsController.INSTANCE.open(player);
        }));
        ShotHarness.SHOTS.add(server("n8_fiche_courant", 60, player -> {
            UiNet.close(player);
            EncyclopediaMenu.openEntry(player, "ntm_courant");
        }));
        ShotHarness.SHOTS.add(server("n9_fiche_ntm", 60, player -> {
            UiNet.close(player);
            EncyclopediaMenu.openEntry(player, "ntm");
        }));
        ShotHarness.SHOTS.add(server("n10_centrale", 40, player -> {
            UiNet.close(player);
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            player.setGameMode(GameType.CREATIVE);
            tp(player, "minecraft:overworld", 605.5d, -56.0d, 301.5d, 125.0f, 22.0f);
        }));

        // ---------------------------------------------------------------- le Nouvel An
        ShotHarness.SHOTS.add(server("y0_nouvel_an", 20, player -> {
            MinecraftServer server = player.level().getServer();
            BlockPos foot = SpawnChristmas.treeFoot(server);
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            tp(player, "dohy:spawn", foot.getX() + 0.5d, foot.getY() + 8.0d, foot.getZ() + 36.5d, 180.0f, -18.0f);
            player.getInventory().clearContent();
            player.setData(DoHyNoel.NEW_YEAR.get(), 0);
            yearBalance = Economy.balance(player);
            clock(LocalDateTime.of(2026, 12, 31, 23, 59, 38));
            LOG.info("dohy-shots: NOUVEL AN horloge {} ; sapin en {}", yearNow(), foot);
        }));
        ShotHarness.SHOTS.add(serverUntil("y1_barre", 5, () -> !yearNow().isBefore(LocalDateTime.of(2026, 12, 31, 23,
                59, 45)), player -> LOG.info("dohy-shots: NOUVEL AN barre : {} ; dimension {}", yearNow(),
                player.level().dimension().identifier())));
        ShotHarness.SHOTS.add(serverUntil("y2_cinq", 0, () -> !yearNow().isBefore(LocalDateTime.of(2026, 12, 31, 23, 59,
                55)), player -> LOG.info("dohy-shots: NOUVEL AN compte a rebours : {}", yearNow())));
        ShotHarness.SHOTS.add(serverUntil("y3_minuit", 0, () -> !yearNow().isBefore(LocalDateTime.of(2027, 1, 1, 0, 0,
                2)), player -> {
            ServerLevel level = (ServerLevel) player.level();
            LOG.info("dohy-shots: NOUVEL AN minuit : {} ; cadeau annee {} ; argent +{} ; fusees du nouvel an {}, "
                    + "fusees {}, gateau {} ; fusees en l'air {}", yearNow(), player.getData(DoHyNoel.NEW_YEAR.get()),
                    Economy.balance(player) - yearBalance, count(player, item("palamod:new_year_firework")),
                    count(player, Items.FIREWORK_ROCKET), count(player, Items.CAKE),
                    rockets(level, SpawnChristmas.treeFoot(level.getServer())));
        }));
        ShotHarness.SHOTS.add(server("y4_feu", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            LOG.info("dohy-shots: NOUVEL AN feu : {} fusees en l'air autour du sapin ({})",
                    rockets(level, SpawnChristmas.treeFoot(level.getServer())), yearNow());
        }));
        ShotHarness.SHOTS.add(server("y5_regles", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            long gained = Economy.balance(player) - yearBalance;
            boolean first = player.getData(DoHyNoel.NEW_YEAR.get()) == 2027 && gained >= 20_270L
                    && count(player, item("palamod:new_year_firework")) == 2
                    && count(player, Items.FIREWORK_ROCKET) == 16 && count(player, Items.CAKE) == 1;
            boolean again = giftNow(player, true);
            // Le sac plein : le cadeau attend ; trois cases liberees : il vient.
            player.setData(DoHyNoel.NEW_YEAR.get(), 0);
            for (int slot = 0; slot < 36; slot++) {
                player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
            }
            long before = Economy.balance(player);
            boolean full = giftNow(player, true);
            for (int slot = 0; slot < 3; slot++) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
            }
            boolean room = giftNow(player, true);
            long second = Economy.balance(player) - before;
            int fireworks = rockets(level, SpawnChristmas.treeFoot(level.getServer()));
            LOG.info("dohy-shots: NOUVEL AN premier cadeau {} (argent +{}) ; redonne {} ; sac plein {} ; avec la "
                    + "place {} (+{}) ; fusees en l'air {}", first, gained, again, full, room, second, fireworks);
            LOG.info("dohy-shots: VERDICT nouvel an {}", first && !again && !full && room && second >= 20_270L
                    && fireworks > 0 ? "OK" : "ECHEC");
            clock(LocalDateTime.of(2027, 1, 7, 12, 0, 0));
            player.setData(DoHyNoel.NEW_YEAR.get(), 0);
            LOG.info("dohy-shots: NOUVEL AN le 7 janvier : cadeau {} (attendu faux)", giftNow(player, true));
            clock(LocalDateTime.of(2026, 12, 31, 18, 30, 0));
            LOG.info("dohy-shots: NOUVEL AN le 31 a 18 h 30 : cadeau {} (attendu faux)", giftNow(player, true));
        }));
        ShotHarness.SHOTS.add(server("y6_barre_spawn", 20, player -> LOG.info("dohy-shots: NOUVEL AN barre du soir : {}",
                yearNow())));
        ShotHarness.SHOTS.add(server("y7_fin", 10, player -> {
            clock(null);
            player.getInventory().clearContent();
            LOG.info("dohy-shots: NOUVEL AN horloge rendue : {}", yearNow());
        }));
    }
}
