package fr.atraxterra.dohy.teammate;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * « Apporte-moi … » : il prend l'objet demande dans les coffres pres de sa place, de lui et de son
 * proprietaire, puis dans son sac s'il en manque, et le lui apporte : a pied s'il est pres, sinon
 * il le rejoint d'un coup, comme quand il le suit (une autre dimension comprise). Il donne de la
 * main a la main ; un inventaire plein, le reste tombe aux pieds de son proprietaire. Ici, rien
 * n'est interdit : c'est son proprietaire qui demande (un objet enchante aussi).
 */
final class BotFetch extends BotErrand {

    /** Le rayon ou il cherche, autour de sa place, de lui et de son proprietaire. */
    static final int RADIUS = 16;
    static final int HEIGHT = 4;
    /** Au plus neuf piles par course. */
    static final int MAX_STACKS = 9;

    private enum Phase {
        COLLECT, DELIVER
    }

    private final UUID owner;
    private final Item item;
    private final int target;
    /** Le nombre demande, s'il a ete dit (0 sinon : une pile, ou tout). */
    private final int requested;
    private final List<BlockPos> chests;
    private Phase phase = Phase.COLLECT;
    private int index;
    private int collected;
    private boolean served;
    private int linger;

    private BotFetch(BotPlayer bot, ServerLevel level, UUID owner, Item item, int target, int requested,
                     List<BlockPos> chests) {
        super(bot, level, 2400);
        this.owner = owner;
        this.item = item;
        this.target = target;
        this.requested = requested;
        this.chests = chests;
    }

    // -- Ce qu'il a sous la main ---------------------------------------------------------------------

