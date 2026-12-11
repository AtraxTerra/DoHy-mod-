package fr.atraxterra.dohy.nuclear.epr;

import java.util.Locale;

/**
 * Ce que le pupitre de conduite montre, en octets : le serveur l'ecrit, l'ecran du pupitre et ses
 * ecrans dans le monde le lisent. Rien de Minecraft ici.
 *
 * <p>Par grappe : son insertion et sa demande (en demi-pour-cent), son groupe. Par assemblage : sa
 * puissance (par pas de 12 TU/t), son combustible et son usure. La courbe de puissance (une mesure
 * par seconde, par pas de 5 pour mille), les six ecrans de mesure (ce qu'ils affichent, pour quels
 * assemblages), et les mesures d'ensemble.
 */
public final class EprConsoleState {

    public static final int SCREENS = 6;
    public static final int HISTORY = 150;
    /** Un choix d'assemblages : un bit chacun. */
    public static final int CELL_BYTES = (EprCore.CORE + 7) / 8;

    /** Ce qu'un ecran de mesure affiche, pour les assemblages qu'on lui a donnes. */
    public static final int KIND_OFF = 0;
    public static final int KIND_POWER = 1;
    public static final int KIND_BURNUP = 2;
    public static final int KIND_XENON = 3;
    public static final int KIND_FUEL = 4;
    public static final int KIND_RODS = 5;
    public static final int KINDS = 6;
    private static final String[] KIND_LABELS = {"ETEINT", "PUISSANCE", "USURE", "XENON", "COMBUSTIBLE",
        "EXTRACTION"};

    public static final int AT_RODS = 0;
    public static final int AT_DEMAND = AT_RODS + EprRods.COUNT;
    public static final int AT_GROUPS = AT_DEMAND + EprRods.COUNT;
    public static final int AT_POWER = AT_GROUPS + EprRods.COUNT;
    public static final int AT_FUEL = AT_POWER + EprCore.CORE;
    public static final int AT_HISTORY = AT_FUEL + EprCore.CORE;
    public static final int AT_KINDS = AT_HISTORY + HISTORY;
    public static final int AT_CELLS = AT_KINDS + SCREENS;
    public static final int AT_BORON = AT_CELLS + SCREENS * CELL_BYTES;
    public static final int AT_BORON_TARGET = AT_BORON + 2;
    public static final int AT_MARGIN = AT_BORON_TARGET + 2;
    public static final int AT_TOTAL = AT_MARGIN + 2;
    public static final int AT_XENON = AT_TOTAL + 2;
    public static final int AT_T_FUEL = AT_XENON + 2;
    public static final int AT_HOTTEST = AT_T_FUEL + 2;
    public static final int AT_FLAGS = AT_HOTTEST + 2;
    public static final int AT_DISTANCE = AT_FLAGS + 1;
    public static final int AT_MODE = AT_DISTANCE + 1;
    public static final int AT_TRIP = AT_MODE + 1;
    public static final int AT_SETPOINT = AT_TRIP + 1;
    public static final int AT_STOP = AT_SETPOINT + 1;
    public static final int AT_PILOT = AT_STOP + 1;
    public static final int SIZE = AT_PILOT + 1;

    public static final int POWER_STEP = 12;
    public static final int HISTORY_STEP = 5;
    public static final int FLAG_LINKED = 1;
    public static final int FLAG_MANUAL = 2;
    public static final int FLAG_SKEWED = 4;
    public static final int FLAG_BORON = 8;
    public static final int FLAG_DAMAGED = 16;

    private final byte[] data;

    public EprConsoleState() {
        this(new byte[SIZE]);
    }

    /** Lit un etat recu ; un tableau d'une autre taille donne un etat vide. */
    public EprConsoleState(byte[] data) {
        this.data = data != null && data.length == SIZE ? data : new byte[SIZE];
    }

    public byte[] bytes() {
        return data;
    }

    // -- L'ecriture (le serveur) ---------------------------------------------------------------------

    public static int scaled(double value, int max) {
        return (int) Math.max(0L, Math.min(max, Math.round(value)));
    }

    public void put(int at, int value) {
        data[at] = (byte) value;
    }

    public void put2(int at, int value) {
        data[at] = (byte) (value >> 8);
        data[at + 1] = (byte) value;
    }

