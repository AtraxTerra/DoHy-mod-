package fr.atraxterra.dohy.palamod.loyalty;

import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.StringRepresentable;

/**
 * La rarete d'un gain du Gashapon ({@code LoyaltyRarity}) : chacune a son animation d'ouverture et
 * son son, la boule de sa couleur ({@code open_green}, {@code open_blue}, {@code open_purple},
 * {@code open_gold}).
 */
public enum LoyaltyRarity implements StringRepresentable {
    COMMON("common", "Commune", "open_green", ChatFormatting.GREEN, 0xFF2DC80E),
    RARE("rare", "Rare", "open_blue", ChatFormatting.AQUA, 0xFF3C8CFF),
    EPIC("epic", "Epique", "open_purple", ChatFormatting.LIGHT_PURPLE, 0xFFB93CFF),
    LEGENDARY("legendary", "Legendaire", "open_gold", ChatFormatting.GOLD, 0xFFFAC400);

    public static final Codec<LoyaltyRarity> CODEC = StringRepresentable.fromEnum(LoyaltyRarity::values);

    private final String id;
    private final String label;
    private final String animation;
    private final ChatFormatting format;
    private final int color;

    LoyaltyRarity(String id, String label, String animation, ChatFormatting format, int color) {
        this.id = id;
        this.label = label;
        this.animation = animation;
        this.format = format;
        this.color = color;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public String label() {
        return label;
    }

    /** L'animation d'ouverture du Gashapon. */
    public String animation() {
        return animation;
    }

    public ChatFormatting format() {
        return format;
    }

    public int color() {
        return color;
    }

    /** La duree de son animation d'ouverture, en ticks (2,3 s ; 3 s pour l'or et son jackpot). */
    public int ticks() {
        return this == LEGENDARY ? 60 : 46;
    }

    public SoundEvent sound() {
        return switch (this) {
            case COMMON -> PalaLoyalty.GASHAPON_OPEN_GREEN.get();
            case RARE -> PalaLoyalty.GASHAPON_OPEN_BLUE.get();
            case EPIC -> PalaLoyalty.GASHAPON_OPEN_PURPLE.get();
            case LEGENDARY -> PalaLoyalty.GASHAPON_OPEN_GOLD.get();
        };
    }

    public static LoyaltyRarity byOrdinal(int ordinal) {
        LoyaltyRarity[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
    }
}
