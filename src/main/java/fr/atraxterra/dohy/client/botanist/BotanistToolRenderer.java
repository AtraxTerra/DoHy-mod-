package fr.atraxterra.dohy.client.botanist;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.palamod.botanist.NetItem;
import fr.atraxterra.dohy.palamod.botanist.PalaBotanist;
import fr.atraxterra.dohy.palamod.botanist.ToolAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/**
 * L'arrosoir, la guitare et le filet en 3D ({@code ILindwormItem} de JobsReborn) : leur modele, dans
 * la main, au sol et dans un cadre, places par les reglages d'affichage de Blockbench (le modele de
 * base de l'objet). Dans les inventaires, l'icone plate reste.
 *
 * <p>Le geste de l'outil ({@link ToolAction}, porte par l'objet) joue son animation : l'arrosoir
 * verse ({@code action}, l'eau qui coule visible et animee) ou se remplit ({@code fill}), la guitare
 * joue ({@code action}), le filet attrape ({@code grab}). Au repos, le filet joue son attente
 * ({@code idle}) ; le nibbler qu'il porte n'est la que s'il en a attrape (la liste noire d'os du jar :
 * {@code bone} pour l'eau de l'arrosoir, {@code nibbler} pour le filet).
 */
public final class BotanistToolRenderer implements SpecialModelRenderer<BotanistToolRenderer.Argument> {

    public static final Identifier TYPE = BotanistModels.id("botanist_tool");

    /** L'arrosoir verse une seconde un quart (son son, pour1 a pour3, dure un peu plus d'une seconde). */
    private static final int POUR_TICKS = 25;
    /** Les cinq images de l'eau de l'arrosoir, une par tick ({@code frametime} 1). */
    private static final Identifier[] WATER_FRAMES = new Identifier[5];
    private static final Identifier GUITAR_TEXTURE = BotanistModels.id("textures/botanist/tool/guitar.png");
    private static final Identifier NET_TEXTURE = BotanistModels.id("textures/botanist/tool/net.png");

    static {
        for (int index = 0; index < WATER_FRAMES.length; index++) {
            WATER_FRAMES[index] = BotanistModels.id("textures/botanist/tool/watering_can_" + index + ".png");
        }
    }

    /** Le type du modele special ({@code palamod:botanist_tool}, {@code tool} : l'outil). */
    public record Unbaked(String tool) implements SpecialModelRenderer.Unbaked<Argument> {
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.STRING.fieldOf("tool").forGetter(Unbaked::tool)
        ).apply(instance, Unbaked::new));

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public SpecialModelRenderer<Argument> bake(SpecialModelRenderer.BakingContext context) {
            return new BotanistToolRenderer(tool);
        }
    }

    /** Ce que l'objet dit au rendu : son dernier geste et son debut, et s'il porte des nibblers. */
    public record Argument(String clip, long since, boolean full) {
    }

    private final String tool;

    private BotanistToolRenderer(String tool) {
        this.tool = tool;
    }

    @Override
    public Argument extractArgument(ItemStack stack) {
        ToolAction action = stack.get(PalaBotanist.TOOL_ACTION.get());
        boolean full = stack.getItem() instanceof NetItem && NetItem.nibblers(stack) > 0;
        return action == null ? new Argument("", Long.MIN_VALUE, full) : new Argument(action.clip(), action.tick(), full);
    }

    @Override
    public void submit(Argument argument, PoseStack pose, SubmitNodeCollector collector, int light, int overlay,
                       boolean glint, int outline) {
        try {
            draw(argument, pose, collector, light, overlay);
        } catch (RuntimeException error) {
            // Un modele qui ne se dessine pas ne doit pas faire tomber le jeu : une ligne, et rien.
            DoHy.LOGGER.error("Outil du botaniste {} non dessine", tool, error);
        }
    }

    private void draw(Argument argument, PoseStack pose, SubmitNodeCollector collector, int light, int overlay) {
        BedrockModel model = BotanistModels.tool(tool);
        if (model == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        long gameTime = minecraft.level == null ? 0L : minecraft.level.getGameTime();
        float now = gameTime + minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float since = argument.since() == Long.MIN_VALUE ? Float.MAX_VALUE : now - argument.since();
        String clip = null;
        float seconds = 0.0f;
        boolean water = false;
        Identifier texture;
        switch (tool) {
            case "watering_can" -> {
                if (ToolAction.ACTION.equals(argument.clip()) && since >= 0.0f && since < POUR_TICKS) {
                    clip = ToolAction.ACTION;
                    seconds = since / 20.0f;
                    water = true;
                } else if (ToolAction.FILL.equals(argument.clip()) && since >= 0.0f
                        && since < model.length(ToolAction.FILL) * 20.0f) {
                    clip = ToolAction.FILL;
                    seconds = since / 20.0f;
                }
                texture = WATER_FRAMES[(int) Math.floorMod(gameTime, (long) WATER_FRAMES.length)];
            }
            case "guitar" -> {
                if (ToolAction.ACTION.equals(argument.clip()) && since >= 0.0f
                        && since < model.length(ToolAction.ACTION) * 20.0f) {
                    clip = ToolAction.ACTION;
                    seconds = since / 20.0f;
                }
                texture = GUITAR_TEXTURE;
            }
            default -> {
                if (ToolAction.GRAB.equals(argument.clip()) && since >= 0.0f
                        && since < model.length(ToolAction.GRAB) * 20.0f) {
                    clip = ToolAction.GRAB;
                    seconds = since / 20.0f;
                } else {
                    clip = "idle";
                    seconds = now / 20.0f;
                }
                texture = NET_TEXTURE;
            }
        }
        String playing = clip;
        float at = seconds;
        boolean showWater = water;
        boolean full = argument.full();
        pose.pushPose();
        // Comme GeckoLib : l'origine du modele au milieu de la case de l'objet (0,5 ; 0,51 ; 0,5).
        pose.translate(0.5f, 0.51f, 0.5f);
        // Le repere des modeles Bedrock du moteur des monstres : retourne, sol a 24 pixels.
        pose.scale(-1.0f, -1.0f, 1.0f);
        pose.translate(0.0f, -1.501f, 0.0f);
        collector.submitCustomGeometry(pose, model.renderType(texture), (last, buffer) -> {
            model.resetPose();
            if (playing != null) {
                model.animate(playing, at);
            }
            model.setVisible("bone", showWater || !"watering_can".equals(tool));
            model.setVisible("nibbler", full || !"net".equals(tool));
            model.draw(last, buffer, light, overlay);
        });
        pose.popPose();
    }

    /**
     * La boite du modele dans la case de l'objet : le jeu s'en sert pour poser l'objet au sol (sans
     * elle, l'arrosoir flotterait). Les pixels du modele, depuis son origine au milieu de la case.
     */
    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        BedrockModel model = BotanistModels.tool(tool);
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
