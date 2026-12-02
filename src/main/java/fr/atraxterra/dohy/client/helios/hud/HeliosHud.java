package fr.atraxterra.dohy.client.helios.hud;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.helios.Helios;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.hud.HudKit;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.neoforged.neoforge.client.gui.GuiLayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Le HUD de Helios ({@code Hud} du jar) : l'apparence globale, la mise en place des widgets et leur
 * dessin, par-dessus le HUD de DoHy.
 *
 * <p>Un widget jamais pose se range de lui-meme a son ancre, a 4 pixels du bord, sous (ou au-dessus
 * de, en bas de l'ecran) ceux qui y sont deja, avec 2 pixels d'ecart ({@code settle} du jar : 8 et 4
 * unites). DoHy ajoute ses propres cartes a eviter : la minicarte en haut a gauche, la carte de
 * l'argent en haut a droite, la carte du Grand cristal en haut au centre et la hotbar.
 */
public final class HeliosHud implements GuiLayer {

    private static final HudAppearance GLOBAL = HudAppearance.create();
    private static final double MARGIN = 4.0d;
    private static final double GAP = 2.0d;

    private static long lastFrame;
    private static long frameMillis;
    private static boolean loggedFailure;

    /** L'editeur dessine lui-meme les widgets tant qu'il est ouvert. */
    private static boolean editing;

    public static HudAppearance global() {
        return GLOBAL;
    }

    public static void setEditing(boolean value) {
        editing = value;
    }

    public static boolean editing() {
        return editing;
    }

    /** Le temps depuis l'image precedente, borne (les apparitions en glisse). */
    public static long frameMillis() {
        return frameMillis;
    }

    public static float measure(HudStyles.Font face, String text) {
        if (text == null || text.isEmpty()) {
            return 0.0f;
        }
        Minecraft minecraft = Minecraft.getInstance();
        return switch (face) {
            case MINECRAFT -> minecraft.font.width(Component.literal(text));
            case MONTSERRAT -> UiGraphics.measure(minecraft.font, Ui.BOLD, HudPainter.strip(text), 7.0f);
            case PIXEL -> UiGraphics.measure(minecraft.font, Ui.PIXEL, HudPainter.strip(text), 7.0f);
        };
    }

    @Override
    public void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        long now = Util.getMillis();
        frameMillis = lastFrame == 0L ? 0L : Math.min(250L, now - lastFrame);
        lastFrame = now;
        Minecraft minecraft = Minecraft.getInstance();
        HudKit.heliosTopBottom = 0;
        if (editing || minecraft.player == null || minecraft.gui.hud.isHidden()) {
            return;
        }
        try {
            draw(graphics, minecraft);
        } catch (Throwable error) {
            if (!loggedFailure) {
                loggedFailure = true;
                DoHy.LOGGER.error("HUD de Helios : un widget a echoue", error);
            }
        }
    }

    private static void draw(GuiGraphicsExtractor graphics, Minecraft minecraft) {
        double width = graphics.guiWidth();
        double height = graphics.guiHeight();
        List<HudWidget> shown = new ArrayList<>();
        for (HeliosModule module : Helios.modules()) {
            HudWidget widget = module.widget();
            if (widget != null && widget.shownInGame()) {
                shown.add(widget);
            }
        }
        if (shown.isEmpty()) {
            return;
        }
        settle(shown, width, height, false);
        shown.sort(Comparator.comparingInt(HudWidget::layer));
        HudPainter painter = new HudPainter(graphics, HudKit.unit(minecraft));
        int topCenter = 0;
        for (HudWidget widget : shown) {
            double[] rect = rect(widget, width, height, false);
            widget.draw(painter, rect[0], rect[1], rect[2], rect[3], 1.0f, false);
            if (rect[1] < 40.0d && rect[0] < width / 2.0d + 80.0d && rect[0] + rect[2] > width / 2.0d - 80.0d) {
                topCenter = Math.max(topCenter, (int) Math.ceil(rect[1] + rect[3]));
            }
        }
        HudKit.heliosTopBottom = topCenter;
    }

    /** Le coin et les cotes d'un widget a l'ecran, garde dans l'ecran. */
    public static double[] rect(HudWidget widget, double width, double height, boolean preview) {
        double w = widget.screenWidth(preview);
        double h = widget.screenHeight(preview);
        HudPlacement placement = widget.placement();
        if (placement == null) {
            placement = widget.defaultPlacement();
        }
        if (placement == null) {
            placement = new HudPlacement(widget.defaultAnchor(), 0.0d, 0.0d);
        }
        double left = placement.left(0.0d, width, w);
        double top = placement.top(0.0d, height, h);
        left = Math.round(Math.max(0.0d, Math.min(width - w, left)));
        top = Math.round(Math.max(0.0d, Math.min(height - h, top)));
        return new double[]{left, top, w, h};
    }

    /** Range les widgets jamais poses ({@code settle} du jar). */
    public static void settle(List<HudWidget> shown, double width, double height, boolean preview) {
        settle(shown, width, height, widget -> preview);
    }

    /** Range les widgets jamais poses ; l'editeur y mele des apercus ({@code preview}) et des widgets en jeu. */
    public static void settle(List<HudWidget> shown, double width, double height, Predicate<HudWidget> preview) {
        List<HudWidget> pending = new ArrayList<>();
        List<double[]> taken = new ArrayList<>(obstacles(width, height));
        List<HudWidget> wanted = new ArrayList<>();
        for (HudWidget widget : shown) {
            if (widget.placement() != null) {
                taken.add(rect(widget, width, height, preview.test(widget)));
            } else if (widget.hasDefaultPosition()) {
                wanted.add(widget);
            } else {
                pending.add(widget);
            }
        }
        // une place par defaut du jar (les touches) cede a une carte de DoHy ou a un widget deja pose
        for (HudWidget widget : wanted) {
            boolean look = preview.test(widget);
            double w = widget.screenWidth(look);
            double h = widget.screenHeight(look);
            HudPlacement place = widget.defaultPlacement();
            double left = Math.max(0.0d, Math.min(width - w, place.left(0.0d, width, w)));
            double top = Math.max(0.0d, Math.min(height - h, place.top(0.0d, height, h)));
            if (hit(taken, left, top, w, h) == null) {
                widget.place(place);
                taken.add(new double[]{left, top, w, h});
            } else {
                pending.add(widget);
            }
        }
        if (pending.isEmpty()) {
            return;
        }
        Map<HudAnchor, List<HudWidget>> byAnchor = new EnumMap<>(HudAnchor.class);
        for (HudWidget widget : pending) {
            byAnchor.computeIfAbsent(widget.defaultAnchor(), key -> new ArrayList<>()).add(widget);
        }
        for (Map.Entry<HudAnchor, List<HudWidget>> group : byAnchor.entrySet()) {
            HudAnchor anchor = group.getKey();
            boolean bottom = anchor.y() >= 1.0d;
            boolean middle = anchor.y() > 0.0d && !bottom;
            List<HudWidget> list = group.getValue();
            // la pile de l'ancre : en haut, au milieu ou en bas
            double total = 0.0d;
            for (HudWidget widget : list) {
                total += widget.screenHeight(preview.test(widget)) + GAP;
            }
            double start = anchor.y() <= 0.0d ? MARGIN : bottom ? height - MARGIN : (height - total) / 2.0d;
            for (HudWidget widget : list) {
                boolean look = preview.test(widget);
                double w = widget.screenWidth(look);
                double h = widget.screenHeight(look);
                double[] spot = spot(taken, anchor, start, w, h, width, height, middle);
                widget.place(HudPlacement.free(spot[0], spot[1], w, h, 0.0d, 0.0d, width, height));
                taken.add(new double[]{spot[0], spot[1], w, h});
            }
        }
    }

    /**
     * La premiere place libre d'une ancre : la pile descend (ou monte, en bas de l'ecran) sous ce qui
     * est deja la ; une colonne pleine en ouvre une autre a cote, vers le centre de l'ecran.
     */
    private static double[] spot(List<double[]> taken, HudAnchor anchor, double start, double w, double h,
                                 double width, double height, boolean middle) {
        boolean bottom = anchor.y() >= 1.0d;
        double baseX = anchor.x() <= 0.0d ? MARGIN : anchor.x() >= 1.0d ? width - MARGIN - w : (width - w) / 2.0d;
        double direction = anchor.x() >= 1.0d ? -1.0d : 1.0d;
        double x = baseX;
        for (int column = 0; column < 6; column++) {
            double top = bottom ? start - h : start;
            if (middle) {
                // au milieu : on cherche au-dessous, puis au-dessus
                top = Math.max(MARGIN, Math.min(height - MARGIN - h, top));
            }
            double widest = w;
            for (int guard = 0; guard < 64; guard++) {
                if (top < 0.0d || top + h > height) {
                    break;
                }
                double[] hit = hit(taken, x, top, w, h);
                if (hit == null) {
                    return new double[]{x, top};
                }
                if (hit[0] <= x + w && hit[0] + hit[2] >= x) {
                    widest = Math.max(widest, anchor.x() >= 1.0d ? x + w - hit[0] : hit[0] + hit[2] - x);
                }
                top = bottom ? hit[1] - GAP - h : hit[1] + hit[3] + GAP;
            }
            if (anchor.x() > 0.0d && anchor.x() < 1.0d) {
                break;
            }
            x += direction * (Math.min(widest, width / 3.0d) + GAP);
            if (x < 0.0d || x + w > width) {
                break;
            }
        }
        // rien de libre : la place de depart, gardee dans l'ecran
        double top = bottom ? start - h : start;
        return new double[]{baseX, Math.max(0.0d, Math.min(height - h, top))};
    }

    private static double[] hit(List<double[]> taken, double x, double y, double w, double h) {
        for (double[] rect : taken) {
            if (x < rect[0] + rect[2] && x + w > rect[0] && y < rect[1] + rect[3] && y + h > rect[1]) {
                return rect;
            }
        }
        return null;
    }

    /** Les cartes du HUD de DoHy qu'un widget qui se range evite. */
    public static List<double[]> obstacles(double width, double height) {
        List<double[]> list = new ArrayList<>();
        if (HudKit.minimapBottom > 0) {
            list.add(new double[]{0.0d, 0.0d, HudKit.minimapRight + GAP, HudKit.minimapBottom + GAP});
        }
        if (HudKit.statusBottom > 0) {
            list.add(new double[]{width - HudKit.statusLeftFromRight - GAP, 0.0d,
                    HudKit.statusLeftFromRight + GAP, HudKit.statusBottom + GAP});
        }
        if (HudKit.topCenterBottom > 0) {
            list.add(new double[]{width / 2.0d - 80.0d, 0.0d, 160.0d, HudKit.topCenterBottom + GAP});
        }
        // la hotbar et les barres de vie et de faim
        list.add(new double[]{width / 2.0d - 125.0d, height - 52.0d, 250.0d, 52.0d});
        return list;
    }
}
