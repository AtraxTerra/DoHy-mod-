package fr.atraxterra.dohy.nuclear.epr;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Les piquages du reacteur EPR, la ou les tuyaux de NTM NEXT (et de tout mod qui parle la capacite
 * de fluide de NeoForge) se branchent : les brides des huit tubulures de la cuve, dans la dixieme
 * rangee de cases (y = 9), deux par face, en alternance tout autour comme les quatre boucles.
 *
 * <ul>
 *   <li>l'eau alimentaire, par les quatre tubulures froides (bleues) : cases (3, 9, 0) au nord,
 *       (0, 9, 1) a l'ouest, (1, 9, 4) au sud et (4, 9, 3) a l'est, face dehors ;</li>
 *   <li>la vapeur dense, par les quatre tubulures chaudes (rouges) : cases (1, 9, 0) au nord,
 *       (0, 9, 3) a l'ouest, (3, 9, 4) au sud et (4, 9, 1) a l'est, face dehors.</li>
 * </ul>
 * Vu de face, sur la face avant : la tubulure froide a gauche, la chaude a droite.
 *
 * <p>Les objets (assemblages, bore) entrent et sortent par la porte et par tout le radier (les deux
 * premiers etages) : un entonnoir ou un convoyeur branche dessus atteint les cases du reacteur.
 */
public final class EprPorts {

    /** Un piquage : sa case et sa face, dans le repere de la machine. */
    public record Port(int x, int y, int z, Direction side) {
    }

    public static final Port[] WATER = {
        new Port(3, 9, 0, Direction.NORTH), new Port(0, 9, 1, Direction.WEST),
        new Port(1, 9, 4, Direction.SOUTH), new Port(4, 9, 3, Direction.EAST)};
    public static final Port[] STEAM = {
        new Port(1, 9, 0, Direction.NORTH), new Port(0, 9, 3, Direction.WEST),
        new Port(3, 9, 4, Direction.SOUTH), new Port(4, 9, 1, Direction.EAST)};

    private EprPorts() {
    }

    /** La face d'une partie, ramenee dans le repere de la machine (qui regarde le nord). */
    public static Direction toMachine(Direction facing, Direction side) {
        if (side.getAxis().isVertical()) {
            return side;
        }
        Direction out = side;
        int steps = switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
        for (int i = 0; i < steps; i++) {
            out = out.getCounterClockWise();
        }
        return out;
    }

    /** La face dans le monde d'une face du repere de la machine. */
    public static Direction toWorld(Direction facing, Direction side) {
        if (side.getAxis().isVertical()) {
            return side;
        }
        Direction out = side;
        int steps = switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
        for (int i = 0; i < steps; i++) {
            out = out.getClockWise();
        }
        return out;
    }

    private static boolean matches(Port[] ports, int x, int y, int z, Direction side) {
        for (Port port : ports) {
            if (port.x() == x && port.y() == y && port.z() == z && port.side() == side) {
                return true;
            }
        }
        return false;
    }

    /** Le reacteur d'une partie, s'il est la. */
    static EprBlockEntity reactor(Level level, BlockPos pos, BlockState state) {
        BlockPos controller = EprPartBlock.controllerPos(pos, state);
        return level.getBlockEntity(controller) instanceof EprBlockEntity reactor ? reactor : null;
    }

    /** La capacite de fluide d'une partie : la cuve d'eau ou de vapeur si c'est un piquage. */
    public static ResourceHandler<FluidResource> fluid(Level level, BlockPos pos, BlockState state, Direction side) {
        if (side == null || !state.hasProperty(EprPartBlock.X)) {
            return null;
        }
        Direction facing = state.getValue(EprPartBlock.FACING);
        Direction face = toMachine(facing, side);
        int x = state.getValue(EprPartBlock.X);
        int y = state.getValue(EprPartBlock.Y);
        int z = state.getValue(EprPartBlock.Z);
        boolean water = matches(WATER, x, y, z, face);
        boolean steam = !water && matches(STEAM, x, y, z, face);
        if (!water && !steam) {
            return null;
        }
        EprBlockEntity reactor = reactor(level, pos, state);
        if (reactor == null) {
            return null;
        }
        return water ? reactor.waterTank() : reactor.steamTank();
    }

    /** La capacite d'objets d'une partie du radier : celle de la porte. */
    public static ResourceHandler<ItemResource> items(Level level, BlockPos pos, BlockState state, Direction side) {
        if (!state.hasProperty(EprPartBlock.Y) || state.getValue(EprPartBlock.Y) > 1) {
            return null;
        }
        BlockPos controller = EprPartBlock.controllerPos(pos, state);
        if (controller.equals(pos)) {
            return null;
        }
        return level.getCapability(Capabilities.Item.BLOCK, controller, side);
    }
}
