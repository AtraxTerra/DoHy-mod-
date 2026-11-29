package fr.atraxterra.dohy.contract;

import fr.atraxterra.dohy.collection.CollectionEvents;
import fr.atraxterra.dohy.util.RealClock;
import fr.atraxterra.dohy.world.PlacedBlocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Le pouls du rythme : compteur de temps de jeu, rotation des contrats,
 * demande du jour, et progression de tous les objectifs.
 */
@EventBusSubscriber
public final class ContractEvents {

    /** Un pas par minute de jeu. */
    private static final int STEP_TICKS = 20 * 60;

    private static int tickCounter;

    /**
     * La distance a pied deja comptee, en centimetres, par joueur : les
     * statistiques du jeu la tiennent, on n'en compte que l'ecart d'une minute
     * a l'autre. Rien de sauve : a un redemarrage, on repart de la valeur du
     * jour sans rien compter deux fois.
     */
    private static final Map<UUID, Long> WALKED = new ConcurrentHashMap<>();

    private ContractEvents() {
    }

    /**
     * Le battement d'une minute : temps de jeu, et marque de presence.
     *
     * <p>{@code playtimeMinutes} n'avance que serveur en marche, et sert encore
     * aux boosters et a l'autosell. {@code lastSeenMinute} note la minute reelle
     * courante : elle est reecrite chaque minute pour qu'une deconnexion
     * brutale ne laisse pas {@link fr.atraxterra.dohy.economy.OfflineCatchUp}
     * rattraper une periode deja comptee en jeu.
     */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (++tickCounter < STEP_TICKS) {
            return;
        }
        tickCounter = 0;

        long now = RealClock.epochMinutes();
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            ContractData data = ContractApi.data(player);
            data.tickPlaytime();
            data.setLastSeenMinute(now);
            ContractApi.rollIfDue(player);
            ContractApi.refreshDemand(player);
            // Sa bascule est a midi : c'est ce battement d'une minute qui l'annonce a un joueur present.
            TrixiumOrder.refresh(player);
            ContractApi.progress(player, ContractType.PLAYTIME, target -> true, 1L);
            countWalk(player);
        }
    }

    /**
     * Les blocs parcourus a pied depuis la derniere minute (marche, course,
     * accroupi) : l'objectif {@code TRAVEL}, qui ne comptait rien jusque-la.
     * Le reste de moins d'un bloc est garde pour la minute suivante.
     */
    private static void countWalk(ServerPlayer player) {
        var stats = player.getStats();
        long walked = (long) stats.getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM))
                + stats.getValue(Stats.CUSTOM.get(Stats.SPRINT_ONE_CM))
                + stats.getValue(Stats.CUSTOM.get(Stats.CROUCH_ONE_CM));
        Long last = WALKED.get(player.getUUID());
        if (last == null || walked < last) {
            WALKED.put(player.getUUID(), walked);
            return;
        }
        long blocks = (walked - last) / 100L;
        if (blocks > 0) {
            WALKED.put(player.getUUID(), last + blocks * 100L);
            ContractApi.progress(player, ContractType.TRAVEL, target -> true, blocks);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        WALKED.remove(event.getEntity().getUUID());
    }

    /** A la connexion : contrats et demande sont proposes sans attendre. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ContractApi.rollIfDue(player);
            ContractApi.refreshDemand(player);
            TrixiumOrder.refresh(player);
        }
    }

    /** Casse de bloc : minage et recolte. */
    @SubscribeEvent
    public static void onBlockDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof ServerPlayer player)) {
            return;
        }

        BlockState state = event.getState();
        boolean exempt = state.is(CollectionEvents.PLACEMENT_EXEMPT);
        if (PlacedBlocks.wasPlayerPlaced(event) && !exempt) {
            return;
        }

        Predicate<String> test = blockTest(state);
        ContractApi.progress(player, ContractType.MINE_BLOCK, test, 1L);
        if (exempt) {
            ContractApi.progress(player, ContractType.HARVEST, test, 1L);
        }
    }

    /** Pose de bloc. */
    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (PlacedBlocks.isPlayerPlaced(event.getLevel(), event.getPos())) {
            return;
        }
        ContractApi.progress(player, ContractType.PLACE_BLOCK, blockTest(event.getState()), 1L);
    }

    /** Mort d'une creature. */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        ServerPlayer player = event.getSource().getEntity() instanceof ServerPlayer direct
                ? direct
                : event.getEntity().getLastHurtByMob() instanceof ServerPlayer indirect ? indirect : null;
        if (player == null) {
            return;
        }
        ContractApi.progress(player, ContractType.KILL_ENTITY, entityTest(event.getEntity()), 1L);
    }

    /**
     * Une prise : un pas par prise. La cible, quand un objectif en a une, est l'un des objets peches
     * (les quetes du jour des metiers : quinze morues, huit saumons) ; les contrats n'en ont pas.
     */
    @SubscribeEvent
    public static void onItemFished(ItemFishedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            List<ItemStack> drops = List.copyOf(event.getDrops());
            ContractApi.progress(player, ContractType.FISH, target -> {
                for (ItemStack drop : drops) {
                    if (fr.atraxterra.dohy.job.quest.JobQuests.itemTest(drop).test(target)) {
                        return true;
                    }
                }
                return false;
            }, 1L);
        }
    }

    /** Une fournee sortie du four ; la cible, quand il y en a une, est l'objet cuit. */
    @SubscribeEvent
    public static void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ContractApi.progress(player, ContractType.SMELT,
                    fr.atraxterra.dohy.job.quest.JobQuests.itemTest(event.getSmelting()),
                    Math.max(1, event.getSmelting().getCount()));
        }
    }

    /**
     * Test de cible pour un bloc : identifiant exact, ou tag si la cible
     * commence par {@code #}.
     */
    private static Predicate<String> blockTest(BlockState state) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return target -> {
            if (!target.startsWith("#")) {
                return target.equals(id.toString());
            }
            TagKey<Block> tag = TagKey.create(BuiltInRegistries.BLOCK.key(),
                    Identifier.bySeparator(target.substring(1), ':'));
            return state.is(tag);
        };
    }

    /**
     * Test de cible pour une entite.
     *
     * <p>{@code #minecraft:hostile} n'est pas un tag vanilla : il est traite a
     * part, via l'interface {@code Enemy} que portent les creatures hostiles.
     * C'est plus robuste qu'un tag qui n'existe pas et qui ne matcherait jamais.
     */
    private static Predicate<String> entityTest(Entity entity) {
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return target -> {
            if ("#minecraft:hostile".equals(target)) {
                return entity instanceof Enemy;
            }
            if (!target.startsWith("#")) {
                return target.equals(id.toString());
            }
            // EntityType n'expose pas is(TagKey) : on teste via le holder du
            // registre, dont la signature est stable.
            TagKey<EntityType<?>> tag = TagKey.create(BuiltInRegistries.ENTITY_TYPE.key(),
                    Identifier.bySeparator(target.substring(1), ':'));
            return BuiltInRegistries.ENTITY_TYPE.get(id)
                    .map(holder -> holder.is(tag))
                    .orElse(false);
        };
    }
}
