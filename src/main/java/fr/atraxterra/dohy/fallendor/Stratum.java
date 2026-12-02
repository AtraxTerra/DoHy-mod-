package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.palamod.dungeon.Dungeon;
import fr.atraxterra.dohy.palamod.dungeon.MobKind;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.Map;

import static fr.atraxterra.dohy.palamod.dungeon.Dungeon.MANELIOS;
import static fr.atraxterra.dohy.palamod.dungeon.Dungeon.NIMBRIA;
import static fr.atraxterra.dohy.palamod.dungeon.Dungeon.TALIKUS;
import static fr.atraxterra.dohy.palamod.dungeon.Dungeon.VITALYS;
import static fr.atraxterra.dohy.palamod.dungeon.MobKind.ASSASSIN;
import static fr.atraxterra.dohy.palamod.dungeon.MobKind.FLYING;
import static fr.atraxterra.dohy.palamod.dungeon.MobKind.MAGE;
import static fr.atraxterra.dohy.palamod.dungeon.MobKind.MELEE;
import static fr.atraxterra.dohy.palamod.dungeon.MobKind.RANGED;
import static fr.atraxterra.dohy.palamod.dungeon.MobKind.TANK;

/**
 * Les cinq strates des Grottes de Fallendor, de la surface vers le fond : leurs roches, leurs
 * lumieres, leurs ressources (plus rares en profondeur), leurs creatures et ce qu'il faut pour y
 * survivre. Le mur de fin d'une strate ne cede qu'a la pioche des dieux du niveau {@link #wall()}.
 *
 * <p>Chaque strate a les quatorze ressources de la plaine de la V13 (treize minerais et le buisson
 * d'XP ; la strate aquatique sans le buisson, qui ne pousse pas sous l'eau) : les siennes en
 * abondance, celles du fond tres rares en haut, celles du haut rares en bas. Les poids sont en
 * pour mille.
 */
public enum Stratum {

