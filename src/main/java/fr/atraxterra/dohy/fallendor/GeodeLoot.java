package fr.atraxterra.dohy.fallendor;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Le butin d'une geode pre-ouverte ({@code MinerGeodeManager.open} de la V13) : un clic droit l'ouvre,
 * et son contenu saute devant le joueur dans un bruit de verre.
 *
 * <p>Ce qu'elle contient depend de la strate d'ou elle vient et de sa rarete. Chaque strate a cinq
 * paliers, du plus courant au plus precieux ; la rarete donne le nombre de tirages, le poids de chaque
 * palier et la chance d'un endium tellurique en plus. Les tables des serveurs de Paladium sont dans
 * leur configuration, pas dans le jar : celles-ci sont les notres (docs/CONTENU_DOHY.md). Le bonus de
 * butin d'une geode passee au concasseur muni du module de butin multiplie chaque quantite, l'arrondi
 * tire au sort comme dans la V13 (2 avec +10 % : 2, et 3 une fois sur cinq).
 */
public final class GeodeLoot {

    /** Une ligne de butin : l'objet, de {@code min} a {@code max}. */
    public record Entry(String item, int min, int max) {

        /** L'objet, s'il existe. */
        public Optional<Item> resolve() {
            return BuiltInRegistries.ITEM.getOptional(Identifier.parse(item));
        }
    }

    /** Les cinq paliers de chaque strate, de la Plaine (0) a la Volcanique (4). */
    private static final Entry[][] POOLS = {
        {new Entry("minecraft:iron_ingot", 2, 4), new Entry("palamod:amethyst_ingot", 1, 3),
            new Entry("palamod:titane_ingot", 1, 2), new Entry("minecraft:gold_ingot", 1, 2),
            new Entry("minecraft:diamond", 1, 1)},
        {new Entry("minecraft:iron_ingot", 3, 6), new Entry("palamod:amethyst_ingot", 2, 4),
            new Entry("palamod:titane_ingot", 1, 3), new Entry("minecraft:gold_ingot", 2, 4),
            new Entry("minecraft:diamond", 1, 1)},
        {new Entry("palamod:amethyst_ingot", 3, 6), new Entry("palamod:titane_ingot", 2, 4),
            new Entry("palamod:paladium_ingot", 1, 3), new Entry("palamod:green_paladium_ingot", 1, 1),
            new Entry("minecraft:diamond", 1, 1)},
        {new Entry("palamod:titane_ingot", 3, 5), new Entry("palamod:paladium_ingot", 2, 4),
            new Entry("palamod:findium", 1, 1), new Entry("palamod:green_paladium_ingot", 1, 2),
            new Entry("minecraft:diamond", 1, 2)},
        {new Entry("palamod:paladium_ingot", 2, 4), new Entry("palamod:findium", 1, 2),
            new Entry("palamod:green_paladium_ingot", 1, 2), new Entry("palamod:trixium", 1, 1),
            new Entry("minecraft:diamond", 1, 2)},
    };

    /** L'endium tellurique, en plus des tirages, avec la chance de la rarete. */
    public static final Entry TELLURIC = new Entry("dohy:telluric_endium", 1, 1);

    private GeodeLoot() {
    }

    /** Les cinq paliers de la strate {@code k} (la Pierre pour une geode sans strate). */
    public static List<Entry> pool(int k) {
        return List.of(POOLS[k >= 0 && k < POOLS.length ? k : 1]);
    }

    /** Les tirages d'une geode de cette rarete. */
    public static int rolls(GeodeRarity rarity) {
        return switch (rarity) {
            case COMMON -> 2;
            case RARE, EPIC -> 3;
            case LEGENDARY -> 4;
        };
    }

    /** Le poids (sur 100) du palier {@code tier} pour cette rarete. */
    public static int weight(GeodeRarity rarity, int tier) {
        int[] weights = switch (rarity) {
            case COMMON -> new int[] {45, 30, 15, 10, 0};
            case RARE -> new int[] {25, 30, 25, 15, 5};
            case EPIC -> new int[] {10, 20, 30, 28, 12};
            case LEGENDARY -> new int[] {5, 10, 25, 35, 25};
        };
        return tier >= 0 && tier < weights.length ? weights[tier] : 0;
    }

