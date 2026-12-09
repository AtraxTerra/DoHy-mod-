package fr.atraxterra.dohy.nuclear.epr;

import java.util.Arrays;

/**
 * Le coeur de l'EPR et son circuit primaire : la physique, sans rien de Minecraft (un tick = 1/20 s).
 *
 * <h2>Les chiffres de l'EPR (Wikipedia)</h2>
 *
 * <p>4 590 MW thermiques, 241 assemblages, 155 bar, l'eau a 295,2 degres a l'entree du coeur et
 * a 320 a la sortie, la vapeur a 77 bar. Echelle : 1 TU/t = 10 kW, soit 459 000 TU/t a pleine
 * puissance, 1 905 TU/t par assemblage.
 *
 * <h2>La neutronique</h2>
 *
 * <p>Cinetique ponctuelle a un groupe de neutrons retardes, en approximation du saut prompt : la
 * puissance suit la reactivite (en pcm) avec une periode (beta - rho) / (lambda rho) ; une chute
 * des grappes la fait tomber d'un coup a quelques pour cent, puis decroitre. Une source de neutrons
 * (le combustible lui-meme) tient la puissance au-dessus de 1e-5.
 *
 * <p>La reactivite : celle du combustible (chaque assemblage apporte la sienne, qui baisse avec son
 * epuisement ; un coeur incomplet perd des neutrons par ses bords), moins les grappes de pilotage
 * (2 500 pcm) et d'arret (7 500 pcm), le bore (9 pcm par ppm), le xenon (2 700 pcm a l'equilibre a
 * pleine puissance, jusqu'a 5 000 apres un arret), plus les contre-reactions, negatives : Doppler
 * (-2,5 pcm par degre de combustible) et moderateur (-30 pcm par degre d'eau, moins avec beaucoup de
 * bore).
 *
 * <h2>La thermique</h2>
 *
 * <p>La chaleur (93,5 % prompte, 6,5 % de chaleur residuelle en quatre groupes, 10 s a 2 h) chauffe
 * l'eau du primaire (3,3 millions de TU par degre) ; les generateurs de vapeur la reprennent tant
 * qu'ils ont de l'eau, d'autant plus que le primaire est au-dessus de 292 degres (la vapeur a 77 bar) :
 * la temperature moyenne suit d'elle-meme le programme, 292 degres a puissance nulle, 307,5 a pleine
 * puissance. La pression suit les variations rapides de la temperature ; le pressuriseur la ramene a
 * 155 bar.
 *
 * <h2>La conduite</h2>
 *
 * <p>Au demarrage les grappes d'arret sortent (apres un controle de la marge d'arret), puis la
 * regulation automatique : les grappes de pilotage suivent la consigne de puissance (rampe de 1 % par
 * seconde), le bore les garde dans leur bande (dilution gratuite, boration avec la reserve de bore),
 * l'approche de la criticite se fait par dilution, a periode stable. Les protections declenchent
 * l'arret d'urgence (les grappes tombent en 2 s).
 */
public final class EprCore {

    // -- Les grandeurs nominales -----------------------------------------------------------------

    public static final double P_NOM = 459_000.0d;
    public static final int CORE = 241;
    public static final double P_ASSEMBLY = P_NOM / CORE;
    /** Ce que la regulation s'autorise par assemblage (131 %). */
    public static final double P_ASSEMBLY_LIMIT = 2_500.0d;
    /** Le seuil de la protection par assemblage (150 %). */
    public static final double P_ASSEMBLY_TRIP = 2_860.0d;

    static final double DT = 0.05d;
    static final double LAMBDA = 0.08d;
    static final double SOURCE = 1.0e-5d;

    public static final double T_SAT = 292.0d;
    static final double UA = P_NOM / 15.5d;
    static final double C_P = 3.3e6d;
    public static final double PUMPS = 3_600.0d;
    static final double FUEL_RISE = 330.0d;
    static final double TAU_FUEL = 5.0d;
    public static final double DT_CORE = 24.8d;

