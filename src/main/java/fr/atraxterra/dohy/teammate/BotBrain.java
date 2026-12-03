package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.garrison.GarrisonSoldier;
import fr.atraxterra.dohy.mixin.FishingHookAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ce que pense le coequipier, a chaque tick, avant que le jeu ne le fasse bouger : d'abord se
 * defendre (et defendre son proprietaire), puis manger s'il a faim, puis son ordre. Il ne fait
 * qu'appuyer sur les touches d'un joueur (avancer, sauter, frapper, clic droit) : le reste est le
 * jeu, comme pour n'importe qui.
 */
final class BotBrain {

    /** Le repos apres un KO. */
    static final int REST_TICKS = 200;
    /** Un coup recu ou donne compte encore cinq secondes. */
    private static final int HURT_MEMORY = 100;
    /** Pres de son poste a ce point, il y est. */
    private static final double POST_SLACK = 1.2d;
    /** Le rayon de recolte et de rangement autour du poste. */
    private static final int FIELD = 8;

    private final BotPlayer bot;
    private final BotNavigator nav;

    private BotRecord record;
    private LivingEntity target;
    private int knockout;
    private final ArrayDeque<Long> knockouts = new ArrayDeque<>();
    /** Ou se relever apres un KO : on y va au tick suivant, pas au milieu du coup qui l'a fait tomber. */
    private Relocation relocation;
    private int eating;
    private int equipTimer;
    private int scanTimer;
    private List<BlockPos> crops = new ArrayList<>();
    private final Map<Long, Long> unreachable = new HashMap<>();
    private BlockPos chest;
    private int chestTimer;
    private boolean storing;
    private int storeTimer = 600;
    /** Une recolte tous les quatre ticks, comme une main qui va vite. */
    private int workCooldown;
    /** Recoltes depuis le dernier tour au coffre : le champ fini, il y porte la recolte. */
    private int sinceStore;
    private int castWait;
    private int castAge;
    private int teleportCooldown;
    private int lookTimer;
    private int talkCooldown;
    private long lastHungry = -100_000L;
    private long lastFull = -100_000L;
    private long lastRod = -100_000L;
    private long lastWeak = -100_000L;
    private int minuteTimer;

    private record Relocation(ServerLevel level, BlockPos pos) {
    }

    private record Spot(ServerLevel level, Vec3 pos) {
    }

    /** Proprietaire deconnecte pendant qu'il le suivait : l'endroit ou il l'a laisse, a garder. */
    private Spot holdPoint;

    BotBrain(BotPlayer bot) {
        this.bot = bot;
        this.nav = new BotNavigator(bot);
    }

    // -- Le tick ---------------------------------------------------------------------------------------

    void beforeTick() {
        MinecraftServer server = bot.level().getServer();
        record = PlayerBots.record(server, bot.getUUID());
        if (record == null) {
            return;
        }
        if (talkCooldown > 0) {
            talkCooldown--;
        }
        if (teleportCooldown > 0) {
            teleportCooldown--;
        }
        if (relocation != null) {
            Relocation to = relocation;
            relocation = null;
            bot.teleportTo(to.level(), to.pos().getX() + 0.5d, to.pos().getY(), to.pos().getZ() + 0.5d, Set.of(),
                    bot.getYRot(), 0.0f, false);
        }
        if (knockout > 0) {
            rest();
            return;
        }
        ServerPlayer owner = PlayerBots.ownerOnline(server, record);
        if (++equipTimer >= 100) {
            equipTimer = 0;
            BotGear.equip(bot);
        }
        if (eating > 0) {
            eating--;
            nav.stop();
            if (eating == 0 || !bot.isUsingItem()) {
                eating = 0;
                BotGear.holdWeapon(bot);
            }
            return;
        }
        LivingEntity foe = pickTarget(owner);
        if (foe != null) {
            fight(foe);
            nav.tick();
            return;
        }
        target = null;
        if (hungry() && eat()) {
            return;
        }
        switch (record.order()) {
            case FOLLOW -> follow(owner);
            case POST -> post();
            case GUARD -> guard(owner);
            case HARVEST -> harvest(owner);
        }
        nav.tick();
    }

