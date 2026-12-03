package fr.atraxterra.dohy.teammate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Ce que le coequipier a fait depuis son invocation : les compteurs du menu et du rapport
 * d'absence (la difference entre deux releves).
 *
 * @param minutes minutes passees connecte
 */
public record BotStats(long kills, long harvested, long fish, long stored, long knockouts, long minutes,
                       long trees, long ores) {

    public static final BotStats NONE = new BotStats(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L);

    public static final Codec<BotStats> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.optionalFieldOf("kills", 0L).forGetter(BotStats::kills),
            Codec.LONG.optionalFieldOf("harvested", 0L).forGetter(BotStats::harvested),
            Codec.LONG.optionalFieldOf("fish", 0L).forGetter(BotStats::fish),
            Codec.LONG.optionalFieldOf("stored", 0L).forGetter(BotStats::stored),
            Codec.LONG.optionalFieldOf("knockouts", 0L).forGetter(BotStats::knockouts),
            Codec.LONG.optionalFieldOf("minutes", 0L).forGetter(BotStats::minutes),
            Codec.LONG.optionalFieldOf("trees", 0L).forGetter(BotStats::trees),
            Codec.LONG.optionalFieldOf("ores", 0L).forGetter(BotStats::ores)
    ).apply(instance, BotStats::new));

    public BotStats kill() {
        return new BotStats(kills + 1, harvested, fish, stored, knockouts, minutes, trees, ores);
    }

    public BotStats harvest(long count) {
        return new BotStats(kills, harvested + count, fish, stored, knockouts, minutes, trees, ores);
    }

    public BotStats fished() {
        return new BotStats(kills, harvested, fish + 1, stored, knockouts, minutes, trees, ores);
    }

    public BotStats store(long count) {
        return new BotStats(kills, harvested, fish, stored + count, knockouts, minutes, trees, ores);
    }

    public BotStats knockedOut() {
        return new BotStats(kills, harvested, fish, stored, knockouts + 1, minutes, trees, ores);
    }

    public BotStats minute() {
        return new BotStats(kills, harvested, fish, stored, knockouts, minutes + 1, trees, ores);
    }

    public BotStats tree() {
        return new BotStats(kills, harvested, fish, stored, knockouts, minutes, trees + 1, ores);
    }

    public BotStats ore() {
        return new BotStats(kills, harvested, fish, stored, knockouts, minutes, trees, ores + 1);
    }

    /** Ce qui s'est passe depuis un releve. */
    public BotStats since(BotStats before) {
        return new BotStats(Math.max(0L, kills - before.kills), Math.max(0L, harvested - before.harvested),
                Math.max(0L, fish - before.fish), Math.max(0L, stored - before.stored),
                Math.max(0L, knockouts - before.knockouts), Math.max(0L, minutes - before.minutes),
                Math.max(0L, trees - before.trees), Math.max(0L, ores - before.ores));
    }

    public boolean isEmpty() {
        return kills == 0L && harvested == 0L && fish == 0L && stored == 0L && knockouts == 0L && minutes == 0L
                && trees == 0L && ores == 0L;
    }
}
