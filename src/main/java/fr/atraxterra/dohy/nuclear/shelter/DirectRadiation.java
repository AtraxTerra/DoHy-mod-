package fr.atraxterra.dohy.nuclear.shelter;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Le rayonnement direct des sources compactes : un bloc d'uranium, de plutonium, de combustible, de
 * corium solide rayonne en ligne droite, comme dans la vraie vie.
 *
 * <h2>La physique</h2>
 * La dose baisse avec le carre de la distance (deux fois plus loin, quatre fois moins : le rayonnement
 * se repartit sur une sphere de plus en plus grande), et chaque bloc traverse en arrete sa part, d'apres
 * sa densite (un facteur 10 tous les 70 g/cm2, la regle des abris : voir {@link Shelter}). A un bloc du
 * centre de la source (au contact), la dose est sa force ({@link DirectSources}), celle que NTM donne
 * quand on tient le bloc : au-dela, force / distance^2, fois ce qui passe a travers ce qu'il y a entre.
 * Un tas de sources se protege lui-meme : les blocs du coeur sont arretes par ceux de la surface.
 *
 * <h2>Le calcul</h2>
 * Chaque seconde, chaque joueur regarde les sections de 16 blocs a moins de 48 blocs de lui ; celles ou
 * il y a peut-etre une source (leur palette le dit sans rien lire) sont surveillees. Chaque section
 * surveillee, une fois par seconde (chacune a son tick, pas de pic de calcul), relit ses sources, laisse
 * de cote celles qui sont enterrees sous un metal ou une roche trop epais, et irradie toutes les
 * creatures vivantes a moins de 48 blocs : un rayon par source et par point du corps (le torse et la
 * tete), la dose moyenne des deux. NTM compte la dose comme la sienne : la tenue protege, le mode
 * creatif aussi, le compteur Geiger l'affiche. Les sources tres fortes (au-dela de 5 RAD/s) font aussi
 * mourir la vegetation autour d'elles, comme NTM le fait dans l'air irradie.
 *
 * <p>Le ratelier de piscine (le fut de piscine de NTM) est une source comme les autres, de la force de
 * son contenu : l'eau de la piscine l'arrete comme un mur (1 g/cm3, un facteur 10 tous les 70 cm),
 * d'ou les deux ou trois blocs d'eau qu'il faut au-dessus du combustible chaud.
 */
public final class DirectRadiation {

    /** La portee : au-dela de 48 blocs, une source n'est plus comptee. */
    static final double RANGE = 48.0d;
    /** Sous cette dose (RAD/s), la part d'une source est negligee. */
    static final double MIN_DOSE = 1.0e-4d;
    /** Au-dela de 5 RAD/s, NTM fait mourir la vegetation. */
    static final double WITHER_DOSE = 5.0d;
    /** Les sections a moins de 3 sections (48 blocs) d'un joueur sont surveillees. */
    private static final int WATCH = 3;
    /** Une section qu'aucun joueur n'a vue depuis 2 s est oubliee. */
    private static final int FORGET = 40;
    /** Au plus 256 sources par section et par point mesure (les plus fortes la ou il est). */
    private static final int MAX_SOURCES = 256;
    /** Au plus 8 000 rayons par section et par seconde (un elevage entier autour d'un tas de corium). */
    private static final int MAX_RAYS = 8000;
    /** Au plus 16 colonnes de vegetation regardees par section et par seconde. */
    private static final int MAX_WITHER = 16;

    /** Par monde : les sections ou il y a peut-etre une source, et le tick ou un joueur les a vues. */
    private static final Map<ResourceKey<Level>, Long2LongOpenHashMap> WATCHED = new HashMap<>();

    private DirectRadiation() {
    }

    /** Une source : un bloc, sa force (RAD/s a un bloc). */
    public record Source(int x, int y, int z, double strength, BlockState state) {

        Vec3 center() {
            return new Vec3(x + 0.5d, y + 0.5d, z + 0.5d);
        }
    }

    /**
     * Ce qu'une source donne a une creature : la distance (blocs), la matiere traversee (g/cm2, en
     * moyenne sur les points du corps ; infinie si plus rien ne passe) et la dose (RAD/s).
     */
    public record Share(Source source, double distance, double mass, double dose) {
    }

    /** Le monde change de joueurs ou s'arrete : on oublie tout. */
    static void reset() {
        WATCHED.clear();
    }

