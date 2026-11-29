package fr.atraxterra.dohy.faction.market;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.economy.market.MarketDecay;
import fr.atraxterra.dohy.economy.price.PriceEntry;
import fr.atraxterra.dohy.economy.price.Prices;
import fr.atraxterra.dohy.faction.FactionApi;
import fr.atraxterra.dohy.faction.Factions;
import fr.atraxterra.dohy.faction.NationRank;
import fr.atraxterra.dohy.faction.event.EventRun;
import fr.atraxterra.dohy.ui.view.PriceChart;
import fr.atraxterra.dohy.util.MoneyFormat;
import fr.atraxterra.dohy.util.Plural;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Le marche international : un stock mondial par ressource, et un cours qui le suit.
 *
 * <h2>Le cours</h2>
 *
 * <p>Chaque ressource a un stock de reference (quatre fois la demi-saturation
 * de sa fiche de prix). Le cours vaut {@code (reference / stock) ^ 0,6} : 1 au
 * stock de reference, plus haut quand le monde en manque, plus bas quand il en
 * regorge. Vendre gonfle le stock et fait baisser le cours ; acheter fait
 * l'inverse. Chaque echange est paye a l'integrale du cours sur la quantite :
 * vendre mille lingots d'un coup ou en dix fois rapporte la meme somme.
 *
 * <h2>Les gros stocks des nations</h2>
 *
 * <p>Toutes les dix minutes de jeu, une des douze nations rivales achete ou
 * vend un gros lot d'une ressource (15 a 40 % de son stock de reference) : le
 * cours bouge d'un coup, et l'annonce passe dans le chat. Entre deux, le stock
 * revient vers sa reference au rythme de l'oubli du marche du joueur (10 % de
 * l'ecart par vingt minutes de jeu).
 *
 * <h2>Les courbes</h2>
 *
 * <p>Apres chaque lot des nations (toutes les dix minutes de jeu), le cours de
 * chaque ressource est releve, avec la quantite echangee depuis le releve
 * precedent (joueurs et nations) : les {@link #HISTORY} derniers releves font la
 * courbe de chaque carte du marche, et leur moyenne l'indice international.
 *
 * <h2>Pas de boucle d'argent</h2>
 *
 * <ul>
 *   <li>La vente est <b>plafonnee</b> : le cours ne descend pas sous 0,4, et a
 *       ce stock le marche est sature — il n'achete plus rien.</li>
 *   <li>Le cours ne monte pas au-dela de 2 : on vend au plus a deux fois le
 *       prix de base, taxe deduite, quand la boutique vend a quatre fois.</li>
 *   <li>On achete a 2,8 fois le cours, jamais sous 2,6 fois le prix de base :
 *       plus cher que toute revente (au marche comme a la boutique, jour de
 *       demande compris), moins cher que la boutique tant que le stock est la.</li>
 * </ul>
 *
 * <h2>Les caisses d'armes (2026-11-29)</h2>
 *
 * <p>Les caisses d'armes des entreprises ({@link #CRATE}) sont cotees comme le
 * reste, hors boutique : prix de base 500 $ (le gros), stock de reference de
 * 400 caisses, et les nations en achetent et en vendent par lots. Le marche
 * ne fait que les acheter : elles se vendent depuis l'inventaire puis depuis
 * les stocks des entreprises, et rapportent de l'argent sale — propre si la
 * nation a rendu les armes legales dans ses lois.
 */
@EventBusSubscriber
public final class WorldMarket {

    /** Les ressources cotees ; celles qui n'ont pas de fiche de prix sont ignorees. */
    private static final String[] GOODS = {
            "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:copper_ingot", "minecraft:coal",
            "minecraft:diamond", "minecraft:emerald", "minecraft:redstone", "minecraft:lapis_lazuli",
            "minecraft:quartz", "minecraft:obsidian", "minecraft:oak_log", "minecraft:wheat", "minecraft:potato",
            "minecraft:carrot", "minecraft:sugar_cane", "minecraft:leather", "minecraft:bone", "minecraft:string",
            "minecraft:gunpowder", "minecraft:slime_ball", "minecraft:ender_pearl", "minecraft:blaze_rod",
            "palamod:amethyst_ingot", "palamod:titane_ingot", "palamod:paladium_ingot"};

    /** La caisse d'armes scellee des entreprises : cotee hors boutique, le marche ne fait que l'acheter. */
    public static final Identifier CRATE = Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "sealed_crate");
    /** Le stock de reference des caisses : a 500 $ piece, 200 000 $ de caisses. */
    private static final double CRATE_REFERENCE = 400.0d;

    private static final double K = 0.6d;
    public static final double MIN_FACTOR = 0.4d;
    public static final double MAX_FACTOR = 2.0d;
    /** Le stock ou le cours touche son plancher : le marche est sature. */
    private static final double MAX_STOCK = Math.pow(MIN_FACTOR, -1.0d / K);
    /** Le stock ou le cours touche son plafond : la penurie, plus rien a acheter. */
    private static final double MIN_STOCK = Math.pow(MAX_FACTOR, -1.0d / K);
    private static final double REFERENCE_PER_S0 = 4.0d;
    private static final double BUY_MARKUP = 2.8d;
    private static final double BUY_FLOOR = 2.6d;
    /** Un gros lot d'une nation toutes les dix minutes de jeu. */
    private static final int MOVE_MINUTES = 10;
    private static final int NEWS_KEPT = 6;
    /** Les releves gardes : huit heures de jeu, un toutes les dix minutes. */
    public static final int HISTORY = 48;
    public static final String VOLUME = "note:trade";

    private static int ticks;
    private static final Random RANDOM = new Random();

    private WorldMarket() {
    }

    // -- L'etat, sur le monde principal ---------------------------------------------------

    public record Stock(Identifier id, double amount) {
        static final Codec<Stock> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("id").forGetter(Stock::id),
                Codec.DOUBLE.fieldOf("amount").forGetter(Stock::amount)
        ).apply(instance, Stock::new));
    }

    /**
     * Les releves d'une ressource, du plus ancien au plus recent.
     *
     * @param course le cours a chaque releve, en pour mille (1000 au stock de reference)
     * @param volume la quantite echangee entre le releve precedent et celui-ci
     */
    public record Series(Identifier id, List<Integer> course, List<Integer> volume) {
        static final Codec<Series> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("id").forGetter(Series::id),
                Codec.INT.listOf().fieldOf("course").forGetter(Series::course),
                Codec.INT.listOf().optionalFieldOf("volume", List.of()).forGetter(Series::volume)
        ).apply(instance, Series::new));
    }

    /**
     * Les stocks qui s'ecartent de leur reference, les dernieres depeches, les minutes
     * depuis le dernier lot, les releves des courbes, et ce qui s'est echange depuis le
     * dernier releve.
     */
    public record State(List<Stock> stocks, List<String> news, int minutes, List<Series> history,
                        List<Stock> traded) {
        public static final State EMPTY = new State(List.of(), List.of(), 0, List.of(), List.of());
        public static final MapCodec<State> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Stock.CODEC.listOf().optionalFieldOf("stocks", List.of()).forGetter(State::stocks),
                Codec.STRING.listOf().optionalFieldOf("news", List.of()).forGetter(State::news),
                Codec.INT.optionalFieldOf("minutes", 0).forGetter(State::minutes),
                Series.CODEC.listOf().optionalFieldOf("history", List.of()).forGetter(State::history),
                Stock.CODEC.listOf().optionalFieldOf("traded", List.of()).forGetter(State::traded)
        ).apply(instance, State::new));

        public boolean exists() {
            return !stocks.isEmpty() || !news.isEmpty() || !history.isEmpty() || !traded.isEmpty();
        }
    }

    private static State state(MinecraftServer server) {
        return server.overworld().getData(Factions.WORLD_MARKET.get());
    }

    private static void save(MinecraftServer server, Map<Identifier, Double> stocks, List<String> news, int minutes) {
        State current = state(server);
        store(server, stocks, news, minutes, current.history(), current.traded());
    }

    private static void store(MinecraftServer server, Map<Identifier, Double> stocks, List<String> news, int minutes,
                              List<Series> history, List<Stock> traded) {
        List<Stock> list = new ArrayList<>();
        for (Map.Entry<Identifier, Double> entry : stocks.entrySet()) {
            double reference = reference(entry.getKey());
            if (reference > 0 && Math.abs(entry.getValue() - reference) > reference * 0.002d) {
                list.add(new Stock(entry.getKey(), entry.getValue()));
            }
        }
        ServerLevel level = server.overworld();
        level.setData(Factions.WORLD_MARKET.get(), new State(List.copyOf(list), List.copyOf(news), minutes,
                List.copyOf(history), List.copyOf(traded)));
    }

    /** Compte une quantite echangee depuis le dernier releve. */
    private static void tally(MinecraftServer server, Identifier id, double amount) {
        if (amount <= 0.0d) {
            return;
        }
        State state = state(server);
        List<Stock> traded = new ArrayList<>(state.traded().size() + 1);
        boolean found = false;
        for (Stock stock : state.traded()) {
            if (stock.id().equals(id)) {
                traded.add(new Stock(id, stock.amount() + amount));
                found = true;
            } else {
                traded.add(stock);
            }
        }
        if (!found) {
            traded.add(new Stock(id, amount));
        }
        server.overworld().setData(Factions.WORLD_MARKET.get(), new State(state.stocks(), state.news(),
                state.minutes(), state.history(), List.copyOf(traded)));
    }

    private static double tradedSince(State state, Identifier id) {
        for (Stock stock : state.traded()) {
            if (stock.id().equals(id)) {
                return stock.amount();
            }
        }
        return 0.0d;
    }

    /** Le releve : le cours de chaque ressource et ce qui s'en est echange, au bout de sa courbe. */
    static void sample(MinecraftServer server) {
        State state = state(server);
        Map<Identifier, Series> previous = new HashMap<>();
        for (Series series : state.history()) {
            previous.put(series.id(), series);
        }
        List<Series> history = new ArrayList<>();
        for (Identifier id : goods()) {
            Series old = previous.get(id);
            List<Integer> course = new ArrayList<>(old == null ? List.of() : old.course());
            List<Integer> volume = new ArrayList<>(old == null ? List.of() : old.volume());
            // les volumes s'alignent sur les cours, meme apres une sauvegarde d'avant les volumes
            while (volume.size() < course.size()) {
                volume.add(0, 0);
            }
            course.add((int) Math.round(factor(server, id) * 1000.0d));
            volume.add((int) Math.min(Integer.MAX_VALUE, Math.round(tradedSince(state, id))));
            while (course.size() > HISTORY) {
                course.remove(0);
                volume.remove(0);
            }
            history.add(new Series(id, List.copyOf(course), List.copyOf(volume)));
        }
        server.overworld().setData(Factions.WORLD_MARKET.get(), new State(state.stocks(), state.news(),
                state.minutes(), List.copyOf(history), List.of()));
    }

    /**
     * La courbe d'une ressource : ses releves, puis le cours de maintenant, en pour
     * mille. Le volume du dernier point est celui echange depuis le dernier releve.
     */
    public static PriceChart chart(MinecraftServer server, Identifier id) {
        State state = state(server);
        List<Long> values = new ArrayList<>();
        List<Long> volumes = new ArrayList<>();
        for (Series series : state.history()) {
            if (series.id().equals(id)) {
                int pad = series.course().size() - series.volume().size();
                for (int index = 0; index < series.course().size(); index++) {
                    values.add((long) series.course().get(index));
                    volumes.add(index < pad ? 0L : (long) series.volume().get(index - pad));
                }
            }
        }
        values.add(Math.round(factor(server, id) * 1000.0d));
        volumes.add(Math.round(tradedSince(state, id)));
        return new PriceChart(values, volumes, 1000L, MOVE_MINUTES, PriceChart.PERMILLE);
    }

    /**
     * L'indice international : la moyenne des cours de toutes les ressources cotees
     * a chaque releve, et la somme de leurs volumes en dollars au prix de base.
     */
    public static PriceChart index(MinecraftServer server) {
        List<Identifier> goods = goods();
        int length = 0;
        List<PriceChart> charts = new ArrayList<>();
        for (Identifier id : goods) {
            PriceChart chart = chart(server, id);
            charts.add(chart);
            length = Math.max(length, chart.size());
        }
        List<Long> values = new ArrayList<>();
        List<Long> volumes = new ArrayList<>();
        for (int back = length - 1; back >= 0; back--) {
            long sum = 0L;
            long money = 0L;
            int count = 0;
            for (int good = 0; good < charts.size(); good++) {
                PriceChart chart = charts.get(good);
                int index = chart.size() - 1 - back;
                if (index < 0) {
                    continue;
                }
                sum += chart.values().get(index);
                count++;
                money += chart.volumes().get(index) * base(goods.get(good));
            }
            if (count > 0) {
                values.add(Math.round(sum / (double) count));
                volumes.add(money);
            }
        }
        if (values.isEmpty()) {
            values.add(1000L);
            volumes.add(0L);
        }
        return new PriceChart(values, volumes, 1000L, MOVE_MINUTES, PriceChart.PERMILLE | PriceChart.VOLUME_DOLLARS);
    }

    private static Map<Identifier, Double> stocks(MinecraftServer server) {
        Map<Identifier, Double> map = new HashMap<>();
        for (Stock stock : state(server).stocks()) {
            map.put(stock.id(), stock.amount());
        }
        return map;
    }

    // -- Lire le marche ---------------------------------------------------------------------

    /** Les ressources cotees dans cette partie, les caisses d'armes au bout. */
    public static List<Identifier> goods() {
        List<Identifier> out = new ArrayList<>();
        for (String name : GOODS) {
            Identifier id = Identifier.parse(name);
            if (entry(id) != null && BuiltInRegistries.ITEM.getOptional(id).isPresent()) {
                out.add(id);
            }
        }
        if (BuiltInRegistries.ITEM.getOptional(CRATE).isPresent()) {
            out.add(CRATE);
        }
        return out;
    }

    private static PriceEntry entry(Identifier id) {
        return Prices.book().entry(id).filter(PriceEntry::sellable).orElse(null);
    }

    /** Vrai pour la caisse d'armes. */
    public static boolean crate(Identifier id) {
        return CRATE.equals(id);
    }

    public static boolean traded(Identifier id) {
        if (crate(id)) {
            return BuiltInRegistries.ITEM.getOptional(CRATE).isPresent();
        }
        for (String name : GOODS) {
            if (name.equals(id.toString())) {
                return entry(id) != null;
            }
        }
        return false;
    }

    /** Le prix de base d'une ressource cotee : celui de sa fiche, ou le prix de gros d'une caisse. */
    public static long base(Identifier id) {
        if (crate(id)) {
            return fr.atraxterra.dohy.faction.enterprise.Enterprises.CRATE_WHOLESALE;
        }
        PriceEntry entry = entry(id);
        return entry == null ? 0L : entry.basePrice();
    }

    /** Le stock de reference : celui ou le cours vaut 1. */
    public static double reference(Identifier id) {
        if (crate(id)) {
            return CRATE_REFERENCE;
        }
        PriceEntry entry = entry(id);
        return entry == null ? 0.0d : Math.max(1, entry.halfSaturation()) * REFERENCE_PER_S0;
    }

    public static double stock(MinecraftServer server, Identifier id) {
        for (Stock stock : state(server).stocks()) {
            if (stock.id().equals(id)) {
                return stock.amount();
            }
        }
        return reference(id);
    }

    /** Le cours : 1 au stock de reference, entre 0,4 (sature) et 2 (penurie). */
    public static double factor(MinecraftServer server, Identifier id) {
        return factorAt(stock(server, id), reference(id));
    }

    private static double factorAt(double stock, double reference) {
        return Math.max(MIN_FACTOR, Math.min(MAX_FACTOR, Math.pow(reference / Math.max(1.0d, stock), K)));
    }

    public static double maxStock(Identifier id) {
        return reference(id) * MAX_STOCK;
    }

    public static double minStock(Identifier id) {
        return reference(id) * MIN_STOCK;
    }

    /** Ce que touche le joueur pour une unite vendue maintenant, taxe deduite. */
    public static long sellUnit(ServerPlayer player, Identifier id) {
        long base = base(id);
        return base <= 0L ? 0L : Math.max(1L, Math.round(base * factor(player.level().getServer(), id)
                * (1.0d - NationRank.fee(player))));
    }

    /** Ce que paie le joueur pour une unite achetee maintenant ; 0 pour une caisse, qui ne s'achete pas. */
    public static long buyUnit(MinecraftServer server, Identifier id) {
        long base = crate(id) ? 0L : base(id);
        return base <= 0L ? 0L : Math.max(1L, Math.round(base * Math.max(BUY_FLOOR, BUY_MARKUP * factor(server, id))));
    }

    /** La quantite que le marche peut encore absorber avant d'etre sature. */
    public static int room(MinecraftServer server, Identifier id) {
        return (int) Math.max(0.0d, Math.floor(maxStock(id) - stock(server, id)));
    }

    /** La quantite qu'on peut encore acheter avant la penurie ; aucune caisse. */
    public static int available(MinecraftServer server, Identifier id) {
        if (crate(id)) {
            return 0;
        }
        return (int) Math.max(0.0d, Math.floor(stock(server, id) - minStock(id)));
    }

    /** Le prix de base fois l'integrale du cours entre deux stocks. */
    private static double integral(double base, double reference, double from, double to) {
        return base * Math.pow(reference, K) * (Math.pow(to, 1.0d - K) - Math.pow(from, 1.0d - K)) / (1.0d - K);
    }

    /** Ce que rapporterait la vente de cette quantite, taxe deduite ; 0 si le marche ne peut pas tout prendre. */
    public static long sellQuote(ServerPlayer player, Identifier id, int quantity) {
        long base = base(id);
        MinecraftServer server = player.level().getServer();
        if (base <= 0L || quantity <= 0 || quantity > room(server, id)) {
            return 0L;
        }
        double stock = stock(server, id);
        return Math.max(1L, Math.round(integral(base, reference(id), stock, stock + quantity)
                * (1.0d - NationRank.fee(player))));
    }

    /** Ce que couterait l'achat de cette quantite ; 0 si le stock n'y suffit pas. */
    public static long buyQuote(MinecraftServer server, Identifier id, int quantity) {
        PriceEntry entry = crate(id) ? null : entry(id);
        if (entry == null || quantity <= 0 || quantity > available(server, id)) {
            return 0L;
        }
        double stock = stock(server, id);
        double reference = reference(id);
        // sous ce stock le cours depasse le plancher d'achat : la partie haute se paie a l'integrale
        double knee = reference * Math.pow(BUY_FLOOR / BUY_MARKUP, -1.0d / K);
        double low = stock - quantity;
        double total = 0.0d;
        if (low < knee) {
            total += BUY_MARKUP * integral(entry.basePrice(), reference, low, Math.min(stock, knee));
        }
        if (stock > knee) {
            total += BUY_FLOOR * entry.basePrice() * (stock - Math.max(low, knee));
        }
        return Math.max(1L, Math.round(total));
    }

    // -- Echanger ---------------------------------------------------------------------------

    private static String precheck(ServerPlayer player, Identifier id) {
        if (!FactionApi.has(player)) {
            return "Le marche international est ouvert aux nations : fonde la tienne";
        }
        if (!traded(id)) {
            return "Cette ressource n'est pas cotee au marche international";
        }
        return null;
    }

    public static int count(ServerPlayer player, Item item) {
        int total = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (plain(stack, item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** Un objet ordinaire : ni renomme, ni enchante, ni abime. */
    private static boolean plain(ItemStack stack, Item item) {
        return stack.is(item) && stack.getComponentsPatch().isEmpty();
    }

    /**
     * Vend au plus {@code quantity} de cette ressource, prise dans l'inventaire :
     * ce que le joueur a, et ce que le marche peut encore absorber.
     *
     * @return un refus, ou {@code null} : la vente est faite et annoncee au joueur
     */
    public static String sell(ServerPlayer player, Identifier id, int quantity) {
        String refusal = precheck(player, id);
        if (refusal != null) {
            return refusal;
        }
        if (crate(id)) {
            return sellCrates(player, quantity);
        }
        MinecraftServer server = player.level().getServer();
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElseThrow();
        int have = count(player, item);
        if (have <= 0) {
            return "Tu n'en as pas dans ton inventaire";
        }
        int room = room(server, id);
        if (room <= 0) {
            return "Le marche est sature : plus personne n'en achete pour l'instant";
        }
        int sold = Math.min(Math.min(quantity, have), room);
        long payout = sellQuote(player, id, sold);
        int left = sold;
        for (int slot = 0; slot < player.getInventory().getContainerSize() && left > 0; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (plain(stack, item)) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        Map<Identifier, Double> stocks = stocks(server);
        stocks.put(id, stock(server, id) + sold);
        State state = state(server);
        save(server, stocks, state.news(), state.minutes());
        tally(server, id, sold);
        Economy.credit(player, payout);
        FactionApi.stat(player, VOLUME, payout);
        FactionApi.tell(player, "Vendu : " + MoneyFormat.exact(sold) + " x " + name(id) + " pour "
                + MoneyFormat.exact(payout) + " $ (taxe " + Math.round(NationRank.fee(player) * 100.0d)
                + " %). Cours : " + percent(factor(server, id)) + "."
                + (sold < Math.min(quantity, have) ? " Le marche est sature." : ""), ChatFormatting.GREEN);
        return null;
    }

    /** Achete cette quantite, au plus ce que le stock mondial permet et ce que le joueur peut payer. */
    public static String buy(ServerPlayer player, Identifier id, int quantity) {
        String refusal = precheck(player, id);
        if (refusal != null) {
            return refusal;
        }
        if (crate(id)) {
            return "Le marche international achete les caisses d'armes, il n'en vend pas";
        }
        MinecraftServer server = player.level().getServer();
        int available = available(server, id);
        if (available <= 0) {
            return "Penurie mondiale : plus rien a acheter pour l'instant";
        }
        int bought = Math.min(quantity, available);
        long cost = buyQuote(server, id, bought);
        if (!Economy.tryDebit(player, cost)) {
            return "Il te faut " + MoneyFormat.exact(cost) + " $ pour " + MoneyFormat.exact(bought) + " x " + name(id);
        }
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElseThrow();
        int left = bought;
        while (left > 0) {
            ItemStack stack = new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize()));
            left -= stack.getCount();
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
        Map<Identifier, Double> stocks = stocks(server);
        stocks.put(id, stock(server, id) - bought);
        State state = state(server);
        save(server, stocks, state.news(), state.minutes());
        tally(server, id, bought);
        FactionApi.stat(player, VOLUME, cost);
        FactionApi.tell(player, "Achete : " + MoneyFormat.exact(bought) + " x " + name(id) + " pour "
                + MoneyFormat.exact(cost) + " $. Cours : " + percent(factor(server, id)) + ".", ChatFormatting.GREEN);
        return null;
    }

    /** Les caisses que la nation peut vendre : celles que porte le joueur, et ses stocks. */
    public static long crates(ServerPlayer player) {
        return count(player, BuiltInRegistries.ITEM.getOptional(CRATE).orElseThrow())
                + fr.atraxterra.dohy.faction.enterprise.Enterprises.of(player).stock(
                        fr.atraxterra.dohy.faction.enterprise.Enterprises.CRATES);
    }

    /**
     * Vend au plus {@code quantity} caisses d'armes : celles que porte le joueur d'abord, puis les
     * stocks des entreprises, autant que le marche peut en absorber. L'argent est sale (il rejoint
     * celui de la nation, a blanchir) ; propre, sur le compte du joueur comme toute vente du marche,
     * si les armes sont legales dans les lois de la nation.
     */
    private static String sellCrates(ServerPlayer player, int quantity) {
        MinecraftServer server = player.level().getServer();
        Item item = BuiltInRegistries.ITEM.getOptional(CRATE).orElseThrow();
        int carried = count(player, item);
        long have = crates(player);
        if (have <= 0L) {
            return "Aucune caisse d'armes : ni sur toi, ni dans les stocks de tes entreprises";
        }
        int room = room(server, CRATE);
        if (room <= 0) {
            return "Le marche est sature : plus personne n'achete de caisses pour l'instant";
        }
        int sold = (int) Math.min(Math.min((long) quantity, have), room);
        long payout = sellQuote(player, CRATE, sold);
        int left = Math.min(sold, carried);
        for (int slot = 0; slot < player.getInventory().getContainerSize() && left > 0; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (plain(stack, item)) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        long fromStock = fr.atraxterra.dohy.faction.enterprise.Enterprises.takeCrates(player,
                sold - Math.min(sold, carried));
        int done = Math.min(sold, carried) + (int) fromStock;
        if (done < sold) {
            // les stocks ont bouge entre le compte et la prise : on ne paie que ce qui est parti
            payout = done <= 0 ? 0L : sellQuote(player, CRATE, done);
            sold = done;
        }
        if (sold <= 0) {
            return "Aucune caisse d'armes a vendre";
        }
        Map<Identifier, Double> stocks = stocks(server);
        stocks.put(CRATE, stock(server, CRATE) + sold);
        State state = state(server);
        save(server, stocks, state.news(), state.minutes());
        tally(server, CRATE, sold);
        FactionApi.stat(player, VOLUME, payout);
        boolean legal = fr.atraxterra.dohy.faction.enterprise.Enterprises.armsLegal(player);
        String what = MoneyFormat.exact(sold) + " " + Plural.word(sold, "caisse", "caisses") + " d'armes";
        if (legal) {
            Economy.credit(player, payout);
        } else {
            fr.atraxterra.dohy.faction.enterprise.Enterprises.earnDirty(player, payout,
                    "Marche international : " + what + " vendues, " + MoneyFormat.exact(payout) + " $ d'argent sale");
        }
        FactionApi.tell(player, "Vendu : " + what + " pour " + MoneyFormat.exact(payout) + " $ "
                + (legal ? "propres (armes legales)" : "d'argent sale") + " (taxe "
                + Math.round(NationRank.fee(player) * 100.0d) + " %). Cours : " + percent(factor(server, CRATE)) + "."
                + (sold < Math.min((long) quantity, have) ? " Le marche est sature." : ""), ChatFormatting.GREEN);
        return null;
    }

    public static String name(Identifier id) {
        return BuiltInRegistries.ITEM.getOptional(id).map(item -> new ItemStack(item).getHoverName().getString())
                .orElse(id.getPath());
    }

    /** « +18 % », « -32 % » : l'ecart du cours a la reference. */
    public static String percent(double factor) {
        long value = Math.round((factor - 1.0d) * 100.0d);
        return (value >= 0 ? "+" : "") + value + " %";
    }

    public static List<String> news(MinecraftServer server) {
        return state(server).news();
    }

    /** Le volume echange par la faction cette semaine, en dollars. */
    public static long volume(ServerPlayer player) {
        return FactionApi.data(player).stat(VOLUME);
    }

    // -- La vie du marche -------------------------------------------------------------------

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        // le marche vit aussi quand personne n'est la : le rapport d'absence raconte ce qu'ont fait les nations
        if (++ticks < 20 * 60) {
            return;
        }
        ticks = 0;
        minute(server);
    }

    /** Une minute de jeu : les stocks reviennent vers leur reference, et parfois une nation bouge un gros lot. */
    static void minute(MinecraftServer server) {
        State state = state(server);
        Map<Identifier, Double> stocks = stocks(server);
        double keep = MarketDecay.keepPerMinute();
        for (Map.Entry<Identifier, Double> entry : stocks.entrySet()) {
            double reference = reference(entry.getKey());
            entry.setValue(reference + (entry.getValue() - reference) * keep);
        }
        int minutes = state.minutes() + 1;
        List<String> news = new ArrayList<>(state.news());
        save(server, stocks, news, minutes >= MOVE_MINUTES ? 0 : minutes);
        if (minutes >= MOVE_MINUTES) {
            move(server, RANDOM);
            sample(server);
        }
    }

    /**
     * Le gros lot d'une nation : elle achete ou vend 15 a 40 % du stock de
     * reference d'une ressource. Une nation vend plutot ce dont le monde
     * manque, et achete plutot ce dont il regorge : le marche ne reste pas
     * colle a une borne.
     */
    public static String move(MinecraftServer server, Random random) {
        List<Identifier> goods = goods();
        if (goods.isEmpty()) {
            return null;
        }
        Identifier id = goods.get(random.nextInt(goods.size()));
        double reference = reference(id);
        double before = stock(server, id);
        double beforeFactor = factorAt(before, reference);
        boolean sells = random.nextDouble() < 0.5d + 0.35d * Math.signum(beforeFactor - 1.0d)
                * Math.min(1.0d, Math.abs(beforeFactor - 1.0d) * 3.0d);
        double lot = reference * (0.15d + 0.25d * random.nextDouble());
        double after = sells ? Math.min(reference * MAX_STOCK, before + lot)
                : Math.max(reference * MIN_STOCK, before - lot);
        long moved = Math.round(Math.abs(after - before));
        if (moved <= 0) {
            return null;
        }
        Map<Identifier, Double> stocks = stocks(server);
        stocks.put(id, after);
        EventRun.Rival nation = EventRun.rivalPool().get(random.nextInt(EventRun.rivalPool().size()));
        double factor = factorAt(after, reference);
        boolean plural = nation.name().startsWith("Les ");
        String line = nation.name() + (sells ? (plural ? " vendent " : " vend ") : (plural ? " achetent " : " achete "))
                + MoneyFormat.exact(moved) + " x " + name(id)
                + " : le cours " + (sells ? "tombe" : "monte") + " a " + percent(factor) + " ("
                + MoneyFormat.exact(Math.round(base(id) * factor)) + " $)";
        List<String> news = new ArrayList<>(state(server).news());
        news.add(0, line);
        while (news.size() > NEWS_KEPT) {
            news.remove(news.size() - 1);
        }
        save(server, stocks, news, 0);
        tally(server, id, moved);
        fr.atraxterra.dohy.faction.absence.AbsenceJournal.post(server,
                fr.atraxterra.dohy.faction.absence.AbsenceJournal.NATIONS, line,
                BuiltInRegistries.ITEM.getOptional(id).orElse(net.minecraft.world.item.Items.PAPER));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (FactionApi.has(player)) {
                player.sendSystemMessage(Component.literal("[Marche] ").withStyle(ChatFormatting.AQUA)
                        .append(Component.literal(line + ".").withStyle(ChatFormatting.GRAY)));
            }
        }
        DoHy.LOGGER.debug("Marche international : {}", line);
        return line;
    }

    /** Un lot de recompense : pour {@code value} dollars au prix de base d'une ressource tiree au sort. */
    public static ItemStack lot(Random random, long value) {
        List<Identifier> goods = new ArrayList<>(goods());
        goods.remove(CRATE);
        if (goods.isEmpty()) {
            return ItemStack.EMPTY;
        }
        Identifier id = goods.get(random.nextInt(goods.size()));
        Item item = BuiltInRegistries.ITEM.getOptional(id).orElseThrow();
        int count = (int) Math.max(1L, Math.min(item.getDefaultMaxStackSize() * 9L, value / Math.max(1L,
                entry(id).basePrice())));
        return new ItemStack(item, count);
    }
}
