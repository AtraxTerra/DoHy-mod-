package fr.atraxterra.dohy.client.helios;

import com.mojang.blaze3d.platform.InputConstants;
import fr.atraxterra.dohy.client.helios.module.ClickCounter;
import fr.atraxterra.dohy.client.helios.setting.KeySetting;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Les touches des modules ({@code KeyBindDispatcher} du jar) : chaque appui et chaque relache du
 * clavier et de la souris passe aux touches des modules actifs. Une touche ne s'active qu'en jeu
 * (aucun ecran ouvert) ; une relache compte partout, pour ne rien laisser enfonce.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class HeliosInput {

    private static final boolean[] MOUSE = new boolean[8];

    private HeliosInput() {
    }

    public static boolean mouseDown(int button) {
        return button >= 0 && button < MOUSE.length && MOUSE[button];
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_REPEAT) {
            return;
        }
        dispatch(InputConstants.getKey(event.getKeyEvent()), event.getAction());
    }

    @SubscribeEvent
    public static void onMouse(InputEvent.MouseButton.Pre event) {
        int button = event.getButton();
        if (button >= 0 && button < MOUSE.length) {
            MOUSE[button] = event.getAction() != GLFW.GLFW_RELEASE;
        }
        if (event.getAction() == GLFW.GLFW_PRESS && Minecraft.getInstance().gui.screen() == null) {
            ClickCounter.click(button);
        }
        dispatch(InputConstants.Type.MOUSE.getOrCreate(button), event.getAction());
    }

    private static void dispatch(InputConstants.Key key, int action) {
        boolean playing = Minecraft.getInstance().gui.screen() == null && Minecraft.getInstance().player != null;
        for (KeySetting setting : Helios.keys()) {
            if (!setting.matches(key)) {
                continue;
            }
            if (action == GLFW.GLFW_RELEASE) {
                setting.unpress();
            } else if (action == GLFW.GLFW_PRESS && playing) {
                setting.press();
            }
        }
    }
}