    public static final double P_PRIMARY = 155.0d;
    static final double P_GAIN = 0.5d;
    static final double TAU_PZR = 20.0d;
    public static final double P_RELIEF = 176.0d;

    static final double[] DECAY_A = {0.030d, 0.020d, 0.010d, 0.005d};
    static final double[] DECAY_T = {10.0d, 120.0d, 900.0d, 7200.0d};
    static final double PROMPT = 0.935d;

    static final double XE_SPEED = 10.0d;
    static final double L_I = 2.87e-5d * XE_SPEED;
    static final double L_X = 2.09e-5d * XE_SPEED;
    static final double B_X = 7.8e-5d * XE_SPEED;
    static final double Y_X = L_X + B_X;
    public static final double XE_WORTH = 2_700.0d;

    public static final double PILOT_WORTH = 2_500.0d;
    public static final double STOP_WORTH = 7_500.0d;
    public static final double BORON_WORTH = 9.0d;
    static final double ROD_SPEED = 0.02d;
    static final double DROP_SPEED = 0.5d;
    public static final double BORON_REFUEL = 2_500.0d;
    public static final double BORON_MAX = 3_000.0d;
    static final double DILUTE_FAST = 10.0d;
    static final double DILUTE = 5.0d;
    static final double DILUTE_SLOW = 2.0d;
    static final double BORATE = 2.0d;
    static final double BORATE_FAST = 10.0d;
    static final double DOPPLER = -2.5d;
    static final double MTC = -30.0d;
    static final double MTC_BORON = 0.012d;
    static final double LEAKAGE = 6_000.0d;
    static final double BURN_LOSS = 1.3d;
    /** La marge d'arret exigee avant de sortir les grappes d'arret, ou de charger un assemblage. */
    public static final double MARGIN_START = 1_000.0d;
    public static final double MARGIN_REFUEL = 2_000.0d;

    public static final double TRIP_POWER = 1.09d;
    public static final double TRIP_P_HIGH = 166.0d;
    public static final double TRIP_P_LOW = 131.0d;
    public static final double TRIP_T_AVG = 325.0d;
    public static final double TRIP_SUBCOOLING = 15.0d;
    public static final double TRIP_SG_LEVEL = 0.25d;
    public static final double TRIP_PERIOD = 3.0d;

    public enum Mode {
        /** Les grappes descendent (ou sont en bas) : le reacteur est a l'arret. */
        ARRET,
        /** Demarrage et regulation automatique. */
        MARCHE,
        /** L'arret d'urgence : les grappes sont tombees, il faut rearmer. */
        AU
    }

    public enum Trip {
        NONE("aucun"),
        MANUEL("arret d'urgence manuel"),
        PUISSANCE("puissance neutronique haute (109 %)"),
        PUISSANCE_LINEIQUE("puissance d'un assemblage trop haute"),
        PERIODE("periode trop courte"),
        PRESSION_HAUTE("pression primaire haute (166 bar)"),
        PRESSION_BASSE("pression primaire basse (131 bar)"),
        TEMPERATURE("temperature moyenne haute (325 degres)"),
        EBULLITION("marge a l'ebullition perdue"),
        NIVEAU_GV("niveau bas des generateurs de vapeur");

        public final String label;

        Trip(String label) {
            this.label = label;
        }
    }

    // -- L'etat ----------------------------------------------------------------------------------

    private final int[] types = new int[CORE];
    private final double[] burnup = new double[CORE];
    private Mode mode = Mode.ARRET;
    private Trip trip = Trip.NONE;
    private double n = SOURCE;
    private double c = SOURCE;
    private final double[] decay = new double[4];
    private double iodine;
    private double xenon;
    private double tAvg = T_SAT;
    private double tFuel = T_SAT;
    private double tLag = T_SAT;
    private double pressure = P_PRIMARY;
    private double pilot = 1.0d;
    private double stop = 1.0d;
    private double boron = BORON_REFUEL;
    private double reserve;
    private double setpoint = 1.0d;
    private double target;

