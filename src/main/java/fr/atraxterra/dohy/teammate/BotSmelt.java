package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Le four : « cuis la viande », « fonds le fer », « fais cuire 10 poulets ». Il prend ce qu'il faut
 * cuire et de quoi chauffer (du charbon, sinon du bois) dans son sac et les coffres pres d'ici, le
 * met au four le plus proche (un fumoir pour la nourriture, un haut fourneau pour les minerais,
 * sinon un four), et retourne a son ordre ; quand c'est cuit, il revient le chercher et te
 * l'apporte. Le four lui donne l'experience de la cuisson (« donne-moi ton xp »). Il le fait aussi
 * seul, pour manger : de la viande crue, quand il n'a rien d'autre.
 */
final class BotSmelt extends BotErrand {

    private static final int RADIUS = 16;

    private enum Phase {
        TAKE, LOAD, COLLECT, DELIVER
    }

    /** Ce qui cuit : ou, quoi, combien, quand ce sera pret, pour qui (null : pour lui). */
    record Job(ServerLevel level, BlockPos furnace, Item result, int count, long ready, UUID owner) {
    }

    private final UUID owner;
    private final Item input;
    private final Item result;
    private final int count;
    /** Ce que donne un objet cuit (presque toujours un). */
    private final int yield;
    private final Item fuel;
    private final int fuelCount;
    private final BlockPos furnace;
    private final int cookTime;
    private final Map<Item, Integer> want;
    private final List<BlockPos> chests;
    private Phase phase;
    private int index;
    private boolean served;
    private int linger;
    private int taken;

    /**
     * {@code count} : ce qu'il met au four (une course pour cuire), ou ce qu'il vient chercher (une
     * course pour reprendre ce qui a cuit).
     */
    private BotSmelt(BotPlayer bot, ServerLevel level, UUID owner, Item input, Item result, int count, int yield,
                     Item fuel, int fuelCount, BlockPos furnace, int cookTime, Map<Item, Integer> want,
                     List<BlockPos> chests, Phase phase) {
        super(bot, level, phase == Phase.COLLECT ? 2400 : 3600);
        this.owner = owner;
        this.input = input;
        this.result = result;
        this.count = count;
        this.yield = yield;
        this.fuel = fuel;
        this.fuelCount = fuelCount;
        this.furnace = furnace;
        this.cookTime = cookTime;
        this.want = want;
        this.chests = chests;
        this.phase = phase;
    }

    // -- Les recettes -------------------------------------------------------------------------------------

    /** Le genre de four, et ce qu'il cuit. */
    private static RecipeType<? extends AbstractCookingRecipe> type(BlockState state) {
        if (state.is(Blocks.SMOKER)) {
            return RecipeType.SMOKING;
        }
        if (state.is(Blocks.BLAST_FURNACE)) {
            return RecipeType.BLASTING;
        }
        return RecipeType.SMELTING;
    }

    /** La recette de cuisson de cet objet dans ce genre de four (vide : il ne s'y cuit pas). */
    private static Optional<RecipeHolder<AbstractCookingRecipe>> recipe(
            ServerLevel level, Item item, RecipeType<? extends AbstractCookingRecipe> type) {
        @SuppressWarnings("unchecked")
        RecipeType<AbstractCookingRecipe> cooking = (RecipeType<AbstractCookingRecipe>) type;
        return level.getServer().getRecipeManager().getRecipeFor(cooking, new SingleRecipeInput(new ItemStack(item)),
                level);
    }

    private static ItemStack cooked(ServerLevel level, Item item) {
        return recipe(level, item, RecipeType.SMELTING).map(holder -> holder.value()
                .assemble(new SingleRecipeInput(new ItemStack(item)))).orElse(ItemStack.EMPTY);
    }