    void afterTick() {
        if (++minuteTimer >= 1200) {
            minuteTimer = 0;
            PlayerBots.count(bot, BotStats::minute);
        }
    }

    // -- Les ordres --------------------------------------------------------------------------------------

    private void follow(ServerPlayer owner) {
        if (owner == null) {
            // proprietaire deconnecte : il garde l'endroit ou il l'a laisse, et y revient apres un combat
            if (holdPoint == null) {
                holdPoint = new Spot(bot.level(), bot.position());
            }
            if (reach(holdPoint, 2.0d)) {
                hold(null);
            }
            return;
        }
        holdPoint = null;
        if (owner.level() != bot.level()) {
            join(owner);
            return;
        }
        double distance = bot.distanceToSqr(owner);
        if (distance > 32.0d * 32.0d || (nav.failures() >= 3 && distance > 36.0d)) {
            join(owner);
            return;
        }
        if (distance > 3.5d * 3.5d) {
            nav.moveTo(owner.position(), 2.5d, distance > 64.0d);
            return;
        }
        hold(owner);
    }

    private void post() {
        Spot spot = spot();
        if (spot == null) {
            hold(null);
            return;
        }
        if (!reach(spot, POST_SLACK)) {
            return;
        }
        bot.setYRot(Mth.approachDegrees(bot.getYRot(), record.postYaw(), 20.0f));
        bot.setYHeadRot(bot.getYRot());
        switch (record.afk()) {
            case ATTACK -> afkAttack();
            case FISH -> afkFish();
            default -> bot.setXRot(Mth.approach(bot.getXRot(), 0.0f, 5.0f));
        }
    }

    private void guard(ServerPlayer owner) {
        Spot spot = spot();
        if (spot == null) {
            hold(owner);
            return;
        }
        if (reach(spot, 3.0d)) {
            hold(owner);
        }
    }

    private void harvest(ServerPlayer owner) {
        Spot spot = spot();
        if (spot == null) {
            hold(owner);
            return;
        }
        if (spot.level() != bot.level()) {
            reach(spot, POST_SLACK);
            return;
        }
        ServerLevel level = spot.level();
        BlockPos center = BlockPos.containing(spot.pos());
        if (storing || --storeTimer <= 0 && BotGear.hasLoot(bot) || BotGear.used(bot) >= 30) {
            if (!store(level, center)) {
                return;
            }
        }
        long now = level.getGameTime();
        if (--scanTimer <= 0) {
            scanTimer = 40;
            crops = BotWork.ripe(level, center, FIELD, 3);
            unreachable.values().removeIf(until -> until < now);
        }
        BlockPos crop = nearestCrop(level, now);
        if (crop == null) {
            if (!storing && sinceStore > 0 && BotGear.hasLoot(bot)) {
                storing = true;
            }
            if (storing) {
                if (store(level, center)) {
                    sinceStore = 0;
                }
                return;
            }
            sinceStore = 0;
            if (reach(spot, 3.0d)) {
                hold(owner);
            }
            return;
        }
        Vec3 middle = Vec3.atCenterOf(crop);
        if (bot.distanceToSqr(middle) > 3.5d * 3.5d) {
            nav.moveTo(middle, 2.0d, false);
            if (nav.failures() >= 2) {
                unreachable.put(crop.asLong(), now + 1200L);
                crops.remove(crop);
                nav.forgetFailures();
                nav.stop();
            }
            return;
        }
        nav.stop();
        bot.lookAt(EntityAnchorArgument.Anchor.EYES, middle);
        if (workCooldown > 0) {
            workCooldown--;
            return;
        }
        workCooldown = 3;
        int done = BotWork.harvest(bot, level, crop);
        crops.remove(crop);
        if (done > 0) {
            sinceStore += done;
            PlayerBots.count(bot, stats -> stats.harvest(done));
        }
    }

