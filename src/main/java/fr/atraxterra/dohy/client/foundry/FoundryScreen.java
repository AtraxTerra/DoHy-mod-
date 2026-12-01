package fr.atraxterra.dohy.client.foundry;

import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.client.ui.ViewScreen;
import fr.atraxterra.dohy.palamod.PalaMod;
import fr.atraxterra.dohy.palamod.foundry.FoundryView;
import fr.atraxterra.dohy.palamod.foundry.PalaFoundry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * L'ecran de la Fonderie ancestrale ({@code UIFoundryForge} et {@code FoundryForgeScene} de PalaFoundry).
 *
 * <p><b>La maquette</b> est celle du jar, a 1920 x 1080, divisee par trois : le panneau quadrille au
 * milieu, « FONDERIE ANCESTRALE » en haut a gauche, la maitrise demandee (PREREQUIS) et les six
 * ingredients en haut a droite, le nom de la recette au-dessus du carrousel, les fleches et le bouton
 * FORGER en bas.
 *
 * <p><b>Le carrousel</b> range les recettes en losanges sur un arc ({@code SLOT_KEYS} du jar : la
 * recette choisie au milieu, grande, ses voisines plus bas et plus petites), mene par un ressort. On
 * passe d'une recette a l'autre aux fleches, au clavier (gauche, droite), a la molette, en tirant le
 * carrousel ou en cliquant une voisine ; Entree ou Espace forge.
 *
 * <p><b>Le rituel</b> suit le minutage du jar ({@code FORGE_*}, 5,4 secondes) : l'interface s'efface,
 * la lave monte, les ingredients s'allument l'un apres l'autre et volent dans le losange, qui chauffe
 * du gris au blanc pendant que l'anneau tourne et que la foudre tombe ; il se contracte, tout se fige
 * un instant, puis il eclate : eclair, onde, etincelles, fissures, et l'objet forge parait dans l'or.
 * « OBJET FORGE » et RECUPERER ramenent au carrousel. L'objet est deja dans l'inventaire : fermer
 * l'ecran pendant le rituel ne fait rien perdre.
 *
 * <p><b>L'ouverture</b> est la video du jar (foundry_intro.mp4), en planche de 149 images : la salle,
 * la forge, la porte du foyer et ses runes, un trait de lumiere qui s'ouvre sur l'ecran. Elle se joue
 * en entier la premiere fois de la partie, puis seulement sa fin ; un clic la passe. La musique du
 * jar suit, plus basse pendant le rituel.
 */
public class FoundryScreen extends UiScreen implements ViewScreen<FoundryView> {

    // -- La maquette (le jar, divise par trois) ----------------------------------------------------

    private static final int W = 640;
    private static final int H = 360;
    private static final float GUI_X = 176.0f / 3.0f;
    private static final float GUI_Y = 91.0f / 3.0f;
    private static final float GUI_W = 1569.0f / 3.0f;
    private static final float GUI_H = 898.0f / 3.0f;
    private static final float INNER_X = 213.0f / 3.0f;
    private static final float INNER_Y = 128.0f / 3.0f;
    private static final float INNER_W = 1495.0f / 3.0f;
    private static final float INNER_H = 823.0f / 3.0f;
    private static final float INNER_BOTTOM = INNER_Y + INNER_H;
    private static final float CENTER_X = 320.0f;
    private static final float CENTER_Y = 186.0f;
    /** La surface de la lave, montee : sous les losanges voisins ({@code poolY} du jar, 951 - 260). */
    private static final float POOL_TOP = 691.0f / 3.0f;

    /** Les places du carrousel, de -3 a +3 : x, y, taille (pointe a pointe), opacite. */
    private static final float[][] SLOT_KEYS = {
            {-110.0f / 3.0f, 770.0f / 3.0f, 120.0f / 3.0f, 0.0f},
            {257.0f / 3.0f, 690.0f / 3.0f, 148.0f / 3.0f, 1.0f},
            {587.0f / 3.0f, 623.0f / 3.0f, 148.0f / 3.0f, 1.0f},
            {960.0f / 3.0f, 558.0f / 3.0f, 186.0f / 3.0f, 1.0f},
            {1333.0f / 3.0f, 623.0f / 3.0f, 148.0f / 3.0f, 1.0f},
            {1663.0f / 3.0f, 688.0f / 3.0f, 148.0f / 3.0f, 1.0f},
            {2030.0f / 3.0f, 770.0f / 3.0f, 120.0f / 3.0f, 0.0f},
    };

    private static final float TITLE_X = 249.0f / 3.0f;
    private static final float TITLE_Y = 159.0f / 3.0f;
    private static final float TITLE_W = 407.0f / 3.0f;
    private static final float PREREQ_X = 1215.0f / 3.0f;
    private static final float PREREQ_Y = 163.0f / 3.0f;
    private static final float PREREQ_W = 456.0f / 3.0f;
    private static final float ORE_X = 1254.0f / 3.0f;
    private static final float ORE_STEP = 76.0f / 3.0f;
    private static final float ORE_Y = 245.0f / 3.0f + 8.0f;
    private static final float NAME_Y = 312.0f / 3.0f;
    private static final float BUTTON_X = 774.0f / 3.0f;
    private static final float BUTTON_Y = 837.0f / 3.0f;
    private static final float BUTTON_W = 372.0f / 3.0f;
    private static final float BUTTON_H = 41.0f / 3.0f;
    private static final float ARROW_SIZE = 41.0f / 3.0f;
    private static final float ARROW_LEFT_X = 698.0f / 3.0f;
    private static final float ARROW_RIGHT_X = 1181.0f / 3.0f;
    private static final float ARROW_Y = 838.0f / 3.0f;
    private static final float BANNER_Y = 190.0f / 3.0f;

    // -- Les images (celles du jar) ---------------------------------------------------------------

