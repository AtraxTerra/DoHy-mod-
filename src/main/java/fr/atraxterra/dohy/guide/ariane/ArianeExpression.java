package fr.atraxterra.dohy.guide.ariane;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/**
 * Les quatorze visages d'Arty, la mascotte du didacticiel ({@code ArianeDialogExpression}
 * d'Ariane) : une image chacun, celles du jar ({@code tools/ariane_assets.py}).
 */
public enum ArianeExpression {
    BASE, ANGRY, CLING, CRY, HAPPY, LOVE, SHOCKED, SHY, SLEEPY, SUPER_HAPPY, UPSET, WHOOPS, SHOW, WHAT;

    /** L'image du visage : toutes a la meme taille (568 x 512), le corps cale a droite. */
    public Identifier texture() {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
                "textures/gui/ariane/mascot/" + name().toLowerCase(Locale.ROOT) + ".png");
    }

    public static ArianeExpression of(int ordinal) {
        ArianeExpression[] values = values();
        return values[Math.floorMod(ordinal, values.length)];
    }
}
