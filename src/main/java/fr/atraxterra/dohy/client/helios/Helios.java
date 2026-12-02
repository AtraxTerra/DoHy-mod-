package fr.atraxterra.dohy.client.helios;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.helios.module.ArmorStatusModule;
import fr.atraxterra.dohy.client.helios.module.CameraModule;
import fr.atraxterra.dohy.client.helios.module.CompassModule;
import fr.atraxterra.dohy.client.helios.module.CooldownsModule;
import fr.atraxterra.dohy.client.helios.module.CoordinatesModule;
import fr.atraxterra.dohy.client.helios.module.CpsModule;
import fr.atraxterra.dohy.client.helios.module.CrosshairsModule;
import fr.atraxterra.dohy.client.helios.module.FireModule;
import fr.atraxterra.dohy.client.helios.module.FovModule;
import fr.atraxterra.dohy.client.helios.module.FpsModule;
import fr.atraxterra.dohy.client.helios.module.FreelookModule;
import fr.atraxterra.dohy.client.helios.module.GammaModule;
import fr.atraxterra.dohy.client.helios.module.HitboxModule;
import fr.atraxterra.dohy.client.helios.module.HudModule;
import fr.atraxterra.dohy.client.helios.module.KeystrokesModule;
import fr.atraxterra.dohy.client.helios.module.MotionBlurModule;
import fr.atraxterra.dohy.client.helios.module.PingModule;
import fr.atraxterra.dohy.client.helios.module.PotionCounterModule;
import fr.atraxterra.dohy.client.helios.module.SnaplookModule;
import fr.atraxterra.dohy.client.helios.module.TimeModule;
import fr.atraxterra.dohy.client.helios.module.ToggleSprintModule;
import fr.atraxterra.dohy.client.helios.module.ViewBobbingModule;
import fr.atraxterra.dohy.client.helios.module.WeatherModule;
import fr.atraxterra.dohy.client.helios.module.ZoomModule;
import fr.atraxterra.dohy.client.helios.setting.KeySetting;
import fr.atraxterra.dohy.client.helios.setting.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Helios, les modules de confort de Paladium (Helios 9.31 au bytecode) : la liste des modules dans
 * l'ordre du jar, et leur fichier ({@code config/dohy-helios.json}), ecrit une seconde apres le
 * dernier changement.
 *
 * <p>Modules repris : boussole, coordonnees, FPS, latence, CPS, touches, armure, compteur de
 * potions, recharges, champ de vision, balancement, camera libre, perspective rapide, flou
 * cinetique, viseur, boites de collision, feu, luminosite, heure, meteo, sprint automatique, et
 * l'apparence globale ; les cameras de voyage ({@code /camera}). Le zoom est un ajout de DoHy.
 */
public final class Helios {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final long SAVE_DELAY = 1000L;

    private static final List<HeliosModule> MODULES = new ArrayList<>();
    private static boolean initialized;
    private static boolean loading;
    private static long dirtyAt;

    /** L'editeur : grille de 8 pixels et magnetisme ({@code grid}, {@code snap} du jar). */
    private static boolean grid;
    private static boolean snap = true;
    /** Le mot d'accueil a la premiere connexion a deja ete dit. */
    private static boolean hinted;

    private Helios() {
    }