    /** Les coffres pres de sa place, de lui et de son proprietaire (s'il est dans le coin), du plus proche. */
    static List<BlockPos> sources(BotPlayer bot, ServerLevel level, BlockPos home, ServerPlayer owner) {
        List<BlockPos> centers = new ArrayList<>(List.of(home, bot.blockPosition()));
        if (owner != null && owner.level() == level && owner.distanceToSqr(bot) < 64.0d * 64.0d) {
            centers.add(owner.blockPosition());
        }
        Set<Long> seen = new HashSet<>();
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos center : centers) {
            for (BlockPos pos : BotChests.around(bot, level, center, RADIUS, HEIGHT)) {
                if (seen.add(pos.asLong())) {
                    found.add(pos);
                }
            }
        }
        found.sort((a, b) -> Double.compare(bot.distanceToSqr(Vec3.atCenterOf(a)),
                bot.distanceToSqr(Vec3.atCenterOf(b))));
        return found;
    }

    /** Ce que contiennent ces coffres, par objet (le plus abondant d'abord). */
    static Map<Item, Integer> stock(ServerLevel level, List<BlockPos> chests) {
        Map<Item, Integer> totals = new LinkedHashMap<>();
        for (BlockPos chest : chests) {
            for (Map.Entry<ItemResource, Integer> entry : BotChests.contents(level, chest).entrySet()) {
                totals.merge(entry.getKey().getItem(), entry.getValue(), Integer::sum);
            }
        }
        List<Map.Entry<Item, Integer>> sorted = new ArrayList<>(totals.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        Map<Item, Integer> ordered = new LinkedHashMap<>();
        sorted.forEach(entry -> ordered.put(entry.getKey(), entry.getValue()));
        return ordered;
    }

    // -- La demande ------------------------------------------------------------------------------------

    /**
     * La course pour une demande en mots (« 10 fer ») ; null s'il n'y a rien a apporter, et il dit
     * pourquoi.
     */
    static BotFetch ask(BotBrain brain, BotPlayer bot, ServerLevel level, ServerPlayer owner, String text) {
        BotWords.Wish wish = BotWords.parse(text);
        if (wish.words().isEmpty()) {
            brain.say("Qu'est-ce que je t'apporte ? Dis-moi par exemple : apporte-moi 10 fer.", true);
            return null;
        }
        List<BlockPos> chests = sources(bot, level, brain.home(), owner);
        Map<Item, Integer> counts = stock(level, chests);
        Map<Item, Integer> bag = new LinkedHashMap<>();
        for (int index = 0; index < BotGear.BAG; index++) {
            ItemStack stack = bot.getInventory().getItem(index);
            if (!stack.isEmpty()) {
                bag.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        Map<Item, Integer> everything = new LinkedHashMap<>(counts);
        bag.forEach((key, value) -> everything.merge(key, value, Integer::sum));
        Item item = BotWords.match(wish, everything.keySet(), everything);
        if (item == null) {
            brain.say("Je ne trouve pas de \"" + wish.text() + "\" dans les coffres pres d'ici, ni sur moi.", true);
            return null;
        }
        int max = new ItemStack(item).getMaxStackSize();
        return plan(brain, bot, level, owner, item, wish.amount(max), wish.all() ? 0 : wish.precise()
                ? wish.amount(max) : 0, chests);
    }

    /**
     * La course pour {@code amount} de cet objet (une carte du menu, ou une demande comprise) ;
     * {@code requested} : le nombre dit, pour dire s'il n'y en a pas autant.
     */
    static BotFetch plan(BotBrain brain, BotPlayer bot, ServerLevel level, ServerPlayer owner, Item item,
                         int amount, int requested, List<BlockPos> chests) {
        ItemStack like = new ItemStack(item);
        int inBag = BotGear.count(bot, item);
        int inChests = 0;
        List<BlockPos> stops = new ArrayList<>();
        for (BlockPos chest : chests) {
            int here = 0;
            for (Map.Entry<ItemResource, Integer> entry : BotChests.contents(level, chest).entrySet()) {
                if (entry.getKey().is(item)) {
                    here += entry.getValue();
                }
            }
            if (here > 0 && inChests < amount) {
                stops.add(chest);
                inChests += here;
            }
        }
        long have = (long) inChests + inBag;
        int carry = BotGear.room(bot, like) + inBag;
        int target = (int) Math.min(Math.min(amount, have), Math.min(carry, MAX_STACKS * like.getMaxStackSize()));
        if (have <= 0) {
            brain.say(Component.literal("Il n'y a plus de ").append(like.getHoverName())
                    .append(" dans les coffres pres d'ici."), true);
            return null;
        }
        if (target <= 0) {
            brain.say("Mon sac est plein : je ne peux rien porter de plus. Vide-le (/bot sac) ou dis-moi range.",
                    true);
            return null;
        }
        brain.say(Component.literal(stops.isEmpty() ? "J'en ai sur moi, j'arrive : " : "Je vais chercher ca : ")
                .append(BotSupply.label(ItemResource.of(item), target)).append("."), true);
        return new BotFetch(bot, level, owner.getUUID(), item, target, requested, stops);
    }

    // -- La course -------------------------------------------------------------------------------------

    @Override
    boolean valid() {
        // il peut rejoindre son proprietaire dans une autre dimension pour le lui donner
        return phase == Phase.DELIVER || super.valid();
    }

    @Override
    Component doing() {
        return Component.literal("Je vais te chercher ").append(BotSupply.label(ItemResource.of(item), target))
                .append(".");
    }

    @Override
    protected boolean tick(BotBrain brain) {
        if (phase == Phase.COLLECT) {
            collect(brain);
            return true;
        }
        ServerPlayer to = brain.ownerOnline();
        if (to == null || !to.getUUID().equals(owner)) {
            // il est parti : il garde ce qu'il a pris (cela repartira au coffre avec le reste)
            return false;
        }
        if (!to.isAlive()) {
            // il attend qu'il revienne a la vie : donne a un mort, tout serait perdu
            brain.nav().stop();
            return true;
        }
        double distance = to.level() == bot.level() ? bot.distanceToSqr(to) : Double.MAX_VALUE;
        if (distance > 48.0d * 48.0d || brain.nav().failures() >= 3) {
            brain.joinOwner(to);
            return true;
        }
        if (distance > 2.5d * 2.5d) {
            brain.nav().moveTo(to.position(), 1.5d, distance > 64.0d);
            return true;
        }
        brain.nav().stop();
        bot.lookAt(EntityAnchorArgument.Anchor.EYES, to.getEyePosition());
        give(brain, to);
        return false;
    }

    private void collect(BotBrain brain) {
        if (served) {
            if (--linger <= 0) {
                BotChests.close(bot);
                served = false;
                index++;
            }
            return;
        }
        if (index >= chests.size() || collected >= target) {
            phase = Phase.DELIVER;
            brain.nav().forgetFailures();
            return;
        }
        BlockPos chest = chests.get(index);
        Reach reach = approach(brain, chest);
        if (reach == Reach.WALKING) {
            return;
        }
        if (reach == Reach.STUCK || !BotWork.storage(level, chest) || !BotChests.usable(bot, level, chest)) {
            index++;
            return;
        }
        BotChests.open(bot, level, chest);
        for (ItemResource resource : BotChests.contents(level, chest).keySet()) {
            if (collected >= target) {
                break;
            }
            if (resource.is(item)) {
                collected += BotChests.take(bot, level, chest, resource, target - collected);
            }
        }
        served = true;
        linger = LINGER;
    }

    /** De la main a la main : ce qu'il a pris, et son sac s'il en manque ; le reste a ses pieds. */
    private void give(BotBrain brain, ServerPlayer to) {
        Inventory bag = bot.getInventory();
        int selected = bag.getSelectedSlot();
        // ce qu'il tient en main (son arme, peut-etre) en dernier
        List<Integer> slots = new ArrayList<>();
        for (int slot = BotGear.BAG - 1; slot >= 0; slot--) {
            if (slot != selected && bag.getItem(slot).is(item)) {
                slots.add(slot);
            }
        }
        if (bag.getItem(selected).is(item)) {
            slots.add(selected);
        }
        int left = target;
        int given = 0;
        boolean dropped = false;
        ItemResource shown = null;
        for (int slot : slots) {
            if (left <= 0) {
                break;
            }
            ItemStack here = bag.getItem(slot);
            ItemStack part = here.split(Math.min(left, here.getCount()));
            if (shown == null) {
                shown = ItemResource.of(part);
            }
            left -= part.getCount();
            given += part.getCount();
            to.getInventory().add(part);
            if (!part.isEmpty()) {
                to.drop(part, false);
                dropped = true;
            }
        }
        bag.setChanged();
        BotGear.holdWeapon(bot);
        bot.swing(InteractionHand.MAIN_HAND, true);
        // ce qu'il vient de donner, il ne l'a plus : « mets-le dans le coffre » ne le designe plus
        brain.recent(Map.of());
        if (given <= 0) {
            brain.say("Je n'ai plus rien a te donner : on me l'a pris en chemin ?", true);
            return;
        }
        to.level().playSound(null, to.getX(), to.getY(), to.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS,
                0.3f, 1.0f);
        MutableComponent text = Component.literal("Tiens : ").append(BotSupply.label(shown, given));
        if (requested > given) {
            text.append(" (sur " + requested + " demandes)");
        }
        if (dropped) {
            text.append(" (ton inventaire est plein : le reste est a tes pieds)");
        }
        brain.say(text.append("."), true);
    }

    @Override
    void cancel(BotBrain brain) {
        super.cancel(brain);
        if (phase == Phase.DELIVER && brain.ownerOnline() != null) {
            brain.say("Je n'arrive pas jusqu'a toi : je garde ca sur moi.", true);
        }
    }
}
