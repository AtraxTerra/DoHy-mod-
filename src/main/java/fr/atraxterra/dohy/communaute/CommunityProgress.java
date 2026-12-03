package fr.atraxterra.dohy.communaute;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Ce qu'un joueur a fait pour un evenement ({@code CommunityEventData} du jar) : ses points
 * deposes, les paliers personnels deja donnes (un bit par palier) et les paliers communs deja
 * reclames. Une autre edition de l'evenement repart de zero : la cle dit laquelle
 * ({@code galette:2027}).
 *
 * @param key      l'evenement et l'annee de son debut ; vide pour rien
 * @param progress les points deposes
 * @param rewarded les paliers personnels donnes, un bit par palier dans l'ordre du fichier
 * @param claimed  les paliers communs reclames, par identifiant
 */
public record CommunityProgress(String key, int progress, int rewarded, List<String> claimed) {

    public static final CommunityProgress NONE = new CommunityProgress("", 0, 0, List.of());

    public static final Codec<CommunityProgress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("key").forGetter(CommunityProgress::key),
            Codec.INT.fieldOf("progress").forGetter(CommunityProgress::progress),
            Codec.INT.optionalFieldOf("rewarded", 0).forGetter(CommunityProgress::rewarded),
            Codec.STRING.listOf().optionalFieldOf("claimed", List.of()).forGetter(CommunityProgress::claimed)
    ).apply(instance, CommunityProgress::new));

    public boolean isEmpty() {
        return key.isEmpty();
    }

    boolean rewarded(int step) {
        return step >= 0 && step < 31 && (rewarded & (1 << step)) != 0;
    }

    boolean claimed(String stepId) {
        return claimed.stream().anyMatch(stepId::equalsIgnoreCase);
    }

    CommunityProgress plus(int points) {
        return new CommunityProgress(key, (int) Math.min(Integer.MAX_VALUE, (long) progress + points), rewarded,
                claimed);
    }

    CommunityProgress withRewarded(int step) {
        return new CommunityProgress(key, progress, rewarded | (1 << step), claimed);
    }

    CommunityProgress withClaimed(String stepId) {
        List<String> next = new ArrayList<>(claimed);
        next.add(stepId);
        return new CommunityProgress(key, progress, rewarded, List.copyOf(next));
    }

    /**
     * Ce que tous les joueurs du serveur ont depose, par edition d'evenement : la part des joueurs
     * dans la progression de la communaute (celle du village s'y ajoute, voir
     * {@link CommunityEvents#community}). Garde sur l'Overworld.
     */
    public record Totals(Map<String, Long> deposits) {

        public static final Totals NONE = new Totals(Map.of());

        public static final Codec<Totals> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.unboundedMap(Codec.STRING, Codec.LONG).fieldOf("deposits").forGetter(Totals::deposits)
        ).apply(instance, Totals::new));

        public boolean isEmpty() {
            return deposits.isEmpty();
        }

        long of(String key) {
            return deposits.getOrDefault(key, 0L);
        }

        /**
         * Avec {@code points} de plus pour {@code key} ; les editions d'avant {@code oldestYear}
         * s'en vont (celles de l'an dernier restent, pour solder un joueur revenu apres la fin).
         */
        Totals plus(String key, long points, int oldestYear) {
            Map<String, Long> next = new java.util.HashMap<>();
            for (Map.Entry<String, Long> entry : deposits.entrySet()) {
                if (CommunityEvents.yearOf(entry.getKey()) >= oldestYear) {
                    next.put(entry.getKey(), entry.getValue());
                }
            }
            next.merge(key, points, Long::sum);
            return new Totals(Map.copyOf(next));
        }
    }
}
