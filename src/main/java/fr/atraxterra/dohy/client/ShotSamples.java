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
import net.minecraft.world.inventory.ContainerData;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.slf4j.Logger;

/** Temporaire : la centrale de l'EPR a turbines Leviathan de NTM NEXT (2026-12-10). */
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
    /** Deux Leviathan en cascade : le premier detend la vapeur dense (HP), le second la vapeur qu'il rend (BP). */
    private static final BlockPos[] LEVIATHANS = {O.offset(-4, 0, 17), O.offset(6, 0, 17)};
    private static final String[] NAMES = {"Leviathan HP", "Leviathan BP"};
    private static final BlockPos[] TOWERS = {O.offset(16, 0, 12), O.offset(16, 0, 22)};
    private static final String[] TOWER_NAMES = {"tour nord", "tour sud"};
    private static final BlockPos STORE = O.offset(-14, 0, 6);
    private static final String HOT = "hbm:hotsteam";
    private static final String STEAM = "hbm:steam";
    private static final String SPENT = "hbm:spentsteam";
    private static final String WATER = "minecraft:water";
    private static final int START_WATER = 27_000_000;
    /** Ce que donnait la meme centrale avant le rendement, a quatre turbines industrielles (mesure du jour). */
    private static final double BEFORE_HE = 457_956.0d;

    private static final List<String> VERDICTS = new ArrayList<>();
    private static final Map<BlockPos, String> PIPES = new LinkedHashMap<>();
    private static final List<BlockPos> CABLES = new ArrayList<>();
    private static final List<Object[]> CONTACTS = new ArrayList<>();
    private static volatile long serverTicks;
    private static volatile long waitUntil = Long.MAX_VALUE;
    private static volatile Window window;
    private static boolean hooked;
    private static int waterBefore;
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

    /** Le piquage d'une face du monde : sa case. */
    private static BlockPos portCell(EprPorts.Port[] ports, Direction side) {
        for (EprPorts.Port port : ports) {
            if (EprPorts.toWorld(EPR_FACING, port.side()) == side) {
                return Epr.toWorld(O, EPR_FACING, port.x(), port.y(), port.z());
            }
        }
        throw new IllegalStateException("pas de piquage sur la face " + side);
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
    private static String extent(ServerLevel level, BlockPos core, int rx, int h, int rz) {
        int[] min = {99, 99, 99};
        int[] max = {-99, -99, -99};
        int cells = 0;
        for (int dx = -rx; dx <= rx; dx++) {
            for (int dy = 0; dy <= h; dy++) {
                for (int dz = -rz; dz <= rz; dz++) {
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

    /** Les cases d'une machine, etage par etage : une ligne par z, une colonne par x. */
    private static String cells(ServerLevel level, BlockPos core, int rx, int h, int z0, int z1) {
        StringBuilder text = new StringBuilder();
        for (int dy = 0; dy <= h; dy++) {
            text.append(" y").append(dy).append(':');
            for (int dz = z0; dz <= z1; dz++) {
                text.append(' ');
                for (int dx = -rx; dx <= rx; dx++) {
                    text.append(id(level.getBlockState(core.offset(dx, dy, dz))).startsWith("hbm:") ? '#' : '.');
                }
            }
        }
        return text.toString();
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

    /** Le sol en dalle lisse, large : rien d'autre que la centrale dans le champ. */
    private static void floor(ServerLevel level, int x0, int x1, int z0, int z1) {
        BlockState slab = Blocks.SMOOTH_STONE.defaultBlockState();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                BlockPos pos = new BlockPos(x, G - 1, z);
                if (level.isLoaded(pos)) {
                    level.setBlock(pos, slab, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** Une option du jeu, par son nom : le champ de vision des captures ne depend pas de la version. */
    private static void option(String name, Object value) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            try {
                Object options = Minecraft.class.getField("options").get(mc);
                Object option = options.getClass().getMethod(name).invoke(options);
                Object before = option.getClass().getMethod("get").invoke(option);
                option.getClass().getMethod("set", Object.class).invoke(option, value);
                LOG.info("dohy-shots: NOTE option {} : {} -> {}", name, before,
                        option.getClass().getMethod("get").invoke(option));
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("dohy-shots: option " + name, e);
            }
        });
    }

    /** L'echelle de l'interface (0 : automatique), pour que les lignes de NTM tiennent dans l'image. */
    private static void guiScale(int scale) {
        option("guiScale", scale);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            try {
                Minecraft.class.getMethod("resizeDisplay").invoke(mc);
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("dohy-shots: echelle de l'interface", e);
            }
        });
    }

    private static int[] asg(EprBlockEntity r) {
        int[] all = new int[EprBlockEntity.TRAINS];
        for (int i = 0; i < all.length; i++) {
            all[i] = r.asg(i);
        }
        return all;
    }

    private static String secondary(EprBlockEntity r) {
        return r.water() + " mB d'eau, " + r.steam() + " mB de vapeur, ASG " + Arrays.toString(asg(r));
    }

    // -- Les Leviathan, les tours, le stockage -----------------------------------------------------

    private static Object[] tanks(BlockEntity turbine) {
        return field(turbine, "tanks") instanceof Object[] tanks ? tanks : new Object[0];
    }

    /** Ce que la turbine a fait a ce tick : vapeur prise, vapeur rendue (mB), courant (HE). */
    private static double[] info(BlockEntity turbine) {
        return field(turbine, "info") instanceof double[] info && info.length >= 3 ? info : new double[3];
    }

    private static double efficiency(BlockEntity turbine) {
        return call(turbine, "getEfficiency") instanceof Number n ? n.doubleValue() : -1.0d;
    }

    private static String machine(BlockEntity be) {
        Object[] tanks = tanks(be);
        if (tanks.length < 2) {
            return "pas une turbine : " + be;
        }
        return String.format(Locale.ROOT, "%s -> %s, rendement %.2f, tampon %d HE, en marche %s, ce tick %s",
                tank(tanks[0]), tank(tanks[1]), efficiency(be), number(be, "powerBuffer"), field(be, "operational"),
                Arrays.toString(info(be)));
    }

    /** Le levier du Leviathan, tire a la main : la case qui repond, ou null. */
    private static String lever(ServerPlayer player, ServerLevel level, BlockPos core) {
        BlockEntity be = level.getBlockEntity(core);
        int[][] tries = {{2, 1, 1}, {2, 0, 1}, {2, 1, 2}, {2, 0, 2}, {-2, 1, 1}, {-2, 0, 1}, {-2, 1, 2}, {-2, 0, 2}};
        StringBuilder tried = new StringBuilder();
        for (int[] t : tries) {
            BlockPos cell = core.offset(t[0], t[1], t[2]);
            BlockState state = level.getBlockState(cell);
            if (!id(state).startsWith("hbm:")) {
                tried.append(Arrays.toString(t)).append(" vide ; ");
                continue;
            }
            Direction face = t[0] > 0 ? Direction.EAST : Direction.WEST;
            InteractionResult result = state.useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(cell),
                    face, cell, false));
            tried.append(Arrays.toString(t)).append(' ').append(result.getClass().getSimpleName()).append(" ; ");
            if (HOT.equals(kind(tanks(be)[0]))) {
                LOG.info("dohy-shots: NOTE levier : {}", tried);
                return "case " + Arrays.toString(t) + " face " + face.getName();
            }
        }
        LOG.info("dohy-shots: NOTE levier : {}", tried);
        return null;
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
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < TOWERS.length; i++) {
            BlockEntity tower = level.getBlockEntity(TOWERS[i]);
            text.append(i == 0 ? "" : " ; ").append(TOWER_NAMES[i]).append(' ');
            if (tower == null) {
                text.append("absente");
                continue;
            }
            text.append(tank(field(tower, "input"))).append(" -> ").append(tank(field(tower, "output")))
                    .append(", panache ").append(number(tower, "waterTimer"));
        }
        return text.toString();
    }

    // -- La mesure, tick par tick ------------------------------------------------------------------

    /** Une fenetre de mesure : ce qui passe a chaque tick du serveur. */
    private static final class Window {
        final String name;
        final int logEvery;
        final BigInteger stock0;
        final int water0;
        long ticks;
        double vented;
        int steamMin = Integer.MAX_VALUE;
        int steamMax;
        double powerSum;
        double powerMin = 9.0d;
        double removedSum;
        int water1;
        BigInteger stock1 = BigInteger.ZERO;
        final double[] he = new double[LEVIATHANS.length];
        final double[] in = new double[LEVIATHANS.length];
        final double[] out = new double[LEVIATHANS.length];
        final int[] towerMax = new int[TOWERS.length];
        final long[] towerFull = new long[TOWERS.length];
        long asgTick = -1L;
        int asgWater;
        double asgHeat;
        volatile long tripTick = -1L;
        int tripWater;
        String trip = "";
        boolean failed;

        Window(String name, ServerLevel level, int logEvery) {
            this.name = name;
            this.logEvery = logEvery;
            this.stock0 = stock(level);
            EprBlockEntity r = reactor(level, O);
            this.water0 = r == null ? 0 : r.water();
            this.water1 = this.water0;
        }

        void sample(ServerLevel level) {
            EprBlockEntity r = reactor(level, O);
            if (r != null) {
                vented += r.vented();
                steamMin = Math.min(steamMin, r.steam());
                steamMax = Math.max(steamMax, r.steam());
                powerSum += r.core().power();
                powerMin = Math.min(powerMin, r.core().power());
                removedSum += r.core().removed();
                water1 = r.water();
                if (asgTick < 0L && r.asgFlow() != 0) {
                    asgTick = ticks + 1L;
                    asgWater = r.water();
                    asgHeat = removedSum;
                }
                if (tripTick < 0L && r.core().mode() == EprCore.Mode.AU) {
                    tripWater = r.water();
                    trip = r.core().trip().name();
                    tripTick = ticks + 1L;
                }
            }
            for (int i = 0; i < LEVIATHANS.length; i++) {
                BlockEntity be = level.getBlockEntity(LEVIATHANS[i]);
                if (be == null) {
                    continue;
                }
                double[] info = info(be);
                in[i] += info[0];
                out[i] += info[1];
                he[i] += info[2];
            }
            for (int i = 0; i < TOWERS.length; i++) {
                BlockEntity tower = level.getBlockEntity(TOWERS[i]);
                if (tower == null) {
                    continue;
                }
                Object input = field(tower, "input");
                towerMax[i] = Math.max(towerMax[i], amount(input));
                towerFull[i] += amount(input) >= capacity(input) ? 1 : 0;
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
            double sum = 0.0d;
            for (double one : he) {
                sum += one;
            }
            return mean(sum);
        }

        String summary(ServerLevel level) {
            EprBlockEntity r = reactor(level, O);
            StringBuilder text = new StringBuilder();
            text.append(String.format(Locale.ROOT, "n=%.3f (min %.3f), chaleur %.0f TU/t, eau %d -> %d, vapeur EPR"
                    + " %d..%d mB, rejetee %.0f mB ; ", r == null ? -1.0d : r.core().power(), powerMin,
                    mean(removedSum), water0, water1, steamMin, steamMax, vented));
            double now = 0.0d;
            for (int i = 0; i < LEVIATHANS.length; i++) {
                text.append(String.format(Locale.ROOT, "%s %.0f mB/t -> %.0f mB/t, %.0f HE/t ; ", NAMES[i],
                        mean(in[i]), mean(out[i]), mean(he[i])));
                BlockEntity be = level.getBlockEntity(LEVIATHANS[i]);
                now += be == null ? 0.0d : info(be)[2];
            }
            text.append(String.format(Locale.ROOT, "turbines %.0f HE/t en moyenne, %.0f HE/t a l'instant, stocke %.0f"
                    + " HE/t (stock %s HE) ; %s ; entree des tours au plus %s mB, pleine %s tick(s)", produced(),
                    now, stored(), stock1, cooling(level), Arrays.toString(towerMax), Arrays.toString(towerFull)));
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
            option("fov", 55);
            option("fovEffectScale", 0.0d);
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
            view(player, 1.5d, 54.0d, 9.1d, 1.5d, 0.0d, 9.0d);
        }));
        // Le chantier : l'EPR, son pupitre, puis les machines de NTM posees comme leurs objets les posent
        ShotHarness.SHOTS.add(server("c_chantier", 120, player -> {
            ServerLevel level = (ServerLevel) player.level();
            floor(level, X0 - 85, X0 + 90, Z0 - 85, Z0 + 95);
            clear(level, X0 - 22, X0 + 25, Z0 - 16, Z0 + 32);
            level.setBlock(O, DoHyEpr.EPR.get().defaultBlockState().setValue(EprBlock.FACING, EPR_FACING),
                    Block.UPDATE_ALL);
            EprBlockEntity r = reactor(level, O);
            r.serverTick();
            // une sauvegarde d'avant le rendement : sans la cle "yield", ses quantites sont a convertir
            String at = O.getX() + " " + O.getY() + " " + O.getZ();
            command(player, "data merge block " + at
                    + " {water:3000000,steam:500000,asg:[I;400000,200000,0,400000]}");
            r = reactor(level, O);
            String asIs = secondary(r);
            boolean kept = r.water() == 3_000_000 && r.steam() == 500_000
                    && Arrays.equals(asg(r), new int[] {400_000, 200_000, 0, 400_000});
            command(player, "data remove block " + at + " yield");
            r = reactor(level, O);
            String converted = secondary(r);
            boolean scaled = r.water() == 27_000_000 && r.steam() == 4_500_000
                    && Arrays.equals(asg(r), new int[] {3_600_000, 1_800_000, 0, 3_600_000});
            command(player, "data merge block " + at + " {asg:[I;3600000,3600000,3600000,3600000]}");
            r = reactor(level, O);
            String again = secondary(r);
            boolean stable = r.water() == 27_000_000 && r.steam() == 4_500_000
                    && Arrays.equals(asg(r), new int[] {3_600_000, 3_600_000, 3_600_000, 3_600_000});
            r.waterTank().set(0, FluidResource.of(Fluids.WATER), 0);
            r.steamTank().set(0, r.steamTank().getResource(0), 0);
            verdict("sauvegarde", kept && scaled && stable && r.water() == 0 && r.steam() == 0,
                    "ecrite au rendement " + EprBlockEntity.YIELD + " : " + asIs + " ; relue sans la cle (une"
                            + " sauvegarde d'avant) : " + converted + " ; reecrite et relue : " + again);
            level.setBlock(DESK, DoHyEpr.CONSOLE.get().defaultBlockState().setValue(EprConsoleBlock.FACING,
                    DESK_FACING), Block.UPDATE_ALL);
            EprConsoleBlockEntity c = console(level, DESK);
            for (int i = 0; i < 40; i++) {
                c.serverTick();
            }
            BlockEntity[] turbines = new BlockEntity[LEVIATHANS.length];
            boolean built = true;
            try {
                for (int i = 0; i < LEVIATHANS.length; i++) {
                    turbines[i] = assemble(level, "hbm:machine_chungus", LEVIATHANS[i]);
                    built &= turbines[i] != null && tanks(turbines[i]).length == 2;
                }
                for (BlockPos tower : TOWERS) {
                    built &= assemble(level, "hbm:machine_tower_large", tower) != null;
                }
                BlockEntity store = assemble(level, "hbm:machine_battery_redd", STORE);
                built &= store != null;
                note("leviathan", extent(level, LEVIATHANS[0], 3, 5, 11) + " ; piquages "
                        + openFaces(level, LEVIATHANS[0], 2, 4, 10) + " ; " + machine(turbines[0]) + " ; "
                        + turbines[0].getClass().getName());
                note("leviathan, ses cases (x -2..2 par z -10..4)", cells(level, LEVIATHANS[0], 2, 4, -10, 4));
                note("tours", extent(level, TOWERS[0], 5, 14, 5) + " ; " + cooling(level));
                note("stockage", extent(level, STORE, 5, 11, 3) + " ; " + (store == null ? "?"
                        : store.getClass().getName() + ", mode " + call(store, "getActiveMode") + ", stock "
                        + stock(level)));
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
            // les piquages : la vapeur sort par la bride rouge du sud, l'eau entre par la bride bleue de l'est
            BlockPos steamCell = portCell(EprPorts.STEAM, Direction.SOUTH);
            BlockPos waterCell = portCell(EprPorts.WATER, Direction.EAST);
            int steamRefused = insert(level, steamCell, Direction.SOUTH, Fluids.WATER, 1000);
            int filled = insert(level, waterCell, Direction.EAST, Fluids.WATER, START_WATER);
            verdict("piquages", handler(level, waterCell, Direction.EAST) != null
                    && handler(level, steamCell, Direction.SOUTH) != null && filled == START_WATER
                    && steamRefused == 0 && r.water() == START_WATER
                    && handler(level, waterCell, Direction.UP) == null,
                    "vapeur en " + steamCell.subtract(O) + " (sud), eau en " + waterCell.subtract(O) + " (est), "
                            + filled + " mB d'eau entres par la bride bleue, " + steamRefused + " par la rouge ;"
                            + " generateurs de vapeur a " + Math.round(r.sgLevel() * 100.0d) + " % de "
                            + EprBlockEntity.WATER + " mB");
        }));
        // Les conduits et les cables, poses a la main : un fluide par reseau
        ShotHarness.SHOTS.add(server("p_plan_arret", 80, player -> {
            ServerLevel level = (ServerLevel) player.level();
            BlockPos steamEnd = portCell(EprPorts.STEAM, Direction.SOUTH).relative(Direction.SOUTH);
            BlockPos waterEnd = portCell(EprPorts.WATER, Direction.EAST).relative(Direction.EAST);
            int failed = 0;
            // la vapeur dense : elle descend le long de l'enceinte et file entre les deux Leviathan
            failed += run(player, HOT, steamEnd, O.offset(1, 0, 5), O.offset(1, 0, 17), O.offset(-1, 0, 17));
            // la vapeur : un collecteur derriere les deux machines, de la sortie du HP a l'entree du BP
            failed += run(player, STEAM, O.offset(-4, 2, 22), O.offset(6, 2, 22));
            // la vapeur basse pression : du flanc du BP au couloir entre les deux tours
            failed += run(player, SPENT, O.offset(9, 0, 17), O.offset(19, 0, 17));
            // l'eau : du flanc est des deux tours a la bride bleue de l'est, par le nord
            failed += run(player, WATER, O.offset(21, 0, 25), O.offset(21, 0, 3), O.offset(3, 0, 3), waterEnd);
            // le courant : une barre devant les deux Leviathan, jusqu'au stockage
            failed += run(player, null, O.offset(-4, 0, 6));
            failed += run(player, null, O.offset(6, 0, 6), O.offset(6, 1, 6), O.offset(-9, 1, 6), O.offset(-9, 0, 6));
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
                {"vapeur dense -> Leviathan HP", O.offset(-1, 0, 17), Direction.WEST},
                {"vapeur <- Leviathan HP", O.offset(-4, 2, 22), Direction.NORTH},
                {"vapeur -> Leviathan BP", O.offset(6, 2, 22), Direction.NORTH},
                {"basse pression <- Leviathan BP", O.offset(9, 0, 17), Direction.WEST},
                {"basse pression -> tour nord (ouest)", O.offset(13, 0, 17), Direction.NORTH},
                {"basse pression -> tour nord (milieu)", O.offset(16, 0, 17), Direction.NORTH},
                {"basse pression -> tour nord (est)", O.offset(19, 0, 17), Direction.NORTH},
                {"basse pression -> tour sud (ouest)", O.offset(13, 0, 17), Direction.SOUTH},
                {"basse pression -> tour sud (milieu)", O.offset(16, 0, 17), Direction.SOUTH},
                {"basse pression -> tour sud (est)", O.offset(19, 0, 17), Direction.SOUTH},
                {"eau <- tour nord (nord)", O.offset(21, 0, 9), Direction.WEST},
                {"eau <- tour nord (milieu)", O.offset(21, 0, 12), Direction.WEST},
                {"eau <- tour nord (sud)", O.offset(21, 0, 15), Direction.WEST},
                {"eau <- tour sud (nord)", O.offset(21, 0, 19), Direction.WEST},
                {"eau <- tour sud (milieu)", O.offset(21, 0, 22), Direction.WEST},
                {"eau <- tour sud (sud)", O.offset(21, 0, 25), Direction.WEST},
                {"eau -> EPR", waterEnd, Direction.WEST},
                {"courant <- Leviathan HP", O.offset(-4, 0, 6), Direction.SOUTH},
                {"courant <- Leviathan BP", O.offset(6, 0, 6), Direction.SOUTH},
                {"courant -> stockage", O.offset(-9, 0, 6), Direction.WEST}};
            CONTACTS.addAll(Arrays.asList(contacts));
            looseBefore = loose(level);
            // la ou il ne faut pas de raccord : le long d'une paroi sans piquage
            boolean stray = joined(level, O.offset(1, 5, 5), Direction.NORTH)
                    || joined(level, O.offset(3, 5, 3), Direction.WEST)
                    || joined(level, O.offset(1, 0, 12), Direction.WEST)
                    || joined(level, O.offset(21, 0, 17), Direction.WEST);
            verdict("tuyaux", failed == 0 && wrong == 0 && !stray, PIPES.size() + " conduits, " + CABLES.size()
                    + " cables, " + failed + " refuse(s), " + wrong + " mal regle(s), raccord en trop " + stray
                    + " ; avant le levier, pas encore raccordes : " + looseBefore);
        }));
        // Le levier du Leviathan HP, tire a la main : il le regle sur la vapeur dense
        ShotHarness.SHOTS.add(server("c_levier", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            player.setShiftKeyDown(false);
            BlockEntity hp = level.getBlockEntity(LEVIATHANS[0]);
            BlockEntity lp = level.getBlockEntity(LEVIATHANS[1]);
            String before = tank(tanks(hp)[0]) + " -> " + tank(tanks(hp)[1]);
            String how = lever(player, level, LEVIATHANS[0]);
            boolean pulled = how != null;
            if (!pulled) {
                how = "levier introuvable, appel direct : " + call(hp, "onLeverPull");
            }
            verdict("levier", pulled && HOT.equals(kind(tanks(hp)[0])) && STEAM.equals(kind(tanks(lp)[0])),
                    "Leviathan HP : " + before + " devient " + tank(tanks(hp)[0]) + " -> " + tank(tanks(hp)[1]) + " ("
                            + how + ") ; Leviathan BP : " + tank(tanks(lp)[0]) + " -> " + tank(tanks(lp)[1]));
        }));
        ShotHarness.SHOTS.add(server("p_levier", 60, player -> view(player, 2.5d, 2.6d, 20.5d, -1.5d, 1.4d,
                18.5d)));
        ShotHarness.SHOTS.add(server("c_raccords", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            String missing = loose(level);
            BlockEntity hp = level.getBlockEntity(LEVIATHANS[0]);
            BlockEntity lp = level.getBlockEntity(LEVIATHANS[1]);
            verdict("raccords", "aucun".equals(missing) && STEAM.equals(kind(tanks(hp)[1]))
                    && SPENT.equals(kind(tanks(lp)[1])), CONTACTS.size() + " raccords attendus, manquants apres le"
                    + " levier : " + missing + " (avant : " + looseBefore + ") ; HP rend " + kind(tanks(hp)[1])
                    + ", BP rend " + kind(tanks(lp)[1]));
            view(player, 34.0d, 20.0d, 40.0d, 2.0d, 3.0d, 11.0d);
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
        // Les premieres secondes, a la vitesse du jeu : la vapeur arrive, les Leviathan tournent
        ShotHarness.SHOTS.add(server("c_lancement", 20, player -> waitUntil = serverTicks + 400,
                () -> serverTicks >= waitUntil));
        ShotHarness.SHOTS.add(server("p_lancement", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            Window w = window;
            window = null;
            note("lancement", w.ticks + " ticks : " + w.summary(level));
            for (int i = 0; i < LEVIATHANS.length; i++) {
                note(NAMES[i], machine(level.getBlockEntity(LEVIATHANS[i])));
            }
        }));
        // Le regime : trois mille ticks en acceleration du serveur, le temps que la boucle d'eau s'etablisse
        ShotHarness.SHOTS.add(server("c_regime", 20, player -> {
            window = new Window("regime", (ServerLevel) player.level(), 500);
            waitUntil = serverTicks + 3_000;
            command(player, "tick sprint 3000");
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
            BlockEntity hp = level.getBlockEntity(LEVIATHANS[0]);
            BlockEntity lp = level.getBlockEntity(LEVIATHANS[1]);
            note(NAMES[0], machine(hp));
            note(NAMES[1], machine(lp));
            double n = w.mean(w.powerSum);
            double heat = w.mean(w.removedSum);
            double steam = heat / EprBlockEntity.HEAT_PER_MB * EprBlockEntity.STEAM_PER_MB;
            double hpIn = w.mean(w.in[0]);
            double lpIn = w.mean(w.in[1]);
            double spent = w.mean(w.out[1]);
            double eff = efficiency(hp);
            verdict("vapeur", w.vented == 0.0d && w.steamMax < EprBlockEntity.STEAM / 2
                    && Math.abs(hpIn - steam) < 0.02d * steam && steam > 8.5d * 20_000.0d,
                    String.format(Locale.ROOT, "n moyen %.3f, %.0f TU/t repris au primaire : %.0f mB/t de vapeur dense"
                            + " attendus (%.0f avant le rendement), %.0f pris par le Leviathan HP, %.0f mB rejetes,"
                            + " reserve de vapeur %d..%d mB", n, heat, steam, steam / EprBlockEntity.YIELD, hpIn,
                            w.vented, w.steamMin, w.steamMax));
            double expected = eff * (2.0d * hpIn + 2.0d * lpIn);
            verdict("leviathans", Math.abs(lpIn - 10.0d * hpIn) < 0.02d * 10.0d * hpIn
                    && Math.abs(w.produced() - expected) < 0.01d * expected && eff > 0.0d,
                    String.format(Locale.ROOT, "HP %.0f mB/t de vapeur dense -> %.0f HE/t, BP %.0f mB/t de vapeur ->"
                            + " %.0f HE/t, total %.0f HE/t (rendement de turbine %.2f : %.0f attendus)", hpIn,
                            w.mean(w.he[0]), lpIn, w.mean(w.he[1]), w.produced(), eff, expected));
            verdict("rendement", Math.abs(w.produced() / heat - EprBlockEntity.YIELD * eff) < 0.02d
                    * EprBlockEntity.YIELD * eff, String.format(Locale.ROOT, "%.0f HE/t pour %.0f TU/t de chaleur :"
                            + " %.2f HE par TU (%d x %.2f = %.2f attendus) ; la meme centrale donnait %.0f HE/t avec"
                            + " quatre turbines industrielles : x %.2f", w.produced(), heat, w.produced() / heat,
                            EprBlockEntity.YIELD, eff, EprBlockEntity.YIELD * eff, BEFORE_HE,
                            w.produced() / BEFORE_HE));
            boolean plumes = true;
            boolean room = true;
            for (int i = 0; i < TOWERS.length; i++) {
                BlockEntity tower = level.getBlockEntity(TOWERS[i]);
                plumes &= number(tower, "waterTimer") > 0L;
                room &= w.towerFull[i] == 0L;
            }
            double drift = (w.water1 - waterBefore) / (double) w.ticks;
            verdict("tours", plumes && room && Math.abs(spent - steam / 10.0d) < 0.02d * steam / 10.0d,
                    String.format(Locale.ROOT, "%.0f mB/t de vapeur basse pression rendus par le BP (%.0f attendus),"
                            + " entree des tours au plus %s mB sur %d, pleine %s tick(s) ; %s", spent, steam / 10.0d,
                            Arrays.toString(w.towerMax), capacity(field(level.getBlockEntity(TOWERS[0]), "input")),
                            Arrays.toString(w.towerFull), cooling(level)));
            verdict("eau", Math.abs(drift) < 0.02d * steam / 10.0d, String.format(Locale.ROOT, "eau de l'EPR %d ->"
                    + " %d mB en %d ticks : %+.1f mB/t pour %.0f mB/t vaporises", waterBefore, w.water1, w.ticks,
                    drift, steam / 10.0d));
            verdict("stockage", w.stored() > 0.99d * w.produced() && w.stored() > 0.0d, String.format(Locale.ROOT,
                    "%.0f HE/t stockes pour %.0f HE/t sortis des turbines, stock %s HE, mode %s", w.stored(),
                    w.produced(), w.stock1, call(level.getBlockEntity(STORE), "getActiveMode")));
            EprConsoleBlockEntity c = console(level, DESK);
            verdict("pupitre", wall(level, DESK, DESK_FACING) == EprConsoleBlock.Etat.MARCHE && c.reactor() == r,
                    c.status().getString() + " ; mur " + wall(level, DESK, DESK_FACING));
            // ce que l'ecran recoit : les memes entiers courts qu'avant, qu'il multiplie par le rendement
            ContainerData data = r.data();
            long shownWater = data.get(EprMenu.WATER) * 1000L * EprBlockEntity.YIELD;
            long shownRate = (long) (data.get(EprMenu.STEAM_RATE) & 0xFFFF) * EprBlockEntity.YIELD;
            long shownTank = data.get(EprMenu.STEAM_TANK) * 1000L * EprBlockEntity.YIELD;
            double rate = r.core().removed() / EprBlockEntity.HEAT_PER_MB * EprBlockEntity.STEAM_PER_MB;
            verdict("ecran", Math.abs(shownWater - r.water()) <= 500L * EprBlockEntity.YIELD
                    && Math.abs(shownRate - rate) <= EprBlockEntity.YIELD
                    && Math.abs(shownTank - r.steam()) <= 500L * EprBlockEntity.YIELD
                    && data.get(EprMenu.STEAM_RATE) < 32_000 && data.get(EprMenu.WATER) < 32_000,
                    String.format(Locale.ROOT, "eau affichee %d mB (%d dans la cuve), debit de vapeur %d mB/t (%.0f),"
                            + " reserve %d mB (%d) ; entiers envoyes : %d, %d, %d", shownWater, r.water(), shownRate,
                            rate, shownTank, r.steam(), data.get(EprMenu.WATER), data.get(EprMenu.STEAM_RATE),
                            data.get(EprMenu.STEAM_TANK)));
            command(player, "weather clear 1000000");
            view(player, 34.0d, 20.0d, 40.0d, 2.0d, 3.0d, 11.0d);
        }));
        // Les captures de la centrale en marche
        ShotHarness.SHOTS.add(server("p_centrale", 80, player -> {
        }));
        ShotHarness.SHOTS.add(server("p_centrale_ouest", 80, player -> view(player, -30.0d, 20.0d, 40.0d, 2.0d,
                3.0d, 11.0d)));
        ShotHarness.SHOTS.add(server("p_centrale_nord", 80, player -> view(player, 28.0d, 16.0d, -26.0d, 3.0d,
                4.0d, 9.0d)));
        ShotHarness.SHOTS.add(server("p_salle_des_machines", 80, player -> view(player, 1.5d, 13.0d, 36.0d, 1.5d,
                4.0d, 12.0d)));
        ShotHarness.SHOTS.add(server("p_leviathans", 80, player -> view(player, -12.0d, 10.0d, 34.0d, 2.0d, 2.0d,
                14.0d)));
        ShotHarness.SHOTS.add(server("p_lignes_vapeur_eau", 80, player -> view(player, 11.0d, 16.0d, 18.0d, 0.5d,
                6.0d, 3.0d)));
        ShotHarness.SHOTS.add(server("p_tours", 80, player -> view(player, 36.0d, 12.0d, 40.0d, 15.0d, 6.0d,
                17.0d)));
        ShotHarness.SHOTS.add(server("p_stockage", 80, player -> view(player, -27.0d, 9.0d, 19.0d, -13.0d, 4.0d,
                6.0d)));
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
        // Ce que NTM affiche quand on regarde une machine, HUD visible
        ShotHarness.SHOTS.add(server("p_leviathan_hp_regard", 60, player -> {
            hud(false);
            guiScale(3);
            view(player, 0.5d, 2.0d, 15.5d, -3.0d, 1.5d, 15.5d);
        }));
        ShotHarness.SHOTS.add(server("p_leviathan_bp_regard", 60, player -> view(player, 2.5d, 2.0d, 15.5d, 5.0d,
                1.5d, 15.5d)));
        ShotHarness.SHOTS.add(server("p_tour_regard", 60, player -> view(player, 9.5d, 2.2d, 10.5d, 12.0d, 1.5d,
                10.5d)));
        ShotHarness.SHOTS.add(server("p_stockage_regard", 60, player -> view(player, -13.5d, 2.4d, 11.5d, -13.5d,
                1.5d, 8.5d)));
        // Les ecrans : le pupitre, le reacteur, le stockage
        ShotHarness.SHOTS.add(server("s_pupitre", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            hud(true);
            guiScale(0);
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
            view(player, -13.5d, 2.4d, 11.5d, -13.5d, 1.5d, 8.5d);
            BlockPos cell = STORE.offset(0, 0, 2);
            InteractionResult result = level.getBlockState(cell).useWithoutItem(level, player,
                    new BlockHitResult(Vec3.atCenterOf(cell), Direction.SOUTH, cell, false));
            note("ecran du stockage", id(level.getBlockState(cell)) + " : " + result.getClass().getSimpleName()
                    + ", menu ouvert : " + player.containerMenu.getClass().getName());
            mouseAway();
        }));
        // Le conduit de vapeur dense casse au ras du Leviathan : plus personne ne prend la vapeur
        ShotHarness.SHOTS.add(server("c_coupure", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            player.closeContainer();
            level.destroyBlock(O.offset(-1, 0, 17), false);
            view(player, 12.0d, 13.0d, -9.0d, 0.5d, 9.0d, 1.5d);
            waitUntil = serverTicks + 160;
        }, () -> serverTicks >= waitUntil));
        ShotHarness.SHOTS.add(server("c_soupapes_mesure", 20, player -> {
            window = new Window("soupapes", (ServerLevel) player.level(), 100);
            waitUntil = serverTicks + 200;
        }, () -> serverTicks >= waitUntil));
        ShotHarness.SHOTS.add(server("p_soupapes", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, O);
            Window w = window;
            window = null;
            note("soupapes", w.ticks + " ticks : " + w.summary(level));
            double steam = w.mean(w.removedSum) / EprBlockEntity.HEAT_PER_MB * EprBlockEntity.STEAM_PER_MB;
            double vented = w.vented / w.ticks;
            double lost = (w.water0 - w.water1) / (double) w.ticks;
            verdict("soupapes", r.steam() == EprBlockEntity.STEAM && Math.abs(vented - steam) < 0.01d * steam
                    && w.mean(w.in[0]) == 0.0d && r.data().get(EprMenu.VENTED) > 0
                    && r.core().mode() == EprCore.Mode.MARCHE, String.format(Locale.ROOT, "conduit casse : reserve"
                            + " de vapeur %d mB sur %d, %.0f mB/t rejetes pour %.0f produits, Leviathan HP %.0f"
                            + " mB/t, eau perdue %.0f mB/t, generateurs de vapeur a %.1f %%, %s, n=%.3f", r.steam(),
                            EprBlockEntity.STEAM, vented, steam, w.mean(w.in[0]), lost, r.sgLevel() * 100.0d,
                            r.core().mode(), r.core().power()));
        }));
        ShotHarness.SHOTS.add(server("s_soupapes", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, O);
            hud(true);
            view(player, 0.5d, 2.4d, -3.5d, 0.5d, 1.5d, 0.5d);
            player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new EprMenu(id, inventory, r),
                    Component.translatable("block.dohy.epr")));
            mouseAway();
        }));
        // L'eau ne revient plus : l'ASG demarre a 30 %, l'arret d'urgence tombe a 25 %, comme avant le rendement
        ShotHarness.SHOTS.add(server("c_eau_perdue", 20, player -> {
            player.closeContainer();
            window = new Window("eau perdue", (ServerLevel) player.level(), 100);
            waitUntil = serverTicks + 1_200;
            command(player, "tick sprint 900");
        }, () -> serverTicks >= waitUntil || (window != null && window.tripTick >= 0L)));
        ShotHarness.SHOTS.add(server("c_eau_perdue_fin", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, O);
            Window w = window;
            window = null;
            note("eau perdue", w.ticks + " ticks : " + w.summary(level));
            double full = EprBlockEntity.WATER;
            double rate = w.asgTick <= 0L ? 0.0d : w.asgHeat / w.asgTick / EprBlockEntity.HEAT_PER_MB;
            double toAsg = (w.water0 - EprBlockEntity.ASG_START * full) / rate;
            double feed = (double) EprBlockEntity.ASG_RATE * EprBlockEntity.TRAINS;
            double toTrip = (EprBlockEntity.ASG_START - 0.25d) * full / (rate - feed);
            verdict("eau perdue", w.asgTick > 0L && w.tripTick > w.asgTick
                    && Math.abs(w.asgTick - toAsg) < 0.02d * toAsg + 2.0d
                    && Math.abs(w.tripTick - w.asgTick - toTrip) < 0.03d * toTrip + 2.0d
                    && Math.abs(w.asgWater / full - EprBlockEntity.ASG_START) < 0.002d
                    && Math.abs(w.tripWater / full - 0.25d) < 0.002d && "NIVEAU_GV".equals(w.trip),
                    String.format(Locale.ROOT, "depuis %.1f %% d'eau, %.0f mB/t vaporises : ASG au tick %d a %.2f %%"
                            + " (%.0f attendus), arret d'urgence %s au tick %d a %.2f %% (%.0f ticks apres l'ASG,"
                            + " %.0f attendus avec %.0f mB/t d'ASG) ; a l'ancienne echelle : %.0f mB/t vaporises,"
                            + " %.0f mB/t d'ASG, les memes durees", 100.0d * w.water0 / full, rate, w.asgTick,
                            100.0d * w.asgWater / full, toAsg, w.trip, w.tripTick, 100.0d * w.tripWater / full,
                            (double) (w.tripTick - w.asgTick), toTrip, feed, rate / EprBlockEntity.YIELD,
                            feed / EprBlockEntity.YIELD));
            note("apres l'arret d'urgence", secondary(r) + ", " + r.core().mode() + ", n=" + r.core().power());
        }));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            player.closeContainer();
            hud(false);
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}
