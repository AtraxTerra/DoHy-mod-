package fr.atraxterra.dohy.palamod.yggdrasil;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.util.RealClock;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Le Grand cristal d'arcanium ({@code CrystalManager} d'Yggdrasil) : charge, surcharge, eveil, repos.
 *
 * <p>Chaque gemme depensee pour la premiere fois le charge, et chaque joueur connecte aussi, peu a
 * peu. Plein, il entre en surcharge (deux minutes de compte a rebours, annoncees), puis s'eveille :
 * un evenement tire au poids, pour vingt minutes, avant une demi-heure de repos. Il ne s'eveille
 * qu'aux heures de jeu (de midi a minuit, heure de Paris), trois fois par jour au plus ; plein en
 * dehors, il attend. Les annonces sont celles du jar : « Le Cristal s'eveille lentement. »,
 * « Surcharge du Cristal ! Eveil dans... », « L'Eveil commence : ... », « Le Cristal retombe dans le
 * silence. »
 *
 * <p>L'etat est garde sur l'overworld ; il part chez les clients ({@link Sync}) pour la jauge du HUD
 * pres du cristal et le bandeau de l'evenement.
 */
@EventBusSubscriber
public final class Crystal {

    public static final int CHARGING = 0;
    public static final int OVERCHARGE = 1;
    public static final int ACTIVE = 2;
    public static final int COOLDOWN = 3;

    /** Le cristal eveille rappelle son evenement toutes les cinq minutes. */
    private static final long REMINDER_MILLIS = 5L * 60L * 1000L;

