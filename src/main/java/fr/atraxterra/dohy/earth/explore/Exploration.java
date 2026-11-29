package fr.atraxterra.dohy.earth.explore;

import fr.atraxterra.dohy.DoHyAttachments;
import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.earth.EarthData;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.ui.Toasts;
import fr.atraxterra.dohy.util.MoneyFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Les contrats d'exploration, sur une carte de la Terre : chaque jour, a l'heure des contrats,
 * trois destinations tirees autour du joueur — une proche, une lointaine, une expedition — parmi
 * de vraies villes et de vrais sites. Y aller paie selon la distance ; la premiere visite d'un
 * lieu paie la moitie en plus.
 *
 * <p>Et le carnet de voyage : tout lieu passe a portee (une destination ou non) y entre, et le
 * carnet paie a 10, 25, 50, 100, 200 et 400 lieux. Les destinations s'affichent dans l'atlas comme
 * des points de passage ({@link ExploreNet}), et dans la page Contrats ({@link ExploreMenu}).
 *
 * <p>Sans carte de la Terre, rien de cela n'existe : ni destination, ni carnet, ni section.
 */
@EventBusSubscriber
public final class Exploration {

    /** Une fois par seconde : la distance aux lieux. */
    private static final int CHECK = 20;
    /** Une fois par minute : le jour a-t-il change ? */
    private static final int MINUTE = 1200;
    /** A cette distance, le coin d'une destination est charge : on releve la hauteur de son sol. */
    private static final int SURVEY = 160;

    private Exploration() {
    }

    public static ExploreData data(ServerPlayer player) {
        return player.getData(DoHyAttachments.EXPLORATION);
    }

    /** Vrai sur une carte de la Terre ou des lieux sont poses. */
    public static boolean active() {
        return EarthData.get() != null && !ExploreConfig.placed().isEmpty();
    }

    // -- Les evenements -------------------------------------------------------------------------------

    /** Apres le chargement de la carte (au demarrage des mondes) : les lieux s'y posent. */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        ExploreConfig.load(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ExploreConfig.clear();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && active() && !refresh(player)) {
            ExploreNet.send(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !active()) {
            return;
        }
        if (player.tickCount % MINUTE == 611) {
            refresh(player);
        }
        if (player.tickCount % CHECK == 13) {
            check(player);
        }
    }

    // -- Le tirage ------------------------------------------------------------------------------------

    /** Tire les destinations si le jour a change ; vrai s'il y a eu un tirage (les reperes sont partis). */
    public static boolean refresh(ServerPlayer player) {
        if (!active()) {
            return false;
        }
        ExploreData data = data(player);
        long today = ContractApi.today();
        if (data.day() == today) {
            return false;
        }
        int[] origin = origin(player, data);
        if (origin == null) {
            return false;
        }
        data.draw(today, draw(player.getRandom(), data, origin[0], origin[1]));
        announce(player, data, origin);
        ExploreNet.send(player);
        return true;
    }

    /**
     * D'ou tirer et mesurer : la ou est le joueur sur la carte, sinon la ou il y a ete vu en
     * dernier, sinon le point d'apparition du monde si la carte est l'Overworld ; {@code null}
     * pour qui n'a jamais mis les pieds sur la carte.
     */
    static int[] origin(ServerPlayer player, ExploreData data) {
        EarthData earth = EarthData.get();
        if (earth == null) {
            return null;
        }
        if (earth.covers(player.level())) {
            return new int[] {player.getBlockX(), player.getBlockZ()};
        }
        if (data.seen()) {
            return new int[] {data.lastX(), data.lastZ()};
        }
        MinecraftServer server = player.level().getServer();
        ServerLevel level = server.getLevel(earth.dimension());
        if (level != null && level == server.overworld()) {
            BlockPos spawn = level.getRespawnData().pos();
            return new int[] {spawn.getX(), spawn.getZ()};
        }
        return null;
    }

    private static List<ExploreData.Destination> draw(RandomSource random, ExploreData data, int x, int z) {
        ExploreConfig.Config config = ExploreConfig.config();
        List<ExploreData.Destination> drawn = new ArrayList<>();
        if (config.bands().isEmpty()) {
            return drawn;
        }
        Set<String> taken = new HashSet<>();
        for (int index = 0; index < config.daily(); index++) {
            ExploreConfig.Band band = config.bands().get(index % config.bands().size());
            ExploreData.Destination destination = pick(random, data, band, x, z, taken);
            if (destination != null) {
                drawn.add(destination);
                taken.add(destination.place());
            }
        }
        return drawn;
    }

