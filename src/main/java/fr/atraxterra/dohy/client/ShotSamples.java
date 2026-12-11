package fr.atraxterra.dohy.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.client.gallery.GalleryMedia;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.screen.ClickerScreen;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.palamod.clicker.Clicker;
import fr.atraxterra.dohy.palamod.clicker.ClickerData;
import fr.atraxterra.dohy.palamod.clicker.ClickerView;
import fr.atraxterra.dohy.palamod.clicker.GalleryConfig;
import fr.atraxterra.dohy.ui.view.UiNet;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.slf4j.Logger;

/** Temporaire : la galerie du clicker, avec le pack d'essai de tools/galerie.py (2026-12-11). */
public final class ShotSamples {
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

    private static ShotHarness.Shot client(String name, int extra, Function<Minecraft, Screen> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                return action.apply(Minecraft.getInstance());
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
                return null;
            }
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static Object field(Object target, String name) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void set(Object target, String name, Object value) {
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** La video de la visionneuse, par le panneau de la galerie (champ et methode prives). */
    private static fr.atraxterra.dohy.client.gallery.GalleryVideo video(ClickerScreen screen) {
        try {
            Object panel = field(screen, "gallery");
            java.lang.reflect.Method method = panel.getClass().getDeclaredMethod("video");
            method.setAccessible(true);
            return (fr.atraxterra.dohy.client.gallery.GalleryVideo) method.invoke(panel);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ClickerScreen clicker() {
        return Minecraft.getInstance().gui.screen() instanceof ClickerScreen screen ? screen : null;
    }

    private static String state(ClickerData data) {
        Object gallery = field(data, "gallery");
        return "possedees=" + field(gallery, "owned") + " eclats=" + field(gallery, "shards") + " offertes="
                + field(gallery, "free") + " ouvertes=" + field(gallery, "opened") + " paliers="
                + field(gallery, "milestones");
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 40, player -> {
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear 1000000");
            command(player, "gamerule advance_time false");
            player.setGameMode(GameType.SURVIVAL);
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
            LOG.info("dohy-shots: CONFIG avant : {} existe={}", GalleryConfig.file(),
                    Files.exists(GalleryConfig.file()));
        }));
        // 1. le clicker, galerie vide : le fichier par defaut s'ecrit, pas de pochette offerte
        ShotHarness.SHOTS.add(server("g1_vide", 60, player -> {
            Clicker.open(player);
            LOG.info("dohy-shots: CONFIG ecrite : {} cartes={}", Files.exists(GalleryConfig.file()),
                    GalleryConfig.get().cards().size());
        }));
        ShotHarness.SHOTS.add(client("g1b_vide_galerie", 30, minecraft -> {
            List<String> packs = List.copyOf(minecraft.getResourcePackRepository().getSelectedIds());
            LOG.info("dohy-shots: PACKS actifs : {}", packs);
            LOG.info("dohy-shots: PACK galerie charge : {}",
                    packs.contains("dohy_galerie/galerie-essai.zip") ? "OK" : "ECHEC");
            clicker().showGallery(true);
            return null;
        }));
        // 2. les cartes d'essai arrivent dans le fichier : il est relu, la pochette de bienvenue tombe
        ShotHarness.SHOTS.add(server("g2_cartes", 60, player -> {
            try {
                Path file = GalleryConfig.file();
                JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                JsonObject sample = JsonParser.parseString(Files.readString(
                        Minecraft.getInstance().gameDirectory.toPath().resolve("galerie-essai.json")))
                        .getAsJsonObject();
                root.add("cards", sample.getAsJsonArray("cards"));
                Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(root),
                        StandardCharsets.UTF_8);
                Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(
                        System.currentTimeMillis() + 5000));
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            Clicker.open(player);
            ClickerData data = Clicker.data(player);
            LOG.info("dohy-shots: CARTES {} ; {}", GalleryConfig.get().cards().size(), state(data));
        }));
        // 3. la pochette offerte : la carte se retourne
        ShotHarness.SHOTS.add(client("g3_pochette", 40, minecraft -> {
            UiClient.send(ClickerView.ID, "gallery_pack", "", 0);
            return null;
        }));
        // 4. trente pochettes payees, puis une carte fabriquee avec les eclats ; le codec relu
        ShotHarness.SHOTS.add(server("g4_trente", 50, player -> {
            ClickerData data = Clicker.data(player);
            set(data, "points", 1.0e13d);
            int[] byRarity = new int[4];
            for (int pack = 0; pack < 30; pack++) {
                Clicker.handle(player, new UiNet.Action(ClickerView.ID, "gallery_pack", "", 0));
                String id = (String) field(data, "revealId");
                GalleryConfig.Card card = GalleryConfig.get().card(id);
                if (card != null) {
                    byRarity[Math.min(3, card.rarity())]++;
                }
            }
            LOG.info("dohy-shots: POCHETTES 30 : par rarete {} {} {} {} ; {} ; points {}", byRarity[0], byRarity[1],
                    byRarity[2], byRarity[3], state(data), data.points());
            ClickerData.GalleryState gallery = (ClickerData.GalleryState) field(data, "gallery");
            String missing = "";
            for (GalleryConfig.Card card : GalleryConfig.get().cards()) {
                if (!gallery.owns(card.id())) {
                    missing = card.id();
                    break;
                }
            }
            set(gallery, "shards", 100);
            Clicker.handle(player, new UiNet.Action(ClickerView.ID, "gallery_craft", missing, 0));
            LOG.info("dohy-shots: FABRIQUE {} : {} ; {}", missing, gallery.owns(missing) ? "OK" : "ECHEC",
                    state(data));
            Clicker.handle(player, new UiNet.Action(ClickerView.ID, "gallery_craft", missing, 0));
            LOG.info("dohy-shots: FABRIQUE deux fois (refusee, eclats inchanges) : {}", state(data));
            if (!gallery.owns("absente")) {
                set(gallery, "shards", 100);
                Clicker.handle(player, new UiNet.Action(ClickerView.ID, "gallery_craft", "absente", 0));
            }
            Tag saved = ClickerData.MAP_CODEC.codec().encodeStart(NbtOps.INSTANCE, data).getOrThrow();
            ClickerData read = ClickerData.MAP_CODEC.codec().parse(NbtOps.INSTANCE, saved).getOrThrow();
            LOG.info("dohy-shots: CODEC {} -> {}", state(data), state(read));
            LOG.info("dohy-shots: CODEC {}", state(data).equals(state(read)) ? "OK" : "ECHEC");
        }));
        // 5. la collection : vignettes, mosaiques, la carte sans fichier
        ShotHarness.SHOTS.add(client("g5_collection", 30, minecraft -> {
            ClickerScreen screen = clicker();
            screen.showGallery(false);
            screen.showGallery(true);
            LOG.info("dohy-shots: FICHIERS mini exemple_1={} flou exemple_1={} image absente={} son video={}",
                    GalleryMedia.present(GalleryMedia.thumb("exemple_1")),
                    GalleryMedia.present(GalleryMedia.teaser("exemple_1")),
                    GalleryMedia.present(GalleryMedia.image("absente")), GalleryMedia.hasSound("video_essai"));
            return null;
        }));
        // 6. une image en grand (paysage)
        ShotHarness.SHOTS.add(client("g6_image", 40, minecraft -> {
            clicker().viewCard("exemple_2");
            return null;
        }));
        // 7. la video : elle se lit ; l'image affichee avance
        ShotHarness.SHOTS.add(client("g7_video", 30, minecraft -> {
            clicker().viewCard("video_essai");
            return null;
        }));
        ShotHarness.SHOTS.add(client("g7b_video", 20, minecraft -> {
            ClickerScreen screen = clicker();
            LOG.info("dohy-shots: VIDEO image {} son actif {}", screen.videoFrame(), screen.videoSound());
            return null;
        }));
        // 8. le GIF anime : une video sans son, qui tourne en boucle
        ShotHarness.SHOTS.add(client("g8_gif", 30, minecraft -> {
            ClickerScreen screen = clicker();
            LOG.info("dohy-shots: VIDEO image apres {} (doit avoir avance)", screen.videoFrame());
            screen.viewCard("gif_essai");
            return null;
        }));
        ShotHarness.SHOTS.add(client("g8b_gif_boucle", 40, minecraft -> {
            fr.atraxterra.dohy.client.gallery.GalleryVideo video = video(clicker());
            LOG.info("dohy-shots: GIF image {} lecture {} duree {} s", clicker().videoFrame(),
                    video != null && video.playing(), video == null ? -1 : video.seconds());
            return null;
        }));
        ShotHarness.SHOTS.add(client("g8c_gif_boucle", 10, minecraft -> {
            fr.atraxterra.dohy.client.gallery.GalleryVideo video = video(clicker());
            boolean playing = video != null && video.playing();
            LOG.info("dohy-shots: GIF apres plus de trois tours : image {} lecture {} -> {}", clicker().videoFrame(),
                    playing, playing ? "BOUCLE OK" : "ECHEC");
            return null;
        }));
        // 9. la carte sans fichier
        ShotHarness.SHOTS.add(client("g9_absente", 30, minecraft -> {
            clicker().viewCard("absente");
            return null;
        }));
        ShotHarness.SHOTS.add(server("fin", 20, player -> player.closeContainer()));
    }
}
