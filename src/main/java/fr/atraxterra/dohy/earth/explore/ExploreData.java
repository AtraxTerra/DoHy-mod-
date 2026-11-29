package fr.atraxterra.dohy.earth.explore;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Ou en est un explorateur : les destinations du jour, le changement de destination deja pris ou
 * non, les lieux du carnet, le dernier palier paye et le dernier point ou il a ete vu sur la carte
 * (d'ou tirer les destinations quand il est ailleurs). Garde a la mort.
 */
public final class ExploreData {

    /** Pas encore releve : la hauteur d'une destination n'est connue qu'une fois son coin charge. */
    public static final int UNKNOWN = Integer.MIN_VALUE;

    /**
     * Une destination du jour.
     *
     * @param distance son eloignement au tirage, en blocs : ce qui fixe la recompense
     * @param money    la recompense avant les bonus (niveau global, maitrises, premiere visite)
     * @param y        la hauteur du sol au lieu, ou {@link #UNKNOWN}
     */
    public record Destination(String place, String band, int distance, long money, boolean done, int y) {
        static final Codec<Destination> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("place").forGetter(Destination::place),
                Codec.STRING.fieldOf("band").forGetter(Destination::band),
                Codec.INT.fieldOf("distance").forGetter(Destination::distance),
                Codec.LONG.fieldOf("money").forGetter(Destination::money),
                Codec.BOOL.optionalFieldOf("done", false).forGetter(Destination::done),
                Codec.INT.optionalFieldOf("y", UNKNOWN).forGetter(Destination::y)
        ).apply(instance, Destination::new));

        Destination finish() {
            return new Destination(place, band, distance, money, true, y);
        }

        Destination withY(int value) {
            return new Destination(place, band, distance, money, done, value);
        }
    }

    public static final MapCodec<ExploreData> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.LONG.optionalFieldOf("day", Long.MIN_VALUE).forGetter(data -> data.day),
            Destination.CODEC.listOf().optionalFieldOf("destinations", List.of())
                    .forGetter(data -> List.copyOf(data.destinations)),
            Codec.LONG.optionalFieldOf("changed", Long.MIN_VALUE).forGetter(data -> data.changed),
            Codec.STRING.listOf().optionalFieldOf("visited", List.of()).forGetter(data -> List.copyOf(data.visited)),
            Codec.INT.optionalFieldOf("paid", 0).forGetter(data -> data.paid),
            Codec.INT.optionalFieldOf("last_x", UNKNOWN).forGetter(data -> data.lastX),
            Codec.INT.optionalFieldOf("last_z", UNKNOWN).forGetter(data -> data.lastZ)
    ).apply(instance, ExploreData::new));

    private long day;
    private final List<Destination> destinations;
    /** Le jour du dernier changement de destination. */
    private long changed;
    /** Les lieux visites, dans l'ordre des visites. */
    private final Set<String> visited;
    /** Le plus haut palier du carnet deja paye, en nombre de lieux. */
    private int paid;
    private int lastX;
    private int lastZ;

    public ExploreData() {
        this(Long.MIN_VALUE, List.of(), Long.MIN_VALUE, List.of(), 0, UNKNOWN, UNKNOWN);
    }

    private ExploreData(long day, List<Destination> destinations, long changed, List<String> visited, int paid,
                        int lastX, int lastZ) {
        this.day = day;
        this.destinations = new ArrayList<>(destinations);
        this.changed = changed;
        this.visited = new LinkedHashSet<>(visited);
        this.paid = paid;
        this.lastX = lastX;
        this.lastZ = lastZ;
    }

    public boolean isEmpty() {
        return day == Long.MIN_VALUE && destinations.isEmpty() && changed == Long.MIN_VALUE && visited.isEmpty()
                && paid == 0 && lastX == UNKNOWN && lastZ == UNKNOWN;
    }

    public long day() {
        return day;
    }

    public List<Destination> destinations() {
        return List.copyOf(destinations);
    }

    public long changed() {
        return changed;
    }

    public boolean visited(String place) {
        return visited.contains(place);
    }

    public int visitedCount() {
        return visited.size();
    }

    /** Les derniers lieux visites, le plus recent en tete. */
    public List<String> latest(int count) {
        List<String> all = new ArrayList<>(visited);
        List<String> latest = new ArrayList<>();
        for (int index = all.size() - 1; index >= 0 && latest.size() < count; index--) {
            latest.add(all.get(index));
        }
        return latest;
    }

    public int paid() {
        return paid;
    }

    public boolean seen() {
        return lastX != UNKNOWN && lastZ != UNKNOWN;
    }

    public int lastX() {
        return lastX;
    }

    public int lastZ() {
        return lastZ;
    }

    void draw(long day, List<Destination> drawn) {
        this.day = day;
        destinations.clear();
        destinations.addAll(drawn);
    }

    void replace(int index, Destination destination) {
        if (index >= 0 && index < destinations.size()) {
            destinations.set(index, destination);
        }
    }

    void setChanged(long day) {
        changed = day;
    }

    /** Vrai si le lieu entre au carnet ; faux s'il y etait deja. */
    boolean visit(String place) {
        return visited.add(place);
    }

    void setPaid(int places) {
        paid = places;
    }

    void setLast(int x, int z) {
        lastX = x;
        lastZ = z;
    }
}
