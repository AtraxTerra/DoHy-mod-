package fr.atraxterra.dohy.nuclear.shelter;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.faction.base.NtmDefenses;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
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

    private static final String HAZARDS = "com.hbm.hazard.HazardSystem";

    private static final String SETTINGS = "com.hbm.handler.radiation.RadiationSettings";

    private static final String CONFIG = "com.hbm.config.RadiationConfig";

    private static final String KIND = "com.hbm.hazard.type.HazardKind";

    /** Les rayonnements penetrants de NTM: Cursed (gamma, X, neutrons), quand il les classe. */
    private static final String CURSED = "com.leafia.hazard.type.CursedRadiationHazard";

    private static final String[] PENETRATING = {"GAMMA", "XRAY", "NEUTRONS"};

    /** Ce que Cursed compte de chacun quand on tient l'objet (sa propre dose : 0,05, 0,2 et 1,3). */
    private static final double[] PENETRATING_DOSE = {0.05d, 0.2d, 1.3d};

    /** La demi-vie de la radiation de l'air chez NTM, faute de mieux (120 s). */
    private static final double HALF_LIFE = 120.0d;

    private static MethodHandle field;
    private static MethodHandle set;
    private static MethodHandle sealed;
    private static MethodHandle contaminate;
    private static MethodHandle rawRads;
    private static MethodHandle stackRads;
    private static MethodHandle stackLevel;
    private static Object[] spectral;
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
                    try {
                        rawRads = lookup.findStatic(Class.forName(HAZARDS), "getRawRadsFromBlock",
                                MethodType.methodType(double.class, Block.class));
                    } catch (ReflectiveOperationException | LinkageError error) {
                        DoHy.LOGGER.warn("Rayonnement direct : danger des blocs de NTM illisible ({})",
                                error.toString());
                    }
                    items(lookup);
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
     * tenue protege, le mode creatif aussi ; le compteur Geiger le compte). Sert quand le joueur a les
     * pieds dans un bloc etanche incomplet (une dalle, une marche, une trappe), ou NTM lit 0, et pour le
     * rayonnement direct des sources compactes ({@link DirectRadiation}).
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

    /**
     * Le danger radioactif du bloc chez NTM, en RAD/s : ce qu'il donne quand on le tient dans son
     * inventaire (3,5 pour un bloc d'uranium, 750 pour un bloc de polonium) ; 0 s'il n'en a pas.
     */
    static double rawRads(Block block) {
        if (!ready || rawRads == null) {
            return 0.0d;
        }
        try {
            double value = (double) rawRads.invokeExact(block);
            return Double.isFinite(value) ? Math.max(0.0d, value) : 0.0d;
        } catch (Throwable error) {
            DoHy.LOGGER.warn("Rayonnement direct : danger du bloc {} illisible ({})", block, error.toString());
            return 0.0d;
        }
    }

    /**
     * Le danger des objets : celui de NTM ({@code getRawRadsFromStack}) et, si NTM: Cursed classe la
     * radiation, ses rayonnements penetrants (gamma, X, neutrons).
     */
    private static void items(MethodHandles.Lookup lookup) {
        try {
            Class<?> hazards = Class.forName(HAZARDS);
            stackRads = lookup.findStatic(hazards, "getRawRadsFromStack",
                    MethodType.methodType(double.class, ItemStack.class));
            stackLevel = lookup.findStatic(hazards, "getHazardLevelFromStack",
                    MethodType.methodType(double.class, ItemStack.class, Class.forName(KIND)))
                    .asType(MethodType.methodType(double.class, ItemStack.class, Object.class));
        } catch (ReflectiveOperationException | LinkageError error) {
            DoHy.LOGGER.warn("Rayonnement direct : danger des objets de NTM illisible ({})", error.toString());
            return;
        }
        try {
            Class<?> cursed = Class.forName(CURSED);
            Object[] found = new Object[PENETRATING.length];
            for (int i = 0; i < PENETRATING.length; i++) {
                found[i] = constant(cursed, PENETRATING[i]);
            }
            spectral = found;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            DoHy.LOGGER.debug("Rayonnement direct : pas de spectre de NTM: Cursed ({})", error.toString());
        }
    }

    /**
     * Le rayonnement penetrant d'un objet, en RAD/s par unite : ce que NTM donne quand on le tient
     * (75 pour un dechet d'uranium encore chaud, 5,6 une fois refroidi) ; avec NTM: Cursed, s'il le
     * classe, ses gamma, rayons X et neutrons (les alpha et beta ne sortent pas du conteneur).
     */
    static double itemRads(ItemStack stack) {
        if (!ready || stackRads == null || stack.isEmpty()) {
            return 0.0d;
        }
        try {
            double rads = (double) stackRads.invokeExact(stack);
            if (spectral != null) {
                for (int i = 0; i < spectral.length; i++) {
                    rads += PENETRATING_DOSE[i] * (double) stackLevel.invokeExact(stack, spectral[i]);
                }
            }
            return Double.isFinite(rads) ? Math.max(0.0d, rads) : 0.0d;
        } catch (Throwable error) {
            DoHy.LOGGER.warn("Rayonnement direct : danger de l'objet {} illisible ({})", stack, error.toString());
            return 0.0d;
        }
    }

    /**
     * La part de radiation que l'air perd a chaque pas de calcul de NTM (sa demi-vie, 120 s par defaut,
     * et son pas, chaque tick par defaut) : environ 0,000 29.
     */
    static double decayPerStep(ServerLevel level) {
        double halfLife = HALF_LIFE;
        int ticks = 1;
        try {
            Object settings = Class.forName(SETTINGS).getMethod("forLevel", ServerLevel.class).invoke(null, level);
            halfLife = ((Number) settings.getClass().getMethod("halfLifeSecondsOrDefault").invoke(settings))
                    .doubleValue();
            ticks = Class.forName(CONFIG).getField("radTickRate").getInt(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            DoHy.LOGGER.debug("Rayonnement direct : reglages de NTM illisibles ({})", error.toString());
        }
        if (!(halfLife > 0.0d) || ticks <= 0) {
            halfLife = HALF_LIFE;
            ticks = 1;
        }
        return Math.log(2.0d) * (ticks / 20.0d) / halfLife;
    }

    /** NTM abime le monde la ou la radiation est forte (l'herbe meurt, les feuilles fanent). */
    static boolean worldEffects(ServerLevel level) {
        try {
            Object settings = Class.forName(SETTINGS).getMethod("forLevel", ServerLevel.class).invoke(null, level);
            return (boolean) settings.getClass().getMethod("worldRadEffectsOrDefault").invoke(settings);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            return true;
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
