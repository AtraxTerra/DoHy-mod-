package fr.atraxterra.dohy.client.fallendor;

import com.mojang.blaze3d.buffers.Std140Builder;
import fr.atraxterra.dohy.fallendor.Fallendor;
import fr.atraxterra.dohy.fallendor.Stratum;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * L'ambiance des strates, celle de la V13 : son profil d'ecran ({@code AmbienceScreenView},
 * {@code MinerWorldPostRenderer.blendScreens}) et sa brume ({@code AmbienceFogView},
 * {@code JobsAmbienceClientFogListener}), que le shader des grottes applique a l'image du monde.
 *
 * <ul>
 *   <li><b>rayons</b> : les colonnes de lumiere de {@link CaveLightShafts}, a la couleur de la
 *       strate ;</li>
 *   <li><b>brume de chaleur</b> : l'image qui ondule au loin (la strate volcanique, un peu la
 *       toxique) ;</li>
 *   <li><b>reflets</b> : les caustiques de l'eau sur la roche proche (la strate aquatique, pleins
 *       sous l'eau) ;</li>
 *   <li><b>halo</b> autour des lumieres, <b>teinte</b> de la strate et <b>vignettage</b> ;</li>
 *   <li><b>brume</b> : un brouillard exponentiel a la couleur de la strate, comme celui de la V13
 *       (mode {@code GL_EXP}) ;</li>
 *   <li><b>bord</b> : un liseret qui bat, l'image qui se dedouble et se decolore, quand la strate
 *       blesse le joueur (gaz sans filtre, feu sans refroidissement, plus d'air sous l'eau).</li>
 * </ul>
 *
 * <p>Les valeurs de chaque strate sont celles de DoHy : la configuration des serveurs de Paladium
 * n'est pas dans le jar (ses valeurs par defaut : tout a zero, couleurs blanches). Comme dans la V13,
 * tout glisse vers le profil de la strate ou l'on est, de 1,2 de l'ecart par seconde.
 */
final class CaveAmbience {

    /** Rayons, brume de chaleur, bord, teinte, reflets, vignettage, halo, brume. */
    private static final int STRENGTHS = 8;
    /** Teinte, rayons, bord, reflets, brume. */
    private static final int COLORS = 5;
    /** L'allure du fondu, celle du jar. */
    private static final float BLEND = 1.2f;
    /** Le bord quand la strate blesse. */
    private static final float DANGER = 0.8f;

    /** Un profil d'ambiance : forces, allure de la brume de chaleur, densite de la brume, couleurs. */
    private record Profile(float[] strengths, float hazeSpeed, float hazeDistance, float mistDensity, int[] colors) {
    }

    private static final Profile[] PROFILES = {
        // La Plaine : rayons chauds, une teinte de prairie, la brume d'un sous-bois.
        profile(0.70f, 0.0f, 0.35f, 0.0f, 0.25f, 0.35f, 0.55f, 1.0f, 3.0f, 0.012f,
                0xDDEFB8, 0xFFE9B0, 0xFF3B30, 0xFFFFFF, 0x5E7A4C),
        // La Pierre : une lumiere froide et poussiereuse.
        profile(0.50f, 0.0f, 0.30f, 0.0f, 0.35f, 0.30f, 0.55f, 1.0f, 3.0f, 0.015f,
                0xD6DCE8, 0xE8EEFF, 0xFF3B30, 0xFFFFFF, 0x4E535E),
        // La Toxique : des rayons verdatres, l'air qui tremble un peu, une brume acide plus dense.
        profile(0.45f, 0.25f, 0.50f, 0.0f, 0.40f, 0.40f, 0.70f, 0.5f, 6.0f, 0.028f,
                0xB8F08A, 0xC8FF8A, 0xA8F03C, 0xFFFFFF, 0x5C8A2E),
        // L'Aquatique : les reflets de l'eau (forts sous l'eau), une lumiere bleue qui tombe d'en haut.
        profile(0.55f, 0.0f, 0.55f, 1.60f, 0.45f, 0.40f, 0.60f, 1.0f, 3.0f, 0.020f,
                0x8CC8FF, 0x8FD8FF, 0x3FA8FF, 0xC4F0FF, 0x16426E),
        // La Volcanique : la chaleur qui fait onduler l'image, le halo de la lave, une fumee rouge.
        profile(0.40f, 1.0f, 0.55f, 0.0f, 0.45f, 0.60f, 0.60f, 1.3f, 4.0f, 0.020f,
                0xFFB08A, 0xFF9A50, 0xFF3B1F, 0xFFFFFF, 0x6E2A12),
    };

    private static final float[] STRENGTH = new float[STRENGTHS];
    private static final float[][] COLOR = new float[COLORS][3];
    private static float hazeSpeed = 1.0f;
    private static float hazeDistance = 3.0f;
    private static float mistDensity;
    private static int stratum = -1;

    private CaveAmbience() {
    }

    private static Profile profile(float rays, float haze, float grade, float caustics, float vignette, float bloom,
                                   float mist, float hazeSpeed, float hazeDistance, float mistDensity, int tint,
                                   int raysColor, int edgeColor, int causticsColor, int mistColor) {
        return new Profile(new float[] {rays, haze, 0.0f, grade, caustics, vignette, bloom, mist}, hazeSpeed,
                hazeDistance, mistDensity, new int[] {tint, raysColor, edgeColor, causticsColor, mistColor});
    }

