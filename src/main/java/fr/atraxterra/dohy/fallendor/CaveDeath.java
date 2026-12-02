package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.DoHy;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * La mort dans les grottes, celle de la V13 ({@code MinerDeathManager} et
 * {@code JobsMinerServerDeathListener}) : on n'y meurt pas pour de bon. Le coup fatal laisse le
 * joueur la ou il est tombe, la vie pleine, les effets et le feu eteints ; dix secondes durant il ne
 * frappe ni n'est frappe, ne casse, ne ramasse ni ne jette rien (l'objet tenu au curseur revient
 * dans le sac), et les creatures le perdent de vue. Son ecran dit de quoi il est mort, par qui, et ce
 * qu'il aurait fallu faire ({@code UIJobsMinerDeath}, cote client) ; puis il reparait a l'arrivee de
 * sa strate, sans rien perdre.
 *
 * <p>Seul le proprietaire d'une grotte, en survie, y meurt ainsi ; ailleurs, la regle de
 * {@link fr.atraxterra.dohy.mine.KeepOnDeath} tient toujours.
 */
@EventBusSubscriber
public final class CaveDeath {

    /** Les secondes avant la reapparition, celles de la V13. */
    public static final int SECONDS = 10;
    private static final long DELAY = SECONDS * 1000L;
    /** Les creatures qui le visaient le lachent, a cette distance. */
    private static final double FORGET = 48.0d;

    private static final Map<UUID, Death> DEAD = new HashMap<>();
    private static int ticks;

    /** Une mort en cours : ou, de quoi, par qui, la strate ou il reparaitra, et quand. */
    private record Death(double x, double y, double z, String cause, String hint, String killer, int stratum,
                         long at) {
    }

    private CaveDeath() {
    }

    /**
     * La mort, pour le client ({@code MinerDeathView}) : ou le joueur est tombe, les secondes qui
     * restent sur {@code duration}, la cause, le conseil (vide sans conseil), le tueur (vide sans
     * tueur) et la strate ; {@link #NONE} quand elle s'acheve.
     */
    public record View(boolean dead, double x, double y, double z, int seconds, int duration, String cause,
                       String hint, String killer, int stratum) implements CustomPacketPayload {
        public static final View NONE = new View(false, 0.0d, 0.0d, 0.0d, 0, 0, "", "", "", -1);
        public static final Type<View> TYPE = new Type<>(Identifier.fromNamespaceAndPath(DoHy.MOD_ID,
                "fallendor_death"));
        public static final StreamCodec<FriendlyByteBuf, View> STREAM_CODEC = StreamCodec.of(
                (buffer, view) -> {
                    buffer.writeBoolean(view.dead());
                    buffer.writeDouble(view.x());
                    buffer.writeDouble(view.y());
                    buffer.writeDouble(view.z());
                    buffer.writeVarInt(view.seconds());
                    buffer.writeVarInt(view.duration());
                    buffer.writeUtf(view.cause());
                    buffer.writeUtf(view.hint());
                    buffer.writeUtf(view.killer());
                    buffer.writeVarInt(view.stratum() + 1);
                },
                buffer -> new View(buffer.readBoolean(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(),
                        buffer.readVarInt(), buffer.readVarInt(), buffer.readUtf(), buffer.readUtf(), buffer.readUtf(),
                        buffer.readVarInt() - 1));

        @Override
        public Type<View> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void onRegister(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(View.TYPE, View.STREAM_CODEC);
    }

    /** Le joueur attend sa reapparition, dans sa grotte. */
    public static boolean dead(Entity entity) {
        return entity instanceof ServerPlayer && DEAD.containsKey(entity.getUUID());
    }

    // -- Le coup fatal --------------------------------------------------------------------------------

    /** Avant {@code KeepOnDeath} (le plus bas) : une mort des grottes n'en est pas une. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()
                || !Fallendor.inFallendor(player) || !Fallendor.ready(player)) {
            return;
        }
        CaveShape shape = Fallendor.shape(player);
        if (shape == null || !shape.inSlot(player.getX())) {
            return;
        }
        event.setCanceled(true);
        if (!DEAD.containsKey(player.getUUID())) {
            kill(player, shape, event.getSource());
        }
    }

    private static void kill(ServerPlayer player, CaveShape shape, DamageSource source) {
        int stratum = shape.stratumAt(player.getX(), player.getZ());
        if (stratum < 0) {
            // dans un tunnel : la strate dont on approche, sinon la derniere visitee
            stratum = Math.clamp(Math.round(player.getZ() / CaveShape.SPACING), 0, Stratum.COUNT - 1);
            stratum = Math.min(stratum, Fallendor.data(player).unlocked);
        }
        Entity killer = source.getEntity();
        Death death = new Death(player.getX(), player.getY(), player.getZ(), cause(source), hint(source),
                killer == null || killer == player ? "" : killer(killer), stratum, System.currentTimeMillis());
        DEAD.put(player.getUUID(), death);
        // l'objet tenu au curseur revient dans le sac, puis l'ecran se ferme
        ItemStack carried = player.containerMenu.getCarried();
        if (!carried.isEmpty()) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            if (!player.getInventory().add(carried)) {
                player.drop(carried, false);
            }
        }
        player.closeContainer();
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        player.removeAllEffects();
        player.setAirSupply(player.getMaxAirSupply());
        player.fallDistance = 0.0f;
        if (player.level() instanceof ServerLevel level) {
            List<Mob> hunters = level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(FORGET),
                    mob -> mob.getTarget() == player);
            for (Mob mob : hunters) {
                mob.setTarget(null);
            }
        }
        sync(player, death);
    }

    private static void sync(ServerPlayer player, Death death) {
        long elapsed = System.currentTimeMillis() - death.at();
        int left = (int) Math.max(0L, (DELAY - elapsed + 999L) / 1000L);
        PacketDistributor.sendToPlayer(player, new View(true, death.x(), death.y(), death.z(), left, SECONDS,
                death.cause(), death.hint(), death.killer(), death.stratum()));
    }

    /** La cause, en capitales a l'ecran : celles de la V13, d'apres le type de degats. */
    static String cause(DamageSource source) {
        if (source.getEntity() != null) {
            return "Terrasse au combat";
        }
        if (source.is(Fallendor.GAS)) {
            return "Empoisonne par les gaz";
        }
        if (source.is(Fallendor.HEAT)) {
            return "Terrasse par l'air de la grotte";
        }
        return switch (source.type().msgId()) {
            case "fall" -> "Chute mortelle";
            case "inWall" -> "Ecrase dans la roche";
            case "fallingBlock" -> "Enseveli sous un eboulement";
            case "wither" -> "Terrasse par l'air de la grotte";
            case "magic", "indirectMagic" -> "Empoisonne par les gaz";
            case "drown" -> "Noye dans les profondeurs";
            case "lava", "inFire", "onFire" -> "Brule vif";
            case "outOfWorld" -> "Englouti par le vide";
            case "starve" -> "Mort de faim";
            default -> "Tu as succombe";
        };
    }

    /** Ce qu'il aurait fallu faire, ceux de la V13 ; vide quand il n'y a rien a dire. */
    static String hint(DamageSource source) {
        if (source.getEntity() != null) {
            return "Les creatures des grottes frappent fort : equipe-toi avant de descendre.";
        }
        if (source.is(Fallendor.GAS)) {
            return "Porte un masque a gaz avec des filtres dans ton inventaire.";
        }
        if (source.is(Fallendor.HEAT)) {
            return "Porte la tenue de protection de cette strate et garde ses recharges sur toi.";
        }
        return switch (source.type().msgId()) {
            case "fall" -> "Regarde ou tu poses les pieds au bord des gouffres.";
            case "fallingBlock" -> "Les plafonds de cette strate sont instables : ne reste pas immobile.";
            case "wither" -> "Porte la tenue de protection de cette strate et garde ses recharges sur toi.";
            case "magic", "indirectMagic" -> "Porte un masque a gaz avec des filtres dans ton inventaire.";
            case "drown" -> "Remonte respirer avant de manquer d'air.";
            case "lava", "inFire", "onFire" -> "La lave ne pardonne pas : garde tes distances.";
            case "starve" -> "Emporte toujours de quoi manger.";
            default -> "";
        };
    }

    /**
     * Le tueur, que le client nomme dans sa langue : « #cle » pour le nom de son espece (une cle de
     * traduction, comme {@code entity.<id>.name} dans la V13), « =nom » s'il porte un nom.
     */
    private static String killer(Entity killer) {
        if (killer.hasCustomName() && killer.getCustomName() != null) {
            return "=" + killer.getCustomName().getString();
        }
        if (killer instanceof ServerPlayer other) {
            return "=" + other.getGameProfile().name();
        }
        return "#" + killer.getType().getDescriptionId();
    }

    /** Un nom sans accents et en capitales : les polices pixel de l'ecran n'ont pas d'accents. */
    public static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT);
    }

