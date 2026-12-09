package fr.atraxterra.dohy.nuclear.pool;

import fr.atraxterra.dohy.DoHyAttachments;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * La chaleur des piscines de combustible : le combustible chaud des rateliers ({@link DecayHeat})
 * chauffe l'eau de leur piscine ({@link Pool}), qui bout a 100 degres et s'evapore, couche par couche ;
 * on la refroidit avec le caloporteur de NTM NEXT, par des echangeurs de piscine
 * ({@link PoolExchangerBlockEntity}).
 *
 * <h2>Les chiffres (en TU, l'unite de chaleur de NTM)</h2>
 * Un bloc d'eau prend 500 TU par degre et 270 000 TU pour s'evaporer (le rapport de l'eau : il faut
 * cinq fois plus pour la vaporiser que pour la porter de 20 a 100 degres). La surface perd 0,02 TU/t
 * par degre au-dessus de l'ambiante et par bloc de surface. Un ratelier plein de douze dechets
 * chauds donne 96 TU/t : une piscine de 3 x 3 x 3 bout en une dizaine de minutes ; une de 7 x 7 x 5
 * plafonne vers 100 degres sans jamais y arriver avant que NTM ait refroidi les dechets.
 *
 * <h2>Le calcul</h2>
 * Chaque seconde, le premier ratelier d'une piscine qui passe fait son pas : la chaleur de tous ses
 * rateliers, moins ce que perd la surface et ce que prennent les echangeurs, chauffe la masse d'eau.
 * Passe 100 degres, la chaleur en trop fait bouillir la couche du haut : quand il y en a assez pour
 * la vaporiser toute (270 000 TU par bloc), elle disparait d'un coup, en vapeur (une couche entiere,
 * sinon l'eau voisine la remplacerait). La temperature est gardee sur chaque ratelier
 * ({@link RackHeat}) ; la piscine est relevee toutes les 10 s.
 */
public final class PoolHeat {

    public static final double AMBIENT = 20.0d;
    public static final double BOIL = 100.0d;
    /** TU par degre et par bloc d'eau. */
    public static final double WATER = 500.0d;
    /** TU pour vaporiser un bloc d'eau. */
    public static final double LATENT = 270_000.0d;
    /** TU/t perdus par degre au-dessus de l'ambiante et par bloc de surface. */
    public static final double SURFACE = 0.02d;
    /** Un pas par seconde. */
    static final int STEP = 20;
    private static final int RESCAN = 200;
    /** Toutes les 5 minutes, les rateliers qu'on ne voit plus (casses, decharges) sont oublies. */
    private static final int FORGET = 6000;

    private static final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Pool>> POOLS = new HashMap<>();
    private static long pruned;

    private PoolHeat() {
    }

    /** Le monde s'arrete : on oublie les piscines. */
    static void reset() {
        POOLS.clear();
        pruned = 0L;
    }

    /** Ce bloc est un ratelier de piscine (le fut de piscine de NTM). */
    static boolean isRack(BlockState state) {
        return state.hasProperty(PoolRack.FILL) && state.hasProperty(PoolRack.WATERLOGGED);
    }

    /** Le tick d'un ratelier (serveur), tous les ticks : une fois par seconde, la piscine fait son pas. */
    static void tick(ServerLevel level, BlockPos pos, long now) {
        if (now - pruned >= FORGET || now < pruned) {
            pruned = now;
            for (Long2ObjectOpenHashMap<Pool> known : POOLS.values()) {
                known.long2ObjectEntrySet().removeIf(entry -> now - entry.getValue().scanned > FORGET / 5);
            }
        }
        if (Math.floorMod(now + pos.hashCode(), STEP) != 0) {
            return;
        }
        Pool pool = pool(level, pos, now);
        if (pool == null || now - pool.lastStep < STEP) {
            return;
        }
        step(level, pool, now);
    }

    /** La piscine de ce ratelier, relevee au plus toutes les 10 s. */
    static Pool pool(ServerLevel level, BlockPos pos, long now) {
        Long2ObjectOpenHashMap<Pool> known = POOLS.computeIfAbsent(level.dimension(),
                key -> new Long2ObjectOpenHashMap<>());
        Pool pool = known.get(pos.asLong());
        if (pool != null && !pool.dirty && now - pool.scanned < RESCAN) {
            return pool;
        }
        Pool fresh = Pool.scan(level, pos, now);
        known.remove(pos.asLong());
        if (fresh == null) {
            return null;
        }
        if (pool != null) {
            // Les rateliers qui ne sont plus dans cette piscine la releveront de leur cote.
            fresh.lastStep = pool.lastStep;
            pool.dirty = true;
        }
        double sum = 0.0d;
        double boil = 0.0d;
        int count = 0;
        for (BlockPos rack : fresh.racks) {
            BlockEntity entity = level.getBlockEntity(rack);
            if (entity != null) {
                RackHeat heat = entity.getData(DoHyAttachments.RACK_HEAT);
                sum += heat.temperature();
                boil = Math.max(boil, heat.boil());
                count++;
            }
            known.put(rack.asLong(), fresh);
        }
        fresh.temperature = count > 0 ? sum / count : AMBIENT;
        fresh.boil = boil;
        return fresh;
    }

    /** La temperature de l'eau autour de ce ratelier (l'ambiante s'il n'y en a pas). */
    public static double temperature(BlockEntity rack) {
        return rack.getData(DoHyAttachments.RACK_HEAT).temperature();
    }

    /** Le pas d'une seconde d'une piscine. */
    static void step(ServerLevel level, Pool pool, long now) {
        pool.lastStep = now;
        double t = pool.temperature;
        if (pool.open) {
            // Un lac : la chaleur se perd, l'eau reste a l'ambiante.
            store(level, pool, AMBIENT, 0.0d);
            return;
        }
        double decay = 0.0d;
        for (BlockPos rack : pool.racks) {
            BlockEntity entity = level.getBlockEntity(rack);
            if (entity != null) {
                decay += DecayHeat.of(entity, t);
            }
        }
        double capacity = WATER * Math.max(1, pool.volume);
        double loss = SURFACE * pool.surface.size() * (t - AMBIENT);
        double exchanged = 0.0d;
        for (BlockPos exchanger : pool.exchangers) {
            if (level.getBlockEntity(exchanger) instanceof PoolExchangerBlockEntity cooler) {
                exchanged += cooler.cool(t, STEP);
            }
        }
        double next = t + (decay - loss) * STEP / capacity - exchanged / capacity;
        double boil = pool.boil;
        if (next > BOIL) {
            boil += (next - BOIL) * capacity;
            next = BOIL;
        } else if (next < BOIL - 0.5d) {
            boil = 0.0d;
        }
        if (boil > 0.0d) {
            List<BlockPos> layer = pool.topLayer();
            if (!layer.isEmpty() && boil >= LATENT * layer.size()) {
                boil -= LATENT * layer.size();
                evaporate(level, layer);
                pool.dirty = true;
            }
        }
        pool.temperature = next;
        pool.boil = boil;
        store(level, pool, next, boil);
        steam(level, pool, next);
    }

    private static void store(ServerLevel level, Pool pool, double temperature, double boil) {
        for (BlockPos rack : pool.racks) {
            BlockEntity entity = level.getBlockEntity(rack);
            if (entity != null) {
                RackHeat heat = entity.getData(DoHyAttachments.RACK_HEAT);
                RackHeat next = heat.withTemperature(temperature, boil);
                if (!next.equals(heat)) {
                    entity.setData(DoHyAttachments.RACK_HEAT, next);
                    entity.setChanged();
                }
            }
        }
    }

    /** La couche du haut part en vapeur : l'eau devient de l'air, les rateliers noyes se vident. */
    private static void evaporate(ServerLevel level, List<BlockPos> layer) {
        for (BlockPos cell : layer) {
            BlockState state = level.getBlockState(cell);
            if (state.is(Blocks.WATER)) {
                level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            } else if (state.hasProperty(BlockStateProperties.WATERLOGGED)
                    && state.getValue(BlockStateProperties.WATERLOGGED)) {
                level.setBlock(cell, state.setValue(BlockStateProperties.WATERLOGGED, false), Block.UPDATE_ALL);
            }
            level.sendParticles(ParticleTypes.CLOUD, cell.getX() + 0.5d, cell.getY() + 0.9d, cell.getZ() + 0.5d,
                    6, 0.3d, 0.2d, 0.3d, 0.02d);
        }
        BlockPos first = layer.get(0);
        level.playSound(null, first, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8f, 0.6f);
    }

    /** La vapeur au-dessus de l'eau chaude : quelques volutes a 70 degres, l'ebullition a 100. */
    private static void steam(ServerLevel level, Pool pool, double temperature) {
        if (temperature < 70.0d || pool.surface.isEmpty()) {
            return;
        }
        RandomSource random = level.getRandom();
        boolean boiling = temperature >= BOIL - 0.01d;
        int puffs = boiling ? Math.min(12, 2 + pool.surface.size() / 4) : 1 + (int) ((temperature - 70.0d) / 15.0d);
        for (int i = 0; i < puffs; i++) {
            BlockPos cell = BlockPos.of(pool.surface.getLong(random.nextInt(pool.surface.size())));
            double x = cell.getX() + random.nextDouble();
            double z = cell.getZ() + random.nextDouble();
            level.sendParticles(ParticleTypes.CLOUD, x, cell.getY() + 1.0d, z, 1, 0.1d, 0.05d, 0.1d, 0.01d);
            if (boiling) {
                level.sendParticles(ParticleTypes.BUBBLE, x, cell.getY() + 0.6d, z, 3, 0.2d, 0.2d, 0.2d, 0.05d);
            }
        }
        if (boiling && random.nextInt(4) == 0) {
            BlockPos cell = BlockPos.of(pool.surface.getLong(random.nextInt(pool.surface.size())));
            level.playSound(null, cell, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.6f, 0.8f);
        }
    }
}