    PLAINE("Plaine", 5, Hazard.NONE, 120, 0xFF7BC96F, () -> Items.GRASS_BLOCK,
            rocks(w(Blocks.STONE, 50), w(Blocks.DIRT, 18), w(Blocks.COARSE_DIRT, 10), w(Blocks.ROOTED_DIRT, 10),
                    w(Blocks.MOSSY_COBBLESTONE, 12)),
            rocks(w(Blocks.GRASS_BLOCK, 60), w(Blocks.MOSS_BLOCK, 30), w(Blocks.COARSE_DIRT, 10)),
            rocks(w(Blocks.STONE, 40), w(Blocks.MOSSY_COBBLESTONE, 30), w(Blocks.MOSS_BLOCK, 20),
                    w(Blocks.COBBLESTONE, 10)),
            Blocks.OCHRE_FROGLIGHT,
            List.of(w(Resource.COAL, 285), w(Resource.IRON, 250), w(Resource.REDSTONE, 135), w(Resource.XP_BUSH, 155),
                    w(Resource.GOLD, 88), w(Resource.AMETHYST, 49), w(Resource.TITANE, 10), w(Resource.EMERALD, 8),
                    w(Resource.DIAMOND, 6), w(Resource.PALADIUM, 5), w(Resource.FINDIUM, 3), w(Resource.INVOKER, 2),
                    w(Resource.TRIXIUM, 2), w(Resource.GREEN_PALADIUM, 2)),
            List.of(mob(TALIKUS, MELEE, 50), mob(TALIKUS, RANGED, 30), mob(TALIKUS, ASSASSIN, 20))),
    PIERRE("Pierre", 15, Hazard.NONE, 110, 0xFFB8BCC6, () -> Items.STONE,
            rocks(w(Blocks.STONE, 52), w(Blocks.ANDESITE, 15), w(Blocks.COBBLESTONE, 12), w(Blocks.TUFF, 12),
                    w(Blocks.CALCITE, 9)),
            rocks(w(Blocks.STONE, 40), w(Blocks.COBBLESTONE, 28), w(Blocks.ANDESITE, 20),
                    w(Blocks.MOSSY_COBBLESTONE, 12), w(Blocks.GRAVEL, 0)),
            rocks(w(Blocks.DRIPSTONE_BLOCK, 60), w(Blocks.CALCITE, 15), w(Blocks.TUFF, 15), w(Blocks.STONE, 10)),
            Blocks.GLOWSTONE,
            List.of(w(Resource.COAL, 132), w(Resource.IRON, 189), w(Resource.REDSTONE, 123), w(Resource.XP_BUSH, 85),
                    w(Resource.GOLD, 151), w(Resource.AMETHYST, 132), w(Resource.TITANE, 20), w(Resource.EMERALD, 47),
                    w(Resource.DIAMOND, 12), w(Resource.PALADIUM, 8), w(Resource.FINDIUM, 5), w(Resource.INVOKER, 4),
                    w(Resource.TRIXIUM, 3), w(Resource.GREEN_PALADIUM, 3), w(Resource.GEODE, 86)),
            List.of(mob(NIMBRIA, MELEE, 40), mob(NIMBRIA, RANGED, 25), mob(NIMBRIA, ASSASSIN, 20),
                    mob(NIMBRIA, TANK, 15))),
    TOXIQUE("Toxique", 30, Hazard.GAS, 100, 0xFF9BE34F, () -> Items.SLIME_BALL,
            rocks(w(Blocks.DEEPSLATE, 45), w(Blocks.COBBLED_DEEPSLATE, 15), w(Blocks.TUFF, 14), w(Blocks.SCULK, 10),
                    w(Blocks.MOSSY_COBBLESTONE, 10), w(Blocks.PACKED_MUD, 6)),
            rocks(w(Blocks.MOSS_BLOCK, 40), w(Blocks.SCULK, 30), w(Blocks.MUD, 15), w(Blocks.COBBLED_DEEPSLATE, 15)),
            rocks(w(Blocks.DEEPSLATE, 35), w(Blocks.TUFF, 25), w(Blocks.MOSS_BLOCK, 25), w(Blocks.SCULK, 15)),
            Blocks.VERDANT_FROGLIGHT,
            List.of(w(Resource.COAL, 30), w(Resource.IRON, 75), w(Resource.REDSTONE, 56), w(Resource.XP_BUSH, 74),
                    w(Resource.GOLD, 103), w(Resource.AMETHYST, 159), w(Resource.TITANE, 187), w(Resource.EMERALD, 75),
                    w(Resource.DIAMOND, 84), w(Resource.PALADIUM, 15), w(Resource.FINDIUM, 8), w(Resource.INVOKER, 5),
                    w(Resource.TRIXIUM, 4), w(Resource.GREEN_PALADIUM, 4), w(Resource.GEODE, 121)),
            List.of(mob(NIMBRIA, ASSASSIN, 30), mob(TALIKUS, ASSASSIN, 25), mob(NIMBRIA, TANK, 25),
                    mob(TALIKUS, MAGE, 20))),
    AQUATIQUE("Aquatique", 50, Hazard.WATER, 90, 0xFF4FB8FF, () -> Items.HEART_OF_THE_SEA,
            rocks(w(Blocks.PRISMARINE, 25), w(Blocks.DARK_PRISMARINE, 15), w(Blocks.DEEPSLATE, 25), w(Blocks.STONE, 15),
                    w(Blocks.CLAY, 10), w(Blocks.TUFF, 10)),
            rocks(w(Blocks.SAND, 40), w(Blocks.GRAVEL, 30), w(Blocks.CLAY, 20), w(Blocks.PRISMARINE, 10),
                    w(Blocks.TUBE_CORAL_BLOCK, 0), w(Blocks.BRAIN_CORAL_BLOCK, 0), w(Blocks.BUBBLE_CORAL_BLOCK, 0),
                    w(Blocks.FIRE_CORAL_BLOCK, 0), w(Blocks.HORN_CORAL_BLOCK, 0)),
            rocks(w(Blocks.PRISMARINE, 45), w(Blocks.DARK_PRISMARINE, 30), w(Blocks.DEEPSLATE, 25)),
            Blocks.SEA_LANTERN,
            // pas de buisson d'XP : sous l'eau, il ne pousse pas
            List.of(w(Resource.COAL, 15), w(Resource.IRON, 25), w(Resource.REDSTONE, 20), w(Resource.GOLD, 73),
                    w(Resource.AMETHYST, 92), w(Resource.TITANE, 128), w(Resource.EMERALD, 91),
                    w(Resource.DIAMOND, 128), w(Resource.PALADIUM, 183), w(Resource.FINDIUM, 73),
                    w(Resource.INVOKER, 10), w(Resource.TRIXIUM, 8), w(Resource.GREEN_PALADIUM, 7),
                    w(Resource.GEODE, 147)),
            List.of(mob(MANELIOS, MELEE, 45), mob(MANELIOS, RANGED, 30), mob(MANELIOS, TANK, 25))),
    VOLCANIQUE("Volcanique", 0, Hazard.HEAT, 80, 0xFFEF3826, () -> Items.MAGMA_BLOCK,
            rocks(w(Blocks.BLACKSTONE, 34), w(Blocks.BASALT, 27), w(Blocks.SMOOTH_BASALT, 16),
                    w(Blocks.MAGMA_BLOCK, 5), w(Blocks.NETHERRACK, 18)),
            rocks(w(Blocks.BLACKSTONE, 40), w(Blocks.BASALT, 20), w(Blocks.NETHERRACK, 25), w(Blocks.MAGMA_BLOCK, 15),
                    w(Blocks.CRIMSON_NYLIUM, 0), w(Blocks.SOUL_SOIL, 0)),
            rocks(w(Blocks.BASALT, 48), w(Blocks.POLISHED_BASALT, 20), w(Blocks.BLACKSTONE, 26),
                    w(Blocks.MAGMA_BLOCK, 6)),
            Blocks.SHROOMLIGHT,
            List.of(w(Resource.COAL, 8), w(Resource.IRON, 12), w(Resource.REDSTONE, 10), w(Resource.XP_BUSH, 8),
                    w(Resource.GOLD, 15), w(Resource.AMETHYST, 12), w(Resource.TITANE, 74), w(Resource.EMERALD, 12),
                    w(Resource.DIAMOND, 111), w(Resource.PALADIUM, 129), w(Resource.FINDIUM, 129),
                    w(Resource.INVOKER, 92), w(Resource.TRIXIUM, 111), w(Resource.GREEN_PALADIUM, 129),
                    w(Resource.GEODE, 148)),
            List.of(mob(VITALYS, MELEE, 30), mob(VITALYS, RANGED, 25), mob(VITALYS, FLYING, 25),
                    mob(VITALYS, TANK, 20)));

