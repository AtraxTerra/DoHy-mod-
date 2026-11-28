package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.foundry.FoundryScreen;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.yggdrasil.MasteryScreen;
import fr.atraxterra.dohy.palamod.foundry.Foundry;
import fr.atraxterra.dohy.palamod.foundry.FoundryForgeBlock;
import fr.atraxterra.dohy.palamod.foundry.FoundryShape;
import fr.atraxterra.dohy.palamod.foundry.FoundryView;
import fr.atraxterra.dohy.palamod.foundry.PalaFoundry;
import fr.atraxterra.dohy.palamod.yggdrasil.Mastery;
import fr.atraxterra.dohy.palamod.yggdrasil.PalaYggdrasil;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.spawn.SpawnApi;
import fr.atraxterra.dohy.ui.view.UiNet;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Temporaire : la Fonderie ancestrale (la forge au spawn, l'ecran, la cinematique, le rituel). */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int FLOOR = 200;
    private static final BlockPos FORGE = new BlockPos(-35, FLOOR + 1, 16);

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

    /** Un ecran ouvert par le serveur ; la souris va ou on le dit (maquette), une fois l'ecran ouvert. */
    private static ShotHarness.Shot serverMenu(String name, int extra, Class<?> screen, double designX, double designY,
                                               int settle, Consumer<ServerPlayer> action) {
        ShotHarness.Shot base = server(name, extra, action);
        return new ShotHarness.Shot(name, () -> {
            net.minecraft.client.gui.screens.Screen opened = base.screen().get();
            int[] parked = {0};
            ShotHarness.until = () -> {
                if (screen.isInstance(Minecraft.getInstance().gui.screen())) {
                    design(designX, designY);
                    return ++parked[0] >= settle;
                }
                return false;
            };
            return opened;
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

    private static void as(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    private static void look(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        command(player, String.format(Locale.ROOT, "execute in dohy:spawn run tp @a %.2f %.2f %.2f %.1f %.1f", x, y,
                z, yaw, pitch));
    }

    /** Place la souris, en pixels de la fenetre. */
    private static void cursor(double x, double y) {
        var handler = Minecraft.getInstance().mouseHandler;
        try {
            var xpos = handler.getClass().getDeclaredField("xpos");
            var ypos = handler.getClass().getDeclaredField("ypos");
            xpos.setAccessible(true);
            ypos.setAccessible(true);
            xpos.setDouble(handler, x);
            ypos.setDouble(handler, y);
        } catch (ReflectiveOperationException e) {
            LOG.warn("dohy-shots: souris non deplacee", e);
        }
    }

    /** La souris sur un point de la maquette de l'ecran ouvert (echelle et origine lues dans l'ecran). */
    private static void design(double designX, double designY) {
        if (!(Minecraft.getInstance().gui.screen() instanceof UiScreen screen)) {
            cursor(designX, designY);
            return;
        }
        try {
            float scale = field(UiScreen.class, "scale").getFloat(screen);
            float originX = field(UiScreen.class, "originX").getFloat(screen);
            float originY = field(UiScreen.class, "originY").getFloat(screen);
            int gui = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
            cursor((originX + designX * scale) * gui, (originY + designY * scale) * gui);
        } catch (ReflectiveOperationException e) {
            LOG.warn("dohy-shots: maquette illisible", e);
        }
    }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static FoundryScreen foundry() {
        return Minecraft.getInstance().gui.screen() instanceof FoundryScreen screen ? screen : null;
    }

    /** Recale l'horloge de l'ecran : son mode a commence il y a {@code seconds} secondes. */
    private static void at(double seconds) {
        FoundryScreen screen = foundry();
        try {
            field(FoundryScreen.class, "modeStart").setDouble(screen, System.nanoTime() / 1.0e9d - seconds);
            LOG.info("dohy-shots: horloge a {} s, mode {}", seconds, field(FoundryScreen.class, "mode").get(screen));
        } catch (ReflectiveOperationException | NullPointerException e) {
            LOG.error("dohy-shots: horloge", e);
        }
    }

    private static Object call(String name, Class<?>[] types, Object... args) {
        FoundryScreen screen = foundry();
        try {
            Method method = FoundryScreen.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(screen, args);
        } catch (ReflectiveOperationException | NullPointerException e) {
            LOG.error("dohy-shots: appel " + name, e);
            return null;
        }
    }

    private static void navigate(int index) {
        call("navigate", new Class<?>[]{int.class}, index);
    }

    private static void click(double x, double y) {
        LOG.info("dohy-shots: clic {} {} = {}", x, y, call("backgroundClicked",
                new Class<?>[]{double.class, double.class, int.class}, x, y, 0));
    }

    private static void useForge(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        BlockState state = level.getBlockState(FORGE);
        var result = state.useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(FORGE), Direction.EAST,
                FORGE, false));
        LOG.info("dohy-shots: forge {} : clic = {}, vue ouverte = {}", state, result,
                UiNet.isOpen(player, FoundryView.ID));
    }

    private static int count(ServerPlayer player, String id) {
        var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        int count = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static void inventory(ServerPlayer player, String when) {
        LOG.info("dohy-shots: {} : pioche en paladium {}, findium {}, trixium {}, titane {}, diamants {}", when,
                count(player, "palamod:paladium_pickaxe"), count(player, "palamod:findium"),
                count(player, "palamod:trixium"), count(player, "palamod:titane_ingot"),
                count(player, "minecraft:diamond"));
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (Foundry.forged(stack)) {
                LOG.info("dohy-shots: {} : objet forge en {} : {} x{} ; composants {}", when, slot,
                        stack.getHoverName().getString(), stack.getCount(), stack.getComponentsPatch());
            }
        }
    }

    private static void forge(ServerPlayer player, String recipe) {
        Foundry.handle(player, new UiNet.Action(FoundryView.ID, "forge", recipe, 0));
        LOG.info("dohy-shots: forger {} demande", recipe);
    }

    private static void giveProspector(ServerPlayer player) {
        command(player, "give @a palamod:paladium_pickaxe 1");
        command(player, "give @a palamod:findium 12");
        command(player, "give @a palamod:trixium 4");
        command(player, "give @a palamod:titane_ingot 32");
        command(player, "give @a minecraft:diamond 4");
    }

    static void register() {
        ShotHarness.SHOTS.add(server("a0_depart", 40, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            command(player, "gamerule doDaylightCycle false");
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            SpawnApi.enter(player);
            ShotHarness.until = () -> !SpawnApi.building() && Minecraft.getInstance().level != null
                    && Minecraft.getInstance().level.dimension() == DoHySpawn.DIMENSION;
        }));
        ShotHarness.SHOTS.add(server("a1_parvis", 60, player -> {
            ServerLevel spawn = player.level().getServer().getLevel(DoHySpawn.DIMENSION);
            LOG.info("dohy-shots: forge posee = {}", spawn.getBlockState(FORGE));
            int parts = 0;
            for (Map.Entry<BlockPos, BlockState> part : FoundryShape.parts(FORGE, Direction.EAST).entrySet()) {
                if (spawn.getBlockState(part.getKey()).equals(part.getValue())) {
                    parts++;
                }
            }
            LOG.info("dohy-shots: parties en place = {} / {}", parts, FoundryShape.CELLS.size() - 1);
            look(player, -21.5, FLOOR + 3.2, 16.5, 90.0f, 9.0f);
        }));
        ShotHarness.SHOTS.add(server("a2_face", 40, player -> look(player, -28.8, FLOOR + 2.4, 16.5, 90.0f, 12.0f)));
        ShotHarness.SHOTS.add(server("a3_cote", 40, player -> look(player, -35.5, FLOOR + 3.0, 25.5, 180.0f, 12.0f)));
        ShotHarness.SHOTS.add(server("a4_dessus", 40, player -> look(player, -34.5, FLOOR + 16.0, 16.5, 90.0f, 90.0f)));
        ShotHarness.SHOTS.add(server("a5_dos", 40, player -> look(player, -42.5, FLOOR + 3.0, 16.5, -90.0f, 12.0f)));

        // -- L'ecran : trois maitrises du palier 2, les ingredients de la pioche du prospecteur -----------
        ShotHarness.SHOTS.add(server("b0_maitrises", 20, player -> {
            player.setData(PalaYggdrasil.MASTERY.get(), new Mastery.State(0, 30, 30, 30, 0,
                    List.of("mineur_1", "mineur_2a", "chasseur_1", "chasseur_2a", "alchimiste_1", "alchimiste_2a")));
            giveProspector(player);
            inventory(player, "avant");
            look(player, -30.5, FLOOR + 1.0, 16.5, 90.0f, 10.0f);
        }));
        ShotHarness.SHOTS.add(serverMenu("b1_intro_salle", -25, FoundryScreen.class, 4.0d, 4.0d, 6,
                ShotSamples::useForge));
        ShotHarness.SHOTS.add(client("b2_intro_porte", -26, () -> at(2.75d)));
        ShotHarness.SHOTS.add(client("b3_intro_ouverture", -26, () -> at(4.05d)));
        ShotHarness.SHOTS.add(client("b4_choix", 10, () -> {
            call("endIntro", new Class<?>[0]);
            design(320.0d, 285.0d);
        }));
        ShotHarness.SHOTS.add(client("b5_verrou", 10, () -> {
            navigate(1);
            design(320.0d, 285.0d);
        }));
        ShotHarness.SHOTS.add(client("b6_ingredient", 10, () -> {
            navigate(0);
            design(480.7d, 97.7d);
        }));
        ShotHarness.SHOTS.add(client("b7_ressources", 10, () -> {
            navigate(9);
            design(320.0d, 285.0d);
        }));
        ShotHarness.SHOTS.add(client("b8_glisse", -24, () -> {
            navigate(0);
            design(4.0d, 4.0d);
        }));

        // -- Le rituel -------------------------------------------------------------------------------------
        ShotHarness.SHOTS.add(server("c0_forge", -20, player -> {
            player.setGameMode(GameType.SURVIVAL);
            forge(player, "pioche_du_prospecteur");
            inventory(player, "apres la forge");
        }));
        ShotHarness.SHOTS.add(client("c1_vol", -26, () -> at(1.3d)));
        ShotHarness.SHOTS.add(client("c2_charge", -26, () -> at(2.75d)));
        ShotHarness.SHOTS.add(client("c3_implosion", -26, () -> at(3.62d)));
        ShotHarness.SHOTS.add(client("c4_eclat", -26, () -> at(3.86d)));
        ShotHarness.SHOTS.add(client("c5_or", -26, () -> at(4.55d)));
        ShotHarness.SHOTS.add(client("c6_revelation", 10, () -> {
            at(5.7d);
            design(320.0d, 186.0d);
        }));
        ShotHarness.SHOTS.add(client("c7_retour", 16, () -> {
            click(320.0d, 285.0d);
            design(4.0d, 4.0d);
        }));
        ShotHarness.SHOTS.add(client("c8_annonce", -18, () -> Minecraft.getInstance().gui.setScreen(null)));
        ShotHarness.SHOTS.add(server("c9_objet", 10, player -> inventory(player, "apres l'annonce")));

        // -- Les refus : la forge occupee, les ressources manquantes ---------------------------------------
        ShotHarness.SHOTS.add(serverMenu("d0_rouvert", -24, FoundryScreen.class, 4.0d, 4.0d, 4,
                ShotSamples::useForge));
        ShotHarness.SHOTS.add(client("d1_choix", 10, () -> call("endIntro", new Class<?>[0])));
        // Deux forges de suite : la seconde est refusee tant que le rituel n'est pas fini (5,4 s).
        ShotHarness.SHOTS.add(server("d2_occupe", 4, player -> {
            giveProspector(player);
            forge(player, "pioche_du_prospecteur");
            forge(player, "pioche_du_prospecteur");
            inventory(player, "deux forges de suite");
        }));
        ShotHarness.SHOTS.add(server("d3_attente", 110, player -> LOG.info("dohy-shots: attente de la forge")));
        ShotHarness.SHOTS.add(server("d4_ressources", 20, player -> forge(player, "elixir_du_prospecteur")));
        ShotHarness.SHOTS.add(server("d5_maitrise", 20, player -> forge(player, "marteau_ancestral")));
        ShotHarness.SHOTS.add(client("d6_ferme", 10, () -> Minecraft.getInstance().gui.setScreen(null)));

        // -- L'arbre des maitrises : le noeud dit ce qu'il ouvre a la fonderie -------------------------------
        ShotHarness.SHOTS.add(serverMenu("e0_arbre", 20, MasteryScreen.class, 4.0d, 4.0d, 20, player -> {
            player.setGameMode(GameType.CREATIVE);
            as(player, "maitrises");
        }));
        ShotHarness.SHOTS.add(client("e1_noeud", 10, () -> {
            try {
                if (Minecraft.getInstance().gui.screen() instanceof MasteryScreen screen) {
                    field(MasteryScreen.class, "selected").set(screen, "mineur_2a");
                }
            } catch (ReflectiveOperationException e) {
                LOG.error("dohy-shots: noeud", e);
            }
            design(4.0d, 4.0d);
        }));
        ShotHarness.SHOTS.add(client("e2_ferme", 10, () -> Minecraft.getInstance().gui.setScreen(null)));

        // -- Une seconde forge, posee puis cassee par une partie ---------------------------------------------
        ShotHarness.SHOTS.add(server("f0_pose", 40, player -> {
            ServerLevel spawn = player.level().getServer().getLevel(DoHySpawn.DIMENSION);
            BlockPos test = new BlockPos(0, FLOOR + 1, 54);
            LOG.info("dohy-shots: place pour une forge sur le pont (sud) = {}", FoundryShape.fits(spawn, test,
                    Direction.SOUTH));
            LOG.info("dohy-shots: place pour une forge contre la forge du spawn = {}", FoundryShape.fits(spawn,
                    FORGE.east(2), Direction.EAST));
            spawn.setBlock(test, PalaFoundry.FORGE.get().defaultBlockState().setValue(FoundryForgeBlock.FACING,
                    Direction.SOUTH), Block.UPDATE_ALL);
            for (Map.Entry<BlockPos, BlockState> part : FoundryShape.parts(test, Direction.SOUTH).entrySet()) {
                spawn.setBlock(part.getKey(), part.getValue(), Block.UPDATE_ALL);
            }
            look(player, 0.5, FLOOR + 3.0, 62.5, 180.0f, 14.0f);
        }));
        ShotHarness.SHOTS.add(server("f1_casse", 30, player -> {
            ServerLevel spawn = player.level().getServer().getLevel(DoHySpawn.DIMENSION);
            BlockPos test = new BlockPos(0, FLOOR + 1, 54);
            BlockPos part = FoundryShape.toWorld(test, Direction.SOUTH, 2, 0, 1);
            LOG.info("dohy-shots: partie cassee en {} : {}", part, spawn.getBlockState(part));
            spawn.destroyBlock(part, false);
            int left = 0;
            for (Map.Entry<BlockPos, BlockState> cell : FoundryShape.parts(test, Direction.SOUTH).entrySet()) {
                if (spawn.getBlockState(cell.getKey()).is(PalaFoundry.PART.get())) {
                    left++;
                }
            }
            LOG.info("dohy-shots: apres la casse : forge = {}, parties restantes = {}", spawn.getBlockState(test), left);
        }));
        ShotHarness.SHOTS.add(server("f2_nuit", 50, player -> {
            command(player, "time set midnight");
            look(player, -27.5, FLOOR + 2.6, 13.5, 70.0f, 8.0f);
        }));
        ShotHarness.SHOTS.add(server("f3_fin", 10, player -> command(player, "time set noon")));
    }
}
