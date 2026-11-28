package fr.atraxterra.dohy.palamod.foundry;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.palamod.yggdrasil.Mastery;
import fr.atraxterra.dohy.palamod.yggdrasil.MasteryConfig;
import fr.atraxterra.dohy.ui.Toasts;
import fr.atraxterra.dohy.ui.view.UiNet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * La Fonderie ancestrale ({@code FoundryForgeService} du jar).
 *
 * <p><b>Ouvrir</b> : un clic droit sur la forge envoie ses recettes, et pour chacune la maitrise qui
 * la ferme encore au joueur. <b>Forger</b> : l'ecran demande une recette ; le serveur verifie la forge
 * (la meme, a huit blocs au plus), la recette, la maitrise, que personne ne forge deja (« La Fonderie
 * est occupee »), et les ingredients (« Il te manque des ressources »). Il les prend, donne l'objet
 * tout de suite (fermer l'ecran pendant le rituel ne fait rien perdre) et lance le rituel.
 *
 * <p>Comme dans le jar, il n'y a qu'un rituel a la fois sur le serveur : pendant ses 5,4 secondes la
 * forge est occupee. A la fin, tout le serveur l'apprend : « [Fonderie] X a forge Y a la Fonderie
 * ancestrale. », l'objet en survol, et le son de la recuperation.
 */
@EventBusSubscriber
public final class Foundry {

    /** La forge ouverte par chaque joueur. */
    private static final Map<UUID, BlockPos> SESSIONS = new ConcurrentHashMap<>();
    /** Le dernier rituel accepte de chaque joueur : l'ecran le lance quand le compteur change. */
    private static final Map<UUID, Long> FORGED = new ConcurrentHashMap<>();
    private static final Map<UUID, String> FORGED_RECIPE = new ConcurrentHashMap<>();
    private static long counter;

    /** Le rituel en cours sur le serveur, ou {@code null}. */
    private static volatile Forging forging;

    /** Un rituel : qui forge, quoi, et quand la forge se libere (et l'annonce part). */
    private record Forging(UUID player, String name, ItemStack result, long releaseAt) {
    }

    private Foundry() {
    }

    // -- Ouvrir ------------------------------------------------------------------------------------

    public static void open(ServerPlayer player, BlockPos pos) {
        if (FoundryConfig.recipes().isEmpty()) {
            refuse(player, "La Fonderie ancestrale n'a aucune recette pour l'instant", "");
            return;
        }
        SESSIONS.put(player.getUUID(), pos.immutable());
        show(player);
    }

    /** La vue, a jour : les recettes et, pour chacune, la maitrise qui manque encore. */
    public static void show(ServerPlayer player) {
        BlockPos pos = SESSIONS.get(player.getUUID());
        if (pos == null) {
            return;
        }
        Set<String> unlocked = Mastery.unlocked(player);
        List<FoundryView.Recipe> recipes = new ArrayList<>();
        for (FoundryConfig.Recipe recipe : FoundryConfig.recipes()) {
            String mastery = "";
            String branch = "";
            int branchColor = 0xFF8C8B93;
            String requirement = "";
            boolean locked = false;
            if (recipe.mastery().isPresent()) {
                String id = recipe.mastery().get();
                MasteryConfig.Node node = MasteryConfig.node(id);
                MasteryConfig.Branch owner = MasteryConfig.branchOf(id);
                mastery = node == null ? id : node.name();
                if (owner != null) {
                    branch = owner.name();
                    branchColor = owner.color();
                }
                if (node != null && !node.requirements().isEmpty()) {
                    MasteryConfig.Requirement first = node.requirements().getFirst();
                    requirement = first.job().display() + " niveau " + first.level();
                }
                locked = !unlocked.contains(id);
            }
            List<FoundryView.Ingredient> ingredients = new ArrayList<>();
            for (FoundryConfig.Ingredient ingredient : recipe.ingredients()) {
                ingredients.add(new FoundryView.Ingredient(ingredient.icon(), ingredient.count(),
                        ingredient.name().orElse(""), ingredient.textColor(), ingredient.outlineColor()));
            }
            recipes.add(new FoundryView.Recipe(recipe.id(), recipe.result(), recipe.name().orElse(""),
                    recipe.textColor(), recipe.outlineColor(), mastery, branch, branchColor, requirement, locked,
                    List.copyOf(ingredients)));
        }
        UiNet.show(player, new FoundryView(pos, List.copyOf(recipes), FORGED.getOrDefault(player.getUUID(), 0L),
                FORGED_RECIPE.getOrDefault(player.getUUID(), ""), (float) FoundryConfig.duration()));
    }

    // -- Forger ------------------------------------------------------------------------------------

    /** Une action de l'ecran : « forge », la recette en argument. */
    public static void handle(ServerPlayer player, UiNet.Action action) {
        if (!"forge".equals(action.verb())) {
            return;
        }
        BlockPos pos = SESSIONS.get(player.getUUID());
        if (pos == null || !player.level().getBlockState(pos).is(PalaFoundry.FORGE.get())
                || player.distanceToSqr(pos.getX() + 0.5d, pos.getY() + 0.5d, pos.getZ() + 0.5d)
                > FoundryConfig.maxDistance() * FoundryConfig.maxDistance()) {
            refuse(player, "Trop loin de la Fonderie",
                    "Approche-toi a moins de " + Math.round(FoundryConfig.maxDistance()) + " blocs");
            return;
        }
        FoundryConfig.Recipe recipe = FoundryConfig.recipe(action.argument());
        if (recipe == null) {
            refuse(player, "Les recettes ont change", "La liste vient d'etre mise a jour");
            show(player);
            return;
        }
        if (recipe.mastery().isPresent() && !Mastery.unlocked(player).contains(recipe.mastery().get())) {
            MasteryConfig.Node node = MasteryConfig.node(recipe.mastery().get());
            refuse(player, "Il te faut une maitrise", node == null ? recipe.mastery().get() : node.name());
            show(player);
            return;
        }
        Forging current = forging;
        if (current != null && System.currentTimeMillis() < current.releaseAt()) {
            if (current.player().equals(player.getUUID())) {
                refuse(player, "Ton rituel n'est pas fini", "");
            } else {
                refuse(player, "La Fonderie est occupee", current.name() + " forge en ce moment");
            }
            return;
        }
        if (!player.getAbilities().instabuild && !consume(player, recipe.ingredients())) {
            refuse(player, "Il te manque des ressources", "Les quantites en rouge te manquent");
            show(player);
            return;
        }
        ItemStack result = recipe.result();
        give(player, result.copy());
        player.containerMenu.broadcastChanges();
        long duration = Math.round(FoundryConfig.duration() * 1000.0d);
        forging = new Forging(player.getUUID(), player.getGameProfile().name(), result, System.currentTimeMillis() + duration);
        counter++;
        FORGED.put(player.getUUID(), counter);
        FORGED_RECIPE.put(player.getUUID(), recipe.id());
        DoHy.LOGGER.info("Fonderie : {} forge {} ({})", player.getGameProfile().name(), recipe.id(),
                result.getCount());
        show(player);
    }

    /** Il les a tous ? Alors on les prend : les outils les moins precieux d'abord. */
    private static boolean consume(ServerPlayer player, List<FoundryConfig.Ingredient> ingredients) {
        for (FoundryConfig.Ingredient ingredient : ingredients) {
            if (count(player, ingredient.resolved()) < ingredient.count()) {
                return false;
            }
        }
        for (FoundryConfig.Ingredient ingredient : ingredients) {
            take(player, ingredient.resolved(), ingredient.count());
        }
        player.getInventory().setChanged();
        return true;
    }

    /** Les cases portees : la barre et le sac (ni l'armure, ni la seconde main). */
    private static final int CARRIED_SLOTS = 36;

    static int count(ServerPlayer player, Item item) {
        int count = 0;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < CARRIED_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /**
     * Prend {@code wanted} objets. Pour un outil ou une armure, la forge prend d'abord celui qui vaut
     * le moins : pas un objet deja forge, pas un objet enchante, le plus use.
     */
    private static void take(ServerPlayer player, Item item, int wanted) {
        Inventory inventory = player.getInventory();
        List<Integer> slots = new ArrayList<>();
        for (int slot = 0; slot < CARRIED_SLOTS; slot++) {
            if (inventory.getItem(slot).is(item)) {
                slots.add(slot);
            }
        }
        slots.sort(Comparator.comparingInt((Integer slot) -> forged(inventory.getItem(slot)) ? 1 : 0)
                .thenComparingInt(slot -> enchanted(inventory.getItem(slot)) ? 1 : 0)
                .thenComparingInt(slot -> -inventory.getItem(slot).getDamageValue()));
        int left = wanted;
        for (int slot : slots) {
            if (left <= 0) {
                break;
            }
            ItemStack stack = inventory.getItem(slot);
            int part = Math.min(left, stack.getCount());
            stack.shrink(part);
            left -= part;
        }
    }

    /** Un objet sorti de la fonderie. */
    public static boolean forged(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains(FoundryConfig.MARK);
    }

    private static boolean enchanted(ItemStack stack) {
        ItemEnchantments enchantments = stack.get(DataComponents.ENCHANTMENTS);
        return enchantments != null && !enchantments.isEmpty();
    }

    /** Donne, et pose au sol ce qui ne rentre pas. */
    private static void give(ServerPlayer player, ItemStack stack) {
        int left = stack.getCount();
        int max = Math.max(1, stack.getMaxStackSize());
        while (left > 0) {
            ItemStack part = stack.copyWithCount(Math.min(max, left));
            left -= part.getCount();
            player.getInventory().add(part);
            if (!part.isEmpty()) {
                player.drop(part, false);
            }
        }
    }

    // -- L'annonce ---------------------------------------------------------------------------------

    /** La fin du rituel : tout le serveur l'apprend ({@code FoundryForgeBroadcaster}). */
    private static void announce(MinecraftServer server, Forging done) {
        MutableComponent item = done.result().getHoverName().copy();
        if (done.result().getCount() > 1) {
            item.append(Component.literal(" x" + done.result().getCount()).withStyle(ChatFormatting.DARK_GRAY));
        }
        MutableComponent hover = hover(done.result());
        MutableComponent line = Component.literal("[").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal("Fonderie").withStyle(ChatFormatting.GOLD))
                .append(Component.literal("] ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(done.name()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" a forge ").withStyle(ChatFormatting.GRAY))
                .append(item.withStyle(style -> style.withColor(ChatFormatting.GOLD)
                        .withHoverEvent(new HoverEvent.ShowText(hover))))
                .append(Component.literal(" a la ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal("Fonderie ancestrale").withStyle(ChatFormatting.GOLD))
                .append(Component.literal(".").withStyle(ChatFormatting.GRAY));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(Component.empty());
            player.sendSystemMessage(line);
            player.sendSystemMessage(Component.empty());
            player.connection.send(new ClientboundSoundPacket(PalaFoundry.RECOVER, SoundSource.MASTER, player.getX(),
                    player.getY(), player.getZ(), 0.7f, 1.0f, player.getRandom().nextLong()));
        }
    }

    /**
     * Un refus : une notification par-dessus l'ecran de la forge (la « Notification » d'erreur du jar,
     * titree « Fonderie »), la barre d'action sinon.
     */
    /**
     * Ce que montre le survol de l'annonce (le {@code tooltip} du jar) : le nom en or, la quantite,
     * les enchantements, puis les lignes de l'objet.
     */
    private static MutableComponent hover(ItemStack stack) {
        MutableComponent text = stack.getHoverName().copy().withStyle(ChatFormatting.GOLD);
        if (stack.getCount() > 1) {
            text.append(Component.literal(" x" + stack.getCount()).withStyle(ChatFormatting.DARK_GRAY));
        }
        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            text.append(Component.literal("\n"))
                    .append(Enchantment.getFullname(entry.getKey(), entry.getIntValue()).copy()
                            .withStyle(ChatFormatting.GRAY));
        }
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore != null) {
            for (Component line : lore.lines()) {
                text.append(Component.literal("\n")).append(line);
            }
        }
        return text;
    }

    /**
     * Un refus : une notification quand l'ecran est ouvert (le titre court en gras, le detail
     * dessous, pour tenir dans la carte), la barre d'action sinon.
     */
    private static void refuse(ServerPlayer player, String title, String detail) {
        if (UiNet.isOpen(player, FoundryView.ID)) {
            Toasts.send(player, new ItemStack(PalaFoundry.FORGE_ITEM.get()), "FONDERIE", title, detail, 0xFFEF3926,
                    "foundry");
            return;
        }
        String message = detail.isEmpty() ? title : title + ". " + detail;
        player.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(message)
                .withStyle(ChatFormatting.RED)));
    }

    // -- Evenements --------------------------------------------------------------------------------

    /** Les recettes, apres l'arbre des maitrises (elles en nomment les noeuds). */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onServerStarted(ServerStartedEvent event) {
        FoundryConfig.load(event.getServer());
        forging = null;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Forging current = forging;
        if (current != null && System.currentTimeMillis() >= current.releaseAt()) {
            forging = null;
            announce(event.getServer(), current);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        SESSIONS.remove(id);
        FORGED.remove(id);
        FORGED_RECIPE.remove(id);
    }
}
