package fr.atraxterra.dohy.client.helios.module;

import net.minecraft.util.Util;

import java.util.Arrays;

/**
 * Les clics de la derniere seconde, bouton gauche et droit ({@code ClientCpsListener} du jar) : un
 * anneau de 64 horodatages par bouton.
 */
public final class ClickCounter {

    private static final long[][] CLICKS = new long[2][64];
    private static final int[] HEADS = new int[2];

    private ClickCounter() {
    }

    /** Un clic du bouton 0 (gauche) ou 1 (droit). */
    public static void click(int button) {
        if (button < 0 || button > 1) {
            return;
        }
        CLICKS[button][HEADS[button]] = Util.getMillis();
        HEADS[button] = (HEADS[button] + 1) % CLICKS[button].length;
    }

    public static int count(int button) {
        long now = Util.getMillis();
        int count = 0;
        for (long time : CLICKS[button]) {
            if (time != 0L && now - time < 1000L) {
                count++;
            }
        }
        return count;
    }

    public static void reset() {
        for (long[] clicks : CLICKS) {
            Arrays.fill(clicks, 0L);
        }
    }
}
