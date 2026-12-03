package fr.atraxterra.dohy.client.helios.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Locale;

/** Une couleur ARGB ({@code ColorSetting} du jar) ; sans transparence, l'alpha reste plein. */
public final class ColorSetting extends Setting<Integer, ColorSetting> {

    private boolean alpha = true;

    private ColorSetting(String id, int defaultValue) {
        super(id, defaultValue);
    }

    public static ColorSetting create(String id, int defaultValue) {
        return new ColorSetting(id, defaultValue);
    }

    public ColorSetting alpha(boolean value) {
        this.alpha = value;
        return this;
    }

    public boolean hasAlpha() {
        return alpha;
    }

    public int color() {
        return get();
    }

    @Override
    protected Integer sanitize(Integer next) {
        int value = next == null ? defaultValue() : next;
        return alpha ? value : value | 0xFF000000;
    }

    @Override
    public String format(Integer value) {
        int color = value;
        if (!alpha) {
            return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
        }
        return String.format(Locale.ROOT, "#%06X \u00B7 %d %%", color & 0xFFFFFF,
                Math.round(((color >>> 24) & 0xFF) / 2.55f));
    }

    @Override
    protected JsonElement encode(Integer value) {
        return new JsonPrimitive(String.format(Locale.ROOT, "#%08X", value));
    }

    @Override
    protected Integer decode(JsonElement element) {
        String text = element.getAsString().trim();
        if (text.startsWith("#")) {
            text = text.substring(1);
        }
        long parsed = Long.parseLong(text, 16);
        return text.length() <= 6 ? (int) (parsed | 0xFF000000L) : (int) parsed;
    }
}
