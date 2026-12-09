package fr.atraxterra.dohy.client.epr;

import fr.atraxterra.dohy.nuclear.epr.DoHyEpr;
import fr.atraxterra.dohy.nuclear.epr.EprMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Le cote client du reacteur EPR : l'ecran de sa salle de commande. */
@EventBusSubscriber(Dist.CLIENT)
public final class EprClient {

    private EprClient() {
    }

    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.<EprMenu, EprScreen>register(DoHyEpr.MENU.get(), EprScreen::new);
    }
}
