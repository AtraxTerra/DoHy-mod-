package fr.atraxterra.dohy.client.helios.module;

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
import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.Choice;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

/**
 * Flou cinetique ({@code ModuleMotionBlur} du jar) : chaque image se melange a la precedente, sur
 * l'image du monde seulement (pas l'interface). La trainee dure le meme temps quel que soit le
 * nombre d'images par seconde : le melange vaut {@code exp(-dt / (persistance x intensite))}, la
 * persistance du mode etant celle du jar (8, 25 et 30 ms).
 */
@EventBusSubscriber(Dist.CLIENT)
public final class MotionBlurModule extends HeliosModule {

    public static final MotionBlurModule INSTANCE = new MotionBlurModule();

    public enum Mode implements Choice {
        ACCUMULATION("Accumulation", 0.008d),
        PHOSPHOR("Phosphore", 0.025d),
        AGGRESSIVE("Agressif", 0.03d);

        private final String label;
        private final double persistence;

        Mode(String label, double persistence) {
            this.label = label;
            this.persistence = persistence;
        }

        @Override
        public String label() {
            return label;
        }
    }

    private static final BindGroupLayout LAYOUT = BindGroupLayout.builder()
            .withSampler("CurrentSampler")
            .withSampler("PreviousSampler")
            .withUniform("HeliosMotionBlur", UniformType.UNIFORM_BUFFER)
            .build();

    static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
            .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "post/helios_motion_blur"))
            .withBindGroupLayout(LAYOUT)
            .withLocation(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "pipeline/helios_motion_blur"))
            .build();

    private static final int UNIFORM_SIZE = 16;

    private final NumberSetting intensity;
    private final ChoiceSetting<Mode> mode;

    private static GpuTexture current;
    private static GpuTextureView currentView;
    private static GpuTexture previous;
    private static GpuTextureView previousView;
    private static GpuBuffer uniforms;
    private static boolean reset = true;
    private static long lastFrame;
    private static int state = -1;
    private static boolean failed;

    private MotionBlurModule() {
        super("motionblur");
        intensity = setting(NumberSetting.create("motionBlurIntensity", 3.0d).range(1.0d, 10.0d, 1.0d)
                .name("Intensite").description("Longueur de la trainee, la meme quel que soit le nombre d'images "
                        + "par seconde."));
        mode = setting(ChoiceSetting.create("motionBlurMode", Mode.ACCUMULATION).name("Mode")
                .description("Accumulation : trainee douce, phosphore : remanence sur les zones claires, agressif :"
                        + " trainee tres marquee."));
        name("Flou cinetique");
        description("Ajoute une trainee de mouvement a l'image sans flouter l'interface.");
        category(HeliosCategory.VISUAL);
    }

    @Override
    protected void onDisable() {
        reset = true;
    }

    @SubscribeEvent
    public static void onRegisterPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(PIPELINE);
    }

    @SubscribeEvent
    public static void onAfterLevel(RenderLevelStageEvent.AfterLevel event) {
        if (!INSTANCE.active() || failed) {
            reset = true;
            return;
        }
        try {
            render();
        } catch (Throwable error) {
            failed = true;
            DoHy.LOGGER.error("Helios : flou cinetique desactive pour cette session", error);
        }
    }

    private static void render() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !ready()) {
            reset = true;
            return;
        }
        long now = System.nanoTime();
        double frame = lastFrame == 0L ? 1.0d : (now - lastFrame) / 1.0e9d;
        lastFrame = now;
        RenderTarget main = minecraft.gameRenderer.mainRenderTarget();
        GpuDevice device = RenderSystem.getDevice();
        prepare(device, main);
        CommandEncoder encoder = device.createCommandEncoder();
        GpuTexture color = main.getColorTexture();
        if (reset || frame > 0.25d) {
            reset = false;
            encoder.copyTextureToTexture(color, previous, 0, 0, 0, 0, 0, main.width, main.height);
            return;
        }
        Mode chosen = INSTANCE.mode.get();
        float blend = (float) Math.exp(-frame / (chosen.persistence * INSTANCE.intensity.value()));
        encoder.copyTextureToTexture(color, current, 0, 0, 0, 0, 0, main.width, main.height);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder builder = Std140Builder.onStack(stack, UNIFORM_SIZE);
            builder.putVec4(blend, 1.0f / 255.0f, chosen == Mode.PHOSPHOR ? 1.0f : 0.0f, 0.0f);
            encoder.writeToBuffer(uniforms.slice(), builder.get());
        }
        try (RenderPass pass = encoder.createRenderPass(() -> "dohy helios motion blur", main.getColorTextureView(),
                Optional.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("HeliosMotionBlur", uniforms);
            pass.bindTexture("CurrentSampler", currentView,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.bindTexture("PreviousSampler", previousView,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.draw(3, 1, 0, 0);
        }
        encoder.copyTextureToTexture(color, previous, 0, 0, 0, 0, 0, main.width, main.height);
    }

    private static boolean ready() {
        if (state < 0) {
            GpuDevice device = RenderSystem.tryGetDevice();
            if (device == null) {
                return false;
            }
            boolean valid = device.precompilePipeline(PIPELINE).isValid();
            state = valid ? 1 : 0;
            if (!valid) {
                DoHy.LOGGER.warn("Helios : shader du flou cinetique refuse par la carte graphique");
            }
        }
        return state == 1;
    }

    private static void prepare(GpuDevice device, RenderTarget main) {
        GpuTexture color = main.getColorTexture();
        if (current == null || current.isClosed() || current.getWidth(0) != main.width
                || current.getHeight(0) != main.height || current.getFormat() != color.getFormat()) {
            close();
            current = device.createTexture(() -> "dohy helios blur current",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, color.getFormat(), main.width,
                    main.height, 1, 1);
            currentView = device.createTextureView(current);
            previous = device.createTexture(() -> "dohy helios blur previous",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, color.getFormat(), main.width,
                    main.height, 1, 1);
            previousView = device.createTextureView(previous);
            reset = true;
        }
        if (uniforms == null || uniforms.isClosed()) {
            uniforms = device.createBuffer(() -> "dohy helios blur", GpuBuffer.USAGE_UNIFORM
                    | GpuBuffer.USAGE_COPY_DST, UNIFORM_SIZE);
        }
    }

    private static void close() {
        if (currentView != null) {
            currentView.close();
        }
        if (current != null) {
            current.close();
        }
        if (previousView != null) {
            previousView.close();
        }
        if (previous != null) {
            previous.close();
        }
        currentView = null;
        current = null;
        previousView = null;
        previous = null;
    }
}