    public static final int COUNT = 5;

    /** La part, en pour cent, d'une ressource principale de la strate (le contremaitre ne cite qu'elles). */
    private static final float MAIN_SHARE = 4.0f;

    /** Ce qui menace dans une strate, et ce qui en protege. */
    public enum Hazard {
        NONE("Sans equipement"),
        GAS("Masque a gaz et filtres"),
        WATER("Scaphandre et bouteilles d'oxygene"),
        HEAT("Combinaison thermique et cellules");

        private final String need;

        Hazard(String need) {
            this.need = need;
        }

        public String need() {
            return need;
        }
    }

    /** Un tirage pondere. */
    record Weighted<T>(T value, int weight) {
    }

    private final String label;
    private final int wall;
    private final Hazard hazard;
    private final int target;
    private final int color;
    private final java.util.function.Supplier<Item> icon;
    private final List<Weighted<Block>> rock;
    private final List<Weighted<Block>> floor;
    private final List<Weighted<Block>> form;
    private final Block light;
    private final List<Weighted<Resource>> resources;
    private final List<Weighted<Creature>> creatures;

    Stratum(String label, int wall, Hazard hazard, int target, int color, java.util.function.Supplier<Item> icon,
            List<Weighted<Block>> rock, List<Weighted<Block>> floor, List<Weighted<Block>> form, Block light,
            List<Weighted<Resource>> resources, List<Weighted<Creature>> creatures) {
        this.label = label;
        this.wall = wall;
        this.hazard = hazard;
        this.target = target;
        this.color = color;
        this.icon = icon;
        this.rock = rock;
        this.floor = floor;
        this.form = form;
        this.light = light;
        this.resources = resources;
        this.creatures = creatures;
    }

