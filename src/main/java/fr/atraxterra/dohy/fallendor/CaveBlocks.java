package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.fallendor.CaveShape.Cell;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;

/**
 * Habille une colonne de grotte decrite par {@link CaveShape} : la roche en couches, les sols par
 * plaques, les lumieres, et le decor propre a chaque strate. Plaine : herbes, fleurs, azalees,
 * lianes a baies lumineuses, racines, spores, lucioles, nenuphars. Pierre : stalactites et
 * stalagmites effilees, cristaux d'amethyste, lichen luisant. Toxique : mousse, sculk, boue, spores,
 * racines, lichen, stalactites. Aquatique : algues, kelp, coraux, cornichons de mer. Volcanique :
 * nylium, racines et champignons carmin, vignes pleureuses.
 *
 * <p>Tout se pose sans mise a jour des voisins, chaque bloc la ou il tient : une plante sur un sol qui
 * la porte, une liane sous la roche, rien dans le passage de l'allee qui fasse obstacle.
 */
final class CaveBlocks {

    /** Une case deja decoree. */
    private static final byte DONE = 0x0F;

    private final CaveShape shape;
    private final byte[] kinds;
    private final BlockState air = Blocks.AIR.defaultBlockState();
    private final BlockState water = Blocks.WATER.defaultBlockState();
    private final BlockState lava = Blocks.LAVA.defaultBlockState();
    private final BlockState wall = DoHyFallendor.WALL.get().defaultBlockState();
    private final Block[] corals = {Blocks.TUBE_CORAL, Blocks.BRAIN_CORAL, Blocks.BUBBLE_CORAL, Blocks.FIRE_CORAL,
            Blocks.HORN_CORAL};
    private final Block[] fans = {Blocks.TUBE_CORAL_FAN, Blocks.BRAIN_CORAL_FAN, Blocks.BUBBLE_CORAL_FAN,
            Blocks.FIRE_CORAL_FAN, Blocks.HORN_CORAL_FAN};
    private final Block[] coralBlocks = {Blocks.TUBE_CORAL_BLOCK, Blocks.BRAIN_CORAL_BLOCK, Blocks.BUBBLE_CORAL_BLOCK,
            Blocks.FIRE_CORAL_BLOCK, Blocks.HORN_CORAL_BLOCK};

    CaveBlocks(CaveShape shape) {
        this.shape = shape;
        int box = shape.maxY(0) - shape.minY(0) + 1;
        int tube = shape.tubeHigh(0) - shape.tubeLow(0) + 1;
        this.kinds = new byte[Math.max(box, tube)];
    }

    /** La plus haute colonne, boite ou tunnel. */
    int height() {
        return kinds.length;
    }

    /** Les blocs d'une colonne de la boite de la strate {@code k}, de bas en haut. */
    void column(int k, int x, int z, int walls, BlockState[] out) {
        int flags = shape.column(k, x, z, walls, kinds);
        int low = shape.minY(k);
        int length = shape.maxY(k) - low + 1;
        Stratum stratum = Stratum.of(k);
        paint(stratum, k, x, low, z, length, out);
        if ((flags & CaveShape.IS_OPEN) != 0 && (flags & CaveShape.IN_CLEAR) == 0) {
            decorate(stratum, x, low, z, length, out, (flags & CaveShape.ON_PATH) != 0, false);
        } else if ((flags & CaveShape.IN_TUNNEL) != 0) {
            decorate(stratum, x, low, z, length, out, true, true);
        }
    }

    /**
     * Le bloc que la grotte a a cette case quand elle vient d'etre creusee, decor a part : pour
     * reboucher une ressource cassee, ou une zone secrete refermee, avec ce qui etait la.
     */
    BlockState original(int k, int x, int y, int z) {
        int low = shape.minY(k);
        int length = shape.maxY(k) - low + 1;
        if (y < low || y >= low + length) {
            return air;
        }
        shape.column(k, x, z, 0, kinds);
        BlockState[] out = new BlockState[length];
        paint(Stratum.of(k), k, x, low, z, length, out);
        return out[y - low];
    }

    /** Les blocs d'une colonne du tunnel {@code k}, entre deux boites : la roche de la strate la plus proche. */
    void tube(int k, int x, int z, int walls, BlockState[] out) {
        int flags = shape.tube(k, x, z, walls, kinds);
        int low = shape.tubeLow(k);
        int length = shape.tubeHigh(k) - low + 1;
        Stratum stratum = Stratum.of(z < (shape.tunnelStart(k) + shape.tunnelEnd(k)) / 2 ? k : k + 1);
        paint(stratum, stratum.ordinal(), x, low, z, length, out);
        if ((flags & CaveShape.IN_TUNNEL) != 0) {
            decorate(stratum, x, low, z, length, out, true, true);
        }
    }

