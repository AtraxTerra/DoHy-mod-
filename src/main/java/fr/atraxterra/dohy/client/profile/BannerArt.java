package fr.atraxterra.dohy.client.profile;

import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.profile.ProfileBanner;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2fStack;

/**
 * Le dessin d'une banniere du profil : un degrade de gauche a droite, une ombre vers le bas et son
 * motif (soleil couchant, vagues, sapins, rayures, etincelles, neige, braises, etoiles, cristaux),
 * qui bouge doucement. Les places du motif sont tirees une fois pour toutes (une graine par banniere).
 */
final class BannerArt {

    private BannerArt() {
    }

    /** Un nombre de 0 a 1, toujours le meme pour une banniere et un indice. */
    private static float noise(int seed, int index) {
        int h = seed * 374761393 + index * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535.0f;
    }

    static void draw(UiGraphics ui, ProfileBanner banner, float x, float y, float w, float h, double time) {
        Paint paint = ui.paint();
        ui.scissor((int) x, (int) y, (int) Math.ceil(w), (int) Math.ceil(h));
        paint.gradientH(x, y, w, h, banner.left(), banner.right());
        int seed = banner.ordinal() + 7;
        int accent = banner.accent();
        float t = (float) time;
        switch (banner.motif()) {
            case SUN -> {
                float cx = x + w * 0.72f;
                float cy = y + h * 0.62f;
                paint.glow(cx, cy, h * 0.9f, Paint.alpha(accent, 0.35f));
                paint.dot(cx, cy, h * 0.26f, Paint.alpha(accent, 0.95f));
                hills(paint, x, y, w, h, seed, Paint.mix(banner.left(), 0xFF000000, 0.35f), 0.78f);
                hills(paint, x, y, w, h, seed + 3, Paint.mix(banner.left(), 0xFF000000, 0.55f), 0.88f);
            }
            case WAVES -> {
                for (int row = 0; row < 7; row++) {
                    float wy = y + h * (0.22f + row * 0.11f);
                    float shift = (t * (6.0f + row * 2.0f)) % 28.0f;
                    for (float wx = x - 28.0f + shift; wx < x + w; wx += 28.0f) {
                        paint.round(wx, wy, 16.0f, 1.2f, 0.6f, Paint.alpha(accent, 0.18f + row * 0.05f));
                    }
                }
            }
            case PINES -> {
                for (int index = 0; index < 18; index++) {
                    float px = x + noise(seed, index) * w;
                    float scale = 0.45f + noise(seed, index + 50) * 0.55f;
                    pine(paint, px, y + h, h * scale, Paint.mix(banner.left(), 0xFF000000,
                            0.2f + noise(seed, index + 90) * 0.4f));
                }
                for (int index = 0; index < 12; index++) {
                    float fy = y + noise(seed, index + 200) * h * 0.5f;
                    float fx = x + (noise(seed, index + 230) * w + t * 3.0f) % w;
                    paint.dot(fx, fy, 0.7f, Paint.alpha(accent, 0.5f));
                }
            }
            case STRIPES -> {
                Matrix3x2fStack pose = ui.raw().pose();
                pose.pushMatrix();
                pose.translate(x + w / 2.0f, y + h / 2.0f);
                pose.rotate((float) Math.toRadians(-28.0d));
                float shift = (t * 5.0f) % 22.0f;
                for (float sx = -w + shift; sx < w; sx += 22.0f) {
                    paint.rect(sx, -w / 2.0f, 9.0f, w, Paint.alpha(accent, 0.14f));
                }
                pose.popMatrix();
            }
            case SPARKS -> {
                for (int index = 0; index < 26; index++) {
                    float sx = x + noise(seed, index) * w;
                    float sy = y + noise(seed, index + 40) * h;
                    float pulse = 0.5f + 0.5f * Mth.sin(t * 2.0f + index);
                    sparkle(paint, sx, sy, 1.5f + 2.5f * noise(seed, index + 80), Paint.alpha(accent, 0.25f
                            + 0.6f * pulse));
                }
            }
            case SNOW -> {
                for (int index = 0; index < 60; index++) {
                    float sx = x + (noise(seed, index) * w + Mth.sin(t + index) * 3.0f);
                    float sy = y + (noise(seed, index + 70) * h + t * (4.0f + 6.0f * noise(seed, index + 140)))
                            % h;
                    paint.dot(sx, sy, 0.5f + noise(seed, index + 210), Paint.alpha(accent, 0.55f));
                }
            }
            case EMBERS -> {
                for (int index = 0; index < 40; index++) {
                    float sx = x + noise(seed, index) * w + Mth.sin(t * 0.8f + index) * 2.0f;
                    float rise = (noise(seed, index + 60) * h + t * (5.0f + 8.0f * noise(seed, index + 120))) % h;
                    float sy = y + h - rise;
                    paint.glow(sx, sy, 3.0f, Paint.alpha(accent, 0.25f));
                    paint.dot(sx, sy, 0.6f, Paint.alpha(accent, 0.9f));
                }
            }
            case STARS -> {
                for (int index = 0; index < 70; index++) {
                    float sx = x + noise(seed, index) * w;
                    float sy = y + noise(seed, index + 90) * h;
                    float pulse = 0.4f + 0.6f * (0.5f + 0.5f * Mth.sin(t * 1.5f + index * 1.7f));
                    paint.dot(sx, sy, 0.35f + noise(seed, index + 180) * 0.6f, Paint.alpha(accent, pulse));
                }
                paint.glow(x + w * 0.3f, y + h * 0.4f, h, Paint.alpha(accent, 0.12f));
            }
            case CRYSTALS -> {
                Matrix3x2fStack pose = ui.raw().pose();
                for (int index = 0; index < 14; index++) {
                    float cx = x + noise(seed, index) * w;
                    float cy = y + h * (0.35f + noise(seed, index + 30) * 0.75f);
                    float size = 4.0f + noise(seed, index + 60) * 11.0f;
                    pose.pushMatrix();
                    pose.translate(cx, cy);
                    pose.rotate((float) Math.toRadians(45.0d));
                    paint.rect(-size / 2.0f, -size / 2.0f, size, size,
                            Paint.alpha(index % 2 == 0 ? accent : banner.right(), 0.22f));
                    paint.rect(-size / 4.0f, -size / 4.0f, size / 2.0f, size / 2.0f,
                            Paint.alpha(0xFFFFFFFF, 0.10f + 0.1f * (0.5f + 0.5f * Mth.sin(t + index))));
                    pose.popMatrix();
                }
            }
            default -> {
            }
        }
        // l'ombre du bas, ou le nom du joueur se pose
        paint.gradient(x, y + h * 0.45f, w, h * 0.55f, 0x00000000, 0x73000000);
        ui.endScissor();
    }

