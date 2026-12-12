package fr.atraxterra.dohy.client.gallery;

import com.mojang.blaze3d.platform.NativeImage;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Paint;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Les fichiers d'une carte de la galerie du clicker, dans le pack de la galerie
 * ({@link GalleryPacks}) : leurs noms, et s'ils sont la.
 *
 * <p>Pour une carte {@code id} :
 * <ul>
 *   <li>{@code textures/galerie/<id>.png} : l'image entiere (une video : son image de garde) ;</li>
 *   <li>{@code textures/galerie/<id>_mini.png} : la vignette, recadree en 3 x 4 ;</li>
 *   <li>{@code textures/galerie/<id>_flou.png} : une mosaique de 6 x 8 pixels, pour les cartes a trouver ;</li>
 *   <li>{@code galerie/<id>.dvid} : les images d'une video ({@link GalleryVideo}) ;</li>
 *   <li>le son d'une video : l'evenement {@code dohy:galerie.<id>} de {@code sounds.json}.</li>
 * </ul>
 * {@code tools/galerie.py} les fabrique tous.
 */
public final class GalleryMedia {

    private static final Map<Identifier, Boolean> PRESENT = new HashMap<>();
    private static Identifier play;
    private static Identifier back;

    private GalleryMedia() {
    }

    public static Identifier image(String id) {
        return texture(id);
    }

    public static Identifier thumb(String id) {
        return texture(id + "_mini");
    }

    public static Identifier teaser(String id) {
        return texture(id + "_flou");
    }

    public static Identifier video(String id) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "galerie/" + id + ".dvid");
    }

    public static Identifier sound(String id) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "galerie." + id);
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/galerie/" + name + ".png");
    }

    /** Le fichier est-il dans un pack charge ? Retenu jusqu'au prochain {@link #forget}. */
    public static boolean present(Identifier file) {
        return PRESENT.computeIfAbsent(file,
                key -> Minecraft.getInstance().getResourceManager().getResource(key).isPresent());
    }

    /** Le son d'une video est-il declare ? */
    public static boolean hasSound(String id) {
        return Minecraft.getInstance().getSoundManager().getSoundEvent(sound(id)) != null;
    }

    /** Oublie ce qui a ete vu : a l'ouverture du clicker, un pack ajoute depuis compte. */
    public static void forget() {
        PRESENT.clear();
    }

    /** Un triangle blanc vers la droite (lecture, suivante) ou vers la gauche (precedente). */
    public static Identifier triangle(boolean right) {
        if (play == null) {
            play = Paint.registerGenerated("galerie_triangle_droite", triangleImage(true));
            back = Paint.registerGenerated("galerie_triangle_gauche", triangleImage(false));
        }
        return right ? play : back;
    }

    /** 48 x 48, bords lisses : seize echantillons par pixel. */
    private static NativeImage triangleImage(boolean right) {
        int size = 48;
        NativeImage image = new NativeImage(size, size, true);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int inside = 0;
                for (int sy = 0; sy < 4; sy++) {
                    for (int sx = 0; sx < 4; sx++) {
                        float px = (x + (sx + 0.5f) / 4.0f) / size;
                        float py = (y + (sy + 0.5f) / 4.0f) / size;
                        float u = right ? px : 1.0f - px;
                        // Pointe a droite au milieu, base a gauche de haut en bas, avec une marge.
                        float half = 0.42f * (1.0f - (u - 0.12f) / 0.80f);
                        if (u >= 0.12f && u <= 0.92f && Math.abs(py - 0.5f) <= half) {
                            inside++;
                        }
                    }
                }
                int alpha = Math.round(inside / 16.0f * 255.0f);
                image.setPixel(x, y, (alpha << 24) | 0xFFFFFF);
            }
        }
        return image;
    }
}
