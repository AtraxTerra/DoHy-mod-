package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HudAnchor;
import fr.atraxterra.dohy.client.helios.hud.TextWidget;
import fr.atraxterra.dohy.client.helios.setting.Choice;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;

/** CPS ({@code ModuleCps} du jar) : les clics de la derniere seconde, gauche, droit ou les deux. */
public final class CpsModule extends HeliosModule {

    public static final CpsModule INSTANCE = new CpsModule();

    public enum Button implements Choice {
        LEFT("Gauche"),
        RIGHT("Droit"),
        BOTH("Gauche et droit");

        private final String label;

        Button(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    private final ChoiceSetting<Button> button;

    private CpsModule() {
        super("cps");
        button = setting(ChoiceSetting.create("showButton", Button.LEFT).name("Clics comptes")
                .description("Compte les clics gauches, droits ou les deux."));
        name("CPS");
        description("Affiche le nombre de clics que tu fais chaque seconde avec le bouton choisi.");
        category(HeliosCategory.COMBAT);
        widget(TextWidget.create(this::format)
                .preview(() -> button.is(Button.BOTH) ? "12 | 4 CPS" : "12 CPS"))
                .anchor(HudAnchor.TOP_LEFT);
    }

    private String format() {
        if (button.is(Button.BOTH)) {
            return ClickCounter.count(0) + " | " + ClickCounter.count(1) + " CPS";
        }
        return ClickCounter.count(button.is(Button.LEFT) ? 0 : 1) + " CPS";
    }

    @Override
    protected void onDisable() {
        ClickCounter.reset();
    }
}
