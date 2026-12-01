package fr.atraxterra.dohy.client.fallendor;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.hud.HudKit;
import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.fallendor.CaveDeath;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.gui.GuiLayer;
import org.joml.Matrix3x2fStack;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Random;

/**
 * La mort dans les grottes, cote client ({@code UIJobsMinerDeath} et
 * {@code JobsMinerClientDeathListener} de la V13) :
 *
 * <ul>
 *   <li>l'ecran : un voile sombre, des braises qui montent, un grand losange d'acier frappe d'une
 *       tete de mort, deux contours rouges qui s'en ecartent, « TU ES MORT » lettre par lettre, la
 *       cause (« CHUTE MORTELLE », « TERRASSE AU COMBAT PAR ... »), le conseil, et le compte a
 *       rebours de la reapparition ;</li>
 *   <li>la camera quitte les yeux du joueur et recule en trois secondes, en tournant doucement, vers
 *       un point d'ou l'on voit l'endroit de la chute, sans traverser la roche ni finir dans l'eau ;
 *       le joueur, sa main et l'interface disparaissent, il ne bouge plus ;</li>
 *   <li>le monde se delave et une colonne rouge marque la chute ({@link CaveWorldEffects}).</li>
 * </ul>
 */
@EventBusSubscriber(Dist.CLIENT)
public final class DeathOverlay implements GuiLayer {

