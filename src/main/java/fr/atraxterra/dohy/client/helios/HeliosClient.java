package fr.atraxterra.dohy.client.helios;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.helios.hud.HeliosHud;
import fr.atraxterra.dohy.client.helios.module.CameraModule;
import fr.atraxterra.dohy.client.helios.module.CrosshairsModule;
import fr.atraxterra.dohy.client.helios.module.FreelookModule;
import fr.atraxterra.dohy.client.helios.screen.HeliosEditorScreen;
import fr.atraxterra.dohy.client.helios.screen.HeliosMenuScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Le branchement de Helios dans le client : la touche de l'editeur (Maj droite), la couche du HUD,
 * le viseur, les ticks, les commandes {@code /helios} et {@code /camera}, et le mot d'accueil.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class HeliosClient {

    private static KeyMapping editorKey;
    /** Un ecran a ouvrir au prochain tick (une commande ferme le chat apres elle). */
    private static Runnable pending;
    private static boolean crosshairFailed;
    private static int greetDelay = -1;

    private HeliosClient() {
    }

    public static KeyMapping key() {
        return editorKey;
    }

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        editorKey = new KeyMapping("key.dohy.helios", InputConstants.KEY_RSHIFT, KeyMapping.Category.MISC);
        event.register(editorKey);
    }

    @SubscribeEvent
    public static void onRegisterLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "helios"), new HeliosHud());
        event.wrapLayer(VanillaGuiLayers.CROSSHAIR, vanilla -> (graphics, delta) -> {
            boolean drawn = false;
            if (!crosshairFailed) {
                try {
                    drawn = CrosshairsModule.INSTANCE.draw(graphics, delta);
                } catch (Throwable error) {
                    crosshairFailed = true;
                    DoHy.LOGGER.error("Helios : le viseur a echoue, celui du jeu revient", error);
                }
            }
            if (!drawn) {
                vanilla.render(graphics, delta);
            }
        });
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        Helios.tick();
        if (pending != null && minecraft.gui.screen() == null) {
            Runnable open = pending;
            pending = null;
            open.run();
        }
        if (editorKey != null) {
            while (editorKey.consumeClick()) {
                if (minecraft.player != null) {
                    HeliosEditorScreen.open(null);
                }
            }
        }
        if (greetDelay > 0 && --greetDelay == 0 && minecraft.player != null && !Helios.hinted()) {
            Helios.setHinted();
            minecraft.player.sendSystemMessage(Component.literal("Helios : tes modules de confort (coordonnees, "
                    + "boussole, zoom, camera libre...) se reglent avec " + keyName() + " ou /helios.")
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    public static String keyName() {
        return editorKey == null ? "Maj droite" : editorKey.getTranslatedKeyMessage().getString();
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        greetDelay = 100;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        Helios.releaseKeys();
        FreelookModule.INSTANCE.release();
        Helios.save();
    }

    @SubscribeEvent
    public static void onCommands(RegisterClientCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("helios")
                .executes(context -> {
                    pending = () -> HeliosEditorScreen.open(null);
                    return 1;
                })
                .then(Commands.literal("menu").executes(context -> {
                    pending = () -> HeliosMenuScreen.open(null);
                    return 1;
                })));
        CameraModule.register(dispatcher);
    }
}
