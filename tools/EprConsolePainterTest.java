package fr.atraxterra.dohy.client.epr;

import fr.atraxterra.dohy.nuclear.epr.EprConsoleState;
import fr.atraxterra.dohy.nuclear.epr.EprCore;
import fr.atraxterra.dohy.nuclear.epr.EprFuel;
import fr.atraxterra.dohy.nuclear.epr.EprRods;
import java.util.Arrays;

/**
 * Test des ecrans du pupitre, sans Minecraft : {@link EprConsolePainter} ne dessine que des
 * rectangles sur une toile. Un rectangle hors de l'image arreterait le rendu du jeu : on peint donc
 * tous les etats (eteint, arret, marche, manuel desaligne, alarme, textes les plus longs) et on
 * verifie que rien ne deborde, que l'image n'est pas vide et qu'elle change avec l'etat.
 *
 * <pre>
 *   javac -d /tmp/epr src/main/java/fr/atraxterra/dohy/nuclear/epr/{EprCore,EprFuel,EprRods,EprShapes,
 *       EprConsoleState}.java src/main/java/fr/atraxterra/dohy/client/epr/EprConsolePainter.java
 *       tools/EprConsolePainterTest.java
 *   java -cp /tmp/epr fr.atraxterra.dohy.client.epr.EprConsolePainterTest
 * </pre>
 */
public final class EprConsolePainterTest {

    private static int failures;
    private static double water = 4_000_000.0d;

    private EprConsolePainterTest() {
    }

    private static void run(EprCore c, double seconds) {
        long ticks = Math.round(seconds / 0.05d);
        for (long i = 0; i < ticks; i++) {
            double q = c.tick(water / 4_000_000.0d, water * 220.0d);
            water = Math.min(4_000_000.0d, water - q / 220.0d + 3000.0d);
        }
    }

    /** Peint un etat ; rend l'image, ou null si un rectangle en sort. */
    private static int[] paint(String name, EprConsoleState state, int etat) {
        int[] image = new int[EprConsolePainter.WIDTH * EprConsolePainter.HEIGHT];
        boolean[] out = new boolean[1];
        EprConsolePainter.paint((x, y, width, height, color) -> {
            if (x < 0 || y < 0 || width <= 0 || height <= 0 || x + width > EprConsolePainter.WIDTH
                    || y + height > EprConsolePainter.HEIGHT) {
                out[0] = true;
                return;
            }
            for (int j = y; j < y + height; j++) {
                Arrays.fill(image, j * EprConsolePainter.WIDTH + x, j * EprConsolePainter.WIDTH + x + width, color);
            }
        }, state, etat);
        if (out[0]) {
            failures++;
            System.out.println("ECHEC : " + name + " dessine hors de l'image");
        }
        int white = image[EprConsolePainter.WHITE_Y * EprConsolePainter.WIDTH + EprConsolePainter.WHITE_X];
        if (white != 0xFFFFFFFF) {
            failures++;
            System.out.println("ECHEC : " + name + " : le point blanc des voyants manque");
        }
        return image;
    }

    private static EprConsoleState state(EprCore core, int... kinds) {
        EprConsoleState state = new EprConsoleState();
        boolean[] all = new boolean[EprCore.CORE];
        Arrays.fill(all, true);
        for (int s = 0; s < EprConsoleState.SCREENS; s++) {
            state.writeScreen(s, kinds[s % kinds.length], all);
        }
        if (core != null) {
            state.write(core);
            for (int i = 0; i < EprConsoleState.HISTORY; i++) {
                state.put(EprConsoleState.AT_HISTORY + i, 255 - i);
            }
            state.put(EprConsoleState.AT_DISTANCE, 48);
        }
        return state;
    }

    private static int colors(int[] image) {
        return (int) Arrays.stream(image).distinct().count();
    }

    public static void main(String[] args) {
        EprCore c = new EprCore();
        c.addReserve(12000);
        for (int i = 0; i < EprCore.CORE; i++) {
            int guard = 0;
            while (!c.load(i % 5 == 0 ? EprFuel.MOX : EprFuel.MEU) && guard++ < 200000) {
                c.borate(10.0d);
            }
        }
        int[] off = paint("eteint", state(null, 1, 5, 2, 3, 4, 0), 0);
        int[] stopped = paint("arret", state(c, 1, 5, 2, 3, 4, 0), 1);
        c.start();
        run(c, 900);
        int[] running = paint("marche", state(c, 1, 5, 2, 3, 4, 0), 2);
        c.setManual(true);
        c.demand(EprRods.rodAt(EprRods.assembly(8, 8)), 1.0d);
        run(c, 30);
        int[] skewed = paint("manuel, desaligne", state(c, 1, 1, 1, 1, 1, 1), 2);
        for (EprCore.Trip trip : EprCore.Trip.values()) {
            EprCore tripped = new EprCore();
            tripped.loadAssemblies(c.saveTypes(), c.saveBurnup());
            tripped.loadState(c.saveState());
            tripped.scram(trip);
            paint("alarme " + trip, state(tripped, 3, 4, 5, 2, 1, 0), 3);
        }
        // les plus grands nombres : tout a fond
        EprConsoleState full = state(c, 1, 2, 3, 4, 5, 1);
        for (int at = EprConsoleState.AT_BORON; at < EprConsoleState.AT_FLAGS; at++) {
            full.put(at, 0xFF);
        }
        for (int i = 0; i < EprCore.CORE; i++) {
            full.put(EprConsoleState.AT_POWER + i, 0xFF);
        }
        paint("tout a fond", full, 3);
        full.put(EprConsoleState.AT_FLAGS, 0xFF);
        paint("tous les drapeaux", full, 2);

        if (colors(off) > 8 || colors(running) <= colors(off) || colors(skewed) <= colors(running)) {
            failures++;
            System.out.println("ECHEC : l'ecran eteint devrait etre presque uni (" + colors(off)
                    + " couleurs), l'ecran en marche plus colore (" + colors(running)
                    + "), et plus encore grappes desalignees (" + colors(skewed) + ")");
        }
        if (Arrays.equals(stopped, running) || Arrays.equals(running, skewed)) {
            failures++;
            System.out.println("ECHEC : l'image ne change pas avec l'etat du coeur");
        }
        // l'echelle de puissance : sombre a zero, claire a la nominale, rouge au-dela
        int cold = EprConsolePainter.powerColor(0.0d);
        int nominal = EprConsolePainter.powerColor(1.0d);
        int over = EprConsolePainter.powerColor(1.5d);
        if ((cold >> 8 & 0xFF) > 0x40 || (nominal >> 8 & 0xFF) < 0xE0 || (over >> 16 & 0xFF) < 0xE0
                || (over & 0xFF) > 0x60) {
            failures++;
            System.out.println("ECHEC : echelle de puissance " + Integer.toHexString(cold) + " "
                    + Integer.toHexString(nominal) + " " + Integer.toHexString(over));
        }
        if (failures > 0) {
            System.out.println(failures + " echec(s)");
            System.exit(1);
        }
        System.out.println("ecrans du pupitre : " + (EprCore.Trip.values().length + 6) + " etats peints, rien hors de"
                + " l'image");
    }
}
