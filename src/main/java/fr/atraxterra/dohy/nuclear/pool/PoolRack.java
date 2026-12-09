package fr.atraxterra.dohy.nuclear.pool;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * Le ratelier de piscine : le fut de piscine de combustible use de NTM NEXT
 * ({@code hbm:machine_waste_drum}, l'oeuvre de l'equipe de NTM NEXT), redessine en 3D par DoHy.
 *
 * <p>Le bloc de NTM est un cube plein ; DoHy le dessine en ratelier de stockage (un caisson de seize
 * tubes, douze alveoles, voir {@code tools/piscine_assets.py}). Pour que ce modele ouvert se voie et
 * se noie comme il faut, deux crochets ({@code mixin/ntm/WasteDrumBlockMixin} et
 * {@code SpentFuelCoolingMixin}) lui ajoutent ce qui suit, sans rien retirer de NTM :
 * <ul>
 *   <li>il laisse passer la lumiere et ne cache plus les faces de ses voisins (comme une vitre) ;</li>
 *   <li>il se noie comme un escalier ({@code waterlogged}) : pose dans l'eau, au seau, ou tout seul
 *       quand l'eau le recouvre ;</li>
 *   <li>la propriete {@code fill} (0 a 12) compte les cases pleines de son inventaire : chaque
 *       alveole pleine montre un assemblage de combustible ;</li>
 *   <li>pour NTM, un voisin noye compte comme une face d'eau (un ratelier au milieu d'une rangee
 *       noyee refroidit comme s'il etait entoure d'eau), et un ratelier noye seul en a au moins une.</li>
 * </ul>
 */
public final class PoolRack {

    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final IntegerProperty FILL = IntegerProperty.create("fill", 0, 12);
    /** Le ratelier relit son inventaire et l'eau qui le recouvre tous les 10 ticks. */
    private static final int PERIOD = 10;

    private PoolRack() {
    }

    /** Pendant la construction du bloc, avant ses etats : il ne cache plus ses voisins. */
    public static void prepare(BlockBehaviour.Properties properties) {
        properties.noOcclusion();
    }

    /** L'etat par defaut : vide, a sec. */
    public static BlockState defaults(BlockState state) {
        return ours(state) ? state.setValue(WATERLOGGED, false).setValue(FILL, 0) : state;
    }

    /** Pose : noye s'il est pose dans de l'eau de source. */
    public static BlockState placement(BlockState state, BlockPlaceContext context) {
        if (!ours(state)) {
            return state;
        }
        boolean water = context.getLevel().getFluidState(context.getClickedPos()).getType() == Fluids.WATER;
        return state.setValue(WATERLOGGED, water);
    }

    /** L'eau qu'il contient. */
    public static FluidState fluid(BlockState state) {
        return flooded(state) ? Fluids.WATER.getSource(false) : Fluids.EMPTY.defaultFluidState();
    }

    /** Un voisin a change : l'eau d'un ratelier noye coule comme celle d'une source. */
    public static void shapeUpdate(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos) {
        if (flooded(state)) {
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
    }

    /** Ce ratelier est noye. */
    public static boolean flooded(BlockState state) {
        return ours(state) && state.getValue(WATERLOGGED);
    }

    /**
     * Les faces d'eau du ratelier, apres que NTM a compte les siennes ({@code ntm}, les blocs d'eau) :
     * un voisin noye d'eau de source (un ratelier voisin, un escalier...) en est une aussi, et un
     * ratelier noye en a au moins une.
     */
    public static int waterFaces(Level level, BlockPos pos, int ntm) {
        int count = 0;
        for (Direction direction : Direction.values()) {
            BlockPos neighbour = pos.relative(direction);
            if (level.hasChunkAt(neighbour)) {
                BlockState state = level.getBlockState(neighbour);
                if (state.is(Blocks.WATER) || state.getFluidState().getType() == Fluids.WATER) {
                    count++;
                }
            }
        }
        if (count == 0 && flooded(level.getBlockState(pos))) {
            count = 1;
        }
        return Math.max(ntm, count);
    }

    /**
     * Le tick du ratelier (serveur), avant celui de NTM : la chaleur de sa piscine ({@link PoolHeat}),
     * l'accident s'il est a sec ({@link PoolAccident}) ; et tous les 10 ticks, il montre autant
     * d'assemblages que son inventaire a de cases pleines, et se noie si l'eau de source le recouvre.
     */
    public static void tick(BlockEntity drum) {
        if (!(drum.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = drum.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!ours(state)) {
            return;
        }
        long now = level.getGameTime();
        PoolHeat.tick(level, pos, now);
        if (Math.floorMod(now + pos.hashCode(), PoolHeat.STEP) == 0) {
            PoolAccident.second(level, pos, drum);
        }
        if (Math.floorMod(now + pos.hashCode(), PERIOD) != 0 || !(drum instanceof Container inventory)) {
            return;
        }
        BlockState next = state.setValue(FILL, Math.min(12, filled(inventory)));
        boolean flood = !state.getValue(WATERLOGGED)
                && level.getFluidState(pos.above()).getType() == Fluids.WATER;
        if (flood) {
            next = next.setValue(WATERLOGGED, true);
        }
        if (next != state) {
            level.setBlock(pos, next, flood ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS);
            if (flood) {
                level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            }
        }
    }

    /** Les cases pleines de l'inventaire. */
    public static int filled(Container inventory) {
        int count = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (!inventory.getItem(slot).isEmpty()) {
                count++;
            }
        }
        return count;
    }

    /**
     * La temperature vers laquelle NTM refroidit les crayons RBMK du ratelier : celle de l'eau de sa
     * piscine (NTM disait 20 degres). Un crayon ne sort qu'au-dessous de 50 degres : tant que la
     * piscine est plus chaude, ses crayons restent dedans.
     */
    public static double rodTarget(BlockEntity drum, double ntm) {
        return Math.max(ntm, PoolHeat.temperature(drum));
    }

    /** L'etat a bien les proprietes de DoHy (le crochet s'est applique). */
    private static boolean ours(BlockState state) {
        return state.hasProperty(FILL) && state.hasProperty(WATERLOGGED);
    }
}