    // -- Ce que le dernier tick a donne ------------------------------------------------------------

    private double heat;
    private double removed;
    private double rho;
    private double hottest;
    private boolean waiting;

    public EprCore() {
        Arrays.fill(types, -1);
    }

    // -- Le combustible ----------------------------------------------------------------------------

    public int loaded() {
        int count = 0;
        for (int type : types) {
            if (type >= 0) {
                count++;
            }
        }
        return count;
    }

    public int spent() {
        int count = 0;
        for (int i = 0; i < CORE; i++) {
            if (types[i] >= 0 && burnup[i] >= 0.999d) {
                count++;
            }
        }
        return count;
    }

    public EprFuel fuel(int index) {
        return EprFuel.byOrdinal(types[index]);
    }

    public double burnup(int index) {
        return burnup[index];
    }

    /** L'epuisement moyen des assemblages charges (0 a 1). */
    public double averageBurnup() {
        double sum = 0.0d;
        int count = 0;
        for (int i = 0; i < CORE; i++) {
            if (types[i] >= 0) {
                sum += burnup[i];
                count++;
            }
        }
        return count == 0 ? 0.0d : sum / count;
    }

    /** On peut ouvrir la cuve : a l'arret, grappes en bas, puissance nulle. */
    public boolean canRefuel() {
        return mode != Mode.MARCHE && pilot >= 0.999d && stop >= 0.999d && n < 1.0e-3d;
    }

    /** La reactivite du coeur avec un assemblage de plus, toutes grappes inserees. */
    public double marginWith(EprFuel extra) {
        double r = rhoFuel(extra) - PILOT_WORTH - STOP_WORTH - boronWorth(extra) * boron - XE_WORTH * xenon
                + feedback();
        return -r;
    }

    /** Charge un assemblage neuf, si la cuve est ouverte et la marge d'arret tenue. */
    public boolean load(EprFuel fuel) {
        if (!canRefuel() || marginWith(fuel) < MARGIN_REFUEL) {
            return false;
        }
        for (int i = 0; i < CORE; i++) {
            if (types[i] < 0) {
                types[i] = fuel.ordinal();
                burnup[i] = 0.0d;
                return true;
            }
        }
        return false;
    }

    /** L'assemblage le plus use (pour le decharger), ou -1. Seuls comptent ceux au-dessus de {@code min}. */
    public int mostBurnt(double min) {
        int best = -1;
        for (int i = 0; i < CORE; i++) {
            if (types[i] >= 0 && burnup[i] >= min && (best < 0 || burnup[i] > burnup[best])) {
                best = i;
            }
        }
        return best;
    }

    /** Retire un assemblage de la cuve ouverte : rend son combustible, ou {@code null}. */
    public EprFuel unload(int index) {
        if (!canRefuel() || index < 0 || index >= CORE || types[index] < 0) {
            return null;
        }
        EprFuel fuel = EprFuel.byOrdinal(types[index]);
        types[index] = -1;
        burnup[index] = 0.0d;
        return fuel;
    }

    // -- La conduite -------------------------------------------------------------------------------

    public Mode mode() {
        return mode;
    }

    public Trip trip() {
        return trip;
    }

    /** Demarrer : de l'arret a la marche (il faut du combustible ; apres un arret d'urgence, rearmer). */
    public boolean start() {
        if (mode != Mode.ARRET || loaded() == 0) {
            return false;
        }
        mode = Mode.MARCHE;
        target = Math.min(target, n);
        return true;
    }

    /** L'arret normal : les grappes descendent a leur vitesse. */
    public void stop() {
        if (mode == Mode.MARCHE) {
            mode = Mode.ARRET;
        }
    }

