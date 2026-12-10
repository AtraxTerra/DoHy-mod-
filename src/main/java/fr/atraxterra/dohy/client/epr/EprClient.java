package fr.atraxterra.dohy.client.epr;

import fr.atraxterra.dohy.nuclear.epr.DoHyEpr;
import fr.atraxterra.dohy.nuclear.epr.EprBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleBlockEntity;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleMenu;
import fr.atraxterra.dohy.nuclear.epr.EprConsoleNet;
import fr.atraxterra.dohy.nuclear.epr.EprMenu;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/**
 * Le cote client du reacteur EPR : l'ecran de sa salle de commande, celui de son pupitre, les ecrans
 * vivants du pupitre dans le monde, et les tiges des grappes qui bougent sur le couvercle.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class EprClient {

    private EprClient() {
    }

    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.<EprMenu, EprScreen>register(DoHyEpr.MENU.get(), EprScreen::new);
        event.<EprConsoleMenu, EprConsoleScreen>register(DoHyEpr.CONSOLE_MENU.get(), EprConsoleScreen::new);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(DoHyEpr.CONSOLE_TYPE.get(), EprConsoleRenderer::new);
        event.registerBlockEntityRenderer(DoHyEpr.EPR_TYPE.get(), EprRenderer::new);
    }

    /**
     * L'etat du pupitre arrive : au menu ouvert si c'est le sien, ou au pupitre du monde pour ses ecrans.
     * Les grappes d'un reacteur arrivent : a son couvercle.
     */
    @SubscribeEvent
    public static void onRegisterPayloads(RegisterClientPayloadHandlersEvent event) {
        event.register(EprConsoleNet.State.TYPE, (payload, context) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null && minecraft.player.containerMenu instanceof EprConsoleMenu menu
                    && menu.containerId == payload.containerId()) {
                menu.accept(payload.data());
            }
        });
        event.register(EprConsoleNet.Live.TYPE, (payload, context) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level != null && minecraft.level.isLoaded(payload.pos())
                    && minecraft.level.getBlockEntity(payload.pos()) instanceof EprConsoleBlockEntity console) {
                console.acceptLive(payload.data());
            }
        });
        event.register(EprConsoleNet.Rods.TYPE, (payload, context) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level != null && minecraft.level.isLoaded(payload.pos())
                    && minecraft.level.getBlockEntity(payload.pos()) instanceof EprBlockEntity epr) {
                epr.acceptRods(payload.data(), minecraft.level.getGameTime());
            }
        });
    }

    /**
     * Les images des ecrans se peignent ici, au tick, jamais pendant le rendu ; les gouttes et la vapeur
     * du corium aussi.
     */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        EprConsoleRenderer.tick();
        EprRenderer.tick();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        EprConsoleRenderer.clear();
        EprRenderer.clear();
    }
}
