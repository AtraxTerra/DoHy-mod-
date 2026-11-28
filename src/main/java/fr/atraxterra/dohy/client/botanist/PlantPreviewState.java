package fr.atraxterra.dohy.client.botanist;

import fr.atraxterra.dohy.palamod.botanist.Mutation;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

/**
 * L'apercu 3D d'une plante dans le codex : son pot et la plante a l'etat choisi (1 a 4), qui tourne
 * doucement. Rendu dans une image a part par {@link PlantPreviewRenderer}, puis pose dans l'ecran.
 *
 * @param seconds  le temps de son animation d'etat ({@code idle_state_<n>})
 * @param yaw      sa rotation, en degres
 * @param x0       le coin de l'image dans l'interface (pixels de l'interface), et les autres bords
 * @param scale    les pixels de l'interface par bloc
 */
public record PlantPreviewState(Mutation mutation, int variant, float seconds, float yaw, int x0, int y0, int x1,
                                int y1, float scale, ScreenRectangle scissorArea, ScreenRectangle bounds)
        implements PictureInPictureRenderState {

    public PlantPreviewState(Mutation mutation, int variant, float seconds, float yaw, int x0, int y0, int x1, int y1,
                             float scale, ScreenRectangle scissorArea) {
        this(mutation, variant, seconds, yaw, x0, y0, x1, y1, scale, scissorArea,
                PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea));
    }
}
