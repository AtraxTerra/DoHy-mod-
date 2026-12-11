package fr.atraxterra.dohy.client.ui.screen;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.gallery.GalleryMedia;
import fr.atraxterra.dohy.client.gallery.GalleryPacks;
import fr.atraxterra.dohy.client.gallery.GalleryVideo;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.palamod.clicker.ClickerFormat;
import fr.atraxterra.dohy.palamod.clicker.ClickerView;
import fr.atraxterra.dohy.palamod.clicker.ClickerView.Gallery;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * La galerie du clicker ({@link ClickerScreen}) : a la place des ameliorations, du Clic Shop
 * et des batiments, les cartes a collectionner (des images et des videos) et la pochette
 * qui en donne une. La colonne de gauche reste : on nourrit les namuus en regardant.
 *
 * <p>Par-dessus l'ecran, deux fenetres : la carte qui sort d'une pochette, qui se retourne,
 * et la visionneuse, qui montre une image en grand ou lit une video, avec son son.
 */
final class ClickerGallery {

    /** Le panneau : la place des colonnes du centre et de droite. */
    static final int X = 138;
    static final int W = 336;
    private static final int TOP = 6;
    private static final int BOTTOM = 264;

    private static final int PACK_Y = TOP + 19;
    private static final int PACK_H = 40;
    private static final int FILTER_Y = PACK_Y + PACK_H + 6;
    private static final int GRID_Y = FILTER_Y + 15;
    private static final int GRID_BOTTOM = BOTTOM - 4;
    private static final int CARD_W = 40;
    private static final int CARD_H = 53;
    private static final int CARD_GAP = 5;
    private static final int COLUMNS = 7;
    private static final int GRID_X = X + (W - COLUMNS * CARD_W - (COLUMNS - 1) * CARD_GAP) / 2;

    /** Le bouton qui ouvre une pochette, dans la boite de la pochette. */
    private static final int BOX_X = X + 6;
    private static final int BOX_W = W - 12;
    private static final int OPEN_X = BOX_X + 128;
    private static final int OPEN_Y = PACK_Y + 11;
    private static final int OPEN_W = 60;
    private static final int OPEN_H = 18;

    private static final String[] FILTERS = {"TOUT", "IMAGES", "VIDEOS"};
    private static final int FILTER_W = 52;

    /** Les fenetres par-dessus : la visionneuse et la carte qui se retourne. */
    private static final int SCREEN_W = 480;
    private static final int SCREEN_H = 270;
    private static final int VIEW_X = 14;
    private static final int VIEW_Y = 26;
    private static final int VIEW_W = 452;
    private static final int VIEW_H = 206;
    private static final int REVEAL_W = 96;
    private static final int REVEAL_H = 128;
    private static final long ARM_MS = 3000L;

    private static final int GOLD = 0xFFF2B33A;
    private static final int GREEN = 0xFF6FE08A;
    private static final int SHARD = 0xFFC38BFF;

    private final Runnable flush;
    private Gallery gallery = Gallery.EMPTY;
    private int lastReveal = -1;
    private int filter;
    private float scroll;
    private String armed = "";
    private long armedAt;

    /** La carte qui sort d'une pochette, et quand elle a commence a se retourner. */
    private Gallery.Reveal reveal;
    private long revealAt;
    private boolean flipSounded;

    /** La visionneuse : la carte montree, parmi celles du filtre que l'on possede. */
    private String viewing;
    private GalleryVideo video;

    ClickerGallery(Runnable flush) {
        this.flush = flush;
    }

    // -- Etat ------------------------------------------------------------------

    /** Une nouvelle vue du serveur : une carte sortie depuis la derniere se retourne. */
    void accept(Gallery next, boolean first) {
        gallery = next;
        int seq = next.reveal().seq();
        if (!first && lastReveal >= 0 && seq != lastReveal && !next.reveal().id().isEmpty()) {
            closeViewer();
            reveal = next.reveal();
            revealAt = System.currentTimeMillis();
            flipSounded = false;
        }
        lastReveal = seq;
    }

    /** La pastille du bouton GALERIE : les pochettes offertes qui attendent. */
    int waiting() {
        return gallery.cards().isEmpty() ? 0 : gallery.free();
    }

    boolean overlay() {
        return reveal != null || viewing != null;
    }

    void close() {
        closeViewer();
        reveal = null;
    }

    private List<Gallery.Card> visible() {
        List<Gallery.Card> cards = new ArrayList<>();
        for (Gallery.Card card : gallery.cards()) {
            if (filter == 0 || (filter == 1) != card.video()) {
                cards.add(card);
            }
        }
        return cards;
    }

    private int count(int which) {
        int count = 0;
        for (Gallery.Card card : gallery.cards()) {
            if (which == 0 || (which == 1) != card.video()) {
                count++;
            }
        }
        return count;
    }

    private float maxScroll() {
        int rows = (visible().size() + COLUMNS - 1) / COLUMNS;
        return Math.max(0, rows * (CARD_H + CARD_GAP) - CARD_GAP - (GRID_BOTTOM - GRID_Y));
    }

    private boolean canOpen(double points) {
        return !gallery.cards().isEmpty() && (gallery.free() > 0 || points >= gallery.price());
    }

    // -- Rendu du panneau ------------------------------------------------------

