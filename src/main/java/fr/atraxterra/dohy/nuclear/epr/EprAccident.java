package fr.atraxterra.dohy.nuclear.epr;

import fr.atraxterra.dohy.nuclear.shelter.DirectRadiation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * L'accident grave de l'EPR vu du monde : ce que le reacteur dit, montre et relache a chaque stade
 * ({@link EprCore.Melt}).
 *
 * <ul>
 *   <li>Le coeur decouvert, puis fondu dans la cuve : les joueurs a moins de 64 blocs sont prevenus ;
 *       la double enceinte retient tout.</li>
 *   <li>La cuve cede : son fond se dechire dans un fracas de vapeur et de fumee (le fond perce,
 *       {@link EprPartBlock#PERCEE}), le corium s'en ecoule dans le puits et luit derriere les hublots
 *       du radier ({@link EprBlock#CORIUM}), noye par la bache, qui bout. Pendant la coulee, il se
 *       repand sous le reacteur ({@link #spread}) : les blocs de corium de NTM ({@code hbm:block_corium},
 *       {@code hbm:block_corium_cobble}) remplacent le sol sous le socle et debordent tout autour, comme
 *       sous un RBMK fondu.</li>
 *   <li>Le recuperateur a sec : le corium ronge le radier, l'enceinte fume a son pied.</li>
 *   <li>Le radier perce : le corium descend plus bas sous le reacteur, et son coeur, le corium coulant
 *       de NTM ({@code hbm:corium_block}), s'enfonce dans le sol ; du radon dense de NTM et des
 *       retombees s'echappent pendant vingt minutes ; tout le serveur l'apprend.</li>
 *   <li>Un reacteur casse le coeur fondu laisse son corium sur place, et du radon.</li>
 * </ul>
 */
final class EprAccident {

    /** Les rejets durent vingt minutes apres la percee du radier. */
    static final double RELEASE_SECONDS = 1_200.0d;
    /** Les joueurs prevenus : a moins de 64 blocs. */
    static final int WARN_RADIUS = 64;
    /** Le corium se repand sous le reacteur pendant les deux premieres minutes et demie de la coulee. */
    static final double SPREAD_SECONDS = 150.0d;
    /** Jusqu'ou (blocs, depuis l'axe de la cuve) : sous tout le socle, et un bloc au-dela de ses bords. */
    static final double SPREAD_RADIUS = 3.6d;
    /** Plus bas, sous le puits seulement. */
    static final double SPREAD_DEEP = 1.6d;

    /** Le corium coulant de NTM : celui que laissent ses propres reacteurs en fondant ; il fige seul. */
    private static final Identifier CORIUM_FLOW = Identifier.fromNamespaceAndPath("hbm", "corium_block");
    private static final Identifier CORIUM = Identifier.fromNamespaceAndPath("hbm", "block_corium");
    private static final Identifier CORIUM_COBBLE = Identifier.fromNamespaceAndPath("hbm", "block_corium_cobble");
    private static final Identifier RADON = Identifier.fromNamespaceAndPath("hbm", "gas_radon_dense");
    private static final Identifier FALLOUT = Identifier.fromNamespaceAndPath("hbm", "fallout");

    /** Un reacteur casse, le coeur abime : ce qu'il faudra relacher une fois ses parties retirees. */
    private record Broken(Direction facing, EprCore.Melt melt, double damage) {
    }

    private static final Map<GlobalPos, Broken> PENDING = new HashMap<>();

    private EprAccident() {
    }

    // -- Les stades -------------------------------------------------------------------------------

    /** Le reacteur passe a un autre stade de l'accident grave. */
    static void stage(ServerLevel level, BlockPos pos, Direction facing, EprCore.Melt from, EprCore.Melt to) {
        switch (to) {
            case CUVE -> warn(level, pos, "EPR : le coeur fond ! La cuve tient encore cinq minutes.");
            case RECUPERATEUR -> {
                if (from != EprCore.Melt.A_SEC) {
                    rupture(level, pos, facing);
                }
                warn(level, pos, from == EprCore.Melt.A_SEC
                        ? "EPR : le recuperateur est de nouveau noye, le corium refroidit."
                        : "EPR : la cuve a cede ! Le corium coule par le fond perce dans le recuperateur."
                        + " La bache le noie.");
            }
            case A_SEC -> warn(level, pos, "EPR : le recuperateur est a sec, le corium ronge le radier !"
                    + " Il faut de l'eau dans la bache.");
            case PERCEE -> {
                int placed = meltThrough(level, pos, facing);
                String where = pos.getX() + " " + pos.getY() + " " + pos.getZ();
                Component text = Component.literal("EPR (" + where + ") : le radier est perce, le corium sort de"
                        + " l'enceinte ! Radon et retombees.").withStyle(ChatFormatting.DARK_RED);
                for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                    player.sendSystemMessage(text);
                }
                level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.0f, 0.5f);
                fr.atraxterra.dohy.DoHy.LOGGER.info("EPR {} : radier perce, {} bloc(s) de corium", where, placed);
            }
            default -> {
            }
        }
    }

    /**
     * Le fond de cuve se dechire : un fracas sourd, et le puits crache fumee, vapeur et gouttes de
     * corium. L'enceinte tient : rien n'est detruit.
     */
    static void rupture(ServerLevel level, BlockPos pos, Direction facing) {
        BlockPos pit = Epr.toWorld(pos, facing, Epr.WIDTH / 2, 1, Epr.DEPTH / 2);
        double x = pit.getX() + 0.5d;
        double y = pit.getY() + 0.6d;
        double z = pit.getZ() + 0.5d;
        level.playSound(null, pit, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.5f, 0.55f);
        level.playSound(null, pit, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 2.0f, 0.5f);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 40, 0.8d, 0.4d, 0.8d, 0.06d);
        level.sendParticles(ParticleTypes.CLOUD, x, y + 0.5d, z, 30, 0.8d, 0.4d, 0.8d, 0.08d);
        level.sendParticles(ParticleTypes.LAVA, x, y, z, 24, 0.6d, 0.2d, 0.6d, 0.0d);
        level.sendParticles(ParticleTypes.FLAME, x, y, z, 20, 0.7d, 0.3d, 0.7d, 0.03d);
    }

    /** Le coeur se decouvre : les gaines chauffent et s'oxydent. */
    static void uncovered(ServerLevel level, BlockPos pos) {
        warn(level, pos, "EPR : le coeur est decouvert, les gaines s'oxydent ! Remettez de l'eau au primaire.");
    }

    /** Les soupapes du pressuriseur s'ouvrent : le gave-ouvert commence. */
    static void relief(ServerLevel level, BlockPos pos) {
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().distSqr(pos) <= 32 * 32) {
                player.sendSystemMessage(Component.literal("EPR : soupapes du pressuriseur ouvertes, l'injection de"
                        + " securite prend le relais.").withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    /**
     * Une fois par seconde : le sifflement des soupapes, le corium qui coule (pour : son debit, 0 a 1)
     * et la bache qui bout dessus, la fumee a sec, les rejets apres la percee. Gouttes, vapeur et fumee
     * du puits sont dessinees par le client ({@code EprRenderer}).
     */
    static void effects(ServerLevel level, BlockPos pos, Direction facing, EprCore core, double pour) {
        RandomSource random = level.getRandom();
        long second = level.getGameTime() / 20L;
        if (core.reliefOpen() && second % 2L == 0L) {
            level.playSound(null, Epr.toWorld(pos, facing, 2, 10, 2), SoundEvents.LAVA_EXTINGUISH,
                    SoundSource.BLOCKS, 0.8f, 0.4f);
        }
        EprCore.Melt melt = core.melt();
        BlockPos pit = Epr.toWorld(pos, facing, Epr.WIDTH / 2, 1, Epr.DEPTH / 2);
        if (pour > 0.0d) {
            level.playSound(null, pit, SoundEvents.LAVA_AMBIENT, SoundSource.BLOCKS, 0.6f + (float) pour, 0.6f);
            if (random.nextDouble() < pour) {
                level.playSound(null, pit, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 1.0f, 0.5f);
            }
        }
        if (melt == EprCore.Melt.RECUPERATEUR && second % 3L == 0L) {
            level.playSound(null, pit, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.7f, 0.6f);
        }
        if (melt == EprCore.Melt.A_SEC || melt == EprCore.Melt.PERCEE) {
            // l'enceinte fume a son pied, aux quatre coins
            int[][] corners = {{0, 0}, {4, 0}, {0, 4}, {4, 4}};
            for (int[] corner : corners) {
                BlockPos at = Epr.toWorld(pos, facing, corner[0], 0, corner[1]);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5d, at.getY() + 1.2d, at.getZ() + 0.5d,
                        2, 0.4d, 0.2d, 0.4d, 0.01d);
            }
            if (random.nextInt(4) == 0) {
                level.playSound(null, pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 1.5f, 0.5f);
            }
        }
        if (melt != EprCore.Melt.PERCEE || core.meltSeconds() > RELEASE_SECONDS) {
            return;
        }
        if (random.nextDouble() < 0.6d) {
            radon(level, around(pos, facing, random));
        }
        if (second % 10L == 0L && DirectRadiation.worldEffects(level)) {
            for (int i = 0; i < 2; i++) {
                fallout(level, pos, random);
            }
        }
    }

    // -- Le reacteur casse -------------------------------------------------------------------------

    /** Le reacteur va disparaitre : si son coeur est abime, on note quoi relacher. */
    static void broken(Level level, BlockPos pos, Direction facing, EprCore core) {
        if (core.melt() != EprCore.Melt.NONE || core.damage() > 0.0d) {
            PENDING.put(GlobalPos.of(level.dimension(), pos), new Broken(facing, core.melt(), core.damage()));
        }
    }

    /** Les parties sont retirees : le corium reste ou il etait, le radon s'echappe. */
    static void afterRemoval(ServerLevel level, BlockPos pos) {
        Broken broken = PENDING.remove(GlobalPos.of(level.dimension(), pos));
        if (broken == null) {
            return;
        }
        RandomSource random = level.getRandom();
        if (broken.melt() != EprCore.Melt.NONE) {
            // le corium au fond du recuperateur, sur 3 x 3
            for (int x = 1; x <= 3; x++) {
                for (int z = 1; z <= 3; z++) {
                    BlockPos at = Epr.toWorld(pos, broken.facing(), x, 0, z);
                    if (level.getBlockState(at).canBeReplaced()) {
                        corium(x == 2 || z == 2).ifPresent(state -> level.setBlock(at, state, Block.UPDATE_ALL));
                    }
                }
            }
        }
        int puffs = broken.melt() != EprCore.Melt.NONE ? 24 : 2 + (int) Math.round(broken.damage() * 10.0d);
        for (int i = 0; i < puffs; i++) {
            radon(level, Epr.toWorld(pos, broken.facing(), random.nextInt(Epr.WIDTH), 1 + random.nextInt(4),
                    random.nextInt(Epr.DEPTH)));
        }
        warn(level, pos, broken.melt() != EprCore.Melt.NONE
                ? "Le reacteur EPR casse laisse son corium a nu : radon et rayonnement !"
                : "Le reacteur EPR casse relache le radon de son coeur abime.");
    }

    // -- Le corium sous le reacteur ------------------------------------------------------------------

    /**
     * Le corium se repand sous le reacteur, {@code seconds} apres que la cuve a cede : les cases d'un
     * disque sous le socle (un peu au-dela de ses bords), puis plus bas sous le puits, du centre vers le
     * bord, au fil de la coulee. Ce sont les blocs de corium de NTM, tels qu'il les laisse figer sous un
     * RBMK fondu : du corium plein au coeur de la masse, ailleurs un tiers de corium et deux tiers de
     * corium concasse (qui degaze du radon, chez NTM). Recueilli par le radier, il reste en place.
     * {@code done} : les cases deja faites ; rend le nouveau compte.
     */
    static int spread(ServerLevel level, BlockPos pos, Direction facing, int done, double seconds) {
        List<BlockPos> cells = spreadCells(pos, facing);
        int target = (int) Math.min(cells.size(), Math.ceil(cells.size() * seconds / SPREAD_SECONDS));
        if (target <= done) {
            return done;
        }
        BlockPos center = Epr.toWorld(pos, facing, Epr.WIDTH / 2, -1, Epr.DEPTH / 2);
        for (int i = done; i < target; i++) {
            BlockPos at = cells.get(i);
            if (!level.isLoaded(at) || !meltable(level, at)) {
                continue;
            }
            boolean core = at.distSqr(center) <= 2.25d;
            RandomSource pick = RandomSource.create(at.asLong());
            Optional<BlockState> corium = corium(core || pick.nextInt(3) == 0);
            if (corium.isEmpty()) {
                return target;
            }
            level.setBlock(at, corium.get(), Block.UPDATE_ALL);
            if (level.getBlockState(at.above()).isAir()) {
                // il affleure : le sol gresille
                level.sendParticles(ParticleTypes.LAVA, at.getX() + 0.5d, at.getY() + 1.0d, at.getZ() + 0.5d, 4,
                        0.3d, 0.05d, 0.3d, 0.0d);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5d, at.getY() + 1.1d, at.getZ() + 0.5d,
                        2, 0.3d, 0.1d, 0.3d, 0.01d);
                level.playSound(null, at, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.8f, 0.6f);
            }
        }
        return target;
    }

    /**
     * Les cases ou le corium se repand, dans l'ordre : sous le puits d'abord, puis vers le bord, un peu au
     * hasard (toujours le meme pour un reacteur donne).
     */
    static List<BlockPos> spreadCells(BlockPos pos, Direction facing) {
        BlockPos center = Epr.toWorld(pos, facing, Epr.WIDTH / 2, -1, Epr.DEPTH / 2);
        RandomSource random = RandomSource.create(pos.asLong());
        List<BlockPos> cells = new ArrayList<>();
        Map<BlockPos, Double> order = new HashMap<>();
        int reach = (int) Math.ceil(SPREAD_RADIUS);
        for (int depth = 0; depth < 2; depth++) {
            double radius = depth == 0 ? SPREAD_RADIUS : SPREAD_DEEP;
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d > radius) {
                        continue;
                    }
                    BlockPos at = center.offset(dx, -depth, dz);
                    cells.add(at);
                    order.put(at, d + depth * 1.5d + random.nextDouble() * 0.9d);
                }
            }
        }
        cells.sort(Comparator.comparingDouble(order::get));
        return cells;
    }

    /** Le corium fond-il cette case ? Le terrain, l'air, l'eau : pas la roche du fond, ni une machine. */
    private static boolean meltable(ServerLevel level, BlockPos at) {
        BlockState here = level.getBlockState(at);
        if (level.isOutsideBuildHeight(at) || here.hasBlockEntity() || here.is(DoHyEpr.PART.get())
                || here.is(DoHyEpr.CONSOLE_PART.get()) || here.getDestroySpeed(level, at) < 0.0f) {
            return false;
        }
        Identifier id = BuiltInRegistries.BLOCK.getKey(here.getBlock());
        return !id.equals(CORIUM_FLOW) && !id.equals(CORIUM) && !id.equals(CORIUM_COBBLE);
    }

    // -- Le monde ----------------------------------------------------------------------------------

    /**
     * Le corium passe sous le radier, sous ce qu'il avait recouvert : 3 x 3 sous le recuperateur, puis
     * une croix, puis une case, de trois a cinq blocs sous le socle, a la place du terrain (ni la roche
     * du fond ni les blocs a inventaire) ; et son coeur, encore liquide, continue : le corium coulant de
     * NTM, plein, qui fond le sol sous lui et s'enfonce comme celui des reacteurs de NTM, jusqu'a ce
     * qu'il fige. Rend le nombre de blocs poses.
     */
    static int meltThrough(ServerLevel level, BlockPos pos, Direction facing) {
        int placed = 0;
        for (int depth = 3; depth <= 5; depth++) {
            for (int x = 1; x <= 3; x++) {
                for (int z = 1; z <= 3; z++) {
                    boolean cross = x == 2 || z == 2;
                    boolean center = x == 2 && z == 2;
                    if ((depth == 4 && !cross) || (depth == 5 && !center)) {
                        continue;
                    }
                    BlockPos at = Epr.toWorld(pos, facing, x, -depth, z);
                    if (!meltable(level, at)) {
                        continue;
                    }
                    Optional<BlockState> corium = corium(cross);
                    if (corium.isPresent()) {
                        level.setBlock(at, corium.get(), Block.UPDATE_ALL);
                        placed++;
                    }
                }
            }
        }
        BlockPos plume = Epr.toWorld(pos, facing, Epr.WIDTH / 2, -6, Epr.DEPTH / 2);
        Optional<BlockState> flow = flowing();
        if (flow.isPresent() && level.isLoaded(plume) && meltable(level, plume)) {
            level.setBlock(plume, flow.get(), Block.UPDATE_ALL);
            placed++;
        }
        return placed;
    }

    /**
     * Le corium coulant de NTM, plein (son niveau le plus haut, cinq quanta) : chez NTM, il fond ce qui
     * resiste peu sous lui et s'enfonce, puis fige en corium.
     */
    private static Optional<BlockState> flowing() {
        return ntm(CORIUM_FLOW).map(state -> {
            Property<?> level = state.getBlock().getStateDefinition().getProperty("level");
            if (level instanceof IntegerProperty integer) {
                int full = integer.getPossibleValues().stream().max(Integer::compare).orElse(0);
                return state.setValue(integer, full);
            }
            return state;
        });
    }

    /** Le corium de NTM : le bloc plein au centre et en croix, le corium concasse aux coins. */
    private static Optional<BlockState> corium(boolean solid) {
        Optional<BlockState> first = ntm(solid ? CORIUM : CORIUM_COBBLE);
        return first.isPresent() ? first : ntm(solid ? CORIUM_COBBLE : CORIUM);
    }

    /** Une case d'air au pied du reacteur, juste dehors. */
    private static BlockPos around(BlockPos pos, Direction facing, RandomSource random) {
        int side = random.nextInt(4);
        int along = random.nextInt(Epr.WIDTH);
        int x = side == 0 ? -1 : side == 1 ? Epr.WIDTH : along;
        int z = side == 2 ? -1 : side == 3 ? Epr.DEPTH : side < 2 ? random.nextInt(Epr.DEPTH) : along;
        return Epr.toWorld(pos, facing, x, random.nextInt(3), z);
    }

    /** Du radon dense de NTM, si la case est libre. */
    private static void radon(ServerLevel level, BlockPos at) {
        Optional<BlockState> gas = ntm(RADON);
        if (gas.isPresent() && level.isLoaded(at) && level.getBlockState(at).isAir()) {
            level.setBlock(at, gas.get(), Block.UPDATE_ALL);
        }
    }

    /** Des retombees de NTM sur le sol, a moins de 16 blocs. */
    private static void fallout(ServerLevel level, BlockPos pos, RandomSource random) {
        Optional<BlockState> layer = ntm(FALLOUT);
        if (layer.isEmpty()) {
            return;
        }
        int x = pos.getX() + random.nextInt(33) - 16;
        int z = pos.getZ() + random.nextInt(33) - 16;
        BlockPos column = new BlockPos(x, pos.getY(), z);
        if (!level.isLoaded(column)) {
            return;
        }
        BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        if (Math.abs(top.getY() - pos.getY()) <= 16 && level.getBlockState(top).isAir()
                && layer.get().canSurvive(level, top)) {
            level.setBlock(top, layer.get(), Block.UPDATE_ALL);
        }
    }

    private static void warn(ServerLevel level, BlockPos pos, String text) {
        Component line = Component.literal(text).withStyle(ChatFormatting.RED);
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().distSqr(pos) <= WARN_RADIUS * WARN_RADIUS) {
                player.sendSystemMessage(line);
            }
        }
    }

    private static Optional<BlockState> ntm(Identifier id) {
        return BuiltInRegistries.BLOCK.getOptional(id).map(Block::defaultBlockState)
                .filter(state -> !state.is(Blocks.AIR));
    }
}
