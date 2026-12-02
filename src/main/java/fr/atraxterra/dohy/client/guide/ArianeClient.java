package fr.atraxterra.dohy.client.guide;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.hud.HudKit;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.guide.ariane.ArianeNet;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.GuiLayer;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

import java.util.List;
import java.util.Locale;

/**
 * Le didacticiel d'Arty, cote client : les dialogues (qui attendent qu'un autre ecran se ferme, pour
 * ne pas couper le joueur dans un coffre ou un menu) et l'etape en cours en haut de l'ecran
 * ({@code OverlayCurrentStep} : « 3 / 9 », son nom en grand, sa consigne en jaune orange), sous la
 * carte du Grand cristal quand elle est la.
 */
@EventBusSubscriber(value = Dist.CLIENT)
public final class ArianeClient {

    /** La consigne, comme dans le jar (255, 209, 116). */
    private static final int DESCRIPTION = 0xFFFFD174;

    private static volatile ArianeNet.Overlay overlay = ArianeNet.Overlay.NONE;
    private static ArianeNet.Dialog pending;

    private ArianeClient() {
    }

    @SubscribeEvent
    public static void onRegister(RegisterClientPayloadHandlersEvent event) {
        event.register(ArianeNet.Dialog.TYPE, (payload, context) -> open(payload));
        event.register(ArianeNet.Overlay.TYPE, (payload, context) -> overlay = payload);
    }

    /** Le dialogue tout de suite, ou des que l'ecran ouvert se ferme. */
    private static void open(ArianeNet.Dialog dialog) {
        if (dialog.pages().isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Screen current = minecraft.gui.screen();
        if (current == null || current instanceof ArianeDialogScreen) {
            pending = null;
            minecraft.gui.setScreen(new ArianeDialogScreen(dialog));
        } else {
            pending = dialog;
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (pending != null && minecraft.player != null && minecraft.gui.screen() == null
                && minecraft.gui.overlay() == null) {
            ArianeNet.Dialog dialog = pending;
            pending = null;
            minecraft.gui.setScreen(new ArianeDialogScreen(dialog));
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        overlay = ArianeNet.Overlay.NONE;
        pending = null;
    }

    @SubscribeEvent
    public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "ariane"), new Layer());
    }

    /** L'etape en cours, en haut au milieu de l'ecran. */
    private static final class Layer implements GuiLayer {

        private boolean failed;

        @Override
        public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
            ArianeNet.Overlay shown = overlay;
            Minecraft minecraft = Minecraft.getInstance();
            // les couches du HUD ne se dessinent pas quand l'interface est masquee (F1)
            if (failed || shown.index() <= 0 || minecraft.player == null) {
                return;
            }
            try {
                draw(graphics, minecraft, shown);
            } catch (Throwable error) {
                failed = true;
                DoHy.LOGGER.error("L'etape du didacticiel ne s'affiche plus pour cette session", error);
            }
        }

        private static void draw(GuiGraphicsExtractor graphics, Minecraft minecraft, ArianeNet.Overlay shown) {
            UiGraphics g = new UiGraphics(graphics, minecraft.font, 0, 0);
            float center = minecraft.getWindow().getGuiScaledWidth() / 2.0f;
            int height = minecraft.getWindow().getGuiScaledHeight();
            // sous la carte du Grand cristal, quand elle est la, et sous la boussole de Helios
            float top = Math.max(height * 0.025f, Math.max(HudKit.topCenterBottom, HudKit.heliosTopBottom) + 5.0f);
            g.centered(Ui.PIXEL, shown.index() + " / " + shown.total(), center, top, 5.0f, 0xFFFFFFFF);
            String title = shown.title().toUpperCase(Locale.ROOT);
            float titleSize = 10.0f;
            float titleY = top + 6.5f;
            g.textShaded(Ui.TITLE, title, center - g.width(Ui.TITLE, title, titleSize) / 2.0f, titleY, titleSize,
                    0xFFFFFFFF, Paint.mix(0xFFFFFFFF, 0xFF000000, 0.7f), 1.0f);
            float width = Math.max(g.width(Ui.TITLE, title, titleSize), minecraft.getWindow().getGuiScaledWidth()
                    * 0.15f);
            List<String> lines = g.wrap(Ui.BOLD, shown.description().toUpperCase(Locale.ROOT), 5.0f, width);
            float y = titleY + 14.0f;
            for (String line : lines) {
                float x = center - g.width(Ui.BOLD, line, 5.0f) / 2.0f;
                g.text(Ui.BOLD, line, x, y + 0.6f, 5.0f, Paint.mix(DESCRIPTION, 0xFF000000, 0.7f));
                g.text(Ui.BOLD, line, x, y, 5.0f, DESCRIPTION);
                y += 6.5f;
            }
        }
    }
}