    public void scram(Trip reason) {
        if (mode != Mode.AU) {
            mode = Mode.AU;
            trip = reason;
        }
    }

    /** Rearmer apres un arret d'urgence : possible une fois les grappes en bas. */
    public boolean rearm() {
        if (mode != Mode.AU || pilot < 0.999d || stop < 0.999d) {
            return false;
        }
        mode = Mode.ARRET;
        trip = Trip.NONE;
        return true;
    }

    public void setSetpoint(double value) {
        setpoint = Math.max(0.0d, Math.min(1.0d, value));
    }

    public double setpoint() {
        return setpoint;
    }

    /** Ajoute du bore a la reserve (en ppm du primaire). */
    public void addReserve(double ppm) {
        reserve = Math.min(BORON_MAX * 4, reserve + ppm);
    }

    public double reserve() {
        return reserve;
    }

    /** Monte le bore depuis la reserve, a la vitesse donnee (ppm/s) : rend vrai s'il a monte. */
    public boolean borate(double rate) {
        double add = Math.min(Math.min(rate * DT, reserve), BORON_MAX - boron);
        if (add <= 0.0d) {
            return false;
        }
        boron += add;
        reserve -= add;
        return true;
    }

    // -- Les mesures -------------------------------------------------------------------------------

    /** La puissance neutronique, en fraction de la nominale. */
    public double power() {
        return n;
    }

    /** La chaleur donnee a l'eau au dernier tick (TU/t), residuelle comprise. */
    public double heat() {
        return heat;
    }

    /** La chaleur residuelle (TU/t). */
    public double decayHeat() {
        double sum = 0.0d;
        for (double g : decay) {
            sum += g;
        }
        return sum;
    }

    /** La chaleur reprise par les generateurs de vapeur au dernier tick (TU/t). */
    public double removed() {
        return removed;
    }

    public double reactivity() {
        return rho;
    }

    /** La periode (s) : infinie si la puissance ne monte pas. */
    public double period() {
        return periodOf(rho);
    }

    public double tAvg() {
        return tAvg;
    }

    public double tHot() {
        return tAvg + DT_CORE * heat / P_NOM / 2.0d;
    }

    public double tCold() {
        return tAvg - DT_CORE * heat / P_NOM / 2.0d;
    }

    public double tFuel() {
        return tFuel;
    }

    public double pressure() {
        return pressure;
    }

    public double pilot() {
        return pilot;
    }

    public double stopBank() {
        return stop;
    }

    public double boron() {
        return boron;
    }

    public double xenonPcm() {
        return XE_WORTH * xenon;
    }

    /** La consigne courante (la rampe vers la consigne). */
    public double target() {
        return target;
    }

    /** La puissance de l'assemblage le plus charge (TU/t). */
    public double hottest() {
        return hottest;
    }

    /** La regulation attend du bore (marge d'arret, ou cuve a reborer). */
    public boolean waitingForBoron() {
        return waiting;
    }

    /** La saturation de l'eau a une pression (bar) : 344,5 degres a 155 bar, 292 a 77. */
    public static double saturation(double bar) {
        return 179.9d * Math.pow(Math.max(1.0d, bar) / 10.0d, 0.237d);
    }

    /** La puissance au-dela de laquelle la regulation ne monte pas : 2 500 TU/t par assemblage. */
    public double ceiling() {
        return Math.min(1.0d, loaded() * P_ASSEMBLY_LIMIT / P_NOM);
    }

    // -- Le tick -----------------------------------------------------------------------------------

