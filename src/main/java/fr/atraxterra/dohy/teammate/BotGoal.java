package fr.atraxterra.dohy.teammate;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Un but precis pour son ordre : « coupe 32 buches », « mine 20 fer », « recolte une pile de ble »,
 * « peche pendant 10 minutes », « reste ici 2 minutes ». Il compte ce qui entre dans son sac depuis
 * l'ordre (ce qu'il range au coffre en chemin reste compte), et s'arrete au nombre dit ou a l'heure
 * dite : il le dit, revient suivre son proprietaire, et passe a la suite s'il y en a une (« coupe 32
 * buches et range-les dans le coffre »).
 */
final class BotGoal {

    /** « Pendant 10 minutes », « 30 secondes », « 2 h » : la duree, avec son unite. */
    private static final Pattern DURATION = Pattern.compile("(?:^| )(?:(?:pendant|durant|pour|encore) )?(\\d{1,4}"
            + "|un|une|deux|trois|quatre|cinq|six|dix|quinze|vingt|trente|quarante|soixante) ?(secondes?|sec|s"
            + "|minutes?|min|mn|heures?|h)(?= |$)");
    private static final Pattern HALF_HOUR = Pattern.compile("(?:^| )(?:(?:pendant|durant|pour) )?une demi ?heure"
            + "(?= |$)");
    private static final Pattern QUARTER = Pattern.compile("(?:^| )(?:(?:pendant|durant|pour) )?un quart d'? ?heure"
            + "(?= |$)");
    private static final Map<String, Integer> NUMBERS = Map.ofEntries(Map.entry("un", 1), Map.entry("une", 1),
            Map.entry("deux", 2), Map.entry("trois", 3), Map.entry("quatre", 4), Map.entry("cinq", 5),
            Map.entry("six", 6), Map.entry("dix", 10), Map.entry("quinze", 15), Map.entry("vingt", 20),
            Map.entry("trente", 30), Map.entry("quarante", 40), Map.entry("soixante", 60));
    /** Les mots de l'ordre, qui ne disent pas quoi compter. */
    private static final Set<String> ORDER_WORDS = Set.of("coupe", "coupes", "couper", "abats", "abat", "abattre",
            "bucheron", "mine", "mines", "miner", "creuse", "creuser", "galerie", "recolte", "recoltes", "recolter",
            "moissonne", "ramasse", "champ", "champs", "culture", "cultures", "peche", "peches", "pecher", "attrape",
            "reste", "rester", "attends", "attendre", "stop", "afk", "bouge", "pas", "tape", "frappe", "attaque",
            "garde", "garder", "protege", "surveille", "coin", "zone", "maison", "base", "ici", "la", "jusqu",
            "avoir", "obtenir", "que", "tu", "aies", "ais", "es", "minerai", "minerais", "bloc", "blocs", "va",
            "vas", "fois", "tout", "tous", "seulement", "juste", "environ", "max", "maximum", "minimum", "min");

    /** Les mots de ce qu'il compte (vide : tout ce qu'il gagne). */
    private final List<String> words;
    /** Le nombre a atteindre (0 : pas de nombre). */
    private final int count;
    /** L'heure du jeu ou il s'arrete (0 : pas de duree). */
    private final long until;
    /** Le but tel qu'on le lui a dit : « 32 buches », « 10 minutes ». */
    private final String said;
    private final Map<Item, Integer> last = new HashMap<>();
    private final Map<Item, Integer> gained = new LinkedHashMap<>();
    private final Map<Item, Boolean> counted = new HashMap<>();
    private boolean started;
    /** La derniere fois qu'il a gagne quelque chose (l'heure du jeu). */
    private long lastGain;

    private BotGoal(List<String> words, int count, long until, String said) {
        this.words = words;
        this.count = count;
        this.until = until;
        this.said = said;
    }

