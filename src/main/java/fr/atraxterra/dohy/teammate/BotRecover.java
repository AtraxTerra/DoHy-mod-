package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.util.Plural;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tes affaires : a la mort de son proprietaire, il va ramasser ce qu'il a perdu (les objets tombes
 * de son inventaire, rien d'autre) avant qu'ils ne disparaissent (cinq minutes) ou qu'un monstre ne
 * les prenne. Il les garde a part, pas dans son sac : il ne les confond pas avec les siens, n'en
 * laisse aucun faute de place, et n'en perd aucun (un KO, un redemarrage : ils sont gardes avec lui).
 * Puis il les rend : l'armure remise si son proprietaire n'en porte pas, le reste dans son
 * inventaire, et ce qui n'y tient pas a ses pieds. L'experience tombee, il la ramasse en passant,
 * comme un joueur : « donne-moi ton xp » la rend.
 */
final class BotRecover extends BotErrand {

    /** Les objets tombes a la mort d'un proprietaire, que son coequipier va chercher : objet, proprietaire. */
    private static final Map<UUID, UUID> TRACKED = new HashMap<>();
    /** A portee de main d'un objet par terre. */
    private static final double TAKE = 2.2d;

    private enum Phase {
        COLLECT, DELIVER
    }

    private final UUID owner;
    private final BlockPos spot;
    private final Set<UUID> items;
    private Phase phase;
    private int taken;
    private int tries;

    private BotRecover(BotPlayer bot, ServerLevel level, UUID owner, BlockPos spot, Set<UUID> items, Phase phase) {
        super(bot, level, phase == Phase.COLLECT ? 6000 : 2400);
        this.owner = owner;
        this.spot = spot;
        this.items = items;
        this.phase = phase;
    }

    /** Les objets tombes a sa mort, la ou il est tombe : il les prend a part (pas comme les autres objets). */
    static BotRecover collect(BotPlayer bot, ServerLevel level, UUID owner, BlockPos spot, Set<UUID> drops) {
        if (drops.isEmpty()) {
            return null;
        }
        Set<UUID> items = new HashSet<>(drops);
        for (UUID item : items) {
            TRACKED.put(item, owner);
        }
        return new BotRecover(bot, level, owner, spot, items, Phase.COLLECT);
    }

