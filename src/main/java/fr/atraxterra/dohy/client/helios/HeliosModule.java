package fr.atraxterra.dohy.client.helios;

import fr.atraxterra.dohy.client.helios.hud.HudWidget;
import fr.atraxterra.dohy.client.helios.setting.KeySetting;
import fr.atraxterra.dohy.client.helios.setting.Setting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Un module de Helios ({@code AModule} du jar) : son nom et sa description dans le menu, sa
 * categorie, ses reglages, et le widget qu'il pose dans le HUD quand il en a un.
 *
 * <p>Un module <b>verrouille</b> reste toujours actif (l'apparence globale). Un module s'allume et
 * s'eteint dans le menu ou dans l'editeur (« Masquer ») ; ses reglages et sa place restent.
 */
public abstract class HeliosModule {

    private final String id;
    private final List<Setting<?, ?>> settings = new ArrayList<>();
    private String name = "";
    private String description = "";
    private HeliosCategory category = HeliosCategory.INFORMATION;
    private boolean defaultEnabled;
    private boolean locked;
    private boolean enabled;
    private HudWidget widget;
    /** Un ajout de DoHy : le menu le signale (Helios n'avait pas ce module). */
    private boolean addition;

    protected HeliosModule(String id) {
        this.id = id;
    }

    protected final HeliosModule name(String value) {
        this.name = value;
        return this;
    }

    protected final HeliosModule description(String value) {
        this.description = value;
        return this;
    }

    protected final HeliosModule category(HeliosCategory value) {
        this.category = value;
        return this;
    }

    protected final HeliosModule defaultEnabled(boolean value) {
        this.defaultEnabled = value;
        this.enabled = value;
        return this;
    }

    protected final HeliosModule locked(boolean value) {
        this.locked = value;
        return this;
    }

    protected final HeliosModule addition() {
        this.addition = true;
        return this;
    }

    protected final <S extends Setting<?, ?>> S setting(S setting) {
        settings.add(setting);
        return setting;
    }

    protected final <W extends HudWidget> W widget(W value) {
        this.widget = value;
        value.attach(this);
        return value;
    }

    /** Allume ou eteint le module (sans effet sur un module verrouille). */
    public final void setEnabled(boolean on) {
        if (locked || on == enabled) {
            return;
        }
        enabled = on;
        try {
            if (on) {
                onEnable();
            } else {
                for (Setting<?, ?> setting : settings) {
                    if (setting instanceof KeySetting key) {
                        key.release();
                    }
                }
                onDisable();
            }
        } finally {
            Helios.dirty();
        }
    }

    /** Lu au chargement : pas de rappel, le monde n'est peut-etre pas encore la. */
    final void restore(boolean on) {
        this.enabled = locked || on;
    }

    /** Remet les reglages, l'etat et la place a l'ecran par defaut (« Reinitialiser le module »). */
    public void reset() {
        for (Setting<?, ?> setting : settings) {
            setting.reset();
        }
        if (widget != null) {
            widget.resetLayout();
        }
        setEnabled(defaultEnabled);
        Helios.dirty();
    }

    public boolean active() {
        return locked || enabled;
    }

    protected void onEnable() {
    }

    protected void onDisable() {
    }

    /** A chaque tick du client, tant que le module est actif. */
    protected void onTick() {
    }

    /** Des donnees en plus des reglages (les cameras), pour le fichier ; {@code null} : rien. */
    protected com.google.gson.JsonElement saveData() {
        return null;
    }

    protected void loadData(com.google.gson.JsonElement element) {
    }

    final com.google.gson.JsonElement data() {
        return saveData();
    }

    final void data(com.google.gson.JsonElement element) {
        loadData(element);
    }

    public final String id() {
        return id;
    }

    public final String name() {
        return name;
    }

    public final String description() {
        return description;
    }

    public final HeliosCategory category() {
        return category;
    }

    public final boolean defaultEnabled() {
        return defaultEnabled;
    }

    public final boolean locked() {
        return locked;
    }

    public final boolean enabled() {
        return enabled;
    }

    public final boolean isAddition() {
        return addition;
    }

    public final HudWidget widget() {
        return widget;
    }

    /** Les reglages du module, puis ceux de l'apparence de son widget. */
    public List<Setting<?, ?>> settings() {
        if (widget == null) {
            return Collections.unmodifiableList(settings);
        }
        List<Setting<?, ?>> all = new ArrayList<>(settings);
        all.addAll(widget.settings());
        return all;
    }

    /** Les seuls reglages du module, sans ceux de l'apparence (pour le fichier). */
    final List<Setting<?, ?>> ownSettings() {
        return settings;
    }
}
