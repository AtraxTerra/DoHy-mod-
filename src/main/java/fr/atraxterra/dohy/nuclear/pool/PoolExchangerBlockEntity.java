package fr.atraxterra.dohy.nuclear.pool;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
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
 * L'echangeur de piscine : pose contre l'eau d'une piscine de combustible, il la refroidit avec le
 * caloporteur de NTM NEXT. Le caloporteur froid ({@code hbm:coolant}) entre par un tuyau de NTM, le
 * caloporteur chaud ({@code hbm:coolant_hot}) en sort par un autre ; au joueur de le refroidir avec
 * les machines de NTM (le rechauffeur a echange de chaleur, qui en tire de la chaleur pour une
 * chaudiere, et le rend froid).
 *
 * <p>Chaque mB de caloporteur emporte 300 TU, comme chez NTM ({@code coolant} -> {@code coolant_hot}).
 * L'echangeur retire 25 TU/t par degre d'eau au-dessus de 20, au plus 1 500 TU/t (5 mB/t) : un seul
 * suffit a une grande piscine.
 *
 * <p>Ses deux cuves (8 000 mB chacune) sont offertes aux tuyaux sur toutes ses faces, par la capacite
 * de fluide de NeoForge : la froide ne prend que du caloporteur froid et ne rend rien, la chaude ne
 * prend rien et rend le caloporteur chaud.
 */
public class PoolExchangerBlockEntity extends BlockEntity {

    public static final int CAPACITY = 8000;
    static final double PER_MB = 300.0d;
    static final double CONDUCTANCE = 25.0d;
    static final double MAX_RATE = 1500.0d;
    static final double COLD = 20.0d;

    private static final Identifier COOLANT = Identifier.fromNamespaceAndPath("hbm", "coolant");
    private static final Identifier COOLANT_HOT = Identifier.fromNamespaceAndPath("hbm", "coolant_hot");

    private final Tank tank = new Tank();
    private double carry;
    private double rate;
    private long saved = -1L;

    public PoolExchangerBlockEntity(BlockPos pos, BlockState state) {
        super(DoHyPool.EXCHANGER_TYPE.get(), pos, state);
    }

    /** Les deux cuves, telles que les tuyaux et les recipients les voient. */
    public FluidStacksResourceHandler tank() {
        return tank;
    }

    /** Le caloporteur froid de NTM, {@link Fluids#EMPTY} sans NTM. */
    static Fluid coolant() {
        return BuiltInRegistries.FLUID.getOptional(COOLANT).orElse(Fluids.EMPTY);
    }

    /** Le caloporteur chaud de NTM, {@link Fluids#EMPTY} sans NTM. */
    static Fluid hotCoolant() {
        return BuiltInRegistries.FLUID.getOptional(COOLANT_HOT).orElse(Fluids.EMPTY);
    }

    public int cold() {
        return tank.getAmountAsInt(0);
    }

    public int hot() {
        return tank.getAmountAsInt(1);
    }

    /** Ce qu'il a retire au dernier pas, en TU/t. */
    public double rate() {
        return rate;
    }

    /**
     * Un pas de {@code ticks} ticks de la piscine, l'eau a {@code water} degres : l'echangeur fait
     * passer du caloporteur froid au chaud et rend la chaleur qu'il a emportee (en TU).
     */
    double cool(double water, int ticks) {
        Fluid cold = coolant();
        Fluid hot = hotCoolant();
        if (cold == Fluids.EMPTY || hot == Fluids.EMPTY || water <= COLD) {
            carry = 0.0d;
            rate = 0.0d;
            return 0.0d;
        }
        double wanted = Math.min(MAX_RATE, CONDUCTANCE * (water - COLD)) * ticks + carry;
        int wish = (int) (wanted / PER_MB);
        int done = Math.min(wish, Math.min(cold(), CAPACITY - hot()));
        if (done <= 0) {
            carry = 0.0d;
            rate = 0.0d;
            return 0.0d;
        }
        tank.set(0, FluidResource.of(cold), cold() - done);
        tank.set(1, FluidResource.of(hot), hot() + done);
        carry = done == wish ? Math.min(PER_MB, wanted - done * PER_MB) : 0.0d;
        rate = done * PER_MB / ticks;
        setChanged();
        return done * PER_MB;
    }

    /** Chaque seconde : ce que les tuyaux ont verse ou pris est enregistre. */
    void serverTick() {
        if (!(level instanceof ServerLevel server) || server.getGameTime() % 20L != 0L) {
            return;
        }
        long now = ((long) cold() << 32) | hot();
        if (now != saved) {
            saved = now;
            setChanged();
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("cold", cold());
        output.putInt("hot", hot());
        output.putDouble("carry", carry);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        int cold = Math.max(0, Math.min(CAPACITY, input.getIntOr("cold", 0)));
        int hot = Math.max(0, Math.min(CAPACITY, input.getIntOr("hot", 0)));
        if (cold > 0 && coolant() != Fluids.EMPTY) {
            tank.set(0, FluidResource.of(coolant()), cold);
        }
        if (hot > 0 && hotCoolant() != Fluids.EMPTY) {
            tank.set(1, FluidResource.of(hotCoolant()), hot);
        }
        carry = input.getDoubleOr("carry", 0.0d);
        saved = ((long) cold() << 32) | hot();
    }

    /** La cuve froide (0) ne prend que du caloporteur froid ; la chaude (1) ne prend rien et rend tout. */
    private static final class Tank extends FluidStacksResourceHandler {

        Tank() {
            super(2, CAPACITY);
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            return index == 0 && !resource.isEmpty() && resource.getFluid() == coolant();
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            return index == 1 ? super.extract(index, resource, amount, transaction) : 0;
        }
    }
}
