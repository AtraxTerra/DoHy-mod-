package fr.atraxterra.dohy.client.helios;

/** Les categories du menu de Helios ({@code ModuleCategory} du jar), dans son ordre. */
public enum HeliosCategory {
    INFORMATION("Informations"),
    COMBAT("Combat"),
    OBJECTS("Objets"),
    VISUAL("Visuel"),
    MOVEMENT("Mouvement"),
    GLOBAL("Apparence globale");

    private final String label;

    HeliosCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
