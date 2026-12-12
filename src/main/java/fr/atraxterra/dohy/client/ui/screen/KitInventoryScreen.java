package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.ShortcutPrefs;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiContainerScreen;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.ui.InventoryNav;
import fr.atraxterra.dohy.ui.Shortcuts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * L'inventaire du joueur sur le fond de Paladium, avec l'acces aux menus.
 *
 * <p>Il remplace l'ecran d'inventaire du jeu en survie ({@code InventoryClient}) ;
 * le mode creatif garde le sien. Le fond est celui de PalaMod 10.3.0 (le bois, les
 * lianes et le P), remis a la disposition de la 26.2 par
 * {@code tools/paladium_containers.py} : c'est l'image de l'inventaire du jeu, que
 * DoHy remplace. Au-dessus, a droite, le bouton rouge ouvre le menu principal et le
 * point d'interrogation l'encyclopedie ; sous le craft, le bouton rouge ouvre le pass
 * du mois et le vert le Lucky Pass. Plus besoin de connaitre les commandes.
 *
 * <h2>La colonne de droite, au choix du joueur</h2>
 *
 * <p>Les cinq cases de droite ouvrent chacune un menu : d'origine le shop, les
 * contrats, la banque, la nation et les metiers. Le crayon, a gauche du point
 * d'interrogation, ouvre a cote d'elles la palette de tous les menus
 * ({@link Shortcuts}) : on y prend une icone et on la glisse sur une case ; une case
 * glissee sur une autre l'echange, glissee hors de la colonne elle s'enleve (la petite
 * croix aussi). Un simple clic dans la palette pose le menu dans la premiere case
 * libre, ou l'enleve s'il y est deja. La colonne est gardee sur la machine du joueur
 * ({@link ShortcutPrefs}).
 *
 * <h2>Les cases sont celles du jeu</h2>
 *
 * <p>La position d'une case est fixee par le menu d'inventaire du jeu
 * ({@code Slot.x} et {@code Slot.y} sont finals) : le fond les a a leurs places, et
 * les boutons debordent au-dessus et a droite. L'ecran est recentre sur l'ensemble,
 * et un clic dedans n'est jamais pris pour un lancer d'objet.
 *
 * <p>Le livre de recettes et la liste des effets de l'ecran du jeu ne sont pas
 * repris : les effets restent affiches en haut a droite de l'ecran de jeu.
 */
public final class KitInventoryScreen extends UiContainerScreen<InventoryMenu> {

    /** Le fond de l'inventaire : l'image du jeu, que DoHy remplace par celle de PalaMod. */
    private static final Identifier BACKGROUND =
            Identifier.withDefaultNamespace("textures/gui/container/inventory.png");
    private static final int BACKGROUND_W = 176;
    private static final int BACKGROUND_H = 166;

    /** La colonne de raccourcis. */
    private static final int COLUMN_X = 188;
    private static final int BUTTON = 28;
    private static final int BUTTON_GAP = 5;
    private static final int BUTTONS_Y = -2;
    /** La croix qui enleve un raccourci, en haut a droite de sa case. */
    private static final int REMOVE = 8;

    /** Au-dessus du fond, a droite : le crayon, l'encyclopedie et le menu principal. */
    private static final int MENU_W = 40;
    private static final int MENU_H = 13;
    private static final int MENU_X = COLUMN_X + BUTTON - MENU_W;
    private static final int MENU_Y = -MENU_H - 4;
    private static final int HELP_X = MENU_X - 4 - MENU_H;
    private static final int EDIT_X = HELP_X - 4 - MENU_H;

    /** Le tout, en coordonnees des cases (l'origine est celle de l'inventaire du jeu). */
    private static final int PANEL_X = 0;
    private static final int PANEL_Y = MENU_Y;
    private static final int PANEL_W = COLUMN_X + BUTTON;
    private static final int PANEL_H = BACKGROUND_H - MENU_Y;