    private BlockPos nearestCrop(ServerLevel level, long now) {
        BlockPos best = null;
        double nearest = Double.MAX_VALUE;
        for (BlockPos pos : crops) {
            Long until = unreachable.get(pos.asLong());
            if (until != null && until > now) {
                continue;
            }
            double distance = bot.distanceToSqr(Vec3.atCenterOf(pos));
            if (distance < nearest && BotWork.isRipe(level, pos)) {
                nearest = distance;
                best = pos;
            }
        }
        return best;
    }

    /** Un tour au coffre ; vrai quand c'est fini (range, ou rien ou ranger). */
    private boolean store(ServerLevel level, BlockPos around) {
        if (chest == null || --chestTimer <= 0 || !BotWork.storage(level, chest)) {
            chest = BotWork.nearestStorage(level, around, FIELD);
            chestTimer = 200;
        }
        if (chest == null) {
            storing = false;
            storeTimer = 1200;
            long now = level.getGameTime();
            if (BotGear.used(bot) >= 30 && now - lastFull > 12_000L) {
                lastFull = now;
                say("Mon sac est plein et je ne trouve pas de coffre pres de mon poste.", true);
            }
            return true;
        }
        Vec3 middle = Vec3.atCenterOf(chest);
        if (bot.distanceToSqr(middle) > 3.5d * 3.5d) {
            storing = true;
            nav.moveTo(middle, 2.0d, false);
            if (nav.failures() >= 3) {
                storing = false;
                storeTimer = 1200;
                chest = null;
                nav.forgetFailures();
                return true;
            }
            return false;
        }
        nav.stop();
        bot.lookAt(EntityAnchorArgument.Anchor.EYES, middle);
        int moved = BotWork.store(bot, level, chest);
        if (moved > 0) {
            PlayerBots.count(bot, stats -> stats.store(moved));
        }
        storing = false;
        storeTimer = 2400;
        return true;
    }

    /** Ranger tout de suite (l'ordre « range ») : le coffre le plus proche de lui. */
    void storeNow() {
        storing = true;
        storeTimer = 0;
        chest = bot.level() instanceof ServerLevel level ? BotWork.nearestStorage(level, bot.blockPosition(), FIELD)
                : null;
        chestTimer = 200;
        if (chest == null) {
            storing = false;
            say("Je ne vois pas de coffre par ici.", true);
        }
    }

    /** Pendant un ordre qui n'utilise pas le poste, un tour au coffre demande se fait quand meme. */
    private boolean storingTrip() {
        if (!storing || !(bot.level() instanceof ServerLevel level)) {
            return false;
        }
        return !store(level, bot.blockPosition());
    }

    /** Rester la : regarder son proprietaire s'il est pres, sinon autour de lui. */
    private void hold(ServerPlayer owner) {
        if (storingTrip()) {
            return;
        }
        nav.stop();
        if (owner != null && owner.level() == bot.level() && bot.distanceToSqr(owner) < 100.0d) {
            bot.lookAt(EntityAnchorArgument.Anchor.EYES, owner.getEyePosition());
            return;
        }
        if (++lookTimer >= 80) {
            lookTimer = 0;
            float yaw = bot.getYRot() + (bot.getRandom().nextFloat() - 0.5f) * 120.0f;
            bot.setYRot(yaw);
            bot.setYHeadRot(yaw);
            bot.setXRot(0.0f);
        }
    }

