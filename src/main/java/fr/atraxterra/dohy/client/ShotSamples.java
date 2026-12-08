package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.shelter.Shelter;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Locale;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.common.Tags;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/** Temporaire : les abris anti-radiation, blocs etanches et maisons en beton (lot du 2026-12-08, suite). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    /** La radiation entretenue dehors, sous le seuil ou NTM abime les blocs (5). */
    private static final double OUTSIDE = 4.0d;
    private static final int X0 = 4000;
    private static final int Z0 = 4000;
    /** Le sol du monde plat : l'herbe en -61, l'air des -60. */
    private static final int FLOOR = -61;

    private static final List<BlockPos> KEEP = new ArrayList<>();
    private static final List<BlockPos> KEEP_INSIDE = new ArrayList<>();
    private static double keepInside;
    private static boolean listening;
    private static int ticks;
    private static final List<String> VERDICTS = new ArrayList<>();
    private static double woodHere = -1.0d;
    private static double bricksHere = -1.0d;
    private static double radsBefore;
    private static long since;
    private static double floorRate;

    private ShotSamples() {
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return serverUntil(name, extra, null, action);
    }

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

    private static void playerCommand(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    private static void listen() {
        if (listening) {
            return;
        }
        listening = true;
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (++ticks % 10 != 0) {
                return;
            }
            MinecraftServer server = event.getServer();
            for (BlockPos pos : KEEP) {
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                        String.format(Locale.ROOT, "hbmrad set %d %d %d %s", pos.getX(), pos.getY(), pos.getZ(),
                                OUTSIDE));
            }
            for (BlockPos pos : KEEP_INSIDE) {
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                        String.format(Locale.ROOT, "hbmrad set %d %d %d %s", pos.getX(), pos.getY(), pos.getZ(),
                                keepInside));
            }
        });
    }

    /** Le coin de la maison numero {@code index} : chacune dans sa propre section de 16 blocs. */
    private static BlockPos corner(int index) {
        return new BlockPos(X0 + 32 * index + 5, FLOOR, Z0 + 5);
    }

    /** Une maison de 5 x 5 x 5 en {@code wall} (sol, murs, toit), 3 x 3 x 3 d'air dedans. */
    private static void house(ServerLevel level, int index, BlockState wall) {
        BlockPos c = corner(index);
        for (int dx = -2; dx <= 6; dx++) {
            for (int dz = -2; dz <= 6; dz++) {
                for (int dy = 1; dy <= 6; dy++) {
                    level.setBlock(c.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        for (int dx = 0; dx <= 4; dx++) {
            for (int dz = 0; dz <= 4; dz++) {
                for (int dy = 0; dy <= 4; dy++) {
                    boolean shell = dx == 0 || dx == 4 || dz == 0 || dz == 4 || dy == 0 || dy == 4;
                    level.setBlock(c.offset(dx, dy, dz), shell ? wall : Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_ALL);
                }
            }
        }
    }

    private static BlockState door(boolean open, DoubleBlockHalf half) {
        return Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)
                .setValue(DoorBlock.HALF, half).setValue(DoorBlock.OPEN, open);
    }

    /** Une porte en chene dans le mur nord (z = 0), au milieu, fermee ou ouverte. */
    private static void door(ServerLevel level, int index, boolean open) {
        BlockPos c = corner(index);
        level.setBlock(c.offset(2, 1, 0), door(open, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS);
        level.setBlock(c.offset(2, 2, 0), door(open, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
    }

    /** Deux vitres dans le mur est (x = 4), a hauteur des yeux. */
    private static void window(ServerLevel level, int index) {
        BlockPos c = corner(index);
        for (int dz = 1; dz <= 3; dz += 2) {
            BlockPos pos = c.offset(4, 2, dz);
            level.setBlock(pos, Blocks.GLASS_PANE.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (int dz = 1; dz <= 3; dz += 2) {
            BlockPos pos = c.offset(4, 2, dz);
            level.setBlock(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos),
                    Block.UPDATE_ALL);
        }
    }

    private static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)).defaultBlockState();
    }

    /** Dans la maison, au milieu, regard vers le mur est. */
    private static void enter(ServerPlayer player, int index) {
        BlockPos c = corner(index);
        command(player, String.format(Locale.ROOT, "tp %s %.2f %.2f %.2f -90 10", player.getName().getString(),
                c.getX() + 2.5d, c.getY() + 1.0d, c.getZ() + 2.5d));
    }

    /** La radiation entretenue juste a cote de la maison, dans sa section. */
    private static void outside(int index) {
        KEEP.clear();
        KEEP.add(corner(index).offset(-3, 2, 2));
    }

    private static Shelter.Result measure(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        BlockPos room = player.blockPosition();
        return Shelter.measure(level, player.getEyePosition(), room);
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.3g", value);
    }

    private static void report(ServerPlayer player, String name, double low, double high) {
        Shelter.Result result = measure(player);
        double min = 1.0d;
        double max = 0.0d;
        for (Shelter.Ray ray : result.rays()) {
            if (ray.reached()) {
                min = Math.min(min, ray.passed());
                max = Math.max(max, ray.passed());
            }
        }
        boolean ok = result.here() >= low && result.here() <= high;
        LOG.info("dohy-shots: ABRI {} ici={} entre={} murs={}/96 atteints={} dehors={} passe moy={} min={} max={}"
                        + " attendu [{} ; {}] -> {}", name, fmt(result.here()), fmt(result.leak()), result.walled(),
                result.reached(), fmt(result.outside()), fmt(result.passed()), fmt(min), fmt(max), fmt(low),
                fmt(high), ok ? "OK" : "ECHEC");
        VERDICTS.add(name + " " + (ok ? "OK" : "ECHEC"));
        if (name.equals("bois")) {
            woodHere = result.here();
        }
        if (name.equals("pierre_taillee")) {
            bricksHere = result.here();
        }
        playerCommand(player, "abri");
    }

    private static double rads(ServerPlayer player) {
        try {
            Method radiation = Class.forName("com.hbm.extprop.LivingHazards").getMethod("radiation",
                    LivingEntity.class);
            return ((Number) radiation.invoke(null, player)).doubleValue();
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOG.error("dohy-shots: radiation du joueur illisible", error);
            return -1.0d;
        }
    }

    /**
     * Une maison, puis sa mesure. La piece garde d'abord la radiation de l'air qu'elle a enfermee en se
     * fermant : on la remet a zero, puis on laisse quatre secondes aux abris pour y faire entrer ce qui
     * traverse les murs. Trois captures : la piece, la remise a zero, /abri dans le chat.
     */
    private static void house(String name, int index, Consumer<ServerLevel> build, double low, double high) {
        ShotHarness.SHOTS.add(server("a" + index + "_" + name, 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            KEEP.clear();
            KEEP_INSIDE.clear();
            build.accept(level);
            outside(index);
            enter(player, index);
        }));
        ShotHarness.SHOTS.add(server("a" + index + "_" + name + "_purge", 80, player -> {
            BlockPos room = corner(index).offset(2, 2, 2);
            command(player, String.format(Locale.ROOT, "hbmrad set %d %d %d 0", room.getX(), room.getY(),
                    room.getZ()));
            LOG.info("dohy-shots: ABRI {} avant remise a zero : {}", name, fmt(measure(player).here()));
        }));
        ShotHarness.SHOTS.add(server("a" + index + "_" + name + "_mesure", 30,
                player -> report(player, name, low, high)));
    }

    /** L'etat a verifier : une porte ou une trappe fermee, sinon l'etat par defaut. */
    private static BlockState closed(Block block) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.OPEN)) {
            state = state.setValue(BlockStateProperties.OPEN, false);
        }
        return state;
    }

    /** L'inventaire : les blocs etanches par mod, les cas attendus, les blocs pleins restes ouverts. */
    private static void audit() {
        int total = 0;
        int sealedCount = 0;
        Map<String, Integer> perMod = new TreeMap<>();
        Map<String, List<String>> open = new TreeMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            total++;
            BlockState state = closed(block);
            Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            if (Shelter.sealed(state)) {
                sealedCount++;
                perMod.merge(id.getNamespace(), 1, Integer::sum);
            } else if (Block.isShapeFullBlock(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))
                    && !state.is(BlockTags.MINEABLE_WITH_SHOVEL) && !state.is(Tags.Blocks.ORES)
                    && !state.is(BlockTags.LEAVES) && !state.hasBlockEntity()) {
                open.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>()).add(id.getPath());
            }
        }
        LOG.info("dohy-shots: ETANCHES {} blocs sur {} : {}", sealedCount, total, perMod);
        for (Map.Entry<String, List<String>> entry : open.entrySet()) {
            List<String> ids = entry.getValue();
            for (int i = 0; i < ids.size(); i += 60) {
                LOG.info("dohy-shots: OUVERTS {} ({}) : {}", entry.getKey(), ids.size(),
                        String.join(" ", ids.subList(i, Math.min(ids.size(), i + 60))));
            }
        }
        Map<String, Boolean> expected = new LinkedHashMap<>();
        for (String id : new String[] {"minecraft:white_concrete", "minecraft:black_concrete", "minecraft:terracotta",
                "minecraft:red_terracotta", "minecraft:glowstone", "minecraft:sea_lantern", "minecraft:bricks",
                "minecraft:stone_bricks", "minecraft:oak_planks", "minecraft:glass", "minecraft:iron_block",
                "minecraft:copper_block", "minecraft:cut_copper", "minecraft:oak_slab", "minecraft:oak_door",
                "hbm:concrete_smooth", "hbm:concrete", "hbm:concrete_white", "hbm:concrete_super",
                "hbm:concrete_ext_hazard", "hbm:concrete_smooth_slab", "hbm:concrete_smooth_stairs",
                "hbm:brick_concrete_slab", "hbm:ducrete_slab", "hbm:reinforced_stone", "hbm:deco_steel",
                "hbm:deco_lead", "hbm:block_steel", "hbm:block_tungsten", "hbm:sandbags", "hbm:hazmat",
                "hbm:crate_lead",
                "hbm:door_metal", "hbm:trapdoor_steel", "hbm:asphalt", "palamod:paladium_block",
                "palamod:findium_block", "minecraft:sulfur_bricks", "minecraft:cinnabar_bricks",
                "minecraft:copper_bulb", "hbm:pink_planks", "hbm:glass_ash", "hbm:brick_jungle",
                "palamod:compressed_quartz", "palamod:mystical_bookshelf"}) {
            expected.put(id, true);
        }
        for (String id : new String[] {"hbm:block_uranium", "hbm:block_thorium", "hbm:block_plutonium",
                "hbm:block_u235", "hbm:block_yellowcake", "hbm:block_pu_mix", "hbm:rad_absorber", "hbm:corium_block",
                "hbm:fallout", "minecraft:stone", "minecraft:dirt", "minecraft:oak_leaves",
                "minecraft:white_concrete_powder", "minecraft:sand"}) {
            expected.put(id, false);
        }
        int bad = 0;
        for (Map.Entry<String, Boolean> entry : expected.entrySet()) {
            Identifier id = Identifier.parse(entry.getKey());
            if (!BuiltInRegistries.BLOCK.containsKey(id)) {
                LOG.info("dohy-shots: ATTENDU {} absent du jeu", id);
                continue;
            }
            BlockState state = closed(BuiltInRegistries.BLOCK.getValue(id));
            boolean sealed = Shelter.sealed(state);
            boolean ok = sealed == entry.getValue();
            if (!ok) {
                bad++;
            }
            LOG.info("dohy-shots: ATTENDU {} etanche={} densite={} -> {}", id, sealed, fmt(Shelter.density(state)),
                    ok ? "OK" : "ECHEC");
        }
        VERDICTS.add("inventaire " + (bad == 0 ? "OK" : "ECHEC (" + bad + ")"));
    }

    static void register() {
        ShotHarness.SHOTS.add(server("b_depart", 40, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "difficulty peaceful");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            command(player, "effect give " + player.getName().getString() + " night_vision infinite 0 true");
            player.setGameMode(GameType.CREATIVE);
            player.getInventory().clearContent();
            listen();
            audit();
            enter(player, 0);
        }));

        // Un bloc d'uranium a l'air libre emet toujours (il n'est pas etanche).
        ShotHarness.SHOTS.add(server("b0_uranium", 100, player -> {
            KEEP.clear();
            KEEP_INSIDE.clear();
            ServerLevel level = (ServerLevel) player.level();
            BlockPos at = corner(0).offset(2, 1, 2);
            level.setBlock(at, block("hbm:block_uranium"), Block.UPDATE_ALL);
            command(player, String.format(Locale.ROOT, "tp %s %.2f %.2f %.2f -90 10", player.getName().getString(),
                    at.getX() - 2.5d, at.getY() + 0.0d, at.getZ() + 0.5d));
            LOG.info("dohy-shots: URANIUM pose : {} etanche={}", level.getBlockState(at),
                    Shelter.sealed(level.getBlockState(at)));
        }));
        ShotHarness.SHOTS.add(server("b0_uranium_mesure", 30, player -> {
            double here = measure(player).here();
            boolean ok = here > 1.0e-4d;
            LOG.info("dohy-shots: URANIUM radiation a 2 blocs : {} RAD/s -> {}", fmt(here), ok ? "OK" : "ECHEC");
            VERDICTS.add("uranium " + (ok ? "OK" : "ECHEC"));
            ((ServerLevel) player.level()).setBlock(corner(0).offset(2, 1, 2), Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL);
        }));

        double concrete = OUTSIDE * Math.pow(10.0d, -2.3d * 100.0d / 70.0d);
        house("beton_vanilla", 1, level -> house(level, 1, block("minecraft:white_concrete")), concrete * 0.1d,
                concrete * 1.5d);
        house("beton_ntm", 2, level -> house(level, 2, block("hbm:concrete_smooth")), concrete * 0.1d,
                concrete * 1.5d);
        double clay = OUTSIDE * Math.pow(10.0d, -2.0d * 100.0d / 70.0d);
        house("terre_cuite", 3, level -> house(level, 3, block("minecraft:terracotta")), clay * 0.1d, clay * 1.5d);
        double sand = OUTSIDE * Math.pow(10.0d, -1.6d * 100.0d / 70.0d);
        // Un mur de sacs de sable fait un demi-bloc d'epaisseur, avec des jours aux angles.
        double bags = OUTSIDE * Math.pow(10.0d, -1.6d * 50.0d / 70.0d);
        house("sacs_de_sable", 4, level -> house(level, 4, block("hbm:sandbags")), bags * 0.1d, bags * 1.5d);

        ShotHarness.SHOTS.add(server("b9_fin", 20, player -> {
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
            KEEP.clear();
            KEEP_INSIDE.clear();
        }));
    }
}
