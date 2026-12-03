package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.Choice;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import fr.atraxterra.dohy.client.helios.setting.KeyMode;
import fr.atraxterra.dohy.client.helios.setting.KeySetting;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

/**
 * Perspective rapide ({@code ModuleSnaplook} du jar) : tant que la touche est active, la camera
 * passe derriere ou face au joueur, puis revient.
 */
public final class SnaplookModule extends HeliosModule {

    public static final SnaplookModule INSTANCE = new SnaplookModule();

    public enum View implements Choice {
        BEHIND("Derriere le joueur", CameraType.THIRD_PERSON_BACK),
        FRONT("Face au joueur", CameraType.THIRD_PERSON_FRONT);

        private final String label;
        private final CameraType camera;

        View(String label, CameraType camera) {
            this.label = label;
            this.camera = camera;
        }

        @Override
        public String label() {
            return label;
        }
    }

    private final ChoiceSetting<View> view;
    private CameraType previous;

    private SnaplookModule() {
        super("snaplook");
        view = setting(ChoiceSetting.create("mode", View.BEHIND).name("Vue")
                .description("Perspective prise tant que la touche est active."));
        setting(KeySetting.none("snaplookKey").modes(KeyMode.HOLD, KeyMode.TOGGLE).name("Touche")
                .description("Touche a tenir ou a presser pour changer de perspective.")
                .onActivate(key -> activate()).onDeactivate(key -> deactivate()));
        name("Perspective rapide");
        description("Passe ta camera derriere ou face a toi tant que tu tiens la touche, puis revient.");
        category(HeliosCategory.VISUAL);
    }

    private void activate() {
        Minecraft minecraft = Minecraft.getInstance();
        previous = minecraft.options.getCameraType();
        minecraft.options.setCameraType(view.get().camera);
    }

    private void deactivate() {
        if (previous != null) {
            Minecraft.getInstance().options.setCameraType(previous);
            previous = null;
        }
    }
}