    /** Va a son poste ; vrai quand il y est (a cette distance pres). */
    private boolean reach(Spot spot, double slack) {
        if (spot.level() != bot.level()) {
            relocateTo(spot.level(), BlockPos.containing(spot.pos()));
            return false;
        }
        double distance = bot.position().distanceToSqr(spot.pos());
        if (distance <= slack * slack) {
            nav.stop();
            return true;
        }
        if (distance > 48.0d * 48.0d || nav.failures() >= 3) {
            relocateTo(spot.level(), BlockPos.containing(spot.pos()));
            return false;
        }
        nav.moveTo(spot.pos(), Math.min(slack, 0.4d), distance > 100.0d);
        return false;
    }

    private Spot spot() {
        if (record.post().isEmpty()) {
            return null;
        }
        GlobalPos post = record.post().get();
        ServerLevel level = bot.level().getServer().getLevel(post.dimension());
        return level == null ? null : new Spot(level, Vec3.atBottomCenterOf(post.pos()));
    }

    /** Rejoindre son proprietaire d'un coup (trop loin, une autre dimension, un chemin introuvable). */
    private void join(ServerPlayer owner) {
        nav.stop();
        if (teleportCooldown > 0 || owner.isSpectator() || owner.isSleeping() || owner.isFallFlying()) {
            return;
        }
        // derriere lui, pas dans ses pieds
        BlockPos behind = owner.blockPosition().relative(owner.getDirection().getOpposite());
        BlockPos spot = BotWork.safeNear(owner.level(), behind, 2);
        if (spot == null) {
            return;
        }
        bot.teleportTo(owner.level(), spot.getX() + 0.5d, spot.getY(), spot.getZ() + 0.5d, Set.of(), owner.getYRot(),
                0.0f, false);
        nav.forgetFailures();
        teleportCooldown = 60;
    }

    private void relocateTo(ServerLevel level, BlockPos pos) {
        nav.stop();
        if (teleportCooldown > 0) {
            return;
        }
        BlockPos spot = BotWork.safeNear(level, pos, 3);
        if (spot == null) {
            spot = pos;
        }
        bot.teleportTo(level, spot.getX() + 0.5d, spot.getY(), spot.getZ() + 0.5d, Set.of(), record.postYaw(), 0.0f,
                false);
        nav.forgetFailures();
        teleportCooldown = 60;
    }

    // -- Le remplacant AFK ---------------------------------------------------------------------------------

    /** Frapper ce qui passe devant lui, a pleine recharge (une ferme a monstres). */
    private void afkAttack() {
        bot.setXRot(Mth.approach(bot.getXRot(), 0.0f, 5.0f));
        BotGear.holdWeapon(bot);
        if (bot.getAttackStrengthScale(0.5f) < 0.95f) {
            return;
        }
        double reach = bot.entityInteractionRange();
        Vec3 eyes = bot.getEyePosition();
        Vec3 look = bot.getLookAngle();
        LivingEntity best = null;
        double nearest = Double.MAX_VALUE;
        AABB box = bot.getBoundingBox().inflate(reach + 1.0d, 2.0d, reach + 1.0d);
        for (LivingEntity entity : bot.level().getEntitiesOfClass(LivingEntity.class, box,
                entity -> entity instanceof Enemy && entity.isAlive() && !friend(entity))) {
            Vec3 toward = entity.getBoundingBox().getCenter().subtract(eyes);
            double distance = toward.length();
            if (distance > reach + entity.getBbWidth() * 0.5d + 0.5d || toward.normalize().dot(look) < 0.5d) {
                continue;
            }
            if (distance < nearest) {
                nearest = distance;
                best = entity;
            }
        }
        if (best != null && bot.hasLineOfSight(best)) {
            bot.swing(InteractionHand.MAIN_HAND, true);
            bot.attack(best);
        }
    }

