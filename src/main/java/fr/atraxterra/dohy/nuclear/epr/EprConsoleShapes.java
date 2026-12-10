package fr.atraxterra.dohy.nuclear.epr;

/**
 * GENERE par tools/epr_assets.py. Ne pas modifier a la main : relancer le script.
 *
 * <p>Les cases du pupitre de conduite de l'EPR, dans le repere de la machine (x vers sa droite,
 * y vers le haut, z vers l'arriere, la face avant au nord) : pour chacune, x, y, z de la case
 * puis ses boites de collision en pixels, six nombres par boite. Une case absente de la liste
 * n'est pas au pupitre : la rangee de devant n'a qu'un etage.
 */
public final class EprConsoleShapes {

    /** La taille en cases (largeur, hauteur, profondeur) puis la case de commande. */
    public static final int[] SIZE = {5, 3, 2, 2, 0, 0};

    /** Le grand ecran du mur, en pixels du repere de la machine : x0, y0, x1, y1, puis z. */
    public static final float[] SCREEN = {23f, 20f, 57f, 45f, 18.25f};

    /**
     * Les six petits ecrans, quatre nombres chacun (x0, y0, x1, y1) : la colonne de gauche vue de face,
     * de haut en bas, puis celle de droite ; {@link #SIDE_Z} : leur z.
     */
    public static final float[] SIDE_SCREENS = {
        60.5f, 37f, 77.5f, 45f, 60.5f, 28.5f, 77.5f, 36.5f,
        60.5f, 20f, 77.5f, 28f, 2.5f, 37f, 19.5f, 45f,
        2.5f, 28.5f, 19.5f, 36.5f, 2.5f, 20f, 19.5f, 28f
    };
    public static final float SIDE_Z = 18.45f;

    /**
     * Le plan incline du pupitre : z et y de son bord avant, z et y au mur, puis ou commencent et
     * finissent ses modules (z). Un module fait 14 pixels de large, a un pixel du bord de sa case.
     */
    public static final float[] DESK = {1f, 10.8f, 19f, 15.6f, 3.4f, 18.4f};

    public static final String[] CELLS = {
            "0 0 0 0 0 8 16 15.5 16 0 0 1 16 11 8",
            "0 0 1 0 0 3 16 16 16 0 0 0 16 15.5 3",
            "0 1 1 0 0 3 16 16 16",
            "0 2 1 0 0 3 16 16 16",
            "1 0 0 0 0 8 16 15.5 16 0 0 1 16 11 8",
            "1 0 1 0 0 3 16 16 16 0 0 0 16 15.5 3",
            "1 1 1 0 0 3 16 16 16",
            "1 2 1 0 0 3 16 16 16",
            "2 0 0 0 0 8 16 15.5 16 0 0 1 16 11 8",
            "2 0 1 0 0 3 16 16 16 0 0 0 16 15.5 3",
            "2 1 1 0 0 3 16 16 16",
            "2 2 1 0 0 3 16 16 16",
            "3 0 0 0 0 8 16 15.5 16 0 0 1 16 11 8",
            "3 0 1 0 0 3 16 16 16 0 0 0 16 15.5 3",
            "3 1 1 0 0 3 16 16 16",
            "3 2 1 0 0 3 16 16 16",
            "4 0 0 0 0 8 16 15.5 16 0 0 1 16 11 8",
            "4 0 1 0 0 3 16 16 16 0 0 0 16 15.5 3",
            "4 1 1 0 0 3 16 16 16",
            "4 2 1 0 0 3 16 16 16",
    };

    private EprConsoleShapes() {
    }
}
