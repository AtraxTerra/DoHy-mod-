package fr.atraxterra.dohy.client.helios.hud;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import fr.atraxterra.dohy.client.helios.setting.ColorSetting;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import fr.atraxterra.dohy.client.helios.setting.Setting;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * L'apparence d'un widget ({@code HudAppearance} du jar) : echelle, police, alignement, couleurs du
 * texte et de l'accent, ombre, icone, fond, bordure et coins. Celle d'un widget suit l'apparence
 * globale reglage par reglage, tant qu'on ne la change pas.
 *
 * <p>Valeurs par defaut du jar : fond {@code #1E1D23} a 85 %, accent {@code #EF3926}, texte blanc,
 * police Minecraft, coins crantes, sans bordure, sans ombre.
 */
public final class HudAppearance {

    public static final String SECTION = "Apparence";

    private final NumberSetting scale = NumberSetting.create("scale", 1.0d).range(0.5d, 2.0d, 0.05d)
            .name("Echelle").section(SECTION);
    private final ChoiceSetting<HudStyles.Font> font = ChoiceSetting.create("font", HudStyles.Font.MINECRAFT)
            .name("Police").section(SECTION);
    private final ChoiceSetting<HudStyles.Align> align = ChoiceSetting.create("align", HudStyles.Align.LEFT)
            .name("Alignement").section(SECTION);
    private final ColorSetting textColor = ColorSetting.create("textColor", 0xFFFFFFFF).alpha(false)
            .name("Texte").section(SECTION);
    private final ColorSetting accentColor = ColorSetting.create("accentColor", 0xFFEF3926).alpha(false)
            .name("Accent").section(SECTION);
    private final BoolSetting shadow = BoolSetting.create("shadow", false).name("Ombre du texte").section(SECTION);
    private final BoolSetting icon = BoolSetting.create("icon", false).name("Icone").section(SECTION);
    private final ColorSetting background = ColorSetting.create("background", 0xD91E1D23).name("Fond")
            .section(SECTION);
    private final ChoiceSetting<HudStyles.Border> border = ChoiceSetting.create("border", HudStyles.Border.NONE)
            .name("Bordure").section(SECTION);
    private final ChoiceSetting<HudStyles.Corners> corners = ChoiceSetting.create("corners",
            HudStyles.Corners.NOTCHED).name("Coins").section(SECTION);
    private final Set<HudStyles.Part> parts = EnumSet.allOf(HudStyles.Part.class);

    private HudAppearance() {
    }

    /** L'apparence globale. */
    public static HudAppearance create() {
        return new HudAppearance();
    }

    /** L'apparence d'un widget, qui suit {@code global}. */
    public static HudAppearance inherit(HudAppearance global) {
        HudAppearance appearance = new HudAppearance();
        appearance.scale.inherit(global.scale);
        appearance.font.inherit(global.font);
        appearance.align.inherit(global.align);
        appearance.textColor.inherit(global.textColor);
        appearance.accentColor.inherit(global.accentColor);
        appearance.shadow.inherit(global.shadow);
        appearance.icon.inherit(global.icon);
        appearance.background.inherit(global.background);
        appearance.border.inherit(global.border);
        appearance.corners.inherit(global.corners);
        return appearance;
    }

    public HudAppearance exclude(HudStyles.Part... removed) {
        for (HudStyles.Part part : removed) {
            parts.remove(part);
        }
        return this;
    }

    public boolean has(HudStyles.Part part) {
        return parts.contains(part);
    }

    /** Les reglages proposes dans le menu, selon les morceaux que le widget a. */
    public List<Setting<?, ?>> settings() {
        List<Setting<?, ?>> list = new ArrayList<>();
        if (has(HudStyles.Part.SCALE)) {
            list.add(scale);
        }
        if (has(HudStyles.Part.TEXT)) {
            list.add(font);
        }
        if (has(HudStyles.Part.ALIGN)) {
            list.add(align);
        }
        if (has(HudStyles.Part.TEXT)) {
            list.add(textColor);
            list.add(shadow);
        }
        if (has(HudStyles.Part.ACCENT)) {
            list.add(accentColor);
        }
        if (has(HudStyles.Part.ICON)) {
            list.add(icon);
        }
        if (has(HudStyles.Part.BACKGROUND)) {
            list.add(background);
            list.add(border);
            list.add(corners);
        }
        return list;
    }

    /** Tous les reglages, pour le fichier et pour copier une apparence. */
    public List<Setting<?, ?>> all() {
        return List.of(scale, font, align, textColor, accentColor, shadow, icon, background, border, corners);
    }

    public JsonObject save() {
        JsonObject object = new JsonObject();
        for (Setting<?, ?> setting : all()) {
            JsonElement value = setting.save();
            if (value != null) {
                object.add(setting.id(), value);
            }
        }
        return object;
    }

    public void load(JsonObject object) {
        for (Setting<?, ?> setting : all()) {
            setting.load(object == null ? null : object.get(setting.id()));
        }
    }

    /** Copie les reglages changes de {@code source} (« Coller l'apparence »). */
    public void paste(JsonObject copied) {
        load(copied);
        fr.atraxterra.dohy.client.helios.Helios.dirty();
    }

    public void reset() {
        for (Setting<?, ?> setting : all()) {
            setting.reset();
        }
    }

    public boolean isDefault() {
        for (Setting<?, ?> setting : all()) {
            if (!setting.isDefault()) {
                return false;
            }
        }
        return true;
    }

    public float scaleValue() {
        return has(HudStyles.Part.SCALE) ? scale.floatValue() : 1.0f;
    }

    public NumberSetting scale() {
        return scale;
    }

    public HudStyles.Font fontValue() {
        return font.get();
    }

    public HudStyles.Align alignValue() {
        return has(HudStyles.Part.ALIGN) ? align.get() : HudStyles.Align.LEFT;
    }

    public int text(float alpha) {
        return multiply(textColor.color(), alpha);
    }

    public int accent(float alpha) {
        return multiply(accentColor.color(), alpha);
    }

    public int background(float alpha) {
        return multiply(background.color(), alpha);
    }

    public boolean shadowOn() {
        return shadow.on();
    }

    public boolean iconOn() {
        return has(HudStyles.Part.ICON) && icon.on();
    }

    public boolean hasBackground() {
        return has(HudStyles.Part.BACKGROUND) && (background.color() >>> 24) > 0;
    }

    public HudStyles.Border borderValue() {
        return has(HudStyles.Part.BACKGROUND) ? border.get() : HudStyles.Border.NONE;
    }

    public boolean notched() {
        return corners.is(HudStyles.Corners.NOTCHED);
    }

    public static int multiply(int color, float alpha) {
        if (alpha >= 1.0f) {
            return color;
        }
        int a = Math.round(((color >>> 24) & 0xFF) * Math.max(0.0f, alpha));
        return (a << 24) | (color & 0xFFFFFF);
    }
}
