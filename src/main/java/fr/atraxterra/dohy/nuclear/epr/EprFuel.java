package fr.atraxterra.dohy.nuclear.epr;

/**
 * Les combustibles que l'EPR accepte : ceux du REP de NTM NEXT ({@code hbm:pwr_fuel_*}), un objet
 * par assemblage.
 *
 * <p>L'energie d'un assemblage est celle que NTM lui donne dans son propre REP (son rendement fois
 * sa chaleur par flux, en TU) : l'EPR n'en tire pas plus, il la tire plus vite et plus proprement.
 * La reactivite d'un coeur plein de cet assemblage neuf ({@code rho0}, en pcm), la part de neutrons
 * retardes ({@code beta}, en pcm) et l'effet du plutonium sur le bore ({@code plutonium} : le bore
 * vaut un tiers de moins dans un coeur de MOX) sont propres a DoHy, inspires des REP reels : 4 a 5 %
 * d'uranium 235, environ 15 000 pcm d'exces et 650 pcm de neutrons retardes ; un combustible plus
 * riche est plus reactif, et le plutonium, l'uranium 233 ou le schrabidium ont moins de neutrons
 * retardes, ce qui rend le coeur plus nerveux.
 */
public enum EprFuel {

    MEU("meu", 5.0e9, 15000, 650, false),
    HEU233("heu233", 7.5e9, 26000, 270, false),
    HEU235("heu235", 7.5e9, 25000, 650, false),
    MEN("men", 7.5e9, 14000, 450, false),
    HEN237("hen237", 7.5e9, 22000, 400, false),
    MOX("mox", 7.5e9, 14000, 420, true),
    MEP("mep", 7.5e9, 16000, 360, true),
    HEP239("hep239", 1.0e10, 26000, 210, true),
    HEP241("hep241", 1.0e10, 27000, 540, true),
    MEA("mea", 7.5e9, 15000, 300, false),
    HEA242("hea242", 1.0e10, 24000, 260, false),
    HES326("hes326", 1.25e10, 32000, 180, false),
    HES327("hes327", 1.25e10, 34000, 160, false),
    BFB_AM_MIX("bfb_am_mix", 6.25e8, 6000, 300, false),
    BFB_PU241("bfb_pu241", 6.25e8, 7000, 400, true);

    private static final EprFuel[] VALUES = values();

    /** Le suffixe de l'objet de NTM : {@code hbm:pwr_fuel_<id>}. */
    public final String id;
    /** L'energie d'un assemblage, en TU. */
    public final double energy;
    /** La reactivite d'un coeur plein de cet assemblage neuf, en pcm. */
    public final double rho0;
    /** La part de neutrons retardes, en pcm. */
    public final double beta;
    /** Du plutonium : le bore y vaut un tiers de moins. */
    public final boolean plutonium;

    EprFuel(String id, double energy, double rho0, double beta, boolean plutonium) {
        this.id = id;
        this.energy = energy;
        this.rho0 = rho0;
        this.beta = beta;
        this.plutonium = plutonium;
    }

    public static EprFuel byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : null;
    }

    /** Le combustible d'un chemin d'objet de NTM ({@code pwr_fuel_meu}), ou {@code null}. */
    public static EprFuel byPath(String path) {
        if (!path.startsWith("pwr_fuel_") || path.startsWith("pwr_fuel_hot_")
                || path.startsWith("pwr_fuel_depleted_")) {
            return null;
        }
        String id = path.substring("pwr_fuel_".length());
        for (EprFuel fuel : VALUES) {
            if (fuel.id.equals(id)) {
                return fuel;
            }
        }
        return null;
    }
}
