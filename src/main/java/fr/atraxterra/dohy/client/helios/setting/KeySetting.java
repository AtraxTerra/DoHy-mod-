package fr.atraxterra.dohy.client.helios.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.List;
import java.util.function.Consumer;

/**
 * Une touche d'un module ({@code KeyBindSetting} du jar) : une touche du clavier ou un bouton de
 * la souris, ou aucune, et sa facon d'agir : <b>maintenir</b> (active tant qu'elle est tenue),
 * <b>basculer</b> (un appui l'active, le suivant la coupe) ou <b>appuyer</b> (une action par appui).
 *
 * <p>Les touches des modules ne passent pas par les commandes du jeu : comme dans Helios, on les
 * regle dans le menu du module.
 */
public final class KeySetting extends Setting<InputConstants.Key, KeySetting> {

    private List<KeyMode> modes = List.of(KeyMode.PRESS);
    private KeyMode defaultMode = KeyMode.PRESS;
    private KeyMode mode = KeyMode.PRESS;
    private boolean active;
    private Consumer<KeySetting> onPress;
    private Consumer<KeySetting> onActivate;
    private Consumer<KeySetting> onDeactivate;

    private KeySetting(String id, InputConstants.Key defaultValue) {
        super(id, defaultValue);
    }

    public static KeySetting create(String id, InputConstants.Key defaultValue) {
        return new KeySetting(id, defaultValue);
    }

    public static KeySetting none(String id) {
        return new KeySetting(id, InputConstants.UNKNOWN);
    }

    public static InputConstants.Key key(int glfwKey) {
        return InputConstants.Type.KEYSYM.getOrCreate(glfwKey);
    }

    /** Les facons d'agir proposees ; la premiere est celle par defaut. */
    public KeySetting modes(KeyMode... allowed) {
        this.modes = List.of(allowed);
        this.defaultMode = allowed[0];
        this.mode = allowed[0];
        return this;
    }

    public KeySetting onPress(Consumer<KeySetting> value) {
        this.onPress = value;
        return this;
    }

    public KeySetting onActivate(Consumer<KeySetting> value) {
        this.onActivate = value;
        return this;
    }

    public KeySetting onDeactivate(Consumer<KeySetting> value) {
        this.onDeactivate = value;
        return this;
    }

    public boolean isNone() {
        InputConstants.Key key = get();
        return key == null || key.equals(InputConstants.UNKNOWN);
    }

    public boolean matches(InputConstants.Key key) {
        return !isNone() && get().equals(key);
    }

    /** La touche vient d'etre enfoncee (sans repetition). */
    public void press() {
        switch (mode) {
            case HOLD -> setActive(true);
            case TOGGLE -> setActive(!active);
            case PRESS -> {
                if (onPress != null) {
                    onPress.accept(this);
                }
            }
        }
    }

    /** La touche vient d'etre relachee. */
    public void unpress() {
        if (mode == KeyMode.HOLD) {
            setActive(false);
        }
    }

    /** Coupe l'etat actif (module eteint, monde quitte). */
    public void release() {
        setActive(false);
    }

    private void setActive(boolean on) {
        if (on == active) {
            return;
        }
        active = on;
        Consumer<KeySetting> callback = on ? onActivate : onDeactivate;
        if (callback != null) {
            callback.accept(this);
        }
    }

    public boolean isActive() {
        return active;
    }

    public KeyMode mode() {
        return mode;
    }

    public List<KeyMode> modeList() {
        return modes;
    }

    public void setMode(KeyMode value) {
        if (value != null && modes.contains(value) && value != mode) {
            release();
            this.mode = value;
            fire();
        }
    }

    public void cycleMode() {
        setMode(modes.get((modes.indexOf(mode) + 1) % modes.size()));
    }

    @Override
    public KeySetting reset() {
        release();
        this.mode = defaultMode;
        return super.reset();
    }

    @Override
    public boolean isDefault() {
        return super.isDefault() && mode == defaultMode;
    }

    @Override
    protected InputConstants.Key sanitize(InputConstants.Key next) {
        return next == null ? InputConstants.UNKNOWN : next;
    }

    @Override
    public String format(InputConstants.Key value) {
        if (value == null || value.equals(InputConstants.UNKNOWN)) {
            return "Aucune";
        }
        return value.getDisplayName().getString();
    }

    @Override
    protected JsonElement encode(InputConstants.Key value) {
        JsonObject object = new JsonObject();
        object.addProperty("key", value == null ? InputConstants.UNKNOWN.getName() : value.getName());
        object.addProperty("mode", mode.name());
        return object;
    }

    @Override
    protected InputConstants.Key decode(JsonElement element) {
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("mode")) {
                try {
                    KeyMode read = KeyMode.valueOf(object.get("mode").getAsString());
                    if (modes.contains(read)) {
                        this.mode = read;
                    }
                } catch (IllegalArgumentException ignored) {
                    this.mode = defaultMode;
                }
            }
            return object.has("key") ? InputConstants.getKey(object.get("key").getAsString()) : null;
        }
        return InputConstants.getKey(element.getAsString());
    }
}
