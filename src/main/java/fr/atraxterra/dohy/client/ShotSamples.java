package fr.atraxterra.dohy.client;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.StorageCells;
import appeng.api.storage.cells.StorageCell;
import appeng.blockentity.storage.DriveBlockEntity;
import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.jei.DoHyJeiPlugin;
import fr.atraxterra.dohy.compat.ae2.Ae2Cells;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;

/** Temporaire : les disques de stockage Paladium, en jeu, avec AE2. */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static final BlockPos DRIVE = new BlockPos(320, -60, 300);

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

    private static ShotHarness.Shot client(String name, int extra, Runnable action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                action.run();
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
            }
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    /** La souris sur une case de l'inventaire ouvert (la position que lit le jeu). */
    private static void hover(int slot) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            LOG.info("dohy-shots: pas d'inventaire ouvert");
            return;
        }
        try {
            var left = AbstractContainerScreen.class.getDeclaredField("leftPos");
            var top = AbstractContainerScreen.class.getDeclaredField("topPos");
            left.setAccessible(true);
            top.setAccessible(true);
            int x = 8 + (slot % 9) * 18;
            int y = slot < 9 ? 142 : 84 + (slot / 9 - 1) * 18;
            double scale = minecraft.getWindow().getGuiScale();
            var handler = minecraft.mouseHandler;
            var xpos = handler.getClass().getDeclaredField("xpos");
            var ypos = handler.getClass().getDeclaredField("ypos");
            xpos.setAccessible(true);
            ypos.setAccessible(true);
            xpos.setDouble(handler, (left.getInt(screen) + x + 8) * scale);
            ypos.setDouble(handler, (top.getInt(screen) + y + 8) * scale);
        } catch (ReflectiveOperationException e) {
            LOG.warn("dohy-shots: souris non deplacee", e);
        }
    }

    /** Les recettes JEI qui donnent cet objet. */
    private static void jei(String id) {
        IJeiRuntime runtime = DoHyJeiPlugin.runtime();
        if (runtime == null) {
            LOG.info("dohy-shots: JEI absent");
            return;
        }
        IFocus<?> focus = runtime.getJeiHelpers().getFocusFactory()
                .createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, new ItemStack(item(id)));
        runtime.getRecipesGui().show(focus);
        LOG.info("dohy-shots: JEI recettes de {}", id);
    }

    /** Un disque neuf rempli d'un seul objet, jusqu'a refus : ce qu'il contient. */
    private static long fill(Item cell, Item what) {
        ItemStack stack = new ItemStack(cell);
        StorageCell inv = StorageCells.getCellInventory(stack, null);
        if (inv == null) {
            LOG.info("dohy-shots: {} n'est pas un disque pour AE2", cell);
            return -1;
        }
        long inserted = inv.insert(AEItemKey.of(what), Long.MAX_VALUE, Actionable.MODULATE, IActionSource.empty());
        inv.persist();
        return inserted;
    }

    static void register() {
        ShotHarness.SHOTS.add(server("d0_sac", 120, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            player.setGameMode(GameType.SURVIVAL);
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            command(player, "gamerule doMobSpawning false");
            player.getInventory().clearContent();
            int slot = 0;
            for (Ae2Cells.Tier tier : Ae2Cells.TIERS) {
                player.getInventory().setItem(slot, new ItemStack(tier.cell().get()));
                player.getInventory().setItem(slot + 4, new ItemStack(tier.component().get()));
                slot++;
            }
            player.getInventory().setItem(8, new ItemStack(item("ae2:item_cell_housing"), 4));
            player.getInventory().setItem(9, new ItemStack(item("ae2:item_storage_cell_256k")));
            player.getInventory().setItem(10, new ItemStack(item("ae2:cell_component_256k"), 3));
            LOG.info("dohy-shots: SAC {} paliers", Ae2Cells.TIERS.size());
        }));
        ShotHarness.SHOTS.add(client("d1_infobulle_disque", 40, () -> {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.gui.setScreen(new InventoryScreen(minecraft.player));
            hover(2);
        }));
        ShotHarness.SHOTS.add(client("d2_infobulle_composant", 30, () -> hover(6)));
        ShotHarness.SHOTS.add(server("d3_capacite", 10, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            long base = fill(item("ae2:item_storage_cell_256k"), Items.COBBLESTONE);
            LOG.info("dohy-shots: CAPACITE ae2 256k : {} pierres", base);
            boolean ok = base == 256L * 8128L;
            for (Ae2Cells.Tier tier : Ae2Cells.TIERS) {
                long got = fill(tier.cell().get(), Items.COBBLESTONE);
                long expected = (long) tier.kilobytes() * 8128L;
                ok &= got == expected;
                LOG.info("dohy-shots: CAPACITE {} : {} pierres (attendu {}, x{} le 256k)", tier.metal(), got,
                        expected, base > 0 ? got / base : 0);
            }
            // 63 types au plus, comme les disques d'AE2
            ItemStack stack = new ItemStack(Ae2Cells.TIERS.get(0).cell().get());
            StorageCell inv = StorageCells.getCellInventory(stack, null);
            int types = 0;
            for (Item each : BuiltInRegistries.ITEM) {
                if (each == Items.AIR || types >= 80) {
                    continue;
                }
                types++;
                inv.insert(AEItemKey.of(each), 1, Actionable.MODULATE, IActionSource.empty());
            }
            int stored = inv.getAvailableStacks().size();
            ok &= stored == 63;
            LOG.info("dohy-shots: TYPES {} objets differents proposes, {} gardes (attendu 63)", types, stored);
            LOG.info("dohy-shots: VERDICT capacite {}", ok ? "OK" : "ECHEC");
        }));
        // le joueur d'abord, pour que le troncon soit charge avant de poser le lecteur
        ShotHarness.SHOTS.add(server("d4a_aller", 60, player ->
                command(player, String.format(java.util.Locale.ROOT, "tp %s %.1f %.1f %.1f 180 28",
                        player.getName().getString(), DRIVE.getX() + 0.5, (double) DRIVE.getY(), DRIVE.getZ() + 2.2))));
        ShotHarness.SHOTS.add(server("d4_lecteur", 140, player -> {
            ServerLevel level = (ServerLevel) player.level();
            Block energy = BuiltInRegistries.BLOCK.getValue(Identifier.parse("ae2:creative_energy_cell"));
            level.setBlock(DRIVE.below(), energy.defaultBlockState(), Block.UPDATE_ALL);
            Block drive = BuiltInRegistries.BLOCK.getValue(Identifier.parse("ae2:drive"));
            net.minecraft.world.level.block.state.BlockState state = drive.defaultBlockState();
            // la facade vers le sud, ou se tient le joueur
            if (drive.getStateDefinition().getProperty("facing")
                    instanceof net.minecraft.world.level.block.state.properties.EnumProperty<?> facing
                    && facing.getValueClass() == net.minecraft.core.Direction.class) {
                @SuppressWarnings("unchecked")
                var directions = (net.minecraft.world.level.block.state.properties.EnumProperty<
                        net.minecraft.core.Direction>) facing;
                state = state.setValue(directions, net.minecraft.core.Direction.SOUTH);
            }
            boolean placed = level.setBlock(DRIVE, state, Block.UPDATE_ALL);
            LOG.info("dohy-shots: LECTEUR pose={} bloc={} entite={} joueur={}", placed, level.getBlockState(DRIVE),
                    level.getBlockEntity(DRIVE), player.blockPosition());
            if (!(level.getBlockEntity(DRIVE) instanceof DriveBlockEntity be)) {
                LOG.info("dohy-shots: pas de lecteur en {}", DRIVE);
                return;
            }
            int slot = 0;
            for (Ae2Cells.Tier tier : Ae2Cells.TIERS) {
                ItemStack cell = new ItemStack(tier.cell().get());
                StorageCell inv = StorageCells.getCellInventory(cell, null);
                // un disque plein (paladium), un a moitie (titane), deux vides
                long amount = switch (tier.metal()) {
                    case "paladium" -> (long) tier.kilobytes() * 8128L;
                    case "titane" -> (long) tier.kilobytes() * 4000L;
                    default -> 0L;
                };
                if (amount > 0) {
                    inv.insert(AEItemKey.of(Items.COBBLESTONE), amount, Actionable.MODULATE, IActionSource.empty());
                    inv.persist();
                }
                be.getInternalInventory().setItemDirect(slot++, cell);
            }
            be.getInternalInventory().setItemDirect(slot, new ItemStack(item("ae2:item_storage_cell_256k")));
            be.setChanged();
            LOG.info("dohy-shots: LECTEUR {} disques poses", slot + 1);
        }));
        ShotHarness.SHOTS.add(server("d5_reseau", 10, player -> {
            ServerLevel level = (ServerLevel) player.level();
            if (!(level.getBlockEntity(DRIVE) instanceof DriveBlockEntity be) || be.getMainNode().getGrid() == null) {
                LOG.info("dohy-shots: RESEAU absent");
                return;
            }
            var storage = be.getMainNode().getGrid().getStorageService().getInventory();
            long cobble = storage.getAvailableStacks().get(AEItemKey.of(Items.COBBLESTONE));
            long expected = 16_384L * 8128L + 4_096L * 4000L;
            long dirt = storage.insert(AEItemKey.of(Items.DIRT), 50_000_000L, Actionable.MODULATE,
                    IActionSource.empty());
            LOG.info("dohy-shots: RESEAU en ligne={} pierres vues {} (attendu {}), 50 000 000 terres rangees : {}",
                    be.getMainNode().isOnline(), cobble, expected, dirt);
            LOG.info("dohy-shots: VERDICT reseau {}", cobble == expected && dirt == 50_000_000L ? "OK" : "ECHEC");
        }));
        ShotHarness.SHOTS.add(server("d6_demonter", 20, player -> {
            player.getInventory().clearContent();
            Item cell = Ae2Cells.TIERS.get(2).cell().get();
            player.getInventory().setItem(0, new ItemStack(cell));
            player.getInventory().setSelectedSlot(0);
            player.setShiftKeyDown(true);
            ItemStack held = player.getMainHandItem();
            held.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
            player.setShiftKeyDown(false);
            List<String> got = new ArrayList<>();
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack stack = player.getInventory().getItem(i);
                if (!stack.isEmpty()) {
                    got.add(BuiltInRegistries.ITEM.getKey(stack.getItem()) + " x" + stack.getCount());
                }
            }
            boolean ok = got.contains("ae2:item_cell_housing x1") && got.contains("dohy:paladium_storage_component x1")
                    && got.size() == 2;
            LOG.info("dohy-shots: DEMONTAGE inventaire {}", got);
            LOG.info("dohy-shots: VERDICT demontage {}", ok ? "OK" : "ECHEC");
        }));
        ShotHarness.SHOTS.add(server("d7_recettes", 10, player -> {
            MinecraftServer server = player.level().getServer();
            java.util.Set<String> loaded = new java.util.HashSet<>();
            for (var holder : server.getRecipeManager().recipeMap().values()) {
                loaded.add(holder.id().identifier().toString());
            }
            int found = 0;
            List<String> missing = new ArrayList<>();
            for (Ae2Cells.Tier tier : Ae2Cells.TIERS) {
                for (String suffix : List.of("_storage_component", "_storage_cell", "_storage_cell_housing",
                        "_storage_cell_disassembly")) {
                    String id = "dohy:ae2/" + tier.metal() + suffix;
                    if (loaded.contains(id)) {
                        found++;
                    } else {
                        missing.add(id);
                    }
                }
            }
            LOG.info("dohy-shots: RECETTES {} / 16 chargees, manquantes {}", found, missing);
            LOG.info("dohy-shots: VERDICT recettes {}", found == 16 ? "OK" : "ECHEC");
        }));
        ShotHarness.SHOTS.add(client("d8_jei_composant", 40, () -> jei("dohy:paladium_storage_component")));
        ShotHarness.SHOTS.add(client("d9_jei_disque", 40, () -> jei("dohy:endium_storage_cell")));
    }
}
