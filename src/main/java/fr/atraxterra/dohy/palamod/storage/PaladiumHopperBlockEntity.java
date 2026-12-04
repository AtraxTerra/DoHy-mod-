package fr.atraxterra.dohy.palamod.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.HashSet;
import java.util.Set;

/**
 * Le transfert de l'entonnoir en paladium.
 *
 * <p>Releve dans {@code TileEntityPaladiumHopper} :
 * <ul>
 *   <li>toutes les 8 ticks ({@code PMiner.HOPPER_RATE}), s'il n'est pas coupe ;</li>
 *   <li>source : l'inventaire <b>directement au-dessus</b> ; sans inventaire,
 *       les objets au sol juste au-dessus (<b>ecart</b>, voir {@link #collect}) ;</li>
 *   <li>destination : l'inventaire que vise l'entonnoir. Si c'est un autre
 *       entonnoir en paladium, on suit la chaine jusqu'au bout : les objets
 *       vont directement au dernier inventaire, les entonnoirs du milieu ne font
 *       rien eux-memes ;</li>
 *   <li>quantite : <b>toute la pile</b> d'un coup, repartie sur plusieurs cases
 *       de destination au besoin.</li>
 * </ul>
 *
 * <p><b>Ecart</b> : l'original se bloquait sur la premiere pile qui ne rentrait
 * pas. Ici on essaie les piles suivantes de la source. Les faces et les
 * restrictions d'insertion de la destination sont celles du jeu
 * ({@code HopperBlockEntity.addItem}).
 *
 * <p><b>Ecart</b> : les blocs des mods. Un inventaire du jeu ({@link Container})
 * passe toujours en premier, comme avant ; a defaut, l'entonnoir passe par la
 * capacite d'objets de NeoForge, la seule que montrent les blocs d'AE2 (coffre
 * en pierre celeste, interface, inscripteur, chargeur...), les tiroirs ou les
 * machines de Create et de NTM NEXT. Il les remplit et il les vide, par la
 * face qu'il touche : sans ca, il ne voyait rien d'eux.
 */
public class PaladiumHopperBlockEntity extends BlockEntity {

    /** {@code PMiner.HOPPER_RATE}. */
    private static final int PERIOD = 8;

    /** Garde-fou : une chaine d'entonnoirs plus longue ne se suit pas. */
    private static final int MAX_CHAIN = 64;

    private int ticks;

    public PaladiumHopperBlockEntity(BlockPos pos, BlockState state) {
        super(PalaStorage.PALADIUM_HOPPER.get(), pos, state);
    }

    void serverTick(BlockState state) {
        if (level == null || ++ticks % PERIOD != 0 || !state.getValue(PaladiumHopperBlock.ENABLED)) {
            return;
        }
        Target target = target(state);
        if (target == null) {
            return;
        }
        Container source = HopperBlockEntity.getContainerAt(level, worldPosition.above());
        if (source == null) {
            ResourceHandler<ItemResource> handler = capability(worldPosition.above(), Direction.DOWN);
            if (handler != null) {
                pull(handler, target);
            } else {
                collect(target);
            }
            return;
        }

        Container destination = target.container() != null ? target.container() : new SimpleContainer(1);
        for (int slot : extractable(source, destination)) {
            ItemStack stack = source.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            int moved = target.offer(source, stack);
            if (moved > 0) {
                source.removeItem(slot, moved);
                source.setChanged();
                return;
            }
        }
    }

    /**
     * Ou vont les objets, et par quelle face : un inventaire du jeu ({@code container}), ou a
     * defaut la capacite d'objets d'un bloc de mod ({@code handler}). L'un des deux est nul.
     */
    private record Target(Container container, ResourceHandler<ItemResource> handler, Direction face) {

        /** Fait entrer ce qu'il peut de la pile, sans la toucher ; rend combien en sont entres. */
        int offer(Container source, ItemStack stack) {
            if (container != null) {
                ItemStack remainder = HopperBlockEntity.addItem(source, container, stack.copy(), face);
                int moved = stack.getCount() - remainder.getCount();
                if (moved > 0) {
                    container.setChanged();
                }
                return moved;
            }
            try (Transaction transaction = Transaction.openRoot()) {
                int moved = handler.insert(ItemResource.of(stack), stack.getCount(), transaction);
                if (moved > 0) {
                    transaction.commit();
                }
                return moved;
            }
        }
    }

