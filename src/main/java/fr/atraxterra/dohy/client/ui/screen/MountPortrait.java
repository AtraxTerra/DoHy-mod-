package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.palamod.mount.Dancarok;
import fr.atraxterra.dohy.palamod.mount.MountSpecies;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;

/**
 * La monture des ecrans de Paladium ({@code UtilsUIMount.drawMountOnGui}) : l'accueil et
 * l'inventaire posent ses pieds a 74 % de la hauteur, 5,5 % de la hauteur par bloc, tournee de la
 * meme facon.
 *
 * <p>Un exemplaire de l'espece, cree pour l'ecran et jamais ajoute au monde : il recoit un numero
 * negatif, que le rendu du jeu demande (aucune entite du jeu n'en a).
 */
final class MountPortrait {

    private LivingEntity model;
    private MountSpecies species;

    /**
     * La monture, {@code size} pixels par bloc, les pieds en {@code (centerX, feet)} comme dans le
     * jar ({@code glTranslatef} y pose l'origine de l'entite) ; {@code horn} est la corne du Dancarok
     * (0 sans corne, 1 a 3 selon le palier).
     */
    void draw(GuiGraphicsExtractor graphics, MountSpecies wanted, float centerX, float feet, float size, int horn) {
        LivingEntity entity = model(wanted);
        if (entity == null) {
            return;
        }
        if (entity instanceof Dancarok mount) {
            mount.showHorn(horn);
        }
        // Le jeu centre la boite sur le milieu de l'entite (la moitie de sa hauteur, plus 1/16 de
        // bloc) : la boite est donc posee pour que les pieds tombent en feet.
        float middle = feet - (entity.getBbHeight() / 2.0f + 0.0625f) * size;
        int halfWidth = Math.round(size * 2.5f);
        int halfHeight = Math.round(size * 2.0f);
        int top = Math.round(middle) - halfHeight;
        int bottom = Math.round(middle) + halfHeight;
        InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, Math.round(centerX) - halfWidth, top,
                Math.round(centerX) + halfWidth, bottom, Math.round(size), 0.0625f, centerX - 40.0f,
                (top + bottom) / 2.0f, entity);
    }

    /** Le point est-il sur la monture (deux blocs de haut au-dessus des pieds) ? Pour les bulles. */
    static boolean inside(double x, double y, float centerX, float feet, float size) {
        return x >= centerX - size * 2.0f && x < centerX + size * 2.0f && y >= feet - size * 2.0f && y < feet;
    }

    private LivingEntity model(MountSpecies wanted) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return null;
        }
        if (model == null || species != wanted) {
            species = wanted;
            model = wanted.entityType().create(minecraft.level, EntitySpawnReason.LOAD);
            if (model != null) {
                model.setId(-7000 - wanted.ordinal());
            }
        }
        return model;
    }
}
