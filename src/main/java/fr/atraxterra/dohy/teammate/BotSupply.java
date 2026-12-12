package fr.atraxterra.dohy.teammate;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.item.ItemResource;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Se ravitailler : ce qui lui manque (a manger, une arme, une canne pour pecher a son poste, des
 * graines pour replanter, une hache pour le bois, une pioche et des torches pour la mine), pris
 * dans les coffres pres de son poste, ou pres de lui s'il n'en a pas.
 * Jamais un objet enchante, renomme ou rare : ceux-la, son proprietaire les lui donne.
 */
final class BotSupply extends BotErrand {

    /** Le rayon ou il cherche un coffre, autour de son poste (ou de lui), et la hauteur. */
    static final int RADIUS = 12;
    static final int HEIGHT = 4;

    enum Need {
        FOOD(16), WEAPON(1), ROD(1), SEEDS(16), AXE(1), PICKAXE(1), TORCH(32);

        /** Combien il en prend. */
        final int count;

        Need(int count) {
            this.count = count;
        }
    }

    private record Stop(BlockPos chest, List<Need> needs) {
    }

    private final List<Stop> stops;
    private final Item seed;
    private final List<Component> taken = new ArrayList<>();
    private int index;
    private boolean served;
    private int linger;

    private BotSupply(BotPlayer bot, ServerLevel level, List<Stop> stops, Item seed) {
        super(bot, level, 1200);
        this.stops = stops;
        this.seed = seed;
    }

    // -- Ce qui manque -----------------------------------------------------------------------------

    /** Ce qui lui manque maintenant ({@code seed} : la graine qu'il n'a pas pu replanter). */
    static List<Need> needs(BotPlayer bot, BotRecord record, Item seed) {
        List<Need> needs = new ArrayList<>();
        if (BotGear.food(bot) < 0 && bot.getFoodData().getFoodLevel() < 20) {
            needs.add(Need.FOOD);
        }
        if (!BotGear.armed(bot)) {
            needs.add(Need.WEAPON);
        }
        if (record.order() == BotOrder.POST && record.afk() == AfkAction.FISH
                && BotGear.find(bot, stack -> stack.is(Items.FISHING_ROD)) < 0) {
            needs.add(Need.ROD);
        }
        if (record.order() == BotOrder.HARVEST && seed != null && BotGear.find(bot, stack -> stack.is(seed)) < 0) {
            needs.add(Need.SEEDS);
        }
        if (record.order() == BotOrder.LUMBER && BotGear.find(bot, stack -> stack.is(ItemTags.AXES)) < 0) {
            needs.add(Need.AXE);
        }
        if (record.order() == BotOrder.MINE
                && BotGear.find(bot, stack -> stack.is(ItemTags.PICKAXES) && !BotGear.worn(stack)) < 0) {
            needs.add(Need.PICKAXE);
        }
        if (record.order() == BotOrder.SITE && bot.brain().site().needsTool()
                && BotGear.find(bot, stack -> stack.is(ItemTags.PICKAXES) && !BotGear.worn(stack)) < 0) {
            // son chantier creuse de la pierre : sans pioche, elle ne donne rien
            needs.add(Need.PICKAXE);
        }
        if (record.order() == BotOrder.MINE && BotGear.find(bot, stack -> stack.is(Items.TORCH)) < 0) {
            needs.add(Need.TORCH);
        }
        return needs;
    }

