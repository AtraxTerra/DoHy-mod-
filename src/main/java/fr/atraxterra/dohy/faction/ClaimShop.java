package fr.atraxterra.dohy.faction;

import fr.atraxterra.dohy.util.MoneyFormat;
import fr.atraxterra.dohy.util.Plural;
import net.minecraft.server.level.ServerPlayer;

/**
 * Les claims achetes (demande du 2026-12-12) : en plus de ceux de l'arbre, des pays et de la
 * notation, la faction en achete avec sa banque, sans plafond. Le premier coute 10 000 $, et
 * chaque claim achete rend le suivant plus cher de 2 000 $ : le 11e coute 30 000 $, le 51e
 * 110 000 $ ; cent claims coutent 10,9 M$ en tout. Le compte reste dans les statistiques de la
 * faction ({@link #BOUGHT}) et part avec elle si elle est dissoute.
 */
public final class ClaimShop {

    /** Le compteur des claims achetes, dans les statistiques de la faction. */
    public static final String BOUGHT = "claims:achetes";
    public static final long FIRST_PRICE = 10_000L;
    public static final long STEP = 2_000L;
    /** Au plus d'un coup, pour que la fenetre de confirmation dise un prix lisible. */
    public static final int MAX_AT_ONCE = 100;

    private ClaimShop() {
    }

    public static long bought(FactionData data) {
        return data.stat(BOUGHT);
    }

    /** Le prix des {@code count} prochains claims : le n-ieme achete (n depuis 0) coute 10 000 + 2 000 n. */
    public static long price(FactionData data, int count) {
        long first = bought(data);
        long sum = 0L;
        for (long n = first; n < first + count; n++) {
            sum += FIRST_PRICE + STEP * n;
        }
        return sum;
    }

    /** Achete {@code count} claims avec la banque de faction ; la raison du refus, ou {@code null}. */
    public static String buy(ServerPlayer player, int count) {
        FactionData data = FactionApi.data(player);
        if (!data.exists()) {
            return "Fonde d'abord ta nation";
        }
        if (count < 1 || count > MAX_AT_ONCE) {
            return "Entre 1 et " + MAX_AT_ONCE + " claims d'un coup";
        }
        long price = price(data, count);
        if (data.bank() < price) {
            return "Il faut " + MoneyFormat.exact(price) + " $ a la banque de faction (" + MoneyFormat.exact(
                    data.bank()) + " $)";
        }
        // payFromBank refuse aussi pendant un assaut, et le dit
        if (!FactionApi.payFromBank(player, price, "Achat de " + Plural.of(count, "claim"))) {
            return "La banque n'a pas pu payer";
        }
        data.addStat(BOUGHT, count);
        return null;
    }
}