    /**
     * Un tick. {@code sgLevel} : l'eau des generateurs de vapeur (0 a 1) ; {@code waterHeat} : la
     * chaleur que leur eau peut prendre ce tick (TU). Rend la chaleur passee aux generateurs (TU).
     */
    public double tick(double sgLevel, double waterHeat) {
        control();
        rho = reactivity(pilot, stop);
        double beta = beta();
        double r = Math.min(rho, 0.99d * beta);
        c *= Math.exp(LAMBDA * r / (beta - r) * DT);
        double next = beta * c / (beta - r);
        if (rho > 0.99d * beta) {
            // surcritique prompt : l'excursion, que seule la contre-reaction Doppler arrete
            next *= Math.exp(Math.min(5.0d, (rho - 0.99d * beta) * 1.0e-5d / 2.0e-5d * DT));
            c = Math.max(c, next * 0.5d);
        }
        n = Math.max(SOURCE, Math.min(next, 50.0d));
        c = Math.max(c, SOURCE);
        double fission = n * P_NOM;
        burn(fission);
        for (int i = 0; i < decay.length; i++) {
            decay[i] += (DECAY_A[i] * fission - decay[i]) * (1.0d - Math.exp(-DT / DECAY_T[i]));
        }
        heat = PROMPT * fission + decayHeat();
        iodine += L_I * (n - iodine) * DT;
        xenon += (Y_X * (0.05d * n + 0.95d * iodine) - (L_X + B_X * n) * xenon) * DT;
        double bundle = Math.max(0.0d, Math.min(1.0d, sgLevel / 0.10d));
        double q = Math.max(0.0d, Math.min(UA * Math.max(0.0d, tAvg - T_SAT) * bundle, waterHeat));
        removed = q;
        tAvg += (heat + PUMPS - q) / C_P;
        int count = loaded();
        double perAssembly = count == 0 ? 0.0d : fission / count;
        double fuelTarget = tAvg + FUEL_RISE * perAssembly / P_ASSEMBLY;
        tFuel += (fuelTarget - tFuel) * (1.0d - Math.exp(-DT / TAU_FUEL));
        tLag += (tAvg - tLag) * (1.0d - Math.exp(-DT / TAU_PZR));
        pressure = Math.max(100.0d, Math.min(P_RELIEF, P_PRIMARY + P_GAIN * (tAvg - tLag)));
        protect(sgLevel);
        return q;
    }

    private void control() {
        waiting = false;
        if (mode == Mode.AU) {
            pilot = Math.min(1.0d, pilot + DROP_SPEED * DT);
            stop = Math.min(1.0d, stop + DROP_SPEED * DT);
            target = 0.0d;
            return;
        }
        if (mode == Mode.ARRET) {
            pilot = Math.min(1.0d, pilot + ROD_SPEED * DT);
            stop = Math.min(1.0d, stop + ROD_SPEED * DT);
            target = 0.0d;
            return;
        }
        if (stop > 0.0d) {
            // avant de sortir les grappes d'arret : la marge d'arret, grappes de pilotage en bas
            if (-reactivity(1.0d, 0.0d) < MARGIN_START) {
                waiting = !borate(BORATE_FAST);
                return;
            }
            stop = Math.max(0.0d, stop - ROD_SPEED * DT);
            return;
        }
        double r = reactivity(pilot, stop);
        double per = periodOf(r);
        double goal = Math.min(Math.min(setpoint, ceiling()), n + 0.05d);
        double step = 0.01d * DT;
        if (target < goal) {
            target = Math.min(goal, target + step);
        } else if (target > goal) {
            target = Math.max(goal, target - step);
        }
        double error = target - n;
        double speed = Math.max(-ROD_SPEED, Math.min(ROD_SPEED, 0.5d * error));
        if (Math.abs(error) < 0.003d) {
            speed = 0.0d;
        }
        if (speed > 0.0d && per < 10.0d) {
            speed = 0.0d;
        }
        if (per < 6.0d) {
            speed = -ROD_SPEED;
        }
        pilot = Math.max(0.0d, Math.min(1.0d, pilot - speed * DT));
        // le bore garde les grappes de pilotage dans leur bande, de 15 a 45 % inserees
        if (pilot <= 0.15d) {
            double rate;
            if (n < 0.01d) {
                rate = r < -500.0d ? DILUTE_FAST : r < 300.0d ? DILUTE_SLOW : 0.0d;
            } else {
                rate = error > 0.003d || pilot < 0.10d ? DILUTE : 0.0d;
                if (per < 30.0d) {
                    rate = 0.0d;
                }
            }
            boron = Math.max(0.0d, boron - rate * DT);
        } else if (pilot > 0.45d && Math.abs(error) < 0.02d) {
            borate(BORATE);
        }
    }