    /** Pecher : lancer, attendre que ca morde, ferrer, relancer. */
    private void afkFish() {
        bot.setXRot(Mth.approach(bot.getXRot(), 25.0f, 5.0f));
        int rod = BotGear.find(bot, stack -> stack.is(Items.FISHING_ROD));
        long now = bot.level().getGameTime();
        if (rod < 0) {
            if (now - lastRod > 12_000L) {
                lastRod = now;
                say("Il me faut une canne a peche dans mon sac.", true);
            }
            return;
        }
        int hand = BotGear.toHotbar(bot, rod, 7);
        if (bot.getInventory().getSelectedSlot() != hand) {
            BotGear.select(bot, hand);
            return;
        }
        ItemStack held = bot.getMainHandItem();
        FishingHook hook = bot.fishing;
        if (hook == null) {
            if (castWait > 0) {
                castWait--;
                return;
            }
            bot.gameMode.useItem(bot, bot.level(), held, InteractionHand.MAIN_HAND);
            bot.swing(InteractionHand.MAIN_HAND, true);
            castAge = 0;
            return;
        }
        castAge++;
        boolean bite = ((FishingHookAccessor) hook).dohy$nibble() > 0;
        if (bite || castAge > 1800) {
            bot.gameMode.useItem(bot, bot.level(), held, InteractionHand.MAIN_HAND);
            bot.swing(InteractionHand.MAIN_HAND, true);
            if (bite) {
                PlayerBots.count(bot, BotStats::fished);
            }
            castWait = 20;
        }
    }

    // -- Le combat -------------------------------------------------------------------------------------------

    /**
     * Qui frapper : celui qui vient de le frapper, ou de frapper son proprietaire (ou que son
     * proprietaire combat) ; sinon un monstre qui les vise, ou qui entre dans la zone qu'il garde.
     */
    private LivingEntity pickTarget(ServerPlayer owner) {
        BotOrder order = record.order();
        double radius = switch (order) {
            case FOLLOW -> owner == null ? 6.0d : 10.0d;
            case GUARD -> 12.0d;
            case HARVEST -> 8.0d;
            case POST -> 0.0d;
        };
        // une place a tenir (un poste, ou l'endroit ou le proprietaire l'a laisse) : il ne s'en eloigne
        // pas pour poursuivre ; en suivant son proprietaire connecte, pas de laisse
        Spot spot = order.usesPost() ? spot() : order == BotOrder.FOLLOW && owner == null ? holdPoint : null;
        Vec3 anchor = spot != null && spot.level() == bot.level() ? spot.pos() : null;
        double leash = Math.max(radius, 6.0d) + 8.0d;
        if (target != null && fightable(target) && bot.distanceToSqr(target) < 24.0d * 24.0d
                && leashed(target, anchor, leash)) {
            return target;
        }
        LivingEntity hitter = bot.getLastHurtByMob();
        if (fightable(hitter) && bot.tickCount - bot.getLastHurtByMobTimestamp() < HURT_MEMORY
                && hitter.distanceToSqr(bot) < 16.0d * 16.0d && leashed(hitter, anchor, leash)) {
            return hitter;
        }
        if (owner != null && owner.level() == bot.level() && order == BotOrder.FOLLOW) {
            LivingEntity attacker = owner.getLastHurtByMob();
            if (fightable(attacker) && owner.tickCount - owner.getLastHurtByMobTimestamp() < HURT_MEMORY
                    && attacker.distanceToSqr(bot) < 16.0d * 16.0d) {
                return attacker;
            }
            LivingEntity victim = owner.getLastHurtMob();
            if (fightable(victim) && victim instanceof Enemy
                    && owner.tickCount - owner.getLastHurtMobTimestamp() < HURT_MEMORY
                    && victim.distanceToSqr(bot) < 16.0d * 16.0d) {
                return victim;
            }
        }
        Vec3 center = anchor != null ? anchor : bot.position();
        double reach = Math.max(radius, 6.0d);
        AABB box = new AABB(center, center).inflate(reach, 4.0d, reach).minmax(bot.getBoundingBox().inflate(6.0d));
        Mob best = null;
        double nearest = Double.MAX_VALUE;
        for (Mob mob : bot.level().getEntitiesOfClass(Mob.class, box, mob -> mob instanceof Enemy)) {
            if (!fightable(mob) || !leashed(mob, anchor, leash)) {
                continue;
            }
            boolean threat = mob.getTarget() == bot || (owner != null && mob.getTarget() == owner);
            boolean inside = radius > 0.0d && mob.position().distanceToSqr(center) <= radius * radius;
            if ((mob instanceof NeutralMob && !threat) || (!threat && !inside)) {
                continue;
            }
            double distance = mob.distanceToSqr(bot);
            if (distance < nearest) {
                nearest = distance;
                best = mob;
            }
        }
        return best;
    }

