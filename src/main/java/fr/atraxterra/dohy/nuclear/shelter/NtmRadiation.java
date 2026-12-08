package fr.atraxterra.dohy.nuclear.shelter;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.faction.base.NtmDefenses;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Le pont vers la radiation de NTM NEXT ({@code RadiationSystemNT}), par reflexion : DoHy ne depend
 * pas de NTM a la compilation, et rien ne se passe sans lui.
 *
 * <p>NTM range la radiation par poches : l'air d'une piece fermee par des blocs etanches est une poche
 * a part. {@link #field} lit la poche d'une case (0 dans un bloc etanche), {@link #set} la fixe,
 * {@link #sealed} dit si un etat de bloc est etanche (les blocs de NTM, et les regles
 * {@code rad_resistance} des datapacks, dont celles de DoHy).
 */
final class NtmRadiation {

    private static final String SYSTEM = "com.hbm.handler.radiation.RadiationSystemNT";

    private static final String CONTAMINATION = "com.hbm.util.ContaminationUtil";

    private static MethodHandle field;
    private static MethodHandle set;
    private static MethodHandle sealed;
    private static MethodHandle contaminate;
    private static Object radiation;
    private static Object creative;
    private static boolean looked;
    private static volatile boolean ready;

    private NtmRadiation() {
    }

    /** NTM NEXT est la et ses trois methodes sont trouvees. */
    static boolean ready() {
        if (!looked) {
            looked = true;
            if (NtmDefenses.present()) {
                try {
                    Class<?> system = Class.forName(SYSTEM);
                    MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                    field = lookup.findStatic(system, "getRadForCoord",
                            MethodType.methodType(double.class, ServerLevel.class, BlockPos.class));
                    set = lookup.findStatic(system, "setRadForCoord",
                            MethodType.methodType(void.class, ServerLevel.class, BlockPos.class, double.class));
                    sealed = lookup.findStatic(system, "isRadResistant",
                            MethodType.methodType(boolean.class, BlockState.class));
                    Class<?> util = Class.forName(CONTAMINATION);
                    Class<?> hazard = Class.forName(CONTAMINATION + "$HazardType");
                    Class<?> type = Class.forName(CONTAMINATION + "$ContaminationType");
                    radiation = constant(hazard, "RADIATION");
                    creative = constant(type, "CREATIVE");
                    contaminate = lookup.findStatic(util, "contaminate",
                            MethodType.methodType(boolean.class, LivingEntity.class, hazard, type, double.class))
                            .asType(MethodType.methodType(void.class, LivingEntity.class, Object.class,
                                    Object.class, double.class));
                    ready = true;
                } catch (ReflectiveOperationException | LinkageError error) {
                    DoHy.LOGGER.warn("Abris : radiation de NTM NEXT indisponible ({})", error.toString());
                }
            }
        }
        return ready;
    }

    /** La radiation de la poche de cette case, en RAD/s (0 sans NTM, hors du monde ou dans un bloc etanche). */
    static double field(ServerLevel level, BlockPos pos) {
        if (!ready) {
            return 0.0d;
        }
        try {
            double value = (double) field.invokeExact(level, pos);
            return Double.isFinite(value) ? Math.max(0.0d, value) : 0.0d;
        } catch (Throwable error) {
            fail(error);
            return 0.0d;
        }
    }

    /** Fixe la radiation de la poche de cette case (sans effet dans un bloc etanche). */
    static void set(ServerLevel level, BlockPos pos, double value) {
        if (!ready) {
            return;
        }
        try {
            set.invokeExact(level, pos, value);
        } catch (Throwable error) {
            fail(error);
        }
    }

    /** L'etat de bloc ferme une poche de NTM (rien n'y diffuse). */
    static boolean sealed(BlockState state) {
        if (!ready) {
            return false;
        }
        try {
            return (boolean) sealed.invokeExact(state);
        } catch (Throwable error) {
            fail(error);
            return false;
        }
    }

    /**
     * Irradie comme NTM le fait chaque seconde pour la radiation des poches ({@code CREATIVE} : la
     * tenue protege, le mode creatif aussi). Sert quand le joueur a les pieds dans un bloc etanche
     * incomplet (une dalle, une marche, une trappe) : NTM y lit 0.
     */
    static void irradiate(LivingEntity entity, double amount) {
        if (!ready) {
            return;
        }
        try {
            contaminate.invokeExact(entity, radiation, creative, amount);
        } catch (Throwable error) {
            fail(error);
        }
    }

    private static Object constant(Class<?> type, String name) {
        for (Object value : type.getEnumConstants()) {
            if (((Enum<?>) value).name().equals(name)) {
                return value;
            }
        }
        throw new IllegalStateException(type.getName() + "." + name + " introuvable");
    }

    private static void fail(Throwable error) {
        if (ready) {
            ready = false;
            DoHy.LOGGER.warn("Abris : appel a la radiation de NTM NEXT en echec, abris coupes ({})",
                    error.toString());
        }
    }
}
