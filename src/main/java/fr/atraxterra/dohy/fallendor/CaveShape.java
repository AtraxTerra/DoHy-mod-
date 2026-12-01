package fr.atraxterra.dohy.fallendor;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * La forme d'une grotte de Fallendor, calculee et jamais stockee : la meme graine (l'emplacement du
 * joueur) redonne toujours la meme grotte, a la construction comme pour chercher ou faire repousser
 * une ressource.
 *
 * <p>Cinq cavernes l'une apres l'autre vers le sud (+z), chacune 20 blocs plus bas que la
 * precedente. Une caverne est une ellipse de 60 x 72 blocs au contour bosselle, au sol presque plat
 * (on y marche sans jamais devoir casser : la roche est incassable), au plafond de 5 a 16 blocs,
 * avec quelques piliers. Une allee de 7 blocs de large reste toujours libre au milieu, de l'arrivee
 * au tunnel du fond. Le tunnel (3 de large, 4 de haut) descend vers la caverne suivante ; le mur de
 * fin le bouche juste apres la sortie de la caverne.
 *
 * <p>La strate aquatique est noyee jusqu'a 7 blocs au-dessus de son sol de reference : on y entre
 * par un tunnel qui plonge, on en sort par un tunnel qui remonte au-dessus de l'eau avant de
 * redescendre (l'eau ne passe jamais la crete, ni ne coule vers la strate volcanique). La strate
 * volcanique a des fosses de lave, toujours dans un creux du sol : la lave ne s'en echappe pas.
 */
final class CaveShape {

    /** La largeur d'un emplacement, en x : une grotte par joueur, cote a cote. */
    static final int SLOT_WIDTH = 256;
    /** Les demi-axes d'une caverne. */
    static final int RX = 30;
    static final int RZ = 36;
    /** La marge de roche autour d'une caverne, dans sa boite. */
    static final int MARGIN = 5;
    /** D'une caverne a la suivante, en z. */
    static final int SPACING = 120;
    /** Le sol de reference de la premiere strate, et la descente d'une strate a l'autre. */
    static final int TOP = 120;
    static final int STEP = 20;
    /** La demi-largeur de l'allee toujours libre. */
    static final int SPINE = 3;
    /** L'eau de la strate aquatique monte a 7 blocs au-dessus de son sol de reference. */
    static final int WATER = 7;
    /** Les lumieres du plafond, pour mille cases : de quoi voir ou l'on mine. */
    private static final int LIGHTS = 48;
    /** Une lumiere au plafond des tunnels, tous les six blocs. */
    private static final int TUNNEL_LIGHTS = 6;
    /** Les colonnes de roche autour d'une caverne : jusqu'a 1,2 fois son rayon. */
    private static final double WALL_BAND = 0.45;
    /** Le tunnel de la strate aquatique : la montee, puis la crete seche ou se trouve le mur. */
    private static final int RISE = 11;
    private static final int CREST = 4;

    final int slot;
    final int cx;
    private final long seed;

    CaveShape(int slot) {
        this.slot = slot;
        this.cx = slot * SLOT_WIDTH + SLOT_WIDTH / 2;
        this.seed = (slot + 1L) * 0x9E3779B97F4A7C15L ^ 0x2545F4914F6CDD1DL;
    }

    /** L'emplacement qui contient cette abscisse. */
    static int slotOf(double x) {
        return Math.floorDiv((int) Math.floor(x), SLOT_WIDTH);
    }

    boolean inSlot(double x) {
        return slotOf(x) == slot;
    }

    int cz(int k) {
        return k * SPACING;
    }

    int base(int k) {
        return TOP - k * STEP;
    }

    /** La plus haute case d'eau de la strate aquatique. */
    int waterLevel() {
        return base(Stratum.AQUATIQUE.ordinal()) + WATER;
    }

    int minX() {
        return cx - RX - MARGIN;
    }

    int maxX() {
        return cx + RX + MARGIN;
    }

    int minZ(int k) {
        return cz(k) - RZ - MARGIN;
    }

    int maxZ(int k) {
        return cz(k) + RZ + MARGIN;
    }

    int minY(int k) {
        return base(k) - 8;
    }

    int maxY(int k) {
        return base(k) + 24;
    }

    /** La strate dont la boite contient ce point, ou -1 (un tunnel entre deux strates, ou dehors). */
    int stratumAt(double x, double z) {
        int k = (int) Math.round(z / SPACING);
        if (k < 0 || k >= Stratum.COUNT || x < minX() || x >= maxX() + 1 || z < minZ(k) || z >= maxZ(k) + 1) {
            return -1;
        }
        return k;
    }

    // -- Le bruit ---------------------------------------------------------------------------------

    /** Un bruit de valeur lisse, entre -1 et 1, propre a la grotte, a la strate et au canal. */
    double noise(int k, int channel, double x, double z) {
        long salt = seed + k * 0x632BE59BD9B4E019L + channel * 0x85157AF5L;
        int x0 = (int) Math.floor(x);
        int z0 = (int) Math.floor(z);
        double fx = smooth(x - x0);
        double fz = smooth(z - z0);
        double a = lattice(salt, x0, z0);
        double b = lattice(salt, x0 + 1, z0);
        double c = lattice(salt, x0, z0 + 1);
        double d = lattice(salt, x0 + 1, z0 + 1);
        double top = a + (b - a) * fx;
        double bottom = c + (d - c) * fx;
        return top + (bottom - top) * fz;
    }

    private static double smooth(double t) {
        return t * t * (3.0d - 2.0d * t);
    }

    private static double lattice(long salt, int x, int z) {
        long h = salt ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return ((h >>> 11) * 0x1.0p-53) * 2.0d - 1.0d;
    }

    /** Un tirage propre a une case : le meme a chaque construction. */
    RandomSource random(int x, int y, int z) {
        return RandomSource.create(seed ^ x * 341_873_128_712L ^ z * 132_897_987_541L ^ y * 42_317_861L);
    }

    // -- Les cavernes -----------------------------------------------------------------------------

    private double r2(int k, int x, int z) {
        double dx = (x - cx) / (double) RX;
        double dz = (z - cz(k)) / (double) RZ;
        return dx * dx + dz * dz;
    }

    /** Negatif ou nul dans le contour de la caverne ; le bruit ne fait que le creuser vers l'interieur. */
    double outline(int k, int x, int z) {
        return r2(k, x, z) - 1.0d + 0.24d * Math.abs(noise(k, 1, x / 11.0d, z / 11.0d));
    }

    /** L'allee du milieu : toujours libre, de l'arrivee au tunnel. */
    boolean spine(int k, int x, int z) {
        return Math.abs(x - cx) <= SPINE && Math.abs(z - cz(k)) <= RZ - 5;
    }

    int arrivalZ(int k) {
        return cz(k) - RZ + 7;
    }

    boolean nearArrival(int k, int x, int z) {
        int dx = x - cx;
        int dz = z - arrivalZ(k);
        return dx * dx + dz * dz <= 64;
    }

    boolean pillar(int k, int x, int z) {
        return !spine(k, x, z) && !nearArrival(k, x, z) && noise(k, 4, x / 5.0d, z / 5.0d) > 0.78d;
    }

    /** Une colonne creuse de la caverne. */
    boolean open(int k, int x, int z) {
        return outline(k, x, z) <= 0.0d && !pillar(k, x, z);
    }

    /** La premiere case d'air au-dessus du sol. */
    int floor(int k, int x, int z) {
        return base(k) + (int) Math.round(2.4d * noise(k, 2, x / 23.0d, z / 23.0d));
    }

    /** La premiere case de roche du plafond. */
    int ceiling(int k, int x, int z) {
        double r = Math.min(1.0d, r2(k, x, z));
        return floor(k, x, z) + 5 + (int) Math.round(3.5d * (noise(k, 3, x / 17.0d, z / 17.0d) + 1.0d))
                + (int) Math.round(4.0d * (1.0d - r));
    }

    /** Une fosse de lave (strate volcanique) : dans un creux du sol, loin de l'allee et de l'arrivee. */
    boolean lava(int k, int x, int z) {
        if (k != Stratum.VOLCANIQUE.ordinal() || spine(k, x, z) || nearArrival(k, x, z)
                || noise(k, 5, x / 9.0d, z / 9.0d) <= 0.55d) {
            return false;
        }
        int f = floor(k, x, z);
        int[][] around = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] step : around) {
            int nx = x + step[0];
            int nz = z + step[1];
            if (outline(k, nx, nz) > 0.0d || lavaRim(k, nx, nz)) {
                return false;
            }
            if (!pillar(k, nx, nz) && floor(k, nx, nz) < f) {
                return false;
            }
        }
        return true;
    }

    /** Le bord d'une fosse reste du sol : il faut un pas autour de chaque case de lave. */
    private boolean lavaRim(int k, int x, int z) {
        return spine(k, x, z) || nearArrival(k, x, z);
    }

    // -- Les tunnels ------------------------------------------------------------------------------

    /** Le debut du tunnel qui part de la strate {@code k}, dans sa caverne. */
    int tunnelStart(int k) {
        return cz(k) + RZ - 6;
    }

    /** Le bout du tunnel, dans la caverne suivante. */
    int tunnelEnd(int k) {
        return cz(k + 1) - RZ + 6;
    }

    /** La ou la descente se pose, juste avant la caverne suivante. */
    private int landing(int k) {
        return cz(k + 1) - RZ - 1;
    }

    /** La position du mur de fin de la strate {@code k}. */
    int wallZ(int k) {
        return k == Stratum.AQUATIQUE.ordinal() ? tunnelStart(k) + RISE + CREST / 2 : tunnelStart(k) + 9;
    }

    /** Le sol du tunnel qui part de la strate {@code k}, a cette profondeur. */
    int tunnelFloor(int k, int z) {
        int start = tunnelStart(k);
        int a = floor(k, cx, start);
        int b = floor(k + 1, cx, tunnelEnd(k));
        int land = landing(k);
        int flat;
        int top;
        if (k == Stratum.AQUATIQUE.ordinal()) {
            // remonter au-dessus de l'eau, puis la crete : l'eau ne passe pas de l'autre cote
            top = waterLevel() + 1;
            if (z <= start + RISE) {
                return a + (int) Math.round((top - a) * Math.max(0, z - start) / (double) RISE);
            }
            flat = start + RISE + CREST;
        } else {
            top = a;
            flat = start + 10;
        }
        if (z <= flat) {
            return top;
        }
        if (z >= land) {
            return b;
        }
        return top + (int) Math.round((b - top) * (z - flat) / (double) (land - flat));
    }

    /** Vrai pour une case d'eau d'un tunnel : la plongee vers la strate aquatique, et sa remontee. */
    private boolean tunnelWater(int k, int z, int y) {
        if (y > waterLevel()) {
            return false;
        }
        return k == Stratum.TOXIQUE.ordinal()
                || k == Stratum.AQUATIQUE.ordinal() && z < tunnelStart(k) + RISE;
    }

    /** Le tunnel a cette profondeur, s'il existe : celui qui part de la strate {@code k}. */
    boolean inTunnel(int k, int z) {
        return k >= 0 && k < Stratum.COUNT - 1 && z >= tunnelStart(k) && z <= tunnelEnd(k);
    }

    /** Le mur de fin a cette position, ou -1. */
    int wallAt(BlockPos pos) {
        if (Math.abs(pos.getX() - cx) > 1) {
            return -1;
        }
        for (int k = 0; k < Stratum.COUNT - 1; k++) {
            if (pos.getZ() == wallZ(k)) {
                int f = tunnelFloor(k, pos.getZ());
                if (pos.getY() >= f && pos.getY() <= f + 3) {
                    return k;
                }
            }
        }
        return -1;
    }

    /** Ou l'on arrive dans une strate : sur l'allee, au nord de la caverne ; au sec pour l'aquatique. */
    BlockPos arrival(int k) {
        if (k == Stratum.AQUATIQUE.ordinal()) {
            int previous = k - 1;
            for (int z = tunnelEnd(previous); z >= tunnelStart(previous); z--) {
                int f = tunnelFloor(previous, z);
                if (f > waterLevel()) {
                    return new BlockPos(cx, f, z);
                }
            }
        }
        int z = arrivalZ(k);
        return new BlockPos(cx, floor(k, cx, z), z);
    }

    // -- Une colonne ------------------------------------------------------------------------------

    /**
     * Les blocs d'une colonne de la boite de la strate {@code k}, de {@link #minY} a {@link #maxY} :
     * ce que la colonne doit contenir, air compris. {@code walls} : les murs de fin encore fermes, un
     * bit par strate.
     */
    void column(int k, int x, int z, int walls, BlockState[] out) {
        BlockState air = Blocks.AIR.defaultBlockState();
        java.util.Arrays.fill(out, air);
        Stratum stratum = Stratum.of(k);
        int low = minY(k);
        double edge = outline(k, x, z);
        boolean pillar = pillar(k, x, z);
        if (edge <= 0.0d && !pillar) {
            RandomSource random = random(x, k, z);
            int f = floor(k, x, z);
            int c = ceiling(k, x, z);
            for (int y = f - 4; y <= f - 2; y++) {
                out[y - low] = stratum.rock(random);
            }
            BlockState ground = stratum.floor(random);
            out[f - 1 - low] = ground;
            for (int y = c; y <= c + 3; y++) {
                out[y - low] = stratum.rock(random);
            }
            if (random.nextInt(1000) < LIGHTS) {
                out[c - low] = stratum.light();
            }
            boolean flooded = k == Stratum.AQUATIQUE.ordinal();
            if (flooded) {
                for (int y = f; y < c && y <= waterLevel(); y++) {
                    out[y - low] = Blocks.WATER.defaultBlockState();
                }
            }
            if (lava(k, x, z)) {
                out[f - 1 - low] = Blocks.LAVA.defaultBlockState();
            } else {
                BlockState plant = stratum.plant(random);
                boolean wet = flooded && f <= waterLevel();
                if (plant != null && (wet ? plant.getFluidState().isSource() : ground.is(BlockTags.DIRT)
                        && plant.getFluidState().isEmpty())) {
                    out[f - low] = plant;
                }
            }
            BlockState hanging = stratum.hanging(random);
            if (hanging != null && c - 1 > f + 2 && out[c - low] != stratum.light()) {
                out[c - 1 - low] = hanging;
            }
        } else if (edge <= WALL_BAND || pillar
                || Math.abs(x - cx) <= SPINE && (inTunnel(k, z) || k > 0 && inTunnel(k - 1, z))) {
            // la roche autour de la caverne, et autour du tunnel jusqu'au bord de la boite
            RandomSource random = random(x, k, z);
            for (int index = 0; index < out.length; index++) {
                out[index] = stratum.rock(random);
            }
        } else {
            return;
        }
        if (Math.abs(x - cx) > 1 || edge <= 0.0d && !pillar) {
            return;
        }
        // le tunnel qui part d'ici, et celui qui arrive de la strate d'avant, dans la roche
        if (inTunnel(k, z)) {
            carve(k, z, walls, out, low, stratum);
        }
        if (k > 0 && inTunnel(k - 1, z)) {
            carve(k - 1, z, walls, out, low, stratum);
        }
    }

    /** Le tunnel {@code t} creuse dans une colonne, son sol, son eau, son mur. */
    private void carve(int t, int z, int walls, BlockState[] out, int low, Stratum stratum) {
        int f = tunnelFloor(t, z);
        RandomSource random = random(cx, t + 50, z);
        boolean wall = z == wallZ(t) && (walls & 1 << t) != 0;
        set(out, low, f - 1, stratum.floor(random));
        if (Math.floorMod(z, TUNNEL_LIGHTS) == 0 || z == wallZ(t) - 2) {
            int roof = f + 4;
            if (roof - low < out.length && out[roof - low] != Blocks.AIR.defaultBlockState()
                    && !out[roof - low].is(Blocks.WATER)) {
                out[roof - low] = stratum.light();
            }
        }
        for (int y = f; y <= f + 3; y++) {
            BlockState state;
            if (wall) {
                state = DoHyFallendor.WALL.get().defaultBlockState();
            } else if (tunnelWater(t, z, y)) {
                state = Blocks.WATER.defaultBlockState();
            } else {
                state = Blocks.AIR.defaultBlockState();
            }
            set(out, low, y, state);
        }
    }

    private static void set(BlockState[] out, int low, int y, BlockState state) {
        int index = y - low;
        if (index >= 0 && index < out.length) {
            out[index] = state;
        }
    }

    /** Le bas et le haut d'une colonne du tunnel {@code k}, entre deux boites. */
    int tubeLow(int k) {
        return minY(k + 1);
    }

    int tubeHigh(int k) {
        return maxY(k);
    }

    /**
     * Une colonne du tunnel {@code k} entre deux boites ({@code |x - cx| <= 3}) : une gaine de roche,
     * l'interieur creuse sur 3 de large et 4 de haut.
     */
    void tube(int k, int x, int z, int walls, BlockState[] out) {
        java.util.Arrays.fill(out, Blocks.AIR.defaultBlockState());
        int low = tubeLow(k);
        int f = tunnelFloor(k, z);
        Stratum stratum = Stratum.of(z < (tunnelStart(k) + tunnelEnd(k)) / 2 ? k : k + 1);
        RandomSource random = random(x, k + 100, z);
        for (int y = f - 2; y <= f + 5; y++) {
            set(out, low, y, stratum.rock(random));
        }
        if (Math.abs(x - cx) <= 1) {
            carve(k, z, walls, out, low, stratum);
        }
    }
}