    void draw(UiGraphics g, double mouseX, double mouseY, long now, double points) {
        Paint p = g.paint();
        p.framed(X - 1, TOP - 1, W + 2, BOTTOM - TOP + 2, 5.3f, 0xFF141518, 0xFF24262A, 1);
        boolean free = !overlay();
        double mx = free ? mouseX : -1.0e6d;
        double my = free ? mouseY : -1.0e6d;

        // L'en-tete : le titre, la collection, les eclats.
        g.text(Ui.WIDE, "GALERIE", X + 6, TOP + 6, 6, Ui.Theme.TEXT);
        float after = X + 6 + g.width(Ui.WIDE, "GALERIE", 6) + 5;
        g.text(Ui.BODY, gallery.ownedCount() + " / " + gallery.cards().size(), after, TOP + 7, 4.6f, Ui.MUTED);
        // A gauche de la croix qui ferme le clicker.
        String shards = gallery.shards() + (gallery.shards() > 1 ? " ECLATS" : " ECLAT");
        float shardsWidth = g.width(Ui.WIDE, shards, 4.4f);
        g.right(Ui.WIDE, shards, X + W - 24, TOP + 7.2f, 4.4f, SHARD);
        diamond(p, X + W - 29 - shardsWidth, TOP + 9.4f, 3.0f, SHARD);

        drawPack(g, p, mx, my, now, points);
        drawFilters(g, p, mx, my);
        drawGrid(g, p, mx, my, now);
    }

    private void drawPack(UiGraphics g, Paint p, double mouseX, double mouseY, long now, double points) {
        p.framed(BOX_X, PACK_Y, BOX_W, PACK_H, 5.0f, 0xFF1A1B20, 0xFF2C2E35, 1);
        cardBack(g, p, BOX_X + 6, PACK_Y + 4, 24, 32, now, 0xFF8A5CF2);
        g.text(Ui.WIDE, "POCHETTE", BOX_X + 36, PACK_Y + 6, 5.4f, Ui.Theme.TEXT);
        g.text(Ui.BODY, "Une carte au hasard", BOX_X + 36, PACK_Y + 15, 4.2f, Ui.MUTED);
        if (gallery.cards().isEmpty()) {
            g.text(Ui.BODY, "Bientot", BOX_X + 36, PACK_Y + 26, 4.6f, Ui.DISABLED);
        } else if (gallery.free() > 0) {
            g.text(Ui.BOLD, gallery.free() > 1 ? "OFFERTES : " + gallery.free() : "OFFERTE", BOX_X + 36,
                    PACK_Y + 25.5f, 5.2f, GREEN);
        } else {
            g.texture(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/clicker/coin.png"), BOX_X + 36,
                    PACK_Y + 25, 7, 7, 64, 64);
            g.text(Ui.BOLD, ClickerFormat.compact(gallery.price()), BOX_X + 45, PACK_Y + 25.5f, 5.2f,
                    points >= gallery.price() ? GREEN : 0xFFE0705F);
        }

        // Le bouton : vert si une pochette offerte attend, rouge sinon, gris si on ne peut pas.
        boolean able = canOpen(points);
        boolean hovered = inside(mouseX, mouseY, OPEN_X, OPEN_Y, OPEN_W, OPEN_H);
        int top = !able ? 0xFF3A3B42 : gallery.free() > 0 ? 0xFF4FD86A : 0xFFFF5A43;
        int bottom = !able ? 0xFF2C2D33 : gallery.free() > 0 ? 0xFF2DB51D : 0xFFB82A1C;
        if (able && hovered) {
            p.glow(OPEN_X + OPEN_W / 2.0f, OPEN_Y + OPEN_H / 2.0f, 30.0f,
                    Paint.alpha(gallery.free() > 0 ? GREEN : Ui.Theme.RED, 0.35f));
        }
        if (able && gallery.free() > 0) {
            // Une pochette offerte attend : le bouton respire.
            float pulse = 0.5f + 0.5f * (float) Math.sin(now / 260.0d);
            p.glow(OPEN_X + OPEN_W / 2.0f, OPEN_Y + OPEN_H / 2.0f, 26.0f + 6.0f * pulse,
                    Paint.alpha(GREEN, 0.18f + 0.12f * pulse));
        }
        p.roundGradient(OPEN_X, OPEN_Y, OPEN_W, OPEN_H, 4.5f, hovered && able ? Paint.mix(top, 0xFFFFFFFF, 0.12f) : top,
                bottom);
        g.centered(Ui.WIDE, "OUVRIR", OPEN_X + OPEN_W / 2.0f, OPEN_Y + 6.6f, 5.0f, able ? Ui.WHITE : Ui.DISABLED);

        // Les raretes : la collection de chacune, et sa chance.
        float statsX = OPEN_X + OPEN_W + 12;
        float statsRight = BOX_X + BOX_W - 6;
        List<Gallery.Rarity> rarities = gallery.rarities();
        for (int index = 0; index < rarities.size() && index < 4; index++) {
            Gallery.Rarity rarity = rarities.get(index);
            int owned = 0;
            int total = 0;
            for (Gallery.Card card : gallery.cards()) {
                if (card.rarity() == index) {
                    total++;
                    owned += card.owned() ? 1 : 0;
                }
            }
            float y = PACK_Y + 5 + index * 8.0f;
            p.dot(statsX + 2, y + 2.4f, 1.8f, rarity.color());
            g.text(Ui.BODY, rarity.name(), statsX + 7, y, 4.2f, total > 0 ? Ui.TEXT : Ui.DISABLED);
            g.right(Ui.BODY, owned + " / " + total, statsRight - 30, y, 4.2f, total > 0 && owned == total ? GREEN
                    : Ui.MUTED);
            g.right(Ui.BODY, total > 0 ? Math.round(rarity.chance()) + " %" : "-", statsRight, y, 4.2f, Ui.MUTED);
        }
    }

