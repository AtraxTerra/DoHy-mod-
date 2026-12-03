package fr.atraxterra.dohy.teammate;

import com.mojang.serialization.Codec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Le geste du remplacant AFK a son poste : rien (il tient les chunks et fait apparaitre les
 * monstres comme un joueur), taper ce qui passe devant lui (une ferme a monstres), ou pecher.
 */
public enum AfkAction {
    NONE("Present", "Il tient les chunks charges", Items.CLOCK),
    ATTACK("Taper devant", "Il frappe ce qui passe devant lui", Items.IRON_SWORD),
    FISH("Pecher", "Il peche, la canne a la main", Items.FISHING_ROD);

    public static final Codec<AfkAction> CODEC = Codec.STRING.xmap(AfkAction::byName, AfkAction::name);

    private final String label;
    private final String hint;
    private final Item icon;

    AfkAction(String label, String hint, Item icon) {
        this.label = label;
        this.hint = hint;
        this.icon = icon;
    }

    public String label() {
        return label;
    }

    public String hint() {
        return hint;
    }

    public Item icon() {
        return icon;
    }

    public static AfkAction byName(String name) {
        for (AfkAction action : values()) {
            if (action.name().equals(name)) {
                return action;
            }
        }
        return NONE;
    }
}
