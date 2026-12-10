package fr.atraxterra.dohy.nuclear.pool;

import fr.atraxterra.dohy.DoHyAttachments;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;

/**
 * Ce que le joueur lit d'une piscine : clic droit sur un echangeur, clic droit accroupi la main vide
 * sur un ratelier.
 */
final class PoolReports {

    private PoolReports() {
    }

    /** L'echangeur : l'eau qu'il touche, ce qu'il en retire, ses cuves. */
    static void exchanger(ServerLevel level, BlockPos pos, PoolExchangerBlockEntity exchanger, Player player) {
        if (!(player instanceof ServerPlayer target)) {
            return;
        }
        if (PoolExchangerBlockEntity.coolant() == Fluids.EMPTY) {
            target.sendSystemMessage(Component.literal("Echangeur de piscine : il lui faut le caloporteur de NTM NEXT.")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        Pool pool = Pool.scan(level, pos, level.getGameTime());
        if (pool == null) {
            target.sendSystemMessage(Component.literal("Echangeur de piscine : pas d'eau contre lui. Pose-le contre"
                    + " l'eau de la piscine, et branche-lui deux tuyaux de NTM (caloporteur froid, chaud).")
                    .withStyle(ChatFormatting.GRAY));
        } else {
            target.sendSystemMessage(Component.literal("Echangeur de piscine : " + water(level, pool)
                    + ", il en retire " + tu(exchanger.rate()) + ".").withStyle(ChatFormatting.AQUA));
        }
        target.sendSystemMessage(Component.literal("Caloporteur froid " + exchanger.cold() + " / "
                + PoolExchangerBlockEntity.CAPACITY + " mB, chaud " + exchanger.hot() + " / "
                + PoolExchangerBlockEntity.CAPACITY + " mB.").withStyle(ChatFormatting.GRAY));
    }

    /** Le ratelier : ce qu'il contient, ce qu'il chauffe, l'eau autour. */
    static void rack(ServerLevel level, BlockPos pos, BlockEntity rack, Player player) {
        if (!(player instanceof ServerPlayer target)) {
            return;
        }
        int full = rack instanceof Container inventory ? PoolRack.filled(inventory) : 0;
        Pool pool = Pool.scan(level, pos, level.getGameTime());
        double temperature = rack.getData(DoHyAttachments.RACK_HEAT).temperature();
        double heat = DecayHeat.of(rack, temperature);
        String what = "Ratelier de piscine : " + full + (full > 1 ? " alveoles pleines" : " alveole pleine")
                + ", chaleur residuelle " + tu(heat) + ".";
        target.sendSystemMessage(Component.literal(what).withStyle(ChatFormatting.AQUA));
        int dry = rack.getData(DoHyAttachments.RACK_HEAT).dry();
        if (pool == null || dry > 0) {
            String state = dry >= PoolAccident.FIRE ? "A sec depuis " + dry + " s : il brule, radon et retombees !"
                    : dry >= PoolAccident.SMOKE ? "A sec depuis " + dry + " s : il fume, le feu prend a "
                    + PoolAccident.FIRE + " s."
                    : dry > 0 ? "A sec depuis " + dry + " s : rien ne refroidit son combustible."
                    : "A sec : rien ne refroidit son combustible.";
            target.sendSystemMessage(Component.literal(state)
                    .withStyle(heat > PoolAccident.HOT ? ChatFormatting.RED : ChatFormatting.GRAY));
            if (pool == null) {
                return;
            }
        }
        String line = "Piscine : " + water(level, pool) + ", " + pool.racks.size()
                + (pool.racks.size() > 1 ? " rateliers" : " ratelier") + ", "
                + pool.exchangers.size() + (pool.exchangers.size() > 1 ? " echangeurs." : " echangeur.");
        target.sendSystemMessage(Component.literal(line).withStyle(temperature >= PoolHeat.BOIL - 0.01d
                ? ChatFormatting.RED : temperature >= 60.0d ? ChatFormatting.GOLD : ChatFormatting.GRAY));
    }

    /** « eau a 63,2 degres (46 blocs, 9 en surface) », ou « un lac » au-dela de 4 096 blocs. */
    private static String water(ServerLevel level, Pool pool) {
        if (pool.open) {
            return "eau libre (un lac, ou au-dela des chunks charges), toujours fraiche";
        }
        double temperature = PoolHeat.AMBIENT;
        for (BlockPos rack : pool.racks) {
            BlockEntity entity = level.getBlockEntity(rack);
            if (entity != null) {
                temperature = entity.getData(DoHyAttachments.RACK_HEAT).temperature();
                break;
            }
        }
        String boiling = temperature >= PoolHeat.BOIL - 0.01d ? ", elle bout" : "";
        return String.format(Locale.FRANCE, "eau a %.1f degres (%d blocs, %d en surface%s)", temperature,
                pool.volume, pool.surface.size(), boiling);
    }

    private static String tu(double perTick) {
        return String.format(Locale.FRANCE, "%.0f TU/t", perTick);
    }
}
