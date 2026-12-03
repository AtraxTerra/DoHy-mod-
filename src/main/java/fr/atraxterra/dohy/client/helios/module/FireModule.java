package fr.atraxterra.dohy.client.helios.module;

import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import org.joml.Matrix4f;

/**
 * Feu ({@code ModuleFire} du jar) : les flammes devant la camera, plus basses et plus
 * transparentes, et masquees sous Resistance au feu. Les deux flammes du jeu, decalees vers le bas
 * de la moitie de ce qu'on retire a leur hauteur.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class FireModule extends HeliosModule {

    public static final FireModule INSTANCE = new FireModule();

    private final NumberSetting size;
    private final NumberSetting opacity;

    private FireModule() {
        super("fire");
        size = setting(NumberSetting.create("size", 0.7d).range(0.1d, 1.5d, 0.05d).name("Hauteur")
                .description("Hauteur des flammes devant la camera, 1 comme Minecraft."));
        opacity = setting(NumberSetting.create("opacity", 0.9d).range(0.0d, 1.0d, 0.05d).name("Opacite")
                .description("Rend les flammes plus ou moins transparentes, 1 comme Minecraft."));
        name("Feu");
        description("Abaisse les flammes devant ta camera quand tu brules et les masque sous Resistance au feu.");
        category(HeliosCategory.VISUAL);
    }

    @SubscribeEvent
    public static void onOverlay(RenderBlockScreenEffectEvent event) {
        if (event.getOverlayType() != RenderBlockScreenEffectEvent.OverlayType.FIRE || !INSTANCE.active()) {
            return;
        }
        event.setCanceled(true);
        if (event.getPlayer().hasEffect(MobEffects.FIRE_RESISTANCE)) {
            return;
        }
        TextureAtlasSprite sprite = event.getSprites().get(ModelBakery.FIRE_1);
        float lower = (INSTANCE.size.floatValue() - 1.0f) / 2.0f;
        int alpha = Math.round(INSTANCE.opacity.floatValue() * 255.0f);
        if (alpha <= 0) {
            return;
        }
        int color = (alpha << 24) | 0xFFFFFF;
        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(),
                RenderTypes.fireScreenEffect(sprite.atlasLocation()), (pose, buffer) -> {
                    for (int side = 0; side < 2; side++) {
                        float sign = side * 2 - 1;
                        Matrix4f matrix = new Matrix4f(pose.pose())
                                .translate(-sign * 0.24f, -0.3f + lower, 0.0f)
                                .rotateY((float) Math.toRadians(sign * 10.0f));
                        quad(buffer, matrix, sprite, color);
                    }
                });
    }

    private static void quad(VertexConsumer buffer, Matrix4f matrix, TextureAtlasSprite sprite, int color) {
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        buffer.addVertex(matrix, -0.5f, -0.5f, -0.5f).setUv(u1, v1).setColor(color);
        buffer.addVertex(matrix, 0.5f, -0.5f, -0.5f).setUv(u0, v1).setColor(color);
        buffer.addVertex(matrix, 0.5f, 0.5f, -0.5f).setUv(u0, v0).setColor(color);
        buffer.addVertex(matrix, -0.5f, 0.5f, -0.5f).setUv(u1, v0).setColor(color);
    }
}
