package fr.atraxterra.dohy.teammate;

import com.mojang.serialization.Codec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Ce que fait le coequipier quand rien ne l'occupe (un monstre, sa faim) : suivre son
 * proprietaire, tenir un poste (le remplacant AFK), garder un coin, s'occuper des cultures, des
 * arbres, miner, ou travailler a un chantier (la zone de l'outil de chantier : creuser, batir).
 */
public enum BotOrder {
    FOLLOW("Suivre", "Il te suit et se bat avec toi", Items.LEAD),
    POST("Poste AFK", "Il reste a sa place, connecte pour toi", Items.ARMOR_STAND),
    GUARD("Garder", "Il defend le coin autour de son poste", Items.SHIELD),
    HARVEST("Recolter", "Il recolte, replante et range", Items.WHEAT),
    LUMBER("Bucheron", "Il abat les arbres, replante et range", Items.IRON_AXE),
    MINE("Mineur", "Il creuse une mine et prend les minerais", Items.IRON_PICKAXE),
    SITE("Chantier", "Il creuse ou batit la zone de l'outil", Items.IRON_SHOVEL);

    public static final Codec<BotOrder> CODEC = Codec.STRING.xmap(BotOrder::byName, BotOrder::name);

    private final String label;
    private final String hint;
    private final Item icon;

    BotOrder(String label, String hint, Item icon) {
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

    /** Un nom inconnu (un ordre retire) redevient « suivre ». */
    public static BotOrder byName(String name) {
        for (BotOrder order : values()) {
            if (order.name().equals(name)) {
                return order;
            }
        }
        return FOLLOW;
    }

    /** Les ordres qui tiennent un poste : le coequipier y retourne quand il a fini. */
    public boolean usesPost() {
        return this != FOLLOW;
    }
}
