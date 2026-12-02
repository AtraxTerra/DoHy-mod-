package fr.atraxterra.dohy.fallendor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * La grotte d'un joueur : l'emplacement qui lui est attribue dans {@code dohy:fallendor}, la version
 * de la grotte creusee, la strate la plus profonde ouverte, les ressources en place par strate, la
 * zone secrete ouverte, ce qui reste du filtre, de l'oxygene et du refroidissement en cours, le
 * Filon riche ({@link CaveBoost}) et les commandes livrees aux PNJ des strates ({@link StratumOrders}).
 */
public final class FallendorData {

    /** Pas encore d'emplacement. */
    public static final int NO_SLOT = -1;
    /** Pas de zone secrete ouverte. */
    public static final long NO_SECRET = Long.MIN_VALUE;

    public static final MapCodec<FallendorData> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.INT.optionalFieldOf("slot", NO_SLOT).forGetter(data -> data.slot),
            Codec.INT.optionalFieldOf("built", 0).forGetter(data -> data.built),
            Codec.INT.optionalFieldOf("unlocked", 0).forGetter(data -> data.unlocked),
            Codec.INT.optionalFieldOf("last", 0).forGetter(data -> data.last),
            Codec.INT.listOf().optionalFieldOf("present", List.of()).forGetter(data -> List.of(
                    data.present[0], data.present[1], data.present[2], data.present[3], data.present[4])),
            Codec.LONG.optionalFieldOf("secret", NO_SECRET).forGetter(data -> data.secret),
            Codec.INT.optionalFieldOf("secret_stratum", 0).forGetter(data -> data.secretStratum),
            Codec.LONG.optionalFieldOf("secret_until", 0L).forGetter(data -> data.secretUntil),
            Codec.INT.listOf().optionalFieldOf("reserves", List.of()).forGetter(data -> List.of(
                    data.filter, data.oxygen, data.cooling)),
            Codec.LONG.listOf().optionalFieldOf("boost", List.of()).forGetter(data -> List.of(
                    (long) data.boostLeft, data.boostDay, (long) data.boostUsed)),
            Codec.LONG.optionalFieldOf("order_day", -1L).forGetter(data -> data.orderDay),
            Codec.STRING.listOf().optionalFieldOf("orders", List.of()).forGetter(data -> List.copyOf(data.orders))
    ).apply(instance, FallendorData::new));

    int slot;
    int built;
    int unlocked;
    int last;
    final int[] present = new int[Stratum.COUNT];
    long secret;
    int secretStratum;
    long secretUntil;
    /** Les secondes qui restent au filtre, a la bouteille et a la cellule en cours. */
    int filter;
    int oxygen;
    int cooling;
    /** Le Filon riche : les secondes qui lui restent (dans la grotte), le jour de son quota, ce qui en est pris. */
    int boostLeft;
    long boostDay = -1L;
    int boostUsed;
    /** Les commandes livrees le jour {@code orderDay} : « strate:commande ». */
    long orderDay = -1L;
    final Set<String> orders = new LinkedHashSet<>();

    public FallendorData() {
        this(NO_SLOT, 0, 0, 0, List.of(), NO_SECRET, 0, 0L, List.of(), List.of(), -1L, List.of());
    }

    private FallendorData(int slot, int built, int unlocked, int last, List<Integer> present, long secret,
                          int secretStratum, long secretUntil, List<Integer> reserves, List<Long> boost,
                          long orderDay, List<String> orders) {
        this.slot = slot;
        this.built = built;
        this.unlocked = Math.clamp(unlocked, 0, Stratum.COUNT - 1);
        this.last = Math.clamp(last, 0, Stratum.COUNT - 1);
        for (int index = 0; index < Stratum.COUNT && index < present.size(); index++) {
            this.present[index] = Math.max(0, present.get(index));
        }
        this.secret = secret;
        this.secretStratum = secretStratum;
        this.secretUntil = secretUntil;
        this.filter = reserves.size() > 0 ? reserves.get(0) : 0;
        this.oxygen = reserves.size() > 1 ? reserves.get(1) : 0;
        this.cooling = reserves.size() > 2 ? reserves.get(2) : 0;
        this.boostLeft = boost.size() > 0 ? (int) Math.max(0L, boost.get(0)) : 0;
        this.boostDay = boost.size() > 1 ? boost.get(1) : -1L;
        this.boostUsed = boost.size() > 2 ? (int) Math.max(0L, boost.get(2)) : 0;
        this.orderDay = orderDay;
        this.orders.addAll(orders);
    }

    boolean isEmpty() {
        return slot == NO_SLOT && built == 0 && unlocked == 0;
    }

    public int slot() {
        return slot;
    }

    /** La strate la plus profonde ouverte, de 0 (Plaine) a 4 (Volcanique). */
    public int unlocked() {
        return unlocked;
    }

    public int last() {
        return last;
    }

    public boolean hasSecret() {
        return secret != NO_SECRET;
    }

    public long secretUntil() {
        return secretUntil;
    }

    public int secretStratum() {
        return secretStratum;
    }

    public int filter() {
        return filter;
    }

    public int oxygen() {
        return oxygen;
    }

    public int cooling() {
        return cooling;
    }

    /** Les secondes de Filon riche qui restent, 0 sans boost. */
    public int boostLeft() {
        return boostLeft;
    }

    /** Les ressources en place, strate par strate (pour les ecrans). */
    public List<Integer> present() {
        List<Integer> out = new ArrayList<>(Stratum.COUNT);
        for (int value : present) {
            out.add(value);
        }
        return out;
    }
}