    public static Stratum of(int index) {
        return values()[Math.clamp(index, 0, COUNT - 1)];
    }

    public String label() {
        return label;
    }

    /** Le titre d'une strate : son numero et son nom, separes d'un point median. */
    public String title() {
        return (ordinal() + 1) + " \u00B7 " + label;
    }

    /**
     * Le nom de la strate dans l'ecran des strates de la V13 : « Les prairies enfouies » pour la
     * plaine (la capture du joueur) ; ceux des autres strates sont de DoHy, la configuration du
     * serveur de Paladium n'etant pas dans le jar.
     */
    public String heading() {
        return switch (this) {
            case PLAINE -> "Les prairies enfouies";
            case PIERRE -> "Les galeries de pierre";
            case TOXIQUE -> "Les marais toxiques";
            case AQUATIQUE -> "Les abysses noyees";
            case VOLCANIQUE -> "Le coeur de magma";
        };
    }

    /** Sa description sous ce nom ; celle de la plaine est de la V13, les autres de DoHy. */
    public String description() {
        return switch (this) {
            case PLAINE -> "Les prairies a l'entree des grottes. Minerais communs et creatures peu dangereuses.";
            case PIERRE ->
                    "De longues galeries de roche nue. Plus de fer et d'or, des emeraudes, les premieres geodes.";
            case TOXIQUE -> "Un air qui ronge les poumons sans masque a gaz. Titane, diamants et creatures venimeuses.";
            case AQUATIQUE -> "Des cavernes englouties : scaphandre et oxygene. Le paladium et le findium y dorment.";
            case VOLCANIQUE -> "Une fournaise ou rien ne survit sans combinaison. Trixium, invoker et paladium vert.";
        };
    }

    /** Le niveau de pioche des dieux (affiche) qui ouvre le mur de fin ; 0 pour la derniere strate. */
    public int wall() {
        return wall;
    }

    public Hazard hazard() {
        return hazard;
    }

    /** Les ressources en place a la fois. */
    public int target() {
        return target;
    }

    public int color() {
        return color;
    }

    public Item icon() {
        return icon.get();
    }

    /** Les minerais du jeu en ardoise des abimes, a partir de la strate toxique. */
    public boolean deepslate() {
        return ordinal() >= TOXIQUE.ordinal();
    }

    public String biome() {
        return "fallendor_" + name().toLowerCase(java.util.Locale.ROOT);
    }

    BlockState rock(RandomSource random) {
        return state(pick(rock, random));
    }

    BlockState floor(RandomSource random) {
        return state(pick(floor, random));
    }

    BlockState light() {
        return light.defaultBlockState();
    }

    /** La roche, le sol et les formations, d'apres un tirage deja fait (celui d'une case de la grotte). */
    BlockState rock(long roll) {
        return state(pick(rock, roll));
    }

    BlockState floor(long roll) {
        return state(pick(floor, roll));
    }

