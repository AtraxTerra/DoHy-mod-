package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import org.joml.Matrix3x2fStack;

/**
 * Viseur ({@code ModuleCrosshairs} du jar) : le viseur du jeu a la taille et a l'opacite choisies,
 * rouge quand il vise un joueur a portee, et visible en vue a la troisieme personne si on le veut.
 * L'indicateur d'attaque du jeu reste dessous.
 */
public final class CrosshairsModule extends HeliosModule {

    public static final CrosshairsModule INSTANCE = new CrosshairsModule();

    private static final Identifier CROSSHAIR = Identifier.withDefaultNamespace("hud/crosshair");
    private static final Identifier ATTACK_FULL =
            Identifier.withDefaultNamespace("hud/crosshair_attack_indicator_full");
    private static final Identifier ATTACK_BACKGROUND =
            Identifier.withDefaultNamespace("hud/crosshair_attack_indicator_background");
    private static final Identifier ATTACK_PROGRESS =
            Identifier.withDefaultNamespace("hud/crosshair_attack_indicator_progress");

    private final NumberSetting size;
    private final NumberSetting opacity;
    private final BoolSetting enemyColor;
    private final BoolSetting thirdPerson;

    private CrosshairsModule() {
        super("crosshairs");
        size = setting(NumberSetting.create("crosshairsSize", 1.0d).range(0.5d, 2.0d, 0.05d).name("Taille")
                .description("Agrandit ou reduit le viseur, 1 comme Minecraft."));
        opacity = setting(NumberSetting.create("opacity", 1.0d).range(0.0d, 1.0d, 0.05d).name("Opacite")
                .description("Rend le viseur plus ou moins transparent, 1 comme Minecraft."));
        enemyColor = setting(BoolSetting.create("showEnemyColor", true).name("Rouge sur joueur")
                .description("Le viseur passe au rouge quand il vise un joueur a portee."));
        thirdPerson = setting(BoolSetting.create("showCrosshairsInPerspective", true).name("Visible en F5")
                .description("Garde le viseur a l'ecran en vue a la troisieme personne."));
        name("Viseur");
        description("Remplace le viseur de Minecraft par un viseur dont tu choisis la taille et l'opacite.");
        category(HeliosCategory.VISUAL);
    }

    /**
     * Dessine le viseur a la place de la couche du jeu ; {@code false} laisse le jeu le dessiner
     * (module coupe, spectateur, viseur 3D de l'ecran de debogage).
     */
    public boolean draw(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (!active() || player == null || minecraft.gameMode == null
                || minecraft.gameMode.getPlayerMode() == GameType.SPECTATOR || CameraModule.watching()) {
            return false;
        }
        if (!minecraft.options.getCameraType().isFirstPerson() && !thirdPerson.on()) {
            return true;
        }
        graphics.nextStratum();
        float scale = size.floatValue();
        float alpha = opacity.floatValue();
        // le coin du viseur du jeu est en (largeur - 15) / 2 : on agrandit autour de ce coin + 8
        float centerX = (graphics.guiWidth() - 15) / 2 + 8.0f;
        float centerY = (graphics.guiHeight() - 15) / 2 + 8.0f;
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(centerX, centerY);
        pose.scale(scale, scale);
        boolean enemy = enemyColor.on() && minecraft.crosshairPickEntity instanceof Player;
        int x = -8;
        int y = -8;
        if (enemy) {
            int a = Math.round(alpha * 255.0f);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, CROSSHAIR, x, y, 15, 15, (a << 24) | 0xFF0000);
        } else {
            int grey = Math.round(alpha * 255.0f);
            graphics.blitSprite(RenderPipelines.CROSSHAIR, CROSSHAIR, x, y, 15, 15,
                    0xFF000000 | (grey << 16) | (grey << 8) | grey);
        }
        pose.popMatrix();
        attackIndicator(graphics, minecraft, player);
        return true;
    }

    /** L'indicateur d'attaque du jeu sous le viseur, tel quel. */
    private static void attackIndicator(GuiGraphicsExtractor graphics, Minecraft minecraft, LocalPlayer player) {
        if (minecraft.options.attackIndicator().get() != AttackIndicatorStatus.CROSSHAIR) {
            return;
        }
        float strength = player.getAttackStrengthScale(0.0f);
        boolean full = minecraft.crosshairPickEntity instanceof LivingEntity target && strength >= 1.0f
                && player.getCurrentItemAttackStrengthDelay() > 5.0f && target.isAlive();
        int x = graphics.guiWidth() / 2 - 8;
        int y = graphics.guiHeight() / 2 - 7 + 16;
        if (full) {
            graphics.blitSprite(RenderPipelines.CROSSHAIR, ATTACK_FULL, x, y, 16, 16);
        } else if (strength < 1.0f) {
            int filled = (int) (strength * 17.0f);
            graphics.blitSprite(RenderPipelines.CROSSHAIR, ATTACK_BACKGROUND, x, y, 16, 4);
            graphics.blitSprite(RenderPipelines.CROSSHAIR, ATTACK_PROGRESS, 16, 4, 0, 0, x, y, filled, 4);
        }
    }
}
