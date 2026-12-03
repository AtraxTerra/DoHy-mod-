package fr.atraxterra.dohy.client.helios.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Locale;

/** Un reglage chiffre, borne et au pas ({@code NumberSetting} du jar). */
public final class NumberSetting extends Setting<Double, NumberSetting> {

    private double min = 0.0d;
    private double max = 1.0d;
    private double step = 0.05d;
    private String suffix = "";

    private NumberSetting(String id, double defaultValue) {
        super(id, defaultValue);
    }

    public static NumberSetting create(String id, double defaultValue) {
        return new NumberSetting(id, defaultValue);
    }

    public NumberSetting range(double minimum, double maximum, double stride) {
        this.min = minimum;
        this.max = maximum;
        this.step = stride;
        return this;
    }

    public NumberSetting suffix(String value) {
        this.suffix = value;
        return this;
    }

    public double value() {
        return get();
    }

    public int intValue() {
        return (int) Math.round(get());
    }

    public float floatValue() {
        return get().floatValue();
    }

    /** La place de la valeur entre le minimum et le maximum, de 0 a 1 (le curseur). */
    public double ratio() {
        return max <= min ? 0.0d : (get() - min) / (max - min);
    }

    /** La valeur a cette place du curseur, au pas. */
    public NumberSetting ratio(double ratio) {
        return set(min + Math.max(0.0d, Math.min(1.0d, ratio)) * (max - min));
    }

    @Override
    protected Double sanitize(Double next) {
        double value = next == null || next.isNaN() ? defaultValue() : next;
        if (step > 0.0d) {
            value = min + Math.round((value - min) / step) * step;
        }
        value = Math.max(min, Math.min(max, value));
        // pas de 0,30000000000000004 dans le fichier
        return Math.round(value * 10000.0d) / 10000.0d;
    }

    @Override
    public String format(Double value) {
        String text;
        if (step >= 1.0d) {
            text = Long.toString(Math.round(value));
        } else if (step >= 0.1d - 1.0e-9d) {
            text = String.format(Locale.FRANCE, "%.1f", value);
        } else {
            text = String.format(Locale.FRANCE, "%.2f", value);
        }
        return text + suffix;
    }

    @Override
    protected JsonElement encode(Double value) {
        return new JsonPrimitive(value);
    }

    @Override
    protected Double decode(JsonElement element) {
        return element.getAsDouble();
    }

    public double min() {
        return min;
    }

    public double max() {
        return max;
    }

    public double step() {
        return step;
    }

    public String suffix() {
        return suffix;
    }
}
