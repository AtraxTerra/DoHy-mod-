package fr.atraxterra.dohy.client.yggdrasil;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.hud.HudKit;
import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.palamod.yggdrasil.Crystal;
import fr.atraxterra.dohy.palamod.yggdrasil.PalaYggdrasil;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.gui.GuiLayer;

/**
 * Le HUD du Grand cristal ({@code CrystalHud} d'Yggdrasil) : une carte en haut de l'ecran, sous les
 * barres de boss. Pres d'un cristal, sa charge (« EVEIL DU CRISTAL », le palier sur quatre) ou son
 * repos (« EVENT TERMINE ») ; partout, sa surcharge (« SURCHARGE », « EVENT DANS ») et son eveil
 * (« EVENT EN COURS », l'evenement, « FIN DANS »).
 */
final class CrystalHud implements GuiLayer {

    private static final int WIDTH = 184;
    private static final int HEIGHT = 36;
    private static final int VIOLET = 0xFFB98BFF;
    private static final int VIOLET_DARK = 0xFF6B3FD1;

    private boolean loggedFailure;
    private ItemStack icon;

    @Override
    public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        HudKit.topCenterBottom = 0;
        try {
            draw(graphics);
        } catch (Throwable error) {
            if (!loggedFailure) {
                loggedFailure = true;
                DoHy.LOGGER.error("Le HUD du Grand cristal a echoue, il est desactive pour cette session", error);
            }
        } finally {
            ClientCrystal.bossBottom = 0;
        }
    }

    private void draw(GuiGraphicsExtractor graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        Crystal.Sync sync = ClientCrystal.sync();
        int phase = sync.phase();
        boolean everywhere = phase == Crystal.OVERCHARGE || phase == Crystal.ACTIVE;
        if (!everywhere && !ClientCrystal.near()) {
            return;
        }
        if (icon == null) {
            icon = new ItemStack(PalaYggdrasil.CRYSTAL_ITEM.get());
        }
        UiGraphics ui = new UiGraphics(graphics, minecraft.font, 0, 0);
        Paint paint = new Paint(graphics, HudKit.unit(minecraft));
        int x = (graphics.guiWidth() - WIDTH) / 2;
        // sous les barres de boss, et sous la boussole de Helios quand elle est en haut
        int y = Math.max(4, Math.max(ClientCrystal.bossBottom, HudKit.heliosTopBottom) + 3);
        int accent = phase == Crystal.ACTIVE ? sync.color() : VIOLET;
        HudKit.card(paint, x, y, WIDTH, HEIGHT, 5.0f);
        HudKit.topCenterBottom = y + HEIGHT;
        int tile = Paint.mix(0xFF1A1B1E, accent, 0.18f);
        if (phase == Crystal.OVERCHARGE) {
            paint.glow(x + 16.0f, y + 18.0f, 18.0f, Paint.alpha(accent, 0.25f + 0.25f * Anim.pulse(0.6d)));
        }
        paint.framed(x + 6.0f, y + 8.0f, 20.0f, 20.0f, 4.5f, tile, Paint.mix(tile, accent, 0.5f), 1);
        ui.item(icon, x + 8, y + 10, 16, false);

        int textX = x + 32;
        int barWidth = WIDTH - 40;
        int seconds = ClientCrystal.remaining();
        String title;
        String right;
        String line;
        int lineColor = Ui.Theme.TEXT2;
        float fill;
        switch (phase) {
            case Crystal.OVERCHARGE -> {
                title = "SURCHARGE";
                right = "EVENT DANS " + clock(seconds);
                line = "Le Cristal va s'eveiller";
                fill = sync.total() <= 0 ? 1.0f : 1.0f - seconds / (float) sync.total();
            }
            case Crystal.ACTIVE -> {
                title = "EVENT EN COURS";
                right = "FIN DANS " + clock(seconds);
                line = sync.name().isEmpty() ? "Eveil du Cristal" : sync.name();
                lineColor = 0xFF000000 | sync.color();
                fill = sync.total() <= 0 ? 0.0f : seconds / (float) sync.total();
            }
            case Crystal.COOLDOWN -> {
                title = "EVENT TERMINE";
                right = "REPOS " + clock(seconds);
                line = "Le Cristal se repose";
                fill = sync.total() <= 0 ? 0.0f : seconds / (float) sync.total();
            }
            default -> {
                int target = Math.max(1, sync.target());
                int charge = Math.min(sync.charge(), target);
                title = "EVEIL DU CRISTAL";
                right = "PALIER " + Math.min(4, charge * 4 / target) + "/4";
                if (charge >= target) {
                    line = sync.maxPerDay() > 0 && sync.today() >= sync.maxPerDay() ? "Plein : plus d'eveil aujourd'hui"
                            : sync.window() ? "Plein : l'eveil approche" : "Plein : il attend ses heures";
                } else {
                    line = "Charge " + charge + " / " + target;
                }
                fill = charge / (float) target;
            }
        }
        int titleColor = phase == Crystal.OVERCHARGE ? Paint.mix(VIOLET, 0xFFFFFFFF, Anim.pulse(0.6d)) : Ui.Theme.TEXT;
        ui.text(Ui.WIDE, title, textX, y + 6, 6, titleColor);
        ui.right(Ui.PIXEL, right, x + WIDTH - 8, y + 7, 5, Paint.mix(accent, 0xFFFFFFFF, 0.25f));
        ui.text(Ui.BODY, ui.fit(Ui.BODY, line, 6.5f, barWidth), textX, y + 15, 6.5f, lineColor);
        HudKit.bar(paint, textX, y + 26, barWidth, 5, Math.max(0.0f, Math.min(1.0f, fill)),
                Paint.mix(accent, 0xFFFFFFFF, 0.25f), phase == Crystal.ACTIVE ? Paint.mix(accent, 0xFF000000, 0.35f)
                        : VIOLET_DARK, false);
    }

    /** « 1:42 », « 18:20 », « 1:02:00 ». */
    private static String clock(int seconds) {
        int value = Math.max(0, seconds);
        if (value >= 3600) {
            return String.format("%d:%02d:%02d", value / 3600, value / 60 % 60, value % 60);
        }
        return String.format("%d:%02d", value / 60, value % 60);
    }
}