    /** Hors des grottes : tout retombe a zero, l'ambiance reviendra en fondu. */
    static void reset() {
        java.util.Arrays.fill(STRENGTH, 0.0f);
        stratum = -1;
        CaveLightShafts.clear();
    }

    /** Une image de plus : l'ambiance glisse vers celle de la strate ou l'on est. */
    static void update(ClientLevel level, LocalPlayer player, Vec3 eye, float frame, long now) {
        // hors d'une caverne (l'arrivee de l'aquatique, un tunnel), la strate la plus proche
        int here = Fallendor.stratumAt(eye.x, eye.z);
        stratum = here >= 0 ? here : Fallendor.nearestStratum(eye.z);
        float step = Math.min(1.0f, frame * BLEND);
        Profile profile = PROFILES[Math.clamp(stratum, 0, PROFILES.length - 1)];
        boolean wet = player != null && player.isEyeInFluid(FluidTags.WATER);
        for (int index = 0; index < STRENGTHS; index++) {
            float target = profile.strengths()[index];
            if (index == 2) {
                target = danger(player, Stratum.of(stratum));
            } else if (index == 4 && !wet) {
                // les reflets ne sont pleins que sous l'eau
                target *= 0.3f;
            }
            STRENGTH[index] += (target - STRENGTH[index]) * step;
        }
        hazeSpeed += (profile.hazeSpeed() - hazeSpeed) * step;
        hazeDistance += (profile.hazeDistance() - hazeDistance) * step;
        mistDensity += (profile.mistDensity() - mistDensity) * step;
        for (int index = 0; index < COLORS; index++) {
            int color = profile.colors()[index];
            float[] rgb = COLOR[index];
            rgb[0] += (((color >> 16) & 0xFF) / 255.0f - rgb[0]) * step;
            rgb[1] += (((color >> 8) & 0xFF) / 255.0f - rgb[1]) * step;
            rgb[2] += ((color & 0xFF) / 255.0f - rgb[2]) * step;
        }
        CaveLightShafts.update(level, player, eye, STRENGTH[0], now);
    }

    /** Le bord qui bat : quand la strate blesse le joueur, d'apres ce que le client en voit. */
    private static float danger(LocalPlayer player, Stratum here) {
        if (player == null || player.isCreative() || player.isSpectator()) {
            return 0.0f;
        }
        return switch (here.hazard()) {
            case GAS -> player.hasEffect(MobEffects.NAUSEA) ? DANGER : 0.0f;
            case HEAT -> player.isOnFire() && !player.hasEffect(MobEffects.FIRE_RESISTANCE) ? DANGER : 0.0f;
            case WATER -> {
                if (!player.isUnderWater()) {
                    yield 0.0f;
                }
                float air = player.getAirSupply() / (float) Math.max(1, player.getMaxAirSupply());
                yield air < 0.35f ? DANGER * Math.min(1.0f, 0.25f + (0.35f - air) / 0.35f) : 0.0f;
            }
            case NONE -> 0.0f;
        };
    }

    /** Vrai si l'ambiance se voit : la passe des grottes doit tourner. */
    static boolean active() {
        for (float strength : STRENGTH) {
            if (strength > 0.005f) {
                return true;
            }
        }
        return false;
    }

    /** La fin du tampon du shader : forces, couleurs, position de la camera, colonnes de lumiere. */
    static void write(Std140Builder builder, Vec3 eye, long now) {
        builder.putVec4(STRENGTH[0], STRENGTH[1], STRENGTH[2], STRENGTH[3]);
        builder.putVec4(STRENGTH[4], STRENGTH[5], STRENGTH[6], STRENGTH[7]);
        builder.putVec4(hazeSpeed, hazeDistance, mistDensity, 1.0f);
        for (float[] rgb : COLOR) {
            builder.putVec4(rgb[0], rgb[1], rgb[2], 1.0f);
        }
        builder.putVec4((float) eye.x, (float) eye.y, (float) eye.z, 0.0f);
        List<CaveLightShafts.Shaft> shafts = CaveLightShafts.shafts();
        for (int index = 0; index < CaveLightShafts.MAX; index++) {
            CaveLightShafts.Shaft shaft = index < shafts.size() ? shafts.get(index) : null;
            if (shaft == null) {
                builder.putVec4(0.0f, 0.0f, 1.0f, 0.0f);
            } else {
                builder.putVec4((float) (shaft.x() - eye.x), (float) (shaft.z() - eye.z), shaft.radius(),
                        shaft.life(now));
            }
        }
        for (int index = 0; index < CaveLightShafts.MAX; index++) {
            CaveLightShafts.Shaft shaft = index < shafts.size() ? shafts.get(index) : null;
            if (shaft == null) {
                builder.putVec4(0.0f, 1.0f, 0.0f, 0.0f);
            } else {
                builder.putVec4((float) (shaft.floor() - eye.y), (float) (shaft.ceiling() - eye.y), 0.0f, 0.0f);
            }
        }
    }

    /** Les vecteurs que {@link #write} ajoute au tampon. */
    static int vectors() {
        return 3 + COLORS + 1 + 2 * CaveLightShafts.MAX;
    }
}
