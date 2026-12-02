package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HudAnchor;
import fr.atraxterra.dohy.client.helios.hud.TextWidget;
import net.minecraft.client.Minecraft;

/** FPS ({@code ModuleFps} du jar) : les images par seconde que calcule le jeu. */
public final class FpsModule extends HeliosModule {

    public static final FpsModule INSTANCE = new FpsModule();

    private FpsModule() {
        super("fps");
        name("FPS");
        description("Affiche le nombre d'images par seconde que ton jeu calcule en ce moment.");
        category(HeliosCategory.INFORMATION);
        widget(TextWidget.create(() -> Minecraft.getInstance().getFps() + " FPS").preview(() -> "144 FPS"))
                .anchor(HudAnchor.TOP_LEFT);
    }
}