    /** L'epuisement des assemblages : chacun brule a proportion de sa part de puissance. */
    private void burn(double fission) {
        double sum = 0.0d;
        for (int i = 0; i < CORE; i++) {
            if (types[i] >= 0) {
                sum += weight(i);
            }
        }
        hottest = 0.0d;
        if (sum <= 0.0d) {
            return;
        }
        for (int i = 0; i < CORE; i++) {
            if (types[i] < 0) {
                continue;
            }
            double share = fission * weight(i) / sum;
            hottest = Math.max(hottest, share);
            EprFuel fuel = EprFuel.byOrdinal(types[i]);
            burnup[i] = Math.min(1.0d, burnup[i] + share / fuel.energy);
        }
    }

    /** La part de puissance d'un assemblage : un neuf en donne plus, un epuise plus du tout. */
    private double weight(int index) {
        return burnup[index] >= 1.0d ? 0.0d : Math.max(0.2d, 1.3d - burnup[index]);
    }

    private void protect(double sgLevel) {
        if (mode == Mode.AU || (mode == Mode.ARRET && stop >= 0.999d && pilot >= 0.999d)) {
            return;
        }
        Trip reason = Trip.NONE;
        if (n > TRIP_POWER) {
            reason = Trip.PUISSANCE;
        } else if (hottest > P_ASSEMBLY_TRIP) {
            reason = Trip.PUISSANCE_LINEIQUE;
        } else if (periodOf(rho) < TRIP_PERIOD) {
            reason = Trip.PERIODE;
        } else if (pressure > TRIP_P_HIGH) {
            reason = Trip.PRESSION_HAUTE;
        } else if (pressure < TRIP_P_LOW) {
            reason = Trip.PRESSION_BASSE;
        } else if (tAvg > TRIP_T_AVG) {
            reason = Trip.TEMPERATURE;
        } else if (tHot() > saturation(pressure) - TRIP_SUBCOOLING) {
            reason = Trip.EBULLITION;
        } else if (sgLevel < TRIP_SG_LEVEL && n > 0.02d) {
            reason = Trip.NIVEAU_GV;
        }
        if (reason != Trip.NONE) {
            scram(reason);
        }
    }

    // -- La reactivite -----------------------------------------------------------------------------

    private double reactivity(double pilotIn, double stopIn) {
        return rhoFuel(null) - PILOT_WORTH * sCurve(pilotIn) - STOP_WORTH * sCurve(stopIn)
                - boronWorth(null) * boron - XE_WORTH * xenon + feedback();
    }

    private double feedback() {
        return DOPPLER * (tFuel - T_SAT) + (MTC + MTC_BORON * boron) * (tAvg - T_SAT);
    }

    /** La reactivite du combustible charge (et d'un assemblage neuf de plus, s'il est donne). */
    private double rhoFuel(EprFuel extra) {
        double sum = 0.0d;
        int count = 0;
        for (int i = 0; i < CORE; i++) {
            if (types[i] >= 0) {
                sum += EprFuel.byOrdinal(types[i]).rho0 * (1.0d - BURN_LOSS * burnup[i]);
                count++;
            }
        }
        if (extra != null) {
            sum += extra.rho0;
            count++;
        }
        return sum / CORE - LEAKAGE * (1.0d - count / (double) CORE);
    }

