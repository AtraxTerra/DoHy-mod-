package fr.atraxterra.dohy.client.yggdrasil;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import fr.atraxterra.dohy.DoHy;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

/**
 * Les effets du Grand cristal d'arcanium, ceux du jar Yggdrasil ({@code YggdrasilCrystalGlowShader}
 * et {@code YggdrasilCrystalBeamShader}) :
 *
 * <ul>
 *   <li>{@link #GLOW} : les cristaux, que des veines de lumiere parcourent ; pleine lumiere, faces
 *       cachees sautees (les liserets du modele sont des coques retournees : on n'en voit que le
 *       fond, autour du cristal) ;</li>
 *   <li>{@link #BEAM} : le faisceau qui monte du cristal quand il se charge et quand il s'eveille,
 *       ajoute a ce qui est derriere lui, sans cacher le reste.</li>
 * </ul>
 *
 * <p>Si une carte graphique refusait ces shaders, {@link #active()} le voit et le cristal se dessine
 * sans eux.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class CrystalPipelines {

    static final RenderPipeline GLOW = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withVertexShader(id("core/crystal_glow"))
            .withFragmentShader(id("core/crystal_glow"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withLocation(id("pipeline/crystal_glow"))
            .build();

    static final RenderPipeline BEAM = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withVertexShader(id("core/crystal_beam"))
            .withFragmentShader(id("core/crystal_beam"))
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withCull(false)
            .withLocation(id("pipeline/crystal_beam"))
            .build();

    private static RenderType glow;
    private static RenderType beam;
    /** 1 : actif, 0 : refuse, -1 : pas encore verifie depuis le dernier rechargement. */
    private static int state = -1;

    private CrystalPipelines() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, path);
    }

    /** Le rendu des cristaux, sur la texture du Grand cristal. */
    static synchronized RenderType glow() {
        if (glow == null) {
            glow = RenderType.create("dohy_crystal_glow", RenderSetup.builder(GLOW)
                    .withTexture("Sampler0", YggdrasilModels.CRYSTAL_TEXTURE)
                    .createRenderSetup());
        }
        return glow;
    }

    /** Le rendu du faisceau. */
    static synchronized RenderType beam() {
        if (beam == null) {
            beam = RenderType.create("dohy_crystal_beam", RenderSetup.builder(BEAM).sortOnUpload().createRenderSetup());
        }
        return beam;
    }

    @SubscribeEvent
    public static void onRegisterPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(GLOW);
        event.registerPipeline(BEAM);
    }

    /** Les shaders se relisent avec les ressources : on reverifie au prochain dessin. */
    @SubscribeEvent
    public static void onReloadListeners(AddClientReloadListenersEvent event) {
        event.addListener(id("crystal_pipelines"), (ResourceManagerReloadListener) manager -> state = -1);
    }

    /** Les deux shaders se compilent sur cette carte : verifie une fois par rechargement, au dessin. */
    static boolean active() {
        if (state < 0) {
            GpuDevice device = RenderSystem.tryGetDevice();
            if (device == null) {
                return false;
            }
            state = compile(device) ? 1 : 0;
        }
        return state == 1;
    }

    private static boolean compile(GpuDevice device) {
        try {
            boolean valid = device.precompilePipeline(GLOW).isValid() && device.precompilePipeline(BEAM).isValid();
            if (!valid) {
                DoHy.LOGGER.warn("Grand cristal : shaders refuses par la carte graphique, il se dessine sans eux");
            }
            return valid;
        } catch (Throwable error) {
            DoHy.LOGGER.warn("Grand cristal : shaders indisponibles, il se dessine sans eux", error);
            return false;
        }
    }
}
