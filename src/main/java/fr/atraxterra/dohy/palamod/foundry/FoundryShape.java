package fr.atraxterra.dohy.palamod.foundry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Les cases de la Fonderie ancestrale : son modele fait cinq blocs de large, trois de profondeur
 * et pres de deux de haut ({@code getParts} du jar : cinq sur trois, deux de haut). Le bloc de la
 * forge est au milieu, au sol ; chaque autre case occupee recoit une partie
 * ({@link FoundryForgePartBlock}) qui porte la boite de collision du modele dans sa case.
 *
 * <p>Le repere est celui de la forge tournee vers le nord : dx vers l'est, dz vers le sud, dy vers
 * le haut. Les boites (en pixels de la case) sont tirees du modele ({@code geometry.ancestral_forge},
 * soixante et un cubes) : l'union des cubes qui touchent la case, coupee a la case. Sept cases du
 * haut ne touchent aucun cube : elles restent libres. La case de la forge garde un bloc plein (le
 * foyer est creux dans le modele, on n'y passe pas pour autant).
 */
public final class FoundryShape {

    /** Une case : sa place depuis le bloc de la forge, et sa boite (pixels de la case). */
    public record Cell(int dx, int dy, int dz, double[] box) {

        boolean isController() {
            return dx == 0 && dy == 0 && dz == 0;
        }
    }

    // dx, dy, dz, puis x0, y0, z0, x1, y1, z1 (pixels)
    private static final double[][] TABLE = {
            {-2, 0, -1, 2, 0, 0, 16, 16, 16},
            {-2, 0, 0, 0, 0, 0, 16, 16, 16},
            {-2, 0, 1, 12.5, 0, 0, 16, 16, 3},
            {-2, 1, 0, 7, 0, 0, 16, 7, 16},
            {-1, 0, -1, 0, 0, 0, 16, 16, 16},
            {-1, 0, 0, 0, 0, 0, 16, 16, 16},
            {-1, 0, 1, 0, 0, 0, 16, 16, 11},
            {-1, 1, -1, 0, 0, 5, 8, 4, 16},
            {-1, 1, 1, 0, 0, 0, 8, 4, 11},
            {0, 0, -1, 0, 0, 8, 16, 16, 16},
            {0, 0, 0, 0, 0, 0, 16, 16, 16},
            {0, 0, 1, 0, 0, 0, 16, 16, 8},
            {0, 1, 0, 3, 0, 2.5, 13, 8, 13.5},
            {1, 0, -1, 0, 0, 5, 16, 16, 16},
            {1, 0, 0, 0, 0, 0, 16, 16, 16},
            {1, 0, 1, 0, 0, 0, 16, 16, 11},
            {1, 1, -1, 8, 0, 5, 16, 4, 16},
            {1, 1, 0, 7, 0, 11, 16, 8, 15},
            {1, 1, 1, 8, 0, 0, 16, 4, 11},
            {2, 0, -1, 0, 0, 13, 3.5, 16, 16},
            {2, 0, 0, 0, 0, 0, 16, 16, 16},
            {2, 0, 1, 0, 0, 0, 3.5, 16, 3},
            {2, 1, 0, 0, 0, 0, 8, 7, 16},
    };

    public static final List<Cell> CELLS;

    static {
        List<Cell> cells = new ArrayList<>();
        for (double[] row : TABLE) {
            cells.add(new Cell((int) row[0], (int) row[1], (int) row[2],
                    new double[]{row[3], row[4], row[5], row[6], row[7], row[8]}));
        }
        CELLS = Collections.unmodifiableList(cells);
    }

    private static final Map<Direction, Map<Integer, VoxelShape>> SHAPES = new EnumMap<>(Direction.class);

    static {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Map<Integer, VoxelShape> byCell = new LinkedHashMap<>();
            for (Cell cell : CELLS) {
                byCell.put(key(cell.dx(), cell.dy(), cell.dz()), rotated(cell.box(), facing));
            }
            SHAPES.put(facing, byCell);
        }
    }

    private FoundryShape() {
    }

    private static int key(int dx, int dy, int dz) {
        return ((dx + 2) * 4 + dy) * 4 + (dz + 1);
    }

    /** Une case de la forge, en monde : (dx, dz) tourne avec la forge, comme son modele. */
    public static BlockPos toWorld(BlockPos forge, Direction facing, int dx, int dy, int dz) {
        int wx;
        int wz;
        switch (facing) {
            case EAST -> {
                wx = -dz;
                wz = dx;
            }
            case SOUTH -> {
                wx = -dx;
                wz = -dz;
            }
            case WEST -> {
                wx = dz;
                wz = -dx;
            }
            default -> {
                wx = dx;
                wz = dz;
            }
        }
        return forge.offset(wx, dy, wz);
    }

    /** Le bloc de la forge, depuis une de ses parties. */
    public static BlockPos forgeOf(BlockPos part, Direction facing, int dx, int dy, int dz) {
        BlockPos offset = toWorld(BlockPos.ZERO, facing, dx, dy, dz);
        return part.subtract(offset);
    }

    /** La boite de collision d'une case, tournee avec la forge. */
    public static VoxelShape shape(Direction facing, int dx, int dy, int dz) {
        Map<Integer, VoxelShape> byCell = SHAPES.get(facing.getAxis().isHorizontal() ? facing : Direction.NORTH);
        VoxelShape shape = byCell.get(key(dx, dy, dz));
        return shape == null ? Shapes.block() : shape;
    }

    /** Toutes les cases autres que celle de la forge sont-elles libres (air, herbe, neige...) ? */
    public static boolean fits(LevelReader level, BlockPos forge, Direction facing) {
        for (Cell cell : CELLS) {
            if (cell.isController()) {
                continue;
            }
            BlockPos pos = toWorld(forge, facing, cell.dx(), cell.dy(), cell.dz());
            if (!level.isInsideBuildHeight(pos.getY()) || !level.getBlockState(pos).canBeReplaced()) {
                return false;
            }
        }
        return true;
    }

    /** Les parties d'une forge, case par case : le spawn les pose, la forge posee aussi. */
    public static Map<BlockPos, BlockState> parts(BlockPos forge, Direction facing) {
        Map<BlockPos, BlockState> parts = new LinkedHashMap<>();
        BlockState base = PalaFoundry.PART.get().defaultBlockState().setValue(FoundryForgePartBlock.FACING, facing);
        for (Cell cell : CELLS) {
            if (cell.isController()) {
                continue;
            }
            parts.put(toWorld(forge, facing, cell.dx(), cell.dy(), cell.dz()),
                    base.setValue(FoundryForgePartBlock.DX, cell.dx() + 2)
                            .setValue(FoundryForgePartBlock.DY, cell.dy())
                            .setValue(FoundryForgePartBlock.DZ, cell.dz() + 1));
        }
        return parts;
    }

    /** Une boite en pixels de la case, tournee autour du centre de la case. */
    private static VoxelShape rotated(double[] b, Direction facing) {
        double x0 = b[0];
        double z0 = b[2];
        double x1 = b[3];
        double z1 = b[5];
        double rx0;
        double rz0;
        double rx1;
        double rz1;
        switch (facing) {
            case EAST -> {
                rx0 = 16 - z1;
                rx1 = 16 - z0;
                rz0 = x0;
                rz1 = x1;
            }
            case SOUTH -> {
                rx0 = 16 - x1;
                rx1 = 16 - x0;
                rz0 = 16 - z1;
                rz1 = 16 - z0;
            }
            case WEST -> {
                rx0 = z0;
                rx1 = z1;
                rz0 = 16 - x1;
                rz1 = 16 - x0;
            }
            default -> {
                rx0 = x0;
                rx1 = x1;
                rz0 = z0;
                rz1 = z1;
            }
        }
        return Block.box(rx0, b[1], rz0, rx1, b[4], rz1);
    }
}
