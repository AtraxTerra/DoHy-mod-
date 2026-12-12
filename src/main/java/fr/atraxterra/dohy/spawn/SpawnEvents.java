package fr.atraxterra.dohy.spawn;

import fr.atraxterra.dohy.earth.EarthData;
import fr.atraxterra.dohy.palamod.dungeon.ReturnPoint;
import fr.atraxterra.dohy.earth.EarthJump;
import fr.atraxterra.dohy.util.ExplosionBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.stats.Stats;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Les regles du spawn : on n'y casse rien, on n'y pose rien, on n'y prend
 * aucun degat, et qui tombe dans le vide revient au point d'arrivee. Le decor
 * ne se prend ni ne se change : les coffres, tonneaux, pupitres, pots et
 * panneaux du village ne s'ouvrent pas, les seaux, le feu, la poudre d'os, les
 * houes et les haches n'y agissent pas, les tableaux, cadres et socles d'armure
 * ne se frappent ni ne se vident, les champs ne se pietinent pas. Les portes,
 * trappes, portillons, boutons, leviers, cloches et les etablis s'utilisent. Le
 * mode creatif echappe a tout cela, pour qui veut retoucher le lieu.
 */
@EventBusSubscriber
public final class SpawnEvents {

    /** En dessous d'une minute de jeu, un joueur est un nouveau venu. */
    private static final int NEWCOMER_TICKS = 1200;

