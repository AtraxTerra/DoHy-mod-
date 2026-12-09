package fr.atraxterra.dohy.nuclear.shelter;

import fr.atraxterra.dohy.DoHy;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Les sources du rayonnement direct : les blocs radioactifs compacts du tag {@code dohy:sources_directes}
 * (metaux et combustibles nucleaires, corium solide, dechets vitrifies, trinitite, minerai de
 * schrabidium), et leur force.
 *
 * <p>La force d'une source est la dose qu'elle donne a bout portant, a un bloc de son centre : la plus
 * grande de deux valeurs. La dose que NTM donne quand on tient le bloc dans son inventaire (son danger
 * d'objet : 3,5 RAD/s pour un bloc d'uranium, 750 pour un bloc de polonium) ; et la radiation que sa
 * regle {@code rad_source} entretiendrait seule dans une section d'air, emission / (decroissance +
 * emission / saturation), qu'elle vienne de NTM ou d'un addon. Pour les blocs de stockage de NTM, la
 * regle donne un peu moins que le danger d'objet (0,95 fois). Le baril de dechets vitrifies n'a que sa
 * regle (46 RAD/s). Le corium solide, que NTM laisse inerte, en a une dans NTM: Cursed, bien plus forte
 * que son danger d'objet (425 RAD/s contre 150) : c'est elle qui compte quand Cursed est installe.
 *
 * <p>Ces blocs sont declares etanches ({@code data/dohy/hbm/rad_resistance/sources_directes.json}) : NTM
 * n'emet rien depuis un bloc etanche, il ne remplit donc plus l'air autour d'eux, et c'est DoHy qui
 * rayonne a leur place, en ligne droite ({@link DirectRadiation}). Sans compter deux fois.
 *
 * <p>Les conteneurs du tag {@code dohy:sources_conteneurs} (le ratelier de piscine de NTM) rayonnent
 * ce qu'ils contiennent : leur force est la somme de ce que donne chaque objet tenu en main, relue a
 * chaque passage ({@link #contents}). NTM ne les fait pas rayonner : rien n'est compte deux fois. Un
 * conteneur qui sait mieux ({@link DirectSource}, le reacteur EPR) donne lui-meme sa force.
 */
final class DirectSources {

    static final TagKey<Block> TAG = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "sources_directes"));

    /** Les conteneurs qui rayonnent leur contenu. */
    static final TagKey<Block> CONTAINERS = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "sources_conteneurs"));

    /** La force d'un conteneur dans la table : elle se lit dans son contenu ({@link #contents}). */
    static final double CONTAINER = -1.0d;

    /** Les regles {@code rad_source} de NTM et de ses addons (leurs sources radioactives). */
    static final ResourceKey<Registry<Object>> RULES = ResourceKey.createRegistryKey(
            Identifier.fromNamespaceAndPath("hbm", "rad_source"));

    private static volatile Map<BlockState, Double> table;

    private DirectSources() {
    }

    /** Les tags ont change (rechargement des datapacks) : la table sera refaite. */
    static synchronized void clear() {
        table = null;
    }

    /**
     * La force de cet etat de bloc, en RAD/s a un bloc ; 0 si ce n'est pas une source directe,
     * {@link #CONTAINER} si elle se lit dans son contenu.
     */
    static double strength(BlockState state) {
        Map<BlockState, Double> known = table;
        if (known == null) {
            return 0.0d;
        }
        Double value = known.get(state);
        return value == null ? 0.0d : value;
    }

    /** Cet etat de bloc rayonne en direct. */
    static boolean isSource(BlockState state) {
        Map<BlockState, Double> known = table;
        return known != null && known.containsKey(state);
    }

    /** Le bloc est dans le tag des sources directes (qu'il ait une force ou non). */
    static boolean listed(Block block) {
        return block.builtInRegistryHolder().is(TAG);
    }

    /** Le bloc est un conteneur qui rayonne son contenu. */
    static boolean container(Block block) {
        return block.builtInRegistryHolder().is(CONTAINERS);
    }

    /**
     * La force d'un conteneur pose, en RAD/s a un bloc : la somme de ce que donnerait chacun de ses
     * objets tenu en main, tant il y en a (0 s'il n'a pas d'inventaire).
     */
    static double contents(ServerLevel level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity instanceof DirectSource source) {
            double rads = source.directRads();
            return Double.isFinite(rads) ? Math.max(0.0d, rads) : 0.0d;
        }
        if (!(entity instanceof Container inventory)) {
            return 0.0d;
        }
        double total = 0.0d;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) {
                total += NtmRadiation.itemRads(stack) * stack.getCount();
            }
        }
        return total;
    }

    /** La table des forces, faite au premier appel apres le demarrage ou un rechargement. */
    static synchronized Map<BlockState, Double> build(MinecraftServer server) {
        Map<BlockState, Double> known = table;
        if (known != null) {
            return known;
        }
        Map<BlockState, Double> built = new IdentityHashMap<>();
        if (NtmRadiation.ready()) {
            List<Object> rules = rules(server);
            double decay = NtmRadiation.decayPerStep(server.overworld());
            for (Block block : BuiltInRegistries.BLOCK) {
                if (container(block) && !listed(block)) {
                    for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                        built.put(state, CONTAINER);
                    }
                    continue;
                }
                if (!listed(block)) {
                    continue;
                }
                double raw = NtmRadiation.rawRads(block);
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    double strength = Math.max(raw, equilibrium(rules, block, state, decay));
                    if (strength > 0.0d && Double.isFinite(strength)) {
                        built.put(state, strength);
                    }
                }
            }
        }
        table = built;
        return built;
    }

    /** Les regles {@code rad_source} de NTM, telles que les datapacks les ont chargees. */
    static List<Object> rules(MinecraftServer server) {
        List<Object> out = new ArrayList<>();
        try {
            server.registryAccess().lookup(RULES).ifPresent(registry -> registry.forEach(out::add));
        } catch (RuntimeException | LinkageError error) {
            DoHy.LOGGER.warn("Rayonnement direct : sources radioactives de NTM illisibles ({})", error.toString());
        }
        return out;
    }

    /**
     * La radiation qu'une regle {@code rad_source} entretiendrait seule dans une section d'air (4 096
     * cases) : a chaque pas, l'emission s'ajoute, la saturation la freine et la demi-vie la ronge. Si
     * plusieurs regles visent le bloc (NTM et un addon), la plus forte. 0 sans regle, ou pour un
     * absorbeur (emission negative).
     */
    @SuppressWarnings("unchecked")
    private static double equilibrium(List<Object> rules, Block block, BlockState state, double decay) {
        Holder<Block> holder = block.builtInRegistryHolder();
        double best = 0.0d;
        for (Object rule : rules) {
            try {
                HolderSet<Block> targets = (HolderSet<Block>) rule.getClass().getMethod("targets").invoke(rule);
                if (!targets.contains(holder)
                        || !(boolean) rule.getClass().getMethod("matches", BlockState.class).invoke(rule, state)) {
                    continue;
                }
                Object rate = rule.getClass().getMethod("rate").invoke(rule);
                double emission = ((Number) rate.getClass().getMethod("emission", Block.class).invoke(rate, block))
                        .doubleValue();
                double saturation = ((Number) rate.getClass().getMethod("saturation", Block.class)
                        .invoke(rate, block)).doubleValue();
                if (emission > 0.0d) {
                    best = Math.max(best, saturation > 0.0d ? emission / (decay + emission / saturation)
                            : emission / decay);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                DoHy.LOGGER.warn("Rayonnement direct : regle de NTM illisible pour {} ({})", block, error.toString());
            }
        }
        return best;
    }
}
