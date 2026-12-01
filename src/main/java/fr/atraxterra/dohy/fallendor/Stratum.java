package fr.atraxterra.dohy.fallendor;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;

/**
 * Les cinq strates des Grottes de Fallendor, de la surface vers le fond : leurs roches, leurs
 * lumieres, leurs ressources (plus rares en profondeur), leurs creatures et ce qu'il faut pour y
 * survivre. Le mur de fin d'une strate ne cede qu'a la pioche des dieux du niveau {@link #wall()}.
 */
public enum Stratum {

    PLAINE("Plaine", 5, Hazard.NONE, 56, 0xFF7BC96F, () -> Items.GRASS_BLOCK,
            rocks(w(Blocks.STONE, 50), w(Blocks.DIRT, 18), w(Blocks.COARSE_DIRT, 10), w(Blocks.ROOTED_DIRT, 10),
                    w(Blocks.MOSSY_COBBLESTONE, 12)),
            rocks(w(Blocks.GRASS_BLOCK, 60), w(Blocks.MOSS_BLOCK, 30), w(Blocks.COARSE_DIRT, 10)),
            Blocks.OCHRE_FROGLIGHT,
            rocks(w(Blocks.SHORT_GRASS, 70), w(Blocks.FERN, 16), w(Blocks.DANDELION, 7), w(Blocks.POPPY, 7)), 22,
            Blocks.HANGING_ROOTS, 4,
            List.of(w(Resource.COAL, 30), w(Resource.IRON, 26), w(Resource.REDSTONE, 14), w(Resource.XP_BUSH, 16),
                    w(Resource.GOLD, 9), w(Resource.AMETHYST, 5)),
            List.of(w("minecraft:zombie", 50), w("minecraft:spider", 30), w("minecraft:skeleton", 20))),
    PIERRE("Pierre", 15, Hazard.NONE, 52, 0xFFB8BCC6, () -> Items.STONE,
            rocks(w(Blocks.STONE, 52), w(Blocks.ANDESITE, 15), w(Blocks.COBBLESTONE, 12), w(Blocks.TUFF, 12),
                    w(Blocks.CALCITE, 9)),
            rocks(w(Blocks.STONE, 40), w(Blocks.COBBLESTONE, 28), w(Blocks.ANDESITE, 20),
                    w(Blocks.MOSSY_COBBLESTONE, 12)),
            Blocks.GLOWSTONE,
            rocks(w(Blocks.SHORT_GRASS, 100)), 0,
            Blocks.AIR, 0,
            List.of(w(Resource.COAL, 14), w(Resource.IRON, 20), w(Resource.REDSTONE, 13), w(Resource.GOLD, 16),
                    w(Resource.AMETHYST, 14), w(Resource.EMERALD, 5), w(Resource.GEODE, 9), w(Resource.XP_BUSH, 9)),
            List.of(w("minecraft:skeleton", 40), w("minecraft:zombie", 25), w("minecraft:spider", 20),
                    w("minecraft:creeper", 15))),
    TOXIQUE("Toxique", 30, Hazard.GAS, 48, 0xFF9BE34F, () -> Items.SLIME_BALL,
            rocks(w(Blocks.DEEPSLATE, 45), w(Blocks.COBBLED_DEEPSLATE, 15), w(Blocks.TUFF, 14), w(Blocks.SCULK, 10),
                    w(Blocks.GREEN_TERRACOTTA, 10), w(Blocks.LIME_TERRACOTTA, 6)),
            rocks(w(Blocks.MOSS_BLOCK, 40), w(Blocks.SCULK, 30), w(Blocks.GREEN_TERRACOTTA, 15),
                    w(Blocks.COBBLED_DEEPSLATE, 15)),
            Blocks.VERDANT_FROGLIGHT,
            rocks(w(Blocks.SHORT_GRASS, 70), w(Blocks.FERN, 30)), 14,
            Blocks.SPORE_BLOSSOM, 2,
            List.of(w(Resource.IRON, 8), w(Resource.REDSTONE, 6), w(Resource.GOLD, 11), w(Resource.AMETHYST, 17),
                    w(Resource.TITANE, 20), w(Resource.EMERALD, 8), w(Resource.DIAMOND, 9), w(Resource.GEODE, 13),
                    w(Resource.XP_BUSH, 8)),
            List.of(w("minecraft:bogged", 35), w("minecraft:cave_spider", 30), w("minecraft:slime", 20),
                    w("minecraft:witch", 15))),
    AQUATIQUE("Aquatique", 50, Hazard.WATER, 44, 0xFF4FB8FF, () -> Items.HEART_OF_THE_SEA,
            rocks(w(Blocks.PRISMARINE, 25), w(Blocks.DARK_PRISMARINE, 15), w(Blocks.DEEPSLATE, 25), w(Blocks.STONE, 15),
                    w(Blocks.CLAY, 10), w(Blocks.TUFF, 10)),
            rocks(w(Blocks.SAND, 40), w(Blocks.GRAVEL, 30), w(Blocks.CLAY, 20), w(Blocks.PRISMARINE, 10)),
            Blocks.SEA_LANTERN,
            rocks(w(Blocks.SEAGRASS, 85), w(Blocks.SEA_PICKLE, 15)), 18,
            Blocks.AIR, 0,
            List.of(w(Resource.GOLD, 8), w(Resource.AMETHYST, 10), w(Resource.TITANE, 14), w(Resource.EMERALD, 10),
                    w(Resource.DIAMOND, 14), w(Resource.PALADIUM, 20), w(Resource.FINDIUM, 8), w(Resource.GEODE, 16)),
            List.of(w("minecraft:drowned", 65), w("minecraft:guardian", 35))),
    VOLCANIQUE("Volcanique", 0, Hazard.HEAT, 40, 0xFFEF3826, () -> Items.MAGMA_BLOCK,
            rocks(w(Blocks.BLACKSTONE, 32), w(Blocks.BASALT, 25), w(Blocks.SMOOTH_BASALT, 15),
                    w(Blocks.MAGMA_BLOCK, 10), w(Blocks.NETHERRACK, 18)),
            rocks(w(Blocks.BLACKSTONE, 40), w(Blocks.BASALT, 20), w(Blocks.MAGMA_BLOCK, 15), w(Blocks.NETHERRACK, 25)),
            Blocks.SHROOMLIGHT,
            rocks(w(Blocks.CRIMSON_ROOTS, 100)), 0,
            Blocks.AIR, 0,
            List.of(w(Resource.TITANE, 8), w(Resource.DIAMOND, 12), w(Resource.PALADIUM, 14),
                    w(Resource.GREEN_PALADIUM, 14), w(Resource.FINDIUM, 14), w(Resource.TRIXIUM, 12),
                    w(Resource.INVOKER, 10), w(Resource.GEODE, 16)),
            List.of(w("minecraft:magma_cube", 35), w("minecraft:blaze", 35), w("minecraft:wither_skeleton", 30)));

