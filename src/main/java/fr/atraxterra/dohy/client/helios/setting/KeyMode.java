package fr.atraxterra.dohy.client.helios.setting;

/** Comment une touche agit ({@code KeyBindMode} du jar). */
public enum KeyMode implements Choice {
    HOLD("Maintenir"),
    TOGGLE("Basculer"),
    PRESS("Appuyer");

    private final String label;

    KeyMode(String label) {
        this.label = label;
    }

    @Override
    public String label() {
        return label;
    }
}
