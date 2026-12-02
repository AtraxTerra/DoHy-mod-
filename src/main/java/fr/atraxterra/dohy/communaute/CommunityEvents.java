package fr.atraxterra.dohy.communaute;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.spawn.SpawnApi;
import fr.atraxterra.dohy.ui.Toasts;
import fr.atraxterra.dohy.util.MoneyFormat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.io.BufferedReader;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Les evenements communautaires de PalaCommunityEvent, remixes pour un joueur.
 *
 * <p>Dans le jar, un evenement demande des objets ; chaque joueur les depose aupres du PNJ de
 * l'evenement, et ses depots font avancer deux barres : la sienne (ses paliers lui sont donnes des
 * qu'il les atteint) et celle de toute la communaute du serveur, tenue par l'API web de Paladium
 * (ses paliers se reclament, a condition d'avoir soi-meme fait une part de son objectif).
 *
 * <p>Ici, la communaute, c'est le village : ce que deposent tous les joueurs du serveur, plus la
 * part des habitants, qui apportent la leur chaque jour (voir {@link #village}). Seul, on fait
 * donc avancer la barre commune avec eux ; le village ne finit jamais seul (il s'arrete a la part
 * {@code village_share} de l'objectif), et ses derniers paliers attendent les depots du joueur.
 *
 * <p>Les evenements reviennent chaque annee a leurs dates (jour des contrats, bascule de 5 h).
 * Les depots et les reclamations se font au spawn, aupres du PNJ ; {@code /evenement} montre
 * l'evenement de partout. Un evenement fini est solde : les paliers communs atteints et pas encore
 * reclames sont donnes a la connexion suivante, rien ne se perd.
 *
 * <p>Les evenements sont dans {@code data/community_events.json} (copie dans le jar en
 * {@code data/dohy/community_events.json}), lus au demarrage du monde.
 */
public final class CommunityEvents {

    private static final Identifier LOCATION = Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
            "community_events.json");

    /** La part de l'objectif que le village atteint seul, a la fin de l'evenement. */
    private static final float DEFAULT_VILLAGE_SHARE = 0.85f;

    private record Config(float villageShare, List<CommunityEvent> events) {
        static final Config EMPTY = new Config(DEFAULT_VILLAGE_SHARE, List.of());
        static final Codec<Config> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.floatRange(0.0f, 0.95f).optionalFieldOf("village_share", DEFAULT_VILLAGE_SHARE)
                        .forGetter(Config::villageShare),
                CommunityEvent.CODEC.listOf().fieldOf("events").forGetter(Config::events)
        ).apply(instance, Config::new));
    }

    /**
     * Une edition d'un evenement : l'evenement, ses dates de cette annee-la (les deux comprises), et sa
     * cle ({@code galette:2027}).
     */
    public record Edition(CommunityEvent event, LocalDate start, LocalDate end) {

        public String key() {
            return event.id() + ":" + start.getYear();
        }

        public int duration() {
            return (int) ChronoUnit.DAYS.between(start, end) + 1;
        }

        boolean covers(LocalDate day) {
            return !day.isBefore(start) && !day.isAfter(end);
        }
    }

    private static volatile Config config = Config.EMPTY;

    /**
     * Pour les captures de la CI seulement : une date imposee, reglee par reflexion. Elle n'a ni
     * commande ni option : en jeu, c'est toujours la date reelle.
     */
    private static volatile LocalDate forcedDay;

    private CommunityEvents() {
    }

    // -- Le fichier ------------------------------------------------------------------------------

    static boolean load(MinecraftServer server) {
        var resource = server.getResourceManager().getResource(LOCATION);
        if (resource.isEmpty()) {
            DoHy.LOGGER.error("Evenements communautaires introuvables : data/{}/{}", LOCATION.getNamespace(),
                    LOCATION.getPath());
            return false;
        }
        try (BufferedReader reader = resource.get().openAsReader()) {
            var result = Config.CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(reader));
            if (result.isError()) {
                DoHy.LOGGER.error("Evenements communautaires illisibles : {}",
                        result.error().map(Object::toString).orElse("erreur inconnue"));
                return false;
            }
            Config read = result.getOrThrow();
            List<CommunityEvent> kept = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            for (CommunityEvent event : read.events()) {
                String problem = event.problem();
                if (problem == null && !ids.add(event.id())) {
                    problem = "identifiant en double";
                }
                if (problem != null) {
                    DoHy.LOGGER.warn("Evenement communautaire {} ecarte : {}", event.id(), problem);
                    continue;
                }
                for (CommunityEvent.Target target : event.targets()) {
                    if (target.item().isEmpty()) {
                        DoHy.LOGGER.warn("Evenement {} : objet demande inconnu {} (mod absent ?)", event.id(),
                                target.id());
                    }
                }
                kept.add(event);
            }
            config = new Config(read.villageShare(), List.copyOf(kept));
            DoHy.LOGGER.info("Evenements communautaires : {} ({}), part du village {} %", kept.size(),
                    String.join(", ", kept.stream().map(CommunityEvent::id).toList()),
                    Math.round(read.villageShare() * 100.0f));
            return true;
        } catch (Exception error) {
            DoHy.LOGGER.error("Echec du chargement des evenements communautaires", error);
            return false;
        }
    }

    public static List<CommunityEvent> events() {
        return config.events();
    }

    // -- Le temps --------------------------------------------------------------------------------

    /** Le jour du mod : la date reelle, avec la bascule de 5 h des contrats. */
    public static LocalDate today() {
        LocalDate forced = forcedDay;
        return forced != null ? forced : LocalDate.ofEpochDay(ContractApi.today());
    }

    /** L'edition d'un evenement qui commence l'annee {@code year}. */
    static Edition editionOf(CommunityEvent event, int year) {
        LocalDate start = event.start().atYear(year);
        LocalDate end = event.end().atYear(year);
        if (end.isBefore(start)) {
            end = event.end().atYear(year + 1);
        }
        return new Edition(event, start, end);
    }

    /** L'evenement en cours aujourd'hui (le plus recent, si deux se chevauchent). */
    public static Optional<Edition> running() {
        LocalDate day = today();
        Edition found = null;
        for (CommunityEvent event : config.events()) {
            for (int year = day.getYear() - 1; year <= day.getYear(); year++) {
                Edition edition = editionOf(event, year);
                if (edition.covers(day) && (found == null || edition.start().isAfter(found.start()))) {
                    found = edition;
                }
            }
        }
        return Optional.ofNullable(found);
    }

    /** Le prochain evenement a venir. */
    public static Optional<Edition> next() {
        LocalDate day = today();
        return config.events().stream()
                .flatMap(event -> java.util.stream.Stream.of(editionOf(event, day.getYear()),
                        editionOf(event, day.getYear() + 1)))
                .filter(edition -> edition.start().isAfter(day))
                .min(Comparator.comparing(Edition::start));
    }

    /** L'annee d'une cle ({@code galette:2027}) ; tres petite si la cle ne se lit pas. */
    static int yearOf(String key) {
        int colon = key.lastIndexOf(':');
        try {
            return colon < 0 ? Integer.MIN_VALUE : Integer.parseInt(key.substring(colon + 1));
        } catch (NumberFormatException wrong) {
            return Integer.MIN_VALUE;
        }
    }

    /** L'edition d'une cle, si son evenement est toujours au fichier. */
    static Optional<Edition> edition(String key) {
        int colon = key.lastIndexOf(':');
        int year = yearOf(key);
        if (colon < 0 || year == Integer.MIN_VALUE) {
            return Optional.empty();
        }
        String id = key.substring(0, colon);
        return config.events().stream().filter(event -> event.id().equals(id)).findFirst()
                .map(event -> editionOf(event, year));
    }

    /** « du 2 au 31 janvier », « du 25 decembre au 6 janvier ». */
    public static String dates(Edition edition) {
        String end = date(edition.end());
        if (edition.start().getMonth() == edition.end().getMonth()) {
            return "du " + day(edition.start()) + " au " + end;
        }
        return "du " + date(edition.start()) + " au " + end;
    }

    /** « 2 janvier », « 1er mars ». */
    public static String date(LocalDate day) {
        return day(day) + " " + MONTHS[day.getMonthValue() - 1];
    }

    private static String day(LocalDate day) {
        return day.getDayOfMonth() == 1 ? "1er" : String.valueOf(day.getDayOfMonth());
    }

    private static final String[] MONTHS = {"janvier", "fevrier", "mars", "avril", "mai", "juin", "juillet", "aout",
            "septembre", "octobre", "novembre", "decembre"};

    // -- Les deux progressions -------------------------------------------------------------------

    /**
     * La part du village un jour donne : il apporte la meme chose chaque jour, et atteint a la fin
     * de l'evenement {@code village_share} de l'objectif commun (85 %), jamais plus.
     */
    public static int village(Edition edition, LocalDate day) {
        long elapsed = Math.clamp(ChronoUnit.DAYS.between(edition.start(), day) + 1L, 0L, edition.duration());
        return (int) Math.floor(edition.event().total() * (double) config.villageShare() * elapsed
                / edition.duration());
    }

    private static CommunityProgress.Totals totals(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld == null ? CommunityProgress.Totals.NONE : overworld.getData(DoHyCommunaute.TOTALS.get());
    }

    /** La progression de la communaute un jour donne : le village et les depots de tous, plafonnes. */
    public static int community(MinecraftServer server, Edition edition, LocalDate day) {
        long sum = village(edition, day) + totals(server).of(edition.key());
        return (int) Math.min(edition.event().total(), sum);
    }

    /** Une progression en pour cent de son objectif, plafonnee a 100. */
    static double percent(long points, int goal) {
        return goal <= 0 ? 0.0d : Math.min(100.0d, points * 100.0d / goal);
    }

    // -- Le joueur -------------------------------------------------------------------------------

    /**
     * Ce que le joueur a fait pour l'evenement en cours (rien pour une autre edition). Solde d'abord
     * l'edition d'avant, s'il en reste une.
     */
    public static CommunityProgress progress(ServerPlayer player, Edition edition) {
        settle(player);
        CommunityProgress data = player.getData(DoHyCommunaute.PROGRESS.get());
        return data.key().equals(edition.key()) ? data : new CommunityProgress(edition.key(), 0, 0, List.of());
    }

    /**
     * Solde un evenement fini : les paliers communs atteints (par la communaute a la fin de
     * l'evenement, et par le joueur) et pas encore reclames lui sont donnes, puis ses donnees
     * repartent de zero.
     */
    public static void settle(ServerPlayer player) {
        CommunityProgress data = player.getData(DoHyCommunaute.PROGRESS.get());
        if (data.isEmpty()) {
            return;
        }
        Optional<Edition> running = running();
        if (running.isPresent() && running.get().key().equals(data.key())) {
            return;
        }
        Optional<Edition> ended = edition(data.key());
        if (ended.isPresent() && !today().isAfter(ended.get().end())) {
            // pas encore fini (un evenement plus recent le cache) : on garde
            return;
        }
        player.setData(DoHyCommunaute.PROGRESS.get(), CommunityProgress.NONE);
        if (ended.isEmpty()) {
            return;
        }
        Edition edition = ended.get();
        CommunityEvent event = edition.event();
        double personal = percent(data.progress(), event.perPlayer());
        double community = percent(community(player.level().getServer(), edition, edition.end()), event.total());
        int given = 0;
        for (CommunityEvent.CommonStep step : event.commonSteps()) {
            if (!data.claimed(step.id()) && community >= step.percent() && personal >= step.required()) {
                give(player, step.reward());
                given++;
            }
        }
        if (given > 0) {
            player.sendSystemMessage(Component.literal(event.name() + " : l'evenement est fini, " + given
                    + (given > 1 ? " recompenses communes que tu n'avais pas recuperees t'arrivent."
                    : " recompense commune que tu n'avais pas recuperee t'arrive."))
                    .withStyle(ChatFormatting.GOLD));
        }
        DoHy.LOGGER.info("Evenement {} solde pour {} : {} points, {} recompense(s) commune(s) donnee(s)",
                data.key(), player.getGameProfile().name(), data.progress(), given);
    }

    /** Combien d'objets demandes par l'evenement le joueur porte, objet par objet (dans l'ordre du fichier). */
    static List<Integer> carried(ServerPlayer player, CommunityEvent event) {
        List<Integer> counts = new ArrayList<>();
        Inventory inventory = player.getInventory();
        for (CommunityEvent.Target target : event.targets()) {
            int count = 0;
            if (target.item().isPresent()) {
                for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                    ItemStack stack = inventory.getItem(slot);
                    if (stack.is(target.item().get())) {
                        count += stack.getCount();
                    }
                }
            }
            counts.add(count);
        }
        return counts;
    }

    /** Pourquoi le joueur ne peut pas deposer ni reclamer maintenant ; {@code null} s'il peut. */
    static String refusal(ServerPlayer player, Edition edition) {
        if (!SpawnApi.inSpawn(player)) {
            return "Les depots et les recompenses se font au spawn, aupres de " + edition.event().phrase()
                    + " (/spawn).";
        }
        if (fr.atraxterra.dohy.palamod.trixium.CombatTag.inCombat(player)) {
            return "Pas en plein combat.";
        }
        return null;
    }

    /**
     * Depose une pile ({@code CommunityEventSlot.onSlotChanged}) : tout ce qu'elle compte, d'un coup.
     * Rend les points gagnes ; 0 si rien n'est pris (objet non demande, pas d'evenement, pas au
     * spawn).
     */
    public static int deposit(ServerPlayer player, ItemStack stack) {
        Optional<Edition> running = running();
        if (running.isEmpty() || stack.isEmpty()) {
            return 0;
        }
        Edition edition = running.get();
        int each = edition.event().points(stack);
        if (each <= 0 || refusal(player, edition) != null) {
            return 0;
        }
        int points = (int) Math.min(Integer.MAX_VALUE, (long) each * stack.getCount());
        stack.setCount(0);
        progress(player, edition, points);
        return points;
    }

    /**
     * Tout ce que le joueur porte des objets demandes ({@code giveItems}) ; rend les points gagnes, ou
     * -1 avec un message si rien ne se depose.
     */
    public static int depositAll(ServerPlayer player) {
        Optional<Edition> running = running();
        if (running.isEmpty()) {
            player.sendSystemMessage(Component.literal(nothingRunning()).withStyle(ChatFormatting.RED));
            return -1;
        }
        Edition edition = running.get();
        String refusal = refusal(player, edition);
        if (refusal != null) {
            player.sendSystemMessage(Component.literal(refusal).withStyle(ChatFormatting.RED));
            return -1;
        }
        long points = 0L;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            int each = edition.event().points(stack);
            if (each > 0) {
                points += (long) each * stack.getCount();
                inventory.setItem(slot, ItemStack.EMPTY);
            }
        }
        if (points <= 0L) {
            player.sendSystemMessage(Component.literal("Tu n'as rien de ce que demande " + edition.event().phrase()
                    + ".").withStyle(ChatFormatting.RED));
            return -1;
        }
        int gained = (int) Math.min(Integer.MAX_VALUE, points);
        progress(player, edition, gained);
        return gained;
    }

    /**
     * Ajoute des points ({@code CommunityEventData.progress}) : au joueur et au total du serveur ;
     * les paliers personnels franchis sont donnes, chacun annonce dans le chat comme dans le jar.
     */
    private static void progress(ServerPlayer player, Edition edition, int points) {
        CommunityEvent event = edition.event();
        CommunityProgress before = progress(player, edition);
        CommunityProgress after = before.plus(points);
        double reached = percent(after.progress(), event.perPlayer());
        List<CommunityEvent.PlayerStep> steps = event.playerSteps();
        for (int index = 0; index < steps.size() && index < 31; index++) {
            CommunityEvent.PlayerStep step = steps.get(index);
            if (!after.rewarded(index) && reached >= step.percent()) {
                after = after.withRewarded(index);
                announce(player, event, step);
                give(player, step.reward());
            }
        }
        player.setData(DoHyCommunaute.PROGRESS.get(), after);
        ServerLevel overworld = player.level().getServer().overworld();
        if (overworld != null) {
            CommunityProgress.Totals totals = overworld.getData(DoHyCommunaute.TOTALS.get());
            overworld.setData(DoHyCommunaute.TOTALS.get(),
                    totals.plus(edition.key(), points, edition.start().getYear() - 1));
        }
        player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal("+" + Toasts.number(points)
                + " points \u00B7 " + Toasts.number(Math.min(after.progress(), event.perPlayer())) + " / "
                + Toasts.number(event.perPlayer())).withColor(event.color())));
        player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS,
                0.5f, 1.4f);
    }

    /** « Palier de La galette des rois atteint (25 %), recompenses : » et une ligne par chose donnee. */
    private static void announce(ServerPlayer player, CommunityEvent event, CommunityEvent.PlayerStep step) {
        player.sendSystemMessage(Component.literal("Palier de ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(event.name()).withColor(event.titleColor()))
                .append(Component.literal(" atteint (" + step.percent() + " %), recompenses :")
                        .withStyle(ChatFormatting.GRAY)));
        for (MutableComponent line : lines(step.reward())) {
            player.sendSystemMessage(line);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f,
                1.4f);
    }

    /** Les lignes d'une recompense : « \u00B7 2 x Lucky block de mars », « \u00B7 10 000 $ ». */
    static List<MutableComponent> lines(CommunityEvent.Reward reward) {
        List<MutableComponent> lines = new ArrayList<>();
        for (ItemStack stack : reward.shown()) {
            lines.add(Component.literal(" \u00B7 ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.literal(stack.getCount() + " x ").withStyle(ChatFormatting.WHITE))
                    .append(stack.getHoverName().copy().withStyle(ChatFormatting.WHITE)));
        }
        if (reward.money() > 0L) {
            lines.add(Component.literal(" \u00B7 ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.literal(MoneyFormat.exact(reward.money()) + " $")
                            .withStyle(ChatFormatting.GREEN)));
        }
        return lines;
    }

    /** Donne une recompense : les objets au sac (le reste tombe a terre), l'argent au compte. */
    static void give(ServerPlayer player, CommunityEvent.Reward reward) {
        for (ItemStack stack : reward.stacks()) {
            if (!player.getInventory().add(stack) || !stack.isEmpty()) {
                player.drop(stack, false);
            }
        }
        if (reward.money() > 0L) {
            Economy.credit(player, reward.money());
        }
    }

    /**
     * Reclame un palier commun ({@code claimCommonRewards}) ; {@code null} s'il est donne, sinon la
     * raison du refus, celles du jar.
     */
    public static String claim(ServerPlayer player, String stepId) {
        Optional<Edition> running = running();
        if (running.isEmpty()) {
            return nothingRunning();
        }
        Edition edition = running.get();
        CommunityEvent event = edition.event();
        Optional<CommunityEvent.CommonStep> found = event.common(stepId);
        if (found.isEmpty()) {
            return "Cette recompense n'existe pas.";
        }
        CommunityEvent.CommonStep step = found.get();
        CommunityProgress data = progress(player, edition);
        if (data.claimed(step.id())) {
            return "Tu as deja recupere cette recompense.";
        }
        if (percent(data.progress(), event.perPlayer()) < step.required()) {
            return "Il te faut " + step.required() + " % de ta progression personnelle pour cette recompense.";
        }
        MinecraftServer server = player.level().getServer();
        if (percent(community(server, edition, today()), event.total()) < step.percent()) {
            return "L'etape commune des " + step.percent() + " % n'est pas encore debloquee.";
        }
        String refusal = refusal(player, edition);
        if (refusal != null) {
            return refusal;
        }
        player.setData(DoHyCommunaute.PROGRESS.get(), data.withClaimed(step.id()));
        give(player, step.reward());
        player.sendSystemMessage(Component.literal("Etape commune des " + step.percent() + " % de ")
                .withStyle(ChatFormatting.GRAY)
                .append(Component.literal(event.name()).withColor(event.titleColor()))
                .append(Component.literal(", recompenses :").withStyle(ChatFormatting.GRAY)));
        for (MutableComponent line : lines(step.reward())) {
            player.sendSystemMessage(line);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f,
                1.2f);
        return null;
    }

    /** « Pas d'evenement communautaire en ce moment. Prochain : Le tresor des pirates, le 1er mars. » */
    static String nothingRunning() {
        return next().map(edition -> "Pas d'evenement communautaire en ce moment. Prochain : " + edition.event().name()
                + ", le " + date(edition.start()) + ".")
                .orElse("Pas d'evenement communautaire en ce moment.");
    }

    /** Pour les operateurs : le joueur repart de zero pour l'evenement en cours. */
    static void reset(ServerPlayer player) {
        player.setData(DoHyCommunaute.PROGRESS.get(), CommunityProgress.NONE);
    }
}
