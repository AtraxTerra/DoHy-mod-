package fr.atraxterra.dohy.palamod.yggdrasil;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.jobboss.JobBossApi;
import fr.atraxterra.dohy.palamod.dungeon.Dungeon;
import fr.atraxterra.dohy.palamod.dungeon.DungeonManager;
import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.util.MoneyFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * L'arbre des maitrises d'Yggdrasil ({@code YggdrasilPlayerData}, {@code YggdrasilNodeManager}) : des
 * gemmes d'arcanium, des noeuds a debloquer, leurs bonus, et la reinitialisation qui rend toutes les
 * gemmes depensees.
 *
 * <p>Les gemmes viennent de la progression deja faite : une tous les cinq niveaux de metier, une tous
 * les dix paliers de donjon conquis, deux par gardien vaincu (les dix premieres victoires de chaque
 * metier), et la pluie d'arcanium du cristal. Ce qui est du est compte a la connexion, puis toutes
 * les cinq secondes : un joueur qui avait deja progresse avant Yggdrasil recoit ses gemmes d'un
 * coup, et rien n'est jamais repris.
 *
 * <p>On ne debloque qu'a l'Atelier des maitrises ({@link YggdrasilSeatBlock}), un joueur a la fois ;
 * {@code /maitrises} et le menu montrent l'arbre en lecture seule. Les maitrises ne verrouillent
 * rien de ce qui existait : elles ajoutent des bonus ({@link #value}).
 */
@EventBusSubscriber
public final class Mastery {

    /** Toutes les cinq secondes : les gemmes dues. */
    private static final int REFRESH_TICKS = 100;
    /** Au-dela, l'atelier lache le joueur. */
    static final double SEAT_REACH = 8.0d;

    /** Les cles des bonus d'XP, une par metier (sans concatenation a chaque gain d'XP). */
    private static final Map<Job, String> XP_KEYS = new EnumMap<>(Job.class);

    static {
        for (Job job : Job.values()) {
            XP_KEYS.put(job, "job_xp." + job.key());
        }
    }

    /** L'atelier ou chaque joueur a ouvert l'arbre ; absent : lecture seule. */
    private static final Map<UUID, BlockPos> SESSIONS = new ConcurrentHashMap<>();

    /**
     * L'arbre d'un joueur.
     *
     * @param gems     les gemmes a depenser
     * @param spent    les gemmes dans l'arbre (rendues a la reinitialisation)
     * @param fed      les gemmes qui ont deja charge le cristal : chacune ne le charge qu'une fois
     * @param earned   les gemmes deja comptees pour la progression (niveaux, donjons, gardiens)
     * @param resets   les reinitialisations faites
     * @param unlocked les noeuds debloques, dans l'ordre
     */
    public record State(int gems, int spent, int fed, int earned, int resets, List<String> unlocked) {
        public static final State NONE = new State(0, 0, 0, 0, 0, List.of());
        public static final MapCodec<State> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.INT.optionalFieldOf("gems", 0).forGetter(State::gems),
                Codec.INT.optionalFieldOf("spent", 0).forGetter(State::spent),
                Codec.INT.optionalFieldOf("fed", 0).forGetter(State::fed),
                Codec.INT.optionalFieldOf("earned", 0).forGetter(State::earned),
                Codec.INT.optionalFieldOf("resets", 0).forGetter(State::resets),
                Codec.STRING.listOf().optionalFieldOf("unlocked", List.of()).forGetter(State::unlocked)
        ).apply(instance, State::new));

        public boolean has(String id) {
            return unlocked.contains(id);
        }

        State withGems(int value) {
            return new State(Math.max(0, value), spent, fed, earned, resets, unlocked);
        }
    }

    /** Pourquoi un noeud ne se debloque pas ; {@code null} : il se debloque. */
    public enum Refusal {
        UNLOCKED("Maitrise deja acquise"),
        PARENTS("Debloque d'abord"),
        REQUIREMENTS("Prerequis non remplis"),
        GEMS("Gemmes manquantes"),
        UNKNOWN("Maitrise inconnue");

        private final String label;

        Refusal(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private Mastery() {
    }

    public static State state(ServerPlayer player) {
        return player.getData(PalaYggdrasil.MASTERY.get());
    }

    private static void save(ServerPlayer player, State state) {
        player.setData(PalaYggdrasil.MASTERY.get(), state);
    }

    // -- Les bonus -------------------------------------------------------------------------------

    /** La somme d'une valeur sur les noeuds debloques ({@code job_xp.miner}, {@code contract.money}...). */
    public static double value(ServerPlayer player, String key) {
        List<String> unlocked = state(player).unlocked();
        double total = 0.0d;
        for (String id : unlocked) {
            MasteryConfig.Node node = MasteryConfig.node(id);
            if (node != null) {
                total += node.value(key);
            }
        }
        return total;
    }

    /** Le bonus d'XP de ce metier : 0,05 pour +5 %. */
    public static double jobXp(ServerPlayer player, Job job) {
        return value(player, XP_KEYS.get(job));
    }

    /** Le bonus sur l'argent des contrats. */
    public static double contractMoney(ServerPlayer player) {
        return value(player, "contract.money");
    }

    /** Le bonus sur la recompense du jour du spawn. */
    public static double dailyMoney(ServerPlayer player) {
        return value(player, "daily.money");
    }

    /** Le bonus de vitesse de pousse au pot du botaniste. */
    public static double botanistGrowth(ServerPlayer player) {
        return value(player, "botanist.growth");
    }

    /** Les points de chance de mutation en plus. */
    public static double botanistMutation(ServerPlayer player) {
        return value(player, "botanist.mutation");
    }

    /** Les bonus actifs, une ligne chacun (« +6 % d'XP de Mineur »), dans l'ordre des metiers. */
    public static List<String> summary(ServerPlayer player) {
        Map<String, Double> totals = new LinkedHashMap<>();
        for (Job job : Job.values()) {
            totals.put(XP_KEYS.get(job), 0.0d);
        }
        totals.put("contract.money", 0.0d);
        totals.put("daily.money", 0.0d);
        totals.put("botanist.growth", 0.0d);
        totals.put("botanist.mutation", 0.0d);
        for (String id : state(player).unlocked()) {
            MasteryConfig.Node node = MasteryConfig.node(id);
            if (node == null) {
                continue;
            }
            for (Map.Entry<String, Double> entry : node.values().entrySet()) {
                totals.merge(entry.getKey(), entry.getValue(), Double::sum);
            }
        }
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, Double> entry : totals.entrySet()) {
            if (entry.getValue() > 1.0e-6d) {
                lines.add(describe(entry.getKey(), entry.getValue()));
            }
        }
        return lines;
    }

    /** « +6 % d'XP de Mineur » : une valeur en clair. */
    public static String describe(String key, double value) {
        long percent = Math.round(value * 100.0d);
        if (key.startsWith("job_xp.")) {
            Job job = Job.byKey(key.substring("job_xp.".length()));
            String name = job == null ? key.substring(7) : job.display();
            // « d'XP d'Alchimiste », « d'XP de Mineur ».
            boolean vowel = !name.isEmpty() && "AEIOUYaeiouy".indexOf(name.charAt(0)) >= 0;
            return "+" + percent + " % d'XP " + (vowel ? "d'" : "de ") + name;
        }
        return switch (key) {
            case "contract.money" -> "+" + percent + " % d'argent des contrats";
            case "daily.money" -> "+" + percent + " % sur la recompense du jour";
            case "botanist.growth" -> "+" + percent + " % de pousse au pot";
            case "botanist.mutation" -> "+" + percent + (percent > 1 ? " points" : " point") + " de mutation";
            default -> key + " +" + percent + " %";
        };
    }

    // -- Les gemmes ------------------------------------------------------------------------------

    /** Les gemmes que vaut la progression du joueur. */
    public static int entitled(ServerPlayer player) {
        MasteryConfig.Gems gems = MasteryConfig.gems();
        int total = 0;
        if (gems.levelsPerGem() > 0) {
            total += JobApi.totalLevels(player) / gems.levelsPerGem();
        }
        if (gems.paliersPerGem() > 0) {
            int paliers = 0;
            for (Dungeon dungeon : Dungeon.values()) {
                paliers += DungeonManager.conquered(player, dungeon);
            }
            total += paliers / gems.paliersPerGem();
        }
        if (gems.bossGems() > 0) {
            int victories = 0;
            for (Job job : Job.values()) {
                victories += Math.min(gems.bossVictories(), JobBossApi.data(player).guardian(job).kills());
            }
            total += victories * gems.bossGems();
        }
        return total;
    }

    /** Les gemmes dues pour la progression : creditees, annoncees. Rend le nombre de gemmes gagnees. */
    public static int refresh(ServerPlayer player) {
        State state = state(player);
        int entitled = entitled(player);
        if (entitled <= state.earned()) {
            return 0;
        }
        int gained = entitled - state.earned();
        State next = new State(state.gems() + gained, state.spent(), state.fed(), entitled, state.resets(),
                state.unlocked());
        save(player, next);
        player.sendSystemMessage(prefix().append(Component.literal("+" + gained + (gained > 1
                ? " gemmes d'arcanium" : " gemme d'arcanium") + " pour ta progression. Tu en as " + next.gems()
                + " : /maitrises").withStyle(ChatFormatting.LIGHT_PURPLE)));
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                1.0f, 1.2f);
        if (UiNet.isOpen(player, MasteryView.ID)) {
            show(player);
        }
        return gained;
    }

    /** Des gemmes en cadeau (pluie d'arcanium, commande) : elles ne touchent pas au compte de progression. */
    public static void give(ServerPlayer player, int amount, String why) {
        if (amount == 0) {
            return;
        }
        State state = state(player);
        save(player, state.withGems(state.gems() + amount));
        if (amount > 0) {
            player.sendSystemMessage(prefix().append(Component.literal("+" + amount + (amount > 1
                    ? " gemmes d'arcanium" : " gemme d'arcanium") + " (" + why + "). Tu en as " + state(player).gems()
                    + ".").withStyle(ChatFormatting.LIGHT_PURPLE)));
        }
        if (UiNet.isOpen(player, MasteryView.ID)) {
            show(player);
        }
    }

    // -- Debloquer et reinitialiser ----------------------------------------------------------------

    /** Pourquoi ce noeud ne se debloque pas, ou {@code null}. */
    public static Refusal refusal(ServerPlayer player, MasteryConfig.Node node) {
        if (node == null) {
            return Refusal.UNKNOWN;
        }
        State state = state(player);
        if (state.has(node.id())) {
            return Refusal.UNLOCKED;
        }
        if (!parentsMet(state, node)) {
            return Refusal.PARENTS;
        }
        if (!requirementsMet(player, node)) {
            return Refusal.REQUIREMENTS;
        }
        if (state.gems() < node.price()) {
            return Refusal.GEMS;
        }
        return null;
    }

    /** Un parent debloque suffit ; sans parent, le noeud part du coeur. */
    static boolean parentsMet(State state, MasteryConfig.Node node) {
        if (node.parents().isEmpty()) {
            return true;
        }
        for (String parent : node.parents()) {
            if (state.has(parent)) {
                return true;
            }
        }
        return false;
    }

    static boolean requirementsMet(ServerPlayer player, MasteryConfig.Node node) {
        for (MasteryConfig.Requirement requirement : node.requirements()) {
            if (!JobApi.meets(player, requirement.job(), requirement.level())) {
                return false;
            }
        }
        return true;
    }

    /** Debloque un noeud a l'atelier : les gemmes partent, une part charge le cristal. */
    static void unlock(ServerPlayer player, String id) {
        MasteryConfig.Node node = MasteryConfig.node(id);
        Refusal refusal = refusal(player, node);
        if (refusal != null) {
            refuse(player, refusal == Refusal.PARENTS ? "Debloque d'abord " + parentNames(node)
                    : refusal.label());
            show(player);
            return;
        }
        State state = state(player);
        // Chaque gemme ne charge le cristal qu'une fois : celles rendues par une reinitialisation, non.
        int fresh = Math.max(0, state.gems() + state.spent() - state.fed());
        int feed = Math.min(node.price(), fresh);
        List<String> unlocked = new ArrayList<>(state.unlocked());
        unlocked.add(node.id());
        save(player, new State(state.gems() - node.price(), state.spent() + node.price(), state.fed() + feed,
                state.earned(), state.resets(), List.copyOf(unlocked)));
        if (feed > 0) {
            Crystal.feed(player.level().getServer(), feed);
        }
        MasteryConfig.Branch branch = MasteryConfig.branchOf(node.id());
        player.sendSystemMessage(prefix().append(Component.literal("Maitrise acquise : ").withStyle(ChatFormatting.GREEN))
                .append(Component.literal(node.name()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" (" + node.description().replaceAll("\\.$", "") + ")")
                        .withStyle(ChatFormatting.GRAY)));
        BlockPos seat = SESSIONS.get(player.getUUID());
        if (player.level() instanceof ServerLevel level && seat != null) {
            level.playSound(null, seat, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0f,
                    node.tier() >= 5 ? 0.7f : 1.0f + 0.05f * node.tier());
            level.sendParticles(node.tier() >= 4 ? ParticleTypes.END_ROD : ParticleTypes.ENCHANT,
                    seat.getX() + 0.5d, seat.getY() + 1.4d, seat.getZ() + 0.5d, node.tier() >= 4 ? 24 : 30, 0.4d,
                    0.3d, 0.4d, node.tier() >= 4 ? 0.06d : 0.6d);
            if (level.getBlockEntity(seat) instanceof YggdrasilSeatBlockEntity bench) {
                bench.pulse();
            }
        }
        if (node.tier() >= 5 && branch != null) {
            // Une maitrise de cinquieme palier s'annonce au serveur.
            Component broadcast = prefix().append(Component.literal(player.getGameProfile().name())
                            .withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" devient " + node.name() + " (" + branch.name() + ").")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
            for (ServerPlayer other : player.level().getServer().getPlayerList().getPlayers()) {
                if (other != player) {
                    other.sendSystemMessage(broadcast);
                }
            }
        }
        show(player);
    }

    /** « Filon clair ou Contrats de la mine ». */
    static String parentNames(MasteryConfig.Node node) {
        if (node == null) {
            return "";
        }
        List<String> names = new ArrayList<>();
        for (String parent : node.parents()) {
            MasteryConfig.Node found = MasteryConfig.node(parent);
            names.add(found == null ? parent : found.name());
        }
        return String.join(" ou ", names);
    }

    /** Le prix de la prochaine reinitialisation. */
    public static long resetPrice(ServerPlayer player) {
        return MasteryConfig.reset().priceAfter(state(player).resets());
    }

    /** Pourquoi la reinitialisation est refusee, ou {@code null}. */
    static String resetRefusal(ServerPlayer player) {
        State state = state(player);
        if (state.unlocked().isEmpty()) {
            return "Aucune maitrise a reinitialiser";
        }
        int limit = MasteryConfig.reset().limit();
        if (limit > 0 && state.resets() >= limit) {
            return "Limite de " + limit + (limit > 1 ? " reinitialisations atteinte" : " reinitialisation atteinte");
        }
        long price = resetPrice(player);
        if (price > 0 && Economy.balance(player) < price) {
            return "Il te faut " + MoneyFormat.exact(price) + " $";
        }
        return null;
    }

    /** Reinitialise l'arbre : toutes les gemmes depensees reviennent. */
    static void reset(ServerPlayer player) {
        String refusal = resetRefusal(player);
        if (refusal != null) {
            refuse(player, refusal);
            show(player);
            return;
        }
        long price = resetPrice(player);
        if (price > 0 && !Economy.tryDebit(player, price)) {
            refuse(player, "Il te faut " + MoneyFormat.exact(price) + " $");
            show(player);
            return;
        }
        State state = state(player);
        int refunded = state.spent();
        save(player, new State(state.gems() + refunded, 0, state.fed(), state.earned(), state.resets() + 1, List.of()));
        player.sendSystemMessage(prefix().append(Component.literal("Arbre reinitialise : " + refunded
                + (refunded > 1 ? " gemmes rendues" : " gemme rendue") + (price > 0 ? " pour " + MoneyFormat.exact(price)
                + " $" : "") + ". Une nouvelle voie t'attend.").withStyle(ChatFormatting.AQUA)));
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS,
                1.0f, 0.8f);
        show(player);
    }

    // -- L'ecran ---------------------------------------------------------------------------------

    /** L'arbre, ouvert a un atelier : on peut y debloquer. */
    public static void openAtSeat(ServerPlayer player, BlockPos seat) {
        SESSIONS.put(player.getUUID(), seat.immutable());
        refresh(player);
        show(player);
    }

    /** L'arbre en lecture seule ({@code /maitrises}, le menu). */
    public static void openReadOnly(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
        refresh(player);
        show(player);
    }

    /** L'atelier qui tient ce joueur, s'il est toujours la, et toujours a lui. */
    static YggdrasilSeatBlockEntity seatOf(ServerPlayer player) {
        BlockPos pos = SESSIONS.get(player.getUUID());
        if (pos == null || !(player.level().getBlockEntity(pos) instanceof YggdrasilSeatBlockEntity seat)
                || !player.getUUID().equals(seat.user())
                || player.distanceToSqr(pos.getX() + 0.5d, pos.getY() + 0.5d, pos.getZ() + 0.5d)
                > SEAT_REACH * SEAT_REACH) {
            return null;
        }
        return seat;
    }

    /** L'atelier a lache le joueur : l'arbre repasse en lecture seule s'il est encore ouvert. */
    static void released(ServerPlayer player, BlockPos seat) {
        if (seat.equals(SESSIONS.get(player.getUUID()))) {
            SESSIONS.remove(player.getUUID());
            if (UiNet.isOpen(player, MasteryView.ID)) {
                show(player);
            }
        }
    }

    /** La vue, a jour. */
    public static void show(ServerPlayer player) {
        State state = state(player);
        boolean atelier = seatOf(player) != null;
        List<MasteryView.Branch> branches = new ArrayList<>();
        for (MasteryConfig.Branch branch : MasteryConfig.branches()) {
            List<MasteryView.Node> nodes = new ArrayList<>();
            for (MasteryConfig.Node node : branch.nodes()) {
                int flags = 0;
                if (state.has(node.id())) {
                    flags |= MasteryView.UNLOCKED;
                }
                if (parentsMet(state, node)) {
                    flags |= MasteryView.PARENTS;
                }
                if (requirementsMet(player, node)) {
                    flags |= MasteryView.REQUIREMENTS;
                }
                List<String> requirements = new ArrayList<>();
                for (MasteryConfig.Requirement requirement : node.requirements()) {
                    requirements.add(requirement.job().display() + " niveau " + requirement.level());
                }
                nodes.add(new MasteryView.Node(node.id(), node.name(), description(node),
                        MasteryConfig.icon(node.icon()), node.tier(), node.x(), node.y(), node.price(),
                        List.copyOf(node.parents()), List.copyOf(requirements), flags));
            }
            branches.add(new MasteryView.Branch(branch.id(), branch.name(), branch.color(),
                    MasteryConfig.icon(branch.icon()), List.copyOf(nodes)));
        }
        MasteryConfig.Reset reset = MasteryConfig.reset();
        MasteryConfig.Core core = MasteryConfig.core();
        UiNet.show(player, new MasteryView(atelier, state.gems(), state.spent(), state.resets(), reset.limit(),
                resetPrice(player), core.name(), MasteryConfig.icon(core.icon()), summary(player),
                List.copyOf(branches)));
        if (!atelier) {
            SESSIONS.remove(player.getUUID());
        }
    }

    /** La description d'un noeud, et les recettes de la Fonderie ancestrale qu'il ouvre. */
    static String description(MasteryConfig.Node node) {
        List<String> recipes = fr.atraxterra.dohy.palamod.foundry.FoundryConfig.unlockedBy(node.id());
        if (recipes.isEmpty()) {
            return node.description();
        }
        String opens = "Ouvre a la Fonderie ancestrale : " + String.join(", ", recipes) + ".";
        return node.description().isEmpty() ? opens : node.description() + " " + opens;
    }

    /** Une action de l'ecran : « unlock » (le noeud en argument) ou « reset ». */
    public static void handle(ServerPlayer player, UiNet.Action action) {
        if (!"unlock".equals(action.verb()) && !"reset".equals(action.verb())) {
            return;
        }
        if (seatOf(player) == null) {
            refuse(player, "Rends-toi a l'Atelier des maitrises, au spawn");
            show(player);
            return;
        }
        if ("unlock".equals(action.verb())) {
            unlock(player, action.argument());
        } else {
            reset(player);
        }
    }

    static MutableComponent prefix() {
        return Component.literal("[Maitrises] ").withStyle(ChatFormatting.DARK_PURPLE);
    }

    static void refuse(ServerPlayer player, String message) {
        player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(message)
                .withStyle(ChatFormatting.RED)));
    }

    // -- Evenements ------------------------------------------------------------------------------

    /** L'arbre et le cristal, lus au demarrage du monde (dans cet ordre : le cristal lit ses evenements). */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MasteryConfig.load(event.getServer());
        Crystal.started(event.getServer());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getEntity().getUUID());
    }

    /** Toutes les cinq secondes, decale d'un joueur a l'autre : les gemmes dues. */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (Math.floorMod(player.tickCount + player.getUUID().hashCode(), REFRESH_TICKS) == 0) {
            refresh(player);
        }
    }

    /** {@code /maitrises} : l'arbre (lecture seule) ; {@code /maitrises admin ...} pour les operateurs. */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("maitrises")
                .executes(context -> {
                    openReadOnly(context.getSource().getPlayerOrException());
                    return 1;
                })
                .then(Commands.literal("admin")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("gemmes").then(Commands.argument("joueurs", EntityArgument.players())
                                .then(Commands.argument("nombre", IntegerArgumentType.integer(-100000, 100000))
                                        .executes(context -> gems(context,
                                                EntityArgument.getPlayers(context, "joueurs"),
                                                IntegerArgumentType.getInteger(context, "nombre"))))))
                        .then(Commands.literal("vider").then(Commands.argument("joueurs", EntityArgument.players())
                                .executes(context -> wipe(context, EntityArgument.getPlayers(context, "joueurs")))))
                        .then(Commands.literal("cristal")
                                .then(Commands.literal("charge").then(Commands.argument("points",
                                                IntegerArgumentType.integer(1, 1_000_000))
                                        .executes(context -> {
                                            Crystal.charge(context.getSource().getServer(),
                                                    IntegerArgumentType.getInteger(context, "points"));
                                            return ok(context, "Cristal : " + Crystal.describe(
                                                    context.getSource().getServer()));
                                        })))
                                .then(Commands.literal("eveil").executes(context -> {
                                    Crystal.forceOvercharge(context.getSource().getServer());
                                    return ok(context, "Cristal : surcharge lancee");
                                }))
                                .then(Commands.literal("fin").executes(context -> {
                                    Crystal.forceEnd(context.getSource().getServer());
                                    return ok(context, "Cristal : retour au repos");
                                }))
                                .then(Commands.literal("etat").executes(context -> ok(context, "Cristal : "
                                        + Crystal.describe(context.getSource().getServer())))))));
    }

    private static int gems(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> players, int amount) {
        for (ServerPlayer player : players) {
            give(player, amount, "cadeau de l'equipe");
        }
        return ok(context, (amount >= 0 ? "+" : "") + amount + " gemmes pour " + players.size() + " joueur(s)");
    }

    /** Vide l'arbre et les gemmes (les gemmes de progression reviendront au prochain compte). */
    private static int wipe(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            save(player, State.NONE);
            if (UiNet.isOpen(player, MasteryView.ID)) {
                show(player);
            }
        }
        return ok(context, "Arbre vide pour " + players.size() + " joueur(s)");
    }

    private static int ok(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendSuccess(() -> Component.literal(message), true);
        return 1;
    }

    /** Les identifiants des noeuds debloques par un joueur, pour d'autres systemes (la fonderie). */
    public static Set<String> unlocked(ServerPlayer player) {
        return new LinkedHashSet<>(state(player).unlocked());
    }
}