    // -- La roche, le sol, les liquides -----------------------------------------------------------

    private void paint(Stratum stratum, int k, int x, int low, int z, int length, BlockState[] out) {
        int shift = (int) Math.round(3.0d * shape.noise(k, 20, x / 26.0d, z / 26.0d));
        double patch = shape.noise(k, 21, x / 9.0d, z / 9.0d);
        double zone = (shape.noise(k, 22, x / 7.0d, z / 7.0d) + 1.0d) / 2.0d;
        for (int index = 0; index < length; index++) {
            int y = low + index;
            int kind = kinds[index];
            boolean wet = (kind & Cell.WET) != 0;
            out[index] = switch (kind & Cell.KIND) {
                case Cell.ROCK -> rock(stratum, k, x, y, z, shift);
                case Cell.FLOOR -> floor(stratum, x, y, z, patch, zone,
                        index + 1 < length && (kinds[index + 1] & Cell.WET) != 0);
                case Cell.FORM -> stratum.form(shape.cell(x, y, z, 3));
                case Cell.LAVA -> lava;
                case Cell.LIGHT -> stratum.light();
                case Cell.WALL -> wall;
                case Cell.SPIKE, Cell.DRIP -> tip(stratum, index, length, wet);
                default -> wet ? water : air;
            };
        }
    }

    /** La roche en couches : trois blocs sur quatre suivent la couche de leur hauteur, un sur quatre au hasard. */
    private BlockState rock(Stratum stratum, int k, int x, int y, int z, int shift) {
        long roll = shape.cell(x, y, z, 1);
        if ((roll & 3L) == 0L) {
            return stratum.rock(roll >>> 8);
        }
        return stratum.rock(shape.cell(k, Math.floorDiv(y + shift, 4), 0, 9) >>> 8);
    }

    /**
     * Le sol, par plaques : mousse, gravier, sculk ou boue, coraux sous l'eau, nylium ou sol des ames ;
     * ailleurs, des zones de chaque sol de la strate, et un bloc sur six au hasard.
     */
    private BlockState floor(Stratum stratum, int x, int y, int z, double patch, double zone, boolean underwater) {
        long roll = shape.cell(x, y, z, 2);
        Block special = switch (stratum) {
            case PLAINE -> patch > 0.3d ? Blocks.MOSS_BLOCK : null;
            case PIERRE -> patch > 0.5d ? Blocks.GRAVEL : null;
            case TOXIQUE -> patch > 0.35d ? Blocks.SCULK : patch < -0.45d ? Blocks.MUD : null;
            case AQUATIQUE -> patch > 0.45d && underwater ? coralBlocks[(int) Math.floorMod(roll >>> 8, 5L)] : null;
            case VOLCANIQUE -> patch > 0.3d ? Blocks.CRIMSON_NYLIUM : patch < -0.5d ? Blocks.SOUL_SOIL : null;
        };
        if (special != null) {
            return special.defaultBlockState();
        }
        return Math.floorMod(roll >>> 40, 6L) == 0L ? stratum.floor(roll >>> 8) : stratum.floorZone(zone);
    }

    /** Une pointe de stalagmite ou de stalactite, en pierre effilee dans les strates de pierre. */
    private BlockState tip(Stratum stratum, int index, int length, boolean wet) {
        if (stratum != Stratum.PIERRE && stratum != Stratum.TOXIQUE) {
            return wet ? water : air;
        }
        int kind = kinds[index] & Cell.KIND;
        boolean up = kind == Cell.SPIKE;
        int towardBase = up ? -1 : 1;
        int fromBase = 0;
        for (int j = index + towardBase; j >= 0 && j < length && (kinds[j] & Cell.KIND) == kind; j += towardBase) {
            fromBase++;
        }
        int toTip = 0;
        for (int j = index - towardBase; j >= 0 && j < length && (kinds[j] & Cell.KIND) == kind; j -= towardBase) {
            toTip++;
        }
        return dripstone(up, thickness(fromBase, toTip), wet);
    }

