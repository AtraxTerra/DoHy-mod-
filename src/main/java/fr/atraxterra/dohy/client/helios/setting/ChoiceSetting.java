package fr.atraxterra.dohy.client.helios.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Arrays;
import java.util.List;

/** Un reglage a choix parmi les valeurs d'une enumeration ({@code ChoiceSetting} du jar). */
public final class ChoiceSetting<E extends Enum<E> & Choice> extends Setting<E, ChoiceSetting<E>> {

    private final Class<E> type;
    private List<E> values;

    private ChoiceSetting(String id, E defaultValue) {
        super(id, defaultValue);
        this.type = defaultValue.getDeclaringClass();
        this.values = Arrays.asList(type.getEnumConstants());
    }

    public static <E extends Enum<E> & Choice> ChoiceSetting<E> create(String id, E defaultValue) {
        return new ChoiceSetting<>(id, defaultValue);
    }

    /** Ne propose que ces valeurs. */
    @SafeVarargs
    public final ChoiceSetting<E> values(E... allowed) {
        this.values = List.of(allowed);
        return this;
    }

    public List<E> options() {
        return values;
    }

    public int index() {
        return Math.max(0, values.indexOf(get()));
    }

    public ChoiceSetting<E> next() {
        return set(values.get((index() + 1) % values.size()));
    }

    public ChoiceSetting<E> previous() {
        return set(values.get((index() - 1 + values.size()) % values.size()));
    }

    public boolean is(E value) {
        return get() == value;
    }

    @Override
    protected E sanitize(E next) {
        return next == null || !values.contains(next) ? defaultValue() : next;
    }

    @Override
    public String format(E value) {
        return value == null ? "" : value.label();
    }

    @Override
    protected JsonElement encode(E value) {
        return new JsonPrimitive(value.name());
    }

    @Override
    protected E decode(JsonElement element) {
        return Enum.valueOf(type, element.getAsString());
    }
}
