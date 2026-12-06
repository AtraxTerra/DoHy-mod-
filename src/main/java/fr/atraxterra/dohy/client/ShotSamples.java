package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.jei.DoHyJeiPlugin;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import java.util.List;
import java.util.function.Consumer;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.slf4j.Logger;

/**
 * Temporaire (branche tmp/shots-tinkers) : Tinkers' Construct porte a part, avec les metaux de
 * Paladium (tags communs de DoHy) et de NTM NEXT (le jar du serveur). Une pioche et une epee de
 * chaque metal, son seau de metal fondu, les infobulles, puis JEI : fondre et couler.
 */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String[] METALS = {"paladium_amethyst", "titane", "paladium", "green_paladium", "endium",
        "titanium", "desh", "dura_steel", "starmetal", "combine_steel", "schrabidium"};
    /** Cases de l'inventaire des seaux : la fin du sac, puis la barre. */
    private static final int[] BUCKET_SLOTS = {31, 32, 33, 34, 35, 1, 2, 3, 4, 5, 6};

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
        LOG.info("dohy-shots: [tinkers] /{}", command);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    /** Un outil de fer, puis ses trois pieces passees au metal, range dans la case donnee. */
    private static void tool(ServerPlayer player, String tool, String metal, int slot) {
        String name = player.getName().getString();
        command(player, "item replace entity " + name + " weapon.mainhand with tconstruct:" + tool
                + "[minecraft:custom_data={tic_materials:[\"tconstruct:iron\",\"tconstruct:iron\","
                + "\"tconstruct:iron\"]}]");
        for (int part = 0; part < 3; part++) {
            command(player, "tconstruct materials set " + name + " " + part + " tconstruct:" + metal);
        }
        command(player, "item replace entity " + name + " container." + slot + " from entity " + name
                + " weapon.mainhand");
    }

    /**
     * Place la souris sur une case de l'inventaire ouvert. GLFW ignore le mouvement qu'il provoque
     * lui-meme (X11) : on ecrit directement la position que lit le jeu.
     */
    private static void hover(int slot) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            LOG.info("dohy-shots: [tinkers] pas d'inventaire ouvert");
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
            double mouseX = (left.getInt(screen) + x + 8) * scale;
            double mouseY = (top.getInt(screen) + y + 8) * scale;
            var handler = minecraft.mouseHandler;
            var xpos = handler.getClass().getDeclaredField("xpos");
            var ypos = handler.getClass().getDeclaredField("ypos");
            xpos.setAccessible(true);
            ypos.setAccessible(true);
            xpos.setDouble(handler, mouseX);
            ypos.setDouble(handler, mouseY);
            LOG.info("dohy-shots: [tinkers] souris sur la case {} : {} {}", slot, mouseX, mouseY);
        } catch (ReflectiveOperationException e) {
            LOG.warn("dohy-shots: [tinkers] souris non deplacee", e);
        }
    }

    /**
     * Une categorie de Tinkers dans JEI (melting, casting_table...), limitee aux recettes qui donnent
     * ce metal fondu (fondre) ou qui l'emploient (couler).
     */
    private static void jei(String fluidName, boolean produced, String category) {
        IJeiRuntime runtime = DoHyJeiPlugin.runtime();
        if (runtime == null) {
            LOG.info("dohy-shots: [tinkers] JEI absent");
            return;
        }
        Fluid fluid = BuiltInRegistries.FLUID.getValue(Identifier.fromNamespaceAndPath("tconstruct", fluidName));
        RecipeIngredientRole role = produced ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.INPUT;
        IFocus<?> focus = runtime.getJeiHelpers().getFocusFactory()
                .createFocus(role, NeoForgeTypes.FLUID_STACK, new FluidStack(fluid, 1000));
        Identifier uid = Identifier.fromNamespaceAndPath("tconstruct", category);
        IRecipeCategory<?> found = runtime.getRecipeManager().createRecipeCategoryLookup().get()
                .filter(candidate -> candidate.getRecipeType().getUid().equals(uid)).findFirst().orElse(null);
        if (found == null) {
            LOG.info("dohy-shots: [tinkers] categorie JEI {} introuvable", uid);
            runtime.getRecipesGui().show(focus);
            return;
        }
        show(runtime, found, focus);
    }

    private static <T> void show(IJeiRuntime runtime, IRecipeCategory<T> category, IFocus<?> focus) {
        List<IFocus<?>> focuses = List.of(focus);
        List<T> recipes = runtime.getRecipeManager().createRecipeLookup(category.getRecipeType())
                .limitFocus(focuses).get().toList();
        LOG.info("dohy-shots: [tinkers] JEI {} : {} recette(s)", category.getRecipeType().getUid(), recipes.size());
        if (!recipes.isEmpty()) {
            runtime.getRecipesGui().showRecipes(category, recipes, focuses);
        }
    }

    static void register() {
        ShotHarness.SHOTS.add(server("t00_sac", 200, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            player.setGameMode(GameType.SURVIVAL);
            String name = player.getName().getString();
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "clear " + name);
            for (int i = 0; i < METALS.length; i++) {
                tool(player, "pickaxe", METALS[i], 9 + i);
                tool(player, "sword", METALS[i], 20 + i);
            }
            for (int i = 0; i < METALS.length; i++) {
                command(player, "item replace entity " + name + " container." + BUCKET_SLOTS[i]
                        + " with tconstruct:molten_" + METALS[i] + "_bucket");
            }
            command(player, "item replace entity " + name + " container.0 with palamod:paladium_ingot 16");
            command(player, "item replace entity " + name + " container.7 with palamod:green_paladium_ingot 16");
            command(player, "item replace entity " + name + " container.8 with palamod:endium_ingot 16");
            command(player, "tconstruct materials stats tconstruct:head tconstruct:paladium");
            command(player, "tconstruct materials stats tconstruct:head tconstruct:schrabidium");
        }));
        ShotHarness.SHOTS.add(client("t01_inventaire", 40, () -> {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.gui.setScreen(new InventoryScreen(minecraft.player));
        }));
        ShotHarness.SHOTS.add(client("t02_pioche_paladium", 20, () -> hover(11)));
        ShotHarness.SHOTS.add(client("t03_epee_paladium_vert", 20, () -> hover(23)));
        ShotHarness.SHOTS.add(client("t04_pioche_endium", 20, () -> hover(13)));
        ShotHarness.SHOTS.add(client("t05_pioche_titane", 20, () -> hover(10)));
        ShotHarness.SHOTS.add(client("t06_epee_amethyste", 20, () -> hover(20)));
        ShotHarness.SHOTS.add(client("t07_pioche_schrabidium", 20, () -> hover(19)));
        ShotHarness.SHOTS.add(client("t08_epee_desh", 20, () -> hover(26)));
        ShotHarness.SHOTS.add(client("t09_seau_paladium", 20, () -> hover(33)));
        ShotHarness.SHOTS.add(client("t10_jei_titane_fondre", 60, () -> jei("molten_titanium", true, "melting")));
        ShotHarness.SHOTS.add(client("t11_jei_titane_couler", 60,
                () -> jei("molten_titanium", false, "casting_table")));
        ShotHarness.SHOTS.add(client("t12_jei_paladium_fondre", 60, () -> jei("molten_paladium", true, "melting")));
        ShotHarness.SHOTS.add(client("t13_jei_paladium_couler", 60,
                () -> jei("molten_paladium", false, "casting_table")));
        ShotHarness.SHOTS.add(client("t14_jei_desh_fondre", 60, () -> jei("molten_desh", true, "melting")));
        ShotHarness.SHOTS.add(client("t15_jei_schrabidium_couler", 60,
                () -> jei("molten_schrabidium", false, "casting_table")));
        ShotHarness.SHOTS.add(client("t16_jei_endium_fondre", 60, () -> jei("molten_endium", true, "melting")));
    }
}
