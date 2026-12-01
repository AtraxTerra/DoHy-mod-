package fr.atraxterra.dohy.palamod.loyalty;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.util.MoneyFormat;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Les recompenses de la fidelite, dans {@code data/dohy/loyalty.json} : les sept jours du
 * calendrier ({@code DailyRewardConfig} : duree du cycle, delai pour reclamer, un gain par jour) et
 * les gains du Gashapon ({@code LoyaltyConfig} : un poids, une rarete). Dans PalaLoyalty, ce sont des
 * commandes dans la configuration du serveur ; ici, de l'argent et des objets. Lu au demarrage du
 * monde : l'equilibrage se change sans recompiler ({@code docs/BALANCE.md}).
 */
public final class LoyaltyConfig {

    private static final Identifier LOCATION = Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "loyalty.json");

    /** Un objet donne. */
    public record Entry(Identifier id, int count) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("id").forGetter(Entry::id),
                Codec.intRange(1, 4096).optionalFieldOf("count", 1).forGetter(Entry::count)
        ).apply(instance, Entry::new));
    }

    /** Un jour du calendrier : son icone, l'argent et les objets donnes. */
    public record Day(int day, Identifier icon, long money, List<Entry> items) {
        static final Codec<Day> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(1, 31).fieldOf("day").forGetter(Day::day),
                Identifier.CODEC.optionalFieldOf("icon", Identifier.withDefaultNamespace("chest")).forGetter(Day::icon),
                Codec.LONG.optionalFieldOf("money", 0L).forGetter(Day::money),
                Entry.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(Day::items)
        ).apply(instance, Day::new));
    }

    /** Un gain du Gashapon : sa rarete, son poids dans le tirage, ce qu'il donne. */
    public record Prize(LoyaltyRarity rarity, int weight, Identifier icon, long money, List<Entry> items) {
        static final Codec<Prize> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                LoyaltyRarity.CODEC.fieldOf("rarity").forGetter(Prize::rarity),
                Codec.intRange(1, 1_000_000).fieldOf("weight").forGetter(Prize::weight),
                Identifier.CODEC.optionalFieldOf("icon", Identifier.withDefaultNamespace("chest")).forGetter(Prize::icon),
                Codec.LONG.optionalFieldOf("money", 0L).forGetter(Prize::money),
                Entry.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(Prize::items)
        ).apply(instance, Prize::new));
    }

    /**
     * Le calendrier.
     *
     * @param cycleDays les jours d'un cycle (sept : « Connecte-toi 7 jours » ; l'ecran en tient sept au plus)
     * @param claimDays les jours pour tout reclamer apres le debut du cycle ({@code completionDelayDays})
     */
    public record Calendar(int cycleDays, int claimDays, List<Day> days) {
        static final Calendar FALLBACK = new Calendar(7, 14, List.of());
        static final Codec<Calendar> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(1, 7).optionalFieldOf("cycle_days", 7).forGetter(Calendar::cycleDays),
                Codec.intRange(1, 60).optionalFieldOf("claim_days", 14).forGetter(Calendar::claimDays),
                Day.CODEC.listOf().optionalFieldOf("days", List.of()).forGetter(Calendar::days)
        ).apply(instance, Calendar::new));

        /** Le gain d'un jour (1 a {@code cycleDays}), ou {@code null}. */
        public Day day(int day) {
            for (Day each : days) {
                if (each.day() == day) {
                    return each;
                }
            }
            return null;
        }
    }

    private record Config(Calendar calendar, List<Prize> gashapon) {
        static final Config FALLBACK = new Config(Calendar.FALLBACK, List.of());
        static final Codec<Config> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Calendar.CODEC.optionalFieldOf("calendar", Calendar.FALLBACK).forGetter(Config::calendar),
                Prize.CODEC.listOf().optionalFieldOf("gashapon", List.of()).forGetter(Config::gashapon)
        ).apply(instance, Config::new));
    }

    private static volatile Config config = Config.FALLBACK;

    private LoyaltyConfig() {
    }

    public static Calendar calendar() {
        return config.calendar();
    }

    public static List<Prize> prizes() {
        return config.gashapon();
    }

    /** Un gain tire au poids ({@code LoyaltyReward.pickRandom}), ou {@code null} sans gain configure. */
    public static Prize pick(RandomSource random) {
        List<Prize> prizes = config.gashapon();
        int total = 0;
        for (Prize prize : prizes) {
            total += prize.weight();
        }
        if (total <= 0) {
            return null;
        }
        int roll = random.nextInt(total);
        for (Prize prize : prizes) {
            roll -= prize.weight();
            if (roll < 0) {
                return prize;
            }
        }
        return prizes.get(prizes.size() - 1);
    }

    /** La chance d'un gain, de 0 a 1. */
    public static double chance(Prize prize) {
        int total = 0;
        for (Prize each : config.gashapon()) {
            total += each.weight();
        }
        return total <= 0 ? 0.0d : (double) prize.weight() / total;
    }

    // -- Objets et textes ----------------------------------------------------------------------

    /** Les piles donnees : chaque objet connu, coupe a la taille de pile du jeu. */
    public static List<ItemStack> stacks(List<Entry> entries) {
        List<ItemStack> stacks = new ArrayList<>();
        for (Entry entry : entries) {
            Optional<Item> item = BuiltInRegistries.ITEM.getOptional(entry.id());
            if (item.isEmpty() || item.get() == Items.AIR) {
                continue;
            }
            int left = entry.count();
            while (left > 0) {
                ItemStack stack = new ItemStack(item.get());
                int count = Math.min(left, stack.getMaxStackSize());
                stack.setCount(count);
                stacks.add(stack);
                left -= count;
            }
        }
        return stacks;
    }

    /** L'icone : l'objet nomme, ou un coffre. */
    public static ItemStack icon(Identifier id) {
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(id);
        return new ItemStack(item.isPresent() && item.get() != Items.AIR ? item.get() : Items.CHEST);
    }

    /** Les objets d'un gain pour l'ecran : une pile par objet, a son nombre (le client ecrit leurs noms). */
    public static List<ItemStack> shown(List<Entry> entries) {
        List<ItemStack> shown = new ArrayList<>();
        for (Entry entry : entries) {
            Optional<Item> item = BuiltInRegistries.ITEM.getOptional(entry.id());
            if (item.isPresent() && item.get() != Items.AIR) {
                shown.add(new ItemStack(item.get(), entry.count()));
            }
        }
        return shown;
    }

    /**
     * « 5 000 $, 16 Lingot de paladium » pour le chat : les noms des objets partent a traduire, le
     * client les ecrit dans la langue du joueur (un serveur dedie ne connait que l'anglais).
     */
    public static Component describe(long money, List<Entry> entries) {
        MutableComponent text = Component.empty();
        boolean first = true;
        if (money > 0) {
            text.append(MoneyFormat.exact(money) + " $");
            first = false;
        }
        for (Entry entry : entries) {
            Optional<Item> item = BuiltInRegistries.ITEM.getOptional(entry.id());
            if (item.isEmpty() || item.get() == Items.AIR) {
                continue;
            }
            if (!first) {
                text.append(", ");
            }
            first = false;
            if (entry.count() > 1) {
                text.append(entry.count() + " ");
            }
            text.append(new ItemStack(item.get()).getHoverName());
        }
        return text;
    }

    static boolean load(MinecraftServer server) {
        var resource = server.getResourceManager().getResource(LOCATION);
        if (resource.isEmpty()) {
            DoHy.LOGGER.error("Fidelite introuvable : data/{}/{}", LOCATION.getNamespace(), LOCATION.getPath());
            return false;
        }
        try (BufferedReader reader = resource.get().openAsReader()) {
            var result = Config.CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(reader));
            if (result.isError()) {
                DoHy.LOGGER.error("Fidelite illisible : {}", result.error().map(Object::toString).orElse("erreur inconnue"));
                return false;
            }
            Config read = result.getOrThrow();
            for (Day day : read.calendar().days()) {
                warnUnknown("jour " + day.day(), day.items());
            }
            for (Prize prize : read.gashapon()) {
                warnUnknown("Gashapon", prize.items());
            }
            config = read;
            DoHy.LOGGER.info("Fidelite : {} jours, {} gains au Gashapon", read.calendar().days().size(),
                    read.gashapon().size());
            return true;
        } catch (Exception error) {
            DoHy.LOGGER.error("Echec du chargement de la fidelite", error);
            return false;
        }
    }

    private static void warnUnknown(String where, List<Entry> entries) {
        for (Entry entry : entries) {
            if (BuiltInRegistries.ITEM.getOptional(entry.id()).isEmpty()) {
                DoHy.LOGGER.warn("Fidelite, {} : objet inconnu {} ecarte (mod absent ?)", where, entry.id());
            }
        }
    }
}
