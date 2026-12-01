package fr.atraxterra.dohy.client.atlas;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import fr.atraxterra.dohy.DoHy;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Les points de passage d'un monde, toutes dimensions, dans
 * {@code dohy_atlas/<monde>/points.json}. Le point de mort est un point comme
 * les autres, remplace a chaque mort.
 *
 * <p>S'y ajoutent, sans etre sauves ni modifiables, les reperes que le serveur
 * envoie : les destinations du jour des contrats d'exploration
 * ({@link fr.atraxterra.dohy.earth.explore.ExploreNet}).
 */
public final class Waypoints {

    /** Les couleurs proposees, dans l'ordre du bouton. */
    public static final int[] COLORS = {0xFFEF3826, 0xFFFFC400, 0xFF22E558, 0xFF30C5FF, 0xFF4F6FFF, 0xFFB65BD9,
            0xFFFF70C0, 0xFFFFFFFF};
    public static final String DEATH = "Mort";

    public record Point(String name, int x, int y, int z, int color, String dimension, boolean death) {
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<Point> POINTS = new ArrayList<>();
    /** Les reperes du serveur, remplaces a chaque envoi. */
    private static volatile List<Point> shared = List.of();
    private static Path file;

    private Waypoints() {
    }

    /** Les points du joueur, ceux qu'il a poses. */
    public static List<Point> all() {
        return List.copyOf(POINTS);
    }

    /** Ce que la carte et l'ecran dessinent : les points du joueur, puis les reperes du serveur. */
    public static List<Point> visible() {
        List<Point> shown = new ArrayList<>(POINTS);
        shown.addAll(shared);
        return shown;
    }

    /** Vrai pour un repere du serveur : il ne se modifie pas et se voit de loin. */
    public static boolean shared(Point point) {
        for (Point mark : shared) {
            if (mark == point) {
                return true;
            }
        }
        return false;
    }

    /** Les reperes recus du serveur, qui remplacent les precedents. */
    static void share(fr.atraxterra.dohy.earth.explore.ExploreNet.Marks marks) {
        List<Point> points = new ArrayList<>();
        for (fr.atraxterra.dohy.earth.explore.ExploreNet.Mark mark : marks.marks()) {
            points.add(new Point(mark.name(), mark.x(), mark.y(), mark.z(), mark.color(), mark.dimension(), false));
        }
        shared = List.copyOf(points);
    }

    static void open(Path folder) {
        POINTS.clear();
        file = folder.resolve("points.json");
        if (!Files.isRegularFile(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            List<Point> loaded = GSON.fromJson(reader, new TypeToken<List<Point>>() {
            }.getType());
            if (loaded != null) {
                for (Point point : loaded) {
                    if (point != null && point.name() != null && point.dimension() != null) {
                        POINTS.add(point);
                    }
                }
            }
        } catch (IOException | RuntimeException error) {
            DoHy.LOGGER.warn("Atlas : points de passage illisibles ({})", error.toString());
        }
    }

    static void close() {
        POINTS.clear();
        shared = List.of();
        file = null;
    }

    public static void add(Point point) {
        POINTS.add(point);
        save();
    }

    public static void replace(Point before, Point after) {
        int index = POINTS.indexOf(before);
        if (index >= 0) {
            POINTS.set(index, after);
        } else {
            POINTS.add(after);
        }
        save();
    }

    public static void remove(Point point) {
        POINTS.remove(point);
        save();
    }

    /** Le point de mort : un seul, remplace a chaque mort. */
    static void death(int x, int y, int z, String dimension) {
        POINTS.removeIf(Point::death);
        POINTS.add(new Point(DEATH, x, y, z, 0xFFEF3826, dimension, true));
        save();
    }

    private static void save() {
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                GSON.toJson(POINTS, writer);
            }
        } catch (IOException | RuntimeException error) {
            DoHy.LOGGER.warn("Atlas : points de passage non sauves ({})", error.toString());
        }
    }
}
