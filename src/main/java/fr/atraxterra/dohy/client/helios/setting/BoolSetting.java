package fr.atraxterra.dohy.client.helios.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Un reglage oui ou non ({@code BooleanSetting} du jar). */
public final class BoolSetting extends Setting<Boolean, BoolSetting> {

    private BoolSetting(String id, boolean defaultValue) {
        super(id, defaultValue);
    }

    public static BoolSetting create(String id, boolean defaultValue) {
        return new BoolSetting(id, defaultValue);
    }

    public boolean on() {
        return Boolean.TRUE.equals(get());
    }

    public BoolSetting toggle() {
        return set(!on());
    }

    @Override
    public String format(Boolean value) {
        return Boolean.TRUE.equals(value) ? "Oui" : "Non";
    }

    @Override
    protected JsonElement encode(Boolean value) {
        return new JsonPrimitive(Boolean.TRUE.equals(value));
    }

    @Override
    protected Boolean decode(JsonElement element) {
        return element.getAsBoolean();
    }
}
