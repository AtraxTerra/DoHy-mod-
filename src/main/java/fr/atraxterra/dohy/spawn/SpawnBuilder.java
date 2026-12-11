package fr.atraxterra.dohy.spawn;

import fr.atraxterra.dohy.palamod.box.BoxBlock;
import fr.atraxterra.dohy.palamod.box.BoxKind;
import fr.atraxterra.dohy.palamod.box.PalaBoxes;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.ArrayList;
import java.util.List;

/**
 * Le dessin du spawn.
 *
 * <p>Le lieu : un massif rocheux flottant au-dessus des nuages, entoure de
 * pitons. Sur le massif, un parvis de beton et un seul batiment, brutaliste :
 * trois gradins aux bouts arrondis, en retrait l'un sur l'autre, cernes de
 * bandeaux et de terrasses plantees ; au-dessus, une masse haute rayee
 * d'ailettes ; a l'est, un anneau en porte-a-faux sur pilotis ; a l'ouest, un
 * pylone relie aux gradins par trois passerelles superposees. Un pont part du
 * parvis vers une plateforme ronde posee sur son propre piton : c'est la qu'on
 * arrive.
 *
 * <p>Dedans : une nef basse en travers, puis l'atrium — un puits de beton de
 * quarante-six blocs sous une verriere — ou les six box attendent dans leurs
 * niches. De part et d'autre, deux travees de guichets ; deux etages de
 * galeries regardent l'atrium et ouvrent sur les terrasses.
 *
 * <p>Tout est calcule, rien n'est lu : la roche vient de quelques sinus, le
 * beton de boites et de distances. Le resultat est une liste de blocs, que
 * {@link SpawnApi} pose par tranches pour ne pas figer le jeu. Les blocs sont
 * nommes par leur identifiant : un bloc absent de cette version du jeu
 * devient de la pierre au lieu d'empecher le mod de se charger.
 */
final class SpawnBuilder {

    /** A augmenter des que le dessin change : un spawn d'une autre version est reconstruit. */
    static final int VERSION = 14;

    /** Le niveau du sol du parvis : on marche a {@code FLOOR + 1}. */
    static final int FLOOR = 200;
    /** Le centre de la plateforme d'arrivee. */
    static final int PAD_Z = 78;
    /** Le centre de l'autel des offrandes, sur le parvis, a gauche de l'allee en arrivant. */
    static final int ALTAR_X = -22;
    static final int ALTAR_Z = 22;
    /** Le pied du Grand cristal d'arcanium (Yggdrasil), en face de l'autel, de l'autre cote de l'allee. */
    static final int CRYSTAL_X = 22;
    static final int CRYSTAL_Z = 22;
    /**
     * Le bloc de la Fonderie ancestrale (PalaFoundry), sur le parvis ouest, entre l'autel et le
     * jardin du batiment : le seul disque de cinq blocs et demi de rayon libre de ce cote.
     */
    static final int FOUNDRY_X = -35;
    static final int FOUNDRY_Z = 16;
    /** En dessous, un joueur est tombe : il est remis sur la plateforme. */
    static final int VOID_Y = 140;
    /**
     * Le volume ou le spawn a pu batir, toutes versions confondues (l'ancien dessin et le
     * village, sa carte du monde comprise) : il est vide avant une reconstruction.
     */
    static final int CLEAR_X = 152;
    static final int CLEAR_Z_MIN = -152;
    static final int CLEAR_Z_MAX = 232;
    static final int CLEAR_Y_MIN = 106;
    static final int CLEAR_Y_MAX = 300;

    /**
     * Les deux tableaux de l'atrium : {@link SpawnBoards} en reecrit le texte.
     * Ils flottent a trois blocs du mur : un texte tourne vers le joueur, pose
     * contre une paroi, s'y enfonce des qu'on le regarde de biais.
     */
    static final BlockPos BOARD_CONTEST = new BlockPos(-6, FLOOR + 9, -19);
    static final BlockPos BOARD_PROFILE = new BlockPos(6, FLOOR + 9, -19);
    /** L'ascenseur des grottes, dans la nef, a cote du contremaitre : le milieu de sa cage, ou l'on marche. */
    static final BlockPos ELEVATOR = new BlockPos(5, FLOOR + 1, -4);
    static final float BOARD_SCALE = 0.9f;

    /** Une etiquette a poser : ou, quoi, de quelle couleur, a quelle taille. */
    record Label(BlockPos pos, String text, int color, float scale) {
    }

    /**
     * Un PNJ a poster : le bloc de ses pieds, son guichet, la direction ou il regarde
     * (degres du jeu : 0 au sud, 90 a l'ouest, 180 au nord, -90 a l'est).
     */
    record Npc(BlockPos pos, SpawnNpc.Role role, float facing) {
    }

    /** Le plan : les blocs dans l'ordre ou ils ont ete dessines, les etiquettes et les PNJ. */
    record Plan(Long2ObjectLinkedOpenHashMap<BlockState> blocks, List<Label> labels, List<Npc> npcs) {
    }

    private final Long2ObjectLinkedOpenHashMap<BlockState> blocks = new Long2ObjectLinkedOpenHashMap<>();
    private final List<Label> labels = new ArrayList<>();
    private final List<Npc> npcs = new ArrayList<>();

    // -- La palette --------------------------------------------------------------------

    /** Beton, acier, lampes : le village en fait de la pierre, du bois, des lanternes ({@link #medieval}). */
    private BlockState concrete = block("light_gray_concrete");
    private BlockState darkConcrete = block("gray_concrete");
    private BlockState black = block("black_concrete");
    private BlockState yellow = block("yellow_concrete");
    private final BlockState white = block("white_concrete");
    private final BlockState red = block("red_concrete");
    private BlockState steel = block("polished_deepslate");
    private final BlockState iron = block("iron_block");
    private final BlockState bars = block("iron_bars");
    private BlockState post = block("polished_deepslate_wall");
    private final BlockState pipe = block("waxed_exposed_copper");
    private BlockState lamp = with(block("waxed_copper_bulb"), "lit", "true");
    private final BlockState flood = block("sea_lantern");
    private final BlockState stone = block("stone");
    private final BlockState andesite = block("andesite");
    private final BlockState tuff = block("tuff");
    private final BlockState cobble = block("cobblestone");
    private final BlockState grass = block("grass_block");
    private final BlockState moss = block("moss_block");
    /** La pierre du batiment : le mur, ses bandeaux, ses rives, ses sols. */
    private final BlockState wall = block("stone");
    private final BlockState rib = block("stone_bricks");
    private final BlockState edge = block("smooth_stone");
    private final BlockState paving = block("polished_andesite");
    private final BlockState window = block("gray_stained_glass");
    private final BlockState skylight = block("glass");
    private final BlockState half = block("smooth_stone_slab");
    private final BlockState corbel = with(block("stone_brick_slab"), "type", "top");
    /** L'interieur : des murs carreles, un sol de brique dans l'atrium, du bois pour les mains courantes. */
    private final BlockState tile = block("polished_andesite");
    private final BlockState brick = block("bricks");
    private final BlockState rail = block("spruce_slab");
    private final BlockState pot = block("chiseled_stone_bricks");
    private final BlockState blossom = with(block("flowering_azalea_leaves"), "persistent", "true");
    private final BlockState lowWall = block("stone_brick_wall");
    private final BlockState dirt = block("dirt");
    private final BlockState coarse = block("coarse_dirt");
    private final BlockState podzol = block("podzol");
    private final BlockState full = with(block("smooth_stone_slab"), "type", "double");
    private final BlockState bush = with(block("oak_leaves"), "persistent", "true");
    private final BlockState shrub = with(block("azalea_leaves"), "persistent", "true");
    private final BlockState needles = with(block("spruce_leaves"), "persistent", "true");
    private final BlockState trunk = block("spruce_log");
    private final BlockState chain = block("iron_chain", "chain");
    private final BlockState lantern = with(block("lantern"), "hanging", "true");
    private final BlockState ladder = with(block("ladder"), "facing", "east");

