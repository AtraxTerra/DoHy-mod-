package fr.atraxterra.dohy.palamod.machine;

import java.util.List;

/**
 * Ou se trouvent les cases d'une machine, en pixels dans le panneau.
 *
 * <p>Le panneau est celui du kit d'interface (chapitre 21) : 262 x 236, le
 * titre en haut a gauche, la machine dessous, l'inventaire du joueur en bas
 * ({@link MachineMenu#PLAYER_X}). L'ecran dessine le cadre de chaque case a la
 * position de la case elle-meme : il n'y a plus de texture de fond ou un creux
 * dessine pourrait diverger d'une case declaree.
 *
 * <p>L'ordre des cases est celui de la logique de chaque machine (les
 * constantes {@code SLOT_*} de son entite) : on ne change ici que leur place.
 */
public record MachineLayout(List<SlotPos> slots, PlayerGrid player) {

    /** Les cases du joueur sous le panneau du kit (MachineKitScreen). */
    public MachineLayout(List<SlotPos> slots) {
        this(slots, PlayerGrid.KIT);
    }

    /**
     * L'inventaire du joueur : la premiere case des trois rangees, la ligne de la barre d'action, le
     * pas entre deux cases. Le kit range a 18 pixels ; les ecrans officiels de Paladium a 17.
     */
    public record PlayerGrid(int x, int y, int hotbarY, int pitch) {
        public static final PlayerGrid KIT = new PlayerGrid(MachineMenu.PLAYER_X, MachineMenu.PLAYER_Y,
                MachineMenu.HOTBAR_Y, 18);
    }

    /**
     * Une case.
     *
     * <p>{@code input} dit si le shift-clic du joueur peut y deposer quelque
     * chose. Les bacs de sortie repondent non : une pierre envoyee dans un bac
     * de sortie serait hors d'atteinte de la machine.
     */
    public record SlotPos(int x, int y, boolean input) {
    }

    /** Le cobblebreaker : la pierre a gauche, les six particules en ligne, de la plus courante a la plus rare. */
    public static final MachineLayout COBBLEBREAKER = new MachineLayout(List.of(
            new SlotPos(40, 62, true),
            new SlotPos(104, 62, false),
            new SlotPos(128, 62, false),
            new SlotPos(152, 62, false),
            new SlotPos(176, 62, false),
            new SlotPos(200, 62, false),
            new SlotPos(224, 62, false)));

    /** Le crusher : les recettes a gauche, le fruit au-dessus du charbon, le resultat a droite. */
    public static final MachineLayout CRUSHER = new MachineLayout(List.of(
            new SlotPos(178, 56, true),
            new SlotPos(178, 102, true),
            new SlotPos(228, 79, false)));

    /** Le broyeur de geodes (Fallendor) : la geode au centre, entre les deux machoires de l'etau. */
    public static final MachineLayout GEODE_CRACKER = new MachineLayout(List.of(
            new SlotPos(123, 72, true)));

    /**
     * Le concasseur de geodes (Fallendor), l'ordre des cases de la V13 : les trois geodes a gauche, le
     * fuel dessous ; les douze sorties en quatre colonnes a droite (les trois premieres ouvertes, les
     * neuf autres avec le module de stockage) ; les trois modules dessous.
     */
    public static final MachineLayout GEODE_CRUSHER = new MachineLayout(List.of(
            new SlotPos(24, 52, true), new SlotPos(24, 70, true), new SlotPos(24, 88, true),
            new SlotPos(24, 116, true),
            new SlotPos(178, 52, false), new SlotPos(196, 52, false), new SlotPos(214, 52, false),
            new SlotPos(232, 52, false), new SlotPos(178, 70, false), new SlotPos(196, 70, false),
            new SlotPos(214, 70, false), new SlotPos(232, 70, false), new SlotPos(178, 88, false),
            new SlotPos(196, 88, false), new SlotPos(214, 88, false), new SlotPos(232, 88, false),
            new SlotPos(178, 116, true), new SlotPos(196, 116, true), new SlotPos(214, 116, true)));

    /** La voidstone : une case au centre, et rien d'autre. */
    public static final MachineLayout VOIDSTONE = new MachineLayout(List.of(
            new SlotPos(123, 76, true)));

    /** La Palafurnace : entree, combustible, sortie, et les ameliorations a droite. */
    public static final MachineLayout PALAFURNACE = new MachineLayout(List.of(
            new SlotPos(40, 56, true),
            new SlotPos(40, 102, true),
            new SlotPos(100, 79, false),
            new SlotPos(170, 56, true)));

    /** La Palaforge : la piece en haut, les lingots a droite, le combustible en bas. */
    public static final MachineLayout PALAFORGE = new MachineLayout(List.of(
            new SlotPos(40, 58, true),
            new SlotPos(108, 79, false),
            new SlotPos(40, 104, true)));

    /**
     * Le grinder : sortie, forge A, forge B, modificateur, outil a ameliorer,
     * paladium — l'ordre de {@code GrinderLogic}.
     */
    public static final MachineLayout GRINDER = new MachineLayout(List.of(
            new SlotPos(110, 56, false),
            new SlotPos(24, 56, true),
            new SlotPos(44, 56, true),
            new SlotPos(24, 108, true),
            new SlotPos(88, 108, true),
            new SlotPos(160, 56, true)));

