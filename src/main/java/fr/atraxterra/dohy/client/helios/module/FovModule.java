package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.Choice;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;

/**
 * Champ de vision ({@code ModuleFov} du jar) : la part de l'elargissement du a la vitesse (sprint,
 * Rapidite) qu'on garde, et un plafond. L'arc tendu resserre toujours la vue, comme dans le jeu.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class FovModule extends HeliosModule {

    public static final FovModule INSTANCE = new FovModule();

    public enum Gain implements Choice {
        NONE("Aucun", Float.POSITIVE_INFINITY),
        FIVE("+5 %", 0.05f),
        TEN("+10 %", 0.1f),
        FIFTEEN("+15 %", 0.15f),
        TWENTY("+20 %", 0.2f),
        THIRTY("+30 %", 0.3f),
        FORTY("+40 %", 0.4f);

        private final String label;
        private final float gain;

        Gain(String label, float gain) {
            this.label = label;
            this.gain = gain;
        }

        @Override
        public String label() {
            return label;
        }

        public float gain() {
            return gain;
        }
    }

    private final NumberSetting speedIntensity;
    private final ChoiceSetting<Gain> maxGain;

    private FovModule() {
        super("fov");
        speedIntensity = setting(NumberSetting.create("speedIntensity", 1.0d).range(0.0d, 1.0d, 0.05d)
                .name("Effet de la vitesse")
                .description("Part de l'elargissement du champ de vision gardee avec la vitesse, 1 comme Minecraft."));
        maxGain = setting(ChoiceSetting.create("maxFovGain", Gain.NONE).name("Gain maximal")
                .description("Plafonne l'elargissement du champ de vision du a la vitesse."));
        name("Champ de vision");
        description("Regle l'elargissement de ton champ de vision quand tu cours ou que tu as Rapidite.");
        category(HeliosCategory.VISUAL);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onFov(ComputeFovModifierEvent event) {
        if (!INSTANCE.active() || CameraModule.watching()) {
            return;
        }
        float intensity = INSTANCE.speedIntensity.floatValue();
        float gain = INSTANCE.maxGain.get().gain();
        if (intensity >= 1.0f && Float.isInfinite(gain)) {
            return;
        }
        float bow = bowFactor(event.getPlayer());
        float speed = event.getNewFovModifier() / bow;
        float kept = 1.0f + (speed - 1.0f) * intensity;
        event.setNewFovModifier(Math.min(kept, 1.0f + gain) * bow);
    }

    /** Le resserrement de l'arc tendu, celui du jeu : jusqu'a 15 % en une seconde. */
    private static float bowFactor(Player player) {
        if (!player.isUsingItem() || !player.getUseItem().is(Items.BOW)) {
            return 1.0f;
        }
        float drawn = player.getTicksUsingItem() / 20.0f;
        drawn = drawn > 1.0f ? 1.0f : drawn * drawn;
        return 1.0f - drawn * 0.15f;
    }
}
