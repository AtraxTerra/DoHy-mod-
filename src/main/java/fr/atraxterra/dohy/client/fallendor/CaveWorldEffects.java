package fr.atraxterra.dohy.client.fallendor;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.fallendor.CaveDeath;
import fr.atraxterra.dohy.fallendor.Fallendor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

/**
 * Les effets du monde des grottes, ceux de la V13 ({@code MinerWorldPostRenderer} et son shader
 * {@code world.fsh}), passes sur l'image du monde avant la main et l'interface :
 *
 * <ul>
 *   <li>le <b>balayage</b> de l'arrivee : tout est noir, sauf les aretes de la grotte que dessine la
 *       couleur de la strate, et un anneau part du joueur jusqu'au bout de la vue en revelant tout
 *       sur son passage (2,4 s), puis l'effet s'efface ({@link DiscoveryOverlay}) ;</li>
 *   <li>la <b>mort</b> : le monde se delave en bleu-gris, un vignettage rouge bat sur les bords, et
 *       une colonne de lumiere rouge monte d'ou le joueur est tombe, deux losanges tournant au sol
 *       ({@link DeathOverlay}) ;</li>
 *   <li>le <b>mur qui s'effondre</b> : la lueur de la strate qui monte pendant la charge, l'eclair
 *       quand il cede, et l'onde de choc qui deforme l'image ({@link PassageEffects}) ;</li>
 *   <li>l'<b>ambiance</b> de chaque strate, tout le temps : rayons de lumiere, brume de chaleur,
 *       reflets de l'eau, halo, teinte, vignettage, brume, et le bord qui bat quand la strate
 *       blesse ({@link CaveAmbience}).</li>
 * </ul>
 */
@EventBusSubscriber(Dist.CLIENT)
public final class CaveWorldEffects {

    private static final BindGroupLayout LAYOUT = BindGroupLayout.builder()
            .withSampler("SceneSampler")
            .withSampler("DepthSampler")
            .withUniform("FallendorWorld", UniformType.UNIFORM_BUFFER)
            .build();

