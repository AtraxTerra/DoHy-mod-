package fr.atraxterra.dohy.client.rpg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.atraxterra.dohy.DoHy;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Une armure dessinee en Bedrock (celles de la V13, dans JobsReborn) montee sur le modele humanoide
 * vanilla, pour {@code IClientItemExtensions#getHumanoidArmorModel} : NeoForge recopie sur ses
 * parties la pose du joueur, comme pour l'armure antique.
 *
 * <p>Les os {@code head}, {@code body}, {@code right_arm}, {@code left_arm}, {@code right_leg} et
 * {@code left_leg} du fichier deviennent ceux du modele humanoide, a leurs pivots vanilla : les
 * boites, placees en absolu dans le fichier, ne bougent pas au repos et tournent avec le joueur. Les
 * pieds des bottes ({@code left_foot}, {@code right_foot}) suivent les jambes. Une piece ne garde que
 * ses os ({@code keep}, avec leurs enfants) ; les parties qu'elle ne couvre pas restent vides, le
 * chapeau sous la tete compris (26.2 les reclame toutes).
 */
public final class BedrockHumanoid {

    /** Les os du modele humanoide et leur pivot vanilla, en pixels Bedrock (y vers le haut, sol a 0). */
    private static final Map<String, float[]> PIVOTS = new LinkedHashMap<>();
    /** Les pieds des bottes et la jambe qu'ils suivent. */
    private static final Map<String, String> FEET = Map.of("left_foot", "left_leg", "right_foot", "right_leg");

    static {
        PIVOTS.put("head", new float[] {0.0f, 24.0f, 0.0f});
        PIVOTS.put("body", new float[] {0.0f, 24.0f, 0.0f});
        PIVOTS.put("right_arm", new float[] {-5.0f, 22.0f, 0.0f});
        PIVOTS.put("left_arm", new float[] {5.0f, 22.0f, 0.0f});
        PIVOTS.put("right_leg", new float[] {-1.9f, 12.0f, 0.0f});
        PIVOTS.put("left_leg", new float[] {1.9f, 12.0f, 0.0f});
    }

    private BedrockHumanoid() {
    }

    /** Une piece animee : sa racine, et l'animation cuite sur elle ({@code null} si absente). */
    public record Animated(ModelPart root, RpgModels.Clip clip) {
    }

    /**
     * La racine du modele d'une piece : les os {@code keep} et leurs enfants, sauf ceux de {@code hide}
     * (et les leurs). Nul (et note) si le fichier manque ou ne se lit pas.
     */
    public static ModelPart build(Identifier geometry, Set<String> keep, Set<String> hide) {
        RpgGeometry.Built built = built(geometry, keep, hide);
        return built == null ? null : built.root();
    }

    /**
     * Comme {@link #build}, avec l'animation {@code name} du fichier converti {@code animations}, cuite
     * sur la piece (les os qu'elle n'a pas sont ignores). Nul si la piece ne se lit pas.
     */
    public static Animated buildAnimated(Identifier geometry, Set<String> keep, Set<String> hide,
                                         Identifier animations, String name) {
        RpgGeometry.Built built = built(geometry, keep, hide);
        if (built == null) {
            return null;
        }
        RpgModels.Clip clip = null;
        try {
            JsonObject file = RpgModels.read(animations);
            if (file != null) {
                clip = RpgModels.bake(file, name, built, true);
            }
        } catch (Exception error) {
            DoHy.LOGGER.error("Animation d'armure illisible : {}", animations, error);
        }
        return new Animated(built.root(), clip);
    }

    private static RpgGeometry.Built built(Identifier geometry, Set<String> keep, Set<String> hide) {
        try {
            JsonObject file = RpgModels.read(geometry);
            if (file == null) {
                DoHy.LOGGER.warn("Armure Bedrock absente : {}", geometry);
                return null;
            }
            JsonObject source = GsonHelper.getAsJsonArray(file, "minecraft:geometry").get(0).getAsJsonObject();
            Map<String, JsonObject> bones = new LinkedHashMap<>();
            Map<String, String> parents = new HashMap<>();
            for (JsonElement element : GsonHelper.getAsJsonArray(source, "bones", new JsonArray())) {
                JsonObject bone = element.getAsJsonObject();
                String name = GsonHelper.getAsString(bone, "name");
                bones.put(name, bone);
                parents.put(name, FEET.containsKey(name) ? FEET.get(name)
                        : PIVOTS.containsKey(name) ? "" : GsonHelper.getAsString(bone, "parent", ""));
            }
            JsonArray out = new JsonArray();
            for (Map.Entry<String, float[]> humanoid : PIVOTS.entrySet()) {
                String name = humanoid.getKey();
                JsonObject bone = new JsonObject();
                bone.addProperty("name", name);
                bone.add("pivot", vector(humanoid.getValue()));
                JsonObject original = bones.get(name);
                if (original != null && kept(name, parents, keep, hide) && original.has("cubes")) {
                    bone.add("cubes", original.get("cubes"));
                }
                out.add(bone);
            }
            JsonObject hat = new JsonObject();
            hat.addProperty("name", "hat");
            hat.addProperty("parent", "head");
            hat.add("pivot", vector(PIVOTS.get("head")));
            out.add(hat);
            for (Map.Entry<String, JsonObject> entry : bones.entrySet()) {
                String name = entry.getKey();
                if (PIVOTS.containsKey(name) || !kept(name, parents, keep, hide)) {
                    continue;
                }
                JsonObject bone = entry.getValue().deepCopy();
                bone.addProperty("parent", parents.get(name));
                if (FEET.containsKey(name)) {
                    bone.add("pivot", vector(PIVOTS.get(FEET.get(name))));
                    bone.remove("rotation");
                }
                out.add(bone);
            }
            JsonObject model = new JsonObject();
            model.add("description", GsonHelper.getAsJsonObject(source, "description", new JsonObject()));
            model.add("bones", out);
            JsonArray list = new JsonArray();
            list.add(model);
            JsonObject wrapped = new JsonObject();
            wrapped.add("minecraft:geometry", list);
            return RpgGeometry.build(wrapped, Set.of());
        } catch (Exception error) {
            DoHy.LOGGER.error("Armure Bedrock illisible : {}", geometry, error);
            return null;
        }
    }

    /** Un os est garde si lui ou l'un de ses parents est dans {@code keep}, et aucun dans {@code hide}. */
    private static boolean kept(String name, Map<String, String> parents, Set<String> keep, Set<String> hide) {
        boolean kept = false;
        String current = name;
        for (int depth = 0; current != null && !current.isEmpty() && depth <= parents.size(); depth++) {
            if (hide.contains(current)) {
                return false;
            }
            kept |= keep.contains(current);
            current = parents.get(current);
        }
        return kept;
    }

    private static JsonArray vector(float[] values) {
        JsonArray array = new JsonArray();
        for (float value : values) {
            array.add(value);
        }
        return array;
    }
}
