package fr.atraxterra.dohy.client.botanist;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.rpg.BedrockModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * L'apercu 3D du codex ({@link PlantPreviewState}) : le pot du botaniste et la plante a l'etat choisi,
 * avec leurs modeles de JobsReborn, comme dans le monde ({@code BotanistPotRenderer}), vus un peu de
 * haut et tournant sur eux-memes. Comme les apercus du jeu ({@code GuiEntityRenderer}), le modele est
 * dessine dans une image a lui, en pleine lumiere, puis l'image est posee dans l'interface.
 */
public final class PlantPreviewRenderer extends PictureInPictureRenderer<PlantPreviewState> {

    private static final int FULL_BRIGHT = 0xF000F0;
    /** La plante pousse dans le terreau, a 10 pixels du fond du pot (BotanistPotRenderer). */
    private static final float SOIL = 10.0f / 16.0f;
    /** Le milieu de la hauteur dessinee (le pot et la plus grande plante, 37 pixels), en blocs. */
    private static final float MIDDLE = 37.0f / 16.0f / 2.0f;
    /** La vue plonge un peu sur le pot. */
    private static final float PITCH = 18.0f;

    @Override
    public Class<PlantPreviewState> getRenderStateClass() {
        return PlantPreviewState.class;
    }

    @Override
    protected void renderToTexture(PlantPreviewState state, PoseStack pose, SubmitNodeCollector collector) {
        try {
            draw(state, pose, collector);
        } catch (RuntimeException error) {
            DoHy.LOGGER.error("Apercu du codex non dessine : {}", state.mutation(), error);
        }
    }

    private static void draw(PlantPreviewState state, PoseStack pose, SubmitNodeCollector collector) {
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        // L'image a le haut en bas : le demi-tour la remet a l'endroit (comme les entites des inventaires).
        pose.mulPose(Axis.ZP.rotationDegrees(180.0f));
        pose.mulPose(Axis.XP.rotationDegrees(-PITCH));
        pose.mulPose(Axis.YP.rotationDegrees(state.yaw()));
        pose.translate(0.0f, -MIDDLE, 0.0f);
        // Le repere des modeles Bedrock du moteur des monstres : retourne, sol a 24 pixels.
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);
        BedrockModel pot = BotanistModels.pot();
        if (pot != null) {
            collector.submitCustomGeometry(pose, pot.renderType(BotanistModels.POT_TEXTURE), (last, buffer) -> {
                pot.resetPose();
                pot.setVisible("pot_body", true);
                pot.setVisibleByPrefix("particles_", false);
                pot.draw(last, buffer, FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            });
        }
        BedrockModel plant = BotanistModels.plant(state.mutation());
        if (plant != null) {
            String clip = "idle_state_" + Math.max(1, Math.min(4, state.variant()));
            float seconds = state.seconds();
            pose.pushPose();
            // y est retourne : remonter de la hauteur du terreau.
            pose.translate(0.0f, -SOIL, 0.0f);
            collector.submitCustomGeometry(pose, plant.renderType(BotanistModels.texture(state.mutation())),
                    (last, buffer) -> {
                        plant.resetPose();
                        plant.animate(clip, seconds);
                        plant.draw(last, buffer, FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                    });
            pose.popPose();
        }
    }

    /** Le modele se centre lui-meme : l'origine de l'image au milieu de sa hauteur. */
    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height / 2.0f;
    }

    @Override
    protected String getTextureLabel() {
        return "botanist plant preview";
    }
}
