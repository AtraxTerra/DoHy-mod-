package fr.atraxterra.dohy.fallendor;

import net.minecraft.ChatFormatting;

/**
 * Les trois modules du concasseur de geodes ({@code MinerUpgradeType} de la V13), dans l'ordre de leurs
 * cases : la production (+10 % de vitesse), le stockage (+9 emplacements de sortie), le butin (+10 % de
 * butin sur chaque geode pre-ouverte).
 */
public enum CrusherModule {

    PRODUCTION("production", "Production", "Vitesse du concasseur", ChatFormatting.YELLOW, 0xFFEBC031, 0.1f),
    STORAGE("storage", "Stockage", "Emplacements de sortie", ChatFormatting.RED, 0xFFEB3131, 9.0f),
    LOOT("loot", "Butin", "Bonus de butin des geodes", ChatFormatting.AQUA, 0xFF319DEB, 0.1f);

    private final String id;
    private final String title;
    private final String label;
    private final ChatFormatting format;
    private final int color;
    private final float value;

    CrusherModule(String id, String title, String label, ChatFormatting format, int color, float value) {
        this.id = id;
        this.title = title;
        this.label = label;
        this.format = format;
        this.color = color;
        this.value = value;
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public String label() {
        return label;
    }

    public ChatFormatting format() {
        return format;
    }

    public int color() {
        return color;
    }

    public float value() {
        return value;
    }

    /** Ce que le module apporte, comme la V13 l'ecrit : « +9 » emplacements, « +10 % » sinon. */
    public String bonus() {
        return this == STORAGE ? "+" + Math.round(value) : "+" + Math.round(value * 100.0f) + " %";
    }
}
