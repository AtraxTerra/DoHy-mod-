package fr.atraxterra.dohy.client.yggdrasil;

import fr.atraxterra.dohy.client.botanist.LabMachineRenderer;
import fr.atraxterra.dohy.client.rpg.BedrockModel;
import fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilSeatBlockEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * L'Atelier des maitrises ({@code geometry.workbench_magic} d'Yggdrasil) : 39 pixels de large, 34
 * de haut, a 0,62 sur son bloc, recentre. Libre, il respire ({@code idle}) ; quand un joueur s'y
 * installe, il s'ouvre ({@code open}, 2,4 s) puis travaille ({@code active}). Une maitrise
 * debloquee l'illumine un instant.
 */
public class SeatRenderer extends LabMachineRenderer<YggdrasilSeatBlockEntity> {

    private static final int FULL_BRIGHT = 0xF000F0;
    /** L'eclat d'une maitrise debloquee, en ticks. */
    private static final long PULSE_TICKS = 20L;

    public SeatRenderer(BlockEntityRendererProvider.Context context) {
        super(0.62f, -0.5f, 6.5f, false);
    }

    @Override
    protected BedrockModel model() {
        return YggdrasilModels.seat();
    }

    @Override
    protected Identifier texture() {
        return YggdrasilModels.SEAT_TEXTURE;
    }

    private static long now(YggdrasilSeatBlockEntity seat) {
        return seat.getLevel() == null ? 0L : seat.getLevel().getGameTime();
    }

    @Override
    protected String clip(YggdrasilSeatBlockEntity seat) {
        if (!seat.inUse()) {
            return "idle";
        }
        return (now(seat) - seat.since()) / 20.0f < YggdrasilSeatBlockEntity.OPEN_SECONDS ? "open" : "active";
    }

    @Override
    protected float seconds(YggdrasilSeatBlockEntity seat, float age) {
        if (!seat.inUse()) {
            return age / 20.0f;
        }
        float used = Math.max(0.0f, (age - seat.since()) / 20.0f);
        return used < YggdrasilSeatBlockEntity.OPEN_SECONDS ? used : used - YggdrasilSeatBlockEntity.OPEN_SECONDS;
    }

    @Override
    public void extractRenderState(YggdrasilSeatBlockEntity seat, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay crumbling) {
        super.extractRenderState(seat, state, partialTick, camera, crumbling);
        if (seat.pulseTick() > 0L && now(seat) - seat.pulseTick() < PULSE_TICKS) {
            state.lightCoords = FULL_BRIGHT;
        }
    }
}