    private void drawFilters(UiGraphics g, Paint p, double mouseX, double mouseY) {
        for (int index = 0; index < FILTERS.length; index++) {
            int x = X + 6 + index * (FILTER_W + 4);
            boolean active = filter == index;
            boolean hovered = inside(mouseX, mouseY, x, FILTER_Y, FILTER_W, 11);
            p.framed(x, FILTER_Y, FILTER_W, 11, 5.5f, active ? Ui.Theme.RED_D : hovered ? Ui.Theme.CARD_HOVER
                    : 0xFF1A1B20, active ? Ui.Theme.RED : 0xFF2C2E35, 1);
            String label = FILTERS[index] + "  " + count(index);
            g.centered(Ui.WIDE, label, x + FILTER_W / 2.0f, FILTER_Y + 3.4f, 3.9f,
                    active ? Ui.WHITE : hovered ? Ui.TEXT : Ui.MUTED);
        }
        int missing = 0;
        for (Gallery.Card card : gallery.cards()) {
            if (card.owned() && !GalleryMedia.present(GalleryMedia.thumb(card.id()))) {
                missing++;
            }
        }
        if (missing > 0) {
            g.right(Ui.BODY, missing + (missing > 1 ? " cartes sans fichier" : " carte sans fichier")
                    + " : le pack de la galerie manque", X + W - 6, FILTER_Y + 3, 4.0f, 0xFFE0A15F);
        } else if (!gallery.cards().isEmpty()) {
            g.right(Ui.BODY, "Clic : voir   Clic droit : fabriquer", X + W - 6, FILTER_Y + 3, 4.0f,
                    Ui.DISABLED);
        }
    }

    private void drawGrid(UiGraphics g, Paint p, double mouseX, double mouseY, long now) {
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
        if (gallery.cards().isEmpty()) {
            float cx = X + W / 2.0f;
            g.centered(Ui.BOLD, "La galerie attend ses images", cx, GRID_Y + 46, 7.0f, Ui.Theme.TEXT);
            g.centered(Ui.BODY, "Les images et les videos a collectionner arrivent bientot.", cx, GRID_Y + 60,
                    4.6f, Ui.MUTED);
            g.centered(Ui.BODY, "Elles sortiront des pochettes, payees en ClicCoins ou offertes.", cx, GRID_Y + 68,
                    4.6f, Ui.MUTED);
            return;
        }
        List<Gallery.Card> cards = visible();
        if (cards.isEmpty()) {
            g.centered(Ui.BODY, filter == 2 ? "Pas encore de video dans la galerie" : "Pas encore d'image",
                    X + W / 2.0f, GRID_Y + 50, 4.8f, Ui.DISABLED);
            return;
        }
        g.scissor(X, GRID_Y - 3, W, GRID_BOTTOM - GRID_Y + 4);
        for (int index = 0; index < cards.size(); index++) {
            Gallery.Card card = cards.get(index);
            float x = GRID_X + (index % COLUMNS) * (CARD_W + CARD_GAP);
            float y = GRID_Y + (index / COLUMNS) * (CARD_H + CARD_GAP) - scroll;
            if (y + CARD_H < GRID_Y - 3 || y > GRID_BOTTOM) {
                continue;
            }
            boolean hovered = inside(mouseX, mouseY, x, y, CARD_W, CARD_H) && mouseY >= GRID_Y - 3
                    && mouseY < GRID_BOTTOM;
            card(g, p, card, x, y - (hovered ? 1.0f : 0.0f), CARD_W, CARD_H, hovered ? 1.0f : 0.0f,
                    armed.equals(card.id()) && now - armedAt < ARM_MS, now);
        }
        g.endScissor();
        float max = maxScroll();
        if (max > 0) {
            float track = GRID_BOTTOM - GRID_Y;
            int rows = (cards.size() + COLUMNS - 1) / COLUMNS;
            float thumb = Math.max(12, track * track / (rows * (CARD_H + CARD_GAP)));
            p.round(X + W - 4, GRID_Y, 1.5f, track, 0.75f, 0xFF24262A);
            p.round(X + W - 4, GRID_Y + (track - thumb) * scroll / max, 1.5f, thumb, 0.75f, 0xFF5A5D64);
        }
    }

