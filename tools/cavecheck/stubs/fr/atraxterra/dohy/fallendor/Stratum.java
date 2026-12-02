package fr.atraxterra.dohy.fallendor;

public enum Stratum {
    PLAINE, PIERRE, TOXIQUE, AQUATIQUE, VOLCANIQUE;
    public static final int COUNT = 5;
    public static Stratum of(int index) { return values()[Math.clamp(index, 0, COUNT - 1)]; }
}