    /** La capacite d'objets d'un bloc qui n'est pas un inventaire du jeu, par cette face. */
    private ResourceHandler<ItemResource> capability(BlockPos pos, Direction face) {
        try {
            return level.getCapability(Capabilities.Item.BLOCK, pos, face);
        } catch (RuntimeException error) {
            return null;
        }
    }

    /**
     * Une pile prise a un bloc de mod pose au-dessus, par sa face du bas : ce que sa capacite
     * laisse sortir, et seulement ce que la destination prend.
     */
    private void pull(ResourceHandler<ItemResource> source, Target target) {
        for (int index = 0; index < source.size(); index++) {
            ItemResource resource = source.getResource(index);
            int amount = source.getAmountAsInt(index);
            if (resource.isEmpty() || amount <= 0) {
                continue;
            }
            int available;
            try (Transaction probe = Transaction.openRoot()) {
                // une mesure : sans commit, rien ne sort
                available = source.extract(index, resource, Math.min(amount, resource.toStack(1).getMaxStackSize()),
                        probe);
            }
            if (available <= 0) {
                continue;
            }
            int moved = target.offer(null, resource.toStack(available));
            if (moved <= 0) {
                continue;
            }
            try (Transaction transaction = Transaction.openRoot()) {
                source.extract(index, resource, moved, transaction);
                transaction.commit();
            }
            return;
        }
    }

    /** L'inventaire au bout de la chaine, et la face par laquelle on y entre. */
    private Target target(BlockState state) {
        Set<BlockPos> visited = new HashSet<>();
        BlockPos pos = worldPosition;
        Direction facing = state.getValue(PaladiumHopperBlock.FACING);
        for (int step = 0; step < MAX_CHAIN; step++) {
            visited.add(pos);
            BlockPos next = pos.relative(facing);
            if (visited.contains(next)) {
                return null;
            }
            BlockState nextState = level.getBlockState(next);
            if (nextState.getBlock() instanceof PaladiumHopperBlock) {
                pos = next;
                facing = nextState.getValue(PaladiumHopperBlock.FACING);
                continue;
            }
            Container container = HopperBlockEntity.getContainerAt(level, next);
            if (container != null) {
                return new Target(container, null, facing.getOpposite());
            }
            ResourceHandler<ItemResource> handler = capability(next, facing.getOpposite());
            return handler == null ? null : new Target(null, handler, facing.getOpposite());
        }
        return null;
    }

    /**
     * Les objets au sol juste au-dessus, quand il n'y a pas d'inventaire.
     *
     * <p><b>Ecart</b> : l'entonnoir de PalaMod n'aspirait rien au sol ; pose
     * sous un tas d'objets ou une ferme, il paraissait en panne. Il les prend
     * ici dans la meme zone que l'entonnoir vanilla, une pile entiere par
     * passage.
     */
    private void collect(Target target) {
        AABB above = new AABB(worldPosition.getX(), worldPosition.getY() + 0.6875, worldPosition.getZ(),
                worldPosition.getX() + 1, worldPosition.getY() + 2, worldPosition.getZ() + 1);
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, above, ItemEntity::isAlive)) {
            ItemStack stack = entity.getItem();
            int moved = target.offer(null, stack);
            if (moved > 0) {
                if (moved >= stack.getCount()) {
                    entity.discard();
                } else {
                    entity.setItem(stack.copyWithCount(stack.getCount() - moved));
                }
                return;
            }
        }
    }

    /**
     * Les cases que la source laisse prendre par sa face du bas — et que la
     * source accepte de lacher ({@code canTakeItem}) : un cobblebreaker ne
     * donne que ses particules. Vers un bloc de mod, la destination demandee a
     * {@code canTakeItem} est un inventaire vide d'une case.
     */
    private static int[] extractable(Container source, Container destination) {
        java.util.stream.IntStream slots = source instanceof WorldlyContainer worldly
                ? java.util.Arrays.stream(worldly.getSlotsForFace(Direction.DOWN))
                .filter(slot -> worldly.canTakeItemThroughFace(slot, source.getItem(slot), Direction.DOWN))
                : java.util.stream.IntStream.range(0, source.getContainerSize());
        return slots.filter(slot -> source.canTakeItem(destination, slot, source.getItem(slot))).toArray();
    }
}