    static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
            .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "post/fallendor_world"))
            .withBindGroupLayout(LAYOUT)
            .withLocation(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "pipeline/fallendor_world"))
            .build();

    /** Une matrice, sept vecteurs, puis ceux de l'ambiance (std140). */
    private static final int UNIFORM_SIZE = 64 + (7 + CaveAmbience.vectors()) * 16;
    /** La vitesse du delavage de la mort, celle du jar (2,5 de l'ecart par seconde). */
    private static final float DEATH_RISE = 2.5f;

    private static GpuTexture scene;
    private static GpuTextureView sceneView;
    private static GpuBuffer uniforms;
    private static float death;
    private static long last;
    private static int state = -1;
    private static boolean failed;
    private static boolean logged;

    private CaveWorldEffects() {
    }

    @SubscribeEvent
    public static void onRegisterPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(PIPELINE);
    }

    @SubscribeEvent
    public static void onAfterLevel(RenderLevelStageEvent.AfterLevel event) {
        if (failed) {
            return;
        }
        try {
            render(event);
        } catch (Throwable error) {
            failed = true;
            DoHy.LOGGER.error("Effets des grottes de Fallendor : desactives pour cette session", error);
        }
    }

    private static void render(RenderLevelStageEvent.AfterLevel event) {
        Minecraft minecraft = Minecraft.getInstance();
        long now = Util.getMillis();
        float frame = last == 0L ? 0.0f : Math.min(0.25f, (now - last) / 1000.0f);
        last = now;
        CaveDeath.View dead = DeathOverlay.current();
        // le delavage de la mort monte et retombe en douceur
        death += ((dead != null ? 1.0f : 0.0f) - death) * Math.min(1.0f, frame * DEATH_RISE);
        if (death < 0.001f) {
            death = 0.0f;
        }
        boolean inCaves = minecraft.level != null && minecraft.level.dimension() == Fallendor.DIMENSION;
        if (!inCaves) {
            CaveAmbience.reset();
            return;
        }
        CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
        Vec3 eye = camera.pos;
        CaveAmbience.update(minecraft.level, minecraft.player, eye, frame, now);
        double scanTime = DiscoveryOverlay.scanSeconds(now);
        float scan = scanTime < 0.0d ? 0.0f
                : scanTime < 2.4d ? 1.0f : (float) Math.max(0.0d, 1.0d - (scanTime - 2.4d) / 0.8d);
        long strike = PassageEffects.strikeElapsed();
        float burst = strike < 0L || strike > 3700L ? 0.0f
                : strike < 1200L ? 0.12f * strike / 1200.0f : (float) (0.6d * Math.exp(-(strike - 1200.0d) / 220.0d));
        float wave = strike < 1200L || strike > 2100L ? -1.0f : (float) ((strike - 1200.0d) / 900.0d * 1.4d);
        double markerTime = dead == null ? -1.0d : DeathOverlay.seconds(now);
        if (scan <= 0.0f && death <= 0.0f && burst <= 0.0f && wave < 0.0f && markerTime < 0.0d
                && !CaveAmbience.active()) {
            return;
        }
        if (!ready()) {
            return;
        }
        RenderTarget main = minecraft.gameRenderer.mainRenderTarget();
        GpuDevice device = RenderSystem.getDevice();
        prepare(device, main);

        Matrix4f projection = new Matrix4f(camera.projectionMatrix);
        // le tampon de profondeur va de 0 a 1 (le loin a 0), ou de -1 a 1 selon la carte : on le lit
        Vector4f far = projection.transform(new Vector4f(0.0f, 0.0f, -1000.0f, 1.0f));
        float depthMode = far.z / far.w < -0.5f ? 1.0f : 0.0f;
        if (!logged) {
            logged = true;
            DoHy.LOGGER.info("Effets des grottes de Fallendor : profondeur {}", depthMode > 0.5f ? "-1..1" : "0..1");
        }
        Matrix4f inverse = projection.mul(new Matrix4f(event.getModelViewMatrix()), new Matrix4f()).invert();
        int tint = DiscoveryOverlay.color();
        int burstColor = PassageEffects.strikeColor();
        double renderDistance = minecraft.options.getEffectiveRenderDistance() * 16.0d + 16.0d;
        float radius = (float) (renderDistance * Anim.Ease.SINE_IN.apply((float) Math.min(1.0d,
                Math.max(0.0d, scanTime) / 2.4d)));
        float appear = markerTime < 0.0d ? 0.0f : Anim.Ease.QUART_OUT.apply((float) Math.min(1.0d, markerTime / 0.8d));
        Vec3 fall = dead == null ? eye : new Vec3(dead.x(), dead.y(), dead.z());

        CommandEncoder encoder = device.createCommandEncoder();
        encoder.copyTextureToTexture(main.getColorTexture(), scene, 0, 0, 0, 0, 0, main.width, main.height);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder builder = Std140Builder.onStack(stack, UNIFORM_SIZE);
            builder.putMat4f(inverse);
            builder.putVec4(red(tint), green(tint), blue(tint), 1.0f);
            builder.putVec4(red(burstColor), green(burstColor), blue(burstColor), 1.0f);
            builder.putVec4((float) (fall.x - eye.x), (float) (fall.y - eye.y), (float) (fall.z - eye.z), death);
            builder.putVec4((float) markerTime, appear, 0.0f, 0.0f);
            builder.putVec4(scan, radius, Math.max(camera.depthFar, (float) renderDistance), depthMode);
            builder.putVec4(burst, wave, (now % 3600000L) / 1000.0f, main.width / (float) Math.max(1, main.height));
            builder.putVec4(1.0f / main.width, 1.0f / main.height, 0.0f, 0.0f);
            CaveAmbience.write(builder, eye, now);
            encoder.writeToBuffer(uniforms.slice(), builder.get());
        }
        try (RenderPass pass = encoder.createRenderPass(() -> "dohy fallendor world", main.getColorTextureView(),
                Optional.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("FallendorWorld", uniforms);
            pass.bindTexture("SceneSampler", sceneView,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.bindTexture("DepthSampler", main.getDepthTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.draw(3, 1, 0, 0);
        }
    }

    /** Le shader se compile-t-il sur cette carte ? Vu une fois par chargement des ressources. */
    private static boolean ready() {
        if (state < 0) {
            GpuDevice device = RenderSystem.tryGetDevice();
            if (device == null) {
                return false;
            }
            boolean valid = device.precompilePipeline(PIPELINE).isValid();
            state = valid ? 1 : 0;
            if (!valid) {
                DoHy.LOGGER.warn("Effets des grottes de Fallendor : shader refuse par la carte graphique");
            }
        }
        return state == 1;
    }

    /** Une copie de l'image du monde, a sa taille, et le tampon de nos valeurs. */
    private static void prepare(GpuDevice device, RenderTarget main) {
        GpuTexture color = main.getColorTexture();
        if (scene == null || scene.isClosed() || scene.getWidth(0) != main.width || scene.getHeight(0) != main.height
                || scene.getFormat() != color.getFormat()) {
            if (sceneView != null) {
                sceneView.close();
            }
            if (scene != null) {
                scene.close();
            }
            scene = device.createTexture(() -> "dohy fallendor scene",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, color.getFormat(), main.width,
                    main.height, 1, 1);
            sceneView = device.createTextureView(scene);
        }
        if (uniforms == null || uniforms.isClosed()) {
            uniforms = device.createBuffer(() -> "dohy fallendor world", GpuBuffer.USAGE_UNIFORM
                    | GpuBuffer.USAGE_COPY_DST, UNIFORM_SIZE);
        }
    }

    /** Le shader se relit avec les ressources. */
    static void reload() {
        state = -1;
        failed = false;
    }

    private static float red(int color) {
        return ((color >> 16) & 0xFF) / 255.0f;
    }

    private static float green(int color) {
        return ((color >> 8) & 0xFF) / 255.0f;
    }

    private static float blue(int color) {
        return (color & 0xFF) / 255.0f;
    }
}
