package fr.atraxterra.dohy.client.foundry;

import fr.atraxterra.dohy.palamod.PalaMod;
import fr.atraxterra.dohy.palamod.foundry.FoundryForgeBlockEntity;
import fr.atraxterra.dohy.palamod.foundry.PalaFoundry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Le cote client de la Fonderie ancestrale : le rendu du modele du jar, les etincelles et la fumee
 * de son foyer. L'ecran ({@link FoundryScreen}) est ouvert par le kit ({@code UiClient}).
 */
@EventBusSubscriber(Dist.CLIENT)
public final class FoundryClient {

    private FoundryClient() {
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PalaFoundry.FORGE_TYPE.get(), FoundryRenderer::new);
        FoundryForgeBlockEntity.clientTick = FoundryClient::embers;
    }

    /** Le modele et la planche de la cinematique se relisent avec les ressources. */
    @SubscribeEvent
    public static void onReloadListeners(AddClientReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "foundry_models"),
                (ResourceManagerReloadListener) manager -> FoundryModels.clear());
    }

    /** Au-dessus du foyer, au milieu du modele : de la fumee, et parfois une braise qui saute. */
    private static void embers(FoundryForgeBlockEntity forge) {
        Level level = forge.getLevel();
        Minecraft minecraft = Minecraft.getInstance();
        if (level == null || minecraft.player == null || level != minecraft.level) {
            return;
        }
        BlockPos pos = forge.getBlockPos();
        if (minecraft.player.distanceToSqr(pos.getX() + 0.5d, pos.getY() + 1.0d, pos.getZ() + 0.5d) > 48.0d * 48.0d) {
            return;
        }
        RandomSource random = level.getRandom();
        double x = pos.getX() + 0.5d;
        double y = pos.getY() + 1.55d;
        double z = pos.getZ() + 0.5d;
        if (random.nextInt(5) == 0) {
            level.addParticle(ParticleTypes.SMOKE, x + (random.nextDouble() - 0.5d) * 0.4d, y,
                    z + (random.nextDouble() - 0.5d) * 0.4d, 0.0d, 0.03d, 0.0d);
        }
        if (random.nextInt(14) == 0) {
            level.addParticle(ParticleTypes.LAVA, x + (random.nextDouble() - 0.5d) * 0.3d, y - 0.1d,
                    z + (random.nextDouble() - 0.5d) * 0.3d, 0.0d, 0.0d, 0.0d);
        }
        if (random.nextInt(9) == 0) {
            level.addParticle(ParticleTypes.SMALL_FLAME, x + (random.nextDouble() - 0.5d) * 0.5d, y - 0.05d,
                    z + (random.nextDouble() - 0.5d) * 0.5d, 0.0d, 0.01d, 0.0d);
        }
    }
}
