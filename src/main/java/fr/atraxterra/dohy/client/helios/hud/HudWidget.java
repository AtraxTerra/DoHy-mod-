package fr.atraxterra.dohy.client.helios.hud;

import com.google.gson.JsonObject;
import fr.atraxterra.dohy.client.helios.Helios;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.Setting;
import net.minecraft.util.Util;
import org.joml.Matrix3x2fStack;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Un widget du HUD ({@code AHudWidget} du jar) : sa place (ancre et decalage), son apparence, son
 * calque, son verrou. Tant qu'on ne l'a jamais pose, sa place est « en attente » : le HUD le range
 * de lui-meme a son ancre par defaut, sous ceux qui y sont deja ({@link HeliosHud}).
 *
 * <p>Le contenu se dessine a l'echelle 1 dans ses propres cotes ({@link #contentWidth}) ; le widget
 * applique son echelle. La largeur ne retrecit qu'apres une seconde (« largeur stable » du jar) :
 * un chiffre qui change ne fait pas danser le cadre.
 */
public abstract class HudWidget {

    private static final long SHRINK_DELAY = 1000L;

    private final HudAppearance appearance = HudAppearance.inherit(HeliosHud.global());
    private HeliosModule module;
    private HudAnchor defaultAnchor = HudAnchor.TOP_LEFT;
    private double defaultX = Double.NaN;
    private double defaultY = Double.NaN;
    private HudPlacement placement;
    private boolean locked;
    private int layer;
    private boolean framed = true;
    private BooleanSupplier visible = () -> true;
    private String hiddenReason = "";
    /** Les dernieres cotes posees a l'ecran, pour l'editeur. */
    private double left;
    private double top;
    private double width;
    private double height;
    private double stableWidth;
    private long shrinkAt;

    public final void attach(HeliosModule owner) {
        this.module = owner;
    }

    public HeliosModule module() {
        return module;
    }

    public HudWidget anchor(HudAnchor value) {
        this.defaultAnchor = value;
        return this;
    }

    /** Une place par defaut precise (sinon le widget se range a son ancre). */
    public HudWidget position(HudAnchor anchor, double x, double y) {
        this.defaultAnchor = anchor;
        this.defaultX = x;
        this.defaultY = y;
        return this;
    }

    public HudWidget visibleWhen(BooleanSupplier value) {
        this.visible = value;
        return this;
    }

    public HudWidget hiddenReason(String value) {
        this.hiddenReason = value;
        return this;
    }

    public HudWidget exclude(HudStyles.Part... parts) {
        appearance.exclude(parts);
        return this;
    }

    public HudWidget framed(boolean value) {
        this.framed = value;
        return this;
    }

    // -- Contenu --------------------------------------------------------------------------------

    /** La largeur du contenu a l'echelle 1, marges comprises ; {@code preview} : l'apercu. */
    public abstract double contentWidth(boolean preview);

    public abstract double contentHeight(boolean preview);

    /** Dessine le contenu, coin en (0, 0), a l'echelle 1. */
    protected abstract void drawContent(HudPainter painter, float alpha, boolean preview);

    /** Le widget a-t-il quelque chose a montrer en jeu ? */
    protected boolean hasContent() {
        return true;
    }

    /** Les reglages propres au widget (le nombre de lignes), avant ceux de l'apparence. */
    public List<Setting<?, ?>> ownSettings() {
        return List.of();
    }

    public List<Setting<?, ?>> settings() {
        List<Setting<?, ?>> own = ownSettings();
        if (own.isEmpty()) {
            return appearance.settings();
        }
        java.util.ArrayList<Setting<?, ?>> all = new java.util.ArrayList<>(own);
        all.addAll(appearance.settings());
        return all;
    }

    /** Montre en jeu : le module est actif, le widget a du contenu et rien ne le masque. */
    public boolean shownInGame() {
        return module != null && module.active() && visible.getAsBoolean() && hasContent();
    }

    public String hiddenReason() {
        return hiddenReason;
    }

    // -- Taille et place ------------------------------------------------------------------------

    public float scale() {
        return appearance.scaleValue();
    }

