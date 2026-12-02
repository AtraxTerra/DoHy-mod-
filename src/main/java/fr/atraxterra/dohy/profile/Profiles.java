package fr.atraxterra.dohy.profile;

import com.mojang.brigadier.arguments.StringArgumentType;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.faction.Nation;
import fr.atraxterra.dohy.grade.Grades;
import fr.atraxterra.dohy.grade.PlayerGrade;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.palamod.achievement.Achievement;
import fr.atraxterra.dohy.palamod.achievement.AchievementData;
import fr.atraxterra.dohy.palamod.achievement.Achievements;
import fr.atraxterra.dohy.spawn.SpawnApi;
import fr.atraxterra.dohy.ui.view.UiNet;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Le profil et la vitrine (ProfileMod 7.5, remixe pour DoHy) : {@code /vitrine} ouvre ta carte de
 * joueur, {@code /vitrine <joueur>} celle d'un joueur en ligne. Les badges sont les succes de DoHy ;
 * on en met six en avant, six objets en vitrine, une banniere et une description.
 */
@EventBusSubscriber
public final class Profiles {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DoHy.MOD_ID);

    public static final Supplier<AttachmentType<ProfileData>> DATA = ATTACHMENTS.register("profile",
            () -> AttachmentType.builder(() -> ProfileData.NONE)
                    .serialize(ProfileData.CODEC.fieldOf("profile"), data -> !data.isEmpty())
                    .copyOnDeath()
                    .build());

    /** Le joueur que chacun regarde, et l'onglet ouvert. */
    private static final Map<UUID, UUID> WATCHING = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> TABS = new ConcurrentHashMap<>();

    private Profiles() {
    }

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }

    public static ProfileData data(ServerPlayer player) {
        return player.getData(DATA.get());
    }

    private static void save(ServerPlayer player, ProfileData data) {
        player.setData(DATA.get(), data);
    }

    // -- Ouvrir ---------------------------------------------------------------------------------

    /** Ouvre le profil de {@code target} a {@code viewer}, sur l'onglet {@code tab}. */
    public static void open(ServerPlayer viewer, ServerPlayer target, int tab) {
        WATCHING.put(viewer.getUUID(), target.getUUID());
        TABS.put(viewer.getUUID(), tab);
        UiNet.show(viewer, view(viewer, target, tab));
    }

    private static ServerPlayer target(ServerPlayer viewer) {
        UUID id = WATCHING.get(viewer.getUUID());
        MinecraftServer server = viewer.level().getServer();
        ServerPlayer target = id == null || server == null ? null : server.getPlayerList().getPlayer(id);
        return target == null ? viewer : target;
    }

    private static void refresh(ServerPlayer viewer) {
        ServerPlayer target = target(viewer);
        UiNet.show(viewer, view(viewer, target, TABS.getOrDefault(viewer.getUUID(), 0)));
    }

    // -- La vue ---------------------------------------------------------------------------------

    public static ProfileView view(ServerPlayer viewer, ServerPlayer target, int tab) {
        boolean self = viewer.getUUID().equals(target.getUUID());
        ProfileData data = data(target);
        PlayerGrade grade = Grades.grade(target);
        Nation nation = Nation.of(target);
        String nationName = nation.exists() ? nation.title() : "";
        int nationColor = nation.exists() ? nation.rank().color() : 0xFF8A8A96;
        long playTicks = target.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
        AchievementData progress = Achievements.data(target);
        List<ProfileView.Badge> all = new ArrayList<>();
        int done = 0;
        long steps = 0L;
        long stepsTotal = 0L;
        for (Achievement achievement : Achievements.catalogue()) {
            boolean ok = progress.isDone(achievement.id());
            if (ok) {
                done++;
            }
            for (Achievement.Step step : achievement.steps()) {
                stepsTotal++;
                if (ok || step.done(target)) {
                    steps++;
                }
            }
            all.add(badge(achievement, ok));
        }
        List<ProfileView.Badge> featured = new ArrayList<>();
        for (int slot = 0; slot < ProfileData.SLOTS; slot++) {
            String id = data.badge(slot);
            ProfileView.Badge found = ProfileView.Badge.EMPTY;
            for (ProfileView.Badge badge : all) {
                if (!id.isEmpty() && badge.id().equals(id) && badge.done()) {
                    found = badge;
                    break;
                }
            }
            featured.add(found);
        }
        List<ItemStack> showcase = new ArrayList<>();
        for (int slot = 0; slot < ProfileData.SLOTS; slot++) {
            showcase.add(data.item(slot));
        }
        int[] jobs = new int[Job.values().length];
        for (Job job : Job.values()) {
            jobs[job.ordinal()] = JobApi.level(target, job);
        }
        List<ProfileView.Slot> inventory = new ArrayList<>();
        if (self) {
            for (int slot = 0; slot < target.getInventory().getContainerSize(); slot++) {
                ItemStack stack = target.getInventory().getItem(slot);
                if (!stack.isEmpty() && inventory.size() < 64) {
                    inventory.add(new ProfileView.Slot(slot, stack.copyWithCount(1)));
                }
            }
        }
        String gradeLabel = grade == PlayerGrade.NONE ? "" : grade.label().toUpperCase(java.util.Locale.ROOT);
        return new ProfileView(target.getGameProfile().name(), target.getUUID(), self, tab, gradeLabel,
                grade.color(), nationName, nationColor, place(target), playTicks, data.description(),
                ProfileBanner.of(data.banner()).id(), done, all.size(), steps, stepsTotal, jobs, featured, all,
                showcase, inventory);
    }

    private static ProfileView.Badge badge(Achievement achievement, boolean done) {
        ItemStack icon;
        try {
            icon = achievement.icon().get();
        } catch (RuntimeException missing) {
            icon = ItemStack.EMPTY;
        }
        return new ProfileView.Badge(achievement.id(), achievement.name(), achievement.description(),
                achievement.category().label(), icon == null ? ItemStack.EMPTY : icon, done);
    }

    /** Ou se trouve le joueur, comme le « Connecte sur » du jar. */
    private static String place(ServerPlayer player) {
        if (SpawnApi.inSpawn(player)) {
            return "au spawn";
        }
        if (player.level().dimension() == Level.NETHER) {
            return "dans le Nether";
        }
        if (player.level().dimension() == Level.END) {
            return "dans l'End";
        }
        if (player.level().dimension() == Level.OVERWORLD) {
            return "dans le monde";
        }
        return "en voyage";
    }

    // -- Les actions ----------------------------------------------------------------------------

    public static void handle(ServerPlayer player, UiNet.Action action) {
        ServerPlayer target = target(player);
        boolean self = target == player;
        int amount = action.amount();
        switch (action.verb()) {
            case "tab" -> {
                TABS.put(player.getUUID(), amount == 1 ? 1 : 0);
                refresh(player);
            }
            case "description" -> {
                if (self) {
                    save(player, data(player).withDescription(clean(action.argument())));
                    refresh(player);
                }
            }
            case "banner" -> {
                ProfileBanner banner = ProfileBanner.of(action.argument());
                if (self && banner.unlocked(doneCount(player))) {
                    save(player, data(player).withBanner(banner.id()));
                    refresh(player);
                }
            }
            case "badge" -> {
                if (self && amount >= 0 && amount < ProfileData.SLOTS) {
                    String id = action.argument();
                    if (id.isEmpty() || Achievements.data(player).isDone(id)) {
                        save(player, data(player).withBadge(amount, id));
                        refresh(player);
                    }
                }
            }
            case "item" -> {
                // l'argument : la case de l'inventaire, vide pour vider la case de la vitrine
                if (self && amount >= 0 && amount < ProfileData.SLOTS) {
                    ItemStack stack = ItemStack.EMPTY;
                    if (!action.argument().isEmpty()) {
                        try {
                            int slot = Integer.parseInt(action.argument());
                            if (slot >= 0 && slot < player.getInventory().getContainerSize()) {
                                stack = player.getInventory().getItem(slot);
                            }
                        } catch (NumberFormatException ignored) {
                            return;
                        }
                        if (stack.isEmpty()) {
                            return;
                        }
                    }
                    save(player, data(player).withItem(amount, stack));
                    refresh(player);
                }
            }
            default -> {
            }
        }
    }

    private static int doneCount(ServerPlayer player) {
        AchievementData progress = Achievements.data(player);
        int done = 0;
        for (Achievement achievement : Achievements.catalogue()) {
            if (progress.isDone(achievement.id())) {
                done++;
            }
        }
        return done;
    }

    /** La description : quatre retours a la ligne au plus, sans codes de couleur, bornee. */
    static String clean(String text) {
        String value = text.replace('§', ' ').replace("\r", "");
        StringBuilder out = new StringBuilder();
        int lines = 1;
        for (char c : value.toCharArray()) {
            if (c == '\n') {
                if (lines >= ProfileData.DESCRIPTION_LINES) {
                    continue;
                }
                lines++;
            } else if (Character.isISOControl(c)) {
                continue;
            }
            out.append(c);
            if (out.length() >= ProfileData.DESCRIPTION_MAX) {
                break;
            }
        }
        return out.toString().strip();
    }

    // -- Evenements -----------------------------------------------------------------------------

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && data(player).firstSeen() == 0L) {
            save(player, data(player).withFirstSeen(System.currentTimeMillis()));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        WATCHING.remove(event.getEntity().getUUID());
        TABS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("vitrine")
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    open(player, player, 0);
                    return 1;
                })
                .then(Commands.argument("joueur", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                context.getSource().getServer().getPlayerNames(), builder))
                        .executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            String name = StringArgumentType.getString(context, "joueur");
                            ServerPlayer target = context.getSource().getServer().getPlayerList()
                                    .getPlayerByName(name);
                            if (target == null) {
                                context.getSource().sendFailure(Component.literal("Le joueur " + name
                                        + " n'est pas en ligne.").withStyle(ChatFormatting.RED));
                                return 0;
                            }
                            open(player, target, 0);
                            return 1;
                        })));
    }
}
