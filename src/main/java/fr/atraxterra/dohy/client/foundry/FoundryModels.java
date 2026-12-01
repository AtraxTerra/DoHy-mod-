package fr.atraxterra.dohy.client.foundry;

import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.palamod.PalaMod;
import net.minecraft.resources.Identifier;

import java.util.Optional;

/** Le modele de la Fonderie ancestrale (celui du jar, sans animation), lu une fois, relu avec les ressources. */
final class FoundryModels {

    static final Identifier FORGE_TEXTURE = id("textures/foundry/forge.png");

    private static Optional<BedrockModel> forge;

    private FoundryModels() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, path);
    }

    static synchronized BedrockModel forge() {
        if (forge == null) {
            forge = Optional.ofNullable(BedrockModel.load(id("foundry/forge/model.json"), null));
        }
        return forge.orElse(null);
    }

    /** Au rechargement des ressources. */
    static synchronized void clear() {
        forge = null;
    }
}
