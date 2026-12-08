package fr.atraxterra.dohy.nuclear.shelter;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Les abris anti-radiation : ce qui traverse les murs, d'apres la densite reelle des blocs.
 *
 * <h2>La physique</h2>
 * Le rayonnement d'une retombee perd un facteur 10 tous les 70 g/cm2 de matiere traversee, quelle
 * qu'elle soit : 9 cm d'acier, 30 cm de beton, 46 cm de terre, 66 cm d'eau ou 1,27 m de bois (les
 * epaisseurs de l'OTA, rapportees a la densite). Il n'est jamais arrete tout a fait. Un bloc fait 1 m :
 * il en laisse passer {@code 10^(-densite * 100 / 70)}, environ 1 sur 6 pour le bois, 1 sur 2 000
 * pour le beton, presque rien pour le fer. Les blocs incomplets ne comptent que pour leur forme (une
 * vitre fait 12,5 cm d'epaisseur, une dalle 50 cm), les fluides pour leur hauteur.
 *
 * <h2>Avec NTM NEXT</h2>
 * NTM range la radiation par poches d'air : une piece fermee par des blocs etanches (ceux de NTM, et
 * les blocs de construction que DoHy declare etanches, voir {@code data/dohy/hbm/rad_resistance})
 * est une poche a part, que rien ne traverse. Chaque seconde, pour chaque joueur, 96 rayons partent
 * de ses yeux, repartis sur toute la sphere ; ceux qui traversent un mur etanche lisent la radiation
 * de la poche d'a cote et la multiplient par ce qui passe a travers tout ce qu'ils ont traverse. La
 * moyenne des 96 (ceux qui ne trouvent rien comptent pour zero) est ce qui entre dans la piece : si
 * la piece en a moins, elle passe a cette valeur. Une source dans la piece n'est donc jamais
 * attenuee, et un mur laisse toujours passer sa part.
 */
public final class Shelter {

    /** Un facteur 10 tous les 70 g/cm2. */
    static final double TENTH_MASS = 70.0d;
    /** Un bloc plein : 100 cm de matiere. */
    static final double BLOCK_CM = 100.0d;
    /** La portee des rayons, en blocs. */
    static final double RANGE = 24.0d;
    /** Sous ce seuil (celui de NTM NEXT), une radiation est nulle. */
    static final double EPSILON = 1.0e-5d;
    /**
     * Les 96 directions, reparties regulierement sur la sphere (spirale de Fibonacci) : chacune couvre
     * 1/96 du ciel, assez fin pour qu'une fenetre de deux vitres ne passe pas entre deux rayons.
     */
    static final Vec3[] DIRECTIONS = fibonacci(96);

    private Shelter() {
    }

    /**
     * Un rayon. {@code walled} : il a traverse au moins un bloc etanche. {@code reached} : derriere,
     * il a trouve une autre poche, de radiation {@code outside} ; {@code mass} est la matiere
     * traversee jusque-la (g/cm2) et {@code passed} la part qui en sort.
     */
    public record Ray(Vec3 direction, boolean walled, boolean reached, double mass, double outside,
                      double passed) {

        /** Ce que ce rayon apporte dans la piece, en RAD/s. */
        public double brings() {
            return reached ? outside * passed : 0.0d;
        }
    }

    /**
     * La mesure en un point. {@code here} : la radiation de la piece ; {@code leak} : ce qui y entre a
     * travers les murs ; {@code walled} : les rayons arretes par un mur etanche ; {@code outside} et
     * {@code passed} : la radiation moyenne derriere les murs et la part moyenne qui passe (sur les
     * rayons qui ont trouve une autre poche).
     */
    public record Result(double here, double leak, int walled, int reached, double outside, double passed,
                         List<Ray> rays) {
    }

    /** Ce que mesurent les rayons partis de {@code eye}, la piece etant la poche de {@code room}. */
    public static Result measure(ServerLevel level, Vec3 eye, BlockPos room) {
        double here = NtmRadiation.field(level, room);
        List<Ray> rays = new ArrayList<>(DIRECTIONS.length);
        double brought = 0.0d;
        double outside = 0.0d;
        double passed = 0.0d;
        int walled = 0;
        int reached = 0;
        for (Vec3 direction : DIRECTIONS) {
            Ray ray = trace(level, eye, direction, here);
            rays.add(ray);
            brought += ray.brings();
            if (ray.walled()) {
                walled++;
            }
            if (ray.reached()) {
                reached++;
                outside += ray.outside();
                passed += ray.passed();
            }
        }
        return new Result(here, brought / DIRECTIONS.length, walled, reached,
                reached == 0 ? 0.0d : outside / reached, reached == 0 ? 0.0d : passed / reached, List.copyOf(rays));
    }

