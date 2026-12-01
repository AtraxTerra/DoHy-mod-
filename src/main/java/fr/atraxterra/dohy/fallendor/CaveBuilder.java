package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.HologramBlockEntity;
import fr.atraxterra.dohy.spawn.NpcPostBlockEntity;
import fr.atraxterra.dohy.spawn.SpawnNpc;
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
 * Le creusement d'une grotte, quelques dizaines de millisecondes par tick, chunk par chunk : d'abord
 * le vide de l'ancienne grotte (celle de la premiere version, plus petite et autrement placee), puis
 * les cinq cavernes, les quatre tunnels, et enfin les bornes d'arrivee, les panneaux et les biomes.
 * Chaque case des boites et des tunnels est remise a ce qu'elle doit etre, air compris : une grotte
 * d'une version anterieure est ainsi refaite sans rien laisser trainer.
 */
final class CaveBuilder {

    /** Le temps de creusement par tick, au plus : le serveur garde la main. */
    private static final long BUDGET_NANOS = 30_000_000L;
    /** Pas de mise a jour des voisins, pas d'ecoulement a la pose : l'eau et la lave restent ou elles sont. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;
    /** La boite de la grotte de la premiere version (cavernes de 60 x 72 blocs, 120 blocs l'une de l'autre). */
    private static final int LEGACY_X = 43;
    private static final int LEGACY_Z0 = -49;
    private static final int LEGACY_Z1 = 529;
    private static final int LEGACY_Y0 = 32;
    private static final int LEGACY_Y1 = 144;

    final ServerLevel level;
    final UUID owner;
    final CaveShape shape;
    /** Les joueurs a envoyer a la fin, et la strate ou chacun va. */
    final Map<UUID, Integer> waiting = new LinkedHashMap<>();
    private final CaveBlocks blocks;
    private final int walls;
    private final Set<Long> chunks = new LinkedHashSet<>();
    private final BlockState[] column;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final int[] at = new int[2];
    private Sweep sweep;
    private int phase;
    private int k;
    private int ticks;
    private boolean started;

    /**
     * @param unlocked la strate la plus profonde deja ouverte : ses murs, et ceux d'avant, ne sont pas
     *                 reposes
     */
    CaveBuilder(ServerLevel level, UUID owner, int slot, int unlocked) {
        this.level = level;
        this.owner = owner;
        this.shape = CaveShape.of(slot);
        int closed = 0;
        for (int wall = unlocked; wall < Stratum.COUNT - 1; wall++) {
            closed |= 1 << wall;
        }
        this.walls = closed;
        this.blocks = new CaveBlocks(shape);
        this.column = new BlockState[blocks.height()];
    }

    /** Le parcours d'une zone, chunk par chunk : chaque chunk n'est charge qu'une fois. */
    private static final class Sweep {

        private final int x0;
        private final int x1;
        private final int z0;
        private final int z1;
        private int chunkX;
        private int chunkZ;
        private int local;

        Sweep(int x0, int x1, int z0, int z1) {
            this.x0 = x0;
            this.x1 = x1;
            this.z0 = z0;
            this.z1 = z1;
            this.chunkX = x0 >> 4;
            this.chunkZ = z0 >> 4;
        }

        /** La colonne suivante de la zone dans {@code at} (x, z) ; faux quand la zone est finie. */
        boolean next(int[] at) {
            while (chunkX <= x1 >> 4) {
                while (local < 256) {
                    int x = (chunkX << 4) + (local >> 4);
                    int z = (chunkZ << 4) + (local & 15);
                    local++;
                    if (x >= x0 && x <= x1 && z >= z0 && z <= z1) {
                        at[0] = x;
                        at[1] = z;
                        return true;
                    }
                }
                local = 0;
                if (++chunkZ > z1 >> 4) {
                    chunkZ = z0 >> 4;
                    chunkX++;
                }
            }
            return false;
        }
    }

    /** Avance d'un tick ; vrai quand la grotte est finie. */
    boolean step() {
        if (!started) {
            started = true;
            phase = 0;
            sweep = new Sweep(shape.cx - LEGACY_X, shape.cx + LEGACY_X, LEGACY_Z0, LEGACY_Z1);
            DoHy.LOGGER.info("Fallendor : creusement de la grotte {} (emplacement {})", owner, shape.slot);
        }
        ticks++;
        long start = System.nanoTime();
        while (System.nanoTime() - start < BUDGET_NANOS) {
            if (phase == 3) {
                finish();
                return true;
            }
            if (!sweep.next(at)) {
                advance();
                continue;
            }
            int x = at[0];
            int z = at[1];
            if (phase == 0) {
                clearLegacy(x, z);
            } else if (phase == 1) {
                blocks.column(k, x, z, walls, column);
                apply(x, z, shape.minY(k), column, shape.maxY(k) - shape.minY(k) + 1);
            } else {
                blocks.tube(k, x, z, walls, column);
                apply(x, z, shape.tubeLow(k), column, shape.tubeHigh(k) - shape.tubeLow(k) + 1);
            }
        }
        return false;
    }

    /** La zone suivante : l'ancienne grotte, puis chaque caverne, puis chaque tunnel. */
    private void advance() {
        if (phase == 0) {
            phase = 1;
            k = 0;
        } else if (phase == 1 && ++k >= Stratum.COUNT) {
            phase = 2;
            k = 0;
        } else if (phase == 2 && ++k >= Stratum.COUNT - 1) {
            phase = 3;
            return;
        }
        if (phase == 1) {
            sweep = new Sweep(shape.minX(), shape.maxX(), shape.minZ(k), shape.maxZ(k));
        } else {
            sweep = new Sweep(shape.cx - CaveShape.SHEATH, shape.cx + CaveShape.SHEATH, shape.maxZ(k) + 1,
                    shape.minZ(k + 1) - 1);
        }
    }