    /** Le nom de ce calque : seul a rester pendant la mort. */
    public static final Identifier LAYER = Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "fallendor_death");

    private static final Identifier GLOW = texture("glow");
    private static final Identifier SKULL = texture("death_skull");
    private static final Identifier EMBER = texture("death_ember");
    private static final int RED = 0xFFE0283C;
    private static final int RED_DARK = 0xFFB01E30;
    private static final float LEAD = 0.25f;
    private static final int EMBERS = 28;
    /** La distance de recul de la camera, au plus. */
    private static final double REACH = 5.2d;

    private static volatile CaveDeath.View death;
    private static volatile long synced;
    private static long opened;
    private static final double[][] embers = new double[EMBERS][];
    private static Cam cam;
    private static Field moveVector;

    private boolean loggedFailure;

    /** La camera de la mort : d'ou elle part, l'angle choisi, son recul, et la derniere image. */
    private static final class Cam {
        final long start;
        final Vec3 from;
        final double angle;
        double distance;
        long last;

        Cam(long start, Vec3 from, double angle) {
            this.start = start;
            this.from = from;
            this.angle = angle;
        }
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/fallendor/" + name + ".png");
    }

    /** Du serveur : la mort commence (ou se resynchronise), ou s'acheve. */
    public static void accept(CaveDeath.View view) {
        long now = Util.getMillis();
        if (!view.dead()) {
            death = null;
            cam = null;
            return;
        }
        if (death == null) {
            opened = now;
            Random random = new Random();
            for (int index = 0; index < EMBERS; index++) {
                embers[index] = new double[] {800.0d + random.nextDouble() * 320.0d, random.nextDouble(),
                        0.6d + random.nextDouble() * 0.8d, 4.0d + random.nextInt(3) * 2.0d,
                        random.nextDouble() * Math.PI * 2.0d};
            }
        }
        death = view;
        synced = now;
    }

    /** La mort en cours, ou {@code null}. */
    public static CaveDeath.View current() {
        return death;
    }

    /** Les secondes depuis l'ouverture de l'ecran de mort. */
    static double seconds(long now) {
        return (now - opened) / 1000.0d;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        death = null;
        cam = null;
        DiscoveryOverlay.clear();
    }

    // -- La camera -------------------------------------------------------------------------------

    /**
     * La place de la camera pendant la mort : {x, y, z, lacet, tangage}, ou {@code null} sans mort.
     * Appelee par {@code CameraMixin} a chaque image, {@code current} ou elle serait sans cela.
     */
    public static double[] camera(Vec3 current) {
        CaveDeath.View view = death;
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (view == null || player == null || level == null) {
            cam = null;
            return null;
        }
        player.hurtTime = 0;
        Vec3 target = new Vec3(view.x(), view.y() + 0.6d, view.z());
        long now = Util.getMillis();
        if (cam == null) {
            cam = new Cam(now, current, findAngle(level, target, player));
        }
        double time = (now - cam.start) / 1000.0d;
        double ease = Anim.Ease.QUART_IN_OUT.apply((float) Math.min(1.0d, time / 3.0d));
        double angle = cam.angle + Math.sin(time * 0.35d) * 0.45d;
        double clear = clearance(level, target, angle, player);
        double frame = cam.last == 0L ? 0.0d : Math.min(0.25d, (now - cam.last) / 1000.0d);
        cam.last = now;
        // plus pres tout de suite si la roche approche, plus loin en douceur
        cam.distance = clear < cam.distance || cam.distance <= 0.0d ? clear
                : cam.distance + (clear - cam.distance) * Math.min(1.0d, frame * 3.0d);
        double x = cam.from.x + (target.x + Math.sin(angle) * cam.distance * 0.95d - cam.from.x) * ease;
        double y = cam.from.y + (target.y + 0.4d + cam.distance * 0.3d - cam.from.y) * ease;
        double z = cam.from.z + (target.z + Math.cos(angle) * cam.distance * 0.95d - cam.from.z) * ease;
        double dx = target.x - x;
        double dy = target.y - y;
        double dz = target.z - z;
        double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0d;
        double pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        return new double[] {x, y, z, yaw, pitch};
    }

    /** L'angle le plus degage autour du point : de la place, des cotes libres, pas de liquide. */
    private static double findAngle(ClientLevel level, Vec3 target, LocalPlayer player) {
        double best = 0.0d;
        double score = -1.0d;
        for (int index = 0; index < 16; index++) {
            double angle = Math.PI * 2.0d * index / 16.0d;
            double clear = clearance(level, target, angle, player);
            Vec3 at = orbit(target, angle, clear);
            boolean liquid = !level.getFluidState(BlockPos.containing(at)).isEmpty();
            double value = clear + clearance(level, target, angle + 0.45d, player) * 0.5d
                    + clearance(level, target, angle - 0.45d, player) * 0.5d - (liquid ? 4.0d : 0.0d);
            if (value > score) {
                score = value;
                best = angle;
            }
        }
        return best;
    }

    /** Jusqu'ou la camera peut reculer dans cette direction avant la roche. */
    private static double clearance(ClientLevel level, Vec3 target, double angle, LocalPlayer player) {
        Vec3 end = orbit(target, angle, REACH);
        BlockHitResult hit = level.clip(new ClipContext(target, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        double distance = hit.getType() == HitResult.Type.MISS ? REACH
                : Math.max(0.6d, hit.getLocation().distanceTo(target) - 0.55d);
        return Math.min(distance, REACH);
    }

    private static Vec3 orbit(Vec3 target, double angle, double distance) {
        return new Vec3(target.x + Math.sin(angle) * distance * 0.95d, target.y + 0.4d + distance * 0.3d,
                target.z + Math.cos(angle) * distance * 0.95d);
    }

    // -- Ce qui disparait pendant la mort ----------------------------------------------------------

    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (death != null) {
            event.setCanceled(true);
        }
    }

    /** Toute l'interface s'efface, sauf l'ecran de mort. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (death != null && !LAYER.equals(event.getName())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onBlockOverlay(RenderBlockScreenEffectEvent event) {
        if (death != null) {
            event.setCanceled(true);
        }
    }

    /** Il ne bouge plus : ni touches ni marche. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onInput(MovementInputUpdateEvent event) {
        if (death == null || !(event.getEntity() instanceof LocalPlayer)) {
            return;
        }
        ClientInput input = event.getInput();
        input.keyPresses = Input.EMPTY;
        try {
            if (moveVector == null) {
                for (Field field : ClientInput.class.getDeclaredFields()) {
                    if (field.getType() == Vec2.class && !Modifier.isStatic(field.getModifiers())) {
                        field.setAccessible(true);
                        moveVector = field;
                        break;
                    }
                }
            }
            if (moveVector != null) {
                moveVector.set(input, Vec2.ZERO);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            moveVector = null;
        }
    }

    // -- L'ecran ---------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        CaveDeath.View view = death;
        if (view == null) {
            return;
        }
        try {
            draw(graphics, view);
        } catch (Throwable error) {
            if (!loggedFailure) {
                loggedFailure = true;
                DoHy.LOGGER.error("L'ecran de mort des grottes a echoue, il est desactive pour cette session", error);
            }
        }
    }

    private static void draw(GuiGraphicsExtractor graphics, CaveDeath.View view) {
        Minecraft minecraft = Minecraft.getInstance();
        long now = Util.getMillis();
        long elapsed = now - opened;
        float unit = HudKit.unit(minecraft);
        UiGraphics ui = new UiGraphics(graphics, minecraft.font, 0, 0);
        Paint paint = new Paint(graphics, unit);
        float k = graphics.guiHeight() / 1080.0f;
        float cx = graphics.guiWidth() / 2.0f;

        paint.rect(0.0f, 0.0f, graphics.guiWidth(), graphics.guiHeight(),
                Paint.alpha(0xFF0A0C14, 0.35f * progress(elapsed, 0L, 900L)));
        embers(graphics, now, elapsed, k, cx);

        // l'embleme : le losange d'acier, sa lueur rouge, ses contours qui s'ecartent, la tete de mort
        float pop = Anim.Ease.BACK_OUT.apply(progress(elapsed, 300L, 900L));
        float shown = Math.min(1.0f, pop);
        float pulse = (float) (0.5d + 0.5d * Math.sin(now / 520.0d));
        float size = 128.0f * pop * k;
        float ey = 300.0f * k;
        float glow = size * 2.2f;
        DiscoveryOverlay.blit(graphics, GLOW, 128, 128, cx - glow, ey - glow, glow * 2.0f, glow * 2.0f,
                Paint.alpha(RED, (0.38f + 0.14f * pulse) * shown));
        if (elapsed > 1200L) {
            for (int ring = 0; ring < 2; ring++) {
                double wave = ((elapsed - 1200L) / 1600.0d + ring * 0.5d) % 1.0d;
                float spread = size * (1.05f + 0.5f * Anim.Ease.QUART_OUT.apply((float) wave));
                int fading = Paint.alpha(RED, (float) (0.55d * (1.0d - wave)) * shown);
                outline(graphics, paint, cx, ey, spread, line(3.0f, k, unit), fading);
            }
        }
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(cx, ey);
        pose.rotate((float) Math.toRadians(-25.0d * (1.0f - pop)));
        diamond(paint, 0.0f, 0.0f, size, Paint.alpha(0xFF55576A, shown), Paint.alpha(0xFFD2323F, shown), unit);
        float inner = size - 9.0f * pop * k;
        diamond(paint, 0.0f, 0.0f, inner, Paint.alpha(0xFF2C2D38, shown), Paint.alpha(0xFF0E0F14, shown), unit);
        diamond(paint, 0.0f, 0.0f, inner, Paint.alpha(RED, 0.0f), Paint.alpha(RED, (0.22f + 0.18f * pulse) * shown),
                unit);
        outline(graphics, paint, 0.0f, 0.0f, size - 22.0f * pop * k, line(2.0f, k, unit),
                Paint.alpha(0xFF4A4C5E, shown));
        float studs = size - 36.0f * pop * k;
        int stud = Paint.alpha(0xFF6E7088, shown);
        paint.rect(-studs - 3.0f * k, -3.0f * k, 6.0f * k, 6.0f * k, stud);
        paint.rect(studs - 3.0f * k, -3.0f * k, 6.0f * k, 6.0f * k, stud);
        paint.rect(-3.0f * k, -studs - 3.0f * k, 6.0f * k, 6.0f * k, stud);
        paint.rect(-3.0f * k, studs - 3.0f * k, 6.0f * k, 6.0f * k, stud);
        diamond(paint, 0.0f, -size, 9.0f * pop * k, Paint.alpha(0xFF8A8CA0, shown), Paint.alpha(0xFF4A4C5E, shown),
                unit);
        pose.popMatrix();
        float skull = Anim.Ease.BACK_OUT.apply(progress(elapsed, 900L, 600L));
        float skullSize = 104.0f * skull * k;
        DiscoveryOverlay.blit(graphics, SKULL, 16, 16, cx - skullSize / 2.0f, ey - skullSize / 2.0f, skullSize,
                skullSize, Paint.alpha(0xFFFFFFFF, Math.min(1.0f, skull)));

        letters(ui, graphics, "TU ES MORT", cx, 532.0f * k, elapsed - 1300L, k);

        float cause = progress(elapsed, 2300L, 700L);
        String line = CaveDeath.plain(view.cause()) + (view.killer().isEmpty() ? "" : " PAR " + killer(view.killer()));
        float causeSize = 22.0f * k;
        float rise = 14.0f * (1.0f - Anim.Ease.QUART_OUT.apply(cause)) * k;
        if (cause > 0.0f) {
            ui.textShaded(Ui.PIXEL, line, cx - ui.width(Ui.PIXEL, line, causeSize) / 2.0f,
                    628.0f * k + rise - LEAD * causeSize, causeSize, Paint.alpha(0xFFFFFFFF, cause),
                    Paint.alpha(RED_DARK, cause), 2.0f * k);
        }
        float hint = progress(elapsed, 2700L, 700L);
        if (!view.hint().isEmpty() && hint > 0.0f) {
            float hintSize = 17.0f * k;
            ui.text(Ui.BODY, view.hint(), cx - ui.width(Ui.BODY, view.hint(), hintSize) / 2.0f,
                    668.0f * k - LEAD * hintSize, hintSize, Paint.alpha(0xFFFFFFFF, 0.95f * hint));
        }

        // la reapparition, la seconde qui change bondit un peu
        float count = progress(elapsed, 2600L, 700L);
        if (count > 0.0f) {
            double remaining = Math.max(0.0d, view.seconds() - (now - synced) / 1000.0d);
            int whole = (int) Math.ceil(remaining);
            double fresh = 1.0d - (remaining - Math.floor(remaining));
            float bump = (float) (1.0d + 0.35d * Math.max(0.0d, 1.0d - fresh * 4.0d));
            String label = "REAPPARITION DANS";
            String unitLabel = whole > 1 ? "SECONDES" : "SECONDE";
            float small = 22.0f * k;
            float big = 48.0f * k;
            float labelWidth = ui.width(Ui.PIXEL, label, small);
            float unitWidth = ui.width(Ui.PIXEL, unitLabel, small);
            float x = cx - (labelWidth + 46.0f * k + unitWidth + 36.0f * k) / 2.0f;
            int white = Paint.alpha(0xFFFFFFFF, count);
            int shade = Paint.alpha(RED_DARK, count);
            ui.textShaded(Ui.PIXEL, label, x, 774.0f * k - LEAD * small, small, white, shade, 2.0f * k);
            String digits = String.valueOf(whole);
            pose.pushMatrix();
            pose.translate(x + labelWidth + 41.0f * k, 770.0f * k);
            pose.scale(bump, bump);
            ui.textShaded(Ui.TITLE, digits, -ui.width(Ui.TITLE, digits, big) / 2.0f, -LEAD * big, big, white, shade,
                    5.0f * k);
            pose.popMatrix();
            ui.textShaded(Ui.PIXEL, unitLabel, x + labelWidth + 82.0f * k, 774.0f * k - LEAD * small, small, white,
                    shade, 2.0f * k);
        }
    }

    /** Le tueur dans la langue du joueur : son nom, ou celui de son espece. */
    private static String killer(String killer) {
        String name = killer.startsWith("#") ? Component.translatable(killer.substring(1)).getString()
                : killer.startsWith("=") ? killer.substring(1) : killer;
        return CaveDeath.plain(name);
    }

    /** Les braises : elles montent en ondulant, s'allument puis s'eteignent. */
    private static void embers(GuiGraphicsExtractor graphics, long now, long elapsed, float k, float cx) {
        float fade = progress(elapsed, 600L, 1200L);
        if (fade <= 0.0f) {
            return;
        }
        for (double[] ember : embers) {
            if (ember == null) {
                continue;
            }
            double phase = (now / 1000.0d * ember[2] * 0.25d + ember[1]) % 1.0d;
            float alpha = (float) (Math.sin(phase * Math.PI) * 0.9d) * fade;
            double x = ember[0] + Math.sin(phase * 6.0d + ember[4]) * 18.0d;
            double y = 440.0d - phase * 340.0d;
            double size = ember[3];
            int frame = (int) ((now / 90L + (long) (ember[4] * 10.0d)) % 8L);
            int color = Paint.alpha(size > 6.0d ? 0xFFFFA040 : 0xFFFF5A3A, alpha);
            float left = cx + (float) ((x - size * 2.0d) - 960.0d) * k;
            float top = (float) (y - size * 2.0d) * k;
            float side = (float) (size * 4.0d) * k;
            Matrix3x2fStack pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(left, top);
            pose.scale(side / 8.0f, side / 8.0f);
            graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, EMBER, 0, 0, frame * 8.0f, 0.0f,
                    8, 8, 8, 8, 64, 8, color);
            pose.popMatrix();
        }
    }

    /** « TU ES MORT » : chaque lettre grossie qui retombe a sa taille en apparaissant, 75 ms apres l'autre. */
    private static void letters(UiGraphics ui, GuiGraphicsExtractor graphics, String text, float cx, float cy,
                                long elapsed, float k) {
        float size = 100.0f * k;
        float x = cx - ui.width(Ui.TITLE, text, size) / 2.0f;
        Matrix3x2fStack pose = graphics.pose();
        for (int index = 0; index < text.length(); index++) {
            String letter = String.valueOf(text.charAt(index));
            float width = ui.width(Ui.TITLE, text.substring(0, index + 1), size)
                    - ui.width(Ui.TITLE, text.substring(0, index), size);
            float p = progress(elapsed, index * 75L, 650L);
            if (p > 0.0f && !letter.equals(" ")) {
                float alpha = Math.min(1.0f, p * 1.6f);
                float scale = 1.4f - 0.4f * Anim.Ease.BACK_OUT.apply(p);
                pose.pushMatrix();
                pose.translate(x + width / 2.0f, cy);
                pose.scale(scale, scale);
                ui.textShaded(Ui.TITLE, letter, -width / 2.0f, -LEAD * size, size, Paint.alpha(0xFFFFFFFF, alpha),
                        Paint.alpha(RED_DARK, alpha), 8.0f * k);
                pose.popMatrix();
            }
            x += width;
        }
    }

    /**
     * Un losange plein, du haut en bas de {@code top} a {@code bottom} (les pointes de cote a mi-chemin),
     * en bandes d'un pixel physique.
     */
    private static void diamond(Paint paint, float cx, float cy, float radius, int top, int bottom, float unit) {
        if (radius <= 0.0f) {
            return;
        }
        int steps = Math.clamp(Math.round(radius * 2.0f * unit), 4, 512);
        float step = radius * 2.0f / steps;
        for (int index = 0; index < steps; index++) {
            float y0 = cy - radius + index * step;
            float middle = y0 + step / 2.0f;
            float half = radius - Math.abs(middle - cy);
            if (half <= 0.0f) {
                continue;
            }
            float along = (middle - (cy - radius)) / (2.0f * radius);
            paint.rect(cx - half, y0, half * 2.0f, step, Paint.mix(top, bottom, along));
        }
    }

    /** Le contour d'un losange de rayon {@code radius} : un carre tourne d'un huitieme de tour. */
    private static void outline(GuiGraphicsExtractor graphics, Paint paint, float cx, float cy, float radius, int line,
                                int color) {
        if (radius <= 0.0f || (color >>> 24) == 0) {
            return;
        }
        float side = radius * (float) Math.sqrt(2.0d);
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.rotate((float) (Math.PI / 4.0d));
        paint.outline(-side / 2.0f, -side / 2.0f, side, side, 0.0f, color, line);
        pose.popMatrix();
    }

    /** Une epaisseur de trait de la V13 (en pixels de 1080p), en pixels physiques. */
    private static int line(float width, float k, float unit) {
        return Math.max(1, Math.round(width * k * unit));
    }

    private static float progress(long elapsed, long start, long duration) {
        return Math.clamp((elapsed - start) / (float) duration, 0.0f, 1.0f);
    }
}