    private static boolean leashed(LivingEntity entity, Vec3 anchor, double leash) {
        return anchor == null || entity.position().distanceToSqr(anchor) <= leash * leash;
    }

    private boolean fightable(LivingEntity entity) {
        return entity != null && entity != bot && entity.isAlive() && !entity.isRemoved()
                && entity.level() == bot.level() && !(entity instanceof Player) && !(entity instanceof ArmorStand)
                && !friend(entity);
    }

    /** Ceux qu'il ne frappe jamais : les animaux et soldats de son proprietaire, villageois, golems. */
    private boolean friend(LivingEntity entity) {
        if (entity instanceof AbstractVillager || entity instanceof IronGolem) {
            return true;
        }
        if (entity instanceof TamableAnimal tame && tame.isTame()) {
            LivingEntity master = tame.getOwner();
            return master != null && master.getUUID().equals(bot.owner());
        }
        return entity instanceof GarrisonSoldier soldier && bot.owner().equals(soldier.owner());
    }

    private void fight(LivingEntity foe) {
        target = foe;
        long now = bot.level().getGameTime();
        if (bot.getHealth() <= 6.0f) {
            if (eat()) {
                return;
            }
            if (now - lastWeak > 600L) {
                lastWeak = now;
                int hearts = Mth.ceil(bot.getHealth() / 2.0f);
                say(hearts <= 1 ? "Il ne me reste qu'un coeur !" : "Il ne me reste que " + hearts + " coeurs !", true);
            }
        }
        BotGear.holdWeapon(bot);
        double reach = Math.max(2.5d, bot.entityInteractionRange() - 0.2d);
        bot.lookAt(EntityAnchorArgument.Anchor.EYES, foe.getEyePosition());
        if (bot.distanceToSqr(foe) > reach * reach) {
            nav.moveTo(foe.position(), reach - 0.7d, true);
            return;
        }
        nav.stop();
        if (bot.getAttackStrengthScale(0.5f) >= 0.95f && bot.hasLineOfSight(foe)) {
            bot.swing(InteractionHand.MAIN_HAND, true);
            bot.attack(foe);
        }
    }

    // -- Manger ----------------------------------------------------------------------------------------------

    private boolean hungry() {
        int food = bot.getFoodData().getFoodLevel();
        return food < 14 || (bot.getHealth() < bot.getMaxHealth() - 2.0f && food < 18);
    }

    /** Manger, comme un joueur : la nourriture en main, clic droit maintenu. */
    boolean eat() {
        if (!bot.canEat(false)) {
            return false;
        }
        int slot = BotGear.food(bot);
        if (slot < 0) {
            long now = bot.level().getGameTime();
            if (now - lastHungry > 12_000L) {
                lastHungry = now;
                say("J'ai faim. Tu peux me donner a manger ?", true);
            }
            return false;
        }
        int hand = BotGear.toHotbar(bot, slot, 8);
        BotGear.select(bot, hand);
        ItemStack food = bot.getInventory().getItem(hand);
        bot.gameMode.useItem(bot, bot.level(), food, InteractionHand.MAIN_HAND);
        if (!bot.isUsingItem()) {
            BotGear.holdWeapon(bot);
            return false;
        }
        eating = food.getUseDuration(bot) + 4;
        nav.stop();
        return true;
    }

