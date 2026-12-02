package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.atlas.Waypoints;
import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HudAnchor;
import fr.atraxterra.dohy.client.helios.hud.HudAppearance;
import fr.atraxterra.dohy.client.helios.hud.HudPainter;
import fr.atraxterra.dohy.client.helios.hud.HudStyles;
import fr.atraxterra.dohy.client.helios.hud.HudWidget;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Boussole ({@code ModuleCompass} du jar) : une bande de 240 pixels en haut de l'ecran, les points
 * cardinaux tous les 45 degres, un trait tous les 15, le cap en chiffres au-dessus, et les points de
 * repere de l'atlas de DoHy sur la bande.
 */
public final class CompassModule extends HeliosModule {

    public static final CompassModule INSTANCE = new CompassModule();

    private final NumberSetting spacing;
    private final BoolSetting waypoints;

    private CompassModule() {
        super("compass");
        spacing = setting(NumberSetting.create("textMargin", 1.0d).range(0.5d, 2.0d, 0.1d).name("Ecart")
                .description("Espace entre les directions de la bande, 1 pour l'ecart d'origine."));
        waypoints = setting(BoolSetting.create("showWaypoint", true).name("Points de repere")
                .description("Montre tes points de repere sur la bande de la boussole."));
        name("Boussole");
        description("Affiche ta direction en haut de l'ecran avec tes points de repere sur la bande.");
        category(HeliosCategory.INFORMATION);
        widget(new Band()).anchor(HudAnchor.TOP);
    }

    private static String label(int degrees) {
        return switch (degrees) {
            case 0 -> "N";
            case 45 -> "NE";
            case 90 -> "E";
            case 135 -> "SE";
            case 180 -> "S";
            case 225 -> "SO";
            case 270 -> "O";
            case 315 -> "NO";
            default -> null;
        };
    }

    /** L'ecart d'un angle a un autre, de -180 a 180. */
    private static double wrap(double degrees) {
        return ((degrees + 540.0d) % 360.0d) - 180.0d;
    }

    final class Band extends HudWidget {

        Band() {
            exclude(HudStyles.Part.ALIGN, HudStyles.Part.ICON);
        }

        @Override
        public double contentWidth(boolean preview) {
            return 240.0d;
        }

        @Override
        public double contentHeight(boolean preview) {
            return 24.0d;
        }

        @Override
        protected void drawContent(HudPainter painter, float alpha, boolean preview) {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            double heading = player == null ? 0.0d : ((player.getYRot() + 180.0d) % 360.0d + 360.0d) % 360.0d;
            HudAppearance look = appearance();
            double perDegree = 1.5d * spacing.value();
            float center = 120.0f;
            int text = look.text(alpha);
            painter.small(Long.toString(Math.round(heading) % 360L), center, 1.0f,
                    HudAppearance.multiply(text, 0.7f), HudStyles.Align.CENTER);
            painter.notch(center - 0.5f, 8.0f, 1.0f, 3.0f, 0.0f, look.accent(alpha));
            for (int degrees = 0; degrees < 360; degrees += 15) {
                double dx = wrap(degrees - heading) * perDegree;
                float fade = (float) Math.max(0.0d, 1.0d - Math.abs(dx) / (center - 4.0d));
                if (fade <= 0.0f) {
                    continue;
                }
                String label = label(degrees);
                if (label == null) {
                    painter.notch((float) (center + dx - 0.5d), 15.0f, 1.0f, 3.0f, 0.0f,
                            HudAppearance.multiply(text, fade * 0.5f));
                } else {
                    painter.text(look.fontValue(), label, (float) (center + dx), 11.0f,
                            HudAppearance.multiply(text, fade), look.shadowOn(), HudStyles.Align.CENTER);
                }
            }
            if (!waypoints.on()) {
                return;
            }
            if (preview || player == null) {
                marker(painter, center - 9.0d * perDegree, 0xEF3926, alpha);
                marker(painter, center + 14.0d * perDegree, 0x5AC8FF, alpha);
                return;
            }
            String dimension = minecraft.level == null ? "" : minecraft.level.dimension().identifier().toString();
            for (Waypoints.Point point : Waypoints.visible()) {
                if (!dimension.equals(point.dimension())) {
                    continue;
                }
                double angle = Math.toDegrees(Math.atan2(player.getX() - (point.x() + 0.5d),
                        (point.z() + 0.5d) - player.getZ())) + 180.0d;
                double dx = wrap(angle - heading) * perDegree;
                if (Math.abs(dx) < center - 4.0d) {
                    float fade = (float) Math.max(0.0d, 1.0d - Math.abs(dx) / (center - 4.0d));
                    marker(painter, center + dx, point.color(), alpha * Math.max(0.35f, fade));
                }
            }
        }

        private void marker(HudPainter painter, double x, int color, float alpha) {
            painter.notch((float) (x - 1.5d), 20.0f, 3.0f, 3.0f, 0.5f,
                    HudAppearance.multiply(0xFF000000 | color, alpha));
        }
    }
}
