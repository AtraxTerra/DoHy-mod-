package fr.atraxterra.dohy.palamod.foundry;

import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.ui.view.UiView;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * L'ecran de la Fonderie ancestrale ({@code FoundryForgeView} du jar) : la forge ouverte, ses
 * recettes et, pour chacune, la maitrise qui la ferme encore au joueur ({@code locks}).
 *
 * @param pos          la forge ouverte
 * @param recipes      les recettes, dans l'ordre du carrousel
 * @param forged       un compteur : il change quand la forge accepte, et l'ecran lance le rituel
 * @param forgedRecipe la recette acceptee
 * @param duration     la duree du rituel, en secondes
 */
public record FoundryView(BlockPos pos, List<Recipe> recipes, long forged, String forgedRecipe, float duration)
        implements UiView {

    public static final Identifier ID = UiNet.id("foundry");

    /**
     * Une recette a l'ecran ({@code FoundryRecipeDisplay}).
     *
     * @param name       son nom ; vide : celui de l'objet, dans la langue du joueur
     * @param mastery    la maitrise qui l'ouvre ; vide : aucune
     * @param branch     la voie de cette maitrise, et sa couleur
     * @param requirement le niveau de metier qu'elle demande, en clair
     * @param locked     la maitrise manque au joueur ({@code getLock})
     */
    public record Recipe(String id, ItemStack result, String name, int textColor, int outlineColor, String mastery,
                         String branch, int branchColor, String requirement, boolean locked,
                         List<Ingredient> ingredients) {
    }

    /** Un ingredient ({@code FoundryEntryDisplay}) ; un nom vide : celui de l'objet. */
    public record Ingredient(ItemStack stack, int count, String name, int textColor, int outlineColor) {
    }

    @Override
    public Identifier viewId() {
        return ID;
    }

    public Recipe recipe(String id) {
        for (Recipe recipe : recipes) {
            if (recipe.id().equals(id)) {
                return recipe;
            }
        }
        return null;
    }

    /** Les listes ont un plafond, le meme a l'ecriture et a la lecture : rien ne se decale. */
    private static final int MAX_RECIPES = 64;

    public static final StreamCodec<RegistryFriendlyByteBuf, FoundryView> STREAM_CODEC = StreamCodec.of(
            (buffer, view) -> {
                buffer.writeBlockPos(view.pos);
                List<Recipe> recipes = view.recipes.subList(0, Math.min(MAX_RECIPES, view.recipes.size()));
                buffer.writeVarInt(recipes.size());
                for (Recipe recipe : recipes) {
                    buffer.writeUtf(recipe.id(), 64);
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, recipe.result());
                    buffer.writeUtf(recipe.name(), 128);
                    buffer.writeInt(recipe.textColor());
                    buffer.writeInt(recipe.outlineColor());
                    buffer.writeUtf(recipe.mastery(), 128);
                    buffer.writeUtf(recipe.branch(), 128);
                    buffer.writeInt(recipe.branchColor());
                    buffer.writeUtf(recipe.requirement(), 128);
                    buffer.writeBoolean(recipe.locked());
                    List<Ingredient> ingredients = recipe.ingredients().subList(0,
                            Math.min(FoundryConfig.MAX_INGREDIENTS, recipe.ingredients().size()));
                    buffer.writeVarInt(ingredients.size());
                    for (Ingredient ingredient : ingredients) {
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, ingredient.stack());
                        buffer.writeVarInt(ingredient.count());
                        buffer.writeUtf(ingredient.name(), 128);
                        buffer.writeInt(ingredient.textColor());
                        buffer.writeInt(ingredient.outlineColor());
                    }
                }
                buffer.writeVarLong(view.forged);
                buffer.writeUtf(view.forgedRecipe, 64);
                buffer.writeFloat(view.duration);
            },
            buffer -> {
                BlockPos pos = buffer.readBlockPos();
                int count = buffer.readVarInt();
                if (count < 0 || count > MAX_RECIPES) {
                    throw new IllegalStateException("trop de recettes : " + count);
                }
                List<Recipe> recipes = new ArrayList<>();
                for (int index = 0; index < count; index++) {
                    String id = buffer.readUtf(64);
                    ItemStack result = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
                    String name = buffer.readUtf(128);
                    int textColor = buffer.readInt();
                    int outlineColor = buffer.readInt();
                    String mastery = buffer.readUtf(128);
                    String branch = buffer.readUtf(128);
                    int branchColor = buffer.readInt();
                    String requirement = buffer.readUtf(128);
                    boolean locked = buffer.readBoolean();
                    int ingredientCount = buffer.readVarInt();
                    if (ingredientCount < 0 || ingredientCount > FoundryConfig.MAX_INGREDIENTS) {
                        throw new IllegalStateException("trop d'ingredients : " + ingredientCount);
                    }
                    List<Ingredient> ingredients = new ArrayList<>();
                    for (int slot = 0; slot < ingredientCount; slot++) {
                        ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
                        int amount = buffer.readVarInt();
                        String ingredientName = buffer.readUtf(128);
                        int ingredientText = buffer.readInt();
                        int ingredientOutline = buffer.readInt();
                        ingredients.add(new Ingredient(stack, amount, ingredientName, ingredientText, ingredientOutline));
                    }
                    recipes.add(new Recipe(id, result, name, textColor, outlineColor, mastery, branch, branchColor,
                            requirement, locked, List.copyOf(ingredients)));
                }
                long forged = buffer.readVarLong();
                String forgedRecipe = buffer.readUtf(64);
                float duration = buffer.readFloat();
                return new FoundryView(pos, List.copyOf(recipes), forged, forgedRecipe, duration);
            });
}
