package fr.atraxterra.dohy.client.yggdrasil;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.palamod.PalaMod;
import fr.atraxterra.dohy.palamod.yggdrasil.Crystal;
import fr.atraxterra.dohy.palamod.yggdrasil.PalaYggdrasil;
import fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilCrystalBlockEntity;
import fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilSeatBlockEntity;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/**
 * Le cote client d'Yggdrasil : le rendu du Grand cristal et de l'Atelier (modeles, animations et
 * sons du jar), le HUD du cristal, et l'etat du cristal envoye par le serveur. L'ecran de l'arbre
 * ({@link MasteryScreen}) est ouvert par le kit ({@code UiClient}).
 */
@EventBusSubscriber(Dist.CLIENT)
public final class YggdrasilClient {

    private YggdrasilClient() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PalaYggdrasil.CRYSTAL_TYPE.get(), CrystalRenderer::new);
        event.registerBlockEntityRenderer(PalaYggdrasil.SEAT_TYPE.get(), SeatRenderer::new);
        // L'atelier en marche fait son bruit ; le cristal tout pres montre sa jauge.
        YggdrasilSeatBlockEntity.clientTick = SeatSound::keepPlaying;
        YggdrasilCrystalBlockEntity.clientTick = ClientCrystal::tick;
    }

    /** Les modeles se relisent avec les ressources (F3 + T, pack de ressources). */
    @SubscribeEvent
    public static void onReloadListeners(AddClientReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "yggdrasil_models"),
                (ResourceManagerReloadListener) manager -> YggdrasilModels.clear());
    }

    @SubscribeEvent
    public static void onRegisterPayloads(RegisterClientPayloadHandlersEvent event) {
        event.register(Crystal.Sync.TYPE, (payload, context) -> ClientCrystal.accept(payload));
    }

    @SubscribeEvent
    public static void onRegisterLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "yggdrasil_crystal"), new CrystalHud());
    }

    /** Le bas des barres de boss de l'image : le HUD du cristal se pose dessous. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        ClientCrystal.bossBottom = Math.max(ClientCrystal.bossBottom, event.getY() + event.getIncrement());
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientCrystal.accept(Crystal.Sync.NONE);
    }
}
