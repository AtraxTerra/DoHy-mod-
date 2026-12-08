package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.nuclear.units.RadUnits;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

/** Temporaire : les doses en millisieverts (2026-12-09). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

    private static final int X0 = 6000;
    private static final int Z0 = 6000;
    private static final int FLOOR = -61;
    private static final BlockPos FUEL = new BlockPos(X0, FLOOR + 1, Z0);

    private static final List<String> VERDICTS = new ArrayList<>();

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
                    VERDICTS.add(name + " EXCEPTION");
                }
            });
            return null;
        });
    }

    private static ShotHarness.Shot client(String name, int extra, Runnable action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                action.run();
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
                VERDICTS.add(name + " EXCEPTION");
            }
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static void playerCommand(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    private static BlockState block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)).defaultBlockState();
    }

    private static void verdict(String name, boolean ok, String detail) {
        LOG.info("dohy-shots: UNITES {} {} -> {}", name, detail, ok ? "OK" : "ECHEC");
        VERDICTS.add(name + " " + (ok ? "OK" : "ECHEC"));
    }

    private static void stand(ServerPlayer player, double x, double z) {
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        command(player, String.format(Locale.ROOT, "tp %s %.3f %d %.3f 90 10", player.getName().getString(), x,
                FLOOR + 1, z));
    }

    private static void call(String type, String method, Player player) {
        try {
            Method found = Class.forName(type).getMethod(method, Player.class);
            found.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOG.error("dohy-shots: " + type + "." + method + " illisible", error);
            VERDICTS.add(method + " ILLISIBLE");
        }
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 40, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "difficulty peaceful");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            command(player, "effect give " + player.getName().getString() + " night_vision infinite 0 true");
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.getValue(
                    Identifier.parse("hbm:geiger_counter"))));
            stand(player, X0 + 2.5d, Z0 + 0.5d);
        }));
        // Un bloc de combustible a l'uranium (5 RAD/s au contact, pas de radon) a 2 blocs : 1,25 RAD/s.
        ShotHarness.SHOTS.add(server("c_combustible", 100, player -> {
            ((ServerLevel) player.level()).setBlock(FUEL, block("hbm:block_uranium_fuel"), Block.UPDATE_ALL);
            stand(player, X0 + 2.5d, Z0 + 0.5d);
        }));
        // Le compteur Geiger et le dosimetre de NTM, puis le compteur de Cursed, puis /abri.
        ShotHarness.SHOTS.add(server("c_geiger_ntm", 40, player -> {
            call("com.hbm.util.ContaminationUtil", "printGeigerData", player);
            call("com.hbm.util.ContaminationUtil", "printDosimeterData", player);
        }));
        ShotHarness.SHOTS.add(server("c_geiger_cursed", 40, player -> call("com.leafia.items.tool.CursedGeigerReport",
                "report", player)));
        ShotHarness.SHOTS.add(server("c_abri", 60, player -> playerCommand(player, "abri")));
        // Les infobulles, cote client.
        ShotHarness.SHOTS.add(client("c_infobulles", 20, () -> {
            Minecraft mc = Minecraft.getInstance();
            int doses = 0;
            int left = 0;
            StringBuilder all = new StringBuilder();
            for (String id : new String[] {"hbm:ingot_uranium", "hbm:block_waste", "hbm:nuclear_waste",
                    "hbm:radaway", "hbm:billet_plutonium", "hbm:block_corium", "hbm:ingot_polonium"}) {
                Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
                List<Component> lines = new ItemStack(item, 16).getTooltipLines(Item.TooltipContext.of(mc.level),
                        mc.player, TooltipFlag.NORMAL);
                for (Component line : lines) {
                    String text = line.getString();
                    if (text.contains("mSv")) {
                        doses++;
                    }
                    if (text.matches(".*\\d\\s?(RAD|Sv)\\b.*")) {
                        left++;
                    }
                    if (text.contains("mSv") || text.contains("RAD") || text.contains("Sv")) {
                        all.append(" | ").append(id).append(": ").append(text);
                    }
                }
            }
            verdict("infobulles", doses > 0 && left == 0, "en mSv=" + doses + " restants=" + left + all);
        }));
        ShotHarness.SHOTS.add(server("c_barre", 60, player -> LOG.info(
                "dohy-shots: UNITES barre: textes convertis jusqu'ici={}", RadUnits.hudConverted)));
        ShotHarness.SHOTS.add(client("c_barre_mesure", 0, () -> verdict("barre", RadUnits.hudConverted > 0,
                "textes de la barre convertis=" + RadUnits.hudConverted)));
        ShotHarness.SHOTS.add(server("c_fin", 20, player -> {
            player.setGameMode(GameType.CREATIVE);
            LOG.info("dohy-shots: VERDICTS {}", String.join(" | ", VERDICTS));
        }));
    }
}