    /**
     * Une destination de cet eloignement, un lieu jamais visite si possible. Si l'eloignement est
     * vide autour de ce point (une ile, le Grand Nord), le lieu le plus proche au-dela : la
     * destination prend alors l'eloignement de sa vraie distance, et sa recompense.
     */
    private static ExploreData.Destination pick(RandomSource random, ExploreData data, ExploreConfig.Band band,
                                                int x, int z, Set<String> taken) {
        List<ExploreConfig.Placed> fresh = new ArrayList<>();
        List<ExploreConfig.Placed> known = new ArrayList<>();
        ExploreConfig.Placed nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (ExploreConfig.Placed placed : ExploreConfig.placed()) {
            if (taken.contains(placed.place().id())) {
                continue;
            }
            double distance = placed.distance(x, z);
            if (band.contains(distance)) {
                (data.visited(placed.place().id()) ? known : fresh).add(placed);
            } else if (distance > band.max() && distance < nearestDistance) {
                nearest = placed;
                nearestDistance = distance;
            }
        }
        List<ExploreConfig.Placed> pool = fresh.isEmpty() ? known : fresh;
        ExploreConfig.Placed chosen = pool.isEmpty() ? nearest : pool.get(random.nextInt(pool.size()));
        if (chosen == null) {
            return null;
        }
        int distance = (int) Math.round(chosen.distance(x, z));
        ExploreConfig.Band actual = band.contains(distance) ? band : ExploreConfig.bandAt(distance);
        ExploreConfig.Config config = ExploreConfig.config();
        long money = Math.max(config.minimum(), Math.round(distance * config.perBlock()));
        return new ExploreData.Destination(chosen.place().id(), (actual == null ? band : actual).id(), distance,
                money, false, ExploreData.UNKNOWN);
    }

