package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.HologramBlockEntity;
import fr.atraxterra.dohy.spawn.SpawnTerminalBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Le creusement d'une grotte, quelques centaines de colonnes par tick : les cinq cavernes, les
 * quatre tunnels, puis les bornes d'arrivee, les panneaux, les ressources et les biomes. Chaque case
 * de la boite est remise a ce qu'elle doit etre, air compris : une grotte d'une version anterieure
 * est ainsi refaite sans rien laisser trainer.
 */
final class CaveBuilder {

    private static final int COLUMNS_PER_TICK = 320;
    /** Pas de mise a jour des voisins, pas d'ecoulement a la pose : l'eau et la lave restent ou elles sont. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;

    final ServerLevel level;
    final UUID owner;
    final CaveShape shape;
    /** Les joueurs a envoyer a la fin, et la strate ou chacun va. */
    final Map<UUID, Integer> waiting = new LinkedHashMap<>();
    private final int walls;
    private final Set<Long> chunks = new LinkedHashSet<>();
    private final BlockState[] box;
    private final BlockState[] tube = new BlockState[80];
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private int phase;
    private int k;
    private int x;
    private int z;
    private boolean started;

    /**
     * @param unlocked la strate la plus profonde deja ouverte : ses murs, et ceux d'avant, ne sont pas
     *                 reposes
     */
    CaveBuilder(ServerLevel level, UUID owner, int slot, int unlocked) {
        this.level = level;
        this.owner = owner;
        this.shape = new CaveShape(slot);
        int closed = 0;
        for (int wall = unlocked; wall < Stratum.COUNT - 1; wall++) {
            closed |= 1 << wall;
        }
        this.walls = closed;
        this.box = new BlockState[shape.maxY(0) - shape.minY(0) + 1];
    }

    /** Avance d'un tick ; vrai quand la grotte est finie. */
    boolean step() {
        if (!started) {
            started = true;
            k = 0;
            x = shape.minX();
            z = shape.minZ(0);
            DoHy.LOGGER.info("Fallendor : creusement de la grotte {} (emplacement {})", owner, shape.slot);
        }
        int budget = COLUMNS_PER_TICK;
        while (budget-- > 0) {
            if (phase == 0) {
                boxColumn();
            } else if (phase == 1) {
                tubeColumn();
            } else {
                finish();
                return true;
            }
        }
        return false;
    }

    // -- Les cavernes et les tunnels --------------------------------------------------------------

    private void boxColumn() {
        shape.column(k, x, z, walls, box);
        apply(x, z, shape.minY(k), box, box.length);
        if (++z > shape.maxZ(k)) {
            z = shape.minZ(k);
            if (++x > shape.maxX()) {
                x = shape.minX();
                if (++k >= Stratum.COUNT) {
                    phase = 1;
                    k = 0;
                    x = shape.cx - CaveShape.SPINE;
                    z = shape.maxZ(0) + 1;
                } else {
                    z = shape.minZ(k);
                }
            }
        }
    }

    private void tubeColumn() {
        int length = shape.tubeHigh(k) - shape.tubeLow(k) + 1;
        shape.tube(k, x, z, walls, tube);
        apply(x, z, shape.tubeLow(k), tube, length);
        if (++z >= shape.minZ(k + 1)) {
            z = shape.maxZ(k) + 1;
            if (++x > shape.cx + CaveShape.SPINE) {
                x = shape.cx - CaveShape.SPINE;
                if (++k >= Stratum.COUNT - 1) {
                    phase = 2;
                } else {
                    z = shape.maxZ(k) + 1;
                }
            }
        }
    }

    /** Remet une colonne a ce qu'elle doit etre : seules les cases qui different sont posees. */
    private void apply(int columnX, int columnZ, int low, BlockState[] states, int length) {
        chunks.add((long) (columnX >> 4) << 32 | (columnZ >> 4) & 0xFFFFFFFFL);
        for (int index = 0; index < length; index++) {
            cursor.set(columnX, low + index, columnZ);
            BlockState target = states[index];
            if (level.getBlockState(cursor) != target) {
                level.setBlock(cursor, target, FLAGS);
            }
        }
    }

