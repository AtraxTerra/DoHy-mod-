package fr.atraxterra.dohy.client.ui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.ui.Shortcuts;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * La colonne de raccourcis de l'inventaire, telle que le joueur l'a composee.
 *
 * <p>Gardee sur sa machine, dans {@code dohy_ui/raccourcis.json} du dossier du jeu,
 * comme les reglages de l'atlas : elle le suit d'un serveur a l'autre. Un fichier
 * absent ou illisible rend la colonne d'origine ({@link Shortcuts#DEFAULT}) ; un menu
 * inconnu (retire depuis) laisse sa case vide.
 */
public final class ShortcutPrefs {

    /** Le contenu du fichier. */
    private static final class Saved {
        List<String> inventaire = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static List<String> slots;

    private ShortcutPrefs() {
    }

    /** Les cases de la colonne, de haut en bas ; "" pour une case vide. */
    public static List<String> slots() {
        if (slots == null) {
            load();
        }
        return List.copyOf(slots);
    }

    /** Change la colonne, et l'ecrit tout de suite. */
    public static void set(List<String> value) {
        slots = Shortcuts.clean(value);
        save();
    }

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("dohy_ui").resolve("raccourcis.json");
    }

    private static void load() {
        slots = Shortcuts.clean(Shortcuts.DEFAULT);
        Path file = file();
        if (!Files.isRegularFile(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Saved saved = GSON.fromJson(reader, Saved.class);
            if (saved != null && saved.inventaire != null) {
                slots = Shortcuts.clean(saved.inventaire);
            }
        } catch (IOException | RuntimeException error) {
            DoHy.LOGGER.warn("Raccourcis : fichier illisible ({})", error.toString());
        }
    }

    private static void save() {
        Saved saved = new Saved();
        saved.inventaire = new ArrayList<>(slots);
        try {
            Files.createDirectories(file().getParent());
            try (Writer writer = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
                GSON.toJson(saved, writer);
            }
        } catch (IOException | RuntimeException error) {
            DoHy.LOGGER.warn("Raccourcis : fichier non ecrit ({})", error.toString());
        }
    }
}
