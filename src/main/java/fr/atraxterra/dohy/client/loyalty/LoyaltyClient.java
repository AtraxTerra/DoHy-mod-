package fr.atraxterra.dohy.client.loyalty;

import fr.atraxterra.dohy.palamod.PalaMod;
import fr.atraxterra.dohy.palamod.loyalty.GashaponBlockEntity;
import fr.atraxterra.dohy.palamod.loyalty.PalaLoyalty;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Le cote client de PalaLoyalty : le rendu du Gashapon (son modele de PalaLoyalty, ses animations,
 * sa texture animee), sa musique d'attente, et la relecture du modele avec les ressources. L'ecran
 * du calendrier ({@link DailyRewardScreen}) est ouvert par le kit ({@code UiClient}).
 */
@EventBusSubscriber(Dist.CLIENT)
public final class LoyaltyClient {

    private LoyaltyClient() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PalaLoyalty.GASHAPON_TYPE.get(), GashaponRenderer::new);
        // La musique d'attente : le Gashapon la demande a chaque tick du client.
        GashaponBlockEntity.clientTick = GashaponSound::keepPlaying;
    }

    /** Le modele du Gashapon se relit avec les ressources (F3 + T, pack de ressources). */
    @SubscribeEvent
    public static void onReloadListeners(AddClientReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "loyalty_models"),
                (ResourceManagerReloadListener) manager -> GashaponRenderer.clear());
    }
}
