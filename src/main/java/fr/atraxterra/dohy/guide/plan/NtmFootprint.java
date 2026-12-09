package fr.atraxterra.dohy.guide.plan;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Les cases que prend une machine de NTM NEXT a plusieurs blocs, lues dans NTM (sans en dependre a la
 * compilation) pour les plans.
 *
 * <p>Une machine de NTM se pose d'un coup : son coeur sur la case visee, ses autres cases autour,
 * tournees face au joueur qui la pose. {@code MultiblockCoreBlock.footprint(Direction)} rend ces
 * cases ({@code offsets}, en {@code BlockPos} compactes autour du coeur) et leurs blocs
 * ({@code states}).
 */
final class NtmFootprint {

    /** Une case de la machine autour de son coeur, dans le repere du plan ; son bloc. */
    record Cell(int x, int y, int z, Block block) {
    }

    private NtmFootprint() {
    }

    /**
     * Les cases d'une machine posee par un joueur qui regarde vers l'avant du plan : le repere du
     * plan quand il regarde au nord (la droite a l'est, l'avant au nord). La machine regarde alors
     * vers le sud, vers lui. Le coeur n'y est pas ; vide si NTM ne repond pas comme prevu.
     */
    static List<Cell> cells(Block core) {
        try {
            Method footprint = core.getClass().getMethod("footprint", Direction.class);
            Object layout = footprint.invoke(core, Direction.SOUTH);
            long[] offsets = (long[]) layout.getClass().getField("offsets").get(layout);
            BlockState[] states = (BlockState[]) layout.getClass().getField("states").get(layout);
            List<Cell> cells = new ArrayList<>(offsets.length);
            for (int i = 0; i < offsets.length; i++) {
                int dx = BlockPos.getX(offsets[i]);
                int dy = BlockPos.getY(offsets[i]);
                int dz = BlockPos.getZ(offsets[i]);
                if ((dx == 0 && dy == 0 && dz == 0) || i >= states.length || states[i] == null) {
                    continue;
                }
                cells.add(new Cell(dx, dy, -dz, states[i].getBlock()));
            }
            return cells;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            DoHy.LOGGER.warn("Plans : les cases de {} ne se lisent pas dans NTM ({})", core, error.toString());
            return List.of();
        }
    }
}