    /**
     * La seconde d'un joueur : ce qui traverse les murs entre dans sa piece. S'il a les pieds dans un
     * bloc etanche incomplet (une dalle, une marche, une trappe fermee), NTM lit 0 a cet endroit : il
     * recoit alors la radiation de la piece a hauteur des yeux, comme NTM la lui donnerait.
     */
    static void tick(ServerPlayer player) {
        if (player.isSpectator() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        BlockPos feet = player.blockPosition();
        boolean feetSealed = NtmRadiation.sealed(level.getBlockState(feet));
        BlockPos room = room(level, player);
        if (room == null) {
            return;
        }
        Result result = measure(level, player.getEyePosition(), room);
        double here = result.here();
        if (result.leak() >= EPSILON && result.leak() > here + EPSILON) {
            NtmRadiation.set(level, room, result.leak());
            here = result.leak();
        }
        if (feetSealed && here >= EPSILON) {
            NtmRadiation.irradiate(player, here);
        }
    }

    /**
     * La case de la piece ou se tient le joueur : celle de ses pieds, sinon (pieds dans une dalle, une
     * marche, une trappe) celle de ses yeux, sinon (debout dans la case d'une porte fermee ou d'une
     * vitre) la case voisine du cote ou il se tient ; {@code null} s'il est entoure de blocs etanches.
     */
    public static BlockPos room(ServerLevel level, ServerPlayer player) {
        BlockPos feet = player.blockPosition();
        BlockPos eye = BlockPos.containing(player.getEyePosition());
        double dx = player.getX() - (feet.getX() + 0.5d);
        double dz = player.getZ() - (feet.getZ() + 0.5d);
        BlockPos side = Math.abs(dx) >= Math.abs(dz) ? feet.offset(dx >= 0 ? 1 : -1, 0, 0)
                : feet.offset(0, 0, dz >= 0 ? 1 : -1);
        for (BlockPos candidate : new BlockPos[] {feet, eye, side, side.offset(0, eye.getY() - feet.getY(), 0)}) {
            if (!NtmRadiation.sealed(level.getBlockState(candidate))) {
                return candidate;
            }
        }
        return null;
    }

    /** Suit un rayon case par case (la traversee de grille d'Amanatides et Woo). */
    static Ray trace(ServerLevel level, Vec3 origin, Vec3 direction, double here) {
        int x = Mth.floor(origin.x);
        int y = Mth.floor(origin.y);
        int z = Mth.floor(origin.z);
        int stepX = direction.x > 0 ? 1 : direction.x < 0 ? -1 : 0;
        int stepY = direction.y > 0 ? 1 : direction.y < 0 ? -1 : 0;
        int stepZ = direction.z > 0 ? 1 : direction.z < 0 ? -1 : 0;
        double deltaX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0d / direction.x);
        double deltaY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0d / direction.y);
        double deltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0d / direction.z);
        double maxX = first(origin.x, x, stepX, direction.x);
        double maxY = first(origin.y, y, stepY, direction.y);
        double maxZ = first(origin.z, z, stepZ, direction.z);
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        double t = 0.0d;
        double mass = 0.0d;
        boolean walled = false;
        boolean crossing = false;
        while (t < RANGE) {
            cell.set(x, y, z);
            double next = Math.min(maxX, Math.min(maxY, maxZ));
            double end = Math.min(next, RANGE);
            if (level.isOutsideBuildHeight(cell)) {
                // Au-dessus du monde : l'air libre, sans radiation de NTM.
                return crossing ? new Ray(direction, true, true, mass, 0.0d, passed(mass))
                        : new Ray(direction, walled, false, mass, 0.0d, 0.0d);
            }
            if (!level.isLoaded(cell)) {
                return new Ray(direction, walled, false, mass, 0.0d, 0.0d);
            }
            BlockState state = level.getBlockState(cell);
            boolean sealed = NtmRadiation.sealed(state);
            if (crossing && !sealed) {
                double outside = NtmRadiation.field(level, cell.immutable());
                if (Double.compare(outside, here) != 0) {
                    return new Ray(direction, true, true, mass, outside, passed(mass));
                }
                // La meme poche que la piece (un bloc etanche au milieu de la piece) : on continue.
                crossing = false;
            }
            if (sealed) {
                walled = true;
                crossing = true;
            }
            mass += mass(level, cell, state, origin, direction, t, end);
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
        return new Ray(direction, walled, false, mass, 0.0d, 0.0d);
    }

    /** Cet etat de bloc ferme une piece (blocs de NTM et regles {@code rad_resistance}, dont celles de DoHy). */
    public static boolean sealed(BlockState state) {
        return NtmRadiation.sealed(state);
    }

    /** La densite reelle retenue pour cet etat de bloc, en g/cm3. */
    public static double density(BlockState state) {
        return Densities.of(state);
    }

    /** La part qui sort de {@code mass} g/cm2 de matiere. */
    static double passed(double mass) {
        return Math.pow(10.0d, -mass / TENTH_MASS);
    }

    /** La matiere (g/cm2) que le rayon traverse dans cette case, entre {@code t0} et {@code t1}. */
    static double mass(ServerLevel level, BlockPos pos, BlockState state, Vec3 origin, Vec3 direction, double t0,
                       double t1) {
        if (t1 <= t0) {
            return 0.0d;
        }
        double solid = 0.0d;
        double total = 0.0d;
        double density = Densities.of(state);
        if (density > 0.0d) {
            VoxelShape shape = state.getShape(level, pos);
            if (!shape.isEmpty()) {
                if (Block.isShapeFullBlock(shape)) {
                    solid = t1 - t0;
                } else {
                    for (AABB box : shape.toAabbs()) {
                        solid += overlap(box.move(pos.getX(), pos.getY(), pos.getZ()), origin, direction, t0, t1);
                    }
                    solid = Math.min(solid, t1 - t0);
                }
                total += density * solid * BLOCK_CM;
            }
        }
        FluidState fluid = state.getFluidState();
        if (!fluid.isEmpty()) {
            double height = fluid.getHeight(level, pos);
            AABB wet = new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + height,
                    pos.getZ() + 1);
            double inside = overlap(wet, origin, direction, t0, t1);
            total += Densities.fluid(fluid) * Math.max(0.0d, inside - solid) * BLOCK_CM;
        }
        return total;
    }

    /** La longueur du rayon (en blocs) dans la boite, entre {@code t0} et {@code t1}. */
    static double overlap(AABB box, Vec3 origin, Vec3 direction, double t0, double t1) {
        double low = t0;
        double high = t1;
        double[] from = {origin.x, origin.y, origin.z};
        double[] toward = {direction.x, direction.y, direction.z};
        double[] min = {box.minX, box.minY, box.minZ};
        double[] max = {box.maxX, box.maxY, box.maxZ};
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(toward[axis]) < 1.0e-12d) {
                if (from[axis] < min[axis] || from[axis] > max[axis]) {
                    return 0.0d;
                }
                continue;
            }
            double a = (min[axis] - from[axis]) / toward[axis];
            double b = (max[axis] - from[axis]) / toward[axis];
            low = Math.max(low, Math.min(a, b));
            high = Math.min(high, Math.max(a, b));
            if (high <= low) {
                return 0.0d;
            }
        }
        return high - low;
    }

    private static double first(double from, int cell, int step, double toward) {
        if (step > 0) {
            return (cell + 1 - from) / toward;
        }
        if (step < 0) {
            return (from - cell) / -toward;
        }
        return Double.POSITIVE_INFINITY;
    }

    static Vec3[] fibonacci(int count) {
        Vec3[] directions = new Vec3[count];
        double golden = Math.PI * (3.0d - Math.sqrt(5.0d));
        for (int i = 0; i < count; i++) {
            double up = 1.0d - (i + 0.5d) * 2.0d / count;
            double radius = Math.sqrt(1.0d - up * up);
            double angle = golden * i;
            directions[i] = new Vec3(Math.cos(angle) * radius, up, Math.sin(angle) * radius);
        }
        return directions;
    }
}
