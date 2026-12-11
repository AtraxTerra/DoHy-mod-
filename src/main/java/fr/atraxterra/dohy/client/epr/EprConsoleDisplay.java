package fr.atraxterra.dohy.client.epr;

import com.mojang.blaze3d.platform.NativeImage;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleBlock;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

/**
 * L'image des ecrans d'un pupitre : une texture par pupitre, repeinte ({@link EprConsolePainter})
 * quand son etat change, une fois par seconde au plus.
 */
final class EprConsoleDisplay {

    private final Identifier id;
    private final DynamicTexture texture;
    private int version = -1;
    private EprConsoleBlock.Etat etat;
    /** La derniere image ou le pupitre a ete dessine (le temps du jeu) : au-dela, la texture est rendue. */
    long lastUsed;

    EprConsoleDisplay(BlockPos pos) {
        id = Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "epr_console/" + pos.getX() + "_" + pos.getY() + "_"
                + pos.getZ());
        texture = new DynamicTexture(() -> "pupitre EPR " + pos.toShortString(), EprConsolePainter.WIDTH,
                EprConsolePainter.HEIGHT, true);
        Minecraft.getInstance().getTextureManager().register(id, texture);
    }

    Identifier id() {
        return id;
    }

    void release() {
        Minecraft.getInstance().getTextureManager().release(id);
    }

    /** Repeint l'image si l'etat a change depuis la derniere fois. */
    void update(EprConsoleState state, int stateVersion, EprConsoleBlock.Etat now) {
        if (stateVersion == version && now == etat) {
            return;
        }
        version = stateVersion;
        etat = now;
        NativeImage image = texture.getPixels();
        if (image == null) {
            return;
        }
        EprConsolePainter.paint(image::fillRect, state, now.ordinal());
        texture.upload();
    }
}
