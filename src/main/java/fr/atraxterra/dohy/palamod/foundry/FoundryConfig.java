package fr.atraxterra.dohy.palamod.foundry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.palamod.yggdrasil.MasteryConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Les recettes de la Fonderie ancestrale, lues dans {@code data/foundry.json} au demarrage du monde.
 *
 * <p>Le jar les lit dans la configuration du serveur de Paladium ({@code FoundryForgeConfig} :
 * {@code maxDistance} 8, {@code forgeDurationMillis} 5 400, {@code recipes}) et n'en livre aucune.
 * Une recette ({@code FoundryRecipe}) donne un objet, jusqu'a six ingredients ({@code MAX_INGREDIENTS}),
 * et pour l'ecran un nom et deux couleurs (le texte et le contour), celles du jar par defaut. DoHy y
 * ajoute la maitrise d'Yggdrasil qui l'ouvre ({@code mastery} : le verrou du jar,
 * {@code YggdrasilFoundryForgeLock}, qui demande a Yggdrasil le noeud manquant) et de quoi faire de
 * l'objet forge une piece unique : des composants (enchantements, effets d'une potion), un nom et
 * des lignes d'infobulle.
 */
public final class FoundryConfig {

    private static final Identifier LOCATION = Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "foundry.json");
    /** {@code FoundryRecipe.MAX_INGREDIENTS} : six cases d'ingredients a l'ecran. */
    public static final int MAX_INGREDIENTS = 6;
    /** La marque des objets forges, dans leurs donnees : l'identifiant de la recette. */
    public static final String MARK = "dohy_foundry";

    /** « #8FB8FF » : une couleur opaque. */
    static final Codec<Integer> COLOR = Codec.STRING.comapFlatMap(raw -> {
        String hex = raw.startsWith("#") ? raw.substring(1) : raw;
        try {
            return DataResult.success(0xFF000000 | Integer.parseInt(hex, 16));
        } catch (NumberFormatException error) {
            return DataResult.error(() -> "couleur illisible : " + raw);
        }
    }, color -> String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF));

    /**
     * Un ingredient ({@code FoundryIngredient}) : un objet et sa quantite ; a l'ecran, son nom (celui
     * de l'objet par defaut) et ses couleurs.
     */
    public record Ingredient(Identifier item, int count, Optional<String> name, int textColor, int outlineColor) {
        static final Codec<Ingredient> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("item").forGetter(Ingredient::item),
                Codec.intRange(1, 4096).optionalFieldOf("count", 1).forGetter(Ingredient::count),
                Codec.STRING.optionalFieldOf("name").forGetter(Ingredient::name),
                COLOR.optionalFieldOf("text_color", 0xFFBCBCBE).forGetter(Ingredient::textColor),
                COLOR.optionalFieldOf("outline_color", 0xFF3A3A44).forGetter(Ingredient::outlineColor)
        ).apply(instance, Ingredient::new));

        public Item resolved() {
            return BuiltInRegistries.ITEM.getOptional(item).orElse(Items.AIR);
        }

        public ItemStack icon() {
            Item resolved = resolved();
            return resolved == Items.AIR ? ItemStack.EMPTY : new ItemStack(resolved);
        }

        public String displayName() {
            return name.orElseGet(() -> icon().getHoverName().getString());
        }
    }

    /**
     * Une recette : l'objet forge ({@code item}, {@code count}, {@code components}), son nom et ses
     * lignes d'infobulle, ses couleurs a l'ecran, la maitrise qui l'ouvre et ses ingredients.
     */
    public record Recipe(String id, Identifier item, int count, Optional<DataComponentPatch> components,
                         Optional<String> name, List<String> lore, int textColor, int outlineColor,
                         Optional<String> mastery, List<Ingredient> ingredients) {
        static final Codec<Recipe> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Recipe::id),
                Identifier.CODEC.fieldOf("item").forGetter(Recipe::item),
                Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Recipe::count),
                DataComponentPatch.CODEC.optionalFieldOf("components").forGetter(Recipe::components),
                Codec.STRING.optionalFieldOf("name").forGetter(Recipe::name),
                Codec.STRING.listOf().optionalFieldOf("lore", List.of()).forGetter(Recipe::lore),
                COLOR.optionalFieldOf("text_color", 0xFFFFFFFF).forGetter(Recipe::textColor),
                COLOR.optionalFieldOf("outline_color", 0xFF3342E2).forGetter(Recipe::outlineColor),
                Codec.STRING.optionalFieldOf("mastery").forGetter(Recipe::mastery),
                Ingredient.CODEC.listOf().optionalFieldOf("ingredients", List.of()).forGetter(Recipe::ingredients)
        ).apply(instance, Recipe::new));

        /** L'objet forge, piece unique : ses composants, son nom, ses lignes, et la marque de la fonderie. */
        public ItemStack result() {
            Item resolved = BuiltInRegistries.ITEM.getOptional(item).orElse(Items.AIR);
            if (resolved == Items.AIR) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = new ItemStack(resolved, count);
            components.ifPresent(stack::applyComponents);
            name.ifPresent(value -> stack.set(DataComponents.CUSTOM_NAME, Component.literal(value)
                    .withStyle(style -> style.withItalic(false).withColor(TextColor.fromRgb(textColor & 0xFFFFFF)))));
            List<Component> lines = new ArrayList<>();
            for (String line : lore) {
                lines.add(Component.literal(line).withStyle(style -> style.withItalic(false)
                        .withColor(ChatFormatting.GRAY)));
            }
            lines.add(Component.literal("Sorti de la Fonderie ancestrale").withStyle(style -> style.withItalic(true)
                    .withColor(ChatFormatting.GOLD)));
            stack.set(DataComponents.LORE, new ItemLore(lines));
            stack.set(DataComponents.RARITY, Rarity.EPIC);
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            CompoundTag mark = new CompoundTag();
            mark.putString(MARK, id);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(mark));
            return stack;
        }

        /** Le nom a l'ecran et dans l'annonce : le nom de la recette, sinon celui de l'objet. */
        public String displayName() {
            return name.orElseGet(() -> result().getHoverName().getString());
        }
    }

    /**
     * La fonderie : la duree du rituel (le verrou de la forge et le delai de l'annonce, en
     * secondes : 5,4 dans le jar), la distance a laquelle on peut forger, les recettes.
     */
    public record Config(double duration, double maxDistance, List<Recipe> recipes) {
        static final Config FALLBACK = new Config(5.4d, 8.0d, List.of());
        static final Codec<Config> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.doubleRange(0.0d, 60.0d).optionalFieldOf("duration", FALLBACK.duration()).forGetter(Config::duration),
                Codec.doubleRange(1.0d, 64.0d).optionalFieldOf("max_distance", FALLBACK.maxDistance())
                        .forGetter(Config::maxDistance),
                Recipe.CODEC.listOf().optionalFieldOf("recipes", List.of()).forGetter(Config::recipes)
        ).apply(instance, Config::new));
    }

    private record Loaded(Config config, Map<String, Recipe> byId) {
        static final Loaded FALLBACK = new Loaded(Config.FALLBACK, Map.of());
    }

    private static volatile Loaded loaded = Loaded.FALLBACK;

    private FoundryConfig() {
    }

    public static double duration() {
        return loaded.config().duration();
    }

    public static double maxDistance() {
        return loaded.config().maxDistance();
    }

    /** Les recettes retenues, dans l'ordre du fichier. */
    public static List<Recipe> recipes() {
        return List.copyOf(loaded.byId().values());
    }

    public static Recipe recipe(String id) {
        return loaded.byId().get(id);
    }

    /** Les noms des recettes qu'ouvre une maitrise, pour l'arbre des maitrises. */
    public static List<String> unlockedBy(String node) {
        List<String> names = new ArrayList<>();
        for (Recipe recipe : loaded.byId().values()) {
            if (recipe.mastery().isPresent() && recipe.mastery().get().equals(node)) {
                names.add(recipe.displayName());
            }
        }
        return names;
    }

    static boolean load(MinecraftServer server) {
        var resource = server.getResourceManager().getResource(LOCATION);
        if (resource.isEmpty()) {
            DoHy.LOGGER.error("Fonderie : recettes introuvables, data/{}/{}", LOCATION.getNamespace(), LOCATION.getPath());
            return false;
        }
        try (BufferedReader reader = resource.get().openAsReader()) {
            var ops = RegistryOps.create(JsonOps.INSTANCE, server.registryAccess());
            var result = Config.CODEC.parse(ops, GsonHelper.parse(reader));
            if (result.isError()) {
                DoHy.LOGGER.error("Fonderie : recettes illisibles, {}",
                        result.error().map(Object::toString).orElse("erreur inconnue"));
                return false;
            }
            Config read = result.getOrThrow();
            Map<String, Recipe> byId = new LinkedHashMap<>();
            Set<String> warned = new HashSet<>();
            for (Recipe recipe : read.recipes()) {
                String problem = problem(recipe);
                if (problem != null) {
                    DoHy.LOGGER.warn("Fonderie : la recette {} est ignoree, {}", recipe.id(), problem);
                    continue;
                }
                if (byId.putIfAbsent(recipe.id(), recipe) != null) {
                    DoHy.LOGGER.warn("Fonderie : la recette {} est en double, la seconde est ignoree", recipe.id());
                    continue;
                }
                if (recipe.mastery().isPresent() && MasteryConfig.total() > 0
                        && MasteryConfig.node(recipe.mastery().get()) == null && warned.add(recipe.mastery().get())) {
                    DoHy.LOGGER.warn("Fonderie : la recette {} attend une maitrise inconnue, {} (elle reste fermee)",
                            recipe.id(), recipe.mastery().get());
                }
            }
            // L'ordre du fichier est celui de l'ecran : une table qui le garde.
            loaded = new Loaded(read, java.util.Collections.unmodifiableMap(byId));
            DoHy.LOGGER.info("Fonderie : {} recettes, rituel de {} s", byId.size(), read.duration());
            return true;
        } catch (Exception error) {
            DoHy.LOGGER.error("Fonderie : echec du chargement des recettes", error);
            return false;
        }
    }

    /** Ce qui empeche une recette de servir, ou {@code null}. */
    private static String problem(Recipe recipe) {
        if (recipe.result().isEmpty()) {
            return "objet inconnu " + recipe.item();
        }
        if (recipe.ingredients().isEmpty()) {
            return "aucun ingredient";
        }
        if (recipe.ingredients().size() > MAX_INGREDIENTS) {
            return recipe.ingredients().size() + " ingredients, " + MAX_INGREDIENTS + " au plus";
        }
        for (Ingredient ingredient : recipe.ingredients()) {
            if (ingredient.resolved() == Items.AIR) {
                return "ingredient inconnu " + ingredient.item();
            }
        }
        return null;
    }
}
