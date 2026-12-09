package fr.atraxterra.dohy.nuclear.pool;

import fr.atraxterra.dohy.DoHy;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * La chaleur residuelle de ce qu'il y a dans un ratelier de piscine, en TU par tick (l'unite de
 * chaleur de NTM NEXT : un mB de caloporteur en prend 300 pour devenir chaud).
 *
 * <ul>
 *   <li>Les objets chauds de NTM (ceux que le ratelier garde tant qu'ils ne sont pas refroidis : les
 *       dechets {@code hbm:decay_heat}, les assemblages chauds du REP) chauffent tant qu'ils le sont :
 *       8 TU/t un dechet, 3 une plaque de reacteur de recherche, 12 un assemblage de REP.</li>
 *   <li>Les crayons RBMK et le combustible de NTM: Cursed rendent leur propre chaleur : 0,5 TU/t par
 *       degre de leur gaine au-dessus de l'eau (NTM les refroidit vers l'eau de la piscine).</li>
 * </ul>
 */
final class DecayHeat {

    static final double WASTE = 8.0d;
    static final double PLATE = 3.0d;
    static final double PWR = 12.0d;
    /** TU/t par degre d'ecart entre la gaine d'un crayon et l'eau. */
    static final double ROD = 0.5d;

    private static final String RBMK = "com.hbm.items.machine.RBMKRodItem";
    private static final Identifier LEAFIA = Identifier.fromNamespaceAndPath("leafia", "rod_thermal");

    private static boolean looked;
    private static Class<?> rbmk;
    private static MethodHandle hull;
    private static DataComponentType<?> leafia;
    private static Method leafiaHeat;

    private DecayHeat() {
    }

    /** La chaleur de tout le ratelier, l'eau etant a {@code water} degres. */
    static double of(BlockEntity rack, double water) {
        if (!(rack instanceof WorldlyContainer inventory)) {
            return 0.0d;
        }
        look();
        double total = 0.0d;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) {
                total += item(inventory, slot, stack, water) * stack.getCount();
            }
        }
        return total;
    }

    /** La chaleur d'un objet du ratelier. */
    static double item(WorldlyContainer inventory, int slot, ItemStack stack, double water) {
        if (rbmk != null && rbmk.isInstance(stack.getItem())) {
            return ROD * Math.max(0.0d, hull(stack) - water);
        }
        double leafiaRod = leafia(stack);
        if (leafiaRod >= 0.0d) {
            return ROD * Math.max(0.0d, leafiaRod - water);
        }
        if (inventory.canTakeItemThroughFace(slot, stack, Direction.DOWN)) {
            // NTM le laisse sortir : il n'a plus de recette de refroidissement, il est froid.
            return 0.0d;
        }
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (path.startsWith("pwr_fuel_hot")) {
            return PWR;
        }
        if (path.startsWith("waste_plate")) {
            return PLATE;
        }
        return WASTE;
    }

    private static synchronized void look() {
        if (looked) {
            return;
        }
        looked = true;
        try {
            rbmk = Class.forName(RBMK);
            hull = MethodHandles.publicLookup().findStatic(rbmk, "getHullHeat",
                    MethodType.methodType(double.class, ItemStack.class));
        } catch (ReflectiveOperationException | LinkageError error) {
            rbmk = null;
            DoHy.LOGGER.debug("Piscine : crayons RBMK de NTM illisibles ({})", error.toString());
        }
        leafia = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(LEAFIA);
    }

    private static double hull(ItemStack stack) {
        try {
            double value = (double) hull.invokeExact(stack);
            return Double.isFinite(value) ? value : 0.0d;
        } catch (Throwable error) {
            return 0.0d;
        }
    }

    /** La temperature d'un crayon de NTM: Cursed, -1 si ce n'en est pas un. */
    private static double leafia(ItemStack stack) {
        if (leafia == null) {
            return -1.0d;
        }
        Object state = stack.get(leafia);
        if (state == null) {
            return -1.0d;
        }
        try {
            if (leafiaHeat == null) {
                leafiaHeat = state.getClass().getMethod("heat");
            }
            return ((Number) leafiaHeat.invoke(state)).doubleValue();
        } catch (ReflectiveOperationException | RuntimeException error) {
            return -1.0d;
        }
    }
}
