package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Ses mains dans tout ce qui contient des objets : coffres, tiroirs, caisses et machines, ceux de
 * Minecraft comme ceux des mods. Deux facons d'y acceder, celle d'un joueur d'abord.
 *
 * <p>Le bloc a un ecran (un four, un alambic, le broyeur, la palamachine, un coffre...) : il l'ouvre
 * d'un clic droit, la main vide, comme un joueur. Les protections du bloc jouent (un coffre
 * verrouille, un claim, un coffre bloque), et il s'y sert par les cases de l'ecran, avec leurs regles :
 * un clic avec Maj range l'objet la ou la machine le veut (le combustible dans sa case), la case de
 * sortie ne se remplit pas.
 *
 * <p>Pas d'ecran (un tiroir de Storage Drawers, un depot de Create, une caisse) : par la capacite
 * d'objets de NeoForge, celle des tuyaux et des entonnoirs, sans face d'abord puis face par face (le
 * dessus pour les entrees, le dessous pour les sorties, comme un entonnoir).
 */
final class BotHands {

    /** Ce qu'un serveur veut voir traite comme un rangement (ses coffres a lui) : une etiquette de blocs. */
    static final TagKey<Block> STORAGE = TagKey.create(BuiltInRegistries.BLOCK.key(),
            Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "teammate_storage"));
    /** Ce qu'il ne touche jamais, meme si on le lui demande. */
    static final TagKey<Block> HANDS_OFF = TagKey.create(BuiltInRegistries.BLOCK.key(),
            Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "teammate_hands_off"));
    /** Le nom d'un rangement, dans l'identifiant du bloc ({@code storagedrawers:oak_full_drawers_2}). */
    private static final Set<String> STORAGE_WORDS = Set.of("chest", "chests", "barrel", "barrels", "crate",
            "crates", "drawer", "drawers", "vault", "locker", "lockers", "cabinet", "cabinets", "strongbox",
            "trunk", "wardrobe", "cupboard");
    /** Un rangement trie : il ne recoit que ce qu'il contient deja (un tiroir vide prendrait n'importe quoi). */
    private static final Set<String> SORTED_WORDS = Set.of("drawer", "drawers");
    /** Les faces, dans l'ordre ou il y met : le dessus (les entrees), les cotes, le dessous en dernier. */
    private static final Direction[] SIDES = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST,
            Direction.EAST, Direction.DOWN};
    private static final Map<Block, Boolean> NAMED = new ConcurrentHashMap<>();
    private static final Map<Block, Boolean> SORTED = new ConcurrentHashMap<>();

    private BotHands() {
    }

    // -- Ce que c'est -------------------------------------------------------------------------------------

    /** Un rangement d'un mod : etiquete, ou son nom le dit (coffre, caisse, tiroir, baril, casier...). */
    static boolean storageLike(BlockState state) {
        return state.is(STORAGE) || NAMED.computeIfAbsent(state.getBlock(), block -> named(block, STORAGE_WORDS));
    }

    /** Un rangement trie (un tiroir) : on n'y range que ce qui s'y trouve deja. */
    static boolean sorted(BlockState state) {
        return SORTED.computeIfAbsent(state.getBlock(), block -> named(block, SORTED_WORDS));
    }

    private static boolean named(Block block, Set<String> words) {
        for (String token : BuiltInRegistries.BLOCK.getKey(block).getPath().split("[^a-z0-9]+")) {
            if (words.contains(token)) {
                return true;
            }
        }
        return false;
    }

    /** Quelque chose ou l'on met et prend des objets : un ecran, un inventaire, ou la capacite des tuyaux. */
    static boolean holds(ServerLevel level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null || level.getBlockState(pos).is(HANDS_OFF)) {
            return false;
        }
        return entity instanceof Container || entity instanceof MenuProvider || !handlers(level, pos).isEmpty();
    }

    /** Un bloc qui s'ouvre sur un ecran, comme un coffre ou un four. */
    static boolean screen(ServerLevel level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null) {
            return false;
        }
        if (entity instanceof MenuProvider) {
            return true;
        }
        try {
            return level.getBlockState(pos).getMenuProvider(level, pos) != null;
        } catch (RuntimeException error) {
            return false;
        }
    }

    // -- La capacite d'objets ----------------------------------------------------------------------------------

    private static ResourceHandler<ItemResource> side(ServerLevel level, BlockPos pos, Direction side) {
        try {
            return level.getCapability(Capabilities.Item.BLOCK, pos, side);
        } catch (RuntimeException error) {
            return null;
        }
    }

    /** Ses acces par la capacite : sans face d'abord (tout l'inventaire), puis chaque face, une fois chacun. */
    static List<ResourceHandler<ItemResource>> handlers(ServerLevel level, BlockPos pos) {
        List<ResourceHandler<ItemResource>> found = new ArrayList<>();
        add(found, side(level, pos, null));
        for (Direction side : SIDES) {
            add(found, side(level, pos, side));
        }
        return found;
    }

    private static void add(List<ResourceHandler<ItemResource>> found, ResourceHandler<ItemResource> handler) {
        if (handler == null) {
            return;
        }
        for (ResourceHandler<ItemResource> known : found) {
            if (known == handler) {
                return;
            }
        }
        found.add(handler);
    }

    /** L'acces le plus large d'un rangement : sans face, sinon la face qui montre le plus de cases. */
    static ResourceHandler<ItemResource> widest(ServerLevel level, BlockPos pos) {
        ResourceHandler<ItemResource> whole = side(level, pos, null);
        if (whole != null) {
            return whole;
        }
        ResourceHandler<ItemResource> best = null;
        for (Direction side : SIDES) {
            ResourceHandler<ItemResource> handler = side(level, pos, side);
            if (handler != null && (best == null || handler.size() > best.size())) {
                best = handler;
            }
        }
        return best;
    }

    // -- Voir dedans, sans y toucher ---------------------------------------------------------------------------

    /**
     * Ce qu'il y a dedans : chaque sorte d'objet une fois, avec son nombre. Sans face si le bloc le
     * permet ; sinon le plus qu'une face en montre (deux faces montrent souvent les memes cases : on ne
     * les additionne pas) ; a defaut, son inventaire tel quel. Vide aussi s'il ne se laisse pas voir.
     */
    static Map<ItemResource, Integer> contents(ServerLevel level, BlockPos pos) {
        ResourceHandler<ItemResource> whole = side(level, pos, null);
        if (whole != null) {
            return read(whole);
        }
        Map<ItemResource, Integer> found = new LinkedHashMap<>();
        boolean any = false;
        for (Direction side : SIDES) {
            ResourceHandler<ItemResource> handler = side(level, pos, side);
            if (handler != null) {
                any = true;
                read(handler).forEach((resource, amount) -> found.merge(resource, amount, Math::max));
            }
        }
        if (!any && level.getBlockEntity(pos) instanceof Container container) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                ItemStack stack = container.getItem(slot);
                if (!stack.isEmpty()) {
                    found.merge(ItemResource.of(stack), stack.getCount(), Integer::sum);
                }
            }
        }
        return found;
    }

    /** Peut-il voir dedans sans l'ouvrir ? */
    static boolean readable(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Container || !handlers(level, pos).isEmpty();
    }

    private static Map<ItemResource, Integer> read(ResourceHandler<ItemResource> handler) {
        Map<ItemResource, Integer> found = new LinkedHashMap<>();
        try {
            for (int index = 0; index < handler.size(); index++) {
                ItemResource resource = handler.getResource(index);
                int amount = handler.getAmountAsInt(index);
                if (!resource.isEmpty() && amount > 0) {
                    found.merge(resource, amount, Integer::sum);
                }
            }
        } catch (RuntimeException error) {
            // un mod qui se lit mal : ce qu'on a vu jusque-la
        }
        return found;
    }

    /**
     * Ce qu'une machine a produit et qu'on peut y prendre, vu sans l'ouvrir : ce qu'un entonnoir en
     * tirerait par le dessous (a defaut de dessous, par ses autres acces) et qu'elle ne reprendrait pas
     * (ce qu'elle accepte en entree n'est pas une sortie) ; sans capacite, les cases de son inventaire qui
     * refusent ce qu'elles contiennent.
     */
    static Map<Item, Integer> ready(ServerLevel level, BlockPos pos) {
        Map<Item, Integer> found = new LinkedHashMap<>();
        ResourceHandler<ItemResource> below = side(level, pos, Direction.DOWN);
        List<ResourceHandler<ItemResource>> from = below != null ? List.of(below) : handlers(level, pos);
        if (!from.isEmpty()) {
            Map<ItemResource, Integer> most = new LinkedHashMap<>();
            for (ResourceHandler<ItemResource> handler : from) {
                for (Map.Entry<ItemResource, Integer> entry : read(handler).entrySet()) {
                    if (output(handler, entry.getKey())) {
                        most.merge(entry.getKey(), takeable(handler, entry.getKey(), entry.getValue()), Math::max);
                    }
                }
            }
            most.forEach((resource, amount) -> {
                if (amount > 0) {
                    found.merge(resource.getItem(), amount, Integer::sum);
                }
            });
            return found;
        }
        if (level.getBlockEntity(pos) instanceof Container container) {
            for (int slot = 0; slot < container.getContainerSize(); slot++) {
                ItemStack stack = container.getItem(slot);
                if (!stack.isEmpty() && !container.canPlaceItem(slot, stack)) {
                    found.merge(stack.getItem(), stack.getCount(), Integer::sum);
                }
            }
        }
        return found;
    }

    /** Ce qu'il reste a traiter dans une machine : rien, quelque chose, ou on ne sait pas le voir. */
    enum Inputs {
        EMPTY, BUSY, UNKNOWN
    }

    /**
     * Ses entrees, celles d'un entonnoir pose dessus (la face du dessus) : vides, la fournee est finie.
     * Inconnu si la machine ne distingue pas ses faces.
     */
    static Inputs inputs(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof WorldlyContainer sided) {
            int[] slots = sided.getSlotsForFace(Direction.UP);
            if (slots.length == 0) {
                return Inputs.UNKNOWN;
            }
            for (int slot : slots) {
                if (!sided.getItem(slot).isEmpty()) {
                    return Inputs.BUSY;
                }
            }
            return Inputs.EMPTY;
        }
        ResourceHandler<ItemResource> above = side(level, pos, Direction.UP);
        ResourceHandler<ItemResource> below = side(level, pos, Direction.DOWN);
        if (above == null || below == null || above == below) {
            return Inputs.UNKNOWN;
        }
        for (ItemResource resource : read(above).keySet()) {
            if (!output(above, resource)) {
                // ce que la machine reprendrait par le dessus : une entree qui attend encore
                return Inputs.BUSY;
            }
        }
        return Inputs.EMPTY;
    }

    /** Combien on pourrait en tirer par cet acces (un essai, sans rien deplacer). */
    private static int takeable(ResourceHandler<ItemResource> handler, ItemResource resource, int amount) {
        try (Transaction transaction = Transaction.openRoot()) {
            // sans valider : tout revient en place a la fermeture
            return handler.extract(resource, amount, transaction);
        } catch (RuntimeException error) {
            return 0;
        }
    }

    /** Une sortie : la machine ne reprendrait pas cet objet par cet acces (un essai, sans rien deplacer). */
    private static boolean output(ResourceHandler<ItemResource> handler, ItemResource resource) {
        try (Transaction transaction = Transaction.openRoot()) {
            return handler.insert(resource, 1, transaction) <= 0;
        } catch (RuntimeException error) {
            return true;
        }
    }

    /** Son energie et ses liquides, s'il en a (« , energie 40 % », « , Eau 2000 mB ») ; vide sinon. */
    static MutableComponent gauges(ServerLevel level, BlockPos pos) {
        MutableComponent text = Component.empty();
        try {
            EnergyHandler energy = level.getCapability(Capabilities.Energy.BLOCK, pos, null);
            for (int index = 0; energy == null && index < SIDES.length; index++) {
                energy = level.getCapability(Capabilities.Energy.BLOCK, pos, SIDES[index]);
            }
            if (energy != null && energy.getCapacityAsLong() > 0L) {
                text.append(", energie " + Math.round(100.0d * energy.getAmountAsLong() / energy.getCapacityAsLong())
                        + " %");
            }
            ResourceHandler<FluidResource> fluids = level.getCapability(Capabilities.Fluid.BLOCK, pos, null);
            for (int index = 0; fluids == null && index < SIDES.length; index++) {
                fluids = level.getCapability(Capabilities.Fluid.BLOCK, pos, SIDES[index]);
            }
            if (fluids != null) {
                for (int index = 0; index < Math.min(fluids.size(), 4); index++) {
                    FluidResource fluid = fluids.getResource(index);
                    long amount = fluids.getAmountAsLong(index);
                    if (!fluid.isEmpty() && amount > 0L) {
                        text.append(", ").append(fluid.getHoverName()).append(" " + amount + " mB");
                    }
                }
            }
        } catch (RuntimeException error) {
            // un mod qui se lit mal : on n'en dit rien
        }
        return text;
    }

    // -- S'y servir -----------------------------------------------------------------------------------------------

    /**
     * Il ouvre le bloc pour s'y servir : son ecran s'il en a un (comme un joueur), sinon la capacite
     * d'objets. Null : rien a y faire (protege, verrouille, pas un contenant).
     */
    static Session open(BotPlayer bot, ServerLevel level, BlockPos pos) {
        if (level.getBlockState(pos).is(HANDS_OFF) || !BotChests.usable(bot, level, pos)) {
            return null;
        }
        if (screen(level, pos)) {
            AbstractContainerMenu menu = click(bot, level, pos);
            if (menu != null) {
                List<Slot> slots = new ArrayList<>();
                for (Slot slot : menu.slots) {
                    if (!(slot.container instanceof Inventory) && slot.isActive() && !slot.isFake()) {
                        slots.add(slot);
                    }
                }
                if (!slots.isEmpty()) {
                    return new Session(bot, level, pos, menu, slots, List.of());
                }
                bot.closeContainer();
            }
        }
        List<ResourceHandler<ItemResource>> handlers = handlers(level, pos);
        if (handlers.isEmpty()) {
            return null;
        }
        if (!BotWork.storage(level, pos) && handlers.size() > 1) {
            // une machine : les faces d'abord (le dessus, les entrees), tout l'inventaire ensuite
            ResourceHandler<ItemResource> whole = side(level, pos, null);
            if (whole != null && handlers.remove(whole)) {
                handlers.add(handlers.size() - 1, whole);
            }
        }
        BotChests.open(bot, level, pos);
        return new Session(bot, level, pos, null, List.of(), handlers);
    }

    /**
     * Un clic droit sur le bloc, la main vide (ce qu'il tient est mis de cote le temps du clic : un
     * tiroir, une machine prendraient son epee). Rend l'ecran qui s'est ouvert, ou null.
     */
    private static AbstractContainerMenu click(BotPlayer bot, ServerLevel level, BlockPos pos) {
        if (bot.containerMenu != bot.inventoryMenu) {
            bot.closeContainer();
        }
        Inventory inventory = bot.getInventory();
        int selected = inventory.getSelectedSlot();
        ItemStack held = inventory.getItem(selected);
        inventory.setItem(selected, ItemStack.EMPTY);
        boolean crouched = bot.isShiftKeyDown();
        bot.setShiftKeyDown(false);
        try {
            Vec3 middle = Vec3.atCenterOf(pos);
            BlockHitResult hit = new BlockHitResult(middle, facing(bot.getEyePosition(), middle), pos, false);
            bot.gameMode.useItemOn(bot, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
        } catch (RuntimeException error) {
            DoHy.LOGGER.debug("Coequipier : {} ne s'ouvre pas ({})", level.getBlockState(pos), error.toString());
        } finally {
            ItemStack now = inventory.getItem(selected);
            if (now.isEmpty()) {
                inventory.setItem(selected, held);
            } else if (!held.isEmpty()) {
                // le clic lui a mis quelque chose en main : ce qu'il tenait retourne au sac
                inventory.placeItemBackInInventory(held);
            }
            bot.setShiftKeyDown(crouched);
        }
        bot.swing(InteractionHand.MAIN_HAND, true);
        return bot.containerMenu != bot.inventoryMenu ? bot.containerMenu : null;
    }

    /** La face du bloc tournee vers lui. */
    private static Direction facing(Vec3 from, Vec3 middle) {
        double dx = from.x - middle.x;
        double dy = from.y - middle.y;
        double dz = from.z - middle.z;
        if (Math.abs(dy) > Math.abs(dx) && Math.abs(dy) > Math.abs(dz)) {
            return dy > 0.0d ? Direction.UP : Direction.DOWN;
        }
        if (Math.abs(dx) > Math.abs(dz)) {
            return dx > 0.0d ? Direction.EAST : Direction.WEST;
        }
        return dz > 0.0d ? Direction.SOUTH : Direction.NORTH;
    }

    /** Le bloc ouvert devant lui : par son ecran ({@code menu}), ou par la capacite ({@code handlers}). */
    static final class Session {
        private final BotPlayer bot;
        private final ServerLevel level;
        private final BlockPos pos;
        private final AbstractContainerMenu menu;
        private final List<Slot> slots;
        private final List<ResourceHandler<ItemResource>> handlers;

        private Session(BotPlayer bot, ServerLevel level, BlockPos pos, AbstractContainerMenu menu, List<Slot> slots,
                        List<ResourceHandler<ItemResource>> handlers) {
            this.bot = bot;
            this.level = level;
            this.pos = pos;
            this.menu = menu;
            this.slots = slots;
            this.handlers = handlers;
        }

        /** Ouvert comme un joueur, par son ecran ? */
        boolean screen() {
            return menu != null;
        }

        /** L'ecran s'est referme tout seul (trop loin, le bloc casse) : plus rien a y faire. */
        boolean lost() {
            return menu != null && bot.containerMenu != menu;
        }

        /** Il y met jusqu'a {@code count} objets de cette sorte pris dans son sac ; rend combien y sont entres. */
        int put(Item item, int count) {
            if (count <= 0 || lost()) {
                return 0;
            }
            int moved = menu != null ? putByScreen(item, count) : putByHandlers(item, count);
            if (moved > 0) {
                bot.getInventory().setChanged();
            }
            return moved;
        }

        private int putByScreen(Item item, int count) {
            Inventory inventory = bot.getInventory();
            int moved = 0;
            for (int index = 0; index < BotGear.BAG && moved < count; index++) {
                ItemStack stack = inventory.getItem(index);
                if (!stack.is(item)) {
                    continue;
                }
                Slot from = bagSlot(index);
                int want = Math.min(count - moved, stack.getCount());
                // le surplus mis de cote : un clic avec Maj deplace toute la pile
                ItemStack aside = stack.getCount() > want ? stack.split(stack.getCount() - want) : ItemStack.EMPTY;
                int before = BotGear.count(bot, item);
                try {
                    if (from != null) {
                        for (int tries = 0; tries < 4 && inventory.getItem(index).is(item); tries++) {
                            int had = inventory.getItem(index).getCount();
                            menu.quickMoveStack(bot, from.index);
                            if (inventory.getItem(index).getCount() >= had) {
                                break;
                            }
                        }
                    } else {
                        // un ecran sans les cases du joueur : case par case, la ou la machine l'accepte
                        for (Slot slot : slots) {
                            ItemStack left = inventory.getItem(index);
                            if (left.isEmpty()) {
                                break;
                            }
                            slot.safeInsert(left, left.getCount());
                        }
                    }
                } catch (RuntimeException error) {
                    DoHy.LOGGER.debug("Coequipier : {} refuse le depot ({})", level.getBlockState(pos),
                            error.toString());
                } finally {
                    moved += Math.max(0, before - BotGear.count(bot, item));
                    giveBack(inventory, index, aside);
                }
            }
            menu.broadcastChanges();
            return moved;
        }

        /** Le surplus mis de cote retourne dans sa case (ou ailleurs dans le sac si elle est prise). */
        private void giveBack(Inventory inventory, int index, ItemStack aside) {
            if (aside.isEmpty()) {
                return;
            }
            ItemStack left = inventory.getItem(index);
            if (left.isEmpty()) {
                inventory.setItem(index, aside);
            } else if (ItemStack.isSameItemSameComponents(left, aside)
                    && left.getCount() + aside.getCount() <= left.getMaxStackSize()) {
                left.grow(aside.getCount());
            } else {
                inventory.placeItemBackInInventory(aside);
            }
        }

        /** La case de l'ecran qui montre cette case de son sac. */
        private Slot bagSlot(int index) {
            for (Slot slot : menu.slots) {
                if (slot.container == bot.getInventory() && slot.getContainerSlot() == index) {
                    return slot;
                }
            }
            return null;
        }

        private int putByHandlers(Item item, int count) {
            Inventory inventory = bot.getInventory();
            int moved = 0;
            for (int index = 0; index < BotGear.BAG && moved < count; index++) {
                ItemStack stack = inventory.getItem(index);
                if (!stack.is(item)) {
                    continue;
                }
                for (ResourceHandler<ItemResource> handler : handlers) {
                    int want = Math.min(count - moved, stack.getCount());
                    if (want <= 0) {
                        break;
                    }
                    try (Transaction transaction = Transaction.openRoot()) {
                        int inserted = handler.insert(ItemResource.of(stack), want, transaction);
                        if (inserted > 0) {
                            transaction.commit();
                            stack.shrink(inserted);
                            moved += inserted;
                        }
                    } catch (RuntimeException error) {
                        DoHy.LOGGER.debug("Coequipier : {} refuse le depot ({})", level.getBlockState(pos),
                                error.toString());
                    }
                }
            }
            return moved;
        }

        /**
         * Il y prend jusqu'a {@code count} objets parmi ceux qui conviennent, dans la limite de la place
         * de son sac ; {@code outputs} : seulement ce que la machine a produit. Rend ce qu'il a pris.
         */
        Map<Item, Integer> take(Predicate<ItemStack> wanted, int count, boolean outputs) {
            Map<Item, Integer> got = new LinkedHashMap<>();
            if (count <= 0 || lost()) {
                return got;
            }
            if (menu != null) {
                takeByScreen(wanted, count, outputs, got);
            } else {
                takeByHandlers(wanted, count, outputs, got);
            }
            if (!got.isEmpty()) {
                bot.getInventory().setChanged();
            }
            return got;
        }

        private void takeByScreen(Predicate<ItemStack> wanted, int count, boolean outputs, Map<Item, Integer> got) {
            int left = count;
            // les sorties d'abord (une case qui refuse ce qu'elle contient), puis le reste
            for (int pass = 0; pass < (outputs ? 1 : 2) && left > 0; pass++) {
                for (Slot slot : slots) {
                    if (left <= 0) {
                        break;
                    }
                    ItemStack here = slot.getItem();
                    if (here.isEmpty() || !wanted.test(here) || !slot.mayPickup(bot)
                            || slot.mayPlace(here) == (pass == 0)) {
                        continue;
                    }
                    Item item = here.getItem();
                    int want = Math.min(left, Math.min(here.getCount(), BotGear.room(bot, here)));
                    if (want <= 0) {
                        continue;
                    }
                    int before = BotGear.count(bot, item);
                    try {
                        if (want >= here.getCount()) {
                            // toute la pile : comme un clic avec Maj (l'experience d'un four vient avec)
                            menu.quickMoveStack(bot, slot.index);
                        } else {
                            ItemStack taken = slot.safeTake(want, Integer.MAX_VALUE, bot);
                            bot.getInventory().add(taken);
                            if (!taken.isEmpty()) {
                                ItemStack back = slot.safeInsert(taken);
                                if (!back.isEmpty()) {
                                    bot.drop(back, false);
                                }
                            }
                        }
                    } catch (RuntimeException error) {
                        DoHy.LOGGER.debug("Coequipier : {} refuse le retrait ({})", level.getBlockState(pos),
                                error.toString());
                    }
                    int gained = BotGear.count(bot, item) - before;
                    if (gained > 0) {
                        got.merge(item, gained, Integer::sum);
                        left -= gained;
                    }
                }
            }
            menu.broadcastChanges();
        }

        private void takeByHandlers(Predicate<ItemStack> wanted, int count, boolean outputs, Map<Item, Integer> got) {
            // le dessous d'abord : la ou un entonnoir prend ce qu'une machine a produit
            List<ResourceHandler<ItemResource>> order = new ArrayList<>();
            ResourceHandler<ItemResource> below = side(level, pos, Direction.DOWN);
            if (below != null) {
                order.add(below);
            }
            if (!outputs || below == null) {
                for (ResourceHandler<ItemResource> handler : handlers) {
                    add(order, handler);
                }
            }
            int left = count;
            for (ResourceHandler<ItemResource> handler : order) {
                for (Map.Entry<ItemResource, Integer> entry : read(handler).entrySet()) {
                    if (left <= 0) {
                        return;
                    }
                    ItemResource resource = entry.getKey();
                    ItemStack like = resource.toStack(1);
                    if (!wanted.test(like) || outputs && !output(handler, resource)) {
                        // « ce qui est pret » : pas ce que la machine attend encore de traiter
                        continue;
                    }
                    int want = Math.min(left, Math.min(entry.getValue(), BotGear.room(bot, like)));
                    if (want <= 0) {
                        continue;
                    }
                    int taken = 0;
                    try (Transaction transaction = Transaction.openRoot()) {
                        taken = handler.extract(resource, want, transaction);
                        if (taken > 0) {
                            transaction.commit();
                        }
                    } catch (RuntimeException error) {
                        DoHy.LOGGER.debug("Coequipier : {} refuse le retrait ({})", level.getBlockState(pos),
                                error.toString());
                    }
                    if (taken <= 0) {
                        continue;
                    }
                    ItemStack stack = resource.toStack(taken);
                    bot.getInventory().add(stack);
                    if (!stack.isEmpty()) {
                        bot.drop(stack, false);
                    }
                    got.merge(resource.getItem(), taken, Integer::sum);
                    left -= taken;
                }
            }
        }

        /** Il referme : l'ecran se ferme (le couvercle retombe), ce qu'il tenait au curseur retourne au sac. */
        void close() {
            if (menu != null) {
                if (bot.containerMenu == menu) {
                    bot.closeContainer();
                }
            } else {
                BotChests.close(bot);
            }
            BotGear.holdWeapon(bot);
        }
    }
}