    private static SpeleothemThickness thickness(int fromBase, int toTip) {
        if (toTip == 0) {
            return SpeleothemThickness.TIP;
        }
        if (toTip == 1) {
            return SpeleothemThickness.FRUSTUM;
        }
        return fromBase == 0 ? SpeleothemThickness.BASE : SpeleothemThickness.MIDDLE;
    }

    private static BlockState dripstone(boolean up, SpeleothemThickness thickness, boolean wet) {
        return Blocks.POINTED_DRIPSTONE.defaultBlockState()
                .setValue(PointedDripstoneBlock.TIP_DIRECTION, up ? Direction.UP : Direction.DOWN)
                .setValue(PointedDripstoneBlock.THICKNESS, thickness)
                .setValue(PointedDripstoneBlock.WATERLOGGED, wet);
    }

    // -- Le decor ---------------------------------------------------------------------------------

    /**
     * Le decor d'une colonne. {@code path} : rien qui gene le passage. {@code tight} : un tunnel, ou
     * rien ne pend de plus d'un bloc (les panneaux du mur et de l'arrivee restent libres).
     */
    private void decorate(Stratum stratum, int x, int low, int z, int length, BlockState[] out, boolean path,
                          boolean tight) {
        for (int index = 1; index < length - 1; index++) {
            int kind = kinds[index];
            if (kind != Cell.AIR && kind != Cell.WATER) {
                continue;
            }
            boolean wet = kind == Cell.WATER;
            int below = kinds[index - 1] & Cell.KIND;
            int above = kinds[index + 1] & Cell.KIND;
            long roll = shape.cell(x, low + index, z, 50);
            int chance = (int) Math.floorMod(roll, 1000L);
            if (below == Cell.LIGHT && !wet && (stratum == Stratum.PLAINE || stratum == Stratum.TOXIQUE)) {
                // la lumiere du sol, sous un tapis de mousse : on voit la mousse, pas la lampe
                put(index, out, Blocks.MOSS_CARPET.defaultBlockState());
            } else if (below == Cell.FLOOR) {
                onFloor(stratum, index, length, out, wet, path, tight, chance, roll);
            } else if (above == Cell.ROCK || above == Cell.FORM) {
                underRoof(stratum, index, out, wet, tight, chance, roll);
            } else if (!wet && kinds[index - 1] == Cell.WATER && chance < lilies(stratum)) {
                put(index, out, Blocks.LILY_PAD.defaultBlockState());
            }
        }
    }

    /** Les nenuphars des lacs, pour mille cases de surface. */
    private static int lilies(Stratum stratum) {
        return stratum == Stratum.TOXIQUE ? 60 : stratum == Stratum.PLAINE ? 45 : 0;
    }

    private void onFloor(Stratum stratum, int index, int length, BlockState[] out, boolean wet, boolean path,
                         boolean tight, int chance, long roll) {
        BlockState ground = out[index - 1];
        switch (stratum) {
            case PLAINE -> plaineFloor(index, length, out, ground, wet, path, chance);
            case PIERRE -> {
                if (wet || path) {
                    return;
                }
                if (chance < 14) {
                    spikes(index, length, out, 1 + (int) (roll >>> 20 & 1));
                } else if (chance < 22) {
                    put(index, out, with(Blocks.AMETHYST_CLUSTER.defaultBlockState(), BlockStateProperties.FACING,
                            Direction.UP));
                } else if (chance < 30) {
                    put(index, out, with(Blocks.LARGE_AMETHYST_BUD.defaultBlockState(), BlockStateProperties.FACING,
                            Direction.UP));
                }
            }
            case TOXIQUE -> {
                if (wet) {
                    if (chance < 200) {
                        put(index, out, Blocks.SEAGRASS.defaultBlockState());
                    }
                } else if (ground.is(Blocks.MOSS_BLOCK) && chance < 120) {
                    put(index, out, Blocks.MOSS_CARPET.defaultBlockState());
                } else if (ground.is(BlockTags.SUPPORTS_VEGETATION) && chance < 220) {
                    put(index, out, (chance < 180 ? Blocks.SHORT_GRASS : Blocks.FERN).defaultBlockState());
                }
            }
            case AQUATIQUE -> aquaticFloor(index, length, out, wet, tight, chance, roll);
            case VOLCANIQUE -> {
                if (wet) {
                    return;
                }
                if (ground.is(Blocks.CRIMSON_NYLIUM)) {
                    if (chance < 300) {
                        put(index, out, Blocks.CRIMSON_ROOTS.defaultBlockState());
                    } else if (chance < 380) {
                        put(index, out, Blocks.CRIMSON_FUNGUS.defaultBlockState());
                    }
                } else if (ground.is(Blocks.SOUL_SOIL) && chance < 60) {
                    put(index, out, Blocks.CRIMSON_ROOTS.defaultBlockState());
                }
            }
        }
    }