    /** Ce qu'il garde pour son proprietaire : le lui rendre. */
    static BotRecover deliver(BotPlayer bot, ServerPlayer owner) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return null;
        }
        return new BotRecover(bot, level, owner.getUUID(), owner.blockPosition(), new HashSet<>(), Phase.DELIVER);
    }

    /** Cet objet par terre est-il les affaires d'un proprietaire, que son coequipier prend a part ? */
    static boolean tracked(ItemEntity item) {
        return TRACKED.containsKey(item.getUUID());
    }

    /** Ce qu'il garde, en un mot : « 23 objets ». */
    static String count(List<ItemStack> kept) {
        int total = 0;
        for (ItemStack stack : kept) {
            total += stack.getCount();
        }
        return Plural.of(total, "objet");
    }

    // -- La course -------------------------------------------------------------------------------------------

    @Override
    boolean valid() {
        // la mort a pu avoir lieu dans une autre dimension : il y va, puis rejoint son proprietaire
        return true;
    }

    @Override
    Component doing() {
        return Component.literal(phase == Phase.COLLECT ? "Je ramasse tes affaires, la ou tu es tombe."
                : "Je te rapporte tes affaires.");
    }

    @Override
    protected boolean tick(BotBrain brain) {
        if (phase == Phase.COLLECT) {
            collect(brain);
            return true;
        }
        return deliver(brain);
    }

    private void collect(BotBrain brain) {
        // loin de l'endroit (ou dans une autre dimension) : il y va d'abord
        if (bot.level() != level || bot.distanceToSqr(Vec3.atCenterOf(spot)) > 24.0d * 24.0d) {
            approach(brain, spot, 6.0d);
            return;
        }
        ItemEntity next = null;
        double nearest = Double.MAX_VALUE;
        for (UUID id : List.copyOf(items)) {
            Entity entity = level.getEntity(id);
            if (!(entity instanceof ItemEntity item) || !item.isAlive() || item.getItem().isEmpty()) {
                // ramasse par son proprietaire, brule, disparu : on l'oublie
                forget(id);
                continue;
            }
            double distance = bot.distanceToSqr(item);
            if (distance < nearest) {
                nearest = distance;
                next = item;
            }
        }
        if (next == null) {
            finish(brain);
            return;
        }
        if (nearest <= TAKE * TAKE) {
            take(brain, next);
            return;
        }
        BotNavigator nav = brain.nav();
        nav.moveTo(next.position(), 0.8d, nearest > 64.0d);
        if (nav.failures() >= 3) {
            nav.forgetFailures();
            nav.stop();
            if (++tries > 3) {
                // inaccessible (dans la lave, sous l'eau, au fond d'un trou) : il le laisse
                forget(next.getUUID());
                tries = 0;
            } else {
                brain.teleportNear(level, next.blockPosition());
            }
        }
    }

    /** Il le prend a part : le geste de ramasser, et l'objet rejoint ce qu'il garde pour son proprietaire. */
    private void take(BotBrain brain, ItemEntity item) {
        brain.nav().stop();
        bot.lookAt(EntityAnchorArgument.Anchor.EYES, item.position());
        ItemStack stack = item.getItem().copy();
        bot.take(item, stack.getCount());
        item.discard();
        forget(item.getUUID());
        tries = 0;
        taken++;
        PlayerBots.update(level.getServer(), bot.getUUID(), record -> {
            List<ItemStack> kept = new ArrayList<>(record.mind().keep());
            kept.add(stack);
            return record.withMind(record.mind().withKeep(kept));
        });
        brain.refresh();
    }

    /** Plus rien a ramasser : il rapporte ce qu'il a (ou dit qu'il n'a rien trouve). */
    private void finish(BotBrain brain) {
        BotRecord record = brain.record();
        if (record == null || record.mind().keep().isEmpty()) {
            brain.say(taken == 0 ? "Je n'ai rien retrouve de tes affaires : tu les as deja reprises, ou tout a brule."
                    : "Plus rien par terre.", true);
            phase = Phase.DELIVER;
            items.clear();
            return;
        }
        brain.say("J'ai tout ramasse : " + count(record.mind().keep()) + ". Je te les rapporte.", true);
        phase = Phase.DELIVER;
        brain.nav().forgetFailures();
    }

    private boolean deliver(BotBrain brain) {
        BotRecord record = brain.record();
        if (record == null || record.mind().keep().isEmpty()) {
            return false;
        }
        ServerPlayer to = brain.ownerOnline();
        if (to == null || !to.getUUID().equals(owner)) {
            // il est parti : il les garde, et les rendra a son retour
            return false;
        }
        if (!to.isAlive()) {
            // il attend qu'il revienne a la vie : donne a un mort, tout serait de nouveau par terre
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
        give(brain, bot, to, record.mind().keep());
        return false;
    }

    /** L'armure remise (s'il n'en porte pas), le reste dans son inventaire ; ce qui n'y tient pas, a ses pieds. */
    static void give(BotBrain brain, BotPlayer bot, ServerPlayer to, List<ItemStack> kept) {
        int total = 0;
        boolean worn = false;
        boolean dropped = false;
        for (ItemStack original : kept) {
            ItemStack stack = original.copy();
            total += stack.getCount();
            EquipmentSlot slot = to.getEquipmentSlotForItem(stack);
            if (slot.isArmor() && to.getItemBySlot(slot).isEmpty()) {
                to.setItemSlot(slot, stack);
                worn = true;
                continue;
            }
            to.getInventory().add(stack);
            if (!stack.isEmpty()) {
                to.drop(stack, false);
                dropped = true;
            }
        }
        PlayerBots.update(to.level().getServer(), bot.getUUID(), record -> record.withMind(record.mind()
                .withKeep(List.of())));
        brain.refresh();
        bot.swing(InteractionHand.MAIN_HAND, true);
        to.level().playSound(null, to.getX(), to.getY(), to.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS,
                0.4f, 0.9f);
        brain.say("Tiens, tes affaires : " + Plural.of(total, "objet") + (worn ? ", ton armure remise" : "")
                + (dropped ? " (ton inventaire est plein : le reste est a tes pieds)" : "") + ".", true);
    }

    @Override
    void cancel(BotBrain brain) {
        super.cancel(brain);
        // ce qu'il n'a pas encore ramasse redevient un objet comme un autre ; ce qu'il garde, il le garde
        for (UUID id : items) {
            TRACKED.remove(id);
        }
        items.clear();
    }

    private void forget(UUID id) {
        items.remove(id);
        TRACKED.remove(id);
    }
}
