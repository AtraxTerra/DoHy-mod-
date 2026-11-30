package fr.atraxterra.dohy.spawn;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.TagValueInput;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * Le spawn du village : la carte « Gendry's Tavern - Medieval Village » (TryzzMC, CurseForge,
 * projet 1378520, version 1.2), recopiee dans la dimension du spawn en ile flottante.
 *
 * <p>La carte est sous licence « tous droits reserves » : elle n'est ni dans le depot ni dans
 * le jar. Le serveur la garde dans le dossier du monde, sous {@value #FOLDER} (le dossier de la
 * carte tel quel : {@code level.dat}, {@code region/}, {@code entities/}). Sans elle, le spawn
 * reste l'ancien dessin ({@link SpawnBuilder}).
 *
 * <p>Seuls le village et ses abords sont repris : un disque d'environ {@value #RADIUS} blocs
 * autour du village, au bord irregulier, dont le dessous s'arrondit en dome — une ile au-dessus
 * des nuages, comme l'ancien massif. Le sol du village tombe pres du niveau du parvis d'avant
 * ({@link SpawnBuilder#FLOOR}). Les donnees de la carte (1.21.11) sont mises a jour par le jeu
 * lui-meme ({@link DataFixTypes}) avant d'etre posees. L'interieur plein de l'ile (la roche
 * qu'aucune face ne montre) n'est pas pose : on ne creuse pas au spawn, et l'ile se pose trois
 * fois plus vite. Sauf la ou la place du village est taillee dans le pre ({@link
 * SpawnBuilder#worked}) : la, tout est pose, pour que les tranchees ne s'ouvrent sur aucun creux.
 *
 * <p>Ce qui ne doit pas venir avec le village : les coffres, tonneaux et fourneaux sont vides ;
 * les generateurs de creatures, blocs de commande, blocs de structure et cadres de portail
 * deviennent de la pierre ; le feu et les barrieres s'en vont ; la lave devient du magma (elle
 * mettrait le feu au bois) ; l'eau qui fuirait par le bord ou par dessous est bouchee ; le sable
 * et le gravier sans appui deviennent du gres et de la pierre ; aucun texte ne garde d'action au
 * clic. Des entites, seuls les tableaux et le decor (cadres, socles d'armure) passent : figes,
 * invulnerables, marques comme decor de cette version du spawn.
 */
final class SpawnVillage {

    /** A augmenter des que l'import change : le spawn est reconstruit. */
    static final int VERSION = 1;
    /** Le dossier de la carte, dans le dossier du monde. */
    static final String FOLDER = "dohy_spawn_map";

    /** Le centre du village dans la carte, et son sol. */
    static final int SOURCE_X = -425;
    static final int SOURCE_Z = -262;
    static final int SOURCE_GROUND = 100;
    /** La version des donnees de la carte, si un troncon ne la dit pas (1.21.11). */
    private static final int SOURCE_DATA_VERSION = 4671;

    /** Le decalage de la carte vers le spawn : le centre du village tombe en (0, 0), son sol au parvis. */
    static final int SHIFT_X = -SOURCE_X;
    static final int SHIFT_Z = -SOURCE_Z;
    static final int SHIFT_Y = SpawnBuilder.FLOOR - SOURCE_GROUND;

    /** Le rayon moyen de l'ile, et l'epaisseur de son dessous : au bord, au centre. */
    static final int RADIUS = 140;
    private static final int RIM_DEPTH = 4;
    private static final int CORE_DEPTH = 45;

    /** Le decor recopie porte ces marques : decor du village, et la version du spawn qui l'a pose. */
    static final String DECOR_TAG = "dohy_spawn_decor";
    private static final String GENERATION_TAG = "dohy_spawn_v";

    /** Les blocs qui ne passent pas : ils deviennent de la pierre. */
    private static final Set<String> STONE = Set.of("spawner", "trial_spawner", "vault", "end_portal_frame",
            "end_portal", "nether_portal", "end_gateway", "budding_amethyst", "reinforced_deepslate",
            "command_block", "chain_command_block", "repeating_command_block", "structure_block", "jigsaw",
            "test_block", "test_instance_block");
    /** Ceux qui s'en vont : le feu, et ce qui bloque sans se voir. */
    private static final Set<String> GONE = Set.of("fire", "soul_fire", "barrier", "structure_void");

    private SpawnVillage() {
    }

    static Path folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(FOLDER);
    }

    /** La carte est-elle posee sur ce serveur ? */
    static boolean present(MinecraftServer server) {
        return Files.isDirectory(folder(server).resolve("region"));
    }

    /** Un decor du village : un tableau, un cadre ou un socle recopie de la carte. */
    static boolean isDecor(Entity entity) {
        return entity.entityTags().contains(DECOR_TAG);
    }

    /** Un decor pose par une autre version du spawn que celle-ci : il n'a plus sa place. */
    static boolean stale(Entity entity, int version) {
        return isDecor(entity) && !entity.entityTags().contains(GENERATION_TAG + version);
    }

    // -- La forme de l'ile (coordonnees de la carte) -----------------------------------------

    /** Le rayon du bord dans cette direction : un cercle un peu bossele. */
    static double rim(double angle) {
        return RADIUS + 5.0d * Math.sin(3.0d * angle + 0.7d) + 3.0d * Math.sin(7.0d * angle + 2.1d)
                + 1.5d * Math.sin(13.0d * angle + 4.4d);
    }

    /** La distance au centre, rapportee au bord : 0 au centre, 1 au bord. */
    static double reach(int sx, int sz) {
        double dx = sx - SOURCE_X;
        double dz = sz - SOURCE_Z;
        return Math.sqrt(dx * dx + dz * dz) / rim(Math.atan2(dz, dx));
    }

    static boolean inside(int sx, int sz) {
        return reach(sx, sz) <= 1.0d;
    }

    /** Le plus bas bloc repris dans cette colonne : le dessous de l'ile, en dome, un peu rugueux. */
    static int bottom(int sx, int sz) {
        double t = reach(sx, sz);
        if (t > 1.0d) {
            return Integer.MAX_VALUE;
        }
        double depth = RIM_DEPTH + (CORE_DEPTH - RIM_DEPTH) * Math.sqrt(1.0d - t * t);
        int rough = Math.floorMod(sx * 73428767 ^ sz * 42317861, 5) - 2;
        return SOURCE_GROUND - (int) Math.round(depth) + rough;
    }

    /** Une position de la carte dans le spawn. */
    static BlockPos toSpawn(int sx, int sy, int sz) {
        return new BlockPos(sx + SHIFT_X, sy + SHIFT_Y, sz + SHIFT_Z);
    }

    /** Un point du spawn est-il sur l'ile ? */
    static boolean onIsland(int x, int z) {
        return inside(x - SHIFT_X, z - SHIFT_Z);
    }

    // -- L'import ---------------------------------------------------------------------------

    /**
     * La recopie, troncon par troncon : un troncon de la carte est lu, mis a jour et trie (un
     * seul par tick : c'est le plus lent), puis ses blocs sont poses quelques milliers par tick.
     * Le decor vient a la fin, quand tous les murs qui le portent sont la.
     */
    static final class Import {
        /** Les blocs du village : tels quels, sans recalculer leurs voisins ni reagir a la pose. */
        private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;

        private final ServerLevel level;
        private final int version;
        private final Path regions;
        private final Path entities;
        private final HolderGetter<Block> blocks;
        private final List<int[]> chunks = new ArrayList<>();
        private final Map<Path, RandomAccessFile> open = new HashMap<>();
        private final List<CompoundTag> decor = new ArrayList<>();
        private int nextChunk;
        private List<Placement> pending = List.of();
        private int pendingIndex;
        private long placed;
        private long hidden;
        private int entityCount;
        private int changed;
        private int plugged;
        private boolean failed;

        private record Placement(BlockPos pos, BlockState state, CompoundTag data) {
        }

        Import(ServerLevel level, int version) {
            this.level = level;
            this.version = version;
            Path root = folder(level.getServer());
            this.regions = root.resolve("region");
            this.entities = root.resolve("entities");
            this.blocks = level.registryAccess().lookupOrThrow(Registries.BLOCK);
            int reach = RADIUS + 12;
            for (int cx = (SOURCE_X - reach) >> 4; cx <= (SOURCE_X + reach) >> 4; cx++) {
                for (int cz = (SOURCE_Z - reach) >> 4; cz <= (SOURCE_Z + reach) >> 4; cz++) {
                    if (touches(cx, cz)) {
                        chunks.add(new int[] {cx, cz});
                    }
                }
            }
            // du centre vers le bord : le coeur du village est pose d'abord
            chunks.sort(Comparator.comparingDouble(chunk -> Math.hypot(chunk[0] * 16 + 8 - SOURCE_X,
                    chunk[1] * 16 + 8 - SOURCE_Z)));
        }

        int chunkCount() {
            return chunks.size();
        }

        /** Un troncon dont au moins une colonne est dans l'ile. */
        private static boolean touches(int cx, int cz) {
            for (int x = 0; x < 16; x += 3) {
                for (int z = 0; z < 16; z += 3) {
                    if (inside(cx * 16 + x, cz * 16 + z)) {
                        return true;
                    }
                }
            }
            return inside(cx * 16 + 15, cz * 16 + 15);
        }

        /** Avance de {@code budget} blocs au plus, et d'un troncon lu ; vrai quand tout est pose, decor compris. */
        boolean step(int budget) {
            int count = 0;
            boolean read = false;
            while (count < budget) {
                if (pendingIndex < pending.size()) {
                    place(pending.get(pendingIndex++));
                    count++;
                } else if (nextChunk < chunks.size() && !read) {
                    int[] chunk = chunks.get(nextChunk++);
                    pending = prepare(chunk[0], chunk[1]);
                    pendingIndex = 0;
                    read = true;
                } else {
                    break;
                }
            }
            if (pendingIndex < pending.size() || nextChunk < chunks.size()) {
                return false;
            }
            close();
            for (CompoundTag data : decor) {
                spawn(data);
            }
            decor.clear();
            DoHy.LOGGER.info("Spawn : village recopie ({} troncons, {} blocs poses, {} caches dans la roche non "
                    + "poses, {} decors, {} blocs changes, {} fuites bouchees)", chunks.size(), placed, hidden,
                    entityCount, changed, plugged);
            return true;
        }

        void close() {
            for (RandomAccessFile file : open.values()) {
                try {
                    file.close();
                } catch (IOException ignored) {
                    // rien a faire : le fichier n'est que lu
                }
            }
            open.clear();
        }

        private void place(Placement placement) {
            level.setBlock(placement.pos(), placement.state(), FLAGS);
            placed++;
            if (placement.data() == null) {
                return;
            }
            BlockEntity entity = level.getBlockEntity(placement.pos());
            if (entity == null) {
                return;
            }
            try {
                entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(),
                        placement.data()));
                // coffres, tonneaux, fourneaux, entonnoirs... : vides au spawn
                if (entity instanceof Container container) {
                    container.clearContent();
                }
                entity.setChanged();
            } catch (RuntimeException error) {
                if (!failed) {
                    failed = true;
                    DoHy.LOGGER.warn("Spawn : un bloc du village n'a pas repris son contenu ({})", placement.pos(),
                            error);
                }
            }
        }

        /** Lit, met a jour et trie un troncon de la carte : les blocs a poser, du bas vers le haut. */
        private List<Placement> prepare(int cx, int cz) {
            readDecor(cx, cz);
            CompoundTag tag;
            try {
                tag = read(regions, cx, cz);
            } catch (IOException | RuntimeException error) {
                DoHy.LOGGER.warn("Spawn : troncon {} {} de la carte illisible", cx, cz, error);
                return List.of();
            }
            if (tag == null) {
                return List.of();
            }
            CompoundTag context = new CompoundTag();
            context.putString("dimension", "minecraft:overworld");
            context.putString("generator", "minecraft:noise");
            tag.put("__context", context);
            CompoundTag chunk = DataFixTypes.CHUNK.updateToCurrentVersion(DataFixers.getDataFixer(), tag,
                    tag.getIntOr("DataVersion", SOURCE_DATA_VERSION));
            Source source = new Source(chunk, blocks, cx, cz);
            Map<Long, CompoundTag> data = new HashMap<>();
            ListTag list = chunk.getListOrEmpty("block_entities");
            for (int index = 0; index < list.size(); index++) {
                CompoundTag entity = list.getCompoundOrEmpty(index);
                data.put(BlockPos.asLong(entity.getIntOr("x", 0), entity.getIntOr("y", 0), entity.getIntOr("z", 0)),
                        entity);
            }
            List<Placement> out = new ArrayList<>();
            int lowest = Integer.MAX_VALUE;
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    lowest = Math.min(lowest, bottom(cx * 16 + lx, cz * 16 + lz));
                }
            }
            if (lowest == Integer.MAX_VALUE) {
                return out;
            }
            for (int sy = Math.max(lowest, source.minY()); sy <= source.top(); sy++) {
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        int sx = cx * 16 + lx;
                        int sz = cz * 16 + lz;
                        if (sy < bottom(sx, sz)) {
                            continue;
                        }
                        BlockState state = source.get(sx, sy, sz);
                        if (state.isAir()) {
                            continue;
                        }
                        if (hidden(source, sx, sy, sz, state)) {
                            hidden++;
                            continue;
                        }
                        state = adapt(source, sx, sy, sz, state);
                        if (state.isAir()) {
                            continue;
                        }
                        CompoundTag own = state.hasBlockEntity() ? data.get(BlockPos.asLong(sx, sy, sz)) : null;
                        if (own != null) {
                            own = own.copy();
                            own.remove("LootTable");
                            own.remove("LootTableSeed");
                            scrub(own);
                        }
                        out.add(new Placement(toSpawn(sx, sy, sz), state, own));
                    }
                }
            }
            return out;
        }

        /**
         * Un bloc plein entoure de blocs pleins, tous repris : rien ne le montre, il n'est pas pose.
         * Sauf s'il porte du sable ou du gravier, qui tomberaient dans le creux.
         */
        private static boolean hidden(Source source, int sx, int sy, int sz, BlockState state) {
            if (!state.isSolidRender() || state.hasBlockEntity() || sy - 1 < bottom(sx, sz)
                    || SpawnBuilder.worked(sx + SHIFT_X, sz + SHIFT_Z)) {
                return false;
            }
            if (source.get(sx, sy + 1, sz).getBlock() instanceof FallingBlock) {
                return false;
            }
            int[][] sides = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
            for (int[] side : sides) {
                int nx = sx + side[0];
                int ny = sy + side[1];
                int nz = sz + side[2];
                if (ny < bottom(nx, nz) || !source.get(nx, ny, nz).isSolidRender()) {
                    return false;
                }
            }
            return true;
        }

        /** Ce qu'un bloc devient au spawn : voir la description de la classe. */
        private BlockState adapt(Source source, int sx, int sy, int sz, BlockState state) {
            String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
            if (GONE.contains(id)) {
                changed++;
                return Blocks.AIR.defaultBlockState();
            }
            if (STONE.contains(id) || id.startsWith("infested_")) {
                changed++;
                return Blocks.STONE.defaultBlockState();
            }
            if (id.equals("lava")) {
                changed++;
                return Blocks.MAGMA_BLOCK.defaultBlockState();
            }
            if (!state.getFluidState().isEmpty() && leaks(sx, sy, sz)) {
                plugged++;
                if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
                    return state.setValue(BlockStateProperties.WATERLOGGED, false);
                }
                return sy < SOURCE_GROUND - 6 ? Blocks.STONE.defaultBlockState() : Blocks.DIRT.defaultBlockState();
            }
            if (state.getBlock() instanceof FallingBlock && (sy - 1 < bottom(sx, sz)
                    || FallingBlock.isFree(source.get(sx, sy - 1, sz)))) {
                changed++;
                return switch (id) {
                    case "sand", "suspicious_sand" -> Blocks.SANDSTONE.defaultBlockState();
                    case "red_sand" -> Blocks.RED_SANDSTONE.defaultBlockState();
                    default -> {
                        if (id.endsWith("_concrete_powder")) {
                            Block solid = BuiltInRegistries.BLOCK.getValue(
                                    Identifier.withDefaultNamespace(id.replace("_concrete_powder", "_concrete")));
                            yield solid == Blocks.AIR ? Blocks.STONE.defaultBlockState() : solid.defaultBlockState();
                        }
                        yield Blocks.STONE.defaultBlockState();
                    }
                };
            }
            return state;
        }

        /**
         * Un liquide qui fuirait : par le bord de l'ile (une voisine hors de l'ile ou sous son
         * dessous) ou par en dessous. Il est bouche ; l'eau tenue par la terre reste.
         */
        private static boolean leaks(int sx, int sy, int sz) {
            if (sy - 1 < bottom(sx, sz)) {
                return true;
            }
            int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] side : sides) {
                if (sy < bottom(sx + side[0], sz + side[1])) {
                    return true;
                }
            }
            return false;
        }

        /** Les tableaux et le decor du troncon : gardes pour la fin, deja places et figes. */
        private void readDecor(int cx, int cz) {
            CompoundTag tag;
            try {
                tag = Files.isDirectory(entities) ? read(entities, cx, cz) : null;
            } catch (IOException | RuntimeException error) {
                DoHy.LOGGER.warn("Spawn : entites du troncon {} {} illisibles", cx, cz, error);
                return;
            }
            if (tag == null) {
                return;
            }
            CompoundTag chunk = DataFixTypes.ENTITY_CHUNK.updateToCurrentVersion(DataFixers.getDataFixer(), tag,
                    tag.getIntOr("DataVersion", SOURCE_DATA_VERSION));
            ListTag list = chunk.getListOrEmpty("Entities");
            for (int index = 0; index < list.size(); index++) {
                CompoundTag data = list.getCompoundOrEmpty(index).copy();
                String id = data.getStringOr("id", "");
                ListTag pos = data.getListOrEmpty("Pos");
                if (!decor(id) || pos.size() != 3) {
                    continue;
                }
                double x = pos.getDoubleOr(0, 0.0d);
                double y = pos.getDoubleOr(1, 0.0d);
                double z = pos.getDoubleOr(2, 0.0d);
                int sx = (int) Math.floor(x);
                int sz = (int) Math.floor(z);
                if (!inside(sx, sz) || y < bottom(sx, sz)) {
                    continue;
                }
                ListTag moved = new ListTag();
                moved.add(DoubleTag.valueOf(x + SHIFT_X));
                moved.add(DoubleTag.valueOf(y + SHIFT_Y));
                moved.add(DoubleTag.valueOf(z + SHIFT_Z));
                data.put("Pos", moved);
                data.getIntArray("block_pos").ifPresent(block -> {
                    if (block.length == 3) {
                        data.putIntArray("block_pos", new int[] {block[0] + SHIFT_X, block[1] + SHIFT_Y,
                                block[2] + SHIFT_Z});
                    }
                });
                // une nouvelle identite, et un decor qu'on ne prend ni ne casse
                data.remove("UUID");
                data.remove("Passengers");
                data.putBoolean("Invulnerable", true);
                data.putBoolean("Fixed", true);
                data.putInt("DisabledSlots", 0x3F3F3F);
                scrub(data);
                decor.add(data);
            }
        }

        private void spawn(CompoundTag data) {
            String id = data.getStringOr("id", "");
            try {
                Identifier key = Identifier.tryParse(id);
                EntityType<?> type = key == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
                Entity entity = type == null ? null : type.create(level, EntitySpawnReason.LOAD);
                if (entity == null) {
                    return;
                }
                entity.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
                entity.addTag(DECOR_TAG);
                entity.addTag(GENERATION_TAG + version);
                if (level.addFreshEntity(entity)) {
                    entityCount++;
                }
            } catch (RuntimeException error) {
                DoHy.LOGGER.warn("Spawn : decor {} du village non recopie", id, error);
            }
        }

        /** Les entites qui sont du decor ; ni creature, ni wagonnet, ni objet au sol. */
        private static boolean decor(String id) {
            return switch (id) {
                case "minecraft:painting", "minecraft:item_frame", "minecraft:glow_item_frame",
                     "minecraft:armor_stand" -> true;
                default -> false;
            };
        }

        /** Un troncon d'un fichier de region de la carte ({@code null} s'il n'existe pas). */
        private CompoundTag read(Path dir, int cx, int cz) throws IOException {
            Path path = dir.resolve("r." + (cx >> 5) + "." + (cz >> 5) + ".mca");
            if (!Files.isRegularFile(path)) {
                return null;
            }
            RandomAccessFile file = open.get(path);
            if (file == null) {
                file = new RandomAccessFile(path.toFile(), "r");
                open.put(path, file);
            }
            file.seek(4L * ((cx & 31) + (cz & 31) * 32));
            int entry = file.readInt();
            int offset = entry >>> 8;
            int sectors = entry & 0xFF;
            if (offset == 0 || sectors == 0) {
                return null;
            }
            file.seek(offset * 4096L);
            int length = file.readInt();
            int type = file.readUnsignedByte();
            byte[] raw;
            if ((type & 128) != 0) {
                // un troncon trop gros pour la region : a part, dans son propre fichier
                raw = Files.readAllBytes(dir.resolve("c." + cx + "." + cz + ".mcc"));
            } else {
                if (length <= 1 || length > sectors * 4096) {
                    return null;
                }
                raw = new byte[length - 1];
                file.readFully(raw);
            }
            InputStream bytes = new ByteArrayInputStream(raw);
            InputStream in = switch (type & 127) {
                case 1 -> new GZIPInputStream(bytes);
                case 2 -> new InflaterInputStream(bytes);
                case 3 -> bytes;
                default -> null;
            };
            if (in == null) {
                DoHy.LOGGER.warn("Spawn : troncon {} {} compresse autrement ({}) : ignore", cx, cz, type & 127);
                return null;
            }
            try (DataInputStream input = new DataInputStream(new BufferedInputStream(in))) {
                return NbtIo.read(input, NbtAccounter.unlimitedHeap());
            }
        }
    }

    /** Retire de ces donnees toute action au clic (un texte de panneau, un livre) : la carte n'ordonne rien. */
    static void scrub(CompoundTag tag) {
        tag.remove("click_event");
        tag.remove("clickEvent");
        for (String key : List.copyOf(tag.keySet())) {
            Tag child = tag.get(key);
            if (child instanceof CompoundTag compound) {
                scrub(compound);
            } else if (child instanceof ListTag list) {
                scrub(list);
            }
        }
    }

    private static void scrub(ListTag list) {
        for (Tag child : list) {
            if (child instanceof CompoundTag compound) {
                scrub(compound);
            } else if (child instanceof ListTag inner) {
                scrub(inner);
            }
        }
    }

    /** Un troncon de la carte, lu : ses sections, decodees a la demande. */
    private static final class Source {
        private final Map<Integer, Section> sections = new HashMap<>();
        private final int minY;
        private final int cx;
        private final int cz;
        private int top = Integer.MIN_VALUE;

        private record Section(BlockState[] palette, long[] data, int bits) {
        }

        Source(CompoundTag chunk, HolderGetter<Block> blocks, int cx, int cz) {
            this.cx = cx;
            this.cz = cz;
            this.minY = chunk.getIntOr("yPos", -4) * 16;
            ListTag list = chunk.getListOrEmpty("sections");
            for (int index = 0; index < list.size(); index++) {
                CompoundTag section = list.getCompoundOrEmpty(index);
                CompoundTag states = section.getCompoundOrEmpty("block_states");
                ListTag palette = states.getListOrEmpty("palette");
                if (palette.isEmpty()) {
                    continue;
                }
                BlockState[] decoded = new BlockState[palette.size()];
                boolean solid = false;
                for (int entry = 0; entry < decoded.length; entry++) {
                    decoded[entry] = NbtUtils.readBlockState(blocks, palette.getCompoundOrEmpty(entry));
                    solid |= !decoded[entry].isAir();
                }
                if (!solid) {
                    continue;
                }
                int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(decoded.length - 1));
                long[] data = decoded.length == 1 ? null : states.getLongArray("data").orElse(null);
                if (decoded.length > 1 && (data == null || data.length != (4096 + 64 / bits - 1) / (64 / bits))) {
                    DoHy.LOGGER.warn("Spawn : section de la carte mal formee ({} {}), ignoree", cx, cz);
                    continue;
                }
                int y = section.getByteOr("Y", (byte) 0);
                sections.put(y, new Section(decoded, data, bits));
                top = Math.max(top, y * 16 + 15);
            }
        }

        int minY() {
            return minY;
        }

        int top() {
            return top;
        }

        /** Le bloc de la carte en ce point ; de l'air hors du troncon (ses voisins ne sont pas lus). */
        BlockState get(int x, int y, int z) {
            if ((x >> 4) != cx || (z >> 4) != cz) {
                return Blocks.AIR.defaultBlockState();
            }
            Section section = sections.get(y >> 4);
            if (section == null) {
                return Blocks.AIR.defaultBlockState();
            }
            if (section.data() == null) {
                return section.palette()[0];
            }
            int index = ((y & 15) << 8) | ((z & 15) << 4) | (x & 15);
            int perLong = 64 / section.bits();
            long word = section.data()[index / perLong];
            int value = (int) ((word >>> ((index % perLong) * section.bits())) & ((1L << section.bits()) - 1));
            return value < section.palette().length ? section.palette()[value] : Blocks.AIR.defaultBlockState();
        }
    }
}
