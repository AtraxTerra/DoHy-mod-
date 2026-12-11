package fr.atraxterra.dohy.nuclear.epr;

import fr.atraxterra.dohy.nuclear.shelter.DirectRadiation;
import fr.atraxterra.dohy.nuclear.shelter.DirectSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * Le reacteur EPR en marche : son coeur ({@link EprCore}), ses generateurs de vapeur (dans la
 * machine, on ne les dessine pas : on voit la cuve), son combustible et son bore.
 *
 * <h2>L'eau et la vapeur</h2>
 *
 * <p>L'eau alimentaire ({@code minecraft:water}, l'eau de NTM) entre par les brides des tubulures
 * bleues et remplit les generateurs de vapeur (36 millions de mB, le niveau). La chaleur
 * qu'ils reprennent au primaire la vaporise en vapeur dense de NTM ({@code hbm:hotsteam}, 300
 * degres) : un mB d'eau donne 10 mB de vapeur dense, comme chez NTM (l'eau en vapeur, puis la
 * vapeur en vapeur dense). La vapeur sort par les brides des tubulures rouges, vers les turbines
 * de NTM (9 millions de mB en reserve) ; si personne ne la prend, les soupapes de decharge a
 * l'atmosphere la rejettent, et l'eau est perdue.
 *
 * <h2>Le rendement</h2>
 *
 * <p>Chez NTM, 220 TU font d'un mB d'eau 10 mB de vapeur dense, dont la detente rend 220 HE : une TU,
 * une HE. L'EPR fait mieux, {@link #YIELD} fois : 220 TU y vaporisent 9 mB d'eau (90 mB de vapeur
 * dense), soit 187 770 mB de vapeur dense par tick a pleine puissance pour 18 777 mB d'eau. C'est
 * trop pour les turbines industrielles de NTM (15 000 mB de vapeur dense par tick chacune : il en
 * faudrait treize, et treize autres derriere elles) ; c'est la mesure du Leviathan, qui prend tout.
 *
 * <p>Le coeur n'en sait rien : sa chaleur, ses temperatures et ses delais sont ceux d'avant. Seul le
 * secondaire a change d'echelle, et tout ce qui s'y compte en mB avec lui ({@link #YIELD} fois plus :
 * les generateurs de vapeur, la reserve de vapeur, les baches ASG et leurs debits), pour que les
 * niveaux, les seuils et les durees restent les memes. Une sauvegarde d'avant est convertie au
 * chargement (voir {@link #loadAdditional}).
 *
 * <h2>Le combustible et le bore</h2>
 *
 * <p>Trois cases, que les entonnoirs et convoyeurs atteignent par la porte et le radier : les
 * assemblages neufs ({@code hbm:pwr_fuel_*}), le bore (la poudre ou le lingot de bore de NTM,
 * 50 ppm ; le borax, 20 ppm), et les assemblages decharges ({@code hbm:pwr_fuel_hot_*}, a refroidir
 * en piscine). Le rechargement se fait tout seul quand la cuve est ouverte (a l'arret, grappes en
 * bas) : les assemblages epuises sortent, les neufs entrent, si la marge d'arret le permet (sinon le
 * primaire est d'abord bore).
 *
 * <h2>La surete : quatre trains de sauvegarde</h2>
 *
 * <p>Comme le vrai, l'EPR a quatre trains de sauvegarde independants, chacun suffisant seul. Chacun a
 * sa bache d'eau de secours (l'ASG, 3,6 millions de mB) qui alimente les generateurs de vapeur quand
 * leur niveau passe sous 30 % (1 350 mB/t par train), et sa part de l'injection de securite (250 mB/t,
 * depuis la bache de l'enceinte). L'eau alimentaire au-dessus de 50 % remplit les baches ASG (900 mB/t
 * chacune) et la bache de l'enceinte (500 mB/t, pour 4 500 mB d'eau alimentaire : l'eau du primaire
 * n'a pas change d'echelle). Un train s'isole a la salle de commande ; il en faut deux en service pour
 * demarrer.
 *
 * <h2>Le rayonnement</h2>
 *
 * <p>La double enceinte arrete tout, tant que le coeur est intact. Le reacteur rayonne par sa porte
 * ({@link DirectSource}) ce qu'il garde d'assemblages sortis (chauds, a mettre en piscine), et son
 * coeur abime : 20 RAD/s au contact pour un coeur entierement degrade, 30 fondu dans l'enceinte, 300 le
 * recuperateur a sec, 3 000 le radier perce.
 *
 * <h2>Les grappes, vues de dehors</h2>
 *
 * <p>Les 89 tiges du couvercle montent et descendent avec leurs grappes. Le serveur envoie leur
 * insertion et leur groupe ({@code EprConsoleNet.Rods}) aux joueurs a moins de {@value #ROD_WATCH}
 * blocs, tous les deux ticks quand elles bougent, toutes les deux secondes sinon ; le client glisse de
 * l'une a l'autre ({@link #rodShown}) et le rendu du jeu les dessine ({@code EprRenderer}).
 *
 * <h2>La cuve qui cede</h2>
 *
 * <p>Quand le corium perce le fond de cuve ({@link EprCore#vesselFailed}), les parties que la breche
 * touche passent a {@link EprPartBlock#PERCEE} : un trou dechiquete aux levres incandescentes, des
 * lambeaux d'acier qui pendent. Le corium s'en ecoule dans le puits : une coulee pleine les
 * {@value #POUR_FULL} premieres secondes, qui s'amincit et s'arrete a {@value #POUR_END} s
 * ({@link #pour}) ; son debit part avec les grappes, le rendu du jeu la dessine. Pendant ce temps, le
 * corium se repand sous le reacteur, comme sous un RBMK fondu ({@code EprAccident.spread}).
 */
public class EprBlockEntity extends BlockEntity implements WorldlyContainer, DirectSource {

    /**
     * Le rendement du secondaire : pour la meme chaleur du coeur, l'EPR vaporise neuf fois plus d'eau
     * que NTM (220 TU par mB), et donne donc neuf fois plus de vapeur dense et de courant. Tout ce
     * qui se compte en mB au secondaire est a cette echelle.
     */
    public static final int YIELD = 9;

    public static final int WATER = 4_000_000 * YIELD;
    public static final int STEAM = 1_000_000 * YIELD;
    /** La chaleur d'un mB d'eau jusqu'a la vapeur dense : chez NTM, 200 TU pour la vaporiser, 20 pour la secher. */
    public static final double HEAT_PER_MB = 220.0d / YIELD;
    /** Un mB d'eau donne 10 mB de vapeur dense. */
    public static final int STEAM_PER_MB = 10;

    /** Les quatre trains de sauvegarde : leurs baches ASG, leur debit, leur remplissage. */
    public static final int TRAINS = 4;
    public static final int ASG_MB = 400_000 * YIELD;
    public static final int ASG_RATE = 150 * YIELD;
    public static final double ASG_START = 0.30d;
    public static final double REFILL_LEVEL = 0.50d;
    public static final int ASG_REFILL = 100 * YIELD;
    /** L'eau alimentaire que prend la bache de l'enceinte : {@link #YIELD} mB en font un de la bache. */
    public static final int IRWST_REFILL = 500 * YIELD;
    /** Il faut deux trains en service pour demarrer. */
    public static final int TRAINS_TO_START = 2;

    /** Le rayonnement a la porte (RAD/s a un bloc) selon l'etat du coeur. */
    public static final double DAMAGED_RADS = 20.0d;
    public static final double CONTAINED_RADS = 30.0d;
    public static final double DRY_RADS = 300.0d;
    public static final double BREACH_RADS = 3_000.0d;

    /** Le pupitre garde deux minutes et demie de puissance, une mesure par seconde. */
    public static final int HISTORY = EprConsoleState.HISTORY;
    /** La distance (blocs) a laquelle on voit bouger les grappes : celle du rendu de leurs tiges. */
    public static final int ROD_WATCH = 64;
    /** L'insertion d'une grappe, sur un octet : 0 sortie, {@value} inseree. */
    public static final int ROD_STEPS = 200;
    /** La coulee du corium par le fond perce : pleine tant de secondes, puis elle s'amincit. */
    public static final double POUR_FULL = 20.0d;
    /** Ou elle n'est plus qu'un filet (un quart). */
    public static final double POUR_THIN = 300.0d;
    /** Ou elle s'arrete : il ne reste que des gouttes. */
    public static final double POUR_END = 360.0d;

    public static final int SLOT_FUEL = 0;
    public static final int SLOT_BORON = 1;
    public static final int SLOT_SPENT = 2;
    private static final int[] SLOTS = {SLOT_FUEL, SLOT_BORON, SLOT_SPENT};

    private static final Identifier HOTSTEAM = Identifier.fromNamespaceAndPath("hbm", "hotsteam");
    private static final Identifier BORON_POWDER = Identifier.fromNamespaceAndPath("hbm", "powder_boron");
    private static final Identifier BORON_INGOT = Identifier.fromNamespaceAndPath("hbm", "ingot_boron");
    private static final Identifier BORAX = Identifier.fromNamespaceAndPath("hbm", "powder_borax");

    private final EprCore core = new EprCore();
    private final NonNullList<ItemStack> items = NonNullList.withSize(3, ItemStack.EMPTY);
    private final WaterTank waterTank = new WaterTank();
    private final SteamTank steamTank = new SteamTank();
    private double waterCarry;
    private double steamCarry;
    private double vented;
    private int ventTicks;
    private long ticks;
    private boolean unloadAll;
    private final int[] asg = {ASG_MB, ASG_MB, ASG_MB, ASG_MB};
    private final boolean[] trains = {true, true, true, true};
    private int asgFlow;
    private boolean primed;
    private EprCore.Melt lastMelt = EprCore.Melt.NONE;
    private boolean lastDamaged;
    private boolean lastRelief;
    private int refused;
    private int refusedTicks;
    /** La puissance des dernieres minutes, une mesure par seconde, en pour mille (le pupitre). */
    private final short[] history = new short[HISTORY];
    private int historyAt;
    /** Les grappes envoyees la derniere fois aux joueurs proches (vide : personne a portee). */
    private byte[] rodsSent = new byte[0];
    /** Depuis combien de secondes la cuve a cede ; -1 tant qu'elle tient. */
    private double vesselSeconds = -1.0d;
    /** Les cases deja fondues sous le reacteur par le corium ({@code EprAccident.spread}) ; -1 : rien. */
    private int coriumSpread = -1;

    // Les grappes vues du client : chacune glisse de rodFrom a rodTo, de rodStart a rodStart + rodSpan.
    private float[] rodFrom;
    private float[] rodTo;
    private byte[] rodGroups;
    private double rodStart;
    private double rodSpan = 1.0d;
    private long rodLast;
    // L'accident grave vu du client : le debit de la coulee (0 a 1), le stade.
    private float pourSeen;
    private int meltSeen;

    /** Les reacteurs charges, par monde : c'est la que les pupitres cherchent le leur. */
    private static final Map<ResourceKey<Level>, Set<BlockPos>> LOADED = new ConcurrentHashMap<>();

    public EprBlockEntity(BlockPos pos, BlockState state) {
        super(DoHyEpr.EPR_TYPE.get(), pos, state);
    }

    /** Les commandes des reacteurs charges a portee, du plus proche au plus lointain. */
    public static List<BlockPos> near(Level level, BlockPos from, int range) {
        Set<BlockPos> known = LOADED.get(level.dimension());
        List<BlockPos> found = new ArrayList<>();
        if (known == null) {
            return found;
        }
        for (BlockPos pos : known) {
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof EprBlockEntity)) {
                known.remove(pos);
            } else if (pos.distSqr(from) <= (double) range * range) {
                found.add(pos);
            }
        }
        found.sort(Comparator.comparingDouble(pos -> pos.distSqr(from)));
        return found;
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide()) {
            Set<BlockPos> known = LOADED.get(level.dimension());
            if (known != null) {
                known.remove(worldPosition);
            }
        }
        super.setRemoved();
    }

    public EprCore core() {
        return core;
    }

    /** La cuve des piquages d'eau : elle ne prend que de l'eau et ne rend rien. */
    public FluidStacksResourceHandler waterTank() {
        return waterTank;
    }

    /** La cuve des piquages de vapeur : elle ne prend rien et rend la vapeur dense. */
    public FluidStacksResourceHandler steamTank() {
        return steamTank;
    }

    public int water() {
        return waterTank.getAmountAsInt(0);
    }

    public int steam() {
        return steamTank.getAmountAsInt(0);
    }

    /** Le niveau des generateurs de vapeur (0 a 1). */
    public double sgLevel() {
        return water() / (double) WATER;
    }

    /** La vapeur rejetee a l'atmosphere au dernier tick (mB). */
    public double vented() {
        return vented;
    }

    /** La bache ASG d'un train (mB). */
    public int asg(int train) {
        return asg[train];
    }

    /** Le train est en service (pas isole). */
    public boolean trainOn(int train) {
        return trains[train];
    }

    public int trainsOn() {
        int count = 0;
        for (boolean on : trains) {
            count += on ? 1 : 0;
        }
        return count;
    }

    /** Les trains dont la bache ASG a verse de l'eau au dernier tick (un bit par train). */
    public int asgFlow() {
        return asgFlow;
    }

    /** La vapeur dense de NTM, {@link Fluids#EMPTY} sans NTM. */
    static Fluid hotSteam() {
        return BuiltInRegistries.FLUID.getOptional(HOTSTEAM).orElse(Fluids.EMPTY);
    }

    // -- Le tick -----------------------------------------------------------------------------------

    public void serverTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        ticks++;
        if (ticks % 20L == 1L) {
            LOADED.computeIfAbsent(server.dimension(), key -> ConcurrentHashMap.newKeySet())
                    .add(worldPosition.immutable());
        }
        if (refusedTicks > 0) {
            refusedTicks--;
        }
        boron();
        if (core.canRefuel()) {
            refuel(ticks);
        }
        emergencyFeed();
        core.setInjection(trainsOn() / (double) TRAINS);
        int water = water();
        double q = core.tick(sgLevel(), water * HEAT_PER_MB);
        // l'eau des generateurs de vapeur part en vapeur dense
        waterCarry += q / HEAT_PER_MB;
        int used = Math.min(water, (int) waterCarry);
        waterCarry -= used;
        if (used > 0) {
            waterTank.set(0, FluidResource.of(Fluids.WATER), water - used);
        }
        Fluid steamFluid = hotSteam();
        vented = 0.0d;
        if (steamFluid != Fluids.EMPTY) {
            steamCarry += used * STEAM_PER_MB;
            int made = (int) steamCarry;
            steamCarry -= made;
            int room = STEAM - steam();
            int kept = Math.min(room, made);
            if (kept > 0) {
                steamTank.set(0, FluidResource.of(steamFluid), steam() + kept);
            }
            vented = made - kept;
        }
        if (vented > 0.0d) {
            vent(server);
        } else {
            ventTicks = 0;
        }
        refill();
        if (ticks % 2L == 0L) {
            broadcastRods(server, ticks % 40L == 0L);
        }
        if (ticks % 20L == 0L) {
            second(server);
            history[historyAt] = (short) clamp(core.power() * 1000.0d);
            historyAt = (historyAt + 1) % HISTORY;
            setChanged();
            updateState();
        }
    }

    // -- Les grappes, vues de dehors -----------------------------------------------------------------

    /**
     * Les grappes a envoyer : leur insertion (0 a {@link #ROD_STEPS}), puis leur groupe ; enfin le
     * debit de la coulee du corium (0 a 255) et le stade de l'accident grave.
     */
    public byte[] rodsSnapshot() {
        byte[] out = new byte[EprConsoleNet.Rods.SIZE];
        for (int k = 0; k < EprRods.COUNT; k++) {
            out[k] = (byte) Math.round(core.rod(k) * ROD_STEPS);
            out[EprRods.COUNT + k] = (byte) core.group(k);
        }
        out[2 * EprRods.COUNT] = (byte) Math.round(pour(vesselSeconds) * 255.0d);
        out[2 * EprRods.COUNT + 1] = (byte) core.melt().ordinal();
        return out;
    }

    /**
     * Envoie les grappes aux joueurs proches, si elles ont bouge (ou de toute facon, pour qui vient
     * d'arriver). Personne a portee : rien n'est calcule.
     */
    void broadcastRods(ServerLevel server, boolean always) {
        double x = worldPosition.getX() + 0.5d;
        double y = worldPosition.getY() + Epr.HEIGHT / 2.0d;
        double z = worldPosition.getZ() + 0.5d;
        List<ServerPlayer> near = new ArrayList<>();
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(x, y, z) <= (double) ROD_WATCH * ROD_WATCH) {
                near.add(player);
            }
        }
        if (near.isEmpty()) {
            rodsSent = new byte[0];
            return;
        }
        byte[] now = rodsSnapshot();
        if (!always && Arrays.equals(now, rodsSent)) {
            return;
        }
        rodsSent = now;
        EprConsoleNet.Rods payload = new EprConsoleNet.Rods(worldPosition, now);
        for (ServerPlayer player : near) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /**
     * Cote client : les grappes arrivent. La premiere fois, chacune se pose a sa place ; ensuite elle
     * glisse de la ou on la voit jusqu'a sa place, le temps qui separe deux envois (deux ticks quand
     * elles bougent, dix au plus).
     */
    public void acceptRods(byte[] data, long now) {
        int count = EprRods.COUNT;
        if (data.length < EprConsoleNet.Rods.SIZE) {
            return;
        }
        if (rodTo == null) {
            rodFrom = new float[count];
            rodTo = new float[count];
            rodGroups = new byte[count];
            for (int k = 0; k < count; k++) {
                rodTo[k] = (data[k] & 0xFF) / (float) ROD_STEPS;
                rodFrom[k] = rodTo[k];
            }
            rodSpan = 1.0d;
        } else {
            for (int k = 0; k < count; k++) {
                rodFrom[k] = rodShown(k, now);
                rodTo[k] = (data[k] & 0xFF) / (float) ROD_STEPS;
            }
            rodSpan = Math.max(2.0d, Math.min(10.0d, now - rodLast));
        }
        System.arraycopy(data, count, rodGroups, 0, count);
        pourSeen = (data[2 * count] & 0xFF) / 255.0f;
        meltSeen = data[2 * count + 1];
        rodStart = now;
        rodLast = now;
    }

    /** Cote client : le debit de la coulee du corium par le fond perce (0 a 1). */
    public float pourShown() {
        return pourSeen;
    }

    /** Cote client : le stade de l'accident grave ({@code EprCore.Melt}), tel que le serveur l'a dit. */
    public EprCore.Melt meltShown() {
        EprCore.Melt[] all = EprCore.Melt.values();
        return meltSeen >= 0 && meltSeen < all.length ? all[meltSeen] : EprCore.Melt.NONE;
    }

    /** Cote client : on connait les grappes (le serveur les a envoyees). */
    public boolean rodsKnown() {
        return rodTo != null;
    }

    /**
     * Cote client : l'insertion de la grappe {@code k} a l'instant {@code time} (ticks du monde, la
     * fraction comprise), entre 0 (sortie) et 1 (inseree) ; inseree tant qu'on ne sait rien.
     */
    public float rodShown(int k, double time) {
        if (rodTo == null) {
            return 1.0f;
        }
        double t = Math.max(0.0d, Math.min(1.0d, (time - rodStart) / rodSpan));
        return (float) (rodFrom[k] + (rodTo[k] - rodFrom[k]) * t);
    }

    /** Cote client : le groupe de la grappe {@code k}, celui de depart tant qu'on ne sait rien. */
    public int rodGroup(int k) {
        int group = rodGroups == null ? EprRods.defaultGroup(k) : rodGroups[k];
        return group >= 0 && group < EprRods.GROUPS ? group : 0;
    }

    /** La puissance d'il y a {@code back} secondes (0 : la derniere mesure), en pour mille. */
    public int history(int back) {
        return history[Math.floorMod(historyAt - 1 - back, HISTORY)];
    }

    /** Les baches ASG : sous 30 % d'eau dans les generateurs de vapeur, chaque train en service y verse la sienne. */
    private void emergencyFeed() {
        asgFlow = 0;
        if (sgLevel() >= ASG_START) {
            return;
        }
        int water = water();
        for (int i = 0; i < TRAINS; i++) {
            int give = trains[i] ? Math.min(ASG_RATE, Math.min(asg[i], WATER - water)) : 0;
            if (give > 0) {
                asg[i] -= give;
                water += give;
                asgFlow |= 1 << i;
            }
        }
        if (asgFlow != 0) {
            waterTank.set(0, FluidResource.of(Fluids.WATER), water);
        }
    }

    /** L'eau alimentaire au-dessus de la moitie remplit les baches ASG, puis la bache de l'enceinte. */
    private void refill() {
        int water = water();
        int spare = water - (int) (REFILL_LEVEL * WATER);
        if (spare <= 0) {
            return;
        }
        int used = 0;
        for (int i = 0; i < TRAINS && used < spare; i++) {
            int add = Math.min(ASG_REFILL, Math.min(ASG_MB - asg[i], spare - used));
            if (add > 0) {
                asg[i] += add;
                used += add;
            }
        }
        if (used < spare && core.irwst() < EprCore.IRWST_MB) {
            // l'eau du primaire n'a pas change d'echelle : YIELD mB d'eau alimentaire en font un de la bache
            int offered = Math.min(IRWST_REFILL, spare - used);
            double taken = core.fillIrwst(offered / (double) YIELD);
            used += Math.min(offered, (int) Math.ceil(taken * YIELD));
        }
        if (used > 0) {
            waterTank.set(0, FluidResource.of(Fluids.WATER), water - used);
        }
    }

    /** Une fois par seconde : l'accident grave vu du monde (avertissements, fumees, rejets). */
    private void second(ServerLevel server) {
        Direction facing = getBlockState().getValue(EprBlock.FACING);
        EprCore.Melt melt = core.melt();
        boolean damaged = core.damage() > 0.0d;
        boolean relief = core.reliefOpen();
        if (!primed) {
            primed = true;
            lastMelt = melt;
            lastDamaged = damaged;
            lastRelief = relief;
        }
        if (melt != lastMelt) {
            EprAccident.stage(server, worldPosition, facing, lastMelt, melt);
            lastMelt = melt;
        }
        if (damaged && !lastDamaged && melt == EprCore.Melt.NONE) {
            EprAccident.uncovered(server, worldPosition);
        }
        lastDamaged = damaged;
        if (relief && !lastRelief) {
            EprAccident.relief(server, worldPosition);
        }
        lastRelief = relief;
        if (core.vesselFailed()) {
            if (vesselSeconds < 0.0d) {
                // la cuve cede maintenant, ou avait cede dans une sauvegarde d'avant la coulee : alors son
                // corium n'est pas repandu apres coup
                boolean now = melt == EprCore.Melt.RECUPERATEUR;
                vesselSeconds = now ? core.meltSeconds() : POUR_END;
                if (coriumSpread < 0) {
                    coriumSpread = now ? 0 : Integer.MAX_VALUE;
                }
            } else {
                vesselSeconds += 1.0d;
            }
            breakVessel(server, facing);
            if (coriumSpread >= 0 && coriumSpread < Integer.MAX_VALUE) {
                coriumSpread = EprAccident.spread(server, worldPosition, facing, coriumSpread, vesselSeconds);
            }
        } else {
            vesselSeconds = -1.0d;
            coriumSpread = -1;
        }
        EprAccident.effects(server, worldPosition, facing, core, pour(vesselSeconds));
    }

    /**
     * Le debit de la coulee du corium (0 a 1), {@code seconds} apres que la cuve a cede : plein, puis
     * un quart a {@value #POUR_THIN} s, puis plus rien a {@value #POUR_END} s.
     */
    public static double pour(double seconds) {
        if (seconds < 0.0d) {
            return 0.0d;
        }
        if (seconds < POUR_FULL) {
            return 1.0d;
        }
        if (seconds < POUR_THIN) {
            return 1.0d - 0.75d * (seconds - POUR_FULL) / (POUR_THIN - POUR_FULL);
        }
        return Math.max(0.0d, 0.25d * (POUR_END - seconds) / (POUR_END - POUR_THIN));
    }

    /** Depuis combien de secondes la cuve a cede (-1 : elle tient). */
    public double vesselSeconds() {
        return vesselSeconds;
    }

    /** La cuve a cede : les parties que la breche du fond touche prennent leur modele perce. */
    private void breakVessel(ServerLevel server, Direction facing) {
        int[] cells = EprShapes.BROKEN;
        for (int i = 0; i + 2 < cells.length; i += 3) {
            BlockPos at = Epr.toWorld(worldPosition, facing, cells[i], cells[i + 1], cells[i + 2]);
            BlockState state = server.getBlockState(at);
            if (state.is(DoHyEpr.PART.get()) && state.getValue(EprPartBlock.FACING) == facing
                    && !state.getValue(EprPartBlock.PERCEE)) {
                server.setBlock(at, state.setValue(EprPartBlock.PERCEE, true), Block.UPDATE_CLIENTS);
            }
        }
    }

    /**
     * Ce que le reacteur rayonne par sa porte (RAD/s a un bloc) : son coeur s'il est abime, ses
     * assemblages sortis. Le coeur intact, la double enceinte arrete tout.
     */
    @Override
    public double directRads() {
        double total = coreRads();
        ItemStack spent = items.get(SLOT_SPENT);
        if (!spent.isEmpty()) {
            total += DirectRadiation.itemRads(spent) * spent.getCount();
        }
        return total;
    }

    /** La part du coeur : rien d'intact, 20 RAD/s degrade, 30 fondu, 300 a sec, 3 000 le radier perce. */
    public double coreRads() {
        return switch (core.melt()) {
            case NONE -> DAMAGED_RADS * core.damage();
            case CUVE, RECUPERATEUR -> CONTAINED_RADS;
            case A_SEC -> DRY_RADS;
            case PERCEE -> BREACH_RADS;
        };
    }

    /** Le bore de la case passe dans la reserve. */
    private void boron() {
        ItemStack stack = items.get(SLOT_BORON);
        double each = boronValue(stack);
        if (each <= 0.0d || core.reserve() + each > EprCore.BORON_MAX * 4) {
            return;
        }
        core.addReserve(each);
        stack.shrink(1);
        setChanged();
    }

    /** La cuve ouverte : decharger les epuises, charger les neufs (en borant d'abord s'il le faut). */
    private void refuel(long time) {
        ItemStack fresh = items.get(SLOT_FUEL);
        EprFuel next = fuelOf(fresh);
        if (next != null && core.loaded() < EprCore.CORE && core.marginWith(next) < EprCore.MARGIN_REFUEL) {
            core.borate(10.0d);
        }
        if (time % 10L != 0L) {
            return;
        }
        int spent = core.mostBurnt(unloadAll ? 0.0d : 0.999d);
        if (spent >= 0) {
            discharge(spent);
        } else {
            unloadAll = false;
        }
        if (unloadAll) {
            return;
        }
        if (next != null && core.load(next)) {
            fresh.shrink(1);
            setChanged();
        }
    }

    /** Sort un assemblage de la cuve ouverte vers la case des decharges : rend vrai s'il est sorti. */
    public boolean discharge(int index) {
        EprFuel fuel = core.fuel(index);
        if (fuel == null) {
            return false;
        }
        ItemStack out = spentItem(fuel, wornOut(index));
        ItemStack slot = items.get(SLOT_SPENT);
        if (out.isEmpty() || (!slot.isEmpty() && (!ItemStack.isSameItemSameComponents(slot, out)
                || slot.getCount() >= slot.getMaxStackSize()))) {
            return false;
        }
        if (core.unload(index) == null) {
            return false;
        }
        if (slot.isEmpty()) {
            items.set(SLOT_SPENT, out);
        } else {
            slot.grow(1);
        }
        setChanged();
        return true;
    }

    /** L'usure d'un assemblage a sa sortie : un coeur degrade ne rend que des assemblages chauds. */
    private double wornOut(int index) {
        return core.damage() > 0.0d ? 1.0d : core.burnup(index);
    }

    /** Un assemblage sorti : chaud (a refroidir en piscine) s'il a servi, neuf sinon. */
    static ItemStack spentItem(EprFuel fuel, double burnup) {
        String path = burnup < 0.05d ? "pwr_fuel_" + fuel.id : "pwr_fuel_hot_" + fuel.id;
        Item item = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("hbm", path)).orElse(null);
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** Le combustible d'un objet (un assemblage neuf de NTM), ou {@code null}. */
    public static EprFuel fuelOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return "hbm".equals(id.getNamespace()) ? EprFuel.byPath(id.getPath()) : null;
    }

    /** Ce qu'un objet apporte de bore (ppm du primaire), 0 s'il n'en est pas. */
    public static double boronValue(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0.0d;
        }
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id.equals(BORON_POWDER) || id.equals(BORON_INGOT)) {
            return 50.0d;
        }
        return id.equals(BORAX) ? 20.0d : 0.0d;
    }

    /** Les soupapes de decharge a l'atmosphere : de la vapeur devant les brides des tubulures chaudes. */
    private void vent(ServerLevel server) {
        ventTicks++;
        if (ventTicks % 4 != 1) {
            return;
        }
        Direction facing = getBlockState().getValue(EprBlock.FACING);
        for (EprPorts.Port port : EprPorts.STEAM) {
            BlockPos cell = Epr.toWorld(worldPosition, facing, port.x(), port.y(), port.z());
            Direction out = EprPorts.toWorld(facing, port.side());
            server.sendParticles(ParticleTypes.CLOUD, cell.getX() + 0.5d + out.getStepX() * 0.9d,
                    cell.getY() + 0.5d, cell.getZ() + 0.5d + out.getStepZ() * 0.9d, 3, 0.15d, 0.15d, 0.15d, 0.05d);
        }
        if (ventTicks % 40 == 1) {
            server.playSound(null, worldPosition.above(9), SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.5f,
                    0.6f);
        }
    }

    /** L'etat du bloc : les voyants de la porte (arret, marche, alarme), le corium derriere les hublots. */
    public void updateState() {
        BlockState state = getBlockState();
        if (!state.hasProperty(EprBlock.ETAT) || !state.hasProperty(EprBlock.CORIUM)) {
            return;
        }
        EprBlock.Etat etat = switch (core.mode()) {
            case MARCHE -> core.waitingForBoron() ? EprBlock.Etat.ALARME : EprBlock.Etat.MARCHE;
            case AU -> EprBlock.Etat.ALARME;
            default -> core.damage() > 0.0d || core.melt() != EprCore.Melt.NONE ? EprBlock.Etat.ALARME
                    : EprBlock.Etat.ARRET;
        };
        EprCore.Melt melt = core.melt();
        boolean corium = melt == EprCore.Melt.RECUPERATEUR || melt == EprCore.Melt.A_SEC
                || melt == EprCore.Melt.PERCEE;
        BlockState next = state.setValue(EprBlock.ETAT, etat).setValue(EprBlock.CORIUM, corium);
        if (next != state && level != null) {
            level.setBlock(worldPosition, next, Block.UPDATE_CLIENTS);
        }
    }

    // -- Les commandes (porte, ecran) --------------------------------------------------------------

    /** Le bouton marche/arret de la porte : demarre, arrete, ou rearme apres un arret d'urgence. */
    public String toggle() {
        String said;
        switch (core.mode()) {
            case MARCHE -> {
                core.stop();
                said = "Arret normal : les grappes descendent.";
            }
            case AU -> said = core.rearm() ? "Arret d'urgence rearme : le reacteur est a l'arret."
                    : "Rearmement impossible : les grappes tombent encore.";
            default -> {
                int blocker = startBlocker();
                if (blocker != 0) {
                    said = refusalText(blocker);
                    refused = blocker;
                    refusedTicks = 80;
                } else {
                    said = core.start() ? "Demarrage : grappes d'arret, puis approche de la criticite par dilution."
                            : "Demarrage impossible.";
                }
            }
        }
        updateState();
        setChanged();
        return said;
    }

    /** Ce qui empeche de demarrer : 0 rien, sinon un {@code EprMenu.REFUSED_*}. */
    public int startBlocker() {
        if (core.melt() != EprCore.Melt.NONE) {
            return EprMenu.REFUSED_MELTED;
        }
        if (core.damage() > 0.0d) {
            return EprMenu.REFUSED_DAMAGED;
        }
        if (core.inventory() < 0.9d * EprCore.PRIMARY_MB) {
            return EprMenu.REFUSED_WATER;
        }
        if (trainsOn() < TRAINS_TO_START) {
            return EprMenu.REFUSED_TRAINS;
        }
        return core.loaded() == 0 ? EprMenu.REFUSED_EMPTY : 0;
    }

    /** Pourquoi le reacteur ne peut pas demarrer, en clair ({@code null} : rien ne l'empeche). */
    public String refusal() {
        int blocker = startBlocker();
        return blocker == 0 ? null : refusalText(blocker);
    }

    static String refusalText(int blocker) {
        return switch (blocker) {
            case EprMenu.REFUSED_MELTED -> "Demarrage impossible : le coeur a fondu.";
            case EprMenu.REFUSED_DAMAGED -> "Demarrage impossible : le coeur est endommage, videz la cuve.";
            case EprMenu.REFUSED_WATER -> "Demarrage impossible : le primaire manque d'eau, l'injection de securite"
                    + " le remplit.";
            case EprMenu.REFUSED_TRAINS -> "Demarrage impossible : il faut deux trains de sauvegarde en service.";
            default -> "Demarrage impossible : il faut des assemblages dans la cuve.";
        };
    }

    /** Les boutons de la salle de commande ({@link EprMenu}). */
    public boolean button(int id, Player player) {
        switch (id) {
            case EprMenu.BUTTON_TOGGLE -> {
                int before = refusedTicks;
                String said = toggle();
                if (player instanceof ServerPlayer server) {
                    boolean no = refusedTicks > before;
                    server.sendSystemMessage(Component.literal(said)
                            .withStyle(no ? ChatFormatting.RED : ChatFormatting.GRAY));
                }
            }
            case EprMenu.BUTTON_SCRAM -> core.scram(EprCore.Trip.MANUEL);
            case EprMenu.BUTTON_MINUS_10 -> core.setSetpoint(core.setpoint() - 0.10d);
            case EprMenu.BUTTON_MINUS_1 -> core.setSetpoint(core.setpoint() - 0.01d);
            case EprMenu.BUTTON_PLUS_1 -> core.setSetpoint(core.setpoint() + 0.01d);
            case EprMenu.BUTTON_PLUS_10 -> core.setSetpoint(core.setpoint() + 0.10d);
            case EprMenu.BUTTON_UNLOAD -> unloadAll = core.canRefuel() && !unloadAll;
            case EprMenu.BUTTON_TRAIN_1, EprMenu.BUTTON_TRAIN_2, EprMenu.BUTTON_TRAIN_3, EprMenu.BUTTON_TRAIN_4 -> {
                int train = id - EprMenu.BUTTON_TRAIN_1;
                trains[train] = !trains[train];
            }
            default -> {
                return false;
            }
        }
        updateState();
        setChanged();
        return true;
    }

    /** Tout sortir de la cuve ouverte, un assemblage tous les dix ticks. */
    public boolean unloading() {
        return unloadAll;
    }

    // -- Les commandes du pupitre --------------------------------------------------------------------

    /** Pilotage manuel ou automatique. */
    public void setManual(boolean on) {
        core.setManual(on);
        updateState();
        setChanged();
    }

    /**
     * Demande une extraction (0 a 100 %) aux grappes des assemblages choisis ; rend le nombre de
     * grappes qui l'ont prise (aucune hors du pilotage manuel, ou a l'arret).
     */
    public int extract(boolean[] assemblies, int percent) {
        double insertion = 1.0d - Math.max(0, Math.min(100, percent)) / 100.0d;
        int taken = 0;
        for (int k = 0; k < EprRods.COUNT; k++) {
            if (assemblies[EprRods.assemblyOf(k)] && core.demand(k, insertion)) {
                taken++;
            }
        }
        if (taken > 0) {
            setChanged();
        }
        return taken;
    }

    /** Range les grappes des assemblages choisis dans un groupe de couleur ; rend leur nombre. */
    public int assign(boolean[] assemblies, int group) {
        int moved = 0;
        for (int k = 0; k < EprRods.COUNT; k++) {
            if (assemblies[EprRods.assemblyOf(k)] && group >= 0 && group < EprRods.GROUPS) {
                core.setGroup(k, group);
                moved++;
            }
        }
        if (moved > 0) {
            setChanged();
        }
        return moved;
    }

    /** La cible de bore du pilotage manuel (ppm). */
    public void boronTarget(double ppm) {
        core.setBoronTarget(ppm);
        setChanged();
    }

    /** Les mesures pour la salle de commande, en entiers de 16 bits. */
    public ContainerData data() {
        return new ContainerData() {
            @Override
            public int get(int index) {
                return measure(index);
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return EprMenu.DATA_SIZE;
            }
        };
    }

    private static int clamp(double value) {
        return (int) Math.max(-32_768.0d, Math.min(32_767.0d, Math.round(value)));
    }

    private int measure(int index) {
        if (index >= EprMenu.MAP) {
            int first = (index - EprMenu.MAP) * 2;
            int packed = (assemblyByte(first) << 8) | assemblyByte(first + 1);
            return (short) packed;
        }
        return switch (index) {
            case EprMenu.MODE -> core.mode().ordinal();
            case EprMenu.TRIP -> core.trip().ordinal();
            case EprMenu.POWER -> clamp(core.power() * 1000.0d);
            case EprMenu.SETPOINT -> clamp(core.setpoint() * 100.0d);
            case EprMenu.TARGET -> clamp(core.target() * 1000.0d);
            case EprMenu.CEILING -> clamp(core.ceiling() * 100.0d);
            case EprMenu.T_AVG -> clamp(core.tAvg() * 10.0d);
            case EprMenu.T_HOT -> clamp(core.tHot() * 10.0d);
            case EprMenu.T_COLD -> clamp(core.tCold() * 10.0d);
            case EprMenu.PRESSURE -> clamp(core.pressure() * 10.0d);
            case EprMenu.T_FUEL -> clamp(core.tFuel());
            case EprMenu.STOP -> clamp(core.stopBank() * 1000.0d);
            case EprMenu.PILOT -> clamp(core.pilot() * 1000.0d);
            case EprMenu.BORON -> clamp(core.boron());
            case EprMenu.RESERVE -> clamp(core.reserve());
            case EprMenu.XENON -> clamp(core.xenonPcm());
            case EprMenu.RHO -> clamp(core.reactivity());
            case EprMenu.PERIOD -> Double.isInfinite(core.period()) ? -1 : clamp(core.period() * 10.0d);
            case EprMenu.HEAT -> clamp(core.heat() / 100.0d);
            case EprMenu.DECAY -> clamp(core.decayHeat() / 10.0d);
            case EprMenu.SG_LEVEL -> clamp(sgLevel() * 1000.0d);
            // l'eau et la vapeur vont a l'ecran en entiers courts, a l'echelle d'avant : il multiplie par YIELD
            case EprMenu.STEAM_RATE -> clamp(core.removed() / HEAT_PER_MB * STEAM_PER_MB / YIELD);
            case EprMenu.VENTED -> vented > 0.0d ? Math.max(1, clamp(vented / YIELD)) : 0;
            case EprMenu.STEAM_TANK -> clamp(steam() / (1000.0d * YIELD));
            case EprMenu.WATER -> clamp(water() / (1000.0d * YIELD));
            case EprMenu.LOADED -> core.loaded();
            case EprMenu.SPENT -> core.spent();
            case EprMenu.BURNUP -> clamp(core.averageBurnup() * 1000.0d);
            case EprMenu.HOTTEST -> clamp(core.hottest());
            case EprMenu.FLAGS -> (core.waitingForBoron() ? EprMenu.FLAG_BORON : 0)
                    | (core.canRefuel() ? EprMenu.FLAG_REFUEL : 0) | (unloadAll ? EprMenu.FLAG_UNLOAD : 0)
                    | (core.manual() ? EprMenu.FLAG_MANUAL : 0) | (core.rodsAligned() ? 0 : EprMenu.FLAG_SKEWED);
            case EprMenu.ASG_1, EprMenu.ASG_2, EprMenu.ASG_3, EprMenu.ASG_4 ->
                    clamp(asg[index - EprMenu.ASG_1] * 1000.0d / ASG_MB);
            case EprMenu.SAFETY -> safetyBits();
            case EprMenu.IRWST -> clamp(core.irwst() * 1000.0d / EprCore.IRWST_MB);
            case EprMenu.INVENTORY -> clamp(core.inventory() * 1000.0d / EprCore.PRIMARY_MB);
            case EprMenu.INJECTED -> clamp(core.injected());
            case EprMenu.T_CORE -> clamp(core.tCore());
            case EprMenu.DAMAGE -> clamp(core.damage() * 1000.0d);
            case EprMenu.MELT -> core.melt().ordinal();
            case EprMenu.EROSION -> clamp(core.erosion() * 1000.0d);
            case EprMenu.MELT_TIME -> clamp(core.meltSeconds());
            case EprMenu.DOSE -> clamp(directRads() * 10.0d);
            case EprMenu.REFUSAL -> refusedTicks > 0 ? refused : 0;
            default -> 0;
        };
    }

    /** Les trains en service (bits 0 a 3), ceux dont l'ASG verse (4 a 7), l'injection, les soupapes. */
    private int safetyBits() {
        int bits = asgFlow << 4;
        for (int i = 0; i < TRAINS; i++) {
            bits |= trains[i] ? 1 << i : 0;
        }
        bits |= core.injected() > 0.0d ? EprMenu.SAFETY_INJECTING : 0;
        bits |= core.reliefOpen() ? EprMenu.SAFETY_RELIEF : 0;
        return bits;
    }

    /** Un octet de la carte du coeur : le type (15 : vide) et l'epuisement en seize crans. */
    private int assemblyByte(int index) {
        if (index >= EprCore.CORE) {
            return 0xF0;
        }
        EprFuel fuel = core.fuel(index);
        if (fuel == null) {
            return 0xF0;
        }
        int level = (int) Math.min(15, Math.floor(core.burnup(index) * 15.999d));
        return (Math.min(14, fuel.ordinal()) << 4) | level;
    }

    /** Verse dans les cases ce que le joueur tient : assemblages neufs ou bore. Rend le nombre pris. */
    public int insert(Player player, ItemStack held) {
        int slot = fuelOf(held) != null ? SLOT_FUEL : boronValue(held) > 0.0d ? SLOT_BORON : -1;
        if (slot < 0) {
            return 0;
        }
        ItemStack here = items.get(slot);
        if (!here.isEmpty() && !ItemStack.isSameItemSameComponents(here, held)) {
            return 0;
        }
        int room = held.getMaxStackSize() - here.getCount();
        int moved = Math.min(room, held.getCount());
        if (moved <= 0) {
            return 0;
        }
        if (here.isEmpty()) {
            items.set(slot, held.copyWithCount(moved));
        } else {
            here.grow(moved);
        }
        if (!player.getAbilities().instabuild) {
            held.shrink(moved);
        }
        setChanged();
        return moved;
    }

    // -- La sauvegarde -----------------------------------------------------------------------------

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("water", water());
        output.putInt("steam", steam());
        output.putInt("yield", YIELD);
        double[] state = core.saveState();
        output.putInt("core_size", state.length);
        for (int i = 0; i < state.length; i++) {
            output.putDouble("core_" + i, state[i]);
        }
        output.putIntArray("types", core.saveTypes());
        output.putIntArray("burnup", core.saveBurnup());
        output.putIntArray("rods", core.saveRods());
        output.putIntArray("asg", asg.clone());
        int off = 0;
        for (int i = 0; i < TRAINS; i++) {
            off |= trains[i] ? 0 : 1 << i;
        }
        output.putInt("trains_off", off);
        output.putDouble("cuve_cedee", vesselSeconds);
        output.putInt("corium_etale", coriumSpread);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ContainerHelper.loadAllItems(input, items);
        // l'eau, la vapeur et les baches sont a l'echelle du rendement : une sauvegarde d'avant lui (sans
        // "yield", rendement 1) est convertie, pour retrouver ses niveaux et non un reacteur presque a sec
        int savedYield = Math.max(1, input.getIntOr("yield", 1));
        int water = scaled(input.getIntOr("water", 0), savedYield, WATER);
        int steam = scaled(input.getIntOr("steam", 0), savedYield, STEAM);
        if (water > 0) {
            waterTank.set(0, FluidResource.of(Fluids.WATER), water);
        }
        if (steam > 0 && hotSteam() != Fluids.EMPTY) {
            steamTank.set(0, FluidResource.of(hotSteam()), steam);
        }
        int size = Math.max(0, Math.min(64, input.getIntOr("core_size", 0)));
        if (size > 0) {
            double[] state = new double[size];
            for (int i = 0; i < size; i++) {
                state[i] = input.getDoubleOr("core_" + i, 0.0d);
            }
            core.loadState(state);
        }
        core.loadAssemblies(input.getIntArray("types").orElse(null), input.getIntArray("burnup").orElse(null));
        core.loadRods(input.getIntArray("rods").orElse(null));
        int[] savedAsg = input.getIntArray("asg").orElse(null);
        for (int i = 0; i < TRAINS; i++) {
            asg[i] = savedAsg != null && i < savedAsg.length ? scaled(savedAsg[i], savedYield, ASG_MB) : ASG_MB;
        }
        int off = input.getIntOr("trains_off", 0);
        for (int i = 0; i < TRAINS; i++) {
            trains[i] = (off & (1 << i)) == 0;
        }
        vesselSeconds = input.getDoubleOr("cuve_cedee", -1.0d);
        coriumSpread = input.getIntOr("corium_etale", -1);
    }

    /** Une quantite du secondaire (mB) sauvegardee a un autre rendement, ramenee a celui-ci et bornee. */
    static int scaled(int amount, int savedYield, int max) {
        return (int) Math.max(0L, Math.min(max, (long) amount * YIELD / savedYield));
    }

    // -- Les cases (entonnoirs, convoyeurs) --------------------------------------------------------

    @Override
    public int[] getSlotsForFace(Direction side) {
        return SLOTS;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return slot == SLOT_SPENT;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_FUEL -> fuelOf(stack) != null;
            case SLOT_BORON -> boronValue(stack) > 0.0d;
            default -> false;
        };
    }

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        ItemStack out = ContainerHelper.removeItem(items, slot, count);
        if (!out.isEmpty()) {
            setChanged();
        }
        return out;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        setChanged();
    }

    /** La salle de commande reste ouverte a 16 blocs de la porte : on l'ouvre de partout sur le reacteur. */
    @Override
    public boolean stillValid(Player player) {
        return level != null && level.getBlockEntity(worldPosition) == this
                && player.distanceToSqr(worldPosition.getX() + 0.5d, worldPosition.getY() + 7.5d,
                worldPosition.getZ() + 0.5d) <= 16.0d * 16.0d;
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    /**
     * Le reacteur disparait (casse, souffle) : ses cases tombent (le jeu s'en charge pour un
     * {@code Container}), et les assemblages de la cuve avec, neufs ou chauds ; le coeur fondu, rien
     * que son corium, laisse sur place.
     */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level == null || level.isClientSide()) {
            return;
        }
        if (state.hasProperty(EprBlock.FACING)) {
            EprAccident.broken(level, pos, state.getValue(EprBlock.FACING), core);
        }
        if (core.melt() != EprCore.Melt.NONE) {
            // le coeur fondu n'a plus d'assemblages : son corium reste sur place (EprAccident)
            core.loadAssemblies(null, null);
            return;
        }
        for (int i = 0; i < EprCore.CORE; i++) {
            EprFuel fuel = core.fuel(i);
            if (fuel != null) {
                ItemStack out = spentItem(fuel, wornOut(i));
                if (!out.isEmpty()) {
                    Block.popResource(level, pos, out);
                }
            }
        }
        core.loadAssemblies(null, null);
    }

    /** L'eau alimentaire : elle n'entre que de l'eau, et rien n'en sort par les tuyaux. */
    private static final class WaterTank extends FluidStacksResourceHandler {

        WaterTank() {
            super(1, WATER);
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            return !resource.isEmpty() && resource.getFluid() == Fluids.WATER;
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            return 0;
        }
    }

    /** La vapeur dense : rien n'y entre par les tuyaux, tout en sort. */
    private static final class SteamTank extends FluidStacksResourceHandler {

        SteamTank() {
            super(1, STEAM);
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            return false;
        }
    }
}
