package fr.atraxterra.dohy.client.helios.hud;

import fr.atraxterra.dohy.client.helios.setting.Choice;

/**
 * Les neuf points d'ancrage d'un widget ({@code HudAnchor} du jar) : un widget ancre en bas a droite
 * reste colle au coin quand la fenetre change de taille.
 */
public enum HudAnchor implements Choice {
    TOP_LEFT("Haut gauche", 0.0d, 0.0d),
    TOP("Haut", 0.5d, 0.0d),
    TOP_RIGHT("Haut droite", 1.0d, 0.0d),
    LEFT("Gauche", 0.0d, 0.5d),
    CENTER("Centre", 0.5d, 0.5d),
    RIGHT("Droite", 1.0d, 0.5d),
    BOTTOM_LEFT("Bas gauche", 0.0d, 1.0d),
    BOTTOM("Bas", 0.5d, 1.0d),
    BOTTOM_RIGHT("Bas droite", 1.0d, 1.0d);

    private final String label;
    private final double x;
    private final double y;

    HudAnchor(String label, double x, double y) {
        this.label = label;
        this.x = x;
        this.y = y;
    }

    @Override
    public String label() {
        return label;
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    /** L'ancre la plus proche du centre d'un widget : par tiers de l'ecran. */
    public static HudAnchor nearest(double centerX, double centerY, double width, double height) {
        int column = centerX < width / 3.0d ? 0 : centerX > width * 2.0d / 3.0d ? 2 : 1;
        int row = centerY < height / 3.0d ? 0 : centerY > height * 2.0d / 3.0d ? 2 : 1;
        return values()[row * 3 + column];
    }
}
