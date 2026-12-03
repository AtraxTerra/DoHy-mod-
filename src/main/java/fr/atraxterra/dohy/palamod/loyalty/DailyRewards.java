package fr.atraxterra.dohy.palamod.loyalty;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.ui.view.UiNet;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Le calendrier de fidelite ({@code DailyRewardManager} de PalaLoyalty) : sept jours, chacun son
 * gain. Le premier jour d'un cycle s'ouvre a la premiere connexion, le suivant a la premiere
 * connexion d'un autre jour (« Connecte-toi 7 jours d'affilee ») ; un jour ouvert se reclame quand on
 * veut, tant que le cycle court (quatorze jours apres son debut, {@code completionDelayDays}). A la
 * connexion, l'ecran s'ouvre de lui-meme s'il y a quelque chose a reclamer.
 *
 * <p>Dans PalaLoyalty, un cycle n'est donne qu'aux nouveaux joueurs et a ceux qui reviennent apres une
 * absence ({@code NEW_PLAYER}, {@code INACTIVE_SINCE}) : sur un serveur d'un seul joueur, il ne
 * servirait qu'une fois. Ici, un cycle fini (tout reclame, ou expire) en commence un autre le jour
 * suivant. Le jour est celui des contrats ({@link ContractApi#today()}).
 */
@EventBusSubscriber
public final class DailyRewards {

    /** Le delai avant d'ouvrir l'ecran a la connexion : le monde finit de se charger. */
    private static final int OPEN_DELAY_TICKS = 60;
    /** Le jour change pendant qu'on joue : on regarde une fois par minute. */
    private static final int REFRESH_TICKS = 1200;

    private static final Map<UUID, Integer> PENDING = new ConcurrentHashMap<>();

    /**
     * Ou en est un joueur ({@code DailyRewardPlayer}).
     *
     * @param day        le dernier jour ouvert (1 a la duree du cycle ; 0 : pas de cycle)
     * @param cycleStart le jour (cle des contrats) du debut du cycle
     * @param lastDay    le jour de la derniere connexion comptee
     * @param claimed    les jours reclames, un bit par jour
     */
    public record State(int day, long cycleStart, long lastDay, int claimed) {
        public static final State NONE = new State(0, Long.MIN_VALUE, Long.MIN_VALUE, 0);
        public static final MapCodec<State> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.INT.fieldOf("day").forGetter(State::day),
                Codec.LONG.fieldOf("cycle_start").forGetter(State::cycleStart),
                Codec.LONG.fieldOf("last_day").forGetter(State::lastDay),
                Codec.INT.fieldOf("claimed").forGetter(State::claimed)
        ).apply(instance, State::new));

        public boolean claimed(int day) {
            return day >= 1 && day <= 31 && (claimed & (1 << (day - 1))) != 0;
        }

        /** Ouvert et pas encore reclame. */
        public boolean claimable(int day) {
            return day >= 1 && day <= this.day && !claimed(day);
        }

        public int claimableCount() {
            int count = 0;
            for (int each = 1; each <= day; each++) {
                if (claimable(each)) {
                    count++;
                }
            }
            return count;
        }
    }

    private DailyRewards() {
    }

    public static State state(ServerPlayer player) {
        return player.getData(PalaLoyalty.CALENDAR.get());
    }

    // -- Le calendrier --------------------------------------------------------------------------

    /**
     * Le jour qui passe ({@code refresh}, {@code updateProgression}) : un cycle fini ou expire laisse
     * place a un nouveau, et la premiere connexion d'un autre jour ouvre le jour suivant.
     */
    public static State refresh(ServerPlayer player) {
        State before = state(player);
        State state = before;
        LoyaltyConfig.Calendar calendar = LoyaltyConfig.calendar();
        long today = ContractApi.today();
        if (state.day() > 0) {
            boolean expired = today >= state.cycleStart() + calendar.claimDays();
            boolean complete = Integer.bitCount(state.claimed()) >= calendar.cycleDays() && today > state.lastDay();
            if (expired || complete) {
                state = State.NONE;
            }
        }
        if (state.day() <= 0) {
            state = new State(1, today, today, 0);
        } else if (today > state.lastDay()) {
            state = new State(Math.min(state.day() + 1, calendar.cycleDays()), state.cycleStart(), today,
                    state.claimed());
        }
        if (!state.equals(before)) {
            player.setData(PalaLoyalty.CALENDAR.get(), state);
        }
        return state;
    }

    /** L'ecran, a jour. */
    public static void open(ServerPlayer player) {
        State state = refresh(player);
        LoyaltyConfig.Calendar calendar = LoyaltyConfig.calendar();
        List<LoyaltyView.Slot> slots = new ArrayList<>();
        for (int day = 1; day <= calendar.cycleDays(); day++) {
            LoyaltyConfig.Day reward = calendar.day(day);
            if (reward == null) {
                slots.add(new LoyaltyView.Slot(ItemStack.EMPTY, 0L, List.of()));
                continue;
            }
            slots.add(new LoyaltyView.Slot(LoyaltyConfig.icon(reward.icon()), reward.money(),
                    LoyaltyConfig.shown(reward.items())));
        }
        int daysLeft = (int) Math.max(0L, state.cycleStart() + calendar.claimDays() - ContractApi.today());
        UiNet.show(player, new LoyaltyView(state.day(), state.claimed(), ContractApi.minutesUntilDailyReset(),
                daysLeft, List.copyOf(slots)));
    }

    /** Une action de l'ecran : « claim », le jour en nombre. */
    public static void handle(ServerPlayer player, UiNet.Action action) {
        if ("claim".equals(action.verb())) {
            claim(player, action.amount());
        }
    }

    /** Reclamer un jour : ses gains, puis l'ecran a jour. */
    public static void claim(ServerPlayer player, int day) {
        State state = refresh(player);
        LoyaltyConfig.Day reward = LoyaltyConfig.calendar().day(day);
        if (!state.claimable(day) || reward == null) {
            open(player);
            return;
        }
        player.setData(PalaLoyalty.CALENDAR.get(), new State(state.day(), state.cycleStart(), state.lastDay(),
                state.claimed() | (1 << (day - 1))));
        if (reward.money() > 0) {
            Economy.credit(player, reward.money());
        }
        for (ItemStack stack : LoyaltyConfig.stacks(reward.items())) {
            if (!player.getInventory().add(stack) && !stack.isEmpty()) {
                player.drop(stack, false);
            }
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS,
                0.7f, 1.3f);
        MutableComponent line = Component.literal("Jour " + roman(day) + " : ").withStyle(ChatFormatting.GREEN);
        player.sendSystemMessage(prefix().append(line.append(LoyaltyConfig.describe(reward.money(), reward.items())
                .copy().withStyle(ChatFormatting.GREEN))));
        open(player);
    }

    /** I, II, III... ({@code DailyRewardCardNode}). */
    public static String roman(int day) {
        String[] numerals = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"};
        return day >= 1 && day <= numerals.length ? numerals[day - 1] : String.valueOf(day);
    }

    static MutableComponent prefix() {
        return Component.literal("[Fidelite] ").withStyle(ChatFormatting.GOLD);
    }

    // -- Evenements ------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        LoyaltyConfig.load(event.getServer());
    }

    /** A la connexion ({@code DailyRewardLoginListener}) : le jour avance, l'ecran s'ouvre s'il y a a prendre. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || fr.atraxterra.dohy.teammate.PlayerBots.isBot(player)) {
            return;
        }
        if (refresh(player).claimableCount() > 0) {
            PENDING.put(player.getUUID(), player.tickCount + OPEN_DELAY_TICKS);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Integer at = PENDING.get(player.getUUID());
        if (at != null && player.tickCount >= at) {
            PENDING.remove(player.getUUID());
            // Pas par-dessus un coffre ou une machine ouverte : un rappel dans le chat suffit.
            if (player.containerMenu == player.inventoryMenu) {
                open(player);
            } else {
                remind(player, refresh(player));
            }
            return;
        }
        if (player.tickCount % REFRESH_TICKS != 0) {
            return;
        }
        // Le jour change pendant qu'on joue (serveur ouvert jour et nuit) : un jour de plus, un rappel.
        State before = state(player);
        State after = refresh(player);
        if (after.day() != before.day() || after.cycleStart() != before.cycleStart()) {
            remind(player, after);
        }
    }

    private static void remind(ServerPlayer player, State state) {
        if (state.claimable(state.day())) {
            player.sendSystemMessage(prefix().append(Component.literal("Jour " + roman(state.day())
                    + " disponible : /fidelite").withStyle(ChatFormatting.YELLOW)));
        }
    }

    /** {@code /fidelite} : l'ecran du calendrier. */
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("fidelite").executes(context -> {
            open(context.getSource().getPlayerOrException());
            return 1;
        }));
    }
}
