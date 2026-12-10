package fr.atraxterra.dohy.nuclear.shelter;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/**
 * La densite reelle des blocs, en g/cm3 : c'est elle qui fait ecran au rayonnement (la masse
 * traversee, quel que soit le materiau).
 *
 * <p>Trouvee dans l'ordre : le nom du bloc, mot par mot (verre, beton, metaux, roches, terres, bois,
 * laine...), puis le son du bloc pour les blocs des autres mods. Les materiaux inventes prennent un
 * equivalent reel : le paladium est le palladium (12,0), le titane le titane (4,5) ; l'endium, le
 * findium et le trixium, qui n'en ont pas, sont mis au niveau du titane. Les blocs incomplets (dalles,
 * vitres, portes) ne comptent que pour leur forme : voir {@link Shelter}.
 */
final class Densities {

    /** Les metaux, par mot du nom (lead, block_lead, lead_block...). */
    private static final Map<String, Double> METALS = new LinkedHashMap<>();
    /** Les autres materiaux, par mot du nom, dans l'ordre ou on les cherche. */
    private static final Map<String, Double> WORDS = new LinkedHashMap<>();
    private static final Map<SoundType, Double> SOUNDS = new IdentityHashMap<>();
    private static final Map<Block, Double> CACHE = new IdentityHashMap<>();

