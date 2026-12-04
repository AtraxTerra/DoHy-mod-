package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * L'artisan : « fabrique 16 torches », « fais-moi une pioche en fer ». Il cherche la recette (celles
 * de Minecraft et des mods, a la table de craft), ce qu'il faut dans son sac et les coffres pres
 * d'ici, et fabrique d'abord ce qui manque et se fabrique (des planches, des batons) ; il prend aux
 * coffres, va a une table de craft pour ce qui ne tient pas dans sa main (trois cases sur trois), en
 * pose une s'il n'y en a pas (et qu'il a de quoi la faire), fabrique, et te l'apporte. Il le fait aussi
 * seul, pour lui : des torches pour sa mine, une pioche, une hache, une epee, du pain.
 */
final class BotCraft extends BotErrand {

    /** Le rayon ou il cherche une table de craft. */
    private static final int TABLE_RADIUS = 16;
    /** Au plus tant d'objets par commande. */
    private static final int MAX = 256;
    /** Deux niveaux de fabrication en plus : des planches pour des batons pour une pioche. */
    private static final int DEPTH = 2;

    private static RecipeManager cachedFor;
    private static Map<Item, List<RecipeHolder<CraftingRecipe>>> byResult = Map.of();

    private enum Phase {
        TAKE, TABLE, CRAFT, DELIVER
    }

    /** Une etape : cette recette, tant de fois. */
    private record Step(RecipeHolder<CraftingRecipe> holder, int times) {
    }

    /** Les cases d'une recette, dans l'ordre de la grille (vides : rien), sa largeur et sa hauteur. */
    private record Grid(List<Optional<Ingredient>> slots, int width, int height) {
        boolean table() {
            return width > 2 || height > 2;
        }
    }

    /** Le plan : les etapes, ce qu'il prend de ce qu'il a sous la main, l'ingredient qui manque. */
    private static final class Plan {
        final List<Step> steps = new ArrayList<>();
        /** Ce qu'il a sous la main (son sac et les coffres), au fil du plan. */
        final Map<Item, Integer> stock;
        /** Ce que les etapes ont deja fabrique, pas encore utilise. */
        final Map<Item, Integer> made = new HashMap<>();
        /** Ce qu'il prend de ce qu'il avait (le reste, il le fabrique). */
        final Map<Item, Integer> used = new HashMap<>();
        Ingredient lacking;
        boolean table;
        /** Son sac est trop plein pour prendre ce qu'il faut. */
        boolean full;

        Plan(Map<Item, Integer> stock) {
            this.stock = new HashMap<>(stock);
        }

        Plan copy() {
            Plan copy = new Plan(stock);
            copy.steps.addAll(steps);
            copy.made.putAll(made);
            copy.used.putAll(used);
            copy.lacking = lacking;
            copy.table = table;
            return copy;
        }

        void set(Plan other) {
            steps.clear();
            steps.addAll(other.steps);
            stock.clear();
            stock.putAll(other.stock);
            made.clear();
            made.putAll(other.made);
            used.clear();
            used.putAll(other.used);
            lacking = other.lacking;
            table = other.table;
        }
    }

    private final UUID owner;
    private final Item item;
    private final int amount;
    private final List<Step> steps;
    /** Ce qu'il doit prendre aux coffres, par objet. */
    private final Map<Item, Integer> want;
    private final List<BlockPos> chests;
    /** Les etapes qui font la table de craft a poser (les premieres), s'il en faut une. */
    private final int tableSteps;
    private BlockPos table;
    private Phase phase = Phase.TAKE;
    private int index;
    private int stepIndex;
    private int pause;
    private boolean served;
    private int linger;

    private BotCraft(BotPlayer bot, ServerLevel level, UUID owner, Item item, int amount, List<Step> steps,
                     Map<Item, Integer> want, List<BlockPos> chests, BlockPos table, int tableSteps) {
        super(bot, level, 3600);
        this.owner = owner;
        this.item = item;
        this.amount = amount;
        this.steps = steps;
        this.want = want;
        this.chests = chests;
        this.table = table;
        this.tableSteps = tableSteps;
    }

    // -- Les recettes --------------------------------------------------------------------------------------

    /** Les recettes de la table de craft (a forme et sans forme), par objet obtenu ; refaites au rechargement. */
    static synchronized Map<Item, List<RecipeHolder<CraftingRecipe>>> recipes(MinecraftServer server) {
        RecipeManager manager = server.getRecipeManager();
        if (manager != cachedFor) {
            Map<Item, List<RecipeHolder<CraftingRecipe>>> map = new HashMap<>();
            for (RecipeHolder<CraftingRecipe> holder : manager.recipeMap().byType(RecipeType.CRAFTING)) {
                CraftingRecipe recipe = holder.value();
                if (!(recipe instanceof ShapedRecipe) && !(recipe instanceof ShapelessRecipe)) {
                    continue;
                }
                ItemStack result = result(recipe);
                if (!result.isEmpty()) {
                    map.computeIfAbsent(result.getItem(), key -> new ArrayList<>()).add(holder);
                }
            }
            byResult = map;
            cachedFor = manager;
        }
        return byResult;
    }

    /** Ce que donne la recette (ces recettes donnent toujours la meme chose, quoi qu'on y mette). */
    private static ItemStack result(CraftingRecipe recipe) {
        try {
            return recipe.assemble(CraftingInput.of(1, 1, List.of(ItemStack.EMPTY)));
        } catch (RuntimeException error) {
            return ItemStack.EMPTY;
        }
    }

    private static Grid grid(CraftingRecipe recipe) {
        if (recipe instanceof ShapedRecipe shaped) {
            return new Grid(shaped.getIngredients(), shaped.getWidth(), shaped.getHeight());
        }
        List<Ingredient> ingredients = recipe.placementInfo().ingredients();
        int side = ingredients.size() <= 1 ? 1 : ingredients.size() <= 4 ? 2 : 3;
        List<Optional<Ingredient>> slots = new ArrayList<>();
        for (int index = 0; index < side * side; index++) {
            slots.add(index < ingredients.size() ? Optional.of(ingredients.get(index)) : Optional.empty());
        }
        return new Grid(slots, side, side);
    }

    // -- Le plan ----------------------------------------------------------------------------------------------

    /** Faire {@code count} de cet objet avec ce qu'il a ; faux s'il manque quelque chose ({@code lacking}). */
    private static boolean solve(MinecraftServer server, Plan plan, Item item, int count, int depth) {
        Ingredient firstLack = null;
        for (RecipeHolder<CraftingRecipe> holder : recipes(server).getOrDefault(item, List.of())) {
            CraftingRecipe recipe = holder.value();
            int yield = Math.max(1, result(recipe).getCount());
            int times = (count + yield - 1) / yield;
            Grid grid = grid(recipe);
            Plan trial = plan.copy();
            boolean ok = true;
            for (Optional<Ingredient> slot : grid.slots()) {
                if (slot.isEmpty()) {
                    continue;
                }
                Ingredient ingredient = slot.get();
                int missing = take(trial, ingredient, times, item);
                if (missing > 0 && depth < DEPTH) {
                    // ce qui manque et se fabrique (des planches, des batons) : d'abord
                    for (Holder<Item> option : ingredient.items().toList()) {
                        Item sub = option.value();
                        if (sub == item || !recipes(server).containsKey(sub)) {
                            continue;
                        }
                        Plan deeper = trial.copy();
                        if (solve(server, deeper, sub, missing, depth + 1)) {
                            trial.set(deeper);
                            missing = take(trial, ingredient, missing, item);
                            break;
                        }
                    }
                }
                if (missing > 0) {
                    ok = false;
                    if (firstLack == null) {
                        firstLack = ingredient;
                    }
                    break;
                }
            }
            if (ok) {
                trial.steps.add(new Step(holder, times));
                trial.made.merge(item, yield * times, Integer::sum);
                trial.table |= grid.table();
                plan.set(trial);
                return true;
            }
        }
        if (plan.lacking == null) {
            plan.lacking = firstLack;
        }
        return false;
    }

    /**
     * Prend {@code units} de cet ingredient : d'abord ce qui vient d'etre fabrique, puis ce qu'il avait ;
     * rend ce qui manque.
     */
    private static int take(Plan plan, Ingredient ingredient, int units, Item avoid) {
        int missing = units;
        for (Map.Entry<Item, Integer> entry : new ArrayList<>(plan.made.entrySet())) {
            if (missing <= 0) {
                break;
            }
            if (entry.getValue() > 0 && ingredient.test(new ItemStack(entry.getKey()))) {
                int part = Math.min(missing, entry.getValue());
                plan.made.put(entry.getKey(), entry.getValue() - part);
                missing -= part;
            }
        }
        while (missing > 0) {
            // le plus abondant de ce qui convient (des planches de chene plutot que la seule de bouleau)
            Item best = null;
            int most = 0;
            for (Map.Entry<Item, Integer> entry : plan.stock.entrySet()) {
                if (entry.getKey() != avoid && entry.getValue() > most
                        && ingredient.test(new ItemStack(entry.getKey()))) {
                    most = entry.getValue();
                    best = entry.getKey();
                }
            }
            if (best == null) {
                break;
            }
            int part = Math.min(missing, most);
            plan.stock.put(best, most - part);
            plan.used.merge(best, part, Integer::sum);
            missing -= part;
        }
        return missing;
    }

    // -- La demande ---------------------------------------------------------------------------------------------

    /** Ce qu'il a sous la main : son sac (son arme et ses outils en main exceptes) et les coffres pres d'ici. */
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

    /** Les objets qui se fabriquent et repondent a ces mots (les mieux nommes) ; vide : rien de tel. */
    static List<Item> candidates(MinecraftServer server, BotWords.Wish wish) {
        double top = Double.NEGATIVE_INFINITY;
        List<Item> candidates = new ArrayList<>();
        if (wish.words().isEmpty()) {
            return candidates;
        }
        for (Item item : recipes(server).keySet()) {
            double score = BotWords.score(wish.words(), item);
            if (Double.isNaN(score)) {
                continue;
            }
            if (score > top + 1.0e-6) {
                top = score;
                candidates.clear();
            }
            if (Math.abs(score - top) <= 1.0e-6) {
                candidates.add(item);
            }
        }
        if (candidates.size() > 1) {
            // « une pioche », sans dire en quoi : pas les diamants de son proprietaire, sauf s'il les nomme
            List<Item> plain = candidates.stream().filter(item -> !PRECIOUS.matcher(
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath()).find()).toList();
            if (!plain.isEmpty()) {
                candidates = new ArrayList<>(plain);
            }
        }
        // le meilleur que l'on peut faire : la plus solide des pioches possibles
        candidates.sort((a, b) -> Integer.compare(new ItemStack(b).getMaxDamage(), new ItemStack(a).getMaxDamage()));
        return candidates;
    }

    /** Ce qu'il n'utilise pas sans qu'on le lui demande nommement. */
    private static final java.util.regex.Pattern PRECIOUS = java.util.regex.Pattern.compile("diamond|netherite|gold"
            + "|emerald|amethyst|paladium|titane|titanium|endium|findium|obsidian");

    /**
     * « Fabrique 16 torches » : la course, ou null s'il ne peut pas (il dit pourquoi : ce qui manque, la
     * table, son sac plein). {@code candidates} : les objets demandes ({@link #candidates}), non vide.
     */
    static BotCraft ask(BotBrain brain, BotPlayer bot, ServerLevel level, ServerPlayer owner, BotWords.Wish wish,
                        List<Item> candidates) {
        List<BlockPos> chests = BotFetch.sources(bot, level, brain.home(), owner);
        Map<Item, Integer> stock = stock(bot, level, chests);
        Plan lacked = null;
        for (Item item : candidates) {
            int max = new ItemStack(item).getMaxStackSize();
            int amount = Math.min(MAX, wish.precise() ? wish.amount(max) : 0);
            BotCraft trip = plan(brain, bot, level, owner, item, amount, chests, stock, true);
            if (trip != null) {
                return trip;
            }
            if (lacked == null) {
                lacked = last;
            }
        }
        Item first = candidates.getFirst();
        MutableComponent text = Component.literal("Je ne peux pas faire ")
                .append(new ItemStack(first).getHoverName());
        if (lacked != null && lacked.full) {
            text.append(" : mon sac est trop plein pour prendre ce qu'il faut (vide-le un peu, ou dis-moi range)");
        } else if (lacked != null && lacked.lacking != null) {
            text.append(" : il me manque ").append(name(lacked.lacking)).append(" (ni sur moi, ni dans les coffres")
                    .append(" pres d'ici)");
        } else if (lacked != null && lacked.table) {
            text.append(" : il me faut une table de craft pres d'ici (ou quatre planches pour en faire une)");
        }
        brain.say(text.append("."), true);
        return null;
    }

    /** Le dernier plan essaye, rate (pour dire ce qui manque). */
    private static Plan last;

    /**
     * La course pour {@code amount} de cet objet (0 : une fois la recette) ; null s'il manque quelque chose
     * ({@code last} dit quoi). {@code forOwner} : il l'apporte ; sinon il le garde (pour lui).
     */
    private static BotCraft plan(BotBrain brain, BotPlayer bot, ServerLevel level, ServerPlayer owner, Item item,
                                 int amount, List<BlockPos> chests, Map<Item, Integer> stock, boolean forOwner) {
        MinecraftServer server = level.getServer();
        int count = amount;
        if (count <= 0) {
            List<RecipeHolder<CraftingRecipe>> options = recipes(server).getOrDefault(item, List.of());
            count = options.isEmpty() ? 1 : Math.max(1, result(options.getFirst().value()).getCount());
        }
        Plan plan = new Plan(stock);
        if (!solve(server, plan, item, count, 0)) {
            last = plan;
            return null;
        }
        BlockPos table = null;
        int tableSteps = 0;
        if (plan.table) {
            table = table(bot, level);
            if (table == null) {
                // pas de table : il en fait une (quatre planches), puis le reste
                Plan withTable = new Plan(stock);
                if (!solve(server, withTable, Items.CRAFTING_TABLE, 1, 0)) {
                    plan.lacking = null;
                    last = plan;
                    return null;
                }
                tableSteps = withTable.steps.size();
                if (!solve(server, withTable, item, count, 0)) {
                    last = withTable;
                    return null;
                }
                plan = withTable;
            }
        }
        // ce qu'il prend aux coffres : ce qu'il utilise et n'a pas dans son sac
        Map<Item, Integer> want = new LinkedHashMap<>();
        plan.used.forEach((used, units) -> {
            int missing = units - BotGear.count(bot, used);
            if (missing > 0) {
                want.put(used, missing);
            }
        });
        if (!want.isEmpty()) {
            int room = 0;
            for (int index = 0; index < BotGear.BAG; index++) {
                if (bot.getInventory().getItem(index).isEmpty()) {
                    room++;
                }
            }
            int stacks = 0;
            for (Map.Entry<Item, Integer> entry : want.entrySet()) {
                stacks += (entry.getValue() + new ItemStack(entry.getKey()).getMaxStackSize() - 1)
                        / new ItemStack(entry.getKey()).getMaxStackSize();
            }
            if (stacks > room) {
                plan.full = true;
                last = plan;
                return null;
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
        int made = count;
        if (forOwner) {
            brain.say(Component.literal(tableSteps > 0 ? "Je pose une table de craft et je fabrique ca : "
                    : "Je fabrique ca : ").append(BotSupply.label(ItemResource.of(item), made)).append("."), true);
        }
        return new BotCraft(bot, level, forOwner ? owner.getUUID() : null, item, made, plan.steps, want, stops,
                table, tableSteps);
    }

    /** Pour lui : des torches, une pioche, une hache, une epee, du pain ; null s'il ne peut pas. */
    static BotCraft forSelf(BotBrain brain, BotPlayer bot, ServerLevel level, BotSupply.Need need) {
        // pour lui, rien de precieux : de la pierre, du bois, du charbon, de la ficelle (ni le fer, ni les
        // diamants, ni le ble de son proprietaire)
        List<Item> options = switch (need) {
            case TORCH -> List.of(Items.TORCH);
            case PICKAXE -> List.of(Items.STONE_PICKAXE, Items.WOODEN_PICKAXE);
            case AXE -> List.of(Items.STONE_AXE, Items.WOODEN_AXE);
            case WEAPON -> List.of(Items.STONE_SWORD, Items.WOODEN_SWORD);
            case ROD -> List.of(Items.FISHING_ROD);
            case FOOD, SEEDS -> List.of();
        };
        if (options.isEmpty()) {
            return null;
        }
        List<BlockPos> chests = BotChests.around(bot, level, brain.home(), BotFetch.RADIUS, BotFetch.HEIGHT);
        Map<Item, Integer> stock = stock(bot, level, chests);
        for (Item option : options) {
            int amount = need == BotSupply.Need.TORCH ? 16 : need == BotSupply.Need.FOOD ? 6 : 1;
            BotCraft trip = plan(brain, bot, level, null, option, amount, chests, stock, false);
            if (trip != null) {
                brain.say(Component.literal("Je me fabrique ").append(BotSupply.label(ItemResource.of(option),
                        amount)).append("."), true);
                return trip;
            }
        }
        return null;
    }

    /** La table de craft la plus proche, dans son coin (pas dans le claim d'un autre). */
    private static BlockPos table(BotPlayer bot, ServerLevel level) {
        BlockPos center = bot.blockPosition();
        BlockPos best = null;
        double nearest = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-TABLE_RADIUS, -4, -TABLE_RADIUS),
                center.offset(TABLE_RADIUS, 4, TABLE_RADIUS))) {
            if (level.getBlockState(pos).is(Blocks.CRAFTING_TABLE) && ClaimProtection.allows(bot, level, pos)) {
                double distance = pos.distSqr(center);
                if (distance < nearest) {
                    nearest = distance;
                    best = pos.immutable();
                }
            }
        }
        return best;
    }

    private static Component name(Ingredient ingredient) {
        return ingredient.items().findFirst().map(holder -> new ItemStack(holder.value()).getHoverName())
                .orElse(Component.literal("un ingredient"));
    }

    // -- La course ------------------------------------------------------------------------------------------------

    @Override
    Component doing() {
        return Component.literal("Je fabrique ").append(BotSupply.label(ItemResource.of(item), amount)).append(".");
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
            case TABLE -> {
                atTable(brain);
                yield true;
            }
            case CRAFT -> craft(brain);
            case DELIVER -> deliver(brain);
        };
    }

    /** Aux coffres : ce qui lui manque pour fabriquer. */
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
            phase = steps.isEmpty() ? Phase.DELIVER : Phase.TABLE;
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

    /** Vers la table de craft (s'il en faut une), ou la ou il est. */
    private void atTable(BotBrain brain) {
        if (table == null && tableSteps == 0) {
            phase = Phase.CRAFT;
            return;
        }
        if (table == null) {
            // la table se fabrique d'abord, la ou il est
            phase = Phase.CRAFT;
            return;
        }
        Reach reach = approach(brain, table);
        if (reach == Reach.ARRIVED || reach == Reach.STUCK) {
            phase = Phase.CRAFT;
        }
    }

    /** Une etape toutes les demi-secondes : on le voit fabriquer. */
    private boolean craft(BotBrain brain) {
        if (--pause > 0) {
            return true;
        }
        pause = 10;
        if (stepIndex >= steps.size()) {
            phase = owner == null ? Phase.CRAFT : Phase.DELIVER;
            return owner != null;
        }
        if (stepIndex == tableSteps && tableSteps > 0 && table == null) {
            // la table est faite : il la pose a cote de lui, et continue dessus
            table = place(brain);
            if (table == null) {
                brain.say("Je ne trouve pas ou poser la table de craft.", true);
                return false;
            }
        }
        Step step = steps.get(stepIndex++);
        if (!perform(step)) {
            brain.say(Component.literal("Il me manque de quoi faire ")
                    .append(new ItemStack(result(step.holder().value()).getItem()).getHoverName())
                    .append(" : on m'a pris quelque chose en chemin ?"), true);
            return false;
        }
        if (table != null) {
            bot.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(table));
        }
        bot.swing(InteractionHand.MAIN_HAND, true);
        level.playSound(null, bot.getX(), bot.getY(), bot.getZ(), SoundEvents.WOOD_HIT, SoundSource.PLAYERS, 0.5f,
                1.2f);
        return true;
    }

    /** Une etape : les ingredients sortent du sac, ce qui est fabrique y entre (avec ce qui reste, un seau). */
    private boolean perform(Step step) {
        CraftingRecipe recipe = step.holder().value();
        Grid grid = grid(recipe);
        for (int time = 0; time < step.times(); time++) {
            List<ItemStack> used = new ArrayList<>();
            for (Optional<Ingredient> slot : grid.slots()) {
                if (slot.isEmpty()) {
                    used.add(ItemStack.EMPTY);
                    continue;
                }
                int found = BotGear.find(bot, stack -> !stack.isDamageableItem() && slot.get().test(stack));
                if (found < 0) {
                    // rendre ce qui avait ete sorti pour cette fois
                    for (ItemStack back : used) {
                        if (!back.isEmpty()) {
                            bot.getInventory().add(back);
                        }
                    }
                    return false;
                }
                used.add(bot.getInventory().getItem(found).split(1));
            }
            CraftingInput input = CraftingInput.of(grid.width(), grid.height(), used);
            ItemStack made = recipe.assemble(input);
            for (ItemStack rest : recipe.getRemainingItems(input)) {
                if (!rest.isEmpty()) {
                    give(rest);
                }
            }
            give(made);
        }
        bot.getInventory().setChanged();
        return true;
    }

    private void give(ItemStack stack) {
        bot.getInventory().add(stack);
        if (!stack.isEmpty()) {
            bot.drop(stack, false);
        }
    }

    /** La table de craft qu'il vient de faire : a cote de lui, sur un sol solide, dans son coin. */
    private BlockPos place(BotBrain brain) {
        if (BotGear.remove(bot, Items.CRAFTING_TABLE, 1) <= 0) {
            return null;
        }
        BlockPos feet = bot.blockPosition();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos pos = feet.relative(direction);
            if (level.getBlockState(pos).canBeReplaced() && level.getBlockState(pos.below()).isFaceSturdy(level,
                    pos.below(), Direction.UP) && ClaimProtection.allows(bot, level, pos)
                    && level.getEntities(null, new net.minecraft.world.phys.AABB(pos)).isEmpty()) {
                level.setBlock(pos, Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
                level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0f, 0.8f);
                bot.swing(InteractionHand.MAIN_HAND, true);
                return pos;
            }
        }
        // pas de place : la table reste dans son sac
        bot.getInventory().add(new ItemStack(Items.CRAFTING_TABLE));
        return null;
    }

    /** Il l'apporte : de la main a la main, le reste a ses pieds. */
    private boolean deliver(BotBrain brain) {
        ServerPlayer to = brain.ownerOnline();
        if (owner == null || to == null || !to.getUUID().equals(owner)) {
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
        int left = amount;
        int given = 0;
        boolean dropped = false;
        for (int slot = BotGear.BAG - 1; slot >= 0 && left > 0; slot--) {
            ItemStack here = bot.getInventory().getItem(slot);
            if (!here.is(item)) {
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
            brain.say("Je l'ai fabrique, mais je ne l'ai plus : on me l'a pris en chemin ?", true);
            return false;
        }
        to.level().playSound(null, to.getX(), to.getY(), to.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS,
                0.3f, 1.0f);
        brain.say(Component.literal("Tiens : ").append(BotSupply.label(ItemResource.of(item), given))
                .append(dropped ? " (ton inventaire est plein : le reste est a tes pieds)." : "."), true);
        return false;
    }

    @Override
    void cancel(BotBrain brain) {
        super.cancel(brain);
        if (phase == Phase.DELIVER && owner != null && brain.ownerOnline() != null) {
            brain.say("Je n'arrive pas jusqu'a toi : je garde ca sur moi.", true);
        }
    }
}
