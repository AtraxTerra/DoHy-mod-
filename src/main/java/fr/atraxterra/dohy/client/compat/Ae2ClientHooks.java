package fr.atraxterra.dohy.client.compat;

import fr.atraxterra.dohy.compat.ae2.Ae2Compat;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InitializeClientRegistriesEvent;

/**
 * Le cote client de l'AE2 de DoHy : les modeles des cellules Paladium dans les
 * lecteurs. Sans AE2, rien ne se charge.
 */
@EventBusSubscriber(value = Dist.CLIENT)
public final class Ae2ClientHooks {

    private Ae2ClientHooks() {
    }

    @SubscribeEvent
    public static void onInitRegistries(InitializeClientRegistriesEvent event) {
        if (Ae2Compat.loaded()) {
            fr.atraxterra.dohy.compat.ae2.Ae2CellsClient.registerModels();
        }
    }
}
