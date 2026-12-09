package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.util.ExplosionBlocks;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Les regles des Grottes de Fallendor : seules les ressources se cassent, le mur de fin ne cede qu'a
 * la bonne pioche des dieux, rien ne se pose, rien n'explose. Voir {@link Fallendor}.
 */
@EventBusSubscriber
public final class FallendorEvents {

    private FallendorEvents() {
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Fallendor.tick(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        Fallendor.stop();
    }

    /** Joueur en mode survie (ou aventure) dans les grottes : les regles s'appliquent. */
    private static boolean bound(Player player) {
        return player != null && player.level().dimension() == Fallendor.DIMENSION && !player.isCreative()
                && !player.isSpectator();
    }

    /** Le niveau de pioche des dieux qu'il faut pour ce mur ; 0 si ce n'est pas un mur. */
    private static int requirement(BlockPos pos) {
        if (pos == null) {
            return 0;
        }
        int wall = CaveShape.of(CaveShape.slotOf(pos.getX())).wallAt(pos);
        return wall < 0 ? 0 : Stratum.of(wall).wall();
    }

    // -- Seules les ressources se cassent ----------------------------------------------------------

    /** La roche ne s'entame meme pas : on voit tout de suite qu'elle est incassable. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (!bound(player)) {
            return;
        }
        BlockState state = event.getState();
        if (Resource.of(state) != null) {
            return;
        }
        if (state.is(DoHyFallendor.WALL.get())) {
            int needed = requirement(event.getPosition().orElse(null));
            if (needed > 0 && Fallendor.godLevel(player.getMainHandItem()) >= needed) {
                return;
            }
            if (player instanceof ServerPlayer server) {
                Fallendor.bar(server, "Ce mur ne cede qu'a la pioche des dieux niv. " + needed + ".",
                        ChatFormatting.RED);
            }
        }
        event.setNewSpeed(0.0f);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBreak(BreakBlockEvent event) {
        Player player = event.getPlayer();
        if (!bound(player) || !(player instanceof ServerPlayer server)
                || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockState state = event.getState();
        if (Resource.of(state) != null) {
            return;
        }
        if (state.is(DoHyFallendor.WALL.get())) {
            BlockPos pos = event.getPos();
            int wall = CaveShape.of(CaveShape.slotOf(pos.getX())).wallAt(pos);
            CaveShape own = Fallendor.shape(server);
            if (wall >= 0 && own != null && own.inSlot(pos.getX())
                    && Fallendor.godLevel(server.getMainHandItem()) >= Stratum.of(wall).wall()) {
                // il ne tombe pas d'un coup : il gronde, puis cede (PassageCollapse) ; d'ici la, il tient
                PassageCollapse.strike(level, server, wall, pos);
                event.setCanceled(true);
                return;
            }
        }
        event.setCanceled(true);
    }

    /** Une ressource cassee : elle repoussera ailleurs. */
    @SubscribeEvent
    public static void onDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof ServerPlayer player)
                || event.getLevel().dimension() != Fallendor.DIMENSION) {
            return;
        }
        Resource resource = Resource.of(event.getState());
        if (resource != null) {
            Fallendor.broken(event.getLevel(), player, event.getPos(), resource);
        }
    }

    /**
     * Une geode de grotte cassee : ses geodes portent la strate d'ou elles viennent (leur butin en
     * depend). En dernier, pour marquer aussi les copies des bonus de metier.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onGeodeDrops(BlockDropsEvent event) {
        if (event.getLevel().dimension() != Fallendor.DIMENSION
                || !event.getState().is(DoHyFallendor.GEODE_BLOCK.get())) {
            return;
        }
        BlockPos pos = event.getPos();
        int stratum = CaveShape.of(CaveShape.slotOf(pos.getX())).stratumAt(pos.getX(), pos.getZ());
        for (net.minecraft.world.entity.item.ItemEntity drop : event.getDrops()) {
            if (drop.getItem().getItem() instanceof GeodeItem) {
                ItemStack stamped = GeodeItem.stamp(drop.getItem().copy(), stratum);
                drop.setItem(stamped);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player player && bound(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onToolUse(BlockEvent.BlockToolModificationEvent event) {
        if (bound(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    /** Seaux, briquet, boule de feu, poudre d'os : ce qui changerait la grotte. */
    private static boolean changesWorld(ItemStack stack) {
        Item item = stack.getItem();
        return item instanceof BucketItem || item == Items.FLINT_AND_STEEL || item == Items.FIRE_CHARGE
                || item == Items.BONE_MEAL;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (bound(event.getEntity()) && changesWorld(event.getItemStack())) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (bound(event.getEntity()) && event.getItemStack().getItem() instanceof BucketItem) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel().dimension() == Fallendor.DIMENSION) {
            ExplosionBlocks.clear(event);
        }
    }

    @SubscribeEvent
    public static void onGrief(EntityMobGriefingEvent event) {
        Entity entity = event.getEntity();
        if (entity != null && Fallendor.inFallendor(entity)) {
            event.setCanGrief(false);
        }
    }

    /** Pas de point de reapparition dans une grotte. */
    @SubscribeEvent
    public static void onSetSpawn(PlayerSetSpawnEvent event) {
        if (!event.isForced() && event.getSpawnLevel() == Fallendor.DIMENSION) {
            event.setCanceled(true);
        }
    }

    // -- L'administration --------------------------------------------------------------------------

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(command());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("fallendor")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("admin")
                        .then(fr.atraxterra.dohy.mine.Landes.admin())
                        .then(Commands.literal("info").then(Commands.argument("joueur", EntityArgument.player())
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "joueur");
                                    FallendorData data = Fallendor.data(target);
                                    context.getSource().sendSuccess(() -> Component.literal(target.getName().getString()
                                            + " : emplacement " + data.slot() + ", strate ouverte "
                                            + Stratum.of(data.unlocked()).title() + ", ressources " + data.present()
                                            + (data.hasSecret() ? ", zone secrete ouverte" : "")), false);
                                    return 1;
                                })))
                        .then(Commands.literal("debloquer").then(Commands.argument("joueur", EntityArgument.player())
                                .then(Commands.argument("strate", IntegerArgumentType.integer(1, Stratum.COUNT))
                                        .executes(context -> {
                                            ServerPlayer target = EntityArgument.getPlayer(context, "joueur");
                                            int stratum = IntegerArgumentType.getInteger(context, "strate") - 1;
                                            FallendorData data = Fallendor.data(target);
                                            data.unlocked = Math.max(data.unlocked, stratum);
                                            context.getSource().sendSuccess(() -> Component.literal(
                                                    "Strate " + Stratum.of(stratum).title() + " ouverte pour "
                                                            + target.getName().getString() + "."), true);
                                            return 1;
                                        }))))
                        .then(Commands.literal("refaire").then(Commands.argument("joueur", EntityArgument.player())
                                .executes(context -> {
                                    ServerPlayer target = EntityArgument.getPlayer(context, "joueur");
                                    if (Fallendor.inFallendor(target)) {
                                        Fallendor.leave(target);
                                    }
                                    Fallendor.data(target).built = 0;
                                    context.getSource().sendSuccess(() -> Component.literal("La grotte de "
                                            + target.getName().getString() + " sera recreusee a sa prochaine visite."),
                                            true);
                                    return 1;
                                }))));
    }
}
