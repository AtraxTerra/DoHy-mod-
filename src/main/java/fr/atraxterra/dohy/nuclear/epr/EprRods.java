package fr.atraxterra.dohy.nuclear.epr;

import java.util.Arrays;

/**
 * Les 89 grappes de commande de l'EPR : ou elles sont dans le coeur, leur famille, leur groupe.
 *
 * <h2>La carte</h2>
 *
 * <p>Le coeur : 241 assemblages en 17 rangees ({@link #ROWS}), numerotes rangee par rangee. Une
 * grappe plonge dans un assemblage sur trois environ ; leurs places viennent du modele
 * ({@link EprShapes#RODS} : un mecanisme sur le couvercle par grappe, dans le meme ordre).
 *
 * <h2>Les familles</h2>
 *
 * <p>36 grappes de pilotage se partagent 2 500 pcm ({@link EprCore#PILOT_WORTH}) : celles que la
 * regulation automatique deplace. 53 grappes d'arret se partagent 7 500 pcm
 * ({@link EprCore#STOP_WORTH}) : sorties en marche, elles tombent a l'arret. Ce partage est celui de
 * DoHy, pas un releve du vrai.
 *
 * <h2>Les groupes</h2>
 *
 * <p>Cinq groupes de couleur, comme sur le pupitre du RBMK de NTM : rouge, jaune et vert pour les
 * grappes d'arret (entrelaces dans tout le coeur), bleu et violet pour le pilotage (le centre, le
 * tour). L'operateur peut les redistribuer ; ils ne servent qu'a choisir les grappes d'un clic.
 */
public final class EprRods {

    /** Les rangees du coeur de l'EPR : 241 assemblages en 17 rangees, comme le vrai. */
    public static final int[] ROWS = {7, 11, 13, 15, 15, 17, 17, 17, 17, 17, 17, 17, 15, 15, 13, 11, 7};
    public static final int SIDE = ROWS.length;
    public static final int COUNT = EprShapes.RODS.length / 2;
    public static final int PILOT_COUNT = 36;
    public static final int STOP_COUNT = COUNT - PILOT_COUNT;

    public static final int GROUPS = 5;
    public static final int ROUGE = 0;
    public static final int JAUNE = 1;
    public static final int VERT = 2;
    public static final int BLEU = 3;
    public static final int VIOLET = 4;
    private static final String[] GROUP_NAMES = {"rouge", "jaune", "vert", "bleu", "violet"};

    /** Le premier assemblage de chaque rangee. */
    private static final int[] ROW_START = new int[SIDE];
    private static final int[] ROW_OF = new int[EprCore.CORE];
    private static final int[] COLUMN_OF = new int[EprCore.CORE];
    /** L'assemblage de chaque grappe, et la grappe de chaque assemblage (-1 : aucune). */
    private static final int[] ASSEMBLY = new int[COUNT];
    private static final int[] ROD_AT = new int[EprCore.CORE];
    private static final boolean[] PILOT = new boolean[COUNT];
    private static final byte[] DEFAULT_GROUP = new byte[COUNT];
    /** Les assemblages voisins de chaque grappe (haut, bas, gauche, droite). */
    private static final int[][] NEIGHBOURS = new int[COUNT][];

    static {
        int index = 0;
        for (int row = 0; row < SIDE; row++) {
            ROW_START[row] = index;
            int offset = (SIDE - ROWS[row]) / 2;
            for (int i = 0; i < ROWS[row]; i++) {
                ROW_OF[index] = row;
                COLUMN_OF[index] = offset + i;
                index++;
            }
        }
        Arrays.fill(ROD_AT, -1);
        int pilots = 0;
        for (int k = 0; k < COUNT; k++) {
            int i = EprShapes.RODS[2 * k];
            int j = EprShapes.RODS[2 * k + 1];
            int assembly = assembly(i + 8, j + 8);
            if (assembly < 0 || ROD_AT[assembly] >= 0) {
                throw new IllegalStateException("grappe " + k + " hors du coeur ou en double");
            }
            ASSEMBLY[k] = assembly;
            ROD_AT[assembly] = k;
            int a = Math.abs(i);
            int b = Math.abs(j);
            boolean odd = a % 2 != 0;
            boolean ring = (a == 4 || a == 0) && (b == 4 || b == 0) && a + b > 0;
            PILOT[k] = odd || ring;
            if (PILOT[k]) {
                pilots++;
                DEFAULT_GROUP[k] = (byte) (odd && Math.max(a, b) <= 3 ? BLEU : VIOLET);
            } else {
                DEFAULT_GROUP[k] = (byte) ((a / 2 + b / 2) % 3);
            }
        }
        if (pilots != PILOT_COUNT) {
            throw new IllegalStateException(pilots + " grappes de pilotage, " + PILOT_COUNT + " attendues");
        }
        for (int k = 0; k < COUNT; k++) {
            int row = ROW_OF[ASSEMBLY[k]];
            int column = COLUMN_OF[ASSEMBLY[k]];
            int[] around = {assembly(row - 1, column), assembly(row + 1, column), assembly(row, column - 1),
                assembly(row, column + 1)};
            NEIGHBOURS[k] = Arrays.stream(around).filter(a -> a >= 0).toArray();
        }
    }

    private EprRods() {
    }

    /** L'assemblage d'une case de la carte (rangee et colonne de 0 a 16), ou -1 hors du coeur. */
    public static int assembly(int row, int column) {
        if (row < 0 || row >= SIDE) {
            return -1;
        }
        int offset = (SIDE - ROWS[row]) / 2;
        if (column < offset || column >= offset + ROWS[row]) {
            return -1;
        }
        return ROW_START[row] + column - offset;
    }

    public static int row(int assembly) {
        return ROW_OF[assembly];
    }

    public static int column(int assembly) {
        return COLUMN_OF[assembly];
    }

    /** L'assemblage qui porte la grappe. */
    public static int assemblyOf(int rod) {
        return ASSEMBLY[rod];
    }

    /** La grappe d'un assemblage, ou -1. */
    public static int rodAt(int assembly) {
        return assembly < 0 || assembly >= EprCore.CORE ? -1 : ROD_AT[assembly];
    }

    /** Une grappe de pilotage (vrai) ou d'arret. */
    public static boolean pilot(int rod) {
        return PILOT[rod];
    }

    static int[] neighbours(int rod) {
        return NEIGHBOURS[rod];
    }

    public static byte[] defaultGroups() {
        return DEFAULT_GROUP.clone();
    }

    /** Le groupe de depart d'une grappe. */
    public static int defaultGroup(int rod) {
        return DEFAULT_GROUP[rod];
    }

    public static String groupName(int group) {
        return group >= 0 && group < GROUPS ? GROUP_NAMES[group] : "?";
    }
}