    /**
     * L'etat du cristal.
     *
     * @param phase     {@link #CHARGING}, {@link #OVERCHARGE}, {@link #ACTIVE} ou {@link #COOLDOWN}
     * @param charge    la charge accumulee
     * @param until     la fin de la phase en cours (millisecondes ; 0 : sans fin)
     * @param event     l'evenement en cours (« » : aucun)
     * @param today     les eveils du jour {@code day}
     * @param day       le jour (Paris) de ce compte
     * @param trickleAt la minute du dernier point de charge des joueurs connectes
     * @param milestone le dernier quart de charge annonce (0 a 3)
     * @param rained    les joueurs qui ont deja recu les gemmes de la pluie d'arcanium en cours
     */
    public record Data(int phase, double charge, long until, String event, int today, long day, long trickleAt,
                       int milestone, List<String> rained) {
        public static final Data NONE = new Data(CHARGING, 0.0d, 0L, "", 0, 0L, 0L, 0, List.of());
        public static final MapCodec<Data> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.INT.optionalFieldOf("phase", CHARGING).forGetter(Data::phase),
                Codec.DOUBLE.optionalFieldOf("charge", 0.0d).forGetter(Data::charge),
                Codec.LONG.optionalFieldOf("until", 0L).forGetter(Data::until),
                Codec.STRING.optionalFieldOf("event", "").forGetter(Data::event),
                Codec.INT.optionalFieldOf("today", 0).forGetter(Data::today),
                Codec.LONG.optionalFieldOf("day", 0L).forGetter(Data::day),
                Codec.LONG.optionalFieldOf("trickle_at", 0L).forGetter(Data::trickleAt),
                Codec.INT.optionalFieldOf("milestone", 0).forGetter(Data::milestone),
                Codec.STRING.listOf().optionalFieldOf("rained", List.of()).forGetter(Data::rained)
        ).apply(instance, Data::new));

        Data with(int phase, double charge, long until, String event) {
            return new Data(phase, charge, until, event, today, day, trickleAt, milestone, rained);
        }

        Data withCharge(double value) {
            return new Data(phase, value, until, event, today, day, trickleAt, milestone, rained);
        }
    }

    /** L'evenement en cours, pour les bonus lus a chaque gain d'XP (le fil du serveur). */
    private static volatile MasteryConfig.Event active;
    /** La derniere annonce de la surcharge (secondes restantes) et le dernier rappel de l'eveil. */
    private static int lastAnnounced = Integer.MAX_VALUE;
    private static long lastReminder;
    /** Le dernier etat envoye aux clients. */
    private static Sync sent;

    private Crystal() {
    }

    // -- Les bonus de l'evenement en cours -------------------------------------------------------------

    /** L'evenement eveille, ou {@code null}. */
    public static MasteryConfig.Event active() {
        return active;
    }

    /** L'XP de metier, multipliee pendant le Souffle des metiers. */
    public static double jobXpMultiplier() {
        MasteryConfig.Event event = active;
        return event == null ? 1.0d : Math.max(0.0d, event.jobXp());
    }

    /** La pousse au pot du botaniste, multipliee pendant la Floraison. */
    public static double growthMultiplier() {
        MasteryConfig.Event event = active;
        return event == null ? 1.0d : Math.max(0.0d, event.growth());
    }

    /** Les points de chance de mutation en plus pendant la Floraison. */
    public static double mutationBonus() {
        MasteryConfig.Event event = active;
        return event == null ? 0.0d : event.mutation();
    }

    // -- L'etat -----------------------------------------------------------------------------------------

    public static Data data(MinecraftServer server) {
        return server.overworld().getData(PalaYggdrasil.CRYSTAL_DATA.get());
    }

    private static void save(MinecraftServer server, Data data) {
        server.overworld().setData(PalaYggdrasil.CRYSTAL_DATA.get(), data);
        MasteryConfig.Event event = data.phase() == ACTIVE ? MasteryConfig.crystal().event(data.event()) : null;
        active = event;
    }

    private static int players(MinecraftServer server) {
        return server.getPlayerList().getPlayerCount();
    }

    /** La charge pour s'eveiller, avec les joueurs connectes. */
    public static int target(MinecraftServer server) {
        return MasteryConfig.crystal().targetFor(players(server));
    }

    /** Des gemmes depensees pour la premiere fois : le cristal se charge. */
    static void feed(MinecraftServer server, int gems) {
        if (server == null || gems <= 0) {
            return;
        }
        charge(server, gems * MasteryConfig.crystal().spill());
    }

    /** Ajoute de la charge (pas pendant la surcharge : le cristal est deja plein). */
    public static void charge(MinecraftServer server, double points) {
        Data data = data(server);
        if (data.phase() == OVERCHARGE || points <= 0.0d) {
            return;
        }
        double cap = 2.0d * MasteryConfig.crystal().targetFor(Math.max(1, players(server)));
        save(server, data.withCharge(Math.min(cap, data.charge() + points)));
    }

    /** Peut-il s'eveiller maintenant : aux heures de jeu, sous le maximum du jour, avec des evenements. */
    static boolean canAwaken(Data data) {
        MasteryConfig.Crystal config = MasteryConfig.crystal();
        if (config.events().isEmpty() || (config.maxPerDay() > 0 && data.today() >= config.maxPerDay())) {
            return false;
        }
        return window(config);
    }

    /** Dans la fenetre d'eveil ({@code from} a {@code to} heures, heure de Paris). */
    static boolean window(MasteryConfig.Crystal config) {
        int hour = LocalTime.now(RealClock.zone()).getHour();
        int from = config.from();
        int to = config.to();
        if (from == to) {
            return true;
        }
        return from < to ? hour >= from && hour < to : hour >= from || hour < to;
    }

    // -- Le temps qui passe -------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 != 7) {
            return;
        }
        tick(server);
    }

    private static void tick(MinecraftServer server) {
        MasteryConfig.Crystal config = MasteryConfig.crystal();
        Data data = data(server);
        Data before = data;
        long now = System.currentTimeMillis();
        long day = RealClock.dayKey(0);
        if (data.day() != day) {
            data = new Data(data.phase(), data.charge(), data.until(), data.event(), 0, day, data.trickleAt(),
                    data.milestone(), data.rained());
        }
        int players = players(server);
        // Les joueurs connectes chargent le cristal, un point chacun toutes les trickle minutes.
        long minute = RealClock.epochMinutes();
        if (config.trickle() > 0) {
            long trickleAt = data.trickleAt();
            if (trickleAt <= 0L || minute - trickleAt > 10L * config.trickle()) {
                // Le serveur etait arrete : on ne compte pas l'absence.
                trickleAt = minute;
            }
            double charge = data.charge();
            while (minute - trickleAt >= config.trickle()) {
                trickleAt += config.trickle();
                if (data.phase() != OVERCHARGE) {
                    charge += players;
                }
            }
            double cap = 2.0d * config.targetFor(Math.max(1, players));
            data = new Data(data.phase(), Math.min(cap, charge), data.until(), data.event(), data.today(), data.day(),
                    trickleAt, data.milestone(), data.rained());
        }
        int target = config.targetFor(players);
        switch (data.phase()) {
            case OVERCHARGE -> {
                int seconds = (int) Math.max(0L, (data.until() - now + 999L) / 1000L);
                if (now >= data.until()) {
                    data = awaken(server, data, now);
                } else {
                    // L'annonce la plus proche qui n'a pas ete faite (un serveur en retard en saute).
                    int due = Integer.MAX_VALUE;
                    for (int mark : config.broadcasts()) {
                        if (seconds <= mark && lastAnnounced > mark) {
                            due = Math.min(due, mark);
                        }
                    }
                    if (due != Integer.MAX_VALUE) {
                        lastAnnounced = due;
                        broadcast(server, Component.literal("Surcharge du Cristal ! Eveil dans " + clock(due) + ".")
                                .withStyle(ChatFormatting.LIGHT_PURPLE));
                    }
                }
            }
            case ACTIVE -> {
                MasteryConfig.Event current = config.event(data.event());
                if (current == null || now >= data.until()) {
                    data = data.with(COOLDOWN, data.charge(), now + config.cooldown() * 60_000L, "");
                    data = new Data(data.phase(), data.charge(), data.until(), "", data.today(), data.day(),
                            data.trickleAt(), data.milestone(), List.of());
                    broadcast(server, Component.literal("Le Cristal retombe dans le silence.")
                            .withStyle(ChatFormatting.GRAY));
                } else {
                    if (now - lastReminder >= REMINDER_MILLIS) {
                        lastReminder = now;
                        long left = Math.max(1L, (data.until() - now) / 60_000L);
                        broadcast(server, Component.literal("Le Cristal est eveille : ")
                                .append(Component.literal(current.name()).withColor(current.color() & 0xFFFFFF))
                                .append(" (encore " + left + " min).").withStyle(ChatFormatting.LIGHT_PURPLE));
                    }
                    data = rain(server, data, current);
                }
            }
            case COOLDOWN -> {
                if (now >= data.until()) {
                    data = data.with(CHARGING, data.charge(), 0L, "");
                }
            }
            default -> {
                int milestone = Math.min(3, (int) Math.floor(data.charge() * 4.0d / Math.max(1, target)));
                if (milestone > data.milestone() && players > 0) {
                    broadcast(server, Component.literal(switch (milestone) {
                        case 1 -> "Le Cristal s'eveille lentement.";
                        case 2 -> "Des veines de lumiere parcourent le Cristal.";
                        default -> "Le Cristal fait trembler le spawn.";
                    }).withStyle(ChatFormatting.LIGHT_PURPLE));
                }
                if (milestone != data.milestone()) {
                    data = new Data(data.phase(), data.charge(), data.until(), data.event(), data.today(), data.day(),
                            data.trickleAt(), milestone, data.rained());
                }
                if (data.charge() >= target && players > 0 && canAwaken(data)) {
                    data = overcharge(server, data, now);
                }
            }
        }
        if (!data.equals(before)) {
            save(server, data);
        }
        active = data.phase() == ACTIVE ? config.event(data.event()) : null;
        sync(server, data, now, false);
    }

    /** Plein : la surcharge, son compte a rebours. */
    private static Data overcharge(MinecraftServer server, Data data, long now) {
        MasteryConfig.Crystal config = MasteryConfig.crystal();
        lastAnnounced = config.countdown();
        broadcast(server, Component.literal("Surcharge du Cristal ! Eveil dans " + clock(config.countdown()) + ".")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        sound(server, SoundEvents.BEACON_POWER_SELECT, 0.9f, 0.7f);
        return data.with(OVERCHARGE, data.charge(), now + config.countdown() * 1000L, "");
    }

    /** La fin de la surcharge : un evenement tire au poids. */
    private static Data awaken(MinecraftServer server, Data data, long now) {
        MasteryConfig.Crystal config = MasteryConfig.crystal();
        MasteryConfig.Event event = pick(server.overworld().getRandom(), config.events());
        if (event == null) {
            return data.with(CHARGING, 0.0d, 0L, "");
        }
        lastReminder = now;
        Data next = new Data(ACTIVE, 0.0d, now + event.duration() * 60_000L, event.id(), data.today() + 1, data.day(),
                data.trickleAt(), 0, List.of());
        broadcast(server, Component.literal("L'Eveil commence : ").withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(Component.literal(event.name()).withColor(event.color() & 0xFFFFFF)
                        .withStyle(ChatFormatting.BOLD))
                .append(Component.literal(event.description().isEmpty() ? "." : ". " + event.description())
                        .withStyle(ChatFormatting.GRAY)));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            player.connection.send(new ClientboundSetTitleTextPacket(Component.literal("EVEIL DU CRISTAL")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)));
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(event.name())
                    .withColor(event.color() & 0xFFFFFF)));
        }
        sound(server, SoundEvents.BEACON_ACTIVATE, 1.0f, 1.2f);
        save(server, next);
        return rain(server, next, event);
    }

    /** La pluie d'arcanium : les gemmes, une fois par joueur et par eveil, meme connecte en cours de route. */
    private static Data rain(MinecraftServer server, Data data, MasteryConfig.Event event) {
        if (event.gems() <= 0) {
            return data;
        }
        Set<String> rained = new HashSet<>(data.rained());
        boolean changed = false;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (rained.add(player.getUUID().toString())) {
                changed = true;
                Mastery.give(player, event.gems(), event.name());
            }
        }
        if (!changed) {
            return data;
        }
        return new Data(data.phase(), data.charge(), data.until(), data.event(), data.today(), data.day(),
                data.trickleAt(), data.milestone(), List.copyOf(rained));
    }

    static MasteryConfig.Event pick(RandomSource random, List<MasteryConfig.Event> events) {
        int total = 0;
        for (MasteryConfig.Event event : events) {
            total += Math.max(0, event.weight());
        }
        if (total <= 0) {
            return events.isEmpty() ? null : events.get(random.nextInt(events.size()));
        }
        int roll = random.nextInt(total);
        for (MasteryConfig.Event event : events) {
            roll -= Math.max(0, event.weight());
            if (roll < 0) {
                return event;
            }
        }
        return events.get(events.size() - 1);
    }

    // -- Les commandes ----------------------------------------------------------------------------------

    /** Lance la surcharge tout de suite, hors des heures et du maximum du jour. */
    static void forceOvercharge(MinecraftServer server) {
        Data data = data(server);
        if (data.phase() == OVERCHARGE) {
            return;
        }
        save(server, overcharge(server, data.with(CHARGING, Math.max(data.charge(), target(server)), 0L, ""),
                System.currentTimeMillis()));
    }

    /** Termine l'eveil ou le repos : le cristal recommence a se charger. */
    static void forceEnd(MinecraftServer server) {
        Data data = data(server);
        if (data.phase() == ACTIVE) {
            broadcast(server, Component.literal("Le Cristal retombe dans le silence.").withStyle(ChatFormatting.GRAY));
        }
        save(server, new Data(CHARGING, data.phase() == ACTIVE ? 0.0d : data.charge(), 0L, "", data.today(),
                data.day(), data.trickleAt(), 0, List.of()));
    }

    /** « en charge, 34 / 50 (2 eveils aujourd'hui) ». */
    static String describe(MinecraftServer server) {
        Data data = data(server);
        String phase = switch (data.phase()) {
            case OVERCHARGE -> "surcharge";
            case ACTIVE -> "eveille (" + data.event() + ")";
            case COOLDOWN -> "au repos";
            default -> "en charge";
        };
        return phase + ", " + (int) Math.floor(data.charge()) + " / " + target(server) + " (" + data.today()
                + " eveil(s) aujourd'hui)";
    }

    // -- Les annonces et le HUD -----------------------------------------------------------------------------

    private static MutableComponent prefix() {
        return Component.literal("[Cristal] ").withStyle(ChatFormatting.DARK_PURPLE);
    }

    private static void broadcast(MinecraftServer server, Component message) {
        Component line = prefix().append(message);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(line);
        }
    }

    private static void sound(MinecraftServer server, SoundEvent sound, float volume, float pitch) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound),
                    SoundSource.MASTER, player.getX(), player.getY(), player.getZ(), volume, pitch,
                    player.getRandom().nextLong()));
        }
    }

    /** « 2 min », « 30 s ». */
    static String clock(int seconds) {
        if (seconds >= 60 && seconds % 60 == 0) {
            return seconds / 60 + " min";
        }
        if (seconds >= 60) {
            return seconds / 60 + " min " + seconds % 60 + " s";
        }
        return seconds + " s";
    }

    /** L'etat pour les clients ; envoye quand il change (chaque seconde pendant un compte a rebours). */
    private static Sync snapshot(MinecraftServer server, Data data, long now) {
        MasteryConfig.Crystal config = MasteryConfig.crystal();
        MasteryConfig.Event event = data.phase() == ACTIVE ? config.event(data.event()) : null;
        int remaining = data.until() <= 0L ? 0 : (int) Math.max(0L, (data.until() - now + 999L) / 1000L);
        int total = switch (data.phase()) {
            case OVERCHARGE -> config.countdown();
            case ACTIVE -> event == null ? remaining : event.duration() * 60;
            case COOLDOWN -> config.cooldown() * 60;
            default -> 0;
        };
        return new Sync(data.phase(), (int) Math.floor(data.charge()), target(server), event == null ? "" : event.id(),
                event == null ? "" : event.name(), event == null ? "" : event.description(),
                event == null ? 0xFFC38BFF : event.color(), remaining, Math.max(remaining, total), data.today(),
                config.maxPerDay(), window(config));
    }

    private static void sync(MinecraftServer server, Data data, long now, boolean force) {
        Sync next = snapshot(server, data, now);
        if (!force && next.equals(sent)) {
            return;
        }
        sent = next;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, next);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            MinecraftServer server = player.level().getServer();
            PacketDistributor.sendToPlayer(player, snapshot(server, data(server), System.currentTimeMillis()));
        }
    }

    /** Au demarrage, l'arbre et le cristal lus ({@link Mastery#onServerStarted}) : l'evenement en cours reprend. */
    static void started(MinecraftServer server) {
        Data data = data(server);
        active = data.phase() == ACTIVE ? MasteryConfig.crystal().event(data.event()) : null;
        lastAnnounced = Integer.MAX_VALUE;
        lastReminder = System.currentTimeMillis();
        sent = null;
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        active = null;
        sent = null;
    }

    @SubscribeEvent
    public static void onRegister(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Sync.TYPE, Sync.STREAM_CODEC);
    }

    /**
     * Le cristal, pour le HUD : sa phase, sa charge et sa cible, l'evenement eveille, les secondes
     * avant la fin de la phase et sa duree, les eveils du jour, et s'il est dans ses heures d'eveil.
     */
    public record Sync(int phase, int charge, int target, String event, String name, String description, int color,
                       int remaining, int total, int today, int maxPerDay, boolean window)
            implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(Identifier.fromNamespaceAndPath("palamod", "yggdrasil_crystal"));
        public static final StreamCodec<ByteBuf, Sync> STREAM_CODEC = StreamCodec.of(
                (buffer, sync) -> {
                    FriendlyByteBuf out = new FriendlyByteBuf(buffer);
                    out.writeVarInt(sync.phase());
                    out.writeVarInt(sync.charge());
                    out.writeVarInt(sync.target());
                    out.writeUtf(sync.event(), 64);
                    out.writeUtf(sync.name(), 128);
                    out.writeUtf(sync.description(), 256);
                    out.writeInt(sync.color());
                    out.writeVarInt(sync.remaining());
                    out.writeVarInt(sync.total());
                    out.writeVarInt(sync.today());
                    out.writeVarInt(sync.maxPerDay());
                    out.writeBoolean(sync.window());
                },
                buffer -> {
                    FriendlyByteBuf in = new FriendlyByteBuf(buffer);
                    return new Sync(in.readVarInt(), in.readVarInt(), in.readVarInt(), in.readUtf(64), in.readUtf(128),
                            in.readUtf(256), in.readInt(), in.readVarInt(), in.readVarInt(), in.readVarInt(),
                            in.readVarInt(), in.readBoolean());
                });

        public static final Sync NONE = new Sync(CHARGING, 0, 1, "", "", "", 0xFFC38BFF, 0, 0, 0, 0, false);

        @Override
        public Type<Sync> type() {
            return TYPE;
        }
    }
}