    /** Une carte : sa vignette (ou sa mosaique si on ne l'a pas), son nom, le cadre de sa rarete. */
    private void card(UiGraphics g, Paint p, Gallery.Card card, float x, float y, float w, float h, float hover,
                      boolean armedCard, long now) {
        int color = gallery.rarity(card).color();
        boolean owned = card.owned();
        Identifier thumb = GalleryMedia.thumb(card.id());
        Identifier teaser = GalleryMedia.teaser(card.id());
        if (hover > 0.0f || armedCard) {
            p.glow(x + w / 2, y + h / 2, w * 0.95f, Paint.alpha(armedCard ? GOLD : color, 0.4f));
        }
        p.round(x, y, w, h, 3.0f, owned ? 0xFF101114 : 0xFF0C0D10);
        boolean pictured = false;
        if (owned && GalleryMedia.present(thumb)) {
            p.image(thumb, x, y, w, h, 0.0f, 0.0f, 1, 1, 1, 1, 0xFFFFFFFF);
            pictured = true;
        } else if (!owned && GalleryMedia.present(teaser)) {
            p.image(teaser, x, y, w, h, 0.0f, 0.0f, 1, 1, 1, 1, 0xFF6E6E7A);
        }
        if (!owned) {
            g.centered(Ui.BOLD, "?", x + w / 2 + 0.3f, y + h / 2 - 10, 15.0f, Paint.alpha(Ui.WHITE, 0.55f));
        } else if (!pictured) {
            g.centered(Ui.BOLD, "!", x + w / 2, y + h / 2 - 10, 13.0f, 0xFFE0A15F);
            g.centered(Ui.BODY, "sans fichier", x + w / 2, y + h / 2 + 4, 3.4f, Ui.MUTED);
        }
        // Le nom, sur un bandeau qui assombrit le bas de l'image.
        p.gradient(x, y + h - 15, w, 15, 0x00000000, 0xD8000000);
        g.centered(Ui.BOLD, g.fit(Ui.BOLD, card.title(), 3.7f, w - 4), x + w / 2, y + h - 8.2f, 3.7f,
                owned ? Ui.WHITE : 0xFF8B8E95);
        if (card.video()) {
            p.dot(x + 6.5f, y + 6.5f, 4.3f, 0xC8000000);
            p.image(GalleryMedia.triangle(true), x + 4.0f, y + 4.0f, 5.5f, 5.0f, 0.0f, 0.0f, 1, 1, 1, 1,
                    owned ? 0xFFFFFFFF : 0xFF8B8E95);
        }
        int border = armedCard ? Paint.mix(GOLD, 0xFFFFFFFF, 0.5f + 0.5f * (float) Math.sin(now / 120.0d))
                : owned ? color : Paint.alpha(color, 0.55f);
        p.outline(x, y, w, h, 3.0f, border, hover > 0.5f || armedCard ? 2 : 1);
    }

    /** Le dos d'une carte : un degrade, un cadre, une piece au milieu. */
    private static void cardBack(UiGraphics g, Paint p, float x, float y, float w, float h, long now, int accent) {
        p.roundGradient(x, y, w, h, Math.max(2.0f, w / 12), Paint.mix(accent, 0xFF1B1030, 0.35f), 0xFF14101E);
        p.outline(x + w * 0.08f, y + w * 0.08f, w * 0.84f, h - w * 0.16f, Math.max(1.5f, w / 16),
                Paint.alpha(GOLD, 0.7f), 1);
        float coin = w * 0.46f;
        float shine = 0.5f + 0.5f * (float) Math.sin(now / 500.0d);
        p.glow(x + w / 2, y + h / 2, coin * 1.1f, Paint.alpha(GOLD, 0.15f + 0.15f * shine));
        g.paint().image(Identifier.fromNamespaceAndPath(DoHy.MOD_ID, "textures/gui/clicker/coin.png"),
                x + (w - coin) / 2, y + (h - coin) / 2, coin, coin, 0.0f, 0.0f, 1, 1, 1, 1, 0xFFFFFFFF);
    }

    /** Un petit losange : l'eclat. Des bandes de plus en plus larges jusqu'au milieu, puis l'inverse. */
    private static void diamond(Paint p, float cx, float cy, float r, int color) {
        int bands = 6;
        float band = r / bands;
        for (int step = 0; step < bands; step++) {
            float half = r * (step + 0.5f) / bands;
            p.rect(cx - half, cy - r + step * band, half * 2, band + 0.05f, color);
            p.rect(cx - half, cy + r - (step + 1) * band, half * 2, band + 0.05f, color);
        }
    }

    // -- Les fenetres par-dessus -----------------------------------------------

    void drawOverlay(UiGraphics g, double mouseX, double mouseY, long now, double points) {
        if (reveal != null) {
            drawReveal(g, mouseX, mouseY, now, points);
        } else if (viewing != null) {
            drawViewer(g, mouseX, mouseY);
        }
    }

