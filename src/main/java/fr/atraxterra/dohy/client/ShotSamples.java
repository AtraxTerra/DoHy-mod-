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
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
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
import net.minecraft.core.component.DataComponentType;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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

/** Temporaire : la centrale de l'EPR a turbine modulaire de NTM: Cursed (2026-12-10). */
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
    /** La turbine modulaire : ses pieces regardent le nord, son arbre file vers le sud depuis le coeur. */
    private static final Direction TURBINE_FACING = Direction.NORTH;
    private static final BlockPos TURBINE = O.offset(6, 4, 9);
    private static final BlockPos PORT_A = O.offset(6, 0, 11);
    private static final BlockPos PORT_B = O.offset(6, 0, 14);
    private static final int GENERATORS = 98;
    private static final BlockPos POWER_PORT = O.offset(6, 2, 17);
    private static final BlockPos[] TOWERS = {O.offset(21, 0, 14), O.offset(21, 0, 24)};
    private static final String[] TOWER_NAMES = {"tour nord", "tour sud"};
    private static final BlockPos STORE = O.offset(-8, 0, 17);
    private static final String HOT = "hbm:hotsteam";
    private static final String STEAM = "hbm:steam";
    private static final String SPENT = "hbm:spentsteam";
    private static final String WATER = "minecraft:water";
    private static final int START_WATER = 27_000_000;
    /** Ce que donnaient les deux Leviathan, reacteur a pleine puissance (mesure du jour). */
    private static final double LEVIATHAN_HE = 3_496_151.0d;
    /** D'apres le code de Cursed : 5 de charge par generateur, a 60 tours/s, 100 avec l'Overdrive III. */
    private static final double PER_GENERATOR = 5.0d * Math.pow(2.0d * Math.PI * 60.0d, 2.0d) * 0.04d;
    private static final double PER_GENERATOR_OD = 5.0d * Math.pow(2.0d * Math.PI * 100.0d, 2.0d) * 0.04d;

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
        return assemble(level, id, core, NTM_FACING);
    }

    private static BlockEntity assemble(ServerLevel level, String id, BlockPos core, Direction facing)
            throws ReflectiveOperationException {
        Block block = block(id);
        if (block == Blocks.AIR) {
            throw new IllegalStateException("bloc inconnu " + id);
        }
        block.getClass().getMethod("placeAssembled", LevelAccessor.class, BlockPos.class, Direction.class)
                .invoke(block, level, core, facing);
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

    // -- La turbine modulaire de Cursed, par reflexion : rien de Cursed n'est compile avec le mod ---

    /** Les pieces de la turbine, du coeur au dernier generateur : identifiant et case du coeur de la piece. */
    private static List<Object[]> turbineParts() {
        List<Object[]> parts = new ArrayList<>();
        parts.add(new Object[] {"leafia:modular_turbine_core", TURBINE});
        parts.add(new Object[] {"leafia:modular_turbine_shaft", O.offset(6, 4, 10)});
        parts.add(new Object[] {"leafia:modular_turbine_9x9_port_side", PORT_A});
        parts.add(new Object[] {"leafia:modular_turbine_9x9_blades", O.offset(6, 0, 12)});
        parts.add(new Object[] {"leafia:modular_turbine_9x9_separator", O.offset(6, 0, 13)});
        parts.add(new Object[] {"leafia:modular_turbine_9x9_port_side", PORT_B});
        parts.add(new Object[] {"leafia:modular_turbine_9x9_blades", O.offset(6, 0, 15)});
        for (int k = 0; k < GENERATORS; k++) {
            parts.add(new Object[] {"leafia:modular_turbine_3x3_generator", O.offset(6, 3, 17 + 3 * k)});
        }
        return parts;
    }

    private static BlockEntity turbine(ServerLevel level) {
        return level.getBlockEntity(TURBINE);
    }

    private static double real(Object target, String method) {
        return target != null && call(target, method) instanceof Number n ? n.doubleValue() : Double.NaN;
    }

    private static double realField(Object target, String name) {
        return field(target, name) instanceof Number n ? n.doubleValue() : Double.NaN;
    }

    private static List<?> stages(BlockEntity core) {
        return core != null && field(core, "stages") instanceof List<?> list ? list : List.of();
    }

    private static String stage(Object stage) {
        Object blades = field(stage, "blades");
        return String.format(Locale.ROOT, "%s, %s aube(s) de %d, travail %d mB, %s -> %s, aubes a %.2f",
                field(stage, "type") instanceof Fluid f ? id(f) : "?", call(blades, "size"),
                (long) realField(stage, "size"), number(stage, "lastConsumed"), tank(field(stage, "input")),
                tank(field(stage, "output")), realField(stage, "lastBladeEfficiency"));
    }

    private static String turbineState(BlockEntity core) {
        if (core == null) {
            return "pas de turbine";
        }
        StringBuilder text = new StringBuilder(String.format(Locale.ROOT, "longueur %d, %d etage(s), masse %.2f,"
                + " charge %.1f, %.2f tours/s, admission %.4f, turbulence %.2f, overdrive %d, %d HE ce tick",
                (long) real(core, "length"), stages(core).size(), real(core, "weight"),
                realField(core, "generatorLoad"), real(core, "rps"), real(core, "admission"),
                real(core, "turbulence"), (long) real(core, "overdrive"), (long) real(core, "generated")));
        List<?> all = stages(core);
        for (int i = 0; i < all.size(); i++) {
            text.append(" ; etage ").append(i + 1).append(' ').append(stage(all.get(i)));
        }
        return text.toString();
    }

    private static String portFluid(ServerLevel level, BlockPos port) {
        BlockEntity be = level.getBlockEntity(port);
        return be == null ? "pas de piquage" : call(be, "identifier") instanceof Fluid f ? id(f) : "aucun";
    }

    /** L'identifiant de fluide de NTM, regle sur un fluide : ce que le joueur tient pour regler un piquage. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ItemStack identifier(Fluid fluid) throws ReflectiveOperationException {
        Item found = null;
        for (Item item : BuiltInRegistries.ITEM) {
            if (item.getClass().getSimpleName().equals("FluidIdentifierItem") && (found == null
                    || BuiltInRegistries.ITEM.getKey(item).getPath().equals("fluid_identifier"))) {
                found = item;
            }
        }
        if (found == null) {
            throw new IllegalStateException("pas d'identifiant de fluide chez NTM");
        }
        Class<?> data = ntm("com.hbm.items.machine.FluidIdentifierData");
        DataComponentType type = null;
        List<String> seen = new ArrayList<>();
        for (DataComponentType<?> candidate : BuiltInRegistries.DATA_COMPONENT_TYPE) {
            Identifier key = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(candidate);
            if (key != null && key.getNamespace().equals("hbm") && key.getPath().contains("identifier")) {
                seen.add(key.toString());
                if (type == null || key.getPath().equals("fluid_identifier")) {
                    type = candidate;
                }
            }
        }
        Object value = null;
        for (Method m : data.getMethods()) {
            if (Modifier.isStatic(m.getModifiers()) && m.getReturnType() == data && m.getParameterCount() == 1
                    && m.getParameterTypes()[0].isAssignableFrom(fluid.getClass())) {
                value = m.invoke(null, fluid);
                break;
            }
        }
        if (value == null) {
            for (Constructor<?> c : data.getConstructors()) {
                Class<?>[] params = c.getParameterTypes();
                boolean fluids = params.length > 0;
                for (Class<?> p : params) {
                    fluids &= p.isAssignableFrom(fluid.getClass());
                }
                if (fluids) {
                    Object[] args = new Object[params.length];
                    Arrays.fill(args, fluid);
                    value = c.newInstance(args);
                    break;
                }
            }
        }
        if (type == null || value == null) {
            throw new IllegalStateException("identifiant illisible : composants " + seen + ", constructeurs "
                    + Arrays.toString(data.getConstructors()) + ", methodes " + Arrays.toString(data.getMethods()));
        }
        ItemStack stack = new ItemStack(found);
        stack.set(type, value);
        note("identifiant", BuiltInRegistries.ITEM.getKey(found) + " regle sur " + id(fluid) + " (composant "
                + BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type) + ", " + value + ")");
        return stack;
    }

    /** Un clic droit du joueur, un objet en main, comme le serveur le traite. */
    private static String click(ServerPlayer player, ItemStack held, BlockPos cell, Direction face) {
        ServerLevel level = (ServerLevel) player.level();
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(cell), face, cell, false);
        Object result = call(player.gameMode, "useItemOn", player, level, held, InteractionHand.MAIN_HAND, hit);
        if (result instanceof String text && text.startsWith("absent")) {
            result = call(level.getBlockState(cell), "useItemOn", held, level, player, InteractionHand.MAIN_HAND,
                    hit);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return result instanceof InteractionResult r ? r.getClass().getSimpleName() : String.valueOf(result);
    }

    private static Item overdrive() {
        Item item = item("hbm:upgrade_overdrive_3");
        if (item != null && item != net.minecraft.world.item.Items.AIR) {
            return item;
        }
        for (Item candidate : BuiltInRegistries.ITEM) {
            Identifier key = BuiltInRegistries.ITEM.getKey(candidate);
            if (key.getNamespace().equals("hbm") && key.getPath().contains("overdrive_3")) {
                return candidate;
            }
        }
        return net.minecraft.world.item.Items.AIR;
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
        double generatedSum;
        double rpsSum;
        double rpsMin = 1.0e9d;
        double rpsMax;
        double admissionSum;
        double turbulenceMax;
        final double[] work = new double[2];
        double spentSum;
        final int[] towerMax = new int[TOWERS.length];
        final long[] towerFull = new long[TOWERS.length];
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
            }
            BlockEntity core = turbine(level);
            if (core != null) {
                generatedSum += Math.max(0.0d, real(core, "generated"));
                double rps = real(core, "rps");
                rpsSum += rps;
                rpsMin = Math.min(rpsMin, rps);
                rpsMax = Math.max(rpsMax, rps);
                admissionSum += real(core, "admission");
                turbulenceMax = Math.max(turbulenceMax, real(core, "turbulence"));
                List<?> all = stages(core);
                for (int i = 0; i < Math.min(2, all.size()); i++) {
                    work[i] += number(all.get(i), "lastConsumed");
                }
            }
            for (int i = 0; i < TOWERS.length; i++) {
                BlockEntity tower = level.getBlockEntity(TOWERS[i]);
                if (tower == null) {
                    continue;
                }
                Object input = field(tower, "input");
                spentSum += amount(input);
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

        String summary(ServerLevel level) {
            EprBlockEntity r = reactor(level, O);
            return String.format(Locale.ROOT, "n=%.3f (min %.3f), chaleur %.0f TU/t, eau %d -> %d, vapeur EPR %d..%d"
                    + " mB, rejetee %.0f mB ; turbine %.2f tours/s (%.2f..%.2f), admission %.4f, turbulence au plus"
                    + " %.2f, %.0f HE/t, travail %.0f + %.0f mB/t ; vapeur basse pression aux tours %.0f mB/t ;"
                    + " stocke %.0f HE/t (stock %s HE) ; %s ; entree des tours au plus %s mB, pleine %s tick(s)",
                    r == null ? -1.0d : r.core().power(), powerMin, mean(removedSum), water0, water1, steamMin,
                    steamMax, vented, mean(rpsSum), rpsMin, rpsMax, mean(admissionSum), turbulenceMax,
                    mean(generatedSum), mean(work[0]), mean(work[1]), mean(spentSum), stored(), stock1,
                    cooling(level), Arrays.toString(towerMax), Arrays.toString(towerFull));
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
            // la turbine fait 300 blocs : ses troncons restent charges meme loin du joueur
            command(player, String.format(Locale.ROOT, "forceload add %d %d %d %d", X0 - 24, Z0 - 16, X0 + 32,
                    Z0 + 320));
            player.getInventory().clearContent();
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            hud(true);
            option("fov", 55);
            option("fovEffectScale", 0.0d);
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
            view(player, 6.0d, 60.0d, 15.1d, 6.0d, 0.0d, 15.0d);
        }));
        // Le chantier : l'EPR, son pupitre, les machines de NTM, puis la turbine de Cursed piece par piece
        ShotHarness.SHOTS.add(server("c_chantier", 160, player -> {
            ServerLevel level = (ServerLevel) player.level();
            floor(level, X0 - 85, X0 + 90, Z0 - 85, Z0 + 330);
            clear(level, X0 - 22, X0 + 30, Z0 - 16, Z0 + 32);
            clear(level, X0, X0 + 12, Z0 + 33, Z0 + 315);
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
            boolean built = true;
            int parts = 0;
            try {
                for (BlockPos tower : TOWERS) {
                    built &= assemble(level, "hbm:machine_tower_large", tower) != null;
                }
                built &= assemble(level, "hbm:machine_battery_redd", STORE) != null;
                for (Object[] part : turbineParts()) {
                    BlockEntity be = assemble(level, (String) part[0], (BlockPos) part[1], TURBINE_FACING);
                    built &= be != null;
                    parts += be != null ? 1 : 0;
                }
                note("turbine, coeur", id(level.getBlockState(TURBINE)) + " ; " + turbine(level).getClass().getName()
                        + ", sens " + call(turbine(level), "direction"));
                note("turbine, piquage 9x9", extent(level, PORT_A, 6, 10, 1) + " ; "
                        + level.getBlockEntity(PORT_A).getClass().getName());
                note("turbine, aubes 9x9", extent(level, O.offset(6, 0, 12), 6, 10, 0));
                note("turbine, generateur", extent(level, O.offset(6, 3, 17), 3, 4, 1) + " ; cases "
                        + cells(level, O.offset(6, 3, 17), 1, 2, -1, 1));
                note("turbine, dernier generateur", extent(level, O.offset(6, 3, 17 + 3 * (GENERATORS - 1)), 3, 4, 2)
                        + ", apres lui " + id(level.getBlockState(O.offset(6, 4, 18 + 3 * GENERATORS))));
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.error("dohy-shots: ECHEC pose", e);
                built = false;
            }
            verdict("pose", built && parts == 7 + GENERATORS && O.equals(c.link()) && c.reactor() == r
                    && wall(level, DESK, DESK_FACING) == EprConsoleBlock.Etat.ARRET, "machines de NTM et "
                    + parts + " pieces de turbine posees (" + (7 + GENERATORS) + " attendues) ; pupitre : "
                    + c.status().getString());
            // les piquages de l'EPR : la vapeur sort par la bride rouge du sud, l'eau entre par la bleue de l'est
            BlockPos waterCell = portCell(EprPorts.WATER, Direction.EAST);
            int filled = insert(level, waterCell, Direction.EAST, Fluids.WATER, START_WATER);
            note("piquages de l'EPR", filled + " mB d'eau entres par la bride bleue de l'est, generateurs de vapeur a "
                    + Math.round(r.sgLevel() * 100.0d) + " %");
        }));
        // Les deux piquages de vapeur, regles comme le joueur les regle : l'identifiant de fluide de NTM en main
        ShotHarness.SHOTS.add(server("c_identifiants", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            String a;
            String b;
            try {
                a = click(player, identifier(fluid(HOT)), PORT_A, Direction.NORTH);
                b = click(player, identifier(fluid(STEAM)), PORT_B, Direction.NORTH);
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.error("dohy-shots: ECHEC identifiant", e);
                a = b = "echec " + e;
            }
            boolean ok = HOT.equals(portFluid(level, PORT_A)) && STEAM.equals(portFluid(level, PORT_B));
            if (!ok) {
                note("identifiants a la main", "sans effet, reglage direct : " + call(level.getBlockEntity(PORT_A),
                        "identifier", fluid(HOT)) + ", " + call(level.getBlockEntity(PORT_B), "identifier",
                        fluid(STEAM)));
            }
            verdict("identifiants", ok, "piquage A " + a + " -> " + portFluid(level, PORT_A) + " ; piquage B " + b
                    + " -> " + portFluid(level, PORT_B));
        }));
        // L'assemblage : un clic droit, main vide, sur le coeur
        ShotHarness.SHOTS.add(server("c_assemblage", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            BlockEntity core = turbine(level);
            InteractionResult result = level.getBlockState(TURBINE).useWithoutItem(level, player,
                    new BlockHitResult(Vec3.atCenterOf(TURBINE), Direction.NORTH, TURBINE, false));
            String error = "";
            if (real(core, "length") == 0.0d) {
                error = " ; erreur : " + call(core, "assemble");
            }
            boolean ok = real(core, "length") == 300.0d && stages(core).size() == 2
                    && Math.abs(realField(core, "generatorLoad") - 5.0d * GENERATORS) < 0.01d
                    && Boolean.TRUE.equals(call(core, "assembled"));
            verdict("assemblage", ok, "clic " + result.getClass().getSimpleName() + " : " + turbineState(core)
                    + error);
        }));
        ShotHarness.SHOTS.add(server("p_plan_arret", 80, player -> {
        }));
        // Les conduits, les cables et la prise de courant
        ShotHarness.SHOTS.add(server("c_tuyaux", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            BlockPos steamEnd = portCell(EprPorts.STEAM, Direction.SOUTH).relative(Direction.SOUTH);
            BlockPos waterEnd = portCell(EprPorts.WATER, Direction.EAST).relative(Direction.EAST);
            int failed = 0;
            // la vapeur dense : de la bride rouge du sud au piquage A, par son cote est
            failed += run(player, HOT, steamEnd, O.offset(1, 0, 5), O.offset(11, 0, 5), O.offset(11, 0, 11));
            // la vapeur : du piquage A au piquage B, par le cote ouest
            failed += run(player, STEAM, O.offset(1, 0, 11), O.offset(1, 0, 14));
            // la vapeur basse pression : du piquage B, cote est, au flanc ouest des deux tours
            failed += run(player, SPENT, O.offset(11, 0, 14), O.offset(16, 0, 14), O.offset(16, 0, 24));
            // l'eau : du flanc est des tours a la bride bleue de l'est, par le nord
            failed += run(player, WATER, O.offset(26, 0, 27), O.offset(26, 0, 3), O.offset(3, 0, 3), waterEnd);
            // la prise de courant sous le premier generateur, puis un cable jusqu'au FEnSU
            level.setBlock(POWER_PORT, block("leafia:modular_turbine_port").defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.DOWN), Block.UPDATE_ALL);
            failed += run(player, null, O.offset(6, 1, 17), O.offset(6, 0, 17), O.offset(-3, 0, 17));
            int wrong = 0;
            for (Map.Entry<BlockPos, String> entry : PIPES.entrySet()) {
                if (!entry.getValue().equals(pipeFluid(level, entry.getKey()))) {
                    wrong++;
                }
            }
            Object[][] contacts = {
                {"vapeur dense <- EPR", steamEnd, Direction.NORTH},
                {"vapeur dense -> piquage A", O.offset(11, 0, 11), Direction.WEST},
                {"vapeur <- piquage A", O.offset(1, 0, 11), Direction.EAST},
                {"vapeur -> piquage B", O.offset(1, 0, 14), Direction.EAST},
                {"basse pression <- piquage B", O.offset(11, 0, 14), Direction.WEST},
                {"basse pression -> tour nord", O.offset(16, 0, 14), Direction.EAST},
                {"basse pression -> tour nord (sud)", O.offset(16, 0, 17), Direction.EAST},
                {"basse pression -> tour sud (nord)", O.offset(16, 0, 21), Direction.EAST},
                {"basse pression -> tour sud", O.offset(16, 0, 24), Direction.EAST},
                {"eau <- tour nord", O.offset(26, 0, 14), Direction.WEST},
                {"eau <- tour sud", O.offset(26, 0, 24), Direction.WEST},
                {"eau -> EPR", waterEnd, Direction.WEST},
                {"courant <- prise", O.offset(6, 1, 17), Direction.UP},
                {"courant -> FEnSU", O.offset(-3, 0, 17), Direction.WEST}};
            CONTACTS.addAll(Arrays.asList(contacts));
            boolean stray = joined(level, O.offset(1, 0, 12), Direction.EAST)
                    || joined(level, O.offset(11, 0, 10), Direction.WEST)
                    || joined(level, O.offset(1, 0, 13), Direction.EAST);
            verdict("tuyaux", failed == 0 && wrong == 0 && !stray, PIPES.size() + " conduits, " + CABLES.size()
                    + " cables, " + failed + " refuse(s), " + wrong + " mal regle(s), raccord en trop " + stray);
        }));
        ShotHarness.SHOTS.add(server("c_raccords", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            String missing = loose(level);
            BlockEntity port = level.getBlockEntity(POWER_PORT);
            Object bound = port == null ? null : field(port, "boundCore");
            verdict("raccords", "aucun".equals(missing) && bound == turbine(level), CONTACTS.size()
                    + " raccords attendus, manquants : " + missing + " ; prise de courant liee au coeur "
                    + (bound == turbine(level)));
            view(player, 44.0d, 24.0d, 52.0d, 5.0d, 3.0d, 16.0d);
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
                    String.format(Locale.ROOT, "%d assemblages, n=%.3f, %s", loaded, r.core().power(),
                            r.core().mode()));
            window = new Window("lancement", level, 100);
        }));
        ShotHarness.SHOTS.add(server("c_lancement", 20, player -> waitUntil = serverTicks + 400,
                () -> serverTicks >= waitUntil));
        ShotHarness.SHOTS.add(server("p_lancement", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            Window w = window;
            window = null;
            note("lancement", w.ticks + " ticks : " + w.summary(level));
            note("turbine", turbineState(turbine(level)));
        }));
        // Le regime : trois mille ticks en acceleration du serveur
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
            note("turbine", turbineState(turbine(level)));
            bilan(level, r, w, false);
            EprConsoleBlockEntity c = console(level, DESK);
            verdict("pupitre", wall(level, DESK, DESK_FACING) == EprConsoleBlock.Etat.MARCHE && c.reactor() == r,
                    c.status().getString());
            command(player, "weather clear 1000000");
            view(player, 44.0d, 24.0d, 52.0d, 5.0d, 3.0d, 16.0d);
        }));
        // Les captures de la centrale en marche
        ShotHarness.SHOTS.add(server("p_centrale", 80, player -> {
        }));
        ShotHarness.SHOTS.add(server("p_centrale_ouest", 80, player -> view(player, -34.0d, 22.0d, 46.0d, 6.0d,
                3.0d, 16.0d)));
        ShotHarness.SHOTS.add(server("p_plan", 80, player -> view(player, 6.0d, 60.0d, 15.1d, 6.0d, 0.0d, 15.0d)));
        ShotHarness.SHOTS.add(server("p_etages", 80, player -> view(player, -5.0d, 10.0d, 3.0d, 6.0d, 3.0d,
                13.0d)));
        ShotHarness.SHOTS.add(server("p_etages_est", 80, player -> view(player, 15.5d, 9.0d, 4.5d, 6.0d, 3.0d,
                13.0d)));
        ShotHarness.SHOTS.add(server("p_generateurs", 80, player -> view(player, 15.0d, 10.0d, 62.0d, 6.0d, 3.0d,
                18.0d)));
        ShotHarness.SHOTS.add(server("p_pupitre", 80, player -> {
            view(player, 0.5d, 2.5d, -13.6d, 0.5d, 1.7d, -8.5d);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                EprConsoleBlockEntity seen = mc.level != null
                        && mc.level.getBlockEntity(DESK) instanceof EprConsoleBlockEntity c ? c : null;
                verdict("pupitre vivant", seen != null && seen.live().linked() && seen.live().total() > 970
                        && EprConsoleRenderer.displays() >= 1, seen == null ? "pas de pupitre cote client"
                                : "lie " + seen.live().linked() + ", " + seen.live().total() + " pour mille");
            });
        }));
        // Ce que Cursed et NTM affichent quand on regarde, HUD visible
        ShotHarness.SHOTS.add(server("p_turbine_regard", 60, player -> {
            hud(false);
            guiScale(3);
            view(player, 6.5d, 4.6d, 7.2d, 6.5d, 4.5d, 9.5d);
        }));
        ShotHarness.SHOTS.add(server("p_piquage_regard", 60, player -> view(player, 6.5d, 1.8d, 8.6d, 6.5d, 1.5d,
                11.0d)));
        ShotHarness.SHOTS.add(server("p_generateur_regard", 60, player -> view(player, 9.2d, 4.6d, 20.5d, 7.0d,
                4.5d, 20.5d)));
        // Les ecrans : le reacteur, le stockage
        ShotHarness.SHOTS.add(server("s_reacteur", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, O);
            hud(true);
            guiScale(0);
            view(player, 0.5d, 2.4d, -3.5d, 0.5d, 1.5d, 0.5d);
            player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new EprMenu(id, inventory, r),
                    Component.translatable("block.dohy.epr")));
            mouseAway();
        }));
        ShotHarness.SHOTS.add(server("s_stockage", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            player.closeContainer();
            view(player, -8.0d, 2.4d, 12.5d, -8.0d, 1.5d, 15.5d);
            BlockPos cell = STORE.offset(0, 0, -2);
            InteractionResult result = level.getBlockState(cell).useWithoutItem(level, player,
                    new BlockHitResult(Vec3.atCenterOf(cell), Direction.NORTH, cell, false));
            note("ecran du stockage", id(level.getBlockState(cell)) + " : " + result.getClass().getSimpleName()
                    + ", menu ouvert : " + player.containerMenu.getClass().getName());
            mouseAway();
        }));
        // L'Overdrive III de NTM, pose sur le coeur d'un clic droit : la turbine est regulee a 100 tours/s
        ShotHarness.SHOTS.add(server("c_overdrive", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            player.closeContainer();
            String result = click(player, new ItemStack(overdrive()), TURBINE, Direction.NORTH);
            note("overdrive", BuiltInRegistries.ITEM.getKey(overdrive()) + " : clic " + result + ", overdrive "
                    + (long) real(turbine(level), "overdrive"));
            window = new Window("overdrive, regime", level, 500);
            waitUntil = serverTicks + 2_000;
            command(player, "tick sprint 2000");
        }, () -> serverTicks >= waitUntil));
        ShotHarness.SHOTS.add(server("c_overdrive_mesure", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            Window w = window;
            note("overdrive, regime", w.ticks + " ticks : " + w.summary(level));
            waterBefore = reactor(level, O).water();
            window = new Window("overdrive, mesure", level, 200);
            waitUntil = serverTicks + 600;
        }, () -> serverTicks >= waitUntil));
        ShotHarness.SHOTS.add(server("c_overdrive_bilan", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            EprBlockEntity r = reactor(level, O);
            Window w = window;
            window = null;
            note("overdrive, mesure", w.ticks + " ticks : " + w.summary(level));
            note("turbine", turbineState(turbine(level)));
            bilan(level, r, w, true);
            hud(false);
            guiScale(3);
            view(player, 6.5d, 4.6d, 7.2d, 6.5d, 4.5d, 9.5d);
        }));
        ShotHarness.SHOTS.add(server("p_turbine_regard_od", 60, player -> {
        }));
        // Toute la ligne : la distance de rendu portee a douze troncons
        ShotHarness.SHOTS.add(server("p_ligne_nord", 400, player -> {
            hud(true);
            guiScale(0);
            option("renderDistance", 12);
            view(player, 26.0d, 28.0d, -16.0d, 6.0d, 3.0d, 80.0d);
        }));
        ShotHarness.SHOTS.add(server("p_ligne_sud", 300, player -> view(player, 30.0d, 26.0d, 336.0d, 6.0d, 3.0d,
                220.0d)));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            option("renderDistance", 6);
            hud(false);
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }

    /** Les verdicts d'une mesure : la vapeur, la turbine, le stockage, l'eau, les tours. */
    private static void bilan(ServerLevel level, EprBlockEntity r, Window w, boolean od) {
        String tag = od ? "overdrive " : "";
        double heat = w.mean(w.removedSum);
        double hot = heat / EprBlockEntity.HEAT_PER_MB * EprBlockEntity.STEAM_PER_MB;
        double spent = w.mean(w.spentSum);
        verdict(tag + "vapeur", w.vented == 0.0d && w.steamMax < EprBlockEntity.STEAM / 2
                && Math.abs(spent - hot / 10.0d) < 0.03d * hot / 10.0d, String.format(Locale.ROOT, "%.0f TU/t repris"
                        + " au primaire : %.0f mB/t de vapeur dense, %.0f rejetes, reserve %d..%d mB ; %.0f mB/t de"
                        + " vapeur basse pression aux tours (%.0f attendus)", heat, hot, w.vented, w.steamMin,
                        w.steamMax, spent, hot / 10.0d));
        double per = od ? PER_GENERATOR_OD : PER_GENERATOR;
        double governed = od ? 100.0d : 60.0d;
        double expected = per * GENERATORS;
        double gen = w.mean(w.generatedSum);
        verdict(tag + "turbine", Math.abs(w.mean(w.rpsSum) - governed) < 0.025d * governed
                && Math.abs(gen - expected) < 0.05d * expected, String.format(Locale.ROOT, "%.2f tours/s"
                        + " (%.2f..%.2f, regulee a %.0f), admission %.4f : %.0f HE/t, soit %.0f par generateur (%.0f"
                        + " d'apres le code de Cursed, %.0f attendus pour %d) ; %.2f fois les deux Leviathan ; %.1f HE"
                        + " par TU", w.mean(w.rpsSum), w.rpsMin, w.rpsMax, governed, w.mean(w.admissionSum), gen,
                        gen / GENERATORS, per, expected, GENERATORS, gen / LEVIATHAN_HE, gen / heat));
        verdict(tag + "stockage", w.stored() > 0.99d * gen && w.stored() > 0.0d, String.format(Locale.ROOT,
                "%.0f HE/t stockes pour %.0f HE/t sortis de la turbine, stock %s HE", w.stored(), gen, w.stock1));
        double drift = (w.water1 - waterBefore) / (double) w.ticks;
        verdict(tag + "eau", Math.abs(drift) < 0.02d * hot / 10.0d, String.format(Locale.ROOT, "eau de l'EPR %d ->"
                + " %d mB en %d ticks : %+.1f mB/t pour %.0f mB/t vaporises", waterBefore, w.water1, w.ticks, drift,
                hot / 10.0d));
        boolean plumes = true;
        boolean room = true;
        for (int i = 0; i < TOWERS.length; i++) {
            plumes &= number(level.getBlockEntity(TOWERS[i]), "waterTimer") > 0L;
            room &= w.towerFull[i] == 0L;
        }
        verdict(tag + "tours", plumes && room, "entree des tours au plus " + Arrays.toString(w.towerMax)
                + " mB, pleine " + Arrays.toString(w.towerFull) + " tick(s) ; " + cooling(level));
    }
}