    private static final Identifier BACKGROUND = gui("background");
    private static final Identifier FORGE_BUTTON = gui("forge");
    private static final Identifier RECOVER_BUTTON = gui("recover");
    private static final Identifier FORGED = gui("forged");
    private static final Identifier FORGED_SHINE = gui("forged_shine");
    private static final Identifier INTRO = gui("intro");
    private static final Identifier LOCK = Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE,
            "textures/gui/yggdrasil/lock.png");

    // -- La cinematique : 149 images de 160 x 90, a 30 par seconde, 12 par rangee ------------------

    private static final int INTRO_FRAMES = 149;
    private static final int INTRO_FPS = 30;
    private static final int INTRO_COLUMNS = 12;
    private static final int INTRO_FRAME_W = 160;
    private static final int INTRO_FRAME_H = 90;
    private static final int INTRO_TEXTURE_W = 1920;
    private static final int INTRO_TEXTURE_H = 1170;
    private static final double INTRO_SPLIT_START = 3.62d;
    private static final double INTRO_SPLIT_END = 4.45d;
    private static final double INTRO_ITEMS = 3.95d;
    private static final double INTRO_END = 4.95d;
    /** Les fois suivantes, la cinematique reprend juste avant que le trait de lumiere s'ouvre. */
    private static final double INTRO_QUICK = 3.3d;
    /** La cinematique entiere ne se joue qu'une fois par partie. */
    private static boolean introSeen;

    // -- Le rituel (FoundryForgeScene du jar), en secondes ----------------------------------------

    private static final double FORGE_ANTICIPATION = 0.2d;
    private static final double FORGE_RISE = 0.85d;
    private static final double FORGE_LAUNCH = 1.05d;
    private static final double FORGE_STAGGER = 0.11d;
    private static final double FORGE_FLIGHT = 0.6d;
    private static final double FORGE_CHARGE_START = 1.9d;
    private static final double FORGE_CHARGE_END = 3.55d;
    private static final double FORGE_IMPLOSION_END = 3.92d;
    private static final double FORGE_EXPLOSION = 4.01d;
    private static final double FORGE_END = 5.4d;
    /** Quand chaque ingredient s'allume ({@code ORE_IGNITION}). */
    private static final double[] ORE_IGNITION = {0.55d, 0.62d, 0.69d, 0.76d, 0.83d, 0.9d};
    private static final double BACK_DURATION = 0.6d;
    private static final double STEP = 1.0d / 120.0d;

    // -- Les couleurs (FoundryForgeConstant du jar) -----------------------------------------------

    private static final float[] HEAT_STOPS = {0.0f, 0.18f, 0.42f, 0.65f, 0.85f, 1.0f};
    private static final int[] HEAT_COLORS = {0xFF2B2D35, 0xFF5A1206, 0xFFB8300A, 0xFFFF6A1A, 0xFFFFC14A, 0xFFFFF3D2};
    private static final int[] LAVA = {0xFFFFF3D2, 0xFFFFD27A, 0xFFFFB347, 0xFFFF8A2A, 0xFFFF5A1A, 0xFFE8401A,
            0xFFB8300A};
    private static final int[] SPARK_COLORS = {0xFFFFF3D2, 0xFFFFE08A, 0xFFFFC14A};
    private static final int[] CHUNK_COLORS = {0xFF5A1206, 0xFFB8300A, 0xFFE8401A};
    private static final int BACKDROP = 0xFF0B0A10;
    private static final int SLOT_FILL_TOP = 0xFF16171B;
    private static final int SLOT_FILL_BOTTOM = 0xFF0B0C0E;
    private static final int BOX_FILL = 0xFF44434F;
    private static final int BOX_LINE = 0xFF2C2B34;
    private static final int BOX_EDGE = 0xFF3B3A46;
    private static final int BOX_SHADE = 0xFF2C2B36;
    private static final int GOLD = 0xFFFFC14A;
    private static final int GREEN = 0xFF25E251;
    private static final int RED = 0xFFFF5A5A;

    private enum Mode {
        INTRO, CHOICE, FORGE, REVEAL, BACK
    }

    /** Une etincelle, un eclat, une braise. */
    private static final class Particle {
        float x;
        float y;
        float vx;
        float vy;
        float gravity;
        float drag;
        float size;
        float life;
        float age;
        int color;
        boolean rising;
    }

    /** Un eclair, de la lave au losange : une ligne brisee qui vit quelques centiemes. */
    private static final class Bolt {
        final float[] xs;
        final float[] ys;
        float age;
        final float life;

        Bolt(float[] xs, float[] ys, float life) {
            this.xs = xs;
            this.ys = ys;
            this.life = life;
        }
    }

    /** Une bulle de lave qui monte, grossit et creve a la surface. */
    private static final class Bubble {
        float x;
        float depth;
        float radius;
        float age;
        float life;
    }

    /** Une fissure du losange, apres l'eclat : une ligne brisee depuis le centre (en rayons). */
    private record Crack(float[] xs, float[] ys, float delay) {
    }

    private FoundryView view;
    private final Random random = new Random();
    private final List<Particle> particles = new ArrayList<>();
    private final List<Bolt> bolts = new ArrayList<>();
    private final List<Bubble> bubbles = new ArrayList<>();
    private final List<Crack> cracks = new ArrayList<>();
    private final float[] slotHover = new float[64];
    /** Les ingredients deja arrives dans le losange (leur eclat, une fois). */
    private final boolean[] arrived = new boolean[6];

    private Mode mode = Mode.INTRO;
    private double modeStart;
    private double lastTime = -1.0d;
    private double accumulator;
    private double introOffset;
    private boolean introSoundPlayed;
    private int selected;
    private double position;
    private double velocity;
    private int titleIndex;
    private int previousTitle = -1;
    private int titleDirection = 1;
    private double titleChangedAt = -10.0d;
    private double ingredientsChangedAt = -10.0d;
    private long forgedSeen;
    private boolean pending;
    private double pendingAt;
    private int forgeIndex = -1;
    private ItemStack forgeResult = ItemStack.EMPTY;
    private double timeScale = 1.0d;
    private double boltTimer;
    private double emberTimer;
    private double bubbleTimer;
    private boolean exploded;
    private double flash;
    private double shakeImpulse;
    private double ctaPress;
    private boolean dragging;
    private boolean dragged;
    private double dragStartX;
    private double dragOrigin;
    private long lastScroll;
    private FoundryMusic music;
    private SoundInstance forgeSound;
    private SoundInstance openSound;

    public FoundryScreen(FoundryView view) {
        super(Component.literal("Fonderie ancestrale"), W, H);
        this.view = view;
        this.forgedSeen = view.forged();
        this.introOffset = introSeen ? INTRO_QUICK : 0.0d;
        introSeen = true;
        this.modeStart = now();
    }

    private static Identifier gui(String name) {
        return Identifier.fromNamespaceAndPath(PalaMod.NAMESPACE, "textures/gui/foundry/" + name + ".png");
    }

    private static double now() {
        return System.nanoTime() / 1.0e9d;
    }

    @Override
    public Identifier viewId() {
        return FoundryView.ID;
    }

    @Override
    public void accept(FoundryView next) {
        String keep = current() == null ? null : current().id();
        this.view = next;
        this.pending = false;
        if (keep != null) {
            for (int index = 0; index < next.recipes().size(); index++) {
                if (next.recipes().get(index).id().equals(keep)) {
                    selected = index;
                    break;
                }
            }
        }
        selected = clampIndex(selected);
        if (next.forged() != forgedSeen) {
            forgedSeen = next.forged();
            FoundryView.Recipe recipe = next.recipe(next.forgedRecipe());
            if (recipe != null) {
                startForge(next.recipes().indexOf(recipe), recipe);
            }
        }
    }

    /**
     * La maquette du jar est l'ecran entier, ses marges comprises : elle remplit la fenetre, sans la
     * marge des autres ecrans du kit. A 1920 x 1080, une unite fait trois pixels : les images du jar
     * (le fond, les boutons, le titre) tombent a leur taille.
     */
    @Override
    protected void init() {
        super.init();
        int guiScale = Math.max(1, minecraft.getWindow().getGuiScale());
        float fit = Math.min(width / (float) W, height / (float) H);
        float physical = (float) Math.floor(fit * guiScale);
        scale = physical >= 1.0f ? physical / guiScale : fit;
        originX = Math.round((width - W * scale) / 2.0f * guiScale) / (float) guiScale;
        originY = Math.round((height - H * scale) / 2.0f * guiScale) / (float) guiScale;
        Ui.drawUnit(unit());
    }

    @Override
    protected void build() {
    }

    @Override
    public void removed() {
        super.removed();
        if (music != null) {
            music.fadeOut();
            music = null;
        }
        if (forgeSound != null) {
            minecraft.getSoundManager().stop(forgeSound);
            forgeSound = null;
        }
        if (openSound != null) {
            minecraft.getSoundManager().stop(openSound);
            openSound = null;
        }
    }

    private FoundryView.Recipe current() {
        if (view.recipes().isEmpty()) {
            return null;
        }
        return view.recipes().get(clampIndex(selected));
    }

    private int clampIndex(int index) {
        return Math.max(0, Math.min(view.recipes().size() - 1, index));
    }

    private double elapsed() {
        return now() - modeStart;
    }

    /** Le temps du rituel, a l'echelle du jar (5,4 s) quelle que soit la duree reglee. */
    private double forgeTime() {
        double scale = FORGE_END / Math.max(0.5d, view.duration());
        return elapsed() * scale;
    }

    private double introTime() {
        return introOffset + elapsed();
    }

    private void changeMode(Mode next) {
        mode = next;
        modeStart = now();
    }

    // -- Le temps ----------------------------------------------------------------------------------

    private void update() {
        double time = now();
        if (lastTime < 0) {
            lastTime = time;
        }
        double dt = Math.min(0.1d, time - lastTime);
        lastTime = time;
        if (mode == Mode.INTRO) {
            double intro = introTime();
            if (!introSoundPlayed) {
                introSoundPlayed = true;
                if (introOffset <= 0.0d) {
                    openSound = SimpleSoundInstance.forUI(PalaFoundry.OPEN.get(), 1.0f, 1.0f);
                    minecraft.getSoundManager().play(openSound);
                } else {
                    play(PalaFoundry.NAVIGATE.get(), 0.8f, 0.8f);
                }
            }
            if (intro >= INTRO_END) {
                endIntro();
            }
        }
        if (mode == Mode.FORGE && forgeTime() >= FORGE_END) {
            changeMode(Mode.REVEAL);
            if (music != null) {
                music.target(1.0f);
            }
        }
        if (mode == Mode.BACK && elapsed() >= BACK_DURATION) {
            changeMode(Mode.CHOICE);
            cracks.clear();
            forgeIndex = -1;
        }
        if (pending && time - pendingAt > 3.0d) {
            pending = false;
        }
        accumulator += dt;
        while (accumulator >= STEP) {
            accumulator -= STEP;
            step(STEP);
        }
    }

    private void endIntro() {
        changeMode(Mode.CHOICE);
        if (music == null) {
            minecraft.getMusicManager().stopPlaying();
            music = new FoundryMusic();
            minecraft.getSoundManager().play(music);
        }
    }

    private void step(double dt) {
        // Le carrousel : un ressort vers la recette choisie, sauf quand on le tire.
        if (!dragging) {
            double stiffness = 140.0d;
            double damping = 2.0d * Math.sqrt(stiffness) * 0.92d;
            velocity += (stiffness * (selected - position) - damping * velocity) * dt;
            position += velocity * dt;
        }
        ctaPress = Math.max(0.0d, ctaPress - dt * 5.0d);
        flash = Math.max(0.0d, flash - dt * 2.4d);
        shakeImpulse = Math.max(0.0d, shakeImpulse - dt * 3.0d);
        double t = mode == Mode.FORGE ? forgeTime() : -1.0d;
        // Le coup d'arret : tout se fige juste avant l'eclat.
        timeScale = t >= FORGE_IMPLOSION_END && t < FORGE_EXPLOSION ? 0.0d : 1.0d;
        double sdt = dt * timeScale;
        if (mode == Mode.FORGE) {
            stepForge(t, sdt);
        }
        if (mode == Mode.FORGE || mode == Mode.REVEAL) {
            stepPool(sdt);
        } else {
            bubbles.clear();
        }
        stepParticles(sdt, t);
        for (Iterator<Bolt> it = bolts.iterator(); it.hasNext(); ) {
            Bolt bolt = it.next();
            bolt.age += (float) sdt;
            if (bolt.age >= bolt.life) {
                it.remove();
            }
        }
    }

    private void stepForge(double t, double dt) {
        if (dt <= 0) {
            return;
        }
        // La charge : des eclairs de plus en plus serres, des braises qui montent de la lave.
        if (t >= FORGE_CHARGE_START && t < FORGE_CHARGE_END) {
            double charge = (t - FORGE_CHARGE_START) / (FORGE_CHARGE_END - FORGE_CHARGE_START);
            boltTimer -= dt;
            if (boltTimer <= 0) {
                bolt();
                boltTimer = 0.16d - 0.11d * charge + random.nextDouble() * 0.05d;
            }
        }
        if (t >= FORGE_RISE && t < FORGE_EXPLOSION) {
            emberTimer -= dt;
            if (emberTimer <= 0) {
                ember();
                emberTimer = 0.03d;
            }
        }
        // L'implosion : les braises sont aspirees vers le losange.
        if (t >= FORGE_CHARGE_END && t < FORGE_IMPLOSION_END) {
            for (Particle particle : particles) {
                float dx = CENTER_X - particle.x;
                float dy = CENTER_Y - particle.y;
                float distance = Math.max(4.0f, (float) Math.sqrt(dx * dx + dy * dy));
                particle.vx += dx / distance * 900.0f * (float) dt;
                particle.vy += dy / distance * 900.0f * (float) dt;
            }
        }
        if (!exploded && t >= FORGE_EXPLOSION) {
            explode();
        }
    }

    private void stepPool(double dt) {
        float level = poolLevel();
        if (level <= 0.01f || dt <= 0) {
            bubbles.removeIf(bubble -> (bubble.age += (float) dt) >= bubble.life);
            return;
        }
        bubbleTimer -= dt;
        if (bubbleTimer <= 0) {
            Bubble bubble = new Bubble();
            bubble.x = INNER_X + 6.0f + random.nextFloat() * (INNER_W - 12.0f);
            bubble.depth = 4.0f + random.nextFloat() * 18.0f;
            bubble.radius = 1.0f + random.nextFloat() * 1.8f;
            bubble.life = 0.6f + random.nextFloat() * 0.5f;
            bubbles.add(bubble);
            bubbleTimer = 0.05d + random.nextDouble() * 0.08d;
        }
        bubbles.removeIf(bubble -> (bubble.age += (float) dt) >= bubble.life);
    }

    private void stepParticles(double dt, double t) {
        if (dt <= 0) {
            return;
        }
        for (Iterator<Particle> it = particles.iterator(); it.hasNext(); ) {
            Particle particle = it.next();
            particle.age += (float) dt;
            if (particle.age >= particle.life) {
                it.remove();
                continue;
            }
            float drag = (float) Math.pow(particle.drag, dt * 60.0d);
            particle.vx *= drag;
            particle.vy *= drag;
            particle.vy += particle.gravity * (float) dt;
            if (particle.rising) {
                particle.vx += (float) Math.sin((particle.age + particle.x) * 6.0f) * 6.0f * (float) dt;
            }
            particle.x += particle.vx * (float) dt;
            particle.y += particle.vy * (float) dt;
        }
    }

    // -- Le rituel ---------------------------------------------------------------------------------

    private void startForge(int index, FoundryView.Recipe recipe) {
        forgeIndex = Math.max(0, index);
        selected = forgeIndex;
        titleIndex = forgeIndex;
        previousTitle = -1;
        forgeResult = recipe.result().copy();
        exploded = false;
        java.util.Arrays.fill(arrived, false);
        particles.clear();
        bolts.clear();
        cracks.clear();
        bubbles.clear();
        boltTimer = 0.0d;
        emberTimer = 0.0d;
        changeMode(Mode.FORGE);
        if (music != null) {
            music.target(0.35f);
        }
        if (forgeSound != null) {
            minecraft.getSoundManager().stop(forgeSound);
        }
        forgeSound = SimpleSoundInstance.forUI(PalaFoundry.FORGE_SOUND.get(), 1.0f, 1.0f);
        minecraft.getSoundManager().play(forgeSound);
    }

    /** Un eclair de la surface de la lave au losange, en zigzag. */
    private void bolt() {
        int segments = 9;
        float[] xs = new float[segments + 1];
        float[] ys = new float[segments + 1];
        float startX = CENTER_X + (random.nextFloat() - 0.5f) * 220.0f;
        float startY = poolSurface(startX, (float) forgeTime());
        float endX = CENTER_X + (random.nextFloat() - 0.5f) * 10.0f;
        float endY = CENTER_Y + 10.0f;
        for (int index = 0; index <= segments; index++) {
            float f = index / (float) segments;
            float jitter = index == 0 || index == segments ? 0.0f : (random.nextFloat() - 0.5f) * 14.0f;
            xs[index] = startX + (endX - startX) * f + jitter;
            ys[index] = startY + (endY - startY) * f + (random.nextFloat() - 0.5f) * 4.0f;
        }
        bolts.add(new Bolt(xs, ys, 0.09f + random.nextFloat() * 0.06f));
        // Une gerbe la ou il touche la lave.
        burst(startX, startY, 4, 50.0f, 90.0f, SPARK_COLORS, 0.7f, 1.6f, 0.35f, -60.0f);
    }

    /** Une braise qui monte de la lave. */
    private void ember() {
        float x = INNER_X + random.nextFloat() * INNER_W;
        Particle particle = new Particle();
        particle.x = x;
        particle.y = poolSurface(x, (float) forgeTime()) + 2.0f;
        particle.vx = (random.nextFloat() - 0.5f) * 8.0f;
        particle.vy = -14.0f - random.nextFloat() * 22.0f;
        particle.gravity = -6.0f;
        particle.drag = 0.995f;
        particle.size = 0.7f + random.nextFloat() * 0.9f;
        particle.life = 1.2f + random.nextFloat() * 1.0f;
        particle.color = LAVA[random.nextInt(4)];
        particle.rising = true;
        particles.add(particle);
    }

    /** L'eclat : l'eclair, l'onde, les gerbes d'etincelles et d'eclats, les fissures. */
    private void explode() {
        exploded = true;
        flash = 1.0d;
        shakeImpulse = 1.0d;
        burst(CENTER_X, CENTER_Y, 70, 120.0f, 340.0f, SPARK_COLORS, 0.9f, 2.6f, 0.9f, 140.0f);
        burst(CENTER_X, CENTER_Y, 26, 70.0f, 220.0f, CHUNK_COLORS, 2.2f, 3.8f, 1.3f, 320.0f);
        cracks.clear();
        int branches = 7;
        for (int index = 0; index < branches; index++) {
            double angle = Math.PI * 2.0d * index / branches + random.nextDouble() * 0.5d;
            cracks.add(crack(angle, 0.95f, index * 0.015f));
            if (random.nextBoolean()) {
                cracks.add(crack(angle + (random.nextDouble() - 0.5d) * 0.9d, 0.55f, 0.06f + index * 0.01f));
            }
        }
    }

    private Crack crack(double angle, float length, float delay) {
        int segments = 4;
        float[] xs = new float[segments + 1];
        float[] ys = new float[segments + 1];
        double a = angle;
        float x = 0.0f;
        float y = 0.0f;
        for (int index = 1; index <= segments; index++) {
            a += (random.nextDouble() - 0.5d) * 0.8d;
            float step = length / segments;
            x += (float) Math.cos(a) * step;
            y += (float) Math.sin(a) * step;
            xs[index] = x;
            ys[index] = y;
        }
        return new Crack(xs, ys, delay);
    }

    private void burst(float x, float y, int count, float minSpeed, float maxSpeed, int[] colors, float minSize,
                       float maxSize, float life, float gravity) {
        for (int index = 0; index < count; index++) {
            double angle = random.nextDouble() * Math.PI * 2.0d;
            float speed = minSpeed + random.nextFloat() * (maxSpeed - minSpeed);
            Particle particle = new Particle();
            particle.x = x;
            particle.y = y;
            particle.vx = (float) Math.cos(angle) * speed;
            particle.vy = (float) Math.sin(angle) * speed;
            particle.gravity = gravity;
            particle.drag = 0.94f;
            particle.size = minSize + random.nextFloat() * (maxSize - minSize);
            particle.life = life * (0.6f + random.nextFloat() * 0.8f);
            particle.color = colors[random.nextInt(colors.length)];
            particles.add(particle);
        }
    }

    // -- Les courbes du rituel (FoundryForgeScene du jar) -----------------------------------------

    /** La montee de la lave, de 0 a 1 : elle monte au debut du rituel, redescend apres l'eclat. */
    private float poolLevel() {
        if (mode == Mode.FORGE) {
            double t = forgeTime();
            if (t < FORGE_ANTICIPATION) {
                return 0.0f;
            }
            if (t < FORGE_EXPLOSION) {
                return outCubic((float) ((t - FORGE_ANTICIPATION) / (FORGE_RISE - FORGE_ANTICIPATION)));
            }
            return 1.0f - inOutCubic((float) ((t - FORGE_EXPLOSION) / (FORGE_END - FORGE_EXPLOSION)));
        }
        return 0.0f;
    }

    /** La surface de la lave en x : sa hauteur, et des vagues. */
    private float poolSurface(float x, float time) {
        float level = poolLevel();
        float base = INNER_BOTTOM - (INNER_BOTTOM - POOL_TOP) * level;
        float wave = (float) (Math.sin(x * 0.11f + time * 2.6f) * 1.4f + Math.sin(x * 0.047f - time * 1.7f) * 2.2f
                + Math.sin(x * 0.23f + time * 4.1f) * 0.6f);
        return base + wave * level;
    }

    /** La chaleur du losange, de 0 a 1 : elle monte pendant la charge. */
    private float heat() {
        if (mode != Mode.FORGE) {
            return 0.0f;
        }
        double t = forgeTime();
        if (t < FORGE_LAUNCH) {
            return 0.0f;
        }
        if (t < FORGE_CHARGE_START) {
            return 0.18f * (float) ((t - FORGE_LAUNCH) / (FORGE_CHARGE_START - FORGE_LAUNCH));
        }
        if (t < FORGE_CHARGE_END) {
            return 0.18f + 0.82f * inOutCubic((float) ((t - FORGE_CHARGE_START)
                    / (FORGE_CHARGE_END - FORGE_CHARGE_START)));
        }
        return 1.0f;
    }

    /** L'implosion, de 0 a 1. */
    private float implosion() {
        if (mode != Mode.FORGE) {
            return 0.0f;
        }
        double t = forgeTime();
        if (t < FORGE_CHARGE_END) {
            return 0.0f;
        }
        if (t >= FORGE_EXPLOSION) {
            return 0.0f;
        }
        return inCubic((float) Math.min(1.0d, (t - FORGE_CHARGE_END) / (FORGE_IMPLOSION_END - FORGE_CHARGE_END)));
    }

    /** L'or de l'objet forge : il monte apres l'eclat et reste jusqu'au retour. */
    private float gold() {
        if (mode == Mode.FORGE) {
            double t = forgeTime();
            return t < FORGE_EXPLOSION ? 0.0f : outCubic((float) ((t - FORGE_EXPLOSION) / 0.6d));
        }
        if (mode == Mode.REVEAL) {
            return 1.0f;
        }
        if (mode == Mode.BACK) {
            return 1.0f - (float) Math.min(1.0d, elapsed() / BACK_DURATION);
        }
        return 0.0f;
    }

    /** La place de l'objet forge, de 0 a 1 (le titre « OBJET FORGE » aussi). */
    private float objectProgress() {
        if (mode == Mode.FORGE) {
            double t = forgeTime();
            return t < FORGE_EXPLOSION ? 0.0f : (float) Math.min(1.0d, (t - FORGE_EXPLOSION) / 0.9d);
        }
        if (mode == Mode.REVEAL) {
            return 1.0f;
        }
        if (mode == Mode.BACK) {
            return 1.0f - (float) Math.min(1.0d, elapsed() / BACK_DURATION);
        }
        return 0.0f;
    }

    /** L'opacite de l'interface : effacee pendant le rituel, revenue au retour. */
    private float uiAlpha() {
        return switch (mode) {
            case INTRO -> clamp((float) ((introTime() - INTRO_ITEMS) / (INTRO_END - INTRO_ITEMS)));
            case CHOICE -> 1.0f;
            case FORGE -> 1.0f - clamp((float) (forgeTime() / FORGE_ANTICIPATION));
            case REVEAL -> 0.0f;
            case BACK -> clamp((float) (elapsed() / BACK_DURATION));
        };
    }

    /** L'opacite des losanges voisins (seul celui du rituel reste pendant le rituel). */
    private float neighbourAlpha() {
        return switch (mode) {
            case INTRO -> clamp((float) ((introTime() - INTRO_ITEMS) / 0.5d));
            case CHOICE -> 1.0f;
            case FORGE -> 1.0f - clamp((float) (forgeTime() / FORGE_ANTICIPATION));
            case REVEAL -> 0.0f;
            case BACK -> clamp((float) ((elapsed() - BACK_DURATION * 0.3d) / (BACK_DURATION * 0.7d)));
        };
    }

    private float shake() {
        float amplitude = 0.0f;
        if (mode == Mode.FORGE) {
            double t = forgeTime();
            if (t >= FORGE_CHARGE_START && t < FORGE_EXPLOSION) {
                amplitude = 0.4f + 1.6f * clamp((float) ((t - FORGE_CHARGE_START)
                        / (FORGE_IMPLOSION_END - FORGE_CHARGE_START)));
            }
        }
        return amplitude + (float) shakeImpulse * 4.0f;
    }

    // -- Le dessin ---------------------------------------------------------------------------------

    @Override
    protected void drawBackground(UiGraphics g, double mouseX, double mouseY) {
        update();
        Paint p = g.paint();
        Matrix3x2fStack pose = g.raw().pose();
        // Sous la cinematique, la salle est noire ; le noir s'efface quand le trait s'ouvre.
        if (mode == Mode.INTRO) {
            float dark = 1.0f - clamp((float) ((introTime() - INTRO_SPLIT_END) / (INTRO_END - INTRO_SPLIT_END)));
            fullScreen(p, Paint.alpha(BACKDROP, dark));
        }
        float shake = shake();
        float time = (float) now();
        float shakeX = shake <= 0 ? 0.0f : (float) (Math.sin(time * 61.0d) * shake);
        float shakeY = shake <= 0 ? 0.0f : (float) (Math.cos(time * 47.0d) * shake * 0.7d);
        pose.pushMatrix();
        pose.translate(shakeX, shakeY);

        p.image(BACKGROUND, GUI_X, GUI_Y, GUI_W, GUI_H, 0.0f, 0.0f, 1569, 898, 1569, 898, 0xFFFFFFFF);
        float ui = uiAlpha();
        title(g, mode == Mode.INTRO ? ui : 1.0f);
        if (ui > 0.01f) {
            prerequisite(g, ui, mouseX, mouseY);
            ingredients(g, ui, mouseX, mouseY);
        }
        pool(g, time);
        ring(g, time);
        rays(g, time);
        carousel(g, mouseX, mouseY, time);
        orbs(g);
        effects(g);
        name(g, time);
        if (ui > 0.01f) {
            arrows(g, ui, mouseX, mouseY);
            forgeButton(g, ui, mouseX, mouseY);
        }
        banner(g, time);
        recoverButton(g, mouseX, mouseY);
        // L'eclair de l'eclat, sur le panneau.
        if (flash > 0.0d) {
            p.rect(GUI_X + 3.0f, GUI_Y + 3.0f, GUI_W - 6.0f, GUI_H - 6.0f,
                    Paint.alpha(0xFFFFF3D2, (float) (flash * flash * 0.85d)));
        }
        pose.popMatrix();
    }

    @Override
    protected void drawForeground(UiGraphics g, double mouseX, double mouseY) {
        if (mode == Mode.INTRO) {
            intro(g);
        }
    }

    /** Un rectangle sur toute la fenetre, dans le repere de la maquette. */
    private void fullScreen(Paint p, int color) {
        float left = -originX / scale;
        float top = -originY / scale;
        p.rect(left - 1.0f, top - 1.0f, width / scale + 2.0f, height / scale + 2.0f, color);
    }

    /** La video d'ouverture, sur toute la fenetre, l'image courante de la planche. */
    private void intro(UiGraphics g) {
        double time = introTime();
        int frame = Math.max(0, Math.min(INTRO_FRAMES - 1, (int) Math.floor(time * INTRO_FPS)));
        float screenW = width / scale;
        float screenH = height / scale;
        float left = -originX / scale;
        float top = -originY / scale;
        // Couvre la fenetre en gardant le 16:9 de la video : on coupe ce qui depasse.
        float videoW = Math.max(screenW, screenH * 16.0f / 9.0f);
        float videoH = videoW * 9.0f / 16.0f;
        float x = left + (screenW - videoW) / 2.0f;
        float y = top + (screenH - videoH) / 2.0f;
        int u = (frame % INTRO_COLUMNS) * INTRO_FRAME_W;
        int v = (frame / INTRO_COLUMNS) * INTRO_FRAME_H;
        g.paint().image(INTRO, x, y, videoW, videoH, u, v, INTRO_FRAME_W, INTRO_FRAME_H, INTRO_TEXTURE_W,
                INTRO_TEXTURE_H, 0xFFFFFFFF);
        if (time < INTRO_SPLIT_START) {
            g.centered(Ui.PIXEL, "Clic pour passer", CENTER_X, H - 14.0f, 4.6f, 0x99FFFFFF);
        }
    }

    /** « FONDERIE ANCESTRALE », en haut a gauche ; la seconde ligne aussi large que la premiere. */
    private void title(UiGraphics g, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        float size = 15.0f;
        int white = Paint.alpha(0xFFFFFFFF, alpha);
        int shade = Paint.alpha(0xFF15141A, alpha);
        float width = g.width(Ui.TITLE, "FONDERIE", size);
        g.textShaded(Ui.TITLE, "FONDERIE", TITLE_X, TITLE_Y + 2.0f, size, white, shade, 1.2f);
        spaced(g, "ANCESTRALE", TITLE_X, TITLE_Y + 22.0f, size * 0.62f, width, Paint.alpha(0xFFFFD27A, alpha), shade);
    }

    /** Un texte etire a {@code width} unites, lettre par lettre (le {@code letterSpacing} du jar). */
    private void spaced(UiGraphics g, String text, float x, float y, float size, float width, int color, int shade) {
        float natural = g.width(Ui.WIDE, text, size);
        float gap = text.length() > 1 ? Math.max(0.0f, (width - natural) / (text.length() - 1)) : 0.0f;
        float cursor = x;
        for (int index = 0; index < text.length(); index++) {
            String letter = String.valueOf(text.charAt(index));
            g.text(Ui.WIDE, letter, cursor, y + 1.0f, size, shade);
            g.text(Ui.WIDE, letter, cursor, y, size, color);
            cursor += g.width(Ui.WIDE, letter, size) + gap;
        }
    }

    /** La maitrise qui ouvre la recette (le cadre PREREQUIS du jar). */
    private void prerequisite(UiGraphics g, float alpha, double mouseX, double mouseY) {
        FoundryView.Recipe recipe = current();
        if (recipe == null) {
            return;
        }
        Paint p = g.paint();
        float x = PREREQ_X;
        float y = PREREQ_Y;
        p.rect(x, y, PREREQ_W, 0.5f, Paint.alpha(BOX_LINE, alpha));
        p.rect(x, y + 0.34f, PREREQ_W, 9.67f, Paint.alpha(BOX_FILL, alpha));
        p.rect(x, y + 10.0f, PREREQ_W, 0.5f, Paint.alpha(BOX_EDGE, alpha));
        p.rect(x, y + 10.34f, PREREQ_W, 1.0f, Paint.alpha(BOX_SHADE, alpha));
        g.text(Ui.PIXEL, "PREREQUIS", x + 3.7f, y + 1.4f, 6.0f, Paint.alpha(0xFFFFFFFF, alpha));
        float right = x + PREREQ_W - 3.7f;
        if (recipe.mastery().isEmpty()) {
            g.right(Ui.PIXEL, "AUCUN", right, y + 1.4f, 6.0f, Paint.alpha(Ui.MUTED, alpha));
            return;
        }
        String name = g.fit(Ui.PIXEL, recipe.mastery().toUpperCase(Locale.ROOT), 6.0f, 92.0f);
        float nameW = g.width(Ui.PIXEL, name, 6.0f);
        if (recipe.locked()) {
            g.right(Ui.PIXEL, name, right, y + 1.4f, 6.0f, Paint.alpha(0xFFFFFFFF, alpha));
            p.image(LOCK, right - nameW - 7.5f, y + 1.8f, 5.5f, 5.5f, 0.0f, 0.0f, 32, 32, 32, 32,
                    Paint.alpha(RED, alpha));
        } else {
            g.right(Ui.PIXEL, name, right, y + 1.4f, 6.0f, Paint.alpha(GREEN, alpha));
            p.check(right - nameW - 4.5f, y + 4.6f, 5.0f, Paint.alpha(GREEN, alpha));
        }
        // La voie et le niveau, en dessous, quand la maitrise manque.
        if (recipe.locked() && !recipe.branch().isEmpty()) {
            String detail = recipe.branch() + (recipe.requirement().isEmpty() ? "" : " - " + recipe.requirement());
            g.right(Ui.BODY, g.fit(Ui.BODY, detail, 4.2f, PREREQ_W - 6.0f), right, y + 13.5f, 4.2f,
                    Paint.alpha(Paint.mix(recipe.branchColor(), 0xFFFFFFFF, 0.35f), alpha));
        }
        if (mouseX >= x && mouseX <= x + PREREQ_W && mouseY >= y && mouseY <= y + 11.0f && alpha > 0.5f) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(recipe.mastery()));
            if (!recipe.branch().isEmpty()) {
                lines.add(Component.literal(recipe.branch() + (recipe.requirement().isEmpty() ? ""
                        : ", " + recipe.requirement())));
            }
            lines.add(Component.literal(recipe.locked() ? "A debloquer a l'Atelier des maitrises, au spawn"
                    : "Debloquee"));
            g.tooltip(lines);
        }
    }

    /** Les six cases d'ingredients, sous le cadre PREREQUIS. */
    private void ingredients(UiGraphics g, float alpha, double mouseX, double mouseY) {
        FoundryView.Recipe recipe = current();
        if (recipe == null) {
            return;
        }
        Paint p = g.paint();
        Matrix3x2fStack pose = g.raw().pose();
        double sinceChange = now() - ingredientsChangedAt;
        double forgeT = mode == Mode.FORGE ? forgeTime() : -1.0d;
        for (int index = 0; index < 6; index++) {
            float cx = ORE_X + ORE_STEP * index + 12.0f;
            float cy = ORE_Y + 8.0f;
            boolean filled = index < recipe.ingredients().size();
            float pop = outBack(clamp((float) ((sinceChange - index * 0.04d) / 0.25d)));
            float local = alpha * clamp(pop * 1.4f);
            if (local <= 0.01f) {
                continue;
            }
            float size = 17.0f * (0.7f + 0.3f * pop);
            if (!filled) {
                diamond(p, pose, cx, cy, size, Paint.alpha(0xFF1A1A20, local * 0.8f));
                diamondRing(p, pose, cx, cy, size, 0.6f, Paint.alpha(0xFF2B2D35, local));
                continue;
            }
            FoundryView.Ingredient ingredient = recipe.ingredients().get(index);
            int owned = owned(ingredient.stack());
            boolean enough = owned >= ingredient.count();
            // Pendant le rituel, les ingredients quittent leur case (orbs les dessine).
            boolean launched = forgeT >= 0.0d;
            diamond(p, pose, cx, cy, size, Paint.alpha(SLOT_FILL_TOP, local));
            diamondRing(p, pose, cx, cy, size, 0.8f, Paint.alpha(ingredient.outlineColor(), local));
            if (!launched && local > 0.5f) {
                g.item(ingredient.stack(), cx - 5.33f, cy - 5.33f, 10.67f, false);
            }
            String count = "x" + ingredient.count();
            g.right(Ui.PIXEL, count, cx + 12.5f, cy + 4.0f, 4.4f, Paint.alpha(enough || mode != Mode.CHOICE
                    ? 0xFFFFFFFF : RED, local));
            String label = ingredient.name().isEmpty() ? ingredient.stack().getHoverName().getString()
                    : ingredient.name();
            // Sur trois lignes au plus : « LINGOT DE / TITANE » se lit mieux que « LINGOT D... ».
            float labelWidth = ORE_STEP - 1.0f;
            List<String> lines = g.wrap(Ui.PIXEL, label.toUpperCase(Locale.FRENCH), 3.6f, labelWidth);
            if (lines.size() > 3) {
                lines = List.of(lines.get(0), lines.get(1), String.join(" ", lines.subList(2, lines.size())));
            }
            for (int line = 0; line < lines.size(); line++) {
                g.centered(Ui.PIXEL, g.fit(Ui.PIXEL, lines.get(line), 3.6f, labelWidth), cx,
                        cy + 11.5f + line * 4.8f, 3.6f, Paint.alpha(ingredient.textColor(), local));
            }
            if (Math.abs(mouseX - cx) + Math.abs(mouseY - cy) <= size / 2.0f && alpha > 0.5f) {
                g.tooltip(ingredient.stack());
            }
        }
    }

    /** Ce que le joueur porte de cet objet (la barre et le sac). */
    private int owned(ItemStack stack) {
        if (minecraft == null || minecraft.player == null || stack.isEmpty()) {
            return 0;
        }
        Inventory inventory = minecraft.player.getInventory();
        int count = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack held = inventory.getItem(slot);
            if (held.is(stack.getItem())) {
                count += held.getCount();
            }
        }
        return count;
    }

    private boolean affordable(FoundryView.Recipe recipe) {
        if (minecraft != null && minecraft.player != null && minecraft.player.getAbilities().instabuild) {
            return true;
        }
        for (FoundryView.Ingredient ingredient : recipe.ingredients()) {
            if (owned(ingredient.stack()) < ingredient.count()) {
                return false;
            }
        }
        return true;
    }

    /** La lave du rituel : un degrade, une surface en vagues de pixels, des bulles. */
    private void pool(UiGraphics g, float time) {
        float level = poolLevel();
        if (level <= 0.005f) {
            return;
        }
        Paint p = g.paint();
        float base = INNER_BOTTOM - (INNER_BOTTOM - POOL_TOP) * level;
        float floor = base + 4.0f * level;
        float clipTop = Math.max(INNER_Y, floor);
        // La lueur au-dessus de la surface.
        p.gradient(INNER_X, base - 28.0f, INNER_W, 28.0f, 0x00FF6A1A, Paint.alpha(0xFFFF6A1A, 0.22f * level));
        if (INNER_BOTTOM > clipTop) {
            p.gradient(INNER_X, clipTop, INNER_W, INNER_BOTTOM - clipTop, LAVA[3], 0xFF7A1A06);
        }
        float column = 2.0f;
        for (float x = INNER_X; x < INNER_X + INNER_W; x += column) {
            float surface = (float) Math.floor(poolSurface(x, time) * 1.5f) / 1.5f;
            float w = Math.min(column, INNER_X + INNER_W - x);
            if (floor > surface) {
                p.rect(x, surface, w, floor - surface, LAVA[3]);
            }
            p.rect(x, surface, w, 1.0f, LAVA[1]);
            float noise = (float) Math.sin(x * 1.7f + time * 3.0f);
            if (noise > 0.75f) {
                p.rect(x, surface, w, 0.6f, LAVA[0]);
            }
        }
        for (Bubble bubble : bubbles) {
            float f = bubble.age / bubble.life;
            float surface = poolSurface(bubble.x, time);
            float y = surface + bubble.depth * (1.0f - f);
            float radius = bubble.radius * (0.6f + f * 0.8f);
            int color = Paint.alpha(LAVA[0], 0.75f * (1.0f - f * f));
            float s = radius * 2.0f;
            p.rect(bubble.x - radius, y - radius, s, 0.6f, color);
            p.rect(bubble.x - radius, y + radius - 0.6f, s, 0.6f, color);
            p.rect(bubble.x - radius, y - radius, 0.6f, s, color);
            p.rect(bubble.x + radius - 0.6f, y - radius, 0.6f, s, color);
        }
    }

    /** L'anneau du rituel autour du losange : des runes en traits, qui tournent de plus en plus vite. */
    private void ring(UiGraphics g, float time) {
        if (mode != Mode.FORGE) {
            return;
        }
        double t = forgeTime();
        float appear = clamp((float) ((t - FORGE_LAUNCH) / 0.5d));
        float vanish = t >= FORGE_EXPLOSION ? 0.0f : 1.0f;
        float alpha = appear * vanish;
        if (alpha <= 0.01f) {
            return;
        }
        float implosion = implosion();
        float heat = heat();
        float radius = (46.0f + 4.0f * (float) Math.sin(time * 3.0f)) * (1.0f - 0.55f * implosion);
        float speed = 0.4f + 3.6f * heat;
        float angle = time * speed;
        int color = Paint.alpha(heatColor(Math.max(0.35f, heat)), alpha * 0.9f);
        Paint p = g.paint();
        Matrix3x2fStack pose = g.raw().pose();
        int runes = 18;
        for (int index = 0; index < runes; index++) {
            double a = angle + Math.PI * 2.0d * index / runes;
            float x = CENTER_X + (float) Math.cos(a) * radius;
            float y = CENTER_Y + (float) Math.sin(a) * radius;
            pose.pushMatrix();
            pose.translate(x, y);
            pose.rotate((float) (a + Math.PI / 2.0d));
            float length = index % 3 == 0 ? 5.0f : 3.0f;
            p.rect(-length / 2.0f, -0.6f, length, 1.2f, color);
            if (index % 3 == 0) {
                p.rect(-0.6f, -2.0f, 1.2f, 4.0f, color);
            }
            pose.popMatrix();
        }
        // Six losanges ou se posent les ingredients.
        for (int index = 0; index < 6; index++) {
            double a = -angle * 0.6f + Math.PI * 2.0d * index / 6;
            float x = CENTER_X + (float) Math.cos(a) * (radius + 9.0f);
            float y = CENTER_Y + (float) Math.sin(a) * (radius + 9.0f);
            diamond(p, pose, x, y, 4.0f, color);
        }
    }

    /** Les rayons d'or derriere l'objet forge. */
    private void rays(UiGraphics g, float time) {
        float gold = gold();
        if (gold <= 0.01f) {
            return;
        }
        Paint p = g.paint();
        Matrix3x2fStack pose = g.raw().pose();
        int rays = 14;
        float length = 120.0f * (0.6f + 0.4f * objectProgress());
        for (int index = 0; index < rays; index++) {
            double a = time * 0.35d + Math.PI * 2.0d * index / rays;
            pose.pushMatrix();
            pose.translate(CENTER_X, CENTER_Y);
            pose.rotate((float) a);
            float width = index % 2 == 0 ? 7.0f : 4.0f;
            p.gradientH(0.0f, -width / 2.0f, length, width, Paint.alpha(GOLD, 0.22f * gold), 0x00FFC14A);
            pose.popMatrix();
        }
        p.glow(CENTER_X, CENTER_Y, 70.0f, Paint.alpha(GOLD, 0.35f * gold));
    }

    /** Les losanges des recettes, du plus loin au plus pres. */
    private void carousel(UiGraphics g, double mouseX, double mouseY, float time) {
        List<FoundryView.Recipe> recipes = view.recipes();
        if (recipes.isEmpty()) {
            return;
        }
        Paint p = g.paint();
        Matrix3x2fStack pose = g.raw().pose();
        int hovered = mode == Mode.CHOICE ? hit(mouseX, mouseY) : -1;
        List<Integer> order = new ArrayList<>();
        for (int index = 0; index < recipes.size(); index++) {
            if (Math.abs(index - position) <= 3.2d) {
                order.add(index);
            }
        }
        order.sort((a, b) -> Double.compare(Math.abs(b - position), Math.abs(a - position)));
        float neighbours = neighbourAlpha();
        for (int index : order) {
            FoundryView.Recipe recipe = recipes.get(index);
            float[] slot = slot(index - (float) position);
            boolean ritual = index == forgeIndex && mode != Mode.CHOICE && mode != Mode.INTRO;
            float alpha = slot[3] * (ritual ? 1.0f : neighbours);
            if (mode == Mode.INTRO) {
                float appear = outBack(clamp((float) ((introTime() - INTRO_ITEMS
                        - Math.abs(index - position) * 0.06d) / 0.45d)));
                alpha *= clamp(appear * 1.5f);
                slot[2] *= 0.6f + 0.4f * appear;
            }
            if (alpha <= 0.01f) {
                continue;
            }
            if (index < slotHover.length) {
                float goal = index == hovered ? 1.0f : 0.0f;
                slotHover[index] += (goal - slotHover[index]) * 0.25f;
            }
            float hover = index < slotHover.length ? slotHover[index] : 0.0f;
            float selection = 1.0f - Math.min(1.0f, (float) Math.abs(index - position));
            drawSlot(g, p, pose, recipe, slot[0], slot[1], slot[2], alpha, selection, hover, ritual, time);
        }
        // L'infobulle de la recette choisie.
        FoundryView.Recipe recipe = current();
        if (recipe != null && mode == Mode.CHOICE && hovered == selected && !dragging) {
            g.tooltip(recipe.result());
        } else if (mode == Mode.REVEAL && !forgeResult.isEmpty()
                && Math.abs(mouseX - CENTER_X) + Math.abs(mouseY - CENTER_Y) <= 31.0f) {
            g.tooltip(forgeResult);
        }
    }

    private void drawSlot(UiGraphics g, Paint p, Matrix3x2fStack pose, FoundryView.Recipe recipe, float cx, float cy,
                          float size, float alpha, float selection, float hover, boolean ritual, float time) {
        int outline = recipe.locked() ? Paint.mix(recipe.outlineColor(), 0xFF6A6A72, 0.55f) : recipe.outlineColor();
        float heat = ritual ? heat() : 0.0f;
        float implosion = ritual ? implosion() : 0.0f;
        float gold = ritual ? gold() : 0.0f;
        float s = size * (1.0f - 0.45f * implosion) * (1.0f + 0.04f * hover);
        // Le halo : la couleur de la voie, puis la chaleur, puis l'or.
        int glowColor = Paint.mix(outline, heatColor(heat), Math.min(1.0f, heat * 1.6f));
        glowColor = Paint.mix(glowColor, GOLD, gold);
        float glow = 0.18f * selection + 0.12f * hover + 0.55f * heat + 0.4f * gold;
        if (glow > 0.01f) {
            p.glow(cx, cy, s * (0.8f + 0.5f * heat), Paint.alpha(glowColor, alpha * Math.min(1.0f, glow)));
        }
        // Le corps : un losange sombre, teinte de la voie quand il est choisi.
        int top = Paint.mix(SLOT_FILL_TOP, outline, 0.12f * selection);
        diamondGradient(p, pose, cx, cy, s, Paint.alpha(top, alpha), Paint.alpha(SLOT_FILL_BOTTOM, alpha));
        diamondRing(p, pose, cx, cy, s * 0.82f, 0.5f, Paint.alpha(0xFF2B2D35, alpha));
        int edge = Paint.mix(outline, 0xFFFFFFFF, 0.2f * selection + 0.3f * hover);
        diamondRing(p, pose, cx, cy, s, selection > 0.5f ? 1.4f : 1.0f, Paint.alpha(edge, alpha));
        // L'objet ; dans le rituel, il fond sous la chaleur, et l'objet forge parait dans l'or.
        float itemSize = s * 0.42f;
        boolean showItem = alpha > 0.55f && heat < 0.85f && gold <= 0.0f;
        if (showItem) {
            g.item(recipe.result(), cx - itemSize / 2.0f, cy - itemSize / 2.0f, itemSize,
                    selection > 0.5f && recipe.result().getCount() > 1);
        }
        if (heat > 0.0f) {
            diamond(p, pose, cx, cy, s * 0.96f, Paint.alpha(heatColor(heat), alpha * Math.min(1.0f, heat * 1.15f)));
            float core = Math.max(0.0f, heat - 0.6f) / 0.4f;
            if (core > 0.0f) {
                diamond(p, pose, cx, cy, s * 0.55f * (1.0f + 0.08f * (float) Math.sin(time * 18.0f)),
                        Paint.alpha(0xFFFFF3D2, alpha * core));
            }
        }
        if (gold > 0.0f) {
            diamond(p, pose, cx, cy, s * 0.96f, Paint.alpha(Paint.mix(0xFF5A3A06, 0xFF2B1D06, gold), alpha * gold));
            diamondRing(p, pose, cx, cy, s, 1.6f, Paint.alpha(GOLD, alpha * gold));
            cracks(p, pose, cx, cy, s, gold);
            float progress = outBack(objectProgress());
            float big = itemSize * (0.6f + 0.75f * progress);
            if (progress > 0.05f && !forgeResult.isEmpty()) {
                g.item(forgeResult, cx - big / 2.0f, cy - big / 2.0f, big, false);
            }
        }
        if (recipe.locked() && !ritual && alpha > 0.3f) {
            diamond(p, pose, cx, cy, s * 0.96f, Paint.alpha(0xFF0B0C0E, alpha * 0.55f));
            float lock = Math.max(5.0f, s * 0.16f);
            p.image(LOCK, cx - lock / 2.0f, cy - lock / 2.0f, lock, lock, 0.0f, 0.0f, 32, 32, 32, 32,
                    Paint.alpha(0xFFE9E8EE, alpha * 0.9f));
        }
    }

    /** Les fissures du losange apres l'eclat : de l'or vif au centre, qui s'eteint au retour. */
    private void cracks(Paint p, Matrix3x2fStack pose, float cx, float cy, float size, float alpha) {
        if (cracks.isEmpty()) {
            return;
        }
        double since = mode == Mode.FORGE ? forgeTime() - FORGE_EXPLOSION : 10.0d;
        float radius = size * 0.48f;
        for (Crack crack : cracks) {
            float grow = clamp((float) ((since - crack.delay()) / 0.18d));
            if (grow <= 0.0f) {
                continue;
            }
            int segments = crack.xs().length - 1;
            float limit = grow * segments;
            for (int index = 0; index < segments; index++) {
                float part = Math.min(1.0f, limit - index);
                if (part <= 0.0f) {
                    break;
                }
                float x1 = cx + crack.xs()[index] * radius;
                float y1 = cy + crack.ys()[index] * radius;
                float x2 = cx + (crack.xs()[index] + (crack.xs()[index + 1] - crack.xs()[index]) * part) * radius;
                float y2 = cy + (crack.ys()[index] + (crack.ys()[index + 1] - crack.ys()[index]) * part) * radius;
                line(p, pose, x1, y1, x2, y2, 1.6f, Paint.alpha(0xFF1A0E04, alpha));
                line(p, pose, x1, y1, x2, y2, 0.7f, Paint.alpha(0xFFFFE08A, alpha));
            }
        }
    }

    /** Les ingredients du rituel : ils s'allument, montent, puis volent dans le losange. */
    private void orbs(UiGraphics g) {
        if (mode != Mode.FORGE || forgeIndex < 0 || forgeIndex >= view.recipes().size()) {
            return;
        }
        FoundryView.Recipe recipe = view.recipes().get(forgeIndex);
        double t = forgeTime();
        Paint p = g.paint();
        Matrix3x2fStack pose = g.raw().pose();
        for (int index = 0; index < recipe.ingredients().size(); index++) {
            FoundryView.Ingredient ingredient = recipe.ingredients().get(index);
            float startX = ORE_X + ORE_STEP * index + 12.0f;
            float startY = ORE_Y + 8.0f;
            double launch = FORGE_LAUNCH + FORGE_STAGGER * index;
            double arrive = launch + FORGE_FLIGHT;
            if (t >= arrive + 0.25d) {
                continue;
            }
            float ignite = clamp((float) ((t - ORE_IGNITION[index]) / 0.2d));
            float rise = clamp((float) ((t - FORGE_ANTICIPATION) / (FORGE_RISE - FORGE_ANTICIPATION)));
            float x = startX;
            float y = startY - 7.0f * outCubic(rise);
            float scale = 1.0f;
            if (t >= launch) {
                float f = clamp((float) ((t - launch) / FORGE_FLIGHT));
                float e = inOutCubic(f);
                // Une courbe : vers le haut d'abord, puis dans le losange.
                float controlX = (startX + CENTER_X) / 2.0f;
                float controlY = Math.min(startY, CENTER_Y) - 70.0f;
                float ox = startX;
                float oy = startY - 7.0f;
                x = (1 - e) * (1 - e) * ox + 2 * (1 - e) * e * controlX + e * e * CENTER_X;
                y = (1 - e) * (1 - e) * oy + 2 * (1 - e) * e * controlY + e * e * CENTER_Y;
                scale = 1.0f - 0.7f * e;
                if (f < 1.0f && random.nextInt(2) == 0) {
                    trail(x, y, ingredient.outlineColor());
                }
                if (f >= 1.0f) {
                    // Arrive : un eclat dans le losange, une fois.
                    float after = (float) (t - arrive);
                    if (!arrived[index]) {
                        arrived[index] = true;
                        burst(CENTER_X, CENTER_Y, 10, 40.0f, 120.0f, SPARK_COLORS, 0.7f, 1.6f, 0.4f, 60.0f);
                    }
                    p.glow(CENTER_X, CENTER_Y, 26.0f, Paint.alpha(0xFFFFF3D2, 0.5f * (1.0f - after / 0.25f)));
                    continue;
                }
            }
            int glow = Paint.mix(ingredient.outlineColor(), 0xFFFF8A2A, ignite);
            p.glow(x, y, 13.0f * scale + 6.0f * ignite, Paint.alpha(glow, 0.25f + 0.45f * ignite));
            float size = 15.0f * scale;
            diamond(p, pose, x, y, size, Paint.alpha(Paint.mix(SLOT_FILL_TOP, 0xFF5A1206, ignite), 0.95f));
            diamondRing(p, pose, x, y, size, 0.8f, Paint.mix(ingredient.outlineColor(), 0xFFFFC14A, ignite));
            float item = 9.0f * scale;
            g.item(ingredient.stack(), x - item / 2.0f, y - item / 2.0f, item, false);
        }
    }

    private void trail(float x, float y, int color) {
        Particle particle = new Particle();
        particle.x = x + (random.nextFloat() - 0.5f) * 3.0f;
        particle.y = y + (random.nextFloat() - 0.5f) * 3.0f;
        particle.vx = (random.nextFloat() - 0.5f) * 10.0f;
        particle.vy = (random.nextFloat() - 0.5f) * 10.0f;
        particle.drag = 0.92f;
        particle.size = 0.8f + random.nextFloat();
        particle.life = 0.35f + random.nextFloat() * 0.25f;
        particle.color = random.nextBoolean() ? Paint.mix(color, 0xFFFFC14A, 0.5f) : SPARK_COLORS[random.nextInt(2)];
        particles.add(particle);
    }

    /** Les eclairs, l'onde de l'eclat, les etincelles et les eclats. */
    private void effects(UiGraphics g) {
        Paint p = g.paint();
        Matrix3x2fStack pose = g.raw().pose();
        for (Bolt bolt : bolts) {
            float f = bolt.age / bolt.life;
            int glow = Paint.alpha(0xFFFF8A2A, 0.45f * (1.0f - f));
            int core = Paint.alpha(0xFFFFF3D2, 1.0f - f);
            for (int index = 0; index < bolt.xs.length - 1; index++) {
                line(p, pose, bolt.xs[index], bolt.ys[index], bolt.xs[index + 1], bolt.ys[index + 1], 2.6f, glow);
            }
            for (int index = 0; index < bolt.xs.length - 1; index++) {
                line(p, pose, bolt.xs[index], bolt.ys[index], bolt.xs[index + 1], bolt.ys[index + 1], 0.8f, core);
            }
        }
        if (mode == Mode.FORGE && exploded) {
            double since = forgeTime() - FORGE_EXPLOSION;
            if (since < 0.75d) {
                float f = (float) (since / 0.75d);
                float radius = 8.0f + 230.0f * outCubic(f);
                float thickness = 3.0f * (1.0f - f) + 0.5f;
                circle(p, pose, CENTER_X, CENTER_Y, radius, thickness,
                        Paint.alpha(Paint.mix(0xFFFFF3D2, 0xFFFF6A1A, f), 1.0f - f));
            }
        }
        float dark = implosion();
        if (dark > 0.0f) {
            p.rect(INNER_X, INNER_Y, INNER_W, INNER_H, Paint.alpha(0xFF000000, 0.4f * dark));
            p.glow(CENTER_X, CENTER_Y, 40.0f * (1.0f - 0.4f * dark), Paint.alpha(0xFFFFF3D2, 0.6f * dark));
        }
        for (Particle particle : particles) {
            float f = particle.age / particle.life;
            float fade = particle.rising ? (f < 0.2f ? f / 0.2f : 1.0f - (f - 0.2f) / 0.8f) : 1.0f - f * f;
            float size = particle.size * (particle.rising ? 1.0f : 1.0f - 0.4f * f);
            p.rect(particle.x - size / 2.0f, particle.y - size / 2.0f, size, size, Paint.alpha(particle.color, fade));
        }
    }

    /** Le nom de la recette au-dessus du carrousel ; l'ancien glisse dehors, le nouveau arrive. */
    private void name(UiGraphics g, float time) {
        List<FoundryView.Recipe> recipes = view.recipes();
        if (recipes.isEmpty()) {
            return;
        }
        float alpha = switch (mode) {
            case INTRO -> clamp((float) ((introTime() - INTRO_ITEMS - 0.25d) / 0.4d));
            case FORGE -> forgeTime() < FORGE_EXPLOSION ? 1.0f - clamp((float) (forgeTime() / FORGE_ANTICIPATION))
                    : clamp((float) ((forgeTime() - FORGE_EXPLOSION - 0.4d) / 0.5d));
            default -> 1.0f;
        };
        if (alpha <= 0.01f) {
            return;
        }
        float bob = (float) Math.sin(time * 2.2f) * 0.7f;
        // En bas pendant la revelation : le titre OBJET FORGE prend le haut.
        float y = mode == Mode.REVEAL || (mode == Mode.FORGE && forgeTime() >= FORGE_EXPLOSION)
                ? CENTER_Y + 41.0f : NAME_Y;
        if (mode == Mode.BACK) {
            float back = clamp((float) (elapsed() / BACK_DURATION));
            y = CENTER_Y + 41.0f + (NAME_Y - CENTER_Y - 41.0f) * inOutCubic(back);
        }
        // L'un apres l'autre, jamais les deux a la fois : deux noms superposes ne se lisent plus.
        float change = clamp((float) ((now() - titleChangedAt) / 0.4d));
        boolean switching = change < 1.0f && previousTitle >= 0 && previousTitle < recipes.size()
                && previousTitle != titleIndex;
        if (switching && change < 0.5f) {
            float out = change / 0.5f;
            drawName(g, recipes.get(previousTitle), -titleDirection * 20.0f * out * out, y + bob,
                    alpha * (1.0f - out));
        }
        if (titleIndex >= 0 && titleIndex < recipes.size()) {
            float in = switching ? clamp((change - 0.5f) / 0.5f) : 1.0f;
            drawName(g, recipes.get(titleIndex), titleDirection * 20.0f * (1.0f - outCubic(in)), y + bob,
                    alpha * in);
        }
    }

    private void drawName(UiGraphics g, FoundryView.Recipe recipe, float offset, float y, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        String label = (recipe.name().isEmpty() ? recipe.result().getHoverName().getString() : recipe.name())
                .toUpperCase(Locale.FRENCH);
        float size = 10.0f;
        List<String> lines = g.wrap(Ui.PIXEL, label, size, 150.0f);
        if (lines.size() > 2) {
            lines = List.of(lines.get(0), g.fit(Ui.PIXEL, String.join(" ", lines.subList(1, lines.size())), size,
                    150.0f));
        }
        int outline = Paint.alpha(Paint.mix(recipe.outlineColor(), 0xFF000000, 0.35f), alpha);
        int text = Paint.alpha(recipe.textColor(), alpha);
        float lineHeight = 12.5f;
        float top = y - (lines.size() - 1) * lineHeight / 2.0f;
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            float x = CENTER_X + offset - g.width(Ui.PIXEL, line, size) / 2.0f;
            float ly = top + index * lineHeight - size / 2.0f;
            float o = 0.9f;
            g.text(Ui.PIXEL, line, x - o, ly, size, outline);
            g.text(Ui.PIXEL, line, x + o, ly, size, outline);
            g.text(Ui.PIXEL, line, x, ly - o, size, outline);
            g.text(Ui.PIXEL, line, x, ly + o * 1.8f, size, outline);
            g.text(Ui.PIXEL, line, x, ly, size, text);
        }
    }

    /** Les deux fleches de part et d'autre du bouton. */
    private void arrows(UiGraphics g, float alpha, double mouseX, double mouseY) {
        boolean left = selected > 0;
        boolean right = selected < view.recipes().size() - 1;
        arrow(g, ARROW_LEFT_X, ARROW_Y, true, left, alpha, inside(mouseX, mouseY, ARROW_LEFT_X, ARROW_Y, ARROW_SIZE,
                ARROW_SIZE));
        arrow(g, ARROW_RIGHT_X, ARROW_Y, false, right, alpha, inside(mouseX, mouseY, ARROW_RIGHT_X, ARROW_Y,
                ARROW_SIZE, ARROW_SIZE));
    }

    private void arrow(UiGraphics g, float x, float y, boolean left, boolean enabled, float alpha, boolean hovered) {
        Paint p = g.paint();
        float a = alpha * (enabled ? 1.0f : 0.35f);
        int fill = enabled && hovered ? 0xFF5A5966 : BOX_FILL;
        p.rect(x, y, ARROW_SIZE, ARROW_SIZE, Paint.alpha(fill, a));
        p.rect(x, y, ARROW_SIZE, 1.0f, Paint.alpha(0xFF6A6976, a));
        p.rect(x, y + ARROW_SIZE - 1.4f, ARROW_SIZE, 1.4f, Paint.alpha(BOX_SHADE, a));
        // Le chevron, en pixels entiers de l'ecran : la pointe du cote ou l'on va (« < » a gauche).
        float unit = p.unit();
        float px = Math.max(1, Math.round(1.2f * unit)) / unit;
        float cx = Math.round((x + ARROW_SIZE / 2.0f) * unit) / unit;
        float cy = Math.round((y + ARROW_SIZE / 2.0f - 0.4f) * unit) / unit;
        int color = Paint.alpha(0xFFFFFFFF, a);
        for (int row = -2; row <= 2; row++) {
            int column = left ? Math.abs(row) : 2 - Math.abs(row);
            p.rect(cx + (column - 2) * px, cy + row * px - px / 2.0f, 2.0f * px, px, color);
        }
    }

    /** Le bouton FORGER : grise et cadenasse si la maitrise manque, grise s'il manque des ressources. */
    private void forgeButton(UiGraphics g, float alpha, double mouseX, double mouseY) {
        FoundryView.Recipe recipe = current();
        if (recipe == null) {
            return;
        }
        Paint p = g.paint();
        boolean affordable = affordable(recipe);
        boolean enabled = mode == Mode.CHOICE && !recipe.locked() && affordable && !pending;
        boolean hovered = inside(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H);
        float press = (float) ctaPress + (pending ? 1.0f : 0.0f);
        float dy = Math.min(1.0f, press) * 1.0f;
        int tint = enabled ? (hovered ? 0xFFFFFFFF : 0xFFE8E8E8) : 0xFF7A7A80;
        float cx = BUTTON_X + BUTTON_W / 2.0f;
        float cy = BUTTON_Y + BUTTON_H / 2.0f + dy;
        p.image(FORGE_BUTTON, cx - 66.0f, cy - 65.0f / 6.0f, 132.0f, 65.0f / 3.0f, 0.0f, 0.0f, 396, 65, 396, 65,
                Paint.alpha(tint, alpha));
        if (enabled && hovered) {
            p.rect(BUTTON_X, BUTTON_Y + dy, BUTTON_W, BUTTON_H, Paint.alpha(0xFFFFFFFF, 0.08f * alpha));
        }
        if (recipe.locked()) {
            p.image(LOCK, BUTTON_X + 4.0f, cy - 3.0f, 6.0f, 6.0f, 0.0f, 0.0f, 32, 32, 32, 32,
                    Paint.alpha(0xFFFFFFFF, alpha));
        }
        if (hovered && alpha > 0.5f && mode == Mode.CHOICE) {
            if (recipe.locked()) {
                g.tooltip(List.of(Component.literal("Il te faut la maitrise " + recipe.mastery()),
                        Component.literal("A debloquer a l'Atelier des maitrises, au spawn")));
            } else if (!affordable) {
                g.tooltip(List.of(Component.literal("Il te manque des ressources pour forger cet objet")));
            }
        }
    }

    /** Le bouton RECUPERER, a la revelation. */
    private void recoverButton(UiGraphics g, double mouseX, double mouseY) {
        float alpha = switch (mode) {
            case REVEAL -> clamp((float) ((elapsed() - 0.35d) / 0.3d));
            case BACK -> 1.0f - clamp((float) (elapsed() / 0.2d));
            default -> 0.0f;
        };
        if (alpha <= 0.01f) {
            return;
        }
        Paint p = g.paint();
        boolean hovered = mode == Mode.REVEAL && inside(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H);
        float dy = (float) Math.min(1.0d, ctaPress);
        float cx = BUTTON_X + BUTTON_W / 2.0f;
        float cy = BUTTON_Y + BUTTON_H / 2.0f + dy;
        p.image(RECOVER_BUTTON, cx - 66.0f, cy - 65.0f / 6.0f, 132.0f, 65.0f / 3.0f, 0.0f, 0.0f, 396, 65, 396, 65,
                Paint.alpha(hovered ? 0xFFFFFFFF : 0xFFE8E8E8, alpha));
        if (hovered) {
            p.rect(BUTTON_X, BUTTON_Y + dy, BUTTON_W, BUTTON_H, Paint.alpha(0xFFFFFFFF, 0.08f * alpha));
        }
    }

    /** « OBJET FORGE », qui saute en place, flotte, et que traverse un reflet. */
    private void banner(UiGraphics g, float time) {
        float progress = objectProgress();
        if (progress <= 0.01f) {
            return;
        }
        Paint p = g.paint();
        Matrix3x2fStack pose = g.raw().pose();
        float scale = mode == Mode.BACK ? 0.7f + 0.3f * progress : 0.3f + 0.7f * outBack(progress);
        float bob = mode == Mode.REVEAL ? (float) Math.sin(time * 1.8f + 1.0f) * 1.3f : 0.0f;
        float alpha = clamp(progress * 3.0f);
        pose.pushMatrix();
        pose.translate(CENTER_X, BANNER_Y + bob);
        pose.scale(scale, scale);
        float w = 154.0f;
        float h = 50.0f;
        p.image(FORGED, -w / 2.0f, -h / 2.0f, w, h, 0.0f, 0.0f, 462, 150, 462, 150, Paint.alpha(0xFFFFFFFF, alpha));
        // Le reflet : la version blanche, dans une bande qui traverse le titre toutes les 2,4 s.
        if (mode == Mode.REVEAL) {
            double sweep = ((elapsed() + 0.6d) % 2.4d) / 0.8d;
            if (sweep < 1.0d) {
                float band = 26.0f;
                float x = (float) (-w / 2.0f - band + (w + band * 2.0f) * sweep);
                for (int step = 0; step < 6; step++) {
                    float sx = x + step * band / 6.0f - band / 2.0f;
                    float u0 = clamp((sx + w / 2.0f) / w);
                    float u1 = clamp((sx + band / 6.0f + w / 2.0f) / w);
                    if (u1 <= u0) {
                        continue;
                    }
                    float strength = 1.0f - Math.abs(step - 2.5f) / 3.0f;
                    p.image(FORGED_SHINE, -w / 2.0f + u0 * w, -h / 2.0f, (u1 - u0) * w, h, u0 * 462.0f, 0.0f,
                            Math.max(1, Math.round((u1 - u0) * 462.0f)), 150, 462, 150,
                            Paint.alpha(0xFFFFFFFF, 0.75f * strength));
                }
            }
        }
        pose.popMatrix();
    }

    // -- Les formes --------------------------------------------------------------------------------

    /** Un losange plein de {@code size} unites, pointe a pointe. */
    private static void diamond(Paint p, Matrix3x2fStack pose, float cx, float cy, float size, int color) {
        if (size <= 0 || (color >>> 24) == 0) {
            return;
        }
        float side = size / (float) Math.sqrt(2.0d);
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.rotate((float) (Math.PI / 4.0d));
        p.rect(-side / 2.0f, -side / 2.0f, side, side, color);
        pose.popMatrix();
    }

    /** Un losange en degrade, de la pointe du haut a celle du bas. */
    private static void diamondGradient(Paint p, Matrix3x2fStack pose, float cx, float cy, float size, int top,
                                        int bottom) {
        float side = size / (float) Math.sqrt(2.0d);
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.rotate((float) (Math.PI / 4.0d));
        // Tourne d'un huitieme de tour, le degrade vertical du carre va d'un bord a l'autre : on le prend en
        // diagonale en le composant de deux moities.
        p.gradient(-side / 2.0f, -side / 2.0f, side, side, top, bottom);
        p.gradientH(-side / 2.0f, -side / 2.0f, side, side, Paint.alpha(top, 0.5f), Paint.alpha(bottom, 0.5f));
        pose.popMatrix();
    }

    /** Le contour d'un losange, de {@code thickness} unites. */
    private static void diamondRing(Paint p, Matrix3x2fStack pose, float cx, float cy, float size, float thickness,
                                    int color) {
        if (size <= 0 || (color >>> 24) == 0) {
            return;
        }
        float side = size / (float) Math.sqrt(2.0d);
        float t = thickness;
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.rotate((float) (Math.PI / 4.0d));
        float h = side / 2.0f;
        p.rect(-h, -h, side, t, color);
        p.rect(-h, h - t, side, t, color);
        p.rect(-h, -h + t, t, side - 2 * t, color);
        p.rect(h - t, -h + t, t, side - 2 * t, color);
        pose.popMatrix();
    }

    /** Un trait de (x1, y1) a (x2, y2), de {@code width} unites. */
    private static void line(Paint p, Matrix3x2fStack pose, float x1, float y1, float x2, float y2, float width,
                             int color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 0.05f || (color >>> 24) == 0) {
            return;
        }
        pose.pushMatrix();
        pose.translate(x1, y1);
        pose.rotate((float) Math.atan2(dy, dx));
        p.rect(0.0f, -width / 2.0f, length, width, color);
        pose.popMatrix();
    }

    /** Un cercle en traits. */
    private static void circle(Paint p, Matrix3x2fStack pose, float cx, float cy, float radius, float thickness,
                               int color) {
        int segments = Math.max(16, Math.min(96, (int) (radius * 0.9f)));
        for (int index = 0; index < segments; index++) {
            double a0 = Math.PI * 2.0d * index / segments;
            double a1 = Math.PI * 2.0d * (index + 1) / segments;
            line(p, pose, cx + (float) Math.cos(a0) * radius, cy + (float) Math.sin(a0) * radius,
                    cx + (float) Math.cos(a1) * radius, cy + (float) Math.sin(a1) * radius, thickness, color);
        }
    }

    /** La place d'un losange a {@code offset} recettes de la choisie (SLOT_KEYS, interpole). */
    private static float[] slot(float offset) {
        float clamped = Math.max(-3.0f, Math.min(3.0f, offset));
        int low = (int) Math.floor(clamped + 3.0f);
        int high = Math.min(6, low + 1);
        float f = clamped + 3.0f - low;
        float[] a = SLOT_KEYS[Math.max(0, Math.min(6, low))];
        float[] b = SLOT_KEYS[high];
        float alpha = a[3] + (b[3] - a[3]) * f;
        if (Math.abs(offset) > 3.0f) {
            alpha = 0.0f;
        }
        return new float[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f, alpha};
    }

    /** Le losange sous la souris, ou -1. */
    private int hit(double x, double y) {
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        for (int index = 0; index < view.recipes().size(); index++) {
            double offset = index - position;
            if (Math.abs(offset) > 2.6d) {
                continue;
            }
            float[] slot = slot((float) offset);
            double distance = Math.abs(x - slot[0]) + Math.abs(y - slot[1]);
            if (distance <= slot[2] / 2.0f && Math.abs(offset) < bestDistance) {
                best = index;
                bestDistance = Math.abs(offset);
            }
        }
        return best;
    }

    private static int heatColor(float heat) {
        float h = clamp(heat);
        for (int index = 1; index < HEAT_STOPS.length; index++) {
            if (h <= HEAT_STOPS[index]) {
                float f = (h - HEAT_STOPS[index - 1]) / (HEAT_STOPS[index] - HEAT_STOPS[index - 1]);
                return Paint.mix(HEAT_COLORS[index - 1], HEAT_COLORS[index], f);
            }
        }
        return HEAT_COLORS[HEAT_COLORS.length - 1];
    }

    private static boolean inside(double mouseX, double mouseY, float x, float y, float w, float h) {
        return mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
    }

    private static float clamp(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    private static float outCubic(float t) {
        float c = clamp(t);
        float inverse = 1.0f - c;
        return 1.0f - inverse * inverse * inverse;
    }

    private static float inCubic(float t) {
        float c = clamp(t);
        return c * c * c;
    }

    private static float inOutCubic(float t) {
        float c = clamp(t);
        return c < 0.5f ? 4.0f * c * c * c : 1.0f - (float) Math.pow(-2.0f * c + 2.0f, 3) / 2.0f;
    }

    private static float outBack(float t) {
        float c = clamp(t);
        float c1 = 1.70158f;
        float c3 = c1 + 1.0f;
        float x = c - 1.0f;
        return 1.0f + c3 * x * x * x + c1 * x * x;
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // -- Les entrees -------------------------------------------------------------------------------

    /** Va a la recette {@code index} : le ressort l'amene, le nom glisse, un souffle. */
    private void navigate(int index) {
        int target = clampIndex(index);
        if (target == selected || mode != Mode.CHOICE) {
            return;
        }
        titleDirection = target > selected ? 1 : -1;
        previousTitle = titleIndex;
        titleIndex = target;
        titleChangedAt = now();
        ingredientsChangedAt = now();
        selected = target;
        play(PalaFoundry.NAVIGATE.get(), 0.95f + random.nextFloat() * 0.1f, 1.0f);
    }

    private void confirm() {
        if (mode == Mode.REVEAL) {
            ctaPress = 1.0d;
            changeMode(Mode.BACK);
            play(PalaFoundry.NAVIGATE.get(), 0.9f, 0.8f);
            return;
        }
        FoundryView.Recipe recipe = current();
        if (mode != Mode.CHOICE || recipe == null || pending || recipe.locked()) {
            return;
        }
        ctaPress = 1.0d;
        if (!affordable(recipe)) {
            UiScreen.click(0.7f);
            return;
        }
        UiScreen.click(1.0f);
        pending = true;
        pendingAt = now();
        UiClient.send(FoundryView.ID, "forge", recipe.id(), 0);
    }

    private void skipIntro() {
        if (mode == Mode.INTRO) {
            if (openSound != null) {
                minecraft.getSoundManager().stop(openSound);
                openSound = null;
            }
            endIntro();
        }
    }

    @Override
    protected boolean backgroundClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        if (mode == Mode.INTRO) {
            skipIntro();
            return true;
        }
        if (mode == Mode.REVEAL) {
            if (inside(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H)) {
                confirm();
            }
            return true;
        }
        if (mode != Mode.CHOICE) {
            return true;
        }
        if (inside(mouseX, mouseY, ARROW_LEFT_X, ARROW_Y, ARROW_SIZE, ARROW_SIZE)) {
            navigate(selected - 1);
            return true;
        }
        if (inside(mouseX, mouseY, ARROW_RIGHT_X, ARROW_Y, ARROW_SIZE, ARROW_SIZE)) {
            navigate(selected + 1);
            return true;
        }
        if (inside(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H)) {
            confirm();
            return true;
        }
        if (mouseY >= 150.0d && mouseY <= 270.0d && mouseX >= INNER_X && mouseX <= INNER_X + INNER_W) {
            dragging = true;
            dragged = false;
            dragStartX = mouseX;
            dragOrigin = position;
            velocity = 0.0d;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging) {
            double x = designX(event.x());
            double moved = x - dragStartX;
            if (Math.abs(moved) > 3.0d) {
                dragged = true;
            }
            double limit = view.recipes().size() - 1;
            position = Math.max(-0.4d, Math.min(limit + 0.4d, dragOrigin - moved / 115.0d));
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging) {
            dragging = false;
            if (dragged) {
                navigate((int) Math.round(position));
            } else {
                int hit = hit(designX(event.x()), designY(event.y()));
                if (hit >= 0 && hit != selected) {
                    navigate(hit);
                }
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        long now = System.currentTimeMillis();
        if (mode == Mode.CHOICE && scrollY != 0 && now - lastScroll > 180L) {
            lastScroll = now;
            navigate(selected + (scrollY > 0 ? -1 : 1));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (mode == Mode.INTRO && (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER
                || key == GLFW.GLFW_KEY_KP_ENTER)) {
            skipIntro();
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_Q) {
            navigate(selected - 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_D) {
            navigate(selected + 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_SPACE) {
            confirm();
            return true;
        }
        return super.keyPressed(event);
    }
}