    /** La carte sortie : le dos grandit, se retourne, et la carte apparait dans la couleur de sa rarete. */
    private void drawReveal(UiGraphics g, double mouseX, double mouseY, long now, double points) {
        Paint p = g.paint();
        Gallery.Card card = gallery.card(reveal.id());
        if (card == null) {
            reveal = null;
            return;
        }
        Gallery.Rarity rarity = gallery.rarity(card);
        float t = (now - revealAt) / 1000.0f;
        p.round(0, 0, SCREEN_W, SCREEN_H, 7.3f, Paint.alpha(0xF00A0A0D, Math.min(1.0f, t / 0.15f)));
        float cx = SCREEN_W / 2.0f;
        float cy = 112.0f;
        float grow = Math.min(1.0f, t / 0.25f);
        float scale = 0.6f + 0.4f * (1.0f - (1.0f - grow) * (1.0f - grow));
        float flip = Math.max(0.0f, Math.min(1.0f, (t - 0.35f) / 0.35f));
        boolean front = flip >= 0.5f;
        if (front && !flipSounded) {
            flipSounded = true;
            sound(card.rarity());
        }
        float squash = Math.abs((float) Math.cos(Math.PI * flip));
        float w = REVEAL_W * scale * Math.max(0.02f, squash);
        float h = REVEAL_H * scale;
        float x = cx - w / 2;
        float y = cy - h / 2;
        if (front) {
            float glow = Math.min(1.0f, (t - 0.52f) / 0.3f);
            float pulse = 0.5f + 0.5f * (float) Math.sin(now / 300.0d);
            p.glow(cx, cy, 90.0f + 10.0f * pulse, Paint.alpha(rarity.color(), 0.35f * Math.max(0.0f, glow)));
            card(g, p, card.owned() ? card : new Gallery.Card(card.id(), card.title(), card.rarity(), card.video(),
                    true, card.width(), card.height(), card.seconds(), card.sound()), x, y, w, h, 0.0f, false, now);
            p.outline(x - 1, y - 1, w + 2, h + 2, 4.0f, rarity.color(), 2);
        } else {
            cardBack(g, p, x, y, w, h, now, rarity.color());
        }
        if (t < 0.75f) {
            return;
        }
        float alpha = Math.min(1.0f, (t - 0.75f) / 0.25f);
        float textY = cy + REVEAL_H / 2.0f + 8;
        g.centered(Ui.BOLD, card.title(), cx, textY, 8.0f, Paint.alpha(Ui.WHITE, alpha));
        g.centered(Ui.WIDE, rarity.name().toUpperCase(Locale.ROOT)
                + (!card.video() ? "" : card.sound() ? "  -  VIDEO" : "  -  ANIMATION"), cx,
                textY + 11, 4.6f, Paint.alpha(rarity.color(), alpha));
        String status;
        int statusColor;
        if (reveal.crafted()) {
            status = "FABRIQUEE  -" + reveal.shards() + " ECLATS";
            statusColor = SHARD;
        } else if (reveal.fresh()) {
            status = "NOUVELLE CARTE !";
            statusColor = GREEN;
        } else {
            status = "DOUBLON  +" + reveal.shards() + (reveal.shards() > 1 ? " ECLATS" : " ECLAT");
            statusColor = GOLD;
        }
        g.centered(Ui.WIDE, status, cx, textY + 19, 4.8f, Paint.alpha(statusColor, alpha));

        // Les boutons : voir la carte, en ouvrir une autre, fermer.
        boolean again = canOpen(points);
        List<RevealButton> buttons = revealButtons(again);
        for (RevealButton button : buttons) {
            boolean hovered = inside(mouseX, mouseY, button.x(), button.y(), button.w(), 14);
            p.framed(button.x(), button.y(), button.w(), 14, 4.0f, hovered ? Ui.Theme.CARD_HOVER : 0xFF1A1B20,
                    hovered ? button.color() : 0xFF34363C, 1);
            g.centered(Ui.WIDE, button.label(), button.x() + button.w() / 2.0f, button.y() + 4.8f, 4.2f,
                    Paint.alpha(hovered ? Ui.WHITE : button.color(), alpha));
        }
    }

    private record RevealButton(String key, String label, int x, int y, int w, int color) {
    }

    private List<RevealButton> revealButtons(boolean again) {
        List<RevealButton> buttons = new ArrayList<>();
        buttons.add(new RevealButton("view", "VOIR", 0, 0, 44, Ui.WHITE));
        if (again) {
            String label = gallery.free() > 0 ? "ENCORE (OFFERTE)"
                    : "ENCORE  " + ClickerFormat.compact(gallery.price());
            buttons.add(new RevealButton("again", label, 0, 0, 78, GREEN));
        }
        buttons.add(new RevealButton("close", "FERMER", 0, 0, 48, Ui.MUTED));
        int total = -6;
        for (RevealButton button : buttons) {
            total += button.w() + 6;
        }
        int x = SCREEN_W / 2 - total / 2;
        List<RevealButton> placed = new ArrayList<>();
        for (RevealButton button : buttons) {
            placed.add(new RevealButton(button.key(), button.label(), x, 236, button.w(), button.color()));
            x += button.w() + 6;
        }
        return placed;
    }

