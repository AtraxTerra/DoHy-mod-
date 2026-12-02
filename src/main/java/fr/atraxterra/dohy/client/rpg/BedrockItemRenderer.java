package fr.atraxterra.dohy.client.rpg;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.DoHy;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.NoDataSpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Un objet dessine par son modele Bedrock, sans animation : le type de modele special
 * {@code dohy:bedrock_item} ({@code geometry}, le fichier du modele ; {@code texture}). Il sert aux
 * objets de la V13 que JobsReborn montre en 3D (la cellule de refroidissement, le filtre, le masque a
 * gaz, la bouteille d'oxygene), dans la main, au sol et dans un cadre, places par les reglages
 * d'affichage de Blockbench du modele de base de l'objet ; l'icone plate reste dans les inventaires.
 *
 * <p>Le repere est celui des outils du botaniste ({@code BotanistToolRenderer}) : l'origine du modele
 * au milieu de la case de l'objet, a 0,51 de haut. Les modeles sont lus au premier dessin et gardes
 * jusqu'au rechargement des ressources ({@link #clear()}).
 */
public final class BedrockItemRenderer implements NoDataSpecialModelRenderer {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "bedrock_item");

    private static final Map<Identifier, Optional<BedrockModel>> MODELS = new HashMap<>();

    /** Le type du modele special : le fichier du modele et sa texture. */
    public record Unbaked(Identifier geometry, Identifier texture) implements NoDataSpecialModelRenderer.Unbaked {
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Identifier.CODEC.fieldOf("geometry").forGetter(Unbaked::geometry),
                Identifier.CODEC.fieldOf("texture").forGetter(Unbaked::texture)
        ).apply(instance, Unbaked::new));

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public SpecialModelRenderer<Void> bake(SpecialModelRenderer.BakingContext context) {
            return new BedrockItemRenderer(geometry, texture);
        }
    }

    private final Identifier geometry;
    private final Identifier texture;

    private BedrockItemRenderer(Identifier geometry, Identifier texture) {
        this.geometry = geometry;
        this.texture = texture;
    }

    private static synchronized BedrockModel model(Identifier geometry) {
        return MODELS.computeIfAbsent(geometry, key -> Optional.ofNullable(BedrockModel.load(key, null)))
                .orElse(null);
    }

    /** Au rechargement des ressources. */
    public static synchronized void clear() {
        MODELS.clear();
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, boolean glint,
                       int outline) {
        BedrockModel model = model(geometry);
        if (model == null) {
            return;
        }
        pose.pushPose();
        pose.translate(0.5f, 0.51f, 0.5f);
        // Le repere des modeles Bedrock du moteur des monstres : retourne, sol a 24 pixels.
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);
        collector.submitCustomGeometry(pose, model.renderType(texture), (last, buffer) -> {
            model.resetPose();
            model.draw(last, buffer, light, overlay);
        });
        pose.popPose();
    }

    /** La boite du modele dans la case de l'objet : le jeu s'en sert pour le poser au sol. */
    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        BedrockModel model = model(geometry);
        if (model == null) {
            output.accept(new Vector3f(0.0f, 0.0f, 0.0f));
            output.accept(new Vector3f(1.0f, 1.0f, 1.0f));
            return;
        }
        BedrockModel.Bounds bounds = model.bounds();
        output.accept(new Vector3f(0.5f + bounds.minX() / 16.0f, 0.51f + bounds.minY() / 16.0f,
                0.5f + bounds.minZ() / 16.0f));
        output.accept(new Vector3f(0.5f + bounds.maxX() / 16.0f, 0.51f + bounds.maxY() / 16.0f,
                0.5f + bounds.maxZ() / 16.0f));
    }
}