    /** Des collines : des disques poses sur le bas de la banniere. */
    private static void hills(Paint paint, float x, float y, float w, float h, int seed, int color, float level) {
        for (int index = 0; index < 7; index++) {
            float cx = x + (index + noise(seed, index) * 0.6f) * w / 6.0f;
            float radius = h * (0.25f + noise(seed, index + 20) * 0.25f);
            paint.dot(cx, y + h * level + radius * 0.55f, radius, color);
        }
        paint.rect(x, y + h * level + h * 0.05f, w, h, color);
    }

    /** Un sapin : des etages de plus en plus etroits. */
    private static void pine(Paint paint, float x, float bottom, float height, int color) {
        int floors = 6;
        float floorHeight = height / floors;
        for (int floor = 0; floor < floors; floor++) {
            float width = height * 0.5f * (floors - floor) / floors;
            paint.rect(x - width / 2.0f, bottom - (floor + 1) * floorHeight, width, floorHeight + 0.5f, color);
        }
        paint.rect(x - height * 0.03f, bottom - floorHeight * 0.6f, height * 0.06f, floorHeight * 0.6f, color);
    }

    /** Une etincelle a quatre branches. */
    private static void sparkle(Paint paint, float x, float y, float size, int color) {
        paint.rect(x - size, y - 0.25f, size * 2.0f, 0.5f, color);
        paint.rect(x - 0.25f, y - size, 0.5f, size * 2.0f, color);
        paint.dot(x, y, 0.5f, color);
    }
}