    private static void announce(ServerPlayer player, ExploreData data, int[] origin) {
        List<ExploreData.Destination> destinations = data.destinations();
        if (destinations.isEmpty()) {
            return;
        }
        player.sendSystemMessage(Component.literal("Destinations du jour").withStyle(ChatFormatting.GOLD));
        for (ExploreData.Destination destination : destinations) {
            ExploreConfig.Placed placed = ExploreConfig.placed(destination.place());
            if (placed == null) {
                continue;
            }
            ExploreConfig.Band band = ExploreConfig.band(destination.band());
            player.sendSystemMessage(Component.literal("  " + placed.place().name() + "  ·  "
                    + (band == null ? "" : band.label() + ", ") + where(placed, origin[0], origin[1]))
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    /**
     * Change une destination pas encore atteinte pour une autre du meme eloignement, tiree depuis
     * ici ; une fois par jour. Rend le refus, ou {@code null}.
     */
    public static String change(ServerPlayer player, int index) {
        if (!active()) {
            return "Pas de carte de la Terre sur ce monde";
        }
        refresh(player);
        ExploreData data = data(player);
        List<ExploreData.Destination> destinations = data.destinations();
        if (index < 0 || index >= destinations.size()) {
            return "Cette destination n'existe plus";
        }
        ExploreData.Destination current = destinations.get(index);
        if (current.done()) {
            return "Destination deja atteinte";
        }
        long today = ContractApi.today();
        if (data.changed() == today) {
            return "Une destination ne change qu'une fois par jour";
        }
        ExploreConfig.Band band = ExploreConfig.band(current.band());
        int[] origin = origin(player, data);
        if (band == null || origin == null) {
            return "Rends-toi sur la carte de la Terre";
        }
        Set<String> taken = new HashSet<>();
        for (ExploreData.Destination destination : destinations) {
            taken.add(destination.place());
        }
        ExploreData.Destination next = pick(player.getRandom(), data, band, origin[0], origin[1], taken);
        if (next == null) {
            return "Aucune autre destination a cette distance";
        }
        data.replace(index, next);
        data.setChanged(today);
        ExploreNet.send(player);
        ExploreConfig.Placed placed = ExploreConfig.placed(next.place());
        if (placed != null) {
            player.sendSystemMessage(Component.literal("Nouvelle destination : ").withStyle(ChatFormatting.AQUA)
                    .append(Component.literal(placed.place().name()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("  ·  " + where(placed, origin[0], origin[1]))
                            .withStyle(ChatFormatting.GRAY)));
        }
        return null;
    }

    // -- Sur la carte ---------------------------------------------------------------------------------

    /** Une fois par seconde, sur la carte : les destinations atteintes, les lieux passes a portee. */
    private static void check(ServerPlayer player) {
        EarthData earth = EarthData.get();
        if (player.isSpectator() || !earth.covers(player.level())) {
            return;
        }
        ExploreData data = data(player);
        int x = player.getBlockX();
        int z = player.getBlockZ();
        data.setLast(x, z);
        int radius = ExploreConfig.config().radius();
        boolean changed = false;
        List<ExploreData.Destination> destinations = data.destinations();
        for (int index = 0; index < destinations.size(); index++) {
            ExploreData.Destination destination = destinations.get(index);
            ExploreConfig.Placed placed = ExploreConfig.placed(destination.place());
            if (destination.done() || placed == null) {
                continue;
            }
            double distance = placed.distance(player.getX(), player.getZ());
            if (distance <= radius) {
                complete(player, data, index, destination, placed);
                changed = true;
            } else if (destination.y() == ExploreData.UNKNOWN && distance <= SURVEY
                    && player.level().hasChunk(placed.x() >> 4, placed.z() >> 4)) {
                // le coin est charge : le repere se pose sur le sol, et non plus au niveau de la mer
                data.replace(index, destination.withY(player.level().getHeight(
                        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, placed.x(), placed.z())));
                changed = true;
            }
        }
        for (ExploreConfig.Placed placed : ExploreConfig.placed()) {
            if (Math.abs(placed.x() - x) <= radius && Math.abs(placed.z() - z) <= radius
                    && placed.distance(player.getX(), player.getZ()) <= radius
                    && !data.visited(placed.place().id())) {
                visit(player, data, placed, true);
            }
        }
        if (changed) {
            ExploreNet.send(player);
        }
    }

    private static void complete(ServerPlayer player, ExploreData data, int index,
                                 ExploreData.Destination destination, ExploreConfig.Placed placed) {
        boolean first = !data.visited(destination.place());
        long money = reward(player, destination, first);
        data.replace(index, destination.finish());
        long balance = Economy.credit(player, money);
        ExploreConfig.Band band = ExploreConfig.band(destination.band());
        long xp = band == null ? 0L : band.globalXp();
        String name = placed.place().name();
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.MASTER,
                0.8f, 1.2f);
        player.sendSystemMessage(Component.literal("Destination atteinte : ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal(name).withStyle(ChatFormatting.WHITE))
                .append(Component.literal("  +" + MoneyFormat.exact(money)).withStyle(ChatFormatting.GOLD))
                .append(Component.literal(first ? "  · premiere visite" : "").withStyle(ChatFormatting.AQUA))
                .append(Component.literal("  · solde " + MoneyFormat.shortForm(balance))
                        .withStyle(ChatFormatting.DARK_GRAY)));
        Toasts.send(player, icon(destination.band()), "DESTINATION ATTEINTE", name,
                "+" + MoneyFormat.exact(money) + (xp > 0 ? " · +" + xp + " XP" : "")
                        + (first ? " · 1re visite" : ""), band == null ? 0xFF2BC4C4 : band.color(), "");
        visit(player, data, placed, false);
        ContractApi.grantGlobalXp(player, xp, "destination atteinte");
        if (remaining(player) == 0) {
            player.sendSystemMessage(Component.literal("Les destinations du jour sont atteintes. D'autres demain a "
                    + "l'heure des contrats.").withStyle(ChatFormatting.GRAY));
        }
    }

    /**
     * Un lieu entre au carnet ; les paliers atteints paient. {@code announce} : une notification et
     * une ligne dans la barre d'action, sauf pour une destination, qui a deja la sienne.
     */
    private static void visit(ServerPlayer player, ExploreData data, ExploreConfig.Placed placed, boolean announce) {
        if (!data.visit(placed.place().id())) {
            return;
        }
        int count = data.visitedCount();
        if (announce) {
            String country = country(placed);
            Toasts.send(player, new ItemStack(Items.MAP), "CARNET DE VOYAGE", placed.place().name(),
                    (country.isEmpty() ? "" : country + " · ") + places(count) + " au carnet", 0xFFFAC400,
                    "explore_carnet");
            player.sendSystemMessage(Component.literal("Nouveau lieu au carnet : " + placed.place().name()
                    + " (" + places(count) + ")").withStyle(ChatFormatting.YELLOW), true);
        }
        for (ExploreConfig.Milestone milestone : ExploreConfig.config().milestones()) {
            if (milestone.places() <= data.paid() || milestone.places() > count) {
                continue;
            }
            data.setPaid(milestone.places());
            long balance = Economy.credit(player, milestone.money());
            player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                    SoundSource.MASTER, 0.6f, 1.0f);
            player.sendSystemMessage(Component.literal("Carnet de voyage : " + places(milestone.places()))
                    .withStyle(ChatFormatting.LIGHT_PURPLE)
                    .append(Component.literal("  +" + MoneyFormat.exact(milestone.money()))
                            .withStyle(ChatFormatting.GOLD))
                    .append(Component.literal("  · solde " + MoneyFormat.shortForm(balance))
                            .withStyle(ChatFormatting.DARK_GRAY)));
            Toasts.send(player, new ItemStack(Items.EMERALD), "CARNET DE VOYAGE", places(milestone.places())
                    + " visites", "+" + MoneyFormat.exact(milestone.money()), 0xFFB65BD9, "");
        }
    }

    // -- Ce que l'ecran et le reste du mod lisent -----------------------------------------------------

    /** La recompense d'une destination : niveau global et maitrises comme un contrat, et la premiere visite. */
    public static long reward(ServerPlayer player, ExploreData.Destination destination, boolean first) {
        double bonus = 1.0d + ContractApi.rewardBonus(player)
                + fr.atraxterra.dohy.palamod.yggdrasil.Mastery.contractMoney(player);
        double visit = first ? 1.0d + ExploreConfig.config().firstVisit() : 1.0d;
        return Math.round(destination.money() * bonus * visit);
    }

    /** Les destinations du jour pas encore atteintes (la pastille des contrats). */
    public static int remaining(ServerPlayer player) {
        if (!active()) {
            return 0;
        }
        ExploreData data = data(player);
        if (data.day() != ContractApi.today()) {
            return 0;
        }
        int left = 0;
        for (ExploreData.Destination destination : data.destinations()) {
            if (!destination.done()) {
                left++;
            }
        }
        return left;
    }

    /** L'icone d'un eloignement : la boussole, la carte, la longue-vue. */
    static ItemStack icon(String band) {
        return new ItemStack(switch (band) {
            case "near" -> Items.COMPASS;
            case "mid" -> Items.FILLED_MAP;
            default -> Items.SPYGLASS;
        });
    }

    /** Le pays d'un lieu, celui de la grille de la carte (ou de son fichier), sans accents ; vide si aucun. */
    static String country(ExploreConfig.Placed placed) {
        EarthData earth = EarthData.get();
        if (earth == null) {
            return "";
        }
        EarthData.Country country = earth.landAt(placed.x(), placed.z()) ? earth.countryAt(placed.x(), placed.z())
                : null;
        if (country == null) {
            country = earth.byCode(placed.place().country());
        }
        return country == null ? "" : plain(country.name());
    }

    /** « 412 m au nord-est » : la distance et la direction depuis ce point. */
    static String where(ExploreConfig.Placed placed, double fromX, double fromZ) {
        return distance(placed.distance(fromX, fromZ)) + " " + direction(placed.x() + 0.5d - fromX,
                placed.z() + 0.5d - fromZ);
    }

    /** Une distance lisible, comme l'atlas : en metres, puis en kilometres. */
    static String distance(double blocks) {
        if (blocks < 1000.0d) {
            return Math.round(blocks) + " m";
        }
        double km = blocks / 1000.0d;
        return (km < 10.0d ? String.format(Locale.ROOT, "%.1f", km).replace('.', ',')
                : String.valueOf(Math.round(km))) + " km";
    }

    /** La direction d'un ecart, le nord vers les z negatifs : « au nord-est », « a l'ouest »... */
    static String direction(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        int sector = (int) Math.floorMod(Math.round(angle / 45.0d), 8L);
        return switch (sector) {
            case 0 -> "au nord";
            case 1 -> "au nord-est";
            case 2 -> "a l'est";
            case 3 -> "au sud-est";
            case 4 -> "au sud";
            case 5 -> "au sud-ouest";
            case 6 -> "a l'ouest";
            default -> "au nord-ouest";
        };
    }

    static String places(int count) {
        return count + (count > 1 ? " lieux" : " lieu");
    }

    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
