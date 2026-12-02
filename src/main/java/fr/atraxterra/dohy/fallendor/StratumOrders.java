package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.palamod.PalaBlocks;
import fr.atraxterra.dohy.palamod.dimminer.PalaDimMiner;
import fr.atraxterra.dohy.spawn.SpawnNpc;
import fr.atraxterra.dohy.ui.menu.MenuController;
import fr.atraxterra.dohy.ui.view.MenuView;
import fr.atraxterra.dohy.ui.view.MenuView.Card;
import fr.atraxterra.dohy.util.RealClock;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Les commandes des PNJ des strates (« Commandes du Mineur » de la V13, {@code jobs:miner_quests} : la
 * strate du PNJ qui la propose, l'objet a livrer, sa quantite et l'XP de Mineur donnee ; l'identifiant
 * est tire de l'objet et de la quantite). Chaque strate a son PNJ a l'arrivee
 * ({@link SpawnNpc.Role#stratum()}) : un clic droit, il salue (le message de la V13 dans le chat), puis
 * ses commandes. Il en propose trois par jour, tirees des siennes et les memes pour tous, chacune
 * livrable une fois par jour ; elles changent a 5 h. Une commande rapporte l'XP de Mineur qu'ont
 * valu, au bareme de la V13, les minerais qu'elle demande.
 *
 * <p>La V13 lit ses commandes dans la configuration du serveur de Paladium (absente du jar) et les
 * fait passer par PalaNPC ; ici, les commandes, les PNJ et leurs mots sont ceux de DoHy.
 */
public final class StratumOrders extends MenuController {

    public static final StratumOrders INSTANCE = new StratumOrders();
    /** Les commandes du jour d'un PNJ. */
    public static final int PER_DAY = 3;
    /** Le prefixe de l'action « livrer ». */
    private static final String DELIVER = "deliver:";

    /**
     * Une commande : l'objet et sa quantite, son nom, et l'XP de Mineur qu'elle rapporte.
     *
     * @param id l'objet et la quantite, comme dans la V13 : « coal_64 »
     */
    public record Order(String id, Supplier<Item> item, int count, String label, long xp) {
    }

    /**
     * Une commande de {@code count} objets ; {@code perOre} : combien un minerai en donne (la redstone,
     * quatre ou cinq) ; l'XP est celle des minerais qu'il faut casser.
     */
    private static Order order(Supplier<Item> item, String path, int count, String label, Resource resource,
                               double perOre) {
        long ores = Math.round(count / perOre);
        return new Order(path + "_" + count, item, count, label, ores * resource.xp());
    }

    private static Order order(Supplier<Item> item, String path, int count, String label, Resource resource) {
        return order(item, path, count, label, resource, 1.0d);
    }

    /** Les commandes de chaque strate, des ressources qu'on y trouve. */
    private static final List<List<Order>> POOLS = List.of(
            List.of(order(() -> Items.COAL, "coal", 64, "Charbon", Resource.COAL),
                    order(() -> Items.RAW_IRON, "raw_iron", 32, "Fer brut", Resource.IRON),
                    order(() -> Items.REDSTONE, "redstone", 48, "Redstone", Resource.REDSTONE, 4.5d),
                    order(() -> Items.RAW_GOLD, "raw_gold", 16, "Or brut", Resource.GOLD),
                    order(StratumOrders::amethyst, "amethyst_ore", 8, "Minerai d'amethyste", Resource.AMETHYST)),
            List.of(order(() -> Items.RAW_IRON, "raw_iron", 48, "Fer brut", Resource.IRON),
                    order(() -> Items.RAW_GOLD, "raw_gold", 32, "Or brut", Resource.GOLD),
                    order(StratumOrders::amethyst, "amethyst_ore", 16, "Minerai d'amethyste", Resource.AMETHYST),
                    order(() -> Items.EMERALD, "emerald", 8, "Emeraude", Resource.EMERALD),
                    order(StratumOrders::geode, "geode", 4, "Geode", Resource.GEODE),
                    order(() -> Items.REDSTONE, "redstone", 64, "Redstone", Resource.REDSTONE, 4.5d)),
            List.of(order(StratumOrders::titane, "titane_ore", 16, "Minerai de titane", Resource.TITANE),
                    order(StratumOrders::amethyst, "amethyst_ore", 24, "Minerai d'amethyste", Resource.AMETHYST),
                    order(() -> Items.DIAMOND, "diamond", 8, "Diamant", Resource.DIAMOND),
                    order(() -> Items.EMERALD, "emerald", 12, "Emeraude", Resource.EMERALD),
                    order(StratumOrders::geode, "geode", 6, "Geode", Resource.GEODE),
                    order(() -> Items.RAW_GOLD, "raw_gold", 32, "Or brut", Resource.GOLD)),
            List.of(order(StratumOrders::paladium, "paladium_ore", 12, "Minerai de paladium", Resource.PALADIUM),
                    order(() -> Items.DIAMOND, "diamond", 12, "Diamant", Resource.DIAMOND),
                    order(StratumOrders::titane, "titane_ore", 24, "Minerai de titane", Resource.TITANE),
                    order(StratumOrders::findium, "findium_ore", 6, "Minerai de findium", Resource.FINDIUM),
                    order(StratumOrders::geode, "geode", 8, "Geode", Resource.GEODE)),
            List.of(order(StratumOrders::findium, "findium_ore", 12, "Minerai de findium", Resource.FINDIUM),
                    order(StratumOrders::trixium, "trixium_ore", 8, "Minerai de trixium", Resource.TRIXIUM),
                    order(StratumOrders::greenPaladium, "paladium_green_ore", 6, "Minerai de paladium vert",
                            Resource.GREEN_PALADIUM),
                    order(StratumOrders::invoker, "invoker_ore", 8, "Minerai d'invoker", Resource.INVOKER),
                    order(StratumOrders::paladium, "paladium_ore", 16, "Minerai de paladium", Resource.PALADIUM),
                    order(() -> Items.DIAMOND, "diamond", 16, "Diamant", Resource.DIAMOND)));

    /** Ce que chaque PNJ dit quand on lui parle (le {@code message} de la V13). */
    private static final String[] GREETINGS = {
            "Bienvenue dans les grottes ! Je paie en experience ce que tu me remontes.",
            "La pierre se merite. Rapporte-moi ces minerais, je t'apprends le metier.",
            "Garde bien ton masque ! Mes analyses ont besoin de ces echantillons.",
            "Ici, chaque bouteille d'air compte. Remonte-moi ces tresors du fond.",
            "La chaleur forge les meilleurs mineurs. Apporte-moi ces metaux rares."};

    /** La strate du dernier PNJ a qui chaque joueur a parle. */
    private static final Map<UUID, Integer> TALKING = new ConcurrentHashMap<>();

    private StratumOrders() {
        super("stratum_orders");
    }

    private static Item amethyst() {
        return PalaBlocks.AMETHYST_ORE.get().asItem();
    }

    private static Item titane() {
        return PalaBlocks.TITANE_ORE.get().asItem();
    }

    private static Item paladium() {
        return PalaBlocks.PALADIUM_ORE.get().asItem();
    }

    private static Item findium() {
        return PalaBlocks.FINDIUM_ORE.get().asItem();
    }

    private static Item trixium() {
        return PalaBlocks.TRIXIUM_ORE.get().asItem();
    }

    private static Item greenPaladium() {
        return PalaBlocks.PALADIUM_GREEN_ORE.get().asItem();
    }

    private static Item invoker() {
        return PalaDimMiner.INVOKER_ORE.get().asItem();
    }

    private static Item geode() {
        return DoHyFallendor.GEODE.get();
    }

    /** Les commandes du jour du PNJ de cette strate, les memes pour tous. */
    public static List<Order> today(int stratum) {
        List<Order> pool = new ArrayList<>(POOLS.get(Math.clamp(stratum, 0, Stratum.COUNT - 1)));
        Collections.shuffle(pool, new Random(RealClock.dayKey(CaveBoost.RESET_HOUR) * 31L + stratum));
        return List.copyOf(pool.subList(0, Math.min(PER_DAY, pool.size())));
    }

    /** Le joueur a-t-il deja livre cette commande aujourd'hui ? */
    public static boolean delivered(FallendorData data, int stratum, Order order) {
        return data.orderDay == RealClock.dayKey(CaveBoost.RESET_HOUR) && data.orders.contains(key(stratum, order));
    }

    private static String key(int stratum, Order order) {
        return stratum + ":" + order.id();
    }

    /** Le PNJ salue, puis montre ses commandes. */
    public static void talk(ServerPlayer player, int stratum) {
        int k = Math.clamp(stratum, 0, Stratum.COUNT - 1);
        SpawnNpc.Role role = SpawnNpc.Role.ofStratum(k);
        player.sendSystemMessage(Component.literal(role.title()).withColor(role.color())
                .append(Component.literal(" : ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(GREETINGS[k]).withStyle(ChatFormatting.WHITE)));
        TALKING.put(player.getUUID(), k);
        INSTANCE.open(player);
    }

    @Override
    public MenuView view(ServerPlayer player) {
        int stratum = TALKING.getOrDefault(player.getUUID(), Math.max(0, Fallendor.stratumOf(player)));
        Stratum here = Stratum.of(stratum);
        int color = 0xFF000000 | here.color();
        FallendorData data = Fallendor.data(player);
        List<Card> cards = new ArrayList<>();
        int done = 0;
        for (Order order : today(stratum)) {
            Item item = order.item().get();
            boolean delivered = delivered(data, stratum, order);
            int have = count(player, item);
            List<String> lines = List.of("+" + order.xp() + " XP de Mineur", delivered ? "Livree aujourd'hui"
                    : "Dans ton sac : " + Math.min(have, order.count()) + " / " + order.count());
            Card card = Card.of(new ItemStack(item, Math.min(item.getDefaultMaxStackSize(), order.count())),
                    order.count() + " " + order.label(), lines).accent(color)
                    .tooltip(List.of("Une fois par jour", "Elle se livre depuis ton sac"));
            if (delivered) {
                card = card.state(MenuView.DONE).badge("LIVREE");
                done++;
            } else if (have >= order.count()) {
                card = card.action(DELIVER + order.id() + "|livrer");
            } else {
                card = card.state(MenuView.DISABLED).progress(have, order.count());
            }
            cards.add(card);
        }
        String renewal = CaveBoost.minutes(RealClock.minutesUntilNextDay(CaveBoost.RESET_HOUR));
        List<MenuView.Stat> stats = List.of(
                new MenuView.Stat("MINEUR", "NIV. " + JobApi.level(player, Job.MINER), 0xFFFFFFFF),
                new MenuView.Stat("LIVREES", done + " / " + PER_DAY, color),
                new MenuView.Stat("NOUVELLES DANS", renewal.toUpperCase(Locale.ROOT), 0xFFB8BCC6));
        String title = "COMMANDES DU JOUR \u00B7 STRATE " + here.title().toUpperCase(Locale.ROOT);
        List<MenuView.Section> sections = List.of(new MenuView.Section(title, "resources", MenuView.GRID, cards));
        return new MenuView(id(), SpawnNpc.Role.ofStratum(stratum).title(), GREETINGS[stratum], stats, sections,
                false);
    }

    @Override
    protected void card(ServerPlayer player, String key, int button) {
        Integer stratum = TALKING.get(player.getUUID());
        if (stratum == null || !key.startsWith(DELIVER)) {
            return;
        }
        String id = key.substring(DELIVER.length());
        for (Order order : today(stratum)) {
            if (order.id().equals(id)) {
                String refusal = deliver(player, stratum, order);
                if (refusal != null) {
                    failure(player);
                    player.sendSystemMessage(Component.literal(refusal).withStyle(ChatFormatting.RED));
                }
                return;
            }
        }
    }

    /** La livraison : les objets quittent le sac, l'XP arrive ; ce qui l'empeche, ou {@code null}. */
    static String deliver(ServerPlayer player, int stratum, Order order) {
        if (!Fallendor.inFallendor(player)) {
            return "Les commandes se livrent dans les grottes.";
        }
        FallendorData data = Fallendor.data(player);
        long today = RealClock.dayKey(CaveBoost.RESET_HOUR);
        if (data.orderDay != today) {
            data.orderDay = today;
            data.orders.clear();
        }
        if (data.orders.contains(key(stratum, order))) {
            return "Commande deja livree aujourd'hui.";
        }
        Item item = order.item().get();
        int have = count(player, item);
        if (have < order.count()) {
            return "Il te manque " + (order.count() - have) + " " + order.label() + ".";
        }
        take(player, item, order.count());
        data.orders.add(key(stratum, order));
        JobApi.grant(player, Job.MINER, order.xp());
        success(player);
        SpawnNpc.Role role = SpawnNpc.Role.ofStratum(stratum);
        player.sendSystemMessage(Component.literal(role.title()).withColor(role.color())
                .append(Component.literal(" : ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal("Merci ! " + order.count() + " " + order.label() + ", +" + order.xp()
                        + " XP de Mineur.").withStyle(ChatFormatting.GREEN)));
        return null;
    }

    /** Dans le sac (sans l'armure ni la seconde main). */
    private static int count(ServerPlayer player, Item item) {
        Inventory inventory = player.getInventory();
        int total = 0;
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void take(ServerPlayer player, Item item, int amount) {
        Inventory inventory = player.getInventory();
        int left = amount;
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE && left > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        inventory.setChanged();
    }
}