    // -- Le KO -----------------------------------------------------------------------------------------------

    /**
     * A zero point de vie : la ligne de mort habituelle (KO), dix secondes de repos, et il se releve
     * pres de son proprietaire (ou a son poste). Trois KO en cinq minutes : il se met a l'abri au
     * point de reapparition du monde et y attend.
     */
    void knockOut(DamageSource source) {
        bot.setHealth(bot.getMaxHealth());
        if (knockout > REST_TICKS - 20) {
            return;
        }
        MinecraftServer server = bot.level().getServer();
        bot.clearFire();
        bot.removeAllEffects();
        bot.setAirSupply(bot.getMaxAirSupply());
        bot.resetFallDistance();
        bot.setDeltaMovement(Vec3.ZERO);
        server.getPlayerList().broadcastSystemMessage(source.getLocalizedDeathMessage(bot).copy()
                .append(Component.literal(" (KO)").withStyle(ChatFormatting.GRAY)), false);
        PlayerBots.count(bot, BotStats::knockedOut);
        long now = bot.level().getGameTime();
        knockouts.addLast(now);
        while (!knockouts.isEmpty() && now - knockouts.peekFirst() > 6000L) {
            knockouts.removeFirst();
        }
        knockout = REST_TICKS;
        target = null;
        storing = false;
        eating = 0;
        nav.stop();
        bot.addEffect(new MobEffectInstance(MobEffects.REGENERATION, REST_TICKS, 1));
        bot.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, REST_TICKS + 100, 3));
        BotRecord current = record != null ? record : PlayerBots.record(server, bot.getUUID());
        ServerPlayer owner = current == null ? null : PlayerBots.ownerOnline(server, current);
        if (knockouts.size() >= 3) {
            knockouts.clear();
            BlockPos shelter = BotWork.worldSpawn(server);
            relocation = new Relocation(server.overworld(), shelter);
            PlayerBots.shelter(bot, GlobalPos.of(server.overworld().dimension(), shelter));
            say("Trois KO de suite : je me mets a l'abri au point de depart du monde.", true);
            return;
        }
        BlockPos spot = null;
        ServerLevel where = null;
        if (owner != null) {
            spot = BotWork.safeNear(owner.level(), owner.blockPosition(), 3);
            where = owner.level();
        } else if (current != null && current.post().isPresent()) {
            ServerLevel level = server.getLevel(current.post().get().dimension());
            if (level != null) {
                spot = BotWork.safeNear(level, current.post().get().pos(), 3);
                where = level;
            }
        }
        if (spot == null && bot.level() instanceof ServerLevel here && BotWork.standable(here, bot.blockPosition())) {
            spot = bot.blockPosition();
            where = here;
        }
        if (spot == null) {
            spot = BotWork.worldSpawn(server);
            where = server.overworld();
        }
        relocation = new Relocation(where, spot);
        say("Aie, je suis KO. Je me repose dix secondes.", true);
    }

    private void rest() {
        knockout--;
        nav.stop();
        bot.setXRot(Mth.approach(bot.getXRot(), 30.0f, 5.0f));
        if (knockout == 0) {
            say("Ca va mieux, je reprends.", false);
        }
    }

    boolean knockedOut() {
        return knockout > 0;
    }

    // -- La parole -------------------------------------------------------------------------------------------

    void say(String text, boolean important) {
        if (record != null && !record.talk()) {
            return;
        }
        if (!important && talkCooldown > 0) {
            return;
        }
        talkCooldown = 60;
        PlayerBots.say(bot, text);
    }

    /** Un nouvel ordre : on oublie la cible, le chemin et le tour au coffre en cours. */
    void reset() {
        target = null;
        holdPoint = null;
        storing = false;
        crops = new ArrayList<>();
        scanTimer = 0;
        nav.stop();
        nav.forgetFailures();
        teleportCooldown = 0;
    }
}
