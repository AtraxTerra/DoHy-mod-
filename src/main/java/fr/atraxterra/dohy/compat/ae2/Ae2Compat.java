package fr.atraxterra.dohy.compat.ae2;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;

/**
 * Ce que DoHy ajoute a Applied Energistics 2 quand il est installe : les cellules de
 * stockage Paladium ({@link Ae2Cells}) et ce que les succes demandent a AE2 ({@link Ae2Progress}).
 * Le reste de la progression (contrats a livrer, plan du reseau ME de depart) ne touche que des
 * identifiants d'objets et de blocs, et se contente de {@link #loaded()}.
 *
 * <p>DoHy tourne sans AE2 : rien ici ne touche une classe d'AE2 avant d'avoir verifie
 * qu'il est charge. Les classes qui en dependent ({@link Ae2Cells}, {@code Ae2CellsClient},
 * {@link Ae2Progress}) ne sont chargees qu'apres cette verification.
 */
public final class Ae2Compat {

    public static final String MOD_ID = "ae2";

    private Ae2Compat() {
    }

    public static boolean loaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    public static void register(IEventBus modBus) {
        if (loaded()) {
            Ae2Cells.register(modBus);
            Ae2Progress.register();
        }
    }
}