    static {
        metal(11.34d, "lead");
        metal(19.25d, "tungsten", "wolfram");
        metal(7.85d, "steel");
        metal(7.87d, "iron");
        metal(8.96d, "copper");
        metal(19.3d, "gold");
        metal(10.49d, "silver");
        metal(7.29d, "tin");
        metal(7.13d, "zinc");
        metal(8.91d, "nickel");
        metal(2.70d, "aluminum", "aluminium");
        metal(4.51d, "titanium", "titane");
        metal(8.5d, "brass");
        metal(8.8d, "bronze");
        metal(19.1d, "uranium", "u233", "u235", "u238");
        metal(19.8d, "plutonium", "pu", "pu238", "pu239", "pu240", "pu241");
        metal(11.7d, "thorium");
        metal(20.45d, "neptunium");
        metal(9.2d, "polonium");
        metal(10.07d, "actinium");
        metal(13.7d, "americium");
        metal(1.85d, "beryllium");
        metal(2.34d, "boron");
        metal(0.53d, "lithium");
        metal(1.74d, "magnesium");
        metal(8.9d, "cobalt");
        metal(8.57d, "niobium");
        metal(16.69d, "tantalum");
        metal(22.59d, "osmium");
        metal(21.45d, "platinum");
        metal(12.02d, "palladium", "paladium");
        metal(6.52d, "zirconium");
        metal(7.01d, "neodymium");
        metal(7.19d, "chromium");
        metal(9.78d, "bismuth");
        metal(5.5d, "radium", "ra226");
        metal(8.0d, "cmb", "desh");
        // Les metaux inventes : le schrabidium de NTM est donne plus lourd que tout ; l'australium
        // ressemble a l'or ; l'endium, le findium et le trixium du PalaMod suivent le titane.
        metal(7.85d, "platemetal");
        metal(30.0d, "dineutronium");
        metal(10.0d, "starmetal");
        metal(25.0d, "schrabidium", "solinium");
        metal(15.0d, "schrabidate");
        metal(20.0d, "schraranium", "euphemium");
        metal(19.3d, "australium");
        metal(4.51d, "endium", "findium", "trixium");

        word(6.0d, "ducrete");
        word(2.4d, "obsidian");
        word(2.8d, "deepslate");
        word(2.7d, "blackstone");
        word(2.9d, "basalt");
        word(2.0d, "tuff");
        word(2.71d, "calcite");
        word(2.5d, "dripstone");
        word(2.65d, "granite", "diorite", "andesite", "quartz", "amethyst");
        word(2.6d, "prismarine", "magma");
        word(2.0d, "purpur", "netherrack", "terracotta");
        word(2.3d, "sandstone");
        word(2.4d, "cobblestone");
        word(2.65d, "stone");
        word(3.0d, "bedrock", "redstone");
        word(1.5d, "sculk", "coral", "dirt", "podzol", "mycelium", "farmland", "path", "soul");
        word(1.9d, "clay", "bone");
        word(1.8d, "gravel");
        word(1.6d, "sand");
        word(1.7d, "mud");
        word(0.92d, "ice");
        word(0.4d, "moss", "mushroom");
        word(0.5d, "pumpkin", "melon");
        // NTM, Create, AE2, Tinkers, Biomes O' Plenty : leurs pierres et materiaux de construction.
        word(2.3d, "asphalt", "tile");
        word(2.7d, "gneiss");
        word(8.1d, "cinnabar");
        word(3.5d, "meteor");
        word(8.0d, "dnt");
        word(3.0d, "depth");
        word(2.5d, "lightstone", "limestone", "asbestos");
        word(2.6d, "asurine", "crimsite", "ochrum", "scorchia", "veridium");
        word(1.5d, "scoria");
        // Les matieres radioactives de NTM : le corium (combustible fondu, fer et beton melanges), la
        // trinitite (sable vitrifie), les dechets vitrifies, le sol vitrifie des crateres, les retombees.
        word(8.0d, "corium");
        word(2.5d, "trinitite");
        word(2.75d, "vitrified", "sellafield");
        word(2.0d, "yellowcake");
        word(1.6d, "fallout");
        word(1.5d, "earth");
        word(2.2d, "seared", "scorched", "graphite");
        word(2.0d, "brimstone", "sulfur", "hazmat");
        word(2.1d, "saltpeter", "niter");
        word(2.8d, "slag");
        word(3.2d, "fluorite");
        word(2.65d, "fluix", "certus");
        word(1.6d, "sandbags");
        word(1.4d, "vinyl");
        word(1.3d, "bakelite");
        word(1.8d, "fiberglass");
        word(1.1d, "rubber", "coke", "resin");
        word(1.0d, "polymer", "froglight", "insulator");
        word(0.5d, "shroomlight");
        word(1.9d, "bricks", "brick");
        word(3.5d, "diamond");
        word(2.75d, "emerald");
        word(2.8d, "lapis");
        word(1.35d, "coal");
        word(15.0d, "netherite");
        word(4.0d, "debris");
        word(1.4d, "honey");
        word(1.1d, "slime");
        word(0.6d, "kelp");
        word(0.25d, "wool", "carpet");
        word(0.15d, "hay");
        word(0.1d, "leaves", "sponge", "scaffolding");
        word(0.01d, "cobweb");
        word(0.55d, "planks", "log", "wood", "stem", "hyphae", "bamboo", "bookshelf", "barrel", "chest", "ladder");
        // En dernier : un bloc de dechets nucleaires (waste_earth, waste_leaves, waste_log sont la terre,
        // les feuilles et le bois morts des zones irradiees, trouves plus haut).
        word(3.0d, "waste");

        sound(7.8d, SoundType.METAL, SoundType.ANVIL, SoundType.CHAIN, SoundType.COPPER, SoundType.NETHERITE_BLOCK);
        sound(2.5d, SoundType.STONE, SoundType.DEEPSLATE, SoundType.BASALT, SoundType.TUFF, SoundType.CALCITE,
                SoundType.GLASS, SoundType.AMETHYST);
        sound(0.55d, SoundType.WOOD, SoundType.BAMBOO_WOOD, SoundType.CHERRY_WOOD, SoundType.NETHER_WOOD);
        sound(0.25d, SoundType.WOOL);
        sound(1.8d, SoundType.GRAVEL);
        sound(1.6d, SoundType.SAND, SoundType.SOUL_SAND);
        sound(1.7d, SoundType.MUD);
        sound(0.4d, SoundType.SNOW);
        sound(0.2d, SoundType.POWDER_SNOW);
        sound(0.1d, SoundType.GRASS, SoundType.CROP);
        sound(1.1d, SoundType.SLIME_BLOCK);
        sound(1.4d, SoundType.HONEY_BLOCK);
    }