    /** Le totem fleuri : la poudre d'os a gauche, les neuf sorties en carre a droite. */
    public static final MachineLayout FLOWER_TOTEM = new MachineLayout(List.of(
            new SlotPos(40, 79, true),
            new SlotPos(172, 57, false),
            new SlotPos(194, 57, false),
            new SlotPos(216, 57, false),
            new SlotPos(172, 79, false),
            new SlotPos(194, 79, false),
            new SlotPos(216, 79, false),
            new SlotPos(172, 101, false),
            new SlotPos(194, 101, false),
            new SlotPos(216, 101, false)));

    /**
     * La machine a croquettes, aux places de l'ecran officiel (ContainerFoodMachine de GuardianGolem
     * 6.1.0) : le seau de lave pres de la jauge, les trois ingredients en ligne, les quatre sorties en
     * carre, l'inventaire en dessous, a 17 pixels de pas (GolemFoodScreen).
     */
    public static final MachineLayout FOOD_MACHINE = new MachineLayout(List.of(
            new SlotPos(126, 88, true),
            new SlotPos(177, 88, true),
            new SlotPos(211, 88, true),
            new SlotPos(244, 88, true),
            new SlotPos(126, 119, false),
            new SlotPos(143, 119, false),
            new SlotPos(126, 136, false),
            new SlotPos(143, 136, false)),
            new PlayerGrid(126, 163, 218, 17));

    /**
     * La palamachine : la piece au centre d'un quinconce, les quatre
     * ingredients aux coins (1 et 3 en haut, 2 et 4 en bas), le resultat.
     */
    public static final MachineLayout PALAMACHINE = new MachineLayout(List.of(
            new SlotPos(60, 79, true),
            new SlotPos(38, 57, true),
            new SlotPos(38, 101, true),
            new SlotPos(82, 57, true),
            new SlotPos(82, 101, true),
            new SlotPos(196, 79, false)));

    /**
     * Le scanner de Genis : la graine a analyser et le carburant a gauche, le resultat a droite ;
     * le scan au milieu ({@code GeneScannerScreen}).
     */
    public static final MachineLayout GENE_SCANNER = new MachineLayout(List.of(
            new SlotPos(40, 64, true),
            new SlotPos(40, 112, true),
            new SlotPos(206, 64, false)));

    /**
     * La centrifugeuse : la graine au centre, les six objets de centrifugation en hexagone autour
     * (« Ajoute des objets autour de la graine »), le resultat a droite ({@code CentrifugeScreen}).
     */
    public static final MachineLayout CENTRIFUGE = new MachineLayout(List.of(
            new SlotPos(70, 80, true),
            new SlotPos(70, 50, true),
            new SlotPos(96, 65, true),
            new SlotPos(96, 95, true),
            new SlotPos(70, 110, true),
            new SlotPos(44, 95, true),
            new SlotPos(44, 65, true),
            new SlotPos(206, 80, false)));

    /**
     * La reserve de graines : une case par plante, trois rangees de cinq, une par climat (normal,
     * glacial, desertique), comme les quinze bocaux de son modele ({@code SeedReserveScreen}).
     */
    public static final MachineLayout SEED_RESERVE = new MachineLayout(List.of(
            new SlotPos(67, 48, true), new SlotPos(95, 48, true), new SlotPos(123, 48, true),
            new SlotPos(151, 48, true), new SlotPos(179, 48, true),
            new SlotPos(67, 78, true), new SlotPos(95, 78, true), new SlotPos(123, 78, true),
            new SlotPos(151, 78, true), new SlotPos(179, 78, true),
            new SlotPos(67, 108, true), new SlotPos(95, 108, true), new SlotPos(123, 108, true),
            new SlotPos(151, 108, true), new SlotPos(179, 108, true)));

    /** Le controleur de spawners : quatre ameliorations en carre, les deux du bas verrouillees. */
    public static final MachineLayout SPAWNER_CONTROLLER = new MachineLayout(List.of(
            new SlotPos(40, 60, true),
            new SlotPos(64, 60, true),
            new SlotPos(40, 84, true),
            new SlotPos(64, 84, true)));

    /**
     * La boite a golem, aux places de l'ecran officiel (ContainerBox de GuardianGolem 6.1.0) : les trois
     * mini golems en haut, trois croquettes et une sortie, puis quatre sorties, l'inventaire a droite
     * au pas de 19 (GolemBoxScreen).
     */
    public static final MachineLayout GOLEM_BOX = new MachineLayout(List.of(
            new SlotPos(107, 95, true),
            new SlotPos(173, 95, true),
            new SlotPos(235, 95, true),
            new SlotPos(82, 144, true),
            new SlotPos(107, 144, true),
            new SlotPos(132, 144, true),
            new SlotPos(157, 144, false),
            new SlotPos(82, 182, false),
            new SlotPos(107, 182, false),
            new SlotPos(132, 182, false),
            new SlotPos(157, 182, false)),
            new PlayerGrid(198, 144, 206, 19));
}