    /** Un tick du serveur : les joueurs de ce tick regardent autour d'eux, les sections de ce tick rayonnent. */
    static void tick(MinecraftServer server, int slot) {
        if (DirectSources.build(server).isEmpty()) {
            return;
        }
        long now = server.getTickCount();
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        for (int i = slot; i < players.size(); i += 20) {
            ServerPlayer player = players.get(i);
            if (!player.isSpectator() && player.level() instanceof ServerLevel level) {
                watch(level, player.blockPosition(), now);
            }
        }
        for (ServerLevel level : server.getAllLevels()) {
            Long2LongOpenHashMap watched = WATCHED.get(level.dimension());
            if (watched == null || watched.isEmpty()) {
                continue;
            }
            Boolean effects = null;
            ObjectIterator<Long2LongMap.Entry> entries = watched.long2LongEntrySet().fastIterator();
            while (entries.hasNext()) {
                Long2LongMap.Entry entry = entries.next();
                long key = entry.getLongKey();
                if (now - entry.getLongValue() > FORGET) {
                    entries.remove();
                    continue;
                }
                if (slot(key) != slot) {
                    continue;
                }
                if (effects == null) {
                    effects = NtmRadiation.worldEffects(level);
                }
                radiate(level, key, effects);
            }
        }
    }

    /** Le tick (0 a 19) ou rayonne cette section. */
    private static int slot(long key) {
        return Math.floorMod(Long.hashCode(key * 0x9E3779B97F4A7C15L), 20);
    }

    /** Les sections autour de ce point ou il y a peut-etre une source passent sous surveillance. */
    private static void watch(ServerLevel level, BlockPos center, long now) {
        int cx = SectionPos.blockToSectionCoord(center.getX());
        int cy = SectionPos.blockToSectionCoord(center.getY());
        int cz = SectionPos.blockToSectionCoord(center.getZ());
        Long2LongOpenHashMap watched = WATCHED.computeIfAbsent(level.dimension(), key -> new Long2LongOpenHashMap());
        for (int sx = cx - WATCH; sx <= cx + WATCH; sx++) {
            for (int sz = cz - WATCH; sz <= cz + WATCH; sz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(sx, sz);
                if (chunk == null) {
                    continue;
                }
                for (int sy = cy - WATCH; sy <= cy + WATCH; sy++) {
                    LevelChunkSection section = section(level, chunk, sy);
                    if (section != null && section.maybeHas(DirectSources::isSource)) {
                        watched.put(SectionPos.asLong(sx, sy, sz), now);
                    }
                }
            }
        }
    }

    /** La section {@code sy} de ce chunk, {@code null} hors du monde ou si elle n'est que de l'air. */
    private static LevelChunkSection section(ServerLevel level, LevelChunk chunk, int sy) {
        int blockY = SectionPos.sectionToBlockCoord(sy);
        if (blockY < level.getMinY() || blockY > level.getMaxY()) {
            return null;
        }
        int index = chunk.getSectionIndex(blockY);
        if (index < 0 || index >= chunk.getSectionsCount()) {
            return null;
        }
        LevelChunkSection section = chunk.getSection(index);
        return section.hasOnlyAir() ? null : section;
    }

