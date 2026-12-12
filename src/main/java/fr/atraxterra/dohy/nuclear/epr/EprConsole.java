package fr.atraxterra.dohy.nuclear.epr;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * La forme du pupitre de conduite de l'EPR : 5 x 3 x 2 cases, un pupitre incline devant un mur
 * d'ecrans. La rangee de devant n'a qu'un etage ; la commande est le module du milieu, celui de
 * l'arret d'urgence.
 *
 * <p>Le meme repere que le reacteur ({@link Epr}) : x vers la droite de la machine, y vers le haut,
 * z vers l'arriere ; {@code facing} tourne le tout. Les cases et leurs boites de collision viennent
 * de {@link EprConsoleShapes}, tirees du modele par {@code tools/epr_assets.py}.
 */
public final class EprConsole {

    public static final int WIDTH = EprConsoleShapes.SIZE[0];
    public static final int HEIGHT = EprConsoleShapes.SIZE[1];
    public static final int DEPTH = EprConsoleShapes.SIZE[2];
    public static final int CONTROLLER_X = EprConsoleShapes.SIZE[3];
    public static final int CONTROLLER_Y = EprConsoleShapes.SIZE[4];
    public static final int CONTROLLER_Z = EprConsoleShapes.SIZE[5];

    /** Les boites de chaque case, en pixels ({@code null} : la case n'est pas au pupitre). */
    private static final double[][] BOXES = new double[WIDTH * HEIGHT * DEPTH][];
    private static final Map<Direction, VoxelShape[]> SHAPES = new EnumMap<>(Direction.class);

    static {
        for (String line : EprConsoleShapes.CELLS) {
            String[] row = line.trim().split(" +");
            double[] boxes = new double[row.length - 3];
            for (int i = 0; i < boxes.length; i++) {
                boxes[i] = Double.parseDouble(row[i + 3]);
            }
            BOXES[index(Integer.parseInt(row[0]), Integer.parseInt(row[1]), Integer.parseInt(row[2]))] = boxes;
        }
    }

    private EprConsole() {
    }

    public static int index(int x, int y, int z) {
        return (x * HEIGHT + y) * DEPTH + z;
    }

    /** La case est au pupitre. */
    public static boolean exists(int x, int y, int z) {
        return BOXES[index(x, y, z)] != null;
    }

    public static boolean isController(int x, int y, int z) {
        return x == CONTROLLER_X && y == CONTROLLER_Y && z == CONTROLLER_Z;
    }

    /** Une case du pupitre, en monde, depuis la position de la commande. */
    public static BlockPos toWorld(BlockPos controller, Direction facing, int x, int y, int z) {
        return Epr.turned(controller, facing, x - CONTROLLER_X, y - CONTROLLER_Y, z - CONTROLLER_Z);
    }

    /** La commande d'une partie, depuis sa position et sa case. */
    public static BlockPos controllerOf(BlockPos part, Direction facing, int x, int y, int z) {
        return part.subtract(toWorld(BlockPos.ZERO, facing, x, y, z));
    }

    private static boolean free(LevelReader level, BlockPos pos) {
        return level.isInsideBuildHeight(pos.getY()) && level.getBlockState(pos).canBeReplaced();
    }

    /** Toutes les cases, hors commande, sont-elles libres ? */
    public static boolean fits(LevelReader level, BlockPos controller, Direction facing) {
        for (int x = 0; x < WIDTH; x++) {
            for (int y = 0; y < HEIGHT; y++) {
                for (int z = 0; z < DEPTH; z++) {
                    if (exists(x, y, z) && !isController(x, y, z)
                            && !free(level, toWorld(controller, facing, x, y, z))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    public static Component noRoom() {
        return Component.literal("Pas assez de place pour le pupitre : il lui faut " + WIDTH + " de large, "
                + DEPTH + " de profondeur et " + HEIGHT + " de haut, libres, devant toi.")
                .withStyle(ChatFormatting.RED);
    }

    /** Pose les parties autour d'une commande, leurs ecrans dans l'etat donne. */
    public static void placeParts(Level level, BlockPos controller, Direction facing,
                                  EprConsoleBlock.Etat etat) {
        Block part = DoHyEpr.CONSOLE_PART.get();
        for (int x = 0; x < WIDTH; x++) {
            for (int y = 0; y < HEIGHT; y++) {
                for (int z = 0; z < DEPTH; z++) {
                    if (!exists(x, y, z) || isController(x, y, z)) {
                        continue;
                    }
                    BlockState state = part.defaultBlockState()
                            .setValue(EprConsolePartBlock.FACING, facing)
                            .setValue(EprConsolePartBlock.X, x)
                            .setValue(EprConsolePartBlock.Y, y)
                            .setValue(EprConsolePartBlock.Z, z)
                            .setValue(EprConsolePartBlock.ETAT, etat);
                    level.setBlock(toWorld(controller, facing, x, y, z), state, Block.UPDATE_ALL);
                }
            }
        }
    }

    /** Une partie de cette commande, a sa place ? */
    private static boolean isPart(BlockState state, Direction facing, int x, int y, int z) {
        return state.is(DoHyEpr.CONSOLE_PART.get()) && state.getValue(EprConsolePartBlock.FACING) == facing
                && state.getValue(EprConsolePartBlock.X) == x && state.getValue(EprConsolePartBlock.Y) == y
                && state.getValue(EprConsolePartBlock.Z) == z;
    }

    /** Retire les parties d'une commande, sans rien faire tomber. */
    public static void removeParts(Level level, BlockPos controller, Direction facing) {
        for (int x = 0; x < WIDTH; x++) {
            for (int y = 0; y < HEIGHT; y++) {
                for (int z = 0; z < DEPTH; z++) {
                    if (!exists(x, y, z) || isController(x, y, z)) {
                        continue;
                    }
                    BlockPos pos = toWorld(controller, facing, x, y, z);
                    if (isPart(level.getBlockState(pos), facing, x, y, z)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        }
    }

    /** Les ecrans du mur changent d'etat : rend le nombre de parties changees. */
    public static int setEtat(Level level, BlockPos controller, Direction facing, EprConsoleBlock.Etat etat) {
        int changed = 0;
        for (int x = 0; x < WIDTH; x++) {
            for (int y = 0; y < HEIGHT; y++) {
                for (int z = 0; z < DEPTH; z++) {
                    if (!exists(x, y, z) || isController(x, y, z)) {
                        continue;
                    }
                    BlockPos pos = toWorld(controller, facing, x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (isPart(state, facing, x, y, z) && state.getValue(EprConsolePartBlock.ETAT) != etat) {
                        level.setBlock(pos, state.setValue(EprConsolePartBlock.ETAT, etat), Block.UPDATE_CLIENTS);
                        changed++;
                    }
                }
            }
        }
        return changed;
    }

    /** Les boites de collision d'une case, tournees selon facing. */
    public static VoxelShape shape(Direction facing, int x, int y, int z) {
        VoxelShape[] byCell = SHAPES.computeIfAbsent(facing, f -> new VoxelShape[WIDTH * HEIGHT * DEPTH]);
        int i = index(x, y, z);
        VoxelShape shape = byCell[i];
        if (shape == null) {
            shape = Shapes.empty();
            double[] boxes = BOXES[i];
            for (int k = 0; boxes != null && k + 5 < boxes.length; k += 6) {
                shape = Shapes.joinUnoptimized(shape, Epr.rotated(boxes, k, facing), BooleanOp.OR);
            }
            shape = shape.optimize();
            byCell[i] = shape;
        }
        return shape;
    }
}
