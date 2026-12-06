package fr.atraxterra.dohy.palamod.mount;

/**
 * Niveaux, PV et cases de la monture ({@code MountUtils}).
 *
 * <p>Le seuil du niveau L est une somme de {@code i^2,5} tronquee pas a pas :
 * {@code acc = (int)(acc + i^2,5)} pour i = 1, 2, ... ; on est au niveau L
 * tant que l'XP reste sous la somme jusqu'a L. Le plafond, lui, est la meme
 * somme <b>a partir de i = 2</b> ({@code getNeededXpForLvl}) jusqu'a 100 :
 * 2 907 301 XP. Les PV et les cases suivent le niveau en proportion de ceux
 * de l'espece au niveau 100 ({@link MountSpecies} : 400 PV et 36 cases pour le
 * Dancarok, 100 et 9 pour le Ravirok, 200 et 18 pour le Tedarok).
 */
public final class MountLevels {

    public static final int MAX_LEVEL = 100;
    /** {@code CommandMount} : {@code >= 10}, pas {@code > 10} comme le dit le wiki. */
    public static final int SUMMON_LEVEL = 10;
    /** Les cases de l'espece qui en a le plus (le Dancarok) : la taille de l'inventaire garde. */
    public static final int SLOTS_AT_MAX = 36;

    /** {@code SUM[i]} : XP a atteindre pour quitter le niveau i. */
    private static final double[] SUM = new double[MAX_LEVEL + 2];
    /** {@code NEEDED[i]} : {@code getNeededXpForLvl(i)}, somme de 2 a i. */
    private static final double[] NEEDED = new double[MAX_LEVEL + 2];

    static {
        int acc = 0;
        for (int i = 1; i <= MAX_LEVEL + 1; i++) {
            acc = (int) (acc + Math.pow(i, 2.5));
            SUM[i] = acc;
        }
        acc = 0;
        for (int i = 2; i <= MAX_LEVEL + 1; i++) {
            acc = (int) (acc + Math.pow(i, 2.5));
            NEEDED[i] = acc;
        }
    }

    private MountLevels() {
    }

    public static int level(double xp) {
        for (int i = 1; i <= MAX_LEVEL; i++) {
            if (xp < SUM[i]) {
                return i;
            }
        }
        return MAX_LEVEL;
    }

    /** L'XP la plus basse du niveau. */
    public static float minXp(int level) {
        return level <= 1 ? 0.0f : (float) SUM[Math.min(MAX_LEVEL, level) - 1];
    }

    /** {@code incrementXP} : au niveau 100, l'XP est ramenee au plafond. */
    public static float cap(float xp) {
        return level(xp) >= MAX_LEVEL ? (float) NEEDED[MAX_LEVEL] : xp;
    }

    /** Ce que la barre d'XP du menu montre comme maximum : {@code needed(L + 1)}. */
    public static double nextThreshold(int level) {
        return NEEDED[Math.min(MAX_LEVEL, level + 1)];
    }

    /** {@code getHPByXp} : {@code hp x niveau / 100}, en demi-coeurs. */
    public static float maxHealth(MountSpecies species, int level) {
        return species.healthAtMax() * level / 100.0f;
    }

    /** {@code getNbSlotsByXp} : division entiere, au moins une case. */
    public static int slots(MountSpecies species, int level) {
        return Math.max(1, species.slotsAtMax() * level / 100);
    }

    /**
     * Le niveau ou s'ouvre la case {@code slot} (de 0) : le premier ou {@link #slots} la depasse.
     * 0 pour la premiere, toujours ouverte ; -1 au-dela des cases de l'espece.
     */
    public static int slotLevel(MountSpecies species, int slot) {
        int max = species.slotsAtMax();
        if (slot <= 0) {
            return 0;
        }
        if (slot >= max) {
            return -1;
        }
        // max x L / 100 >= slot + 1, au plus petit L.
        return (100 * (slot + 1) + max - 1) / max;
    }
}