    // -- La fin : bornes, panneaux, ressources, biomes ---------------------------------------------

    private void finish() {
        for (int stratum = 0; stratum < Stratum.COUNT; stratum++) {
            arrival(stratum);
        }
        for (int wall = 0; wall < Stratum.COUNT - 1; wall++) {
            if ((walls & 1 << wall) != 0) {
                Stratum next = Stratum.of(wall + 1);
                int f = shape.tunnelFloor(wall, shape.wallZ(wall));
                label(new BlockPos(shape.cx, f + 3, shape.wallZ(wall) - 1), "Pioche des dieux niv. "
                        + Stratum.of(wall).wall(), 0xFFFFFF, 0.55f);
                label(new BlockPos(shape.cx, f + 2, shape.wallZ(wall) - 1), "vers " + next.title(), next.color(),
                        0.55f);
            }
        }
        paint();
        DoHy.LOGGER.info("Fallendor : grotte {} creusee ({} chunks)", owner, chunks.size());
    }

    /** L'arrivee d'une strate : la borne RETOUR a cote, son panneau au-dessus. */
    private void arrival(int stratum) {
        BlockPos at = shape.arrival(stratum);
        BlockPos terminal;
        Direction facing;
        if (stratum == Stratum.AQUATIQUE.ordinal()) {
            // dans le tunnel, au sec : la borne dans la voie est, face a l'ouest
            terminal = new BlockPos(shape.cx + 1, at.getY(), at.getZ());
            facing = Direction.WEST;
        } else {
            terminal = new BlockPos(shape.cx + 2, shape.floor(stratum, shape.cx + 2, at.getZ()), at.getZ());
            facing = Direction.WEST;
        }
        level.setBlock(terminal, DoHySpawn.TERMINAL.get().defaultBlockState()
                .setValue(SpawnTerminalBlock.FACING, facing)
                .setValue(SpawnTerminalBlock.KIND, SpawnTerminalBlock.Kind.RETURN), Block.UPDATE_ALL);
        Stratum here = Stratum.of(stratum);
        float scale = stratum == Stratum.AQUATIQUE.ordinal() ? 0.55f : 1.0f;
        label(at.above(3), "Strate " + here.title(), here.color(), scale);
        if (here.hazard() != Stratum.Hazard.NONE) {
            label(at.above(2), here.hazard().need(), 0xFFFFFF, scale);
        }
    }

    private void label(BlockPos pos, String text, int color, float scale) {
        if (!level.getBlockState(pos).isAir() && !level.getBlockState(pos).is(Blocks.WATER)) {
            return;
        }
        level.setBlock(pos, DoHySpawn.HOLOGRAM.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(pos) instanceof HologramBlockEntity hologram) {
            hologram.set(text, color & 0xFFFFFF, scale);
        }
    }

    /** Les biomes des strates : le brouillard, les particules et les sons de chacune. */
    private void paint() {
        var registry = level.registryAccess().lookupOrThrow(Registries.BIOME);
        List<Holder<Biome>> biomes = new ArrayList<>();
        for (Stratum stratum : Stratum.values()) {
            biomes.add(registry.get(ResourceKey.create(Registries.BIOME,
                    Identifier.fromNamespaceAndPath(DoHy.MOD_ID, stratum.biome()))).orElse(null));
        }
        List<ChunkAccess> painted = new ArrayList<>();
        for (long key : chunks) {
            LevelChunk chunk = level.getChunk((int) (key >> 32), (int) key);
            chunk.fillBiomesFromNoise((qx, qy, qz, sampler) -> {
                int blockZ = (qz << 2) + 2;
                int stratum = Math.clamp(Math.round(blockZ / (float) CaveShape.SPACING), 0, Stratum.COUNT - 1);
                Holder<Biome> biome = biomes.get(stratum);
                return biome != null ? biome : chunk.getNoiseBiome(qx, qy, qz);
            }, level.getChunkSource().randomState().sampler());
            chunk.markUnsaved();
            painted.add(chunk);
        }
        level.getChunkSource().chunkMap.resendBiomesForChunks(painted);
    }
}
