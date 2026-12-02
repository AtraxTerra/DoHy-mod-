package fr.atraxterra.dohy.guide.ariane;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.HashMap;
import java.util.Map;

/**
 * Ou en est un joueur dans le didacticiel ({@code ArianePlayer} d'Ariane) : l'etape en cours, l'etat
 * de celles qui sont finies, et de quoi savoir quand l'etape en cours se termine.
 *
 * @param current  l'etape en cours, vide sans didacticiel en cours
 * @param states   l'etat des etapes finies ({@code SUCCESS} ou {@code SKIPPED}), par identifiant
 * @param baseline le compte de l'etape en cours a son ouverture ({@link ArianeStep#measure})
 * @param seen     l'ecran d'une etape {@link ArianeStep.Goal#VIEW} a ete ouvert
 * @param hinted   le joueur, deja la avant le didacticiel, en a ete prevenu une fois
 * @param rewarded le cadeau de la fin est donne (une fois seulement, meme si le didacticiel recommence)
 */
public record ArianeData(String current, Map<String, String> states, long baseline, boolean seen, boolean hinted,
                         boolean rewarded) {

    public static final String SUCCESS = "SUCCESS";
    public static final String SKIPPED = "SKIPPED";

    public static final ArianeData NONE = new ArianeData("", Map.of(), 0L, false, false, false);

    public static final Codec<ArianeData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("current", "").forGetter(ArianeData::current),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("states", Map.of())
                    .forGetter(ArianeData::states),
            Codec.LONG.optionalFieldOf("baseline", 0L).forGetter(ArianeData::baseline),
            Codec.BOOL.optionalFieldOf("seen", false).forGetter(ArianeData::seen),
            Codec.BOOL.optionalFieldOf("hinted", false).forGetter(ArianeData::hinted),
            Codec.BOOL.optionalFieldOf("rewarded", false).forGetter(ArianeData::rewarded)
    ).apply(instance, ArianeData::new));

    public boolean isEmpty() {
        return current.isEmpty() && states.isEmpty() && !hinted && !rewarded;
    }

    /** Le didacticiel court-il ? */
    public boolean running() {
        return !current.isEmpty();
    }

    /** L'a-t-il deja vu, fini ou passe ? */
    public boolean started() {
        return running() || !states.isEmpty();
    }

    ArianeData begin(ArianeStep step, long value) {
        return new ArianeData(step.id(), states, value, false, hinted, rewarded);
    }

    ArianeData end(String state) {
        Map<String, String> next = new HashMap<>(states);
        if (!current.isEmpty()) {
            next.put(current, state);
        }
        return new ArianeData("", Map.copyOf(next), 0L, false, hinted, rewarded);
    }

    ArianeData withSeen() {
        return new ArianeData(current, states, baseline, true, hinted, rewarded);
    }

    ArianeData withHinted() {
        return new ArianeData(current, states, baseline, seen, true, rewarded);
    }

    ArianeData withRewarded() {
        return new ArianeData(current, states, baseline, seen, hinted, true);
    }

    /** Tout recommence (la commande), le joueur reste prevenu, le cadeau reste donne. */
    ArianeData restarted() {
        return new ArianeData("", Map.of(), 0L, false, hinted, rewarded);
    }
}
