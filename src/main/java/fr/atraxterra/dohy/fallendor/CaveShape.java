package fr.atraxterra.dohy.fallendor;

import net.minecraft.core.BlockPos;
import java.util.Arrays;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * La forme d'une grotte de Fallendor, calculee et jamais stockee : la meme graine (l'emplacement du
 * joueur) redonne toujours la meme grotte, a la construction comme pour chercher ou faire repousser
 * une ressource. Cette classe ne dit que ce que contient chaque case (roche, sol, air, eau...) ;
 * {@link CaveBlocks} choisit les blocs et le decor.
 *
 * <p>Cinq cavernes l'une apres l'autre vers le sud (+z), chacune 20 blocs plus bas que la
 * precedente. Une caverne est une ellipse de 108 x 124 blocs au contour bosselle, coiffee d'un dome
 * (jusqu'a une trentaine de blocs sous la voute au centre). Le sol ondule mais se marche toujours :
 * jamais plus d'un bloc de marche d'une colonne a la voisine. On y trouve de grands piliers evases,
 * des stalagmites et des stalactites (des colonnes quand elles se rejoignent), parfois une arche
 * naturelle qui traverse la caverne, des niches basses au pied des parois et des lacs dans les creux
 * du sol (de lave dans la strate volcanique).
 *
 * <p>Une allee de 9 blocs reste toujours libre et seche, de l'arrivee au tunnel du fond : elle passe
 * en chaussee sur les lacs. Toute colonne ouverte qu'on ne peut pas atteindre a pied ou a la nage
 * depuis l'allee est rebouchee : pas de poche inaccessible, pas de trou dont on ne ressort pas, et
 * les ressources et les creatures n'apparaissent que la ou l'on va.
 *
 * <p>Les tunnels (5 de large, 5 de haut) relient les cavernes ; le mur de fin bouche chacun sur une
 * crete au sec. La strate aquatique est noyee jusqu'a 15 blocs au-dessus de son sol de reference
 * (de l'air ne reste que sous le haut du dome) : on y entre par un tunnel qui plonge, on en sort par
 * un tunnel qui remonte au-dessus de l'eau avant de redescendre ; l'eau ne passe jamais la crete. Un
 * lac ne deborde jamais : ses bords sont toujours au moins un bloc au-dessus de sa surface.
 */
final class CaveShape {

    // -- Les dimensions ---------------------------------------------------------------------------

    /** La largeur d'un emplacement, en x : une grotte par joueur, cote a cote. */
    static final int SLOT_WIDTH = 256;
    /** Les demi-axes d'une caverne. */
    static final int RX = 54;
    static final int RZ = 62;
    /** La marge de roche autour d'une caverne, dans sa boite. */
    static final int MARGIN = 8;
    /** D'une caverne a la suivante, en z. */
    static final int SPACING = 220;
    /** Le sol de reference de la premiere strate, et la descente d'une strate a l'autre. */
    static final int TOP = 120;
    static final int STEP = 20;
    /** La boite d'une caverne, sous et au-dessus de son sol de reference. */
    static final int BELOW = 18;
    static final int ABOVE = 58;
    /** La demi-largeur de l'allee toujours libre. */
    static final int SPINE = 4;
    /** Le tunnel : sa demi-largeur, sa hauteur, et la demi-largeur de sa gaine de roche. */
    static final int TUNNEL = 2;
    static final int TUNNEL_HEIGHT = 5;
    static final int SHEATH = 4;
    /** L'eau de la strate aquatique monte a 15 blocs au-dessus de son sol de reference. */
    static final int FLOOD = 15;
    /** Le rayon de l'arrivee, toujours libre et au sec ; et celui ou rien ne pousse ni ne s'allume. */
    static final int ARRIVAL = 9;
    static final int CLEAR = 3;
    /** Rien : pas d'arche, pas de liquide, pas de lac. */
    static final int NONE = Integer.MIN_VALUE;

    /** Les colonnes de roche autour d'une caverne, et les niches basses juste derriere son bord. */
    private static final double WALL_BAND = 0.25d;
    private static final double ALCOVE = 0.07d;
    /** La crete d'un tunnel, ou se trouve le mur de fin. */
    private static final int CREST = 7;
    /** Une lumiere au plafond des tunnels, tous les six blocs. */
    private static final int TUNNEL_LIGHTS = 6;
    /** Les lumieres, pour mille colonnes : dans le sol, au plafond bas, au haut des domes. */
    private static final int FLOOR_LIGHTS = 13;
    private static final int ROOF_LIGHTS = 40;
    private static final int DOME_LIGHTS = 10;
    /** Les grilles des formations : une case de 28 x 28 par grand pilier, de 8 x 8 par stalagmite. */
    private static final int PILLARS = 28;
    private static final int DRIPS = 8;
    /**
     * Par strate : les stalagmites, les stalactites et les colonnes (pour cent des cases de 8 x 8),
     * puis les grands piliers (pour cent des cases de 28 x 28).
     */
    private static final int[][] MIX = {{12, 22, 4, 45}, {24, 34, 7, 55}, {16, 26, 6, 55}, {16, 22, 5, 50},
            {18, 24, 7, 65}};

    /** Ce que {@link #column} dit d'une colonne. */
    static final int IS_OPEN = 1;
    static final int ON_PATH = 2;
    static final int IN_CLEAR = 4;
    static final int IN_LAKE = 8;
    /** Une colonne ou passe l'interieur d'un tunnel. */
    static final int IN_TUNNEL = 16;

    /** Les sortes de colonnes : rien (le vide autour), de la roche, une colonne creuse. */
    static final int EMPTY = 0;
    static final int SOLID = 1;
    static final int OPEN = 2;

    /** Ce que contient une case d'une colonne. */
    static final class Cell {
        static final byte AIR = 0;
        static final byte ROCK = 1;
        static final byte FLOOR = 2;
        /** La roche des formations : piliers, stalagmites, stalactites, arches. */
        static final byte FORM = 3;
        static final byte LAVA = 4;
        static final byte LIGHT = 5;
        static final byte WALL = 6;
        /** Une stalagmite effilee (pointe vers le haut), une stalactite effilee (pointe vers le bas). */
        static final byte SPIKE = 7;
        static final byte DRIP = 8;
        /** Sous l'eau. */
        static final byte WET = 0x10;
        static final byte WATER = AIR | WET;
        static final byte KIND = 0x0F;

        private Cell() {
        }
    }

    /** Une colonne de caverne, telle que la forme la decrit. */
    static final class Col {
        int type;
        /** La premiere case d'air au-dessus du sol naturel (le fond d'un lac, la chaussee de l'allee). */
        int ground;
        /** La premiere case d'air au-dessus de ce sur quoi l'on marche (le haut d'une stalagmite). */
        int floor;
        /** La premiere case de roche du dome. */
        int dome;
        /** La premiere case pleine au-dessus de l'espace libre (le bas d'une stalactite) : jamais au-dessus du dome. */
        int roof;
        /** Les cases de stalagmite effilee au-dessus du sol, de stalactite effilee sous le plafond. */
        int spike;
        int drip;
        /** La bande d'une arche qui passe au-dessus, ou {@link #NONE}. */
        int archLow;
        int archHigh;
        /** La plus haute case de liquide, ou {@link #NONE}. */
        int fluid;
        boolean lava;
        /** Un lac (pas l'eau de la strate aquatique) : ni ressource, ni creature. */
        boolean lake;
        /** L'allee ou l'arrivee : toujours libre et seche. */
        boolean path;
        /** Le coeur de l'arrivee : ni decor, ni lumiere. */
        boolean clear;
        boolean raised;
        boolean core;
        boolean alcove;
        boolean floorLight;
        boolean roofLight;
        /** Atteinte a pied ou a la nage depuis l'allee. */
        boolean reach;
    }

    /**
     * Une formation autour de son centre : pleine jusqu'a {@code core}, evasee en pied (jusqu'a
     * {@code base}, haute de {@code baseHeight}) et en tete (jusqu'a {@code top}). Une stalagmite n'a
     * qu'un pied, une stalactite qu'une tete, un pilier les trois.
     */
    private record Formation(int x, int z, double core, double base, int baseHeight, double top, int topHeight,
                             int spike, int drip, double rough) {
    }

    // -- Les grottes deja calculees ---------------------------------------------------------------

    private static final Map<Integer, CaveShape> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, CaveShape> eldest) {
            return size() > 32;
        }
    };

    /** La grotte de cet emplacement : ce qu'on y atteint ne se calcule qu'une fois. */
    static CaveShape of(int slot) {
        synchronized (CACHE) {
            return CACHE.computeIfAbsent(slot, CaveShape::new);
        }
    }

    final int slot;
    final int cx;
    private final long seed;
    private final Layer[] layers = new Layer[Stratum.COUNT];
    private final int[][] tunnels = new int[Stratum.COUNT - 1][];
    private final int[] lakes = new int[Stratum.COUNT];
    private final Col scratch = new Col();

    private CaveShape(int slot) {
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
        return base(Stratum.AQUATIQUE.ordinal()) + FLOOD;
    }

    /**
     * La plus haute case des lacs d'une strate, ou {@link #NONE} (la strate aquatique est toute noyee) :
     * le niveau sous lequel se trouvent les creux les plus bas de la caverne, environ 8 % de son sol
     * (5 % pour la lave), entre 9 et 3 blocs sous son sol de reference.
     */
    int lakeLevel(int k) {
        if (k == Stratum.AQUATIQUE.ordinal()) {
            return NONE;
        }
        int level = lakes[k];
        if (level == 0) {
            int[] counts = new int[64];
            int total = 0;
            for (int x = cx - RX; x <= cx + RX; x += 2) {
                for (int z = cz(k) - RZ; z <= cz(k) + RZ; z += 2) {
                    if (Math.abs(x - cx) > SPINE && outline(k, x, z) <= 0.0d) {
                        counts[Math.clamp(ground(k, x, z) - base(k) + 32, 0, 63)]++;
                        total++;
                    }
                }
            }
            // le niveau dont la part de sol noye est la plus proche de la part voulue
            int wanted = total * (k == Stratum.VOLCANIQUE.ordinal() ? 5 : 8) / 100;
            int sum = 0;
            int best = Integer.MAX_VALUE;
            level = base(k) - 9;
            for (int index = 0; index < counts.length; index++) {
                sum += counts[index];
                if (Math.abs(sum - wanted) < best) {
                    best = Math.abs(sum - wanted);
                    level = base(k) - 32 + index;
                }
            }
            level = Math.clamp(level, base(k) - 9, base(k) - 3);
            lakes[k] = level;
        }
        return level;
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
        return base(k) - BELOW;
    }

    int maxY(int k) {
        return base(k) + ABOVE;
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
        long h = mix(salt ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL);
        return ((h >>> 11) * 0x1.0p-53) * 2.0d - 1.0d;
    }

    private static long mix(long value) {
        long h = value;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return h;
    }

    private long hash(int k, int salt, int a, int b) {
        return mix(seed ^ (k + 7L) * 0x632BE59BD9B4E019L ^ salt * 0x85157AF5L ^ a * 0x9E3779B97F4A7C15L
                ^ b * 0xC2B2AE3D27D4EB4FL);
    }

    /** Un tirage propre a une case : le meme a chaque construction. */
    long cell(int x, int y, int z, int salt) {
        return mix(seed ^ x * 0x9E3779B97F4A7C15L ^ y * 0x632BE59BD9B4E019L ^ z * 0xC2B2AE3D27D4EB4FL
                ^ (salt + 1L) * 0x85157AF5L);
    }

    private static double unit(long h, int shift) {
        return (h >>> shift & 0xFFFF) / 65536.0d;
    }

    // -- Le sol, le dome, le contour --------------------------------------------------------------

    private double r2(int k, int x, int z) {
        double dx = (x - cx) / (double) RX;
        double dz = (z - cz(k)) / (double) RZ;
        return dx * dx + dz * dz;
    }

    /** Negatif ou nul dans le contour de la caverne ; le bruit le creuse en baies. */
    double outline(int k, int x, int z) {
        return r2(k, x, z) - 1.0d + 0.28d * Math.abs(noise(k, 1, x / 18.0d, z / 18.0d))
                + 0.06d * noise(k, 8, x / 6.0d, z / 6.0d);
    }

    /**
     * La premiere case d'air au-dessus du sol naturel : des collines et des creux de dix blocs, mais
     * deux bruits dont la pente reste sous 0,9 bloc par bloc, de sorte qu'arrondies, deux colonnes
     * voisines ne different jamais de plus d'un.
     */
    int ground(int k, int x, int z) {
        return (int) Math.round(base(k) + 8.0d * noise(k, 2, x / 52.0d, z / 52.0d)
                + 2.0d * noise(k, 6, x / 14.0d, z / 14.0d));
    }

    /** Le dome : haut au milieu, il retombe vers chaque bord, baies comprises. */
    private int dome(int k, int x, int z, double edge, int ground) {
        double depth = edge >= 0.0d ? 0.0d : Math.pow(Math.min(1.0d, -edge), 0.7d);
        return (int) Math.round(ground + 9.0d + 22.0d * depth + 6.5d * noise(k, 3, x / 18.0d, z / 18.0d)
                + 2.0d * noise(k, 7, x / 6.0d, z / 6.0d));
    }

    /** Le sol de l'allee au milieu de la caverne : au sec, en chaussee sur un lac. */
    int pathFloor(int k, int z) {
        int ground = ground(k, cx, z);
        int lake = lakeLevel(k);
        return lake == NONE ? ground : Math.max(ground, lake + 1);
    }

    // -- L'allee et l'arrivee ---------------------------------------------------------------------

    private int spineStart(int k) {
        return k == 0 ? arrivalZ(0) - ARRIVAL : cz(k) - RZ;
    }

    private int spineEnd(int k) {
        return k == Stratum.COUNT - 1 ? cz(k) + RZ - 14 : cz(k) + RZ;
    }

    /** L'allee du milieu : toujours libre et seche, du tunnel d'arrivee a celui du fond. */
    boolean spine(int k, int x, int z) {
        return Math.abs(x - cx) <= SPINE && z >= spineStart(k) && z <= spineEnd(k);
    }

    int arrivalZ(int k) {
        return cz(k) - RZ + 12;
    }

    boolean nearArrival(int k, int x, int z) {
        return nearArrival(k, x, z, ARRIVAL);
    }

    private boolean nearArrival(int k, int x, int z, double radius) {
        double dx = x - cx;
        double dz = z - arrivalZ(k);
        return dx * dx + dz * dz <= radius * radius;
    }

    private boolean path(int k, int x, int z) {
        return spine(k, x, z) || nearArrival(k, x, z);
    }

    // -- Les colonnes -----------------------------------------------------------------------------

    /** Ce que contient la colonne {@code (x, z)} de la strate {@code k}, et si on l'atteint. */
    Col probe(int k, int x, int z) {
        return probe(k, x, z, new Col());
    }

    private Col probe(int k, int x, int z, Col col) {
        Layer layer = layer(k);
        shape(layer, x, z, col);
        if (col.type == OPEN) {
            int index = layer.index(x, z);
            if (index >= 0) {
                if (layer.sealed.get(index)) {
                    col.type = SOLID;
                }
                col.reach = layer.reach.get(index);
            }
        }
        return col;
    }

    /** Une colonne creuse de la caverne. */
    boolean open(int k, int x, int z) {
        return probe(k, x, z).type == OPEN;
    }

    /** Une colonne creuse qu'on atteint a pied ou a la nage. */
    boolean reachable(int k, int x, int z) {
        Col col = probe(k, x, z);
        return col.type == OPEN && col.reach;
    }

    /** La premiere case d'air au-dessus de ce sur quoi l'on marche. */
    int floor(int k, int x, int z) {
        return probe(k, x, z).floor;
    }

    /** La premiere case pleine au-dessus de l'espace ou l'on marche (le dessous d'une arche compris). */
    int ceiling(int k, int x, int z) {
        Col col = probe(k, x, z);
        return col.archLow != NONE ? col.archLow : col.roof;
    }

    /** Un lac (d'eau ou de lave) : ni ressource, ni creature. */
    boolean pool(int k, int x, int z) {
        return probe(k, x, z).lake;
    }

    /** La forme de la colonne, sans savoir encore si on l'atteint. */
    private void shape(Layer layer, int x, int z, Col col) {
        int k = layer.k;
        col.type = EMPTY;
        col.spike = 0;
        col.drip = 0;
        col.archLow = NONE;
        col.archHigh = NONE;
        col.fluid = NONE;
        col.lava = false;
        col.lake = false;
        col.raised = false;
        col.core = false;
        col.alcove = false;
        col.floorLight = false;
        col.roofLight = false;
        col.reach = false;
        int dx = x - cx;
        double edge = outline(k, x, z);
        col.path = path(k, x, z);
        col.clear = col.path && nearArrival(k, x, z, CLEAR);
        int ground = ground(k, x, z);
        int lake = lakeLevel(k);
        int dry = lake == NONE ? ground : Math.max(ground, lake + 1);
        int dome = Math.max(dome(k, x, z, edge, ground), dry + 5);
        col.ground = col.path ? dry : ground;
        col.floor = col.ground;
        col.dome = dome;
        col.roof = dome;
        boolean tunnel = Math.abs(dx) <= SHEATH
                && (k < Stratum.COUNT - 1 && z >= tunnelStart(k) || k > 0 && z <= tunnelEnd(k - 1));
        boolean alcove = !tunnel && !col.path && edge > 0.0d && edge <= ALCOVE
                && noise(k, 15, x / 7.0d, z / 7.0d) > 0.05d;
        if (tunnel || edge > 0.0d && !col.path && !alcove) {
            col.type = tunnel || edge <= WALL_BAND || Math.abs(dx) <= SPINE + 3 ? SOLID : EMPTY;
            return;
        }
        col.type = OPEN;
        if (alcove) {
            col.alcove = true;
            int height = 4 + (int) Math.round(1.5d * (noise(k, 16, x / 5.0d, z / 5.0d) + 1.0d));
            col.roof = Math.min(dome, col.ground + height);
        } else if (!col.path) {
            formations(layer, x, z, col);
            if (col.core) {
                col.type = SOLID;
                return;
            }
        }
        if (col.roof - col.floor < 4) {
            // une stalagmite et une stalactite qui se rejoignent : une colonne
            col.type = SOLID;
            col.core = true;
            return;
        }
        col.spike = Math.max(0, Math.min(col.spike, col.roof - 2 - col.floor));
        col.drip = Math.max(0, Math.min(col.drip, col.roof - col.floor - 4));
        if (k == Stratum.AQUATIQUE.ordinal()) {
            if (col.floor <= waterLevel()) {
                col.fluid = Math.min(waterLevel(), col.roof - 1);
            }
        } else if (lake != NONE && !col.path && col.floor <= lake) {
            col.lake = true;
            col.lava = k == Stratum.VOLCANIQUE.ordinal();
            col.fluid = Math.min(lake, col.roof - 1);
        }
        if (layer.arch && !col.alcove) {
            arch(layer, x, z, col);
        }
        long roll = hash(k, 40, x, z);
        col.floorLight = !col.lake && !col.raised && !col.clear && Math.floorMod(roll, 1000L) < FLOOR_LIGHTS;
        if (!col.clear && (col.roof == col.dome || col.alcove)) {
            int chance = col.roof - col.floor <= 16 ? ROOF_LIGHTS : DOME_LIGHTS;
            col.roofLight = Math.floorMod(roll >>> 24, 1000L) < chance;
        }
    }

    /** Les piliers et les stalactites qui touchent la colonne. */
    private void formations(Layer layer, int x, int z, Col col) {
        int raise = 0;
        int drop = 0;
        int i0 = Math.floorDiv(x - cx, PILLARS);
        int j0 = Math.floorDiv(z - cz(layer.k), PILLARS);
        for (int i = i0 - 1; i <= i0 + 1; i++) {
            for (int j = j0 - 1; j <= j0 + 1; j++) {
                Formation formation = layer.pillar(i, j);
                if (formation == null) {
                    continue;
                }
                double d = distance(formation, x, z)
                        + formation.rough() * noise(layer.k, 12, x / 2.5d, z / 2.5d);
                if (d < formation.core()) {
                    col.core = true;
                    return;
                }
                raise = Math.max(raise, flare(formation.base(), formation.core(), formation.baseHeight(), d));
                drop = Math.max(drop, flare(formation.top(), formation.core(), formation.topHeight(), d));
            }
        }
        i0 = Math.floorDiv(x - cx, DRIPS);
        j0 = Math.floorDiv(z - cz(layer.k), DRIPS);
        for (int i = i0 - 1; i <= i0 + 1; i++) {
            for (int j = j0 - 1; j <= j0 + 1; j++) {
                Formation formation = layer.drip(i, j);
                if (formation == null) {
                    continue;
                }
                double d = distance(formation, x, z);
                if (d < formation.core()) {
                    col.core = true;
                    return;
                }
                raise = Math.max(raise, flare(formation.base(), formation.core(), formation.baseHeight(), d));
                drop = Math.max(drop, flare(formation.top(), formation.core(), formation.topHeight(), d));
                if (formation.x() == x && formation.z() == z) {
                    col.spike = Math.max(col.spike, formation.spike());
                    col.drip = Math.max(col.drip, formation.drip());
                }
            }
        }
        col.raised = raise > 0;
        col.floor = col.ground + raise;
        col.roof = col.dome - drop;
    }

    private static double distance(Formation formation, int x, int z) {
        double dx = x - formation.x();
        double dz = z - formation.z();
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** La hauteur d'un pied (ou d'une tete) de formation a cette distance du centre. */
    private static int flare(double radius, double core, int height, double d) {
        if (d >= radius || radius <= core) {
            return 0;
        }
        double t = (radius - d) / (radius - core);
        return (int) Math.round(height * Math.pow(t, 1.6d));
    }

    /** L'arche de la strate, si elle passe au-dessus de la colonne : haute au milieu, epaisse aux bords. */
    private void arch(Layer layer, int x, int z, Col col) {
        int k = layer.k;
        double ex = (x - cx) / (double) RX;
        double middle = layer.archZ + 4.0d * noise(k, 13, x / 22.0d, 0.5d);
        if (Math.abs(z - middle) > 1.5d + 2.0d * ex * ex) {
            return;
        }
        int low = (int) Math.round(base(k) + 13.0d + 9.0d * (1.0d - ex * ex) + noise(k, 14, x / 5.0d, z / 5.0d));
        int high = low + 2 + (int) Math.round(3.0d * ex * ex);
        int surface = col.floor + col.spike;
        if (col.fluid != NONE) {
            surface = Math.max(surface, col.fluid + 1);
        }
        if (low < surface + 7) {
            return;
        }
        if (high >= col.roof - 2) {
            // l'arche rejoint le plafond
            if (low < col.roof) {
                col.roof = low;
                col.drip = 0;
            }
            return;
        }
        col.archLow = low;
        col.archHigh = high;
    }

    // -- Ce qu'on atteint ---------------------------------------------------------------------------

    private Layer layer(int k) {
        Layer layer = layers[k];
        if (layer == null) {
            layer = new Layer(k);
            layers[k] = layer;
        }
        return layer;
    }

    /** Ce qui ne se calcule qu'une fois par strate : les formations, l'arche, et ce qu'on atteint. */
    private final class Layer {

        final int k;
        final int minX;
        final int minZ;
        final int width;
        final int depth;
        final boolean arch;
        final int archZ;
        final BitSet reach = new BitSet();
        final BitSet sealed = new BitSet();
        private final int pillarI;
        private final int pillarJ;
        private final int pillarW;
        private final int pillarD;
        private final Formation[] pillars;
        private final int dripI;
        private final int dripJ;
        private final int dripW;
        private final int dripD;
        private final Formation[] drips;

        Layer(int k) {
            this.k = k;
            this.minX = CaveShape.this.minX();
            this.minZ = CaveShape.this.minZ(k);
            this.width = maxX() - minX + 1;
            this.depth = maxZ(k) - minZ + 1;
            int[] mix = MIX[k];
            pillarI = Math.floorDiv(minX - cx, PILLARS) - 1;
            pillarJ = Math.floorDiv(minZ - cz(k), PILLARS) - 1;
            pillarW = Math.floorDiv(maxX() - cx, PILLARS) + 2 - pillarI;
            pillarD = Math.floorDiv(maxZ(k) - cz(k), PILLARS) + 2 - pillarJ;
            pillars = new Formation[pillarW * pillarD];
            for (int i = 0; i < pillarW; i++) {
                for (int j = 0; j < pillarD; j++) {
                    pillars[i * pillarD + j] = newPillar(k, pillarI + i, pillarJ + j, mix[3]);
                }
            }
            dripI = Math.floorDiv(minX - cx, DRIPS) - 1;
            dripJ = Math.floorDiv(minZ - cz(k), DRIPS) - 1;
            dripW = Math.floorDiv(maxX() - cx, DRIPS) + 2 - dripI;
            dripD = Math.floorDiv(maxZ(k) - cz(k), DRIPS) + 2 - dripJ;
            drips = new Formation[dripW * dripD];
            for (int i = 0; i < dripW; i++) {
                for (int j = 0; j < dripD; j++) {
                    drips[i * dripD + j] = newDrip(k, dripI + i, dripJ + j, mix);
                }
            }
            long roll = hash(k, 30, 0, 0);
            arch = k != Stratum.AQUATIQUE.ordinal() && Math.floorMod(roll, 100L) < 70;
            archZ = cz(k) - 18 + (int) Math.floorMod(roll >>> 16, 40L);
            survey();
        }

        int index(int x, int z) {
            int ix = x - minX;
            int iz = z - minZ;
            return ix < 0 || iz < 0 || ix >= width || iz >= depth ? -1 : ix * depth + iz;
        }

        Formation pillar(int i, int j) {
            int a = i - pillarI;
            int b = j - pillarJ;
            return a < 0 || b < 0 || a >= pillarW || b >= pillarD ? null : pillars[a * pillarD + b];
        }

        Formation drip(int i, int j) {
            int a = i - dripI;
            int b = j - dripJ;
            return a < 0 || b < 0 || a >= dripW || b >= dripD ? null : drips[a * dripD + b];
        }

        /**
         * Le parcours de la caverne depuis l'allee : on passe d'une colonne a la voisine en montant
         * d'un bloc au plus, la tete libre, ou en nageant dans l'eau (jamais dans la lave). Les
         * colonnes de sol naturel ou d'eau qu'on n'atteint pas sont rebouchees, et aussi tout creux
         * ou l'on pourrait tomber sans pouvoir en ressortir.
         */
        private void survey() {
            int size = width * depth;
            int[] low = new int[size];
            int[] high = new int[size];
            int[] top = new int[size];
            boolean[] open = new boolean[size];
            boolean[] closable = new boolean[size];
            boolean[] lava = new boolean[size];
            int[] queue = new int[size];
            int head = 0;
            int tail = 0;
            Col col = new Col();
            for (int ix = 0; ix < width; ix++) {
                for (int iz = 0; iz < depth; iz++) {
                    shape(this, minX + ix, minZ + iz, col);
                    if (col.type != OPEN) {
                        continue;
                    }
                    int index = ix * depth + iz;
                    int ceiling = col.roof - col.drip;
                    if (col.archLow != NONE) {
                        ceiling = Math.min(ceiling, col.archLow);
                    }
                    open[index] = true;
                    lava[index] = col.lava;
                    low[index] = col.floor + col.spike;
                    high[index] = col.fluid == NONE ? low[index] : Math.max(low[index], Math.min(col.fluid,
                            ceiling - 2));
                    top[index] = ceiling;
                    closable[index] = !col.path && !col.lava && !col.raised;
                    if (col.path) {
                        reach.set(index);
                        queue[tail++] = index;
                    }
                }
            }
            while (head < tail) {
                int index = queue[head++];
                int ix = index / depth;
                int iz = index % depth;
                for (int side = 0; side < 4; side++) {
                    int nx = ix + (side == 0 ? 1 : side == 1 ? -1 : 0);
                    int nz = iz + (side == 2 ? 1 : side == 3 ? -1 : 0);
                    if (nx < 0 || nz < 0 || nx >= width || nz >= depth) {
                        continue;
                    }
                    int next = nx * depth + nz;
                    if (!open[next] || lava[next] || reach.get(next)) {
                        continue;
                    }
                    int step = Math.max(low[index], low[next]);
                    if (step <= Math.min(high[index], high[next]) + 1 && step + 2 <= Math.min(top[index], top[next])) {
                        reach.set(next);
                        queue[tail++] = next;
                    }
                }
            }
            for (int index = 0; index < size; index++) {
                if (!open[index] || lava[index] || reach.get(index)) {
                    continue;
                }
                if (closable[index] || pit(index, low, top, open)) {
                    sealed.set(index);
                }
            }
        }

        /** Un creux qu'on n'atteint pas, mais ou l'on tomberait depuis une colonne voisine plus haute. */
        private boolean pit(int index, int[] low, int[] top, boolean[] open) {
            int ix = index / depth;
            int iz = index % depth;
            for (int side = 0; side < 4; side++) {
                int nx = ix + (side == 0 ? 1 : side == 1 ? -1 : 0);
                int nz = iz + (side == 2 ? 1 : side == 3 ? -1 : 0);
                if (nx < 0 || nz < 0 || nx >= width || nz >= depth) {
                    continue;
                }
                int next = nx * depth + nz;
                if (open[next] && reach.get(next) && low[index] < low[next] && low[next] + 2 <= top[index]
                        && low[next] + 2 <= top[next]) {
                    return true;
                }
            }
            return false;
        }
    }

    private Formation newPillar(int k, int i, int j, int chance) {
        long h = hash(k, 21, i, j);
        if (Math.floorMod(h & 0xFFFFL, 100L) >= chance) {
            return null;
        }
        int x = cx + i * PILLARS + 6 + (int) (h >>> 16 & 15);
        int z = cz(k) + j * PILLARS + 6 + (int) (h >>> 20 & 15);
        long g = mix(h + 0x9E3779B97F4A7C15L);
        double core = 2.5d + 2.5d * unit(g, 0);
        double base = core + 2.0d + 1.5d * unit(g, 16);
        double top = core + 2.5d + 2.0d * unit(g, 32);
        int baseHeight = 3 + (int) Math.floorMod(g >>> 48, 3L);
        int topHeight = 4 + (int) Math.floorMod(g >>> 52, 4L);
        if (Math.abs(x - cx) < SPINE + top + 3 || nearArrival(k, x, z, ARRIVAL + top + 2)
                || outline(k, x, z) > -0.12d) {
            return null;
        }
        return new Formation(x, z, core, base, baseHeight, top, topHeight, 0, 0, 0.6d);
    }

    private Formation newDrip(int k, int i, int j, int[] mix) {
        long h = hash(k, 22, i, j);
        int roll = (int) Math.floorMod(h & 0xFFFFL, 100L);
        int kind = roll < mix[0] ? 1 : roll < mix[0] + mix[1] ? 2 : roll < mix[0] + mix[1] + mix[2] ? 3 : 0;
        if (kind == 0) {
            return null;
        }
        int x = cx + i * DRIPS + 2 + (int) (h >>> 16 & 3);
        int z = cz(k) + j * DRIPS + 2 + (int) (h >>> 18 & 3);
        long g = mix(h + 0x9E3779B97F4A7C15L);
        double radius = 1.6d + 2.2d * unit(g, 0);
        int height = 4 + (int) Math.floorMod(g >>> 16, 12L);
        int tip = height >= 4 ? 1 + (int) Math.floorMod(g >>> 24, 3L) : 0;
        if (Math.abs(x - cx) < SPINE + radius + 2 || nearArrival(k, x, z, ARRIVAL + radius + 1)
                || outline(k, x, z) > -0.04d) {
            return null;
        }
        return switch (kind) {
            case 1 -> new Formation(x, z, 0.0d, radius, height, 0.0d, 0, tip, 0, 0.0d);
            case 2 -> new Formation(x, z, 0.0d, 0.0d, 0, radius, height, 0, tip, 0.0d);
            default -> {
                double wide = radius + 0.6d;
                yield new Formation(x, z, 0.45d * wide, wide, height / 2 + 1, wide, height / 2 + 1, 0, 0, 0.0d);
            }
        };
    }

    // -- Les tunnels ------------------------------------------------------------------------------

    /** La premiere case du tunnel qui part de la strate {@code k}, juste au bout de son allee. */
    int tunnelStart(int k) {
        return cz(k) + RZ + 1;
    }

    /** La derniere case du tunnel, juste avant l'allee de la caverne suivante. */
    int tunnelEnd(int k) {
        return cz(k + 1) - RZ - 1;
    }

    /** Le profil du tunnel {@code k} : son depart, son arrivee, sa crete, le debut et la fin de la crete. */
    private int[] tunnel(int k) {
        int[] profile = tunnels[k];
        if (profile == null) {
            int start = tunnelStart(k);
            int from = pathFloor(k, start - 1);
            int to = pathFloor(k + 1, tunnelEnd(k) + 1);
            boolean flooded = k == Stratum.TOXIQUE.ordinal() || k == Stratum.AQUATIQUE.ordinal();
            // au-dessus de l'eau de la strate aquatique : elle ne passe jamais la crete
            int crest = flooded ? Math.max(from, waterLevel() + 1) : from;
            int rise = crest - from;
            int crestStart = start + (rise == 0 ? 0 : (int) Math.ceil(rise / 0.8d));
            int crestEnd = crestStart + CREST - 1;
            if (k == Stratum.TOXIQUE.ordinal()) {
                // la crete se prolonge au sec, puis plonge vers la strate aquatique sur la fin seulement
                crestEnd = Math.max(crestEnd, tunnelEnd(k) - (int) Math.ceil(Math.abs(crest - to) / 0.9d));
            }
            profile = new int[] {from, to, crest, crestStart, crestEnd};
            tunnels[k] = profile;
        }
        return profile;
    }

    /** La position du mur de fin de la strate {@code k}, au milieu de la crete de son tunnel. */
    int wallZ(int k) {
        return tunnel(k)[3] + CREST / 2;
    }

    /**
     * Le sol du tunnel qui part de la strate {@code k}, a cette profondeur : la montee (au plus 0,8
     * bloc par bloc), la crete, puis la descente (au plus un bloc par bloc) jusqu'a l'allee suivante.
     */
    int tunnelFloor(int k, int z) {
        if (z < tunnelStart(k)) {
            return pathFloor(k, z);
        }
        if (z > tunnelEnd(k)) {
            return pathFloor(k + 1, z);
        }
        int[] profile = tunnel(k);
        int from = profile[0];
        int to = profile[1];
        int crest = profile[2];
        if (z < profile[3]) {
            int before = tunnelStart(k) - 1;
            return from + (int) Math.round((crest - from) * (z - before) / (double) (profile[3] - before));
        }
        if (z <= profile[4]) {
            return crest;
        }
        int after = tunnelEnd(k) + 1;
        return crest + (int) Math.round((to - crest) * (z - profile[4]) / (double) (after - profile[4]));
    }

    /** Vrai pour une case d'eau d'un tunnel : la plongee vers la strate aquatique, et sa remontee. */
    private boolean tunnelWater(int k, int z, int y) {
        if (y > waterLevel()) {
            return false;
        }
        if (k == Stratum.TOXIQUE.ordinal()) {
            return z > tunnel(k)[4];
        }
        return k == Stratum.AQUATIQUE.ordinal() && z < tunnel(k)[3];
    }

    /** Le tunnel a cette profondeur, s'il existe : celui qui part de la strate {@code k}. */
    boolean inTunnel(int k, int z) {
        return k >= 0 && k < Stratum.COUNT - 1 && z >= tunnelStart(k) && z <= tunnelEnd(k);
    }

    /** Le mur de fin a cette position, ou -1. */
    int wallAt(BlockPos pos) {
        if (Math.abs(pos.getX() - cx) > TUNNEL) {
            return -1;
        }
        for (int k = 0; k < Stratum.COUNT - 1; k++) {
            if (pos.getZ() == wallZ(k)) {
                int f = tunnelFloor(k, pos.getZ());
                if (pos.getY() >= f && pos.getY() < f + TUNNEL_HEIGHT) {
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
        return new BlockPos(cx, pathFloor(k, z), z);
    }

    // -- Une colonne, case par case ---------------------------------------------------------------

    /**
     * Ce que contient chaque case d'une colonne de la boite de la strate {@code k}, de {@link #minY}
     * a {@link #maxY} ({@link Cell}), air compris. {@code walls} : les murs de fin encore fermes, un bit
     * par strate. Rend ce qu'on sait de la colonne ({@link #IS_OPEN}, {@link #ON_PATH}...).
     */
    int column(int k, int x, int z, int walls, byte[] out) {
        int length = maxY(k) - minY(k) + 1;
        Arrays.fill(out, 0, length, Cell.AIR);
        int low = minY(k);
        Col col = probe(k, x, z, scratch);
        int flags = 0;
        if (col.type == SOLID) {
            fill(out, length, low, col.ground - 6, col.dome + 6, col.core ? Cell.FORM : Cell.ROCK);
        } else if (col.type == OPEN) {
            hollow(col, out, length, low);
            flags = IS_OPEN | (col.path ? ON_PATH : 0) | (col.clear ? IN_CLEAR : 0) | (col.lake ? IN_LAKE : 0);
        }
        if (Math.abs(x - cx) <= SHEATH) {
            // le tunnel qui part d'ici, et celui qui arrive de la strate d'avant, dans la roche
            if (k < Stratum.COUNT - 1 && z >= tunnelStart(k) && carve(k, x, z, walls, out, length, low)) {
                flags |= IN_TUNNEL;
            }
            if (k > 0 && z <= tunnelEnd(k - 1) && carve(k - 1, x, z, walls, out, length, low)) {
                flags |= IN_TUNNEL;
            }
        }
        return flags;
    }

    private void hollow(Col col, byte[] out, int length, int low) {
        int ground = col.ground;
        fill(out, length, low, ground - 6, ground - 2, Cell.ROCK);
        set(out, length, low, ground - 1, col.raised ? Cell.FORM : col.floorLight ? Cell.LIGHT : Cell.FLOOR);
        fill(out, length, low, ground, col.floor - 1, Cell.FORM);
        fill(out, length, low, col.roof, col.dome - 1, col.alcove ? Cell.ROCK : Cell.FORM);
        fill(out, length, low, col.dome, col.dome + 5, Cell.ROCK);
        if (col.roofLight) {
            set(out, length, low, col.roof, Cell.LIGHT);
        }
        if (col.archLow != NONE) {
            fill(out, length, low, col.archLow, col.archHigh, Cell.FORM);
        }
        if (col.fluid != NONE) {
            byte fluid = col.lava ? Cell.LAVA : Cell.WATER;
            for (int y = col.floor; y <= col.fluid; y++) {
                if (get(out, length, low, y) == Cell.AIR) {
                    set(out, length, low, y, fluid);
                }
            }
        }
        for (int step = 0; step < col.spike; step++) {
            tip(out, length, low, col.floor + step, Cell.SPIKE);
        }
        for (int step = 1; step <= col.drip; step++) {
            tip(out, length, low, col.roof - step, Cell.DRIP);
        }
    }

    /** Une pointe effilee, dans l'air ou dans l'eau (jamais dans la lave). */
    private static void tip(byte[] out, int length, int low, int y, byte kind) {
        byte here = get(out, length, low, y);
        if (here == Cell.AIR || here == Cell.WATER) {
            set(out, length, low, y, (byte) (kind | here & Cell.WET));
        }
    }

    /**
     * Le tunnel {@code t} creuse dans une colonne : sa gaine, son sol, son eau, son mur, ses lumieres.
     * Vrai si la colonne est dans l'interieur du tunnel, pas seulement dans sa gaine.
     */
    private boolean carve(int t, int x, int z, int walls, byte[] out, int length, int low) {
        int f = tunnelFloor(t, z);
        fill(out, length, low, f - 3, f + TUNNEL_HEIGHT + 2, Cell.ROCK);
        if (Math.abs(x - cx) > TUNNEL) {
            return false;
        }
        set(out, length, low, f - 1, Cell.FLOOR);
        boolean wall = z == wallZ(t) && (walls & 1 << t) != 0;
        for (int y = f; y < f + TUNNEL_HEIGHT; y++) {
            set(out, length, low, y, wall ? Cell.WALL : tunnelWater(t, z, y) ? Cell.WATER : Cell.AIR);
        }
        if (x == cx && (Math.floorMod(z, TUNNEL_LIGHTS) == 0 || z == wallZ(t) - 2)) {
            set(out, length, low, f + TUNNEL_HEIGHT, Cell.LIGHT);
        }
        return true;
    }

    /** Le bas et le haut d'une colonne du tunnel {@code k}, entre deux boites. */
    int tubeLow(int k) {
        return minY(k + 1);
    }

    int tubeHigh(int k) {
        return maxY(k);
    }

    /**
     * Une colonne du tunnel {@code k} entre deux boites ({@code |x - cx| <= SHEATH}) : une gaine de
     * roche, l'interieur creuse sur 5 de large et 5 de haut.
     */
    int tube(int k, int x, int z, int walls, byte[] out) {
        int length = tubeHigh(k) - tubeLow(k) + 1;
        Arrays.fill(out, 0, length, Cell.AIR);
        return carve(k, x, z, walls, out, length, tubeLow(k)) ? IN_TUNNEL : 0;
    }

    private static void fill(byte[] out, int length, int low, int from, int to, byte kind) {
        int start = Math.max(0, from - low);
        int end = Math.min(length - 1, to - low);
        for (int index = start; index <= end; index++) {
            out[index] = kind;
        }
    }

    private static void set(byte[] out, int length, int low, int y, byte kind) {
        int index = y - low;
        if (index >= 0 && index < length) {
            out[index] = kind;
        }
    }

    private static byte get(byte[] out, int length, int low, int y) {
        int index = y - low;
        return index >= 0 && index < length ? out[index] : Cell.ROCK;
    }
}
