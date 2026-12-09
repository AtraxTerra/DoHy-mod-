package fr.atraxterra.dohy.client;

import fr.atraxterra.dohy.nuclear.units.RadUnits;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Les doses en millisieverts dans le chat et les infobulles ({@link RadUnits}) : le compteur Geiger et
 * le dosimetre de NTM NEXT et de NTM: Cursed, les infobulles des objets radioactifs (NTM, Cursed,
 * Space), les commandes. En dernier ({@code LOWEST}), apres NTM et ses addons. La barre de radiation de
 * NTM (en bas de l'ecran) passe par {@code mixin.ntm}, le chat aussi par {@code ChatUnitsMixin} (les
 * lignes que Cursed ecrit lui-meme dans le chat ne passent pas par cet evenement).
 */
@EventBusSubscriber(Dist.CLIENT)
public final class RadUnitsClient {

    private RadUnitsClient() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTooltip(ItemTooltipEvent event) {
        event.getToolTip().replaceAll(RadUnits::convert);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onChat(ClientChatReceivedEvent event) {
        event.setMessage(RadUnits.convert(event.getMessage()));
    }
}
