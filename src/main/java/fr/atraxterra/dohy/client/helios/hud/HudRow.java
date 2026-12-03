package fr.atraxterra.dohy.client.helios.hud;

import net.minecraft.world.item.ItemStack;

/**
 * Une ligne d'un widget en liste ({@code HudRow} du jar) : un texte, un detail sous lui, l'objet a
 * sa gauche (avec sa barre d'usure au besoin) ; une ligne « +3 » quand la liste deborde.
 */
public final class HudRow {

    private final String text;
    private String detail;
    private ItemStack item;
    private boolean durabilityBar;
    private String key;
    private int overflow;

    private HudRow(String text) {
        this.text = text == null ? "" : text;
    }

    public static HudRow create(String text) {
        return new HudRow(text);
    }

    public static HudRow overflow(int count) {
        HudRow row = new HudRow("+" + count);
        row.overflow = count;
        return row;
    }

    public HudRow detail(String value) {
        this.detail = value;
        return this;
    }

    public HudRow item(ItemStack value) {
        this.item = value;
        return this;
    }

    public HudRow durabilityBar(boolean value) {
        this.durabilityBar = value;
        return this;
    }

    /** La cle qui suit une ligne d'une image a l'autre (pour son apparition en douceur). */
    public HudRow key(String value) {
        this.key = value;
        return this;
    }

    public String text() {
        return text;
    }

    public String detail() {
        return detail;
    }

    public ItemStack item() {
        return item;
    }

    public boolean hasIcon() {
        return item != null && !item.isEmpty();
    }

    public boolean durabilityBarOn() {
        return durabilityBar;
    }

    public boolean isOverflow() {
        return overflow > 0;
    }

    public String key() {
        if (key != null) {
            return key;
        }
        return hasIcon() ? item.getItem().toString() + "|" + text : text;
    }

    /** L'icone : 16 pixels avec un detail (32 unites du jar), 8 sinon. */
    public float iconSize() {
        return detail != null ? 16.0f : 8.0f;
    }

    /** La hauteur : 18 avec un detail (36 unites), 10 sinon, 8 pour un debordement. */
    public float height() {
        return isOverflow() ? 8.0f : detail != null ? 18.0f : 10.0f;
    }
}
