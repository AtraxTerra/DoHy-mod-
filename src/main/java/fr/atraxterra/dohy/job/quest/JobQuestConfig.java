package fr.atraxterra.dohy.job.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobConfig;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Les quetes du jour et les jetons de metier ({@code data/job_quests.json}), releves dans PalaJobs
 * 8.0.0 et PalaMod 10.3.0 par {@code tools/palajobs_quests.py} : les 53 quetes de
 * {@code QuestRegisterer}, les regles de {@code JobsPlayer} et de {@code JobsConstants}, les
 * recompenses de {@code LvlTokenRegistry} et des quatre {@code *Registerer}. Relu au demarrage du
 * monde ; une quete ou une recompense dont l'objet n'existe pas est ignoree, avec un message.
 */
public final class JobQuestConfig {

    private static final Identifier LOCATION = Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "job_quests.json");

    /** « #55D66B » : une couleur opaque. */
    static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(raw -> {
        String hex = raw.startsWith("#") ? raw.substring(1) : raw;
        try {
            return DataResult.success(0xFF000000 | Integer.parseInt(hex, 16));
        } catch (NumberFormatException error) {
            return DataResult.error(() -> "couleur illisible : " + raw);
        }
    }, color -> String.format("#%06X", color & 0xFFFFFF));

    /**
     * Une quete ({@code AbstractQuest}).
     *
     * @param type   l'objectif : MINE_BLOCK, KILL_ENTITY, FEED, FISH, SMELT, CRAFT, GIVE ou ACTION
     * @param target ce qu'il vise : un bloc ou un tag (#), une creature, un objet, ou une action
     * @param potion pour une fiole a donner, la potion qu'elle doit contenir
     * @param xp     l'XP de metier rapportee (celle de PalaJobs x 0,357)
     */
    public record Quest(String id, String job, String type, String target, Optional<String> potion, int amount,
                        long xp, String name, String description, String icon) {
        static final Codec<Quest> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Quest::id),
                Codec.STRING.fieldOf("job").forGetter(Quest::job),
                Codec.STRING.fieldOf("type").forGetter(Quest::type),
                Codec.STRING.fieldOf("target").forGetter(Quest::target),
                Codec.STRING.optionalFieldOf("potion").forGetter(Quest::potion),
                Codec.INT.fieldOf("amount").forGetter(Quest::amount),
                Codec.LONG.fieldOf("xp").forGetter(Quest::xp),
                Codec.STRING.fieldOf("name").forGetter(Quest::name),
                Codec.STRING.fieldOf("description").forGetter(Quest::description),
                Codec.STRING.fieldOf("icon").forGetter(Quest::icon)
        ).apply(instance, Quest::new));

        public Job jobType() {
            return Job.byKey(job);
        }

        public ItemStack iconStack() {
            return stack(icon, 1);
        }
    }

    /**
     * L'assiduite ({@code JobsPlayer.checkMultiplier}, {@code refreshDailyQuests}) : un point par jour
     * de quetes toutes faites, {@code max} au plus ; un jour manque divise par deux, et sous
     * {@code resetBelow} on retombe a zero. Un point vaut 1 % d'XP de metier.
     */
    public record Streak(double perDay, double max, double resetBelow) {
        static final Codec<Streak> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("per_day", 1.0d).forGetter(Streak::perDay),
                Codec.DOUBLE.optionalFieldOf("max", 3.0d).forGetter(Streak::max),
                Codec.DOUBLE.optionalFieldOf("reset_below", 0.75d).forGetter(Streak::resetBelow)
        ).apply(instance, Streak::new));
        static final Streak DEFAULT = new Streak(1.0d, 3.0d, 0.75d);
    }

    /** Une rarete de jeton ({@code EnumLvlTokenRewardRarity}) : son nom, sa couleur et son poids sur 100. */
    public record Rarity(String id, String label, int color, int weight) {
        static final Codec<Rarity> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Rarity::id),
                Codec.STRING.fieldOf("label").forGetter(Rarity::label),
                COLOR.fieldOf("color").forGetter(Rarity::color),
                Codec.INT.fieldOf("weight").forGetter(Rarity::weight)
        ).apply(instance, Rarity::new));
    }

    /**
     * Une recompense de jeton ({@code LvlTokenReward}) : de l'argent, de l'XP du metier du jeton, ou
     * un objet. {@code jobs} vide : pour tous les metiers.
     */
    public record Reward(String id, int level, String rarity, List<String> jobs, long money, long xp,
                         Optional<String> item, int count, Optional<DataComponentPatch> components) {
        static final Codec<Reward> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Reward::id),
                Codec.INT.fieldOf("level").forGetter(Reward::level),
                Codec.STRING.fieldOf("rarity").forGetter(Reward::rarity),
                Codec.STRING.listOf().optionalFieldOf("jobs", List.of()).forGetter(Reward::jobs),
                Codec.LONG.optionalFieldOf("money", 0L).forGetter(Reward::money),
                Codec.LONG.optionalFieldOf("xp", 0L).forGetter(Reward::xp),
                Codec.STRING.optionalFieldOf("item").forGetter(Reward::item),
                Codec.INT.optionalFieldOf("count", 1).forGetter(Reward::count),
                DataComponentPatch.CODEC.optionalFieldOf("components").forGetter(Reward::components)
        ).apply(instance, Reward::new));

        public boolean forJob(Job job) {
            return jobs.isEmpty() || jobs.contains(job.key());
        }

        /** L'objet donne, composants compris ; une pile vide pour l'argent et l'XP. */
        public ItemStack stack() {
            if (item.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = JobQuestConfig.stack(item.get(), count);
            components.ifPresent(stack::applyComponents);
            return stack;
        }
    }

    public record Tokens(List<Integer> levels, int offers, List<Rarity> rarities, List<Reward> rewards) {
        static final Codec<Tokens> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.listOf().fieldOf("levels").forGetter(Tokens::levels),
                Codec.INT.optionalFieldOf("offers", 3).forGetter(Tokens::offers),
                Rarity.CODEC.listOf().fieldOf("rarities").forGetter(Tokens::rarities),
                Reward.CODEC.listOf().fieldOf("rewards").forGetter(Tokens::rewards)
        ).apply(instance, Tokens::new));
        static final Tokens EMPTY = new Tokens(List.of(), 3, List.of(), List.of());
    }

    public record Config(int daily, Streak streak, List<Quest> quests, Tokens tokens) {
        static final Codec<Config> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.optionalFieldOf("daily", 3).forGetter(Config::daily),
                Streak.CODEC.optionalFieldOf("streak", Streak.DEFAULT).forGetter(Config::streak),
                Quest.CODEC.listOf().fieldOf("quests").forGetter(Config::quests),
                Tokens.CODEC.optionalFieldOf("tokens", Tokens.EMPTY).forGetter(Config::tokens)
        ).apply(instance, Config::new));
        static final Config EMPTY = new Config(3, Streak.DEFAULT, List.of(), Tokens.EMPTY);
    }

    private record Loaded(Config config, Map<String, Quest> quests, Map<String, Reward> rewards) {
        static final Loaded EMPTY = new Loaded(Config.EMPTY, Map.of(), Map.of());
    }

    private static volatile Loaded loaded = Loaded.EMPTY;

    private JobQuestConfig() {
    }

    public static Config config() {
        return loaded.config();
    }

    public static List<Quest> quests() {
        return List.copyOf(loaded.quests().values());
    }

    public static Quest quest(String id) {
        return loaded.quests().get(id);
    }

    public static Reward reward(String id) {
        return loaded.rewards().get(id);
    }

    public static Rarity rarity(String id) {
        for (Rarity rarity : loaded.config().tokens().rarities()) {
            if (rarity.id().equals(id)) {
                return rarity;
            }
        }
        return new Rarity(id, id, 0xFFFFFFFF, 0);
    }

    /** Les recompenses possibles d'un jeton : son niveau, sa rarete, son metier. */
    public static List<Reward> pool(Job job, int level, String rarity) {
        List<Reward> pool = new ArrayList<>();
        for (Reward reward : loaded.rewards().values()) {
            if (reward.level() == level && reward.rarity().equals(rarity) && reward.forJob(job)) {
                pool.add(reward);
            }
        }
        return pool;
    }

    static ItemStack stack(String id, int count) {
        Identifier key = JobConfig.parse(id);
        Item item = key == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(key).orElse(Items.AIR);
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item, Math.max(1, count));
    }

    static boolean load(MinecraftServer server) {
        var resource = server.getResourceManager().getResource(LOCATION);
        if (resource.isEmpty()) {
            DoHy.LOGGER.error("Quetes de metier : fichier introuvable, data/{}/{}", LOCATION.getNamespace(),
                    LOCATION.getPath());
            return false;
        }
        try (BufferedReader reader = resource.get().openAsReader()) {
            var ops = RegistryOps.create(JsonOps.INSTANCE, server.registryAccess());
            var result = Config.CODEC.parse(ops, GsonHelper.parse(reader));
            if (result.isError()) {
                DoHy.LOGGER.error("Quetes de metier : fichier illisible, {}",
                        result.error().map(Object::toString).orElse("erreur inconnue"));
                return false;
            }
            Config read = result.getOrThrow();
            Map<String, Quest> quests = new LinkedHashMap<>();
            for (Quest quest : read.quests()) {
                String problem = problem(quest);
                if (problem != null) {
                    DoHy.LOGGER.warn("Quetes de metier : la quete {} est ignoree, {}", quest.id(), problem);
                } else if (quests.putIfAbsent(quest.id(), quest) != null) {
                    DoHy.LOGGER.warn("Quetes de metier : la quete {} est en double", quest.id());
                }
            }
            Map<String, Reward> rewards = new LinkedHashMap<>();
            for (Reward reward : read.tokens().rewards()) {
                if (reward.item().isPresent() && reward.stack().isEmpty()) {
                    DoHy.LOGGER.warn("Quetes de metier : la recompense {} est ignoree, objet inconnu {}", reward.id(),
                            reward.item().get());
                } else if (rewards.putIfAbsent(reward.id(), reward) != null) {
                    DoHy.LOGGER.warn("Quetes de metier : la recompense {} est en double", reward.id());
                }
            }
            loaded = new Loaded(read, java.util.Collections.unmodifiableMap(quests),
                    java.util.Collections.unmodifiableMap(rewards));
            DoHy.LOGGER.info("Quetes de metier : {} quetes, {} par jour, {} recompenses de jeton", quests.size(),
                    read.daily(), rewards.size());
            return true;
        } catch (Exception error) {
            DoHy.LOGGER.error("Quetes de metier : echec du chargement", error);
            return false;
        }
    }

    /** Ce qui empeche une quete de servir, ou {@code null}. */
    private static String problem(Quest quest) {
        if (quest.jobType() == null) {
            return "metier inconnu " + quest.job();
        }
        if (JobQuests.Kind.of(quest.type()) == null) {
            return "objectif inconnu " + quest.type();
        }
        if (quest.amount() <= 0) {
            return "quantite nulle";
        }
        boolean item = switch (quest.type()) {
            case "SMELT", "CRAFT", "GIVE", "FISH" -> true;
            default -> false;
        };
        if (item && stack(quest.target(), 1).isEmpty()) {
            return "objet inconnu " + quest.target();
        }
        return null;
    }
}
