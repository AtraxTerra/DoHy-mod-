package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.palamod.golem.PalaGolem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Le sac du coequipier, range comme un joueur range le sien : sa meilleure arme en main, sa
 * meilleure armure sur le dos, de quoi manger, et une pile de chaque graine pour replanter. Le
 * reste (le butin, la recolte) part au coffre.
 */
final class BotGear {

    /** Les 36 cases du sac (barre d'action comprise), sans l'armure ni la seconde main. */
    static final int BAG = 36;
    /** Les cases de la barre d'action. */
    static final int HOTBAR = 9;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET};
    /** Ce qui se mange mais rend malade, ou teleporte : jamais pour se nourrir. */
    private static final Set<Item> BAD_FOOD = Set.of(Items.ROTTEN_FLESH, Items.SPIDER_EYE, Items.POISONOUS_POTATO,
            Items.PUFFERFISH, Items.CHORUS_FRUIT, Items.SUSPICIOUS_STEW);

    private BotGear() {
    }

    // -- Les mesures -----------------------------------------------------------------------------

    /** Les degats d'une arme en main (les bonus de l'objet, sans la force de base du joueur). */
    static double damage(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0.0d;
        }
        double[] total = {0.0d};
        stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.value() == Attributes.ATTACK_DAMAGE.value()
                    && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                total[0] += modifier.amount();
            }
        });
        return total[0];
    }

    /** L'armure et la robustesse qu'une piece donne a cette place. */
    static double protection(ItemStack stack, EquipmentSlot slot) {
        if (stack.isEmpty()) {
            return 0.0d;
        }
        double[] total = {0.0d};
        stack.forEachModifier(slot, (attribute, modifier) -> {
            boolean armor = attribute.value() == Attributes.ARMOR.value()
                    || attribute.value() == Attributes.ARMOR_TOUGHNESS.value();
            if (armor && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                total[0] += modifier.amount();
            }
        });
        return total[0];
    }

    static boolean goodFood(ItemStack stack) {
        return !stack.isEmpty() && stack.has(DataComponents.FOOD) && !BAD_FOOD.contains(stack.getItem());
    }

    /** Ce que rapporte un aliment (0 pour ce qui ne se mange pas). */
    static int nutrition(ItemStack stack) {
        FoodProperties food = stack.get(DataComponents.FOOD);
        return food == null ? 0 : food.nutrition();
    }

    /** Une epee (celles des mods comprises) : ce qu'il prend comme arme dans un coffre. */
    static boolean sword(ItemStack stack) {
        if (stack.isEmpty() || damage(stack) <= 0.0d) {
            return false;
        }
        return stack.is(ItemTags.SWORDS) || BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_sword");
    }

    /**
     * Ce qu'il ne prend jamais de lui-meme dans un coffre : un objet enchante, renomme ou rare (une
     * pomme doree, un trident). Pour ceux-la, c'est a son proprietaire de les lui donner.
     */
    static boolean precious(ItemStack stack) {
        return stack.isEnchanted() || stack.has(DataComponents.CUSTOM_NAME) || stack.getRarity() != Rarity.COMMON;
    }

    /** A-t-il une arme (un objet qui frappe plus fort que le poing) ? */
    static boolean armed(BotPlayer bot) {
        return find(bot, stack -> damage(stack) > 0.0d) >= 0;
    }

    /** La place pour cet objet dans le sac : les cases vides et ce qui manque aux piles du meme objet. */
    static int room(BotPlayer bot, ItemStack like) {
        int max = like.getMaxStackSize();
        int room = 0;
        for (int index = 0; index < BAG; index++) {
            ItemStack here = bot.getInventory().getItem(index);
            if (here.isEmpty()) {
                room += max;
            } else if (ItemStack.isSameItemSameComponents(here, like)) {
                room += Math.max(0, max - here.getCount());
            }
        }
        return room;
    }

    /** Une graine (ou une plante) qui se replante : la recolte en a besoin. */
    static boolean plantable(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem item) {
            Block block = item.getBlock();
            return block instanceof CropBlock || block instanceof StemBlock || block instanceof NetherWartBlock
                    || block instanceof CocoaBlock || block instanceof SugarCaneBlock
                    || block instanceof SweetBerryBushBlock;
        }
        return false;
    }

    // -- Ce qu'il porte ----------------------------------------------------------------------------

    /** La meilleure armure du sac passe sur lui (l'ancienne retourne dans le sac), un bouclier en seconde main. */
    static void equip(BotPlayer bot) {
        Inventory inventory = bot.getInventory();
        for (EquipmentSlot slot : ARMOR) {
            ItemStack worn = bot.getItemBySlot(slot);
            double best = protection(worn, slot);
            int chosen = -1;
            for (int index = 0; index < BAG; index++) {
                ItemStack stack = inventory.getItem(index);
                Equippable equippable = stack.isEmpty() ? null : stack.get(DataComponents.EQUIPPABLE);
                if (equippable == null || equippable.slot() != slot) {
                    continue;
                }
                double value = protection(stack, slot);
                if (value > best + 0.01d) {
                    best = value;
                    chosen = index;
                }
            }
            if (chosen >= 0) {
                ItemStack piece = inventory.getItem(chosen).copy();
                inventory.setItem(chosen, worn.copy());
                bot.setItemSlot(slot, piece);
            }
        }
        // un bouclier dans la seconde main, si elle est libre
        if (bot.getOffhandItem().isEmpty()) {
            int shield = find(bot, stack -> stack.has(DataComponents.BLOCKS_ATTACKS));
            if (shield >= 0) {
                bot.setItemSlot(EquipmentSlot.OFFHAND, inventory.getItem(shield).copy());
                inventory.setItem(shield, ItemStack.EMPTY);
            }
        }
    }

    /** Sa meilleure arme en main (rangee dans la premiere case de la barre), ou la main vide. */
    static void holdWeapon(BotPlayer bot) {
        Inventory inventory = bot.getInventory();
        int best = -1;
        double most = 0.0d;
        for (int index = 0; index < BAG; index++) {
            double value = damage(inventory.getItem(index));
            if (value > most) {
                most = value;
                best = index;
            }
        }
        if (best < 0) {
            for (int index = 0; index < HOTBAR; index++) {
                if (inventory.getItem(index).isEmpty()) {
                    select(bot, index);
                    return;
                }
            }
            return;
        }
        select(bot, toHotbar(bot, best, 0));
    }

    static void select(BotPlayer bot, int hotbar) {
        if (bot.getInventory().getSelectedSlot() != hotbar) {
            bot.getInventory().setSelectedSlot(hotbar);
        }
    }

    /** Amene une case du sac dans la barre d'action (a la place voulue) ; rend sa case dans la barre. */
    static int toHotbar(BotPlayer bot, int index, int wanted) {
        if (Inventory.isHotbarSlot(index)) {
            return index;
        }
        Inventory inventory = bot.getInventory();
        ItemStack moved = inventory.getItem(index).copy();
        inventory.setItem(index, inventory.getItem(wanted).copy());
        inventory.setItem(wanted, moved);
        return wanted;
    }

    /** La case de la meilleure nourriture (la plus nourrissante), -1 sans rien a manger. */
    static int food(BotPlayer bot) {
        Inventory inventory = bot.getInventory();
        int best = -1;
        int most = 0;
        for (int index = 0; index < BAG; index++) {
            ItemStack stack = inventory.getItem(index);
            if (!goodFood(stack)) {
                continue;
            }
            FoodProperties food = stack.get(DataComponents.FOOD);
            int value = food == null ? 0 : food.nutrition();
            if (value > most) {
                most = value;
                best = index;
            }
        }
        return best;
    }

    static int find(BotPlayer bot, Predicate<ItemStack> test) {
        Inventory inventory = bot.getInventory();
        for (int index = 0; index < BAG; index++) {
            ItemStack stack = inventory.getItem(index);
            if (!stack.isEmpty() && test.test(stack)) {
                return index;
            }
        }
        return -1;
    }

    /**
     * Le meilleur outil du sac pour ce bloc, pris en main (la deuxieme case de la barre) : la plus
     * grande vitesse de casse, parmi les outils qui le recoltent s'il en faut un (une pioche pour la
     * pierre). Jamais un outil enchante presque casse : il le garde pour le reparer. Faux s'il
     * faudrait un outil qu'il n'a pas.
     */
    static boolean toolFor(BotPlayer bot, BlockState state) {
        Inventory inventory = bot.getInventory();
        boolean needed = state.requiresCorrectToolForDrops();
        int best = -1;
        float fastest = 1.0f;
        for (int index = 0; index < BAG; index++) {
            ItemStack stack = inventory.getItem(index);
            if (stack.isEmpty() || worn(stack) || needed && !stack.isCorrectToolForDrops(state)) {
                continue;
            }
            float speed = stack.getDestroySpeed(state);
            if (speed > fastest || best < 0 && needed) {
                fastest = Math.max(fastest, speed);
                best = index;
            }
        }
        if (best < 0) {
            // rien de mieux que la main : la main nue (une epee s'userait deux fois plus a casser)
            for (int index = 0; index < HOTBAR; index++) {
                if (inventory.getItem(index).isEmpty()) {
                    select(bot, index);
                    break;
                }
            }
            return !needed;
        }
        select(bot, toHotbar(bot, best, 1));
        return true;
    }

    /** Un outil enchante a qui il reste moins de huit coups : on le garde pour le reparer. */
    static boolean worn(ItemStack stack) {
        return stack.isDamageableItem() && stack.isEnchanted() && stack.getMaxDamage() - stack.getDamageValue() <= 8;
    }

    /** Combien il en a dans son sac. */
    static int count(BotPlayer bot, Item item) {
        int count = 0;
        for (int index = 0; index < BAG; index++) {
            ItemStack stack = bot.getInventory().getItem(index);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** Retire jusqu'a {@code count} objets du sac ; rend combien il en a retire. */
    static int remove(BotPlayer bot, Item item, int count) {
        int removed = 0;
        for (int index = BAG - 1; index >= 0 && removed < count; index--) {
            ItemStack stack = bot.getInventory().getItem(index);
            if (stack.is(item)) {
                int part = Math.min(count - removed, stack.getCount());
                stack.shrink(part);
                removed += part;
            }
        }
        bot.getInventory().setChanged();
        return removed;
    }

    /** Prend un objet du sac (une graine pour replanter) ; faux s'il n'en a pas. */
    static boolean take(BotPlayer bot, Item item) {
        int index = find(bot, stack -> stack.is(item));
        if (index < 0) {
            return false;
        }
        bot.getInventory().getItem(index).shrink(1);
        bot.getInventory().setChanged();
        return true;
    }

    // -- Ce qui part au coffre ---------------------------------------------------------------------

    /**
     * Ce qu'il garde sur lui : ses outils, armes et armures (tout ce qui s'use), sa nourriture, les
     * croquettes de la boite a golem, ses torches, et la premiere pile de chaque graine et de chaque
     * pousse d'arbre (pour replanter). {@code seeds} note celles deja gardees.
     */
    static boolean keep(ItemStack stack, Set<Item> seeds) {
        if (stack.isDamageableItem() || goodFood(stack) || stack.is(PalaGolem.CROQUETTE.get())
                || stack.is(Items.TORCH)) {
            return true;
        }
        return (plantable(stack) || stack.is(ItemTags.SAPLINGS)) && seeds.add(stack.getItem());
    }

    /** Ce qu'il garde sur lui, et le bloc qu'il pose a son chantier (il ne le range pas au coffre). */
    static boolean keep(BotPlayer bot, ItemStack stack, Set<Item> seeds) {
        if (keep(stack, seeds)) {
            return true;
        }
        Item material = bot.brain().siteMaterial();
        return material != Items.AIR && stack.is(material);
    }

    /** Le nombre de cases occupees du sac. */
    static int used(BotPlayer bot) {
        int count = 0;
        for (int index = 0; index < BAG; index++) {
            if (!bot.getInventory().getItem(index).isEmpty()) {
                count++;
            }
        }
        return count;
    }

    /** A-t-il de quoi remplir un coffre (du butin, une recolte) ? */
    static boolean hasLoot(BotPlayer bot) {
        Set<Item> seeds = new HashSet<>();
        for (int index = 0; index < BAG; index++) {
            ItemStack stack = bot.getInventory().getItem(index);
            if (!stack.isEmpty() && !keep(bot, stack, seeds)) {
                return true;
            }
        }
        return false;
    }
}
