package fr.atraxterra.dohy.compat.ae2;

import appeng.api.ids.AECreativeTabIds;
import appeng.api.stacks.AEKeyType;
import appeng.items.materials.StorageComponentItem;
import appeng.items.storage.BasicStorageCell;
import fr.atraxterra.dohy.DoHy;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;

/**
 * Les cellules de stockage Paladium, pour les lecteurs d'AE2 : au-dessus de la 256k,
 * quatre paliers aux metaux de Paladium.
 *
 * <ul>
 *   <li>Amethyste : 1M (1 024k) ; titane : 4M ; paladium : 16M ; endium : 64M.</li>
 *   <li>Les regles d'AE2, d'un palier a l'autre : 63 types, l'octet par type a 8 fois
 *       la capacite en k, un demi-AE/t de plus a vide par palier (3 a 4,5).</li>
 *   <li>Un composant par palier : trois du palier d'en dessous (la 256k d'AE2 pour
 *       l'amethyste), quatre lingots du metal, un processeur d'ingenierie et du verre
 *       de quartz, au patron des composants d'AE2.</li>
 * </ul>
 *
 * <p>Classe d'AE2 : chargee seulement quand AE2 est la ({@link Ae2Compat}). Les
 * recettes, sous condition {@code neoforge:mod_loaded}, ne se chargent pas sans lui.
 */
public final class Ae2Cells {

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DoHy.MOD_ID);

    /** Un palier : son metal, sa capacite en k, sa consommation a vide. */
    public record Tier(String metal, int kilobytes, double idleDrain,
                       DeferredItem<StorageComponentItem> component, DeferredItem<BasicStorageCell> cell) {
    }

    public static final List<Tier> TIERS = new ArrayList<>();

    static {
        tier("amethyst", 1_024, 3.0d);
        tier("titane", 4_096, 3.5d);
        tier("paladium", 16_384, 4.0d);
        tier("endium", 65_536, 4.5d);
    }

    private Ae2Cells() {
    }

    private static void tier(String metal, int kilobytes, double idleDrain) {
        DeferredItem<StorageComponentItem> component = ITEMS.registerItem(metal + "_storage_component",
                properties -> new StorageComponentItem(properties, kilobytes));
        DeferredItem<BasicStorageCell> cell = ITEMS.registerItem(metal + "_storage_cell",
                properties -> new BasicStorageCell(properties.stacksTo(1), idleDrain, kilobytes, kilobytes * 8, 63,
                        AEKeyType.items()));
        TIERS.add(new Tier(metal, kilobytes, idleDrain, component, cell));
    }

    static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(Ae2Cells::onCreativeTab);
    }

    /** A la suite des cellules d'AE2, dans son onglet : composants, puis cellules. */
    private static void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (!event.getTabKey().equals(AECreativeTabIds.MAIN)) {
            return;
        }
        for (Tier tier : TIERS) {
            event.accept(tier.component().get());
        }
        for (Tier tier : TIERS) {
            event.accept(tier.cell().get());
        }
    }
}
