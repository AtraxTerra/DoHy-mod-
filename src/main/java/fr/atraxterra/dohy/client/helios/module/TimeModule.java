package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;

/**
 * Heure ({@code ModuleTime} du jar) : l'heure du monde que l'on voit, sans rien changer pour le
 * serveur ({@code ClientClockManagerMixin}) ; au besoin sans l'ecran de la vision nocturne.
 * 12 h est midi (6 000 ticks, comme le jar : heure x 1 000 + 18 000).
 */
public final class TimeModule extends HeliosModule {

    public static final TimeModule INSTANCE = new TimeModule();

    private final NumberSetting hour;
    private final BoolSetting disableNightVision;

    private TimeModule() {
        super("time");
        hour = setting(NumberSetting.create("time", 12.0d).range(0.0d, 23.0d, 1.0d).suffix(" h").name("Heure")
                .description("Heure du monde que tu vois."));
        disableNightVision = setting(BoolSetting.create("disableNightVision", false).name("Sans vision nocturne")
                .description("Retire l'effet Vision nocturne de ton ecran."));
        name("Heure");
        description("Choisis l'heure du monde que tu vois, sans rien changer pour les autres joueurs.");
        category(HeliosCategory.VISUAL);
    }

    boolean noNightVision() {
        return disableNightVision.on();
    }

    /** Les ticks d'une horloge, ramenes a l'heure choisie le meme jour. */
    public static long override(long ticks) {
        if (!INSTANCE.active()) {
            return ticks;
        }
        long wanted = (INSTANCE.hour.intValue() * 1000L + 18000L) % 24000L;
        return Math.floorDiv(ticks, 24000L) * 24000L + wanted;
    }

    public static boolean overriding() {
        return INSTANCE.active();
    }
}