    /** La palette : tous les menus en vignettes, a cote de la colonne quand on la compose. */
    private static final int CELL = 20;
    private static final int CELL_GAP = 2;
    private static final int CELLS_PER_ROW = 5;
    private static final int PALETTE_PAD = 5;
    private static final int PALETTE_TITLE = 12;
    private static final int PALETTE_GAP = 8;
    private static final int PALETTE_W = PALETTE_PAD * 2 + CELLS_PER_ROW * CELL + (CELLS_PER_ROW - 1) * CELL_GAP;
    private static final int PALETTE_Y = MENU_Y;
    private static final int RESET_H = 11;
    /** Ce que la souris parcourt, bouton enfonce, avant qu'une icone se mette a glisser. */
    private static final double DRAG_START = 3.0d;

    /** Le titre du jeu, « Fabrication », a sa place de la 26.2, et sa couleur. */
    private static final int LABEL_X = 97;
    private static final int LABEL_Y = 6;
    private static final int LABEL_COLOR = 0xFF404040;

    /** Le bouton du pass, sous le craft, et celui du Lucky Pass a sa droite. */
    private static final int PASS_X = 97;
    private static final int PASS_Y = 58;
    private static final int PASS_W = 47;
    private static final int PASS_H = 15;
    private static final int LUCKY_X = PASS_X + PASS_W + 3;
    private static final int LUCKY_W = 172 - LUCKY_X;

    /** La zone du personnage, entre l'armure et la seconde main (le cadre noir du fond). */
    private static final int MODEL_X = 26;
    private static final int MODEL_Y = 8;
    private static final int MODEL_W = 49;
    private static final int MODEL_H = 70;

    /** La relique du mois : l'icone du bouton du pass. */
    private final ItemStack passIcon;
    private final ItemStack luckyIcon =
            fr.atraxterra.dohy.palamod.lucky.LuckyType.PALADIUM.stack(1);

    /** Tous les menus, dans l'ordre de la palette. */
    private final List<Shortcuts.Entry> palette = Shortcuts.all();
    private final int paletteRows = (palette.size() + CELLS_PER_ROW - 1) / CELLS_PER_ROW;
    private final int paletteH = PALETTE_PAD + PALETTE_TITLE + paletteRows * CELL + (paletteRows - 1) * CELL_GAP
            + 5 + RESET_H + PALETTE_PAD;
    /** La colonne, de haut en bas : un menu par case, "" pour une case vide. */
    private final List<String> slots = new ArrayList<>(ShortcutPrefs.slots());
    /** La palette est ouverte : la colonne se compose. */
    private boolean editing;
    /** Le bord gauche de la palette : a droite de la colonne, ou a gauche du fond faute de place. */
    private int paletteX = COLUMN_X + BUTTON + PALETTE_GAP;
    /** L'icone tenue (bouton enfonce), et d'ou elle vient : sa case, ou -1 pour la palette. */
    private String held;
    private int heldFrom = -1;
    private boolean dragging;
    private double pressX;
    private double pressY;
    private double heldX;
    private double heldY;

    public KitInventoryScreen(Player player) {
        super(player.inventoryMenu, player.getInventory(), Component.translatable("container.crafting"),
                BACKGROUND_W, BACKGROUND_H);
        this.passIcon = new ItemStack(fr.atraxterra.dohy.pass.DoHyPass.relicItem(fr.atraxterra.dohy.pass.Relic.of(
                fr.atraxterra.dohy.pass.PassSeason.month(fr.atraxterra.dohy.pass.PassSeason.current()))));
    }

    @Override
    protected void init() {
        super.init();
        place();
    }

