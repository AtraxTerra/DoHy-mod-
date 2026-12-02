package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.util.MoneyFormat;
import fr.atraxterra.dohy.util.RealClock;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Le Filon riche ({@code MinerBoostManager} de la V13), le boost de grotte : paye, il double les
 * ressources que la grotte du joueur garde en place, moins de trajet entre deux coups de pioche ; les
 * geodes, elles, restent aussi nombreuses. Il dure 30 minutes passees dans la grotte : ailleurs, il est
 * en pause. Une heure de boost par jour au plus (le quota de la V13 se compte en temps), remise a zero
 * a 5 h, heure du serveur.
 *
 * <p>La V13 le paie en PB, d'un prix fixe par la configuration du serveur de Paladium ; ici en
 * dollars, au taux de DoHy (1 PB = 1 000 $). Le prix, la duree, le quota et la densite sont ceux de
 * DoHy : la configuration de Paladium n'est pas dans le jar.
 */
@EventBusSubscriber
public final class CaveBoost {

    /** 10 PB. */
    public static final long PRICE = 10_000L;
    /** Les secondes de grotte d'un achat. */
    public static final int DURATION = 30 * 60;
    /** Les secondes de boost d'une journee. */
    public static final int DAILY = 60 * 60;
    /** Les ressources en place, multipliees. */
    public static final double DENSITY = 2.0d;
    /** L'heure ou le quota revient. */
    public static final int RESET_HOUR = 5;

    private CaveBoost() {
    }

    /** L'icone du boost dans les effets en cours : un effet sans comportement propre. */
    public static final class Marker extends MobEffect {
        public Marker() {
            super(MobEffectCategory.BENEFICIAL, 0xC084FC);
        }
    }

    static boolean active(FallendorData data) {
        return data.boostLeft > 0;
    }

    /** Les ressources que la strate garde en place : sa cible, multipliee pendant le boost. */
    static int target(FallendorData data, int k) {
        int base = Stratum.of(k).target();
        return active(data) ? (int) Math.round(base * DENSITY) : base;
    }

    /** La densite des ressources a cet instant : celle du boost, ou 1. */
    static double density(FallendorData data) {
        return active(data) ? DENSITY : 1.0d;
    }

    /** Le temps de boost qui reste aujourd'hui, en secondes. */
    public static int dailyLeft(FallendorData data) {
        return data.boostDay == RealClock.dayKey(RESET_HOUR) ? Math.max(0, DAILY - data.boostUsed) : DAILY;
    }

    /** Dans sa grotte : pas a la surface, pas dans la grotte d'un autre. */
    public static boolean inCave(ServerPlayer player) {
        CaveShape shape = Fallendor.inFallendor(player) ? Fallendor.shape(player) : null;
        return shape != null && shape.inSlot(player.getX());
    }

    /** Ce qui empeche d'acheter, ou {@code null} ; dans l'ordre de la V13. */
    public static String reason(ServerPlayer player, FallendorData data) {
        if (active(data)) {
            return "Ton Filon riche est deja actif";
        }
        if (dailyLeft(data) <= 0) {
            return "Deja utilise aujourd'hui, revient dans " + minutes(RealClock.minutesUntilNextDay(RESET_HOUR));
        }
        if (!inCave(player)) {
            return "Disponible dans ta grotte";
        }
        long balance = Economy.balance(player);
        if (balance < PRICE) {
            return "Il te manque " + MoneyFormat.exact(PRICE - balance) + " $";
        }
        return null;
    }

    /** L'achat, depuis l'ecran des strates : le boost court aussitot, la grotte se remplit. */
    public static boolean buy(ServerPlayer player) {
        FallendorData data = Fallendor.data(player);
        String reason = reason(player, data);
        if (reason != null) {
            player.sendSystemMessage(Component.literal(reason + ".").withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!Economy.tryDebit(player, PRICE)) {
            player.sendSystemMessage(Component.literal("Il te manque " + MoneyFormat.exact(PRICE
                    - Economy.balance(player)) + " $.").withStyle(ChatFormatting.RED), true);
            return false;
        }
        long today = RealClock.dayKey(RESET_HOUR);
        if (data.boostDay != today) {
            data.boostDay = today;
            data.boostUsed = 0;
        }
        int length = Math.min(DURATION, dailyLeft(data));
        data.boostUsed += length;
        data.boostLeft = length;
        Fallendor.topUp(player, data);
        show(player, data);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS,
                0.8f, 1.4f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                1.0f, 1.2f);
        player.sendSystemMessage(Component.literal("Filon riche active : ta grotte garde deux fois plus de minerais"
                + " pendant " + minutes(length / 60) + ". Le temps ne s'ecoule que dans ta grotte.")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        return true;
    }

    /** Chaque seconde passee dans sa grotte : le boost s'ecoule, l'icone le suit. */
    static void second(ServerPlayer player, FallendorData data) {
        if (!active(data)) {
            return;
        }
        data.boostLeft--;
        if (data.boostLeft > 0) {
            show(player, data);
            return;
        }
        hide(player);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS,
                0.7f, 1.2f);
        player.sendSystemMessage(Component.literal("Ton ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal("Filon riche").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" est termine : ta grotte retrouve sa quantite de minerais habituelle.")
                        .withStyle(ChatFormatting.GRAY)));
    }

    /** L'icone « Filon riche » des effets en cours, a la duree qui reste ; refaite si elle s'en ecarte. */
    private static void show(ServerPlayer player, FallendorData data) {
        int ticks = data.boostLeft * 20;
        MobEffectInstance current = player.getEffect(DoHyFallendor.FILON_RICHE);
        if (current != null && Math.abs(current.getDuration() - ticks) <= 40) {
            return;
        }
        player.removeEffect(DoHyFallendor.FILON_RICHE);
        player.addEffect(new MobEffectInstance(DoHyFallendor.FILON_RICHE, ticks, 0, false, false, true));
    }

    /** En pause (hors de la grotte) ou fini : plus d'icone. */
    static void hide(ServerPlayer player) {
        if (player.hasEffect(DoHyFallendor.FILON_RICHE)) {
            player.removeEffect(DoHyFallendor.FILON_RICHE);
        }
    }

    /** Sorti des grottes : le boost se met en pause. */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getFrom() == Fallendor.DIMENSION && event.getEntity() instanceof ServerPlayer player) {
            hide(player);
        }
    }

    /** Revenu ailleurs que dans sa grotte : pas d'icone d'un boost en pause. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !inCave(player)) {
            hide(player);
        }
    }

    /** « 30 min », « 1 h », « 2 h 15 ». */
    static String minutes(long minutes) {
        if (minutes < 60) {
            return Math.max(1L, minutes) + " min";
        }
        long hours = minutes / 60;
        long rest = minutes % 60;
        return rest == 0 ? hours + " h" : hours + " h " + (rest < 10 ? "0" : "") + rest;
    }
}
