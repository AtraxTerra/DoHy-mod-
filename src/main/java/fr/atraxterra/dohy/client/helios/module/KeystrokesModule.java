package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HeliosHud;
import fr.atraxterra.dohy.client.helios.hud.HudAnchor;
import fr.atraxterra.dohy.client.helios.hud.HudAppearance;
import fr.atraxterra.dohy.client.helios.hud.HudPainter;
import fr.atraxterra.dohy.client.helios.hud.HudStyles;
import fr.atraxterra.dohy.client.helios.hud.HudWidget;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

/**
 * Touches ({@code ModuleKeystrokes} du jar) : les touches de deplacement, les deux clics avec leurs
 * CPS et la barre d'espace, qui s'allument quand on les enfonce (en 120 ms).
 */
public final class KeystrokesModule extends HeliosModule {

    public static final KeystrokesModule INSTANCE = new KeystrokesModule();

    private KeystrokesModule() {
        super("keystrokes");
        name("Touches");
        description("Affiche tes touches de deplacement et tes clics enfonces en temps reel.");
        category(HeliosCategory.COMBAT);
        widget(new Keystrokes()).position(HudAnchor.BOTTOM_LEFT, 4.0d, -130.0d);
    }

    @Override
    protected void onDisable() {
        ClickCounter.reset();
    }

    /** Le widget : 70 x 86 pixels (140 x 172 unites du jar). */
    static final class Keystrokes extends HudWidget {

        private final float[] press = new float[7];

        Keystrokes() {
            exclude(HudStyles.Part.ALIGN, HudStyles.Part.ICON);
            framed(false);
        }

        @Override
        public double contentWidth(boolean preview) {
            return 70.0d;
        }

        @Override
        public double contentHeight(boolean preview) {
            return 86.0d;
        }

        @Override
        protected void drawContent(HudPainter painter, float alpha, boolean preview) {
            Options options = Minecraft.getInstance().options;
            float step = Math.min(1.0f, HeliosHud.frameMillis() / 120.0f);
            key(painter, 0, 24, 0, 22, 22, options.keyUp, null, step, alpha);
            key(painter, 1, 0, 24, 22, 22, options.keyLeft, null, step, alpha);
            key(painter, 2, 24, 24, 22, 22, options.keyDown, null, step, alpha);
            key(painter, 3, 48, 24, 22, 22, options.keyRight, null, step, alpha);
            key(painter, 4, 0, 48, 34, 24, options.keyAttack, (preview ? 12 : ClickCounter.count(0)) + " CPS", step,
                    alpha);
            key(painter, 5, 36, 48, 34, 24, options.keyUse, (preview ? 4 : ClickCounter.count(1)) + " CPS", step,
                    alpha);
            key(painter, 6, 0, 74, 70, 12, options.keyJump, null, step, alpha);
        }

        private void key(HudPainter painter, int index, float x, float y, float width, float height, KeyMapping key,
                         String detail, float step, float alpha) {
            boolean down = key.isDown();
            press[index] = down ? Math.min(1.0f, press[index] + step) : Math.max(0.0f, press[index] - step);
            float t = press[index];
            HudAppearance look = appearance();
            int background = look.background(alpha);
            int text = look.text(alpha);
            int face = mix(background, text, t);
            int ink = mix(text, background | 0xFF000000, t);
            painter.notch(x, y, width, height, look.notched() ? 1.5f : 0.0f, face);
            if (index == 6) {
                // la barre d'espace : un trait au tiers
                painter.notch(x + width / 3.0f, y + 5.0f, width / 3.0f, 2.0f, 0.0f, ink);
                return;
            }
            if (detail == null) {
                String label = key.getTranslatedKeyMessage().getString();
                label = painter.ellipsis(look.fontValue(), label, width - 4.0f);
                painter.text(look.fontValue(), label, x + width / 2.0f, y + (height - 10.0f) / 2.0f, ink,
                        look.shadowOn(), HudStyles.Align.CENTER);
                return;
            }
            // une souris : le cadre, la molette et le bouton enfonce
            float mx = x + width / 2.0f - 4.0f;
            float my = y + 3.0f;
            painter.frame(mx, my, 8.0f, 10.0f, 2.0f, 1.0f, ink);
            painter.notch(mx + 1.0f, my + 4.0f, 6.0f, 1.0f, 0.0f, ink);
            painter.notch(index == 4 ? mx + 1.0f : mx + 4.0f, my + 1.0f, 3.0f, 3.0f, 0.0f, ink);
            painter.small(detail, x + width / 2.0f, y + 15.0f, HudAppearance.multiply(ink, 0.7f),
                    HudStyles.Align.CENTER);
        }

        private static int mix(int from, int to, float t) {
            if (t <= 0.0f) {
                return from;
            }
            int a = Math.round(((from >>> 24) & 0xFF) + ((((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t));
            int r = Math.round(((from >> 16) & 0xFF) + ((((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t));
            int g = Math.round(((from >> 8) & 0xFF) + ((((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t));
            int b = Math.round((from & 0xFF) + (((to & 0xFF) - (from & 0xFF)) * t));
            return (a << 24) | (r << 16) | (g << 8) | b;
        }
    }
}