    /** Le son de la carte qui apparait : plus la rarete est haute, plus il sonne. */
    private static void sound(int rarity) {
        var manager = Minecraft.getInstance().getSoundManager();
        if (rarity >= 3) {
            manager.play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f));
        } else if (rarity == 2) {
            manager.play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.2f));
        } else {
            manager.play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, rarity == 1 ? 1.4f : 1.0f));
        }
    }

    /** La visionneuse : l'image en grand, ou la video et ses commandes. */
    private void drawViewer(UiGraphics g, double mouseX, double mouseY) {
        Paint p = g.paint();
        Gallery.Card card = gallery.card(viewing);
        if (card == null) {
            closeViewer();
            return;
        }
        Gallery.Rarity rarity = gallery.rarity(card);
        p.round(0, 0, SCREEN_W, SCREEN_H, 7.3f, 0xFF0A0A0D);
        g.text(Ui.BOLD, card.title(), VIEW_X + 2, 9, 8.0f, Ui.WHITE);
        float after = VIEW_X + 2 + g.width(Ui.BOLD, card.title(), 8.0f) + 6;
        float pill = g.width(Ui.WIDE, rarity.name().toUpperCase(Locale.ROOT), 4.0f) + 8;
        p.framed(after, 10, pill, 9, 4.5f, Paint.alpha(rarity.color(), 0.25f), rarity.color(), 1);
        g.centered(Ui.WIDE, rarity.name().toUpperCase(Locale.ROOT), after + pill / 2, 12.6f, 4.0f, Ui.WHITE);
        List<Gallery.Card> owned = ownedVisible();
        int index = owned.indexOf(card);
        if (index >= 0) {
            g.right(Ui.BODY, (index + 1) + " / " + owned.size(), SCREEN_W - 32, 11, 4.6f, Ui.MUTED);
        }
        boolean closeHovered = inside(mouseX, mouseY, SCREEN_W - 24, 6, 16, 16);
        p.framed(SCREEN_W - 24, 6, 16, 16, 4.0f, closeHovered ? Ui.Theme.RED_D : 0xFF1A1B20,
                closeHovered ? Ui.Theme.RED : 0xFF34363C, 1);
        p.cross(SCREEN_W - 16, 14, 6.0f, Ui.WHITE);

        p.round(VIEW_X, VIEW_Y, VIEW_W, VIEW_H, 4.0f, 0xFF050506);
        if (card.video()) {
            drawVideo(g, p, card, mouseX, mouseY);
        } else {
            Identifier image = GalleryMedia.image(card.id());
            if (GalleryMedia.present(image)) {
                float[] box = fit(card.width(), card.height());
                p.image(image, box[0], box[1], box[2], box[3], 0.0f, 0.0f, 1, 1, 1, 1, 0xFFFFFFFF);
            } else {
                missing(g);
            }
            g.text(Ui.BODY, "Image  " + card.width() + " x " + card.height(), VIEW_X + 2, VIEW_Y + VIEW_H + 9, 4.4f,
                    Ui.MUTED);
        }

        // Precedente et suivante, parmi les cartes que l'on a.
        if (owned.size() > 1) {
            for (int side = 0; side < 2; side++) {
                float cx = side == 0 ? VIEW_X + 14 : VIEW_X + VIEW_W - 14;
                float cy = VIEW_Y + VIEW_H / 2.0f;
                boolean hovered = inside(mouseX, mouseY, cx - 10, cy - 10, 20, 20);
                p.dot(cx, cy, 9.0f, hovered ? 0xE0303238 : 0x90000000);
                p.image(GalleryMedia.triangle(side == 1), cx - 4.0f + (side == 1 ? 1.0f : -1.0f), cy - 4.5f, 8.0f, 9.0f,
                        0.0f, 0.0f, 1, 1, 1, 1, hovered ? Ui.WHITE : 0xFFC8C8D0);
            }
        }
    }

    private void drawVideo(UiGraphics g, Paint p, Gallery.Card card, double mouseX, double mouseY) {
        if (video == null) {
            video = GalleryVideo.open(card.id(), !card.sound());
        }
        Identifier frame = video.texture();
        if (frame != null) {
            float[] box = fit(video.width(), video.height());
            p.image(frame, box[0], box[1], box[2], box[3], 0.0f, 0.0f, 1, 1, 1, 1, 0xFFFFFFFF);
        } else if (video.loading()) {
            g.centered(Ui.BODY, "Chargement...", VIEW_X + VIEW_W / 2.0f, VIEW_Y + VIEW_H / 2.0f - 2, 5.0f, Ui.MUTED);
        } else {
            missing(g);
        }
        if (!video.error().isEmpty()) {
            return;
        }
        // Les commandes : lire ou arreter, le temps, la barre, le son.
        float y = VIEW_Y + VIEW_H + 6;
        boolean playHovered = inside(mouseX, mouseY, VIEW_X, y, 16, 16);
        p.framed(VIEW_X, y, 16, 16, 4.0f, playHovered ? Ui.Theme.CARD_HOVER : 0xFF1A1B20,
                playHovered ? Ui.Theme.RED : 0xFF34363C, 1);
        if (video.playing()) {
            p.round(VIEW_X + 5, y + 5, 6, 6, 1.0f, Ui.WHITE);
        } else {
            p.image(GalleryMedia.triangle(true), VIEW_X + 4.5f, y + 4, 8, 8, 0.0f, 0.0f, 1, 1, 1, 1, Ui.WHITE);
        }
        String time = clock(video.position()) + " / " + clock(video.seconds());
        g.text(Ui.BODY, time, VIEW_X + 22, y + 5.5f, 4.6f, Ui.TEXT);
        float barX = VIEW_X + 70;
        float barW = VIEW_W - 70 - 52;
        p.round(barX, y + 7, barW, 2.0f, 1.0f, 0xFF2A2C31);
        float progress = video.seconds() <= 0 ? 0 : video.position() / video.seconds();
        p.round(barX, y + 7, barW * Math.min(1.0f, progress), 2.0f, 1.0f, Ui.Theme.RED);
        if (card.sound()) {
            boolean soundHovered = inside(mouseX, mouseY, VIEW_X + VIEW_W - 46, y, 46, 16);
            p.framed(VIEW_X + VIEW_W - 46, y, 46, 16, 4.0f, soundHovered ? Ui.Theme.CARD_HOVER : 0xFF1A1B20,
                    soundHovered ? Ui.Theme.RED : 0xFF34363C, 1);
            g.centered(Ui.WIDE, video.muted() ? "SON COUPE" : "SON", VIEW_X + VIEW_W - 23, y + 5.8f, 4.0f,
                    video.muted() ? Ui.MUTED : Ui.WHITE);
        } else {
            g.right(Ui.BODY, "en boucle, sans son", VIEW_X + VIEW_W, y + 5.5f, 4.4f, Ui.DISABLED);
        }
    }

    private static void missing(UiGraphics g) {
        float cx = VIEW_X + VIEW_W / 2.0f;
        float cy = VIEW_Y + VIEW_H / 2.0f;
        g.centered(Ui.BOLD, "Le fichier de cette carte n'est pas sur ce PC", cx, cy - 10, 6.0f, 0xFFE0A15F);
        g.centered(Ui.BODY, "Mets le pack de la galerie dans le dossier " + GalleryPacks.FOLDER + " du jeu,", cx,
                cy + 2, 4.6f, Ui.MUTED);
        g.centered(Ui.BODY, "puis relance le jeu (ou F3 + T).", cx, cy + 10, 4.6f, Ui.MUTED);
    }

    /** Le cadre d'une image de ces dimensions dans la visionneuse, sans la deformer : x, y, largeur, hauteur. */
    private static float[] fit(int width, int height) {
        float ratio = Math.max(1, width) / (float) Math.max(1, height);
        float w = VIEW_W;
        float h = w / ratio;
        if (h > VIEW_H) {
            h = VIEW_H;
            w = h * ratio;
        }
        return new float[]{VIEW_X + (VIEW_W - w) / 2, VIEW_Y + (VIEW_H - h) / 2, w, h};
    }

    /** « 1:05 » ; sous dix secondes, au dixieme : « 3,8 s » (un GIF dure souvent moins d'une seconde). */
    private static String clock(float seconds) {
        if (seconds < 10.0f) {
            return String.format(Locale.ROOT, "%.1f s", Math.max(0.0f, seconds)).replace('.', ',');
        }
        int total = (int) seconds;
        return total / 60 + ":" + String.format(Locale.ROOT, "%02d", total % 60);
    }

    private List<Gallery.Card> ownedVisible() {
        List<Gallery.Card> owned = new ArrayList<>();
        for (Gallery.Card card : visible()) {
            if (card.owned()) {
                owned.add(card);
            }
        }
        if (viewing != null && owned.stream().noneMatch(card -> card.id().equals(viewing))) {
            // Ouverte depuis la carte sortie d'une pochette, hors du filtre : la galerie entiere.
            owned.clear();
            for (Gallery.Card card : gallery.cards()) {
                if (card.owned()) {
                    owned.add(card);
                }
            }
        }
        return owned;
    }

    private void openViewer(String id) {
        closeViewer();
        viewing = id;
        Gallery.Card card = gallery.card(id);
        if (card != null && card.video()) {
            // Une video sans son (un GIF anime) tourne en boucle.
            video = GalleryVideo.open(id, !card.sound());
            video.play();
        }
    }

    private void closeViewer() {
        viewing = null;
        if (video != null) {
            video.close();
            video = null;
        }
    }

    /** La video ouverte dans la visionneuse, pour les essais. */
    GalleryVideo video() {
        return video;
    }

    private void step(int direction) {
        List<Gallery.Card> owned = ownedVisible();
        if (owned.size() < 2) {
            return;
        }
        int index = Math.max(0, owned.indexOf(gallery.card(viewing)));
        openViewer(owned.get(Math.floorMod(index + direction, owned.size())).id());
        UiScreen.click(1.1f);
    }

    // -- Bulles ----------------------------------------------------------------

    void drawForeground(UiGraphics g, double mouseX, double mouseY, double points) {
        if (overlay()) {
            return;
        }
        if (inside(mouseX, mouseY, OPEN_X, OPEN_Y, OPEN_W, OPEN_H)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Ouvrir une pochette").withColor(0xFFFF55));
            if (gallery.cards().isEmpty()) {
                lines.add(Component.literal("La galerie n'a pas encore de carte").withColor(0xAAAAAA));
            } else {
                lines.add(Component.literal(gallery.free() > 0 ? "Offerte" : "Prix : "
                        + ClickerFormat.compact(gallery.price()) + " ClicCoins").withColor(0xAAAAAA));
                lines.add(Component.literal("Dix minutes de production, jamais moins de 5 K").withColor(0x8B8E95));
                for (Gallery.Rarity rarity : gallery.rarities()) {
                    if (rarity.chance() > 0) {
                        lines.add(Component.literal(rarity.name() + " : " + Math.round(rarity.chance()) + " %")
                                .withColor(rarity.color() & 0xFFFFFF));
                    }
                }
                lines.add(Component.literal("Un doublon rend des eclats").withColor(0x8B8E95));
                if (!canOpen(points)) {
                    lines.add(Component.literal("Pas assez de ClicCoins").withColor(0xE0705F));
                }
            }
            g.tooltip(lines);
            return;
        }
        Gallery.Card card = cardAt(mouseX, mouseY);
        if (card == null) {
            return;
        }
        Gallery.Rarity rarity = gallery.rarity(card);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(card.title()).withColor(0xFFFFFF));
        lines.add(Component.literal(rarity.name() + (!card.video() ? "  -  image" : card.sound()
                ? "  -  video de " + clock(card.seconds()) + ", avec son" : "  -  animation en boucle"))
                .withColor(rarity.color() & 0xFFFFFF));
        if (card.owned()) {
            lines.add(Component.literal("Clic : voir en grand").withColor(0xAAAAAA));
        } else {
            lines.add(Component.literal("A trouver dans les pochettes").withColor(0xAAAAAA));
            boolean enough = gallery.shards() >= rarity.craft();
            lines.add(Component.literal("Ou la fabriquer : " + rarity.craft() + " eclats (tu en as " + gallery.shards()
                    + ")").withColor(enough ? 0xC38BFF : 0x8B8E95));
            if (enough) {
                lines.add(Component.literal(armed.equals(card.id()) && System.currentTimeMillis() - armedAt < ARM_MS
                        ? "Clic droit encore pour confirmer" : "Clic droit : fabriquer").withColor(0xC38BFF));
            }
        }
        g.tooltip(lines);
    }

    private Gallery.Card cardAt(double mouseX, double mouseY) {
        if (mouseY < GRID_Y - 3 || mouseY >= GRID_BOTTOM || mouseX < X || mouseX >= X + W) {
            return null;
        }
        List<Gallery.Card> cards = visible();
        for (int index = 0; index < cards.size(); index++) {
            float x = GRID_X + (index % COLUMNS) * (CARD_W + CARD_GAP);
            float y = GRID_Y + (index / COLUMNS) * (CARD_H + CARD_GAP) - scroll;
            if (inside(mouseX, mouseY, x, y, CARD_W, CARD_H)) {
                return cards.get(index);
            }
        }
        return null;
    }

    // -- Entrees ---------------------------------------------------------------

    /** Un clic : {@code true} s'il est pris par la galerie (toujours, quand une fenetre est ouverte). */
    boolean mouseClicked(double x, double y, int button, double points) {
        long now = System.currentTimeMillis();
        if (reveal != null) {
            if (now - revealAt < 750L) {
                return true;
            }
            for (RevealButton choice : revealButtons(canOpen(points))) {
                if (inside(x, y, choice.x(), choice.y(), choice.w(), 14)) {
                    UiScreen.click(1.0f);
                    String id = reveal.id();
                    reveal = null;
                    switch (choice.key()) {
                        case "view" -> openViewer(id);
                        case "again" -> openPack();
                        default -> {
                        }
                    }
                    return true;
                }
            }
            return true;
        }
        if (viewing != null) {
            Gallery.Card card = gallery.card(viewing);
            if (inside(x, y, SCREEN_W - 24, 6, 16, 16) || button == 1) {
                UiScreen.click(0.9f);
                closeViewer();
                return true;
            }
            if (ownedVisible().size() > 1) {
                float cy = VIEW_Y + VIEW_H / 2.0f;
                if (inside(x, y, VIEW_X + 4, cy - 10, 20, 20)) {
                    step(-1);
                    return true;
                }
                if (inside(x, y, VIEW_X + VIEW_W - 24, cy - 10, 20, 20)) {
                    step(1);
                    return true;
                }
            }
            if (card != null && card.video() && video != null) {
                float controls = VIEW_Y + VIEW_H + 6;
                if (inside(x, y, VIEW_X, controls, 16, 16)
                        || inside(x, y, VIEW_X, VIEW_Y, VIEW_W, VIEW_H)) {
                    UiScreen.click(1.0f);
                    if (video.playing()) {
                        video.stop();
                    } else {
                        video.play();
                    }
                    return true;
                }
                if (card.sound() && inside(x, y, VIEW_X + VIEW_W - 46, controls, 46, 16)) {
                    UiScreen.click(1.0f);
                    video.toggleMute();
                    return true;
                }
            }
            return true;
        }
        if (x < X || x >= X + W || y < TOP || y >= BOTTOM) {
            return false;
        }
        if (button == 0 && inside(x, y, OPEN_X, OPEN_Y, OPEN_W, OPEN_H)) {
            if (canOpen(points)) {
                openPack();
            }
            return true;
        }
        for (int index = 0; index < FILTERS.length; index++) {
            if (button == 0 && inside(x, y, X + 6 + index * (FILTER_W + 4), FILTER_Y, FILTER_W, 11)) {
                if (filter != index) {
                    filter = index;
                    scroll = 0;
                    UiScreen.click(1.1f);
                }
                return true;
            }
        }
        Gallery.Card card = cardAt(x, y);
        if (card != null) {
            if (button == 0 && card.owned()) {
                UiScreen.click(1.0f);
                openViewer(card.id());
            } else if (button == 1 && !card.owned() && gallery.shards() >= gallery.rarity(card).craft()) {
                if (armed.equals(card.id()) && now - armedAt < ARM_MS) {
                    armed = "";
                    flush.run();
                    UiClient.send(ClickerView.ID, "gallery_craft", card.id(), 0);
                } else {
                    // Fabriquer se confirme d'un second clic droit, comme un achat du Clic Shop.
                    armed = card.id();
                    armedAt = now;
                    UiScreen.click(1.3f);
                }
            }
        }
        return true;
    }

    private void openPack() {
        flush.run();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0f));
        UiClient.send(ClickerView.ID, "gallery_pack", "", 0);
    }

    boolean mouseScrolled(double x, double y, double amount) {
        if (overlay()) {
            return true;
        }
        if (x >= X && x < X + W && y >= GRID_Y - 3 && y < GRID_BOTTOM) {
            scroll = (float) Math.max(0, Math.min(maxScroll(), scroll - amount * (CARD_H + CARD_GAP)));
            return true;
        }
        return false;
    }

    /** Echap ferme la fenetre ouverte ; les fleches passent d'une carte a l'autre. */
    boolean keyPressed(int key) {
        if (reveal != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE) {
                reveal = null;
                return true;
            }
            return false;
        }
        if (viewing != null) {
            switch (key) {
                case GLFW.GLFW_KEY_ESCAPE -> closeViewer();
                case GLFW.GLFW_KEY_LEFT -> step(-1);
                case GLFW.GLFW_KEY_RIGHT -> step(1);
                case GLFW.GLFW_KEY_SPACE -> {
                    if (video != null) {
                        if (video.playing()) {
                            video.stop();
                        } else {
                            video.play();
                        }
                    }
                }
                default -> {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    // -- Pour les essais -------------------------------------------------------

    /** Ouvre la visionneuse sur une carte, comme un clic dessus. */
    void view(String id) {
        openViewer(id);
    }

    boolean revealing() {
        return reveal != null;
    }

    private static boolean inside(double x, double y, float left, float top, float width, float height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }
}
