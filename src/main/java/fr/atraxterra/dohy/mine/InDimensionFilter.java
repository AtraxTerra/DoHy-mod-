package fr.atraxterra.dohy.mine;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * Un placement qui ne pose sa feature que dans une dimension : {@code {"type": "dohy:in_dimension",
 * "dimension": "dohy:landes"}}. Les Landes prennent les biomes de l'overworld ; leurs minerais et
 * leurs salles a spawner sont ajoutes a ces biomes, et ce filtre les garde hors de la Terre.
 */
public final class InDimensionFilter extends PlacementFilter {

    public static final MapCodec<InDimensionFilter> CODEC = ResourceKey.codec(Registries.DIMENSION)
            .fieldOf("dimension").xmap(InDimensionFilter::new, filter -> filter.dimension);

    private final ResourceKey<Level> dimension;

    public InDimensionFilter(ResourceKey<Level> dimension) {
        this.dimension = dimension;
    }

    @Override
    protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
        return context.getLevel().getLevel().dimension() == dimension;
    }

    @Override
    public PlacementModifierType<?> type() {
        return DoHyLandes.IN_DIMENSION.get();
    }
}
