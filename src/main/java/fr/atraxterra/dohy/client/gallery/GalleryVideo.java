package fr.atraxterra.dohy.client.gallery;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import fr.atraxterra.dohy.DoHy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryUtil;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Une video de la galerie, lue image par image dans la visionneuse.
 *
 * <p>Minecraft ne lit pas de video : {@code tools/galerie.py} la decoupe en images JPEG
 * (20 par seconde, 640 pixels de large au plus), rangees dans un fichier {@code .dvid} du
 * pack, et son son en Ogg, declare dans {@code sounds.json}. Le fichier :
 * {@code DOHYVID1}, puis largeur, hauteur, images par seconde (en milliemes) et nombre
 * d'images (entiers de 4 octets, gros-boutiens), la table des positions de chaque image
 * (une de plus que d'images), et les images bout a bout.
 *
 * <p>Le fichier est lu une fois, hors du fil de rendu, dans une memoire native ; chaque
 * image est decodee au moment ou elle s'affiche (stb_image, celui du jeu), dans une seule
 * texture, filtree en lineaire pour un agrandissement doux. Le son part avec la lecture ;
 * le jeu ne sait pas le reprendre au milieu, donc la video se lit du debut (pas de pause).
 * Une video sans son (un GIF anime) tourne en boucle, comme dans un navigateur.
 */
public final class GalleryVideo implements AutoCloseable {

    private static final byte[] MAGIC = "DOHYVID1".getBytes(StandardCharsets.US_ASCII);
    private static int serial;

    /** Le fichier lu : ses dimensions, sa cadence, ses images. */
    private record Clip(int width, int height, float fps, int[] offsets, ByteBuffer data) {
        int frames() {
            return offsets.length - 1;
        }
    }

    private final String card;
    private final boolean loop;
    private final Identifier textureId;
    private final CompletableFuture<Clip> loading;
    private Clip clip;
    private Texture texture;
    private String error = "";
    private boolean closed;
    private boolean playing;
    /** Lire des que le fichier est lu : {@link #play} a ete demande avant. */
    private boolean autoplay;
    private long started;
    private int shown = -1;
    private boolean muted;
    private SoundInstance sound;

    private GalleryVideo(String card, boolean loop) {
        this.card = card;
        this.loop = loop;
        this.textureId = Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "galerie_video/" + (serial++));
        Identifier file = GalleryMedia.video(card);
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(file);
        if (resource.isEmpty()) {
            this.loading = CompletableFuture.failedFuture(new IOException("fichier absent : " + file));
        } else {
            this.loading = CompletableFuture.supplyAsync(() -> read(resource.get()));
        }
    }

    /** Commence a lire le fichier de cette carte, hors du fil de rendu ; {@code loop} : en boucle. */
    public static GalleryVideo open(String card, boolean loop) {
        return new GalleryVideo(card, loop);
    }

    private static Clip read(Resource resource) {
        try (InputStream stream = resource.open(); DataInputStream in = new DataInputStream(stream)) {
            byte[] magic = in.readNBytes(MAGIC.length);
            if (!java.util.Arrays.equals(magic, MAGIC)) {
                throw new IOException("ce n'est pas une video de la galerie");
            }
            int width = in.readInt();
            int height = in.readInt();
            float fps = in.readInt() / 1000.0f;
            int frames = in.readInt();
            if (width <= 0 || height <= 0 || width > 4096 || height > 4096 || frames <= 0 || frames > 100_000
                    || fps <= 0.0f) {
                throw new IOException("en-tete invalide");
            }
            int[] offsets = new int[frames + 1];
            for (int index = 0; index <= frames; index++) {
                offsets[index] = in.readInt();
            }
            byte[] bytes = in.readAllBytes();
            if (offsets[frames] > bytes.length) {
                throw new IOException("fichier tronque");
            }
            ByteBuffer data = MemoryUtil.memAlloc(Math.max(1, bytes.length));
            data.put(bytes).flip();
            return new Clip(width, height, fps, offsets, data);
        } catch (IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
    }

    /** La texture a dessiner, ou {@code null} tant qu'aucune image n'est prete. */
    public Identifier texture() {
        update();
        return texture != null && shown >= 0 ? textureId : null;
    }

    public int width() {
        return clip == null ? 0 : clip.width();
    }

    public int height() {
        return clip == null ? 0 : clip.height();
    }

    public boolean ready() {
        update();
        return clip != null && texture != null;
    }

    public boolean loading() {
        update();
        return clip == null && error.isEmpty();
    }

    /** Pourquoi la video ne se lit pas ; vide si elle se lit. */
    public String error() {
        update();
        return error;
    }

    public boolean playing() {
        return playing || autoplay;
    }

    public boolean muted() {
        return muted;
    }

    /** La duree, en secondes. */
    public float seconds() {
        return clip == null ? 0.0f : clip.frames() / clip.fps();
    }

    /** Ou en est la lecture, en secondes. */
    public float position() {
        if (clip == null) {
            return 0.0f;
        }
        if (!playing) {
            return shown < 0 ? 0.0f : Math.min(seconds(), (shown + 1) / clip.fps());
        }
        float elapsed = (System.currentTimeMillis() - started) / 1000.0f;
        return loop && seconds() > 0 ? elapsed % seconds() : Math.min(seconds(), elapsed);
    }

    /** Lit depuis le debut. */
    public void play() {
        if (clip == null) {
            autoplay = true;
            return;
        }
        stopSound();
        playing = true;
        started = System.currentTimeMillis();
        shown = -1;
        if (!muted) {
            startSound();
        }
    }

    public void stop() {
        autoplay = false;
        playing = false;
        stopSound();
    }

    /** Coupe ou remet le son : il repart du debut avec la video. */
    public void toggleMute() {
        muted = !muted;
        if (muted) {
            stopSound();
        } else if (playing) {
            play();
        }
    }

    /** Le son joue-t-il en ce moment ? */
    public boolean soundActive() {
        return sound != null && Minecraft.getInstance().getSoundManager().isActive(sound);
    }

    private void startSound() {
        if (!GalleryMedia.hasSound(card)) {
            return;
        }
        sound = new SimpleSoundInstance(GalleryMedia.sound(card), SoundSource.MASTER, 1.0f, 1.0f,
                RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0.0d, 0.0d, 0.0d, true);
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    private void stopSound() {
        if (sound != null) {
            Minecraft.getInstance().getSoundManager().stop(sound);
            sound = null;
        }
    }

    /** Prend le fichier lu, cree la texture, et affiche l'image du moment. */
    private void update() {
        if (closed) {
            return;
        }
        if (clip == null && error.isEmpty() && loading.isDone()) {
            try {
                clip = loading.join();
                texture = new Texture(clip.width(), clip.height());
                Minecraft.getInstance().getTextureManager().register(textureId, texture);
                show(0);
                if (autoplay) {
                    autoplay = false;
                    play();
                }
            } catch (RuntimeException failure) {
                Throwable cause = failure.getCause() != null ? failure.getCause() : failure;
                error = cause.getMessage() == null ? cause.toString() : cause.getMessage();
                DoHy.LOGGER.warn("Galerie : video {} illisible ({})", card, error);
            }
        }
        if (clip == null || texture == null) {
            return;
        }
        if (playing) {
            long elapsed = System.currentTimeMillis() - started;
            int frame = (int) (elapsed * clip.fps() / 1000.0f);
            if (frame >= clip.frames()) {
                if (loop) {
                    // Un tour de plus : le debut recule d'autant de tours entiers.
                    long period = Math.max(1L, (long) (clip.frames() * 1000.0f / clip.fps()));
                    started += elapsed / period * period;
                    frame = Math.min(clip.frames() - 1,
                            (int) ((System.currentTimeMillis() - started) * clip.fps() / 1000.0f));
                } else {
                    playing = false;
                    stopSound();
                    frame = clip.frames() - 1;
                }
            }
            show(frame);
        }
    }

    /** Decode une image dans la texture (stb_image lit le JPEG ; les pixels vont tels quels). */
    private void show(int frame) {
        if (frame == shown || frame < 0 || frame >= clip.frames()) {
            return;
        }
        int start = clip.offsets()[frame];
        int length = clip.offsets()[frame + 1] - start;
        int[] width = new int[1];
        int[] height = new int[1];
        int[] channels = new int[1];
        long pixels = STBImage.nstbi_load_from_memory(MemoryUtil.memAddress(clip.data()) + start, length, width,
                height, channels, 4);
        if (pixels == 0L) {
            DoHy.LOGGER.warn("Galerie : image {} de la video {} illisible ({})", frame, card,
                    STBImage.stbi_failure_reason());
            shown = frame;
            return;
        }
        try {
            if (width[0] == clip.width() && height[0] == clip.height()) {
                NativeImage image = texture.getPixels();
                if (image != null) {
                    MemoryUtil.memCopy(pixels, image.getPointer(), (long) clip.width() * clip.height() * 4L);
                    texture.upload();
                }
            }
        } finally {
            STBImage.nstbi_image_free(pixels);
        }
        shown = frame;
    }

    /** L'image du moment, pour les essais : -1 avant la premiere. */
    public int frame() {
        return shown;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        stopSound();
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(textureId);
            texture = null;
        }
        if (clip != null) {
            MemoryUtil.memFree(clip.data());
            clip = null;
        } else {
            loading.thenAccept(late -> MemoryUtil.memFree(late.data()));
        }
    }

    /** Une texture filtree en lineaire, bords non repetes : la video s'agrandit sans escaliers. */
    private static final class Texture extends DynamicTexture {
        Texture(int width, int height) {
            super(() -> "dohy galerie video", width, height, true);
            this.sampler = RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE,
                    AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false);
        }
    }
}
