package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.palamod.fluid.PalaFluids;
import fr.atraxterra.dohy.palamod.golem.GolemBoxBlockEntity;
import fr.atraxterra.dohy.palamod.golem.GolemData;
import fr.atraxterra.dohy.palamod.golem.GolemUpgrade;
import fr.atraxterra.dohy.palamod.golem.PalaGolem;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;

/** Temporaire : trois mini golems uses (zero production restante) dans une boite a golem. */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    /** Le centre du cube, au sol du monde plat ; la boite sur la face est. */
    private static final BlockPos CENTER = new BlockPos(310, -59, 300);
    private static final BlockPos BOX = CENTER.east();

    private ShotSamples() {
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> {
                try {
                    action.accept(server.getPlayerList().getPlayers().get(0));
                } catch (Throwable t) {
                    LOG.error("dohy-shots: ECHEC serveur " + name, t);
                }
            });
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static GolemBoxBlockEntity box(ServerPlayer player) {
        return (GolemBoxBlockEntity) player.level().getBlockEntity(BOX);
    }

    private static String state(GolemBoxBlockEntity box) {
        StringBuilder out = new StringBuilder();
        for (int slot = 0; slot < GolemBoxBlockEntity.SLOT_COUNT; slot++) {
            ItemStack stack = box.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            out.append(" [").append(slot).append(' ').append(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())
                    .append(" x").append(stack.getCount());
            GolemData data = stack.get(PalaGolem.GOLEM_DATA.get());
            if (data != null) {
                out.append(" usure=").append(data.durability()).append(" barre=").append(stack.isBarVisible());
            }
            out.append(']');
        }
        return out.toString();
    }

    static void register() {
        ShotHarness.SHOTS.add(server("g0_depart", 40, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            command(player, "gamerule doMobSpawning false");
            player.setGameMode(GameType.SURVIVAL);
            command(player, String.format(java.util.Locale.ROOT, "tp %s 316.5 -60 300.5 90 20",
                    player.getName().getString()));
        }));
        ShotHarness.SHOTS.add(server("g1_boite", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        level.setBlock(CENTER.offset(dx, dy, dz), PalaGolem.GOLEM_BOX_FRAME.get().defaultBlockState(),
                                Block.UPDATE_ALL);
                    }
                }
            }
            level.setBlock(CENTER, PalaFluids.ANGELIC_WATER_BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(BOX, PalaGolem.GOLEM_BOX.get().defaultBlockState(), Block.UPDATE_ALL);
            GolemBoxBlockEntity box = box(player);
            // Trois golems uses jusqu'au bout : zero production restante (ils s'arretaient la).
            GolemData worn = new GolemData(Optional.of(player.getUUID()), player.getName().getString(), 12, 0, 0,
                    List.of(GolemUpgrade.GOLEMANCY, GolemUpgrade.UTILS, GolemUpgrade.INNOVATIVE, GolemUpgrade.GREEDY,
                            GolemUpgrade.MECAGOLEM, GolemUpgrade.INBOX, GolemUpgrade.FARMER, GolemUpgrade.PACIFICATION,
                            GolemUpgrade.INDUSTRIAL_REGIME, GolemUpgrade.IRON_MAKER, GolemUpgrade.AMETHYST_MAKER,
                            GolemUpgrade.TITANE_MAKER, GolemUpgrade.PALADIUM_MAKER), Map.of(), List.of(), 0, 0,
                    Optional.empty());
            for (int slot = 0; slot < GolemBoxBlockEntity.GOLEM_SLOTS; slot++) {
                ItemStack golem = new ItemStack(PalaGolem.MINI_GOLEM.get());
                golem.set(PalaGolem.GOLEM_DATA.get(), worn);
                box.setItem(slot, golem);
            }
            box.setItem(GolemBoxBlockEntity.FIRST_CROQUETTE, new ItemStack(PalaGolem.CROQUETTE.get(), 64));
            try {
                // Pas huit minutes d'attente : la prochaine fournee tout de suite.
                var delay = GolemBoxBlockEntity.class.getDeclaredField("delay");
                delay.setAccessible(true);
                delay.setInt(box, 1);
            } catch (ReflectiveOperationException e) {
                LOG.error("dohy-shots: ECHEC delai", e);
            }
            box.setChanged();
            LOG.info("dohy-shots: AVANT{}", state(box));
        }));
        ShotHarness.SHOTS.add(server("g2_bilan", 10, player -> {
            GolemBoxBlockEntity box = box(player);
            LOG.info("dohy-shots: APRES{}", state(box));
            int metal = 0;
            for (int slot = GolemBoxBlockEntity.FIRST_OUTPUT; slot < GolemBoxBlockEntity.SLOT_COUNT; slot++) {
                metal += box.getItem(slot).getCount();
            }
            int croquettes = box.getItem(GolemBoxBlockEntity.FIRST_CROQUETTE).getCount();
            boolean worn = true;
            boolean bar = false;
            for (int slot = 0; slot < GolemBoxBlockEntity.GOLEM_SLOTS; slot++) {
                GolemData data = box.getItem(slot).get(PalaGolem.GOLEM_DATA.get());
                worn &= data != null && data.durability() == 0;
                bar |= box.getItem(slot).isBarVisible();
            }
            LOG.info("dohy-shots: BILAN metal produit={} croquettes={} (64 au depart) usure inchangee={} barre={}",
                    metal, croquettes, worn, bar);
            LOG.info("dohy-shots: VERDICT {}", metal > 0 && croquettes == 61 && worn && !bar ? "OK" : "ECHEC");
        }));
        ShotHarness.SHOTS.add(server("g3_ecran", 30, player -> player.openMenu(box(player))));
    }
}
