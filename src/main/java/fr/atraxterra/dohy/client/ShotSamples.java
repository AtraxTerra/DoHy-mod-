package fr.atraxterra.dohy.client;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartItem;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageCells;
import appeng.api.storage.cells.StorageCell;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.server.testplots.CraftingPatternHelper;
import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.compat.ae2.Ae2Cells;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.slf4j.Logger;

/**
 * Temporaire : AE2 26.2.1-alpha et NTM NEXT 1.0.5 ensemble, aux versions du serveur. L'energie de
 * NTM vers AE2, le stockage d'AE2 sur les blocs de NTM (caisse, stockage de masse, baril de fluide),
 * les fluides de NTM dans les cellules d'AE2, les disques Paladium sous les mixins de NTM, les
 * recettes et les touches en conflit. NTM n'est pas dans la compilation de DoHy : ses methodes
 * s'appellent par reflexion.
 */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    // L'energie : batterie de NTM, deux cables de NTM, puis l'accepteur, une cellule et un lecteur d'AE2.
    private static final BlockPos BATTERY = new BlockPos(420, -60, 300);
    private static final BlockPos ACCEPTOR = new BlockPos(423, -60, 300);
    private static final BlockPos CELL = new BlockPos(424, -60, 300);
    private static final BlockPos DRIVE = new BlockPos(425, -60, 300);
    // Le stockage : un cable d'AE2 en x = 431 (z de 300 a 308), une cellule creative au bout ; les
    // blocs de NTM en x = 430, chacun face a un bus de stockage.
    private static final int BACKBONE_X = 431;
    private static final BlockPos CRATE = new BlockPos(430, -60, 300);
    private static final BlockPos MASS = new BlockPos(430, -60, 304);
    private static final BlockPos BARREL = new BlockPos(430, -60, 308);

    // L'autocraft, sur son propre reseau (cable en x = 440, z de 301 a 307, cellule creative en z = 300) :
    // deux cellules de calcul, un lecteur, un fournisseur de motifs et son assembleur, un coffre du jeu
    // derriere un bus de stockage (le chemin des stockages externes, que NTM retouche).
    private static final int CRAFT_X = 440;
    private static final BlockPos DRIVE2 = new BlockPos(CRAFT_X + 1, -60, 302);
    private static final BlockPos CHEST = new BlockPos(CRAFT_X - 1, -60, 304);
    private static final BlockPos CRAFTING = new BlockPos(CRAFT_X + 1, -60, 305);
    private static final BlockPos PROVIDER = new BlockPos(CRAFT_X - 1, -60, 306);
    private static final BlockPos ASSEMBLER = new BlockPos(CRAFT_X - 2, -60, 306);
    private static final BlockPos CRAFTING2 = new BlockPos(CRAFT_X + 1, -60, 307);

    private static long batteryMax;
    private static final Map<String, java.util.concurrent.Future<ICraftingPlan>> PLANS = new TreeMap<>();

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

    private static void tp(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        command(player, String.format(java.util.Locale.ROOT, "tp %s %.2f %.2f %.2f %.1f %.1f",
                player.getName().getString(), x, y, z, yaw, pitch));
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
    }

    private static void place(ServerLevel level, BlockPos pos, String id) {
        Block block = block(id);
        if (block == Blocks.AIR) {
            LOG.info("dohy-shots: bloc inconnu {}", id);
        }
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** Une methode publique d'un objet de NTM, par son nom (NTM n'est pas dans la compilation). */
    private static Object call(Object target, String name, Object... args) throws ReflectiveOperationException {
        for (Method method : target.getClass().getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == args.length) {
                return method.invoke(target, args);
            }
        }
        throw new NoSuchMethodException(target.getClass().getName() + "." + name);
    }

    private static IGrid gridOf(IPart part) {
        IGridNode node = part == null ? null : part.getGridNode();
        return node == null ? null : node.getGrid();
    }

    private static IGrid storageGrid(ServerLevel level) {
        return gridOf(PartHelper.getPart(level, new BlockPos(BACKBONE_X, -60, 300), null));
    }

    private static IGrid craftGrid(ServerLevel level) {
        return gridOf(PartHelper.getPart(level, new BlockPos(CRAFT_X, -60, 301), null));
    }

    /** Ce que porte un bloc par la capacite d'objets de NeoForge, par cette face. */
    private static long countAt(ServerLevel level, BlockPos pos, Direction side, Item item) {
        ResourceHandler<ItemResource> handler = level.getCapability(Capabilities.Item.BLOCK, pos, side);
        if (handler == null) {
            return -1L;
        }
        long total = 0L;
        for (int index = 0; index < handler.size(); index++) {
            AEItemKey key = AEItemKey.of(handler.getResource(index));
            if (key != null && key.getItem() == item) {
                total += handler.getAmountAsLong(index);
            }
        }
        return total;
    }

    private static Fluid ntmFluid() {
        Fluid diesel = BuiltInRegistries.FLUID.getValue(Identifier.parse("hbm:diesel"));
        if (diesel != null && !BuiltInRegistries.FLUID.getKey(diesel).getPath().equals("empty")) {
            return diesel;
        }
        for (Fluid fluid : BuiltInRegistries.FLUID) {
            if ("hbm".equals(BuiltInRegistries.FLUID.getKey(fluid).getNamespace())
                    && fluid.defaultFluidState().isSource()) {
                return fluid;
            }
        }
        return null;
    }

    private static String version(String mod) {
        return ModList.get().getModContainerById(mod).map(c -> c.getModInfo().getVersion().toString())
                .orElse("absent");
    }

    // -- Les recettes ---------------------------------------------------------------------------------

    /** Une grille qui fait cette recette (le premier objet de chaque ingredient) ; null si on ne sait pas. */
    private static CraftingInput sample(CraftingRecipe recipe) {
        List<ItemStack> items = new ArrayList<>();
        if (recipe instanceof ShapedRecipe shaped) {
            for (Optional<Ingredient> slot : shaped.getIngredients()) {
                if (slot.isEmpty()) {
                    items.add(ItemStack.EMPTY);
                    continue;
                }
                Optional<Holder<Item>> first = slot.get().items().findFirst();
                if (first.isEmpty()) {
                    return null;
                }
                items.add(new ItemStack(first.get().value()));
            }
            return CraftingInput.of(shaped.getWidth(), shaped.getHeight(), items);
        }
        if (recipe instanceof ShapelessRecipe) {
            List<Ingredient> ingredients = recipe.placementInfo().ingredients();
            if (ingredients.isEmpty() || ingredients.size() > 9) {
                return null;
            }
            int side = ingredients.size() <= 1 ? 1 : ingredients.size() <= 4 ? 2 : 3;
            for (Ingredient ingredient : ingredients) {
                Optional<Holder<Item>> first = ingredient.items().findFirst();
                if (first.isEmpty()) {
                    return null;
                }
                items.add(new ItemStack(first.get().value()));
            }
            while (items.size() < side * side) {
                items.add(ItemStack.EMPTY);
            }
            return CraftingInput.of(side, side, items);
        }
        return null;
    }

    private static String namespace(RecipeHolder<?> holder) {
        return holder.id().identifier().getNamespace();
    }

    /** Les recettes d'etabli d'un mod qu'une recette de l'autre mod prend a sa place. */
    private static List<String> craftingClashes(ServerLevel level, List<RecipeHolder<CraftingRecipe>> from,
                                                List<RecipeHolder<CraftingRecipe>> against) {
        List<String> clashes = new ArrayList<>();
        for (RecipeHolder<CraftingRecipe> holder : from) {
            CraftingInput input;
            try {
                input = sample(holder.value());
            } catch (RuntimeException error) {
                continue;
            }
            if (input == null) {
                continue;
            }
            for (RecipeHolder<CraftingRecipe> other : against) {
                try {
                    if (other.value().matches(input, level)) {
                        clashes.add(holder.id().identifier() + " = " + other.id().identifier());
                    }
                } catch (RuntimeException error) {
                    // une recette qui ne sait pas se comparer : ce n'est pas un conflit
                }
            }
        }
        return clashes;
    }

    /** Les cuissons (four, haut fourneau) d'un mod dont l'entree est aussi celle d'une cuisson de l'autre. */
    private static <R extends Recipe<SingleRecipeInput>> List<String> cookingClashes(ServerLevel level,
            Collection<RecipeHolder<R>> all) {
        List<String> clashes = new ArrayList<>();
        for (RecipeHolder<R> holder : all) {
            String ns = namespace(holder);
            if (!ns.equals("ae2") && !ns.equals("hbm")) {
                continue;
            }
            String otherNs = ns.equals("ae2") ? "hbm" : "ae2";
            List<Ingredient> ingredients;
            try {
                ingredients = holder.value().placementInfo().ingredients();
            } catch (RuntimeException error) {
                continue;
            }
            if (ingredients.isEmpty()) {
                continue;
            }
            Optional<Holder<Item>> first = ingredients.get(0).items().findFirst();
            if (first.isEmpty()) {
                continue;
            }
            SingleRecipeInput input = new SingleRecipeInput(new ItemStack(first.get().value()));
            for (RecipeHolder<R> other : all) {
                if (namespace(other).equals(otherNs) && other.value().matches(input, level)) {
                    clashes.add(holder.id().identifier() + " = " + other.id().identifier());
                }
            }
        }
        return clashes;
    }

    /** Une recette d'un mod dont un ingredient accepte un objet de l'autre mod. */
    private static List<String> borrowed(List<RecipeHolder<CraftingRecipe>> recipes, String otherNs) {
        List<String> found = new ArrayList<>();
        for (RecipeHolder<CraftingRecipe> holder : recipes) {
            List<Ingredient> ingredients;
            try {
                ingredients = holder.value().placementInfo().ingredients();
            } catch (RuntimeException error) {
                continue;
            }
            for (Ingredient ingredient : ingredients) {
                Optional<Holder<Item>> other = ingredient.items()
                        .filter(h -> BuiltInRegistries.ITEM.getKey(h.value()).getNamespace().equals(otherNs))
                        .findFirst();
                if (other.isPresent()) {
                    found.add(holder.id().identifier() + " <- " + BuiltInRegistries.ITEM.getKey(other.get().value()));
                    break;
                }
            }
        }
        return found;
    }

    static void register() {
        ShotHarness.SHOTS.add(server("n0_depart", 80, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            player.setGameMode(GameType.CREATIVE);
            command(player, "time set noon");
            command(player, "weather clear");
            // Monde plat : les slimes y apparaissent et tuaient le joueur, ce qui dechargeait les essais.
            command(player, "difficulty peaceful");
            command(player, "gamerule advance_time false");
            command(player, "gamerule spawn_mobs false");
            command(player, "kill @e[type=minecraft:slime]");
            player.getInventory().clearContent();
            tp(player, 422.5d, -60.0d, 305.0d, 180.0f, 20.0f);
            LOG.info("dohy-shots: VERSIONS ae2 {} ; hbm {} ; crankshaft {} ; dohy {}", version("ae2"),
                    version("hbm"), version("crankshaft"), version("dohy"));
        }));
        ShotHarness.SHOTS.add(server("n1_energie", 200, player -> {
            ServerLevel level = (ServerLevel) player.level();
            command(player, "fill 416 -60 296 445 -55 312 air");
            place(level, BATTERY, "hbm:machine_battery");
            place(level, BATTERY.east(), "hbm:cable");
            place(level, BATTERY.east(2), "hbm:cable");
            place(level, ACCEPTOR, "ae2:energy_acceptor");
            place(level, CELL, "ae2:energy_cell");
            place(level, DRIVE, "ae2:drive");
            // La batterie envoie quand elle recoit un signal (son mode « haut » par defaut).
            place(level, BATTERY.above(), "minecraft:redstone_block");
            BlockEntity battery = level.getBlockEntity(BATTERY);
            try {
                batteryMax = ((Number) call(battery, "getMaxPower")).longValue();
                call(battery, "setPower", batteryMax);
                LOG.info("dohy-shots: ENERGIE batterie {} remplie : {} HE ; conversion {} HE = {} FE",
                        battery.getClass().getSimpleName(), call(battery, "getPower"),
                        Class.forName("com.hbm.api.energymk2.EnergyConversion").getMethod("heRatio").invoke(null),
                        Class.forName("com.hbm.api.energymk2.EnergyConversion").getMethod("feRatio").invoke(null));
            } catch (ReflectiveOperationException | RuntimeException error) {
                LOG.info("dohy-shots: ENERGIE batterie illisible ({}) : {}", battery, error.toString());
            }
        }));
        ShotHarness.SHOTS.add(server("n2_energie_mesure", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            long left = -1L;
            try {
                left = ((Number) call(level.getBlockEntity(BATTERY), "getPower")).longValue();
            } catch (ReflectiveOperationException | RuntimeException error) {
                LOG.info("dohy-shots: ENERGIE batterie illisible : {}", error.toString());
            }
            boolean online = false;
            double stored = -1d;
            if (level.getBlockEntity(DRIVE) instanceof DriveBlockEntity drive
                    && drive.getMainNode().getGrid() != null) {
                online = drive.getMainNode().isOnline();
                stored = drive.getMainNode().getGrid().getEnergyService().getStoredPower();
            }
            long given = batteryMax - left;
            LOG.info("dohy-shots: ENERGIE batterie {} -> {} HE (donne {}) ; reseau AE2 en ligne={} stocke {} AE",
                    batteryMax, left, given, online, Math.round(stored));
            LOG.info("dohy-shots: VERDICT energie {}", online && stored > 0d && given > 0L ? "OK" : "ECHEC");
        }));
        ShotHarness.SHOTS.add(server("n3_stockage", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            tp(player, 437.5d, -60.0d, 304.5d, 90.0f, 12.0f);
            IPartItem<?> cable = (IPartItem<?>) item("ae2:fluix_glass_cable");
            IPartItem<?> bus = (IPartItem<?>) item("ae2:storage_bus");
            for (int z = 300; z <= 308; z++) {
                PartHelper.setPart(level, new BlockPos(BACKBONE_X, -60, z), null, null, cable);
            }
            place(level, new BlockPos(BACKBONE_X, -60, 309), "ae2:creative_energy_cell");
            place(level, CRATE, "hbm:crate_iron");
            place(level, MASS, "hbm:mass_storage_iron");
            place(level, BARREL, "hbm:barrel_steel");
            for (BlockPos target : new BlockPos[]{CRATE, MASS, BARREL}) {
                IPart part = PartHelper.setPart(level, target.east(), Direction.WEST, null, bus);
                LOG.info("dohy-shots: STOCKAGE bus face a {} : {}", BuiltInRegistries.BLOCK.getKey(
                        level.getBlockState(target).getBlock()), part != null);
            }
            // Le stockage de masse ne prend qu'un objet, celui de sa case modele ; le baril, un fluide declare.
            BlockEntity mass = level.getBlockEntity(MASS);
            if (mass instanceof net.minecraft.world.Container container) {
                container.setItem(1, new ItemStack(Items.IRON_INGOT));
                LOG.info("dohy-shots: STOCKAGE modele du stockage de masse : {}", container.getItem(1));
            } else {
                LOG.info("dohy-shots: STOCKAGE stockage de masse sans inventaire ({})", mass);
            }
            Fluid fluid = ntmFluid();
            try {
                BlockEntity barrel = level.getBlockEntity(BARREL);
                Field tankField = barrel.getClass().getField("tank");
                Object tank = tankField.get(barrel);
                call(tank, "setTankType", fluid);
                LOG.info("dohy-shots: STOCKAGE baril declare pour {}", BuiltInRegistries.FLUID.getKey(fluid));
            } catch (ReflectiveOperationException | RuntimeException error) {
                LOG.info("dohy-shots: STOCKAGE baril illisible : {}", error.toString());
            }
        }));
        ShotHarness.SHOTS.add(server("n4_stockage_mesure", 60, player -> {
            ServerLevel level = (ServerLevel) player.level();
            IGrid grid = storageGrid(level);
            if (grid == null) {
                LOG.info("dohy-shots: STOCKAGE pas de reseau");
                return;
            }
            MEStorage storage = grid.getStorageService().getInventory();
            IActionSource source = IActionSource.empty();
            AEItemKey cobble = AEItemKey.of(Items.COBBLESTONE);
            AEItemKey iron = AEItemKey.of(Items.IRON_INGOT);
            Fluid fluid = ntmFluid();
            AEFluidKey fluidKey = fluid == null ? null : AEFluidKey.of(fluid);

            long cobbleIn = storage.insert(cobble, 100, Actionable.MODULATE, source);
            long ironIn = storage.insert(iron, 5000, Actionable.MODULATE, source);
            long fluidIn = fluidKey == null ? -1 : storage.insert(fluidKey, 4000, Actionable.MODULATE, source);
            long crate = countAt(level, CRATE, Direction.EAST, Items.COBBLESTONE);
            long massStock = -1L;
            long barrelFill = -1L;
            try {
                massStock = ((Number) call(level.getBlockEntity(MASS), "getTotalStock")).longValue();
                BlockEntity barrel = level.getBlockEntity(BARREL);
                barrelFill = ((Number) call(barrel.getClass().getField("tank").get(barrel), "getFill")).longValue();
            } catch (ReflectiveOperationException | RuntimeException error) {
                LOG.info("dohy-shots: STOCKAGE lecture NTM : {}", error.toString());
            }
            var seen = storage.getAvailableStacks();
            LOG.info("dohy-shots: STOCKAGE entre : pierre {} (caisse {}), fer {} (stockage de masse {}), "
                            + "fluide {} mB (baril {}) ; le reseau voit pierre {}, fer {}, fluide {}",
                    cobbleIn, crate, ironIn, massStock, fluidIn, barrelFill, seen.get(cobble), seen.get(iron),
                    fluidKey == null ? -1 : seen.get(fluidKey));

            long cobbleOut = storage.extract(cobble, 40, Actionable.MODULATE, source);
            long ironOut = storage.extract(iron, 1000, Actionable.MODULATE, source);
            long fluidOut = fluidKey == null ? -1 : storage.extract(fluidKey, 1000, Actionable.MODULATE, source);
            long crateAfter = countAt(level, CRATE, Direction.EAST, Items.COBBLESTONE);
            long massAfter = -1L;
            long barrelAfter = -1L;
            try {
                massAfter = ((Number) call(level.getBlockEntity(MASS), "getTotalStock")).longValue();
                BlockEntity barrel = level.getBlockEntity(BARREL);
                barrelAfter = ((Number) call(barrel.getClass().getField("tank").get(barrel), "getFill")).longValue();
            } catch (ReflectiveOperationException | RuntimeException error) {
                LOG.info("dohy-shots: STOCKAGE lecture NTM : {}", error.toString());
            }
            LOG.info("dohy-shots: STOCKAGE sorti : pierre {} (caisse {}), fer {} (stockage de masse {}), "
                    + "fluide {} mB (baril {})", cobbleOut, crateAfter, ironOut, massAfter, fluidOut, barrelAfter);
            boolean items = cobbleIn == 100 && crate == 100 && cobbleOut == 40 && crateAfter == 60
                    && seen.get(cobble) == 100;
            boolean mass = ironIn == 5000 && massStock == 5000 && seen.get(iron) == 5000 && ironOut == 1000
                    && massAfter == 4000;
            boolean fluids = fluidIn == 4000 && barrelFill == 4000;
            LOG.info("dohy-shots: VERDICT caisse {} ; stockage de masse {} ; baril (reception) {}",
                    items ? "OK" : "ECHEC", mass ? "OK" : "ECHEC", fluids ? "OK" : "ECHEC");
            // Le baril de NTM est en reception par defaut : il ne rend rien, ni aux tuyaux de NTM ni a AE2.
            // En tampon (recoit et envoie), le bus doit le voir et pouvoir en tirer.
            try {
                BlockEntity barrel = level.getBlockEntity(BARREL);
                @SuppressWarnings({"unchecked", "rawtypes"})
                Object buffer = Enum.valueOf((Class) Class.forName("com.hbm.blockentity.machine.storage.TransferMode"),
                        "BUFFER");
                call(barrel, "setMode", buffer);
                LOG.info("dohy-shots: STOCKAGE baril passe en {}", call(barrel, "getMode"));
            } catch (ReflectiveOperationException | RuntimeException error) {
                LOG.info("dohy-shots: STOCKAGE mode du baril illisible : {}", error.toString());
            }
        }));
        ShotHarness.SHOTS.add(server("n4b_baril_tampon", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            IGrid grid = storageGrid(level);
            Fluid fluid = ntmFluid();
            if (grid == null || fluid == null) {
                return;
            }
            MEStorage storage = grid.getStorageService().getInventory();
            AEFluidKey key = AEFluidKey.of(fluid);
            long seen = storage.getAvailableStacks().get(key);
            long out = storage.extract(key, 1000, Actionable.MODULATE, IActionSource.empty());
            long in = storage.insert(key, 500, Actionable.MODULATE, IActionSource.empty());
            long fill = -1L;
            try {
                BlockEntity barrel = level.getBlockEntity(BARREL);
                fill = ((Number) call(barrel.getClass().getField("tank").get(barrel), "getFill")).longValue();
            } catch (ReflectiveOperationException | RuntimeException error) {
                LOG.info("dohy-shots: STOCKAGE lecture du baril : {}", error.toString());
            }
            LOG.info("dohy-shots: STOCKAGE baril en tampon : le reseau voit {} mB, en tire {}, en remet {} ; "
                    + "baril {} mB", seen, out, in, fill);
            LOG.info("dohy-shots: VERDICT baril (tampon) {}", seen == 4000 && out == 1000 && in == 500 && fill == 3500
                    ? "OK" : "ECHEC");
        }));
        ShotHarness.SHOTS.add(server("n6_cellules", 20, player -> {
            player.closeContainer();
            // Chaque fluide de NTM dans une cellule de fluide d'AE2, relu depuis l'objet.
            Item fluidCell = item("ae2:fluid_storage_cell_64k");
            int fluids = 0;
            List<String> refused = new ArrayList<>();
            for (Fluid fluid : BuiltInRegistries.FLUID) {
                Identifier id = BuiltInRegistries.FLUID.getKey(fluid);
                if (!"hbm".equals(id.getNamespace()) || !fluid.defaultFluidState().isSource()) {
                    continue;
                }
                fluids++;
                ItemStack cell = new ItemStack(fluidCell);
                StorageCell inv = StorageCells.getCellInventory(cell, null);
                AEKey key = AEFluidKey.of(fluid);
                long in = inv.insert(key, 8000, Actionable.MODULATE, IActionSource.empty());
                inv.persist();
                StorageCell again = StorageCells.getCellInventory(cell, null);
                long back = again == null ? -1 : again.extract(key, 8000, Actionable.SIMULATE, IActionSource.empty());
                if (in != 8000 || back != 8000) {
                    refused.add(id + " (" + in + "/" + back + ")");
                }
            }
            LOG.info("dohy-shots: FLUIDES {} fluides de NTM, refuses {}", fluids, refused);
            // Les disques Paladium, sous les mixins de NTM sur les cellules d'AE2.
            List<String> cells = new ArrayList<>();
            boolean exact = true;
            for (Ae2Cells.Tier tier : Ae2Cells.TIERS) {
                ItemStack cell = new ItemStack(tier.cell().get());
                StorageCell inv = StorageCells.getCellInventory(cell, null);
                long expected = (long) tier.kilobytes() * 8128L;
                long in = inv.insert(AEItemKey.of(Items.COBBLESTONE), Long.MAX_VALUE, Actionable.MODULATE,
                        IActionSource.empty());
                inv.persist();
                long back = StorageCells.getCellInventory(cell, null).getAvailableStacks()
                        .get(AEItemKey.of(Items.COBBLESTONE));
                cells.add(tier.metal() + " " + in + "/" + back);
                exact &= in == expected && back == expected;
            }
            LOG.info("dohy-shots: DISQUES {}", cells);
            LOG.info("dohy-shots: VERDICT cellules {}", refused.isEmpty() && fluids > 0 && exact ? "OK" : "ECHEC");
        }));
        ShotHarness.SHOTS.add(server("n7_recettes", 20, player -> {
            ServerLevel level = (ServerLevel) player.level();
            RecipeManager manager = level.getServer().getRecipeManager();
            List<RecipeHolder<CraftingRecipe>> ae2 = new ArrayList<>();
            List<RecipeHolder<CraftingRecipe>> hbm = new ArrayList<>();
            for (RecipeHolder<CraftingRecipe> holder : manager.recipeMap().byType(RecipeType.CRAFTING)) {
                String ns = namespace(holder);
                if (ns.equals("ae2")) {
                    ae2.add(holder);
                } else if (ns.equals("hbm")) {
                    hbm.add(holder);
                }
            }
            List<String> clashes = new ArrayList<>(craftingClashes(level, ae2, hbm));
            clashes.addAll(craftingClashes(level, hbm, ae2));
            List<String> cooking = new ArrayList<>(
                    cookingClashes(level, manager.recipeMap().byType(RecipeType.SMELTING)));
            cooking.addAll(cookingClashes(level, manager.recipeMap().byType(RecipeType.BLASTING)));
            LOG.info("dohy-shots: RECETTES etabli ae2 {} / hbm {} ; conflits {} : {}", ae2.size(), hbm.size(),
                    clashes.size(), clashes.subList(0, Math.min(20, clashes.size())));
            LOG.info("dohy-shots: RECETTES cuisson, conflits {} : {}", cooking.size(),
                    cooking.subList(0, Math.min(20, cooking.size())));
            List<String> intoAe2 = borrowed(ae2, "hbm");
            List<String> intoHbm = borrowed(hbm, "ae2");
            LOG.info("dohy-shots: RECETTES d'AE2 qui prennent un objet de NTM : {} {}", intoAe2.size(),
                    intoAe2.subList(0, Math.min(15, intoAe2.size())));
            LOG.info("dohy-shots: RECETTES de NTM qui prennent un objet d'AE2 : {} {}", intoHbm.size(),
                    intoHbm.subList(0, Math.min(15, intoHbm.size())));
            // Les tags partages : ceux qui rangent des objets des deux mods ensemble.
            Map<String, List<String>> shared = new TreeMap<>();
            for (Item each : BuiltInRegistries.ITEM) {
                String ns = BuiltInRegistries.ITEM.getKey(each).getNamespace();
                if (!ns.equals("ae2") && !ns.equals("hbm")) {
                    continue;
                }
                BuiltInRegistries.ITEM.wrapAsHolder(each).tags().forEach(tag ->
                        shared.computeIfAbsent(tag.location().toString(), k -> new ArrayList<>())
                                .add(BuiltInRegistries.ITEM.getKey(each).toString()));
            }
            List<String> both = new ArrayList<>();
            shared.forEach((tag, items) -> {
                boolean a = items.stream().anyMatch(i -> i.startsWith("ae2:"));
                boolean h = items.stream().anyMatch(i -> i.startsWith("hbm:"));
                if (a && h) {
                    both.add(tag + "=" + items);
                }
            });
            LOG.info("dohy-shots: TAGS communs aux deux : {} {}", both.size(), both);
            LOG.info("dohy-shots: VERDICT recettes {}", clashes.isEmpty() && cooking.isEmpty() ? "OK" : "A VOIR");
        }));
        ShotHarness.SHOTS.add(new ShotHarness.Shot("n8_touches", () -> {
            ShotHarness.extraWait = 10;
            Map<String, List<String>> byKey = new TreeMap<>();
            try {
                Field field = Minecraft.getInstance().options.getClass().getField("keyMappings");
                for (KeyMapping mapping : (KeyMapping[]) field.get(Minecraft.getInstance().options)) {
                    if (!mapping.isUnbound()) {
                        byKey.computeIfAbsent(mapping.saveString(), k -> new ArrayList<>()).add(mapping.getName());
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException error) {
                LOG.info("dohy-shots: TOUCHES illisibles : {}", error.toString());
            }
            List<String> clashes = new ArrayList<>();
            byKey.forEach((key, names) -> {
                boolean a = names.stream().anyMatch(n -> n.contains("ae2") || n.contains("appeng"));
                boolean h = names.stream().anyMatch(n -> n.contains("hbm"));
                if (a && h) {
                    clashes.add(key + "=" + names);
                }
            });
            long ae2Keys = byKey.values().stream().flatMap(List::stream).filter(n -> n.contains("ae2")).count();
            long hbmKeys = byKey.values().stream().flatMap(List::stream).filter(n -> n.contains("hbm")).count();
            LOG.info("dohy-shots: TOUCHES ae2 {} ; hbm {} ; conflits entre les deux : {}", ae2Keys, hbmKeys, clashes);
            return null;
        }));
        ShotHarness.SHOTS.add(server("n10_autocraft_pose", 80, player -> {
            ServerLevel level = (ServerLevel) player.level();
            IPartItem<?> craftCable = (IPartItem<?>) item("ae2:fluix_glass_cable");
            place(level, new BlockPos(CRAFT_X, -60, 300), "ae2:creative_energy_cell");
            for (int z = 301; z <= 307; z++) {
                PartHelper.setPart(level, new BlockPos(CRAFT_X, -60, z), null, null, craftCable);
            }
            place(level, CRAFTING, "ae2:1k_crafting_storage");
            place(level, CRAFTING2, "ae2:1k_crafting_storage");
            place(level, PROVIDER, "ae2:pattern_provider");
            place(level, ASSEMBLER, "ae2:molecular_assembler");
            // Les planches dans un disque du lecteur (stockage interne) ; la pierre dans un coffre (externe).
            place(level, DRIVE2, "ae2:drive");
            ItemStack cell = new ItemStack(item("ae2:item_storage_cell_64k"));
            StorageCell inv = StorageCells.getCellInventory(cell, null);
            inv.insert(AEItemKey.of(Items.OAK_PLANKS), 64, Actionable.MODULATE, IActionSource.empty());
            inv.persist();
            if (level.getBlockEntity(DRIVE2) instanceof DriveBlockEntity drive) {
                drive.getInternalInventory().setItemDirect(0, cell);
            }
            place(level, CHEST, "minecraft:chest");
            if (level.getBlockEntity(CHEST) instanceof net.minecraft.world.Container chest) {
                chest.setItem(0, new ItemStack(Items.COBBLESTONE, 32));
            }
            PartHelper.setPart(level, CHEST.east(), Direction.WEST, null, (IPartItem<?>) item("ae2:storage_bus"));
            ItemStack sticks = CraftingPatternHelper.encodeCraftingPattern(level, new Object[]{
                    Items.OAK_PLANKS, null, null, Items.OAK_PLANKS, null, null, null, null, null}, false, false);
            ItemStack slabs = CraftingPatternHelper.encodeCraftingPattern(level, new Object[]{
                    Items.COBBLESTONE, Items.COBBLESTONE, Items.COBBLESTONE, null, null, null, null, null, null},
                    false, false);
            if (level.getBlockEntity(PROVIDER) instanceof PatternProviderBlockEntity provider) {
                boolean a = provider.getLogic().getPatternInv().addItems(sticks).isEmpty();
                boolean b = provider.getLogic().getPatternInv().addItems(slabs).isEmpty();
                LOG.info("dohy-shots: AUTOCRAFT motifs poses : batons {} ; dalles {}", a, b);
            }
        }));
        ShotHarness.SHOTS.add(server("n11_autocraft_calcul", 40, player -> {
            ServerLevel level = (ServerLevel) player.level();
            IGrid grid = craftGrid(level);
            if (grid == null) {
                LOG.info("dohy-shots: AUTOCRAFT pas de reseau");
                return;
            }
            var service = grid.getStorageService();
            AEItemKey planks = AEItemKey.of(Items.OAK_PLANKS);
            AEItemKey cobble = AEItemKey.of(Items.COBBLESTONE);
            LOG.info("dohy-shots: AUTOCRAFT reseau : planches cache {} direct {} ; pierre cache {} direct {} ; "
                            + "processeurs {} ; motifs batons {} dalles {}",
                    service.getCachedInventory().get(planks), service.getInventory().getAvailableStacks().get(planks),
                    service.getCachedInventory().get(cobble), service.getInventory().getAvailableStacks().get(cobble),
                    grid.getCraftingService().getCpus().size(),
                    grid.getCraftingService().getCraftingFor(AEItemKey.of(Items.STICK)).size(),
                    grid.getCraftingService().getCraftingFor(AEItemKey.of(Items.COBBLESTONE_SLAB)).size());
            // La demande vient d'une machine du reseau (son pivot), comme un emetteur ou une interface :
            // sans noeud, AE2 ignore les motifs.
            IActionSource machine = IActionSource.ofMachine(grid::getPivot);
            IActionSource asPlayer = IActionSource.ofPlayer(player, grid::getPivot);
            PLANS.put("A batons (interne)", grid.getCraftingService().beginCraftingCalculation(level,
                    () -> machine, AEItemKey.of(Items.STICK), 32, CalculationStrategy.REPORT_MISSING_ITEMS));
            PLANS.put("B dalles (externe)", grid.getCraftingService().beginCraftingCalculation(level,
                    () -> machine, AEItemKey.of(Items.COBBLESTONE_SLAB), 6, CalculationStrategy.REPORT_MISSING_ITEMS));
            PLANS.put("C dalles (externe, joueur)", grid.getCraftingService().beginCraftingCalculation(level,
                    () -> asPlayer, AEItemKey.of(Items.COBBLESTONE_SLAB), 6, CalculationStrategy.REPORT_MISSING_ITEMS));
        }));
        ShotHarness.SHOTS.add(server("n12_autocraft_lance", 200, player -> {
            IGrid grid = craftGrid((ServerLevel) player.level());
            if (grid == null) {
                return;
            }
            PLANS.forEach((name, future) -> {
                try {
                    ICraftingPlan job = future.get(10, java.util.concurrent.TimeUnit.SECONDS);
                    List<String> missing = new ArrayList<>();
                    for (var entry : job.missingItems()) {
                        missing.add(entry.getKey() + "=" + entry.getLongValue());
                    }
                    String launched = "pas lance";
                    if (!name.startsWith("C")) {
                        ICraftingSubmitResult result = grid.getCraftingService().submitJob(job, null, null, true,
                                IActionSource.ofMachine(grid::getPivot));
                        launched = "lance=" + result.successful() + " (" + result.errorCode() + ")";
                    }
                    LOG.info("dohy-shots: AUTOCRAFT {} : simulation={} manque {} ; {}", name, job.simulation(),
                            missing, launched);
                } catch (Exception error) {
                    LOG.info("dohy-shots: AUTOCRAFT {} impossible : {}", name, error.toString());
                }
            });
        }));
        ShotHarness.SHOTS.add(server("n13_autocraft_mesure", 20, player -> {
            IGrid grid = craftGrid((ServerLevel) player.level());
            if (grid == null) {
                return;
            }
            var seen = grid.getStorageService().getInventory().getAvailableStacks();
            long sticks = seen.get(AEItemKey.of(Items.STICK));
            long planks = seen.get(AEItemKey.of(Items.OAK_PLANKS));
            long slabs = seen.get(AEItemKey.of(Items.COBBLESTONE_SLAB));
            long cobble = seen.get(AEItemKey.of(Items.COBBLESTONE));
            LOG.info("dohy-shots: AUTOCRAFT batons {} (32) ; planches {} (48) ; dalles {} (6) ; pierre {}",
                    sticks, planks, slabs, cobble);
            LOG.info("dohy-shots: VERDICT autocraft interne {} ; externe {}",
                    sticks == 32 && planks == 48 ? "OK" : "ECHEC", slabs == 6 ? "OK" : "ECHEC");
        }));
        ShotHarness.SHOTS.add(server("n9_vue", 60, player ->
                tp(player, 427.0d, -58.0d, 314.0d, 160.0f, 25.0f)));
    }
}