    /** Ecrit l'etat d'un coeur : ses grappes, ses assemblages, ses mesures. */
    public void write(EprCore core) {
        for (int k = 0; k < EprRods.COUNT; k++) {
            put(AT_RODS + k, scaled(core.rod(k) * 200.0d, 200));
            put(AT_DEMAND + k, scaled(core.rodDemand(k) * 200.0d, 200));
            put(AT_GROUPS + k, core.group(k));
        }
        for (int i = 0; i < EprCore.CORE; i++) {
            put(AT_POWER + i, scaled(core.assemblyPower(i) / POWER_STEP, 255));
            EprFuel fuel = core.fuel(i);
            put(AT_FUEL + i, fuel == null ? 0xF0 : (Math.min(14, fuel.ordinal()) << 4)
                    | (int) Math.min(15, Math.floor(core.burnup(i) * 15.999d)));
        }
        put2(AT_BORON, scaled(core.boron(), 0xFFFF));
        put2(AT_BORON_TARGET, scaled(core.boronTarget(), 0xFFFF));
        put2(AT_MARGIN, (int) Math.max(-32_768L, Math.min(32_767L, Math.round(core.margin() / 10.0d))));
        put2(AT_TOTAL, scaled(core.power() * 1000.0d, 0xFFFF));
        put2(AT_XENON, scaled(core.xenonPcm(), 0xFFFF));
        put2(AT_T_FUEL, scaled(core.tFuel(), 0xFFFF));
        put2(AT_HOTTEST, scaled(core.hottest(), 0xFFFF));
        put(AT_FLAGS, FLAG_LINKED | (core.manual() ? FLAG_MANUAL : 0) | (core.rodsAligned() ? 0 : FLAG_SKEWED)
                | (core.waitingForBoron() ? FLAG_BORON : 0)
                | (core.damage() > 0.0d || core.melt() != EprCore.Melt.NONE ? FLAG_DAMAGED : 0));
        put(AT_MODE, core.mode().ordinal());
        put(AT_TRIP, core.trip().ordinal());
        put(AT_SETPOINT, scaled(core.setpoint() * 100.0d, 100));
        put(AT_STOP, scaled(core.stopBank() * 200.0d, 200));
        put(AT_PILOT, scaled(core.pilot() * 200.0d, 200));
    }

    /** Ecrit un ecran de mesure : ce qu'il affiche, pour quels assemblages. */
    public void writeScreen(int screen, int kind, boolean[] cells) {
        put(AT_KINDS + screen, kind);
        for (int i = 0; i < EprCore.CORE; i++) {
            int at = AT_CELLS + screen * CELL_BYTES + i / 8;
            int bit = 1 << (i % 8);
            data[at] = (byte) (cells[i] ? data[at] | bit : data[at] & ~bit);
        }
    }

    // -- La lecture ----------------------------------------------------------------------------------

    private int at(int index) {
        return data[index] & 0xFF;
    }

    private int at2(int index) {
        return (at(index) << 8) | at(index + 1);
    }

    public boolean flag(int bit) {
        return (at(AT_FLAGS) & bit) != 0;
    }

    public boolean linked() {
        return flag(FLAG_LINKED);
    }

    public boolean manual() {
        return flag(FLAG_MANUAL);
    }

    /** L'insertion d'une grappe (0 : sortie, 1 : en bas), et celle que l'operateur demande. */
    public double rod(int rod) {
        return at(AT_RODS + rod) / 200.0d;
    }

    public double rodDemand(int rod) {
        return at(AT_DEMAND + rod) / 200.0d;
    }

    public int group(int rod) {
        return Math.min(EprRods.GROUPS - 1, at(AT_GROUPS + rod));
    }

    /** La puissance d'un assemblage (TU/t). */
    public int power(int assembly) {
        return at(AT_POWER + assembly) * POWER_STEP;
    }

    /** Le combustible d'un assemblage (-1 : la place est vide) et son usure (0 a 15). */
    public int fuelType(int assembly) {
        int type = at(AT_FUEL + assembly) >> 4;
        return type == 15 ? -1 : type;
    }

    public int burnup(int assembly) {
        return at(AT_FUEL + assembly) & 0xF;
    }

    /** La puissance d'il y a {@code back} secondes, en pour mille. */
    public int history(int back) {
        return at(AT_HISTORY + back) * HISTORY_STEP;
    }

    public int screenKind(int screen) {
        return Math.min(KINDS - 1, at(AT_KINDS + screen));
    }

    public boolean screenCell(int screen, int assembly) {
        return (at(AT_CELLS + screen * CELL_BYTES + assembly / 8) & (1 << (assembly % 8))) != 0;
    }

