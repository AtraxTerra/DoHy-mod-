package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.Choice;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import net.minecraft.client.Minecraft;

/**
 * Balancement ({@code ModuleViewBobbing} du jar) : complet, minimal (la main balance, la camera
 * reste stable : {@code GameRendererMixin}) ou coupe. Le reglage du jeu suit le module et revient a
 * sa valeur quand on l'eteint.
 */
public final class ViewBobbingModule extends HeliosModule {

    public static final ViewBobbingModule INSTANCE = new ViewBobbingModule();

    public enum Mode implements Choice {
        OFF("Desactive"),
        MINIMAL("Minimal"),
        FULL("Complet");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    private final ChoiceSetting<Mode> mode;
    private Boolean vanilla;

    private ViewBobbingModule() {
        super("viewbobbing");
        mode = setting(ChoiceSetting.create("viewBobbingMode", Mode.FULL).name("Balancement")
                .description("Minimal : seule la main balance, la camera reste stable."));
        name("Balancement");
        description("Regle le balancement de ta camera et de ta main quand tu marches dans le monde.");
        category(HeliosCategory.VISUAL);
    }

    @Override
    protected void onTick() {
        var option = Minecraft.getInstance().options.bobView();
        boolean wanted = !mode.is(Mode.OFF);
        if (vanilla == null) {
            vanilla = option.get();
        }
        if (option.get() != wanted) {
            option.set(wanted);
        }
    }

    @Override
    protected void onDisable() {
        if (vanilla != null) {
            Minecraft.getInstance().options.bobView().set(vanilla);
            vanilla = null;
        }
    }

    /** La camera ne balance pas (mode minimal) ; la main, si. */
    public static boolean stillCamera() {
        return INSTANCE.active() && INSTANCE.mode.is(Mode.MINIMAL);
    }
}
