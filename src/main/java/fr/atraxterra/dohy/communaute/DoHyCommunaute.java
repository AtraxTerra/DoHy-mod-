package fr.atraxterra.dohy.communaute;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.Collection;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Les evenements communautaires ({@link CommunityEvents}) : la progression des joueurs, le total du
 * serveur, le depot, la commande {@code /evenement}, un mot a la connexion pendant un evenement, et
 * le solde d'un evenement fini.
 */
@EventBusSubscriber
public final class DoHyCommunaute {

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, DoHy.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, DoHy.MOD_ID);

    /** Ce que le joueur a fait pour l'evenement : garde a la mort. */
    public static final Supplier<AttachmentType<CommunityProgress>> PROGRESS = ATTACHMENTS.register(
            "community_event", () -> AttachmentType.builder(() -> CommunityProgress.NONE)
                    .serialize(CommunityProgress.CODEC.fieldOf("progress"), progress -> !progress.isEmpty())
                    .copyOnDeath()
                    .build());

    /** Ce que tous les joueurs ont depose, par edition : garde sur l'Overworld. */
    public static final Supplier<AttachmentType<CommunityProgress.Totals>> TOTALS = ATTACHMENTS.register(
            "community_totals", () -> AttachmentType.builder(() -> CommunityProgress.Totals.NONE)
                    .serialize(CommunityProgress.Totals.CODEC.fieldOf("totals"), totals -> !totals.isEmpty())
                    .build());

    public static final DeferredHolder<MenuType<?>, MenuType<CommunityDepositMenu>> DEPOSIT_MENU =
            MENUS.register("community_deposit", () -> IMenuTypeExtension.create(CommunityDepositMenu::new));

    /** Toutes les minutes, les joueurs connectes : un evenement qui vient de finir est solde. */
    private static final int SETTLE_TICKS = 1200;

    private DoHyCommunaute() {
    }

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        MENUS.register(modBus);
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        CommunityEvents.load(event.getServer());
    }

    /** Un evenement fini est solde ; pendant un evenement, un mot pour le rappeler. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        CommunityEvents.settle(player);
        Optional<CommunityEvents.Edition> running = CommunityEvents.running();
        if (running.isPresent()) {
            CommunityEvents.Edition edition = running.get();
            player.sendSystemMessage(Component.literal("Evenement communautaire : ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(edition.event().name()).withColor(edition.event().titleColor()))
                    .append(Component.literal(", " + CommunityEvents.dates(edition) + ". "
                            + edition.event().phraseCapitalized() + " t'attend au spawn (/evenement).")
                            .withStyle(ChatFormatting.GRAY)));
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % SETTLE_TICKS != 0) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            CommunityEvents.settle(player);
        }
    }

    /**
     * {@code /evenement} montre l'evenement de partout (on depose au spawn). Pour les operateurs,
     * {@code /evenement reset <joueurs>} remet leur progression a zero ({@code /pce reset}).
     */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("evenement")
                .executes(context -> {
                    CommunityScreens.open(context.getSource().getPlayerOrException());
                    return 1;
                })
                .then(Commands.literal("reset")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("joueurs", EntityArgument.players())
                                .executes(context -> {
                                    Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "joueurs");
                                    for (ServerPlayer target : targets) {
                                        CommunityEvents.reset(target);
                                    }
                                    context.getSource().sendSuccess(() -> Component.literal(
                                            "Evenement communautaire remis a zero pour " + targets.size()
                                                    + " joueur(s)."), true);
                                    return targets.size();
                                }))));
    }
}
