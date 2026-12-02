package fr.atraxterra.dohy.client.helios.setting;

import com.google.gson.JsonElement;
import fr.atraxterra.dohy.client.helios.Helios;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Un reglage d'un module de Helios ({@code ASetting} du jar) : son identifiant (la cle dans le
 * fichier), sa valeur par defaut, son nom, sa section et sa description dans le menu.
 *
 * <p>Un reglage peut <b>suivre</b> un autre ({@link #inherit}) : c'est l'apparence d'un widget,
 * qui suit l'apparence globale tant qu'on ne l'a pas changee (« Comme le reglage global »).
 *
 * @param <T> le type de la valeur
 * @param <S> le type du reglage lui-meme, pour enchainer les appels
 */
public abstract class Setting<T, S extends Setting<T, S>> {

    /** La section par defaut, quand un module n'en donne pas. */
    public static final String GENERAL = "General";

    private final String id;
    private final T defaultValue;
    private T value;
    private String name = "";
    private String section = GENERAL;
    private String description = "";
    private BooleanSupplier visible = () -> true;
    private S parent;
    private boolean inherited;
    private Consumer<T> listener;

    protected Setting(String id, T defaultValue) {
        this.id = id;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    @SuppressWarnings("unchecked")
    protected final S self() {
        return (S) this;
    }

    public final S name(String value) {
        this.name = value;
        return self();
    }

    public final S section(String value) {
        this.section = value;
        return self();
    }

    public final S description(String value) {
        this.description = value;
        return self();
    }

    public final S visibleWhen(BooleanSupplier value) {
        this.visible = value;
        return self();
    }

    /** Le reglage suit {@code source} tant qu'on ne lui donne pas de valeur. */
    public final S inherit(S source) {
        this.parent = source;
        this.inherited = true;
        return self();
    }

    public final S onChange(Consumer<T> value) {
        this.listener = value;
        return self();
    }

    /** Change la valeur (bornee) ; un reglage qui suivait un autre cesse de le suivre. */
    public final S set(T next) {
        T clean = sanitize(next);
        boolean changed = inherited || !Objects.equals(clean, value);
        this.value = clean;
        this.inherited = false;
        if (changed) {
            fire();
        }
        return self();
    }

    /** Revient a la valeur par defaut, ou recommence a suivre le reglage global. */
    public S reset() {
        boolean changed = parent != null ? !inherited : !Objects.equals(value, defaultValue);
        this.value = defaultValue;
        this.inherited = parent != null;
        if (changed) {
            fire();
        }
        return self();
    }

    protected final void fire() {
        if (listener != null) {
            listener.accept(get());
        }
        Helios.dirty();
    }

    public T get() {
        return inherited && parent != null ? parent.get() : value;
    }

    public boolean isDefault() {
        return parent != null ? inherited : Objects.equals(value, defaultValue);
    }

    public final boolean isInherited() {
        return parent != null && inherited;
    }

    public final boolean isVisible() {
        return visible.getAsBoolean();
    }

    /** Ce que montre le menu : la valeur, ou « Comme le reglage global ». */
    public final String label() {
        return isInherited() ? "Comme le reglage global" : format(get());
    }

    public final String defaultLabel() {
        return format(defaultValue);
    }

    /** {@code null} quand le reglage est a sa valeur par defaut ou suit le global : rien a ecrire. */
    public final JsonElement save() {
        if (isDefault()) {
            return null;
        }
        return encode(value);
    }

    public final void load(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            value = defaultValue;
            inherited = parent != null;
            return;
        }
        try {
            T read = decode(element);
            if (read != null) {
                value = sanitize(read);
                inherited = false;
            }
        } catch (RuntimeException ignored) {
            value = defaultValue;
            inherited = parent != null;
        }
    }

    protected T sanitize(T next) {
        return next == null ? defaultValue : next;
    }

    public abstract String format(T value);

    protected abstract JsonElement encode(T value);

    protected abstract T decode(JsonElement element);

    public final String id() {
        return id;
    }

    public final T defaultValue() {
        return defaultValue;
    }

    public final String name() {
        return name;
    }

    public final String section() {
        return section;
    }

    public final String description() {
        return description;
    }
}
