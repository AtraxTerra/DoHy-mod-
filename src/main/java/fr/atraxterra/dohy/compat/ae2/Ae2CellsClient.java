package fr.atraxterra.dohy.compat.ae2;

import appeng.api.client.StorageCellModels;
import fr.atraxterra.dohy.DoHy;
import net.minecraft.resources.Identifier;

/**
 * Le dessin des cellules Paladium dans un lecteur ME : une bande a la couleur du metal
 * ({@code models/block/drive_<metal>_item_cell.json}), avec la loge du voyant que le
 * lecteur allume. Sans modele enregistre, AE2 dessinerait sa cellule generique.
 */
public final class Ae2CellsClient {

    private Ae2CellsClient() {
    }

    /** A l'initialisation des registres du client, avant le chargement des modeles. */
    public static void registerModels() {
        for (Ae2Cells.Tier tier : Ae2Cells.TIERS) {
            StorageCellModels.registerModel(tier.cell().get(),
                    Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "block/drive_" + tier.metal() + "_item_cell"));
        }
    }
}
