package fr.atraxterra.dohy.guide.ariane;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.guide.DoHyGuide;
import fr.atraxterra.dohy.ui.Toasts;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Le didacticiel d'Arty : Ariane, le guide pas a pas de Paladium, avec les etapes de DoHy
 * ({@link ArianeStep}).
 *
 * <p>Comme dans le jar : une etape a la fois, son nom et sa consigne en haut de l'ecran, et a son
 * ouverture un dialogue d'Arty (son visage, son texte qui s'ecrit, « appuie sur une touche », et le
 * lien « passer le didacticiel »). L'etape se termine d'elle-meme quand le joueur a fait ce qu'elle
 * demande (lu deux fois par seconde) : une notification, le son du jar, et l'etape suivante. Le
 * premier dialogue demande s'il veut la visite ; la derniere etape donne un cadeau.
 *
 * <p>Un nouveau joueur le commence a sa premiere connexion, une fois arrive au spawn ; celui qui
 * jouait deja est prevenu une fois qu'il existe. {@code /didacticiel} le reprend (ou le recommence,
 * s'il est fini), {@code /didacticiel passer} le passe.
 */
@EventBusSubscriber
public final class Ariane {

    /** Un nouveau joueur : moins d'une minute de jeu a sa premiere connexion (comme l'arrivee au spawn). */
    private static final int NEWCOMER_TICKS = 1200;
    /** Le didacticiel d'un nouveau joueur s'ouvre apres son arrivee au spawn. */
    private static final int START_DELAY = 140;
    /** Les etapes se lisent deux fois par seconde. */
    private static final int CHECK_TICKS = 10;
    /** Le cadeau de la fin. */
    private static final long REWARD_MONEY = 10_000L;
    private static final Identifier REWARD_KEY = Identifier.fromNamespaceAndPath("palamod", "crate_key_amethyst");

    /** Les nouveaux joueurs dont le didacticiel attend leur arrivee : l'heure du serveur ou il s'ouvre. */
    private static final Map<UUID, Integer> PENDING = new ConcurrentHashMap<>();

    private Ariane() {
    }

    static ArianeData data(ServerPlayer player) {
        return player.getData(DoHyGuide.ARIANE.get());
    }

    private static void save(ServerPlayer player, ArianeData data) {
        player.setData(DoHyGuide.ARIANE.get(), data);
    }

    // -- Commencer, reprendre, passer ------------------------------------------------------------

    /** Commence le didacticiel depuis sa premiere etape. */
    public static void start(ServerPlayer player) {
        save(player, data(player).restarted());
        begin(player, ArianeStep.values()[0]);
    }

    /** {@code /didacticiel} : l'etape en cours et son dialogue ; fini ou passe, tout recommence. */
    public static void resume(ServerPlayer player) {
        ArianeData data = data(player);
        ArianeStep step = ArianeStep.byId(data.current());
        if (step == null) {
            start(player);
            return;
        }
        sync(player);
        dialog(player, step);
    }

    /** « Passer le didacticiel » : les etapes qui restent sont passees. */
    public static void skip(ServerPlayer player) {
        ArianeData data = data(player);
        if (!data.running()) {
            return;
        }
        ArianeData next = data.end(ArianeData.SKIPPED);
        for (ArianeStep step : ArianeStep.values()) {
            if (!next.states().containsKey(step.id())) {
                java.util.Map<String, String> states = new java.util.HashMap<>(next.states());
                states.put(step.id(), ArianeData.SKIPPED);
                next = new ArianeData("", Map.copyOf(states), 0L, false, next.hinted(), next.rewarded());
            }
        }
        save(player, next);
        sync(player);
        player.sendSystemMessage(Component.literal("Arty : d'accord ! Si tu changes d'avis, tape /didacticiel.")
                .withStyle(ChatFormatting.GOLD));
        DoHy.LOGGER.info("Didacticiel passe par {}", player.getGameProfile().name());
    }

    /** Ouvre une etape : son compte de depart, le haut de l'ecran, le dialogue d'Arty. */
    private static void begin(ServerPlayer player, ArianeStep step) {
        save(player, data(player).begin(step, step.measure(player)));
        // une etape deja faite (le joueur est deja au spawn, son kit de depart est pris) passe sans dialogue
        if (step.alreadyDone(player)) {
            complete(player, step);
            return;
        }
        sync(player);
        dialog(player, step);
    }

