package fr.atraxterra.dohy.mine;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import java.util.function.Supplier;

/** Les Landes : le filtre de dimension de leurs features, la plateforme gardee. Voir {@link Landes}. */
public final class DoHyLandes {

    private static final DeferredRegister<PlacementModifierType<?>> PLACEMENTS =
            DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, DoHy.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DoHy.MOD_ID);

    /** {@code dohy:in_dimension} ({@link InDimensionFilter}). */
    public static final DeferredHolder<PlacementModifierType<?>, PlacementModifierType<InDimensionFilter>>
            IN_DIMENSION = PLACEMENTS.register("in_dimension", () -> () -> InDimensionFilter.CODEC);

    /** La plateforme de la tranche en cours, gardee sur la dimension des Landes. */
    public static final Supplier<AttachmentType<LandesArrival>> ARRIVAL = ATTACHMENTS.register("landes_arrival",
            () -> AttachmentType.builder(() -> LandesArrival.NONE)
                    .serialize(LandesArrival.MAP_CODEC, arrival -> arrival.period() != Long.MIN_VALUE)
                    .build());

    private DoHyLandes() {
    }

    public static void register(IEventBus modBus) {
        PLACEMENTS.register(modBus);
        ATTACHMENTS.register(modBus);
    }
}