    /** Le poids du bore (pcm par ppm) : un tiers de moins pour la part de plutonium du coeur. */
    private double boronWorth(EprFuel extra) {
        int count = 0;
        int plutonium = 0;
        for (int type : types) {
            if (type >= 0) {
                count++;
                if (EprFuel.byOrdinal(type).plutonium) {
                    plutonium++;
                }
            }
        }
        if (extra != null) {
            count++;
            plutonium += extra.plutonium ? 1 : 0;
        }
        return BORON_WORTH * (1.0d - 0.35d * (count == 0 ? 0.0d : plutonium / (double) count));
    }

    /** La part de neutrons retardes du coeur, ponderee par la puissance (pcm). */
    private double beta() {
        double sum = 0.0d;
        double weights = 0.0d;
        for (int i = 0; i < CORE; i++) {
            if (types[i] >= 0) {
                double w = Math.max(weight(i), 0.05d);
                sum += w * EprFuel.byOrdinal(types[i]).beta;
                weights += w;
            }
        }
        return weights <= 0.0d ? 650.0d : sum / weights;
    }

    private double periodOf(double r) {
        double beta = beta();
        if (r <= 1.0d) {
            return Double.POSITIVE_INFINITY;
        }
        if (r >= 0.99d * beta) {
            return 0.01d;
        }
        return (beta - r) / (LAMBDA * r);
    }

    /** La courbe en S d'une grappe : sa valeur selon son insertion (0 a 1). */
    static double sCurve(double x) {
        return x - Math.sin(2.0d * Math.PI * x) / (2.0d * Math.PI);
    }

    // -- La sauvegarde -----------------------------------------------------------------------------

    private static final int VERSION = 1;

    /** L'etat en nombres (la version d'abord). */
    public double[] saveState() {
        return new double[] {VERSION, mode.ordinal(), trip.ordinal(), n, c, decay[0], decay[1], decay[2], decay[3],
            iodine, xenon, tAvg, tFuel, tLag, pressure, pilot, stop, boron, reserve, setpoint, target};
    }

    public void loadState(double[] s) {
        if (s == null || s.length < 21 || (int) s[0] != VERSION) {
            return;
        }
        mode = Mode.values()[Math.max(0, Math.min(Mode.values().length - 1, (int) s[1]))];
        trip = Trip.values()[Math.max(0, Math.min(Trip.values().length - 1, (int) s[2]))];
        n = Math.max(SOURCE, s[3]);
        c = Math.max(SOURCE, s[4]);
        for (int i = 0; i < 4; i++) {
            decay[i] = Math.max(0.0d, s[5 + i]);
        }
        iodine = s[9];
        xenon = s[10];
        tAvg = s[11];
        tFuel = s[12];
        tLag = s[13];
        pressure = s[14];
        pilot = s[15];
        stop = s[16];
        boron = s[17];
        reserve = s[18];
        setpoint = s[19];
        target = s[20];
    }

    /** Les assemblages : le type de chacun (-1 : vide). */
    public int[] saveTypes() {
        return types.clone();
    }

    /** Les assemblages : l'epuisement de chacun, en millioniemes. */
    public int[] saveBurnup() {
        int[] out = new int[CORE];
        for (int i = 0; i < CORE; i++) {
            out[i] = (int) Math.round(burnup[i] * 1_000_000.0d);
        }
        return out;
    }

    public void loadAssemblies(int[] savedTypes, int[] savedBurnup) {
        Arrays.fill(types, -1);
        Arrays.fill(burnup, 0.0d);
        if (savedTypes == null || savedBurnup == null) {
            return;
        }
        for (int i = 0; i < Math.min(CORE, Math.min(savedTypes.length, savedBurnup.length)); i++) {
            if (EprFuel.byOrdinal(savedTypes[i]) != null) {
                types[i] = savedTypes[i];
                burnup[i] = Math.max(0.0d, Math.min(1.0d, savedBurnup[i] / 1_000_000.0d));
            }
        }
    }
}
