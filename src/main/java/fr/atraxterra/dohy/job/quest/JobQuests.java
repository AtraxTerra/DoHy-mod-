package fr.atraxterra.dohy.job.quest;

import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.contract.ContractType;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.palamod.jobquest.JobQuestRegistry;
import fr.atraxterra.dohy.job.JobConfig;
import fr.atraxterra.dohy.ui.Toasts;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Les quetes du jour de PalaJobs ({@code JobsPlayer.checkDailyQuests}, {@code incrementQuestsStats}) :
 * trois quetes par jour, tirees au hasard parmi celles des quatre metiers ; chacune paie son XP au
 * metier qui la porte. Toutes faites dans la journee, l'assiduite gagne un point (1 % d'XP de metier,
 * trois au plus) ; un jour ou il en manque, elle est divisee par deux, et retombe a zero sous 0,75.
 *
 * <p>Ce qui se compte : les gestes deja suivis par les contrats ({@link ContractApi#progress} relaie
 * le minage, les creatures tuees, la peche et la fonte, avec leurs regles, comme celle des blocs
 * poses qui ne comptent pas), et ceux propres aux quetes, ecoutes ici : fabriquer, nourrir une bete,
 * becher, la poudre d'os, manger, tirer a l'arc, et les objets de PalaMod qui le signalent (baies
 * d'XP, dynamites). Les objets a donner se donnent depuis la page Metiers.
 */
@EventBusSubscriber
public final class JobQuests {

    /** Les objectifs ({@code QuestType}). */
    public enum Kind {
        MINE_BLOCK, KILL_ENTITY, FEED, FISH, SMELT, CRAFT, GIVE, ACTION;

        public static Kind of(String raw) {
            if (raw == null) {
                return null;
            }
            try {
                return valueOf(raw.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException unknown) {
                return null;
            }
        }

        /** L'objectif des contrats qui compte aussi pour les quetes, ou {@code null}. */
        static Kind of(ContractType type) {
            return switch (type) {
                case MINE_BLOCK -> MINE_BLOCK;
                case KILL_ENTITY -> KILL_ENTITY;
                case FISH -> FISH;
                case SMELT -> SMELT;
                default -> null;
            };
        }
    }

    private static final int MINUTE = 20 * 60;
    private static int counter;

    /** Les betes nourries ce tick : on regarde a la fin du tick si elles sont entrees en amour. */
    private record Feeding(UUID player, Animal animal, boolean wasInLove) {
    }

    private static final Map<Integer, Feeding> FEEDINGS = new LinkedHashMap<>();

    private JobQuests() {
    }

    public static JobQuestData data(ServerPlayer player) {
        return player.getData(JobQuestRegistry.DATA.get());
    }

    /** L'assiduite, en part d'XP : 0,03 pour trois points. */
    public static double xpBonus(ServerPlayer player) {
        return Math.max(0.0d, data(player).streak()) / 100.0d;
    }

    // -- Le jour ----------------------------------------------------------------------------------------

    /**
     * Le jour qui passe ({@code refreshDailyQuests}) : la veille comptee pour l'assiduite, puis trois
     * nouvelles quetes, toutes differentes.
     */
    public static JobQuestData refresh(ServerPlayer player) {
        JobQuestData data = data(player);
        long today = ContractApi.today();
        if (data.day() == today && !data.quests().isEmpty()) {
            return data;
        }
        JobQuestConfig.Config config = JobQuestConfig.config();
        List<JobQuestConfig.Quest> all = new ArrayList<>(JobQuestConfig.quests());
        if (all.size() < config.daily() || config.daily() <= 0) {
            return data;
        }
        JobQuestConfig.Streak rules = config.streak();
        double streak = data.streak();
        if (!data.quests().isEmpty() && data.done() < data.quests().size()) {
            streak = streak < rules.resetBelow() ? 0.0d : streak / 2.0d;
        }
        data.setStreak(Math.max(0.0d, Math.min(rules.max(), streak)));
        Collections.shuffle(all, new java.util.Random(player.getRandom().nextLong()));
        List<String> ids = new ArrayList<>();
        for (JobQuestConfig.Quest quest : all.subList(0, config.daily())) {
            ids.add(quest.id());
        }
        data.draw(today, ids);
        return data;
    }

    // -- L'avancee --------------------------------------------------------------------------------------

    /** Relais de {@link ContractApi#progress} : les gestes que les contrats comptent deja. */
    public static void contract(ServerPlayer player, ContractType type, Predicate<String> test, long delta) {
        Kind kind = Kind.of(type);
        if (kind != null) {
            progress(player, kind, test, delta);
        }
    }

    /** Une action propre aux quetes ({@code ActionQuest}) : « till », « throw:dynamite »... */
    public static void action(ServerPlayer player, String action, long delta) {
        progress(player, Kind.ACTION, action::equals, delta);
    }

    public static void progress(ServerPlayer player, Kind kind, Predicate<String> test, long delta) {
        if (delta <= 0 || JobQuestConfig.quests().isEmpty()) {
            return;
        }
        JobQuestData data = refresh(player);
        List<JobQuestData.QuestState> quests = data.quests();
        for (int index = 0; index < quests.size(); index++) {
            JobQuestData.QuestState state = quests.get(index);
            JobQuestConfig.Quest quest = JobQuestConfig.quest(state.id());
            if (state.done() || quest == null || Kind.of(quest.type()) != kind || !test.test(quest.target())) {
                continue;
            }
            advance(player, data, index, state, quest, delta);
        }
    }

    private static void advance(ServerPlayer player, JobQuestData data, int index, JobQuestData.QuestState state,
                                JobQuestConfig.Quest quest, long delta) {
        long progress = Math.min(quest.amount(), state.progress() + delta);
        boolean done = progress >= quest.amount();
        data.replace(index, new JobQuestData.QuestState(state.id(), progress, done));
        if (done) {
            complete(player, data, quest);
        } else if (progress * 10 / quest.amount() != state.progress() * 10 / quest.amount()) {
            // Une ligne tous les dix pour cent, pas a chaque bloc : 5 000 pierres ne font pas 5 000 messages.
            player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal("Quete du jour · ")
                    .withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(quest.name() + " ").withStyle(ChatFormatting.YELLOW))
                    .append(Component.literal(progress + " / " + quest.amount()).withStyle(ChatFormatting.WHITE))));
        }
    }

    private static void complete(ServerPlayer player, JobQuestData data, JobQuestConfig.Quest quest) {
        Job job = quest.jobType();
        JobApi.grant(player, job, quest.xp());
        Toasts.send(player, quest.iconStack(), "QUETE DU JOUR", quest.name(), "+" + quest.xp() + " XP de "
                + job.display(), color(job), "job_quest");
        player.sendSystemMessage(prefix().append(Component.literal("Quete terminee : ").withStyle(ChatFormatting.GREEN))
                .append(Component.literal(quest.name()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" (+" + quest.xp() + " XP de " + job.display() + ")")
                        .withStyle(ChatFormatting.GRAY)));
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.MASTER,
                0.5f, 1.6f);
        if (data.done() < data.quests().size()) {
            return;
        }
        // Toutes faites : un point d'assiduite ({@code checkMultiplier}).
        JobQuestConfig.Streak rules = JobQuestConfig.config().streak();
        double streak = Math.min(rules.max(), Math.max(0.0d, data.streak()) + rules.perDay());
        data.setStreak(streak);
        player.sendSystemMessage(prefix().append(Component.literal("Les quetes du jour sont faites : assiduite ")
                        .withStyle(ChatFormatting.GREEN))
                .append(Component.literal(percent(streak) + " d'XP de metier").withStyle(ChatFormatting.GOLD)));
        Toasts.send(player, JobQuestRegistry.xp(), "ASSIDUITE", percent(streak) + " d'XP de metier",
                "Reviens demain pour la garder", 0xFFFAC400, "job_quest");
    }

    // -- Donner -----------------------------------------------------------------------------------------

    /** Les cases portees : la barre et le sac (ni l'armure, ni la seconde main). */
    private static final int CARRIED_SLOTS = 36;

    /**
     * Donne les objets d'une quete « donner » ({@code CSPalajobsGiveItemQuest}) : ce que le joueur porte,
     * jusqu'a ce qu'il en manque. Rend le refus, ou {@code null}.
     */
    public static String give(ServerPlayer player, int index, String id) {
        JobQuestData data = refresh(player);
        List<JobQuestData.QuestState> quests = data.quests();
        if (index < 0 || index >= quests.size() || !quests.get(index).id().equals(id)) {
            return "Les quetes du jour ont change, regarde-les de nouveau";
        }
        JobQuestData.QuestState state = quests.get(index);
        JobQuestConfig.Quest quest = JobQuestConfig.quest(id);
        if (quest == null || Kind.of(quest.type()) != Kind.GIVE) {
            return "Cette quete ne se fait pas en donnant des objets";
        }
        if (state.done()) {
            return "Cette quete est deja faite";
        }
        long missing = quest.amount() - state.progress();
        long taken = 0;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < CARRIED_SLOTS && taken < missing; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (wanted(stack, quest)) {
                int take = (int) Math.min(stack.getCount(), missing - taken);
                stack.shrink(take);
                taken += take;
            }
        }
        if (taken <= 0) {
            return "Il te faut " + quest.description().replaceFirst("^Donner ", "").toLowerCase(Locale.ROOT)
                    + " dans ton inventaire";
        }
        inventory.setChanged();
        advance(player, data, index, state, quest, taken);
        if (taken < missing) {
            player.sendSystemMessage(prefix().append(Component.literal(taken + " donne" + (taken > 1 ? "s" : "")
                    + ", encore " + (missing - taken) + " pour finir la quete").withStyle(ChatFormatting.YELLOW)));
        }
        return null;
    }

    /** Combien d'objets d'une quete « donner » le joueur porte. */
    public static long carried(ServerPlayer player, JobQuestConfig.Quest quest) {
        long count = 0;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < CARRIED_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (wanted(stack, quest)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static boolean wanted(ItemStack stack, JobQuestConfig.Quest quest) {
        if (stack.isEmpty() || !itemTest(stack).test(quest.target())) {
            return false;
        }
        if (quest.potion().isEmpty()) {
            return true;
        }
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        String potion = contents == null ? "" : contents.potion().flatMap(Holder::unwrapKey)
                .map(key -> key.identifier().toString()).orElse("");
        return potion.equals(quest.potion().get());
    }

    // -- Les gestes propres aux quetes --------------------------------------------------------------------

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        JobQuestConfig.load(event.getServer());
    }

    /** Apres les autres (la reprise des anciennes sauvegardes de metier) : les niveaux sont alors justes. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refresh(player);
            JobTokens.giveMissed(player);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!FEEDINGS.isEmpty()) {
            for (Feeding feeding : FEEDINGS.values()) {
                ServerPlayer player = event.getServer().getPlayerList().getPlayer(feeding.player());
                if (player != null && !feeding.wasInLove() && feeding.animal().isInLove()) {
                    progress(player, Kind.FEED, entityTest(feeding.animal()), 1L);
                }
            }
            FEEDINGS.clear();
        }
        if (++counter < MINUTE) {
            return;
        }
        counter = 0;
        // Le jour change pendant qu'on joue : les quetes se renouvellent sans attendre une connexion.
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            refresh(player);
        }
    }

    /** Fabriquer ({@code ItemCraftQuest}) : la pile sortie de l'etabli. */
    @SubscribeEvent
    public static void onCraft(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.getCrafting().isEmpty()) {
            progress(player, Kind.CRAFT, itemTest(event.getCrafting()), event.getCrafting().getCount());
        }
    }

    /** Nourrir ({@code EntityFeedQuest}) : la bete donnee entre en amour. Vu a la fin du tick. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)
                || !(event.getTarget() instanceof Animal animal)) {
            return;
        }
        FEEDINGS.putIfAbsent(animal.getId(), new Feeding(player.getUUID(), animal, animal.isInLove()));
    }

    /** Becher ({@code USE_HOE}) : une terre retournee par une houe. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTill(BlockEvent.BlockToolModificationEvent event) {
        if (event.isCanceled() || event.isSimulated() || event.getItemAbility() != ItemAbilities.HOE_TILL
                || !(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        if (event.getFinalState() != null && event.getFinalState() != event.getState()) {
            action(player, "till", 1L);
        }
    }

    /** La poudre d'os ({@code USE_BONEMEAL}) : une poudre prise par une plante. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBonemeal(BonemealEvent event) {
        if (!event.isCanceled() && event.isValidBonemealTarget() && event.getPlayer() instanceof ServerPlayer player
                && !event.getLevel().isClientSide()) {
            action(player, "bonemeal", 1L);
        }
    }

    /** Manger ({@code EAT_COOKIE}, {@code EAT_ROTTEN_FLESH}). */
    @SubscribeEvent
    public static void onEat(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.getItem().isEmpty()) {
            action(player, "eat:" + BuiltInRegistries.ITEM.getKey(event.getItem().getItem()), 1L);
        }
    }

    /** Tirer a l'arc ({@code ARROW_SHOT}) : une fleche qui part vraiment (trois ticks de tension au moins). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onArrow(ArrowLooseEvent event) {
        if (!event.isCanceled() && event.hasAmmo() && event.getCharge() >= 3
                && event.getEntity() instanceof ServerPlayer player) {
            action(player, "shoot:bow", 1L);
        }
    }

    // -- Les tests de cible -------------------------------------------------------------------------------

    /** Un objet : son identifiant, ou un tag d'objets si la cible commence par « # ». */
    public static Predicate<String> itemTest(ItemStack stack) {
        Item item = stack.getItem();
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        return target -> {
            if (!target.startsWith("#")) {
                return target.equals(id.toString());
            }
            Identifier tag = JobConfig.parse(target.substring(1));
            return tag != null && stack.is(TagKey.create(BuiltInRegistries.ITEM.key(), tag));
        };
    }

    /** Une creature : son identifiant de type. */
    public static Predicate<String> entityTest(Entity entity) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return target -> target.equals(id.toString());
    }

    // -- Les textes ---------------------------------------------------------------------------------------

    static MutableComponent prefix() {
        return Component.literal("[Metiers] ").withStyle(ChatFormatting.GOLD);
    }

    /** « +2 % », « +1,5 % ». */
    public static String percent(double streak) {
        double rounded = Math.round(streak * 100.0d) / 100.0d;
        String text = rounded == Math.rint(rounded) ? Long.toString(Math.round(rounded))
                : String.format(Locale.FRANCE, "%.2f", rounded).replaceAll("0+$", "");
        return "+" + text + " %";
    }

    public static int color(Job job) {
        return switch (job) {
            case MINER -> 0xFFEF3926;
            case FARMER -> 0xFFFAC400;
            case HUNTER -> 0xFF2F5BEA;
            case ALCHEMIST -> 0xFFEC4FB5;
        };
    }

    /** Ce qui reste avant le renouvellement : « 5 h 12 », « 8 min ». */
    public static String untilReset() {
        long minutes = ContractApi.minutesUntilDailyReset();
        return minutes >= 60 ? minutes / 60 + " h " + String.format("%02d", minutes % 60) : Math.max(1, minutes) + " min";
    }
}
