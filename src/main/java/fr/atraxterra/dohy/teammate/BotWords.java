package fr.atraxterra.dohy.teammate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.atraxterra.dohy.DoHy;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;
import net.neoforged.fml.jarcontents.JarContents;
import net.neoforged.neoforgespi.language.IModInfo;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ce que son proprietaire lui demande, en francais : « 10 fer », « du pain », « une epee en
 * diamant », « une pile de pierre », « tout le charbon ». D'abord le nombre, puis l'objet, choisi
 * parmi ceux qu'il a sous la main (les coffres, son sac). Un objet se reconnait a son nom francais
 * (les traductions du mod pour ses objets, celles de chaque mod installe pour les siens, un petit
 * dictionnaire pour ceux de Minecraft), a son nom dans la langue du serveur, et a son identifiant
 * ({@code iron_ingot}). Un bloc (« le four », « le tiroir », « l'inscripteur ») se reconnait de meme.
 */
final class BotWords {

    /** Ce qui est demande : le nombre (0 : pas dit), en piles, tout, et les mots de l'objet. */
    record Wish(int count, int stacks, boolean all, List<String> words) {

        /** Combien en apporter, pour un objet qui s'empile par {@code max} (une pile sans nombre). */
        int amount(int max) {
            if (all) {
                return Integer.MAX_VALUE;
            }
            if (stacks > 0) {
                return stacks * max;
            }
            return count > 0 ? count : max;
        }

        /** Le nombre a-t-il ete dit (une demande precise) ? */
        boolean precise() {
            return all || stacks > 0 || count > 0;
        }

        String text() {
            return String.join(" ", words);
        }
    }

    /** Les mots qui ne designent pas l'objet : le verbe, les articles, la politesse. */
    private static final Set<String> STOP = Set.of("apporte", "apportes", "apporter", "apportez", "ramene",
            "ramenes", "ramener", "donne", "donnes", "donner", "file", "passe", "moi", "m", "me", "nous", "toi",
            "te", "t", "du", "de", "des", "d", "la", "le", "les", "l", "en", "a", "au", "aux", "stp", "svp", "s",
            "il", "plait", "plais", "pour", "mon", "ma", "mes", "ton", "ta", "tes", "son", "sa", "ses", "et",
            "avec", "va", "vas", "chercher", "cherche", "prends", "prend", "faut", "veux", "voudrais", "besoin",
            "j", "ai", "dans", "ici", "vite", "merci", "please", "bring", "get", "of", "the", "some", "peux",
            "tu", "pourrais", "y", "un", "une", "peu", "quelques", "encore", "autre", "autres");
    /** Les nombres en lettres. */
    private static final Map<String, Integer> NUMBERS = Map.ofEntries(Map.entry("un", 1), Map.entry("une", 1),
            Map.entry("deux", 2), Map.entry("trois", 3), Map.entry("quatre", 4), Map.entry("cinq", 5),
            Map.entry("six", 6), Map.entry("sept", 7), Map.entry("huit", 8), Map.entry("neuf", 9),
            Map.entry("dix", 10), Map.entry("onze", 11), Map.entry("douze", 12), Map.entry("treize", 13),
            Map.entry("quatorze", 14), Map.entry("quinze", 15), Map.entry("seize", 16), Map.entry("vingt", 20),
            Map.entry("trente", 30), Map.entry("quarante", 40), Map.entry("cinquante", 50),
            Map.entry("soixante", 60), Map.entry("cent", 100));
    private static final Set<String> STACKS = Set.of("pile", "piles", "stack", "stacks", "stak");
    private static final Set<String> ALL = Set.of("tout", "tous", "toute", "toutes");
    /** Des mots qui ne se mettent pas au singulier en otant le s. */
    private static final Set<String> INVARIABLE = Set.of("bois", "gris", "souris", "lapis", "mais", "noix", "os",
            "pois", "radis", "anis", "glas", "tapis", "croix", "brebis", "fois", "jus", "plus", "dos", "bras");
    /** « A manger » : la nourriture la plus nourrissante qu'il a sous la main. */
    static final Set<String> FOOD = Set.of("manger", "nourriture", "bouffe", "repas");
    /** « Une arme » : la meilleure epee. */
    static final Set<String> WEAPON = Set.of("arme");

    /** Les mots francais des objets courants, et ce qu'ils sont dans les identifiants (en anglais). */
    private static final Map<String, List<String>> WORDS = words("fer=iron;or=gold;cuivre=copper;diamant=diamond;"
            + "emeraude=emerald;charbon=coal,charcoal;netherite=netherite;lapis=lapis;redstone=redstone;"
            + "quartz=quartz;amethyste=amethyst;obsidienne=obsidian;pierre=stone,cobblestone;roche=stone;"
            + "galet=cobblestone;pave=cobblestone;taillee=cobblestone,chiseled,cut;terre=dirt;sable=sand;"
            + "gravier=gravel;argile=clay;brique=brick,bricks;verre=glass;vitre=pane;laine=wool;tapis=carpet;"
            + "beton=concrete;cuite=terracotta;bois=log,wood,planks;buche=log;tronc=log;planche=planks;"
            + "chene=oak;bouleau=birch;sapin=spruce;epicea=spruce;acajou=jungle;jungle=jungle;acacia=acacia;"
            + "cerisier=cherry;paletuvier=mangrove;bambou=bamboo;escalier=stairs;dalle=slab;mur=wall;porte=door;"
            + "trappe=trapdoor;barriere=fence;portillon=gate;echelle=ladder;panneau=sign;torche=torch;"
            + "flambeau=torch;lanterne=lantern;lampe=lamp;bougie=candle;coffre=chest;tonneau=barrel;baril=barrel;"
            + "four=furnace;etabli=crafting;enclume=anvil;lit=bed;epee=sword;pioche=pickaxe;hache=axe;"
            + "pelle=shovel;houe=hoe;arc=bow;arbalete=crossbow;fleche=arrow;bouclier=shield;casque=helmet;"
            + "plastron=chestplate;jambiere=leggings;botte=boots;seau=bucket;eau=water;lave=lava;lait=milk;"
            + "pain=bread;pomme=apple;doree=golden;dore=golden;carotte=carrot;patate=potato;boeuf=beef;"
            + "steak=beef;poulet=chicken;porc=porkchop;cotelette=porkchop;mouton=mutton;lapin=rabbit;morue=cod;"
            + "cabillaud=cod;saumon=salmon;poisson=cod,salmon,fish;cuit=cooked;ble=wheat;graine=seeds;"
            + "betterave=beetroot;citrouille=pumpkin;pasteque=melon;melon=melon;sucre=sugar;canne=cane,rod;"
            + "cacao=cocoa;gateau=cake;biscuit=cookie;cookie=cookie;tarte=pie;soupe=stew,soup;ragout=stew;"
            + "champignon=mushroom;baie=berries;miel=honey;os=bone;ficelle=string;fil=string;plume=feather;"
            + "cuir=leather;poudre=powder,dust;poudrecanon=gunpowder;perle=pearl;oeil=eye;yeux=eye;ender=ender;"
            + "slime=slime;boule=ball;toile=cobweb;baton=stick,rod;blaze=blaze;livre=book;papier=paper;"
            + "carte=map;boussole=compass;horloge=clock;oeuf=egg;neige=snow,snowball;glace=ice;silex=flint;"
            + "selle=saddle;laisse=lead;bouteille=bottle;potion=potion;fleur=flower;pousse=sapling;"
            + "feuille=leaves;cactus=cactus;nenuphar=lily;vigne=vine;tnt=tnt;rail=rail;wagonnet=minecart;"
            + "bateau=boat;lingot=ingot;pepite=nugget;minerai=ore;brut=raw;bloc=block;eclat=shard;"
            + "rouge=red;bleu=blue;vert=green;jaune=yellow;blanc=white;blanche=white;noir=black,dark;"
            + "noire=black;orange=orange;rose=pink;violet=purple;gris=gray;marron=brown;cyan=cyan;"
            + "peche=fishing;glowstone=glowstone;lumineuse=glowstone;emeraudes=emerald;verrue=wart;"
            + "nether=nether;prismarine=prismarine;sculk=sculk;cristal=crystal;fusee=rocket;feu=fire;"
            + "artifice=firework;charge=charge;tete=head;crane=skull;diamants=diamond;xp=experience;"
            + "experience=experience;enchante=enchanted;totem=totem;elytre=elytra;trident=trident;"
            + "tiroir=drawer,drawers;caisse=crate;fourneau=furnace;hautfourneau=blast;fumoir=smoker;"
            + "alambic=brewing;entonnoir=hopper;distributeur=dispenser;dropper=dropper;composteur=composter;"
            + "broyeur=grinder,crusher,pulverizer,shredder,millstone;concasseur=crusher;presse=press;"
            + "inscripteur=inscriber;chargeur=charger;depot=depot;bassin=basin;reservoir=tank;cuve=vat,tank;"
            + "silo=silo;centrifugeuse=centrifuge;assembleur=assembler;generateur=generator;scie=saw;"
            + "melangeur=mixer;meule=millstone,grindstone;etagere=shelf;bibliotheque=bookshelf;"
            + "coffrefort=vault,safe;cachette=stash;palette=pallet;machine=machine;foreuse=drill;"
            + "pompe=pump;convoyeur=conveyor;tapis=belt,carpet;casier=locker;armoire=cabinet,wardrobe");
    /** Un seul mot, et plusieurs objets possibles : lequel il apporte d'abord. */
    private static final Map<String, List<String>> FIRST = words("fer=iron_ingot,raw_iron,iron_nugget,iron_block,"
            + "iron_ore;or=gold_ingot,raw_gold,gold_nugget,gold_block,gold_ore;cuivre=copper_ingot,raw_copper,"
            + "copper_block,copper_ore;diamant=diamond,diamond_block,diamond_ore;emeraude=emerald,emerald_block;"
            + "charbon=coal,charcoal,coal_block;netherite=netherite_ingot,netherite_scrap,netherite_block;"
            + "lapis=lapis_lazuli,lapis_block;redstone=redstone,redstone_block;quartz=quartz,quartz_block;"
            + "amethyste=amethyst_shard,amethyst_block;bois=oak_log,spruce_log,birch_log,jungle_log,acacia_log,"
            + "dark_oak_log,mangrove_log,cherry_log,pale_oak_log,oak_planks,spruce_planks,birch_planks;"
            + "planche=oak_planks,spruce_planks,birch_planks,jungle_planks,acacia_planks,dark_oak_planks,"
            + "mangrove_planks,cherry_planks,pale_oak_planks,bamboo_planks;buche=oak_log,spruce_log,birch_log,"
            + "jungle_log,acacia_log,dark_oak_log,mangrove_log,cherry_log,pale_oak_log;pierre=cobblestone,stone,"
            + "cobbled_deepslate;roche=stone,cobblestone;terre=dirt;sable=sand;gravier=gravel;verre=glass;"
            + "laine=white_wool,light_gray_wool,gray_wool,black_wool,brown_wool,red_wool,orange_wool,yellow_wool,"
            + "lime_wool,green_wool,cyan_wool,light_blue_wool,blue_wool,purple_wool,magenta_wool,pink_wool;"
            + "torche=torch;fleche=arrow;pain=bread;pomme=apple;carotte=carrot;"
            + "patate=baked_potato,potato;steak=cooked_beef,beef;boeuf=cooked_beef,beef;"
            + "poulet=cooked_chicken,chicken;porc=cooked_porkchop,porkchop;mouton=cooked_mutton,mutton;"
            + "poisson=cooked_cod,cooked_salmon,cod,salmon;ble=wheat;graine=wheat_seeds;os=bone;ficelle=string;"
            + "plume=feather;cuir=leather;oeuf=egg,brown_egg,blue_egg;sucre=sugar;papier=paper;livre=book;"
            + "seau=bucket;silex=flint;"
            + "argile=clay_ball,clay;brique=brick,bricks;obsidienne=obsidian;glowstone=glowstone_dust,glowstone;"
            + "slime=slime_ball;perle=ender_pearl;poudrecanon=gunpowder;echelle=ladder;coffre=chest;"
            + "four=furnace;etabli=crafting_table;lait=milk_bucket;eau=water_bucket;tnt=tnt;rail=rail;"
            + "verrue=nether_wart;xp=experience_bottle;experience=experience_bottle;canne=fishing_rod,sugar_cane");
    /** Ce qui reste du nom d'un objet, et qu'on n'a pas demande : plus c'est loin du materiau, plus ca coute. */
    private static final Map<String, Double> FORM = Map.ofEntries(Map.entry("ingot", 0.0d), Map.entry("gem", 0.0d),
            Map.entry("shard", 0.0d), Map.entry("dust", 0.1d), Map.entry("cooked", -0.1d), Map.entry("raw", 0.3d),
            Map.entry("deepslate", 0.3d), Map.entry("nugget", 0.4d), Map.entry("block", 0.5d),
            Map.entry("ore", 0.6d), Map.entry("sword", 1.0d), Map.entry("pickaxe", 1.0d), Map.entry("axe", 1.0d),
            Map.entry("shovel", 1.0d), Map.entry("hoe", 1.0d), Map.entry("helmet", 1.0d),
            Map.entry("chestplate", 1.0d), Map.entry("leggings", 1.0d), Map.entry("boots", 1.0d),
            Map.entry("horse", 1.0d), Map.entry("armor", 1.0d), Map.entry("hammer", 1.0d),
            Map.entry("excavator", 1.0d), Map.entry("broadsword", 1.0d), Map.entry("fastsword", 1.0d));
    /** Des expressions de plusieurs mots, ramenees a un seul. */
    private static final Map<String, String> PHRASES = Map.of("pomme de terre", "patate", "pommes de terre",
            "patate", "poudre a canon", "poudrecanon", "a manger", "manger", "haut fourneau", "hautfourneau",
            "hauts fourneaux", "hautfourneau", "coffre fort", "coffrefort", "coffres forts", "coffrefort");
    /** Les traductions francaises des objets du mod (ses espaces de noms). */
    private static final List<String> NAMESPACES = List.of("dohy", "palamod", "palarpg", "hbm", "hbmspace",
            "utilitydrawers");

    private static Map<String, String> french;
    private static final Map<Item, Names> NAMES = new HashMap<>();
    private static final Map<Block, Names> BLOCK_NAMES = new HashMap<>();

    private BotWords() {
    }

    private static Map<String, List<String>> words(String data) {
        Map<String, List<String>> map = new HashMap<>();
        for (String entry : data.split(";")) {
            int equal = entry.indexOf('=');
            map.put(entry.substring(0, equal), List.of(entry.substring(equal + 1).split(",")));
        }
        return map;
    }

    // -- La demande ----------------------------------------------------------------------------------

    /** « 10 fer », « une pile de pierre », « tout le charbon », « du pain » : le nombre et les mots. */
    static Wish parse(String text) {
        String plain = " " + PlayerBots.plain(text).replaceAll("[^a-z0-9]+", " ").trim() + " ";
        for (Map.Entry<String, String> phrase : PHRASES.entrySet()) {
            plain = plain.replace(" " + phrase.getKey() + " ", " " + phrase.getValue() + " ");
        }
        String[] tokens = plain.trim().split(" ");
        int count = 0;
        int stacks = 0;
        boolean all = false;
        List<String> words = new ArrayList<>();
        for (int index = 0; index < tokens.length; index++) {
            String token = tokens[index];
            String next = index + 1 < tokens.length ? tokens[index + 1] : "";
            String previous = index > 0 ? tokens[index - 1] : "";
            if (token.isEmpty()) {
                continue;
            }
            Integer number = number(token);
            if (number != null && !next.equals("peu")) {
                if (STACKS.contains(next)) {
                    stacks += number;
                    index++;
                } else if (count == 0) {
                    count = number;
                }
            } else if (STACKS.contains(token)) {
                stacks = Math.max(stacks, 1);
            } else if (ALL.contains(token)) {
                all = true;
            } else if ((token.equals("coffre") || token.equals("coffres") || token.equals("sac"))
                    && Set.of("dans", "du", "au", "de", "ton", "le").contains(previous)) {
                // « dans le coffre », « de ton sac » : ou chercher, pas quoi
                continue;
            } else if (!STOP.contains(token)) {
                words.add(token);
            }
        }
        return new Wish(Math.min(count, 10_000), Math.min(stacks, 64), all, words);
    }

    private static Integer number(String token) {
        if (token.matches("x?[0-9]{1,5}x?")) {
            return Integer.parseInt(token.replace("x", ""));
        }
        return NUMBERS.get(token);
    }

    static String singular(String word) {
        if (word.length() > 3 && !INVARIABLE.contains(word) && (word.endsWith("s") || word.endsWith("x"))) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }

    // -- L'objet ---------------------------------------------------------------------------------------

    /**
     * L'objet demande parmi ceux-la (null si aucun ne repond a tous les mots). A egalite, le plus
     * abondant ({@code counts}).
     */
    static Item match(Wish wish, Collection<Item> candidates, Map<Item, Integer> counts) {
        List<String> words = wish.words();
        if (words.isEmpty() || candidates.isEmpty()) {
            return null;
        }
        if (words.size() == 1) {
            String word = words.get(0);
            List<String> first = FIRST.getOrDefault(word, FIRST.get(singular(word)));
            if (first != null) {
                // « fer », « diamant » : le materiau lui-meme, jamais une epee en diamant a la place
                for (String id : first) {
                    for (Item item : candidates) {
                        if (BuiltInRegistries.ITEM.getKey(item).getPath().equals(id)) {
                            return item;
                        }
                    }
                }
                // rien de tel : le materiau d'un mod (« quartz » : le quartz certus d'AE2), jamais un outil
                return scored(words, candidates, counts, true);
            }
            if (FOOD.contains(word)) {
                return best(candidates, stack -> BotGear.goodFood(stack) ? BotGear.nutrition(stack)
                        - (BotGear.precious(stack) ? 100.0d : 0.0d) : Double.NaN);
            }
            if (WEAPON.contains(word)) {
                return best(candidates, stack -> BotGear.sword(stack) ? BotGear.damage(stack) : Double.NaN);
            }
        }
        return scored(words, candidates, counts, false);
    }

    /**
     * Celui que ces mots designent le mieux ; a egalite, le plus abondant. {@code modded} : seulement
     * les objets des mods, et pas ce qui s'use (ni outil, ni arme, ni armure).
     */
    private static Item scored(List<String> words, Collection<Item> candidates, Map<Item, Integer> counts,
                               boolean modded) {
        Item best = null;
        double top = Double.NEGATIVE_INFINITY;
        for (Item item : candidates) {
            if (modded && (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft")
                    || new ItemStack(item).isDamageableItem())) {
                continue;
            }
            double score = score(words, item);
            if (Double.isNaN(score)) {
                continue;
            }
            int count = counts.getOrDefault(item, 0);
            if (score > top + 1.0e-6 || Math.abs(score - top) <= 1.0e-6 && count > counts.getOrDefault(best, 0)) {
                top = score;
                best = item;
            }
        }
        return best;
    }

    /**
     * Cet objet compte-t-il pour ces mots (« coupe 32 buches », « mine 20 fer ») ? Le materiau lui-meme
     * (ses formes connues, ou celles d'un mod), jamais un outil ni une armure.
     */
    static boolean counts(List<String> words, Item item) {
        if (words.isEmpty() || new ItemStack(item).isDamageableItem()) {
            return false;
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        if (words.size() == 1) {
            List<String> first = FIRST.getOrDefault(words.get(0), FIRST.get(singular(words.get(0))));
            if (first != null) {
                return first.contains(id.getPath()) || first.contains(id.getPath().replace("deepslate_", ""))
                        || !id.getNamespace().equals("minecraft") && !Double.isNaN(score(words, item));
            }
        }
        return !Double.isNaN(score(words, item));
    }

    private interface Value {
        double of(ItemStack stack);
    }

    /**
     * La meme chose sous une autre sorte (la laine d'une autre couleur, la buche d'un autre bois), pas une
     * autre forme du materiau (le lingot et le fer brut, le poisson cru et le cuit).
     */
    static boolean alike(Item one, Item other) {
        return forms(one).equals(forms(other));
    }

    private static Set<String> forms(Item item) {
        Set<String> forms = new HashSet<>();
        for (String token : BuiltInRegistries.ITEM.getKey(item).getPath().split("[^a-z0-9]+")) {
            if (FORM.containsKey(token)) {
                forms.add(token);
            }
        }
        return forms;
    }

    private static Item best(Collection<Item> candidates, Value value) {
        Item best = null;
        double top = Double.NEGATIVE_INFINITY;
        for (Item item : candidates) {
            double score = value.of(new ItemStack(item));
            if (!Double.isNaN(score) && score > top) {
                top = score;
                best = item;
            }
        }
        return best;
    }

    /** Tous les mots doivent designer cet objet (NaN sinon) ; moins il reste de mots non demandes, mieux c'est. */
    static double score(List<String> words, Item item) {
        return score(words, names(item));
    }

    /**
     * Ces mots designent-ils ce bloc (« four », « tiroir en chene », « inscripteur ») ? NaN sinon ; plus
     * le nom du bloc en dit d'autre, moins c'est lui.
     */
    static double score(List<String> words, Block block) {
        return score(words, BLOCK_NAMES.computeIfAbsent(block, BotWords::read));
    }

    /** Les mots tels qu'il les compare : une expression de plusieurs mots ramenee a un seul. */
    static List<String> split(String text) {
        String plain = " " + PlayerBots.plain(text).replaceAll("[^a-z0-9]+", " ").trim() + " ";
        for (Map.Entry<String, String> phrase : PHRASES.entrySet()) {
            plain = plain.replace(" " + phrase.getKey() + " ", " " + phrase.getValue() + " ");
        }
        List<String> words = new ArrayList<>();
        for (String token : plain.trim().split(" ")) {
            if (!token.isEmpty()) {
                words.add(token);
            }
        }
        return words;
    }

    private static double score(List<String> words, Names names) {
        Set<String> used = new HashSet<>();
        double total = 0.0d;
        for (String word : words) {
            String single = singular(word);
            double best = 0.0d;
            if (names.other.contains(word) || names.other.contains(single)) {
                best = 1.0d;
            }
            List<String> english = WORDS.getOrDefault(word, WORDS.get(single));
            if (english != null) {
                for (String token : english) {
                    if (names.path.contains(token) || names.other.contains(token)) {
                        best = 1.0d;
                        used.add(token);
                        break;
                    }
                }
            }
            if (names.path.contains(word) || names.path.contains(single)) {
                best = 1.0d;
                used.add(names.path.contains(word) ? word : single);
            }
            if (best == 0.0d && single.length() >= 4) {
                for (String token : names.all) {
                    if (token.length() >= 4 && (token.startsWith(single) || single.startsWith(token))) {
                        best = 0.6d;
                        break;
                    }
                }
            }
            if (best == 0.0d) {
                return Double.NaN;
            }
            total += best;
        }
        double extra = 0.0d;
        for (String token : names.path) {
            if (!used.contains(token)) {
                extra += FORM.getOrDefault(token, 0.2d);
            }
        }
        return total / words.size() * 10.0d - extra;
    }

    // -- Les noms d'un objet -------------------------------------------------------------------------

    private record Names(Set<String> path, Set<String> other, Set<String> all) {
    }

    private static Names names(Item item) {
        return NAMES.computeIfAbsent(item, BotWords::read);
    }

    private static Names read(Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        Set<String> path = new LinkedHashSet<>(List.of(id.getPath().split("_")));
        Set<String> other = new LinkedHashSet<>();
        String key = item.getDescriptionId();
        String fr = french().get(key);
        if (fr != null) {
            tokens(fr, other);
        }
        tokens(Language.getInstance().getOrDefault(key), other);
        ItemStack stack = new ItemStack(item);
        if (stack.has(DataComponents.ITEM_NAME)) {
            tokens(stack.getHoverName().getString(), other);
        }
        Set<String> all = new LinkedHashSet<>(path);
        all.addAll(other);
        return new Names(path, other, all);
    }

    private static Names read(Block block) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        Set<String> path = new LinkedHashSet<>(List.of(id.getPath().split("[^a-z0-9]+")));
        Set<String> other = new LinkedHashSet<>();
        String key = block.getDescriptionId();
        String fr = french().get(key);
        if (fr != null) {
            tokens(fr, other);
        }
        tokens(Language.getInstance().getOrDefault(key), other);
        Set<String> all = new LinkedHashSet<>(path);
        all.addAll(other);
        return new Names(path, other, all);
    }

    private static void tokens(String name, Set<String> into) {
        for (String token : PlayerBots.plain(name).split("[^a-z0-9]+")) {
            if (!token.isEmpty()) {
                into.add(token);
                into.add(singular(token));
            }
        }
    }

    /**
     * Les noms francais des objets et des blocs, lus une fois : ceux du mod dans ses traductions (le jar
     * les contient), puis ceux de chaque mod installe dans les siennes (un serveur dedie ne charge que
     * l'anglais : sans cela, « l'inscripteur » d'AE2 ou « le tiroir » ne lui diraient rien).
     */
    private static synchronized Map<String, String> french() {
        if (french != null) {
            return french;
        }
        Map<String, String> names = new HashMap<>();
        for (String namespace : NAMESPACES) {
            try (InputStream in = BotWords.class.getResourceAsStream("/assets/" + namespace + "/lang/fr_fr.json")) {
                if (in != null) {
                    read(in, names);
                }
            } catch (Exception error) {
                DoHy.LOGGER.warn("Coequipier : traductions {} illisibles ({})", namespace, error.toString());
            }
        }
        int own = names.size();
        Map<String, Integer> mods = new LinkedHashMap<>();
        try {
            for (IModInfo mod : ModList.get().getMods()) {
                String namespace = mod.getModId();
                String path = "assets/" + namespace + "/lang/fr_fr.json";
                JarContents contents = mod.getOwningFile().getFile().getContents();
                if (namespace.equals(DoHy.MOD_ID) || !contents.containsFile(path)) {
                    continue;
                }
                int before = names.size();
                try (InputStream in = contents.openFile(path)) {
                    if (in != null) {
                        read(in, names);
                    }
                } catch (Exception error) {
                    DoHy.LOGGER.debug("Coequipier : traductions de {} illisibles ({})", namespace, error.toString());
                }
                if (names.size() > before) {
                    mods.put(namespace, names.size() - before);
                }
            }
        } catch (RuntimeException | LinkageError error) {
            DoHy.LOGGER.warn("Coequipier : traductions des mods illisibles ({})", error.toString());
        }
        DoHy.LOGGER.info("Coequipier : {} noms francais du mod, et ceux des mods installes {}", own, mods);
        french = names;
        return names;
    }

    /** Les noms d'objets et de blocs d'un fichier de langue ; ceux deja connus restent (le mod d'abord). */
    private static void read(InputStream in, Map<String, String> names) {
        JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            if ((entry.getKey().startsWith("item.") || entry.getKey().startsWith("block."))
                    && entry.getValue().isJsonPrimitive()) {
                names.putIfAbsent(entry.getKey(), entry.getValue().getAsString());
            }
        }
    }
}
