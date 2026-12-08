package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.DoHyAttachments;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.pool.PoolExchangerBlockEntity;
import fr.atraxterra.dohy.nuclear.pool.PoolRack;
import fr.atraxterra.dohy.nuclear.pool.RackHeat;
import fr.atraxterra.dohy.nuclear.shelter.DirectRadiation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.slf4j.Logger;

/** Temporaire : la piscine entiere (modele, rayonnement, chaleur, accident, lueur) (2026-12-09). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6100;
    private static final int Z0 = 6100;
    private static final int G = -60;
    private static final BlockPos DRY_FULL = new BlockPos(X0 + 9, G, Z0 + 2);
    private static final BlockPos DRY_FIVE = new BlockPos(X0 + 11, G, Z0 + 2);
    private static final BlockPos DRY_TWIN = new BlockPos(X0 + 15, G, Z0 + 2);
    private static final BlockPos HOT_ONE = new BlockPos(X0 + 9, G, Z0 + 10);
    private static final BlockPos COLD_ONE = new BlockPos(X0 + 11, G, Z0 + 10);
    private static final BlockPos POOL_MIDDLE = new BlockPos(X0 + 2, G, Z0 + 2);
    private static final BlockPos RACK_B = new BlockPos(X0 + 21, G, Z0 + 1);
    private static final BlockPos RACK_C = new BlockPos(X0 + 26, G, Z0 + 1);
    private static final BlockPos RACK_D = new BlockPos(X0 + 31, G, Z0 + 1);
    private static final BlockPos EXCHANGER = new BlockPos(X0 + 29, G + 1, Z0 + 1);
    private static final BlockPos RACK_E = new BlockPos(X0 + 36, G, Z0 + 1);
    private static final BlockPos FIRE = new BlockPos(X0 + 12, G, Z0 + 14);
    private static final BlockPos COUNT = new BlockPos(X0 + 18, G, Z0 + 14);
    private static final BlockPos ONE = new BlockPos(X0 + 1, G, Z0 + 3);
    private static final int[][] FILLS = {{12, 6, 3}, {12, 12, 9}, {1, 0, 12}};
    private static long countStart;

    private static final List<String> VERDICTS = new ArrayList<>();
    private static ArmorStand probeA;
    private static ArmorStand probeB;
    private static ArmorStand probeTwin;
    private static double heatB0;
    private static long tickB0;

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
                    VERDICTS.add(name + " EXCEPTION");
                }
            });
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)).defaultBlockState();
    }

    private static void verdict(String name, boolean ok, String detail) {
        LOG.info("dohy-shots: PISCINE {} {} -> {}", name, detail, ok ? "OK" : "ECHEC");
        VERDICTS.add(name + " " + (ok ? "OK" : "ECHEC"));
    }

    private static void look(ServerPlayer player, double ex, double ey, double ez, double tx, double ty, double tz) {
        double dx = tx - ex;
        double dy = ty - ey;
        double dz = tz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        command(player, String.format(Locale.ROOT, "tp %s %.3f %.3f %.3f %.2f %.2f", player.getName().getString(),
                ex, ey - 1.62d, ez, yaw, pitch));
    }

    @SuppressWarnings("unchecked")
    private static ItemStack hot(String id, boolean decayHeat) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
        DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(Identifier.parse("hbm:decay_heat"));
        if (type != null && decayHeat) {
            stack.set((DataComponentType<Boolean>) type, true);
        }
        return stack;
    }

    private static ItemStack rod(double heat) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("hbm:rbmk_fuel_ueu")));
        try {
            Class<?> type = Class.forName("com.hbm.items.machine.RBMKRodItem");
            type.getMethod("setCoreHeat", ItemStack.class, double.class).invoke(null, stack, heat);
            type.getMethod("setHullHeat", ItemStack.class, double.class).invoke(null, stack, heat);
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOG.error("dohy-shots: crayon RBMK", error);
        }
        return stack;
    }

    private static double hull(ItemStack stack) {
        try {
            Method method = Class.forName("com.hbm.items.machine.RBMKRodItem").getMethod("getHullHeat",
                    ItemStack.class);
            return (double) method.invoke(null, stack);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return -1.0d;
        }
    }

    private static void put(ServerLevel level, BlockPos pos, List<ItemStack> items) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (!(entity instanceof Container inventory)) {
            verdict("inventaire " + pos.toShortString(), false, "pas de Container : " + entity);
            return;
        }
        for (int slot = 0; slot < items.size(); slot++) {
            inventory.setItem(slot, items.get(slot));
        }
        entity.setChanged();
    }

    private static List<ItemStack> waste(int count) {
        String[] ids = {"hbm:waste_uranium", "hbm:waste_plutonium", "hbm:waste_mox", "hbm:waste_thorium"};
        List<ItemStack> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(hot(ids[i % ids.length], true));
        }
        return list;
    }

    private static int waterFaces(ServerLevel level, BlockPos pos) {
        try {
            BlockEntity entity = level.getBlockEntity(pos);
            Field field = entity.getClass().getDeclaredField("waterFaces");
            field.setAccessible(true);
            return field.getInt(entity);
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOG.error("dohy-shots: waterFaces illisible", error);
            return -1;
        }
    }

    private static double temperature(ServerLevel level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity == null ? -1.0d : entity.getData(DoHyAttachments.RACK_HEAT).temperature();
    }

    /** Un bassin : murs de briques autour de l'interieur [x0..x1] x [z0..z1], eau de G a top. */
    private static void basin(ServerLevel level, int x0, int x1, int z0, int z1, int top, boolean glass) {
        for (int x = x0 - 1; x <= x1 + 1; x++) {
            for (int z = z0 - 1; z <= z1 + 1; z++) {
                for (int y = G; y <= top + 1; y++) {
                    boolean edge = x == x0 - 1 || x == x1 + 1 || z == z0 - 1 || z == z1 + 1;
                    BlockPos pos = new BlockPos(x, y, z);
                    if (edge) {
                        boolean pane = glass && z == z1 + 1 && x >= x0 && x <= x1;
                        level.setBlock(pos, pane ? Blocks.GLASS.defaultBlockState()
                                : Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
                    } else if (y <= top) {
                        level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        }
    }

    private static void rackAt(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, block("hbm:machine_waste_drum"), Block.UPDATE_ALL);
    }

    private static double shareFrom(ServerLevel level, ArmorStand probe, BlockPos source, double[] info) {
        List<DirectRadiation.Source> sources = DirectRadiation.around(level, probe.position());
        double dose = 0.0d;
        for (DirectRadiation.Share share : DirectRadiation.shares(level, sources, probe, new int[] {100000})) {
            DirectRadiation.Source s = share.source();
            if (s.x() == source.getX() && s.y() == source.getY() && s.z() == source.getZ()) {
                dose += share.dose();
                info[0] = share.distance();
                info[1] = share.mass();
                info[2] = s.strength();
            }
        }
        return dose;
    }

    private static ArmorStand probe(ServerLevel level, double x, double y, double z) {
        ArmorStand stand = new ArmorStand(level, x, y, z);
        stand.setNoGravity(true);
        level.addFreshEntity(stand);
        return stand;
    }

    private static int count(ServerLevel level, BlockPos center, int radius, String id) {
        Block wanted = BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
        int found = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -2, -radius),
                center.offset(radius, 4, radius))) {
            if (level.getBlockState(pos).is(wanted)) {
                found++;
            }
        }
        return found;
    }

    private static int dry(ServerLevel level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity == null ? -1 : entity.getData(DoHyAttachments.RACK_HEAT).dry();
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 40, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "difficulty peaceful");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            player.getInventory().clearContent();
            player.setGameMode(GameType.SPECTATOR);
            look(player, X0 + 6.5d, G + 5.0d, Z0 + 8.5d, X0 + 2.5d, G, Z0 + 2.5d);
        }));
        ShotHarness.SHOTS.add(server("c_construire", 100, player -> {
            ServerLevel level = (ServerLevel) player.level();
            basin(level, X0, X0 + 4, Z0, Z0 + 4, G + 2, true);
            for (int i = 0; i < 3; i++) {
                for (int k = 0; k < 3; k++) {
                    BlockPos pos = new BlockPos(X0 + 1 + i, G, Z0 + 1 + k);
                    rackAt(level, pos);
                    put(level, pos, waste(FILLS[k][i]));
                }
            }
            for (BlockPos pos : new BlockPos[] {DRY_FULL, DRY_TWIN}) {
                rackAt(level, pos);
                put(level, pos, waste(12));
            }
            rackAt(level, DRY_FIVE);
            put(level, DRY_FIVE, waste(5));
            rackAt(level, HOT_ONE);
            put(level, HOT_ONE, List.of(hot("hbm:waste_uranium", true)));
            rackAt(level, COLD_ONE);
            put(level, COLD_ONE, List.of(hot("hbm:waste_uranium", false)));
            // Le bassin B (3 x 3 x 3) chauffe ; le puits C (des crayons RBMK a 1 500 degres) bout.
            basin(level, X0 + 20, X0 + 22, Z0, Z0 + 2, G + 2, false);
            rackAt(level, RACK_B);
            put(level, RACK_B, waste(12));
            basin(level, X0 + 26, X0 + 26, Z0 + 1, Z0 + 1, G + 1, false);
            rackAt(level, RACK_C);
            List<ItemStack> rods = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                rods.add(rod(1500.0d));
            }
            put(level, RACK_C, rods);
            // Le bassin D, a 80 degres, avec un echangeur dans son mur ouest, plein de caloporteur.
            basin(level, X0 + 30, X0 + 32, Z0, Z0 + 2, G + 2, false);
            rackAt(level, RACK_D);
            put(level, RACK_D, waste(12));
            level.getBlockEntity(RACK_D).setData(DoHyAttachments.RACK_HEAT, new RackHeat(80.0d, 0.0d, 0));
            level.setBlock(EXCHANGER, fr.atraxterra.dohy.nuclear.pool.DoHyPool.EXCHANGER.get().defaultBlockState(),
                    Block.UPDATE_ALL);
            ResourceHandler<FluidResource> pipe = level.getCapability(Capabilities.Fluid.BLOCK, EXCHANGER,
                    Direction.WEST);
            Fluid coolant = BuiltInRegistries.FLUID.getValue(Identifier.parse("hbm:coolant"));
            Fluid hotCoolant = BuiltInRegistries.FLUID.getValue(Identifier.parse("hbm:coolant_hot"));
            int in = 0;
            int wrong = -1;
            int pulled = -1;
            if (pipe != null) {
                try (Transaction transaction = Transaction.openRoot()) {
                    in = pipe.insert(FluidResource.of(coolant), 8000, transaction);
                    wrong = pipe.insert(FluidResource.of(hotCoolant), 1000, transaction);
                    pulled = pipe.extract(FluidResource.of(coolant), 1000, transaction);
                    transaction.commit();
                }
            }
            verdict("echangeur_tuyau", pipe != null && in == 8000 && wrong == 0 && pulled == 0,
                    "capacite=" + (pipe != null) + " froid verse=" + in + " chaud refuse=" + wrong
                            + " froid repris=" + pulled);
            // Le puits E, a 80 degres : un crayon RBMK a 80 degres doit y rester (NTM le menait a 20).
            basin(level, X0 + 36, X0 + 36, Z0 + 1, Z0 + 1, G + 1, false);
            rackAt(level, RACK_E);
            put(level, RACK_E, List.of(rod(80.0d)));
            level.getBlockEntity(RACK_E).setData(DoHyAttachments.RACK_HEAT, new RackHeat(80.0d, 0.0d, 0));
            // Un ratelier plein de dechets chauds, a sec, deja en feu (deux minutes a sec), et un autre
            // qui commence a compter.
            rackAt(level, FIRE);
            put(level, FIRE, waste(12));
            level.getBlockEntity(FIRE).setData(DoHyAttachments.RACK_HEAT, new RackHeat(20.0d, 0.0d, 125));
            rackAt(level, COUNT);
            put(level, COUNT, waste(12));
            countStart = level.getGameTime();
            probeA = probe(level, X0 + 9.5d, G, Z0 + 6.5d);
            probeB = probe(level, X0 + 2.5d, G + 3, Z0 + 2.5d);
            probeTwin = probe(level, X0 + 15.5d, G + 3, Z0 + 2.5d);
            look(player, X0 + 26.5d, G + 4.5d, Z0 + 4.5d, X0 + 26.5d, G + 1.0d, Z0 + 1.5d);
        }));
        ShotHarness.SHOTS.add(server("c_verifs", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            int middle = waterFaces(level, POOL_MIDDLE);
            int corner = waterFaces(level, new BlockPos(X0 + 1, G, Z0 + 1));
            int outside = waterFaces(level, DRY_FULL);
            verdict("faces_eau", middle == 5 && corner == 5 && outside == 0,
                    "milieu=" + middle + " coin=" + corner + " a sec=" + outside);
            double full = DirectRadiation.containerStrength(level, DRY_FULL);
            double five = DirectRadiation.containerStrength(level, DRY_FIVE);
            double hotOne = DirectRadiation.containerStrength(level, HOT_ONE);
            double coldOne = DirectRadiation.containerStrength(level, COLD_ONE);
            verdict("force", full > 0.0d && Math.abs(full - 12.0d * hotOne) < 0.02d * full,
                    String.format(Locale.ROOT, "12 chauds=%.3f 5=%.3f 1 chaud=%.3f 1 froid=%.3f (RAD/s)", full,
                            five, hotOne, coldOne));
            double[] infoA = new double[3];
            double doseA = shareFrom(level, probeA, DRY_FULL, infoA);
            double expectA = full / (infoA[0] * infoA[0]);
            verdict("distance", doseA > 0.0d && Math.abs(doseA - expectA) < 0.1d * expectA,
                    String.format(Locale.ROOT, "a %.2f blocs : %.4f RAD/s (force/d2 = %.4f, masse %.1f)",
                            infoA[0], doseA, expectA, infoA[1]));
            double[] infoB = new double[3];
            double[] infoT = new double[3];
            double doseB = shareFrom(level, probeB, POOL_MIDDLE, infoB);
            double doseT = shareFrom(level, probeTwin, DRY_TWIN, infoT);
            double ratio = doseT > 0.0d ? doseB / doseT : -1.0d;
            verdict("eau", ratio > 3.0e-4d && ratio < 5.0e-3d,
                    String.format(Locale.ROOT, "sous l'eau %.5f RAD/s (masse %.1f g/cm2), a l'air %.4f RAD/s"
                            + " (masse %.1f) : rapport %.2e", doseB, infoB[1], doseT, infoT[1], ratio));
            BlockState fullState = level.getBlockState(POOL_MIDDLE);
            BlockState one = level.getBlockState(ONE);
            boolean props = fullState.hasProperty(PoolRack.GLOW);
            int fullGlow = props ? fullState.getValue(PoolRack.GLOW) : -1;
            int oneGlow = props ? one.getValue(PoolRack.GLOW) : -1;
            verdict("lueur", fullGlow == 3 && oneGlow >= 1 && oneGlow < 3 && fullState.getLightEmission() == 11,
                    "12 chauds : glow=" + fullGlow + " lumiere=" + fullState.getLightEmission() + " ; 1 chaud : glow="
                            + oneGlow + " lumiere=" + one.getLightEmission());
            BlockState dryFull = level.getBlockState(DRY_FULL);
            verdict("pas_de_lueur_a_sec", dryFull.hasProperty(PoolRack.GLOW) && dryFull.getValue(PoolRack.GLOW) == 0,
                    "a sec : " + dryFull);
            heatB0 = temperature(level, RACK_B);
            tickB0 = level.getGameTime();
            LOG.info("dohy-shots: PISCINE debut B={} C={} D={} E={}", heatB0, temperature(level, RACK_C),
                    temperature(level, RACK_D), temperature(level, RACK_E));
            BlockEntity exchanger = level.getBlockEntity(EXCHANGER);
            if (exchanger instanceof PoolExchangerBlockEntity cooler) {
                LOG.info("dohy-shots: PISCINE echangeur froid={} chaud={} retire={} TU/t", cooler.cold(),
                        cooler.hot(), cooler.rate());
            }
        }));
        ShotHarness.SHOTS.add(server("p_puits_bout", 10, player -> look(player, X0 + 26.5d, G + 4.0d, Z0 + 3.8d,
                X0 + 26.5d, G + 0.8d, Z0 + 1.5d)));
        ShotHarness.SHOTS.add(server("p_tetes", 40, player -> look(player, X0 + 9.5d, G + 2.2d, Z0 + 3.2d,
                X0 + 9.5d, G + 0.6d, Z0 + 2.5d)));
        ShotHarness.SHOTS.add(server("p_bassin_dessus", 40, player -> look(player, X0 + 2.6d, G + 4.6d, Z0 + 3.9d,
                X0 + 2.5d, G + 0.5d, Z0 + 2.4d)));
        ShotHarness.SHOTS.add(server("p_echangeur", 40, player -> look(player, X0 + 28.0d, G + 2.2d, Z0 + 4.2d,
                X0 + 29.0d, G + 1.4d, Z0 + 1.5d)));
        ShotHarness.SHOTS.add(server("p_feu", 40, player -> look(player, X0 + 12.5d, G + 3.2d, Z0 + 18.5d,
                X0 + 12.5d, G + 0.8d, Z0 + 14.5d)));
        ShotHarness.SHOTS.add(server("c_attente", 200, player -> LOG.info("dohy-shots: PISCINE attente")));
        ShotHarness.SHOTS.add(server("c_verifs2", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            double heatB = temperature(level, RACK_B);
            double seconds = (level.getGameTime() - tickB0) / 20.0d;
            double rate = (heatB - heatB0) / seconds;
            verdict("chauffe", rate > 0.08d && rate < 0.2d,
                    String.format(Locale.ROOT, "bassin B : %.2f -> %.2f degres en %.0f s, %.3f degre/s (attendu"
                            + " ~0,14)", heatB0, heatB, seconds, rate));
            BlockState above = level.getBlockState(RACK_C.above());
            BlockState rackC = level.getBlockState(RACK_C);
            boolean dry = rackC.hasProperty(PoolRack.WATERLOGGED) && !rackC.getValue(PoolRack.WATERLOGGED);
            verdict("ebullition", above.isAir() && temperature(level, RACK_C) >= 99.9d,
                    "puits C : dessus=" + above + " ratelier=" + rackC + " a sec=" + dry + " temperature="
                            + temperature(level, RACK_C));
            BlockEntity exchanger = level.getBlockEntity(EXCHANGER);
            double heatD = temperature(level, RACK_D);
            if (exchanger instanceof PoolExchangerBlockEntity cooler) {
                verdict("echangeur", heatD < 60.0d && cooler.hot() > 0 && cooler.cold() < 8000,
                        String.format(Locale.ROOT, "bassin D : %.2f degres, froid %d mB, chaud %d mB, %.0f TU/t",
                                heatD, cooler.cold(), cooler.hot(), cooler.rate()));
            } else {
                verdict("echangeur", false, "pas d'echangeur : " + exchanger);
            }
            BlockEntity rackE = level.getBlockEntity(RACK_E);
            ItemStack rod = rackE instanceof Container inventory ? inventory.getItem(0) : ItemStack.EMPTY;
            boolean locked = rackE instanceof WorldlyContainer worldly
                    && !worldly.canTakeItemThroughFace(0, rod, Direction.DOWN);
            verdict("crayon", hull(rod) >= 75.0d && locked,
                    String.format(Locale.ROOT, "puits E : eau %.2f degres, gaine du crayon %.2f, bloque=%s",
                            temperature(level, RACK_E), hull(rod), locked));
        }));
        ShotHarness.SHOTS.add(server("c_verifs_feu", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            int fire = count(level, FIRE, 2, "minecraft:fire");
            int radon = count(level, FIRE, 4, "hbm:gas_radon_dense");
            int fallout = count(level, FIRE, 7, "hbm:fallout");
            verdict("feu", dry(level, FIRE) > 125 && fire > 0 && radon + fallout > 0,
                    "a sec depuis " + dry(level, FIRE) + " s : feu=" + fire + " radon=" + radon + " retombees="
                            + fallout);
            long seconds = (level.getGameTime() - countStart) / 20L;
            int counted = dry(level, COUNT);
            verdict("compte", counted >= seconds - 3 && counted <= seconds + 1,
                    "ratelier pose a sec il y a " + seconds + " s : compteur " + counted);
        }));
        ShotHarness.SHOTS.add(server("p_feu_apres", 20, player -> look(player, X0 + 12.5d, G + 3.2d, Z0 + 18.5d,
                X0 + 12.5d, G + 0.8d, Z0 + 14.5d)));
        ShotHarness.SHOTS.add(server("p_lueur_jour", 40, player -> look(player, X0 + 2.6d, G + 4.6d, Z0 + 3.9d,
                X0 + 2.5d, G + 0.5d, Z0 + 2.4d)));
        ShotHarness.SHOTS.add(server("p_lueur_nuit", 60, player -> {
            command(player, "time set midnight");
            look(player, X0 + 2.6d, G + 4.6d, Z0 + 3.9d, X0 + 2.5d, G + 0.5d, Z0 + 2.4d);
        }));
        ShotHarness.SHOTS.add(server("p_lueur_nuit_vitre", 40, player -> look(player, X0 + 2.5d, G + 1.3d,
                Z0 + 7.6d, X0 + 2.5d, G + 0.5d, Z0 + 2.5d)));
        ShotHarness.SHOTS.add(server("p_lueur_nuit_biais", 40, player -> look(player, X0 + 6.0d, G + 4.0d,
                Z0 + 6.0d, X0 + 2.5d, G + 0.5d, Z0 + 2.5d)));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            command(player, "time set noon");
            player.setGameMode(GameType.CREATIVE);
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}