    /**
     * Recentre sur le tout, qui deborde a droite et en haut du fond. Sur un petit ecran,
     * les boutons du haut ne sortent jamais de l'ecran ; la palette ouverte se met a
     * gauche du fond si la droite manque de place, et sinon le tout glisse vers la gauche.
     */
    private void place() {
        leftPos = Math.max(-PANEL_X + 2, (width - PANEL_W) / 2 - PANEL_X);
        topPos = Math.max(-PANEL_Y + 2, (height - PANEL_H) / 2 - PANEL_Y);
        paletteX = COLUMN_X + BUTTON + PALETTE_GAP;
        if (editing && leftPos + paletteX + PALETTE_W > width - 2) {
            if (leftPos - PALETTE_GAP - PALETTE_W >= 2) {
                paletteX = -PALETTE_GAP - PALETTE_W;
            } else {
                leftPos = Math.max(2, width - 2 - paletteX - PALETTE_W);
            }
        }
    }

    // -- Dessin --------------------------------------------------------------------

    @Override
    protected void drawPanel(UiGraphics g, int mouseX, int mouseY) {
        Paint p = g.paint();
        // Le fond de Paladium : les cases, le cadre du personnage, la fleche du craft.
        g.raw().blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, 0, 0, 0.0f, 0.0f, BACKGROUND_W, BACKGROUND_H,
                BACKGROUND_W, BACKGROUND_H, 256, 256);

        // Le crayon : compose la colonne. Vert tant que la palette est ouverte.
        boolean editHovered = held == null && inside(mouseX, mouseY, EDIT_X, MENU_Y, MENU_H, MENU_H);
        if (editHovered || editing) {
            p.glow(EDIT_X + MENU_H / 2.0f, MENU_Y + MENU_H / 2.0f, 12.0f,
                    Paint.alpha(editing ? Ui.Theme.GREEN : Ui.Theme.YELLOW, 0.35f));
        }
        p.framed(EDIT_X, MENU_Y, MENU_H, MENU_H, 3.5f, editing ? Ui.Theme.GREEN : editHovered ? 0xFF3A3326 : 0xFF222427,
                editing ? Ui.Theme.GREEN_L : editHovered ? Ui.Theme.YELLOW : 0xFF2E3035, 1);
        if (editing) {
            p.check(EDIT_X + MENU_H / 2.0f, MENU_Y + MENU_H / 2.0f, 7.0f, Ui.Theme.TEXT);
        } else {
            g.texture(Ui.texture("icon_edit"), EDIT_X + 2, MENU_Y + 2, MENU_H - 4, MENU_H - 4, 64, 64);
        }

        // L'encyclopedie : un point d'interrogation vert.
        boolean helpHovered = held == null && inside(mouseX, mouseY, HELP_X, MENU_Y, MENU_H, MENU_H);
        if (helpHovered) {
            p.glow(HELP_X + MENU_H / 2.0f, MENU_Y + MENU_H / 2.0f, 12.0f, Paint.alpha(Ui.Theme.GREEN, 0.35f));
        }
        p.framed(HELP_X, MENU_Y, MENU_H, MENU_H, 3.5f, helpHovered ? Ui.Theme.GREEN : 0xFF222427,
                helpHovered ? Ui.Theme.GREEN_L : 0xFF2E3035, 1);
        g.centered(Ui.BOLD, "?", HELP_X + MENU_H / 2.0f + 0.2f, MENU_Y + 2.6f, 8.0f,
                helpHovered ? Ui.Theme.TEXT : Ui.Theme.GREEN_L);

        // Le menu principal : le bouton rouge, ses trois traits et son nom.
        boolean menuHovered = held == null && inside(mouseX, mouseY, MENU_X, MENU_Y, MENU_W, MENU_H);
        if (menuHovered) {
            p.glow(MENU_X + MENU_W / 2.0f, MENU_Y + MENU_H / 2.0f, 22.0f, Paint.alpha(Ui.Theme.RED, 0.35f));
        }
        p.roundGradient(MENU_X, MENU_Y, MENU_W, MENU_H, 3.5f, menuHovered ? 0xFFFF5A43 : Ui.Theme.RED_LIGHT,
                menuHovered ? Ui.Theme.RED : Ui.Theme.RED_D);
        for (int row = 0; row < 3; row++) {
            p.round(MENU_X + 5.0f, MENU_Y + 3.8f + row * 2.2f, 6.0f, 1.2f, 0.6f, Ui.Theme.TEXT);
        }
        g.text(Ui.WIDE, "MENU", MENU_X + 14.0f, MENU_Y + 4.4f, 4.4f, Ui.Theme.TEXT);