    private SpawnEvents() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("spawn").executes(context -> {
            SpawnApi.toggle(context.getSource().getPlayerOrException());
            return 1;
        }));
        // le selecteur de serveurs, comme la boussole du hub de Paladium
        event.getDispatcher().register(Commands.literal("serveurs").executes(context -> {
            ServerSelector.INSTANCE.open(context.getSource().getPlayerOrException());
            return 1;
        }));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        SpawnApi.tick(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SpawnApi.stop();
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBreak(BreakBlockEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && SpawnApi.inSpawn(player) && !player.isCreative()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && SpawnApi.inSpawn(player) && !player.isCreative()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel().dimension() == DoHySpawn.DIMENSION) {
            ExplosionBlocks.clear(event);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && SpawnApi.inSpawn(player)
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }

    /**
     * Le vide : qui tombe sous le spawn est remis sur la plateforme d'arrivee —
     * sauf par le puits de la carte du monde, qui parachute au hasard sur la
     * Terre. Et qui marche sur la carte lit le pays qu'il a sous les pieds.
     */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !SpawnApi.inSpawn(player)
                || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        SpawnBuilder.MapSite site = SpawnApi.mapSite(level.getServer());
        if (site != null && player.getY() < site.floor() - 3 && site.inPit(player.getX(), player.getZ())) {
            if (EarthJump.jump(player)) {
                player.setData(DoHySpawn.RETURN.get(), ReturnPoint.NONE);
                return;
            }
            SpawnApi.toPad(player, level);
            player.sendSystemMessage(Component.literal("Le saut n'a trouve aucune terre ou te poser. Reessaie.")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        if (player.getY() < SpawnBuilder.VOID_Y) {
            SpawnApi.toPad(player, level);
            return;
        }
        if (site != null && player.tickCount % 10 == 0 && player.onGround()
                && Math.abs(player.getY() - (site.floor() + 1)) < 0.6d) {
            EarthData.Country country = SpawnApi.countryOnMap(level.getServer(), player.getX(), player.getZ());
            if (country != null) {
                player.sendSystemMessage(Component.literal(country.name()).withStyle(ChatFormatting.GOLD)
                        .append(Component.literal(" · " + fr.atraxterra.dohy.earth.EarthNations.holderName(player,
                                country.id())).withStyle(ChatFormatting.GRAY)), true);
            }
        }
    }

    /**
     * La premiere connexion : un joueur qui n'a encore rien fait dans ce monde
     * est envoye au spawn. Celui qui jouait deja avant que le spawn existe est
     * seulement marque : on ne l'arrache pas a sa base.
     */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        // un coequipier (bot joueur) arrive a cote de son proprietaire, pas au spawn
        if (!(event.getEntity() instanceof ServerPlayer player) || player.getData(DoHySpawn.WELCOMED.get())
                || fr.atraxterra.dohy.teammate.PlayerBots.isBot(player)) {
            return;
        }
        player.setData(DoHySpawn.WELCOMED.get(), true);
        boolean fresh = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) < NEWCOMER_TICKS;
        if (fresh && SpawnConfig.config().firstJoin()) {
            SpawnApi.arriveSoon(player);
        }
    }

    /** Apres une mort, sans lit ni ancre, on reapparait au spawn. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.isEndConquered()
                && SpawnConfig.config().respawn() && player.getRespawnConfig() == null) {
            SpawnApi.arriveSoon(player);
        }
    }

    /**
     * Le decor du spawn ne s'ouvre pas : un bloc du jeu de base qui n'est ni une porte, ni une
     * trappe, ni un portillon, ni un bouton, un levier, une cloche ou un etabli reste ferme
     * (coffres, tonneaux, pupitres, pots, panneaux, lits...). Les blocs du mod (box, guichets,
     * fonderie, atelier) s'utilisent. Un objet du jeu de base n'agit sur aucun bloc : ni seau, ni
     * briquet, ni poudre d'os, ni houe, pelle ou hache qui changeraient la terre ou le bois.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !SpawnApi.inSpawn(player) || player.isCreative()) {
            return;
        }
        BlockState state = event.getLevel().getBlockState(event.getPos());
        if (vanilla(BuiltInRegistries.BLOCK.getKey(state.getBlock())) && !usable(state)) {
            event.setUseBlock(TriState.FALSE);
        }
        if (vanilla(BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem()))) {
            event.setUseItem(TriState.FALSE);
        }
        if (event.getUseBlock() == TriState.FALSE && event.getUseItem() == TriState.FALSE) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    private static boolean vanilla(Identifier id) {
        return id != null && id.getNamespace().equals("minecraft");
    }

    /** Les blocs du jeu de base qui servent sans rien changer au lieu. */
    private static boolean usable(BlockState state) {
        Block block = state.getBlock();
        return block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock
                || block instanceof ButtonBlock || block instanceof LeverBlock || block instanceof BellBlock
                || block instanceof CraftingTableBlock || block instanceof StonecutterBlock
                || block instanceof CartographyTableBlock || block instanceof LoomBlock
                || block instanceof GrindstoneBlock || block instanceof EnchantingTableBlock;
    }

    /** Ni seau, ni bateau, ni oeuf d'apparition : rien ne se verse ni ne se lache au spawn. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player && SpawnApi.inSpawn(player) && !player.isCreative()) {
            Item item = event.getItemStack().getItem();
            if (item instanceof BucketItem || item instanceof BoatItem || item instanceof SpawnEggItem) {
                event.setCancellationResult(InteractionResult.FAIL);
                event.setCanceled(true);
            }
        }
    }

    /** La poudre d'os ne fait rien pousser au spawn, quelle qu'en soit la source. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBonemeal(BonemealEvent event) {
        if (event.getLevel().dimension() == DoHySpawn.DIMENSION
                && !(event.getPlayer() != null && event.getPlayer().isCreative())) {
            event.setCanceled(true);
        }
    }

    /** Les champs du village ne se pietinent pas. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (event.getLevel() instanceof Level level && level.dimension() == DoHySpawn.DIMENSION) {
            event.setCanceled(true);
        }
    }

    /** Les tableaux, cadres et socles d'armure du spawn : un decor qu'on ne vide ni ne tourne. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseEntity(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer player && SpawnApi.inSpawn(player) && !player.isCreative()
                && decor(event.getTarget())) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    /** ... ni ne frappe. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && SpawnApi.inSpawn(player) && !player.isCreative()
                && decor(event.getTarget())) {
            event.setCanceled(true);
        }
    }

    private static boolean decor(Entity entity) {
        return entity instanceof HangingEntity || entity instanceof ArmorStand;
    }

    /**
     * Un texte flottant revenu d'une sauvegarde est un double : son bloc en a deja refait un. Un
     * PNJ du spawn ne s'ecrit jamais ; s'il en revenait un (une sauvegarde d'une autre version),
     * son poste l'a deja refait aussi.
     */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && (event.getEntity().entityTags().contains(HologramBlockEntity.TAG)
                || event.getEntity() instanceof SpawnNpc)) {
            event.setCanceled(true);
            return;
        }
        // un tableau d'un village d'avant (le spawn a ete reconstruit depuis) : il n'a plus de mur
        if (event.loadedFromDisk() && SpawnVillage.isDecor(event.getEntity())
                && event.getLevel() instanceof ServerLevel level
                && SpawnVillage.stale(event.getEntity(), SpawnApi.target(level.getServer()))) {
            event.setCanceled(true);
        }
    }
}