    BlockState form(long roll) {
        return state(pick(form, roll));
    }

    /** Le sol d'une zone, d'apres un bruit entre 0 et 1 : chaque sol couvre sa part de la strate. */
    BlockState floorZone(double unit) {
        int total = 0;
        for (Weighted<Block> entry : floor) {
            total += entry.weight();
        }
        return state(pick(floor, (long) Math.min(total - 1, Math.max(0, unit * total))));
    }

    /**
     * Vrai pour la roche, le sol et les formations de la strate (plaques comprises) : la ou une
     * ressource peut pousser.
     */
    boolean isRock(BlockState state) {
        Block block = state.getBlock();
        for (List<Weighted<Block>> list : List.of(rock, floor, form)) {
            for (Weighted<Block> entry : list) {
                if (entry.value() == block) {
                    return true;
                }
            }
        }
        return block == Blocks.MOSS_BLOCK;
    }

    Resource resource(RandomSource random) {
        return pick(resources, random);
    }

    Creature creature(RandomSource random) {
        return pick(creatures, random);
    }

    /** Les ressources principales de la strate (4 % et plus), des plus frequentes : « Charbon, Fer, ... ». */
    public List<String> resourceNames() {
        return resourceShares().stream().filter(entry -> entry.getValue() >= MAIN_SHARE)
                .map(entry -> entry.getKey().label()).toList();
    }

    /**
     * Les ressources et leur part (en pour cent, sur toutes celles de la strate), des plus frequentes aux
     * plus rares, comme la liste de l'ecran des strates de la V13.
     */
    public List<Map.Entry<Resource, Float>> resourceShares() {
        int total = Math.max(1, resources.stream().mapToInt(Weighted::weight).sum());
        return resources.stream().filter(entry -> entry.weight() > 0)
                .sorted(java.util.Comparator.comparingInt((Weighted<Resource> entry) -> entry.weight()).reversed())
                .map(entry -> Map.entry(entry.value(), entry.weight() * 100.0f / total)).toList();
    }

    /** Les creatures et leur chance, en pour cent. */
    public List<Map.Entry<Creature, Integer>> creatureChances() {
        return chances(creatures);
    }

    private static <T> List<Map.Entry<T, Integer>> chances(List<Weighted<T>> list) {
        int total = Math.max(1, list.stream().mapToInt(Weighted::weight).sum());
        return list.stream().filter(entry -> entry.weight() > 0)
                .map(entry -> Map.entry(entry.value(), Math.round(entry.weight() * 100.0f / total))).toList();
    }

    private static BlockState state(Block block) {
        return block.defaultBlockState();
    }

    private static <T> T pick(List<Weighted<T>> list, long roll) {
        int total = 0;
        for (Weighted<T> entry : list) {
            total += entry.weight();
        }
        int left = (int) Math.floorMod(roll, (long) Math.max(1, total));
        for (Weighted<T> entry : list) {
            left -= entry.weight();
            if (left < 0) {
                return entry.value();
            }
        }
        return list.getLast().value();
    }

    private static <T> T pick(List<Weighted<T>> list, RandomSource random) {
        int total = 0;
        for (Weighted<T> entry : list) {
            total += entry.weight();
        }
        int roll = random.nextInt(Math.max(1, total));
        for (Weighted<T> entry : list) {
            roll -= entry.weight();
            if (roll < 0) {
                return entry.value();
            }
        }
        return list.getLast().value();
    }

    @SafeVarargs
    private static List<Weighted<Block>> rocks(Weighted<Block>... entries) {
        return List.of(entries);
    }

    /** Une creature de Paladium : le monstre d'un donjon pour un type. */
    private static Weighted<Creature> mob(Dungeon dungeon, MobKind kind, int weight) {
        return w(new Creature(dungeon, kind), weight);
    }

    private static <T> Weighted<T> w(T value, int weight) {
        return new Weighted<>(value, weight);
    }
}
