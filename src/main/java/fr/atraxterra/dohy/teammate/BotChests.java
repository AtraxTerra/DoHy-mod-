package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.ClaimProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Les coffres autour du coequipier : les trouver (ceux que son proprietaire pourrait ouvrir), voir
 * ce qu'il y a dedans, y prendre, et les ouvrir comme un joueur (le couvercle se leve, le son).
 */
final class BotChests {

    private BotChests() {
    }

    /**
     * Les coffres et barils autour d'un point, du plus proche au plus loin, un coffre double une
     * seule fois. Seulement ceux des chunks deja charges, et ceux qu'il a le droit d'ouvrir.
     */
    static List<BlockPos> around(BotPlayer bot, ServerLevel level, BlockPos center, int radius, int height) {
        List<BlockPos> found = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int chunkX = (center.getX() - radius) >> 4; chunkX <= (center.getX() + radius) >> 4; chunkX++) {
            for (int chunkZ = (center.getZ() - radius) >> 4; chunkZ <= (center.getZ() + radius) >> 4; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (BlockPos pos : List.copyOf(chunk.getBlockEntitiesPos())) {
                    if (Math.abs(pos.getX() - center.getX()) > radius || Math.abs(pos.getZ() - center.getZ()) > radius
                            || Math.abs(pos.getY() - center.getY()) > height || !BotWork.storage(level, pos)) {
                        continue;
                    }
                    BlockPos main = main(level, pos);
                    // un coffre de l'Ender (range dans les coffres) n'a pas d'inventaire a partager
                    if (seen.add(main.asLong()) && usable(bot, level, main) && handler(level, main) != null) {
                        found.add(main.immutable());
                    }
                }
            }
        }
        found.sort(Comparator.comparingDouble(pos -> pos.distSqr(center)));
        return found;
    }

    /** Les deux moities d'un coffre double sont un seul coffre : on garde la plus « petite ». */
    static BlockPos main(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)
                && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
            if (level.getBlockState(other).getBlock() == state.getBlock() && other.asLong() < pos.asLong()) {
                return other;
            }
        }
        return pos;
    }

    /** Ce que son proprietaire ouvrirait : pas dans le claim d'un autre, pas un coffre verrouille. */
    static boolean usable(BotPlayer bot, ServerLevel level, BlockPos pos) {
        if (!ClaimProtection.allows(bot, level, pos)) {
            return false;
        }
        return !(level.getBlockEntity(pos) instanceof BaseContainerBlockEntity container) || container.canOpen(bot);
    }

    static ResourceHandler<ItemResource> handler(ServerLevel level, BlockPos pos) {
        try {
            return level.getCapability(Capabilities.Item.BLOCK, pos, null);
        } catch (RuntimeException error) {
            return null;
        }
    }

    /** Ce que contient un coffre : chaque sorte d'objet une fois, avec son nombre. */
    static Map<ItemResource, Integer> contents(ServerLevel level, BlockPos pos) {
        Map<ItemResource, Integer> found = new LinkedHashMap<>();
        ResourceHandler<ItemResource> handler = handler(level, pos);
        if (handler == null) {
            return found;
        }
        for (int index = 0; index < handler.size(); index++) {
            ItemResource resource = handler.getResource(index);
            int amount = handler.getAmountAsInt(index);
            if (!resource.isEmpty() && amount > 0) {
                found.merge(resource, amount, Integer::sum);
            }
        }
        return found;
    }

    /**
     * Prend jusqu'a {@code count} objets de cette sorte, dans la limite de la place de son sac ;
     * rend combien il en a pris.
     */
    static int take(BotPlayer bot, ServerLevel level, BlockPos pos, ItemResource resource, int count) {
        ResourceHandler<ItemResource> handler = handler(level, pos);
        if (handler == null || count <= 0 || resource.isEmpty()) {
            return 0;
        }
        int wanted = Math.min(count, BotGear.room(bot, resource.toStack(1)));
        if (wanted <= 0) {
            return 0;
        }
        int got;
        try (Transaction transaction = Transaction.openRoot()) {
            got = handler.extract(resource, wanted, transaction);
            if (got > 0) {
                transaction.commit();
            }
        }
        if (got <= 0) {
            return 0;
        }
        ItemStack stack = resource.toStack(got);
        bot.getInventory().add(stack);
        if (!stack.isEmpty()) {
            // pas la place malgre tout : ce qui reste retourne au coffre
            got -= stack.getCount();
            try (Transaction back = Transaction.openRoot()) {
                int returned = handler.insert(resource, stack.getCount(), back);
                back.commit();
                stack.shrink(returned);
            }
            if (!stack.isEmpty()) {
                bot.drop(stack, false);
            }
        }
        bot.getInventory().setChanged();
        bot.swing(InteractionHand.MAIN_HAND, true);
        return got;
    }

    /**
     * Il ouvre le coffre comme un joueur : le couvercle se leve (le son du coffre) et reste leve
     * tant qu'il s'y sert ; {@code close} le laisse retomber.
     */
    static void open(BotPlayer bot, ServerLevel level, BlockPos pos) {
        bot.use(pos);
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity instanceof Container container && !bot.isSpectator()) {
            container.startOpen(bot);
        }
    }

    static void close(BotPlayer bot) {
        bot.use(null);
    }
}
