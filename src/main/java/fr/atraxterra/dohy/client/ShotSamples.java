package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.helios.Helios;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HudWidget;
import fr.atraxterra.dohy.client.helios.module.CameraModule;
import fr.atraxterra.dohy.client.helios.module.FreelookModule;
import fr.atraxterra.dohy.client.helios.module.HudModule;
import fr.atraxterra.dohy.client.helios.module.ZoomModule;
import fr.atraxterra.dohy.client.helios.screen.HeliosEditorScreen;
import fr.atraxterra.dohy.client.helios.screen.HeliosMenuScreen;
import fr.atraxterra.dohy.client.helios.setting.KeySetting;
import fr.atraxterra.dohy.client.helios.setting.Setting;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.palamod.achievement.Achievement;
import fr.atraxterra.dohy.palamod.achievement.Achievements;
import fr.atraxterra.dohy.profile.ProfileView;
import fr.atraxterra.dohy.profile.Profiles;
import fr.atraxterra.dohy.spawn.DoHySpawn;
import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.spawn.SpawnApi;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

/** Temporaire : le profil et la vitrine, et le feu de Helios (v34). */
final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();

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
        var server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    /** Une commande du client (/camera), comme si on la tapait. */
    private static void clientCommand(String command) {
        try {
            Class<?> handler = Class.forName("net.neoforged.neoforge.client.ClientCommandHandler");
            Method run = handler.getMethod("runCommand", String.class);
            LOG.info("dohy-shots: /{} -> {}", command, run.invoke(null, command));
            return;
        } catch (Throwable t) {
            LOG.info("dohy-shots: runCommand indisponible ({}), essai par la connexion", t.toString());
        }
        try {
            Object connection = Minecraft.getInstance().player.connection;
            Method send = connection.getClass().getMethod("sendCommand", String.class);
            send.invoke(connection, command);
            LOG.info("dohy-shots: /{} envoyee par la connexion", command);
        } catch (Throwable t) {
            LOG.error("dohy-shots: commande " + command, t);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void set(HeliosModule module, String id, Object value) {
        for (Setting<?, ?> setting : module.settings()) {
            if (setting.id().equals(id)) {
                ((Setting) setting).set(value);
                LOG.info("dohy-shots: {}.{} = {}", module.id(), id, setting.label());
                return;
            }
        }
        LOG.info("dohy-shots: reglage {}.{} introuvable", module.id(), id);
    }

    private static KeySetting keyOf(HeliosModule module) {
        for (Setting<?, ?> setting : module.settings()) {
            if (setting instanceof KeySetting key) {
                return key;
            }
        }
        return null;
    }

    private static HeliosModule module(String id) {
        HeliosModule module = Helios.byId(id);
        if (module == null) {
            LOG.info("dohy-shots: module {} introuvable", id);
        }
        return module;
    }

    private static void enable(String... ids) {
        for (String id : ids) {
            HeliosModule module = module(id);
            if (module != null) {
                module.setEnabled(true);
            }
        }
    }

    private static void disable(String... ids) {
        for (String id : ids) {
            HeliosModule module = module(id);
            if (module != null) {
                module.setEnabled(false);
            }
        }
    }

    private static Screen screen() {
        return Minecraft.getInstance().gui.screen();
    }

    private static void click(double x, double y, int button) {
        Screen screen = screen();
        if (screen == null) {
            LOG.info("dohy-shots: pas d'ecran pour le clic");
            return;
        }
        screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0)), false);
    }

    private static void drag(double x, double y) {
        Screen screen = screen();
        if (screen != null) {
            screen.mouseDragged(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), 0.0d, 0.0d);
        }
    }

    private static void release(double x, double y) {
        Screen screen = screen();
        if (screen != null) {
            screen.mouseReleased(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)));
        }
    }

    private static void press(int key, int modifiers) {
        Screen screen = screen();
        if (screen == null) {
            LOG.info("dohy-shots: pas d'ecran pour la touche {}", key);
            return;
        }
        screen.keyPressed(new KeyEvent(key, 0, modifiers));
    }

    private static HudWidget widget(String id) {
        HeliosModule module = module(id);
        return module == null ? null : module.widget();
    }

    private static double cx(HudWidget widget) {
        return widget.left() + widget.width() / 2.0d;
    }

    private static double cy(HudWidget widget) {
        return widget.top() + widget.height() / 2.0d;
    }

    private static String where(HudWidget widget) {
        return widget.placement() + " coin " + Math.round(widget.left()) + "," + Math.round(widget.top()) + " taille "
                + Math.round(widget.width()) + "x" + Math.round(widget.height()) + " calque " + widget.layer();
    }

    private static void state(String label) {
        Screen screen = screen();
        LOG.info("dohy-shots: {} : ecran {}", label, screen == null ? "aucun" : screen.getClass().getSimpleName());
    }

    /** Un clic aux coordonnees de la maquette d'un ecran du kit. */
    private static void clickDesign(double x, double y) {
        Screen screen = screen();
        if (screen == null) {
            LOG.info("dohy-shots: pas d'ecran pour le clic maquette");
            return;
        }
        try {
            Class<?> kit = fr.atraxterra.dohy.client.ui.UiScreen.class;
            java.lang.reflect.Field scale = kit.getDeclaredField("scale");
            java.lang.reflect.Field originX = kit.getDeclaredField("originX");
            java.lang.reflect.Field originY = kit.getDeclaredField("originY");
            scale.setAccessible(true);
            originX.setAccessible(true);
            originY.setAccessible(true);
            double sx = originX.getFloat(screen) + x * scale.getFloat(screen);
            double sy = originY.getFloat(screen) + y * scale.getFloat(screen);
            screen.mouseClicked(new MouseButtonEvent(sx, sy, new MouseButtonInfo(0, 0)), false);
            screen.mouseReleased(new MouseButtonEvent(sx, sy, new MouseButtonInfo(0, 0)));
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: clic maquette", e);
        }
    }

    private static void type(String text) {
        Screen screen = screen();
        for (int index = 0; index < text.length(); index++) {
            screen.charTyped(new CharacterEvent(text.charAt(index)));
        }
    }

    @SuppressWarnings("unchecked")
    private static void grantAchievements(ServerPlayer player, int count) {
        try {
            Object data = Achievements.data(player);
            java.lang.reflect.Field field = data.getClass().getDeclaredField("done");
            field.setAccessible(true);
            java.util.Set<String> done = (java.util.Set<String>) field.get(data);
            int added = 0;
            for (Achievement achievement : Achievements.catalogue()) {
                if (added >= count) {
                    break;
                }
                if (done.add(achievement.id())) {
                    added++;
                }
            }
            LOG.info("dohy-shots: {} succes valides en plus, {} en tout", added, done.size());
        } catch (ReflectiveOperationException e) {
            LOG.error("dohy-shots: succes", e);
        }
    }

    private static void action(ServerPlayer player, String verb, String argument, int amount) {
        Profiles.handle(player, new UiNet.Action(ProfileView.ID, verb, argument, amount));
    }

    static void register() {
        ShotHarness.SHOTS.add(server("d00_spawn", 300, player -> {
            command(player, "time set noon");
            command(player, "weather clear");
            player.setGameMode(GameType.SURVIVAL);
            SpawnApi.enter(player);
            Ariane.skip(player);
            ShotHarness.until = () -> Minecraft.getInstance().level != null
                    && Minecraft.getInstance().level.dimension() == DoHySpawn.DIMENSION;
        }));
        ShotHarness.SHOTS.add(server("p00_donnees", 20, player -> {
            Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null));
            Ariane.skip(player);
            String name = player.getScoreboardName();
            grantAchievements(player, 12);
            command(player, "give " + name + " minecraft:diamond_sword[minecraft:enchantments={sharpness:5}]");
            command(player, "give " + name + " minecraft:elytra");
            command(player, "give " + name + " minecraft:totem_of_undying");
            command(player, "give " + name + " minecraft:enchanted_golden_apple 3");
            command(player, "give " + name + " minecraft:netherite_pickaxe");
        }));
        ShotHarness.SHOTS.add(server("p01_profil", 40, player -> Profiles.open(player, player, 0)));
        ShotHarness.SHOTS.add(client("p02_bannieres", 20, () -> clickDesign(415.0d, 51.0d)));
        ShotHarness.SHOTS.add(client("p03_banniere_choisie", 20, () -> clickDesign(240.0d, 78.0d)));
        ShotHarness.SHOTS.add(client("p04_banniere_validee", 30, () -> clickDesign(348.0d, 219.0d)));
        ShotHarness.SHOTS.add(client("p05_description", 20, () -> {
            clickDesign(200.0d, 190.0d);
            type("Salut ! Je joue a DoHy depuis le debut.");
            press(GLFW.GLFW_KEY_ENTER, 0);
            type("Mineur avant tout, et collectionneur de badges.");
        }));
        ShotHarness.SHOTS.add(client("p06_description_validee", 30, () -> {
            press(GLFW.GLFW_KEY_ENTER, GLFW.GLFW_MOD_CONTROL);
        }));
        ShotHarness.SHOTS.add(server("p07_vitrine", 30, player -> action(player, "tab", "", 1)));
        ShotHarness.SHOTS.add(client("p08_badges", 20, () -> clickDesign(223.0d, 79.0d)));
        ShotHarness.SHOTS.add(client("p09_badge_choisi", 20, () -> clickDesign(113.0d, 78.0d)));
        ShotHarness.SHOTS.add(client("p10_badge_valide", 30, () -> clickDesign(348.0d, 219.0d)));
        ShotHarness.SHOTS.add(server("p10b_badges", 30, player -> {
            action(player, "badge", Achievements.catalogue().get(3).id(), 1);
            action(player, "badge", Achievements.catalogue().get(5).id(), 2);
        }));
        ShotHarness.SHOTS.add(client("p11_objets", 20, () -> clickDesign(87.0d, 199.0d)));
        ShotHarness.SHOTS.add(client("p12_objet_choisi", 20, () -> clickDesign(113.0d, 78.0d)));
        ShotHarness.SHOTS.add(client("p13_objet_valide", 30, () -> clickDesign(348.0d, 219.0d)));
        ShotHarness.SHOTS.add(server("p13b_objets", 30, player -> {
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                String id = net.minecraft.core.registries.BuiltInRegistries.ITEM
                        .getKey(player.getInventory().getItem(slot).getItem()).getPath();
                if (id.equals("elytra")) {
                    action(player, "item", String.valueOf(slot), 1);
                } else if (id.equals("totem_of_undying")) {
                    action(player, "item", String.valueOf(slot), 3);
                } else if (id.equals("netherite_pickaxe")) {
                    action(player, "item", String.valueOf(slot), 4);
                }
            }
            LOG.info("dohy-shots: profil {}", Profiles.data(player));
        }));
        ShotHarness.SHOTS.add(client("p14_liste", 20, () -> clickDesign(260.0d, 111.0d)));
        ShotHarness.SHOTS.add(client("p15_ferme", 10, () -> {
            press(GLFW.GLFW_KEY_ESCAPE, 0);
            press(GLFW.GLFW_KEY_ESCAPE, 0);
            state("profil ferme");
        }));
        // Le feu : celui du jeu, puis celui de Helios, plus bas.
        ShotHarness.SHOTS.add(server("f00_feu_jeu", 20, player -> {
            player.setRemainingFireTicks(200);
            LOG.info("dohy-shots: feu serveur {}", player.getRemainingFireTicks());
        }));
        ShotHarness.SHOTS.add(client("f01_feu_helios", 20, () -> {
            LOG.info("dohy-shots: feu client {}", Minecraft.getInstance().player.isOnFire());
            enable("fire");
        }));
        ShotHarness.SHOTS.add(server("f02_eteint", 10, player -> {
            LOG.info("dohy-shots: feu serveur avant {}", player.getRemainingFireTicks());
            player.setRemainingFireTicks(0);
        }));
    }
}
