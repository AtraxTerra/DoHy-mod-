package fr.atraxterra.dohy.world;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.lang.reflect.Field;
import java.util.Optional;

/**
 * Apres un changement de dimension, oublier le bloc qui portait le joueur dans l'autre dimension
 * (audit du 2026-12-07).
 *
 * <p>Le jeu garde ce bloc ({@code Entity.mainSupportingBlockPos}) jusqu'au prochain pas du joueur.
 * Or son premier tick dans la nouvelle dimension ({@code Player.travel}, puis {@code getOnPos}) lit
 * ce bloc aux memes coordonnees, dans la nouvelle dimension : un chunk lointain, souvent jamais
 * genere, que le serveur generait d'un coup sur son fil, derriere toute la file de generation. Aux
 * Landes, en CI : 11 s de gel a chaque arrivee depuis l'overworld ; sur le serveur, le reste des
 * gels de 10 a 15 s a l'arrivee dans une zone neuve. Oublie, le bloc est recalcule a la position
 * d'arrivee, dans un chunk charge.
 */
@EventBusSubscriber
public final class SupportingBlockReset {

    private static final Field FIELD = find();

    private SupportingBlockReset() {
    }

    private static Field find() {
        try {
            Field field = Entity.class.getDeclaredField("mainSupportingBlockPos");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException error) {
            DoHy.LOGGER.warn("Changement de dimension : le bloc porteur ne se lit pas ({}), rien n'est oublie",
                    error.toString());
            return null;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        clear(event.getEntity());
    }

    /** Oublie le bloc porteur : il sera recalcule au prochain pas, a la position actuelle. */
    public static void clear(Entity entity) {
        if (FIELD == null) {
            return;
        }
        try {
            FIELD.set(entity, Optional.empty());
        } catch (ReflectiveOperationException | RuntimeException error) {
            DoHy.LOGGER.debug("Changement de dimension : bloc porteur non oublie", error);
        }
    }
}