        // Le pass du mois.
        boolean passHovered = held == null && inside(mouseX, mouseY, PASS_X, PASS_Y, PASS_W, PASS_H);
        if (passHovered) {
            p.glow(PASS_X + PASS_W / 2.0f, PASS_Y + PASS_H / 2.0f, 34.0f, Paint.alpha(Ui.Theme.RED, 0.3f));
        }
        p.roundGradient(PASS_X, PASS_Y, PASS_W, PASS_H, 4.0f, passHovered ? 0xFFFF5A43 : Ui.Theme.RED_LIGHT,
                passHovered ? Ui.Theme.RED : Ui.Theme.RED_D);
        g.text(Ui.WIDE, "PASS", PASS_X + 6, PASS_Y + 5.2f, 4.6f, Ui.Theme.TEXT);
        float boxX = PASS_X + PASS_W - 14.0f;
        p.round(boxX, PASS_Y + 2.0f, 11.0f, 11.0f, 2.5f, 0x40000000);
        g.item(passIcon, boxX + 1.5f, PASS_Y + 3.5f, 8, false);

        // Le Lucky Pass : le lancer gratuit du jour.
        boolean luckyHovered = held == null && inside(mouseX, mouseY, LUCKY_X, PASS_Y, LUCKY_W, PASS_H);
        if (luckyHovered) {
            p.glow(LUCKY_X + LUCKY_W / 2.0f, PASS_Y + PASS_H / 2.0f, 20.0f, Paint.alpha(Ui.Theme.GREEN, 0.3f));
        }
        p.roundGradient(LUCKY_X, PASS_Y, LUCKY_W, PASS_H, 4.0f, luckyHovered ? 0xFF5FEA4C : 0xFF3FD52C,
                luckyHovered ? 0xFF2DB51D : 0xFF24A015);
        g.item(luckyIcon, LUCKY_X + (LUCKY_W - 11) / 2.0f, PASS_Y + 2.0f, 11, false);

        // La colonne de raccourcis.
        // La case ou l'icone tenue tomberait : la ou la souris l'a menee.
        int drop = dragging ? slotAt(heldX, heldY) : -1;
        for (int index = 0; index < Shortcuts.SLOTS; index++) {
            int y = shortcutY(index);
            boolean lifted = dragging && heldFrom == index;
            Shortcuts.Entry entry = lifted ? null : Shortcuts.find(slots.get(index));
            if (entry == null && !editing) {
                continue;
            }
            boolean hovered = held == null && entry != null && inside(mouseX, mouseY, COLUMN_X, y, BUTTON, BUTTON);
            int accent = drop == index ? Ui.Theme.GREEN : Ui.Theme.RED;
            if (hovered || drop == index) {
                p.glow(COLUMN_X + BUTTON / 2.0f, y + BUTTON / 2.0f, 24.0f, Paint.alpha(accent, 0.3f));
            }
            if (entry == null) {
                // Une case vide, a remplir : en pointilles, un « + » au milieu.
                p.round(COLUMN_X, y, BUTTON, BUTTON, 5.0f, drop == index ? 0x6022E558 : 0x50101113);
                p.outline(COLUMN_X, y, BUTTON, BUTTON, 5.0f, drop == index ? Ui.Theme.GREEN_L : 0xFF4A4D55, 1);
                g.centered(Ui.BOLD, "+", COLUMN_X + BUTTON / 2.0f + 0.3f, y + BUTTON / 2.0f - 4.2f, 9.0f,
                        drop == index ? Ui.Theme.GREEN_L : 0xFF5E626B);
                continue;
            }
            p.framed(COLUMN_X, y, BUTTON, BUTTON, 5.0f, hovered || drop == index ? Ui.Theme.CARD_HOVER : 0xFF1C1D21,
                    drop == index ? Ui.Theme.GREEN_L : hovered ? Ui.Theme.RED : 0xFF2E3035, drop == index ? 2 : 1);
            g.texture(Ui.texture(entry.icon()), COLUMN_X + 4, y + 4, BUTTON - 8, BUTTON - 8, 64, 64);
            if (editing && !dragging) {
                // La croix qui enleve le raccourci.
                boolean over = inside(mouseX, mouseY, removeX(), removeY(index), REMOVE, REMOVE);
                p.dot(removeX() + REMOVE / 2.0f, removeY(index) + REMOVE / 2.0f, REMOVE / 2.0f,
                        over ? 0xFFFF5A43 : Ui.Theme.RED_D);
                p.cross(removeX() + REMOVE / 2.0f, removeY(index) + REMOVE / 2.0f, 4.0f, Ui.Theme.TEXT);
            }
        }

