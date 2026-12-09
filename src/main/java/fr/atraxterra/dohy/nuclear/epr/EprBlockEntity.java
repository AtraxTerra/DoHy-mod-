package fr.atraxterra.dohy.nuclear.epr;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * Le reacteur EPR en marche : son coeur ({@link EprCore}), ses generateurs de vapeur, son
 * combustible et son bore.
 *
 * <h2>L'eau et la vapeur</h2>
 *
 * <p>L'eau alimentaire ({@code minecraft:water}, l'eau de NTM) entre par les piquages bleus des
 * flancs du radier et remplit les generateurs de vapeur (4 millions de mB, le niveau). La chaleur
 * qu'ils reprennent au primaire la vaporise en vapeur dense de NTM ({@code hbm:hotsteam}, 300
 * degres) : 220 TU par mB d'eau, qui donne 10 mB de vapeur dense, comme chez NTM (l'eau en vapeur,
 * puis la vapeur en vapeur dense). La vapeur sort par les vannes d'isolement des quatre coins, vers
 * les turbines de NTM (1 million de mB en reserve) ; si personne ne la prend, les soupapes de
 * decharge a l'atmosphere la rejettent, et l'eau est perdue.
 *
 * <h2>Le combustible et le bore</h2>
 *
 * <p>Trois cases, que les entonnoirs et convoyeurs atteignent par la porte et le radier : les
 * assemblages neufs ({@code hbm:pwr_fuel_*}), le bore (la poudre ou le lingot de bore de NTM,
 * 50 ppm ; le borax, 20 ppm), et les assemblages decharges ({@code hbm:pwr_fuel_hot_*}, a refroidir
 * en piscine). Le rechargement se fait tout seul quand la cuve est ouverte (a l'arret, grappes en
 * bas) : les assemblages epuises sortent, les neufs entrent, si la marge d'arret le permet (sinon le
 * primaire est d'abord bore).
 */
public class EprBlockEntity extends BlockEntity implements WorldlyContainer {

    public static final int WATER = 4_000_000;
    public static final int STEAM = 1_000_000;
    /** La chaleur d'un mB d'eau jusqu'a la vapeur dense : 200 TU pour la vaporiser, 20 pour la secher. */
    public static final double HEAT_PER_MB = 220.0d;
    /** Un mB d'eau donne 10 mB de vapeur dense. */
    public static final int STEAM_PER_MB = 10;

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

    public EprBlockEntity(BlockPos pos, BlockState state) {
        super(DoHyEpr.EPR_TYPE.get(), pos, state);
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
        boron();
        if (core.canRefuel()) {
            refuel(ticks);
        }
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
        if (ticks % 20L == 0L) {
            setChanged();
            updateState();
        }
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
        ItemStack out = spentItem(fuel, core.burnup(index));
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

    /** Les soupapes de decharge a l'atmosphere : de la vapeur aux quatre coins, un sifflement. */
    private void vent(ServerLevel server) {
        ventTicks++;
        if (ventTicks % 4 != 1) {
            return;
        }
        Direction facing = getBlockState().getValue(EprBlock.FACING);
        int[][] corners = {{0, 0}, {4, 0}, {0, 4}, {4, 4}};
        for (int[] corner : corners) {
            BlockPos top = Epr.toWorld(worldPosition, facing, corner[0], 13, corner[1]);
            server.sendParticles(ParticleTypes.CLOUD, top.getX() + 0.5d, top.getY() + 1.2d, top.getZ() + 0.5d, 3,
                    0.2d, 0.3d, 0.2d, 0.05d);
        }
        if (ventTicks % 40 == 1) {
            server.playSound(null, worldPosition.above(13), SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.5f,
                    0.6f);
        }
    }

    /** L'etat du bloc : les voyants de la porte (arret, marche, alarme). */
    public void updateState() {
        BlockState state = getBlockState();
        if (!state.hasProperty(EprBlock.ETAT)) {
            return;
        }
        EprBlock.Etat etat = switch (core.mode()) {
            case MARCHE -> core.waitingForBoron() ? EprBlock.Etat.ALARME : EprBlock.Etat.MARCHE;
            case AU -> EprBlock.Etat.ALARME;
            default -> EprBlock.Etat.ARRET;
        };
        if (state.getValue(EprBlock.ETAT) != etat && level != null) {
            level.setBlock(worldPosition, state.setValue(EprBlock.ETAT, etat), Block.UPDATE_CLIENTS);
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
            default -> said = core.start() ? "Demarrage : grappes d'arret, puis approche de la criticite par dilution."
                    : "Demarrage impossible : il faut des assemblages dans la cuve.";
        }
        updateState();
        setChanged();
        return said;
    }

    /** Les boutons de la salle de commande ({@link EprMenu}). */
    public boolean button(int id, Player player) {
        switch (id) {
            case EprMenu.BUTTON_TOGGLE -> toggle();
            case EprMenu.BUTTON_SCRAM -> core.scram(EprCore.Trip.MANUEL);
            case EprMenu.BUTTON_MINUS_10 -> core.setSetpoint(core.setpoint() - 0.10d);
            case EprMenu.BUTTON_MINUS_1 -> core.setSetpoint(core.setpoint() - 0.01d);
            case EprMenu.BUTTON_PLUS_1 -> core.setSetpoint(core.setpoint() + 0.01d);
            case EprMenu.BUTTON_PLUS_10 -> core.setSetpoint(core.setpoint() + 0.10d);
            case EprMenu.BUTTON_UNLOAD -> unloadAll = core.canRefuel() && !unloadAll;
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
            case EprMenu.STEAM_RATE -> clamp(core.removed() / HEAT_PER_MB * STEAM_PER_MB);
            case EprMenu.VENTED -> clamp(vented);
            case EprMenu.STEAM_TANK -> clamp(steam() / 1000.0d);
            case EprMenu.WATER -> clamp(water() / 1000.0d);
            case EprMenu.LOADED -> core.loaded();
            case EprMenu.SPENT -> core.spent();
            case EprMenu.BURNUP -> clamp(core.averageBurnup() * 1000.0d);
            case EprMenu.HOTTEST -> clamp(core.hottest());
            case EprMenu.FLAGS -> (core.waitingForBoron() ? EprMenu.FLAG_BORON : 0)
                    | (core.canRefuel() ? EprMenu.FLAG_REFUEL : 0) | (unloadAll ? EprMenu.FLAG_UNLOAD : 0);
            default -> 0;
        };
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
        double[] state = core.saveState();
        output.putInt("core_size", state.length);
        for (int i = 0; i < state.length; i++) {
            output.putDouble("core_" + i, state[i]);
        }
        output.putIntArray("types", core.saveTypes());
        output.putIntArray("burnup", core.saveBurnup());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ContainerHelper.loadAllItems(input, items);
        int water = Math.max(0, Math.min(WATER, input.getIntOr("water", 0)));
        int steam = Math.max(0, Math.min(STEAM, input.getIntOr("steam", 0)));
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
     * {@code Container}), et les assemblages de la cuve avec, neufs ou chauds.
     */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level == null || level.isClientSide()) {
            return;
        }
        for (int i = 0; i < EprCore.CORE; i++) {
            EprFuel fuel = core.fuel(i);
            if (fuel != null) {
                ItemStack out = spentItem(fuel, core.burnup(i));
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
