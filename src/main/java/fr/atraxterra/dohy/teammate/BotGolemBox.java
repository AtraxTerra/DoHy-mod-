package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import fr.atraxterra.dohy.palamod.golem.GolemBoxBlockEntity;
import fr.atraxterra.dohy.palamod.golem.GolemBoxStructure;
import fr.atraxterra.dohy.palamod.golem.GolemData;
import fr.atraxterra.dohy.palamod.golem.PalaGolem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * La boite a golem de son proprietaire : il en sort le metal produit et le range au coffre le
 * plus proche, et y remet des croquettes (les siennes, ou prises au coffre). Les mini golems ne
 * s'arretent ainsi ni faute de croquettes, ni faute de place pour le metal, meme quand son
 * proprietaire est deconnecte.
 *
 * <p>Seulement une boite complete (le cube de cadres et l'eau angelique), dont au moins un mini
 * golem est a son proprietaire, et ou son proprietaire peut aller (pas dans le claim d'un autre).
 */
final class BotGolemBox extends BotErrand {

    /** Le rayon ou il cherche une boite (et un coffre de croquettes), autour de sa place ou de lui. */
    static final int RADIUS = 12;
    static final int HEIGHT = 4;
    /** Sous ce nombre de croquettes dans la boite, il en remet (16 tours de trois golems). */
    static final int LOW = 48;
    /** Le plein : les trois cases de croquettes. */
    static final int FULL = 3 * 64;
    /** Il vide la boite a partir d'une pile de metal, ou quand une seule case de sortie reste libre. */
    static final int OUTPUT = 64;

    private enum Phase {
        CHEST, BOX, STORE, DONE
    }

    private final BlockPos box;
    private final BlockPos chest;
    private Phase phase;
    private BlockPos store;
    private boolean served;
    private int linger;
    private final Map<Item, Integer> metal = new LinkedHashMap<>();
    private int fed;
    private boolean stored;

    private BotGolemBox(BotPlayer bot, ServerLevel level, BlockPos box, BlockPos chest) {
        super(bot, level, 1800);
        this.box = box;
        this.chest = chest;
        this.phase = chest != null ? Phase.CHEST : Phase.BOX;
    }

    // -- Les boites --------------------------------------------------------------------------------

    /** Les boites de son proprietaire autour d'un point, de la plus proche a la plus loin. */
    static List<BlockPos> boxes(BotPlayer bot, ServerLevel level, BlockPos center) {
        List<BlockPos> found = new ArrayList<>();
        for (int chunkX = (center.getX() - RADIUS) >> 4; chunkX <= (center.getX() + RADIUS) >> 4; chunkX++) {
            for (int chunkZ = (center.getZ() - RADIUS) >> 4; chunkZ <= (center.getZ() + RADIUS) >> 4; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (BlockPos pos : List.copyOf(chunk.getBlockEntitiesPos())) {
                    if (Math.abs(pos.getX() - center.getX()) <= RADIUS && Math.abs(pos.getZ() - center.getZ()) <= RADIUS
                            && Math.abs(pos.getY() - center.getY()) <= HEIGHT
                            && level.getBlockEntity(pos) instanceof GolemBoxBlockEntity entity
                            && owned(entity, bot.owner()) && ClaimProtection.allows(bot, level, pos)
                            && GolemBoxStructure.isComplete(level, pos)) {
                        found.add(pos.immutable());
                    }
                }
            }
        }
        found.sort(Comparator.comparingDouble(pos -> pos.distSqr(center)));
        return found;
    }

    /** Au moins un des mini golems de la boite est a lui. */
    static boolean owned(GolemBoxBlockEntity box, UUID owner) {
        for (int slot = 0; slot < GolemBoxBlockEntity.GOLEM_SLOTS; slot++) {
            GolemData data = box.getItem(slot).get(PalaGolem.GOLEM_DATA.get());
            if (data != null && data.owner().isPresent() && data.owner().get().equals(owner)) {
                return true;
            }
        }
        return false;
    }

    static int croquettes(GolemBoxBlockEntity box) {
        int count = 0;
        for (int slot = GolemBoxBlockEntity.FIRST_CROQUETTE; slot < GolemBoxBlockEntity.FIRST_OUTPUT; slot++) {
            ItemStack stack = box.getItem(slot);
            if (stack.is(PalaGolem.CROQUETTE.get())) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** Le metal a sortir : une pile, ou presque plus de place pour le prochain tour. */
    static boolean full(GolemBoxBlockEntity box) {
        int total = 0;
        int free = 0;
        for (int slot = GolemBoxBlockEntity.FIRST_OUTPUT; slot < GolemBoxBlockEntity.SLOT_COUNT; slot++) {
            ItemStack stack = box.getItem(slot);
            if (stack.isEmpty()) {
                free++;
            } else {
                total += stack.getCount();
            }
        }
        return total >= OUTPUT || total > 0 && free <= 1;
    }

    /**
     * La course : la boite la plus proche qui a besoin de lui (du metal a sortir, des croquettes a
     * remettre), avec le coffre ou prendre des croquettes s'il n'en a pas assez. {@code hungry}
     * recoit vrai quand une boite manque de croquettes et qu'il n'y en a nulle part.
     */
    static BotGolemBox plan(BotPlayer bot, ServerLevel level, BlockPos home, boolean[] hungry) {
        for (BlockPos pos : boxes(bot, level, home)) {
            if (!(level.getBlockEntity(pos) instanceof GolemBoxBlockEntity entity)) {
                continue;
            }
            int missing = FULL - croquettes(entity);
            boolean feed = FULL - missing < LOW;
            BlockPos chest = null;
            if (feed && BotGear.count(bot, PalaGolem.CROQUETTE.get()) < missing) {
                chest = croquetteChest(bot, level, home);
                if (chest == null && BotGear.count(bot, PalaGolem.CROQUETTE.get()) == 0) {
                    hungry[0] = true;
                    feed = false;
                }
            }
            if (feed || full(entity)) {
                return new BotGolemBox(bot, level, pos, chest);
            }
        }
        return null;
    }

    /** Le coffre le plus proche qui a des croquettes. */
    private static BlockPos croquetteChest(BotPlayer bot, ServerLevel level, BlockPos home) {
        for (BlockPos pos : BotChests.around(bot, level, home, RADIUS, HEIGHT)) {
            for (ItemResource resource : BotChests.contents(level, pos).keySet()) {
                if (resource.is(PalaGolem.CROQUETTE.get()) && !BotGear.precious(resource.toStack(1))) {
                    return pos;
                }
            }
        }
        return null;
    }

    // -- La course ---------------------------------------------------------------------------------

    @Override
    Component doing() {
        return Component.literal("Je m'occupe de ta boite a golem.");
    }

    @Override
    protected boolean tick(BotBrain brain) {
        if (served) {
            if (--linger > 0) {
                return true;
            }
            BotChests.close(bot);
            served = false;
            phase = next(phase);
        }
        switch (phase) {
            case CHEST -> {
                if (atChest(brain, chest)) {
                    takeCroquettes();
                }
            }
            case BOX -> {
                if (atBox(brain)) {
                    tend();
                }
            }
            case STORE -> {
                if (store == null) {
                    store = BotGear.hasLoot(bot) ? BotWork.nearestStorage(bot, level, box, RADIUS) : null;
                    if (store == null) {
                        phase = Phase.DONE;
                        return true;
                    }
                }
                if (atChest(brain, store)) {
                    int moved = BotWork.store(bot, level, store);
                    if (moved > 0) {
                        stored = true;
                        PlayerBots.count(bot, stats -> stats.store(moved));
                    }
                }
            }
            case DONE -> {
                finish(brain);
                return false;
            }
        }
        return true;
    }

    private Phase next(Phase from) {
        return switch (from) {
            case CHEST -> Phase.BOX;
            case BOX -> Phase.STORE;
            case STORE, DONE -> Phase.DONE;
        };
    }

    /** Devant un coffre, ouvert ; faux en chemin. Sans chemin, il saute cette halte. */
    private boolean atChest(BotBrain brain, BlockPos pos) {
        Reach reach = approach(brain, pos);
        if (reach == Reach.WALKING) {
            return false;
        }
        if (reach == Reach.STUCK || !BotWork.storage(level, pos) || !BotChests.usable(bot, level, pos)) {
            phase = next(phase);
            return false;
        }
        BotChests.open(bot, level, pos);
        served = true;
        linger = LINGER;
        return true;
    }

    private boolean atBox(BotBrain brain) {
        Reach reach = approach(brain, box);
        if (reach == Reach.WALKING) {
            return false;
        }
        if (reach == Reach.STUCK || !(level.getBlockEntity(box) instanceof GolemBoxBlockEntity)
                || !GolemBoxStructure.isComplete(level, box)) {
            phase = Phase.STORE;
            return false;
        }
        served = true;
        linger = LINGER;
        return true;
    }

    /** Au coffre : de quoi remplir la boite (moins ce qu'il a deja sur lui). */
    private void takeCroquettes() {
        if (!(level.getBlockEntity(box) instanceof GolemBoxBlockEntity entity)) {
            return;
        }
        int wanted = FULL - croquettes(entity) - BotGear.count(bot, PalaGolem.CROQUETTE.get());
        for (ItemResource resource : BotChests.contents(level, chest).keySet()) {
            if (wanted <= 0) {
                break;
            }
            if (resource.is(PalaGolem.CROQUETTE.get()) && !BotGear.precious(resource.toStack(1))) {
                wanted -= BotChests.take(bot, level, chest, resource, wanted);
            }
        }
    }

    /** A la boite : le metal dans son sac, ses croquettes dans la boite. */
    private void tend() {
        if (!(level.getBlockEntity(box) instanceof GolemBoxBlockEntity entity)) {
            return;
        }
        bot.swing(InteractionHand.MAIN_HAND, true);
        for (int slot = GolemBoxBlockEntity.FIRST_OUTPUT; slot < GolemBoxBlockEntity.SLOT_COUNT; slot++) {
            ItemStack here = entity.getItem(slot);
            if (here.isEmpty()) {
                continue;
            }
            ItemStack moving = here.copy();
            bot.getInventory().add(moving);
            int taken = here.getCount() - moving.getCount();
            if (taken > 0) {
                metal.merge(here.getItem(), taken, Integer::sum);
                entity.removeItem(slot, taken);
            }
        }
        Item croquette = PalaGolem.CROQUETTE.get();
        int have = BotGear.count(bot, croquette);
        for (int slot = GolemBoxBlockEntity.FIRST_CROQUETTE; slot < GolemBoxBlockEntity.FIRST_OUTPUT && have > 0;
                slot++) {
            ItemStack here = entity.getItem(slot);
            if (!here.isEmpty() && !here.is(croquette)) {
                continue;
            }
            int max = Math.min(entity.getMaxStackSize(), new ItemStack(croquette).getMaxStackSize());
            int put = Math.min(have, max - here.getCount());
            if (put <= 0) {
                continue;
            }
            int removed = BotGear.remove(bot, croquette, put);
            if (removed <= 0) {
                break;
            }
            if (here.isEmpty()) {
                entity.setItem(slot, new ItemStack(croquette, removed));
            } else {
                here.grow(removed);
            }
            have -= removed;
            fed += removed;
        }
        entity.setChanged();
        bot.getInventory().setChanged();
    }

    private void finish(BotBrain brain) {
        BotChests.close(bot);
        BotGear.holdWeapon(bot);
        if (metal.isEmpty() && fed == 0) {
            return;
        }
        MutableComponent text = Component.literal("Boite a golem : ");
        boolean first = true;
        for (Map.Entry<Item, Integer> entry : metal.entrySet()) {
            text.append(first ? "" : ", ").append(BotSupply.label(ItemResource.of(entry.getKey()), entry.getValue()));
            first = false;
        }
        if (!metal.isEmpty()) {
            text.append(stored ? " range au coffre" : " dans mon sac");
        }
        if (fed > 0) {
            text.append(metal.isEmpty() ? "" : ", et ").append(fed + " croquettes remises");
        }
        brain.say(text.append("."), true);
    }
}
