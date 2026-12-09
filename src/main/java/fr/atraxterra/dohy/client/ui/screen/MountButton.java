package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.client.ui.Paint;

/**
 * Le bouton rouge des ecrans de la monture ({@code MountCallToActionNode} de Mount 6.1.0) : un fond
 * plein et quatre bords hors du rectangle, coins vides, de l'epaisseur donnee ; plus clair sous la
 * souris (30 %), gris quand il ne sert pas.
 */
final class MountButton {

    private static final int FILL = 0xFFEF3926;
    private static final int TOP = 0xFFFF847B;
    private static final int SIDE = 0xFFDD2B1D;
    private static final int BOTTOM = 0xFF92130C;
    private static final int FILL_OFF = 0xFFA7A7A7;
    private static final int TOP_OFF = 0xFFEFEFEF;
    private static final int SIDE_OFF = 0xFFB4B4B4;
    private static final int BOTTOM_OFF = 0xFF5B5B5B;

    private MountButton() {
    }

    static void draw(Paint p, float x, float y, float width, float height, float stroke, boolean enabled,
                     boolean hovered) {
        float light = enabled && hovered ? 0.3f : 0.0f;
        p.rect(x, y, width, height, Paint.mix(enabled ? FILL : FILL_OFF, 0xFFFFFFFF, light));
        p.rect(x, y - stroke, width, stroke, Paint.mix(enabled ? TOP : TOP_OFF, 0xFFFFFFFF, light));
        p.rect(x, y + height, width, stroke, Paint.mix(enabled ? BOTTOM : BOTTOM_OFF, 0xFFFFFFFF, light));
        int side = Paint.mix(enabled ? SIDE : SIDE_OFF, 0xFFFFFFFF, light);
        p.rect(x - stroke, y, stroke, height, side);
        p.rect(x + width, y, stroke, height, side);
    }

    /** Le bouton, bords compris, contient-il ce point ? */
    static boolean inside(double mouseX, double mouseY, float x, float y, float width, float height, float stroke) {
        return mouseX >= x - stroke && mouseX < x + width + stroke && mouseY >= y - stroke
                && mouseY < y + height + stroke;
    }
}
