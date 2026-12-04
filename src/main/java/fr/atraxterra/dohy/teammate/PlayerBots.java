package fr.atraxterra.dohy.teammate;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.faction.absence.AbsenceData;
import fr.atraxterra.dohy.faction.garrison.GarrisonSoldier;
import fr.atraxterra.dohy.util.Plural;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Les coequipiers (le bot joueur) : leur carnet, leur connexion et leur deconnexion, et ce qui
 * les relie au reste du jeu (les claims de leur proprietaire, sa protection, le rapport d'absence,
 * ce qu'ils ramassent). Un coequipier reste connecte quand son proprietaire part, et revient seul
 * au demarrage du serveur : c'est le remplacant AFK.
 */
@EventBusSubscriber
public final class PlayerBots {

    /** Un coequipier par joueur. */
    public static final int MAX_PER_PLAYER = 1;
    /**
     * Le « client » d'un coequipier : la plus petite distance de vue (le serveur charge de toute
     * facon autour de lui a sa propre distance, comme pour un joueur), toutes les couches du skin.
     */
    static final ClientInformation INFORMATION = new ClientInformation("fr_fr", 2, ChatVisiblity.FULL, true, 0x7F,
            HumanoidArm.RIGHT, false, true, ParticleStatus.MINIMAL);

    /** Au demarrage, les coequipiers reviennent cinq secondes apres le monde. */
    private static int startDelay = -1;
    /** Le bonjour au proprietaire qui revient, quelques secondes apres sa connexion. */
    private static final Map<UUID, Integer> GREETINGS = new HashMap<>();
    /** Ce qui attend quelques ticks : la reponse a un message du chat vient apres lui. */
    private static final List<Later> LATER = new ArrayList<>();

    private static final class Later {
        private int ticks;
        private final Runnable task;

        private Later(int ticks, Runnable task) {
            this.ticks = ticks;
            this.task = task;
        }
    }

    private PlayerBots() {
    }

    // -- Le carnet -------------------------------------------------------------------------------------

    static BotBook book(MinecraftServer server) {
        return server.overworld().getData(DoHyTeammates.BOOK.get());
    }

    private static void write(MinecraftServer server, BotBook book) {
        server.overworld().setData(DoHyTeammates.BOOK.get(), book);
    }

    static void save(MinecraftServer server, BotRecord record) {
        write(server, book(server).with(record));
    }

    static void forget(MinecraftServer server, UUID id) {
        write(server, book(server).without(id));
    }

    public static BotRecord record(MinecraftServer server, UUID id) {
        return book(server).find(id);
    }

    public static BotRecord of(ServerPlayer owner) {
        return book(owner.level().getServer()).ofOwner(owner.getUUID());
    }

    static void update(MinecraftServer server, UUID id, UnaryOperator<BotRecord> change) {
        write(server, book(server).update(id, change));
    }

    // -- Qui est qui -----------------------------------------------------------------------------------

    public static boolean isBot(Entity entity) {
        return entity instanceof BotPlayer;
    }

    /** Celui pour qui un joueur agit : son proprietaire pour un coequipier, lui-meme sinon. */
    public static UUID actor(Player player) {
        return player instanceof BotPlayer bot ? bot.owner() : player.getUUID();
    }

    static ServerPlayer ownerOnline(MinecraftServer server, BotRecord record) {
        ServerPlayer player = server.getPlayerList().getPlayer(record.owner());
        return player instanceof BotPlayer ? null : player;
    }

    /** Les joueurs, sans les coequipiers (la meme liste s'il n'y en a pas). */
    public static List<ServerPlayer> withoutBots(List<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            if (player instanceof BotPlayer) {
                List<ServerPlayer> real = new ArrayList<>(players.size());
                for (ServerPlayer other : players) {
                    if (!(other instanceof BotPlayer)) {
                        real.add(other);
                    }
                }
                return real;
            }
        }
        return players;
    }

    public static BotPlayer online(MinecraftServer server, BotRecord record) {
        return server.getPlayerList().getPlayer(record.id()) instanceof BotPlayer bot ? bot : null;
    }

    // -- Ce qu'il fait ---------------------------------------------------------------------------------

    static void count(BotPlayer bot, UnaryOperator<BotStats> change) {
        update(bot.level().getServer(), bot.getUUID(), record -> record.withStats(change.apply(record.stats())));
    }

    /** Il parle dans le chat, comme un joueur : « <Gaston> ... ». */
    static void say(BotPlayer bot, String text) {
        say(bot, Component.literal(text));
    }

    /** Une phrase avec des noms d'objets traduits : chacun la lit dans sa langue. */
    static void say(BotPlayer bot, Component text) {
        bot.level().getServer().getPlayerList().broadcastSystemMessage(Component.translatable("chat.type.text",
                bot.getDisplayName(), text), false);
    }

    /** Apres trois KO : il attend a l'abri, a son poste. */
    static void shelter(BotPlayer bot, GlobalPos pos) {
        update(bot.level().getServer(), bot.getUUID(), record -> record.withOrder(BotOrder.POST, Optional.of(pos),
                record.postYaw(), AfkAction.NONE));
    }

    // -- Connexion et deconnexion ------------------------------------------------------------------------

    /** Son profil : son nom, son UUID et, s'il en a un, le skin copie d'un compte Minecraft. */
    static GameProfile profile(BotRecord record) {
        PropertyMap properties = new PropertyMap(record.skin().map(skin -> ImmutableMultimap.of("textures",
                        skin.signature().isEmpty() ? new Property("textures", skin.value())
                                : new Property("textures", skin.value(), skin.signature())))
                .orElseGet(ImmutableMultimap::of));
        return new GameProfile(record.id(), record.name(), properties);
    }

    /**
     * Connecte un coequipier comme le serveur connecte un joueur : son fichier lu (sac, vie,
     * position), puis {@code placeNewPlayer}. Un endroit donne (sa premiere arrivee, un retour pres
     * de son proprietaire) passe avant la position enregistree.
     */
    static BotPlayer spawn(MinecraftServer server, BotRecord record, ServerLevel atLevel, Vec3 at, float yaw) {
        PlayerList list = server.getPlayerList();
        ServerPlayer present = list.getPlayer(record.id());
        if (present != null) {
            return present instanceof BotPlayer bot ? bot : null;
        }
        GameProfile profile = profile(record);
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(DoHy.LOGGER)) {
            Optional<ValueInput> input = list.loadPlayerData(new NameAndId(profile))
                    .map(tag -> TagValueInput.create(reporter, server.registryAccess(), tag));
            ServerPlayer.SavedPosition saved = input.flatMap(value -> value.read(ServerPlayer.SavedPosition.MAP_CODEC))
                    .orElse(ServerPlayer.SavedPosition.EMPTY);
            ServerLevel level = atLevel;
            Vec3 pos = at;
            float rotY = yaw;
            float rotX = 0.0f;
            if (level == null) {
                level = saved.dimension().map(server::getLevel).orElse(null);
                pos = saved.position().orElse(null);
                Vec2 rotation = saved.rotation().orElse(Vec2.ZERO);
                rotY = rotation.x;
                rotX = rotation.y;
            }
            if (level == null || pos == null) {
                ServerPlayer owner = ownerOnline(server, record);
                if (owner != null) {
                    level = owner.level();
                    BlockPos safe = BotWork.safeNear(level, owner.blockPosition(), 2);
                    pos = Vec3.atBottomCenterOf(safe != null ? safe : owner.blockPosition());
                } else {
                    level = server.overworld();
                    pos = Vec3.atBottomCenterOf(BotWork.worldSpawn(server));
                }
            }
            level.getChunk(Mth.floor(pos.x) >> 4, Mth.floor(pos.z) >> 4);
            BotPlayer bot = new BotPlayer(server, level, profile, INFORMATION, record.owner());
            input.ifPresent(bot::load);
            EventHooks.firePlayerLoadingEvent(bot, list, bot.getStringUUID());
            bot.snapTo(pos, rotY, rotX);
            list.placeNewPlayer(new BotConnection(), bot, new CommonListenerCookie(profile, 0, INFORMATION, false,
                    ConnectionType.NEOFORGE));
            bot.connection.markClientLoaded();
            DoHy.LOGGER.info("Coequipier {} connecte pour {} ({}, {} {} {})", record.name(), record.ownerName(),
                    level.dimension().identifier(), Mth.floor(pos.x), Mth.floor(pos.y), Mth.floor(pos.z));
            return bot;
        } catch (RuntimeException error) {
            DoHy.LOGGER.error("Coequipier {} : connexion impossible", record.name(), error);
            return null;
        }
    }

    /** Le deconnecte (il est sauvegarde comme un joueur qui part, et quitte la liste TAB). */
    static void disconnect(BotPlayer bot, String why) {
        if (bot.level().getServer().getPlayerList().getPlayer(bot.getUUID()) != bot) {
            return;
        }
        bot.connection.onDisconnect(new DisconnectionDetails(Component.literal(why)));
    }

    /**
     * Sa connexion a ete coupee ({@code /kick}, un renvoi) : il est renvoye pour de bon. L'arret
     * du serveur ne compte pas (il reviendra au prochain demarrage), ni une liste blanche
     * appliquee aux joueurs deja connectes : c'est le coequipier d'un joueur de la liste.
     */
    static void dropped(ServerPlayer player, Component reason) {
        if (!(player instanceof BotPlayer bot)) {
            return;
        }
        if (reason.getContents() instanceof TranslatableContents translatable
                && (translatable.getKey().equals("multiplayer.disconnect.server_shutdown")
                || translatable.getKey().equals("multiplayer.disconnect.not_whitelisted"))) {
            return;
        }
        MinecraftServer server = bot.level().getServer();
        server.execute(() -> {
            if (server.getPlayerList().getPlayer(bot.getUUID()) != bot) {
                return;
            }
            update(server, bot.getUUID(), record -> record.withActive(false));
            disconnect(bot, reason.getString());
        });
    }

    /** Le reconnecte la ou il est (un nouveau nom, un nouveau skin : c'est un nouveau profil). */
    static void reconnect(BotPlayer bot) {
        MinecraftServer server = bot.level().getServer();
        ServerLevel level = bot.level();
        Vec3 pos = bot.position();
        float yaw = bot.getYRot();
        disconnect(bot, "Se change");
        BotRecord record = record(server, bot.getUUID());
        if (record != null && record.active()) {
            spawn(server, record, level, pos, yaw);
        }
    }

    // -- Les evenements ----------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        startDelay = 100;
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        startDelay = -1;
        GREETINGS.clear();
        LATER.clear();
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (startDelay > 0 && --startDelay == 0) {
            for (BotRecord record : book(server).bots()) {
                if (record.active()) {
                    spawn(server, record, null, null, 0.0f);
                }
            }
        }
        if (!LATER.isEmpty()) {
            for (Later later : List.copyOf(LATER)) {
                if (--later.ticks <= 0) {
                    LATER.remove(later);
                    later.task.run();
                }
            }
        }
        if (!GREETINGS.isEmpty()) {
            Iterator<Map.Entry<UUID, Integer>> waiting = GREETINGS.entrySet().iterator();
            while (waiting.hasNext()) {
                Map.Entry<UUID, Integer> entry = waiting.next();
                if (entry.getValue() > 1) {
                    entry.setValue(entry.getValue() - 1);
                    continue;
                }
                waiting.remove();
                BotRecord record = record(server, entry.getKey());
                BotPlayer bot = record == null ? null : online(server, record);
                if (bot != null) {
                    bot.brain().say("Re " + record.ownerName() + " ! " + welcome(record), true);
                }
            }
        }
        // un coequipier raye du carnet (par un operateur) quitte le serveur
        if (server.getTickCount() % 200 == 0) {
            for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
                if (player instanceof BotPlayer bot && record(server, bot.getUUID()) == null) {
                    disconnect(bot, "Retire");
                }
            }
        }
    }

    private static String welcome(BotRecord record) {
        if (record.away().isEmpty()) {
            return "Je suis la.";
        }
        BotStats done = record.stats().since(record.away().get().stats());
        if (done.kills() == 0L && done.harvested() == 0L && done.fish() == 0L && done.trees() == 0L
                && done.ores() == 0L) {
            return "Rien a signaler.";
        }
        return "Pendant ton absence : " + String.join(", ", summary(done)) + ".";
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof BotPlayer) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        BotRecord mine = book(server).ofOwner(player.getUUID());
        if (mine == null) {
            return;
        }
        String name = player.getGameProfile().name();
        if (!mine.ownerName().equals(name)) {
            update(server, mine.id(), record -> record.withOwnerName(name));
        }
        if (mine.active()) {
            // avant le rapport d'absence (trois secondes), qui consomme le releve
            GREETINGS.put(mine.id(), 40);
        }
    }

    /** Le proprietaire part : on note ce que son coequipier a fait, pour le rapport d'absence. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof BotPlayer) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        BotRecord mine = book(server).ofOwner(player.getUUID());
        if (mine == null) {
            return;
        }
        update(server, mine.id(), record -> record.withAway(Optional.of(new BotRecord.Away(record.stats(),
                System.currentTimeMillis()))));
        BotPlayer bot = online(server, mine);
        if (bot != null) {
            bot.brain().say("A plus tard " + player.getGameProfile().name() + ", je reste connecte.", true);
        }
    }

    /**
     * « Gaston, suis-moi », « Gaston, ca va ? » : un message qui commence par son nom est pour lui.
     * Seul en ligne avec lui, on lui parle aussi sans son nom : il repond a ce qu'il comprend (une
     * question, la petite conversation), jamais a un ordre.
     */
    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (player instanceof BotPlayer) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        BotRecord mine = book(server).ofOwner(player.getUUID());
        if (mine == null || !mine.active()) {
            return;
        }
        String raw = event.getRawText().trim();
        String text = plain(raw);
        String name = plain(mine.name());
        boolean named = text.startsWith(name) && (text.length() == name.length()
                || !Character.isLetterOrDigit(text.charAt(name.length())));
        if (!named) {
            if (online(server, mine) != null && alone(server)) {
                server.execute(() -> LATER.add(new Later(10, () -> BotOrders.overheard(player, mine.id(), raw))));
            }
            return;
        }
        String rest = text.substring(name.length()).replaceFirst("^[\\s,:;!.?-]+", "");
        String said = raw.substring(Math.min(raw.length(), name.length())).replaceFirst("^[\\s,:;!.?-]+", "");
        // une demi-seconde : la reponse s'affiche apres le message du joueur
        server.execute(() -> LATER.add(new Later(10, () -> BotOrders.chat(player, mine.id(), rest, said))));
    }

    /** Le seul vrai joueur en ligne (les coequipiers ne comptent pas) : personne d'autre a qui parler. */
    private static boolean alone(MinecraftServer server) {
        int people = 0;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!(player instanceof BotPlayer)) {
                people++;
            }
        }
        return people == 1;
    }

    private static final Pattern WHISPER = Pattern.compile("^/?(?:msg|tell|w|whisper)\\s+(\\S+)\\s+(.+)$",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** « /msg Gaston ca va ? » : il comprend de meme, et repond en prive. */
    @SubscribeEvent
    public static void onCommand(CommandEvent event) {
        CommandSourceStack source = event.getParseResults().getContext().getSource();
        if (!(source.getEntity() instanceof ServerPlayer player) || player instanceof BotPlayer) {
            return;
        }
        Matcher whisper = WHISPER.matcher(event.getParseResults().getReader().getString().trim());
        if (!whisper.matches()) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        BotRecord mine = book(server).ofOwner(player.getUUID());
        if (mine == null || !mine.active() || !mine.name().equalsIgnoreCase(whisper.group(1))) {
            return;
        }
        String raw = whisper.group(2).trim();
        server.execute(() -> LATER.add(new Later(10, () -> BotOrders.whisper(player, mine.id(), raw))));
    }

    /** Ce qu'il casse va dans son sac (la recolte, ce qu'il mine) ; le reste tombe, comme d'habitude. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof BotPlayer bot) || event.isCanceled()) {
            return;
        }
        Iterator<ItemEntity> drops = event.getDrops().iterator();
        while (drops.hasNext()) {
            ItemStack stack = drops.next().getItem();
            bot.getInventory().add(stack);
            if (stack.isEmpty()) {
                drops.remove();
            }
        }
        // un diamant dans sa mine : il le dit
        bot.brain().remarks().found(bot.brain().record(), event.getState());
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof BotPlayer bot && !(event.getEntity() instanceof Player)) {
            count(bot, BotStats::kill);
            bot.brain().remarks().slain(bot.brain().record(), event.getEntity());
        }
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof BotPlayer)) {
            BotPlayer bot = mineOnline(player);
            if (bot != null) {
                bot.brain().remarks().ownerDied(bot.brain().record(), player);
            }
        }
    }

    /** Ce qui tombe a la mort de son proprietaire (rien s'il garde son inventaire) : il va le chercher. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof BotPlayer)
                && !event.getDrops().isEmpty()) {
            BotPlayer bot = mineOnline(player);
            if (bot != null) {
                bot.brain().recover(player, List.copyOf(event.getDrops()));
            }
        }
    }

    /** Les affaires de son proprietaire, il ne les ramasse pas comme le reste : il les prend a part. */
    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (event.getPlayer() instanceof BotPlayer && BotRecover.tracked(event.getItemEntity())) {
            event.setCanPickup(TriState.FALSE);
        }
    }

    /** Son proprietaire revient a la vie. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered() && event.getEntity() instanceof ServerPlayer player
                && !(player instanceof BotPlayer)) {
            BotPlayer bot = mineOnline(player);
            if (bot != null) {
                bot.brain().remarks().ownerBack(bot.brain().record());
            }
        }
    }

    /** Un progres de son proprietaire, de ceux que le chat annonce : il le felicite. */
    @SubscribeEvent
    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof BotPlayer) {
            return;
        }
        BotPlayer bot = mineOnline(player);
        if (bot == null) {
            return;
        }
        event.getAdvancement().value().display().ifPresent(display -> {
            if (display.shouldAnnounceChat() && !display.isHidden()) {
                bot.brain().remarks().advancement(bot.brain().record(), display.getTitle());
            }
        });
    }

    /** Le coequipier connecte de ce joueur (null sans). */
    static BotPlayer mineOnline(ServerPlayer owner) {
        MinecraftServer server = owner.level().getServer();
        BotRecord mine = book(server).ofOwner(owner.getUUID());
        return mine == null || !mine.active() ? null : online(server, mine);
    }

    /** Un coequipier ne blesse ni son proprietaire, ni ses animaux, ni ses soldats, ni un autre coequipier. */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof BotPlayer bot)) {
            return;
        }
        LivingEntity victim = event.getEntity();
        boolean friend = victim.getUUID().equals(bot.owner()) || victim instanceof BotPlayer
                || (victim instanceof GarrisonSoldier soldier && bot.owner().equals(soldier.owner()));
        if (!friend && victim instanceof TamableAnimal tame && tame.isTame()) {
            LivingEntity master = tame.getOwner();
            friend = master != null && master.getUUID().equals(bot.owner());
        }
        if (friend) {
            event.setCanceled(true);
        }
    }

    // -- Le rapport d'absence --------------------------------------------------------------------------

    /** Ce qu'a fait le coequipier pendant l'absence de son proprietaire (une carte du rapport). */
    public static List<AbsenceData.Line> absence(ServerPlayer owner, long leftAt) {
        MinecraftServer server = owner.level().getServer();
        BotRecord record = book(server).ofOwner(owner.getUUID());
        if (record == null || record.away().isEmpty()) {
            return List.of();
        }
        BotStats done = record.stats().since(record.away().get().stats());
        if (!record.active() && done.isEmpty()) {
            return List.of();
        }
        List<String> lines = summary(done);
        if (lines.isEmpty()) {
            lines = List.of(record.active() ? "Connecte, rien a signaler" : "Renvoye");
        }
        return List.of(new AbsenceData.Line(BuiltInRegistries.ITEM.getKey(Items.PLAYER_HEAD), record.name(), lines,
                0xFF55FF55, "teammate"));
    }

    static List<String> summary(BotStats done) {
        List<String> lines = new ArrayList<>();
        if (done.kills() > 0L) {
            lines.add(Plural.of(done.kills(), "monstre vaincu", "monstres vaincus"));
        }
        if (done.harvested() > 0L) {
            lines.add(Plural.of(done.harvested(), "recolte", "recoltes"));
        }
        if (done.trees() > 0L) {
            lines.add(Plural.of(done.trees(), "arbre abattu", "arbres abattus"));
        }
        if (done.ores() > 0L) {
            lines.add(Plural.of(done.ores(), "minerai", "minerais"));
        }
        if (done.fish() > 0L) {
            lines.add(Plural.of(done.fish(), "prise", "prises") + " a la peche");
        }
        if (done.stored() > 0L) {
            lines.add(Plural.of(done.stored(), "objet range", "objets ranges"));
        }
        if (done.knockouts() > 0L) {
            lines.add(done.knockouts() + " KO");
        }
        return lines;
    }

    // -- Les mots ------------------------------------------------------------------------------------------

    /** En minuscules et sans accents : « Gaston, Recolte ! » (accents compris) devient « gaston, recolte ! ». */
    static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .trim();
    }
}
