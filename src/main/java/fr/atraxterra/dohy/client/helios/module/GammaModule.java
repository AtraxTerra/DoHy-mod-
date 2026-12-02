package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import net.minecraft.client.renderer.state.LightmapRenderState;

/**
 * Luminosite ({@code ModuleGamma} du jar) : tout le monde eclaire au maximum, comme sous une vision
 * nocturne permanente ({@code LightmapRenderStateExtractorMixin}).
 *
 * <p>Le jar l'active par defaut ; ici il attend qu'on l'allume, pour ne pas eteindre d'un coup
 * l'obscurite des grottes de Fallendor.
 */
public final class GammaModule extends HeliosModule {

    public static final GammaModule INSTANCE = new GammaModule();

    private GammaModule() {
        super("gamma");
        name("Luminosite");
        description("Eclaire tout le monde au maximum, comme si tu avais une vision nocturne permanente.");
        category(HeliosCategory.VISUAL);
    }

    /** Apres le calcul de l'eclairage : l'heure retire la vision nocturne, la luminosite la met. */
    public static void apply(LightmapRenderState state) {
        if (TimeModule.INSTANCE.active() && TimeModule.INSTANCE.noNightVision()) {
            state.nightVisionEffectIntensity = 0.0f;
        }
        if (INSTANCE.active()) {
            state.nightVisionEffectIntensity = 1.0f;
        }
    }
}