    private Densities() {
    }

    private static void metal(double density, String... names) {
        for (String name : names) {
            METALS.put(name, density);
        }
    }

    private static void word(double density, String... names) {
        for (String name : names) {
            WORDS.put(name, density);
        }
    }

    private static void sound(double density, SoundType... types) {
        for (SoundType type : types) {
            SOUNDS.put(type, density);
        }
    }

    /** Les tags ont change (rechargement des datapacks) : on recalcule. */
    static synchronized void clear() {
        CACHE.clear();
    }

    /** La densite du bloc de cet etat, en g/cm3 (sans son fluide). */
    static synchronized double of(BlockState state) {
        if (state.isAir()) {
            return 0.0d;
        }
        Block block = state.getBlock();
        Double known = CACHE.get(block);
        if (known == null) {
            known = compute(block, state);
            CACHE.put(block, known);
        }
        return known;
    }

    /**
     * La densite d'un fluide : l'eau 1,0, la lave (roche fondue) 2,6, le mercure 13,5, le corium fondu
     * 8,0, les autres comme l'eau.
     */
    static double fluid(FluidState fluid) {
        if (fluid.isEmpty()) {
            return 0.0d;
        }
        if (fluid.is(FluidTags.LAVA)) {
            return 2.6d;
        }
        String path = BuiltInRegistries.FLUID.getKey(fluid.getType()).getPath();
        return path.contains("mercury") ? 13.53d : path.contains("corium") ? 8.0d : 1.0d;
    }

    static double compute(Block block, BlockState state) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        Double named = byName(id.getPath());
        if (named != null) {
            return named;
        }
        Double heard = SOUNDS.get(state.getSoundType());
        return heard != null ? heard : 2.0d;
    }

    /** D'apres le nom seul ({@code null} s'il ne dit rien), mot par mot. */
    static Double byName(String path) {
        String[] words = path.split("_");
        if (has(words, "glass")) {
            // Le verre au plomb des cellules chaudes est plus lourd ; le verre au bore plus leger.
            return has(words, "lead") ? 4.5d : has(words, "boron") ? 2.2d : 2.5d;
        }
        if (has(words, "concrete")) {
            return has(words, "powder") ? 1.5d : 2.3d;
        }
        if (has(words, "ore")) {
            return has(words, "deepslate") ? 3.0d : has(words, "nether") ? 2.2d : 2.9d;
        }
        if (has(words, "snow")) {
            return has(words, "powder") ? 0.2d : has(words, "block") ? 0.4d : 0.3d;
        }
        if (has(words, "wet") && has(words, "sponge")) {
            return 0.9d;
        }
        if (has(words, "nether") && (has(words, "bricks") || has(words, "brick"))) {
            return 2.0d;
        }
        if (has(words, "end") && has(words, "stone")) {
            return 2.0d;
        }
        if (has(words, "grass") && has(words, "block")) {
            return 1.5d;
        }
        if (has(words, "fuel") && has(words, "block")) {
            // Un bloc de combustible : des pastilles d'oxyde (UO2, 11 g/cm3), pas du metal.
            return 11.0d;
        }
        for (String word : words) {
            Double metal = METALS.get(word);
            if (metal != null) {
                // Un bloc de minerai brut (raw_iron_block) est surtout de la roche ; une grille de
                // cuivre, surtout des trous.
                double density = has(words, "raw") ? Math.min(metal, 5.0d) : metal;
                return has(words, "grate") ? density * 0.4d : density;
            }
        }
        for (Map.Entry<String, Double> entry : WORDS.entrySet()) {
            if (has(words, entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static boolean has(String[] words, String word) {
        for (String candidate : words) {
            if (candidate.equals(word)) {
                return true;
            }
        }
        return false;
    }
}