    /** Dans ce coffre, le meilleur objet pour ce besoin (null s'il n'y en a pas). */
    static ItemResource best(Map<ItemResource, Integer> contents, Need need, Item seed) {
        ItemResource best = null;
        double most = 0.0d;
        for (Map.Entry<ItemResource, Integer> entry : contents.entrySet()) {
            ItemStack stack = entry.getKey().toStack(1);
            if (BotGear.precious(stack)) {
                continue;
            }
            double value = switch (need) {
                case FOOD -> BotGear.goodFood(stack) ? BotGear.nutrition(stack) : 0.0d;
                case WEAPON -> BotGear.sword(stack) ? BotGear.damage(stack) : 0.0d;
                case ROD -> stack.is(Items.FISHING_ROD) ? 1.0d + stack.getMaxDamage() - stack.getDamageValue() : 0.0d;
                case SEEDS -> seed != null && stack.is(seed) ? entry.getValue() : 0.0d;
                case AXE -> stack.is(ItemTags.AXES) ? stack.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()) : 0.0d;
                case PICKAXE -> stack.is(ItemTags.PICKAXES) ? stack.getDestroySpeed(Blocks.STONE.defaultBlockState())
                        : 0.0d;
                case TORCH -> stack.is(Items.TORCH) ? entry.getValue() : 0.0d;
            };
            if (value > most) {
                most = value;
                best = entry.getKey();
            }
        }
        return best;
    }

    /**
     * La course : pour chaque besoin, le coffre le plus proche qui a de quoi y repondre. Ce que
     * aucun coffre n'a va dans {@code missing}. Null s'il n'y a nulle part ou aller.
     */
    static BotSupply plan(BotPlayer bot, ServerLevel level, BlockPos home, List<Need> needs, Item seed,
                          List<Need> missing) {
        List<BlockPos> chests = BotChests.around(bot, level, home, RADIUS, HEIGHT);
        Map<Need, BlockPos> where = new EnumMap<>(Need.class);
        for (BlockPos chest : chests) {
            if (where.size() == needs.size()) {
                break;
            }
            Map<ItemResource, Integer> contents = BotChests.contents(level, chest);
            for (Need need : needs) {
                if (!where.containsKey(need) && best(contents, need, seed) != null) {
                    where.put(need, chest);
                }
            }
        }
        for (Need need : needs) {
            if (!where.containsKey(need)) {
                missing.add(need);
            }
        }
        if (where.isEmpty()) {
            return null;
        }
        // une halte par coffre, le plus proche de lui d'abord
        Map<BlockPos, List<Need>> byChest = new LinkedHashMap<>();
        where.forEach((need, chest) -> byChest.computeIfAbsent(chest, key -> new ArrayList<>()).add(need));
        List<Stop> stops = new ArrayList<>();
        byChest.forEach((chest, list) -> stops.add(new Stop(chest, list)));
        stops.sort((a, b) -> Double.compare(bot.distanceToSqr(Vec3.atCenterOf(a.chest())),
                bot.distanceToSqr(Vec3.atCenterOf(b.chest()))));
        return new BotSupply(bot, level, stops, seed);
    }

    // -- La course ---------------------------------------------------------------------------------

    @Override
    Component doing() {
        return Component.literal("Je vais me servir au coffre.");
    }

    @Override
    protected boolean tick(BotBrain brain) {
        if (index >= stops.size()) {
            finish(brain);
            return false;
        }
        Stop stop = stops.get(index);
        if (served) {
            if (--linger > 0) {
                return true;
            }
            BotChests.close(bot);
            served = false;
            index++;
            return true;
        }
        Reach reach = approach(brain, stop.chest());
        if (reach == Reach.WALKING) {
            return true;
        }
        if (reach == Reach.STUCK || !BotWork.storage(level, stop.chest())
                || !BotChests.usable(bot, level, stop.chest())) {
            index++;
            return true;
        }
        BotChests.open(bot, level, stop.chest());
        Map<ItemResource, Integer> contents = BotChests.contents(level, stop.chest());
        for (Need need : stop.needs()) {
            // le coffre a pu changer depuis : on regarde de nouveau ce qu'il y a de mieux
            ItemResource best = best(contents, need, seed);
            int got = best == null ? 0 : BotChests.take(bot, level, stop.chest(), best, need.count);
            if (got > 0) {
                taken.add(label(best, got));
            }
        }
        served = true;
        linger = LINGER;
        return true;
    }

    private void finish(BotBrain brain) {
        BotChests.close(bot);
        BotGear.holdWeapon(bot);
        if (taken.isEmpty()) {
            return;
        }
        MutableComponent text = Component.literal("Je me suis servi au coffre : ");
        for (int at = 0; at < taken.size(); at++) {
            if (at > 0) {
                text.append(", ");
            }
            text.append(taken.get(at));
        }
        brain.say(text.append("."), false);
    }

    /** « Pain x16 » : le nom traduit chez chacun (un serveur dedie ne connait que l'anglais). */
    static MutableComponent label(ItemResource resource, int count) {
        MutableComponent name = resource.toStack(1).getHoverName().copy();
        return count > 1 ? name.append(" x" + count) : name;
    }
}
