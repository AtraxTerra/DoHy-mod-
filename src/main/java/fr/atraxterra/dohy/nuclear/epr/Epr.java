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
 * La forme du reacteur EPR : 5 x 15 x 5 cases autour de sa commande, la porte du sas
 * au pied de la face avant.
 *
 * <h2>Le repere</h2>
 *
 * <p>Dans le repere de la machine, x va vers sa droite (l'est quand elle regarde le nord),
 * y vers le haut, z vers l'arriere ; la commande est en (2, 0, 0). {@code facing} tourne
 * le tout comme un bloc : vers l'est, une case (dx, dz) de la commande passe en
 * (-dz, dx). Les cases et leurs boites de collision viennent de {@link EprShapes}, tirees
 * du modele par {@code tools/epr_assets.py}.
 *
 * <h2>La place</h2>
 *
 * <p>Le reacteur ne se pose que si ses 375 cases sont libres (air, herbe, neige...) : il lui
 * faut 5 x 5 au sol et 15 de haut. Chaque case autre que la commande recoit un bloc de
 * partie ({@link EprPartBlock}) qui sait ou est sa commande.
 */
public final class Epr {

    public static final int WIDTH = EprShapes.SIZE[0];
    public static final int HEIGHT = EprShapes.SIZE[1];
    public static final int DEPTH = EprShapes.SIZE[2];
    public static final int CONTROLLER_X = EprShapes.SIZE[3];
    public static final int CONTROLLER_Y = EprShapes.SIZE[4];
    public static final int CONTROLLER_Z = EprShapes.SIZE[5];

    /** Les boites de chaque case, en pixels du repere de la machine (six nombres par boite). */
    private static final double[][] BOXES = new double[WIDTH * HEIGHT * DEPTH][];
    private static final Map<Direction, VoxelShape[]> SHAPES = new EnumMap<>(Direction.class);

    static {
        for (String line : EprShapes.CELLS) {
            String[] row = line.trim().split(" +");
            double[] boxes = new double[row.length - 3];
            for (int i = 0; i < boxes.length; i++) {
                boxes[i] = Double.parseDouble(row[i + 3]);
            }
            BOXES[index(Integer.parseInt(row[0]), Integer.parseInt(row[1]), Integer.parseInt(row[2]))] = boxes;
        }
    }

    private Epr() {
    }

    public static int index(int x, int y, int z) {
        return (x * HEIGHT + y) * DEPTH + z;
    }

    public static boolean isController(int x, int y, int z) {
        return x == CONTROLLER_X && y == CONTROLLER_Y && z == CONTROLLER_Z;
    }

    /** Une case de la machine, en monde, depuis la position de la commande. */
    public static BlockPos toWorld(BlockPos controller, Direction facing, int x, int y, int z) {
        return turned(controller, facing, x - CONTROLLER_X, y - CONTROLLER_Y, z - CONTROLLER_Z);
    }

    /** Un decalage du repere d'une machine (dx vers sa droite, dz vers l'arriere), tourne selon facing. */
    static BlockPos turned(BlockPos origin, Direction facing, int dx, int dy, int dz) {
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
        return origin.offset(wx, dy, wz);
    }

    /** La commande d'une partie, depuis sa position et sa case. */
    public static BlockPos controllerOf(BlockPos part, Direction facing, int x, int y, int z) {
        return part.subtract(toWorld(BlockPos.ZERO, facing, x, y, z));
    }

    /** La case libre pour une partie : remplacable (air, herbe, neige...) et dans le monde. */
    private static boolean free(LevelReader level, BlockPos pos) {
        return level.isInsideBuildHeight(pos.getY()) && level.getBlockState(pos).canBeReplaced();
    }

    /** Toutes les cases, hors commande, sont-elles libres ? */
    public static boolean fits(LevelReader level, BlockPos controller, Direction facing) {
        for (int x = 0; x < WIDTH; x++) {
            for (int y = 0; y < HEIGHT; y++) {
                for (int z = 0; z < DEPTH; z++) {
                    if (!isController(x, y, z) && !free(level, toWorld(controller, facing, x, y, z))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Ce que dit le refus d'une pose. */
    public static Component noRoom() {
        return Component.literal("Pas assez de place pour le reacteur EPR : il lui faut " + WIDTH + " x " + DEPTH
                + " au sol et " + HEIGHT + " de haut, libres, derriere la porte.").withStyle(ChatFormatting.RED);
    }

    /** Pose les parties autour d'une commande. */
    public static void placeParts(Level level, BlockPos controller, Direction facing) {
        Block part = DoHyEpr.PART.get();
        for (int x = 0; x < WIDTH; x++) {
            for (int y = 0; y < HEIGHT; y++) {
                for (int z = 0; z < DEPTH; z++) {
                    if (isController(x, y, z)) {
                        continue;
                    }
                    BlockState state = part.defaultBlockState()
                            .setValue(EprPartBlock.FACING, facing)
                            .setValue(EprPartBlock.X, x)
                            .setValue(EprPartBlock.Y, y)
                            .setValue(EprPartBlock.Z, z);
                    level.setBlock(toWorld(controller, facing, x, y, z), state, Block.UPDATE_ALL);
                }
            }
        }
    }

    /** Retire les parties d'une commande, sans rien faire tomber. */
    public static void removeParts(Level level, BlockPos controller, Direction facing) {
        Block part = DoHyEpr.PART.get();
        for (int x = 0; x < WIDTH; x++) {
            for (int y = 0; y < HEIGHT; y++) {
                for (int z = 0; z < DEPTH; z++) {
                    if (isController(x, y, z)) {
                        continue;
                    }
                    BlockPos pos = toWorld(controller, facing, x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.is(part) && state.getValue(EprPartBlock.FACING) == facing
                            && state.getValue(EprPartBlock.X) == x && state.getValue(EprPartBlock.Y) == y
                            && state.getValue(EprPartBlock.Z) == z) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        }
    }

    /** Les boites de collision d'une case, tournees selon facing (vide : on passe au travers). */
    public static VoxelShape shape(Direction facing, int x, int y, int z) {
        VoxelShape[] byCell = SHAPES.computeIfAbsent(facing, f -> new VoxelShape[WIDTH * HEIGHT * DEPTH]);
        int i = index(x, y, z);
        VoxelShape shape = byCell[i];
        if (shape == null) {
            shape = Shapes.empty();
            double[] boxes = BOXES[i];
            for (int k = 0; boxes != null && k + 5 < boxes.length; k += 6) {
                shape = Shapes.joinUnoptimized(shape, rotated(boxes, k, facing), BooleanOp.OR);
            }
            shape = shape.optimize();
            byCell[i] = shape;
        }
        return shape;
    }

    /** Une boite en pixels du repere de la machine, tournee autour du centre de sa case. */
    static VoxelShape rotated(double[] b, int k, Direction facing) {
        double x0 = b[k];
        double z0 = b[k + 2];
        double x1 = b[k + 3];
        double z1 = b[k + 5];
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
        return Block.box(rx0, b[k + 1], rz0, rx1, b[k + 4], rz1);
    }
}
