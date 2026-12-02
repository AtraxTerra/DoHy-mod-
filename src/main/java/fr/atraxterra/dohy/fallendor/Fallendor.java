package fr.atraxterra.dohy.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.palamod.dungeon.Dungeon;
import fr.atraxterra.dohy.palamod.dungeon.MobKind;
import fr.atraxterra.dohy.palamod.dungeon.RpgSkins;
import fr.atraxterra.dohy.spawn.SpawnApi;
import fr.atraxterra.dohy.underground.DoHyUnderground;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Les Grottes de Fallendor (V13 de Paladium), qui remplacent la Mine : une grotte par joueur, dans
 * la dimension {@code dohy:fallendor}, de cinq strates de plus en plus profondes.
 *
 * <ul>
 *   <li>Seules les ressources se cassent ; la roche, les lumieres et le decor sont intouchables. Une
 *       ressource cassee repousse ailleurs dans la strate, 20 a 60 secondes plus tard, et pas
 *       forcement la meme : parfois une geode, parfois un buisson d'XP.</li>
 *   <li>L'XP de Mineur suit le bareme fixe de la V13 ({@link Resource}), et la pioche des dieux gagne
 *       autant d'XP que la ressource en vaut.</li>
 *   <li>Le mur de fin d'une strate ne cede qu'a la pioche des dieux de niveau 5, 15, 30 puis 50 ;
 *       la strate suivante reste ouverte pour de bon.</li>
 *   <li>Strate toxique : masque a gaz et filtres (5 min chacun). Strate aquatique : scaphandre
 *       complet et bouteilles d'oxygene (10 min). Strate volcanique : combinaison thermique et
 *       cellules de refroidissement (5 min).</li>
 *   <li>Des creatures de Paladium arrivent pres du mineur, celles des donjons, propres a chaque strate
 *       ({@link Creature}) : 10 XP de Mineur chacune. Mourir ne fait rien perdre
 *       ({@link fr.atraxterra.dohy.mine.KeepOnDeath}).</li>
 *   <li>Parfois, une zone secrete s'ouvre dans la paroi : un coffre, puis elle se referme au bout de
 *       20 minutes.</li>
 * </ul>
 */
public final class Fallendor {