    /** Ce qui se cuit, parmi ce qu'il a sous la main (une recette du four, qui change l'objet). */
    private static Map<Item, Integer> cookable(ServerLevel level, Map<Item, Integer> stock, boolean food) {
        Map<Item, Integer> found = new LinkedHashMap<>();
        stock.forEach((item, count) -> {
            if (count <= 0) {
                return;
            }
            ItemStack out = cooked(level, item);
            if (!out.isEmpty() && !out.is(item) && (!food || out.has(DataComponents.FOOD))) {
                found.put(item, count);
            }
        });
        return found;
    }

    // -- La demande ----------------------------------------------------------------------------------------

    /** Ce qu'il a sous la main : son sac (sans ses outils) et les coffres. */
    private static Map<Item, Integer> stock(BotPlayer bot, ServerLevel level, List<BlockPos> chests) {
        Map<Item, Integer> stock = new HashMap<>(BotFetch.stock(level, chests));
        for (int index = 0; index < BotGear.BAG; index++) {
            ItemStack stack = bot.getInventory().getItem(index);
            if (!stack.isEmpty() && !stack.isDamageableItem()) {
                stock.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        return stock;
    }

    /**
     * « Cuis la viande », « fonds le fer » : la course, ou null (il dit pourquoi). {@code food} : la
     * nourriture en general (« la viande », « a manger », « tout »).
     */
    static BotSmelt ask(BotBrain brain, BotPlayer bot, ServerLevel level, ServerPlayer owner, BotWords.Wish wish,
                        boolean food) {
        List<BlockPos> chests = BotFetch.sources(bot, level, brain.home(), owner);
        Map<Item, Integer> stock = stock(bot, level, chests);
        Map<Item, Integer> options = cookable(level, stock, food);
        Item item;
        if (food || wish.words().isEmpty()) {
            // le plus abondant de ce qui se cuit (et se mange)
            item = options.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        } else {
            item = BotWords.match(wish, options.keySet(), options);
        }
        if (item == null) {
            brain.say(food ? "Je n'ai rien a cuire : pas de viande crue sur moi, ni dans les coffres pres d'ici."
                    : "Je ne trouve rien de tel a cuire, ni sur moi, ni dans les coffres pres d'ici.", true);
            return null;
        }
        int amount = Math.min(64, Math.min(options.get(item), wish.precise() ? wish.amount(64) : 64));
        return plan(brain, bot, level, owner.getUUID(), item, amount, chests, stock, true);
    }

    /** Pour lui : de la viande crue a cuire (huit morceaux), quand il n'a rien d'autre a manger. */
    static BotSmelt forSelf(BotBrain brain, BotPlayer bot, ServerLevel level) {
        List<BlockPos> chests = BotChests.around(bot, level, brain.home(), BotFetch.RADIUS, BotFetch.HEIGHT);
        Map<Item, Integer> stock = stock(bot, level, chests);
        Map<Item, Integer> options = cookable(level, stock, true);
        Item item = options.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey)
                .orElse(null);
        if (item == null || furnace(bot, level, item) == null) {
            return null;
        }
        BotSmelt trip = plan(brain, bot, level, null, item, Math.min(8, options.get(item)), chests, stock, false);
        if (trip != null) {
            brain.say(Component.literal("Je fais cuire de quoi manger : ").append(BotSupply.label(
                    ItemResource.of(item), trip.count)).append("."), true);
        }
        return trip;
    }

    private static BotSmelt plan(BotBrain brain, BotPlayer bot, ServerLevel level, UUID owner, Item item, int count,
                                 List<BlockPos> chests, Map<Item, Integer> stock, boolean asked) {
        BlockPos furnace = furnace(bot, level, item);
        if (furnace == null) {
            if (asked) {
                brain.say("Il me faut un four libre pres d'ici. Je peux en fabriquer un : dis-moi \"fabrique un "
                        + "four\" (huit pierres).", true);
            }
            return null;
        }
        RecipeType<? extends AbstractCookingRecipe> type = type(level.getBlockState(furnace));
        Optional<RecipeHolder<AbstractCookingRecipe>> recipe = recipe(level, item, type);
        if (recipe.isEmpty()) {
            return null;
        }
        ItemStack out = recipe.get().value().assemble(new SingleRecipeInput(new ItemStack(item)));
        int cookTime = Math.max(1, recipe.get().value().cookingTime());
        // le combustible : ce qu'il y a deja dans le four, puis du charbon, sinon du bois
        AbstractFurnaceBlockEntity oven = (AbstractFurnaceBlockEntity) level.getBlockEntity(furnace);
        long burn = (long) cookTime * count;
        ItemStack loaded = oven.getItem(1);
        if (!loaded.isEmpty()) {
            burn -= (long) level.fuelValues().burnDuration(loaded) * loaded.getCount();
        }
        Item fuel = null;
        int fuelCount = 0;
        if (burn > 0) {
            fuel = fuel(level, stock, item, loaded);
            if (fuel == null) {
                if (asked) {
                    brain.say("Il me faut de quoi chauffer le four : du charbon ou du bois.", true);
                }
                return null;
            }
            int each = Math.max(1, level.fuelValues().burnDuration(new ItemStack(fuel)));
            fuelCount = (int) Math.min(64, (burn + each - 1) / each);
            if (fuelCount > stock.getOrDefault(fuel, 0)) {
                if (asked) {
                    brain.say(Component.literal("Il me manque de quoi chauffer : ").append(new ItemStack(fuel)
                            .getHoverName()).append(" (il en faudrait " + fuelCount + ")."), true);
                }
                return null;
            }
        }
        Map<Item, Integer> want = new LinkedHashMap<>();
        int needItem = count - BotGear.count(bot, item);
        if (needItem > 0) {
            want.put(item, needItem);
        }
        if (fuel != null) {
            int needFuel = fuelCount - BotGear.count(bot, fuel);
            if (needFuel > 0) {
                want.merge(fuel, needFuel, Integer::sum);
            }
        }
        List<BlockPos> stops = new ArrayList<>();
        for (BlockPos chest : chests) {
            for (ItemResource resource : BotChests.contents(level, chest).keySet()) {
                if (want.containsKey(resource.getItem()) && !stops.contains(chest)) {
                    stops.add(chest);
                }
            }
        }
        if (asked) {
            brain.say(Component.literal("Je mets ca au four : ").append(BotSupply.label(ItemResource.of(item), count))
                    .append("."), true);
        }
        return new BotSmelt(bot, level, owner, item, out.getItem(), count, Math.max(1, out.getCount()), fuel,
                fuelCount, furnace, cookTime, want, stops, Phase.TAKE);
    }

    /** Ce qui chauffe, parmi ce qu'il a : le charbon d'abord, puis le bois ; jamais ce qu'il faut cuire. */
    private static Item fuel(ServerLevel level, Map<Item, Integer> stock, Item cooked, ItemStack loaded) {
        if (!loaded.isEmpty() && stock.getOrDefault(loaded.getItem(), 0) > 0) {
            return loaded.getItem();
        }
        for (Item preferred : List.of(Items.CHARCOAL, Items.COAL, Items.COAL_BLOCK)) {
            if (preferred != cooked && stock.getOrDefault(preferred, 0) > 0) {
                return preferred;
            }
        }
        Item best = null;
        int most = 0;
        for (Map.Entry<Item, Integer> entry : stock.entrySet()) {
            ItemStack stack = new ItemStack(entry.getKey());
            boolean wood = stack.is(ItemTags.LOGS_THAT_BURN) || stack.is(ItemTags.PLANKS);
            if (wood && entry.getKey() != cooked && entry.getValue() > most && level.fuelValues().isFuel(stack)) {
                most = entry.getValue();
                best = entry.getKey();
            }
        }
        return best;
    }

    /**
     * Le four libre le plus proche qui cuit cet objet : un fumoir pour la nourriture, un haut fourneau
     * pour les minerais (deux fois plus vite), sinon un four ; pas dans le claim d'un autre.
     */
    private static BlockPos furnace(BotPlayer bot, ServerLevel level, Item item) {
        BlockPos center = bot.blockPosition();
        BlockPos best = null;
        double nearest = Double.MAX_VALUE;
        Item result = cooked(level, item).getItem();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -4, -RADIUS),
                center.offset(RADIUS, 4, RADIUS))) {
            if (!(level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity oven)
                    || !ClaimProtection.allows(bot, level, pos)) {
                continue;
            }
            RecipeType<? extends AbstractCookingRecipe> type = type(level.getBlockState(pos));
            if (recipe(level, item, type).isEmpty()) {
                continue;
            }
            ItemStack in = oven.getItem(0);
            ItemStack out = oven.getItem(2);
            boolean free = (in.isEmpty() || in.is(item)) && (out.isEmpty() || out.is(result));
            if (!free) {
                continue;
            }
            // un four specialise compte comme plus proche : il cuit deux fois plus vite
            double distance = pos.distSqr(center) * (type == RecipeType.SMELTING ? 1.0d : 0.5d);
            if (distance < nearest) {
                nearest = distance;
                best = pos.immutable();
            }
        }
        return best;
    }

    /** Il revient chercher ce qui a cuit. */
    static BotSmelt pickup(BotPlayer bot, Job job) {
        return new BotSmelt(bot, job.level(), job.owner(), Items.AIR, job.result(), job.count(), 1, null, 0,
                job.furnace(), 0, Map.of(), List.of(), Phase.COLLECT);
    }

    // -- La course ---------------------------------------------------------------------------------------------

    @Override
    Component doing() {
        return Component.literal(phase == Phase.COLLECT || phase == Phase.DELIVER
                ? "Je vais chercher ce qui cuit au four." : "Je mets quelque chose a cuire au four.");
    }

    @Override
    boolean valid() {
        return phase == Phase.DELIVER || super.valid();
    }

    @Override
    protected boolean tick(BotBrain brain) {
        return switch (phase) {
            case TAKE -> {
                collect(brain);
                yield true;
            }
            case LOAD -> load(brain);
            case COLLECT -> unload(brain);
            case DELIVER -> deliver(brain);
        };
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
        if (index >= chests.size() || want.isEmpty()) {
            phase = Phase.LOAD;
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
            Integer needed = want.get(resource.getItem());
            if (needed != null && needed > 0) {
                int got = BotChests.take(bot, level, chest, resource, needed);
                if (got >= needed) {
                    want.remove(resource.getItem());
                } else {
                    want.put(resource.getItem(), needed - got);
                }
            }
        }
        served = true;
        linger = LINGER;
    }

    /** Au four : ce qu'il faut cuire, et de quoi chauffer ; puis il s'en va (il reviendra). */
    private boolean load(BotBrain brain) {
        Reach reach = approach(brain, furnace);
        if (reach == Reach.WALKING) {
            return true;
        }
        if (!(level.getBlockEntity(furnace) instanceof AbstractFurnaceBlockEntity oven)) {
            brain.say("Le four a disparu !", true);
            return false;
        }
        int put = insert(oven, 0, input, count);
        if (fuel != null) {
            insert(oven, 1, fuel, fuelCount);
        }
        oven.setChanged();
        bot.swing(InteractionHand.MAIN_HAND, true);
        level.playSound(null, furnace, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 1.0f, 1.0f);
        if (put <= 0) {
            brain.say("Je n'ai plus rien a mettre au four : on me l'a pris en chemin ?", true);
            return false;
        }
        int ready = put * cookTime + 40;
        brain.cooking(new Job(level, furnace, result, put * yield, level.getGameTime() + ready, owner));
        if (owner != null) {
            brain.say("C'est au four. Je reviens le chercher dans " + BotSaid.duration(Math.max(1, ready / 20)) + ".",
                    true);
        }
        return false;
    }

    /** Du sac vers cette case du four (la meme sorte seulement) ; rend combien il en a mis. */
    private int insert(AbstractFurnaceBlockEntity oven, int slot, Item item, int wanted) {
        ItemStack here = oven.getItem(slot);
        if (!here.isEmpty() && !here.is(item)) {
            return 0;
        }
        int room = (here.isEmpty() ? new ItemStack(item).getMaxStackSize() : here.getMaxStackSize() - here.getCount());
        int put = BotGear.remove(bot, item, Math.min(wanted, room));
        if (put > 0) {
            if (here.isEmpty()) {
                oven.setItem(slot, new ItemStack(item, put));
            } else {
                here.grow(put);
                oven.setItem(slot, here);
            }
        }
        return put;
    }

    /** Il revient au four : ce qui a cuit, dans son sac (et l'experience de la cuisson) ; pas fini, il attend. */
    private boolean unload(BotBrain brain) {
        Reach reach = approach(brain, furnace);
        if (reach == Reach.WALKING) {
            return true;
        }
        if (!(level.getBlockEntity(furnace) instanceof AbstractFurnaceBlockEntity oven)) {
            return false;
        }
        ItemStack out = oven.getItem(2);
        if (out.is(result) && !out.isEmpty()) {
            int room = BotGear.room(bot, out);
            int part = Math.min(room, out.getCount());
            if (part > 0) {
                ItemStack mine = out.split(part);
                bot.getInventory().add(mine);
                taken += part - mine.getCount();
                if (!mine.isEmpty()) {
                    // pas la place malgre tout : le reste reste au four
                    out.grow(mine.getCount());
                }
                oven.setItem(2, out);
                oven.awardUsedRecipesAndPopExperience(bot);
                oven.setChanged();
                bot.swing(InteractionHand.MAIN_HAND, true);
            }
        }
        boolean cooking = !oven.getItem(0).isEmpty();
        if (cooking && taken < count) {
            // encore un peu : il attend devant le four
            bot.lookAt(EntityAnchorArgument.Anchor.EYES, net.minecraft.world.phys.Vec3.atCenterOf(furnace));
            return true;
        }
        if (owner == null) {
            return false;
        }
        phase = Phase.DELIVER;
        brain.nav().forgetFailures();
        return true;
    }

    private boolean deliver(BotBrain brain) {
        ServerPlayer to = brain.ownerOnline();
        if (to == null || !to.getUUID().equals(owner)) {
            return false;
        }
        if (!to.isAlive()) {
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
        int left = taken;
        int given = 0;
        boolean dropped = false;
        for (int slot = BotGear.BAG - 1; slot >= 0 && left > 0; slot--) {
            ItemStack here = bot.getInventory().getItem(slot);
            if (!here.is(result)) {
                continue;
            }
            ItemStack part = here.split(Math.min(left, here.getCount()));
            left -= part.getCount();
            given += part.getCount();
            to.getInventory().add(part);
            if (!part.isEmpty()) {
                to.drop(part, false);
                dropped = true;
            }
        }
        bot.getInventory().setChanged();
        BotGear.holdWeapon(bot);
        bot.swing(InteractionHand.MAIN_HAND, true);
        if (given <= 0) {
            brain.say("Le four etait vide : quelqu'un s'est servi avant moi ?", true);
            return false;
        }
        to.level().playSound(null, to.getX(), to.getY(), to.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS,
                0.3f, 1.0f);
        brain.say(Component.literal("Tiens, c'est cuit : ").append(BotSupply.label(ItemResource.of(result), given))
                .append(dropped ? " (ton inventaire est plein : le reste est a tes pieds)." : "."), true);
        return false;
    }
}
