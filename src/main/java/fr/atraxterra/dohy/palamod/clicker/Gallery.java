package fr.atraxterra.dohy.palamod.clicker;

import fr.atraxterra.dohy.palamod.clicker.ClickerData.GalleryState;
import fr.atraxterra.dohy.palamod.clicker.GalleryConfig.Card;
import fr.atraxterra.dohy.palamod.clicker.GalleryConfig.Rarity;
import fr.atraxterra.dohy.palamod.clicker.GalleryConfig.Settings;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/**
 * La galerie du clicker : des images et des videos a collectionner (demande du 2026-12-11).
 *
 * <p>Une <b>pochette</b> donne une carte, tiree d'abord par rarete (au poids de chaque
 * rarete qui a des cartes), puis au hasard parmi les cartes de cette rarete. Elle coute
 * quelques minutes de production des namuus, jamais moins qu'un minimum ; la premiere
 * visite en offre une, puis chaque palier de ClicCoins recoltes (10 K, 100 K, 1 M...). Un
 * <b>doublon</b> rend des eclats, et les eclats <b>fabriquent</b> la carte qu'on choisit :
 * la collection se termine toujours. Tout se regle dans {@link GalleryConfig}.
 */
public final class Gallery {

    private Gallery() {
    }

    /**
     * Les pochettes offertes : celle de la premiere visite, puis une par palier de ClicCoins
     * recoltes. Rien tant que la galerie n'a pas de carte : les paliers attendent, et
     * arrivent ensemble avec les premieres images.
     */
    static void refresh(ServerPlayer player, ClickerData data) {
        Settings settings = GalleryConfig.get();
        if (settings.cards().isEmpty() || data.isEmpty()) {
            return;
        }
        GalleryState state = data.gallery;
        List<String> reasons = new ArrayList<>();
        int gained = 0;
        if (!state.welcomed) {
            state.welcomed = true;
            gained++;
            reasons.add("bienvenue");
        }
        int reached = milestones(settings, data.total);
        if (reached > state.milestones) {
            gained += reached - state.milestones;
            reasons.add(ClickerFormat.compact(threshold(settings, reached)) + " ClicCoins recoltes");
            state.milestones = reached;
        }
        if (gained > 0) {
            state.free += gained;
            player.sendSystemMessage(Component.literal("[Clicker] ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal("Galerie : " + (gained > 1 ? gained + " pochettes offertes" :
                            "une pochette offerte") + " (" + String.join(", ", reasons) + ").")
                            .withStyle(ChatFormatting.LIGHT_PURPLE)));
        }
    }

    /** Les paliers que ce total a passes. */
    static int milestones(Settings settings, double total) {
        int count = 0;
        double threshold = settings.firstMilestone();
        while (total >= threshold && count < 64) {
            count++;
            threshold *= settings.milestoneFactor();
        }
        return count;
    }

    /** Le palier numero {@code count} (le premier est 1). */
    private static double threshold(Settings settings, int count) {
        return settings.firstMilestone() * Math.pow(settings.milestoneFactor(), Math.max(0, count - 1));
    }

    /** Le prix d'une pochette : quelques minutes de production, arrondi a deux chiffres. */
    static double packPrice(Settings settings, ClickerData data) {
        double raw = Math.max(settings.packMinimum(), settings.packSeconds() * data.rps());
        double scale = Math.pow(10.0d, Math.max(0, Math.floor(Math.log10(raw)) - 1));
        return Math.ceil(raw / scale) * scale;
    }

    /** Ouvre une pochette : une offerte s'il y en a, sinon payee en ClicCoins. */
    static boolean openPack(ServerPlayer player, ClickerData data) {
        Settings settings = GalleryConfig.get();
        if (settings.cards().isEmpty()) {
            return false;
        }
        GalleryState state = data.gallery;
        boolean free = state.free > 0;
        if (free) {
            state.free--;
        } else {
            double price = packPrice(settings, data);
            if (data.points < price) {
                return false;
            }
            data.add(-price);
        }
        Card card = draw(settings, player.getRandom());
        boolean fresh = state.owned.add(card.id());
        int shards = fresh ? 0 : settings.rarities().get(card.rarity()).duplicate();
        state.shards += shards;
        state.opened++;
        reveal(data, card.id(), fresh, shards, free, false);
        return true;
    }

    /** Une carte au hasard : une rarete au poids (parmi celles qui ont des cartes), puis une de ses cartes. */
    static Card draw(Settings settings, RandomSource random) {
        List<Rarity> rarities = settings.rarities();
        int[] weights = new int[rarities.size()];
        int total = 0;
        for (Card card : settings.cards()) {
            if (weights[card.rarity()] == 0) {
                weights[card.rarity()] = Math.max(0, rarities.get(card.rarity()).weight());
                total += weights[card.rarity()];
            }
        }
        int rarity = settings.cards().getFirst().rarity();
        if (total > 0) {
            int roll = random.nextInt(total);
            for (int index = 0; index < weights.length; index++) {
                if (roll < weights[index]) {
                    rarity = index;
                    break;
                }
                roll -= weights[index];
            }
        }
        List<Card> pool = new ArrayList<>();
        for (Card card : settings.cards()) {
            if (card.rarity() == rarity) {
                pool.add(card);
            }
        }
        return pool.get(random.nextInt(pool.size()));
    }

    /** Fabrique une carte qu'on n'a pas, avec des eclats. */
    static boolean craft(ServerPlayer player, ClickerData data, String id) {
        Settings settings = GalleryConfig.get();
        Card card = settings.card(id);
        GalleryState state = data.gallery;
        if (card == null || state.owns(id)) {
            return false;
        }
        int cost = settings.rarities().get(card.rarity()).craft();
        if (state.shards < cost) {
            return false;
        }
        state.shards -= cost;
        state.owned.add(id);
        reveal(data, id, true, cost, false, true);
        return true;
    }

    private static void reveal(ClickerData data, String id, boolean fresh, int shards, boolean free,
                               boolean crafted) {
        data.revealSeq++;
        data.revealId = id;
        data.revealFresh = fresh;
        data.revealShards = shards;
        data.revealFree = free;
        data.revealCrafted = crafted;
    }

    /** Ce que l'ecran montre de la galerie. */
    static ClickerView.Gallery view(ClickerData data) {
        Settings settings = GalleryConfig.get();
        // La chance de chaque rarete : son poids, parmi les raretes qui ont des cartes.
        boolean[] stocked = new boolean[settings.rarities().size()];
        for (Card card : settings.cards()) {
            stocked[card.rarity()] = true;
        }
        int total = 0;
        for (int index = 0; index < stocked.length; index++) {
            total += stocked[index] ? settings.rarities().get(index).weight() : 0;
        }
        List<ClickerView.Gallery.Rarity> rarities = new ArrayList<>();
        for (int index = 0; index < stocked.length; index++) {
            Rarity rarity = settings.rarities().get(index);
            float chance = stocked[index] && total > 0 ? rarity.weight() * 100.0f / total : 0.0f;
            rarities.add(new ClickerView.Gallery.Rarity(rarity.name(), rarity.color(), rarity.craft(), chance));
        }
        List<ClickerView.Gallery.Card> cards = new ArrayList<>();
        for (Card card : settings.cards()) {
            cards.add(new ClickerView.Gallery.Card(card.id(), card.title(), card.rarity(), card.video(),
                    data.gallery.owns(card.id()), card.width(), card.height(), card.seconds(), card.sound()));
        }
        return new ClickerView.Gallery(rarities, cards, data.gallery.shards, data.gallery.free,
                packPrice(settings, data), data.gallery.opened, new ClickerView.Gallery.Reveal(data.revealSeq,
                data.revealId, data.revealFresh, data.revealShards, data.revealFree, data.revealCrafted));
    }
}
