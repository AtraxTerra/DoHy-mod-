package fr.atraxterra.dohy.client.fallendor;

import fr.atraxterra.dohy.fallendor.Fallendor;
import fr.atraxterra.dohy.fallendor.Stratum;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ParticleUtils;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;

/**
 * Ce qui tombe et flotte dans les grottes, comme les chutes d'ambiance de la V13
 * ({@code AmbienceFallRenderer}, {@code AmbienceFallKind}, {@code AmbienceFallParticle}).
 *
 * <p>Les particules de la V13 sont celles des versions recentes du jeu, recopiees dans son jar pour
 * la 1.7.10 : la poussiere qui tombe teintee comme son bloc ({@code DUST}, la texture
 * {@code generic}), les gouttes ({@code DRIP}), les lucioles ({@code FIREFLY}), le pollen
 * ({@code POLLEN}, au mouvement des cendres), les feuilles qui tourbillonnent ({@code LEAF},
 * {@code TINTED}, {@code CHERRY}...). La 26.2 les a d'origine : on prend les siennes. Ce que la V13
 * ajoutait, et qui est repris ici, c'est leur source : la poussiere et les gouttes naissent sous la
 * roche du plafond ({@code spawn}, sous une face libre), les autres autour du joueur, dans un rayon
 * ({@code scatter}), a une cadence propre a chaque strate. La configuration des serveurs de Paladium
 * n'etant pas dans le jar, les cadences sont les notres. Le reglage des particules du joueur compte,
 * comme dans le jar : rien au minimum, un tiers en reduit.
 */
@EventBusSubscriber(Dist.CLIENT)
public final class CaveFalls {

    /** Ou nait une particule : sous le plafond, dans l'air autour du joueur, pres du sol, dans l'eau. */
    private enum Place {
        CEILING, AIR, GROUND, WATER
    }

    /**
     * Une source de la strate : sa particule ({@code null} pour la poussiere de la roche du plafond),
     * ou elle nait, dans quel rayon, et combien par tick en moyenne.
     */
    private record Source(ParticleOptions particle, Place place, float radius, float rate) {
    }

    private static final RandomSource RANDOM = RandomSource.create();

    /** Le plus haut ou l'on cherche le plafond, au-dessus du joueur. */
    private static final int CEILING_REACH = 24;

    private static List<List<Source>> strata;

    private CaveFalls() {
    }

    /** Les sources de chaque strate, de la Plaine a la Volcanique (faites au premier tick : les particules). */
    private static List<List<Source>> strata() {
        if (strata == null) {
            strata = List.of(
                    // La Plaine : des lucioles pres du sol, du pollen, des feuilles qui tombent de la voute.
                    List.of(new Source(ParticleTypes.FIREFLY, Place.GROUND, 16.0f, 0.08f),
                            new Source(ParticleTypes.SPORE_BLOSSOM_AIR, Place.AIR, 12.0f, 0.5f),
                            new Source(ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, 0xFF5E9A3A),
                                    Place.CEILING, 16.0f, 0.12f)),
                    // La Pierre : la poussiere de la roche, des gouttes d'eau.
                    List.of(new Source(null, Place.CEILING, 16.0f, 0.8f),
                            new Source(ParticleTypes.DRIPPING_DRIPSTONE_WATER, Place.CEILING, 16.0f, 0.15f)),
                    // La Toxique : des spores qui flottent et qui tombent, de la poussiere (les spores
                    // vivent 25 a 50 s et les fleurs de spores de la strate en lachent deja).
                    List.of(new Source(ParticleTypes.SPORE_BLOSSOM_AIR, Place.AIR, 14.0f, 0.6f),
                            new Source(ParticleTypes.FALLING_SPORE_BLOSSOM, Place.CEILING, 16.0f, 0.25f),
                            new Source(null, Place.CEILING, 16.0f, 0.4f)),
                    // L'Aquatique : les particules de l'eau, des bulles.
                    List.of(new Source(ParticleTypes.UNDERWATER, Place.WATER, 12.0f, 2.0f),
                            new Source(ParticleTypes.BUBBLE, Place.WATER, 10.0f, 0.3f)),
                    // La Volcanique : des cendres, de la cendre blanche, des gouttes de lave, de la poussiere.
                    List.of(new Source(ParticleTypes.ASH, Place.AIR, 14.0f, 1.5f),
                            new Source(ParticleTypes.WHITE_ASH, Place.AIR, 14.0f, 0.4f),
                            new Source(ParticleTypes.DRIPPING_LAVA, Place.CEILING, 16.0f, 0.1f),
                            new Source(null, Place.CEILING, 16.0f, 0.5f)));
        }
        return strata;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;
        if (minecraft.isPaused() || level == null || player == null || level.dimension() != Fallendor.DIMENSION) {
            return;
        }
        ParticleStatus status = minecraft.options.particles().get();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        // le jeu en garde deja deux sur trois en reduit : la moitie de plus, un tiers en tout
        float scale = status == ParticleStatus.DECREASED ? 0.5f : 1.0f;
        int here = Fallendor.stratumAt(player.getX(), player.getZ());
        int k = here >= 0 ? here : Fallendor.nearestStratum(player.getZ());
        for (Source source : strata().get(Math.clamp(k, 0, Stratum.COUNT - 1))) {
            float expected = source.rate() * scale;
            int count = (int) expected + (RANDOM.nextFloat() < expected - (int) expected ? 1 : 0);
            for (int index = 0; index < count; index++) {
                emit(level, player, source);
            }
        }
    }

    private static void emit(ClientLevel level, LocalPlayer player, Source source) {
        double angle = RANDOM.nextDouble() * Math.PI * 2.0d;
        double distance = Math.sqrt(RANDOM.nextDouble()) * source.radius();
        double x = player.getX() + Math.cos(angle) * distance;
        double z = player.getZ() + Math.sin(angle) * distance;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        switch (source.place()) {
            case CEILING -> {
                // le premier bloc plein au-dessus, sa face du dessous libre : la particule tombe de la roche
                cursor.set(x, player.getY() + 1.0d, z);
                if (!level.getBlockState(cursor).isAir()) {
                    return;
                }
                for (int step = 0; step < CEILING_REACH; step++) {
                    cursor.move(Direction.UP);
                    BlockState state = level.getBlockState(cursor);
                    if (state.isAir()) {
                        continue;
                    }
                    if (!state.isFaceSturdy(level, cursor, Direction.DOWN)) {
                        return;
                    }
                    ParticleOptions particle = source.particle() != null ? source.particle()
                            : new BlockParticleOption(ParticleTypes.FALLING_DUST, state);
                    ParticleUtils.spawnParticleBelow(level, cursor.immutable(), RANDOM, particle);
                    return;
                }
            }
            case AIR, GROUND -> {
                double y = source.place() == Place.GROUND ? player.getY() - 0.5d + RANDOM.nextDouble() * 3.0d
                        : player.getY() - 1.0d + RANDOM.nextDouble() * 7.0d;
                if (level.getBlockState(cursor.set(x, y, z)).isAir()) {
                    level.addParticle(source.particle(), x, y, z, 0.0d, 0.0d, 0.0d);
                }
            }
            case WATER -> {
                double y = player.getY() - 4.0d + RANDOM.nextDouble() * 8.0d;
                if (level.getFluidState(cursor.set(x, y, z)).is(FluidTags.WATER)) {
                    level.addParticle(source.particle(), x, y, z, 0.0d, 0.0d, 0.0d);
                }
            }
        }
    }
}