    // -- Les dix secondes ----------------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (dead(event.getEntity()) || dead(event.getSource().getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (dead(event.getNewAboutToBeSetTarget())) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttack(AttackEntityEvent event) {
        if (dead(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (dead(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (dead(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseEntity(PlayerInteractEvent.EntityInteract event) {
        if (dead(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHitBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (dead(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreak(BreakBlockEvent event) {
        if (dead(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (dead(event.getPlayer())) {
            event.setCanPickup(TriState.FALSE);
        }
    }

    /** Rien ne se jette : l'objet revient dans le sac. */
    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !dead(player)) {
            return;
        }
        ItemStack stack = event.getEntity().getItem().copy();
        player.getInventory().add(stack);
        if (stack.isEmpty()) {
            event.setCanceled(true);
        } else {
            event.getEntity().setItem(stack);
        }
        player.containerMenu.broadcastChanges();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (DEAD.isEmpty() || ++ticks % 5 != 0) {
            return;
        }
        MinecraftServer server = event.getServer();
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Death> entry : List.copyOf(DEAD.entrySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                DEAD.remove(entry.getKey());
                continue;
            }
            if (!Fallendor.inFallendor(player) || player.isCreative() || player.isSpectator()) {
                // sorti des grottes d'une autre facon (une commande) : la mort s'arrete la
                DEAD.remove(entry.getKey());
                PacketDistributor.sendToPlayer(player, View.NONE);
                continue;
            }
            if (now - entry.getValue().at() >= DELAY) {
                respawn(player, entry.getValue());
            }
        }
    }

    /** A l'arrivee de sa strate, l'ecran rouvert sur elle. */
    private static void respawn(ServerPlayer player, Death death) {
        DEAD.remove(player.getUUID());
        PacketDistributor.sendToPlayer(player, View.NONE);
        Fallendor.respawn(player, death.stratum());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        DEAD.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        DEAD.clear();
        ticks = 0;
    }
}
