package fr.atraxterra.dohy.profile;

/**
 * Les bannieres du profil ({@code Banner} de ProfileMod). Celles du jar etaient des images tirees
 * des serveurs de Paladium et donnees par commande ; celles de DoHy se dessinent (un degrade et un
 * motif) et s'ouvrent avec les succes valides.
 */
public enum ProfileBanner {
    DUSK("crepuscule", "Crepuscule", 0, 0xFF2B1B3D, 0xFFE0603A, 0xFFFFC46B, Motif.SUN),
    OCEAN("ocean", "Ocean", 0, 0xFF0B2F4A, 0xFF1E8FB0, 0xFF9FE3F5, Motif.WAVES),
    FOREST("foret", "Foret", 0, 0xFF0F2A1A, 0xFF3E7B3A, 0xFF9BD67A, Motif.PINES),
    PALADIUM("paladium", "Paladium", 5, 0xFF2A0E0E, 0xFFEF3926, 0xFFFF9A7A, Motif.STRIPES),
    GOLD("or", "Ruee vers l'or", 10, 0xFF3A2A05, 0xFFFFB800, 0xFFFFF1B8, Motif.SPARKS),
    FROST("givre", "Givre", 15, 0xFF0E2333, 0xFF7FC6E8, 0xFFFFFFFF, Motif.SNOW),
    NETHER("nether", "Nether", 25, 0xFF1A0606, 0xFFB8321E, 0xFFFFB15C, Motif.EMBERS),
    ENDIUM("endium", "Endium", 35, 0xFF12081F, 0xFF6B3FD1, 0xFFD7C2FF, Motif.STARS),
    ARCANIUM("arcanium", "Arcanium", 50, 0xFF0C1630, 0xFFB98BFF, 0xFF7EF2FF, Motif.CRYSTALS);

    /** Le dessin par-dessus le degrade. */
    public enum Motif { SUN, WAVES, PINES, STRIPES, SPARKS, SNOW, EMBERS, STARS, CRYSTALS }

    private final String id;
    private final String label;
    private final int badges;
    private final int left;
    private final int right;
    private final int accent;
    private final Motif motif;

    ProfileBanner(String id, String label, int badges, int left, int right, int accent, Motif motif) {
        this.id = id;
        this.label = label;
        this.badges = badges;
        this.left = left;
        this.right = right;
        this.accent = accent;
        this.motif = motif;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    /** Les succes valides qu'il faut pour la choisir. */
    public int badges() {
        return badges;
    }

    public int left() {
        return left;
    }

    public int right() {
        return right;
    }

    public int accent() {
        return accent;
    }

    public Motif motif() {
        return motif;
    }

    public boolean unlocked(int done) {
        return done >= badges;
    }

    /** La banniere d'un identifiant, celle par defaut sinon. */
    public static ProfileBanner of(String id) {
        for (ProfileBanner banner : values()) {
            if (banner.id.equals(id)) {
                return banner;
            }
        }
        return DUSK;
    }
}
