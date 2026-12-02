package fr.atraxterra.dohy.communaute;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.time.DateTimeException;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Un evenement communautaire ({@code CommunityEvent} de PalaCommunityEvent), tel que l'ecrit
 * {@code data/community_events.json} : son nom, son PNJ, sa consigne, son theme (le dossier de ses
 * images), ses couleurs, ses dates, les objets qu'il demande et ce qu'ils valent, l'objectif d'un
 * joueur et celui de la communaute, ses paliers personnels (donnes d'eux-memes) et ses paliers
 * communs (a reclamer).
 *
 * @param npc       le nom du PNJ, sur sa tete ({@code Boulangere})
 * @param npcPhrase le PNJ dans une phrase, avec son article ({@code la boulangere}) ; vide : son nom
 * @param perPlayer l'objectif d'un joueur ({@code totalItemsPerPlayer}), en points
 * @param total     l'objectif de la communaute ({@code totalItems}), en points
 */
public record CommunityEvent(String id, String name, String npc, String npcPhrase, String instructions, String theme,
                             int color, int titleColor, int titleShadow, MonthDay start, MonthDay end, int perPlayer,
                             int total, List<Target> targets, List<PlayerStep> playerSteps,
                             List<CommonStep> commonSteps) {

    /** « 01-02 » : un jour de l'annee, mois puis jour. */
    static final Codec<MonthDay> MONTH_DAY = Codec.STRING.comapFlatMap(CommunityEvent::monthDay,
            day -> String.format(Locale.ROOT, "%02d-%02d", day.getMonthValue(), day.getDayOfMonth()));

    /** « DB5D22 » : une couleur opaque. */
    static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(CommunityEvent::color,
            color -> String.format(Locale.ROOT, "%06X", color & 0xFFFFFF));

    private static DataResult<MonthDay> monthDay(String text) {
        try {
            if (text.length() == 5 && text.charAt(2) == '-') {
                return DataResult.success(MonthDay.of(Integer.parseInt(text.substring(0, 2)),
                        Integer.parseInt(text.substring(3, 5))));
            }
        } catch (NumberFormatException | DateTimeException wrong) {
            // la meme erreur que pour une forme inconnue
        }
        return DataResult.error(() -> "jour invalide (MM-JJ attendu) : " + text);
    }

    private static DataResult<Integer> color(String text) {
        try {
            if (text.length() == 6) {
                return DataResult.success(0xFF000000 | Integer.parseUnsignedInt(text, 16));
            }
        } catch (NumberFormatException wrong) {
            // la meme erreur que pour une forme inconnue
        }
        return DataResult.error(() -> "couleur invalide (RRGGBB attendu) : " + text);
    }

    /** Un objet d'une recompense. */
    public record Entry(Identifier id, int count) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("id").forGetter(Entry::id),
                Codec.intRange(1, 6400).optionalFieldOf("count", 1).forGetter(Entry::count)
        ).apply(instance, Entry::new));
    }

    /** Ce que donne un palier : de l'argent et des objets. */
    public record Reward(long money, List<Entry> items) {

        /** Les piles de la recompense : chaque objet connu, coupe a la taille de pile du jeu. */
        public List<ItemStack> stacks() {
            List<ItemStack> stacks = new ArrayList<>();
            for (Entry entry : items) {
                Optional<Item> item = BuiltInRegistries.ITEM.getOptional(entry.id());
                if (item.isEmpty() || item.get() == Items.AIR) {
                    continue;
                }
                int left = entry.count();
                while (left > 0) {
                    ItemStack stack = new ItemStack(item.get());
                    int count = Math.min(left, stack.getMaxStackSize());
                    stack.setCount(count);
                    stacks.add(stack);
                    left -= count;
                }
            }
            return stacks;
        }

        /** Les objets de la recompense en une pile chacun, a leur compte entier (pour les montrer). */
        public List<ItemStack> shown() {
            List<ItemStack> shown = new ArrayList<>();
            for (Entry entry : items) {
                BuiltInRegistries.ITEM.getOptional(entry.id()).filter(item -> item != Items.AIR)
                        .ifPresent(item -> {
                            ItemStack stack = new ItemStack(item);
                            stack.setCount(entry.count());
                            shown.add(stack);
                        });
            }
            return shown;
        }
    }

    /** Un objet demande, et ce qu'il compte ({@code targetedItems} ; un point par objet dans le jar). */
    public record Target(Identifier id, int points) {
        static final Codec<Target> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("id").forGetter(Target::id),
                Codec.intRange(1, 100_000).optionalFieldOf("points", 1).forGetter(Target::points)
        ).apply(instance, Target::new));

        public Optional<Item> item() {
            return BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != Items.AIR);
        }
    }

    /** Un palier personnel ({@code CommunityStep}) : donne des qu'on l'atteint. */
    public record PlayerStep(int percent, Reward reward) {
        static final Codec<PlayerStep> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(1, 100).fieldOf("percent").forGetter(PlayerStep::percent),
                Codec.LONG.optionalFieldOf("money", 0L).forGetter(step -> step.reward().money()),
                Entry.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(step -> step.reward().items())
        ).apply(instance, (percent, money, items) -> new PlayerStep(percent, new Reward(money, items))));
    }

    /**
     * Un palier commun ({@code CommonCommunityStep}) : a reclamer, la communaute a {@code percent}
     * et le joueur a {@code required} de son propre objectif.
     */
    public record CommonStep(String id, int percent, int required, Reward reward) {
        static final Codec<CommonStep> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(CommonStep::id),
                Codec.intRange(1, 100).fieldOf("percent").forGetter(CommonStep::percent),
                Codec.intRange(0, 100).optionalFieldOf("required", 0).forGetter(CommonStep::required),
                Codec.LONG.optionalFieldOf("money", 0L).forGetter(step -> step.reward().money()),
                Entry.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(step -> step.reward().items())
        ).apply(instance, (id, percent, required, money, items) ->
                new CommonStep(id, percent, required, new Reward(money, items))));
    }

    static final Codec<CommunityEvent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(CommunityEvent::id),
            Codec.STRING.fieldOf("name").forGetter(CommunityEvent::name),
            Codec.STRING.fieldOf("npc").forGetter(CommunityEvent::npc),
            Codec.STRING.optionalFieldOf("npc_phrase", "").forGetter(CommunityEvent::npcPhrase),
            Codec.STRING.fieldOf("instructions").forGetter(CommunityEvent::instructions),
            Codec.STRING.fieldOf("theme").forGetter(CommunityEvent::theme),
            COLOR.fieldOf("color").forGetter(CommunityEvent::color),
            COLOR.fieldOf("title_color").forGetter(CommunityEvent::titleColor),
            COLOR.fieldOf("title_shadow").forGetter(CommunityEvent::titleShadow),
            MONTH_DAY.fieldOf("start").forGetter(CommunityEvent::start),
            MONTH_DAY.fieldOf("end").forGetter(CommunityEvent::end),
            Codec.intRange(1, 100_000_000).fieldOf("per_player").forGetter(CommunityEvent::perPlayer),
            Codec.intRange(1, 1_000_000_000).fieldOf("total").forGetter(CommunityEvent::total),
            Target.CODEC.listOf().fieldOf("items").forGetter(CommunityEvent::targets),
            PlayerStep.CODEC.listOf().fieldOf("player_steps").forGetter(CommunityEvent::playerSteps),
            CommonStep.CODEC.listOf().fieldOf("common_steps").forGetter(CommunityEvent::commonSteps)
    ).apply(instance, CommunityEvent::new));

    /**
     * Ce que verifie le jar avant d'enregistrer un evenement ({@code verify}) : un nom, un PNJ, un
     * objectif commun plus grand que celui d'un joueur, au moins un objet demande, deux paliers
     * personnels et deux communs ; {@code null} si tout va bien, sinon la raison.
     */
    String problem() {
        if (id.isBlank() || name.isBlank() || npc.isBlank()) {
            return "il faut un identifiant, un nom et un PNJ";
        }
        if (total <= perPlayer) {
            return "l'objectif commun doit depasser celui d'un joueur";
        }
        if (targets.isEmpty()) {
            return "aucun objet demande";
        }
        if (playerSteps.size() < 2 || commonSteps.size() < 2) {
            return "il faut au moins deux paliers personnels et deux communs";
        }
        return null;
    }

    /** Le PNJ dans une phrase : « la boulangere » (son nom s'il n'y a rien de mieux). */
    public String phrase() {
        return npcPhrase.isBlank() ? npc : npcPhrase;
    }

    /** Le PNJ en debut de phrase : « La boulangere ». */
    public String phraseCapitalized() {
        String phrase = phrase();
        return phrase.isEmpty() ? phrase : Character.toUpperCase(phrase.charAt(0)) + phrase.substring(1);
    }

    /** Le palier commun d'un identifiant, s'il existe. */
    public Optional<CommonStep> common(String stepId) {
        return commonSteps.stream().filter(step -> step.id().equalsIgnoreCase(stepId)).findFirst();
    }

    /** Ce que compte un objet pour cet evenement ; 0 s'il n'est pas demande. */
    public int points(ItemStack stack) {
        for (Target target : targets) {
            if (target.item().map(stack::is).orElse(false)) {
                return target.points();
            }
        }
        return 0;
    }
}
