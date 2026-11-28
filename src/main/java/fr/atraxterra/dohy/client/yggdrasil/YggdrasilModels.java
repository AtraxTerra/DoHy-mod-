package fr.atraxterra.dohy.client.yggdrasil;

import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.palamod.PalaMod;
import net.minecraft.resources.Identifier;

import java.util.Optional;

/** Les modeles d'Yggdrasil (ceux du jar) : le Grand cristal et l'Atelier, lus une fois, relus avec les ressources. */
final class YggdrasilModels {

    static final Identifier CRYSTAL_TEXTURE = id("textures/yggdrasil/crystal.png");
    static final Identifier SEAT_TEXTURE = id("textures/yggdrasil/seat.png");

    private static Optional<BedrockModel> crystal;
    private static Optional<BedrockModel> seat;

    private YggdrasilModels() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, path);
    }

    static synchronized BedrockModel crystal() {
        if (crystal == null) {
            crystal = Optional.ofNullable(BedrockModel.load(id("yggdrasil/crystal/model.json"),
                    id("yggdrasil/crystal/animation.json")));
        }
        return crystal.orElse(null);
    }

    static synchronized BedrockModel seat() {
        if (seat == null) {
            seat = Optional.ofNullable(BedrockModel.load(id("yggdrasil/seat/model.json"),
                    id("yggdrasil/seat/animation.json")));
        }
        return seat.orElse(null);
    }

    /** Au rechargement des ressources. */
    static synchronized void clear() {
        crystal = null;
        seat = null;
    }
}