    /** Le premier de ces blocs que le jeu connait ; de la pierre si aucun. */
    private static BlockState block(String... names) {
        for (String name : names) {
            var found = BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(name));
            if (found.isPresent()) {
                return found.get().defaultBlockState();
            }
        }
        return Blocks.STONE.defaultBlockState();
    }

    /** Regle une propriete par son nom ; sans effet si le bloc ne l'a pas. */
    private static BlockState with(BlockState state, String name, String value) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(name);
        return property == null ? state : set(state, property, value);
    }

    private static <T extends Comparable<T>> BlockState set(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(parsed -> state.setValue(property, parsed)).orElse(state);
    }

    // -- Les gestes ------------------------------------------------------------------------

    /**
     * Le decalage de ce qui se dessine : un service de l'ancien dessin (l'autel, le cristal, la
     * fonderie, la planque du receleur) se repose tel quel ailleurs, sur la place du village.
     */
    private int ox;
    private int oy;
    private int oz;
    /**
     * Le village : le terrain est deja la, recopie de la carte. Creuser y pose de l'air au lieu
     * d'effacer du plan, et le sol se lit dans le monde.
     */
    private boolean solidCarve;
    private ServerLevel world;

    private void at(int x, int y, int z) {
        ox = x;
        oy = y;
        oz = z;
    }

    private void put(int x, int y, int z, BlockState state) {
        blocks.put(BlockPos.asLong(x + ox, y + oy, z + oz), state);
    }

    private boolean has(int x, int y, int z) {
        BlockState state = blocks.get(BlockPos.asLong(x + ox, y + oy, z + oz));
        return state != null && !state.isAir();
    }

    /** Une etiquette du dessin, decalee comme le reste. */
    private void label(BlockPos pos, String text, int color, float scale) {
        labels.add(new Label(pos.offset(ox, oy, oz), text, color, scale));
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    put(x, y, z, state);
                }
            }
        }
    }

    /** Creuse : ce qui etait dessine la redevient du vide (au village, ce qui est dans le monde aussi). */
    private void carve(int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    if (solidCarve) {
                        put(x, y, z, Blocks.AIR.defaultBlockState());
                    } else {
                        blocks.remove(BlockPos.asLong(x + ox, y + oy, z + oz));
                    }
                }
            }
        }
    }

    /** Un cylindre vertical, plein ou creux (paroi d'un bloc). */
    private void cylinder(int cx, int cz, int y1, int y2, double radius, boolean hollow, BlockState state) {
        int reach = (int) Math.ceil(radius);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > radius + 0.3d || (hollow && distance < radius - 0.9d)) {
                    continue;
                }
                for (int y = y1; y <= y2; y++) {
                    put(cx + dx, y, cz + dz, state);
                }
            }
        }
    }

    private static int hash(int x, int y, int z) {
        int h = x * 73428767 ^ y * 912931 ^ z * 42317861;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        return (h ^ (h >>> 15)) & 0x7fffffff;
    }

    private BlockState rock(int x, int y, int z, boolean top) {
        int roll = hash(x, y, z) % 100;
        if (top) {
            return roll < 55 ? grass : roll < 75 ? moss : stone;
        }
        return roll < 55 ? stone : roll < 75 ? andesite : roll < 90 ? tuff : cobble;
    }

    /**
     * Un piton : une pointe en bas, un ventre au tiers, un sommet plat. Seule
     * l'ecorce est posee — l'interieur ne se voit pas, et le creuser divise par
     * quatre les blocs a poser.
     */
    private void spire(int cx, int cz, int bottom, int top, double belly, double crown, int seed) {
        int height = top - bottom;
        int reach = (int) Math.ceil(Math.max(belly, crown)) + 4;
        for (int y = bottom; y <= top; y++) {
            double t = (y - bottom) / (double) height;
            double radius = t < 0.4d ? belly * Math.sqrt(t / 0.4d) : belly + (crown - belly) * ((t - 0.4d) / 0.6d);
            boolean cap = y > top - 3;
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    double distance = Math.sqrt(dx * dx + dz * dz);
                    double angle = Math.atan2(dz, dx);
                    double edge = radius + 1.6d * Math.sin(3 * angle + y * 0.09d + seed)
                            + 1.1d * Math.sin(5 * angle - y * 0.06d + seed * 2)
                            + 0.9d * Math.sin(7 * angle + y * 0.21d + seed * 3);
                    if (cap) {
                        // le sommet reste a peu pres rond : c'est une assise
                        edge = radius + 0.8d * Math.sin(3 * angle + seed);
                    }
                    if (distance <= edge && (cap || distance >= edge - 2.6d)) {
                        put(cx + dx, y, cz + dz, rock(cx + dx, y, cz + dz, y == top));
                    }
                }
            }
        }
    }

    /** Un epicea : un tronc, des etages d'aiguilles qui s'elargissent vers le bas. */
    private void spruce(int x, int y, int z, int height) {
        for (int level = 1; level <= height - 2; level++) {
            int radius = 1 + (level - 1) % 2 + (level - 1) / 4;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dz * dz <= radius * radius + 1 && !has(x + dx, y + height - level, z + dz)) {
                        put(x + dx, y + height - level, z + dz, needles);
                    }
                }
            }
        }
        fill(x, y, z, x, y + height - 1, z, trunk);
        put(x, y + height, z, needles);
    }

    // -- Le plan ---------------------------------------------------------------------------

    // -- La carte du monde ------------------------------------------------------------------

    /** La dalle de la carte commence ici, au bout de la passerelle qui part de la plateforme. */
    static final int MAP_Z = 98;
    /** Le puits de saut : un carre de cinq blocs, quelque part dans l'ocean de la carte. */
    static final int PIT_HALF = 2;

    /** Les teintes des pays sur la carte du monde, par numero de teinte (la 0 ne sert pas : la mer a les siennes). */
    private static final String[] MAP_TINTS = {"blue_concrete", "lime_concrete", "yellow_concrete",
            "orange_terracotta", "pink_concrete", "white_concrete", "light_gray_concrete", "green_concrete"};

    /** Le bloc d'un pays de cette teinte sur la carte du monde. */
    static BlockState mapTint(int tint) {
        return block(MAP_TINTS[Math.max(0, Math.min(tint, MAP_TINTS.length - 1))]);
    }

    /**
     * Ou sont les choses du spawn : l'ancien dessin ou le village. Le point d'arrivee (les pieds,
     * le regard), les deux tableaux, et la dalle de la carte du monde (son axe en x, sa premiere
     * ligne en z, son niveau).
     */
    record Layout(double x, double y, double z, float yaw, BlockPos boardContest, BlockPos boardProfile,
                  int mapX, int mapZ, int mapFloor, BlockPos elevator) {
    }

    /** L'ancien dessin : la plateforme ronde, l'atrium, la carte derriere la plateforme. */
    static final Layout BRUTALIST = new Layout(0.5d, FLOOR + 1.0d, PAD_Z + 0.5d, 180.0f, BOARD_CONTEST,
            BOARD_PROFILE, 0, MAP_Z, FLOOR, ELEVATOR);

    /** Ou tombe la carte dans le spawn, et ou s'ouvre son puits. */
    record MapSite(int width, int height, int pitX, int pitZ, int centerX, int startZ, int floor) {
        /** Le x du pixel le plus a l'ouest : la carte est centree, l'ouest a la gauche de qui arrive. */
        int west() {
            return centerX + (width - 1) / 2;
        }

        /** Le z du pixel le plus au nord : le nord est au fond. */
        int north() {
            return startZ + height - 1;
        }

        /** Le bloc d'un pixel de la carte. */
        BlockPos pixel(int column, int row) {
            return new BlockPos(west() - column, floor, north() - row);
        }

        /** La colonne de la carte sous ce x, ou -1. */
        int column(int x) {
            int column = west() - x;
            return column >= 0 && column < width ? column : -1;
        }

        /** La ligne de la carte sous ce z, ou -1. */
        int row(int z) {
            int row = north() - z;
            return row >= 0 && row < height ? row : -1;
        }

        boolean inPit(double x, double z) {
            return Math.abs(Math.floor(x) - pitX) <= PIT_HALF && Math.abs(Math.floor(z) - pitZ) <= PIT_HALF;
        }
    }

    /**
     * Ou poser la carte et son puits pour ce dessin, ou {@code null} sans dessin.
     * Le puits s'ouvre dans la plus grande etendue de mer proche du centre : on
     * ne perce pas un continent.
     */
    static MapSite site(int[][] mosaic, Layout layout) {
        if (mosaic == null || mosaic.length == 0 || mosaic[0].length == 0) {
            return null;
        }
        int height = mosaic.length;
        int width = mosaic[0].length;
        int bestRow = height / 2;
        int bestColumn = width / 2;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int row = 4; row < height - 4; row++) {
            for (int column = 4; column < width - 4; column++) {
                int sea = 0;
                for (int dz = -4; dz <= 4; dz++) {
                    for (int dx = -4; dx <= 4; dx++) {
                        if (mosaic[row + dz][column + dx] == 0) {
                            sea++;
                        }
                    }
                }
                if (sea < 81) {
                    continue;
                }
                // au plus pres du tiers gauche de la carte, a mi-hauteur : l'Atlantique d'une carte du monde
                double score = -Math.hypot(column - width * 0.38d, (row - height * 0.42d) * 1.5d);
                if (score > bestScore) {
                    bestScore = score;
                    bestRow = row;
                    bestColumn = column;
                }
            }
        }
        MapSite site = new MapSite(width, height, 0, 0, layout.mapX(), layout.mapZ(), layout.mapFloor());
        return new MapSite(width, height, site.west() - bestColumn, site.north() - bestRow, layout.mapX(),
                layout.mapZ(), layout.mapFloor());
    }

    /**
     * La carte du monde : une dalle posee derriere le point d'arrivee,
     * un pixel par bloc, chaque pays d'une des sept teintes d'une carte
     * politique, la mer en bleu. On y entre par le sud, le nord au fond : elle
     * se lit a l'endroit en arrivant. Un puits y est ouvert dans l'ocean.
     *
     * @param approach l'ancien dessin : la place faite dans les pitons, et la passerelle depuis
     *                 la plateforme (au village, le ponton du sud y mene)
     */
    private void worldMap(MapSite site, int[][] mosaic, boolean approach) {
        if (site == null) {
            return;
        }
        BlockState[] tints = new BlockState[MAP_TINTS.length];
        for (int tint = 0; tint < tints.length; tint++) {
            tints[tint] = mapTint(tint);
        }
        BlockState sea = block("blue_concrete");
        BlockState shallows = block("light_blue_concrete");
        BlockState seaLight = block("blue_stained_glass");
        int west = site.west();
        int east = west - site.width() + 1;
        int south = site.startZ();
        int north = site.north();
        int floor = site.floor();
        int mid = site.centerX();
        if (approach) {
            // la place d'abord : aucun piton ne traverse la dalle ni ne la surplombe
            carve(east - 3, floor - 1, PAD_Z + 15, west + 3, CLEAR_Y_MAX, north + 3);
            // la passerelle, de la plateforme a la dalle
            for (int z = PAD_Z + 12; z < south - 2; z++) {
                for (int x = -3; x <= 3; x++) {
                    put(mid + x, floor, z, Math.abs(x) == 3 ? steel
                            : x == 0 && Math.floorMod(z, 4) < 2 ? yellow : concrete);
                    put(mid + x, floor - 1, z, Math.abs(x) == 3 ? steel : darkConcrete);
                }
                put(mid + 3, floor + 1, z, darkConcrete);
                put(mid - 3, floor + 1, z, darkConcrete);
            }
            carve(mid - 2, floor + 1, PAD_Z + 12, mid + 2, floor + 2, PAD_Z + 14);
        }
        // la dalle : un cadre d'acier, un marchepied tout autour, la carte au milieu
        for (int x = east - 3; x <= west + 3; x++) {
            for (int z = south - 3; z <= north + 3; z++) {
                boolean frame = x < east - 1 || x > west + 1 || z < south - 1 || z > north + 1;
                boolean rim = x == east - 3 || x == west + 3 || z == south - 3 || z == north + 3;
                put(x, floor - 1, z, rim || Math.floorMod(x + z, 8) == 0 ? steel : darkConcrete);
                put(x, floor, z, rim ? steel : frame ? concrete : darkConcrete);
                if (rim && !(z == south - 3 && Math.abs(x - mid) <= 2)) {
                    put(x, floor + 1, z, darkConcrete);
                    if (Math.floorMod(x + z, 6) == 0) {
                        put(x, floor + 2, z, lamp);
                    }
                }
            }
        }
        for (int row = 0; row < site.height(); row++) {
            for (int column = 0; column < site.width(); column++) {
                int x = west - column;
                int z = north - row;
                int tint = mosaic[row][column];
                if (tint > 0) {
                    put(x, floor, z, tints[Math.min(tint, tints.length - 1)]);
                    continue;
                }
                boolean coast = false;
                for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int r = row + side[1];
                    int c = column + side[0];
                    coast |= r >= 0 && c >= 0 && r < site.height() && c < site.width() && mosaic[r][c] > 0;
                }
                // la mer : plus claire le long des cotes, eclairee par en dessous de loin en loin
                if (!coast && Math.floorMod(x, 7) == 3 && Math.floorMod(z, 7) == 3) {
                    put(x, floor, z, seaLight);
                    put(x, floor - 1, z, flood);
                } else {
                    put(x, floor, z, coast ? shallows : sea);
                }
            }
        }
        // le puits : un trou de cinq blocs, cercle de jaune, par ou l'on saute
        int pitX = site.pitX();
        int pitZ = site.pitZ();
        for (int x = pitX - PIT_HALF - 1; x <= pitX + PIT_HALF + 1; x++) {
            for (int z = pitZ - PIT_HALF - 1; z <= pitZ + PIT_HALF + 1; z++) {
                boolean hole = Math.abs(x - pitX) <= PIT_HALF && Math.abs(z - pitZ) <= PIT_HALF;
                if (hole) {
                    carve(x, floor - 1, z, x, floor, z);
                } else {
                    put(x, floor, z, Math.floorMod(x + z, 2) == 0 ? yellow : black);
                    put(x, floor - 1, z, steel);
                }
            }
        }
        for (int corner = 0; corner < 4; corner++) {
            int x = pitX + (corner % 2 == 0 ? -1 : 1) * (PIT_HALF + 1);
            int z = pitZ + (corner < 2 ? -1 : 1) * (PIT_HALF + 1);
            lampPost(x, floor + 1, z, 2);
        }
        label(new BlockPos(pitX, floor + 5, pitZ), "SAUT", 0xFAC400, 3.0f);
        label(new BlockPos(pitX, floor + 3, pitZ), "Saute : tu seras parachute au hasard sur la Terre",
                0xFFFFFF, 1.0f);
        label(new BlockPos(mid, floor + 4, south - 4), "LA TERRE", 0xFFFFFF, 2.5f);
        label(new BlockPos(mid, floor + 2, south - 4), "Marche sur la carte : elle te dit le pays",
                0xFAC400, 1.0f);
    }

    /**
     * @param mosaic la carte du monde a dessiner derriere la plateforme, une teinte par pixel
     *               (0 : la mer), le nord en premiere ligne ; {@code null} : pas de carte
     */
    static Plan plan(int[][] mosaic) {
        SpawnBuilder builder = new SpawnBuilder();
        builder.rocks();
        builder.forecourt();
        builder.bridge();
        builder.blackMarket();
        builder.altar();
        builder.crystal();
        builder.foundry();
        builder.pad();
        builder.tiers();
        builder.core();
        builder.garden();
        builder.boxes();
        builder.nave();
        builder.services();
        builder.decor();
        builder.doors();
        builder.porch();
        builder.base();
        builder.greenery();
        builder.ring();
        builder.pylon();
        builder.industry();
        builder.worldMap(site(mosaic, BRUTALIST), mosaic, true);
        builder.elevator(ELEVATOR);
        builder.checkNpcs();
        return new Plan(builder.blocks, builder.labels, builder.npcs);
    }

    /**
     * Un PNJ poste dans un mur, sous un plafond trop bas ou au-dessus du vide, ou une enseigne
     * qui ecraserait un bloc du dessin : rien ne casse, mais le lieu aurait l'air faux. Le
     * journal le dit a chaque construction (les captures de la CI le lisent).
     */
    private void checkNpcs() {
        for (Npc npc : npcs) {
            BlockPos pos = npc.pos();
            if (has(pos.getX(), pos.getY(), pos.getZ()) || has(pos.getX(), pos.getY() + 1, pos.getZ())) {
                fr.atraxterra.dohy.DoHy.LOGGER.warn("Spawn : le PNJ {} en {} est dans un bloc", npc.role().id(), pos);
            }
            if (!has(pos.getX(), pos.getY() - 1, pos.getZ())) {
                fr.atraxterra.dohy.DoHy.LOGGER.warn("Spawn : le PNJ {} en {} n'a pas de sol", npc.role().id(), pos);
            }
            for (Label label : labels) {
                if (label.pos().equals(pos) || label.pos().equals(pos.above())) {
                    fr.atraxterra.dohy.DoHy.LOGGER.warn("Spawn : l'enseigne {} gene le PNJ {}", label.text(),
                            npc.role().id());
                }
            }
        }
        for (Label label : labels) {
            BlockPos pos = label.pos();
            if (has(pos.getX(), pos.getY(), pos.getZ())) {
                fr.atraxterra.dohy.DoHy.LOGGER.warn("Spawn : l'enseigne « {} » en {} remplace un bloc du dessin",
                        label.text(), pos);
            }
        }
    }

    /** La roche d'abord : tout le reste se pose dessus et la remplace ou elle gene. */
    private void rocks() {
        spire(0, -6, 118, FLOOR - 4, 26.0d, 58.0d, 1);
        spire(0, PAD_Z, 128, FLOOR - 3, 8.0d, 15.5d, 2);
        int[][] ring = {
                // x, z, sommet, ventre, couronne, mat (1) ou non (0)
                {-66, -44, 246, 15, 8, 1}, {68, -40, 236, 14, 8, 0}, {-72, 18, 222, 13, 7, 1},
                {74, 24, 258, 16, 9, 1}, {-52, 62, 232, 13, 7, 0}, {54, 70, 214, 12, 7, 1},
                {0, -84, 286, 19, 11, 0}, {-90, -62, 206, 12, 7, 0}, {92, -66, 228, 13, 8, 1},
                {36, -74, 252, 11, 6, 0}, {-32, -76, 226, 10, 6, 0}, {-34, 106, 210, 10, 6, 1},
                {36, 110, 226, 11, 7, 0},
        };
        int seed = 3;
        for (int[] rock : ring) {
            spire(rock[0], rock[1], rock[2] - 96, rock[2], rock[3], rock[4], seed++);
            if (rock[5] == 1) {
                mast(rock[0], rock[2] + 1, rock[1]);
            }
        }
        // des epiceas sur la roche qui deborde du parvis
        for (int gx = -56; gx <= 56; gx += 5) {
            for (int gz = -62; gz <= 50; gz += 5) {
                int roll = hash(gx, 7, gz);
                int x = gx + roll % 5 - 2;
                int z = gz + (roll >> 4) % 5 - 2;
                if (Math.hypot(x, z + 6) > 53.0d || plaza(x, z) < 1.1d || (Math.abs(x) < 9 && z > 0)
                        || (roll >> 8) % 100 < 30) {
                    continue;
                }
                spruce(x, FLOOR - 3, z, 5 + (roll >> 16) % 5);
            }
        }
    }

    /** Un mat d'eclairage : une aiguille de beton, un panneau de projecteurs tourne vers le parvis. */
    private void mast(int x, int y, int z) {
        fill(x, y, z, x, y + 27, z, concrete);
        fill(x, y, z, x, y + 2, z, steel);
        boolean alongX = Math.abs(x) > Math.abs(z);
        int toward = alongX ? -Integer.signum(x) : -Integer.signum(z);
        for (int side = -2; side <= 2; side++) {
            for (int up = 25; up <= 28; up++) {
                boolean frame = Math.abs(side) == 2 || up == 25 || up == 28;
                int px = alongX ? x + toward : x + side;
                int pz = alongX ? z + side : z + toward;
                put(px, y + up, pz, frame ? black : flood);
            }
        }
    }

    // -- Le parvis, le pont, la plateforme -------------------------------------------------

    /** Le parvis est une ellipse : en dessous de 1, on est dessus. */
    private static double plaza(int x, int z) {
        double dx = x / 54.0d;
        double dz = (z + 6) / 44.0d;
        return dx * dx + dz * dz;
    }

    private static boolean inPlaza(int x, int z) {
        return plaza(x, z) <= 1.0d;
    }

    private BlockState soil(int x, int z) {
        int roll = hash(x, 11, z) % 100;
        return roll < 68 ? grass : roll < 80 ? moss : roll < 91 ? coarse : podzol;
    }

    /**
     * Le parvis : un plateau ovale de terre et d'herbe, tenu par un mur de
     * pierre, avec une allee dallee du pont au porche et des epiceas.
     */
    private void forecourt() {
        for (int x = -55; x <= 55; x++) {
            for (int z = -51; z <= 39; z++) {
                if (!inPlaza(x, z)) {
                    continue;
                }
                boolean rim = !inPlaza(x + 1, z) || !inPlaza(x - 1, z) || !inPlaza(x, z + 1) || !inPlaza(x, z - 1);
                boolean nearRim = !inPlaza(x + 2, z) || !inPlaza(x - 2, z) || !inPlaza(x, z + 2)
                        || !inPlaza(x, z - 2);
                fill(x, FLOOR - 3, z, x, FLOOR - 1, z, rim ? rib : nearRim ? wall : dirt);
                put(x, FLOOR, z, rim || nearRim ? rib : soil(x, z));
                // le muret, ouvert sur le pont
                if (rim && !(z > 30 && Math.abs(x) <= 2)) {
                    put(x, FLOOR + 1, z, lowWall);
                }
            }
        }
        // l'allee, du pont au porche
        for (int z = 7; z <= 36; z++) {
            for (int x = -3; x <= 3; x++) {
                put(x, FLOOR, z, Math.abs(x) == 3 ? rib : x == 0 && Math.floorMod(z, 6) == 3 ? lamp : paving);
            }
        }
        // devant le porche, l'allee s'evase en tablier
        for (int z = 13; z <= 24; z++) {
            int width = Math.min(10, 3 + 24 - z);
            for (int x = -width; x <= width; x++) {
                if (Math.abs(x) >= 3) {
                    put(x, FLOOR, z, Math.abs(x) == width ? rib : paving);
                }
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            for (int z = 16; z <= 34; z += 6) {
                lampPost(5 * side, FLOOR + 1, z, 3);
            }
        }
        // des lampadaires en couronne sur le plateau
        for (int step = 0; step < 16; step++) {
            double angle = Math.PI / 8 * step + Math.PI / 16;
            int x = (int) Math.round(Math.cos(angle) * 42.0d);
            int z = -6 + (int) Math.round(Math.sin(angle) * 34.0d);
            if (reach(0, x, z) > TIERS[0][2] + 10.5d && Math.abs(x) > 7
                    && Math.hypot(x - ALTAR_X, z - ALTAR_Z) > 8.0d
                    && Math.hypot(x - CRYSTAL_X, z - CRYSTAL_Z) > 12.0d
                    && Math.hypot(x - FOUNDRY_X, z - FOUNDRY_Z) > 8.0d) {
                lampPost(x, FLOOR + 1, z, 3);
            }
        }
        // des epiceas et des buissons, la ou rien d'autre ne viendra
        for (int x = -50; x <= 50; x++) {
            for (int z = -34; z <= 34; z++) {
                if (plaza(x, z) > 0.84d || reach(0, x, z) < TIERS[0][2] + 10.5d || Math.abs(x) < 7
                        || (x < -36 && z > -26 && z < -6) || Math.hypot(x - 35, z + 15) < 16.5d
                        || Math.hypot(x - ALTAR_X, z - ALTAR_Z) < 9.5d
                        || Math.hypot(x - CRYSTAL_X, z - CRYSTAL_Z) < 13.0d
                        || Math.hypot(x - FOUNDRY_X, z - FOUNDRY_Z) < 8.5d) {
                    continue;
                }
                int roll = hash(x, 13, z) % 1000;
                if (roll < 22 && Math.floorMod(x, 3) == 0 && Math.floorMod(z, 3) == 0) {
                    spruce(x, FLOOR + 1, z, 5 + roll % 4);
                } else if (roll >= 940 && !has(x, FLOOR + 1, z)) {
                    put(x, FLOOR + 1, z, roll % 2 == 0 ? bush : shrub);
                }
            }
        }
    }

    /** Le pont : un tablier, deux poutres, des tuyaux qui courent dessous, des lampadaires. */
    private void bridge() {
        for (int z = 37; z <= 66; z++) {
            for (int x = -3; x <= 3; x++) {
                BlockState deck = x == 0 && Math.floorMod(z, 4) < 2 ? yellow : concrete;
                put(x, FLOOR, z, Math.abs(x) == 3 ? steel : deck);
                put(x, FLOOR - 1, z, Math.abs(x) == 3 || Math.floorMod(z, 4) == 0 ? steel : darkConcrete);
            }
            for (int side = -1; side <= 1; side += 2) {
                put(3 * side, FLOOR + 1, z, darkConcrete);
                put(3 * side, FLOOR + 2, z, bars);
                put(5 * side, FLOOR - 2, z, Math.floorMod(z, 6) == 0 ? iron : pipe);
                if (Math.floorMod(z, 6) == 0) {
                    put(4 * side, FLOOR - 2, z, steel);
                }
                if (Math.floorMod(z, 8) == 4) {
                    lampPost(3 * side, FLOOR + 3, z, 2);
                }
            }
        }
        // des portiques d'acier, un tous les huit blocs
        for (int z = 40; z <= 64; z += 8) {
            for (int side = -1; side <= 1; side += 2) {
                fill(4 * side, FLOOR - 1, z, 4 * side, FLOOR + 6, z, steel);
                put(2 * side, FLOOR + 6, z, lamp);
            }
            fill(-4, FLOOR + 7, z, 4, FLOOR + 7, z, steel);
        }
        // deux beches de beton sous le milieu du pont
        for (int side = -1; side <= 1; side += 2) {
            for (int step = 0; step <= 14; step++) {
                fill(2 * side, FLOOR - 2 - step, 58 - step / 2, 3 * side, FLOOR - 2 - step, 59 + step / 2, concrete);
            }
        }
    }

    /**
     * Le marche noir : la planque du receleur, sous le tablier du pont. Une
     * trappe de bois dans le beton du pont, une echelle, et en dessous une
     * piece basse eclairee aux lanternes d'ames : des tonneaux, un tapis, des
     * toiles d'araignee, et le receleur derriere son comptoir, contre le mur du fond.
     */
    private void blackMarket() {
        int top = FLOOR - 2;
        int bottom = FLOOR - 7;
        BlockState plank = block("dark_oak_planks");
        BlockState log = block("dark_oak_log");
        BlockState ceiling = block("spruce_planks");
        // la boite : plancher, plafond, murs, poteaux d'angle
        fill(-4, bottom, 41, 4, bottom, 49, plank);
        fill(-4, top, 41, 4, top, 49, ceiling);
        fill(-4, bottom + 1, 41, 4, top - 1, 41, plank);
        fill(-4, bottom + 1, 49, 4, top - 1, 49, plank);
        fill(-4, bottom + 1, 41, -4, top - 1, 49, plank);
        fill(4, bottom + 1, 41, 4, top - 1, 49, plank);
        for (int x = -4; x <= 4; x += 8) {
            for (int z = 41; z <= 49; z += 8) {
                fill(x, bottom, z, x, top, z, log);
            }
        }
        carve(-3, bottom + 1, 42, 3, top - 1, 48);
        // la trappe dans le pont, l'echelle et son poteau
        put(-2, FLOOR, 45, with(with(with(block("spruce_trapdoor"), "half", "top"), "facing", "south"),
                "open", "false"));
        put(-2, FLOOR - 1, 45, ladder);
        put(-2, top, 45, ladder);
        for (int y = bottom + 1; y <= top - 1; y++) {
            put(-2, y, 45, ladder);
            put(-3, y, 45, log);
        }
        // le decor : un tapis, des tonneaux, des toiles, une bougie, deux lanternes d'ames
        fill(-1, bottom + 1, 43, 1, bottom + 1, 47, block("purple_carpet"));
        BlockState barrel = with(block("barrel"), "facing", "up");
        put(-3, bottom + 1, 42, barrel);
        put(-3, bottom + 2, 42, barrel);
        put(-2, bottom + 1, 42, barrel);
        put(-3, bottom + 1, 48, barrel);
        put(3, bottom + 1, 42, barrel);
        put(3, bottom + 1, 48, barrel);
        put(3, bottom + 2, 48, barrel);
        put(2, bottom + 1, 48, barrel);
        put(3, bottom + 3, 48, with(with(block("candle"), "lit", "true"), "candles", "3"));
        put(-3, top - 1, 48, block("cobweb"));
        put(3, top - 1, 42, block("cobweb"));
        put(-3, top - 1, 43, block("cobweb"));
        BlockState soul = with(block("soul_lantern"), "hanging", "true");
        put(0, top - 1, 43, soul);
        put(0, top - 1, 47, soul);
        // le comptoir du receleur, devant le mur du fond, et le receleur derriere, sous son enseigne
        put(2, bottom + 1, 45, barrel);
        put(2, bottom + 1, 44, block("dark_oak_slab"));
        put(2, bottom + 1, 46, block("dark_oak_slab"));
        put(2, bottom + 2, 45, with(block("candle"), "lit", "true"));
        npc(3, bottom + 1, 45, 90.0f, SpawnNpc.Role.BLACK_MARKET, new BlockPos(3, top - 1, 45));
        // sur le pont, un mot discret au-dessus de la trappe
        label(new BlockPos(-2, FLOOR + 2, 45), "trappe du receleur", 0x9B6BFF, 0.6f);
    }

    private void lampPost(int x, int y, int z, int height) {
        fill(x, y, z, x, y + height - 1, z, post);
        put(x, y + height, z, lamp);
    }

    /** La plateforme d'arrivee : un disque marque d'un cercle jaune, ouvert vers le pont. */
    /**
     * L'autel des offrandes, sur le parvis : un dallage rond borde de pierre,
     * une estrade, la pretresse au milieu, tournee vers l'allee, et aux quatre
     * coins un pilier par metier — foin, fer brut, os, amethyste — sous une
     * lanterne.
     */
    private void altar() {
        altar(-90.0f);
    }

    /** L'autel des offrandes, la pretresse tournee vers {@code facing} (degres du jeu). */
    private void altar(float facing) {
        BlockState chiseled = block("chiseled_stone_bricks");
        BlockState stepSlab = with(block("smooth_stone_slab"), "type", "bottom");
        BlockState postLantern = with(block("lantern"), "hanging", "false");
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                int x = ALTAR_X + dx;
                int z = ALTAR_Z + dz;
                if (distance <= 5.5d) {
                    put(x, FLOOR, z, distance > 4.5d ? rib : Math.floorMod(dx + dz, 2) == 0 ? paving : edge);
                    carve(x, FLOOR + 1, z, x, FLOOR + 3, z);
                }
                if (distance <= 3.5d) {
                    put(x, FLOOR + 1, z, stepSlab);
                }
            }
        }
        // les quatre piliers des metiers
        String[] tops = {"hay_block", "raw_iron_block", "bone_block", "amethyst_block"};
        String[] names = {"FERMIER", "MINEUR", "CHASSEUR", "ALCHIMISTE"};
        int[][] corners = {{-3, -3}, {3, -3}, {3, 3}, {-3, 3}};
        for (int i = 0; i < 4; i++) {
            int x = ALTAR_X + corners[i][0];
            int z = ALTAR_Z + corners[i][1];
            put(x, FLOOR + 1, z, chiseled);
            put(x, FLOOR + 2, z, block(tops[i]));
            put(x, FLOOR + 3, z, postLantern);
            label(new BlockPos(x, FLOOR + 4, z), names[i], 0xE0E0E0, 0.6f);
        }
        // la pretresse, sur son socle, tournee vers l'allee
        put(ALTAR_X, FLOOR + 1, ALTAR_Z, rib);
        npc(ALTAR_X, FLOOR + 2, ALTAR_Z, facing, SpawnNpc.Role.JOB_ALTAR, new BlockPos(ALTAR_X, FLOOR + 5, ALTAR_Z));
        label(new BlockPos(ALTAR_X, FLOOR + 7, ALTAR_Z), "AUTEL DES OFFRANDES", 0xFF8A3D, 1.4f);
        label(new BlockPos(ALTAR_X, FLOOR + 6, ALTAR_Z), "Une offrande, une heure, un gardien",
                0xFAC400, 0.7f);
    }

    /**
     * Le Grand cristal d'arcanium (Yggdrasil), en face de l'autel des offrandes : le colosse sur un
     * parvis dalle de dix blocs de rayon, ses chaines ancrees a neuf blocs du pied (son rendu). Un
     * muret de pierre noire l'entoure, des lanternes dessus : on ne passe pas sous le cristal. Deux
     * Ateliers des maitrises, de part et d'autre, tournes vers l'allee.
     */
    private void crystal() {
        BlockState amethyst = block("amethyst_block");
        BlockState ring = block("polished_blackstone_wall");
        BlockState standing = with(block("lantern"), "hanging", "false");
        for (int dx = -11; dx <= 11; dx++) {
            for (int dz = -11; dz <= 11; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > 10.5d) {
                    continue;
                }
                int x = CRYSTAL_X + dx;
                int z = CRYSTAL_Z + dz;
                carve(x, FLOOR + 1, z, x, FLOOR + 4, z);
                put(x, FLOOR, z, distance > 9.6d ? rib : distance <= 3.5d ? amethyst
                        : Math.floorMod(dx + dz, 2) == 0 ? paving : edge);
                if (distance > 3.0d && distance <= 4.0d) {
                    put(x, FLOOR + 1, z, ring);
                    if (Math.abs(dx) == Math.abs(dz) || dx == 0 || dz == 0) {
                        put(x, FLOOR + 2, z, standing);
                    }
                }
            }
        }
        put(CRYSTAL_X, FLOOR + 1, CRYSTAL_Z, fr.atraxterra.dohy.palamod.yggdrasil.PalaYggdrasil.CRYSTAL.get()
                .defaultBlockState().setValue(fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilCrystalBlock.FACING,
                        Direction.WEST));
        for (int side = -1; side <= 1; side += 2) {
            int x = CRYSTAL_X - 6;
            int z = CRYSTAL_Z + 5 * side;
            put(x, FLOOR + 1, z, fr.atraxterra.dohy.palamod.yggdrasil.PalaYggdrasil.SEAT.get().defaultBlockState()
                    .setValue(fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilSeatBlock.FACING, Direction.WEST));
            label(new BlockPos(x, FLOOR + 4, z), "ATELIER DES MAITRISES", 0xB98BFF, 0.9f);
            label(new BlockPos(x, FLOOR + 3, z), "Tes gemmes, tes maitrises", 0xFAC400, 0.6f);
        }
        label(new BlockPos(CRYSTAL_X, FLOOR + 13, CRYSTAL_Z), "GRAND CRISTAL D'ARCANIUM", 0xB98BFF,
                1.6f);
        label(new BlockPos(CRYSTAL_X, FLOOR + 12, CRYSTAL_Z),
                "Chaque gemme depensee le charge ; plein, il s'eveille", 0xFAC400, 0.8f);
    }

    /**
     * La Fonderie ancestrale (PalaFoundry), sur le parvis ouest, tournee vers l'allee : la forge de
     * cinq blocs sur un dallage de pierre noire, deux chaudrons de lave a ses bouts, deux hauts
     * fourneaux allumes derriere, deux enclumes devant, des lanternes sur leurs poteaux. On y forge
     * les objets qu'ouvrent les maitrises de l'Atelier.
     */
    private void foundry() {
        BlockState dark = block("polished_blackstone");
        BlockState darkBricks = block("polished_blackstone_bricks");
        BlockState cracked = block("cracked_polished_blackstone_bricks");
        BlockState wallPost = block("polished_blackstone_wall");
        BlockState postLantern = with(block("lantern"), "hanging", "false");
        BlockState lava = block("lava_cauldron");
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > 5.5d) {
                    continue;
                }
                int x = FOUNDRY_X + dx;
                int z = FOUNDRY_Z + dz;
                carve(x, FLOOR + 1, z, x, FLOOR + 6, z);
                put(x, FLOOR, z, distance > 4.6d ? rib : hash(x, 9, z) % 7 == 0 ? cracked
                        : Math.floorMod(dx + dz, 2) == 0 ? dark : darkBricks);
            }
        }
        // les lanternes, aux quatre coins du dallage
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                int x = FOUNDRY_X + 3 * sx;
                int z = FOUNDRY_Z + 4 * sz;
                put(x, FLOOR + 1, z, wallPost);
                put(x, FLOOR + 2, z, postLantern);
            }
        }
        // les chaudrons de lave aux bouts de la forge, les hauts fourneaux derriere, les enclumes devant
        put(FOUNDRY_X, FLOOR + 1, FOUNDRY_Z - 4, lava);
        put(FOUNDRY_X, FLOOR + 1, FOUNDRY_Z + 4, lava);
        BlockState furnace = with(with(block("blast_furnace"), "facing", "east"), "lit", "true");
        put(FOUNDRY_X - 3, FLOOR + 1, FOUNDRY_Z - 1, furnace);
        put(FOUNDRY_X - 3, FLOOR + 1, FOUNDRY_Z + 1, furnace);
        put(FOUNDRY_X + 3, FLOOR + 1, FOUNDRY_Z - 2, with(block("anvil"), "facing", "south"));
        put(FOUNDRY_X + 3, FLOOR + 1, FOUNDRY_Z + 2, with(block("chipped_anvil"), "facing", "north"));
        // la forge et ses parties, la face vers l'allee
        BlockPos forge = new BlockPos(FOUNDRY_X, FLOOR + 1, FOUNDRY_Z);
        put(forge.getX(), forge.getY(), forge.getZ(), fr.atraxterra.dohy.palamod.foundry.PalaFoundry.FORGE.get()
                .defaultBlockState().setValue(fr.atraxterra.dohy.palamod.foundry.FoundryForgeBlock.FACING,
                        Direction.EAST));
        for (java.util.Map.Entry<BlockPos, BlockState> part : fr.atraxterra.dohy.palamod.foundry.FoundryShape
                .parts(forge, Direction.EAST).entrySet()) {
            put(part.getKey().getX(), part.getKey().getY(), part.getKey().getZ(), part.getValue());
        }
        label(new BlockPos(FOUNDRY_X, FLOOR + 5, FOUNDRY_Z), "FONDERIE ANCESTRALE", 0xFF8A2A, 1.3f);
        label(new BlockPos(FOUNDRY_X, FLOOR + 4, FOUNDRY_Z),
                "Des objets uniques, ouverts par les maitrises", 0xFAC400, 0.7f);
    }

    private void pad() {
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > 13.4d) {
                    continue;
                }
                int x = dx;
                int z = PAD_Z + dz;
                boolean rim = distance > 12.4d;
                fill(x, FLOOR - 2, z, x, FLOOR - 1, z, rim ? steel : darkConcrete);
                BlockState top = darkConcrete;
                if (distance > 8.4d && distance <= 9.6d) {
                    top = yellow;
                } else if ((dx == 0 || dz == 0) && distance <= 6.0d) {
                    top = white;
                } else if (distance <= 9.0d && Math.floorMod(dx, 5) == 0 && Math.floorMod(dz, 5) == 0) {
                    top = lamp;
                }
                put(x, FLOOR, z, rim ? steel : top);
                if (rim && !(dz < 0 && Math.abs(dx) <= 3)) {
                    put(x, FLOOR + 1, z, darkConcrete);
                    if (Math.floorMod(dx + dz, 4) == 0) {
                        put(x, FLOOR + 2, z, lamp);
                    }
                }
            }
        }
        put(0, FLOOR, PAD_Z, lamp);
        npc(5, FLOOR + 1, PAD_Z + 5, 180.0f, SpawnNpc.Role.RETURN, new BlockPos(5, FLOOR + 4, PAD_Z + 5));
        // le pilote de la navette d'Arrakis, en face du passeur
        npc(-5, FLOOR + 1, PAD_Z + 5, 180.0f, SpawnNpc.Role.SHUTTLE, new BlockPos(-5, FLOOR + 4, PAD_Z + 5));
        label(new BlockPos(-5, FLOOR + 5, PAD_Z + 5), "Arrakis", 0xE8C27A, 0.7f);
        // l'intendant des kits : devant l'arrivant (dans son champ de vision, tourne vers le pont), a
        // gauche de l'allee, et tourne vers lui
        npc(-4, FLOOR + 1, PAD_Z - 6, -34.0f, SpawnNpc.Role.KITS, new BlockPos(-4, FLOOR + 4, PAD_Z - 6));
        label(new BlockPos(-4, FLOOR + 5, PAD_Z - 6), "Ton kit de depart, et les autres", 0xFAC400,
                0.7f);
        label(new BlockPos(0, FLOOR + 5, PAD_Z - 9), "SPAWN", 0xFFFFFF, 3.0f);
        label(new BlockPos(0, FLOOR + 3, PAD_Z - 9), "Le hall des box est au bout du pont", 0xFAC400,
                1.0f);
    }

    /**
     * Un guichetier : son poste (les pieds en {@code x, y, z}, sur un sol, deux blocs de vide)
     * et son enseigne, le mot de l'ancienne borne dans sa couleur.
     */
    private void npc(int x, int y, int z, float facing, SpawnNpc.Role role, BlockPos label) {
        npcs.add(new Npc(new BlockPos(x + ox, y + oy, z + oz), role, facing));
        label(label, role.label(), role.color(), 1.0f);
    }

    private BlockState accent(BoxKind kind) {
        return block(switch (kind) {
            case AMETHYST -> "purple_concrete";
            case PALADIUM -> "orange_concrete";
            case ENDIUM -> "blue_concrete";
            case SAHARIA -> "yellow_concrete";
            case TRIXIUM -> "magenta_concrete";
            case HALLOWEEN -> "red_concrete";
        });
    }

    private static int accentColor(BoxKind kind) {
        return switch (kind) {
            case AMETHYST -> 0xB06CFF;
            case PALADIUM -> 0xFF8A2A;
            case ENDIUM -> 0x4C7DFF;
            case SAHARIA -> 0xFFD83A;
            case TRIXIUM -> 0xFF5AD0;
            case HALLOWEEN -> 0xFF4A3A;
        };
    }

    private BlockState accentFor(SpawnTerminalBlock.Kind kind) {
        return block(switch (kind) {
            case SHOP -> "lime_concrete";
            case BOUTIQUE -> "yellow_concrete";
            case MARKET -> "orange_concrete";
            case BANK -> "light_blue_concrete";
            case CONTRACTS -> "blue_concrete";
            case MUSEUM -> "magenta_concrete";
            case RETURN -> "red_concrete";
            case DAILY -> "yellow_concrete";
            case PORTALS -> "purple_concrete";
            case MINE -> "cyan_concrete";
            case BLACK_MARKET -> "black_concrete";
            case JOB_ALTAR -> "orange_concrete";
            case SHUTTLE -> "orange_concrete";
            case SPICE -> "orange_terracotta";
            case WATER -> "light_blue_terracotta";
        });
    }

    // -- Le batiment : sa geometrie -------------------------------------------------------

    /** Les trois gradins : axe (z), demi-longueur, rayon, niveau du sol au-dessus de FLOOR. */
    private static final int[][] TIERS = {{-14, 18, 20, 0}, {-16, 13, 17, 7}, {-18, 8, 14, 14}};
    /** D'un sol au suivant : six blocs de vide, un de dalle. */
    private static final int STOREY = 7;
    /** Ou l'on est par rapport a un gradin. */
    private static final int OUT = 0;
    private static final int LEDGE = 1;
    private static final int SKIN = 2;
    private static final int LINING = 3;
    private static final int INSIDE = 4;
    /** La masse haute, et le puits de l'atrium qu'elle enferme. */
    private static final int CORE_X = 10;
    private static final int CORE_NORTH = -29;
    private static final int CORE_SOUTH = -9;
    private static final int CORE_TOP = FLOOR + 46;

    /** La distance a l'axe d'un gradin : un segment, d'ou les bouts arrondis. */
    private static double reach(int tier, int x, int z) {
        double dx = Math.max(0, Math.abs(x) - TIERS[tier][1]);
        double dz = z - TIERS[tier][0];
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Dehors, debord de la dalle, peau de pierre, doublage de beton, ou dedans. */
    private static int zone(int tier, int x, int z) {
        double distance = reach(tier, x, z);
        int radius = TIERS[tier][2];
        if (distance > radius + 1.5d) {
            return OUT;
        }
        return distance > radius + 0.5d ? LEDGE : distance > radius - 0.5d ? SKIN
                : distance > radius - 1.5d ? LINING : INSIDE;
    }

    /** Le tour d'un gradin, deroule : il espace les meneaux et les piles. */
    private static int seam(int tier, int x, int z) {
        int half = TIERS[tier][1];
        int out = Math.abs(x) - half;
        if (out <= 0) {
            return Math.abs(x);
        }
        return half + (int) Math.round(Math.atan2(out, Math.abs(z - TIERS[tier][0])) * TIERS[tier][2]);
    }

    private static boolean inCore(int x, int z) {
        return Math.abs(x) <= CORE_X && z >= CORE_NORTH && z <= CORE_SOUTH;
    }

    /** Le vide de l'atrium : la masse haute moins ses deux epaisseurs de mur. */
    private static boolean inVoid(int x, int z) {
        return Math.abs(x) <= CORE_X - 2 && z >= CORE_NORTH + 2 && z <= CORE_SOUTH - 2;
    }

    private BlockState floorAt(int x, int z) {
        if (Math.floorMod(x, 6) == 1 && Math.floorMod(z, 6) == 1) {
            return lamp;
        }
        return Math.floorMod(x, 6) == 0 || Math.floorMod(z, 6) == 0 ? rib : edge;
    }

    /**
     * Les trois gradins. Chacun : un mur a deux peaux (pierre dehors, beton
     * dedans), un bandeau vitre en retrait, une dalle qui deborde et porte le
     * garde-corps de la terrasse du dessus. La dalle d'un gradin est le sol du
     * suivant ; ses lampes eclairent donc le plafond d'en bas et le sol d'en haut.
     */
    private void tiers() {
        for (int tier = 0; tier < TIERS.length; tier++) {
            int axis = TIERS[tier][0];
            int span = TIERS[tier][1] + TIERS[tier][2] + 2;
            int depth = TIERS[tier][2] + 2;
            int base = FLOOR + TIERS[tier][3];
            int roof = base + STOREY;
            for (int x = -span; x <= span; x++) {
                for (int z = axis - depth; z <= axis + depth; z++) {
                    int zone = zone(tier, x, z);
                    if (zone == OUT) {
                        continue;
                    }
                    if (zone == LEDGE) {
                        // le debord et son garde-corps, ponctue de lampes
                        put(x, roof - 1, z, corbel);
                        put(x, roof, z, edge);
                        put(x, roof + 1, z, Math.floorMod(seam(tier, x, z), 6) == 3 ? lamp : rib);
                        put(x, roof + 2, z, half);
                        continue;
                    }
                    int above = tier + 1 < TIERS.length ? zone(tier + 1, x, z) : inCore(x, z) ? INSIDE : OUT;
                    boolean bulb = Math.floorMod(x, 6) == 1 && Math.floorMod(z, 6) == 1;
                    if (above == INSIDE) {
                        put(x, roof, z, floorAt(x, z));
                    } else if (above == SKIN || above == LINING) {
                        put(x, roof, z, bulb ? lamp : rib);
                    } else {
                        put(x, roof, z, bulb ? lamp : Math.floorMod(x, 6) == 0 || Math.floorMod(z, 6) == 0 ? rib : edge);
                    }
                    if (zone == INSIDE) {
                        if (tier == 0) {
                            put(x, base, z, floorAt(x, z));
                        }
                        // le plafond a caissons : des poutres croisees tous les trois blocs
                        if (Math.floorMod(x, 3) == 0 || Math.floorMod(z, 3) == 0) {
                            put(x, roof - 1, z, wall);
                        }
                        continue;
                    }
                    int seam = seam(tier, x, z);
                    boolean mullion = Math.floorMod(seam, 4) == 0;
                    boolean pier = Math.floorMod(seam, 12) == 0;
                    for (int row = 1; row < STOREY; row++) {
                        boolean band = row >= 2 && row <= 4;
                        if (zone == SKIN) {
                            if (!band) {
                                put(x, base + row, z, row == 2 ? wall : rib);
                            } else if (pier) {
                                put(x, base + row, z, wall);
                            }
                        } else {
                            put(x, base + row, z, band && !mullion ? window : row == 1 || row == 6 ? rib : tile);
                        }
                    }
                }
            }
        }
    }

    /**
     * La masse haute et l'atrium. Deux epaisseurs de mur autour d'un vide de
     * dix-sept blocs de cote, du sol a la verriere : en bas un portail et des
     * niches, aux etages des baies ouvertes sur les galeries, au-dessus des
     * fentes de verre entre des ailettes.
     */
    private void core() {
        for (int x = -CORE_X; x <= CORE_X; x++) {
            for (int z = CORE_NORTH; z <= CORE_SOUTH; z++) {
                if (inVoid(x, z)) {
                    carve(x, FLOOR + 1, z, x, CORE_TOP, z);
                    boolean beam = Math.floorMod(x, 4) == 0 || Math.floorMod(z + 19, 4) == 0;
                    put(x, CORE_TOP + 1, z, beam ? wall : skylight);
                    boolean line = Math.abs(x) == 8 || Math.abs(z + 19) == 8 || Math.floorMod(x, 4) == 0
                            || Math.floorMod(z + 19, 4) == 0;
                    put(x, FLOOR, z, line ? rib : brick);
                    continue;
                }
                boolean skin = Math.abs(x) == CORE_X || z == CORE_NORTH || z == CORE_SOUTH;
                for (int y = FLOOR + 1; y <= CORE_TOP; y++) {
                    put(x, y, z, skin && y > FLOOR + 3 * STOREY ? wall : (y - FLOOR) % STOREY == 0 ? rib : tile);
                }
                put(x, CORE_TOP + 1, z, edge);
                if (skin) {
                    put(x, CORE_TOP + 2, z, rib);
                }
            }
        }
        // le portail de l'atrium, sous un linteau de pierre taillee
        carve(-8, FLOOR + 1, CORE_SOUTH - 1, 8, FLOOR + 5, CORE_SOUTH);
        fill(-8, FLOOR + 6, CORE_SOUTH - 1, 8, FLOOR + 6, CORE_SOUTH, rib);
        fill(-8, FLOOR, CORE_SOUTH - 1, 8, FLOOR, CORE_SOUTH, rib);
        // les galeries : de grandes baies sur l'atrium, une main courante de bois, des lanternes
        for (int level = 1; level <= 2; level++) {
            int base = FLOOR + level * STOREY;
            for (int side = -1; side <= 1; side += 2) {
                for (int z = CORE_NORTH + 2; z <= CORE_SOUTH - 2; z++) {
                    if (Math.abs(z + 19) <= 1) {
                        continue;
                    }
                    carve(9 * side, base + 2, z, 9 * side, base + 5, z);
                    carve(10 * side, base + 1, z, 10 * side, base + 5, z);
                    put(9 * side, base + 1, z, rib);
                    put(9 * side, base + 2, z, rail);
                    if (Math.floorMod(z, 2) == 0 && Math.abs(z + 19) != 8) {
                        put(9 * side, base + 5, z, lantern);
                    }
                }
            }
            carve(-8, base + 2, CORE_SOUTH - 1, 8, base + 5, CORE_SOUTH - 1);
            carve(-8, base + 1, CORE_SOUTH, 8, base + 5, CORE_SOUTH);
            fill(-8, base + 1, CORE_SOUTH - 1, 8, base + 1, CORE_SOUTH - 1, rib);
            fill(-8, base + 2, CORE_SOUTH - 1, 8, base + 2, CORE_SOUTH - 1, rail);
            for (int x = -6; x <= 6; x += 4) {
                put(x, base + 5, CORE_SOUTH - 1, lantern);
            }
        }
        int low = FLOOR + 3 * STOREY + 1;
        int shoulder = FLOOR + 34;
        // les fentes : le verre au nu interieur, la pierre creusee devant
        for (int y = low + 2; y <= CORE_TOP - 2; y++) {
            for (int offset = -6; offset <= 6; offset += 4) {
                if (y > shoulder + 1) {
                    for (int side = -1; side <= 1; side += 2) {
                        put(9 * side, y, -19 + offset, window);
                        carve(10 * side, y, -19 + offset, 10 * side, y, -19 + offset);
                    }
                }
                put(offset, y, CORE_NORTH + 1, window);
                carve(offset, y, CORE_NORTH, offset, y, CORE_NORTH);
            }
            for (int x = -3; x <= 3; x += 2) {
                put(x, y, CORE_SOUTH - 1, window);
                carve(x, y, CORE_SOUTH, x, y, CORE_SOUTH);
            }
        }
        // les epaules : deux masses basses contre les flancs, et leurs contreforts en pente
        for (int side = -1; side <= 1; side += 2) {
            fill(11 * side, low, CORE_NORTH + 2, 14 * side, shoulder, CORE_SOUTH - 2, wall);
            fill(11 * side, shoulder, CORE_NORTH + 2, 14 * side, shoulder, CORE_SOUTH - 2, rib);
            fill(11 * side, shoulder + 1, CORE_NORTH + 2, 14 * side, shoulder + 1, CORE_SOUTH - 2, half);
            for (int offset = -8; offset <= 8; offset += 4) {
                int z = -19 + offset;
                for (int y = low; y <= shoulder + 2; y++) {
                    // les deux du bout sont plus courts : on passe entre eux et le garde-corps
                    int reach = 15 + (shoulder + 2 - y) / (Math.abs(offset) == 8 ? 7 : 3);
                    fill(15 * side, y, z, reach * side, y, z, y > shoulder ? rib : wall);
                    put(reach * side, y, z, rib);
                }
                // au-dessus de l'epaule, l'ailette continue jusqu'au toit
                fill(11 * side, shoulder + 1, z, 11 * side, CORE_TOP + 3, z, wall);
                fill(12 * side, shoulder + 1, z, 12 * side, shoulder + 6, z, wall);
                put(11 * side, CORE_TOP + 3, z, rib);
                put(12 * side, shoulder + 6, z, rib);
            }
        }
        for (int offset = -8; offset <= 8; offset += 4) {
            for (int y = low; y <= CORE_TOP + 3; y++) {
                int reach = CORE_NORTH - 1 - Math.max(0, (FLOOR + 27 - y) / 3);
                fill(offset, y, CORE_NORTH - 1, offset, y, Math.max(reach, CORE_NORTH - 2), wall);
            }
            put(offset, CORE_TOP + 3, CORE_NORTH - 1, rib);
        }
        // au sud, deux piles en avant de la facade, plus hautes que le toit
        for (int side = -1; side <= 1; side += 2) {
            fill(5 * side, low, CORE_SOUTH + 1, 10 * side, CORE_TOP + 4, CORE_SOUTH + 1, wall);
            fill(6 * side, low, CORE_SOUTH + 2, 9 * side, CORE_TOP - 2, CORE_SOUTH + 2, wall);
            fill(5 * side, CORE_TOP + 4, CORE_SOUTH + 1, 10 * side, CORE_TOP + 4, CORE_SOUTH + 1, rib);
            fill(6 * side, CORE_TOP - 2, CORE_SOUTH + 2, 9 * side, CORE_TOP - 2, CORE_SOUTH + 2, rib);
        }
        // la lame de lumiere : toute la hauteur du mur du fond
        for (int y = FLOOR + 2; y <= CORE_TOP - 1; y++) {
            put(0, y, CORE_NORTH + 1, flood);
            put(-1, y, CORE_NORTH + 1, steel);
            put(1, y, CORE_NORTH + 1, steel);
        }
        // la coursive derriere l'atrium : des appliques a chaque niveau
        for (int level = 0; level <= 2; level++) {
            for (int x = -6; x <= 6; x += 6) {
                put(x, FLOOR + level * STOREY + 4, CORE_NORTH, flood);
            }
        }
        // des poutres en travers du puits, des lanternes au bout de leurs chaines
        for (int z = -23; z <= -15; z += 8) {
            fill(-8, FLOOR + 27, z, 8, FLOOR + 28, z, wall);
        }
        for (int side = -1; side <= 1; side += 2) {
            fill(4 * side, FLOOR + 37, CORE_NORTH + 2, 4 * side, FLOOR + 38, CORE_SOUTH - 2, wall);
            for (int z = -23; z <= -15; z += 8) {
                fill(4 * side, FLOOR + 23, z, 4 * side, FLOOR + 26, z, chain);
                put(4 * side, FLOOR + 22, z, lantern);
            }
            fill(4 * side, FLOOR + 32, -19, 4 * side, FLOOR + 36, -19, chain);
            put(4 * side, FLOOR + 31, -19, lantern);
        }
        // une antenne sur un angle du toit
        fill(-9, CORE_TOP + 2, CORE_NORTH + 1, -9, CORE_TOP + 4, CORE_NORTH + 1, steel);
        fill(-9, CORE_TOP + 5, CORE_NORTH + 1, -9, CORE_TOP + 16, CORE_NORTH + 1, bars);
        put(-9, CORE_TOP + 17, CORE_NORTH + 1, red);
        label(new BlockPos(0, FLOOR + 13, -24), HologramBlockEntity.BRAND, 0xEF3826, 6.0f);
    }

    /** Une jardiniere de pierre taillee, de trois blocs de cote, plantee en son milieu. */
    private void planter(int cx, int cz, int floor, int height) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean centre = dx == 0 && dz == 0;
                fill(cx + dx, floor + 1, cz + dz, cx + dx, floor + height, cz + dz, centre ? dirt : rib);
            }
        }
        put(cx, floor + height, cz, moss);
        put(cx, floor + height + 1, cz, shrub);
        put(cx, floor + height + 2, cz, blossom);
    }

    /**
     * Le jardin de l'atrium : un massif au centre, quatre jardinieres, deux
     * bancs de bois, deux murs verts de part et d'autre de la lame de lumiere,
     * et de la verdure qui retombe des galeries.
     */
    private void garden() {
        // le massif central : un bac de deux blocs de haut, un buisson en boule
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean ring = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                fill(dx, FLOOR + 1, -19 + dz, dx, FLOOR + 2, -19 + dz, ring ? rib : dirt);
                if (!ring) {
                    put(dx, FLOOR + 2, -19 + dz, hash(dx, 6, dz) % 3 == 0 ? moss : grass);
                    put(dx, FLOOR + 3, -19 + dz, hash(dx, 8, dz) % 3 == 0 ? blossom : shrub);
                    if (dx == 0 || dz == 0) {
                        put(dx, FLOOR + 4, -19 + dz, hash(dx, 9, dz) % 2 == 0 ? blossom : bush);
                    }
                }
            }
        }
        put(0, FLOOR + 5, -19, shrub);
        for (int side = -1; side <= 1; side += 2) {
            planter(4 * side, -24, FLOOR, 1);
            planter(4 * side, -14, FLOOR, 1);
            fill(3 * side, FLOOR + 1, -20, 3 * side, FLOOR + 1, -18, rail);
            // un mur vert : un bac, puis du feuillage sur trente blocs
            fill(4 * side, FLOOR + 1, CORE_NORTH + 2, 5 * side, FLOOR + 2, CORE_NORTH + 2, rib);
            for (int y = FLOOR + 3; y <= FLOOR + 32; y++) {
                for (int x = 4; x <= 5; x++) {
                    put(x * side, y, CORE_NORTH + 2, hash(x * side, y, 3) % 4 == 0 ? shrub : bush);
                }
            }
        }
        // la verdure des galeries : elle deborde du garde-corps et retombe d'un bloc ou deux
        for (int level = 1; level <= 2; level++) {
            int base = FLOOR + level * STOREY;
            for (int along = -8; along <= 8; along++) {
                int[][] spots = {{8, -19 + along}, {-8, -19 + along}, {along, CORE_SOUTH - 2}};
                for (int[] spot : spots) {
                    int roll = hash(spot[0], base, spot[1]) % 100;
                    if (roll >= 42 || (spot[0] != along && Math.abs(along) <= 1)) {
                        continue;
                    }
                    for (int drop = 0; drop <= roll % 2; drop++) {
                        if (!has(spot[0], base + 1 - drop, spot[1])) {
                            put(spot[0], base + 1 - drop, spot[1], roll % 3 == 0 ? shrub : bush);
                        }
                    }
                }
            }
        }
    }

    /**
     * Les six box : trois niches de chaque cote de l'atrium, creusees dans le
     * mur, peintes a la couleur de la box, eclairees par le haut. La box est
     * devant, sur un socle d'acier.
     */
    private void boxes() {
        List<DeferredBlock<BoxBlock>> boxes = PalaBoxes.BOXES;
        for (int index = 0; index < boxes.size() && index < 6; index++) {
            int side = index < 3 ? -1 : 1;
            int z = -25 + (index % 3) * 6;
            BoxBlock box = boxes.get(index).get();
            BoxKind kind = box.kind();
            carve(9 * side, FLOOR + 1, z - 1, 9 * side, FLOOR + 5, z + 1);
            fill(10 * side, FLOOR + 1, z - 1, 10 * side, FLOOR + 5, z + 1, accent(kind));
            fill(9 * side, FLOOR + 6, z - 1, 9 * side, FLOOR + 6, z + 1, flood);
            fill(8 * side, FLOOR + 1, z - 1, 8 * side, FLOOR + 1, z + 1, steel);
            put(9 * side, FLOOR + 1, z, steel);
            put(8 * side, FLOOR + 2, z, box.defaultBlockState()
                    .setValue(BoxBlock.FACING, side < 0 ? Direction.EAST : Direction.WEST));
            put(6 * side, FLOOR, z - 1, lamp);
            put(6 * side, FLOOR, z + 1, lamp);
            label(new BlockPos(8 * side, FLOOR + 4, z), "BOX " + kind.label().toUpperCase(),
                    accentColor(kind), 1.6f);
        }
        label(new BlockPos(0, FLOOR + 5, CORE_SOUTH + 2), "HALL DES BOX", 0xFFFFFF, 2.2f);
        label(new BlockPos(0, FLOOR + 4, CORE_SOUTH + 2),
                "Clic sur une box avec sa cle  -  les cles sont a la BOUTIQUE", 0xC9D2DA, 0.8f);
    }

    /**
     * La nef et ses deux travees : une colonnade sous une poutre, trois steles
     * par travee et leur guichetier devant, des plantes en pot, et les escaliers — deux par
     * cote, du sol a la premiere galerie puis a la seconde.
     */
    private void nave() {
        SpawnNpc.Role[][] roles = {
                {SpawnNpc.Role.SHOP, SpawnNpc.Role.BOUTIQUE, SpawnNpc.Role.MARKET},
                {SpawnNpc.Role.BANK, SpawnNpc.Role.CONTRACTS, SpawnNpc.Role.MUSEUM},
        };
        for (int index = 0; index < 2; index++) {
            int side = index == 0 ? 1 : -1;
            for (int x = 11; zone(0, x, CORE_SOUTH) == INSIDE; x++) {
                fill(x * side, FLOOR + 6, CORE_SOUTH - 1, x * side, FLOOR + 6, CORE_SOUTH, wall);
            }
            for (int column = 16; column <= 30; column += 7) {
                fill(column * side, FLOOR + 1, CORE_SOUTH - 1, (column + 1) * side, FLOOR + 5, CORE_SOUTH, rib);
                // une plante en pot au pied de chaque colonne
                put(column * side, FLOOR + 1, CORE_SOUTH + 1, pot);
                put(column * side, FLOOR + 2, CORE_SOUTH + 1, shrub);
                put(column * side, FLOOR + 3, CORE_SOUTH + 1, blossom);
            }
            for (int slot = 0; slot < 3; slot++) {
                int x = (13 + 7 * slot) * side;
                SpawnTerminalBlock.Kind kind = roles[index][slot].service();
                fill(x - 1, FLOOR + 1, -20, x + 1, FLOOR + 3, -20, tile);
                fill(x - 1, FLOOR + 4, -20, x + 1, FLOOR + 4, -20, accentFor(kind));
                fill(x - 1, FLOOR + 1, -20, x + 1, FLOOR + 1, -20, rib);
                npc(x, FLOOR + 1, -19, 0.0f, roles[index][slot], new BlockPos(x, FLOOR + 5, -20));
                put(x, FLOOR, -18, lamp);
            }
            label(new BlockPos(20 * side, FLOOR + 5, CORE_SOUTH + 2),
                    index == 0 ? "COMMERCE" : "CARRIERE", 0xFFFFFF, 2.0f);
            stair(side, -29, -28, 19, FLOOR + 1);
            stair(side, -21, -20, 19, FLOOR + 1 + STOREY);
            // un banc de bois sur la premiere galerie, face a l'atrium
            fill(3 * side, FLOOR + STOREY + 1, -6, 7 * side, FLOOR + STOREY + 1, -6, rail);
        }
        // le passeur, a droite en sortant ; le contremaitre de la Mine, a gauche
        npc(-6, FLOOR + 1, 3, 180.0f, SpawnNpc.Role.RETURN, new BlockPos(-6, FLOOR + 4, 3));
        npc(6, FLOOR + 1, 3, 180.0f, SpawnNpc.Role.MINE, new BlockPos(6, FLOOR + 4, 3));
    }

    /**
     * Les services du portail et les tableaux de l'atrium : l'hotesse de la
     * recompense quotidienne et le gardien des departs, devant les deux
     * piles du portail ; au premier etage, deux panneaux noirs sur les piles
     * du milieu, devant lesquels flottent le classement du concours et le
     * profil du joueur.
     */
    private void services() {
        SpawnNpc.Role[] roles = {SpawnNpc.Role.DAILY, SpawnNpc.Role.PORTALS};
        for (int index = 0; index < 2; index++) {
            int x = index == 0 ? -9 : 9;
            npc(x, FLOOR + 1, CORE_SOUTH + 1, 0.0f, roles[index], new BlockPos(x, FLOOR + 4, CORE_SOUTH + 1));
            put(x, FLOOR + 3, CORE_SOUTH, accentFor(roles[index].service()));
            put(x, FLOOR, CORE_SOUTH + 2, lamp);
            fill(x, FLOOR + 9, -20, x, FLOOR + 12, -18, black);
        }
        labels.add(new Label(BOARD_CONTEST, "...", 0xFFFFFF, BOARD_SCALE));
        labels.add(new Label(BOARD_PROFILE, "...", 0xFFFFFF, BOARD_SCALE));
        label(new BlockPos(BOARD_CONTEST.getX(), FLOOR + 12, -19), "CONCOURS DE TRIXIUM", 0xC77DFF,
                1.1f);
        label(new BlockPos(BOARD_PROFILE.getX(), FLOOR + 12, -19), "TON PROFIL", 0xFAC400, 1.1f);
    }

    /**
     * Le decor : un tapis rouge de l'entree a l'atrium, des murs de tonneaux
     * dans les travees, deux bassins de brique dans la nef ; au premier etage
     * un salon (un ecran, des bancs) et deux bibliotheques ; au second, des
     * jardinieres et des bancs.
     */
    private void decor() {
        BlockState barrel = with(block("barrel"), "facing", "up");
        BlockState shelf = block("bookshelf");
        BlockState carpet = block("red_carpet");
        BlockState water = block("water");
        BlockState lily = block("lily_pad");
        BlockState table = with(rail, "type", "top");
        int first = FLOOR + STOREY;
        int second = FLOOR + 2 * STOREY;
        fill(-1, FLOOR + 1, -15, 1, FLOOR + 1, 6, carpet);
        for (int side = -1; side <= 1; side += 2) {
            // les tonneaux : un mur de reserve contre la masse haute, rythme de pilastres
            for (int z = -26; z <= -12; z++) {
                fill(11 * side, FLOOR + 1, z, 11 * side, FLOOR + 4, z, Math.floorMod(z, 5) == 4 ? rib : barrel);
                put(11 * side, FLOOR + 5, z, rib);
            }
            // le bassin : une margelle de brique, de l'eau, deux nenuphars
            for (int x = 9; x <= 14; x++) {
                for (int z = 0; z <= 3; z++) {
                    put(x * side, FLOOR + 1, z, x == 9 || x == 14 || z == 0 || z == 3 ? brick : water);
                }
            }
            put(11 * side, FLOOR + 2, 1, lily);
            put(13 * side, FLOOR + 2, 2, lily);
            // la bibliotheque du premier etage : deux rayonnages, une table, une jardiniere
            for (int row = 15; row <= 21; row += 6) {
                fill(row * side, first + 1, -12, row * side, first + 3, -6, shelf);
                fill(row * side, first + 4, -12, row * side, first + 4, -6, rail);
            }
            fill(18 * side, first + 1, -10, 18 * side, first + 1, -8, table);
            planter(25 * side, -10, first, 1);
            // le second etage : une jardiniere et son banc
            planter(15 * side, -11, second, 1);
            fill(13 * side, second + 1, -9, 16 * side, second + 1, -9, rail);
        }
        // le salon du premier etage : un ecran a mire, un banc devant
        fill(-3, first + 1, -2, 3, first + 4, -2, black);
        String[] bars = {"white_concrete", "yellow_concrete", "light_blue_concrete", "lime_concrete",
                "magenta_concrete"};
        for (int index = 0; index < bars.length; index++) {
            fill(index - 2, first + 2, -2, index - 2, first + 3, -2, block(bars[index]));
        }
        fill(-2, first + 1, -5, 2, first + 1, -5, rail);
        fill(-2, second + 1, -7, 2, second + 1, -7, rail);
    }

    /**
     * Un escalier d'un etage : sept marches de pierre taillee vers le centre
     * du batiment, pleines jusqu'au sol, entre deux limons massifs. La dalle
     * et les poutres du dessus sont ouvertes la ou la tete passerait ; la
     * tremie recoit un garde-corps.
     */
    private void stair(int side, int z1, int z2, int bottom, int base) {
        BlockState tread = with(block("stone_brick_stairs"), "facing", side > 0 ? "west" : "east");
        for (int step = 0; step < STOREY; step++) {
            int x = (bottom - step) * side;
            int level = base + step;
            for (int z = z1 - 1; z <= z2 + 1; z++) {
                if (z < z1 || z > z2) {
                    // le limon : un bloc plus haut que la marche
                    fill(x, base, z, x, level + 1, z, rib);
                    if (step >= 1) {
                        guard(x, base + 7, z);
                    }
                    continue;
                }
                if (step >= 2) {
                    carve(x, base + 5, z, x, base + 6, z);
                }
                if (step > 0) {
                    fill(x, base, z, x, level - 1, z, rib);
                }
                put(x, level, z, tread);
            }
        }
        for (int z = z1 - 1; z <= z2 + 1; z++) {
            guard((bottom - 1) * side, base + 7, z);
        }
        // en haut, le limon arrive a hauteur de garde-corps : il recoit sa main courante
        put((bottom - 6) * side, base + 8, z1 - 1, rail);
        put((bottom - 6) * side, base + 8, z2 + 1, rail);
    }

    /** Un garde-corps de pierre sous une main courante de bois, la ou il y a un sol et rien dessus. */
    private void guard(int x, int y, int z) {
        if (has(x, y - 1, z) && !has(x, y, z)) {
            put(x, y, z, rib);
            if (!has(x, y + 1, z)) {
                put(x, y + 1, z, rail);
            }
        }
    }

    /**
     * Le socle : deux bandes plantees au pied du premier gradin, en marches,
     * tenues par des murs de pierre qui en suivent la courbe. Elles
     * s'interrompent devant le porche et autour du pylone ; derriere, il n'y
     * en a qu'une.
     */
    private void base() {
        for (int x = -50; x <= 50; x++) {
            for (int z = -44; z <= 16; z++) {
                double distance = reach(0, x, z) - TIERS[0][2];
                // derriere le batiment, une seule bande : l'industrie a besoin de place
                if (distance <= 0.5d || distance > (z < -26 ? 4.5d : 8.5d) || !inPlaza(x, z)
                        || plaza(x, z) > 0.9d || Math.hypot(Math.abs(x) - 34, z + 39) < 7.0d) {
                    continue;
                }
                boolean porch = z > 0 && Math.abs(x) <= 11;
                boolean passage = x < 0 && z >= -22 && z <= -10;
                boolean cheek = (porch && Math.abs(x) == 11) || (passage && (z == -22 || z == -10))
                        || (distance > 4.5d && z == -26);
                if ((porch || passage) && !cheek) {
                    continue;
                }
                int height = distance <= 4.5d ? 2 : 1;
                boolean kerb = cheek || (distance > 3.5d && distance <= 4.5d) || distance > 7.5d;
                if (kerb) {
                    fill(x, FLOOR + 1, z, x, FLOOR + height, z, rib);
                    put(x, FLOOR + height + 1, z, half);
                    continue;
                }
                fill(x, FLOOR + 1, z, x, FLOOR + height, z, dirt);
                put(x, FLOOR + height, z, hash(x, 2, z) % 4 == 0 ? moss : grass);
                int roll = hash(x, 4, z) % 100;
                if (roll < 28) {
                    put(x, FLOOR + height + 1, z, roll < 17 ? bush : shrub);
                }
            }
        }
    }

    /** Les portes : l'entree, puis de chaque galerie vers sa terrasse, au sud et au bout. */
    private void doors() {
        carve(-4, FLOOR + 1, 5, 4, FLOOR + 5, 6);
        fill(-4, FLOOR, 5, 4, FLOOR, 6, darkConcrete);
        for (int side = -1; side <= 1; side += 2) {
            carve(9 * side, FLOOR + 8, 0, 10 * side, FLOOR + 10, 1);
            carve(29 * side, FLOOR + 8, -17, 30 * side, FLOOR + 10, -15);
            carve(5 * side, FLOOR + 15, -5, 6 * side, FLOOR + 17, -4);
            carve(21 * side, FLOOR + 15, -17, 22 * side, FLOOR + 17, -15);
        }
    }

    /** Le porche : deux voiles, une dalle epaisse qui sert de balcon a la premiere terrasse. */
    private void porch() {
        for (int side = -1; side <= 1; side += 2) {
            fill(8 * side, FLOOR + 1, 7, 8 * side, FLOOR + 6, 12, wall);
            fill(8 * side, FLOOR + 8, 8, 8 * side, FLOOR + 8, 12, rib);
            fill(8 * side, FLOOR + 9, 8, 8 * side, FLOOR + 9, 12, half);
            put(4 * side, FLOOR + 7, 10, lamp);
            put(6 * side, FLOOR, 9, lamp);
        }
        fill(-8, FLOOR + 7, 7, 8, FLOOR + 7, 12, edge);
        fill(-7, FLOOR + 6, 12, 7, FLOOR + 6, 12, rib);
        fill(-8, FLOOR + 8, 12, 8, FLOOR + 8, 12, rib);
        fill(-8, FLOOR + 9, 12, 8, FLOOR + 9, 12, half);
        carve(-7, FLOOR + 8, 7, 7, FLOOR + 9, 7);
        for (int side = -1; side <= 1; side += 2) {
            put(4 * side, FLOOR + 7, 10, lamp);
        }
        for (int x = -7; x <= 7; x++) {
            for (int z = 7; z <= 12; z++) {
                if (Math.abs(x) > 3) {
                    put(x, FLOOR, z, paving);
                }
            }
        }
        label(new BlockPos(0, FLOOR + 11, 13), HologramBlockEntity.BRAND, 0xEF3826, 5.0f);
    }

    /**
     * La verdure des terrasses : des buissons le long des garde-corps, cote
     * sud, et quelques epiceas — dont un qui pousse au milieu de l'anneau.
     */
    private void greenery() {
        for (int tier = 0; tier < TIERS.length; tier++) {
            int axis = TIERS[tier][0];
            int span = TIERS[tier][1] + TIERS[tier][2];
            int roof = FLOOR + TIERS[tier][3] + STOREY;
            for (int x = -span; x <= span; x++) {
                for (int z = axis - TIERS[tier][2] + 5; z <= axis + TIERS[tier][2]; z++) {
                    if (zone(tier, x, z) != SKIN || (tier == 0 && Math.abs(x) <= 9 && z > 0) || (tier == 2 && z < -8)
                            || (x < 0 && z >= -20 && z <= -12) || (x > 0 && Math.hypot(x - 35, z + 15) < 15.0d)) {
                        continue;
                    }
                    int roll = hash(x, roof, z) % 100;
                    if (roll < 38 && !has(x, roof + 1, z)) {
                        put(x, roof + 1, z, roll < 22 ? bush : shrub);
                        if (roll < 5) {
                            put(x, roof + 2, z, bush);
                        }
                    }
                }
            }
        }
        int[][] trees = {
                // x, z, niveau du toit au-dessus de FLOOR, hauteur
                {35, -15, 7, 10}, {-34, -4, 7, 6}, {-24, -6, 14, 5}, {25, -26, 14, 6}, {20, -21, 21, 5},
                {-20, -21, 21, 6}, {30, 0, 7, 5},
        };
        for (int[] tree : trees) {
            put(tree[0], FLOOR + tree[2], tree[1], moss);
            spruce(tree[0], FLOOR + tree[2] + 1, tree[1], tree[3]);
        }
    }

    /**
     * L'anneau : une galerie ronde au niveau du toit du deuxieme gradin, qui
     * deborde a l'est au-dessus de la premiere terrasse et du parvis, portee
     * par des pilotis.
     */
    private void ring() {
        int cx = 35;
        int cz = -15;
        int level = FLOOR + 2 * STOREY;
        double outer = 13.5d;
        double inner = 8.5d;
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                int x = cx + dx;
                int z = cz + dz;
                if (distance > outer || distance < inner || zone(2, x, z) >= SKIN) {
                    continue;
                }
                boolean lip = distance > outer - 1.0d || distance < inner + 1.0d;
                if (zone(1, x, z) != OUT) {
                    // sur le toit du gradin : rien a porter, il suffit d'ouvrir le garde-corps
                    if (!lip) {
                        carve(x, level + 1, z, x, level + 2, z);
                    }
                    continue;
                }
                put(x, level, z, lip ? rib : edge);
                if (lip) {
                    put(x, level - 1, z, wall);
                    put(x, level + 1, z, rib);
                    put(x, level + 2, z, half);
                }
            }
        }
        for (int step = 0; step < 12; step++) {
            double angle = Math.PI / 6 * step;
            int x = cx + (int) Math.round(Math.cos(angle) * 11.0d);
            int z = cz + (int) Math.round(Math.sin(angle) * 11.0d);
            if (zone(1, x, z) != OUT) {
                continue;
            }
            fill(x, zone(0, x, z) != OUT ? FLOOR + STOREY + 1 : FLOOR + 1, z, x, level - 1, z, wall);
            put(x, level, z, lamp);
        }
    }

    /**
     * Le pylone et ses trois passerelles : deux tubes fermes, fendus d'un
     * bandeau ouvert, vers les deux galeries ; un pont decouvert vers le toit
     * du troisieme gradin. Une echelle monte dans le pylone jusqu'au belvedere.
     */
    private void pylon() {
        int x1 = -49;
        int x2 = -41;
        int z1 = -19;
        int z2 = -13;
        int top = FLOOR + 44;
        for (int y = FLOOR + 1; y < top; y++) {
            boolean course = (y - FLOOR) % STOREY == 0;
            boolean open = y >= FLOOR + 40 && y <= FLOOR + 42;
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    boolean alongX = x == x1 || x == x2;
                    boolean alongZ = z == z1 || z == z2;
                    if (!alongX && !alongZ) {
                        carve(x, y, z, x, y, z);
                    } else if (!open || (alongX && alongZ)) {
                        put(x, y, z, course ? rib : wall);
                    }
                }
            }
        }
        fill(x1 - 1, top, z1 - 1, x2 + 1, top, z2 + 1, edge);
        fill(x1, top + 1, z1, x2, top + 1, z2, rib);
        put(-45, top - 1, -16, flood);
        fill(-45, top + 2, -16, -45, top + 8, -16, bars);
        put(-45, top + 9, -16, red);
        for (int level : new int[] {STOREY, 2 * STOREY, 3 * STOREY, 38}) {
            fill(x1 + 1, FLOOR + level, z1 + 1, x2 - 1, FLOOR + level, z2 - 1, edge);
            put(-45, FLOOR + level, -16, lamp);
        }
        fill(x1 + 1, FLOOR + 1, -16, x1 + 1, FLOOR + 38, -16, ladder);
        // des fentes de verre sur les faces nord et ouest
        for (int y = FLOOR + 3; y <= FLOOR + 36; y++) {
            if ((y - FLOOR) % STOREY == 0) {
                continue;
            }
            put(-45, y, z1, window);
            put(x1, y, -18, window);
            put(x1, y, -14, window);
        }
        // des pilastres sur les faces nord et sud
        for (int x = x1; x <= x2; x += 2) {
            fill(x, FLOOR + 1, z2 + 1, x, top - 1, z2 + 1, wall);
            fill(x, FLOOR + 1, z1 - 1, x, top - 1, z1 - 1, wall);
        }
        int[] levels = {STOREY, 2 * STOREY, 3 * STOREY};
        int[] ends = {-31, -23, -23};
        int[] passage = {-35, -27, 0};
        for (int index = 0; index < 3; index++) {
            int level = FLOOR + levels[index];
            carve(x2, level + 1, -17, x2, level + 3, -15);
            for (int x = x2 + 1; x <= ends[index]; x++) {
                for (int z = z1; z <= z2; z++) {
                    boolean side = z == z1 || z == z2;
                    if (!has(x, level, z)) {
                        put(x, level, z, side ? rib : edge);
                    }
                    if (index == 2) {
                        if (side) {
                            put(x, level + 1, z, rib);
                        } else {
                            carve(x, level + 1, z, x, level + 2, z);
                        }
                        continue;
                    }
                    carve(x, level + 1, z, x, level + 4, z);
                    if (side) {
                        // la ou la passerelle coupe une terrasse, on passe dessous
                        if (x != passage[index] && x != passage[index] + 1) {
                            put(x, level + 1, z, rib);
                        }
                        put(x, level + 4, z, wall);
                    }
                    put(x, level + 5, z, side ? rib : edge);
                }
            }
            if (index < 2) {
                put(x2 + 4, level + 5, -16, lamp);
                put(ends[index] - 2, level + 5, -16, lamp);
            }
        }
        // l'entree du pylone, au pied
        carve(x2, FLOOR + 1, -17, x2, FLOOR + 3, -15);
        // le signe : une dalle debout au bout des passerelles, face a l'arrivee
        fill(-37, FLOOR + STOREY + 1, -12, -31, FLOOR + 27, -11, wall);
        fill(-37, FLOOR + 27, -12, -31, FLOOR + 27, -11, rib);
        carve(-35, FLOOR + STOREY + 1, -12, -34, FLOOR + STOREY + 3, -11);
        String[] glyph = {"XXXX.", "X...X", "X...X", "X...X", "X...X", "X...X", "XXXX."};
        for (int row = 0; row < glyph.length; row++) {
            for (int column = 0; column < 5; column++) {
                if (glyph[row].charAt(column) == 'X') {
                    put(-36 + column, FLOOR + 24 - row, -11, white);
                }
            }
        }
    }

    /** L'industrie, derriere le batiment : deux cheminees qui fument, deux cuves, les tuyaux qui les relient. */
    private void industry() {
        for (int side = -1; side <= 1; side += 2) {
            int cx = 34 * side;
            int cz = -39;
            cylinder(cx, cz, FLOOR + 1, FLOOR + 40, 3.0d, true, concrete);
            cylinder(cx, cz, FLOOR + 1, FLOOR + 2, 3.6d, true, steel);
            cylinder(cx, cz, FLOOR + 33, FLOOR + 35, 3.0d, true, red);
            cylinder(cx, cz, FLOOR + 36, FLOOR + 37, 3.0d, true, white);
            cylinder(cx, cz, FLOOR + 38, FLOOR + 38, 3.0d, false, block("hay_block"));
            put(cx, FLOOR + 39, cz, with(with(block("campfire"), "lit", "true"), "signal_fire", "true"));
            // la cuve
            int tx = 22 * side;
            int tz = -45;
            cylinder(tx, tz, FLOOR + 1, FLOOR + 6, 2.6d, false, white);
            cylinder(tx, tz, FLOOR + 3, FLOOR + 3, 2.6d, true, darkConcrete);
            cylinder(tx, tz, FLOOR + 7, FLOOR + 7, 1.6d, false, iron);
            // le tuyau : de la cuve vers la cheminee
            fill(tx, FLOOR + 8, tz, tx, FLOOR + 9, tz, pipe);
            fill(tx, FLOOR + 9, tz, tx, FLOOR + 9, cz, pipe);
            fill(tx, FLOOR + 9, cz, cx - 3 * side, FLOOR + 9, cz, pipe);
            put(tx, FLOOR + 9, cz, iron);
            put(tx + 6 * side, FLOOR + 9, cz, iron);
            fill(tx, FLOOR + 1, cz, tx, FLOOR + 8, cz, post);
        }
    }

    // -- Le village -------------------------------------------------------------------------

    /** A augmenter des que ce qui est pose sur le village change : le spawn est reconstruit. */
    static final int VILLAGE_VERSION = 3;
    /** Le niveau de la place du village, son pave : on y marche un bloc au-dessus. */
    static final int SQUARE = FLOOR + 5;
    /**
     * Le centre de la place ronde : le pied du Grand cristal. L'arrivee et le ponton du sud sont sur
     * son axe.
     */
    static final int ALLEY_X = 84;
    static final int PLAZA_Z = 48;
    /** Les cercles de la place : le bassin, le disque de pierre, son liseret, les Ateliers, le pave. */
    private static final double POOL_R = 4.5;
    private static final double STONE_R = 20.5;
    private static final double BAND_R = 22.5;
    private static final double PAD_R = 24.0;
    private static final double PLAZA_R = 30.5;
    /** Les ancres des chaines du cristal : a neuf blocs du pied, aux quatre points cardinaux (son rendu). */
    private static final int ANCHOR = 9;
    /** Le pied du cristal : sur un socle au milieu du bassin, un bloc au-dessus du pave. */
    private static final int CRYSTAL_Y = SQUARE + 2;
    /** Le debarcadere, au sud du cercle : on y arrive tourne vers le cristal ; le ponton part de son bout. */
    static final int ARRIVAL_Z = 80;
    private static final int LANDING_X1 = 76;
    private static final int LANDING_X2 = 92;
    private static final int LANDING_Z1 = 78;
    private static final int LANDING_Z2 = 87;
    /** La halle des box : au nord-est de la place, taillee dans la pente, ouverte au sud. */
    private static final int HALL_X1 = 92;
    private static final int HALL_X2 = 112;
    private static final int HALL_Z1 = 6;
    private static final int HALL_Z2 = 19;
    private static final int HALL_CX = (HALL_X1 + HALL_X2) / 2;
    /** Les box : trois de chaque cote de la halle, a ces z. */
    private static final int[] HALL_BOXES = {HALL_Z1 + 3, HALL_Z1 + 7, HALL_Z1 + 11};
    /** L'autel des offrandes : au nord, entre la taverne et la place. */
    private static final int ALTAR_CX = 84;
    private static final int ALTAR_CZ = 13;
    /** Le bastion du sud-ouest, au-dessus des champs : la Fonderie ancestrale. */
    private static final int BASTION_X = 58;
    private static final int BASTION_Z = 76;
    /** Le jardin du sud-est, taille dans la pente : l'ascenseur des grottes, en decembre le sapin. */
    static final int GARDEN_X = 100;
    static final int GARDEN_Z = 81;
    /** La carte du monde du village : au sud de l'ile, au bout du ponton. */
    private static final int VILLAGE_MAP_Z = 140;
    /** Le rayon du terraforming autour du centre de la place : au-dela, le village reste tel quel. */
    private static final int REACH = 58;
    /** Sur cette distance d'un replat, une pente plus haute est rabattue : un mur de trois, puis un talus. */
    private static final int BAND = 10;

    /** L'ascenseur des grottes, dans le jardin du sud-est, pres du debarcadere. */
    static final BlockPos VILLAGE_ELEVATOR = new BlockPos(95, SQUARE + 1, 77);

    static final Layout VILLAGE = new Layout(ALLEY_X + 0.5d, SQUARE + 1.0d, ARRIVAL_Z + 0.5d, 180.0f,
            new BlockPos(HALL_CX - 5, SQUARE + 4, HALL_Z1 + 3), new BlockPos(HALL_CX + 5, SQUARE + 4, HALL_Z1 + 3),
            ALLEY_X, VILLAGE_MAP_Z, SQUARE, VILLAGE_ELEVATOR);

    /**
     * Ce qui se pose sur le village recopie ({@link SpawnVillage}) : la place ronde du Grand cristal,
     * sur le pre au sud-est de la taverne. Au milieu, le cristal au-dessus de son bassin, ses ancres,
     * un disque de pierre et les huit Ateliers des maitrises en cercle ; autour, un anneau de pave,
     * les etals du commerce (ouest) et de la carriere (est). Le terrain est remodele autour : la
     * halle des box taillee dans la pente au nord-est, l'autel des offrandes au nord, la Fonderie
     * ancestrale sur un bastion au sud-ouest, un jardin taille au sud-est (l'ascenseur), le
     * debarcadere au sud et le ponton jusqu'a la carte du monde ; des murs, des talus, des escaliers.
     *
     * <p>Le terrain est lu dans le monde : ce plan se tire une fois le village pose.
     */
    static Plan village(int[][] mosaic, ServerLevel world) {
        SpawnBuilder builder = new SpawnBuilder();
        builder.world = world;
        builder.solidCarve = true;
        builder.medieval();
        builder.terrain();
        builder.roundPlaza();
        builder.hall();
        int up = SQUARE - FLOOR;
        // les services de l'ancien parvis, tels quels, autour de la place
        builder.at(ALTAR_CX - ALTAR_X, up, ALTAR_CZ - ALTAR_Z);
        builder.altar(0.0f);
        builder.at(BASTION_X - FOUNDRY_X, up, BASTION_Z - FOUNDRY_Z);
        builder.foundry();
        // la planque du receleur : sous le pave du sud-ouest de la place, sa trappe dans le pave
        builder.at(68, up, 25);
        builder.blackMarket();
        builder.at(0, 0, 0);
        builder.stalls();
        builder.arrival();
        builder.villageLamps();
        builder.exits();
        MapSite site = site(mosaic, VILLAGE);
        builder.boardwalk(site);
        builder.worldMap(site, mosaic, false);
        builder.at(0, 0, 0);
        builder.elevator(VILLAGE_ELEVATOR);
        builder.checkNpcs();
        return new Plan(builder.blocks, builder.labels, builder.npcs);
    }

    /**
     * L'ascenseur des grottes de la V13 ({@code MinerElevatorManager}) : une cage ouverte de 3 x 3, ou
     * l'on entre par n'importe quel cote, quatre montants de barreaux, un toit de dalles, une lanterne
     * dessous et son enseigne. Y rester une seconde, c'est descendre aux Grottes de Fallendor
     * ({@code fallendor/Elevator}).
     *
     * @param at le milieu de la cage, la ou l'on marche
     */
    private void elevator(BlockPos at) {
        int cx = at.getX();
        int y = at.getY();
        int cz = at.getZ();
        BlockState floor = block("polished_deepslate");
        BlockState core = block("chiseled_polished_blackstone");
        BlockState rim = block("polished_blackstone_bricks");
        BlockState bars = block("iron_bars");
        BlockState slab = with(block("polished_deepslate_slab"), "type", "bottom");
        carve(cx - 2, y, cz - 2, cx + 2, y + 4, cz + 2);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean inside = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
                put(cx + dx, y - 1, cz + dz, dx == 0 && dz == 0 ? core : inside ? floor : rim);
                put(cx + dx, y + 4, cz + dz, slab);
            }
        }
        for (int dx = -2; dx <= 2; dx += 4) {
            for (int dz = -2; dz <= 2; dz += 4) {
                fill(cx + dx, y, cz + dz, cx + dx, y + 3, cz + dz, bars);
            }
        }
        put(cx, y + 3, cz, lantern);
        // l'enseigne au-dessus du toit ; sous un plafond (la galerie de la nef), son seul titre
        if (has(cx, y + 6, cz)) {
            label(new BlockPos(cx, y + 5, cz), "ASCENSEUR", 0xFFFFFF, 1.2f);
        } else {
            label(new BlockPos(cx, y + 6, cz), "ASCENSEUR", 0xFFFFFF, 1.2f);
            label(new BlockPos(cx, y + 5, cz), "Grottes de Fallendor", 0x5FD8E8, 0.7f);
        }
    }

    /** Le village : la pierre, le bois et les lanternes au lieu du beton, de l'acier et des lampes. */
    private void medieval() {
        steel = block("stone_bricks");
        concrete = block("polished_andesite");
        darkConcrete = block("cobblestone");
        black = block("polished_blackstone");
        yellow = block("yellow_terracotta");
        post = block("spruce_fence");
        lamp = with(block("lantern"), "hanging", "false");
    }

    /**
     * Le sol naturel sous ce point : le premier bloc plein en descendant, qui ne soit ni un tronc
     * ni du feuillage. Lu dans le monde (le village vient d'y etre pose).
     */
    private int ground(int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = SQUARE + 30; y >= SQUARE - 40; y--) {
            BlockState state = world.getBlockState(pos.set(x, y, z));
            if (state.isSolidRender() && !state.is(net.minecraft.tags.BlockTags.LOGS)) {
                return y;
            }
        }
        return SQUARE - 40;
    }

    /** Vide cette colonne, de {@code from} a {@code to} : ce que le monde y a, et ce que le plan y a mis. */
    private void clearColumn(int x, int z, int from, int to) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = from; y <= to; y++) {
            if (!world.getBlockState(pos.set(x, y, z)).isAir() || has(x, y, z)) {
                put(x, y, z, Blocks.AIR.defaultBlockState());
            }
        }
    }

    /** Abat les arbres de cette colonne (troncs, feuillage, plantes), de {@code from} a {@code to}. */
    private void clearTrees(int x, int z, int from, int to) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = from; y <= to; y++) {
            BlockState state = world.getBlockState(pos.set(x, y, z));
            if (state.is(net.minecraft.tags.BlockTags.LOGS) || state.is(net.minecraft.tags.BlockTags.LEAVES)
                    || state.getBlock() instanceof net.minecraft.world.level.block.VegetationBlock) {
                put(x, y, z, Blocks.AIR.defaultBlockState());
            }
        }
    }

    /**
     * Les abords de ce qui se pose sur le village : la place, ses cours et ses talus, le ponton
     * jusqu'au bord de l'ile. La roche y est recopiee pleine ({@link SpawnVillage}) : on y creuse.
     */
    static boolean worked(int x, int z) {
        return Math.hypot(x - ALLEY_X, z - PLAZA_Z) <= REACH + 4
                || Math.abs(x - ALLEY_X) <= 10 && z >= PLAZA_Z && z <= LANDING_Z2 + 50;
    }

    // -- Le terraforming -------------------------------------------------------------------

    /** Les replats : la place, le debarcadere, les cours, le jardin, le bastion, le chemin de la taverne. */
    private static final int OPEN = 0;
    private static final int PLAZA = 1;
    private static final int LANDING = 2;
    private static final int COURT = 3;
    private static final int GARDEN = 4;
    private static final int BASTION = 5;
    private static final int PATH = 6;
    /** Hors de l'ile, ou trop pres de son bord : on n'y touche pas. */
    private static final int NO_GROUND = Integer.MIN_VALUE;

    /** Le replat de ce point, ou {@link #OPEN} : tous sont au niveau de la place. */
    private static int flat(int x, int z) {
        if (Math.hypot(x - ALLEY_X, z - PLAZA_Z) <= PLAZA_R) {
            return PLAZA;
        }
        if (x >= LANDING_X1 && x <= LANDING_X2 && z >= LANDING_Z1 && z <= LANDING_Z2) {
            return LANDING;
        }
        if (x >= 55 && x <= 61 && z >= 60 && z <= 66) {
            // le palier de la sortie de l'ouest
            return LANDING;
        }
        if (Math.hypot(x - GARDEN_X, z - GARDEN_Z) <= 8.5d) {
            return GARDEN;
        }
        if (Math.hypot(x - BASTION_X, z - BASTION_Z) <= 8.5d) {
            return BASTION;
        }
        if (Math.hypot(x - ALTAR_CX, z - ALTAR_CZ) <= 7.5d || x >= 90 && x <= 114 && z >= 4 && z <= 28) {
            return COURT;
        }
        if (x >= 62 && x <= 67 && z >= 13 && z <= 22) {
            return PATH;
        }
        return OPEN;
    }

    /** Un sol que le terraforming remue : terre, herbe, pierre, sable, gravier, chemins. */
    private static boolean soil(BlockState state) {
        return fr.atraxterra.dohy.util.Soils.earth(state) || state.is(Blocks.STONE) || state.is(Blocks.ANDESITE)
                || state.is(Blocks.DIORITE) || state.is(Blocks.GRANITE) || state.is(Blocks.TUFF)
                || state.is(Blocks.DEEPSLATE) || state.is(Blocks.CALCITE) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.SAND) || state.is(Blocks.CLAY) || state.is(Blocks.DIRT_PATH)
                || state.is(Blocks.FARMLAND) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.SNOW_BLOCK);
    }

    /** Ce qui pousse ou repose sur le sol : on le traverse pour trouver le sol. */
    private static boolean growth(BlockState state) {
        return state.isAir() || state.is(net.minecraft.tags.BlockTags.LOGS)
                || state.is(net.minecraft.tags.BlockTags.LEAVES)
                || state.getBlock() instanceof net.minecraft.world.level.block.VegetationBlock
                || state.is(Blocks.SNOW) || state.is(Blocks.VINE);
    }

    /**
     * Le sol naturel d'une colonne, lu dans le monde, et s'il porte une construction du village (une
     * maison, une route pavee, un muret) ou de l'eau : {@code {sol, 1 si construit}}.
     */
    private int[] column(int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean built = false;
        for (int y = SQUARE + 40; y >= SQUARE - 40; y--) {
            BlockState state = world.getBlockState(pos.set(x, y, z));
            if (!state.getFluidState().isEmpty()) {
                built = true;
            } else if (soil(state)) {
                return new int[] {y, built ? 1 : 0};
            } else if (!growth(state)) {
                built = true;
            }
        }
        return new int[] {NO_GROUND, 1};
    }

    /**
     * Le terrain autour de la place ronde. Chaque colonne a un niveau voulu : les replats (la place,
     * le debarcadere, les cours, le jardin, le bastion, le chemin de la taverne) au niveau de la
     * place ; autour, la pente plus haute est rabattue sur {@link #BAND} blocs (trois blocs de mur
     * au pied, puis un talus d'herbe a un pour un) ; plus bas que le replat, rien ne bouge et c'est
     * le replat qui se tient par un mur. Ce que porte le village (maisons, routes, l'eau) et deux
     * blocs autour ne bougent pas, et rien a moins de trois blocs du bord de l'ile.
     *
     * <p>Ensuite : la terre sous un replat, l'herbe sur un talus, et partout ou le niveau tombe de
     * deux blocs ou plus, un mur de pierre de taille ; au bord d'un replat qui domine, un muret.
     */
    private void terrain() {
        int size = 2 * REACH + 1;
        int cells = size * size;
        int[] ground = new int[cells];
        boolean[] built = new boolean[cells];
        boolean[] kept = new boolean[cells];
        int[] kind = new int[cells];
        for (int i = 0; i < cells; i++) {
            int x = ALLEY_X - REACH + i % size;
            int z = PLAZA_Z - REACH + i / size;
            kind[i] = flat(x, z);
            boolean edge = false;
            for (int dx = -3; dx <= 3 && !edge; dx += 3) {
                for (int dz = -3; dz <= 3 && !edge; dz += 3) {
                    edge = !SpawnVillage.onIsland(x + dx, z + dz);
                }
            }
            if (edge && kind[i] == OPEN) {
                ground[i] = NO_GROUND;
                continue;
            }
            int[] read = column(x, z);
            ground[i] = read[0];
            built[i] = read[1] == 1;
        }
        // ce que porte le village, et deux blocs autour, hors des replats
        for (int i = 0; i < cells; i++) {
            if (!built[i] || ground[i] == NO_GROUND) {
                continue;
            }
            int x = i % size;
            int z = i / size;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    int nx = x + dx;
                    int nz = z + dz;
                    if (nx >= 0 && nz >= 0 && nx < size && nz < size && kind[nz * size + nx] == OPEN) {
                        kept[nz * size + nx] = true;
                    }
                }
            }
        }
        // la distance au replat le plus proche (chanfrein, deux passes)
        float[] distance = new float[cells];
        java.util.Arrays.fill(distance, Float.MAX_VALUE);
        for (int i = 0; i < cells; i++) {
            if (kind[i] != OPEN) {
                distance[i] = 0.0f;
            }
        }
        float diagonal = (float) Math.sqrt(2.0d);
        int[][] forward = {{-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
        for (int pass = 0; pass < 2; pass++) {
            int sign = pass == 0 ? 1 : -1;
            for (int step = 0; step < cells; step++) {
                int i = pass == 0 ? step : cells - 1 - step;
                int x = i % size;
                int z = i / size;
                for (int[] offset : forward) {
                    int nx = x + offset[0] * sign;
                    int nz = z + offset[1] * sign;
                    if (nx < 0 || nz < 0 || nx >= size || nz >= size) {
                        continue;
                    }
                    float candidate = distance[nz * size + nx] + (offset[0] != 0 && offset[1] != 0 ? diagonal : 1.0f);
                    if (candidate < distance[i]) {
                        distance[i] = candidate;
                    }
                }
            }
        }
        // le niveau voulu
        int[] target = new int[cells];
        for (int i = 0; i < cells; i++) {
            int g = ground[i];
            if (kind[i] != OPEN) {
                target[i] = SQUARE;
            } else if (g == NO_GROUND || kept[i] || distance[i] > BAND || g <= SQUARE + 1) {
                target[i] = g;
            } else {
                target[i] = Math.min(g, SQUARE + 2 + (int) Math.ceil(0.9d * distance[i]));
            }
        }
        // la terre, l'herbe, et ce qui se dressait au-dessus
        for (int i = 0; i < cells; i++) {
            int g = ground[i];
            if (g == NO_GROUND || kind[i] == OPEN && target[i] == g) {
                continue;
            }
            int x = ALLEY_X - REACH + i % size;
            int z = PLAZA_Z - REACH + i / size;
            int t = target[i];
            for (int y = g + 1; y < t; y++) {
                put(x, y, z, dirt);
            }
            put(x, t, z, surface(kind[i], x, z));
            clearColumn(x, z, t + 1, Math.max(t, g) + 32);
        }
        // les murs : ou le niveau tombe de deux blocs ou plus ; au bord d'un replat qui domine, un muret
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int i = 0; i < cells; i++) {
            if (ground[i] == NO_GROUND) {
                continue;
            }
            int x = i % size;
            int z = i / size;
            boolean changed = kind[i] != OPEN || target[i] != ground[i];
            int low = Integer.MAX_VALUE;
            for (int[] side : sides) {
                int nx = x + side[0];
                int nz = z + side[1];
                if (nx < 0 || nz < 0 || nx >= size || nz >= size || ground[nz * size + nx] == NO_GROUND) {
                    continue;
                }
                int j = nz * size + nx;
                boolean near = changed || kind[j] != OPEN || target[j] != ground[j];
                if (near && target[i] - target[j] >= 2) {
                    low = Math.min(low, target[j]);
                }
            }
            if (low == Integer.MAX_VALUE) {
                continue;
            }
            int wx = ALLEY_X - REACH + x;
            int wz = PLAZA_Z - REACH + z;
            // le dessus d'un replat garde son pave ; sous une route, le mur porte la route
            int top = kind[i] != OPEN ? target[i] - 1 : target[i];
            for (int y = low + 1; y <= top; y++) {
                put(wx, y, wz, masonry(wx, y, wz));
            }
            if (kind[i] != OPEN && !opening(wx, wz)) {
                put(wx, target[i] + 1, wz, lowWall);
            }
        }
        // les arbres dont le feuillage pendrait sans son tronc, autour de ce qui a bouge
        for (int i = 0; i < cells; i++) {
            if (ground[i] == NO_GROUND || kind[i] != OPEN || target[i] != ground[i]) {
                continue;
            }
            int x = i % size;
            int z = i / size;
            boolean close = false;
            for (int dx = -4; dx <= 4 && !close; dx++) {
                for (int dz = -4; dz <= 4 && !close; dz++) {
                    int nx = x + dx;
                    int nz = z + dz;
                    if (nx >= 0 && nz >= 0 && nx < size && nz < size) {
                        int j = nz * size + nx;
                        close = ground[j] != NO_GROUND && (kind[j] != OPEN || target[j] != ground[j]);
                    }
                }
            }
            if (close) {
                clearTrees(ALLEY_X - REACH + x, PLAZA_Z - REACH + z, ground[i] + 1, ground[i] + 40);
            }
        }
        // des epiceas sur les talus, loin des murs
        for (int i = 0; i < cells; i++) {
            if (kind[i] != OPEN || ground[i] == NO_GROUND || target[i] == ground[i]
                    || target[i] < SQUARE + 4 || distance[i] < 3.0f) {
                continue;
            }
            int wx = ALLEY_X - REACH + i % size;
            int wz = PLAZA_Z - REACH + i / size;
            int roll = hash(wx, 7, wz);
            if (roll % 23 == 0) {
                spruce(wx, target[i] + 1, wz, 7 + roll % 4);
            }
        }
    }

    /** Le dessus d'une colonne remuee : le pave d'un replat, l'herbe d'un talus ou du jardin. */
    private BlockState surface(int kind, int x, int z) {
        int roll = hash(x, 23, z) % 100;
        return switch (kind) {
            case PLAZA, LANDING -> roll < 70 ? mudBricks : packedMud;
            case COURT -> roll < 46 ? cobble : roll < 64 ? rib : roll < 78 ? andesite : roll < 90 ? mossyCobble
                    : crackedBricks;
            case BASTION -> roll < 60 ? rib : roll < 80 ? mossyBricks : crackedBricks;
            case PATH -> roll < 45 ? block("dirt_path") : roll < 75 ? block("gravel") : coarse;
            default -> grass;
        };
    }

    /** Un bloc de mur : de la pierre de taille, un peu de mousse, quelques fentes, quelques moellons. */
    private BlockState masonry(int x, int y, int z) {
        int roll = hash(x, y, z) % 100;
        return roll < 58 ? rib : roll < 78 ? mossyBricks : roll < 90 ? crackedBricks : cobble;
    }

    /** Les passages dans le muret : l'escalier de l'ouest, le ponton du sud. */
    private static boolean opening(int x, int z) {
        return x <= 56 && z >= 61 && z <= 65
                || z >= LANDING_Z2 && Math.abs(x - ALLEY_X) <= 3;
    }

    private final BlockState mudBricks = block("mud_bricks");
    private final BlockState packedMud = block("packed_mud");
    private final BlockState mossyBricks = block("mossy_stone_bricks");
    private final BlockState crackedBricks = block("cracked_stone_bricks");
    private final BlockState mossyCobble = block("mossy_cobblestone");

    // -- La place ronde --------------------------------------------------------------------

    /**
     * La place ronde, comme celle du jeu dont le mod s'inspire : au milieu, le Grand cristal sur un
     * socle au-dessus d'un bassin a deux paliers, borde de bleu ; ses quatre ancres sur des socles de
     * pierre a neuf blocs ; un disque de pierre grise en anneaux ; un liseret de pierre lisse ; les
     * huit Ateliers des maitrises sur leurs estrades a tapis bleu, tournes vers le cristal ; un
     * anneau de pave de boue.
     */
    private void roundPlaza() {
        BlockState rimIn = block("light_blue_concrete");
        BlockState rimOut = block("blue_concrete");
        BlockState floor = block("dark_prismarine");
        BlockState water = Blocks.WATER.defaultBlockState();
        BlockState chiseled = block("chiseled_stone_bricks");
        int reach = (int) Math.ceil(PLAZA_R);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz);
                if (r > PLAZA_R) {
                    continue;
                }
                int x = ALLEY_X + dx;
                int z = PLAZA_Z + dz;
                if (r <= POOL_R) {
                    // le bassin : trois blocs d'eau au milieu, deux au bord
                    int bottom = r <= 2.5d ? SQUARE - 3 : SQUARE - 2;
                    put(x, bottom, z, floor);
                    fill(x, bottom + 1, z, x, SQUARE, z, water);
                    continue;
                }
                BlockState top;
                if (r <= POOL_R + 1.0d) {
                    top = rimIn;
                } else if (r <= POOL_R + 2.0d) {
                    top = rimOut;
                } else if (r <= STONE_R) {
                    top = stoneRing(x, z, r);
                } else if (r <= BAND_R - 0.7d) {
                    top = edge;
                } else if (r <= BAND_R || r > PLAZA_R - 0.7d) {
                    top = rib;
                } else {
                    top = hash(x, 19, z) % 100 < 70 ? mudBricks : packedMud;
                }
                put(x, SQUARE, z, top);
            }
        }
        // le socle du cristal, au milieu du bassin, et le cristal dessus
        fill(ALLEY_X, SQUARE - 3, PLAZA_Z, ALLEY_X, CRYSTAL_Y - 1, PLAZA_Z, chiseled);
        put(ALLEY_X, CRYSTAL_Y, PLAZA_Z, fr.atraxterra.dohy.palamod.yggdrasil.PalaYggdrasil.CRYSTAL.get()
                .defaultBlockState().setValue(fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilCrystalBlock.FACING,
                        Direction.WEST));
        label(new BlockPos(ALLEY_X, CRYSTAL_Y + 12, PLAZA_Z), "GRAND CRISTAL D'ARCANIUM", 0xB98BFF, 1.6f);
        label(new BlockPos(ALLEY_X, CRYSTAL_Y + 11, PLAZA_Z),
                "Chaque gemme depensee le charge ; plein, il s'eveille", 0xFAC400, 0.8f);
        // les socles des ancres : les chaines du cristal y descendent
        int[][] anchors = {{ANCHOR, 0}, {-ANCHOR, 0}, {0, ANCHOR}, {0, -ANCHOR}};
        for (int[] anchor : anchors) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    put(ALLEY_X + anchor[0] + dx, SQUARE + 1, PLAZA_Z + anchor[1] + dz,
                            dx == 0 && dz == 0 ? chiseled : paving);
                }
            }
        }
        // les huit Ateliers des maitrises, en cercle entre le disque et le pave
        for (int k = 0; k < 8; k++) {
            double angle = Math.toRadians(22.5d + 45.0d * k);
            int x = ALLEY_X + (int) Math.round(PAD_R * Math.cos(angle));
            int z = PLAZA_Z + (int) Math.round(PAD_R * Math.sin(angle));
            atelier(x, z);
        }
    }

    /** Le disque de pierre : de l'andesite polie autour du bassin, puis des anneaux de tuf et de pierre. */
    private BlockState stoneRing(int x, int z, double r) {
        int roll = hash(x, 31, z) % 100;
        if (Math.abs(r - 12.5d) < 0.5d) {
            return polishedTuff;
        }
        if (Math.abs(r - 16.5d) < 0.5d) {
            return tuffBricks;
        }
        if (r <= POOL_R + 4.0d) {
            return roll < 70 ? paving : andesite;
        }
        if (r <= 12.5d) {
            return roll < 55 ? tuff : roll < 85 ? andesite : polishedTuff;
        }
        if (r <= 16.5d) {
            return roll < 50 ? polishedTuff : roll < 82 ? tuff : tuffBricks;
        }
        return roll < 45 ? andesite : roll < 75 ? stone : roll < 92 ? tuff : cobble;
    }

    private final BlockState polishedTuff = block("polished_tuff");
    private final BlockState tuffBricks = block("tuff_bricks");

    /**
     * Un Atelier des maitrises sur son estrade : cinq sur cinq de chene noir, un tapis bleu borde de
     * bleu fonce, l'atelier au milieu tourne vers le cristal, son enseigne au-dessus.
     */
    private void atelier(int cx, int cz) {
        BlockState stage = block("dark_oak_planks");
        BlockState border = block("blue_carpet");
        BlockState inner = block("light_blue_carpet");
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                put(cx + dx, SQUARE + 1, cz + dz, stage);
                put(cx + dx, SQUARE + 2, cz + dz, Math.abs(dx) == 2 || Math.abs(dz) == 2 ? border : inner);
            }
        }
        int tx = ALLEY_X - cx;
        int tz = PLAZA_Z - cz;
        Direction toward = Math.abs(tx) > Math.abs(tz) ? (tx > 0 ? Direction.EAST : Direction.WEST)
                : (tz > 0 ? Direction.SOUTH : Direction.NORTH);
        put(cx, SQUARE + 2, cz, fr.atraxterra.dohy.palamod.yggdrasil.PalaYggdrasil.SEAT.get().defaultBlockState()
                .setValue(fr.atraxterra.dohy.palamod.yggdrasil.YggdrasilSeatBlock.FACING, toward));
        label(new BlockPos(cx, SQUARE + 5, cz), "ATELIER DES MAITRISES", 0xB98BFF, 0.7f);
    }

    /** Un reverbere de la place : trois blocs de muret de pierre noire, une lanterne dessus. */
    private void ironLamp(int x, int z) {
        BlockState iron = block("polished_blackstone_wall");
        fill(x, SQUARE + 1, z, x, SQUARE + 3, z, iron);
        put(x, SQUARE + 4, z, lamp);
    }

    private void villageLamps() {
        // le long de l'allee du sud, par paires : en decembre, les guirlandes de Noel s'y accrochent
        for (int z = 64; z <= 76; z += 6) {
            ironLamp(ALLEY_X - 4, z);
            ironLamp(ALLEY_X + 4, z);
        }
        // sur l'anneau, aux diagonales ; aux coins du debarcadere, dans le jardin et la cour de la halle
        int[][] spots = {{105, 69}, {63, 69}, {63, 27}, {105, 27}, {LANDING_X1, LANDING_Z2}, {LANDING_X2, LANDING_Z2},
                {GARDEN_X + 5, GARDEN_Z - 6}, {GARDEN_X - 4, GARDEN_Z + 7}, {HALL_X1 - 1, HALL_Z2 + 4},
                {HALL_X2 + 1, HALL_Z2 + 4}};
        for (int[] spot : spots) {
            ironLamp(spot[0], spot[1]);
        }
    }

    /**
     * Les sorties : a l'ouest, un escalier descend vers la route et les champs ; au nord-est, un
     * escalier monte de la cour de la halle au chemin de l'est. Au nord-ouest, le chemin de la taverne
     * est de plain-pied.
     */
    private void exits() {
        steps(55, 61, 55, 65, -1, 0);
        steps(114, 20, 114, 22, 1, 0);
    }

    /**
     * Un escalier depuis le bord de la place ({@code x1..x2}, {@code z1..z2}), vers l'exterieur
     * ({@code dx}, {@code dz}) : il descend vers un pre plus bas, ou monte dans un pre plus haut
     * entre deux joues de pierre, une marche par bloc, jusqu'a rejoindre le sol.
     */
    private void steps(int x1, int z1, int x2, int z2, int dx, int dz) {
        String out = dx > 0 ? "east" : dx < 0 ? "west" : dz > 0 ? "south" : "north";
        String in = dx > 0 ? "west" : dx < 0 ? "east" : dz > 0 ? "north" : "south";
        int total = 0;
        int count = 0;
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                total += ground(x + dx, z + dz);
                count++;
            }
        }
        boolean down = total / count < SQUARE;
        BlockState stair = with(block("stone_brick_stairs"), "facing", down ? in : out);
        for (int i = 1; i <= 12; i++) {
            boolean any = false;
            for (int x = x1; x <= x2; x++) {
                for (int z = z1; z <= z2; z++) {
                    int sx = x + dx * i;
                    int sz = z + dz * i;
                    int ground = ground(sx, sz);
                    int tread = down ? SQUARE - i : SQUARE + i;
                    if (down ? tread <= ground : tread >= ground) {
                        continue;
                    }
                    any = true;
                    if (down) {
                        fill(sx, ground + 1, sz, sx, tread - 1, sz, cobble);
                    }
                    put(sx, tread, sz, stair);
                    clearColumn(sx, sz, tread + 1, tread + 5);
                }
            }
            if (!any) {
                break;
            }
            if (!down) {
                // les joues : la terre de part et d'autre, tenue par la pierre
                int[][] cheeks = dx != 0
                        ? new int[][] {{x1 + dx * i, z1 - 1}, {x1 + dx * i, z2 + 1}}
                        : new int[][] {{x1 - 1, z1 + dz * i}, {x2 + 1, z1 + dz * i}};
                for (int[] cheek : cheeks) {
                    int ground = ground(cheek[0], cheek[1]);
                    if (ground > SQUARE + i) {
                        fill(cheek[0], SQUARE + i, cheek[1], cheek[0], ground, cheek[1], rib);
                    }
                }
            }
        }
    }

    /**
     * La halle des box : une halle de marche a pans de bois, ouverte au sud sur la cour, taillee dans
     * la pente au nord-est de la place. Un soubassement de pierre, des poteaux, un toit a deux pans
     * d'ardoise sombre. Les six box le long des deux murets, chacune devant un pan de laine a sa
     * couleur ; au fond, les deux tableaux (le concours, le profil) ; devant, l'hotesse et le gardien
     * des donjons.
     */
    private void hall() {
        int y = SQUARE;
        int bay = HALL_Z1 + 6;
        BlockState postLog = with(block("stripped_spruce_log"), "axis", "y");
        BlockState beamX = with(block("stripped_spruce_log"), "axis", "x");
        BlockState beamZ = with(block("stripped_spruce_log"), "axis", "z");
        BlockState planks = block("spruce_planks");
        BlockState roofNorth = with(block("dark_oak_stairs"), "facing", "south");
        BlockState roofSouth = with(block("dark_oak_stairs"), "facing", "north");
        BlockState hanging = with(block("lantern"), "hanging", "true");
        // le sol : des dalles bordees de pierre, un tapis rouge dans l'allee
        for (int x = HALL_X1; x <= HALL_X2; x++) {
            for (int z = HALL_Z1; z <= HALL_Z2; z++) {
                boolean border = x == HALL_X1 || x == HALL_X2 || z == HALL_Z1 || z == HALL_Z2;
                put(x, y, z, border ? rib : tile);
            }
        }
        fill(HALL_CX - 1, y + 1, HALL_Z1 + 5, HALL_CX + 1, y + 1, HALL_Z2, block("red_carpet"));
        // le mur du fond : de la pierre, des planches au-dessus ; les murets des cotes
        fill(HALL_X1, y + 1, HALL_Z1, HALL_X2, y + 2, HALL_Z1, rib);
        fill(HALL_X1, y + 3, HALL_Z1, HALL_X2, y + 4, HALL_Z1, planks);
        fill(HALL_X1, y + 1, HALL_Z1, HALL_X1, y + 2, HALL_Z2 - 1, rib);
        fill(HALL_X2, y + 1, HALL_Z1, HALL_X2, y + 2, HALL_Z2 - 1, rib);
        // les poteaux : un pied de pierre, du bois dessus
        int[][] posts = {{HALL_X1, HALL_Z1}, {HALL_X2, HALL_Z1}, {HALL_X1, HALL_Z2}, {HALL_X2, HALL_Z2},
                {HALL_X1, bay}, {HALL_X2, bay}, {HALL_CX - 6, HALL_Z2}, {HALL_CX + 6, HALL_Z2},
                {HALL_CX - 6, HALL_Z1}, {HALL_CX, HALL_Z1}, {HALL_CX + 6, HALL_Z1}};
        for (int[] p : posts) {
            put(p[0], y + 1, p[1], rib);
            fill(p[0], y + 2, p[1], p[0], y + 4, p[1], postLog);
        }
        // les sablieres, et trois entraits en travers
        fill(HALL_X1, y + 5, HALL_Z1, HALL_X2, y + 5, HALL_Z1, beamX);
        fill(HALL_X1, y + 5, HALL_Z2, HALL_X2, y + 5, HALL_Z2, beamX);
        fill(HALL_X1, y + 5, HALL_Z1, HALL_X1, y + 5, HALL_Z2, beamZ);
        fill(HALL_X2, y + 5, HALL_Z1, HALL_X2, y + 5, HALL_Z2, beamZ);
        for (int x = HALL_CX - 6; x <= HALL_CX + 6; x += 6) {
            fill(x, y + 5, HALL_Z1 + 1, x, y + 5, HALL_Z2 - 1, beamZ);
            put(x, y + 4, HALL_Z1 + 4, hanging);
            put(x, y + 4, HALL_Z1 + 10, hanging);
        }
        // le toit : deux pans, du debord (un bloc au-dela des murs) au faitage
        for (int z = HALL_Z1 - 1; z <= HALL_Z2 + 1; z++) {
            boolean north = z <= (HALL_Z1 + HALL_Z2) / 2;
            int rise = north ? z - (HALL_Z1 - 1) : HALL_Z2 + 1 - z;
            for (int x = HALL_X1 - 1; x <= HALL_X2 + 1; x++) {
                put(x, y + 5 + rise, z, north ? roofNorth : roofSouth);
            }
            // les pignons, fermes de planches sous le toit
            for (int x : new int[] {HALL_X1, HALL_X2}) {
                if (z >= HALL_Z1 && z <= HALL_Z2 && rise >= 2) {
                    fill(x, y + 6, z, x, y + 4 + rise, z, z == bay || z == bay + 1 ? postLog : planks);
                }
            }
        }
        // les box, chacune devant son pan de laine
        List<DeferredBlock<BoxBlock>> boxes = PalaBoxes.BOXES;
        for (int index = 0; index < boxes.size() && index < 6; index++) {
            int side = index < 3 ? -1 : 1;
            int z = HALL_BOXES[index % 3];
            int x = side < 0 ? HALL_X1 + 2 : HALL_X2 - 2;
            BoxBlock box = boxes.get(index).get();
            BoxKind kind = box.kind();
            fill(x + side, y + 1, z - 1, x + side, y + 3, z + 1, wool(accent(kind)));
            put(x, y + 1, z, pot);
            put(x, y + 2, z, box.defaultBlockState().setValue(BoxBlock.FACING, side < 0 ? Direction.EAST
                    : Direction.WEST));
            label(new BlockPos(x, y + 4, z), "BOX " + kind.label().toUpperCase(), accentColor(kind), 1.2f);
        }
        // les deux tableaux, au fond, devant leurs panneaux sombres
        BlockState board = block("dark_oak_planks");
        for (BlockPos spot : new BlockPos[] {VILLAGE.boardContest(), VILLAGE.boardProfile()}) {
            fill(spot.getX() - 2, y + 2, HALL_Z1 + 1, spot.getX() + 2, y + 5, HALL_Z1 + 1, board);
        }
        labels.add(new Label(VILLAGE.boardContest(), "...", 0xFFFFFF, BOARD_SCALE));
        labels.add(new Label(VILLAGE.boardProfile(), "...", 0xFFFFFF, BOARD_SCALE));
        label(VILLAGE.boardContest().above(3), "CONCOURS DE TRIXIUM", 0xC77DFF, 1.1f);
        label(VILLAGE.boardProfile().above(3), "TON PROFIL", 0xFAC400, 1.1f);
        // a l'entree : l'hotesse de la recompense du jour, le gardien des departs pour les donjons
        npc(HALL_CX - 6, y + 1, HALL_Z2 + 2, 0.0f, SpawnNpc.Role.DAILY, new BlockPos(HALL_CX - 6, y + 4, HALL_Z2 + 2));
        npc(HALL_CX + 6, y + 1, HALL_Z2 + 2, 0.0f, SpawnNpc.Role.PORTALS,
                new BlockPos(HALL_CX + 6, y + 4, HALL_Z2 + 2));
        label(new BlockPos(HALL_CX, y + 7, HALL_Z2 + 2), "HALLE DES BOX", 0xFFFFFF, 2.0f);
        label(new BlockPos(HALL_CX, y + 6, HALL_Z2 + 2),
                "Clic sur une box avec sa cle  -  les cles sont a la BOUTIQUE", 0xC9D2DA, 0.8f);
    }

    /** Le bloc de laine de la couleur d'un beton ou d'une terre cuite. */
    private static BlockState wool(BlockState colored) {
        String id = BuiltInRegistries.BLOCK.getKey(colored.getBlock()).getPath();
        String color = id.replace("_concrete", "").replace("_terracotta", "");
        return block(color + "_wool", "white_wool");
    }

    /**
     * Les etals, sur l'anneau de pave de la place, entre les Ateliers : le commerce a l'ouest, la
     * carriere a l'est, trois de chaque cote, tournes vers le cristal.
     */
    private void stalls() {
        SpawnNpc.Role[] west = {SpawnNpc.Role.SHOP, SpawnNpc.Role.BOUTIQUE, SpawnNpc.Role.MARKET};
        SpawnNpc.Role[] east = {SpawnNpc.Role.BANK, SpawnNpc.Role.CONTRACTS, SpawnNpc.Role.MUSEUM};
        for (int index = 0; index < 3; index++) {
            int z = PLAZA_Z - 6 + 6 * index;
            stall(ALLEY_X - 28, z, 1, west[index]);
            stall(ALLEY_X + 28, z, -1, east[index]);
        }
        label(new BlockPos(ALLEY_X - 28, SQUARE + 8, PLAZA_Z), "COMMERCE", 0xFFFFFF, 1.6f);
        label(new BlockPos(ALLEY_X + 28, SQUARE + 8, PLAZA_Z), "CARRIERE", 0xFFFFFF, 1.6f);
    }

    /**
     * Un etal : le guichetier derriere son comptoir (deux tonneaux, une planche), sous un auvent
     * raye de blanc et de la couleur de son guichet.
     *
     * @param toward +1 : il regarde l'est ; -1 : l'ouest
     */
    private void stall(int x, int z, int toward, SpawnNpc.Role role) {
        int y = SQUARE;
        BlockState cloth = wool(accentFor(role.service()));
        BlockState stripe = block("white_wool");
        BlockState fence = block("spruce_fence");
        BlockState barrel = with(block("barrel"), "facing", "up");
        int front = x + toward;
        int back = x - toward;
        put(front, y + 1, z - 1, barrel);
        put(front, y + 1, z + 1, barrel);
        put(front, y + 1, z, with(block("spruce_slab"), "type", "top"));
        for (int side = -2; side <= 2; side += 4) {
            fill(front, y + 1, z + side, front, y + 3, z + side, fence);
            fill(back, y + 1, z + side, back, y + 3, z + side, fence);
        }
        for (int dx = Math.min(front, back); dx <= Math.max(front, back); dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                put(dx, y + 4, z + dz, Math.floorMod(dz, 2) == 0 ? cloth : stripe);
            }
        }
        npc(x, y + 1, z, toward > 0 ? -90.0f : 90.0f, role, new BlockPos(x, y + 5, z));
    }

    /**
     * L'arrivee, sur le debarcadere au sud du cercle : le passeur et le pilote d'Arrakis derriere
     * soi, l'intendant des kits et le contremaitre de la Mine devant, de part et d'autre de l'allee,
     * tournes vers l'arrivant ; le cristal en face.
     */
    private void arrival() {
        int y = SQUARE + 1;
        int z = ARRIVAL_Z;
        npc(ALLEY_X + 5, y, z + 5, 180.0f, SpawnNpc.Role.RETURN, new BlockPos(ALLEY_X + 5, y + 3, z + 5));
        npc(ALLEY_X - 5, y, z + 5, 180.0f, SpawnNpc.Role.SHUTTLE, new BlockPos(ALLEY_X - 5, y + 3, z + 5));
        label(new BlockPos(ALLEY_X - 5, y + 4, z + 5), "Arrakis", 0xE8C27A, 0.7f);
        npc(ALLEY_X - 4, y, z - 6, -34.0f, SpawnNpc.Role.KITS, new BlockPos(ALLEY_X - 4, y + 3, z - 6));
        label(new BlockPos(ALLEY_X - 4, y + 4, z - 6), "Ton kit de depart, et les autres", 0xFAC400, 0.7f);
        npc(ALLEY_X + 4, y, z - 6, 34.0f, SpawnNpc.Role.MINE, new BlockPos(ALLEY_X + 4, y + 3, z - 6));
        label(new BlockPos(ALLEY_X, y + 4, z - 9), "SPAWN", 0xFFFFFF, 3.0f);
        label(new BlockPos(ALLEY_X, y + 2, z - 9), "La halle des box est au nord-est, derriere le cristal",
                0xFAC400, 1.0f);
        label(new BlockPos(ALLEY_X, y + 2, LANDING_Z2 - 1), "La carte du monde : au bout du ponton, au sud",
                0xC9D2DA, 0.7f);
    }

    /**
     * Le ponton : du bout du debarcadere, un platelage de bois sur poteaux a travers le bois jusqu'au
     * bord de l'ile, puis au-dessus du vide jusqu'a la carte du monde. Sans carte, il s'arrete au
     * bord, en belvedere.
     */
    private void boardwalk(MapSite site) {
        int y = SQUARE;
        int start = LANDING_Z2 + 1;
        int end = start;
        while (SpawnVillage.onIsland(ALLEY_X, end + 1) && end < start + 120) {
            end++;
        }
        int last = site == null ? end + 2 : site.startZ() - 4;
        BlockState deck = block("spruce_planks");
        BlockState rim = with(block("spruce_log"), "axis", "z");
        BlockState log = with(block("spruce_log"), "axis", "y");
        BlockState fence = block("spruce_fence");
        for (int z = start; z <= last; z++) {
            for (int dx = -7; dx <= 7; dx++) {
                if (Math.abs(dx) <= 4) {
                    clearColumn(ALLEY_X + dx, z, y + 1, y + 45);
                } else {
                    clearTrees(ALLEY_X + dx, z, y + 1, y + 45);
                }
            }
            for (int dx = -3; dx <= 3; dx++) {
                put(ALLEY_X + dx, y, z, Math.abs(dx) == 3 ? rim : deck);
            }
            for (int side = -1; side <= 1; side += 2) {
                int x = ALLEY_X + 3 * side;
                put(x, y + 1, z, fence);
                if (Math.floorMod(z, 6) == 0 && z <= end) {
                    // un poteau jusqu'au sol, tant qu'il y a du sol
                    int ground = ground(x, z);
                    if (ground > SQUARE - 40 && ground < y - 1) {
                        fill(x, ground + 1, z, x, y - 1, z, log);
                    }
                }
                if (Math.floorMod(z, 8) == 0) {
                    put(x, y + 2, z, fence);
                    put(x, y + 3, z, lamp);
                }
            }
        }
        if (site == null) {
            fill(ALLEY_X - 3, y + 1, last, ALLEY_X + 3, y + 1, last, fence);
        }
    }
}
