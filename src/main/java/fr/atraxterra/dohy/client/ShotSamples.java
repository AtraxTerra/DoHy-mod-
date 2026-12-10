package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.client.epr.EprConsoleRenderer;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.epr.DoHyEpr;
import fr.atraxterra.dohy.nuclear.epr.Epr;
import fr.atraxterra.dohy.nuclear.epr.EprBlock;
import fr.atraxterra.dohy.nuclear.epr.EprBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprConsole;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleBlock;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleMenu;
import fr.atraxterra.dohy.nuclear.epr.EprConsolePartBlock;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
import fr.atraxterra.dohy.nuclear.epr.EprMenu;
import fr.atraxterra.dohy.nuclear.epr.EprPorts;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.slf4j.Logger;

/** Temporaire : la chaine de production de l'EPR avec les machines de NTM NEXT (2026-12-10). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6400;
    private static final int Z0 = 6400;
    private static final int G = -60;
    /** La commande de l'EPR : il regarde le nord, la salle des machines est derriere lui, au sud. */
    private static final BlockPos O = new BlockPos(X0, G, Z0);
    private static final Direction EPR_FACING = Direction.NORTH;
    private static final BlockPos DESK = O.offset(0, 0, -9);
    private static final Direction DESK_FACING = Direction.NORTH;
    /** Les machines de NTM regardent le sud : leurs cases sont alors celles de leur table, sans rotation. */
    private static final Direction NTM_FACING = Direction.SOUTH;
    /** Deux turbines pour la vapeur dense (HP), deux pour la vapeur qu'elles rendent (BP). */
    private static final BlockPos[] TURBINES = {O.offset(-1, 0, 12), O.offset(3, 0, 12), O.offset(-5, 0, 12),
        O.offset(7, 0, 12)};
    private static final String[] TURBINE_NAMES = {"HP ouest", "HP est", "BP ouest", "BP est"};
    private static final BlockPos TOWER = O.offset(1, 0, 23);
    private static final BlockPos STORE = O.offset(16, 0, 8);
    private static final String HOT = "hbm:hotsteam";
    private static final String STEAM = "hbm:steam";
    private static final String SPENT = "hbm:spentsteam";
    private static final String WATER = "minecraft:water";
    private static final int START_WATER = 3_000_000;

    private static final List<String> VERDICTS = new ArrayList<>();
    private static final Map<BlockPos, String> PIPES = new LinkedHashMap<>();
    private static final List<BlockPos> CABLES = new ArrayList<>();
    private static final List<Object[]> CONTACTS = new ArrayList<>();
    private static volatile long serverTicks;
    private static volatile long waitUntil = Long.MAX_VALUE;
    private static volatile Window window;
    private static boolean hooked;
    private static int waterBefore;
    private static int towerWaterBefore;
    private static BlockCapabilityCache<ResourceHandler<FluidResource>, Direction> portCache;
    private static ResourceHandler<FluidResource> portFirst;
    private static ResourceHandler<FluidResource> portBroken;
    private static String looseBefore = "";

    private ShotSamples() {
    }

    // -- L'outillage des captures ------------------------------------------------------------------

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return server(name, extra, action, null);
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action,
            BooleanSupplier until) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            if (until != null) {
                waitUntil = Long.MAX_VALUE;
                ShotHarness.until = until;
            }
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> {
                try {
                    action.accept(server.getPlayerList().getPlayers().get(0));
                } catch (Throwable t) {
                    LOG.error("dohy-shots: ECHEC serveur " + name, t);
                    VERDICTS.add(name + " EXCEPTION");
                    waitUntil = 0L;
                }
            });
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static void verdict(String name, boolean ok, String detail) {
        LOG.info("dohy-shots: EPR {} {} -> {}", name, detail, ok ? "OK" : "ECHEC");
        VERDICTS.add(name + " " + (ok ? "OK" : "ECHEC"));
    }

    private static void note(String name, String detail) {
        LOG.info("dohy-shots: NOTE {} : {}", name, detail);
    }

    /** Le joueur regarde un point depuis un autre, en cases comptees depuis la commande de l'EPR. */
    private static void view(ServerPlayer player, double ex, double ey, double ez, double tx, double ty, double tz) {
        double dx = tx - ex;
        double dy = ty - ey;
        double dz = tz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        command(player, String.format(Locale.ROOT, "tp %s %.3f %.3f %.3f %.2f %.2f", player.getName().getString(),
                X0 + ex, G + ey - 1.62d, Z0 + ez, yaw, pitch));
    }

    private static void clear(ServerLevel level, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = G; y < G + 22; y++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                level.setBlock(new BlockPos(x, G - 1, z), Blocks.SMOOTH_STONE.defaultBlockState(),
                        Block.UPDATE_CLIENTS);
            }
        }
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
    }

    private static Fluid fluid(String id) {
        return BuiltInRegistries.FLUID.getValue(Identifier.parse(id));
    }

    private static String id(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    private static String id(Fluid fluid) {
        return BuiltInRegistries.FLUID.getKey(fluid).toString();
    }

    /** Le HUD cache (F1) pour des captures nettes. */
    private static void hud(boolean hide) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.gui.hud.isHidden() != hide) {
                mc.gui.hud.toggle();
            }
        });
    }

    private static void mouseAway() {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            try {
                for (String name : new String[] {"xpos", "ypos"}) {
                    Field f = net.minecraft.client.MouseHandler.class.getDeclaredField(name);
                    f.setAccessible(true);
                    f.setDouble(mc.mouseHandler, 3.0d);
                }
            } catch (ReflectiveOperationException error) {
                LOG.warn("dohy-shots: souris", error);
            }
        });
    }

    private static void closeScreen() {
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
    }

    // -- L'EPR et son pupitre ----------------------------------------------------------------------

    private static EprBlockEntity reactor(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof EprBlockEntity r ? r : null;
    }

    private static EprConsoleBlockEntity console(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof EprConsoleBlockEntity c ? c : null;
    }

    private static int fill(EprBlockEntity r, int wanted) {
        int guard = 0;
        while (r.core().loaded() < wanted && guard++ < 6000) {
            ItemStack slot = r.getItem(EprBlockEntity.SLOT_FUEL);
            if (slot.isEmpty()) {
                r.setItem(EprBlockEntity.SLOT_FUEL, new ItemStack(item("hbm:pwr_fuel_meu"), 64));
            }
            r.serverTick();
        }
        return r.core().loaded();
    }

    /** La montee en puissance, hors du monde : l'eau pleine et la vapeur retiree a chaque tick. */
    private static void warm(EprBlockEntity r, int ticks) {
        for (int i = 0; i < ticks; i++) {
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), EprBlockEntity.WATER);
            if (r.steam() > 0) {
                r.steamTank().set(0, r.steamTank().getResource(0), 0);
            }
            r.serverTick();
        }
    }

    /** Le piquage de la face arriere (sud du monde) : sa case. */
    private static BlockPos portCell(EprPorts.Port[] ports) {
        for (EprPorts.Port port : ports) {
            if (EprPorts.toWorld(EPR_FACING, port.side()) == Direction.SOUTH) {
                return Epr.toWorld(O, EPR_FACING, port.x(), port.y(), port.z());
            }
        }
        throw new IllegalStateException("pas de piquage au sud");
    }

    private static ResourceHandler<FluidResource> handler(ServerLevel level, BlockPos cell, Direction side) {
        return level.getCapability(Capabilities.Fluid.BLOCK, cell, side);
    }

    private static int insert(ServerLevel level, BlockPos cell, Direction side, Fluid fluid, int amount) {
        ResourceHandler<FluidResource> handler = handler(level, cell, side);
        if (handler == null) {
            return -1;
        }
        try (Transaction tx = Transaction.openRoot()) {
            int in = handler.insert(FluidResource.of(fluid), amount, tx);
            tx.commit();
            return in;
        }
    }

    /** L'etat des ecrans du mur : celui de toutes les parties, ou null si elles ne sont pas d'accord. */
    private static EprConsoleBlock.Etat wall(ServerLevel level, BlockPos pos, Direction facing) {
        EprConsoleBlock.Etat found = null;
        int parts = 0;
        for (int x = 0; x < EprConsole.WIDTH; x++) {
            for (int y = 0; y < EprConsole.HEIGHT; y++) {
                for (int z = 0; z < EprConsole.DEPTH; z++) {
                    if (!EprConsole.exists(x, y, z) || EprConsole.isController(x, y, z)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(EprConsole.toWorld(pos, facing, x, y, z));
                    if (!state.is(DoHyEpr.CONSOLE_PART.get())) {
                        return null;
                    }
                    EprConsoleBlock.Etat etat = state.getValue(EprConsolePartBlock.ETAT);
                    if (found != null && found != etat) {
                        return null;
                    }
                    found = etat;
                    parts++;
                }
            }
        }
        return parts == 19 ? found : null;
    }

    // -- Les machines de NTM, par reflexion : rien de NTM n'est compile avec le mod ---------------

    private static Object field(Object target, String name) {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field f = type.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            } catch (NoSuchFieldException ignored) {
                // la classe du dessus
            } catch (ReflectiveOperationException | RuntimeException e) {
                return "illisible " + e;
            }
        }
        return "absent";
    }

    private static long number(Object target, String name) {
        return field(target, name) instanceof Number n ? n.longValue() : -1L;
    }

    /** Une methode publique, par son nom et son nombre d'arguments. */
    private static Object call(Object target, String name, Object... args) {
        for (Method m : target.getClass().getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                try {
                    m.setAccessible(true);
                    return m.invoke(target, args);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return "echec " + name + " " + e + (e.getCause() == null ? "" : " / " + e.getCause());
                }
            }
        }
        return "absent " + name;
    }

    private static Class<?> ntm(String name) throws ClassNotFoundException {
        return Class.forName(name, true, block("hbm:fluid_pipe").getClass().getClassLoader());
    }

    private static int amount(Object tank) {
        return call(tank, "getFill") instanceof Number n ? n.intValue() : -1;
    }

    private static int capacity(Object tank) {
        return call(tank, "getMaxFill") instanceof Number n ? n.intValue() : -1;
    }

    private static String kind(Object tank) {
        return call(tank, "getTankType") instanceof Fluid f ? id(f) : "?";
    }

    private static String tank(Object tank) {
        return kind(tank) + " " + amount(tank) + "/" + capacity(tank);
    }

    /** Une machine multibloc de NTM, posee entiere comme le fait son objet. */
    private static BlockEntity assemble(ServerLevel level, String id, BlockPos core)
            throws ReflectiveOperationException {
        Block block = block(id);
        block.getClass().getMethod("placeAssembled", LevelAccessor.class, BlockPos.class, Direction.class)
                .invoke(block, level, core, NTM_FACING);
        return level.getBlockEntity(core);
    }

    /** La face d'une case de la machine est-elle un piquage (fluide ou courant) ? */
    private static boolean open(ServerLevel level, BlockPos core, int dx, int dy, int dz, Direction side) {
        return Boolean.TRUE.equals(call(level.getBlockState(core).getBlock(), "isOpenAt", NTM_FACING, dx, dy, dz,
                side));
    }

    private static String openFaces(ServerLevel level, BlockPos core, int rx, int ry, int rz) {
        StringBuilder text = new StringBuilder();
        int count = 0;
        for (int dy = 0; dy <= ry; dy++) {
            for (int dz = -rz; dz <= rz; dz++) {
                for (int dx = -rx; dx <= rx; dx++) {
                    StringBuilder sides = new StringBuilder();
                    for (Direction side : Direction.values()) {
                        if (open(level, core, dx, dy, dz, side)) {
                            sides.append(side.getName().charAt(0));
                        }
                    }
                    if (sides.length() > 0) {
                        count++;
                        text.append(" (").append(dx).append(',').append(dy).append(',').append(dz).append(')')
                                .append(sides);
                    }
                }
            }
        }
        return count + " case(s) :" + text;
    }

    /** L'etendue d'une machine posee : toutes ses cases autour de son coeur. */
    private static String extent(ServerLevel level, BlockPos core, int r, int h) {
        int[] min = {99, 99, 99};
        int[] max = {-99, -99, -99};
        int cells = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = 0; dy <= h; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (!id(level.getBlockState(core.offset(dx, dy, dz))).startsWith("hbm:")) {
                        continue;
                    }
                    cells++;
                    int[] at = {dx, dy, dz};
                    for (int i = 0; i < 3; i++) {
                        min[i] = Math.min(min[i], at[i]);
                        max[i] = Math.max(max[i], at[i]);
                    }
                }
            }
        }
        return cells + " cases, x " + min[0] + ".." + max[0] + ", y " + min[1] + ".." + max[1] + ", z " + min[2]
                + ".." + max[2];
    }

    /** Un bloc pose comme le joueur le pose, son objet en main. */
    private static boolean place(ServerPlayer player, ItemStack stack, BlockPos pos) {
        ServerLevel level = (ServerLevel) player.level();
        if (!level.getBlockState(pos).isAir()) {
            return false;
        }
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        BlockPlaceContext context = new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND, stack, hit);
        return ((BlockItem) stack.getItem()).place(context).consumesAction();
    }

    /** Un conduit de NTM regle sur un fluide : l'objet « estampille » que donne l'identifiant de fluide. */
    private static boolean pipe(ServerPlayer player, BlockPos pos, String fluidId) {
        if (PIPES.containsKey(pos)) {
            return fluidId.equals(PIPES.get(pos));
        }
        Item pipe = item("hbm:fluid_pipe");
        Object stack = call(pipe, "of", fluid(fluidId));
        if (!(stack instanceof ItemStack typed)) {
            LOG.warn("dohy-shots: conduit {} : {}", fluidId, stack);
            return false;
        }
        boolean placed = place(player, typed, pos);
        if (placed) {
            PIPES.put(pos, fluidId);
        } else {
            LOG.warn("dohy-shots: conduit refuse en {} ({})", pos, id(player.level().getBlockState(pos)));
        }
        return placed;
    }

    private static boolean cable(ServerPlayer player, BlockPos pos) {
        if (CABLES.contains(pos)) {
            return true;
        }
        boolean placed = place(player, new ItemStack(item("hbm:cable")), pos);
        if (placed) {
            CABLES.add(pos);
        } else {
            LOG.warn("dohy-shots: cable refuse en {} ({})", pos, id(player.level().getBlockState(pos)));
        }
        return placed;
    }

    /** Une ligne brisee de conduits (ou de cables si le fluide est null), d'un point au suivant. */
    private static int run(ServerPlayer player, String fluidId, BlockPos... points) {
        int failed = 0;
        for (int i = 0; i + 1 < points.length || i == 0; i++) {
            BlockPos from = points[i];
            BlockPos to = points[Math.min(i + 1, points.length - 1)];
            int steps = Math.abs(to.getX() - from.getX()) + Math.abs(to.getY() - from.getY())
                    + Math.abs(to.getZ() - from.getZ());
            int sx = Integer.signum(to.getX() - from.getX());
            int sy = Integer.signum(to.getY() - from.getY());
            int sz = Integer.signum(to.getZ() - from.getZ());
            if (Math.abs(sx) + Math.abs(sy) + Math.abs(sz) > 1) {
                throw new IllegalArgumentException("ligne en biais de " + from + " a " + to);
            }
            for (int s = 0; s <= steps; s++) {
                BlockPos pos = from.offset(sx * s, sy * s, sz * s);
                boolean ok = fluidId == null ? cable(player, pos) : pipe(player, pos, fluidId);
                failed += ok ? 0 : 1;
            }
        }
        return failed;
    }

    /** Le conduit ou le cable se raccorde-t-il de ce cote (sa propriete de forme) ? */
    private static boolean joined(ServerLevel level, BlockPos pos, Direction dir) {
        BlockState state = level.getBlockState(pos);
        for (Property<?> property : state.getProperties()) {
            if (property instanceof BooleanProperty flag && property.getName().equals(dir.getName())) {
                return state.getValue(flag);
            }
        }
        return false;
    }

    /** Les raccords attendus qui manquent. */
    private static String loose(ServerLevel level) {
        List<String> loose = new ArrayList<>();
        for (Object[] contact : CONTACTS) {
            if (!joined(level, (BlockPos) contact[1], (Direction) contact[2])) {
                loose.add((String) contact[0]);
            }
        }
        return loose.isEmpty() ? "aucun" : String.join(", ", loose);
    }

    private static String pipeFluid(ServerLevel level, BlockPos pos) {
        try {
            Object fluid = ntm("com.hbm.blocks.network.FluidPipeBlock")
                    .getMethod("pipeFluidAt", LevelReader.class, BlockPos.class).invoke(null, level, pos);
            return fluid instanceof Fluid f ? id(f) : String.valueOf(fluid);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "illisible " + e;
        }
    }

    private static Object[] tanks(BlockEntity turbine) {
        return field(turbine, "tanks") instanceof Object[] tanks ? tanks : new Object[0];
    }

    private static String turbine(BlockEntity be) {
        Object[] tanks = tanks(be);
        if (tanks.length < 2) {
            return "pas une turbine : " + be;
        }
        return String.format(Locale.ROOT, "%s -> %s, volant %d HE (tour %.3f), sortie %d HE/t sur %d, tampon %d, %s",
                tank(tanks[0]), tank(tanks[1]), number(be, "flywheel_energy"),
                field(be, "spin") instanceof Number n ? n.doubleValue() : -1.0d, number(be, "lastPowerTarget"),
                number(be, "maxPower"), number(be, "powerBuffer"),
                field(be, "info") instanceof double[] info ? Arrays.toString(info) : "?");
    }

    private static BigInteger stock(ServerLevel level) {
        BlockEntity store = level.getBlockEntity(STORE);
        if (store == null) {
            return BigInteger.ZERO;
        }
        Object exact = call(store, "getExactStock");
        if (exact instanceof BigInteger big) {
            return big;
        }
        return call(store, "getPower") instanceof Number n ? BigInteger.valueOf(n.longValue()) : BigInteger.ZERO;
    }

    private static String cooling(ServerLevel level) {
        BlockEntity tower = level.getBlockEntity(TOWER);
        if (tower == null) {
            return "pas de tour";
        }
        return tank(field(tower, "input")) + " -> " + tank(field(tower, "output")) + ", panache "
                + number(tower, "waterTimer");
    }

    // -- La mesure, tick par tick ------------------------------------------------------------------

    /** Une fenetre de mesure : ce qui passe a chaque tick du serveur. */
    private static final class Window {
        final String name;
        final int logEvery;
        final long startTick;
        final BigInteger stock0;
        final int water0;
        final int steam0;
        long ticks;
        double vented;
        int steamMin = Integer.MAX_VALUE;
        int steamMax;
        double powerSum;
        double powerMin = 9.0d;
        int water1;
        int steam1;
        BigInteger stock1 = BigInteger.ZERO;
        final long[] he = new long[TURBINES.length];
        final double[] in = new double[TURBINES.length];
        final double[] out = new double[TURBINES.length];
        boolean failed;

        Window(String name, ServerLevel level, int logEvery) {
            this.name = name;
            this.logEvery = logEvery;
            this.startTick = serverTicks;
            this.stock0 = stock(level);
            EprBlockEntity r = reactor(level, O);
            this.water0 = r == null ? 0 : r.water();
            this.steam0 = r == null ? 0 : r.steam();
        }

        void sample(ServerLevel level) {
            EprBlockEntity r = reactor(level, O);
            if (r != null) {
                vented += r.vented();
                steamMin = Math.min(steamMin, r.steam());
                steamMax = Math.max(steamMax, r.steam());
                powerSum += r.core().power();
                powerMin = Math.min(powerMin, r.core().power());
                water1 = r.water();
                steam1 = r.steam();
            }
            for (int i = 0; i < TURBINES.length; i++) {
                BlockEntity be = level.getBlockEntity(TURBINES[i]);
                if (be == null) {
                    continue;
                }
                he[i] += Math.max(0L, number(be, "lastPowerTarget"));
                if (field(be, "info") instanceof double[] info && info.length >= 2) {
                    in[i] += info[0];
                    out[i] += info[1];
                }
            }
            stock1 = stock(level);
            ticks++;
            if (logEvery > 0 && ticks % logEvery == 0) {
                LOG.info("dohy-shots: SUIVI {} t+{} : {}", name, ticks, summary(level));
            }
        }

        double mean(double sum) {
            return ticks == 0 ? 0.0d : sum / ticks;
        }

        double stored() {
            return ticks == 0 ? 0.0d : stock1.subtract(stock0).doubleValue() / ticks;
        }

        double produced() {
            long sum = 0L;
            for (long one : he) {
                sum += one;
            }
            return mean(sum);
        }

        String summary(ServerLevel level) {
            EprBlockEntity r = reactor(level, O);
            StringBuilder text = new StringBuilder();
            text.append(String.format(Locale.ROOT, "n=%.3f (min %.3f), eau %d -> %d, vapeur EPR %d..%d mB,"
                    + " rejetee %.0f mB ; ", r == null ? -1.0d : r.core().power(), powerMin, water0, water1,
                    steamMin, steamMax, vented));
            for (int i = 0; i < TURBINES.length; i++) {
                text.append(String.format(Locale.ROOT, "%s %.0f mB/t -> %.0f mB/t, %.0f HE/t ; ", TURBINE_NAMES[i],
                        mean(in[i]), mean(out[i]), mean(he[i])));
            }
            long now = 0L;
            for (BlockPos pos : TURBINES) {
                BlockEntity be = level.getBlockEntity(pos);
                now += be == null ? 0L : Math.max(0L, number(be, "lastPowerTarget"));
            }
            text.append(String.format(Locale.ROOT, "turbines %.0f HE/t en moyenne, %d HE/t a l'instant, stocke %.0f"
                    + " HE/t (stock %s HE), tour %s", produced(), now, stored(), stock1, cooling(level)));
            return text.toString();
        }
    }

    static void onServerTick(ServerTickEvent.Post event) {
        serverTicks++;
        Window w = window;
        if (w == null || w.failed) {
            return;
        }
        try {
            w.sample(event.getServer().overworld());
        } catch (Throwable t) {
            w.failed = true;
            LOG.error("dohy-shots: ECHEC mesure", t);
        }
    }

    private static void hook() {
        if (!hooked) {
            hooked = true;
            NeoForge.EVENT_BUS.addListener(ShotSamples::onServerTick);
        }
    }

    // -- Le scenario -------------------------------------------------------------------------------

    static void register() {
        hook();
        ShotHarness.SHOTS.add(server("c_depart", 60, player -> {
            closeScreen();
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear 1000000");
            command(player, "difficulty peaceful");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            player.getInventory().clearContent();
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            hud(true);
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
            view(player, 5.0d, 34.0d, 9.5d, 5.0d, 0.0d, 9.4d);
        }));
        // Le chantier : l'EPR, son pupitre, puis les machines de NTM posees comme leurs objets les posent
        ShotHarness.SHOTS.add(server("c_chantier", 80, player -> {
            ServerLevel level = (ServerLevel) player.level();
            clear(level, X0 - 16, X0 + 26, Z0 - 16, Z0 + 33);
            level.setBlock(O, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, EPR_FACING),
                    Block.UPDATE_ALL);
            EprBlockEntity r = reactor(level, O);
            r.serverTick();
            level.setBlock(DESK, DoHyEpr.CONSOLE.get().defaultBlockState().setValue(EprConsoleBlock.FACING,
                    DESK_FACING), Block.UPDATE_ALL);
            EprConsoleBlockEntity c = console(level, DESK);
            for (int i = 0; i < 40; i++) {
                c.serverTick();
            }
            BlockEntity[] turbines = new BlockEntity[TURBINES.length];
            boolean built = true;
            try {
                String size = "";
                for (int i = 0; i < TURBINES.length; i++) {
                    turbines[i] = assemble(level, "hbm:machine_industrial_turbine", TURBINES[i]);
                    built &= turbines[i] != null && tanks(turbines[i]).length == 2;
                    if (i == 0) {
                        size = extent(level, TURBINES[0], 5, 4);
                    }
                }
                BlockEntity tower = assemble(level, "hbm:machine_tower_large", TOWER);
                BlockEntity store = assemble(level, "hbm:machine_battery_redd", STORE);
                built &= tower != null && store != null;
                note("turbine", size + " ; piquages " + openFaces(level, TURBINES[0], 2, 3, 4) + " ; "
                        + turbine(turbines[0]) + " ; " + turbines[0].getClass().getName());
                note("tour", extent(level, TOWER, 6, 14) + " ; piquages " + openFaces(level, TOWER, 5, 1, 5)
                        + " ; " + cooling(level) + " ; " + (tower == null ? "?" : tower.getClass().getName()));
                note("stockage", extent(level, STORE, 6, 11) + " ; piquages " + openFaces(level, STORE, 5, 1, 3)
                        + " ; " + (store == null ? "?" : store.getClass().getName() + ", mode "
                        + call(store, "getActiveMode") + ", stock " + stock(level)));
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.error("dohy-shots: ECHEC pose NTM", e);
                built = false;
            }
            verdict("pose", built && O.equals(c.link()) && c.reactor() == r
                    && wall(level, DESK, DESK_FACING) == EprConsoleBlock.Etat.ARRET,
                    "machines de NTM " + built + " ; pupitre : " + c.status().getString() + " ; mur "
                            + wall(level, DESK, DESK_FACING));
            // ce que NTM fait d'un mB de vapeur : lu chez lui
            try {
                Class<?> trait = ntm("com.hbm.inventory.fluid.trait.CoolableTrait");
                Method get = ntm("com.hbm.inventory.fluid.NTMFluidProperties").getMethod("getTrait", Fluid.class,
                        Class.class);
                for (String name : new String[] {HOT, STEAM}) {
                    Object t = get.invoke(null, fluid(name), trait);
                    note("detente", name + " : " + call(t, "consumed") + " mB -> " + call(t, "produced") + " mB de "
                            + (call(t, "product") instanceof Fluid f ? id(f) : "?") + ", " + call(t, "heat") + " HE");
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("dohy-shots: detente illisible", e);
            }
            // les piquages de la face arriere : l'eau n'entre que par le bleu, la vapeur ne sort que par le rouge
            BlockPos waterCell = portCell(EprPorts.WATER);
            BlockPos steamCell = portCell(EprPorts.STEAM);
            ResourceHandler<FluidResource> waterPort = handler(level, waterCell, Direction.SOUTH);
            ResourceHandler<FluidResource> steamPort = handler(level, steamCell, Direction.SOUTH);
            int steamRefused = insert(level, steamCell, Direction.SOUTH, Fluids.WATER, 1000);
            int before = r.water();
            int filled = insert(level, waterCell, Direction.SOUTH, Fluids.WATER, START_WATER - before);
            verdict("piquages", waterPort != null && steamPort != null && filled == START_WATER - before
                    && steamRefused == 0 && r.water() == START_WATER
                    && handler(level, waterCell, Direction.UP) == null,
                    "eau en " + waterCell.subtract(O) + ", vapeur en " + steamCell.subtract(O) + ", " + filled
                            + " mB d'eau entres par le piquage bleu, " + steamRefused + " par le rouge");
            // un tuyau d'un autre mod garde en memoire la capacite de la case voisine : ce cache de NeoForge
            portCache = BlockCapabilityCache.create(Capabilities.Fluid.BLOCK, level, waterCell, Direction.SOUTH);
            portFirst = portCache.getCapability();
        }));
        // Les conduits et les cables, poses a la main : un fluide par reseau
        ShotHarness.SHOTS.add(server("p_plan", 80, player -> {
            ServerLevel level = (ServerLevel) player.level();
            BlockPos waterEnd = portCell(EprPorts.WATER).relative(Direction.SOUTH);
            BlockPos steamEnd = portCell(EprPorts.STEAM).relative(Direction.SOUTH);
            int failed = 0;
            // la vapeur dense : elle descend le long de l'enceinte et finit entre les deux turbines HP
            failed += run(player, HOT, steamEnd, O.offset(1, 0, 5), O.offset(1, 0, 11));
            // la vapeur : une case de conduit entre chaque turbine HP et sa turbine BP
            failed += run(player, STEAM, O.offset(-3, 0, 11));
            failed += run(player, STEAM, O.offset(5, 0, 11));
            // la vapeur basse pression : un U des deux turbines BP a la face nord de la tour
            failed += run(player, SPENT, O.offset(-7, 0, 11), O.offset(-7, 0, 18), O.offset(9, 0, 18),
                    O.offset(9, 0, 11));
            // l'eau : de la face ouest de la tour au piquage bleu, par l'ouest
            failed += run(player, WATER, O.offset(-4, 0, 23), O.offset(-10, 0, 23), O.offset(-10, 0, 5),
                    O.offset(-1, 0, 5), waterEnd);
            // le courant : une barre devant les quatre turbines, jusqu'au stockage
            failed += run(player, null, O.offset(-5, 1, 8), O.offset(11, 1, 8), O.offset(11, 0, 8));
            int wrong = 0;
            for (Map.Entry<BlockPos, String> entry : PIPES.entrySet()) {
                String found = pipeFluid(level, entry.getKey());
                if (!entry.getValue().equals(found)) {
                    wrong++;
                    LOG.warn("dohy-shots: conduit {} : {} au lieu de {}", entry.getKey().subtract(O), found,
                            entry.getValue());
                }
            }
            Object[][] contacts = {
                {"vapeur dense <- EPR", steamEnd, Direction.NORTH},
                {"vapeur dense -> HP ouest", O.offset(1, 0, 11), Direction.WEST},
                {"vapeur dense -> HP est", O.offset(1, 0, 11), Direction.EAST},
                {"vapeur <- HP ouest", O.offset(-3, 0, 11), Direction.EAST},
                {"vapeur -> BP ouest", O.offset(-3, 0, 11), Direction.WEST},
                {"vapeur <- HP est", O.offset(5, 0, 11), Direction.WEST},
                {"vapeur -> BP est", O.offset(5, 0, 11), Direction.EAST},
                {"basse pression <- BP ouest", O.offset(-7, 0, 11), Direction.EAST},
                {"basse pression <- BP est", O.offset(9, 0, 11), Direction.WEST},
                {"basse pression -> tour (ouest)", O.offset(-2, 0, 18), Direction.SOUTH},
                {"basse pression -> tour (milieu)", O.offset(1, 0, 18), Direction.SOUTH},
                {"basse pression -> tour (est)", O.offset(4, 0, 18), Direction.SOUTH},
                {"eau <- tour", O.offset(-4, 0, 23), Direction.EAST},
                {"eau -> EPR", waterEnd, Direction.NORTH},
                {"courant <- BP ouest", O.offset(-5, 1, 8), Direction.SOUTH},
                {"courant <- HP ouest", O.offset(-1, 1, 8), Direction.SOUTH},
                {"courant <- HP est", O.offset(3, 1, 8), Direction.SOUTH},
                {"courant <- BP est", O.offset(7, 1, 8), Direction.SOUTH},
                {"courant -> stockage", O.offset(11, 0, 8), Direction.EAST}};
            CONTACTS.addAll(Arrays.asList(contacts));
            looseBefore = loose(level);
            // la ou il ne faut pas de raccord : le long d'une paroi sans piquage
            boolean stray = joined(level, O.offset(1, 0, 9), Direction.WEST)
                    || joined(level, O.offset(1, 5, 5), Direction.NORTH)
                    || joined(level, O.offset(-2, 0, 5), Direction.NORTH);
            verdict("tuyaux", failed == 0 && wrong == 0 && !stray, PIPES.size() + " conduits, " + CABLES.size()
                    + " cables, " + failed + " refuse(s), " + wrong + " mal regle(s), raccord en trop " + stray
                    + " ; avant les leviers, pas encore raccordes : " + looseBefore);
        }));
        // Le levier des deux turbines HP, tire a la main : il les regle sur la vapeur dense
        ShotHarness.SHOTS.add(server("c_leviers", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            player.setShiftKeyDown(false);
            StringBuilder text = new StringBuilder();
            boolean ok = true;
            for (int i = 0; i < TURBINES.length; i++) {
                BlockEntity be = level.getBlockEntity(TURBINES[i]);
                String how = "";
                if (i < 2) {
                    BlockPos lever = TURBINES[i].relative(NTM_FACING, 3).above();
                    InteractionResult result = level.getBlockState(lever).useWithoutItem(level, player,
                            new BlockHitResult(Vec3.atCenterOf(lever), NTM_FACING, lever, false));
                    how = " (levier " + result.getClass().getSimpleName() + ")";
                    if (!HOT.equals(kind(tanks(be)[0]))) {
                        how += " (levier sans effet, appel direct : " + call(be, "onLeverPull") + ")";
                        ok = false;
                    }
                }
                Object[] tanks = tanks(be);
                String wanted = i < 2 ? HOT : STEAM;
                String made = i < 2 ? STEAM : SPENT;
                ok &= wanted.equals(kind(tanks[0])) && made.equals(kind(tanks[1]));
                text.append(TURBINE_NAMES[i]).append(how).append(" : ").append(tank(tanks[0])).append(" -> ")
                        .append(tank(tanks[1])).append(" ; ");
            }
            verdict("leviers", ok, text.toString());
        }));
        ShotHarness.SHOTS.add(server("c_raccords", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            String missing = loose(level);
            verdict("raccords", "aucun".equals(missing), CONTACTS.size() + " raccords attendus, manquants apres les"
                    + " leviers : " + missing + " (avant : " + looseBefore + ")");
            view(player, 27.5d, 17.0d, 36.5d, 5.0d, 5.5d, 10.0d);
        }));
        // La veille : rien de charge, le reacteur a l'arret ; les pompes primaires chauffent tout de meme
        ShotHarness.SHOTS.add(server("c_veille", 20, player -> waitUntil = serverTicks + 200,
                () -> serverTicks >= waitUntil));
        ShotHarness.SHOTS.add(server("c_veille_mesure", 20, player -> {
            window = new Window("veille", (ServerLevel) player.level(), 200);
            waitUntil = serverTicks + 600;
        }, () -> serverTicks >= waitUntil));
        ShotHarness.SHOTS.add(server("p_centrale_arret", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, O);
            Window w = window;
            window = null;
            note("veille", w.ticks + " ticks, " + r.core().loaded() + " assemblage(s), " + r.core().mode() + ", pompes "
                    + EprCore.PUMPS + " TU/t : " + w.summary(level));
        }));
        // Le coeur charge, bore, demarre : la montee en puissance se fait en automatique
        ShotHarness.SHOTS.add(server("c_coeur", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, O);
            int loaded = fill(r, EprCore.CORE);
            r.setItem(EprBlockEntity.SLOT_BORON, new ItemStack(item("hbm:powder_boron"), 40));
            warm(r, 200);
            r.button(EprMenu.BUTTON_TOGGLE, player);
            warm(r, 14_000);
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), START_WATER);
            if (r.steam() > 0) {
                r.steamTank().set(0, r.steamTank().getResource(0), 0);
            }
            verdict("coeur", loaded == EprCore.CORE && r.core().power() > 0.97d && !r.core().manual(),
                    String.format(Locale.ROOT, "%d assemblages, n=%.3f, %s, P nominale %.0f TU/t", loaded,
                            r.core().power(), r.core().mode(), EprCore.P_NOM));
            window = new Window("lancement", level, 100);
        }));
        // Les premieres secondes, a la vitesse du jeu : la vapeur arrive, les volants se lancent
        ShotHarness.SHOTS.add(server("c_lancement", 20, player -> waitUntil = serverTicks + 1100,
                () -> serverTicks >= waitUntil));
        ShotHarness.SHOTS.add(server("p_lancement", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            Window w = window;
            window = null;
            note("lancement", w.ticks + " ticks : " + w.summary(level));
            for (int i = 0; i < TURBINES.length; i++) {
                note(TURBINE_NAMES[i], turbine(level.getBlockEntity(TURBINES[i])));
            }
        }));
        // Le regime : neuf mille ticks en acceleration du serveur, le temps que les volants s'etablissent
        ShotHarness.SHOTS.add(server("c_regime", 20, player -> {
            window = new Window("regime", (ServerLevel) player.level(), 1000);
            waitUntil = serverTicks + 9_000;
            command(player, "tick sprint 9000");
        }, () -> serverTicks >= waitUntil));
        ShotHarness.SHOTS.add(server("c_regime_fin", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            Window w = window;
            window = null;
            note("regime", w.ticks + " ticks : " + w.summary(level));
        }));
        // La mesure : six cents ticks a la vitesse du jeu
        ShotHarness.SHOTS.add(server("c_mesure", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            waterBefore = reactor(level, O).water();
            window = new Window("mesure", level, 200);
            waitUntil = serverTicks + 600;
        }, () -> serverTicks >= waitUntil));
        ShotHarness.SHOTS.add(server("c_bilan", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, O);
            Window w = window;
            window = null;
            note("mesure", w.ticks + " ticks : " + w.summary(level));
            for (int i = 0; i < TURBINES.length; i++) {
                note(TURBINE_NAMES[i], turbine(level.getBlockEntity(TURBINES[i])));
            }
            double n = w.mean(w.powerSum);
            double steam = n * EprCore.P_NOM / EprBlockEntity.HEAT_PER_MB * EprBlockEntity.STEAM_PER_MB;
            double hp = w.mean(w.in[0] + w.in[1]);
            double lp = w.mean(w.in[2] + w.in[3]);
            double spent = w.mean(w.out[2] + w.out[3]);
            verdict("vapeur", w.vented == 0.0d && w.steamMax < EprBlockEntity.STEAM / 2
                    && Math.abs(hp - steam) < 0.03d * steam, String.format(Locale.ROOT, "n moyen %.3f : %.0f mB/t"
                            + " attendus, %.0f pris par les turbines HP, %.0f mB rejetes, cuve de vapeur %d..%d mB",
                            n, steam, hp, w.vented, w.steamMin, w.steamMax));
            verdict("turbines", Math.abs(lp - 10.0d * hp) < 0.03d * 10.0d * hp
                    && w.produced() > 0.97d * n * EprCore.P_NOM, String.format(Locale.ROOT, "HP %.0f + %.0f HE/t,"
                            + " BP %.0f + %.0f HE/t, total %.0f HE/t pour %.0f TU/t de chaleur (%.1f %%) ; BP : %.0f"
                            + " mB/t de vapeur", w.mean(w.he[0]), w.mean(w.he[1]), w.mean(w.he[2]), w.mean(w.he[3]),
                            w.produced(), n * EprCore.P_NOM, 100.0d * w.produced() / (n * EprCore.P_NOM), lp));
            BlockEntity tower = level.getBlockEntity(TOWER);
            int towerIn = amount(field(tower, "input"));
            double drift = (w.water1 - waterBefore) / (double) w.ticks;
            verdict("tour", towerIn < capacity(field(tower, "input")) && number(tower, "waterTimer") > 0L
                    && Math.abs(spent - steam / 10.0d) < 0.03d * steam / 10.0d, String.format(Locale.ROOT,
                            "%.0f mB/t de vapeur basse pression rendus par les BP (%.0f attendus), %s", spent,
                            steam / 10.0d, cooling(level)));
            verdict("eau", Math.abs(drift) < 0.02d * steam / 10.0d, String.format(Locale.ROOT, "eau de l'EPR %d ->"
                    + " %d mB en %d ticks : %+.1f mB/t pour %.0f mB/t consommes", waterBefore, w.water1, w.ticks,
                    drift, steam / 10.0d));
            verdict("stockage", w.stored() > 0.99d * w.produced() && w.stored() > 0.0d, String.format(Locale.ROOT,
                    "%.0f HE/t stockes pour %.0f HE/t sortis des turbines, stock %s HE, mode %s", w.stored(),
                    w.produced(), w.stock1, call(level.getBlockEntity(STORE), "getActiveMode")));
            EprConsoleBlockEntity c = console(level, DESK);
            verdict("pupitre", wall(level, DESK, DESK_FACING) == EprConsoleBlock.Etat.MARCHE && c.reactor() == r,
                    c.status().getString() + " ; mur " + wall(level, DESK, DESK_FACING));
            command(player, "weather clear 1000000");
            view(player, 27.5d, 17.0d, 36.5d, 5.0d, 5.5d, 10.0d);
        }));
        // Les captures de la centrale en marche
        ShotHarness.SHOTS.add(server("p_centrale", 80, player -> {
        }));
        ShotHarness.SHOTS.add(server("p_centrale_ouest", 80, player -> view(player, -22.5d, 16.0d, 35.5d, 4.5d,
                5.0d, 10.0d)));
        ShotHarness.SHOTS.add(server("p_centrale_nord", 80, player -> view(player, 27.5d, 16.0d, -16.5d, 4.0d,
                4.5d, 10.0d)));
        ShotHarness.SHOTS.add(server("p_salle_des_machines", 80, player -> view(player, 13.5d, 9.0d, 20.5d, 1.5d,
                1.0d, 11.5d)));
        ShotHarness.SHOTS.add(server("p_lignes_vapeur_eau", 80, player -> view(player, -10.5d, 8.0d, 11.5d, 0.5d,
                5.0d, 5.5d)));
        ShotHarness.SHOTS.add(server("p_turbines_hp", 80, player -> view(player, 4.5d, 6.0d, 5.8d, 1.5d, 0.5d,
                11.5d)));
        ShotHarness.SHOTS.add(server("p_tour", 80, player -> view(player, 22.5d, 12.0d, 36.5d, 1.5d, 9.0d,
                23.5d)));
        ShotHarness.SHOTS.add(server("p_stockage", 80, player -> view(player, 26.5d, 7.0d, 18.5d, 15.5d, 4.0d,
                8.5d)));
        ShotHarness.SHOTS.add(server("p_pupitre", 80, player -> {
            view(player, 0.5d, 2.5d, -13.6d, 0.5d, 1.7d, -8.5d);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                EprConsoleBlockEntity seen = mc.level != null
                        && mc.level.getBlockEntity(DESK) instanceof EprConsoleBlockEntity c ? c : null;
                verdict("pupitre vivant", seen != null && seen.live().linked() && seen.live().total() > 970
                        && EprConsoleRenderer.displays() >= 1, seen == null ? "pas de pupitre cote client"
                                : "lie " + seen.live().linked() + ", " + seen.live().total() + " pour mille, ecran 1 : "
                                        + seen.live().readout(0));
            });
        }));
        // Ce que NTM affiche quand on regarde une turbine, HUD visible
        ShotHarness.SHOTS.add(server("p_turbine_bp_regard", 60, player -> {
            hud(false);
            view(player, -9.5d, 2.2d, 13.5d, -5.5d, 1.5d, 12.5d);
        }));
        ShotHarness.SHOTS.add(server("p_turbine_hp_regard", 60, player -> view(player, 1.5d, 4.6d, 16.9d, 3.5d,
                2.4d, 14.5d)));
        ShotHarness.SHOTS.add(server("p_tour_regard", 60, player -> view(player, 7.5d, 2.2d, 30.5d, 4.5d, 1.5d,
                26.5d)));
        ShotHarness.SHOTS.add(server("p_stockage_regard", 60, player -> view(player, 16.5d, 2.4d, 13.5d, 16.5d,
                1.5d, 10.5d)));
        // Les ecrans : le pupitre, le reacteur, le stockage
        ShotHarness.SHOTS.add(server("s_pupitre", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            hud(true);
            EprConsoleBlockEntity c = console(level, DESK);
            view(player, 0.5d, 2.4d, -12.5d, 0.5d, 1.5d, -8.5d);
            player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new EprConsoleMenu(id, inventory, c),
                    Component.translatable("block.dohy.epr_console")));
            mouseAway();
        }));
        ShotHarness.SHOTS.add(server("s_reacteur", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, O);
            player.closeContainer();
            view(player, 0.5d, 2.4d, -3.5d, 0.5d, 1.5d, 0.5d);
            player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new EprMenu(id, inventory, r),
                    Component.translatable("block.dohy.epr")));
            mouseAway();
        }));
        ShotHarness.SHOTS.add(server("s_stockage", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            player.closeContainer();
            view(player, 16.5d, 2.4d, 13.5d, 16.5d, 1.5d, 10.5d);
            BlockPos cell = STORE.offset(0, 0, 2);
            InteractionResult result = level.getBlockState(cell).useWithoutItem(level, player,
                    new BlockHitResult(Vec3.atCenterOf(cell), Direction.SOUTH, cell, false));
            note("ecran du stockage", id(level.getBlockState(cell)) + " : " + result.getClass().getSimpleName()
                    + ", menu ouvert : " + player.containerMenu.getClass().getName());
            mouseAway();
        }));
        // Le reacteur casse puis repose, les conduits restes en place : se raccordent-ils tout seuls ?
        ShotHarness.SHOTS.add(server("c_casse", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            player.closeContainer();
            view(player, -10.5d, 8.0d, 11.5d, 0.5d, 5.0d, 5.5d);
            level.destroyBlock(O, false);
        }));
        ShotHarness.SHOTS.add(server("c_repose", 100, player -> {
            ServerLevel level = (ServerLevel) player.level();
            BlockPos waterEnd = portCell(EprPorts.WATER).relative(Direction.SOUTH);
            BlockPos steamEnd = portCell(EprPorts.STEAM).relative(Direction.SOUTH);
            towerWaterBefore = amount(field(level.getBlockEntity(TOWER), "output"));
            portBroken = portCache.getCapability();
            note("casse", "reacteur " + reactor(level, O) + ", conduit d'eau raccorde " + joined(level, waterEnd,
                    Direction.NORTH) + ", conduit de vapeur raccorde " + joined(level, steamEnd, Direction.NORTH)
                    + ", tour " + cooling(level) + ", cache de NeoForge sur le piquage d'eau : "
                    + (portBroken == null ? "vide" : portBroken == portFirst ? "l'ancienne cuve" : "autre"));
            level.setBlock(O, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, EPR_FACING),
                    Block.UPDATE_ALL);
        }));
        ShotHarness.SHOTS.add(server("c_reconnexion", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, O);
            BlockPos waterEnd = portCell(EprPorts.WATER).relative(Direction.SOUTH);
            BlockPos steamEnd = portCell(EprPorts.STEAM).relative(Direction.SOUTH);
            int towerWater = amount(field(level.getBlockEntity(TOWER), "output"));
            verdict("reconnexion", r != null && towerWaterBefore > 0 && towerWater < towerWaterBefore
                    && joined(level, waterEnd, Direction.NORTH) && joined(level, steamEnd, Direction.NORTH),
                    "reacteur repose : eau de la tour " + towerWaterBefore + " -> " + towerWater + " mB, "
                            + (r == null ? "pas de reacteur" : r.water() + " mB dans l'EPR (ses baches ASG comprises)")
                            + ", conduit d'eau raccorde " + joined(level, waterEnd, Direction.NORTH)
                            + ", conduit de vapeur raccorde " + joined(level, steamEnd, Direction.NORTH));
            ResourceHandler<FluidResource> again = portCache.getCapability();
            verdict("cache de NeoForge", portFirst != null && portBroken == null && again != null
                    && again != portFirst && r != null && again == r.waterTank(), "piquage d'eau vu par un cache :"
                            + " reacteur pose " + (portFirst != null) + ", casse " + (portBroken == null ? "plus rien"
                            : "encore l'ancienne cuve") + ", repose " + (again == null ? "rien" : r != null
                            && again == r.waterTank() ? "la nouvelle cuve" : "une cuve perimee"));
        }));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            hud(false);
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}
