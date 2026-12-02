package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.KeyMode;
import fr.atraxterra.dohy.client.helios.setting.KeySetting;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Camera libre ({@code ModuleFreelook} du jar) : tant que la touche est active, la souris tourne la
 * camera autour du joueur sans changer sa visee. La camera s'eloigne en douceur jusqu'a la distance
 * choisie, et revient en 0,4 s a la vue de depart quand on lache.
 *
 * <p>La souris est prise dans {@code Entity.turn} ({@code EntityTurnMixin}) : le joueur ne tourne
 * pas, la camera si.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class FreelookModule extends HeliosModule {

    public static final FreelookModule INSTANCE = new FreelookModule();
    private static final float RETURN_SECONDS = 0.4f;

    private final KeySetting key;
    private final BoolSetting invertPitch;
    private final NumberSetting distanceSetting;
    private final BoolSetting smooth;

    private boolean detached;
    private boolean returning;
    private CameraType previousView = CameraType.FIRST_PERSON;
    private float yaw;
    private float pitch;
    private float distance;
    private float yawOffset;
    private float pitchOffset;
    private float distanceOffset;
    private long lastFrame;
    private long returnStart;

    private FreelookModule() {
        super("freelook");
        key = setting(KeySetting.none("freelookKey").modes(KeyMode.HOLD, KeyMode.TOGGLE).name("Touche")
                .description("Touche a tenir ou a presser pour tourner la camera autour de toi."));
        invertPitch = setting(BoolSetting.create("freelookInvertPitch", false).name("Axe inverse")
                .description("Inverse le mouvement vertical de la souris en camera libre."));
        distanceSetting = setting(NumberSetting.create("freelookDistance", 4.0d).range(2.0d, 12.0d, 0.5d)
                .name("Distance").description("Distance entre la camera et le joueur, 4 comme Minecraft."));
        smooth = setting(BoolSetting.create("freelookSmoothTransition", true).name("Transition fluide")
                .description("Desactivee, la camera revient tout de suite dans la vue de depart."));
        name("Camera libre");
        description("Tourne la camera autour de toi a la souris tant que tu tiens la touche, sans changer ta "
                + "visee.");
        category(HeliosCategory.VISUAL);
    }

    @Override
    protected void onDisable() {
        release();
    }

    /** Remet la vue de depart tout de suite. */
    public void release() {
        if (detached) {
            detached = false;
            returning = false;
            Minecraft.getInstance().options.setCameraType(previousView);
        }
    }

    public static boolean detached() {
        return INSTANCE.detached;
    }

    private float targetYaw(float viewYaw) {
        return previousView == CameraType.THIRD_PERSON_FRONT ? viewYaw + 180.0f : viewYaw;
    }

    private float targetPitch(float viewPitch) {
        return previousView == CameraType.THIRD_PERSON_FRONT ? -viewPitch : viewPitch;
    }

    private float targetDistance() {
        return previousView == CameraType.FIRST_PERSON ? 0.0f : 4.0f;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        INSTANCE.orient(event);
    }

    private void orient(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.getCameraEntity() != player || player.isSleeping()
                || CameraModule.watching()) {
            release();
            return;
        }
        long now = System.nanoTime();
        boolean held = active() && key.isActive();
        if (held && !detached) {
            detached = true;
            returning = false;
            previousView = minecraft.options.getCameraType();
            yaw = targetYaw(event.getYaw());
            pitch = targetPitch(event.getPitch());
            distance = targetDistance();
            lastFrame = now;
        }
        if (!detached) {
            return;
        }
        float frame = Math.min((now - lastFrame) / 1.0e9f, 0.1f);
        lastFrame = now;
        float wantedYaw = targetYaw(event.getYaw());
        float wantedPitch = targetPitch(event.getPitch());
        if (held) {
            returning = false;
            float wanted = distanceSetting.floatValue();
            distance = smooth.on() ? distance + (wanted - distance) * (1.0f - (float) Math.exp(-frame * 12.0f))
                    : wanted;
        } else {
            if (!returning) {
                returning = true;
                returnStart = now;
                yawOffset = Mth.wrapDegrees(yaw - wantedYaw);
                pitchOffset = pitch - wantedPitch;
                distanceOffset = distance - targetDistance();
            }
            float t = smooth.on() ? (now - returnStart) / 1.0e9f / RETURN_SECONDS : 1.0f;
            float left = (1.0f - t) * (1.0f - t) * (1.0f - t);
            float nextDistance = targetDistance() + distanceOffset * left;
            // en vue subjective, la camera rentre dans la tete : on s'arrete juste avant
            if (t >= 1.0f || (previousView == CameraType.FIRST_PERSON && nextDistance < 0.8f)) {
                release();
                return;
            }
            yaw = wantedYaw + yawOffset * left;
            pitch = wantedPitch + pitchOffset * left;
            distance = nextDistance;
        }
        minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        event.setYaw(yaw);
        event.setPitch(pitch);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDistance(CalculateDetachedCameraDistanceEvent event) {
        if (INSTANCE.detached) {
            event.setDistance(Math.max(0.05f, INSTANCE.distance));
        }
    }

    /**
     * La souris tourne-t-elle la camera libre plutot que le joueur ? Appele par
     * {@code EntityTurnMixin} avant que le joueur ne tourne.
     */
    public static boolean turn(Entity entity, double yRot, double xRot) {
        FreelookModule module = INSTANCE;
        if (!module.detached || module.returning || entity != Minecraft.getInstance().player) {
            return false;
        }
        float invert = module.invertPitch.on() ? -1.0f : 1.0f;
        module.yaw += (float) yRot * 0.15f;
        module.pitch = Mth.clamp(module.pitch + (float) xRot * 0.15f * invert, -90.0f, 90.0f);
        return true;
    }
}