    /**
     * Le but dit dans ces mots (minuscules, sans accents), pour cet ordre ; null : pas de but (« coupe du
     * bois », « mine »). {@code now} : l'heure du jeu.
     */
    static BotGoal parse(String text, BotOrder order, AfkAction afk, long now) {
        String plain = " " + BotTalk.clean(text).replace('\'', ' ').replaceAll("\\s+", " ").trim() + " ";
        long ticks = 0L;
        String time = "";
        Matcher half = HALF_HOUR.matcher(plain);
        Matcher quarter = QUARTER.matcher(plain);
        Matcher duration = DURATION.matcher(plain);
        if (half.find()) {
            ticks = 30L * 1200L;
            time = "une demi-heure";
            plain = plain.substring(0, half.start()) + " " + plain.substring(half.end());
        } else if (quarter.find()) {
            ticks = 15L * 1200L;
            time = "un quart d'heure";
            plain = plain.substring(0, quarter.start()) + " " + plain.substring(quarter.end());
        } else if (duration.find()) {
            String number = duration.group(1);
            int amount = NUMBERS.containsKey(number) ? NUMBERS.get(number) : Integer.parseInt(number);
            String unit = duration.group(2);
            long each = unit.startsWith("h") ? 72_000L : unit.startsWith("m") ? 1200L : 20L;
            ticks = Math.min(amount * each, 6L * 72_000L);
            time = amount + " " + (unit.startsWith("h") ? amount > 1 ? "heures" : "heure" : unit.startsWith("m")
                    ? amount > 1 ? "minutes" : "minute" : amount > 1 ? "secondes" : "seconde");
            plain = plain.substring(0, duration.start()) + " " + plain.substring(duration.end());
        }
        BotWords.Wish wish = BotWords.parse(plain);
        List<String> named = new ArrayList<>(wish.words());
        named.removeAll(ORDER_WORDS);
        int count = wish.all() || !wish.precise() ? 0 : wish.amount(64);
        boolean works = order == BotOrder.LUMBER || order == BotOrder.MINE || order == BotOrder.HARVEST
                || order == BotOrder.POST && afk == AfkAction.FISH;
        if (!works) {
            // rester, garder, taper : seulement une duree
            count = 0;
        }
        if (count <= 0 && ticks <= 0L) {
            return null;
        }
        String thing = String.join(" ", named);
        if (count > 0 && named.stream().anyMatch(word -> BotWords.singular(word).equals("arbre"))) {
            // « coupe 5 arbres » : un arbre, cinq buches a peu pres
            named = List.of("buche");
            count *= 5;
            thing = "buches";
        } else if (count > 0 && named.isEmpty() && order == BotOrder.LUMBER) {
            named = List.of("buche");
            thing = "buches";
        } else if (count > 0 && named.isEmpty() && order == BotOrder.POST) {
            named = List.of("poisson");
            thing = "poissons";
        }
        String said = count > 0 ? count + (thing.isEmpty() ? " objets" : " " + thing) : "";
        if (ticks > 0L) {
            said = said.isEmpty() ? time : said + ", " + time + " au plus";
        }
        return new BotGoal(count > 0 ? named : List.of(), count, ticks > 0L ? now + ticks : 0L, said);
    }

    /** Ce qu'il en dit en partant. */
    String announce() {
        return count > 0 ? "Je m'arrete a " + said + ", et je reviens." : "Pendant " + said + ", puis je reviens.";
    }

    /** Ou il en est (« 12 sur 32 buches »), pour « tu fais quoi ? ». */
    String progress(long now) {
        String text = count > 0 ? total() + " sur " + said : said;
        if (until > 0L) {
            long left = Math.max(0L, until - now) / 20L;
            text += " (encore " + (left >= 120L ? left / 60L + " min" : left + " s") + ")";
        }
        return text;
    }

    private int total() {
        int total = 0;
        for (int amount : gained.values()) {
            total += amount;
        }
        return total;
    }

    /** Ce qu'il a gagne depuis l'ordre, par objet. */
    Map<Item, Integer> gained() {
        return gained;
    }

    boolean timed() {
        return until > 0L;
    }

    /** Un nombre a atteindre (pas seulement une duree). */
    boolean hasCount() {
        return count > 0;
    }

    /** Le nombre est atteint (ou, sans nombre, la duree faite). */
    boolean reached() {
        return count > 0 ? total() >= count : true;
    }

    /** Un nombre a atteindre, et rien de gagne depuis une minute et demie : il n'y a plus rien a faire ici. */
    boolean stalled(long now) {
        return count > 0 && started && now - lastGain > 1800L;
    }

    String said() {
        return said;
    }

    /** Il compte ce qui est entre dans son sac depuis la derniere fois ; vrai quand le but est atteint. */
    boolean tick(BotPlayer bot, long now) {
        Map<Item, Integer> current = new HashMap<>();
        for (int slot = 0; slot < BotGear.BAG; slot++) {
            ItemStack stack = bot.getInventory().getItem(slot);
            if (!stack.isEmpty() && (count > 0 ? counts(stack.getItem()) : !stack.isDamageableItem())) {
                current.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        if (started) {
            for (Map.Entry<Item, Integer> entry : current.entrySet()) {
                int more = entry.getValue() - last.getOrDefault(entry.getKey(), 0);
                if (more > 0) {
                    gained.merge(entry.getKey(), more, Integer::sum);
                    lastGain = now;
                }
            }
        } else {
            lastGain = now;
        }
        started = true;
        last.clear();
        last.putAll(current);
        return count > 0 && total() >= count || until > 0L && now >= until;
    }

    private boolean counts(Item item) {
        return counted.computeIfAbsent(item, key -> words.isEmpty() ? !new ItemStack(key).isDamageableItem()
                : BotWords.counts(words, key));
    }

    /** Ce qu'il a gagne, en une phrase (vide : rien). */
    MutableComponent recap() {
        return gained.isEmpty() ? Component.empty() : BotStock.labels(gained);
    }
}
