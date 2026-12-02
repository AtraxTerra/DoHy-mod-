package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.Choice;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Meteo ({@code ModuleWeather} du jar) : la meteo du monde que l'on voit, soleil, pluie ou orage,
 * sans rien changer pour le serveur. La meteo du serveur revient quand on eteint le module.
 */
public final class WeatherModule extends HeliosModule {

    public static final WeatherModule INSTANCE = new WeatherModule();

    public enum Type implements Choice {
        SUN("Soleil", 0.0f, 0.0f),
        RAIN("Pluie", 1.0f, 0.0f),
        STORM("Orage", 1.0f, 1.0f);

        private final String label;
        private final float rain;
        private final float thunder;

        Type(String label, float rain, float thunder) {
            this.label = label;
            this.rain = rain;
            this.thunder = thunder;
        }

        @Override
        public String label() {
            return label;
        }
    }

    private final ChoiceSetting<Type> type;
    /** La meteo du serveur, gardee pour la rendre ; et ce qu'on a mis au tick d'avant. */
    private float serverRain = -1.0f;
    private float serverThunder = -1.0f;
    private float setRain = -1.0f;
    private float setThunder = -1.0f;

    private WeatherModule() {
        super("weather");
        type = setting(ChoiceSetting.create("weatherType", Type.SUN).name("Meteo")
                .description("Meteo du monde que tu vois."));
        name("Meteo");
        description("Choisis la meteo du monde que tu vois, sans rien changer pour les autres joueurs.");
        category(HeliosCategory.VISUAL);
    }

    @Override
    protected void onTick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            serverRain = -1.0f;
            return;
        }
        float rain = level.getRainLevel(1.0f);
        float thunder = level.getThunderLevel(1.0f);
        // le serveur a change la meteo depuis le dernier tick : c'est la sienne
        if (serverRain < 0.0f || rain != setRain || thunder != setThunder) {
            serverRain = rain;
            serverThunder = thunder;
        }
        setRain = type.get().rain;
        setThunder = type.get().thunder;
        level.setRainLevel(setRain);
        level.setThunderLevel(setThunder);
    }

    @Override
    protected void onDisable() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && serverRain >= 0.0f) {
            level.setRainLevel(serverRain);
            level.setThunderLevel(serverThunder);
        }
        serverRain = -1.0f;
    }
}
