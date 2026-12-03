package fr.atraxterra.dohy.teammate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Ce que le coequipier garde en tete d'une connexion a l'autre : combien il parle de lui-meme.
 *
 * @param chatter ses remarques spontanees : jamais, parfois (ce qui se passe), souvent (et ce qui
 *                lui passe par la tete)
 */
public record BotMind(Chatter chatter) {

    /** Combien il parle de lui-meme. */
    public enum Chatter {
        QUIET("Jamais", "Il ne parle que si on lui parle"),
        SOME("Parfois", "Ce qui se passe : un diamant, la nuit, tes blessures"),
        OFTEN("Souvent", "Et ce qui lui passe par la tete");

        public static final Codec<Chatter> CODEC = Codec.STRING.xmap(Chatter::byName, Chatter::name);

        private final String label;
        private final String hint;

        Chatter(String label, String hint) {
            this.label = label;
            this.hint = hint;
        }

        public String label() {
            return label;
        }

        public String hint() {
            return hint;
        }

        /** Le reglage suivant, en tournant (le clic du menu). */
        public Chatter next() {
            return values()[(ordinal() + 1) % values().length];
        }

        public static Chatter byName(String name) {
            for (Chatter chatter : values()) {
                if (chatter.name().equals(name)) {
                    return chatter;
                }
            }
            return SOME;
        }
    }

    public static final BotMind NONE = new BotMind(Chatter.SOME);

    public static final Codec<BotMind> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Chatter.CODEC.optionalFieldOf("chatter", Chatter.SOME).forGetter(BotMind::chatter)
    ).apply(instance, BotMind::new));

    public BotMind withChatter(Chatter value) {
        return new BotMind(value);
    }
}
