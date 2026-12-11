package fr.atraxterra.dohy.nuclear.pool;

import fr.atraxterra.dohy.DoHyAttachments;
import fr.atraxterra.dohy.nuclear.shelter.DirectRadiation;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * L'accident de piscine : un ratelier qui garde du combustible chaud sans eau autour (la piscine
 * s'est videe, a bouilli, ou on l'a pose a sec) chauffe, puis prend feu, comme la gaine de zirconium
 * d'un combustible use denoye.
 *
 * <ul>
 *   <li>A sec depuis 30 s : il fume et gresille, les joueurs a moins de 32 blocs sont prevenus.</li>
 *   <li>A sec depuis 120 s : le feu prend autour de lui ; il relache du radon dense de NTM (le gaz des
 *       dechets nucleaires) et des retombees de NTM sur le sol alentour, d'autant plus que son
 *       combustible est chaud. Son rayonnement, sans eau pour l'arreter, porte loin.</li>
 * </ul>
 * L'eau revenue (le ratelier noye ou une face d'eau), ou le combustible refroidi, l'arrete : le
 * compteur redescend de 5 par seconde.
 */
final class PoolAccident {

    /** A sec depuis 30 s : la fumee. */
    static final int SMOKE = 30;
    /** A sec depuis 120 s : le feu, le radon, les retombees. */
    static final int FIRE = 120;
    /** La chaleur (TU/t) a partir de laquelle un ratelier a sec chauffe dangereusement. */
    static final double HOT = 1.0d;

    private static final Identifier RADON = Identifier.fromNamespaceAndPath("hbm", "gas_radon_dense");
    private static final Identifier FALLOUT = Identifier.fromNamespaceAndPath("hbm", "fallout");

    private PoolAccident() {
    }

    /** Une fois par seconde, pour chaque ratelier. */
    static void second(ServerLevel level, BlockPos pos, BlockEntity rack) {
        RackHeat heat = rack.getData(DoHyAttachments.RACK_HEAT);
        double power = DecayHeat.of(rack, heat.temperature());
        boolean dry = power > HOT && PoolRack.waterFaces(level, pos, 0) == 0;
        int seconds = dry ? heat.dry() + 1 : Math.max(0, heat.dry() - 5);
        if (seconds != heat.dry()) {
            rack.setData(DoHyAttachments.RACK_HEAT, heat.withDry(seconds));
            rack.setChanged();
        }
        if (!dry) {
            return;
        }
        RandomSource random = level.getRandom();
        if (seconds >= SMOKE) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5d, pos.getY() + 1.0d, pos.getZ() + 0.5d,
                    2 + (int) Math.min(6.0d, power / 20.0d), 0.25d, 0.1d, 0.25d, 0.01d);
            if (random.nextInt(3) == 0) {
                level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.5f, 0.7f);
            }
        }
        if (seconds == SMOKE || seconds == FIRE) {
            warn(level, pos, seconds == SMOKE
                    ? "Un ratelier de piscine est a sec : son combustible chauffe, remets de l'eau !"
                    : "Un ratelier de piscine a sec prend feu : radon et retombees s'en echappent !");
        }
        if (seconds < FIRE) {
            return;
        }
        level.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5d, pos.getY() + 0.9d, pos.getZ() + 0.5d,
                3, 0.3d, 0.1d, 0.3d, 0.01d);
        if (seconds % 5 == 0) {
            ignite(level, pos, random);
        }
        double rate = Math.min(1.0d, 0.2d + power / 100.0d);
        if (random.nextDouble() < rate) {
            radon(level, pos, random);
        }
        if (seconds % 10 == 0 && DirectRadiation.worldEffects(level)) {
            int count = 1 + (int) Math.min(4.0d, power / 100.0d);
            for (int i = 0; i < count; i++) {
                fallout(level, pos, random);
            }
        }
    }

    /** Le feu prend dans une case d'air voisine, ou il peut tenir. */
    private static void ignite(ServerLevel level, BlockPos pos, RandomSource random) {
        Direction[] order = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        int start = random.nextInt(order.length);
        for (int i = 0; i < order.length; i++) {
            BlockPos cell = pos.relative(order[(start + i) % order.length]);
            if (level.getBlockState(cell).isAir() && BaseFireBlock.canBePlacedAt(level, cell, Direction.UP)) {
                level.setBlock(cell, BaseFireBlock.getState(level, cell), Block.UPDATE_ALL);
                return;
            }
        }
    }

    /** Du radon dense dans une case d'air voisine, comme les dechets nucleaires de NTM. */
    private static void radon(ServerLevel level, BlockPos pos, RandomSource random) {
        Optional<BlockState> gas = ntm(RADON);
        if (gas.isEmpty()) {
            return;
        }
        BlockPos cell = pos.relative(Direction.getRandom(random));
        if (level.getBlockState(cell).isAir()) {
            level.setBlock(cell, gas.get(), Block.UPDATE_ALL);
        }
    }

    /** Des retombees de NTM sur le sol, a moins de 6 blocs. */
    private static void fallout(ServerLevel level, BlockPos pos, RandomSource random) {
        Optional<BlockState> layer = ntm(FALLOUT);
        if (layer.isEmpty()) {
            return;
        }
        int x = pos.getX() + random.nextInt(13) - 6;
        int z = pos.getZ() + random.nextInt(13) - 6;
        BlockPos column = new BlockPos(x, pos.getY(), z);
        if (!level.isLoaded(column)) {
            return;
        }
        BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        if (Math.abs(top.getY() - pos.getY()) <= 8 && level.getBlockState(top).isAir()
                && layer.get().canSurvive(level, top)) {
            level.setBlock(top, layer.get(), Block.UPDATE_ALL);
        }
    }

    private static void warn(ServerLevel level, BlockPos pos, String text) {
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().distSqr(pos) <= 32 * 32) {
                player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.RED), true);
            }
        }
    }

    private static Optional<BlockState> ntm(Identifier id) {
        return BuiltInRegistries.BLOCK.getOptional(id).map(Block::defaultBlockState);
    }
}
