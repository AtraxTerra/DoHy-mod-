package fr.atraxterra.dohy.teammate;

import fr.atraxterra.dohy.faction.garrison.GarrisonSoldier;
import fr.atraxterra.dohy.mixin.FishingHookAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Ce que pense le coequipier, a chaque tick, avant que le jeu ne le fasse bouger : d'abord se
 * defendre (et defendre son proprietaire), puis manger s'il a faim, puis une course s'il en a une
 * (se servir au coffre de ce qui lui manque, la boite a golem, apporter un objet a son proprietaire),
 * puis son ordre. Il ne fait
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
    /** Le bucheron (son ordre « bucheron ») : l'arbre en cours, les pousses a replanter. */
    private BotLumber lumber;
    /** Le mineur (son ordre « mineur ») : les galeries arretees, le filon en cours. */
    private BotMiner miner;
    /** Le chantier (son ordre « chantier ») : la zone de l'outil, creusee ou batie. */
    private BotSite site;
    private LivingEntity target;
    /** En l'air pour un coup critique : les ticks qu'il reste pour frapper en retombant. */
    private int critTimer;
    /** Il vient de frapper un creeper : il recule pendant ces ticks. */
    private int retreat;
    /** La meche du creeper combattu, comme le jeu la compte (trente ticks : il explose). */
    private int swellTicks;
    /** Le creeper dont on compte la meche. */
    private int swellId = -1;
    /** Un tireur vient de bander son arc : bouclier leve encore ces ticks (la fleche vole). */
    private int shieldHold;
    /** Son bouclier est leve. */
    private boolean shieldUp;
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
    private long lastFull = -100_000L;
    private long lastWeak = -100_000L;
    private int minuteTimer;
    /** Une course en cours (se ravitailler au coffre, la boite a golem) : elle passe avant son ordre. */
    private BotErrand errand;
    /** La discussion : ses reponses, le fil des derniers echanges. */
    private final BotTalk talk;
    /** Ce qu'il dit de lui-meme. */
    private final BotRemarks remarks;
    private int remarkTimer;
    /** Sa memoire : des lieux, des notes, des rappels. */
    private final BotMemory memory;
    /** Il repond en prive a ce joueur (un message prive, son menu) plutot que dans le chat. */
    private ServerPlayer whisperTo;
    /** Le prochain coup d'oeil a ce qui lui manque. */
    private int supplyTimer = 100;
    /** La graine qui lui a manque pour replanter (sa recolte). */
    private Item missingSeed;
    /** Ce que les coffres n'avaient pas : il n'y regarde de nouveau qu'apres ce tick. */
    private final Map<BotSupply.Need, Long> nextTry = new EnumMap<>(BotSupply.Need.class);
    /** Le dernier « il n'y en a pas dans les coffres », par besoin (toutes les dix minutes au plus). */
    private final Map<BotSupply.Need, Long> told = new EnumMap<>(BotSupply.Need.class);
    /** « Je n'ai plus d'arme » est dit : pas de nouveau avant qu'il en ait une. */
    private boolean unarmedTold;
    /** Le prochain coup d'oeil a un lit, son proprietaire couche. */
    private int bedTimer;
    /** Le prochain coup d'oeil a la boite a golem de son proprietaire (toutes les trente secondes). */
    private int golemTimer = 300;
    /** Le geste en cours : s'accroupir deux fois (bonjour, comme les joueurs), en ticks restants. */
    private int gesture;
    /** Ce qui cuit au four : il reviendra le chercher. */
    private final List<BotSmelt.Job> ovens = new ArrayList<>();
    private int ovenTimer = 100;
    /** Les machines qu'il surveille (« previens-moi quand c'est pret »), et la derniere qu'il a touchee. */
    private final List<BotWatch.Job> watches = new ArrayList<>();
    private int watchTimer = 60;
    private GlobalPos lastHolder;
    /** Le prochain coup d'oeil aux affaires qu'il garde pour son proprietaire (toutes les cinq secondes). */
    private int keepTimer = 100;
    /** La ou son proprietaire est tombe la derniere fois, et ses affaires : « va chercher mes affaires ». */
    private Death lastDeath;

    private record Death(ServerLevel level, BlockPos spot, Set<UUID> items, long at) {
    }
    /** Le dernier « plus de croquettes nulle part » (toutes les trente minutes au plus). */
    private long noCroquettes = -100_000L;

    private record Relocation(ServerLevel level, BlockPos pos) {
    }

    private record Spot(ServerLevel level, Vec3 pos) {
    }

    /** Proprietaire deconnecte pendant qu'il le suivait : l'endroit ou il l'a laisse, a garder. */
    private Spot holdPoint;
    /** Il voyage avec son proprietaire (le meme bateau) : il descendra quand il descendra. */
    private boolean rideTogether;
    /** La suite de ce qu'on lui a demande (« ... puis ... ») : une chose apres l'autre. */
    private final ArrayDeque<Later> later = new ArrayDeque<>();
    /** Les ticks ou la suite attend qu'il ait fini (au plus une demi-minute). */
    private int laterAge;
    private int laterWait;
    /** Une chose de la suite se lance : l'ordre qu'elle donne ne vide pas le reste de la suite. */
    private boolean doingLater;

    /** Une chose a faire ensuite : quoi, ce que son proprietaire regardait en le disant, ses mots. */
    private record Later(Runnable action, BotPoint.Gaze gaze, String label) {
    }
    /** Le prochain essai pour monter dans le bateau de son proprietaire (il le suit). */
    private int boardTimer;
    /** Le prochain coup d'oeil a ce qu'il y a de precieux autour de lui (toutes les cinq secondes). */
    private int sightTimer = 60;
    /** Les filons qu'on lui a dit d'oublier : il ne les reprend pas en les revoyant (jusqu'a sa reconnexion). */
    private final List<BotMind.Sight> ignoredSights = new ArrayList<>();
    /** Ce dont on vient de parler : ce qu'il vient de prendre ou de mettre (« mets-le », « apporte-le-moi »). */
    private Map<Item, Integer> recent = Map.of();
    /** Le but de son ordre (« coupe 32 buches », « peche 10 minutes ») ; null : il travaille sans fin. */
    private BotGoal goal;
    private int goalTimer;

    BotBrain(BotPlayer bot) {
        this.bot = bot;
        this.talk = new BotTalk(bot);
        this.remarks = new BotRemarks(bot);
        this.memory = new BotMemory(bot);
        this.nav = new BotNavigator(bot);
        this.lumber = new BotLumber(bot);
        this.miner = new BotMiner(bot);
        this.site = new BotSite(bot);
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
            leaveSeat();
            bot.teleportTo(to.level(), to.pos().getX() + 0.5d, to.pos().getY(), to.pos().getZ() + 0.5d, Set.of(),
                    bot.getYRot(), 0.0f, false);
        }
        if (knockout > 0) {
            rest();
            return;
        }
        ServerPlayer owner = PlayerBots.ownerOnline(server, record);
        crouch(owner);
        if (bot.isSleeping()) {
            // il dort a cote de son proprietaire : il se leve avec lui
            nav.stop();
            if (owner == null || !owner.isSleeping() || owner.level() != bot.level()) {
                bot.stopSleepInBed(false, true);
            }
            return;
        }
        if (++equipTimer >= 100) {
            equipTimer = 0;
            BotGear.equip(bot);
            if (unarmedTold && BotGear.armed(bot)) {
                unarmedTold = false;
            }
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
        critTimer = 0;
        retreat = 0;
        swellTicks = 0;
        shieldHold = 0;
        guard(false);
        if (hungry() && eat()) {
            return;
        }
        // assis dans un bateau ou un wagonnet : il y reste (ou en descend), sans marcher
        if (bot.isPassenger() && errand == null && seated(owner)) {
            return;
        }
        if (owner == null || !owner.isSleeping()) {
            // debout : il regardera tout de suite quand son proprietaire se couchera (seul joueur, la
            // nuit passe en cinq secondes)
            bedTimer = 0;
        } else if (errand == null && owner.level() == bot.level() && bot.distanceToSqr(owner) < 48.0d * 48.0d
                && --bedTimer <= 0) {
            // son proprietaire s'est couche : un lit libre pres de lui, s'il y en a un
            bedTimer = 200;
            errand = bot.level() instanceof ServerLevel level ? BotBed.plan(bot, level) : null;
        }
        if (errand == null && --supplyTimer <= 0) {
            supplyTimer = 200;
            errand = supply(false);
        }
        if (errand == null && !watches.isEmpty() && --watchTimer <= 0) {
            // ce qu'une machine surveillee a produit : il le dit, ou va le chercher
            watchTimer = 60;
            errand = watchReady();
        }
        if (errand == null && --ovenTimer <= 0) {
            // ce qui a cuit : il va le chercher
            ovenTimer = 100;
            errand = ovenReady();
        }
        if (errand == null && --keepTimer <= 0) {
            // ses affaires, ramassees la ou il est tombe : il les rend des que son proprietaire est la
            keepTimer = 100;
            errand = giveBack();
        }
        if (errand == null && --golemTimer <= 0) {
            golemTimer = 600;
            errand = golemBox(false);
        }
        if (errand != null) {
            if (errand.valid() && errand.step(this)) {
                nav.tick();
                return;
            }
            endErrand();
        }
        if (nextLater(owner)) {
            nav.tick();
            return;
        }
        switch (record.order()) {
            case FOLLOW -> follow(owner);
            case POST -> post();
            case GUARD -> guard(owner);
            case HARVEST -> harvest(owner);
            case LUMBER -> lumber(owner);
            case MINE -> mine(owner);
            case SITE -> site(owner);
        }
        nav.tick();
    }

    void afterTick() {
        if (++sightTimer >= 100 && record != null && knockout == 0 && !bot.isSleeping()) {
            sightTimer = 0;
            BotSights.look(this, bot, record, PlayerBots.ownerOnline(bot.level().getServer(), record));
        }
        if (++remarkTimer >= 20 && record != null) {
            remarkTimer = 0;
            ServerPlayer owner = PlayerBots.ownerOnline(bot.level().getServer(), record);
            remarks.tick(this, record, owner);
            memory.tick(this, record, owner);
        }
        if (goal != null && ++goalTimer >= 10 && record != null && knockout == 0) {
            goalTimer = 0;
            if (goal.tick(bot, bot.level().getGameTime())) {
                finishGoal(false);
            }
        }
        if (++minuteTimer >= 1200) {
            minuteTimer = 0;
            PlayerBots.count(bot, BotStats::minute);
            // jamais d'insomnie : un remplacant AFK qui attirerait les phantoms a son poste serait mis KO
            bot.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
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
        if (boardTimer > 0) {
            boardTimer--;
        }
        // son proprietaire monte dans un bateau ou il reste une place : il monte avec lui (avant de le
        // rejoindre d'un coup : sur l'eau, il n'y a pas ou poser les pieds)
        if (owner.getVehicle() instanceof AbstractBoat boat && BotPoint.free(boat) && distance < 10.0d * 10.0d
                && boardTimer <= 0 && bot.level() instanceof ServerLevel level) {
            boardTimer = 200;
            errand = new BotRide(bot, level, boat, true);
            say(talk.pick("boardWith", "J'embarque avec toi !", "Attends-moi, je monte !",
                    "Une place pour moi ? J'arrive !"), true);
            return;
        }
        if (distance > 32.0d * 32.0d || (nav.failures() >= 3 && distance > 36.0d)) {
            join(owner);
            return;
        }
        // pres de lui : il s'arrete, sauf s'il n'est pas a sa hauteur alors qu'un chemin y mene (en haut
        // de l'echelle), ou s'il y est encore pendu (s'arreter la, il la lacherait)
        boolean apart = Math.abs(bot.getY() - owner.getY()) > 1.5d && nav.failures() == 0;
        if (distance > 3.5d * 3.5d || apart || nav.climbing()) {
            if (!nav.moveTo(owner.position(), 2.5d, distance > 64.0d)) {
                return;
            }
        }
        hold(owner);
    }

    private void post() {
        Spot spot = spot();
        if (spot == null) {
            hold(null);
            return;
        }
        if (spot.level() == bot.level() && autoStore()) {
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
        if (spot.level() == bot.level() && autoStore()) {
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
            if (stalledGoal()) {
                return;
            }
            // avec un but (« recolte 64 ble »), il garde tout sur lui jusqu'au compte
            if (!storing && sinceStore > 0 && BotGear.hasLoot(bot) && goal == null) {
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

    /**
     * Le bucheron : les arbres autour de sa place, puis le bois au coffre le plus proche quand il n'y
     * a plus rien a abattre (ou que son sac se remplit).
     */
    private void lumber(ServerPlayer owner) {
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
        if (storing || BotGear.used(bot) >= 30 && BotGear.hasLoot(bot)) {
            if (!store(level, center)) {
                return;
            }
            lumber.stored();
        }
        if (lumber.tick(this, level, center)) {
            return;
        }
        if (stalledGoal()) {
            return;
        }
        // avec un but (« coupe 32 buches »), il garde tout sur lui jusqu'au compte
        if (lumber.cut() > 0 && BotGear.hasLoot(bot) && goal == null) {
            storing = true;
            return;
        }
        if (reach(spot, 3.0d)) {
            hold(owner);
        }
    }

    /**
     * Le mineur : sa mine part de sa place, dans le sens ou regardait son proprietaire ; le butin au
     * coffre le plus proche de l'entree quand son sac se remplit, et a la fin.
     */
    private void mine(ServerPlayer owner) {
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
        BlockPos post = BlockPos.containing(spot.pos());
        if (storing || BotGear.used(bot) >= 30 && BotGear.hasLoot(bot)) {
            if (!store(level, post)) {
                return;
            }
        }
        if (BotGear.find(bot, stack -> stack.is(ItemTags.PICKAXES) && !BotGear.worn(stack)) < 0) {
            // sans pioche, la pierre ne donne rien : il en cherche une au coffre (et le dit s'il n'y en a pas)
            supplyTimer = Math.min(supplyTimer, 20);
            if (reach(spot, 2.0d)) {
                hold(owner);
            }
            return;
        }
        if (miner.tick(this, level, post, Direction.fromYRot(record.postYaw()))) {
            return;
        }
        if (stalledGoal()) {
            return;
        }
        if (BotGear.hasLoot(bot) && goal == null) {
            storing = true;
            return;
        }
        if (reach(spot, 2.0d)) {
            hold(owner);
        }
    }

    /**
     * Le chantier : la zone de l'outil de chantier, creusee ou batie ; le butin au coffre le plus proche
     * du chantier quand son sac se remplit, et a la fin (comme le mineur). Fini, il le dit et revient te
     * suivre (la suite de ce qu'on lui a demande reste a faire).
     */
    private void site(ServerPlayer owner) {
        SiteJob job = record.mind().site().orElse(null);
        ServerLevel level = job == null ? null : BotSite.level(bot.level().getServer(), job);
        if (job == null || level == null) {
            finishSite(null);
            return;
        }
        site.load(job, level);
        if (bot.level() != level) {
            relocateTo(level, job.center().above());
            return;
        }
        int radius = Math.max(job.width(), job.length()) / 2 + 12;
        if (storing || BotGear.used(bot) >= 30 && BotGear.hasLoot(bot)) {
            if (!store(level, job.center(), radius, true)) {
                return;
            }
        }
        if (site.tick(this, level) != BotSite.Result.DONE) {
            return;
        }
        // fini : le butin au coffre d'abord, comme le mineur a la fin de sa mine
        if (!site.stored() && BotGear.hasLoot(bot)) {
            site.markStored();
            storing = true;
            return;
        }
        finishSite(site.summary());
    }

    /** Le chantier fini (ou disparu) : il le dit, l'oublie, et revient te suivre. */
    private void finishSite(Component text) {
        if (text != null) {
            say(text, true);
        }
        MinecraftServer server = bot.level().getServer();
        float yaw = bot.getYRot();
        doingLater = true;
        try {
            PlayerBots.update(server, record.id(), saved -> saved.withOrder(BotOrder.FOLLOW, Optional.empty(), yaw,
                    AfkAction.NONE).withMind(saved.mind().withSite(Optional.empty())));
            refresh();
            reset();
        } finally {
            doingLater = false;
        }
        soon();
    }

    /** Le chantier en cours (pour le ravitaillement : une pioche qui manque). */
    BotSite site() {
        return site;
    }

    /** « Tu fais quoi ? » pendant un chantier. */
    Component siteDoing() {
        return site.doing();
    }

    /** « 120 blocs sur 288 » : ou en est le chantier. */
    String siteProgress() {
        return site.progress();
    }

    /** Le bloc qu'il pose a son chantier : il le garde sur lui (l'air sans chantier a batir). */
    Item siteMaterial() {
        return record != null && record.order() == BotOrder.SITE ? site.material() : Items.AIR;
    }

    /** Un coup d'oeil tout de suite a ce qui lui manque (une pioche pour le chantier). */
    void wantSupply() {
        supplyTimer = Math.min(supplyTimer, 20);
    }

    /** Une course a faire avant de reprendre son ordre (aller chercher des blocs pour le chantier). */
    void begin(BotErrand trip) {
        start(trip);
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
        return store(level, around, FIELD, false);
    }

    /**
     * Un tour au coffre le plus proche de ce point, dans ce rayon. Pour un chantier, sans chemin jusqu'au
     * coffre (le fond d'un trou), il en sort d'un coup, comme pour rejoindre son poste.
     */
    private boolean store(ServerLevel level, BlockPos around, int radius, boolean site) {
        if (chest == null || --chestTimer <= 0 || !BotWork.storage(level, chest)) {
            chest = site ? siteChest(level, around, radius) : BotWork.nearestStorage(bot, level, around, radius);
            chestTimer = 200;
        }
        if (chest == null) {
            storing = false;
            storeTimer = 1200;
            long now = level.getGameTime();
            if (BotGear.used(bot) >= 30 && now - lastFull > 12_000L) {
                lastFull = now;
                say(site ? "Mon sac est plein et je ne trouve pas de coffre pres du chantier."
                        : "Mon sac est plein et je ne trouve pas de coffre pres de mon poste.", true);
            }
            return true;
        }
        Vec3 middle = Vec3.atCenterOf(chest);
        if (bot.distanceToSqr(middle) > 3.5d * 3.5d) {
            storing = true;
            nav.moveTo(middle, 2.0d, false);
            if (nav.failures() >= 3) {
                nav.forgetFailures();
                if (site) {
                    relocateTo(level, chest);
                    return false;
                }
                storing = false;
                storeTimer = 1200;
                chest = null;
                return true;
            }
            return false;
        }
        nav.stop();
        bot.lookAt(EntityAnchorArgument.Anchor.EYES, middle);
        // le couvercle se leve le temps de ranger, puis retombe
        BotChests.open(bot, level, chest);
        int moved = BotWork.store(bot, level, chest);
        BotChests.close(bot);
        if (moved > 0) {
            PlayerBots.count(bot, stats -> stats.store(moved));
        }
        storing = false;
        storeTimer = 2400;
        return true;
    }

    /**
     * A son poste (ou dans le coin qu'il garde), le sac presque plein (la peche, le butin) : un tour
     * au coffre le plus proche. Vrai pendant le tour.
     */
    private boolean autoStore() {
        if (!storing && BotGear.used(bot) >= 30 && BotGear.hasLoot(bot) && --storeTimer <= 0) {
            storing = true;
        }
        return storingTrip();
    }

    /**
     * Le coffre du chantier : le plus proche de la zone, hors de la zone d'abord (un coffre laisse au
     * milieu de ce qu'il creuse n'est pas la ou son proprietaire range).
     */
    private BlockPos siteChest(ServerLevel level, BlockPos around, int radius) {
        SiteJob job = site.job();
        BlockPos inside = null;
        for (BlockPos found : BotChests.around(bot, level, around, radius, 4)) {
            if (BotHands.sorted(level.getBlockState(found))) {
                continue;
            }
            if (job != null && job.contains(found)) {
                inside = inside == null ? found : inside;
                continue;
            }
            return found;
        }
        return inside;
    }

    /** Ranger tout de suite (l'ordre « range ») : le coffre le plus proche de lui. */
    void storeNow() {
        storing = true;
        storeTimer = 0;
        chest = bot.level() instanceof ServerLevel level
                ? BotWork.nearestStorage(bot, level, bot.blockPosition(), FIELD) : null;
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
        // encore pendu a l'echelle : pas arrive (il la lacherait)
        if (distance <= slack * slack && !nav.climbing()) {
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
        leaveSeat();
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
        leaveSeat();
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
        if (rod < 0) {
            // il va en chercher une au coffre (et dit s'il n'y en a pas)
            supplyTimer = Math.min(supplyTimer, 20);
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
            case HARVEST, LUMBER -> 8.0d;
            case MINE -> 5.0d;
            case SITE -> 6.0d;
            case POST -> 0.0d;
        };
        // une place a tenir (un poste, ou l'endroit ou le proprietaire l'a laisse) : il ne s'en eloigne
        // pas pour poursuivre ; en suivant son proprietaire connecte, pas de laisse
        // un chantier n'a pas de laisse : la zone peut etre loin de l'endroit ou l'ordre a ete donne
        Spot spot = order == BotOrder.SITE ? null : order.usesPost() ? spot()
                : order == BotOrder.FOLLOW && owner == null ? holdPoint : null;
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
        if (foe instanceof Creeper creeper) {
            // il ne le regarde pas toujours : pour s'enfuir, il lui tourne le dos
            fightCreeper(creeper);
            return;
        }
        face(foe);
        double distance = bot.distanceToSqr(foe);
        if (!inReach(foe, 0.0d)) {
            critTimer = 0;
            // un tireur qui bande son arc depuis un moment (il tire a vingt ticks) : bouclier leve
            // juste avant le tir, face a lui, et un peu apres (la fleche vole) ; le reste du temps
            // il court vers lui (bouclier leve, on marche au pas)
            if (foe instanceof RangedAttackMob && foe.isUsingItem() && foe.getTicksUsingItem() >= 12
                    && distance > 16.0d) {
                shieldHold = 12;
            }
            if (shieldHold > 0) {
                shieldHold--;
                guard(true);
                if (shieldUp) {
                    nav.stop();
                    return;
                }
            } else {
                guard(false);
            }
            nav.moveTo(foe.position(), 1.8d, true);
            return;
        }
        shieldHold = 0;
        guard(false);
        nav.stop();
        strike(foe);
    }

    /** Le regarder, la tete aussi : le bouclier pare du cote ou regarde la tete (c'est elle que le jeu lit). */
    private void face(Entity foe) {
        bot.lookAt(EntityAnchorArgument.Anchor.EYES, foe.getEyePosition());
        bot.setYHeadRot(bot.getYRot());
    }

    /**
     * A portee de coup, comme un joueur : de ses yeux au plus pres du monstre (sa boite, pas son
     * centre : trois blocs pour un joueur), moins {@code margin}.
     */
    private boolean inReach(Entity foe, double margin) {
        double reach = bot.entityInteractionRange() - 0.1d - margin;
        return foe.getBoundingBox().distanceToSqr(bot.getEyePosition()) <= reach * reach;
    }

    /**
     * Frapper a pleine recharge, en coup critique quand il le peut : comme un joueur, il saute et
     * frappe en retombant (la regle du jeu : en chute, recharge pleine, sans sprint, hors de l'eau,
     * ni echelle ni monture) ; une fois et demie les degats de l'arme.
     */
    private void strike(LivingEntity foe) {
        boolean ready = bot.getAttackStrengthScale(0.5f) >= 0.95f && bot.hasLineOfSight(foe);
        if (critTimer > 0) {
            critTimer--;
            bot.setJumping(false);
            // le jeu ne compte un coup critique qu'une fois la chute commencee (hauteur de chute > 0)
            boolean falling = !bot.onGround() && bot.fallDistance > 0.0d;
            if (ready && (falling || critTimer == 0 || bot.onGround() && critTimer < 8)) {
                // en retombant ; ou la fenetre est passee (un plafond, un bloc) : un coup normal
                hit(foe);
                critTimer = 0;
            }
            return;
        }
        if (!ready) {
            return;
        }
        // le saut : pas devant un tireur (il recule pendant qu'on est en l'air) ; un monstre qui vient
        // au contact, lui, reste a portee
        if (canJump() && !(foe instanceof RangedAttackMob)) {
            bot.setSprinting(false);
            bot.setJumping(true);
            critTimer = 12;
            return;
        }
        hit(foe);
    }

    /** Sauter pour un coup critique : au sol, hors de l'eau et de la lave, sans echelle ni plafond bas. */
    private boolean canJump() {
        if (!bot.onGround() || bot.isInWater() || bot.isInLava() || bot.onClimbable() || bot.isPassenger()
                || bot.hasEffect(MobEffects.SLOW_FALLING) || bot.hasEffect(MobEffects.LEVITATION)) {
            return false;
        }
        BlockPos head = bot.blockPosition().above(2);
        return bot.level().getBlockState(head).getCollisionShape(bot.level(), head).isEmpty();
    }

    private void hit(LivingEntity foe) {
        bot.setSprinting(false);
        if (bot.isUsingItem()) {
            bot.releaseUsingItem();
        }
        bot.swing(InteractionHand.MAIN_HAND, true);
        bot.attack(foe);
    }

    /**
     * Le creeper, comme un joueur prudent : il gonfle a trois blocs de sa cible, ne se calme
     * qu'au-dela de sept, et sa meche (trente ticks) ne redescend que d'un tick par tick. Frapper
     * en courant des qu'il commence a gonfler (le coup le repousse loin), puis s'eloigner en
     * courant au-dela de sept blocs, bouclier baisse (leve, on marche au pas), et attendre que la
     * meche soit retombee avant d'y retourner ; trop tard pour fuir, face a lui, bouclier leve :
     * il arrete le souffle.
     */
    private void fightCreeper(Creeper creeper) {
        critTimer = 0;
        double distance = Math.sqrt(bot.distanceToSqr(creeper));
        boolean swelling = creeper.getSwellDir() > 0 || creeper.isIgnited();
        if (creeper.getId() != swellId) {
            swellId = creeper.getId();
            swellTicks = 0;
        }
        swellTicks = Math.max(0, Math.min(30, swellTicks + (swelling ? 1 : -1)));
        boolean ready = bot.getAttackStrengthScale(0.5f) >= 0.95f && bot.hasLineOfSight(creeper);
        if (retreat == 0 && inReach(creeper, 0.0d) && ready && swellTicks < 6) {
            face(creeper);
            guard(false);
            nav.stop();
            if (bot.isUsingItem()) {
                bot.releaseUsingItem();
            }
            // le coup en courant repousse plus loin (la regle du jeu) : le pas d'elan d'un joueur
            bot.setSprinting(bot.getFoodData().getFoodLevel() > 6);
            bot.swing(InteractionHand.MAIN_HAND, true);
            bot.attack(creeper);
            retreat = 30;
            return;
        }
        if (swelling || retreat > 0 || swellTicks > 0) {
            if (retreat > 0) {
                retreat--;
            }
            if (distance < 7.5d) {
                if (swelling && swellTicks >= 22 && distance < 5.0d) {
                    nav.stop();
                    face(creeper);
                    guard(true);
                    return;
                }
                guard(false);
                Vec3 away = bot.position().subtract(creeper.position()).multiply(1.0d, 0.0d, 1.0d);
                if (away.lengthSqr() < 1.0e-4d) {
                    away = bot.getLookAngle().reverse().multiply(1.0d, 0.0d, 1.0d);
                }
                nav.moveTo(bot.position().add(away.normalize().scale(9.0d)), 1.0d, true);
                return;
            }
            retreat = 0;
            guard(false);
            nav.stop();
            face(creeper);
            return;
        }
        guard(false);
        face(creeper);
        nav.moveTo(creeper.position(), 1.8d, true);
    }

    /** Le bouclier (dans la seconde main) leve ou baisse, comme un clic droit tenu. */
    private void guard(boolean up) {
        // leve ou non, on le lit dans ses mains (manger, un coup, ont pu le baisser entre-temps)
        boolean raised = bot.isUsingItem() && bot.getUsedItemHand() == InteractionHand.OFF_HAND;
        if (up) {
            ItemStack shield = bot.getOffhandItem();
            if (!raised && !bot.isUsingItem() && shield.has(DataComponents.BLOCKS_ATTACKS)) {
                bot.gameMode.useItem(bot, bot.level(), shield, InteractionHand.OFF_HAND);
            }
            shieldUp = bot.isUsingItem() && bot.getUsedItemHand() == InteractionHand.OFF_HAND;
            return;
        }
        shieldUp = false;
        if (raised) {
            bot.releaseUsingItem();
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
            // rien sur lui : il va voir au coffre ; s'il n'y a rien non plus, il le dit
            long now = bot.level().getGameTime();
            if (nextTry.getOrDefault(BotSupply.Need.FOOD, 0L) <= now) {
                supplyTimer = Math.min(supplyTimer, 1);
            } else {
                lacking(BotSupply.Need.FOOD, now, false);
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
        cancelErrand();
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
        say(Component.literal(text), important);
    }

    /**
     * Une phrase avec des noms d'objets : chacun les lit dans sa langue. En prive (on lui a parle en
     * prive, ou depuis son menu), elle va seulement a son proprietaire, meme s'il se tait dans le chat.
     */
    void say(Component text, boolean important) {
        if (whisperTo != null) {
            talk.said(text);
            whisperTo.sendSystemMessage(Component.translatable("commands.message.display.incoming",
                    bot.getDisplayName(), text).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return;
        }
        if (record != null && !record.talk()) {
            return;
        }
        if (!important && talkCooldown > 0) {
            return;
        }
        talkCooldown = 60;
        talk.said(text);
        PlayerBots.say(bot, text);
    }

    /** Le joueur a qui il repond en prive en ce moment (null : dans le chat). */
    ServerPlayer whispering() {
        return whisperTo;
    }

    /** Ce qu'il dit pendant {@code action} va en prive a ce joueur. */
    void whisper(ServerPlayer to, Runnable action) {
        ServerPlayer before = whisperTo;
        whisperTo = to;
        try {
            action.run();
        } finally {
            whisperTo = before;
        }
    }

    BotTalk talk() {
        return talk;
    }

    BotRemarks remarks() {
        return remarks;
    }

    BotMemory memory() {
        return memory;
    }

    /** Ce que le serveur sait de lui (son ordre, ses compteurs, ses reglages), au dernier tick. */
    BotRecord record() {
        return record;
    }

    /** Relit sa fiche sans attendre le tick (un reglage vient de changer). */
    void refresh() {
        record = PlayerBots.record(bot.level().getServer(), bot.getUUID());
    }

    /** Le monstre qu'il combat (null s'il ne se bat pas). */
    LivingEntity foe() {
        return target;
    }

    /** Ce que fait sa course en cours, en une phrase (null sans course). */
    Component errandDoing() {
        return errand == null ? null : errand.doing();
    }

    // -- Les courses (le ravitaillement) ---------------------------------------------------------------

    BotNavigator nav() {
        return nav;
    }

    /** Le point autour duquel il cherche un coffre : son poste, sinon la ou il est. */
    BlockPos home() {
        Spot spot = record != null && record.order().usesPost() ? spot() : null;
        return spot != null && spot.level() == bot.level() ? BlockPos.containing(spot.pos()) : bot.blockPosition();
    }

    /**
     * Ce qui lui manque, pris au coffre : la course, ou null (rien ne manque, ou rien dans les
     * coffres). Demande par son proprietaire ({@code asked}), il regarde meme ce qu'il vient de
     * chercher en vain, et repond toujours.
     */
    private BotErrand supply(boolean asked) {
        if (record == null || !(bot.level() instanceof ServerLevel level)) {
            return null;
        }
        long now = level.getGameTime();
        List<BotSupply.Need> needs = BotSupply.needs(bot, record, missingSeed);
        if (!asked) {
            needs.removeIf(need -> nextTry.getOrDefault(need, 0L) > now);
        }
        if (needs.isEmpty()) {
            if (asked) {
                say("J'ai tout ce qu'il me faut.", true);
            }
            return null;
        }
        List<BotSupply.Need> missing = new ArrayList<>();
        BotErrand trip = BotSupply.plan(bot, level, home(), needs, missingSeed, missing);
        if (trip == null) {
            // rien aux coffres : ce qui se fabrique simplement (des torches, une pioche en pierre), il le fait
            for (BotSupply.Need need : List.copyOf(missing)) {
                // a manger : de la viande crue a cuire (s'il n'a pas deja quelque chose au four)
                BotErrand craft = need == BotSupply.Need.FOOD ? ovens.isEmpty() ? BotSmelt.forSelf(this, bot, level)
                        : null : BotCraft.forSelf(this, bot, level, need);
                if (craft != null) {
                    missing.remove(need);
                    trip = craft;
                    break;
                }
            }
        }
        for (BotSupply.Need need : missing) {
            nextTry.put(need, now + 1200L);
            lacking(need, now, asked);
        }
        return trip;
    }

    /** « Ravitaille-toi » : il regarde tout de suite ce qui lui manque. */
    void supplyNow() {
        if (knockout > 0) {
            say("Je me repose, je m'en occupe apres.", true);
            return;
        }
        if (errand != null) {
            say("Je suis deja en route.", true);
            return;
        }
        errand = supply(true);
        if (errand != null) {
            say("Je vais me servir au coffre.", true);
        }
    }

    /**
     * La boite a golem de son proprietaire, pres de sa place (ou de lui) : la course s'il y a du
     * metal a sortir ou des croquettes a remettre, sinon null. Demande ({@code asked}), il repond
     * toujours.
     */
    private BotErrand golemBox(boolean asked) {
        if (!(bot.level() instanceof ServerLevel level)) {
            return null;
        }
        boolean[] hungry = {false};
        BotErrand trip = BotGolemBox.plan(bot, level, home(), hungry);
        long now = level.getGameTime();
        if (hungry[0] && (asked || now - noCroquettes > 36_000L)) {
            noCroquettes = now;
            say("La boite a golem n'a presque plus de croquettes, et il n'y en a pas dans les coffres pres d'ici.",
                    true);
        } else if (trip == null && asked) {
            say(BotGolemBox.boxes(bot, level, home()).isEmpty()
                    ? "Je ne vois pas de boite a golem a toi par ici (complete, avec un de tes mini golems)."
                    : "La boite a golem n'a besoin de rien pour l'instant.", true);
        }
        return trip;
    }

    /** « Occupe-toi de la boite » : il y va tout de suite si elle a besoin de lui. */
    void golemNow() {
        if (knockout > 0) {
            say("Je me repose, je m'en occupe apres.", true);
            return;
        }
        if (errand != null) {
            say("Je suis deja en route.", true);
            return;
        }
        errand = golemBox(true);
        if (errand != null) {
            say("J'y vais.", true);
        }
    }

    /**
     * « Apporte-moi 10 fer » : il va le chercher et le lui apporte. Une demande de son proprietaire
     * passe avant la course en cours (se ravitailler, la boite a golem).
     */
    void fetch(String text) {
        ServerPlayer owner = ownerOnline();
        if (owner == null || !(bot.level() instanceof ServerLevel level)) {
            return;
        }
        if (knockout > 0) {
            say("Je me repose, je m'en occupe apres.", true);
            return;
        }
        BotWords.Wish wish = BotWords.parse(text);
        if (wish.words().isEmpty() && !recent.isEmpty() && BotOrders.IT.matcher(BotTalk.clean(text)).find()) {
            // « apporte-le-moi », « donne-les-moi » : ce qu'il vient de prendre
            Map.Entry<Item, Integer> first = recent.entrySet().iterator().next();
            int have = BotGear.count(bot, first.getKey());
            if (have > 0) {
                start(BotFetch.plan(this, bot, level, owner, first.getKey(), wish.count() > 0 ? wish.count()
                        : Math.min(have, first.getValue()), 0, List.of()));
                return;
            }
        }
        if (wish.words().isEmpty() && doingLater && BotOrders.IT.matcher(BotTalk.clean(text)).find()) {
            // « va chercher du fer et donne-le-moi » : c'est deja donne
            return;
        }
        start(BotFetch.ask(this, bot, level, owner, text));
    }

    /** Une carte du menu : une pile de cet objet (ou ce qu'il en trouve). */
    void fetch(Item item) {
        ServerPlayer owner = ownerOnline();
        if (owner == null || !(bot.level() instanceof ServerLevel level)) {
            return;
        }
        if (knockout > 0) {
            say("Je me repose, je m'en occupe apres.", true);
            return;
        }
        start(BotFetch.plan(this, bot, level, owner, item, new ItemStack(item).getMaxStackSize(), 0,
                BotFetch.sources(bot, level, home(), owner)));
    }

    // -- Les gestes -------------------------------------------------------------------------------------

    /** Bonjour : la main, puis accroupi deux fois, comme les joueurs entre eux. */
    void greet() {
        gesture = 16;
        bot.swing(InteractionHand.MAIN_HAND, true);
    }

    /**
     * Accroupi : pendant son bonjour, ou quand son proprietaire s'accroupit tout pres de lui (il lui
     * repond de meme) ; jamais en combat.
     */
    private void crouch(ServerPlayer owner) {
        boolean down;
        if (nav.crouching()) {
            // un echafaudage se descend accroupi, et a l'arret sur une echelle, il s'y tient
            down = true;
        } else if (gesture > 0) {
            gesture--;
            down = gesture % 8 >= 4;
        } else {
            down = target == null && owner != null && owner.level() == bot.level() && owner.isShiftKeyDown()
                    && !owner.isPassenger() && bot.distanceToSqr(owner) < 4.0d * 4.0d;
        }
        if (bot.isPassenger()) {
            // assis dans un bateau, s'accroupir le ferait descendre (comme un joueur qui appuie sur Maj)
            down = false;
        }
        if (bot.isShiftKeyDown() != down) {
            bot.setShiftKeyDown(down);
        }
    }

    /** « Eclaire le coin » : des torches la ou il fait sombre, autour de son proprietaire (ou de son poste). */
    void light() {
        ServerPlayer owner = ownerOnline();
        if (!(bot.level() instanceof ServerLevel level)) {
            return;
        }
        if (knockout > 0) {
            say("Je me repose, je m'en occupe apres.", true);
            return;
        }
        BlockPos center = owner != null && owner.level() == level && bot.distanceToSqr(owner) < 48.0d * 48.0d
                ? owner.blockPosition() : home();
        start(BotLight.plan(this, bot, level, center));
    }

    /** « Cuis la viande », « fonds le fer » : au four (cela passe avant la course en cours). */
    void smelt(BotWords.Wish wish, boolean food) {
        ServerPlayer owner = ownerOnline();
        if (owner == null || !(bot.level() instanceof ServerLevel level)) {
            return;
        }
        if (knockout > 0) {
            say("Je me repose, je m'en occupe apres.", true);
            return;
        }
        start(BotSmelt.ask(this, bot, level, owner, wish, food));
    }

    /** C'est au four : il reviendra le chercher quand ce sera cuit. */
    void cooking(BotSmelt.Job job) {
        ovens.add(job);
    }

    /** Ce qui a fini de cuire : la course pour aller le chercher, ou null. */
    private BotErrand ovenReady() {
        for (int index = 0; index < ovens.size(); index++) {
            BotSmelt.Job job = ovens.get(index);
            if (job.level().getGameTime() >= job.ready()) {
                ovens.remove(index);
                return BotSmelt.pickup(bot, job);
            }
        }
        return null;
    }

    /** « Fabrique 16 torches » : il le fabrique et le lui apporte (cela passe avant la course en cours). */
    void craft(BotWords.Wish wish, List<Item> candidates) {
        ServerPlayer owner = ownerOnline();
        if (owner == null || !(bot.level() instanceof ServerLevel level)) {
            return;
        }
        if (knockout > 0) {
            say("Je me repose, je m'en occupe apres.", true);
            return;
        }
        start(BotCraft.ask(this, bot, level, owner, wish, candidates));
    }

    private void start(BotErrand trip) {
        if (trip != null) {
            cancelErrand();
            storing = false;
            // assis quelque part : il descend pour y aller
            leaveSeat();
            errand = trip;
        }
    }

    // -- La suite : « ... puis ... » ----------------------------------------------------------------------

    /** A faire ensuite, quand il aura fini ce qu'il fait (la course finie, arrive ou il va). */
    void later(Runnable action, BotPoint.Gaze gaze, String label) {
        later.addLast(new Later(action, gaze, label));
        laterAge = 0;
    }

    /** Une nouvelle suite remplace l'ancienne. */
    void forgetLater() {
        later.clear();
    }

    /** Ce qu'il fera ensuite, dans l'ordre (pour « tu fais quoi ? »). */
    List<String> laterLabels() {
        List<String> labels = new ArrayList<>();
        for (Later step : later) {
            labels.add(step.label());
        }
        return labels;
    }

    /**
     * La chose suivante de la suite, quand il a fini la precedente (pas de course, arrive ou il
     * allait, pres de son proprietaire s'il le suit ; une demi-seconde de pause entre deux) ; au bout
     * d'une demi-minute d'attente, il passe quand meme a la suite. Vrai si elle lance une course.
     */
    private boolean nextLater(ServerPlayer owner) {
        if (later.isEmpty()) {
            laterAge = 0;
            laterWait = 0;
            return false;
        }
        if (goal != null) {
            // « coupe 32 buches, puis... » : la suite attend que le but soit atteint
            return false;
        }
        if (!settled(owner) && ++laterAge < 600) {
            laterWait = 0;
            return false;
        }
        if (++laterWait < 10) {
            return false;
        }
        laterWait = 0;
        laterAge = 0;
        Later step = later.pollFirst();
        doingLater = true;
        try {
            BotPoint.with(step.gaze(), step.action());
        } finally {
            doingLater = false;
        }
        return errand != null;
    }

    /** Il a fini ce qu'il faisait : pres de son proprietaire s'il le suit, sinon a son poste. */
    private boolean settled(ServerPlayer owner) {
        if (record.order() == BotOrder.FOLLOW) {
            return owner == null || owner.level() != bot.level() || bot.distanceToSqr(owner) < 5.0d * 5.0d;
        }
        Spot spot = spot();
        return spot == null || spot.level() == bot.level() && spot.pos().distanceToSqr(bot.position()) < 2.5d * 2.5d;
    }

    // -- Ce qui l'entoure : portes, leviers, blocs, vehicules ---------------------------------------------

    /** « Ouvre la porte », « appuie sur le bouton », « casse ca » : la course (avant la course en cours). */
    void use(BotUse.Request request) {
        ServerPlayer owner = ownerOnline();
        if (owner == null || !(bot.level() instanceof ServerLevel level)) {
            return;
        }
        if (knockout > 0) {
            say("Je me repose, je m'en occupe apres.", true);
            return;
        }
        start(BotUse.plan(this, bot, level, owner, request));
    }

    /**
     * « Monte dans le bateau », « monte avec moi » : le vehicule de son proprietaire s'il y est, sinon
     * celui qu'il regarde, sinon le plus proche ou il reste une place.
     */
    void ride() {
        ServerPlayer owner = ownerOnline();
        if (owner == null || !(bot.level() instanceof ServerLevel level)) {
            return;
        }
        if (knockout > 0) {
            say("Je me repose, je monte apres.", true);
            return;
        }
        Entity vehicle = owner.getVehicle() != null && BotPoint.vehicle(owner.getVehicle()) ? owner.getVehicle()
                : null;
        boolean together = vehicle != null;
        if (vehicle == null && owner.level() == level) {
            vehicle = BotPoint.entity(owner, BotPoint::vehicle);
        }
        if (vehicle == null && owner.level() == level) {
            double nearest = 12.0d * 12.0d;
            for (Entity found : level.getEntities((Entity) null, owner.getBoundingBox().inflate(12.0d),
                    entity -> BotPoint.vehicle(entity) && BotPoint.free(entity))) {
                double distance = found.distanceToSqr(owner);
                if (distance < nearest) {
                    nearest = distance;
                    vehicle = found;
                }
            }
        }
        if (vehicle == null) {
            say("Je ne vois pas de bateau ni de wagonnet libre par ici.", true);
            return;
        }
        if (bot.getVehicle() == vehicle) {
            say("Je suis deja a bord.", true);
            return;
        }
        if (!BotPoint.free(vehicle)) {
            say("Il n'y a plus de place pour moi dans " + BotPoint.name(vehicle) + ".", true);
            return;
        }
        start(new BotRide(bot, level, vehicle, together));
        say(together ? talk.pick("boardAsked", "J'arrive, je monte avec toi !", "Je te rejoins a bord !")
                : "Je monte dans " + BotPoint.name(vehicle) + ".", true);
    }

    /** Les filons oublies a la demande (il ne les reprend pas). */
    List<BotMind.Sight> ignoredSights() {
        return ignoredSights;
    }

    // -- Coffres, tiroirs, machines : « mets », « prends », « vide » ------------------------------------------

    /** Ce dont on vient de parler (« mets-le dans le four », « apporte-le-moi ») : ce qu'il vient de prendre. */
    Map<Item, Integer> recent() {
        return recent;
    }

    void recent(Map<Item, Integer> items) {
        recent = new LinkedHashMap<>(items);
    }

    /**
     * « Mets 10 charbon dans le four », « vide ce coffre », « transfere le fer du coffre au tiroir » (deux
     * demandes : la seconde quand la premiere est finie). Faux si ce n'en etait pas une pour lui (pas de
     * contenant de ce nom) : on laisse parler le reste.
     */
    boolean stock(List<BotStock.Request> requests) {
        ServerPlayer owner = ownerOnline();
        if (requests.isEmpty() || owner == null || !(bot.level() instanceof ServerLevel level)) {
            return false;
        }
        BotStock.Request first = requests.getFirst();
        BlockPos target = BotStock.find(bot, level, owner, first.target());
        if (target == null) {
            if (!first.sure()) {
                return false;
            }
            say(BotStock.missing(first), true);
            return true;
        }
        if (knockout > 0) {
            say("Je me repose, je m'en occupe apres.", true);
            return true;
        }
        BotErrand trip = BotStock.plan(this, bot, level, owner, first, target);
        if (trip == null) {
            return true;
        }
        start(trip);
        BotPoint.Gaze gaze = BotPoint.gaze(owner);
        for (int index = requests.size() - 1; index >= 1; index--) {
            // en tete de la suite (la derniere d'abord, pour garder l'ordre) : avant ce qui est pour « ensuite »
            BotStock.Request then = requests.get(index);
            later.addFirst(new Later(() -> stock(List.of(new BotStock.Request(then.mode(), then.scope(), then.wish(),
                    then.target(), true, then.give(), then.outputs(), then.some()))), gaze, "finir ca"));
        }
        return true;
    }

    // -- L'elevage : « nourris les vaches », « tonds les moutons », « trais », « ramasse les oeufs » ----

    /** Vrai si c'en etait une pour lui (« occupe-toi du champ » n'en est pas une : pas de bete de ce nom). */
    boolean herd(BotHerd.Request request) {
        ServerPlayer owner = ownerOnline();
        if (owner == null || !(bot.level() instanceof ServerLevel level)) {
            return false;
        }
        if (knockout > 0) {
            say("Je me repose, je m'en occupe apres.", true);
            return true;
        }
        boolean[] handled = {true};
        BotErrand trip = BotHerd.plan(this, bot, level, owner, request, handled);
        if (trip != null) {
            start(trip);
        }
        return handled[0];
    }

    // -- Surveiller une machine : « previens-moi quand c'est pret » -------------------------------------------------

    /** La derniere machine ou il a mis ou pris quelque chose. */
    void lastHolder(ServerLevel level, BlockPos pos) {
        lastHolder = GlobalPos.of(level.dimension(), pos.immutable());
    }

    /**
     * « Previens-moi quand le four a fini », « rapporte-moi ce qui sort du crusher » : il la surveille de
     * loin. Faux si ce n'en etait pas une pour lui (« surveille la maison »).
     */
    boolean watch(BotWatch.Request request) {
        ServerPlayer owner = ownerOnline();
        if (owner == null || !(bot.level() instanceof ServerLevel level)) {
            return false;
        }
        BlockPos target;
        if (request.target().isEmpty()) {
            // sans la nommer : celle qu'il montre, sinon la derniere qu'il a touchee
            target = BotStock.find(bot, level, owner, "ca");
            if ((target == null || BotWork.storage(level, target)) && lastHolder != null
                    && lastHolder.dimension() == level.dimension() && BotHands.holds(level, lastHolder.pos())) {
                target = lastHolder.pos();
            }
        } else {
            target = BotStock.find(bot, level, owner, request.target());
        }
        if (target == null) {
            if (!request.sure()) {
                return false;
            }
            say(request.target().isEmpty() ? "Quelle machine ? Montre-la-moi en la regardant, et redis-le-moi."
                    : "Je ne vois pas de \"" + String.join(" ", BotStock.aim(request.target()).words())
                    + "\" par ici. Montre-la-moi en la regardant.", true);
            return true;
        }
        MutableComponent name = BotStock.name(level, target);
        if (BotWork.storage(level, target)) {
            if (!request.sure()) {
                return false;
            }
            say(Component.empty().append(name).append(" : c'est un rangement, il n'y a rien a attendre. Dis-moi "
                    + "plutot ce que j'y prends."), true);
            return true;
        }
        if (!BotChests.usable(bot, level, target)) {
            say(Component.empty().append(name).append(" : ce n'est pas a nous, je n'y touche pas."), true);
            return true;
        }
        if (!BotHands.readable(level, target)) {
            say(Component.literal("Je ne vois pas dans ").append(name).append(" d'ici : je ne peux pas la "
                    + "surveiller. Dis-moi quand y passer."), true);
            return true;
        }
        BlockPos pos = target.immutable();
        watches.removeIf(job -> job.pos.equals(pos));
        if (watches.size() >= BotWatch.MAX) {
            watches.removeFirst();
        }
        watches.add(new BotWatch.Job(level, pos, request.then(), request.repeat(), level.getGameTime()
                + (request.repeat() ? BotWatch.LONG : BotWatch.ONCE)));
        watchTimer = 20;
        String each = request.repeat() ? " a chaque fois" : "";
        say(Component.literal(switch (request.then()) {
            case TELL -> "D'accord : je te previens" + each + " quand c'est pret dans ";
            case KEEP -> "D'accord : je recupere" + each + " ce qui sort quand c'est pret dans ";
            case BRING -> "D'accord : je t'apporte" + each + " ce qui sort quand c'est pret dans ";
        }).append(name).append("."), true);
        return true;
    }

    /** « Arrete de surveiller ». */
    void unwatch() {
        say(watches.isEmpty() ? "Je ne surveillais rien." : "D'accord, je ne surveille plus rien.", true);
        watches.clear();
    }

    /** Les machines qu'il surveille, par leur nom (pour « tu fais quoi ? »). */
    List<Component> watching() {
        List<Component> names = new ArrayList<>();
        for (BotWatch.Job job : watches) {
            names.add(BotStock.name(job.level, job.pos));
        }
        return names;
    }

    /**
     * Un coup d'oeil aux machines surveillees : ce qui est pret, une fois la fournee finie, il le dit ; ou il
     * rend la course qui va le chercher.
     */
    private BotErrand watchReady() {
        long now = bot.level().getGameTime();
        for (int index = 0; index < watches.size(); index++) {
            BotWatch.Job job = watches.get(index);
            if (now > job.until) {
                watches.remove(index--);
                continue;
            }
            if (job.level != bot.level() || !job.level.isLoaded(job.pos)) {
                continue;
            }
            if (!BotHands.holds(job.level, job.pos)) {
                watches.remove(index--);
                say("La machine que je surveillais n'est plus la.", true);
                continue;
            }
            Map<Item, Integer> ready = BotHands.ready(job.level, job.pos);
            int total = 0;
            for (int amount : ready.values()) {
                total += amount;
            }
            if (total <= 0) {
                job.last = 0;
                job.stable = 0;
                job.told = false;
                continue;
            }
            if (total == job.last) {
                job.stable++;
            } else {
                job.stable = 0;
                job.last = total;
            }
            // la fournee est finie : plus rien a traiter (ses entrees sont vides), ou, quand on ne sait pas
            // les voir, plus rien ne sort depuis vingt secondes ; une machine en panne (plus de combustible) :
            // au bout de deux minutes, il prend ce qu'il y a
            BotHands.Inputs inputs = BotHands.inputs(job.level, job.pos);
            int needed = inputs == BotHands.Inputs.EMPTY ? 1 : inputs == BotHands.Inputs.UNKNOWN ? 7 : 40;
            if (job.stable < needed && total < 64) {
                continue;
            }
            if (job.then == BotWatch.Then.TELL) {
                if (!job.told) {
                    job.told = true;
                    say(Component.literal("C'est pret dans ").append(BotStock.name(job.level, job.pos)).append(" : ")
                            .append(BotStock.labels(ready)).append("."), true);
                }
                if (!job.repeat) {
                    watches.remove(index--);
                }
                continue;
            }
            if (job.repeat) {
                job.stable = 0;
                job.last = -1;
            } else {
                watches.remove(index);
            }
            return BotStock.outputs(bot, job.level, job.pos, job.then == BotWatch.Then.BRING);
        }
        return null;
    }

    // -- Un but precis : « coupe 32 buches », « peche 10 minutes » ---------------------------------------------

    /** Le but de l'ordre qu'on vient de lui donner. */
    void goal(BotGoal goal) {
        this.goal = goal;
        goalTimer = 0;
    }

    /** Ou il en est de son but (« 12 sur 32 buches »), ou null. */
    String goalProgress() {
        return goal == null ? null : goal.progress(bot.level().getGameTime());
    }

    /**
     * Plus rien a faire pour son but depuis un moment (plus d'arbre a couper, plus rien de mur, la mine
     * finie) : il s'arrete la, avec ce qu'il a.
     */
    private boolean stalledGoal() {
        if (goal != null && goal.stalled(bot.level().getGameTime())) {
            finishGoal(true);
            return true;
        }
        return false;
    }

    /**
     * Le but est atteint (ou l'heure passee, ou plus rien a faire : {@code stalled}) : il le dit, revient
     * suivre son proprietaire, et passe a la suite s'il y en a une.
     */
    private void finishGoal(boolean stalled) {
        BotGoal done = goal;
        goal = null;
        Map<Item, Integer> gained = done.gained();
        boolean reached = done.reached();
        // ce qu'il en dit d'abord : le compte est bon, l'heure est passee, ou il n'y a plus rien
        String start = reached ? done.hasCount() ? "Voila : " : "Ca fait " + done.said() + ". J'ai : "
                : stalled ? "Je n'en trouve plus par ici. J'ai : " : "Le temps est ecoule. J'ai : ";
        MutableComponent text;
        if (gained.isEmpty()) {
            text = Component.literal(reached ? "Ca fait " + done.said() + " : j'arrete, et je reviens."
                    : stalled ? "Je n'en trouve pas par ici (" + done.said() + ") : je reviens."
                    : "Le temps est ecoule, et je n'ai rien trouve (" + done.said() + ") : je reviens.");
        } else {
            Map<Item, Integer> kept = new LinkedHashMap<>();
            int total = 0;
            int inBag = 0;
            for (Map.Entry<Item, Integer> entry : gained.entrySet()) {
                int have = Math.min(entry.getValue(), BotGear.count(bot, entry.getKey()));
                total += entry.getValue();
                inBag += have;
                if (have > 0) {
                    kept.put(entry.getKey(), have);
                }
            }
            text = Component.literal(start).append(done.recap()).append(reached ? "." : " (sur " + done.said() + ").");
            text.append(inBag == 0 ? " Tout est deja range au coffre." : inBag < total
                    ? " Une partie est deja rangee au coffre, le reste est dans mon sac." : " C'est dans mon sac.");
            recent(kept);
        }
        say(text, true);
        MinecraftServer server = bot.level().getServer();
        float yaw = bot.getYRot();
        doingLater = true;
        try {
            // la suite (« ... et range-les dans le coffre ») reste a faire
            PlayerBots.update(server, record.id(), saved -> saved.withOrder(BotOrder.FOLLOW, Optional.empty(), yaw,
                    AfkAction.NONE));
            refresh();
            reset();
        } finally {
            doingLater = false;
        }
        soon();
    }

    /** Tout de suite apres ce qu'il fait, avant le reste de la suite, sans revenir d'abord pres de lui. */
    void next(Runnable action, String label) {
        later.addFirst(new Later(action, null, label));
        laterAge = 600;
    }

    /** La suite sans attendre d'etre revenu pres de son proprietaire (il a deja les mains pleines). */
    void soon() {
        if (!later.isEmpty()) {
            laterAge = 600;
        }
    }

    /** Ce qu'il a dans son sac, il le lui apporte (« apporte-le-moi », ce qu'il vient de prendre pour lui). */
    void deliver(Item item, int count) {
        ServerPlayer owner = ownerOnline();
        if (owner == null || !(bot.level() instanceof ServerLevel level) || knockout > 0) {
            return;
        }
        start(BotFetch.plan(this, bot, level, owner, item, count, 0, List.of()));
    }

    /** « Mine les diamants » : il va au filon qu'il a vu et le mine (avant la course en cours). */
    void mineSight(BotMind.Sight sight) {
        if (!(bot.level() instanceof ServerLevel level)) {
            return;
        }
        if (knockout > 0) {
            say("Je me repose, j'y vais apres.", true);
            return;
        }
        say(Component.literal("J'y vais : ").append(BotSights.name(sight)).append("."), true);
        start(new BotSights.Mine(bot, level, sight));
    }

    /** « Descends » : il descend de son vehicule (faux s'il n'est dans aucun). */
    boolean dismount() {
        if (!bot.isPassenger()) {
            return false;
        }
        leaveSeat();
        say(talk.pick("dismount", "Je descends.", "Pied a terre !", "Terminus, je descends."), true);
        return true;
    }

    /** Il vient de s'asseoir : avec son proprietaire a bord, il descendra avec lui. */
    void boarded(boolean together) {
        rideTogether = together;
        nav.stop();
    }

    /** Il descend de son vehicule, s'il est assis quelque part. */
    private void leaveSeat() {
        rideTogether = false;
        if (bot.isPassenger()) {
            bot.stopRiding();
        }
    }

    /**
     * Assis dans un vehicule : vrai s'il y reste (il ne marche pas). Avec son proprietaire a bord, il
     * lui laisse la barre (le premier assis tient la barre) ; son proprietaire descendu, il descend
     * aussi. Seul a bord (on le lui a demande), il y reste, sauf s'il le suit et qu'il s'en va.
     */
    private boolean seated(ServerPlayer owner) {
        Entity vehicle = bot.getVehicle();
        if (vehicle == null) {
            return false;
        }
        nav.stop();
        if (owner != null && owner.getVehicle() == vehicle) {
            rideTogether = true;
            if (vehicle.getFirstPassenger() == bot) {
                // il etait monte le premier : il change de place, la barre revient a son proprietaire
                // (sans le delai d'un joueur qui vient de descendre : il ne fait que changer de place)
                bot.stopRiding();
                bot.startRiding(vehicle, true, true);
            }
            bot.setYHeadRot(owner.getYHeadRot());
            return true;
        }
        // seul a bord : il y reste en suivant son proprietaire tant qu'il est pres, ou a son poste s'il
        // est la ; on l'envoie ailleurs (« va la »), ou son proprietaire s'en va : il descend
        boolean stay;
        if (rideTogether) {
            stay = false;
        } else if (record.order() == BotOrder.FOLLOW) {
            stay = owner == null || owner.level() == bot.level() && bot.distanceToSqr(owner) <= 12.0d * 12.0d;
        } else {
            Spot spot = spot();
            stay = spot == null || spot.level() == bot.level() && spot.pos().distanceToSqr(bot.position()) <= 36.0d;
        }
        if (!stay) {
            leaveSeat();
            return false;
        }
        if (owner != null && owner.level() == bot.level() && bot.distanceToSqr(owner) < 100.0d) {
            bot.lookAt(EntityAnchorArgument.Anchor.EYES, owner.getEyePosition());
        }
        return true;
    }

    // -- Ses affaires ------------------------------------------------------------------------------------

    /** Son proprietaire vient de mourir : il va ramasser ses affaires (cela passe avant la course en cours). */
    void recover(ServerPlayer owner, List<ItemEntity> drops) {
        if (!(owner.level() instanceof ServerLevel level) || drops.isEmpty()) {
            return;
        }
        Set<UUID> items = new HashSet<>();
        for (ItemEntity drop : drops) {
            items.add(drop.getUUID());
        }
        lastDeath = new Death(level, owner.blockPosition(), items, level.getGameTime());
        say("Je vais chercher tes affaires !", true);
        start(BotRecover.collect(bot, level, owner.getUUID(), owner.blockPosition(), items));
    }

    /** « Va chercher mes affaires » : la ou il est tombe la derniere fois (cinq minutes au plus). */
    void recoverNow() {
        ServerPlayer owner = ownerOnline();
        if (owner == null) {
            return;
        }
        if (knockout > 0) {
            say("Je me repose, j'y vais apres.", true);
            return;
        }
        if (lastDeath == null || lastDeath.level().getGameTime() - lastDeath.at() > 6000L) {
            if (record != null && !record.mind().keep().isEmpty()) {
                giveBackNow();
            } else {
                say("Je ne sais pas ou sont tes affaires. Quand tu tombes, j'y vais tout seul.", true);
            }
            return;
        }
        say("J'y retourne.", true);
        start(BotRecover.collect(bot, lastDeath.level(), owner.getUUID(), lastDeath.spot(), lastDeath.items()));
    }

    /** « Rends-moi mes affaires » : ce qu'il garde pour son proprietaire, tout de suite. */
    void giveBackNow() {
        ServerPlayer owner = ownerOnline();
        if (owner == null) {
            return;
        }
        if (record == null || record.mind().keep().isEmpty()) {
            say("Je n'ai rien a toi sur moi.", true);
            return;
        }
        if (knockout > 0) {
            say("Je me repose, je te les rends apres.", true);
            return;
        }
        start(BotRecover.deliver(bot, owner));
    }

    /** Ce qu'il garde, a rendre : la course, si son proprietaire est la (en vie depuis quelques secondes). */
    private BotErrand giveBack() {
        ServerPlayer owner = ownerOnline();
        if (record == null || record.mind().keep().isEmpty() || owner == null || !owner.isAlive()
                || owner.tickCount < 100) {
            return null;
        }
        return BotRecover.deliver(bot, owner);
    }

    /** Son proprietaire, s'il est connecte. */
    ServerPlayer ownerOnline() {
        return record == null ? null : PlayerBots.ownerOnline(bot.level().getServer(), record);
    }

    /** Rejoindre son proprietaire d'un coup (trop loin, une autre dimension) : pour lui apporter un objet. */
    void joinOwner(ServerPlayer owner) {
        join(owner);
    }

    /** Revenir d'un coup pres d'un coffre lointain (la course reprend la ou sont les coffres). */
    void teleportNear(ServerLevel level, BlockPos pos) {
        relocateTo(level, pos);
    }

    /** La recolte n'a pas pu replanter : il lui faut de cette graine. */
    void lacks(Item seed) {
        if (seed != missingSeed) {
            missingSeed = seed;
            nextTry.remove(BotSupply.Need.SEEDS);
        }
        supplyTimer = Math.min(supplyTimer, 20);
    }

    /** Il n'y en a pas dans les coffres : il le dit (une fois toutes les dix minutes, sauf si on demande). */
    private void lacking(BotSupply.Need need, long now, boolean asked) {
        if (!asked) {
            if (need == BotSupply.Need.FOOD && !hungry()) {
                return;
            }
            if (need == BotSupply.Need.WEAPON) {
                // une seule fois, jusqu'a ce qu'il ait de nouveau une arme
                if (unarmedTold) {
                    return;
                }
                unarmedTold = true;
            } else if (now - told.getOrDefault(need, -100_000L) < 12_000L) {
                return;
            }
        }
        told.put(need, now);
        say(switch (need) {
            case FOOD -> "J'ai faim et il n'y a rien a manger dans les coffres pres d'ici. Tu peux m'en donner ?";
            case WEAPON -> "Je n'ai plus d'arme, et pas d'epee dans les coffres pres d'ici.";
            case ROD -> "Il me faut une canne a peche : il n'y en a pas dans les coffres pres d'ici.";
            case SEEDS -> "Il me manque des graines pour replanter, et il n'y en a pas dans les coffres pres d'ici.";
            case AXE -> "Je n'ai pas de hache : je coupe a la main, c'est long. Il n'y en a pas dans les coffres.";
            case PICKAXE -> "Il me faut une pioche pour miner, et il n'y en a pas dans les coffres pres d'ici.";
            case TORCH -> "Je n'ai pas de torches, et il n'y en a pas dans les coffres : je mine dans le noir.";
        }, true);
    }

    /** La course finie : le couvercle retombe, il reprend son ordre. */
    private void endErrand() {
        BotChests.close(bot);
        errand = null;
        nav.stop();
        nav.forgetFailures();
    }

    private void cancelErrand() {
        if (errand != null) {
            errand.cancel(this);
            endErrand();
        }
    }

    /** Un nouvel ordre : on oublie la cible, le chemin, le tour au coffre et la course en cours. */
    void reset() {
        if (!doingLater) {
            // un ordre donne a part remplace la suite qu'on lui avait demandee
            later.clear();
        }
        goal = null;
        target = null;
        holdPoint = null;
        storing = false;
        crops = new ArrayList<>();
        scanTimer = 0;
        cancelErrand();
        missingSeed = null;
        lumber = new BotLumber(bot);
        miner = new BotMiner(bot);
        site = new BotSite(bot);
        nav.stop();
        nav.forgetFailures();
        teleportCooldown = 0;
    }
}