    private static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        loading = true;
        try {
            // l'ordre du jar, groupe par groupe
            Collections.addAll(MODULES, HudModule.INSTANCE, CompassModule.INSTANCE, CoordinatesModule.INSTANCE,
                    FpsModule.INSTANCE, CpsModule.INSTANCE, PingModule.INSTANCE, ArmorStatusModule.INSTANCE,
                    PotionCounterModule.INSTANCE, KeystrokesModule.INSTANCE);
            Collections.addAll(MODULES, FovModule.INSTANCE, ViewBobbingModule.INSTANCE, FreelookModule.INSTANCE,
                    SnaplookModule.INSTANCE, MotionBlurModule.INSTANCE, ZoomModule.INSTANCE);
            Collections.addAll(MODULES, CrosshairsModule.INSTANCE, HitboxModule.INSTANCE, FireModule.INSTANCE,
                    GammaModule.INSTANCE, TimeModule.INSTANCE, WeatherModule.INSTANCE);
            Collections.addAll(MODULES, ToggleSprintModule.INSTANCE, CooldownsModule.INSTANCE,
                    CameraModule.INSTANCE);
            load();
        } finally {
            loading = false;
            dirtyAt = 0L;
        }
    }

    public static List<HeliosModule> modules() {
        init();
        return MODULES;
    }

    public static HeliosModule byId(String id) {
        for (HeliosModule module : modules()) {
            if (module.id().equals(id)) {
                return module;
            }
        }
        return null;
    }

    /** Un reglage a change : le fichier s'ecrira dans une seconde. */
    public static void dirty() {
        if (!loading) {
            dirtyAt = Util.getMillis();
        }
    }

    /** A chaque tick du client : les modules actifs, puis le fichier s'il attend. */
    public static void tick() {
        for (HeliosModule module : modules()) {
            if (module.active()) {
                try {
                    module.onTick();
                } catch (RuntimeException error) {
                    DoHy.LOGGER.error("Helios : le module {} a echoue", module.id(), error);
                }
            }
        }
        if (dirtyAt != 0L && Util.getMillis() - dirtyAt >= SAVE_DELAY) {
            save();
        }
    }

    /** Toutes les touches des modules actifs. */
    public static List<KeySetting> keys() {
        List<KeySetting> keys = new ArrayList<>();
        for (HeliosModule module : modules()) {
            if (!module.active()) {
                continue;
            }
            for (Setting<?, ?> setting : module.settings()) {
                if (setting instanceof KeySetting key) {
                    keys.add(key);
                }
            }
        }
        return keys;
    }

    /** Coupe les touches tenues (monde quitte). */
    public static void releaseKeys() {
        for (HeliosModule module : modules()) {
            for (Setting<?, ?> setting : module.settings()) {
                if (setting instanceof KeySetting key) {
                    key.release();
                }
            }
        }
    }

    public static boolean hinted() {
        return hinted;
    }

    public static void setHinted() {
        hinted = true;
        dirty();
    }

    public static boolean grid() {
        return grid;
    }

    public static void setGrid(boolean value) {
        grid = value;
        dirty();
    }

    public static boolean snap() {
        return snap;
    }

    public static void setSnap(boolean value) {
        snap = value;
        dirty();
    }

    // -- Le fichier -----------------------------------------------------------------------------

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("dohy-helios.json");
    }

    private static void load() {
        Path path = file();
        if (!Files.isRegularFile(path)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject modules = root.has("modules") ? root.getAsJsonObject("modules") : new JsonObject();
            for (HeliosModule module : MODULES) {
                if (!modules.has(module.id())) {
                    continue;
                }
                JsonObject saved = modules.getAsJsonObject(module.id());
                if (saved.has("enabled")) {
                    module.restore(saved.get("enabled").getAsBoolean());
                }
                JsonObject settings = saved.has("settings") ? saved.getAsJsonObject("settings") : new JsonObject();
                for (Setting<?, ?> setting : module.ownSettings()) {
                    setting.load(settings.get(setting.id()));
                }
                if (module.widget() != null && saved.has("widget")) {
                    module.widget().load(saved.getAsJsonObject("widget"));
                }
                if (saved.has("data")) {
                    module.data(saved.get("data"));
                }
            }
            hinted = root.has("hinted") && root.get("hinted").getAsBoolean();
            if (root.has("editor")) {
                JsonObject editor = root.getAsJsonObject("editor");
                grid = editor.has("grid") && editor.get("grid").getAsBoolean();
                snap = !editor.has("snap") || editor.get("snap").getAsBoolean();
            }
        } catch (Exception error) {
            DoHy.LOGGER.warn("Helios : fichier illisible ({}), reglages par defaut", path, error);
        }
    }

    public static void save() {
        dirtyAt = 0L;
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        JsonObject modules = new JsonObject();
        for (HeliosModule module : MODULES) {
            JsonObject saved = new JsonObject();
            saved.addProperty("enabled", module.enabled());
            JsonObject settings = new JsonObject();
            for (Setting<?, ?> setting : module.ownSettings()) {
                JsonElement value = setting.save();
                if (value != null) {
                    settings.add(setting.id(), value);
                }
            }
            if (!settings.isEmpty()) {
                saved.add("settings", settings);
            }
            if (module.widget() != null) {
                saved.add("widget", module.widget().save());
            }
            JsonElement data = module.data();
            if (data != null) {
                saved.add("data", data);
            }
            modules.add(module.id(), saved);
        }
        root.add("modules", modules);
        JsonObject editor = new JsonObject();
        editor.addProperty("grid", grid);
        editor.addProperty("snap", snap);
        root.add("editor", editor);
        root.addProperty("hinted", hinted);
        Path path = file();
        try {
            Files.createDirectories(path.getParent());
            Path temp = path.resolveSibling(path.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(root, writer);
            }
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception error) {
            DoHy.LOGGER.warn("Helios : impossible d'ecrire {}", path, error);
        }
    }
}
