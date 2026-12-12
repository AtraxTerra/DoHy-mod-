package fr.atraxterra.dohy.palamod.clicker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.atraxterra.dohy.DoHy;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * La galerie du clicker : les cartes a collectionner, leurs raretes, le prix d'une pochette.
 *
 * <p>Lue dans {@code config/dohy/galerie.json} du serveur, et relue des que le fichier
 * change : on ajoute des cartes sans redemarrer. Les images et les videos n'y sont pas, et
 * ne passent jamais par le serveur ni par le depot : elles sont dans le pack de la galerie,
 * sur le PC du joueur (dossier {@code dohy_galerie} du jeu), que {@code tools/galerie.py}
 * fabrique avec les lignes de ce fichier. Sans le fichier, le serveur en ecrit un sans carte.
 */
public final class GalleryConfig {

    /**
     * Une rarete.
     *
     * @param weight    son poids au tirage d'une pochette
     * @param duplicate les eclats que rend un doublon
     * @param craft     les eclats qu'il faut pour fabriquer une carte de cette rarete
     */
    public record Rarity(String id, String name, int color, int weight, int duplicate, int craft) {
    }

    /**
     * Une carte : une image, ou une video (et son son).
     *
     * @param rarity  l'indice de sa rarete
     * @param width   la largeur du fichier, en pixels : le cadrage de la visionneuse
     * @param seconds la duree d'une video
     */
    public record Card(String id, String title, int rarity, boolean video, int width, int height, float seconds,
                       boolean sound) {
    }

    /**
     * Toute la galerie.
     *
     * @param packSeconds     une pochette coute ce nombre de secondes de production...
     * @param packMinimum     ...et jamais moins que ce prix
     * @param firstMilestone  la premiere pochette offerte par les ClicCoins recoltes...
     * @param milestoneFactor ...puis a chaque fois ce multiple du palier precedent
     */
    public record Settings(List<Rarity> rarities, List<Card> cards, double packSeconds, double packMinimum,
                           double firstMilestone, double milestoneFactor) {

        public Card card(String id) {
            for (Card card : cards) {
                if (card.id().equals(id)) {
                    return card;
                }
            }
            return null;
        }
    }

    /** Un identifiant de carte : il nomme ses fichiers dans le pack. */
    private static final Pattern ID = Pattern.compile("[a-z0-9_]{1,40}");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static Settings settings;
    private static long stamp = Long.MIN_VALUE;

    private GalleryConfig() {
    }

