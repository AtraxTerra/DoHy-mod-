package fr.atraxterra.dohy.util;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Retirer des blocs d'une explosion sans faire planter le serveur (audit du 2026-12-07).
 *
 * <p>NTM NEXT poste {@code ExplosionEvent.Detonate} avec une copie figee des blocs
 * ({@code List.copyOf}, vide ou non) : {@code removeIf} et {@code clear} y levent une
 * {@code UnsupportedOperationException}. Le 2026-12-05, une mine de NTM aux Landes a fait planter
 * le serveur ainsi (la protection des claims, « Ticking block entity »). NTM detruit ensuite les
 * blocs de son propre ensemble, que la methode {@code getAffectedBlocks()} de son explosion rend :
 * c'est cet ensemble qu'on filtre quand la liste de l'evenement est figee. Les protections (claims,
 * spawn, farmland, donjons, Fallendor, monuments, Arrakis, events) valent ainsi aussi contre NTM.
 */
public final class ExplosionBlocks {

    /** La methode {@code getAffectedBlocks()} des explosions qui rendent leur ensemble vivant. */
    private static final Map<Class<?>, Optional<Method>> LIVE = new ConcurrentHashMap<>();
    /** Les explosions deja signalees, pour ne le dire qu'une fois par type. */
    private static final Set<Class<?>> WARNED = ConcurrentHashMap.newKeySet();

    private ExplosionBlocks() {
    }

    /** Retire de l'explosion les blocs que le filtre designe. */
    public static void remove(ExplosionEvent.Detonate event, Predicate<BlockPos> filter) {
        List<BlockPos> blocks = event.getAffectedBlocks();
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        try {
            blocks.removeIf(filter);
            return;
        } catch (UnsupportedOperationException frozen) {
            // la liste de l'evenement est une copie figee : l'ensemble de l'explosion, s'il existe
        }
        Object explosion = event.getExplosion();
        Collection<BlockPos> live = explosion == null ? null : live(explosion);
        if (live != null) {
            try {
                live.removeIf(filter);
                return;
            } catch (UnsupportedOperationException frozen) {
                // figee elle aussi : on le signale ci-dessous
            }
        }
        Class<?> type = explosion == null ? ExplosionBlocks.class : explosion.getClass();
        if (WARNED.add(type)) {
            DoHy.LOGGER.warn("Explosion {} : ses blocs ne se modifient pas, la protection ne s'y applique pas",
                    type.getName());
        }
    }

    /** Retire tous les blocs de l'explosion : elle ne casse rien. */
    public static void clear(ExplosionEvent.Detonate event) {
        remove(event, pos -> true);
    }

    @SuppressWarnings("unchecked")
    private static Collection<BlockPos> live(Object explosion) {
        Optional<Method> method = LIVE.computeIfAbsent(explosion.getClass(), type -> {
            try {
                Method found = type.getMethod("getAffectedBlocks");
                return Collection.class.isAssignableFrom(found.getReturnType())
                        ? Optional.of(found) : Optional.empty();
            } catch (NoSuchMethodException | SecurityException absent) {
                return Optional.empty();
            }
        });
        if (method.isEmpty()) {
            return null;
        }
        try {
            return method.get().invoke(explosion) instanceof Collection<?> collection
                    ? (Collection<BlockPos>) collection : null;
        } catch (ReflectiveOperationException | RuntimeException error) {
            return null;
        }
    }
}
