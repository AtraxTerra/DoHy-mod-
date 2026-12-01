package fr.atraxterra.dohy.fallendor;

import net.minecraft.ChatFormatting;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;

/**
 * La rarete d'une geode, celle de la V13 ({@code MinerGeodeRarity} de JobsReborn) : commune, rare,
 * epique, legendaire, a leurs couleurs. Une geode de grotte la tire a sa pose, selon sa strate : plus
 * on descend, plus les geodes rares sont frequentes (les poids sont les notres, la configuration
 * des serveurs de Paladium n'etant pas dans le jar).
 */
public enum GeodeRarity implements StringRepresentable {

    COMMON("common", "Commune", ChatFormatting.GREEN, 0x70C662, new int[] {0, 80, 60, 45, 30}),
    RARE("rare", "Rare", ChatFormatting.AQUA, 0x5FBADA, new int[] {0, 17, 30, 35, 38}),
    EPIC("epic", "Epique", ChatFormatting.LIGHT_PURPLE, 0xDA58C7, new int[] {0, 3, 9, 16, 24}),
    LEGENDARY("legendary", "Legendaire", ChatFormatting.RED, 0xEE4435, new int[] {0, 0, 1, 4, 8});

    private final String id;
    private final String label;
    private final ChatFormatting format;
    private final int color;
    /** Le poids de cette rarete dans chaque strate (0 Plaine, sans geode, a 4 Volcanique). */
    private final int[] weights;

    GeodeRarity(String id, String label, ChatFormatting format, int color, int[] weights) {
        this.id = id;
        this.label = label;
        this.format = format;
        this.color = color;
        this.weights = weights;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public String id() {
        return id;
    }

    /** Son nom, sans accent : Commune, Rare, Epique, Legendaire. */
    public String label() {
        return label;
    }

    public ChatFormatting format() {
        return format;
    }

    /** Sa couleur de la V13 (RGB). */
    public int color() {
        return color;
    }

    /** Son poids dans la strate {@code k} (sur 100). */
    public int weight(int k) {
        return k >= 0 && k < weights.length ? weights[k] : 0;
    }

    /** Une rarete tiree selon les poids de la strate {@code k}. */
    public static GeodeRarity roll(int k, RandomSource random) {
        int total = 0;
        for (GeodeRarity rarity : values()) {
            total += rarity.weight(k);
        }
        if (total <= 0) {
            return COMMON;
        }
        int roll = random.nextInt(total);
        for (GeodeRarity rarity : values()) {
            roll -= rarity.weight(k);
            if (roll < 0) {
                return rarity;
            }
        }
        return COMMON;
    }
}