    /** La largeur a l'ecran ; {@code stable} : celle qui ne retrecit qu'apres une seconde. */
    public double screenWidth(boolean preview) {
        double raw = contentWidth(preview) * scale();
        if (preview) {
            return raw;
        }
        long now = Util.getMillis();
        if (raw >= stableWidth) {
            stableWidth = raw;
            shrinkAt = 0L;
        } else if (shrinkAt == 0L) {
            shrinkAt = now + SHRINK_DELAY;
        } else if (now >= shrinkAt) {
            stableWidth = raw;
            shrinkAt = 0L;
        }
        return stableWidth;
    }

    public double screenHeight(boolean preview) {
        return contentHeight(preview) * scale();
    }

    /** Dessine le widget, coin en ({@code x}, {@code y}) a l'ecran. */
    public final void draw(HudPainter painter, double x, double y, double drawWidth, double drawHeight, float alpha,
                           boolean preview) {
        this.left = x;
        this.top = y;
        this.width = drawWidth;
        this.height = drawHeight;
        float s = scale();
        Matrix3x2fStack pose = painter.pose();
        pose.pushMatrix();
        pose.translate((float) x, (float) y);
        pose.scale(s, s);
        float innerWidth = (float) (drawWidth / s);
        float innerHeight = (float) (drawHeight / s);
        HudPainter scaled = painter.scaled(s);
        scaled.bounds(innerWidth, innerHeight);
        if (framed) {
            scaled.panel(0.0f, 0.0f, innerWidth, innerHeight, appearance, alpha);
        }
        drawContent(scaled, alpha, preview);
        pose.popMatrix();
    }

    public double left() {
        return left;
    }

    public double top() {
        return top;
    }

    public double width() {
        return width;
    }

    public double height() {
        return height;
    }

    public boolean contains(double x, double y) {
        return x >= left && y >= top && x < left + width && y < top + height;
    }

    public HudAppearance appearance() {
        return appearance;
    }

    public HudAnchor defaultAnchor() {
        return defaultAnchor;
    }

    public boolean hasDefaultPosition() {
        return !Double.isNaN(defaultX);
    }

    public HudPlacement defaultPlacement() {
        return hasDefaultPosition() ? new HudPlacement(defaultAnchor, defaultX, defaultY) : null;
    }

    /** {@code null} : jamais pose, le HUD le range. */
    public HudPlacement placement() {
        return placement;
    }

    public void place(HudPlacement value) {
        this.placement = value;
        Helios.dirty();
    }

    public boolean locked() {
        return locked;
    }

    public void setLocked(boolean value) {
        this.locked = value;
        Helios.dirty();
    }

    public int layer() {
        return layer;
    }

    public void setLayer(int value) {
        this.layer = value;
        Helios.dirty();
    }

    /** Sa place et son echelle par defaut, son verrou leve (« Remettre par defaut »). */
    public void resetLayout() {
        this.placement = null;
        this.locked = false;
        appearance.scale().reset();
        Helios.dirty();
    }

    public JsonObject save() {
        JsonObject object = new JsonObject();
        if (placement != null) {
            object.add("placement", placement.save());
        }
        if (locked) {
            object.addProperty("locked", true);
        }
        object.addProperty("layer", layer);
        JsonObject look = appearance.save();
        if (!look.isEmpty()) {
            object.add("appearance", look);
        }
        for (Setting<?, ?> setting : ownSettings()) {
            com.google.gson.JsonElement value = setting.save();
            if (value != null) {
                object.add(setting.id(), value);
            }
        }
        return object;
    }

    public void load(JsonObject object) {
        if (object == null) {
            return;
        }
        placement = object.has("placement") && object.get("placement").isJsonObject()
                ? HudPlacement.load(object.getAsJsonObject("placement")) : null;
        locked = object.has("locked") && object.get("locked").getAsBoolean();
        layer = object.has("layer") ? object.get("layer").getAsInt() : layer;
        appearance.load(object.has("appearance") ? object.getAsJsonObject("appearance") : null);
        for (Setting<?, ?> setting : ownSettings()) {
            setting.load(object.get(setting.id()));
        }
    }
}