    /** L'etape est faite : la notification et le son du jar, puis la suivante. */
    private static void complete(ServerPlayer player, ArianeStep step) {
        save(player, data(player).end(ArianeData.SUCCESS));
        if (step != ArianeStep.WELCOME) {
            Toasts.send(player, new ItemStack(Items.WRITABLE_BOOK), "ETAPE TERMINEE", step.title(),
                    "Didacticiel d'Arty", 0xFFFF9A1F, "ariane");
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS,
                    0.5f, 2.0f);
        }
        ArianeStep next = step.next();
        if (next == null) {
            sync(player);
            DoHy.LOGGER.info("Didacticiel fini par {}", player.getGameProfile().name());
            return;
        }
        begin(player, next);
    }

    /** Le dialogue d'une etape ; l'accueil finit sur « oui » et « non ». */
    private static void dialog(ServerPlayer player, ArianeStep step) {
        List<String> options = step == ArianeStep.WELCOME ? List.of("Oui", "Non") : List.of();
        PacketDistributor.sendToPlayer(player, new ArianeNet.Dialog(step.id(), step.pages(), options, true));
    }

    /** Le haut de l'ecran : l'etape en cours, ou rien. */
    static void sync(ServerPlayer player) {
        ArianeStep step = ArianeStep.byId(data(player).current());
        ArianeNet.Overlay overlay = step == null ? ArianeNet.Overlay.NONE
                : new ArianeNet.Overlay(step.ordinal() + 1, ArianeStep.values().length, step.title(),
                step.description());
        PacketDistributor.sendToPlayer(player, overlay);
    }

    /** La reponse du joueur a un dialogue. */
    static void reply(ServerPlayer player, String stepId, int choice) {
        ArianeData data = data(player);
        ArianeStep step = ArianeStep.byId(data.current());
        if (step == null || !step.id().equals(stepId)) {
            return;
        }
        if (choice == ArianeNet.SKIP) {
            skip(player);
            return;
        }
        if (step == ArianeStep.WELCOME) {
            if (choice == 0) {
                complete(player, step);
            } else if (choice == 1) {
                skip(player);
            }
            return;
        }
        if (step == ArianeStep.END && choice == ArianeNet.READ) {
            reward(player);
            complete(player, step);
        }
    }

    /** Le cadeau de la fin : de l'argent et une cle de box Amethyste, une fois seulement. */
    private static void reward(ServerPlayer player) {
        ArianeData data = data(player);
        if (data.rewarded()) {
            player.sendSystemMessage(Component.literal("Arty : ton cadeau, tu l'as deja eu ! Mais bravo quand meme.")
                    .withStyle(ChatFormatting.GOLD));
            return;
        }
        save(player, data.withRewarded());
        Economy.credit(player, REWARD_MONEY);
        BuiltInRegistries.ITEM.getOptional(REWARD_KEY).filter(item -> item != Items.AIR).ifPresent(item -> {
            ItemStack stack = new ItemStack(item);
            if (!player.getInventory().add(stack) || !stack.isEmpty()) {
                player.drop(stack, false);
            }
        });
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS,
                0.8f, 1.2f);
        player.sendSystemMessage(Component.literal("Arty : voila ton cadeau, 10 000 $ et une cle de box Amethyste."
                + " Bon jeu !").withStyle(ChatFormatting.GOLD));
    }

    /** Un ecran du kit s'ouvre ({@code UiNet.show}) : il compte pour une etape qui le demande. */
    public static void viewed(ServerPlayer player, Identifier view) {
        ArianeData data = data(player);
        ArianeStep step = ArianeStep.byId(data.current());
        if (step != null && step.goal() == ArianeStep.Goal.VIEW && view.equals(step.view()) && !data.seen()) {
            save(player, data.withSeen());
        }
    }

    // -- Les evenements --------------------------------------------------------------------------

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || fr.atraxterra.dohy.teammate.PlayerBots.isBot(player)) {
            return;
        }
        ArianeData data = data(player);
        if (data.running()) {
            sync(player);
            return;
        }
        if (data.started() || data.hinted()) {
            return;
        }
        boolean fresh = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) < NEWCOMER_TICKS;
        if (fresh) {
            PENDING.put(player.getUUID(), player.level().getServer().getTickCount() + START_DELAY);
        } else {
            save(player, data.withHinted());
            player.sendSystemMessage(Component.literal("Arty peut te faire visiter le mod, pas a pas : /didacticiel.")
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        int now = event.getServer().getTickCount();
        if (now % CHECK_TICKS != 0) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            Integer due = PENDING.get(player.getUUID());
            if (due != null && now >= due) {
                PENDING.remove(player.getUUID());
                if (!data(player).started()) {
                    start(player);
                }
                continue;
            }
            ArianeData data = data(player);
            ArianeStep step = ArianeStep.byId(data.current());
            if (step != null && step.reached(player, data.baseline(), data.seen())) {
                complete(player, step);
            }
        }
    }

    /** {@code /didacticiel} et {@code /didacticiel passer}. */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("didacticiel")
                .executes(context -> {
                    resume(context.getSource().getPlayerOrException());
                    return 1;
                })
                .then(Commands.literal("passer").executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    if (!data(player).running()) {
                        player.sendSystemMessage(Component.literal("Pas de didacticiel en cours : /didacticiel le "
                                + "commence.").withStyle(ChatFormatting.GRAY));
                        return 0;
                    }
                    skip(player);
                    return 1;
                })));
    }
}
