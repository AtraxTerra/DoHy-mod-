package fr.atraxterra.dohy.client.helios.hud;

import com.google.gson.JsonObject;

/**
 * La place d'un widget ({@code HudPlacement} du jar) : son ancre et son decalage depuis elle, en
 * pixels d'interface. Le coin du widget est {@code bord + ancre * (ecran - widget) + decalage}.
 */
public record HudPlacement(HudAnchor anchor, double x, double y) {

    public double left(double areaLeft, double areaWidth, double width) {
        return areaLeft + anchor.x() * (areaWidth - width) + x;
    }

    public double top(double areaTop, double areaHeight, double height) {
        return areaTop + anchor.y() * (areaHeight - height) + y;
    }

    /** La place libre qui met le coin du widget en ({@code left}, {@code top}), ancree au plus proche. */
    public static HudPlacement free(double left, double top, double width, double height, double areaLeft,
                                    double areaTop, double areaWidth, double areaHeight) {
        HudAnchor anchor = HudAnchor.nearest(left - areaLeft + width / 2.0d, top - areaTop + height / 2.0d,
                areaWidth, areaHeight);
        double x = left - areaLeft - anchor.x() * (areaWidth - width);
        double y = top - areaTop - anchor.y() * (areaHeight - height);
        return new HudPlacement(anchor, Math.round(x), Math.round(y));
    }

    public JsonObject save() {
        JsonObject object = new JsonObject();
        object.addProperty("anchor", anchor.name());
        object.addProperty("x", x);
        object.addProperty("y", y);
        return object;
    }

    public static HudPlacement load(JsonObject object) {
        try {
            return new HudPlacement(HudAnchor.valueOf(object.get("anchor").getAsString()),
                    object.get("x").getAsDouble(), object.get("y").getAsDouble());
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