    public int boron() {
        return at2(AT_BORON);
    }

    /** La cible de bore du pilotage manuel (ppm). */
    public int boronTarget() {
        return at2(AT_BORON_TARGET);
    }

    /** La marge d'arret (pcm) : l'antireactivite si toutes les grappes tombaient. */
    public int margin() {
        return (short) at2(AT_MARGIN) * 10;
    }

    /** La puissance du coeur, en pour mille de la nominale. */
    public int total() {
        return at2(AT_TOTAL);
    }

    public int xenon() {
        return at2(AT_XENON);
    }

    public int fuelTemperature() {
        return at2(AT_T_FUEL);
    }

    /** La puissance de l'assemblage le plus charge (TU/t). */
    public int hottest() {
        return at2(AT_HOTTEST);
    }

    /** La distance du pupitre a son reacteur (blocs). */
    public int distance() {
        return at(AT_DISTANCE);
    }

    public EprCore.Mode mode() {
        return EprCore.Mode.values()[Math.min(EprCore.Mode.values().length - 1, at(AT_MODE))];
    }

    public EprCore.Trip trip() {
        return EprCore.Trip.values()[Math.min(EprCore.Trip.values().length - 1, at(AT_TRIP))];
    }

    public int setpoint() {
        return at(AT_SETPOINT);
    }

    /** L'insertion moyenne des grappes d'arret, de pilotage (0 a 1). */
    public double stopBank() {
        return at(AT_STOP) / 200.0d;
    }

    public double pilotBank() {
        return at(AT_PILOT) / 200.0d;
    }

    // -- Les ecrans de mesure ------------------------------------------------------------------------

    public static String kindLabel(int kind) {
        return KIND_LABELS[Math.max(0, Math.min(KINDS - 1, kind))];
    }

    /** L'extraction d'une grappe, en pour cent (0 : en bas, 100 : sortie). */
    public static int extraction(double insertion) {
        return (int) Math.round((1.0d - insertion) * 100.0d);
    }

    /** Un grand nombre, ses milliers separes d'une espace. */
    public static String big(long v) {
        String digits = Long.toString(Math.abs(v));
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                out.append(' ');
            }
            out.append(digits.charAt(i));
        }
        return (v < 0 ? "-" : "") + out;
    }

    /** Ce qu'affiche un ecran de mesure, pour les assemblages qu'on lui a donnes ("" : eteint). */
    public String readout(int screen) {
        double sum = 0.0d;
        int count = 0;
        switch (screenKind(screen)) {
            case KIND_POWER -> {
                for (int i = 0; i < EprCore.CORE; i++) {
                    if (screenCell(screen, i) && fuelType(i) >= 0) {
                        sum += power(i);
                        count++;
                    }
                }
                return count == 0 ? "--" : big(Math.round(sum / count)) + " TU/T";
            }
            case KIND_BURNUP -> {
                for (int i = 0; i < EprCore.CORE; i++) {
                    if (screenCell(screen, i) && fuelType(i) >= 0) {
                        sum += burnup(i) * 100.0d / 15.0d;
                        count++;
                    }
                }
                return count == 0 ? "--" : String.format(Locale.ROOT, "%.0f %%", sum / count);
            }
            case KIND_XENON -> {
                return "-" + big(xenon()) + " PCM";
            }
            case KIND_FUEL -> {
                return fuelTemperature() + " C";
            }
            case KIND_RODS -> {
                for (int k = 0; k < EprRods.COUNT; k++) {
                    if (screenCell(screen, EprRods.assemblyOf(k))) {
                        sum += extraction(rod(k));
                        count++;
                    }
                }
                return count == 0 ? "--" : String.format(Locale.ROOT, "%.0f %%", sum / count);
            }
            default -> {
                return "";
            }
        }
    }

    /** Un choix d'assemblages, d'un bit chacun. */
    public static boolean[] unpack(byte[] bits) {
        boolean[] out = new boolean[EprCore.CORE];
        for (int i = 0; bits != null && i < EprCore.CORE && i / 8 < bits.length; i++) {
            out[i] = (bits[i / 8] & (1 << (i % 8))) != 0;
        }
        return out;
    }

    public static byte[] pack(boolean[] selection) {
        byte[] out = new byte[CELL_BYTES];
        for (int i = 0; i < EprCore.CORE; i++) {
            if (selection[i]) {
                out[i / 8] |= (byte) (1 << (i % 8));
            }
        }
        return out;
    }
}
