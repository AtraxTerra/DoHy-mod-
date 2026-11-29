package fr.atraxterra.dohy.earth.explore;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.earth.EarthData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Les contrats d'exploration ({@code data/exploration.json}, genere par
 * {@code tools/exploration_places.py}) : les reglages, et les lieux de la Terre en latitude et en
 * longitude — des villes de Natural Earth et des sites choisis a la main.
 *
 * <p>Un lieu n'a de sens que sur une carte calee sur le globe : au demarrage du monde, chacun est
 * pose sur la carte de ce monde ({@link EarthData}). Un lieu qui tombe en mer (une ville de la
 * cote, que la grille des pays met dans ses eaux) glisse sur la case de terre la plus proche, a
 * trois cases au plus ; au-dela (une ile que la carte ne dessine pas), il est ecarte.
 */
public final class ExploreConfig {

    private static final Identifier LOCATION = Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "exploration.json");
    /** Jusqu'ou, en cases de la grille, un lieu tombe en mer cherche sa terre. */
    private static final int SHORE = 3;

    /** « #22E558 » : une couleur opaque. */
    static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(raw -> {
        String hex = raw.startsWith("#") ? raw.substring(1) : raw;
        try {
            return DataResult.success(0xFF000000 | Integer.parseInt(hex, 16));
        } catch (NumberFormatException error) {
            return DataResult.error(() -> "couleur illisible : " + raw);
        }
    }, color -> String.format("#%06X", color & 0xFFFFFF));

    /**
     * Un eloignement : la distance d'une destination, en blocs depuis le joueur au moment du tirage.
     *
     * @param globalXp l'XP de niveau global que rapporte une destination de cet eloignement
     */
    public record Band(String id, String label, int min, int max, long globalXp, int color) {
        static final Codec<Band> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Band::id),
                Codec.STRING.fieldOf("label").forGetter(Band::label),
                Codec.INT.fieldOf("min").forGetter(Band::min),
                Codec.INT.fieldOf("max").forGetter(Band::max),
                Codec.LONG.optionalFieldOf("global_xp", 0L).forGetter(Band::globalXp),
                COLOR.optionalFieldOf("color", 0xFF2BC4C4).forGetter(Band::color)
        ).apply(instance, Band::new));

        boolean contains(double distance) {
            return distance >= min && distance <= max;
        }
    }

    /** Un palier du carnet : tant de lieux visites, tant d'argent, une fois. */
    public record Milestone(int places, long money) {
        static final Codec<Milestone> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("places").forGetter(Milestone::places),
                Codec.LONG.fieldOf("money").forGetter(Milestone::money)
        ).apply(instance, Milestone::new));
    }

    /**
     * Un lieu de la Terre.
     *
     * @param country le pays de Natural Earth (code a trois lettres) ; le jeu montre celui de la grille
     * @param kind    {@code capital}, {@code city} ou {@code site}
     */
    public record Place(String id, String name, String country, double lat, double lon, String kind) {
        static final Codec<Place> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Place::id),
                Codec.STRING.fieldOf("name").forGetter(Place::name),
                Codec.STRING.optionalFieldOf("country", "").forGetter(Place::country),
                Codec.doubleRange(-90.0d, 90.0d).fieldOf("lat").forGetter(Place::lat),
                Codec.doubleRange(-180.0d, 180.0d).fieldOf("lon").forGetter(Place::lon),
                Codec.STRING.optionalFieldOf("kind", "city").forGetter(Place::kind)
        ).apply(instance, Place::new));

        public boolean site() {
            return "site".equals(kind);
        }
    }

    /**
     * Les reglages.
     *
     * @param radius     a combien de blocs d'un lieu on y est (destination atteinte, lieu au carnet)
     * @param perBlock   l'argent d'une destination par bloc d'eloignement, avant les bonus
     * @param minimum    l'argent d'une destination, au moins
     * @param firstVisit le bonus d'une destination jamais visitee : 0,5 = +50 %
     */
    public record Config(int daily, int radius, double perBlock, long minimum, double firstVisit, List<Band> bands,
                         List<Milestone> milestones, List<Place> places) {
        static final Codec<Config> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, 9).optionalFieldOf("daily", 3).forGetter(Config::daily),
                Codec.intRange(4, 512).optionalFieldOf("radius", 48).forGetter(Config::radius),
                Codec.DOUBLE.optionalFieldOf("per_block", 2.5d).forGetter(Config::perBlock),
                Codec.LONG.optionalFieldOf("minimum", 1500L).forGetter(Config::minimum),
                Codec.DOUBLE.optionalFieldOf("first_visit", 0.5d).forGetter(Config::firstVisit),
                Band.CODEC.listOf().fieldOf("bands").forGetter(Config::bands),
                Milestone.CODEC.listOf().optionalFieldOf("milestones", List.of()).forGetter(Config::milestones),
                Place.CODEC.listOf().fieldOf("places").forGetter(Config::places)
        ).apply(instance, Config::new));
        static final Config EMPTY = new Config(0, 48, 2.5d, 1500L, 0.5d, List.of(), List.of(), List.of());
    }

    /** Un lieu pose sur la carte de ce monde. */
    public record Placed(Place place, int x, int z) {
        public double distance(double fromX, double fromZ) {
            double dx = x + 0.5d - fromX;
            double dz = z + 0.5d - fromZ;
            return Math.sqrt(dx * dx + dz * dz);
        }
    }

    private record Loaded(Config config, List<Placed> placed, Map<String, Placed> byId) {
        static final Loaded EMPTY = new Loaded(Config.EMPTY, List.of(), Map.of());
    }

    private static volatile Loaded loaded = Loaded.EMPTY;

    private ExploreConfig() {
    }

    public static Config config() {
        return loaded.config();
    }

    /** Les lieux de cette carte ; aucun sans carte de la Terre. */
    public static List<Placed> placed() {
        return loaded.placed();
    }

    public static Placed placed(String id) {
        return loaded.byId().get(id);
    }

    /** L'eloignement de cet identifiant, ou {@code null}. */
    public static Band band(String id) {
        for (Band band : loaded.config().bands()) {
            if (band.id().equals(id)) {
                return band;
            }
        }
        return null;
    }

    /** L'eloignement ou tombe cette distance, ou {@code null} hors de tous. */
    static Band bandAt(double distance) {
        for (Band band : loaded.config().bands()) {
            if (band.contains(distance)) {
                return band;
            }
        }
        return null;
    }

    static void clear() {
        loaded = Loaded.EMPTY;
    }

    /** Lit le fichier et pose les lieux sur la carte ; sans carte de la Terre, il n'y a rien a poser. */
    static boolean load(MinecraftServer server) {
        loaded = Loaded.EMPTY;
        EarthData earth = EarthData.get();
        if (earth == null) {
            return true;
        }
        var resource = server.getResourceManager().getResource(LOCATION);
        if (resource.isEmpty()) {
            DoHy.LOGGER.error("Exploration : fichier introuvable, data/{}/{}", LOCATION.getNamespace(),
                    LOCATION.getPath());
            return false;
        }
        try (BufferedReader reader = resource.get().openAsReader()) {
            var result = Config.CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(reader));
            if (result.isError()) {
                DoHy.LOGGER.error("Exploration : fichier illisible, {}",
                        result.error().map(Object::toString).orElse("erreur inconnue"));
                return false;
            }
            Config read = result.getOrThrow();
            List<Band> bands = new ArrayList<>(read.bands());
            bands.removeIf(band -> band.min() < 0 || band.max() <= band.min());
            List<Milestone> milestones = new ArrayList<>(read.milestones());
            milestones.removeIf(milestone -> milestone.places() <= 0 || milestone.money() < 0);
            milestones.sort(Comparator.comparingInt(Milestone::places));
            Config config = new Config(read.daily(), read.radius(), read.perBlock(), read.minimum(),
                    read.firstVisit(), List.copyOf(bands), List.copyOf(milestones), read.places());

            List<Placed> placed = new ArrayList<>();
            Map<String, Placed> byId = new LinkedHashMap<>();
            int offshore = 0;
            for (Place place : read.places()) {
                if (byId.containsKey(place.id())) {
                    DoHy.LOGGER.warn("Exploration : le lieu {} est en double", place.id());
                    continue;
                }
                int[] spot = land(earth, (int) Math.round(earth.x(place.lon())),
                        (int) Math.round(earth.z(place.lat())));
                if (spot == null) {
                    offshore++;
                    continue;
                }
                Placed entry = new Placed(place, spot[0], spot[1]);
                placed.add(entry);
                byId.put(place.id(), entry);
            }
            loaded = new Loaded(config, List.copyOf(placed), Collections.unmodifiableMap(byId));
            DoHy.LOGGER.info("Exploration : {} lieux sur la carte ({} hors des terres), {} destinations par jour",
                    placed.size(), offshore, config.daily());
            return true;
        } catch (Exception error) {
            DoHy.LOGGER.error("Exploration : echec du chargement", error);
            return false;
        }
    }

    /** Ce point s'il est sur une terre, sinon le centre de la case de terre la plus proche, ou {@code null}. */
    private static int[] land(EarthData earth, int x, int z) {
        if (earth.landAt(x, z)) {
            return new int[] {x, z};
        }
        int cell = earth.config().grid().cell();
        int[] best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int dz = -SHORE; dz <= SHORE; dz++) {
            for (int dx = -SHORE; dx <= SHORE; dx++) {
                int distance = dx * dx + dz * dz;
                if (distance < bestDistance && earth.landAt(x + dx * cell, z + dz * cell)) {
                    bestDistance = distance;
                    best = new int[] {x + dx * cell, z + dz * cell};
                }
            }
        }
        return best;
    }
}
