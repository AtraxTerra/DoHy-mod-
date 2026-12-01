package fr.atraxterra.dohy.palamod.yggdrasil;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.job.Job;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.BufferedReader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * L'arbre des maitrises et le cristal, dans {@code data/dohy/yggdrasil.json}. Comme dans Yggdrasil
 * ({@code YggdrasilBranchConfig}, {@code YggdrasilNodeConfig}, {@code CrystalConfig}) : des voies,
 * chacune ses noeuds (place sur l'ecran, prix en gemmes, parents, prerequis, valeurs), le prix d'une
 * reinitialisation, et le cristal (cible, fenetre, compte a rebours, evenements). Lu au demarrage
 * du monde : l'equilibrage se change sans recompiler ({@code docs/BALANCE.md}).
 */
public final class MasteryConfig {

    private static final Identifier LOCATION = Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "yggdrasil.json");

    /** « #8FB8FF » : une couleur opaque. */
    static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(raw -> {
        String hex = raw.startsWith("#") ? raw.substring(1) : raw;
        try {
            return DataResult.success(0xFF000000 | Integer.parseInt(hex, 16));
        } catch (NumberFormatException error) {
            return DataResult.error(() -> "couleur illisible : " + raw);
        }
    }, color -> String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF));

    static final Codec<Job> JOB = Codec.STRING.comapFlatMap(raw -> {
        Job job = Job.byKey(raw);
        return job == null ? DataResult.error(() -> "metier inconnu : " + raw) : DataResult.success(job);
    }, Job::key);

    /** Un prerequis : un niveau de metier ({@code YggdrasilRequirement}). */
    public record Requirement(Job job, int level) {
        static final Codec<Requirement> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                JOB.fieldOf("job").forGetter(Requirement::job),
                Codec.intRange(0, 1000).fieldOf("level").forGetter(Requirement::level)
        ).apply(instance, Requirement::new));
    }

    /**
     * Un noeud de l'arbre.
     *
     * @param tier    le palier, de 1 a 5 : la forme du noeud (losange, carre au 4, etoile au 5)
     * @param x       sa place sur l'ecran, en unites de la maquette, le coeur en 0, 0
     * @param parents il suffit d'en avoir debloque un ; aucun : il part du coeur
     * @param values  ses bonus ({@code job_xp.miner}, {@code contract.money}...), qui s'additionnent
     */
    public record Node(String id, String name, String description, Identifier icon, int tier, int x, int y, int price,
                       List<String> parents, List<Requirement> requirements, Map<String, Double> values) {
        static final Codec<Node> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Node::id),
                Codec.STRING.fieldOf("name").forGetter(Node::name),
                Codec.STRING.optionalFieldOf("description", "").forGetter(Node::description),
                Identifier.CODEC.optionalFieldOf("icon", Identifier.withDefaultNamespace("amethyst_shard"))
                        .forGetter(Node::icon),
                Codec.intRange(1, 5).optionalFieldOf("tier", 1).forGetter(Node::tier),
                Codec.INT.fieldOf("x").forGetter(Node::x),
                Codec.INT.fieldOf("y").forGetter(Node::y),
                Codec.intRange(0, 10000).fieldOf("price").forGetter(Node::price),
                Codec.STRING.listOf().optionalFieldOf("parents", List.of()).forGetter(Node::parents),
                Requirement.CODEC.listOf().optionalFieldOf("requirements", List.of()).forGetter(Node::requirements),
                Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("values", Map.of())
                        .forGetter(Node::values)
        ).apply(instance, Node::new));

        public double value(String key) {
            Double value = values.get(key);
            return value == null ? 0.0d : value;
        }
    }

    /** Une voie : un metier, sa couleur, ses noeuds. */
    public record Branch(String id, String name, int color, Identifier icon, List<Node> nodes) {
        static final Codec<Branch> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Branch::id),
                Codec.STRING.fieldOf("name").forGetter(Branch::name),
                COLOR.optionalFieldOf("color", 0xFFC38BFF).forGetter(Branch::color),
                Identifier.CODEC.optionalFieldOf("icon", Identifier.withDefaultNamespace("amethyst_shard"))
                        .forGetter(Branch::icon),
                Node.CODEC.listOf().optionalFieldOf("nodes", List.of()).forGetter(Branch::nodes)
        ).apply(instance, Branch::new));
    }

    /** Le coeur de l'arbre, au milieu de l'ecran. */
    public record Core(String name, Identifier icon) {
        static final Core FALLBACK = new Core("Coeur des maitrises", Identifier.withDefaultNamespace("amethyst_cluster"));
        static final Codec<Core> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.optionalFieldOf("name", FALLBACK.name()).forGetter(Core::name),
                Identifier.CODEC.optionalFieldOf("icon", FALLBACK.icon()).forGetter(Core::icon)
        ).apply(instance, Core::new));
    }

    /**
     * D'ou viennent les gemmes : les niveaux de metier, les paliers de donjon conquis, les gardiens
     * vaincus (les {@code bossVictories} premieres victoires de chaque metier).
     */
    public record Gems(int levelsPerGem, int paliersPerGem, int bossGems, int bossVictories) {
        static final Gems FALLBACK = new Gems(5, 10, 2, 10);
        static final Codec<Gems> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, 1000).optionalFieldOf("levels_per_gem", 5).forGetter(Gems::levelsPerGem),
                Codec.intRange(0, 1000).optionalFieldOf("paliers_per_gem", 10).forGetter(Gems::paliersPerGem),
                Codec.intRange(0, 1000).optionalFieldOf("boss_gems", 2).forGetter(Gems::bossGems),
                Codec.intRange(0, 1000).optionalFieldOf("boss_victories", 10).forGetter(Gems::bossVictories)
        ).apply(instance, Gems::new));
    }

    /**
     * La reinitialisation ({@code YggdrasilResetConfig}) : les {@code free} premieres sont gratuites,
     * puis {@code price} dollars, multiplies par {@code growth} a chaque fois, jusqu'a {@code maxPrice}.
     * {@code limit} : le nombre de reinitialisations permises (0 : sans limite).
     */
    public record Reset(int limit, int free, long price, double growth, long maxPrice) {
        static final Reset FALLBACK = new Reset(0, 1, 25_000L, 2.0d, 1_600_000L);
        static final Codec<Reset> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, 1000).optionalFieldOf("limit", 0).forGetter(Reset::limit),
                Codec.intRange(0, 1000).optionalFieldOf("free", 1).forGetter(Reset::free),
                Codec.LONG.optionalFieldOf("price", 25_000L).forGetter(Reset::price),
                Codec.DOUBLE.optionalFieldOf("growth", 2.0d).forGetter(Reset::growth),
                Codec.LONG.optionalFieldOf("max_price", 1_600_000L).forGetter(Reset::maxPrice)
        ).apply(instance, Reset::new));

        /** Le prix de la prochaine reinitialisation, apres {@code resets} deja faites. */
        public long priceAfter(int resets) {
            if (resets < free) {
                return 0L;
            }
            double value = price * Math.pow(Math.max(1.0d, growth), resets - free);
            return Math.max(0L, Math.min(maxPrice, Math.round(Math.min(value, (double) Long.MAX_VALUE / 4))));
        }
    }

    /**
     * Un evenement du cristal ({@code CrystalEventConfig}).
     *
     * @param growth   la pousse au pot du botaniste, multipliee
     * @param mutation des points de chance de mutation en plus (0,03 : trois points)
     * @param jobXp    l'XP de metier, multipliee
     * @param gems     les gemmes donnees a chaque joueur connecte pendant l'eveil
     */
    public record Event(String id, String name, String description, int color, int weight, int duration,
                        double growth, double mutation, double jobXp, int gems) {
        static final Codec<Event> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Event::id),
                Codec.STRING.fieldOf("name").forGetter(Event::name),
                Codec.STRING.optionalFieldOf("description", "").forGetter(Event::description),
                COLOR.optionalFieldOf("color", 0xFFC38BFF).forGetter(Event::color),
                Codec.intRange(0, 1_000_000).optionalFieldOf("weight", 1).forGetter(Event::weight),
                Codec.intRange(1, 24 * 60).optionalFieldOf("duration", 20).forGetter(Event::duration),
                Codec.DOUBLE.optionalFieldOf("growth", 1.0d).forGetter(Event::growth),
                Codec.DOUBLE.optionalFieldOf("mutation", 0.0d).forGetter(Event::mutation),
                Codec.DOUBLE.optionalFieldOf("job_xp", 1.0d).forGetter(Event::jobXp),
                Codec.intRange(0, 10000).optionalFieldOf("gems", 0).forGetter(Event::gems)
        ).apply(instance, Event::new));
    }

    /**
     * Le cristal.
     *
     * @param target    la charge pour s'eveiller, plus {@code perPlayer} par joueur connecte
     * @param spill     la charge d'une gemme depensee pour la premiere fois
     * @param trickle   un point de charge par joueur connecte, toutes les {@code trickle} minutes (0 : aucun)
     * @param from      l'heure (Paris) a partir de laquelle il peut s'eveiller ; {@code to}, jusqu'a laquelle
     * @param countdown la surcharge, en secondes ; {@code broadcasts}, ses annonces
     * @param cooldown  le repos apres un eveil, en minutes
     */
    public record Crystal(int target, int perPlayer, double spill, int trickle, int from, int to, int countdown,
                          List<Integer> broadcasts, int cooldown, int maxPerDay, List<Event> events) {
        static final Crystal FALLBACK = new Crystal(40, 10, 1.0d, 3, 12, 24, 120, List.of(60, 30, 10, 5), 30, 3,
                List.of());
        static final Codec<Crystal> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(1, 1_000_000).optionalFieldOf("target", 40).forGetter(Crystal::target),
                Codec.intRange(0, 1_000_000).optionalFieldOf("per_player", 10).forGetter(Crystal::perPlayer),
                Codec.DOUBLE.optionalFieldOf("spill", 1.0d).forGetter(Crystal::spill),
                Codec.intRange(0, 1440).optionalFieldOf("trickle_minutes", 3).forGetter(Crystal::trickle),
                Codec.intRange(0, 24).optionalFieldOf("from", 12).forGetter(Crystal::from),
                Codec.intRange(0, 24).optionalFieldOf("to", 24).forGetter(Crystal::to),
                Codec.intRange(0, 3600).optionalFieldOf("countdown", 120).forGetter(Crystal::countdown),
                Codec.INT.listOf().optionalFieldOf("broadcasts", List.of(60, 30, 10, 5)).forGetter(Crystal::broadcasts),
                Codec.intRange(0, 1440).optionalFieldOf("cooldown", 30).forGetter(Crystal::cooldown),
                Codec.intRange(0, 100).optionalFieldOf("max_per_day", 3).forGetter(Crystal::maxPerDay),
                Event.CODEC.listOf().optionalFieldOf("events", List.of()).forGetter(Crystal::events)
        ).apply(instance, Crystal::new));

        /** La charge pour s'eveiller avec ce nombre de joueurs connectes. */
        public int targetFor(int players) {
            return Math.max(1, target + perPlayer * Math.max(0, players));
        }

        /** L'evenement de cet identifiant, ou {@code null}. */
        public Event event(String id) {
            for (Event event : events) {
                if (event.id().equals(id)) {
                    return event;
                }
            }
            return null;
        }
    }

    private record Config(Core core, Gems gems, Reset reset, List<Branch> branches, Crystal crystal) {
        static final Config FALLBACK = new Config(Core.FALLBACK, Gems.FALLBACK, Reset.FALLBACK, List.of(),
                Crystal.FALLBACK);
        static final Codec<Config> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Core.CODEC.optionalFieldOf("core", Core.FALLBACK).forGetter(Config::core),
                Gems.CODEC.optionalFieldOf("gems", Gems.FALLBACK).forGetter(Config::gems),
                Reset.CODEC.optionalFieldOf("reset", Reset.FALLBACK).forGetter(Config::reset),
                Branch.CODEC.listOf().optionalFieldOf("branches", List.of()).forGetter(Config::branches),
                Crystal.CODEC.optionalFieldOf("crystal", Crystal.FALLBACK).forGetter(Config::crystal)
        ).apply(instance, Config::new));
    }

    /** La configuration lue et ses index : un noeud par identifiant, et sa voie. */
    private record Loaded(Config config, Map<String, Node> nodes, Map<String, Branch> branchOf, int total) {
        static final Loaded FALLBACK = new Loaded(Config.FALLBACK, Map.of(), Map.of(), 0);
    }

    private static volatile Loaded loaded = Loaded.FALLBACK;

    private MasteryConfig() {
    }

    public static Core core() {
        return loaded.config().core();
    }

    public static Gems gems() {
        return loaded.config().gems();
    }

    public static Reset reset() {
        return loaded.config().reset();
    }

    public static List<Branch> branches() {
        return loaded.config().branches();
    }

    public static Crystal crystal() {
        return loaded.config().crystal();
    }

    /** Le noeud de cet identifiant, ou {@code null}. */
    public static Node node(String id) {
        return loaded.nodes().get(id);
    }

    /** La voie d'un noeud, ou {@code null}. */
    public static Branch branchOf(String id) {
        return loaded.branchOf().get(id);
    }

    /** Le nombre de noeuds de l'arbre. */
    public static int total() {
        return loaded.total();
    }

    /** L'icone : l'objet nomme, ou un eclat d'amethyste. */
    public static ItemStack icon(Identifier id) {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(id);
        return new ItemStack(item.isPresent() && item.get() != Items.AIR ? item.get() : Items.AMETHYST_SHARD);
    }

    static boolean load(MinecraftServer server) {
        var resource = server.getResourceManager().getResource(LOCATION);
        if (resource.isEmpty()) {
            DoHy.LOGGER.error("Maitrises introuvables : data/{}/{}", LOCATION.getNamespace(), LOCATION.getPath());
            return false;
        }
        try (BufferedReader reader = resource.get().openAsReader()) {
            var result = Config.CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(reader));
            if (result.isError()) {
                DoHy.LOGGER.error("Maitrises illisibles : {}", result.error().map(Object::toString).orElse("erreur inconnue"));
                return false;
            }
            Config read = result.getOrThrow();
            Map<String, Node> nodes = new HashMap<>();
            Map<String, Branch> branchOf = new HashMap<>();
            for (Branch branch : read.branches()) {
                for (Node node : branch.nodes()) {
                    if (nodes.putIfAbsent(node.id(), node) != null) {
                        DoHy.LOGGER.warn("Maitrises : le noeud {} est en double, le second est ignore", node.id());
                        continue;
                    }
                    branchOf.put(node.id(), branch);
                }
            }
            Set<String> warned = new HashSet<>();
            for (Node node : nodes.values()) {
                for (String parent : node.parents()) {
                    if (!nodes.containsKey(parent) && warned.add(node.id() + ">" + parent)) {
                        DoHy.LOGGER.warn("Maitrises : le noeud {} a un parent inconnu, {}", node.id(), parent);
                    }
                }
                if (BuiltInRegistries.ITEM.getOptional(node.icon()).isEmpty()) {
                    DoHy.LOGGER.warn("Maitrises : icone inconnue {} pour {}", node.icon(), node.id());
                }
            }
            loaded = new Loaded(read, Map.copyOf(nodes), Map.copyOf(branchOf), nodes.size());
            DoHy.LOGGER.info("Maitrises : {} voies, {} noeuds, {} evenements du cristal", read.branches().size(),
                    nodes.size(), read.crystal().events().size());
            return true;
        } catch (Exception error) {
            DoHy.LOGGER.error("Echec du chargement des maitrises", error);
            return false;
        }
    }
}
