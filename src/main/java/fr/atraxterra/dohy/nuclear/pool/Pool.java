package fr.atraxterra.dohy.nuclear.pool;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * Une piscine : l'eau d'un seul tenant autour d'un ratelier (l'eau des rateliers noyes comprise),
 * les rateliers qui y trempent et les echangeurs qui la touchent.
 *
 * <p>Au-dela de 4 096 blocs d'eau, ou si elle passe dans un chunk qui n'est pas charge, c'est un lac
 * ({@link #open}) : sa chaleur se perd, elle reste a la temperature ambiante.
 */
final class Pool {

    static final int MAX = 4096;

    /** Les blocs d'eau (sources et courants), par position. */
    final LongOpenHashSet water = new LongOpenHashSet();
    /** Les blocs de source, ceux qui comptent pour la masse d'eau. */
    int volume;
    /** Les sources du dessus (rien d'eau au-dessus d'elles) : la surface qui perd sa chaleur. */
    final LongArrayList surface = new LongArrayList();
    final List<BlockPos> racks = new ArrayList<>();
    final List<BlockPos> exchangers = new ArrayList<>();
    boolean open;
    /** Le tick du releve ; refait toutes les 10 s, ou des que l'eau a change. */
    final long scanned;
    boolean dirty;
    long lastStep = -PoolHeat.STEP;
    double temperature = PoolHeat.AMBIENT;
    double boil;

    private Pool(long scanned) {
        this.scanned = scanned;
    }

    /** La piscine ou trempe ce bloc (un ratelier, un echangeur), {@code null} s'il ne touche pas l'eau. */
    static Pool scan(ServerLevel level, BlockPos start, long now) {
        Pool pool = new Pool(now);
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        if (wet(level.getFluidState(start))) {
            pool.water.add(start.asLong());
            queue.add(start);
        }
        seen.add(start.asLong());
        pool.member(level, start, level.getBlockState(start));
        for (Direction direction : Direction.values()) {
            pool.visit(level, start.relative(direction), queue, seen);
        }
        while (!queue.isEmpty() && !pool.open) {
            BlockPos cell = queue.poll();
            for (Direction direction : Direction.values()) {
                pool.visit(level, cell.relative(direction), queue, seen);
                if (pool.open) {
                    break;
                }
            }
        }
        if (pool.water.isEmpty()) {
            return null;
        }
        BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
        for (long key : pool.water) {
            BlockPos cell = BlockPos.of(key);
            if (!level.getFluidState(cell).isSource()) {
                continue;
            }
            pool.volume++;
            above.setWithOffset(cell, Direction.UP);
            if (!pool.water.contains(above.asLong())) {
                pool.surface.add(key);
            }
        }
        return pool;
    }

    private void visit(ServerLevel level, BlockPos cell, ArrayDeque<BlockPos> queue, LongOpenHashSet seen) {
        if (!seen.add(cell.asLong())) {
            return;
        }
        if (level.isOutsideBuildHeight(cell)) {
            return;
        }
        if (!level.isLoaded(cell)) {
            open = true;
            return;
        }
        BlockState state = level.getBlockState(cell);
        member(level, cell, state);
        if (wet(state.getFluidState())) {
            water.add(cell.asLong());
            if (water.size() >= MAX) {
                open = true;
                return;
            }
            queue.add(cell);
        }
    }

    private void member(ServerLevel level, BlockPos cell, BlockState state) {
        if (PoolHeat.isRack(state)) {
            racks.add(cell.immutable());
        } else if (state.is(DoHyPool.EXCHANGER.get())) {
            exchangers.add(cell.immutable());
        }
    }

    private static boolean wet(FluidState fluid) {
        return !fluid.isEmpty() && fluid.is(FluidTags.WATER);
    }

    /** La couche du haut : les sources de surface les plus hautes. */
    List<BlockPos> topLayer() {
        int top = Integer.MIN_VALUE;
        for (long key : surface) {
            top = Math.max(top, BlockPos.getY(key));
        }
        List<BlockPos> layer = new ArrayList<>();
        for (long key : surface) {
            if (BlockPos.getY(key) == top) {
                layer.add(BlockPos.of(key));
            }
        }
        return layer;
    }
}