    public static final int COUNT = 5;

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
    private final Block light;
    private final List<Weighted<Block>> plants;
    private final int plantChance;
    private final Block hanging;
    private final int hangingChance;
    private final List<Weighted<Resource>> resources;
    private final List<Weighted<String>> creatures;

    Stratum(String label, int wall, Hazard hazard, int target, int color, java.util.function.Supplier<Item> icon,
            List<Weighted<Block>> rock, List<Weighted<Block>> floor, Block light, List<Weighted<Block>> plants,
            int plantChance, Block hanging, int hangingChance, List<Weighted<Resource>> resources,
            List<Weighted<String>> creatures) {
        this.label = label;
        this.wall = wall;
        this.hazard = hazard;
        this.target = target;
        this.color = color;
        this.icon = icon;
        this.rock = rock;
        this.floor = floor;
        this.light = light;
        this.plants = plants;
        this.plantChance = plantChance;
        this.hanging = hanging;
        this.hangingChance = hangingChance;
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

    /** Une plante au sol, ou {@code null} : sous l'eau pour la strate aquatique. */
    BlockState plant(RandomSource random) {
        if (plantChance <= 0 || random.nextInt(100) >= plantChance) {
            return null;
        }
        BlockState state = state(pick(plants, random));
        if (state.getBlock() instanceof SeaPickleBlock) {
            state = state.setValue(SeaPickleBlock.PICKLES, 1 + random.nextInt(4));
        }
        return state;
    }

    /** Ce qui pend du plafond, ou {@code null}. */
    BlockState hanging(RandomSource random) {
        if (hangingChance <= 0 || random.nextInt(100) >= hangingChance) {
            return null;
        }
        return hanging.defaultBlockState();
    }

    /** Vrai pour la roche et le sol de la strate : la ou une ressource peut pousser. */
    boolean isRock(BlockState state) {
        Block block = state.getBlock();
        for (Weighted<Block> entry : rock) {
            if (entry.value() == block) {
                return true;
            }
        }
        for (Weighted<Block> entry : floor) {
            if (entry.value() == block) {
                return true;
            }
        }
        return block == Blocks.MOSS_BLOCK;
    }

    Resource resource(RandomSource random) {
        return pick(resources, random);
    }

    String creature(RandomSource random) {
        return pick(creatures, random);
    }

    /** Les ressources de la strate, pour les ecrans : « Charbon, Fer, ... ». */
    public List<String> resourceNames() {
        return resources.stream().map(entry -> entry.value().label()).toList();
    }

    private static BlockState state(Block block) {
        return block.defaultBlockState();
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

    private static <T> Weighted<T> w(T value, int weight) {
        return new Weighted<>(value, weight);
    }
}