    public static final ResourceKey<Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "fallendor"));
    /** La version des grottes : la changer refait celles des joueurs a leur prochaine visite. */
    static final int VERSION = 5;
    /** La marque des creatures des grottes. */
    public static final String MOB_TAG = "dohy_fallendor";

    public static final ResourceKey<DamageType> GAS = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "fallendor_gas"));
    public static final ResourceKey<DamageType> HEAT = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "fallendor_heat"));

    static final int FILTER_SECONDS = 300;
    static final int OXYGEN_SECONDS = 600;
    static final int COOLING_SECONDS = 300;
    private static final long SECRET_MILLIS = 20L * 60L * 1000L;
    /** Une chance sur 220, a chaque ressource cassee, d'ouvrir une zone secrete. */
    private static final int SECRET_CHANCE = 220;
    private static final int MOB_CAP = 5;

    private static final ArrayDeque<CaveBuilder> JOBS = new ArrayDeque<>();
    private static final Map<UUID, List<Pending>> PENDING = new HashMap<>();
    private static final List<Restore> RESTORE = new ArrayList<>();
    private static final Set<UUID> WARNED = new HashSet<>();
    private static int ticks;

    /** Une ressource a faire repousser dans une strate, a cette heure. */
    private record Pending(int stratum, long due) {
    }

    /** Une case ou une ressource a ete cassee, a reboucher des que personne n'y est. */
    private record Restore(BlockPos pos, BlockState state, int tries) {
    }

    private Fallendor() {
    }

    public static ServerLevel level(MinecraftServer server) {
        return server.getLevel(DIMENSION);
    }

    public static boolean inFallendor(Entity entity) {
        return entity.level().dimension() == DIMENSION;
    }

    public static FallendorData data(ServerPlayer player) {
        return player.getData(DoHyFallendor.DATA.get());
    }

    /** La grotte du joueur, ou {@code null} s'il n'en a pas. */
    static CaveShape shape(ServerPlayer player) {
        FallendorData data = data(player);
        return data.slot == FallendorData.NO_SLOT ? null : CaveShape.of(data.slot);
    }

    /** Le mur de fin d'une strate a cette position (-1 sinon) : un calcul, valable aussi chez le client. */
    public static int wallStratum(BlockPos pos) {
        return CaveShape.of(CaveShape.slotOf(pos.getX())).wallAt(pos);
    }

    /** La grotte du joueur est creusee, a la version en cours. */
    public static boolean ready(ServerPlayer player) {
        FallendorData data = data(player);
        return data.slot != FallendorData.NO_SLOT && data.built == VERSION;
    }

    /** L'arrivee d'une strate de la grotte du joueur ; {@code null} sans grotte. */
    public static BlockPos arrival(ServerPlayer player, int stratum) {
        CaveShape shape = shape(player);
        return shape == null ? null : shape.arrival(stratum);
    }

    /** Le milieu du bas du mur de fin d'une strate ; {@code null} sans grotte ou pour la derniere. */
    public static BlockPos wall(ServerPlayer player, int stratum) {
        CaveShape shape = shape(player);
        if (shape == null || stratum < 0 || stratum >= Stratum.COUNT - 1) {
            return null;
        }
        int z = shape.wallZ(stratum);
        return new BlockPos(shape.cx, shape.tunnelFloor(stratum, z), z);
    }

    /** Le centre d'une caverne, a hauteur de son sol ; {@code null} sans grotte. */
    public static BlockPos center(ServerPlayer player, int stratum) {
        CaveShape shape = shape(player);
        return shape == null ? null
                : new BlockPos(shape.cx, shape.floor(stratum, shape.cx, shape.cz(stratum)), shape.cz(stratum));
    }

    /** La strate de la grotte a cette position, -1 dans un tunnel ou dehors : un calcul, valable chez le client. */
    public static int stratumAt(double x, double z) {
        return CaveShape.of(CaveShape.slotOf(x)).stratumAt(x, z);
    }

    /** La strate la plus proche d'une profondeur de grotte (z) : celle de la caverne ou du tunnel ou l'on est. */
    public static int nearestStratum(double z) {
        return Math.clamp(Math.round(z / CaveShape.SPACING), 0, Stratum.COUNT - 1);
    }

    /** Le haut de la boite d'une caverne (y), le meme dans toutes les grottes. */
    public static int caveTop(int stratum) {
        return CaveShape.TOP - stratum * CaveShape.STEP + CaveShape.ABOVE;
    }

    /** Le bas de la boite d'une caverne (y). */
    public static int caveBottom(int stratum) {
        return CaveShape.TOP - stratum * CaveShape.STEP - CaveShape.BELOW;
    }

    /** La strate ou se trouve le joueur, dans sa grotte ; -1 ailleurs. */
    public static int stratumOf(ServerPlayer player) {
        CaveShape shape = inFallendor(player) ? shape(player) : null;
        return shape == null || !shape.inSlot(player.getX()) ? -1 : shape.stratumAt(player.getX(), player.getZ());
    }

    // -- Entrer, sortir ---------------------------------------------------------------------------

    /** La derniere strate visitee : {@code /minage}. */
    public static void enterLast(ServerPlayer player) {
        FallendorData data = data(player);
        enter(player, Math.min(data.last, data.unlocked));
    }

    /** Vers l'arrivee d'une strate ouverte, apres avoir creuse la grotte s'il le faut. */
    public static void enter(ServerPlayer player, int stratum) {
        ServerLevel level = level(player.level().getServer());
        if (level == null) {
            tell(player, "Les Grottes de Fallendor n'existent pas dans ce monde.", ChatFormatting.RED);
            return;
        }
        FallendorData data = data(player);
        if (stratum > data.unlocked) {
            Stratum before = Stratum.of(stratum - 1);
            tell(player, "Strate fermee : casse le mur de fin de la strate " + before.title()
                    + " (pioche des dieux niv. " + before.wall() + ").", ChatFormatting.RED);
            return;
        }
        if (data.slot == FallendorData.NO_SLOT) {
            int next = level.getData(DoHyFallendor.NEXT_SLOT.get());
            data.slot = next;
            level.setData(DoHyFallendor.NEXT_SLOT.get(), next + 1);
        }
        if (data.built != VERSION) {
            CaveBuilder job = null;
            for (CaveBuilder queued : JOBS) {
                if (queued.owner.equals(player.getUUID())) {
                    job = queued;
                }
            }
            if (job == null) {
                job = new CaveBuilder(level, player.getUUID(), data.slot, data.unlocked);
                JOBS.add(job);
            }
            job.waiting.put(player.getUUID(), stratum);
            tell(player, "Ta grotte se creuse : tu y seras envoye des qu'elle sera prete (une vingtaine de secondes).",
                    ChatFormatting.GOLD);
            return;
        }
        send(player, level, data, stratum);
    }

    private static void send(ServerPlayer player, ServerLevel level, FallendorData data, int stratum) {
        CaveShape shape = CaveShape.of(data.slot);
        BlockPos at = shape.arrival(stratum);
        player.closeContainer();
        player.fallDistance = 0.0f;
        discardCreatures(level, shape);
        player.teleport(new TeleportTransition(level, new Vec3(at.getX() + 0.5d, at.getY(), at.getZ() + 0.5d),
                Vec3.ZERO, 0.0f, 0.0f, TeleportTransition.DO_NOTHING));
        data.last = stratum;
        topUp(player, data);
        Descent.arrived(player, stratum);
        Stratum here = Stratum.of(stratum);
        tell(player, "Grottes de Fallendor, strate " + here.title() + ".", ChatFormatting.GOLD);
        if (here.hazard() != Stratum.Hazard.NONE) {
            tell(player, "Il faut ici : " + here.hazard().need().toLowerCase(java.util.Locale.ROOT) + ".",
                    ChatFormatting.YELLOW);
        }
        tell(player, "Sortie : la borne RETOUR ou /spawn.", ChatFormatting.GRAY);
    }

    /** Apres une mort des grottes ({@link CaveDeath}) : a l'arrivee de sa strate, ou au spawn sans grotte. */
    static void respawn(ServerPlayer player, int stratum) {
        ServerLevel level = level(player.level().getServer());
        if (level == null || !ready(player)) {
            leave(player);
            return;
        }
        FallendorData data = data(player);
        send(player, level, data, Math.clamp(stratum, 0, data.unlocked));
    }

    /** La borne RETOUR, ou {@code /spawn} : vers la plateforme du spawn. */
    public static void leave(ServerPlayer player) {
        player.closeContainer();
        SpawnApi.backToPad(player);
    }

    /** On ne descend aux grottes que depuis le spawn et les dimensions du jeu. */
    private static boolean reachable(ServerPlayer player) {
        ResourceKey<Level> dimension = player.level().dimension();
        return dimension == Level.OVERWORLD || dimension == Level.NETHER || dimension == Level.END
                || SpawnApi.inSpawn(player) || fr.atraxterra.dohy.mine.Landes.inLandes(player)
                || fr.atraxterra.dohy.farmland.Farmland.inFarmland(player);
    }

    // -- Chaque tick, chaque seconde --------------------------------------------------------------

    static void tick(MinecraftServer server) {
        CaveBuilder job = JOBS.peek();
        if (job != null && job.step()) {
            JOBS.poll();
            built(server, job);
        }
        if (++ticks % 20 != 0) {
            return;
        }
        ServerLevel level = level(server);
        if (level == null) {
            return;
        }
        restore(level);
        long now = System.currentTimeMillis();
        for (ServerPlayer player : List.copyOf(level.players())) {
            second(level, player, now);
        }
        if (ticks % 200 == 0) {
            sweep(level);
        }
    }

    static void stop() {
        JOBS.clear();
        PENDING.clear();
        RESTORE.clear();
        WARNED.clear();
        RoomGuide.stop();
        ticks = 0;
    }

    /** La grotte est creusee : ses ressources, et le joueur qui l'attendait. */
    private static void built(MinecraftServer server, CaveBuilder job) {
        ServerPlayer owner = server.getPlayerList().getPlayer(job.owner);
        if (owner == null) {
            return;
        }
        FallendorData data = data(owner);
        if (data.slot != job.shape.slot) {
            return;
        }
        data.built = VERSION;
        data.secret = FallendorData.NO_SECRET;
        PENDING.remove(job.owner);
        for (int k = 0; k < Stratum.COUNT; k++) {
            data.present[k] = place(job.level, job.shape, k, Stratum.of(k).target());
        }
        Integer stratum = job.waiting.get(job.owner);
        if (stratum == null) {
            return;
        }
        if (reachable(owner)) {
            send(owner, job.level, data, stratum);
        } else {
            tell(owner, "Ta grotte est prete : reviens voir le contremaitre.", ChatFormatting.GOLD);
        }
    }

    private static void second(ServerLevel level, ServerPlayer player, long now) {
        if (player.isSpectator()) {
            return;
        }
        FallendorData data = data(player);
        CaveShape shape = data.slot == FallendorData.NO_SLOT ? null : CaveShape.of(data.slot);
        if (!player.isCreative() && (shape == null || data.built != VERSION || !shape.inSlot(player.getX()))) {
            if (shape != null && shape.inSlot(player.getX())) {
                tell(player, "Les grottes ont change : retour au spawn, la tienne sera recreusee a ta prochaine"
                        + " descente.", ChatFormatting.GOLD);
            } else {
                tell(player, "Cette grotte n'est pas la tienne : retour au spawn.", ChatFormatting.GRAY);
            }
            leave(player);
            return;
        }
        if (shape == null || !shape.inSlot(player.getX())) {
            CaveBoost.hide(player);
            return;
        }
        CaveBoost.second(player, data);
        int stratum = shape.stratumAt(player.getX(), player.getZ());
        // mort, il attend sa reapparition : ni l'air ni les creatures ne le touchent
        boolean exposed = !player.isCreative() && !CaveDeath.dead(player);
        if (exposed) {
            hazards(level, player, data, stratum);
        }
        regrow(level, player, data, shape, now);
        secret(level, player, data, shape, now);
        guide(level, player, data, stratum);
        if (stratum >= 0 && exposed) {
            creatures(level, player, shape, stratum);
        }
    }

    // -- L'air, l'eau, la chaleur -----------------------------------------------------------------

    private static void hazards(ServerLevel level, ServerPlayer player, FallendorData data, int stratum) {
        Stratum.Hazard hazard = stratum < 0 ? Stratum.Hazard.NONE : Stratum.of(stratum).hazard();
        switch (hazard) {
            case GAS -> gas(level, player, data);
            case WATER -> water(player, data);
            case HEAT -> heat(level, player, data);
            default -> {
            }
        }
    }

    private static void gas(ServerLevel level, ServerPlayer player, FallendorData data) {
        boolean mask = player.getItemBySlot(EquipmentSlot.HEAD).is(DoHyUnderground.GAS_MASK.get());
        if (mask && data.filter <= 0 && consume(player, DoHyFallendor.GAS_FILTER.get())) {
            data.filter = FILTER_SECONDS;
            tell(player, "Nouveau filtre a gaz : 5 minutes.", ChatFormatting.GREEN);
        }
        if (mask && data.filter > 0) {
            data.filter--;
            bar(player, "Filtre a gaz " + clock(data.filter) + " \u00B7 "
                    + count(player, DoHyFallendor.GAS_FILTER.get()) + " en reserve", ChatFormatting.GREEN);
            return;
        }
        player.hurtServer(level, level.damageSources().source(GAS), 2.0f);
        player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 100, 0, false, false, true));
        bar(player, mask ? "Plus de filtre : l'air est irrespirable !"
                : "L'air est irrespirable : masque a gaz et filtres !", ChatFormatting.RED);
    }

    private static void water(ServerPlayer player, FallendorData data) {
        boolean suit = wearing(player, DoHyFallendor.DIVING_HELMET.get(), DoHyFallendor.DIVING_CHESTPLATE.get(),
                DoHyFallendor.DIVING_LEGGINGS.get(), DoHyFallendor.DIVING_BOOTS.get());
        if (!suit) {
            if (player.isUnderWater()) {
                bar(player, "Sans scaphandre complet, garde ton souffle !", ChatFormatting.YELLOW);
            }
            return;
        }
        if (!player.isUnderWater()) {
            return;
        }
        if (data.oxygen <= 0 && consume(player, DoHyFallendor.OXYGEN_BOTTLE.get())) {
            data.oxygen = OXYGEN_SECONDS;
            tell(player, "Nouvelle bouteille d'oxygene : 10 minutes.", ChatFormatting.AQUA);
        }
        if (data.oxygen > 0) {
            data.oxygen--;
            player.setAirSupply(player.getMaxAirSupply());
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 60, 0, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 60, 0, false, false, true));
            bar(player, "Oxygene " + clock(data.oxygen) + " \u00B7 "
                    + count(player, DoHyFallendor.OXYGEN_BOTTLE.get()) + " en reserve", ChatFormatting.AQUA);
        } else {
            bar(player, "Plus d'oxygene : remonte !", ChatFormatting.RED);
        }
    }

    private static void heat(ServerLevel level, ServerPlayer player, FallendorData data) {
        boolean suit = wearing(player, DoHyFallendor.THERMAL_HELMET.get(), DoHyFallendor.THERMAL_CHESTPLATE.get(),
                DoHyFallendor.THERMAL_LEGGINGS.get(), DoHyFallendor.THERMAL_BOOTS.get());
        if (suit && data.cooling <= 0 && consume(player, DoHyFallendor.COOLING_CELL.get())) {
            data.cooling = COOLING_SECONDS;
            tell(player, "Nouvelle cellule de refroidissement : 5 minutes.", ChatFormatting.GOLD);
        }
        if (suit && data.cooling > 0) {
            data.cooling--;
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0, false, false, true));
            player.clearFire();
            bar(player, "Refroidissement " + clock(data.cooling) + " \u00B7 "
                    + count(player, DoHyFallendor.COOLING_CELL.get()) + " en reserve", ChatFormatting.GOLD);
            return;
        }
        player.igniteForSeconds(3.0f);
        player.hurtServer(level, level.damageSources().source(HEAT), 1.5f);
        bar(player, suit ? "Plus de cellule : la chaleur te brule !"
                : "La chaleur te brule : combinaison thermique et cellules !", ChatFormatting.RED);
    }

    private static boolean wearing(ServerPlayer player, Item head, Item chest, Item legs, Item feet) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(head)
                && player.getItemBySlot(EquipmentSlot.CHEST).is(chest)
                && player.getItemBySlot(EquipmentSlot.LEGS).is(legs)
                && player.getItemBySlot(EquipmentSlot.FEET).is(feet);
    }

    private static boolean consume(ServerPlayer player, Item item) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) {
                stack.shrink(1);
                return true;
            }
        }
        return false;
    }

    private static int count(ServerPlayer player, Item item) {
        Inventory inventory = player.getInventory();
        int total = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    static String clock(int seconds) {
        return seconds / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", seconds % 60);
    }

    // -- Les ressources ---------------------------------------------------------------------------

    /**
     * Remet les ressources qui manquent, a l'arrivee et a l'achat du Filon riche : toutes repoussent
     * en quelques secondes.
     */
    static void topUp(ServerPlayer player, FallendorData data) {
        List<Pending> list = PENDING.computeIfAbsent(player.getUUID(), id -> new ArrayList<>());
        int[] queued = new int[Stratum.COUNT];
        for (Pending pending : list) {
            queued[pending.stratum()]++;
        }
        long now = System.currentTimeMillis();
        int order = 0;
        for (int k = 0; k < Stratum.COUNT; k++) {
            int missing = CaveBoost.target(data, k) - data.present[k] - queued[k];
            for (int index = 0; index < missing; index++) {
                list.add(new Pending(k, now + 500L + 150L * order++));
            }
        }
    }

    private static void regrow(ServerLevel level, ServerPlayer player, FallendorData data, CaveShape shape,
                               long now) {
        List<Pending> list = PENDING.get(player.getUUID());
        if (list == null || list.isEmpty()) {
            return;
        }
        Iterator<Pending> iterator = list.iterator();
        int budget = 12;
        while (iterator.hasNext() && budget > 0) {
            Pending pending = iterator.next();
            if (pending.due() > now) {
                continue;
            }
            iterator.remove();
            budget--;
            if (data.present[pending.stratum()] < CaveBoost.target(data, pending.stratum())) {
                data.present[pending.stratum()] += place(level, shape, pending.stratum(), 1,
                        CaveBoost.density(data));
            }
        }
    }

    /** Pose {@code count} ressources dans la strate ; le nombre vraiment pose. */
    static int place(ServerLevel level, CaveShape shape, int k, int count) {
        return place(level, shape, k, count, 1.0d);
    }

    /**
     * Pose {@code count} ressources dans la strate, a cette densite (celle du Filon riche) : les
     * geodes n'en profitent pas, une geode tiree n'est gardee qu'une fois sur {@code density}.
     */
    static int place(ServerLevel level, CaveShape shape, int k, int count, double density) {
        RandomSource random = level.getRandom();
        Stratum stratum = Stratum.of(k);
        int placed = 0;
        for (int index = 0; index < count; index++) {
            Resource resource = stratum.resource(random);
            for (int retry = 0; retry < 8 && resource == Resource.GEODE && random.nextDouble() * density >= 1.0d;
                 retry++) {
                resource = stratum.resource(random);
            }
            if (resource.onFloor() && k == Stratum.AQUATIQUE.ordinal()) {
                resource = Resource.GEODE;
            }
            Spot spot = spot(level, shape, k, resource.onFloor(), random);
            if (spot == null) {
                continue;
            }
            BlockPos at;
            if (resource.onFloor()) {
                level.setBlock(spot.rock(), Blocks.MOSS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                at = spot.open();
                level.setBlock(at, resource.state(stratum.deepslate()), Block.UPDATE_ALL);
            } else if (resource.attached()) {
                // la geode de la V13 : contre la roche, grande ou petite, dans l'eau s'il y en a, sa rarete
                // tiree selon la strate
                at = spot.open();
                Direction facing = Direction.getNearest(at.subtract(spot.rock()), Direction.UP);
                boolean water = level.getFluidState(at).is(Fluids.WATER);
                level.setBlock(at, DoHyFallendor.GEODE_BLOCK.get().attached(facing, random.nextInt(5) < 3, water,
                        GeodeRarity.roll(k, random)), Block.UPDATE_ALL);
            } else {
                at = spot.rock();
                level.setBlock(at, resource.state(stratum.deepslate()), Block.UPDATE_ALL);
            }
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.getX() + 0.5d, at.getY() + 0.5d,
                    at.getZ() + 0.5d, 4, 0.4d, 0.4d, 0.4d, 0.0d);
            placed++;
        }
        return placed;
    }

    /** Une case de roche exposee, et la case libre (air ou eau) qui la touche. */
    private record Spot(BlockPos rock, BlockPos open) {
    }

    /**
     * Une case de roche exposee de la strate, la ou l'on va : au sol, au plafond (s'il est a portee de
     * main) ou dans une paroi, a hauteur d'homme. Pour un buisson, le sol et la case d'air au-dessus.
     */
    private static Spot spot(ServerLevel level, CaveShape shape, int k, boolean floorOnly, RandomSource random) {
        Stratum stratum = Stratum.of(k);
        for (int attempt = 0; attempt < 40; attempt++) {
            int x = shape.cx + random.nextInt(2 * CaveShape.RX + 1) - CaveShape.RX;
            int z = shape.cz(k) + random.nextInt(2 * CaveShape.RZ + 1) - CaveShape.RZ;
            CaveShape.Col col = shape.probe(k, x, z);
            if (col.type != CaveShape.OPEN || !col.reach || col.lake || shape.nearArrival(k, x, z)) {
                continue;
            }
            int f = col.floor;
            int c = col.archLow != CaveShape.NONE ? col.archLow : col.roof;
            int roll = floorOnly ? 0 : random.nextInt(100);
            BlockPos pos;
            BlockPos face;
            if (roll < 45) {
                pos = new BlockPos(x, f - 1, z);
                face = pos.above();
            } else if (roll < 70 && c - f <= 5) {
                pos = new BlockPos(x, c, z);
                face = pos.below();
            } else {
                // la paroi la plus proche dans une direction, depuis la derniere colonne libre
                Direction direction = Direction.Plane.HORIZONTAL.getRandomDirection(random);
                int wx = x;
                int wz = z;
                CaveShape.Col last = col;
                boolean found = false;
                for (int step = 0; step < 16; step++) {
                    CaveShape.Col next = shape.probe(k, wx + direction.getStepX(), wz + direction.getStepZ());
                    wx += direction.getStepX();
                    wz += direction.getStepZ();
                    if (next.type != CaveShape.OPEN) {
                        found = true;
                        break;
                    }
                    last = next;
                }
                if (!found || !last.reach || last.lake) {
                    continue;
                }
                int y = last.floor + random.nextInt(Math.max(1, Math.min(4, last.roof - last.floor - 1)));
                pos = new BlockPos(wx, y, wz);
                face = pos.relative(direction.getOpposite());
            }
            if (!stratum.isRock(level.getBlockState(pos))) {
                continue;
            }
            BlockState open = level.getBlockState(face);
            if (floorOnly) {
                if (open.isAir()) {
                    return new Spot(pos, face);
                }
                continue;
            }
            if (open.isAir() || open.is(Blocks.WATER)) {
                return new Spot(pos, face);
            }
        }
        return null;
    }

    /**
     * Une ressource cassee par son mineur : elle repoussera ailleurs, sa case se rebouche avec le bloc
     * qui etait la (la roche de sa couche, le sol de sa zone, la pierre de sa formation), et parfois
     * une zone secrete s'ouvre.
     */
    static void broken(ServerLevel level, ServerPlayer player, BlockPos pos, Resource resource) {
        FallendorData data = data(player);
        if (data.slot == FallendorData.NO_SLOT) {
            return;
        }
        CaveShape shape = CaveShape.of(data.slot);
        int k = shape.stratumAt(pos.getX(), pos.getZ());
        if (k < 0 || !shape.inSlot(pos.getX())) {
            return;
        }
        RandomSource random = level.getRandom();
        data.present[k] = Math.max(0, data.present[k] - 1);
        PENDING.computeIfAbsent(player.getUUID(), id -> new ArrayList<>())
                .add(new Pending(k, System.currentTimeMillis() + (20L + random.nextInt(41)) * 1000L));
        Stratum stratum = Stratum.of(k);
        CaveBlocks blocks = new CaveBlocks(shape);
        if (resource.attached()) {
            // la geode laisse sa case libre (l'eau y revient seule) ; une geode d'avant, dans la roche,
            // la rend
            BlockState original = blocks.original(k, pos.getX(), pos.getY(), pos.getZ());
            if (stratum.isRock(original)) {
                RESTORE.add(new Restore(pos.immutable(), original, 0));
            }
        } else if (!resource.onFloor()) {
            BlockState original = blocks.original(k, pos.getX(), pos.getY(), pos.getZ());
            if (!stratum.isRock(original)) {
                BlockState above = level.getBlockState(pos.above());
                boolean surface = above.isAir() || above.is(Blocks.WATER);
                original = surface ? stratum.floor(random) : stratum.rock(random);
            }
            RESTORE.add(new Restore(pos.immutable(), original, 0));
        } else {
            // le buisson parti, le sol d'origine reprend la place de sa mousse
            BlockPos below = pos.below();
            BlockState original = blocks.original(k, below.getX(), below.getY(), below.getZ());
            if (level.getBlockState(below).is(Blocks.MOSS_BLOCK) && stratum.isRock(original)) {
                level.setBlock(below, original, Block.UPDATE_ALL);
            }
        }
        if (!data.hasSecret() && random.nextInt(SECRET_CHANCE) == 0) {
            openSecret(level, player, data, shape, k);
        }
    }

    /** Rebouche les cases des ressources cassees, des qu'aucun joueur ne s'y tient. */
    private static void restore(ServerLevel level) {
        if (RESTORE.isEmpty()) {
            return;
        }
        List<Restore> retry = new ArrayList<>();
        for (Restore restore : RESTORE) {
            BlockState here = level.getBlockState(restore.pos());
            if (!here.isAir() && here.getFluidState().isEmpty()) {
                continue;
            }
            if (!level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,
                    new AABB(restore.pos())).isEmpty()) {
                if (restore.tries() < 120) {
                    retry.add(new Restore(restore.pos(), restore.state(), restore.tries() + 1));
                }
                continue;
            }
            level.setBlock(restore.pos(), restore.state(), Block.UPDATE_ALL);
        }
        RESTORE.clear();
        RESTORE.addAll(retry);
    }

    // -- Le mur de fin ----------------------------------------------------------------------------

    /** Le niveau de pioche des dieux, tel qu'affiche (1 a 100), de l'outil en main ; 0 sans pioche. */
    public static int godLevel(ItemStack stack) {
        return stack.getItem() instanceof fr.atraxterra.dohy.palamod.godpickaxe.GodPickaxeItem
                ? fr.atraxterra.dohy.palamod.godpickaxe.GodPickaxeItem.level(stack) + 1 : 0;
    }

    /** Le mur de fin de la strate {@code k} tombe : la strate suivante est ouverte pour de bon. */
    static void openWall(ServerLevel level, ServerPlayer player, int k) {
        FallendorData data = data(player);
        if (data.slot == FallendorData.NO_SLOT) {
            return;
        }
        CaveShape shape = CaveShape.of(data.slot);
        int z = shape.wallZ(k);
        int f = shape.tunnelFloor(k, z);
        for (int x = shape.cx - CaveShape.TUNNEL; x <= shape.cx + CaveShape.TUNNEL; x++) {
            for (int y = f; y < f + CaveShape.TUNNEL_HEIGHT; y++) {
                BlockPos pos = new BlockPos(x, y, z);
                if (level.getBlockState(pos).is(DoHyFallendor.WALL.get())) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        for (int y = f + 2; y <= f + 3; y++) {
            BlockPos sign = new BlockPos(shape.cx, y, z - 1);
            if (level.getBlockState(sign).is(fr.atraxterra.dohy.spawn.DoHySpawn.HOLOGRAM.get())) {
                level.setBlock(sign, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        if (data.unlocked <= k) {
            data.unlocked = k + 1;
            Stratum next = Stratum.of(k + 1);
            level.playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS,
                    0.9f, 1.0f);
            tell(player, "Le mur cede : la strate " + next.title() + " est ouverte.", ChatFormatting.GOLD);
            if (next.hazard() != Stratum.Hazard.NONE) {
                tell(player, "Il y faut : " + next.hazard().need().toLowerCase(java.util.Locale.ROOT) + ".",
                        ChatFormatting.YELLOW);
            }
        }
    }

    // -- Les zones secretes -----------------------------------------------------------------------

    /** Ouvre une piece derriere une paroi de la strate : un coffre, vingt minutes. */
    private static void openSecret(ServerLevel level, ServerPlayer player, FallendorData data, CaveShape shape,
                                   int k) {
        RandomSource random = level.getRandom();
        for (int attempt = 0; attempt < 30; attempt++) {
            int x = shape.cx + random.nextInt(2 * CaveShape.RX + 1) - CaveShape.RX;
            int z = shape.cz(k) + random.nextInt(2 * CaveShape.RZ + 1) - CaveShape.RZ;
            if (!shape.reachable(k, x, z) || shape.spine(k, x, z)) {
                continue;
            }
            Direction direction = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            int wx = x;
            int wz = z;
            int lx = x;
            int lz = z;
            boolean found = false;
            for (int step = 0; step < 30; step++) {
                lx = wx;
                lz = wz;
                wx += direction.getStepX();
                wz += direction.getStepZ();
                if (!shape.open(k, wx, wz)) {
                    found = true;
                    break;
                }
            }
            if (!found || !shape.reachable(k, lx, lz) || shape.pool(k, lx, lz)) {
                continue;
            }
            int y = shape.floor(k, lx, lz);
            BlockPos wall = new BlockPos(wx, y, wz);
            if (!SecretRoom.fits(level, shape, k, wall, direction)) {
                continue;
            }
            SecretRoom.build(level, shape, k, wall, direction, random);
            SecretRoom.crumble(level, Stratum.of(k), wall);
            data.secret = wall.asLong();
            data.secretStratum = k | direction.get2DDataValue() << 3;
            data.secretUntil = System.currentTimeMillis() + SECRET_MILLIS;
            WARNED.remove(player.getUUID());
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.3f);
            int blocks = (int) Math.round(Math.sqrt(player.distanceToSqr(Vec3.atBottomCenterOf(wall))));
            tell(player, "Une zone secrete vient de s'ouvrir dans cette strate, vers le "
                    + cardinal(wall.getX() - player.getBlockX(), wall.getZ() - player.getBlockZ()) + ", a " + blocks
                    + (blocks > 1 ? " blocs" : " bloc") + " : un coffre t'attend, 20 minutes avant qu'elle se"
                    + " referme ! La boussole de salle t'y guide.", ChatFormatting.LIGHT_PURPLE);
            return;
        }
    }

    private static void secret(ServerLevel level, ServerPlayer player, FallendorData data, CaveShape shape, long now) {
        if (!data.hasSecret()) {
            return;
        }
        BlockPos wall = BlockPos.of(data.secret);
        int k = data.secretStratum & 7;
        Direction direction = Direction.from2DDataValue(data.secretStratum >> 3 & 3);
        if (now >= data.secretUntil) {
            SecretRoom.close(level, shape, k, wall, direction);
            data.secret = FallendorData.NO_SECRET;
            WARNED.remove(player.getUUID());
            tell(player, "La zone secrete s'est refermee.", ChatFormatting.GRAY);
            return;
        }
        if (data.secretUntil - now <= 60_000L && WARNED.add(player.getUUID())) {
            tell(player, "La zone secrete se referme dans une minute.", ChatFormatting.LIGHT_PURPLE);
        }
        if (player.distanceToSqr(wall.getX(), wall.getY(), wall.getZ()) < 48 * 48) {
            level.sendParticles(ParticleTypes.END_ROD, wall.getX() + 0.5d, wall.getY() + 1.0d, wall.getZ() + 0.5d, 3,
                    0.2d, 0.5d, 0.2d, 0.01d);
        }
    }

    /**
     * La boussole de salle de la V13 : l'entree de la zone secrete ouverte, pour qui est dans sa strate,
     * tant que son coffre n'est pas vide (un coffre d'un chunk decharge compte comme plein).
     */
    private static void guide(ServerLevel level, ServerPlayer player, FallendorData data, int stratum) {
        Vec3 target = null;
        BlockPos wall = data.hasSecret() ? BlockPos.of(data.secret) : null;
        // dans sa strate, ou tout pres de son entree (le couloir et la salle sortent de la caverne)
        if (wall != null && ((data.secretStratum & 7) == stratum
                || stratum < 0 && player.distanceToSqr(Vec3.atCenterOf(wall)) < 16.0d * 16.0d)) {
            BlockPos chest = SecretRoom.chest(wall, Direction.from2DDataValue(data.secretStratum >> 3 & 3));
            boolean emptied = level.isLoaded(chest) && level.getBlockEntity(chest) instanceof Container box
                    && box.isEmpty();
            if (!emptied) {
                target = Vec3.atBottomCenterOf(wall).add(0.0d, 1.0d, 0.0d);
            }
        }
        RoomGuide.guide(player, target);
    }

    private static String cardinal(int dx, int dz) {
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        String[] names = {"nord", "nord-est", "est", "sud-est", "sud", "sud-ouest", "ouest", "nord-ouest"};
        int index = (int) Math.floorMod(Math.round(angle / 45.0d), 8L);
        return names[index];
    }

    // -- Les creatures ----------------------------------------------------------------------------

    private static void creatures(ServerLevel level, ServerPlayer player, CaveShape shape, int k) {
        if (level.getDifficulty() == Difficulty.PEACEFUL || player.getRandom().nextInt(4) != 0) {
            return;
        }
        AABB area = player.getBoundingBox().inflate(40.0d, 24.0d, 40.0d);
        if (level.getEntitiesOfClass(Mob.class, area, Fallendor::creature).size() >= MOB_CAP) {
            return;
        }
        RandomSource random = player.getRandom();
        Stratum stratum = Stratum.of(k);
        Creature creature = stratum.creature(random);
        EntityType<? extends Mob> type = creature.type();
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0d;
            double distance = 10.0d + random.nextDouble() * 14.0d;
            int x = (int) Math.floor(player.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(player.getZ() + Math.sin(angle) * distance);
            if (shape.stratumAt(x, z) != k || shape.nearArrival(k, x, z)) {
                continue;
            }
            CaveShape.Col col = shape.probe(k, x, z);
            if (col.type != CaveShape.OPEN || !col.reach || col.lake) {
                continue;
            }
            int y = col.floor;
            if (!level.noCollision(type.getSpawnAABB(x + 0.5d, y, z + 0.5d))) {
                continue;
            }
            // Appelee comme dans les donjons : une apparition « naturelle » mettrait parfois le husk sur
            // un chameau, avec un passager.
            Mob mob = type.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (mob == null) {
                return;
            }
            BlockPos pos = new BlockPos(x, y, z);
            mob.snapTo(x + 0.5d, y, z + 0.5d, random.nextFloat() * 360.0f, 0.0f);
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.MOB_SUMMONED, null);
            equip(mob, creature, stratum);
            mob.addTag(MOB_TAG);
            level.addFreshEntity(mob);
            RpgSkins.playSpawn(mob);
            return;
        }
    }

    /**
     * Fait d'un monstre vanilla une creature de Paladium : les points de vie de son type dans les
     * donjons (15 % de plus a chaque strate), le colosse grossi et cuirasse, le trident du tireur de
     * Manelios, la resistance au feu dans la strate volcanique, son nom a la couleur de la strate,
     * son modele. Ni petit ni monture : le modele est celui d'un adulte a pied.
     */
    static void equip(Mob mob, Creature creature, Stratum stratum) {
        if (mob instanceof Zombie zombie) {
            zombie.setBaby(false);
        }
        mob.getPassengers().forEach(Entity::discard);
        if (mob.getVehicle() != null) {
            Entity vehicle = mob.getVehicle();
            mob.stopRiding();
            vehicle.discard();
        }
        MobKind kind = creature.kind();
        base(mob, Attributes.MAX_HEALTH, kind.health() * (1.0d + 0.15d * stratum.ordinal()));
        if (kind == MobKind.TANK) {
            base(mob, Attributes.SCALE, 1.35d);
            base(mob, Attributes.KNOCKBACK_RESISTANCE, 0.9d);
            base(mob, Attributes.ARMOR, 8.0d);
        }
        if (kind == MobKind.RANGED && creature.dungeon() == Dungeon.MANELIOS) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
            mob.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
        }
        if (stratum.hazard() == Stratum.Hazard.HEAT) {
            mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, MobEffectInstance.INFINITE_DURATION, 0,
                    false, false));
        }
        mob.setHealth(mob.getMaxHealth());
        mob.setCustomName(Component.literal(creature.name()).withColor(stratum.color() & 0xFFFFFF));
        RpgSkins.dressNatural(mob, creature.dungeon(), kind);
    }

    private static void base(Mob mob, Holder<Attribute> attribute, double value) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    /** Une creature des grottes. */
    public static boolean creature(Entity entity) {
        return entity.entityTags().contains(MOB_TAG);
    }

    /** Les creatures des grottes loin de tout joueur s'en vont. */
    private static void sweep(ServerLevel level) {
        List<Entity> gone = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (creature(entity) && level.getNearestPlayer(entity, 64.0d) == null) {
                gone.add(entity);
            }
        }
        gone.forEach(Entity::discard);
    }

    private static void discardCreatures(ServerLevel level, CaveShape shape) {
        List<Entity> gone = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (creature(entity) && shape.inSlot(entity.getX())) {
                gone.add(entity);
            }
        }
        gone.forEach(Entity::discard);
    }

    // -- Les autres systemes ----------------------------------------------------------------------

    /** L'XP de Mineur d'un bloc casse : le bareme fixe de la V13 dans les grottes, sinon {@code normal}. */
    public static double minerXp(Level level, BlockState state, double normal) {
        if (level.dimension() != DIMENSION) {
            return normal;
        }
        Resource resource = Resource.of(state);
        return resource == null ? normal : resource.xp();
    }

    /** L'XP de la pioche des dieux pour une ressource des grottes ; 0 ailleurs. */
    public static double godPickaxeXp(Level level, BlockState state) {
        if (level.dimension() != DIMENSION) {
            return 0.0d;
        }
        Resource resource = Resource.of(state);
        return resource == null ? 0.0d : resource.xp();
    }

    static void tell(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    static void bar(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(Component.literal(text).withStyle(color), true);
    }

    /** Le coffre d'une zone secrete, et la piece qui l'abrite. */
    static final class SecretRoom {

        private SecretRoom() {
        }

        /** Les cases de la piece : le couloir (2), puis la salle (5 x 5, 3 de haut). */
        private static List<BlockPos> inside(BlockPos wall, Direction direction) {
            List<BlockPos> cells = new ArrayList<>();
            Direction side = direction.getClockWise();
            for (int along = 0; along <= 1; along++) {
                for (int up = 0; up <= 1; up++) {
                    cells.add(wall.relative(direction, along).above(up));
                }
            }
            for (int along = 2; along <= 6; along++) {
                for (int across = -2; across <= 2; across++) {
                    for (int up = 0; up <= 2; up++) {
                        cells.add(wall.relative(direction, along).relative(side, across).above(up));
                    }
                }
            }
            return cells;
        }

        /** La gaine : une case de roche tout autour. */
        private static List<BlockPos> shell(BlockPos wall, Direction direction) {
            List<BlockPos> cells = new ArrayList<>();
            Direction side = direction.getClockWise();
            for (int along = 0; along <= 7; along++) {
                int reach = along <= 1 ? 1 : 3;
                int top = along <= 1 ? 2 : 3;
                for (int across = -reach; across <= reach; across++) {
                    for (int up = -1; up <= top; up++) {
                        cells.add(wall.relative(direction, along).relative(side, across).above(up));
                    }
                }
            }
            return cells;
        }

        static boolean fits(ServerLevel level, CaveShape shape, int k, BlockPos wall, Direction direction) {
            Stratum stratum = Stratum.of(k);
            Direction side = direction.getClockWise();
            for (int along = 0; along <= 7; along++) {
                int reach = along <= 1 ? 1 : 3;
                int top = along <= 1 ? 2 : 3;
                for (int across = -reach; across <= reach; across++) {
                    BlockPos column = wall.relative(direction, along).relative(side, across);
                    // l'entree touche la caverne ; la salle et sa gaine restent dans la roche
                    if (along >= 2 && shape.open(k, column.getX(), column.getZ())) {
                        return false;
                    }
                    if (Math.abs(column.getX() - shape.cx) <= CaveShape.SHEATH + 1
                            && (shape.inTunnel(k, column.getZ()) || k > 0 && shape.inTunnel(k - 1, column.getZ()))) {
                        return false;
                    }
                    for (int up = -1; up <= top; up++) {
                        BlockState state = level.getBlockState(column.above(up));
                        if (!state.isAir() && !stratum.isRock(state) && !state.is(Blocks.WATER)) {
                            return false;
                        }
                    }
                }
            }
            return true;
        }

        static void build(ServerLevel level, CaveShape shape, int k, BlockPos wall, Direction direction,
                          RandomSource random) {
            Stratum stratum = Stratum.of(k);
            List<BlockPos> inside = inside(wall, direction);
            Set<BlockPos> open = new HashSet<>(inside);
            for (BlockPos cell : shell(wall, direction)) {
                if (!open.contains(cell) && level.getBlockState(cell).isAir()
                        && !shape.open(k, cell.getX(), cell.getZ())) {
                    level.setBlock(cell, stratum.rock(random), Block.UPDATE_CLIENTS);
                }
            }
            for (BlockPos cell : inside) {
                level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            BlockPos light = wall.relative(direction, 4).above(3);
            level.setBlock(light, stratum.light(), Block.UPDATE_ALL);
            BlockPos chest = chest(wall, direction);
            level.setBlock(chest, DoHyFallendor.SECRET_CHEST.get().defaultBlockState()
                    .setValue(SecretChestBlock.FACING, direction.getOpposite()), Block.UPDATE_ALL);
            if (level.getBlockEntity(chest) instanceof SecretChestBlockEntity box) {
                List<ItemStack> loot = loot(k, random);
                for (int index = 0; index < loot.size() && index < box.getContainerSize(); index++) {
                    box.setItem(random.nextInt(box.getContainerSize()), loot.get(index));
                }
            }
        }

        /** Le coffre, au fond de la salle, face a l'entree. */
        static BlockPos chest(BlockPos wall, Direction direction) {
            return wall.relative(direction, 6);
        }

        /** Le mur s'effondre ({@code crumble} de la V13) : un fracas, et des eclats de sa roche. */
        static void crumble(ServerLevel level, Stratum stratum, BlockPos wall) {
            level.playSound(null, wall, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.7f, 1.25f);
            BlockState rock = stratum.rock(level.getRandom());
            for (int up = 0; up <= 1; up++) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, rock), wall.getX() + 0.5d,
                        wall.getY() + up + 0.5d, wall.getZ() + 0.5d, 24, 0.4d, 0.4d, 0.4d, 0.15d);
            }
            level.sendParticles(ParticleTypes.POOF, wall.getX() + 0.5d, wall.getY() + 1.0d, wall.getZ() + 0.5d, 8,
                    0.4d, 0.6d, 0.4d, 0.02d);
        }

        static void close(ServerLevel level, CaveShape shape, int k, BlockPos wall, Direction direction) {
            Stratum stratum = Stratum.of(k);
            RandomSource random = level.getRandom();
            // le coffre de la V13, ou celui du jeu d'une zone ouverte avant lui : vide, rien ne tombe
            if (level.getBlockEntity(chest(wall, direction)) instanceof Container box) {
                box.clearContent();
            }
            CaveBlocks blocks = new CaveBlocks(shape);
            for (BlockPos cell : inside(wall, direction)) {
                level.setBlock(cell, solid(blocks, k, cell, stratum, random), Block.UPDATE_CLIENTS);
            }
            BlockPos light = wall.relative(direction, 4).above(3);
            level.setBlock(light, solid(blocks, k, light, stratum, random), Block.UPDATE_CLIENTS);
        }

        /** La roche d'origine de la case, ou de la roche de la strate : la piece se referme sans trace. */
        private static BlockState solid(CaveBlocks blocks, int k, BlockPos cell, Stratum stratum,
                                        RandomSource random) {
            BlockState original = blocks.original(k, cell.getX(), cell.getY(), cell.getZ());
            return stratum.isRock(original) ? original : stratum.rock(random);
        }

        /** Le butin, plus riche en profondeur. */
        private static List<ItemStack> loot(int k, RandomSource random) {
            String[][] table = switch (Stratum.of(k)) {
                case PLAINE -> new String[][] {{"minecraft:iron_ingot", "4", "10"}, {"minecraft:gold_ingot", "2", "6"},
                        {"minecraft:redstone", "8", "16"}, {"palamod:xp_berry", "3", "8"},
                        {"palamod:amethyst_ingot", "1", "3"}, {"dohy:geode", "1", "2"}};
                case PIERRE -> new String[][] {{"palamod:amethyst_ingot", "3", "8"},
                        {"minecraft:gold_ingot", "4", "10"},
                        {"minecraft:emerald", "2", "5"}, {"dohy:geode", "1", "3"}, {"dohy:gas_filter", "2", "4"},
                        {"palamod:xp_berry", "4", "10"}};
                case TOXIQUE -> new String[][] {{"palamod:titane_ingot", "3", "8"}, {"minecraft:diamond", "2", "5"},
                        {"dohy:geode", "2", "4"}, {"dohy:gas_filter", "2", "4"}, {"dohy:oxygen_bottle", "1", "2"}};
                case AQUATIQUE -> new String[][] {{"palamod:paladium_ingot", "2", "6"}, {"minecraft:diamond", "3", "6"},
                        {"dohy:geode", "3", "5"}, {"dohy:oxygen_bottle", "2", "3"}, {"dohy:cooling_cell", "2", "4"}};
                case VOLCANIQUE -> new String[][] {{"palamod:paladium_ingot", "4", "8"},
                        {"palamod:green_paladium_ingot", "1", "3"}, {"palamod:findium", "1", "3"},
                        {"palamod:trixium", "1", "2"}, {"palamod:endium_fragment", "1", "2"},
                        {"dohy:cooling_cell", "4", "8"}, {"dohy:geode", "3", "6"}};
            };
            List<ItemStack> out = new ArrayList<>();
            for (String[] entry : table) {
                int low = Integer.parseInt(entry[1]);
                int high = Integer.parseInt(entry[2]);
                int count = low + random.nextInt(high - low + 1);
                if (entry[0].equals("dohy:geode")) {
                    // des geodes de la strate, chacune a sa rarete
                    java.util.Map<GeodeRarity, Integer> rolled = new java.util.EnumMap<>(GeodeRarity.class);
                    for (int index = 0; index < count; index++) {
                        rolled.merge(GeodeRarity.roll(k, random), 1, Integer::sum);
                    }
                    rolled.forEach((rarity, amount) -> out.add(GeodeItem.stamp(
                            new ItemStack(DoHyFallendor.geode(rarity), amount), k)));
                    continue;
                }
                BuiltInRegistries.ITEM.getOptional(Identifier.parse(entry[0]))
                        .ifPresent(item -> out.add(new ItemStack(item, count)));
            }
            return out;
        }
    }
}