    // -- L'ancienne grotte, les cavernes et les tunnels -------------------------------------------

    /** Vide ce qui reste de la grotte de la premiere version, hors des boites et des tunnels d'aujourd'hui. */
    private void clearLegacy(int x, int z) {
        int box = shape.stratumAt(x, z);
        int tube = -1;
        if (Math.abs(x - shape.cx) <= CaveShape.SHEATH) {
            for (int t = 0; t < Stratum.COUNT - 1; t++) {
                if (z > shape.maxZ(t) && z < shape.minZ(t + 1)) {
                    tube = t;
                }
            }
        }
        for (int y = LEGACY_Y0; y <= LEGACY_Y1; y++) {
            if (box >= 0 && y >= shape.minY(box) && y <= shape.maxY(box)
                    || tube >= 0 && y >= shape.tubeLow(tube) && y <= shape.tubeHigh(tube)) {
                continue;
            }
            cursor.set(x, y, z);
            if (!level.getBlockState(cursor).isAir()) {
                level.setBlock(cursor, Blocks.AIR.defaultBlockState(), FLAGS);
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
        DoHy.LOGGER.info("Fallendor : grotte {} creusee ({} chunks, {} ticks)", owner, chunks.size(), ticks);
    }

    /**
     * L'arrivee d'une strate : la borne RETOUR a cote, son nom au-dessus, en face de la borne le
     * panneau des strates de la V13 (le point d'acces de la strate), et un peu plus loin le PNJ de la
     * strate et ses commandes.
     */
    private void arrival(int stratum) {
        BlockPos at = shape.arrival(stratum);
        BlockPos terminal;
        BlockPos panel;
        Direction facing;
        if (stratum == Stratum.AQUATIQUE.ordinal()) {
            // dans le tunnel, au sec : la borne contre sa paroi est, face a l'ouest ; le panneau a l'ouest
            terminal = new BlockPos(shape.cx + CaveShape.TUNNEL, at.getY(), at.getZ());
            panel = new BlockPos(shape.cx - CaveShape.TUNNEL, at.getY(), at.getZ());
            facing = Direction.WEST;
        } else {
            terminal = new BlockPos(shape.cx + 2, shape.floor(stratum, shape.cx + 2, at.getZ()), at.getZ());
            panel = new BlockPos(shape.cx - 2, shape.floor(stratum, shape.cx - 2, at.getZ()), at.getZ());
            facing = Direction.WEST;
        }
        panel(panel, facing.getOpposite());
        level.setBlock(terminal, DoHySpawn.TERMINAL.get().defaultBlockState()
                .setValue(SpawnTerminalBlock.FACING, facing)
                .setValue(SpawnTerminalBlock.KIND, SpawnTerminalBlock.Kind.RETURN), Block.UPDATE_ALL);
        Stratum here = Stratum.of(stratum);
        float scale = stratum == Stratum.AQUATIQUE.ordinal() ? 0.55f : 1.0f;
        label(at.above(3), "Strate " + here.title(), here.color(), scale);
        if (here.hazard() != Stratum.Hazard.NONE) {
            label(at.above(2), here.hazard().need(), 0xFFFFFF, scale);
        }
        npc(stratum, at, scale);
    }

    /**
     * Le PNJ de la strate ({@link StratumOrders}) : sur la premiere place libre, au sec et sur un sol,
     * un peu en avant de l'arrivee (au bord du tunnel dans la strate aquatique), tourne vers elle ; son
     * enseigne au-dessus. Son poste le fait venir, comme les guichetiers du spawn.
     */
    private void npc(int stratum, BlockPos at, float scale) {
        boolean tunnel = stratum == Stratum.AQUATIQUE.ordinal();
        // dans la strate aquatique, le tunnel descend sous l'eau au sud de l'arrivee : on reste au nord
        int[][] spots = tunnel
                ? new int[][] {{CaveShape.TUNNEL, -2}, {-CaveShape.TUNNEL, -2}, {CaveShape.TUNNEL, -3},
                        {-CaveShape.TUNNEL, -3}, {CaveShape.TUNNEL, -4}, {-CaveShape.TUNNEL, -4}}
                : new int[][] {{3, 3}, {-3, 3}, {4, 5}, {-4, 5}, {2, 6}, {-2, 6}};
        for (int[] spot : spots) {
            int x = shape.cx + spot[0];
            int z = at.getZ() + spot[1];
            int y = tunnel ? shape.tunnelFloor(stratum - 1, z) : shape.floor(stratum, x, z);
            BlockPos feet = new BlockPos(x, y, z);
            if (!level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir()
                    || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) {
                continue;
            }
            float facing = (float) Math.toDegrees(Math.atan2(-(at.getX() - x), at.getZ() - z));
            level.setBlock(feet, DoHySpawn.NPC_POST.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            if (level.getBlockEntity(feet) instanceof NpcPostBlockEntity post) {
                post.set(SpawnNpc.Role.ofStratum(stratum), facing);
            }
            label(feet.above(3), "COMMANDES", Stratum.of(stratum).color(), scale);
            return;
        }
        DoHy.LOGGER.warn("Fallendor : pas de place pour le PNJ de la strate {} pres de {}", stratum, at);
    }

    /** Le panneau des strates, s'il a la place de ses trois cases et un sol ou se poser. */
    private void panel(BlockPos base, Direction facing) {
        for (StrataPanelBlock.Part part : StrataPanelBlock.Part.values()) {
            if (!level.getBlockState(base.above(part.up())).isAir()) {
                return;
            }
        }
        if (!level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) {
            return;
        }
        StrataPanelBlock.place(level, base, facing, DoHyFallendor.PANEL.get());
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
