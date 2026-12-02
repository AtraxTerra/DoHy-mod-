package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.KeyMode;
import fr.atraxterra.dohy.client.helios.setting.KeySetting;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Zoom, un ajout de DoHy dans le style de Helios (le jar n'en a pas) : tant que la touche est
 * active, le champ de vision se resserre du grossissement choisi, la souris ralentit d'autant, et
 * la molette rapproche ou eloigne.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class ZoomModule extends HeliosModule {

    public static final ZoomModule INSTANCE = new ZoomModule();

    private final KeySetting key;
    private final NumberSetting factor;
    private final BoolSetting scroll;
    private final BoolSetting smooth;

    private double current = 1.0d;
    private double wheel = 1.0d;
    private long lastFrame;

    private ZoomModule() {
        super("zoom");
        key = setting(KeySetting.create("zoomKey", KeySetting.key(GLFW.GLFW_KEY_C)).modes(KeyMode.HOLD, KeyMode.TOGGLE)
                .name("Touche").description("Touche a tenir ou a presser pour zoomer.")
                .onDeactivate(setting -> wheel = 1.0d));
        factor = setting(NumberSetting.create("zoomFactor", 4.0d).range(2.0d, 10.0d, 0.5d).name("Grossissement")
                .suffix(" x").description("Combien de fois la vue se rapproche."));
        scroll = setting(BoolSetting.create("zoomScroll", true).name("Molette")
                .description("Pendant le zoom, la molette rapproche ou eloigne encore."));
        smooth = setting(BoolSetting.create("zoomSmooth", true).name("Transition fluide")
                .description("Desactivee, le zoom se fait d'un coup."));
        name("Zoom");
        description("Rapproche la vue tant que tu tiens la touche, comme une longue-vue, et ralentit la souris "
                + "d'autant.");
        category(HeliosCategory.VISUAL);
        addition();
    }

    @Override
    protected void onDisable() {
        current = 1.0d;
        wheel = 1.0d;
    }

    private double target() {
        if (!active() || !key.isActive() || CameraModule.watching()) {
            return 1.0d;
        }
        return Math.max(1.5d, Math.min(30.0d, factor.value() * wheel));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onFov(ViewportEvent.ComputeFov event) {
        ZoomModule module = INSTANCE;
        long now = System.nanoTime();
        double frame = module.lastFrame == 0L ? 0.0d : Math.min(0.1d, (now - module.lastFrame) / 1.0e9d);
        module.lastFrame = now;
        double target = module.target();
        module.current = module.smooth.on() ? module.current + (target - module.current)
                * (1.0d - Math.exp(-frame * 14.0d)) : target;
        if (Math.abs(module.current - target) < 0.001d) {
            module.current = target;
        }
        if (module.current > 1.0005d) {
            event.setFOV((float) (event.getFOV() / module.current));
        }
    }

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        ZoomModule module = INSTANCE;
        if (!module.active() || !module.key.isActive() || !module.scroll.on()
                || Minecraft.getInstance().gui.screen() != null || event.getScrollDeltaY() == 0.0d) {
            return;
        }
        module.wheel = Math.max(0.25d, Math.min(4.0d, module.wheel * (event.getScrollDeltaY() > 0.0d ? 1.25d : 0.8d)));
        event.setCanceled(true);
    }

    /** La souris ralentit d'autant que la vue se rapproche ({@code EntityTurnMixin}). */
    public static double turnScale() {
        return INSTANCE.current > 1.0005d ? 1.0d / INSTANCE.current : 1.0d;
    }
}
