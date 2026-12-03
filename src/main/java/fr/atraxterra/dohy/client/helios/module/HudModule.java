package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HeliosHud;
import fr.atraxterra.dohy.client.helios.hud.HudStyles;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import fr.atraxterra.dohy.client.helios.setting.Setting;

/**
 * L'apparence globale ({@code ModuleHud} du jar), toujours active : l'apparence que suivent tous les
 * widgets, le chevauchement dans l'editeur et le format des durees.
 */
public final class HudModule extends HeliosModule {

    public static final HudModule INSTANCE = new HudModule();

    private final BoolSetting overlap;
    private final ChoiceSetting<HudStyles.Duration> durationFormat;

    private HudModule() {
        super("hud");
        name("Apparence globale");
        description("Regle l'apparence commune a tous tes widgets, que chaque module peut ensuite remplacer.");
        category(HeliosCategory.GLOBAL);
        locked(true);
        for (Setting<?, ?> setting : HeliosHud.global().all()) {
            setting(setting);
        }
        overlap = setting(BoolSetting.create("overlap", false).name("Chevauchement")
                .description("Active, tu poses tes widgets ou tu veux dans l'editeur, meme sur un autre. Coupe, un "
                        + "widget lache sur un autre revient a sa derniere place libre."));
        durationFormat = setting(ChoiceSetting.create("durationFormat", HudStyles.Duration.DEFAULT)
                .name("Format des durees").description("Choisis comment tes widgets ecrivent une duree : 3min 20s "
                        + "ou 3:20."));
    }

    public boolean overlap() {
        return overlap.on();
    }

    public void setOverlap(boolean value) {
        overlap.set(value);
    }

    public String duration(long millis) {
        return durationFormat.get().format(millis);
    }
}
