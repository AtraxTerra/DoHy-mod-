package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.cow.AbstractCow;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * L'elevage, comme un joueur : « nourris les vaches » (deux par deux, elles font des petits), « tonds
 * les moutons », « trais les vaches », « ramasse les oeufs ». Il prend dans son sac ce qu'il faut (ce
 * que la bete mange, des cisailles, un seau) ; s'il ne l'a pas, il va d'abord le chercher dans les
 * coffres. Chaque bete d'un clic droit, l'objet en main : les memes regles que pour un joueur (une bete
 * qui vient d'avoir un petit ne remange pas tout de suite, un mouton tondu attend que sa laine repousse).
 * Jamais les betes du claim d'un autre.
 */
final class BotHerd extends BotErrand {

    enum Job {
        BREED, SHEAR, MILK, GATHER
    }

    /**
     * Une demande comprise : quoi faire, les mots des betes ou des objets (vide : tous), combien (0 : tous),
     * et si c'en est une a coup sur (« occupe-toi du champ » n'en est pas une).
     */
    record Request(Job job, List<String> words, int count, boolean sure) {
    }

    /** Ce qu'il prend d'abord dans un coffre. */
    private record Stop(BlockPos chest, Item item, int count) {
    }

    /** Une bete, et ce qu'il lui presente. */
    private record Step(Animal animal, Item item) {
    }

    private enum Phase {
        COLLECT, WORK, DROPS, DONE
    }

    /** Ou il cherche les betes et les objets, autour de son proprietaire. */
    static final double RADIUS = 16.0d;
    /** La portee de la main d'un joueur sur une bete, depuis ses yeux. */
    private static final double HAND = 3.0d;
    /** Vingt secondes pour rejoindre une bete (le tour de l'enclos, le portillon) ; apres, la suivante. */
    private static final int PATIENCE = 400;
    /** A cette distance d'une bete, il tient en main ce qu'elle mange. */
    private static final double SHOW = 6.0d;
    /** Huit secondes a montrer a manger par-dessus la barriere : la bete vient, ou il passe a la suivante. */
    private static final int LURE = 160;

    private static final Pattern BREED = Pattern.compile("^(?:nourris|nourrir|donne a manger (?:a|aux|au)"
            + "|fais (?:se )?reproduire|fais s'?accoupler|accouple|fais des bebes (?:a|aux|avec)) (.+)$");
    private static final Pattern CARE = Pattern.compile("^occupe toi (?:de la |de le |des |du |de )(.+)$");
    private static final Pattern SHEAR = Pattern.compile("^(?:tonds|tond|tondre)(?: (.+))?$");
    private static final Pattern MILK = Pattern.compile("^(?:trais|trait|traire)(?: (.+))?$");
    private static final Pattern MILK_FILL = Pattern.compile("^(?:remplis|va remplir|rapporte|ramene)(?: moi)? (.+?) de"
            + " lait$|^(?:va chercher|recupere|prends) du lait$");
    private static final Pattern GATHER = Pattern.compile("^(?:ramasse|ramasser|va ramasser|collecte|recupere)"
            + "(?: moi)? (les oeufs|(?:tout )?ce qui traine|les drops|le butin|le loot"
            + "|.+ (?:par terre|au sol|qui trainent?))$");
    /** « Ramasse la laine » : par terre s'il y en a ; sinon ce n'est pas pour lui (un coffre, un filon). */
    private static final Pattern GATHER_ANY = Pattern.compile("^(?:ramasse|ramasser|va ramasser)(?: moi)? (.+)$");
    private static final String NO_WAY = "Je n'arrive pas jusqu'aux betes : pas de chemin (un enclos sans"
            + " portillon ?).";
    private static final Pattern GROUND = Pattern.compile(" ?(?:par terre|au sol|qui trainent?|ce qui traine)$");
    /** « Les animaux », « le troupeau » : toutes les betes. */
    private static final Set<String> ALL = Set.of("animaux", "animal", "bete", "betes", "betail", "troupeau",
            "troupeaux", "monde", "bestiole", "bestioles", "elevage");
    private static final Set<String> NOISE = Set.of("couple", "couples", "paire", "paires", "tout", "tous", "toutes",
            "objet", "objets", "drops", "butin", "loot", "truc", "trucs", "chose", "choses");
    /** Les betes en francais, et ce qu'elles sont dans leur identifiant. */
    private static final Map<String, List<String>> SPECIES = species("vache=cow,mooshroom;veau=cow;mouton=sheep;"
            + "brebis=sheep;agneau=sheep;cochon=pig;porc=pig;porcelet=pig;poule=chicken;poulet=chicken;"
            + "coq=chicken;poussin=chicken;cheval=horse;chevaux=horse;ane=donkey;mule=mule;lapin=rabbit;"
            + "chevre=goat;loup=wolf;chien=wolf;chat=cat;abeille=bee;tortue=turtle;renard=fox;lama=llama;"
            + "chameau=camel;champimeuh=mooshroom;axolotl=axolotl;grenouille=frog;panda=panda;ocelot=ocelot;"
            + "renifleur=sniffer;tatou=armadillo;arpenteur=strider;hoglin=hoglin;perroquet=parrot");

    private static Map<String, List<String>> species(String data) {
        Map<String, List<String>> map = new HashMap<>();
        for (String entry : data.split(";")) {
            int equal = entry.indexOf('=');
            map.put(entry.substring(0, equal), List.of(entry.substring(equal + 1).split(",")));
        }
        return map;
    }

    // -- Comprendre (le texte nettoye) -----------------------------------------------------------------------------

    /** La demande dans ces mots, ou null : ce n'en est pas une. */
    static Request understand(String cleaned) {
        String text = BotStock.spaced(cleaned);
        Matcher match = GATHER.matcher(text);
        if (match.matches()) {
            String what = GROUND.matcher(match.group(1)).replaceAll("").trim();
            return new Request(Job.GATHER, named(what), 0, true);
        }
        match = GATHER_ANY.matcher(text);
        if (match.matches() && !match.group(1).contains(" dans ") && !match.group(1).contains(" sur ")) {
            List<String> words = named(match.group(1));
            if (!words.isEmpty()) {
                return new Request(Job.GATHER, words, 0, false);
            }
        }
        match = BREED.matcher(text);
        boolean sure = match.matches();
        if (!sure) {
            match = CARE.matcher(text);
        }
        if (match.matches()) {
            String rest = match.group(1);
            if (rest.equals("toi") || rest.equals("moi") || rest.startsWith("toi ") || rest.startsWith("moi ")) {
                return null;
            }
            BotWords.Wish wish = BotWords.parse(rest);
            boolean couples = rest.contains("couple") || rest.contains("paire");
            return new Request(Job.BREED, named(rest), couples ? wish.count() * 2 : wish.count(), sure);
        }
        match = SHEAR.matcher(text);
        if (match.matches()) {
            String rest = match.group(1) == null ? "" : match.group(1);
            return new Request(Job.SHEAR, named(rest), BotWords.parse(rest).count(), true);
        }
        match = MILK.matcher(text);
        if (match.matches()) {
            String rest = match.group(1) == null ? "" : match.group(1);
            return new Request(Job.MILK, named(rest), BotWords.parse(rest).count(), true);
        }
        match = MILK_FILL.matcher(text);
        if (match.matches()) {
            int count = match.group(1) == null ? 1 : BotWords.parse(match.group(1)).count();
            return new Request(Job.MILK, List.of(), count, match.group(1) != null);
        }
        return null;
    }

    /** Pour l'IA : la tache, et ses mots a elle (« vaches », « 2 », « oeufs »). */
    static Request of(Job job, String argument) {
        String text = BotStock.spaced(BotTalk.clean(argument));
        BotWords.Wish wish = BotWords.parse(text);
        boolean couples = text.contains("couple") || text.contains("paire");
        return new Request(job, named(text), couples ? wish.count() * 2 : wish.count(), true);
    }

    /** Les mots des betes (ou des objets) : sans les nombres, les articles, « couples », « les animaux ». */
    private static List<String> named(String text) {
        List<String> words = new ArrayList<>();
        for (String word : BotWords.parse(text).words()) {
            String single = BotWords.singular(word);
            if (ALL.contains(word) || ALL.contains(single)) {
                return List.of();
            }
            if (!NOISE.contains(word) && !NOISE.contains(single)) {
                words.add(word);
            }
        }
        return words;
    }

    /** Ces mots designent-ils cette bete (« vaches », « moutons », son nom, son identifiant) ? */
    private static boolean named(Animal animal, List<String> words) {
        if (words.isEmpty()) {
            return true;
        }
        String path = BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()).getPath();
        Set<String> tokens = new HashSet<>(List.of(path.split("[^a-z0-9]+")));
        for (String token : PlayerBots.plain(animal.getType().getDescription().getString()).split("[^a-z0-9]+")) {
            tokens.add(token);
            tokens.add(BotWords.singular(token));
        }
        for (String word : words) {
            String single = BotWords.singular(word);
            if (tokens.contains(word) || tokens.contains(single)) {
                return true;
            }
            for (String english : SPECIES.getOrDefault(word, SPECIES.getOrDefault(single, List.of()))) {
                if (tokens.contains(english)) {
                    return true;
                }
            }
        }
        return false;
    }

    // -- La demande -----------------------------------------------------------------------------------------------

    private final Job job;
    private final Vec3 center;
    private final List<Stop> stops;
    private final List<Step> steps;
    /** Ce qu'il ramasse par terre (la laine qu'il vient de tondre, les oeufs). */
    private final Predicate<ItemStack> wanted;
    private final Map<Item, Integer> before = new HashMap<>();
    private final Set<Integer> ignored = new HashSet<>();
    private Phase phase;
    private int index;
    private int wait;
    /** Depuis quand il montre a manger a une bete qu'il ne peut pas rejoindre (0 : il ne le fait pas). */
    private int lure;
    /** Une bete appelee n'est pas venue : il n'attend plus les autres. */
    private boolean deaf;
    private int pause;
    private int done;
    /** Les betes qu'il n'a pas pu rejoindre : pas de chemin jusque-la. */
    private int unreached;
    /** Il reste par terre de quoi ramasser, la ou il ne va pas (sur une barriere, de l'autre cote). */
    private boolean stranded;
    private boolean served;
    private int linger;
    private ItemEntity pickup;
    private int dropsAge;
    /** Depuis quand il n'a rien ramasse de plus. */
    private int dropsIdle;
    /** Depuis quand il est tout pres de ce qu'il veut ramasser, sans l'avoir. */
    private int beside;
    /** Il en reste par terre, et plus de place dans son sac. */
    private boolean full;

    private BotHerd(BotPlayer bot, ServerLevel level, Job job, Vec3 center, List<Stop> stops, List<Step> steps,
                    Predicate<ItemStack> wanted) {
        // trois minutes, et de quoi faire le tour d'un grand troupeau (dix minutes au plus)
        super(bot, level, Math.min(12000, 3600 + 200 * steps.size()));
        this.job = job;
        this.center = center;
        this.stops = stops;
        this.steps = steps;
        this.wanted = wanted;
        this.phase = !stops.isEmpty() ? Phase.COLLECT : job == Job.GATHER ? Phase.DROPS : Phase.WORK;
        if (job == Job.SHEAR) {
            // la laine qu'il va faire tomber, pas ce qui trainait deja par terre (« ramasse » est pour cela)
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area(center), ItemEntity::isAlive)) {
                ignored.add(item.getId());
            }
        }
        for (int slot = 0; slot < BotGear.BAG; slot++) {
            ItemStack stack = bot.getInventory().getItem(slot);
            if (!stack.isEmpty()) {
                before.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
    }

    /**
     * La course pour cette demande ; null s'il n'y a rien a faire (il dit pourquoi). {@code handled} faux :
     * ce n'etait pas une demande pour lui (« occupe-toi du champ »), on laisse parler le reste.
     */
    static BotHerd plan(BotBrain brain, BotPlayer bot, ServerLevel level, ServerPlayer owner, Request request,
                        boolean[] handled) {
        handled[0] = true;
        Vec3 center = owner.level() == level ? owner.position() : bot.position();
        AABB area = area(center);
        if (request.job() == Job.GATHER) {
            return gather(brain, bot, level, request, center, area, handled);
        }
        List<Animal> animals = new ArrayList<>(level.getEntitiesOfClass(Animal.class, area, animal -> animal.isAlive()
                && named(animal, request.words()) && ClaimProtection.allows(bot, level, animal.blockPosition())));
        animals.sort((a, b) -> Double.compare(a.distanceToSqr(bot), b.distanceToSqr(bot)));
        if (animals.isEmpty()) {
            if (!request.sure()) {
                handled[0] = false;
                return null;
            }
            brain.say(request.words().isEmpty() ? "Je ne vois pas de betes par ici."
                    : "Je ne vois pas de \"" + String.join(" ", request.words()) + "\" par ici.", true);
            return null;
        }
        List<BlockPos> chests = BotFetch.sources(bot, level, brain.home(), owner);
        return switch (request.job()) {
            case BREED -> breed(brain, bot, level, request, center, animals, chests);
            case SHEAR -> shear(brain, bot, level, request, center, animals, chests);
            default -> milk(brain, bot, level, request, center, animals, chests, handled);
        };
    }

    private static BotHerd breed(BotBrain brain, BotPlayer bot, ServerLevel level, Request request, Vec3 center,
                                 List<Animal> animals, List<BlockPos> chests) {
        Map<EntityType<?>, List<Animal>> ready = new LinkedHashMap<>();
        for (Animal animal : animals) {
            if (animal.getAge() == 0 && animal.canFallInLove() && !animal.isInLove()) {
                ready.computeIfAbsent(animal.getType(), type -> new ArrayList<>()).add(animal);
            }
        }
        List<Stop> stops = new ArrayList<>();
        List<Step> steps = new ArrayList<>();
        MutableComponent hungry = Component.empty();
        MutableComponent fed = Component.empty();
        int left = request.count() > 0 ? request.count() : Integer.MAX_VALUE;
        for (Map.Entry<EntityType<?>, List<Animal>> entry : ready.entrySet()) {
            // deux par deux : une bete nourrie seule ne fait pas de petit
            int pairs = Math.min(entry.getValue().size(), left) / 2 * 2;
            if (pairs < 2) {
                continue;
            }
            Animal sample = entry.getValue().getFirst();
            int slot = BotGear.find(bot, sample::isFood);
            Item food = slot >= 0 ? bot.getInventory().getItem(slot).getItem() : null;
            int have = food == null ? 0 : BotGear.count(bot, food);
            if (have < pairs) {
                Stop stop = stock(level, chests, food == null ? sample::isFood : stack -> stack.is(bot.getInventory()
                        .getItem(slot).getItem()), pairs - have);
                if (stop != null && (food == null || stop.item() == food)) {
                    stops.add(stop);
                    food = stop.item();
                    have += stop.count();
                }
            }
            pairs = Math.min(pairs, have) / 2 * 2;
            if (food == null || pairs < 2) {
                hungry.append(hungry.getSiblings().isEmpty() ? "" : ", ").append(entry.getKey().getDescription());
                continue;
            }
            for (Animal animal : entry.getValue().subList(0, pairs)) {
                steps.add(new Step(animal, food));
            }
            fed.append(fed.getSiblings().isEmpty() ? "" : ", ").append(entry.getKey().getDescription())
                    .append(" x" + pairs);
            left -= pairs;
        }
        if (steps.isEmpty()) {
            if (!hungry.getSiblings().isEmpty()) {
                brain.say(Component.literal("Je n'ai rien de ce qu'elles mangent, ni sur moi ni dans les coffres : ")
                        .append(hungry).append("."), true);
            } else {
                brain.say("Aucune bete n'est prete a faire des petits : il en faut deux adultes de la meme espece, qui "
                        + "n'en ont pas eu depuis cinq minutes.", true);
            }
            return null;
        }
        brain.say(Component.literal("Je les nourris, deux par deux : ").append(fed).append("."), true);
        return new BotHerd(bot, level, Job.BREED, center, stops, steps, stack -> false);
    }

    private static BotHerd shear(BotBrain brain, BotPlayer bot, ServerLevel level, Request request, Vec3 center,
                                 List<Animal> animals, List<BlockPos> chests) {
        List<Animal> woolly = new ArrayList<>();
        for (Animal animal : animals) {
            // sans dire quoi : les moutons (tondre un champimeuh en ferait une vache)
            if (animal instanceof Shearable shearable && shearable.readyForShearing()
                    && (animal instanceof Sheep || !request.words().isEmpty())
                    && (request.count() <= 0 || woolly.size() < request.count())) {
                woolly.add(animal);
            }
        }
        if (woolly.isEmpty()) {
            brain.say("Rien a tondre par ici : les moutons sont deja tondus, ou trop jeunes.", true);
            return null;
        }
        List<Stop> stops = new ArrayList<>();
        int slot = BotGear.find(bot, stack -> stack.getItem() instanceof ShearsItem);
        Item shears = slot >= 0 ? bot.getInventory().getItem(slot).getItem() : null;
        if (shears == null) {
            Stop stop = stock(level, chests, stack -> stack.getItem() instanceof ShearsItem, 1);
            if (stop == null) {
                brain.say("Il me faut des cisailles : je n'en ai pas, et il n'y en a pas dans les coffres.", true);
                return null;
            }
            stops.add(stop);
            shears = stop.item();
        }
        List<Step> steps = new ArrayList<>();
        for (Animal animal : woolly) {
            steps.add(new Step(animal, shears));
        }
        brain.say(Component.literal("Je vais tondre : ").append(woolly.getFirst().getType().getDescription())
                .append(" x" + woolly.size() + "."), true);
        return new BotHerd(bot, level, Job.SHEAR, center, stops, steps, stack -> true);
    }

    private static BotHerd milk(BotBrain brain, BotPlayer bot, ServerLevel level, Request request, Vec3 center,
                                List<Animal> animals, List<BlockPos> chests, boolean[] handled) {
        List<Animal> dairy = new ArrayList<>();
        for (Animal animal : animals) {
            if ((animal instanceof AbstractCow || animal instanceof Goat) && !animal.isBaby()) {
                dairy.add(animal);
            }
        }
        if (dairy.isEmpty()) {
            if (!request.sure()) {
                handled[0] = false;
                return null;
            }
            brain.say("Je ne vois ni vache ni chevre a traire par ici.", true);
            return null;
        }
        List<Stop> stops = new ArrayList<>();
        int have = BotGear.count(bot, Items.BUCKET);
        int buckets = request.count() > 0 ? request.count() : Math.max(1, have);
        if (have < buckets) {
            Stop stop = stock(level, chests, stack -> stack.is(Items.BUCKET), buckets - have);
            if (stop != null) {
                stops.add(stop);
                have += stop.count();
            }
        }
        buckets = Math.min(buckets, have);
        if (buckets <= 0) {
            brain.say("Il me faut un seau vide : je n'en ai pas, et il n'y en a pas dans les coffres.", true);
            return null;
        }
        List<Step> steps = new ArrayList<>();
        for (int index = 0; index < buckets; index++) {
            steps.add(new Step(dairy.get(index % dairy.size()), Items.BUCKET));
        }
        brain.say("Je vais traire : " + buckets + (buckets > 1 ? " seaux." : " seau."), true);
        return new BotHerd(bot, level, Job.MILK, center, stops, steps, stack -> false);
    }

    private static BotHerd gather(BotBrain brain, BotPlayer bot, ServerLevel level, Request request, Vec3 center,
                                  AABB area, boolean[] handled) {
        List<String> words = request.words();
        Predicate<ItemStack> wanted = words.isEmpty() ? stack -> true
                : stack -> !Double.isNaN(BotWords.score(words, stack.getItem()));
        int found = level.getEntitiesOfClass(ItemEntity.class, area, item -> item.isAlive()
                && wanted.test(item.getItem()) && !BotRecover.tracked(item)
                && ClaimProtection.allows(bot, level, item.blockPosition())).size();
        if (found == 0) {
            if (!request.sure()) {
                handled[0] = false;
                return null;
            }
            brain.say(words.isEmpty() ? "Rien ne traine par terre ici."
                    : "Je ne vois pas de \"" + String.join(" ", words) + "\" par terre ici.", true);
            return null;
        }
        brain.say("Je ramasse ce qui traine.", true);
        return new BotHerd(bot, level, Job.GATHER, center, List.of(), List.of(), wanted);
    }

    /** Ou il cherche : seize blocs autour de ce point, six en hauteur. */
    private static AABB area(Vec3 center) {
        return new AABB(BlockPos.containing(center)).inflate(RADIUS, 6.0d, RADIUS);
    }

    /** Le premier coffre qui a de quoi : l'objet, et combien y prendre. */
    private static Stop stock(ServerLevel level, List<BlockPos> chests, Predicate<ItemStack> wanted, int count) {
        for (BlockPos chest : chests) {
            for (Map.Entry<ItemResource, Integer> entry : BotChests.contents(level, chest).entrySet()) {
                if (wanted.test(entry.getKey().toStack(1))) {
                    return new Stop(chest, entry.getKey().getItem(), Math.min(count, entry.getValue()));
                }
            }
        }
        return null;
    }

    // -- La course --------------------------------------------------------------------------------------------------

    @Override
    Component doing() {
        return Component.literal(switch (job) {
            case BREED -> "Je nourris les betes.";
            case SHEAR -> "Je tonds les moutons.";
            case MILK -> "Je trais.";
            case GATHER -> "Je ramasse ce qui traine.";
        });
    }

    @Override
    protected boolean tick(BotBrain brain) {
        switch (phase) {
            case COLLECT -> collect(brain);
            case WORK -> work(brain);
            case DROPS -> drops(brain);
            default -> {
                return false;
            }
        }
        return phase != Phase.DONE;
    }

    /** Ce qui lui manque (de quoi les nourrir, des cisailles, un seau), pris d'abord au coffre. */
    private void collect(BotBrain brain) {
        if (served) {
            if (--linger <= 0) {
                BotChests.close(bot);
                served = false;
                index++;
            }
            return;
        }
        if (index >= stops.size()) {
            index = 0;
            phase = Phase.WORK;
            brain.nav().forgetFailures();
            return;
        }
        Stop stop = stops.get(index);
        Reach reach = approach(brain, stop.chest());
        if (reach == Reach.WALKING) {
            return;
        }
        if (reach == Reach.STUCK || !BotWork.storage(level, stop.chest())
                || !BotChests.usable(bot, level, stop.chest())) {
            index++;
            return;
        }
        BotChests.open(bot, level, stop.chest());
        int missing = stop.count();
        for (ItemResource resource : BotChests.contents(level, stop.chest()).keySet()) {
            if (missing > 0 && resource.is(stop.item())) {
                missing -= BotChests.take(bot, level, stop.chest(), resource, missing);
            }
        }
        served = true;
        linger = LINGER;
    }

    /**
     * Une bete apres l'autre : il la rejoint, lui presente l'objet, d'un clic droit. Il faut l'avoir a
     * portee de main et la voir, comme un joueur : par-dessus une barriere, oui ; a travers un mur, non
     * (il fait le tour, par le portillon).
     */
    private void work(BotBrain brain) {
        if (pause > 0) {
            pause--;
            return;
        }
        if (index >= steps.size()) {
            if (job == Job.SHEAR) {
                phase = Phase.DROPS;
                brain.nav().forgetFailures();
            } else {
                finish(brain);
            }
            return;
        }
        Step step = steps.get(index);
        Animal animal = step.animal();
        if (!animal.isAlive() || animal.level() != level || !ready(step)) {
            // partie, ou deja servie par quelqu'un d'autre
            next(brain);
            return;
        }
        Vec3 aim = sight(animal);
        if (aim == null) {
            join(brain, step);
            return;
        }
        brain.nav().stop();
        if (present(animal, step.item(), aim)) {
            done++;
        }
        next(brain);
    }

    /**
     * Vers la bete. Pas de chemin jusqu'a elle (un enclos sans portillon) : ce qu'elle mange, il le lui
     * montre par-dessus la barriere et lui laisse le temps de venir, comme on appelle une vache avec du ble ;
     * des cisailles ou un seau n'attirent personne, il passe a la suivante.
     */
    private void join(BotBrain brain, Step step) {
        Animal animal = step.animal();
        if (bot.tickCount % 20 == 0) {
            fr.atraxterra.dohy.DoHy.LOGGER.info("dohy-shots: herd {} #{} bot {} bete {} dist {} echecs {} wait {} lure {} main {}", job, index,
                    bot.position(), animal.position(), String.format("%.2f", Math.sqrt(bot.distanceToSqr(animal))),
                    brain.nav().failures(), wait, lure, bot.getMainHandItem());
        }
        if (lure > 0) {
            bot.lookAt(EntityAnchorArgument.Anchor.EYES, animal.getEyePosition());
            if (++lure > LURE) {
                // elle ne viendra pas (un mur entre eux) : les suivantes, il ne les appelle plus
                deaf = true;
                unreached++;
                next(brain);
            } else if (lure % 20 == 0) {
                // elle a bouge : il la suit le long de la barriere (et si un chemin s'est ouvert, il y va)
                brain.nav().moveTo(animal.position(), 1.0d, false);
                if (brain.nav().failures() == 0) {
                    lure = 0;
                }
            }
            return;
        }
        brain.nav().moveTo(animal.position(), 1.0d, false);
        if (job == Job.BREED) {
            // a quelques pas, il lui montre ce qu'il apporte : elle vient a lui (a la barriere, s'il est
            // dehors) ; de loin, non : il ne promene pas tout le troupeau derriere lui
            if (bot.distanceToSqr(animal) <= SHOW * SHOW) {
                hold(step.item());
            } else {
                BotGear.holdWeapon(bot);
            }
        }
        if (++wait > PATIENCE) {
            unreached++;
            next(brain);
        } else if (brain.nav().failures() >= 3) {
            if (job == Job.BREED && !deaf && hold(step.item())) {
                lure = 1;
            } else {
                unreached++;
                next(brain);
            }
        }
    }

    private void next(BotBrain brain) {
        brain.nav().forgetFailures();
        index++;
        wait = 0;
        lure = 0;
        pause = 6;
    }

    /** L'objet dans sa main ; faux s'il ne l'a plus. */
    private boolean hold(Item item) {
        int slot = BotGear.find(bot, stack -> stack.is(item));
        if (slot < 0) {
            return false;
        }
        BotGear.select(bot, BotGear.toHotbar(bot, slot, 6));
        return true;
    }

    /**
     * Le point de la bete qu'il peut toucher : a portee de main depuis ses yeux, et rien entre les deux
     * qui arrete la main d'un joueur. Null : trop loin, ou cachee.
     */
    private Vec3 sight(Animal animal) {
        Vec3 eye = bot.getEyePosition();
        AABB box = animal.getBoundingBox();
        Vec3 middle = box.getCenter();
        // son flanc, puis son dos au plus pres de lui (par-dessus une barriere, c'est le dos qu'on touche)
        Vec3 back = new Vec3(Mth.clamp(eye.x, box.minX + 0.05d, box.maxX - 0.05d), box.maxY - 0.05d,
                Mth.clamp(eye.z, box.minZ + 0.05d, box.maxZ - 0.05d));
        for (Vec3 point : new Vec3[]{middle, back, new Vec3(middle.x, box.maxY - 0.05d, middle.z)}) {
            if (eye.distanceToSqr(point) <= HAND * HAND && clear(eye, point)) {
                return point;
            }
        }
        return null;
    }

    /**
     * Rien entre ces deux points qui arrete un clic : le contour des blocs (une barriere fait un bloc de
     * haut pour la main, on nourrit par-dessus), sauf ce qu'on traverse (l'herbe, les fleurs).
     */
    private boolean clear(Vec3 from, Vec3 to) {
        return BlockGetter.traverseBlocks(from, to, level, (world, pos) -> {
            BlockState state = world.getBlockState(pos);
            if (state.isAir() || state.getCollisionShape(world, pos).isEmpty()) {
                return null;
            }
            return state.getShape(world, pos).clip(from, to, pos) == null ? null : Boolean.FALSE;
        }, world -> Boolean.TRUE);
    }

    /** La bete veut-elle encore de ce qu'il lui apporte ? */
    private boolean ready(Step step) {
        Animal animal = step.animal();
        return switch (job) {
            case BREED -> animal.getAge() == 0 && animal.canFallInLove() && !animal.isInLove();
            case SHEAR -> animal instanceof Shearable shearable && shearable.readyForShearing();
            default -> !animal.isBaby();
        };
    }

    /** L'objet en main, un clic droit sur la bete ; vrai si elle l'a pris (nourrie, tondue, traite). */
    private boolean present(Animal animal, Item item, Vec3 aim) {
        if (!hold(item)) {
            return false;
        }
        bot.lookAt(EntityAnchorArgument.Anchor.EYES, aim);
        int milk = BotGear.count(bot, Items.MILK_BUCKET);
        ItemStack shown = bot.getMainHandItem().copy();
        InteractionResult result = bot.interactOn(animal, InteractionHand.MAIN_HAND, aim);
        fr.atraxterra.dohy.DoHy.LOGGER.info("dohy-shots: herd {} #{} geste sur {} avec {} -> {} (bot {}, vise {}, a {})", job, index,
                animal.getType().getDescriptionId(), shown, result, bot.position(), aim,
                String.format("%.2f", Math.sqrt(bot.getEyePosition().distanceToSqr(aim))));
        bot.swing(InteractionHand.MAIN_HAND, true);
        bot.getInventory().setChanged();
        return switch (job) {
            case BREED -> animal.isInLove();
            case SHEAR -> animal instanceof Shearable shearable && !shearable.readyForShearing();
            case MILK -> BotGear.count(bot, Items.MILK_BUCKET) > milk;
            default -> result.consumesAction();
        };
    }

    /**
     * Ce qui est tombe (la laine, les oeufs) : il marche dessus pour le ramasser, le plus proche d'abord.
     * Vingt secondes sans rien ramasser de plus, il s'en tient la.
     */
    private void drops(BotBrain brain) {
        dropsAge++;
        if (pickup != null && !pickup.isAlive()) {
            pickup = null;
            dropsIdle = 0;
        }
        if (++dropsIdle > 400) {
            finish(brain);
            return;
        }
        if (pickup == null) {
            double nearest = Double.MAX_VALUE;
            full = false;
            // pas les affaires d'un joueur tombe (elles ont leur course a elles)
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, area(center), item -> item.isAlive()
                    && wanted.test(item.getItem()) && !ignored.contains(item.getId())
                    && !BotRecover.tracked(item) && ClaimProtection.allows(bot, level, item.blockPosition()))) {
                if (BotGear.room(bot, item.getItem()) <= 0) {
                    full = true;
                    continue;
                }
                double distance = bot.distanceToSqr(item);
                if (distance < nearest) {
                    nearest = distance;
                    pickup = item;
                }
            }
            if (pickup == null) {
                // la laine met un instant a tomber
                if (dropsAge > 30) {
                    finish(brain);
                }
                return;
            }
            // un autre objet, un autre chemin : les echecs du precedent ne comptent pas
            brain.nav().forgetFailures();
            beside = 0;
        }
        if (bot.tickCount % 20 == 0) {
            fr.atraxterra.dohy.DoHy.LOGGER.info("dohy-shots: herd ramasse {} a {} bot {} echecs {}", pickup.getItem(), pickup.position(),
                    bot.position(), brain.nav().failures());
        }
        brain.nav().moveTo(pickup.position(), 0.3d, false);
        // contre une barriere, la laine est « dans » le bloc de la barriere : le chemin s'arrete a cote, et
        // d'a cote on la ramasse. Tout pres sans l'avoir (elle est de l'autre cote d'un mur) : trois secondes ;
        // de loin, sans chemin qui s'en approche : il la laisse
        double dx = pickup.getX() - bot.getX();
        double dz = pickup.getZ() - bot.getZ();
        boolean near = dx * dx + dz * dz <= 2.0d * 2.0d;
        if (!near) {
            beside = 0;
        }
        if (near ? ++beside > 60 : brain.nav().failures() >= 6) {
            ignored.add(pickup.getId());
            stranded = true;
            pickup = null;
            brain.nav().forgetFailures();
            brain.nav().stop();
        }
    }

    /** Ce qu'il a fait, et ce que ca lui a rapporte (« mets-les dans le coffre » ensuite). */
    private void finish(BotBrain brain) {
        phase = Phase.DONE;
        brain.nav().stop();
        fr.atraxterra.dohy.DoHy.LOGGER.info("dohy-shots: herd {} fini : faits {}, pas rejoints {}, etapes {}", job, done, unreached, steps.size());
        Map<Item, Integer> gained = new LinkedHashMap<>();
        for (int slot = 0; slot < BotGear.BAG; slot++) {
            ItemStack stack = bot.getInventory().getItem(slot);
            if (!stack.isEmpty() && !gained.containsKey(stack.getItem())) {
                int more = BotGear.count(bot, stack.getItem()) - before.getOrDefault(stack.getItem(), 0);
                if (more > 0) {
                    gained.put(stack.getItem(), more);
                }
            }
        }
        // ce qu'il est alle chercher au coffre pour le faire (les cisailles, le ble) n'est pas ce qu'il rapporte
        for (Stop stop : stops) {
            gained.remove(stop.item());
        }
        BotGear.holdWeapon(bot);
        MutableComponent text;
        // rien de fait, et des betes qu'il n'a pas pu rejoindre : c'est le chemin, pas elles
        boolean blocked = done == 0 && unreached > 0;
        switch (job) {
            case BREED -> text = Component.literal(blocked ? NO_WAY : done == 0 ? "Elles n'en ont pas voulu."
                    : "C'est fait : " + done + (done > 1 ? " betes nourries" : " bete nourrie")
                    + (done > 1 ? ", les petits arrivent." : "."));
            case SHEAR -> text = Component.literal(blocked ? NO_WAY : done == 0 ? "Je n'ai pu en tondre aucun."
                    : "C'est fait : " + done + (done > 1 ? " tondus." : " tondu."));
            case MILK -> text = Component.literal(blocked ? NO_WAY : done == 0 ? "Je n'ai pas reussi a traire."
                    : "C'est fait.");
            default -> text = Component.literal(!gained.isEmpty() ? "C'est ramasse."
                    : stranded ? "Je n'arrive pas jusque-la : pas de chemin." : "Je n'ai rien pu ramasser.");
        }
        if (done > 0 && unreached > 0) {
            text.append(" Je n'ai pas pu en rejoindre " + (unreached > 1 ? unreached + "." : "une."));
        }
        if (job != Job.BREED && !gained.isEmpty()) {
            text.append(" J'ai : ").append(BotStock.labels(gained)).append(".");
            brain.recent(gained);
        }
        if (full) {
            text.append(" Mon sac est plein : il en reste par terre.");
        } else if (stranded && (job != Job.GATHER || !gained.isEmpty())) {
            text.append(" Il en reste par terre, la ou je n'arrive pas.");
        }
        brain.say(text, true);
        brain.soon();
    }

    @Override
    void cancel(BotBrain brain) {
        BotGear.holdWeapon(bot);
        super.cancel(brain);
    }
}