    /** La chance (sur 100) d'un endium tellurique en plus. */
    public static int telluric(GeodeRarity rarity) {
        return switch (rarity) {
            case COMMON -> 0;
            case RARE -> 1;
            case EPIC -> 4;
            case LEGENDARY -> 12;
        };
    }

    /** Le contenu d'une geode de cette rarete venue de la strate {@code k}, sans bonus. */
    public static List<ItemStack> roll(GeodeRarity rarity, int k, RandomSource random) {
        return roll(rarity, k, 0.0f, random);
    }

    /** Le contenu d'une geode de cette rarete venue de la strate {@code k}, avec son bonus de butin. */
    public static List<ItemStack> roll(GeodeRarity rarity, int k, float bonus, RandomSource random) {
        List<Entry> pool = pool(k);
        List<ItemStack> out = new ArrayList<>();
        for (int roll = 0; roll < rolls(rarity); roll++) {
            int pick = random.nextInt(100);
            for (int tier = 0; tier < pool.size(); tier++) {
                pick -= weight(rarity, tier);
                if (pick < 0) {
                    add(out, pool.get(tier), bonus, random);
                    break;
                }
            }
        }
        if (random.nextInt(100) < telluric(rarity)) {
            add(out, TELLURIC, bonus, random);
        }
        return out;
    }

    private static void add(List<ItemStack> out, Entry entry, float bonus, RandomSource random) {
        int count = scaled(entry.min() + random.nextInt(entry.max() - entry.min() + 1), bonus, random);
        if (count <= 0) {
            return;
        }
        entry.resolve().ifPresent(item -> {
            for (ItemStack stack : out) {
                if (stack.is(item) && stack.getCount() + count <= stack.getMaxStackSize()) {
                    stack.grow(count);
                    return;
                }
            }
            out.add(new ItemStack(item, count));
        });
    }

    /** Une quantite avec le bonus de butin : la partie entiere, et une de plus selon le reste. */
    static int scaled(int count, float bonus, RandomSource random) {
        if (bonus <= 0.0f) {
            return count;
        }
        double value = count * (1.0d + bonus);
        int whole = (int) Math.floor(value);
        return random.nextDouble() < value - whole ? whole + 1 : whole;
    }

    /**
     * Ouvre une geode pre-ouverte tenue en main : son butin saute devant le joueur (lui seul peut le
     * ramasser), un bruit de verre, et la geode est consommee, sauf en creatif.
     */
    public static void open(ServerPlayer player, ItemStack stack) {
        if (!(stack.getItem() instanceof GeodeItem geode) || !geode.opened()
                || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        RandomSource random = player.getRandom();
        for (ItemStack drop : roll(geode.rarity(), GeodeItem.stratum(stack), GeodeItem.bonus(stack), random)) {
            launch(level, player, drop, random);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GLASS_BREAK,
                SoundSource.PLAYERS, 1.0f, 0.7f + random.nextFloat() * 0.3f);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
    }

    /** Un objet du butin : il saute un peu devant le joueur et retombe a sa portee. */
    private static void launch(ServerLevel level, ServerPlayer player, ItemStack drop, RandomSource random) {
        Vec3 look = player.getLookAngle();
        ItemEntity entity = new ItemEntity(level, player.getX() + look.x * 0.5d, player.getEyeY() - 0.5d,
                player.getZ() + look.z * 0.5d, drop);
        entity.setDeltaMovement(look.x * 0.05d + (random.nextDouble() - 0.5d) * 0.08d,
                0.12d + random.nextDouble() * 0.06d, look.z * 0.05d + (random.nextDouble() - 0.5d) * 0.08d);
        entity.setPickUpDelay(10);
        entity.setTarget(player.getUUID());
        level.addFreshEntity(entity);
    }
}