    /** Une section rayonne sur les creatures autour d'elle, et sur la vegetation si NTM abime le monde. */
    private static void radiate(ServerLevel level, long key, boolean effects) {
        int sx = SectionPos.x(key);
        int sy = SectionPos.y(key);
        int sz = SectionPos.z(key);
        List<Source> sources = scan(level, sx, sy, sz);
        if (sources.isEmpty()) {
            return;
        }
        int x0 = SectionPos.sectionToBlockCoord(sx);
        int y0 = SectionPos.sectionToBlockCoord(sy);
        int z0 = SectionPos.sectionToBlockCoord(sz);
        AABB around = new AABB(x0, y0, z0, x0 + 16, y0 + 16, z0 + 16).inflate(RANGE);
        int[] budget = {MAX_RAYS};
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, around,
                entity -> entity.isAlive() && !entity.isSpectator())) {
            double dose = 0.0d;
            for (Share share : shares(level, sources, entity, budget)) {
                dose += share.dose();
            }
            if (dose >= Shelter.EPSILON) {
                NtmRadiation.irradiate(entity, dose);
            }
            if (budget[0] <= 0) {
                break;
            }
        }
        if (effects) {
            wither(level, sources);
        }
    }

    /**
     * Les sources de cette section, sans celles enterrees : entourees, sur les 26 cases voisines, de
     * blocs pleins assez denses pour que meme a bout portant il n'en sorte plus rien.
     */
    static List<Source> scan(ServerLevel level, int sx, int sy, int sz) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(sx, sz);
        if (chunk == null) {
            return List.of();
        }
        LevelChunkSection section = section(level, chunk, sy);
        if (section == null || !section.maybeHas(DirectSources::isSource)) {
            return List.of();
        }
        int x0 = SectionPos.sectionToBlockCoord(sx);
        int y0 = SectionPos.sectionToBlockCoord(sy);
        int z0 = SectionPos.sectionToBlockCoord(sz);
        List<Source> found = new ArrayList<>();
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockState state = section.getBlockState(x, y, z);
                    double strength = DirectSources.strength(state);
                    if (strength == DirectSources.CONTAINER) {
                        strength = DirectSources.contents(level, new BlockPos(x0 + x, y0 + y, z0 + z));
                    }
                    if (strength > 0.0d && !buried(level, x0 + x, y0 + y, z0 + z, strength)) {
                        found.add(new Source(x0 + x, y0 + y, z0 + z, strength, state));
                    }
                }
            }
        }
        return found;
    }

    /**
     * La force d'un conteneur pose (le ratelier de piscine), en RAD/s a un bloc : ce que rayonne son
     * contenu ; 0 si ce n'est pas un conteneur source ou sans NTM.
     */
    public static double containerStrength(ServerLevel level, BlockPos pos) {
        if (DirectSources.build(level.getServer()).isEmpty()
                || DirectSources.strength(level.getBlockState(pos)) != DirectSources.CONTAINER) {
            return 0.0d;
        }
        return DirectSources.contents(level, pos);
    }

    /**
     * Ce que rayonne un objet tenu en main, en RAD/s par unite (le danger d'objet de NTM) ; 0 sans NTM.
     */
    public static double itemRads(ItemStack stack) {
        return NtmRadiation.itemRads(stack);
    }

    /**
     * NTM abime le monde la ou la radiation est forte (ses reglages de radiation, par monde) : les
     * accidents des piscines (retombees) le suivent.
     */
    public static boolean worldEffects(ServerLevel level) {
        return NtmRadiation.worldEffects(level);
    }

    /** Toutes les sources a portee de ce point, section par section (pour {@code /abri}). */
    public static List<Source> around(ServerLevel level, Vec3 point) {
        List<Source> found = new ArrayList<>();
        if (DirectSources.build(level.getServer()).isEmpty()) {
            return found;
        }
        int reach = Mth.ceil(RANGE / 16.0d);
        int cx = SectionPos.blockToSectionCoord(Mth.floor(point.x));
        int cy = SectionPos.blockToSectionCoord(Mth.floor(point.y));
        int cz = SectionPos.blockToSectionCoord(Mth.floor(point.z));
        for (int sx = cx - reach; sx <= cx + reach; sx++) {
            for (int sz = cz - reach; sz <= cz + reach; sz++) {
                for (int sy = cy - reach; sy <= cy + reach; sy++) {
                    found.addAll(scan(level, sx, sy, sz));
                }
            }
        }
        return found;
    }

    /**
     * Ce que chaque source donne a cette creature (les parts negligeables en moins), la plus forte en
     * tete. {@code budget} : les rayons qu'il reste a tirer, decompte au passage.
     */
    public static List<Share> shares(ServerLevel level, List<Source> sources, LivingEntity entity, int[] budget) {
        AABB box = entity.getBoundingBox();
        double height = box.getYsize();
        Vec3[] points = height > 0.8d
                ? new Vec3[] {new Vec3(entity.getX(), box.minY + 0.3d * height, entity.getZ()),
                    new Vec3(entity.getX(), box.minY + 0.8d * height, entity.getZ())}
                : new Vec3[] {box.getCenter()};
        Map<Source, double[]> sums = new HashMap<>();
        for (Vec3 point : points) {
            List<Candidate> candidates = new ArrayList<>();
            for (Source source : sources) {
                double distance = point.distanceTo(source.center());
                if (distance > RANGE) {
                    continue;
                }
                double bare = source.strength() / Math.max(1.0d, distance * distance);
                if (bare >= MIN_DOSE) {
                    candidates.add(new Candidate(source, distance, bare));
                }
            }
            if (candidates.size() > MAX_SOURCES) {
                candidates.sort(Comparator.comparingDouble(Candidate::bare).reversed());
                candidates = candidates.subList(0, MAX_SOURCES);
            }
            for (Candidate candidate : candidates) {
                if (budget[0]-- <= 0) {
                    break;
                }
                double cut = Shelter.TENTH_MASS * Math.log10(candidate.bare() / MIN_DOSE);
                double mass = between(level, candidate.source(), point, cut);
                double dose = Double.isFinite(mass) ? candidate.bare() * Shelter.passed(mass) : 0.0d;
                double[] sum = sums.computeIfAbsent(candidate.source(), source -> new double[4]);
                sum[0] += candidate.distance();
                sum[1] += mass;
                sum[2] += dose;
                sum[3]++;
            }
        }
        List<Share> shares = new ArrayList<>();
        for (Map.Entry<Source, double[]> entry : sums.entrySet()) {
            double[] sum = entry.getValue();
            double dose = sum[2] / points.length;
            if (dose >= MIN_DOSE) {
                shares.add(new Share(entry.getKey(), sum[0] / sum[3], sum[1] / sum[3], dose));
            }
        }
        shares.sort(Comparator.comparingDouble(Share::dose).reversed());
        return shares;
    }

    /** Une source vue d'un point : sa distance et sa dose sans rien entre. */
    private record Candidate(Source source, double distance, double bare) {
    }

    /**
     * La matiere (g/cm2) entre la source et le point, sans la case de la source ni celle du point ;
     * infinie au-dela de {@code cut} (plus rien ne passe) ou a travers un chunk qui n'est pas charge.
     */
    static double between(ServerLevel level, Source source, Vec3 to, double cut) {
        Vec3 origin = source.center();
        double length = origin.distanceTo(to);
        if (length < 1.0e-9d) {
            return 0.0d;
        }
        Vec3 direction = to.subtract(origin).scale(1.0d / length);
        int x = source.x();
        int y = source.y();
        int z = source.z();
        int endX = Mth.floor(to.x);
        int endY = Mth.floor(to.y);
        int endZ = Mth.floor(to.z);
        int stepX = direction.x > 0 ? 1 : direction.x < 0 ? -1 : 0;
        int stepY = direction.y > 0 ? 1 : direction.y < 0 ? -1 : 0;
        int stepZ = direction.z > 0 ? 1 : direction.z < 0 ? -1 : 0;
        double deltaX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0d / direction.x);
        double deltaY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0d / direction.y);
        double deltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0d / direction.z);
        // Le centre de la source est au milieu de sa case : le premier bord est a un demi-bloc.
        double maxX = stepX == 0 ? Double.POSITIVE_INFINITY : 0.5d * deltaX;
        double maxY = stepY == 0 ? Double.POSITIVE_INFINITY : 0.5d * deltaY;
        double maxZ = stepZ == 0 ? Double.POSITIVE_INFINITY : 0.5d * deltaZ;
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        double t = 0.0d;
        double mass = 0.0d;
        boolean first = true;
        while (t < length) {
            double next = Math.min(maxX, Math.min(maxY, maxZ));
            double end = Math.min(next, length);
            boolean last = x == endX && y == endY && z == endZ;
            if (!first && !last) {
                cell.set(x, y, z);
                if (!level.isOutsideBuildHeight(cell)) {
                    if (!level.isLoaded(cell)) {
                        return Double.POSITIVE_INFINITY;
                    }
                    mass += Shelter.mass(level, cell, level.getBlockState(cell), origin, direction, t, end);
                    if (mass > cut) {
                        return Double.POSITIVE_INFINITY;
                    }
                }
            }
            if (last) {
                break;
            }
            first = false;
            t = next;
            if (maxX < maxY && maxX < maxZ) {
                x += stepX;
                maxX += deltaX;
            } else if (maxY < maxZ) {
                y += stepY;
                maxY += deltaY;
            } else {
                z += stepZ;
                maxZ += deltaZ;
            }
        }
        return mass;
    }

    /**
     * La source est enterree : ses 26 voisines sont des blocs pleins, chacun assez dense pour qu'un rayon
     * qui en traverse au moins un bloc (c'est le cas de tous) n'emporte plus rien, meme a bout portant.
     */
    private static boolean buried(ServerLevel level, int x, int y, int z, double strength) {
        double needed = Shelter.TENTH_MASS * Math.log10(strength / MIN_DOSE);
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    cell.set(x + dx, y + dy, z + dz);
                    if (level.isOutsideBuildHeight(cell) || !level.isLoaded(cell)) {
                        return false;
                    }
                    BlockState state = level.getBlockState(cell);
                    if (Densities.of(state) * Shelter.BLOCK_CM < needed
                            || !Block.isShapeFullBlock(state.getShape(level, cell))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Les sources tres fortes font mourir la vegetation de surface autour d'elles, la ou leur dose passe
     * 5 RAD/s (le seuil ou NTM le fait dans l'air irradie) : l'herbe devient de la terre morte, les
     * hautes herbes et les fleurs disparaissent, les feuilles fanent. Quelques colonnes au hasard par
     * seconde, dans le rayon ou la source peut atteindre ce seuil (au plus 16 blocs).
     */
    private static void wither(ServerLevel level, List<Source> sources) {
        RandomSource random = level.getRandom();
        int left = MAX_WITHER;
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        for (Source source : sources) {
            if (source.strength() < WITHER_DOSE) {
                continue;
            }
            double reach = Math.min(16.0d, Math.sqrt(source.strength() / WITHER_DOSE));
            int tries = Math.min(4, 1 + (int) (reach * reach / 16.0d));
            for (int i = 0; i < tries && left > 0; i++, left--) {
                double angle = random.nextDouble() * Math.PI * 2.0d;
                double radius = reach * Math.sqrt(random.nextDouble());
                int x = Mth.floor(source.x() + 0.5d + Math.cos(angle) * radius);
                int z = Mth.floor(source.z() + 0.5d + Math.sin(angle) * radius);
                cell.set(x, source.y(), z);
                if (!level.isLoaded(cell)) {
                    continue;
                }
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                for (int y = top; y >= top - 1; y--) {
                    cell.set(x, y, z);
                    BlockState state = level.getBlockState(cell);
                    if (!withers(state)) {
                        continue;
                    }
                    // L'herbe vit sur le dessus du bloc de terre : la dose se lit a sa face du haut.
                    double up = state.getBlock() == Blocks.GRASS_BLOCK ? 0.99d : 0.5d;
                    Vec3 target = new Vec3(x + 0.5d, y + up, z + 0.5d);
                    double distance = target.distanceTo(source.center());
                    double bare = source.strength() / Math.max(1.0d, distance * distance);
                    if (bare < WITHER_DOSE) {
                        continue;
                    }
                    double mass = between(level, source, target,
                            Shelter.TENTH_MASS * Math.log10(bare / WITHER_DOSE));
                    if (Double.isFinite(mass)) {
                        wither(level, cell.immutable(), state, random);
                    }
                }
            }
            if (left <= 0) {
                return;
            }
        }
    }

    /** L'herbe, les hautes herbes, les fleurs hautes et les feuilles (pas deja fanees) meurent. */
    private static boolean withers(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof LeavesBlock) {
            return ntm("waste_leaves").map(dead -> dead.getBlock() != block).orElse(false);
        }
        return block == Blocks.GRASS_BLOCK || block instanceof TallGrassBlock || block instanceof DoublePlantBlock;
    }

    private static void wither(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
        Block block = state.getBlock();
        BlockState air = Blocks.AIR.defaultBlockState();
        if (block instanceof DoublePlantBlock) {
            BlockPos lower = state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
            level.setBlock(lower.above(), air, Block.UPDATE_CLIENTS);
            level.setBlock(lower, air, Block.UPDATE_CLIENTS);
        } else if (block == Blocks.GRASS_BLOCK) {
            ntm("waste_earth").ifPresent(dead -> level.setBlock(pos, dead, Block.UPDATE_CLIENTS));
        } else if (block instanceof TallGrassBlock) {
            level.setBlock(pos, air, Block.UPDATE_CLIENTS);
        } else if (block instanceof LeavesBlock) {
            BlockState dead = random.nextInt(7) < 6 ? ntm("waste_leaves").orElse(air) : air;
            level.setBlock(pos, dead, Block.UPDATE_CLIENTS);
        }
    }

    private static Optional<BlockState> ntm(String name) {
        return BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("hbm", name))
                .map(Block::defaultBlockState);
    }
}
