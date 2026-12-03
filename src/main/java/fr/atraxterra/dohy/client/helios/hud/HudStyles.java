package fr.atraxterra.dohy.client.helios.hud;

import fr.atraxterra.dohy.client.helios.setting.Choice;

/** Les choix de l'apparence des widgets, ceux du jar ({@code HudFont}, {@code HudAlign}...). */
public final class HudStyles {

    private HudStyles() {
    }

    /** La police : celle du jeu, Montserrat ou la police pixel. */
    public enum Font implements Choice {
        MINECRAFT("Minecraft"),
        MONTSERRAT("Montserrat"),
        PIXEL("Pixel");

        private final String label;

        Font(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    public enum Align implements Choice {
        LEFT("Gauche"),
        CENTER("Centre"),
        RIGHT("Droite");

        private final String label;

        Align(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    /** La bordure, couleur d'accent : 2 et 4 unites du jar, 1 et 2 pixels d'interface. */
    public enum Border implements Choice {
        NONE("Aucune", 0.0f),
        THIN("Fine", 1.0f),
        THICK("Epaisse", 2.0f);

        private final String label;
        private final float stroke;

        Border(String label, float stroke) {
            this.label = label;
            this.stroke = stroke;
        }

        @Override
        public String label() {
            return label;
        }

        public float stroke() {
            return stroke;
        }
    }

    /** Les coins : crantes (le style de Paladium) ou droits. */
    public enum Corners implements Choice {
        NOTCHED("Crantes"),
        STRAIGHT("Droits");

        private final String label;

        Corners(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    /** Comment les widgets ecrivent une duree ({@code HudDurationFormat}) : 3min 20s ou 3:20. */
    public enum Duration implements Choice {
        DEFAULT("Defaut"),
        CLOCK("Horloge");

        private final String label;

        Duration(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }

        public String format(long millis) {
            long seconds = Math.max(0L, (millis + 999L) / 1000L);
            long hours = seconds / 3600L;
            long minutes = seconds % 3600L / 60L;
            long rest = seconds % 60L;
            if (this == CLOCK) {
                return hours > 0 ? hours + ":" + two(minutes) + ":" + two(rest) : minutes + ":" + two(rest);
            }
            if (hours > 0) {
                return hours + "h " + two(minutes) + "min";
            }
            if (minutes > 0) {
                return minutes + "min " + two(rest) + "s";
            }
            return rest + "s";
        }

        private static String two(long value) {
            return value < 10 ? "0" + value : Long.toString(value);
        }
    }

    /** Les morceaux d'apparence qu'un widget peut ne pas avoir ({@code HudAppearancePart}). */
    public enum Part {
        ACCENT, ALIGN, BACKGROUND, ICON, SCALE, TEXT
    }
}