        if (editing) {
            palette(g, p, mouseX, mouseY);
        }
    }

    /** La palette : tous les menus, ceux deja dans la colonne grises et coches. */
    private void palette(UiGraphics g, Paint p, int mouseX, int mouseY) {
        p.shadow(paletteX, PALETTE_Y, PALETTE_W, paletteH, 6.0f, 0x60000000);
        p.framed(paletteX, PALETTE_Y, PALETTE_W, paletteH, 6.0f, 0xF0141518, 0xFF2E3035, 1);
        g.text(Ui.WIDE, "RACCOURCIS", paletteX + PALETTE_PAD + 1, PALETTE_Y + PALETTE_PAD + 1.5f, 4.4f,
                Ui.Theme.TEXT);
        g.right(Ui.PIXEL, Shortcuts.SLOTS + " cases", paletteX + PALETTE_W - PALETTE_PAD - 1,
                PALETTE_Y + PALETTE_PAD + 1.8f, 4.0f, Ui.MUTED);
        for (int index = 0; index < palette.size(); index++) {
            Shortcuts.Entry entry = palette.get(index);
            int x = cellX(index);
            int y = cellY(index);
            boolean used = slots.contains(entry.target());
            boolean hovered = held == null && inside(mouseX, mouseY, x, y, CELL, CELL);
            boolean taken = dragging && heldFrom < 0 && entry.target().equals(held);
            if (hovered) {
                p.glow(x + CELL / 2.0f, y + CELL / 2.0f, 17.0f, Paint.alpha(entry.accent(), 0.4f));
            }
            p.framed(x, y, CELL, CELL, 4.0f, hovered ? Ui.Theme.CARD_HOVER : 0xFF1C1D21,
                    hovered ? entry.accent() : 0xFF2E3035, 1);
            g.texture(Ui.texture(entry.icon()), x + 2, y + 2, CELL - 4, CELL - 4, 64, 64,
                    used || taken ? 0x59FFFFFF : 0xFFFFFFFF);
            if (used) {
                p.dot(x + CELL - 3.5f, y + 3.5f, 3.0f, Ui.Theme.GREEN);
                p.check(x + CELL - 3.5f, y + 3.5f, 4.0f, Ui.Theme.TEXT);
            }
        }
        boolean resetHovered = held == null && inside(mouseX, mouseY, paletteX + PALETTE_PAD, resetY(),
                PALETTE_W - PALETTE_PAD * 2, RESET_H);
        p.framed(paletteX + PALETTE_PAD, resetY(), PALETTE_W - PALETTE_PAD * 2, RESET_H, 3.5f,
                resetHovered ? 0xFF3A2224 : 0xFF1C1D21, resetHovered ? Ui.Theme.RED : 0xFF2E3035, 1);
        g.centered(Ui.WIDE, "PAR DEFAUT", paletteX + PALETTE_W / 2.0f, resetY() + 3.6f, 4.0f,
                resetHovered ? Ui.Theme.TEXT : Ui.Theme.TEXT2);
    }

    @Override
    protected void drawForeground(UiGraphics g, int mouseX, int mouseY) {
        // Le titre du jeu, comme dans son inventaire.
        g.raw().text(font, title, LABEL_X, LABEL_Y, LABEL_COLOR, false);
        if (held != null) {
            // L'icone tenue suit la souris, par-dessus les objets.
            Shortcuts.Entry entry = Shortcuts.find(held);
            if (dragging && entry != null) {
                int x = (int) Math.floor(heldX);
                int y = (int) Math.floor(heldY);
                g.overlay(() -> {
                    Paint p = g.paint();
                    p.shadow(x - 11, y - 11, 22, 22, 4.0f, 0x70000000);
                    p.framed(x - 11, y - 11, 22, 22, 4.5f, Ui.Theme.CARD_HOVER, entry.accent(), 1);
                    g.texture(Ui.texture(entry.icon()), x - 9, y - 9, 18, 18, 64, 64);
                });
            }
            return;
        }
        tip(g, mouseX, mouseY, MENU_X, MENU_Y, MENU_W, MENU_H, List.of("Menu principal", "Tous les menus"));
        tip(g, mouseX, mouseY, HELP_X, MENU_Y, MENU_H, MENU_H,
                List.of("Encyclopedie", "Tout Berskar, fiche par fiche (touche J)"));
        tip(g, mouseX, mouseY, EDIT_X, MENU_Y, MENU_H, MENU_H, editing
                ? List.of("Terminer", "La colonne est gardee telle quelle")
                : List.of("Raccourcis", "Choisis les menus de la colonne de droite"));
        tip(g, mouseX, mouseY, PASS_X, PASS_Y, PASS_W, PASS_H,
                List.of("Pass du mois", "Quetes du jour et du mois, 35 recompenses"));
        tip(g, mouseX, mouseY, LUCKY_X, PASS_Y, LUCKY_W, PASS_H,
                List.of("Lucky Pass", "Un lancer gratuit par jour : 1 a 3 lucky blocks"));
        for (int index = 0; index < Shortcuts.SLOTS; index++) {
            Shortcuts.Entry entry = Shortcuts.find(slots.get(index));
            if (editing && entry != null && inside(mouseX, mouseY, removeX(), removeY(index), REMOVE, REMOVE)) {
                tip(g, mouseX, mouseY, removeX(), removeY(index), REMOVE, REMOVE, List.of("Enlever", entry.label()));
            } else if (entry != null) {
                tip(g, mouseX, mouseY, COLUMN_X, shortcutY(index), BUTTON, BUTTON, editing
                        ? List.of(entry.label(), "Glisse-le sur une autre case pour l'y mettre",
                                "ou hors de la colonne pour l'enlever")
                        : List.of(entry.label(), entry.hint()));
            } else if (editing) {
                tip(g, mouseX, mouseY, COLUMN_X, shortcutY(index), BUTTON, BUTTON,
                        List.of("Case libre", "Glisse ici une icone de la palette"));
            }
        }
        if (editing) {
            for (int index = 0; index < palette.size(); index++) {
                Shortcuts.Entry entry = palette.get(index);
                tip(g, mouseX, mouseY, cellX(index), cellY(index), CELL, CELL, List.of(entry.label(), entry.hint(),
                        slots.contains(entry.target()) ? "Dans la colonne : un clic l'enleve"
                                : "Glisse-le dans la colonne, ou clique"));
            }
            tip(g, mouseX, mouseY, paletteX + PALETTE_PAD, resetY(), PALETTE_W - PALETTE_PAD * 2, RESET_H,
                    List.of("Par defaut", "Commerce, contrats, banque, nation, metiers"));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        // Le personnage, au meme cadrage que l'inventaire du jeu.
        InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, leftPos + MODEL_X, topPos + MODEL_Y,
                leftPos + MODEL_X + MODEL_W, topPos + MODEL_Y + MODEL_H, 30, 0.0625f, mouseX, mouseY,
                minecraft.player);
    }

    // -- Souris --------------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // Un nouveau clic met fin a une glissade dont on n'a pas vu la fin (souris lachee hors de la fenetre).
        held = null;
        heldFrom = -1;
        dragging = false;
        if (event.button() == 0) {
            double x = event.x() - leftPos;
            double y = event.y() - topPos;
            if (inside(x, y, EDIT_X, MENU_Y, MENU_H, MENU_H)) {
                UiScreen.click(editing ? 0.9f : 1.1f);
                setEditing(!editing);
                return true;
            }
            if (editing && menu.getCarried().isEmpty() && editClick(x, y)) {
                return true;
            }
            String target = target(x, y);
            if (target != null) {
                UiScreen.click(1.0f);
                // Fermer d'abord : le serveur rend au joueur ce qui est dans la
                // grille de craft et sous la souris, puis ouvre le menu.
                onClose();
                ClientPacketDistributor.sendToServer(new InventoryNav.Open(target));
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Un clic pendant qu'on compose la colonne ; {@code false} s'il n'est ni dans la palette ni dans la colonne. */
    private boolean editClick(double x, double y) {
        if (inside(x, y, paletteX, PALETTE_Y, PALETTE_W, paletteH)) {
            if (inside(x, y, paletteX + PALETTE_PAD, resetY(), PALETTE_W - PALETTE_PAD * 2, RESET_H)) {
                UiScreen.click(0.8f);
                apply(Shortcuts.DEFAULT);
                return true;
            }
            int cell = paletteCell(x, y);
            if (cell >= 0) {
                press(palette.get(cell).target(), -1, x, y);
            }
            // Un clic dans la palette n'est jamais un lancer d'objet.
            return true;
        }
        // La croix d'abord : elle deborde un peu de sa case.
        for (int index = 0; index < Shortcuts.SLOTS; index++) {
            if (!slots.get(index).isEmpty() && inside(x, y, removeX(), removeY(index), REMOVE, REMOVE)) {
                List<String> next = new ArrayList<>(slots);
                next.set(index, "");
                apply(next);
                return true;
            }
        }
        int slot = slotAt(x, y);
        if (slot < 0) {
            return false;
        }
        if (!slots.get(slot).isEmpty()) {
            press(slots.get(slot), slot, x, y);
        }
        return true;
    }

    private void press(String target, int from, double x, double y) {
        held = target;
        heldFrom = from;
        dragging = false;
        pressX = x;
        pressY = y;
        heldX = x;
        heldY = y;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (held != null) {
            heldX = event.x() - leftPos;
            heldY = event.y() - topPos;
            if (!dragging && Math.hypot(heldX - pressX, heldY - pressY) >= DRAG_START) {
                dragging = true;
            }
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (held != null) {
            if (event.button() == 0) {
                if (dragging) {
                    drop(event.x() - leftPos, event.y() - topPos);
                } else if (heldFrom < 0) {
                    toggle(held);
                }
                held = null;
                heldFrom = -1;
                dragging = false;
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    /**
     * L'icone tenue est lachee : sur une case, elle s'y pose (venue d'une case, les deux
     * s'echangent ; venue de la palette alors qu'elle est deja dans la colonne, elle
     * change de case) ; ailleurs, une icone venue de la colonne s'enleve.
     */
    private void drop(double x, double y) {
        int slot = slotAt(x, y);
        List<String> next = new ArrayList<>(slots);
        if (slot >= 0) {
            if (heldFrom >= 0) {
                Collections.swap(next, heldFrom, slot);
            } else {
                int already = next.indexOf(held);
                if (already >= 0) {
                    next.set(already, next.get(slot));
                }
                next.set(slot, held);
            }
        } else if (heldFrom >= 0) {
            next.set(heldFrom, "");
        } else {
            return;
        }
        apply(next);
    }

    /** Un clic sur une icone de la palette : dans la premiere case libre, ou hors de la colonne si elle y est. */
    private void toggle(String target) {
        List<String> next = new ArrayList<>(slots);
        int already = next.indexOf(target);
        if (already >= 0) {
            next.set(already, "");
        } else {
            int free = next.indexOf("");
            if (free < 0) {
                // La colonne est pleine : il faut glisser l'icone sur la case a remplacer.
                UiScreen.click(0.6f);
                return;
            }
            next.set(free, target);
        }
        apply(next);
    }

    private void apply(List<String> next) {
        List<String> clean = Shortcuts.clean(next);
        if (clean.equals(slots)) {
            return;
        }
        slots.clear();
        slots.addAll(clean);
        ShortcutPrefs.set(clean);
        UiScreen.click(1.2f);
    }

    private void setEditing(boolean value) {
        editing = value;
        held = null;
        heldFrom = -1;
        dragging = false;
        place();
    }

    /** Le menu vise par un clic, ou {@code null}. */
    private String target(double x, double y) {
        if (inside(x, y, MENU_X, MENU_Y, MENU_W, MENU_H)) {
            return "hub";
        }
        if (inside(x, y, HELP_X, MENU_Y, MENU_H, MENU_H)) {
            return "encyclopedia";
        }
        if (inside(x, y, PASS_X, PASS_Y, PASS_W, PASS_H)) {
            return "pass";
        }
        if (inside(x, y, LUCKY_X, PASS_Y, LUCKY_W, PASS_H)) {
            return "lucky";
        }
        if (!editing) {
            for (int index = 0; index < Shortcuts.SLOTS; index++) {
                if (!slots.get(index).isEmpty() && inside(x, y, COLUMN_X, shortcutY(index), BUTTON, BUTTON)) {
                    return slots.get(index);
                }
            }
        }
        return null;
    }

    /** Un clic dans le panneau, ou dans la palette ouverte, n'est pas un lancer d'objet. */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top) {
        double x = mouseX - left;
        double y = mouseY - top;
        return !inside(x, y, PANEL_X, PANEL_Y, PANEL_W, PANEL_H)
                && !(editing && inside(x, y, paletteX, PALETTE_Y, PALETTE_W, paletteH));
    }

    // -- Positions -----------------------------------------------------------------

    private static int shortcutY(int index) {
        return BUTTONS_Y + index * (BUTTON + BUTTON_GAP);
    }

    /** La case de la colonne sous ce point, ou -1. */
    private static int slotAt(double x, double y) {
        for (int index = 0; index < Shortcuts.SLOTS; index++) {
            if (inside(x, y, COLUMN_X, shortcutY(index), BUTTON, BUTTON)) {
                return index;
            }
        }
        return -1;
    }

    private static int removeX() {
        return COLUMN_X + BUTTON - REMOVE + 2;
    }

    private static int removeY(int index) {
        return shortcutY(index) - 2;
    }

    private int cellX(int index) {
        return paletteX + PALETTE_PAD + (index % CELLS_PER_ROW) * (CELL + CELL_GAP);
    }

    private int cellY(int index) {
        return PALETTE_Y + PALETTE_PAD + PALETTE_TITLE + (index / CELLS_PER_ROW) * (CELL + CELL_GAP);
    }

    /** La vignette de la palette sous ce point, ou -1. */
    private int paletteCell(double x, double y) {
        for (int index = 0; index < palette.size(); index++) {
            if (inside(x, y, cellX(index), cellY(index), CELL, CELL)) {
                return index;
            }
        }
        return -1;
    }

    private int resetY() {
        return PALETTE_Y + paletteH - PALETTE_PAD - RESET_H;
    }

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }
}
