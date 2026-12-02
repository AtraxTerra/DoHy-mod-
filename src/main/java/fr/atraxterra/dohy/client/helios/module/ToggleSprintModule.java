package fr.atraxterra.dohy.client.helios.module;

import com.mojang.blaze3d.platform.InputConstants;
import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.HeliosInput;
import fr.atraxterra.dohy.client.helios.hud.HudAnchor;
import fr.atraxterra.dohy.client.helios.hud.TextWidget;
import fr.atraxterra.dohy.client.helios.setting.KeyMode;
import fr.atraxterra.dohy.client.helios.setting.KeySetting;
import fr.atraxterra.dohy.client.helios.setting.TextSetting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Sprint automatique ({@code ModuleToggleSprint} du jar) : sans touche, le sprint reste actif tant
 * que le module est allume ; avec une touche, un appui l'allume et le suivant le coupe. Une touche
 * d'accroupissement bascule de meme. Un widget dit l'etat en cours.
 */
public final class ToggleSprintModule extends HeliosModule {

    public static final ToggleSprintModule INSTANCE = new ToggleSprintModule();
    private static final String DISPLAY = "Affichage";

    private final KeySetting sprintKey;
    private final KeySetting sneakKey;
    private final TextSetting sprintText;
    private final TextSetting sprintHeldText;
    private final TextSetting sneakText;
    private final TextSetting sneakHeldText;

    private ToggleSprintModule() {
        super("togglesprint");
        sprintKey = setting(KeySetting.none("toggleSprintKey").modes(KeyMode.TOGGLE).name("Touche sprint")
                .description("Sans touche, le sprint reste actif tant que le module est active."));
        sneakKey = setting(KeySetting.none("toggleSneakKey").modes(KeyMode.TOGGLE).name("Touche accroupi")
                .description("Sans touche, l'accroupissement automatique est desactive."));
        sprintText = setting(TextSetting.create("sprintText", "Sprint active").name("Texte bascule").section(DISPLAY)
                .description("Texte affiche quand le sprint est active par bascule."));
        sprintHeldText = setting(TextSetting.create("sprintHeldText", "Sprint maintenu").name("Texte touche")
                .section(DISPLAY).description("Texte affiche quand tu sprintes en tenant la touche."));
        sneakText = setting(TextSetting.create("sneakText", "Accroupi active").name("Texte accroupi")
                .section(DISPLAY).description("Texte affiche quand l'accroupissement est active par bascule."));
        sneakHeldText = setting(TextSetting.create("sneakHeldText", "Accroupi maintenu").name("Texte accroupi tenu")
                .section(DISPLAY).description("Texte affiche quand tu t'accroupis en tenant la touche."));
        name("Sprint automatique");
        description("Garde ton sprint actif sans tenir la touche et bascule l'accroupissement d'un appui.");
        category(HeliosCategory.MOVEMENT);
        widget(TextWidget.create(() -> {
            String shown = shownText();
            return shown == null ? "" : shown;
        }).preview(() -> sprintText.get()))
                .anchor(HudAnchor.BOTTOM_RIGHT)
                .visibleWhen(() -> {
                    String shown = shownText();
                    return shown != null && !shown.isEmpty();
                })
                .hiddenReason("Aucun sprint ni accroupissement en cours.");
    }

    private boolean sprintToggled() {
        return sprintKey.isNone() || sprintKey.isActive();
    }

    private boolean sneakToggled() {
        LocalPlayer player = Minecraft.getInstance().player;
        return !sneakKey.isNone() && sneakKey.isActive() && player != null && !player.isPassenger()
                && !player.getAbilities().flying;
    }

    private String shownText() {
        var options = Minecraft.getInstance().options;
        if (sneakToggled()) {
            return sneakText.get();
        }
        if (held(options.keyShift)) {
            return sneakHeldText.get();
        }
        if (sprintToggled()) {
            return sprintText.get();
        }
        if (held(options.keySprint)) {
            return sprintHeldText.get();
        }
        return null;
    }

    @Override
    protected void onTick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        var options = minecraft.options;
        boolean playing = minecraft.gui.screen() == null;
        apply(options.keySprint, playing && (sprintToggled() || held(options.keySprint)));
        apply(options.keyShift, playing && (sneakToggled() || held(options.keyShift)));
    }

    @Override
    protected void onDisable() {
        var options = Minecraft.getInstance().options;
        apply(options.keySprint, held(options.keySprint));
        apply(options.keyShift, held(options.keyShift));
    }

    /**
     * Met la touche du jeu dans l'etat voulu. Avec le reglage « bascule » du jeu, un appui inverse
     * l'etat au lieu de le poser : un second appui rattrape.
     */
    private static void apply(KeyMapping mapping, boolean down) {
        mapping.setDown(down);
        if (mapping.isDown() != down) {
            mapping.setDown(true);
        }
    }

    /** La touche du jeu est-elle physiquement enfoncee (clavier ou souris) ? */
    private static boolean held(KeyMapping mapping) {
        InputConstants.Key key = mapping.getKey();
        if (key.getType() == InputConstants.Type.MOUSE) {
            return HeliosInput.mouseDown(key.getValue());
        }
        return key.getValue() >= 0 && InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key.getValue());
    }
}
