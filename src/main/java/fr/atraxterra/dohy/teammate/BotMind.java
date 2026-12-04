package fr.atraxterra.dohy.teammate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Ce que le coequipier garde d'une connexion a l'autre : combien il parle de lui-meme, ce que son
 * proprietaire lui a appris (des lieux, des notes, des rappels), et ses affaires qu'il garde pour lui.
 *
 * @param chatter   ses remarques spontanees : jamais, parfois (ce qui se passe), souvent (et ce qui
 *                  lui passe par la tete)
 * @param places    les lieux nommes (« ici c'est la mine ») : le nom tel qu'il a ete dit, et l'endroit
 * @param notes     ce qu'on lui a demande de retenir (« retiens que le portail est derriere la ferme »)
 * @param reminders les rappels (« rappelle-moi dans 10 minutes de sortir le pain du four »)
 * @param keep      les affaires de son proprietaire, ramassees la ou il est tombe, a lui rendre
 */
public record BotMind(Chatter chatter, List<Place> places, List<Note> notes, List<Reminder> reminders,
                      List<ItemStack> keep) {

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

    /** Un lieu nomme : son nom tel qu'il a ete dit (« la mine »), et l'endroit. */
    public record Place(String name, GlobalPos pos) {
        public static final Codec<Place> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("name").forGetter(Place::name),
                GlobalPos.CODEC.fieldOf("pos").forGetter(Place::pos)
        ).apply(instance, Place::new));
    }

    /** Une chose a retenir, et quand on la lui a dite (l'heure reelle). */
    public record Note(String text, long at) {
        public static final Codec<Note> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("text").forGetter(Note::text),
                Codec.LONG.fieldOf("at").forGetter(Note::at)
        ).apply(instance, Note::new));
    }

    /** Un rappel, et quand le donner (l'heure reelle : le temps passe meme serveur eteint). */
    public record Reminder(String text, long due) {
        public static final Codec<Reminder> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("text").forGetter(Reminder::text),
                Codec.LONG.fieldOf("due").forGetter(Reminder::due)
        ).apply(instance, Reminder::new));
    }

    public static final BotMind NONE = new BotMind(Chatter.SOME, List.of(), List.of(), List.of(), List.of());

    public static final Codec<BotMind> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Chatter.CODEC.optionalFieldOf("chatter", Chatter.SOME).forGetter(BotMind::chatter),
            Place.CODEC.listOf().optionalFieldOf("places", List.of()).forGetter(BotMind::places),
            Note.CODEC.listOf().optionalFieldOf("notes", List.of()).forGetter(BotMind::notes),
            Reminder.CODEC.listOf().optionalFieldOf("reminders", List.of()).forGetter(BotMind::reminders),
            ItemStack.CODEC.listOf().optionalFieldOf("keep", List.of()).forGetter(BotMind::keep)
    ).apply(instance, BotMind::new));

    public BotMind withChatter(Chatter value) {
        return new BotMind(value, places, notes, reminders, keep);
    }

    public BotMind withPlaces(List<Place> value) {
        return new BotMind(chatter, List.copyOf(value), notes, reminders, keep);
    }

    public BotMind withNotes(List<Note> value) {
        return new BotMind(chatter, places, List.copyOf(value), reminders, keep);
    }

    public BotMind withReminders(List<Reminder> value) {
        return new BotMind(chatter, places, notes, List.copyOf(value), keep);
    }

    public BotMind withKeep(List<ItemStack> value) {
        return new BotMind(chatter, places, notes, reminders, List.copyOf(value));
    }
}