    public static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("dohy").resolve("galerie.json");
    }

    /** La galerie a jour : relue si le fichier a change depuis la derniere lecture. */
    public static synchronized Settings get() {
        Path file = file();
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, GSON.toJson(defaults()) + "\n", StandardCharsets.UTF_8);
                DoHy.LOGGER.info("Galerie du clicker : {} ecrit, sans carte", file);
            }
            long now = Files.getLastModifiedTime(file).toMillis() * 31L + Files.size(file);
            if (settings == null || now != stamp) {
                settings = read(file);
                stamp = now;
                DoHy.LOGGER.info("Galerie du clicker : {} cartes, {} raretes", settings.cards().size(),
                        settings.rarities().size());
            }
        } catch (IOException | RuntimeException error) {
            DoHy.LOGGER.warn("Galerie du clicker : {} illisible ({})", file, error.toString());
            if (settings == null) {
                settings = parse(defaults());
            }
        }
        return settings;
    }

    private static Settings read(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return parse(JsonParser.parseReader(reader).getAsJsonObject());
        }
    }

    static Settings parse(JsonObject root) {
        List<Rarity> rarities = new ArrayList<>();
        for (JsonElement element : array(root, "rarities")) {
            JsonObject rarity = element.getAsJsonObject();
            String id = string(rarity, "id", "");
            if (id.isEmpty()) {
                continue;
            }
            rarities.add(new Rarity(id, string(rarity, "name", id), color(string(rarity, "color", "#A7ADB8")),
                    Math.max(0, integer(rarity, "weight", 1)), Math.max(0, integer(rarity, "duplicate", 1)),
                    Math.max(1, integer(rarity, "craft", 5))));
        }
        if (rarities.isEmpty()) {
            rarities.add(new Rarity("common", "Commune", 0xFFA7ADB8, 1, 1, 5));
        }
        List<Card> cards = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonElement element : array(root, "cards")) {
            JsonObject card = element.getAsJsonObject();
            String id = string(card, "id", "");
            if (!ID.matcher(id).matches() || !seen.add(id)) {
                DoHy.LOGGER.warn("Galerie du clicker : carte ignoree, identifiant invalide ou en double : {}", id);
                continue;
            }
            String rarityId = string(card, "rarity", rarities.getFirst().id());
            int rarity = -1;
            for (int index = 0; index < rarities.size(); index++) {
                if (rarities.get(index).id().equals(rarityId)) {
                    rarity = index;
                }
            }
            if (rarity < 0) {
                DoHy.LOGGER.warn("Galerie du clicker : carte {} ignoree, rarete inconnue {}", id, rarityId);
                continue;
            }
            boolean video = "video".equals(string(card, "kind", "image").toLowerCase(Locale.ROOT));
            cards.add(new Card(id, string(card, "title", id), rarity, video, Math.max(1, integer(card, "width", 1)),
                    Math.max(1, integer(card, "height", 1)), (float) number(card, "seconds", 0.0d),
                    video && bool(card, "sound", false)));
        }
        JsonObject pack = object(root, "pack");
        JsonObject milestones = object(root, "milestones");
        return new Settings(List.copyOf(rarities), List.copyOf(cards), Math.max(0.0d, number(pack, "seconds", 600.0d)),
                Math.max(1.0d, number(pack, "minimum", 5000.0d)), Math.max(1.0d, number(milestones, "first", 10000.0d)),
                Math.max(1.5d, number(milestones, "factor", 10.0d)));
    }

    /** Le fichier que le serveur ecrit s'il n'y en a pas : les raretes, le prix, aucune carte. */
    static JsonObject defaults() {
        JsonObject root = new JsonObject();
        root.addProperty("_comment", "La galerie du clicker. Les images et les videos ne sont pas ici : elles sont "
                + "dans le pack de la galerie, sur le PC du joueur (dossier dohy_galerie du jeu). Une carte : id "
                + "(a-z, 0-9, _ : il nomme ses fichiers dans le pack), title, rarity, kind (image ou video), width et "
                + "height (pixels du fichier), seconds et sound pour une video. tools/galerie.py ecrit ces lignes. "
                + "Le fichier est relu des qu'il change.");
        JsonObject pack = new JsonObject();
        pack.addProperty("_comment", "Une pochette coute 'seconds' secondes de production, et jamais moins que "
                + "'minimum' ClicCoins.");
        pack.addProperty("seconds", 600);
        pack.addProperty("minimum", 5000);
        root.add("pack", pack);
        JsonObject milestones = new JsonObject();
        milestones.addProperty("_comment", "Une pochette offerte quand les ClicCoins recoltes atteignent 'first', "
                + "puis a chaque multiple 'factor' du palier precedent. Et une a la premiere visite.");
        milestones.addProperty("first", 10000);
        milestones.addProperty("factor", 10);
        root.add("milestones", milestones);
        JsonArray rarities = new JsonArray();
        rarities.add(rarity("common", "Commune", "#A7ADB8", 60, 1, 5));
        rarities.add(rarity("rare", "Rare", "#4DA3F5", 27, 3, 15));
        rarities.add(rarity("epic", "Epique", "#B45CF2", 10, 8, 40));
        rarities.add(rarity("legendary", "Legendaire", "#FAC400", 3, 20, 100));
        root.add("rarities", rarities);
        root.add("cards", new JsonArray());
        return root;
    }

    private static JsonObject rarity(String id, String name, String color, int weight, int duplicate, int craft) {
        JsonObject rarity = new JsonObject();
        rarity.addProperty("id", id);
        rarity.addProperty("name", name);
        rarity.addProperty("color", color);
        rarity.addProperty("weight", weight);
        rarity.addProperty("duplicate", duplicate);
        rarity.addProperty("craft", craft);
        return rarity;
    }

    // -- Lecture ---------------------------------------------------------------

    private static JsonArray array(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonArray() ? object.getAsJsonArray(key) : new JsonArray();
    }

    private static JsonObject object(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonObject() ? object.getAsJsonObject(key) : new JsonObject();
    }

    private static String string(JsonObject object, String key, String fallback) {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : fallback;
    }

    private static int integer(JsonObject object, String key, int fallback) {
        return (int) Math.round(number(object, key, fallback));
    }

    private static double number(JsonObject object, String key, double fallback) {
        try {
            return object.has(key) ? object.get(key).getAsDouble() : fallback;
        } catch (RuntimeException notNumber) {
            return fallback;
        }
    }

    private static boolean bool(JsonObject object, String key, boolean fallback) {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsBoolean() : fallback;
    }

    /** « #4DA3F5 » en couleur opaque. */
    private static int color(String text) {
        try {
            return 0xFF000000 | Integer.parseInt(text.replace("#", ""), 16);
        } catch (NumberFormatException wrong) {
            return 0xFFA7ADB8;
        }
    }
}