    private void plaineFloor(int index, int length, BlockState[] out, BlockState ground, boolean wet, boolean path,
                             int chance) {
        if (wet) {
            if (chance < 250) {
                put(index, out, Blocks.SEAGRASS.defaultBlockState());
            }
            return;
        }
        // en 26.2, #minecraft:dirt ne compte plus l'herbe ni la mousse : on suit le tag des plantes
        if (!ground.is(BlockTags.SUPPORTS_VEGETATION)) {
            return;
        }
        Block plant = null;
        if (chance < 140) {
            plant = Blocks.SHORT_GRASS;
        } else if (chance < 175) {
            plant = Blocks.FERN;
        } else if (chance < 195) {
            tall(index, length, out, Blocks.TALL_GRASS, Cell.AIR);
        } else if (chance < 210) {
            plant = Blocks.DANDELION;
        } else if (chance < 225) {
            plant = Blocks.POPPY;
        } else if (chance < 232) {
            plant = Blocks.AZURE_BLUET;
        } else if (chance < 240) {
            plant = path || !ground.is(BlockTags.SUPPORTS_AZALEA) ? null : Blocks.AZALEA;
        } else if (chance < 245) {
            plant = path || !ground.is(BlockTags.SUPPORTS_AZALEA) ? null : Blocks.FLOWERING_AZALEA;
        } else if (chance < 252) {
            plant = Blocks.FIREFLY_BUSH;
        } else if (chance < 330 && ground.is(Blocks.MOSS_BLOCK)) {
            plant = Blocks.MOSS_CARPET;
        }
        if (plant != null) {
            put(index, out, plant.defaultBlockState());
        }
    }

    private void aquaticFloor(int index, int length, BlockState[] out, boolean wet, boolean tight, int chance,
                              long roll) {
        if (!wet) {
            return;
        }
        if (chance < 110) {
            put(index, out, Blocks.SEAGRASS.defaultBlockState());
        } else if (chance < 140) {
            tall(index, length, out, Blocks.TALL_SEAGRASS, Cell.WATER);
        } else if (chance < 165) {
            put(index, out, with(fit(Blocks.SEA_PICKLE.defaultBlockState(), true), BlockStateProperties.PICKLES,
                    1 + (int) (roll >>> 20 & 3)));
        } else if (chance < 195) {
            put(index, out, fit(corals[(int) Math.floorMod(roll >>> 24, 5L)].defaultBlockState(), true));
        } else if (chance < 215) {
            put(index, out, fit(fans[(int) Math.floorMod(roll >>> 24, 5L)].defaultBlockState(), true));
        } else if (chance < 265) {
            kelp(index, length, out, tight ? 2 : 2 + (int) Math.floorMod(roll >>> 28, 11L));
        }
    }

    private void underRoof(Stratum stratum, int index, BlockState[] out, boolean wet, boolean tight, int chance,
                           long roll) {
        switch (stratum) {
            case PLAINE -> {
                if (wet) {
                    return;
                }
                if (chance < 45) {
                    if (tight) {
                        put(index, out, Blocks.HANGING_ROOTS.defaultBlockState());
                        return;
                    }
                    vines(index, out, roll, Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT, true);
                } else if (chance < 75) {
                    put(index, out, Blocks.HANGING_ROOTS.defaultBlockState());
                } else if (chance < 80) {
                    put(index, out, Blocks.SPORE_BLOSSOM.defaultBlockState());
                } else if (chance < 100) {
                    put(index, out, lichen(false));
                }
            }
            case PIERRE -> {
                if (wet) {
                    if (chance < 40) {
                        put(index, out, lichen(true));
                    }
                } else if (chance < 45) {
                    if (!tight) {
                        drips(index, out, 1 + (int) Math.floorMod(roll >>> 20, 3L));
                    }
                } else if (chance < 80) {
                    put(index, out, lichen(false));
                } else if (chance < 88) {
                    put(index, out, with(Blocks.AMETHYST_CLUSTER.defaultBlockState(), BlockStateProperties.FACING,
                            Direction.DOWN));
                }
            }
            case TOXIQUE -> {
                if (wet) {
                    return;
                }
                if (chance < 20) {
                    put(index, out, Blocks.SPORE_BLOSSOM.defaultBlockState());
                } else if (chance < 60) {
                    put(index, out, lichen(false));
                } else if (chance < 85) {
                    put(index, out, Blocks.HANGING_ROOTS.defaultBlockState());
                }
            }
            case AQUATIQUE -> {
                if (chance < 40) {
                    put(index, out, lichen(wet));
                }
            }
            case VOLCANIQUE -> {
                if (!wet && chance < 55) {
                    if (tight) {
                        put(index, out, with(Blocks.WEEPING_VINES.defaultBlockState(), BlockStateProperties.AGE_25,
                                25));
                    } else {
                        vines(index, out, roll, Blocks.WEEPING_VINES, Blocks.WEEPING_VINES_PLANT, false);
                    }
                }
            }
        }
    }

