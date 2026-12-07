package fr.atraxterra.dohy.noel;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.SpawnChristmas;
import fr.atraxterra.dohy.teammate.PlayerBots;
import fr.atraxterra.dohy.util.MoneyFormat;
import fr.atraxterra.dohy.util.RealClock;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Le Nouvel An au spawn (demande du 2026-12-07, « 1 2 3 4 5 directement », la proposition 5) :
 * le compte a rebours du 31 decembre, le feu d'artifice autour du grand sapin, un cadeau. Rien
 * n'est pose dans le monde : la barre du compte a rebours et les fusees passent, il ne reste rien
 * a retirer ensuite.
 *
 * <h2>Le 31 decembre (heure de Paris, {@link RealClock#zone})</h2>
 * <ul>
 *   <li>des 18 h, une barre en haut de l'ecran au spawn : « 2027 dans 5 h 59 » ; dans la derniere
 *       heure, partout ;</li>
 *   <li>un mot a tous a 23 h, 23 h 30, 23 h 50, 23 h 55 et 23 h 59 : rendez-vous au spawn ;</li>
 *   <li>les dix dernieres secondes en grand a l'ecran de chacun, puis « BONNE ANNEE 2027 ».</li>
 * </ul>
 *
 * <h2>Le feu d'artifice</h2>
 * Autour du grand sapin du spawn ({@link SpawnChristmas#treeFoot}), de minuit a minuit et demie,
 * puis une minute a chaque heure pleine du 1er janvier, quand quelqu'un est au spawn. Le 1er janvier,
 * le serveur redemarre a 1 h et non a minuit (plannings de l'hebergeur) ; s'il redemarrait pendant le
 * grand feu, le feu reprendrait tout seul a son retour, jusqu'a minuit et demie.
 *
 * <h2>Le cadeau</h2>
 * Du 1er au 6 janvier, une fois par joueur et par an, a minuit pour qui est la, sinon a la
 * connexion : dix dollars par an du millesime (20 270 $ en 2027), deux fusees du nouvel an, seize
 * fusees et un gateau. Le cadeau entier ou rien : sans assez de place dans le sac, il attend (un mot
 * le dit), et revient chaque minute.
 */
@EventBusSubscriber
public final class NewYear {

    /** La barre du compte a rebours s'allume a cette heure du 31 decembre, au spawn. */
    static final int BAR_FROM_HOUR = 18;
    /** Les minutes du 31 decembre (apres 23 h) ou un mot part a tous. */
    private static final int[] CALLS = {0, 30, 50, 55, 59};
    /** Le feu d'artifice dure jusqu'a cette minute apres minuit. */
    static final int SHOW_MINUTES = 30;
    /** Le cadeau se recoit jusqu'a ce jour de janvier compris. */
    static final int GIFT_UNTIL_DAY = 6;
    /** Le rayon du cercle des pas de tir autour du sapin, et leur nombre. */
    private static final double RING = 14.0d;
    private static final int PADS = 8;
    /** Une fusee toutes les 6 ticks pendant le grand feu, toutes les 10 a chaque heure. */
    private static final int SHOW_EVERY = 6;
    private static final int HOURLY_EVERY = 10;
    /** On ne tire que si quelqu'un est a moins de 160 blocs du sapin, au spawn. */
    private static final double AUDIENCE = 160.0d;
    private static final int[] COLORS = {0xFF3B30, 0xFFD60A, 0x34C759, 0x0A84FF, 0xFF2D55, 0xFFFFFF, 0xBF5AF2,
            0xFF9F0A};

    /**
     * Pour les captures de la CI seulement : un decalage de l'horloge, regle par reflexion, qui fait
     * avancer le temps normalement a partir d'un autre moment. Il n'a ni commande ni option : en jeu,
     * c'est toujours l'heure reelle.
     */
    private static volatile Duration forcedShift;

    private static ServerBossEvent bar;
    private static long lastSecond = Long.MIN_VALUE;
    /** Le dernier appel du 31 decembre deja lance (sa minute), et l'annee deja souhaitee. */
    private static int lastCall = -1;
    private static int wished;
    private static int ticks;

    private NewYear() {
    }

    /** L'heure de Paris (ou de l'option {@code dohy.fuseau}), decalee pour la CI. */
    static LocalDateTime now() {
        LocalDateTime real = LocalDateTime.now(RealClock.zone());
        Duration shift = forcedShift;
        return shift == null ? real : real.plus(shift);
    }

    /** Le 31 decembre, a partir de 18 h. */
    static boolean countdown(LocalDateTime now) {
        return now.getMonth() == Month.DECEMBER && now.getDayOfMonth() == 31 && now.getHour() >= BAR_FROM_HOUR;
    }

    /** Le grand feu, de minuit a minuit et demie le 1er janvier, ou une minute a chaque heure pleine. */
    static int fireEvery(LocalDateTime now) {
        if (now.getMonth() != Month.JANUARY || now.getDayOfMonth() != 1) {
            return 0;
        }
        if (now.getHour() == 0 && now.getMinute() < SHOW_MINUTES) {
            return SHOW_EVERY;
        }
        return now.getMinute() == 0 ? HOURLY_EVERY : 0;
    }

    /** Du 1er au 6 janvier : le cadeau de l'annee qui commence. */
    static boolean giftTime(LocalDateTime now) {
        return now.getMonth() == Month.JANUARY && now.getDayOfMonth() <= GIFT_UNTIL_DAY;
    }

    // -- Chaque tick ---------------------------------------------------------------------------

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ticks++;
        LocalDateTime now = now();
        int every = fireEvery(now);
        if (every > 0 && ticks % every == 0) {
            fire(server);
        }
        long second = now.toLocalDate().toEpochDay() * 86_400L + now.toLocalTime().toSecondOfDay();
        if (second == lastSecond) {
            return;
        }
        lastSecond = second;
        everySecond(server, now);
    }

    private static void everySecond(MinecraftServer server, LocalDateTime now) {
        int nextYear = now.getYear() + 1;
        if (countdown(now)) {
            LocalTime time = now.toLocalTime();
            long left = Duration.between(time, LocalTime.MAX).getSeconds() + 1L;
            showBar(server, nextYear, left, time.getHour() >= 23);
            if (time.getHour() == 23) {
                call(server, time.getMinute(), nextYear);
            }
            if (left <= 10L) {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    title(player, Component.literal(String.valueOf(left)).withStyle(ChatFormatting.GOLD,
                            ChatFormatting.BOLD), Component.literal("Bonne annee " + nextYear + " dans...")
                            .withStyle(ChatFormatting.YELLOW), 0, 25, 0);
                    player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(),
                            SoundSource.MASTER, 1.0f, left == 1L ? 2.0f : 1.0f);
                }
            }
            return;
        }
        hideBar();
        if (now.getMonth() == Month.JANUARY && now.getDayOfMonth() == 1 && now.getHour() == 0
                && now.getMinute() < SHOW_MINUTES && wished != now.getYear()) {
            wished = now.getYear();
            wish(server, now.getYear());
        }
        if (giftTime(now) && now.getSecond() == 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                gift(player, now, false);
            }
        }
    }

    // -- Le compte a rebours ----------------------------------------------------------------------

    private static void showBar(MinecraftServer server, int nextYear, long left, boolean everywhere) {
        if (bar == null) {
            bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.YELLOW,
                    BossEvent.BossBarOverlay.PROGRESS);
        }
        long hours = left / 3600L;
        long minutes = left % 3600L / 60L;
        long seconds = left % 60L;
        String when = hours > 0L ? hours + " h " + String.format("%02d", minutes)
                : minutes > 0L ? minutes + " min " + String.format("%02d", seconds) + " s" : seconds + " s";
        bar.setName(Component.literal(nextYear + " dans " + when).withStyle(ChatFormatting.GOLD));
        long span = (24L - BAR_FROM_HOUR) * 3600L;
        bar.setProgress(Math.clamp(1.0f - (float) left / span, 0.0f, 1.0f));
        List<ServerPlayer> shown = new ArrayList<>(bar.getPlayers());
        for (ServerPlayer gone : shown) {
            if (gone.hasDisconnected()) {
                bar.removePlayer(gone);
            }
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            boolean wanted = !PlayerBots.isBot(player)
                    && (everywhere || player.level().dimension() == DoHySpawn.DIMENSION);
            if (wanted && !shown.contains(player)) {
                bar.addPlayer(player);
            } else if (!wanted && shown.contains(player)) {
                bar.removePlayer(player);
            }
        }
    }

    private static void hideBar() {
        if (bar != null) {
            bar.removeAllPlayers();
            bar = null;
        }
    }

    /** Les mots du 31 decembre, une fois chacun : rendez-vous au spawn. */
    private static void call(MinecraftServer server, int minute, int nextYear) {
        for (int mark : CALLS) {
            if (mark == minute && lastCall != mark) {
                lastCall = mark;
                int left = 60 - minute;
                String text = left == 60 ? "Nouvel An dans une heure" : "Nouvel An dans " + left + " minute"
                        + (left > 1 ? "s" : "");
                server.getPlayerList().broadcastSystemMessage(Component.literal("[Nouvel An] ")
                        .withStyle(ChatFormatting.GOLD)
                        .append(Component.literal(text + " : le compte a rebours et le feu d'artifice sont au spawn, "
                                + "autour du grand sapin (/spawn). Bonne annee " + nextYear + " a tous !")
                                .withStyle(ChatFormatting.YELLOW)), false);
            }
        }
    }

    /** Minuit : les voeux a l'ecran de chacun, et le cadeau de ceux qui sont la. */
    private static void wish(MinecraftServer server, int year) {
        DoHy.LOGGER.info("Nouvel An {} : voeux et feu d'artifice au spawn", year);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            title(player, Component.literal("BONNE ANNEE " + year).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    Component.literal("Feu d'artifice au spawn").withStyle(ChatFormatting.YELLOW), 10, 100, 30);
            player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                    SoundSource.MASTER, 1.0f, 1.0f);
            gift(player, now(), true);
        }
    }

    private static void title(ServerPlayer player, Component title, Component subtitle, int in, int stay, int out) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
    }

    // -- Le feu d'artifice --------------------------------------------------------------------------

    /** Une fusee d'un des pas de tir autour du sapin, si quelqu'un regarde. */
    static boolean fire(MinecraftServer server) {
        ServerLevel level = server.getLevel(DoHySpawn.DIMENSION);
        if (level == null || level.players().isEmpty()) {
            return false;
        }
        BlockPos foot = SpawnChristmas.treeFoot(server);
        boolean audience = false;
        for (ServerPlayer player : level.players()) {
            audience |= !PlayerBots.isBot(player)
                    && player.distanceToSqr(foot.getX(), foot.getY(), foot.getZ()) < AUDIENCE * AUDIENCE;
        }
        if (!audience) {
            return false;
        }
        RandomSource random = level.getRandom();
        double angle = random.nextInt(PADS) * (Math.PI * 2.0d / PADS) + random.nextDouble() * 0.3d;
        double x = foot.getX() + 0.5d + Math.cos(angle) * RING;
        double z = foot.getZ() + 0.5d + Math.sin(angle) * RING;
        if (!level.isLoaded(BlockPos.containing(x, foot.getY(), z))) {
            return false;
        }
        level.addFreshEntity(new FireworkRocketEntity(level, x, foot.getY() + 2.0d, z, rocket(random)));
        return true;
    }

    private static ItemStack rocket(RandomSource random) {
        FireworkExplosion.Shape[] shapes = FireworkExplosion.Shape.values();
        int first = COLORS[random.nextInt(COLORS.length)];
        int second = COLORS[random.nextInt(COLORS.length)];
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        rocket.set(DataComponents.FIREWORKS, new Fireworks(1 + random.nextInt(3), List.of(new FireworkExplosion(
                shapes[random.nextInt(shapes.length)], IntList.of(first, second), IntList.of(0xFFFFFF),
                random.nextBoolean(), random.nextBoolean()))));
        return rocket;
    }

    // -- Le cadeau ------------------------------------------------------------------------------------

    /** Le contenu du cadeau, sans l'argent. */
    static List<ItemStack> presents() {
        List<ItemStack> list = new ArrayList<>();
        Item special = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("palamod", "new_year_firework"));
        if (special != Items.AIR) {
            list.add(new ItemStack(special, 2));
        }
        ItemStack rockets = new ItemStack(Items.FIREWORK_ROCKET, 16);
        rockets.set(DataComponents.FIREWORKS, new Fireworks(2, List.of()));
        list.add(rockets);
        list.add(new ItemStack(Items.CAKE));
        return list;
    }

    /** L'argent du cadeau : dix dollars par an du millesime (20 270 $ en 2027). */
    static long money(int year) {
        return year * 10L;
    }

    /**
     * Le cadeau de l'annee qui commence, une fois : vrai s'il est donne. Le cadeau entier ou rien :
     * sans une case libre par pile, il attend et un mot le dit (une fois a la connexion ou a minuit).
     */
    static boolean gift(ServerPlayer player, LocalDateTime now, boolean tell) {
        if (!giftTime(now) || PlayerBots.isBot(player) || player.isSpectator()) {
            return false;
        }
        int year = now.getYear();
        if (player.getData(DoHyNoel.NEW_YEAR.get()) >= year) {
            return false;
        }
        List<ItemStack> presents = presents();
        int free = 0;
        for (int slot = 0; slot < player.getInventory().getNonEquipmentItems().size(); slot++) {
            if (player.getInventory().getNonEquipmentItems().get(slot).isEmpty()) {
                free++;
            }
        }
        if (free < presents.size()) {
            if (tell) {
                player.sendSystemMessage(Component.literal("[Nouvel An] Ton cadeau t'attend : il faut "
                        + presents.size() + " cases libres dans ton sac.").withStyle(ChatFormatting.GOLD));
            }
            return false;
        }
        player.setData(DoHyNoel.NEW_YEAR.get(), year);
        for (ItemStack present : presents) {
            player.getInventory().add(present);
        }
        long money = money(year);
        Economy.credit(player, money);
        player.sendSystemMessage(Component.literal("[Nouvel An] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("Bonne annee " + year + " ! Ton cadeau : " + MoneyFormat.exact(money)
                        + " $, deux fusees du nouvel an, seize fusees et un gateau.")
                        .withStyle(ChatFormatting.YELLOW)));
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS,
                0.7f, 1.2f);
        return true;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LocalDateTime now = now();
            gift(player, now, true);
            if (countdown(now)) {
                player.sendSystemMessage(Component.literal("[Nouvel An] Ce soir a minuit : le compte a rebours et le "
                        + "feu d'artifice au spawn, autour du grand sapin.").withStyle(ChatFormatting.GOLD));
            }
        }
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        hideBar();
        lastSecond = Long.MIN_VALUE;
        lastCall = -1;
        wished = 0;
    }
}
