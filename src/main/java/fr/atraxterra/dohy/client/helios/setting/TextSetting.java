package fr.atraxterra.dohy.client.helios.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Un texte court ({@code TextSetting} du jar). */
public final class TextSetting extends Setting<String, TextSetting> {

    private int maxLength = 32;

    private TextSetting(String id, String defaultValue) {
        super(id, defaultValue);
    }

    public static TextSetting create(String id, String defaultValue) {
        return new TextSetting(id, defaultValue);
    }

    public TextSetting maxLength(int value) {
        this.maxLength = value;
        return this;
    }

    public int maxLength() {
        return maxLength;
    }

    @Override
    protected String sanitize(String next) {
        String value = next == null ? "" : next.replace('\n', ' ');
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }

    @Override
    public String format(String value) {
        return value == null || value.isEmpty() ? "(vide)" : value;
    }

    @Override
    protected JsonElement encode(String value) {
        return new JsonPrimitive(value);
    }

    @Override
    protected String decode(JsonElement element) {
        return element.getAsString();
    }
}