    // -- Les formes de decor ----------------------------------------------------------------------

    private void put(int index, BlockState[] out, BlockState state) {
        out[index] = state;
        kinds[index] = DONE;
    }

    /** Une plante de deux blocs (hautes herbes, grandes algues), si les deux cases sont libres. */
    private void tall(int index, int length, BlockState[] out, Block plant, byte free) {
        if (index + 1 >= length || kinds[index + 1] != free) {
            return;
        }
        BlockState lower = with(plant.defaultBlockState(), BlockStateProperties.DOUBLE_BLOCK_HALF,
                DoubleBlockHalf.LOWER);
        put(index, out, lower);
        put(index + 1, out, with(lower, BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
    }

    /** Du kelp, du fond vers la surface, la tete en haut (qui ne pousse plus). */
    private void kelp(int index, int length, BlockState[] out, int wanted) {
        int run = 0;
        while (index + run < length && kinds[index + run] == Cell.WATER) {
            run++;
        }
        int size = Math.min(wanted, run);
        for (int step = 0; step < size; step++) {
            boolean head = step == size - 1;
            BlockState state = head ? with(Blocks.KELP.defaultBlockState(), BlockStateProperties.AGE_25, 25)
                    : Blocks.KELP_PLANT.defaultBlockState();
            put(index + step, out, state);
        }
    }

    /**
     * Une liane qui pend du plafond (lianes a baies, vignes pleureuses), sa tete en bas : elle ne
     * descend jamais a moins de trois blocs du sol, et ne pousse plus.
     */
    private void vines(int index, BlockState[] out, long roll, Block head, Block body, boolean berries) {
        int run = 0;
        while (index - run >= 0 && kinds[index - run] == Cell.AIR) {
            run++;
        }
        int size = Math.min(1 + (int) Math.floorMod(roll >>> 32, 6L), run - 3);
        for (int step = 0; step < size; step++) {
            boolean last = step == size - 1;
            boolean fruit = berries && (roll >>> (40 + step) & 3L) == 0L;
            BlockState state = last ? with(head.defaultBlockState(), BlockStateProperties.AGE_25, 25)
                    : body.defaultBlockState();
            put(index - step, out, with(state, BlockStateProperties.BERRIES, fruit || last && berries
                    && (roll >>> 50 & 1L) == 0L));
        }
    }

    /** De petites stalagmites effilees sur le sol, si l'air au-dessus le permet. */
    private void spikes(int index, int length, BlockState[] out, int size) {
        for (int step = 0; step <= size; step++) {
            if (index + step >= length || kinds[index + step] != Cell.AIR) {
                return;
            }
        }
        for (int step = 0; step < size; step++) {
            put(index + step, out, dripstone(true, thickness(step, size - 1 - step), false));
        }
    }

    /** De petites stalactites effilees sous la roche, en laissant trois blocs libres dessous. */
    private void drips(int index, BlockState[] out, int size) {
        for (int step = 0; step < size + 3; step++) {
            if (index - step < 0 || kinds[index - step] != Cell.AIR) {
                return;
            }
        }
        for (int step = 0; step < size; step++) {
            put(index - step, out, dripstone(false, thickness(step, size - 1 - step), false));
        }
    }

    private static BlockState lichen(boolean wet) {
        return fit(with(Blocks.GLOW_LICHEN.defaultBlockState(), BlockStateProperties.UP, true), wet);
    }

    private static BlockState fit(BlockState state, boolean wet) {
        return with(state, BlockStateProperties.WATERLOGGED, wet);
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, T value) {
        return state.hasProperty(property) ? state.setValue(property, value) : state;
    }
}
