package fr.atraxterra.dohy.client.ui.shell;

import fr.atraxterra.dohy.client.ui.Anim;
import fr.atraxterra.dohy.client.ui.Paint;
import fr.atraxterra.dohy.client.ui.Ui;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.client.ui.UiGraphics;
import fr.atraxterra.dohy.client.ui.UiScreen;
import fr.atraxterra.dohy.ui.view.MenuView;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * La coque des menus : la fenetre, la barre laterale (des rubriques, et les pages de la
 * rubrique ouverte), le fil d'Ariane, le titre, les chiffres et la rangee d'onglets.
 *
 * <p>Une rangee dont chaque onglet mene a une page de la rubrique (le commerce, la
 * nation) monte dans la barre : elle y est deja, en liste, avec ses compteurs. La rangee
 * en haut de la page ne sert plus qu'aux filtres (categories, ailes, metiers).
 *
 * <p>Les cotes sont celles des maquettes validees, divisees par trois : la maquette
 * fait 1920 x 1080 points et la fenetre 1824 x 1000, soit 608 x 334 unites. A
 * l'echelle d'interface 3 d'un ecran 1080p, une unite vaut trois pixels.
 *
 * <p>Une vue sans entree de navigation (une machine, un enclos) s'ouvre en panneau :
 * meme style, sans barre laterale.
 */
public final class Shell {

    public static final int WIDTH = 608;
    public static final int HEIGHT = 334;
    public static final float RADIUS = 7.3f;
    public static final float SIDE = 106.0f;
    private static final float PANEL_LEFT = 60.0f;
    private static final float PANEL_WIDTH = 488.0f;
    private static final float TOP = 9.0f;
    private static final float SECTION_HEIGHT = 13.3f;
    private static final float PAGE_HEIGHT = 10.4f;
    private static final float SECTION_GAP = 1.4f;
    /** Sous les pages de la rubrique ouverte, avant la rubrique suivante. */
    private static final float PAGES_BOTTOM = 2.7f;
    private static final float CLOSE = 17.3f;

    private final Identifier view;
    /** La page de la vue d'apres son nom ; {@code null} pour un panneau (machine, enclos). */
    private final Nav.Item base;
    private final Nav.Section section;
    /** La page allumee : celle de l'onglet allume quand la rangee est montee dans la barre. */
    private Nav.Item active;
    /** Les onglets montes dans la barre, par action ({@code tab:chemin}) ; vide si la rangee reste. */
    private Map<String, MenuView.Tab> lifted = Map.of();
    private String title;
    private String subtitle;
    private List<MenuView.Stat> stats;
    private List<MenuView.Tab> tabs;
    private boolean back;
    private final Map<String, Anim.Value> hovers = new HashMap<>();
    private final Anim.Value closeHover = new Anim.Value(0.0f, 14.0f);
    private final List<Hit> hits = new ArrayList<>();

    /** Une zone cliquable dessinee a cette image : l'action qu'elle declenche. */
    private record Hit(float x, float y, float width, float height, Runnable action) {
        boolean contains(double mouseX, double mouseY) {
            return mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
        }
    }

    public Shell(Identifier view) {
        this.view = view;
        this.base = Nav.of(view);
        this.section = base == null ? null : Nav.sectionOf(base);
        this.active = base;
    }

    /** Le contenu de l'en-tete, a chaque nouvelle vue. */
    public void header(String title, String subtitle, List<MenuView.Stat> stats, List<MenuView.Tab> tabs,
                       boolean back) {
        this.title = title;
        this.subtitle = subtitle;
        this.stats = stats;
        this.lifted = lift(tabs);
        this.tabs = lifted.isEmpty() ? tabs : List.of();
        this.back = back;
        this.active = base;
        for (MenuView.Tab tab : lifted.values()) {
            if (tab.active()) {
                active = Nav.byTab(section, tab.action());
            }
        }
    }

    /**
     * La rangee montee dans la barre : quand chacun de ses onglets mene a une page de la
     * rubrique, la barre la montre deja. Une rangee de filtres reste en haut de la page.
     */
    private Map<String, MenuView.Tab> lift(List<MenuView.Tab> row) {
        if (section == null || row == null || row.isEmpty()) {
            return Map.of();
        }
        Map<String, MenuView.Tab> out = new LinkedHashMap<>();
        for (MenuView.Tab tab : row) {
            if (Nav.byTab(section, tab.action()) == null) {
                return Map.of();
            }
            out.put(tab.action(), tab);
        }
        return out;
    }

    public boolean hasSidebar() {
        return section != null;
    }

    /** Le joueur a-t-il une nation ? Le serveur le dit ; les onglets de la nation aussi. */
    private boolean member() {
        if (Nav.flag("nation")) {
            return true;
        }
        for (String action : lifted.keySet()) {
            Nav.Item item = Nav.byTab(section, action);
            if (item != null && item.nation()) {
                return true;
            }
        }
        return false;
    }

    // -- Geometrie -------------------------------------------------------------------

    public float windowLeft() {
        return hasSidebar() ? 0.0f : PANEL_LEFT;
    }

    public float windowWidth() {
        return hasSidebar() ? WIDTH : PANEL_WIDTH;
    }

    public float mainLeft() {
        return hasSidebar() ? SIDE + 14.7f : PANEL_LEFT + 14.7f;
    }

    public float mainRight() {
        return windowLeft() + windowWidth() - 13.3f;
    }

    private float titleBottom() {
        float y = TOP + (crumbs().isEmpty() ? 0.0f : 8.3f) + 19.3f;
        if (subtitle != null && !subtitle.isEmpty()) {
            y += 8.6f;
        }
        return y;
    }

    /** Le haut de la zone de contenu, sous le titre et les onglets. */
    public float contentTop() {
        float y = titleBottom() + 7.3f;
        if (tabs != null && !tabs.isEmpty()) {
            y += 19.3f + 7.3f;
        }
        return y;
    }

    // -- Dessin ------------------------------------------------------------------------

    /**
     * La fenetre, la barre laterale et l'en-tete. {@code lift} decale tout vers le bas
     * (animation d'ouverture).
     */
    public void draw(UiGraphics g, Paint p, double mouseX, double mouseY) {
        hits.clear();
        float left = windowLeft();
        float width = windowWidth();
        p.shadow(left + 4, 8, width - 8, HEIGHT - 8, 22, Paint.alpha(Ui.Theme.SHADOW, 0.55f));
        p.framed(left, 0, width, HEIGHT, RADIUS, Ui.Theme.BG2, 0xFF2C2E33, 1);
        // Une lueur rouge tres douce en haut a gauche : la signature Berskar.
        g.scissor(Math.round(left), 0, Math.round(width), HEIGHT);
        p.glow(left + (hasSidebar() ? SIDE : 0) + 30, 0, 120, Paint.alpha(Ui.Theme.RED, 0.06f));
        g.endScissor();
        if (hasSidebar()) {
            sidebar(g, p, mouseX, mouseY);
        }
        header(g, p, mouseX, mouseY);
    }

    private void sidebar(UiGraphics g, Paint p, double mouseX, double mouseY) {
        // Le fond de la barre epouse les coins gauches de la fenetre.
        p.round(1, 1, SIDE + RADIUS, HEIGHT - 2, RADIUS - 0.33f, Ui.Theme.SIDEBAR);
        p.rect(SIDE, 1, RADIUS + 1, HEIGHT - 2, Ui.Theme.BG2);
        p.rect(SIDE - 0.34f, 1, 0.34f, HEIGHT - 2, 0xFF26282C);
        g.textShaded(Ui.TITLE, "BERSKAR", 9.3f, 8.5f, 13.3f, Ui.Theme.RED, Ui.Theme.RED_DD, 1.33f);
        boolean member = member();
        float x = 5.3f;
        float width = SIDE - 10.6f;
        float y = 28.0f;
        for (Nav.Section each : Nav.SECTIONS) {
            List<Nav.Item> pages = each == section && !each.single() ? Nav.visible(each, member) : List.of();
            if (!pages.isEmpty()) {
                // La rubrique ouverte : un cadre tient ensemble son nom et ses pages.
                float height = SECTION_HEIGHT + pages.size() * PAGE_HEIGHT + PAGES_BOTTOM;
                p.framed(x - 1.3f, y - 0.7f, width + 2.6f, height + 1.4f, 4.0f, 0xFF16171A, 0xFF24262A, 1);
            }
            sectionRow(g, p, each, pages, member, x, y, width, mouseX, mouseY);
            y += SECTION_HEIGHT;
            if (!pages.isEmpty()) {
                pages(g, p, pages, member, x, y, width, mouseX, mouseY);
                y += pages.size() * PAGE_HEIGHT + PAGES_BOTTOM;
            }
            y += SECTION_GAP;
        }
        footer(g, p);
    }

    /**
     * Une rubrique : son icone et son nom ; fermee, la pastille de la premiere de ses pages
     * qui attend le joueur, sinon un chevron. Un clic ouvre sa premiere page.
     */
    private void sectionRow(UiGraphics g, Paint p, Nav.Section each, List<Nav.Item> pages, boolean member,
                            float x, float y, float width, double mouseX, double mouseY) {
        boolean open = each == section;
        boolean over = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + SECTION_HEIGHT;
        float hover = hover("section:" + each.key(), over);
        if (open && pages.isEmpty()) {
            // Une entree simple allumee (l'accueil) : la marque rouge d'une page.
            p.round(x, y, width, SECTION_HEIGHT, 3.0f, Paint.alpha(Ui.Theme.RED, 0.17f));
            p.gradientH(x + 3.0f, y, width * 0.55f, SECTION_HEIGHT, Paint.alpha(Ui.Theme.RED, 0.14f), 0x00EF3926);
            p.glow(1.0f, y + SECTION_HEIGHT / 2.0f, 7.0f, Paint.alpha(Ui.Theme.RED, 0.55f));
            p.round(0.0f, y + 2.0f, 1.34f, SECTION_HEIGHT - 4.0f, 0.67f, Ui.Theme.RED);
        } else if (hover > 0.01f) {
            p.round(x, y, width, SECTION_HEIGHT, 3.0f, Paint.alpha(0xFFFFFFFF, 0.05f * hover));
        }
        if (each.key().equals("accueil")) {
            g.texture(Ui.HOME, Math.round(x + 3.6f), Math.round(y + 3.2f), 9, 7, 40, 32,
                    open || over ? 0xFFFFFFFF : 0xFFC9C9CC);
        } else {
            g.item(each.icon().get(), x + 4.0f, y + 3.0f, 7.33f, false);
        }
        int color = open ? Ui.Theme.TEXT : Paint.mix(Ui.Theme.TEXT2, Ui.Theme.TEXT, hover);
        g.text(open ? Ui.BOLD : Ui.BODY, each.label(), x + 15.3f, y + 4.2f, 5.33f, color);
        Nav.Item waiting = pages.isEmpty() ? waiting(each, member) : null;
        if (waiting != null) {
            pill(g, p, Nav.badge(waiting.key()), x + width - 2.7f, y + 2.65f, Nav.badgeColor(waiting.key()), true);
        } else if (!each.single()) {
            boolean down = !pages.isEmpty();
            p.chevron(x + width - 6.0f, y + SECTION_HEIGHT / 2.0f, 4.0f, down,
                    down ? Ui.Theme.TEXT2 : Paint.mix(Ui.Theme.DIM, Ui.Theme.TEXT2, hover));
        }
        Nav.Item first = Nav.visible(each, member).get(0);
        hits.add(new Hit(x, y, width, SECTION_HEIGHT, () -> {
            if (first != active) {
                UiScreen.click(1.0f);
                UiClient.send(view, "nav", first.target(), 0);
            }
        }));
    }

    /** La premiere page d'une rubrique qui attend le joueur (elle a une pastille), ou {@code null}. */
    private static Nav.Item waiting(Nav.Section each, boolean member) {
        for (Nav.Item item : Nav.visible(each, member)) {
            if (!Nav.badge(item.key()).isEmpty()) {
                return item;
            }
        }
        return null;
    }

    /**
     * Les pages de la rubrique ouverte, le long d'un filet : la page allumee en rouge,
     * chacune avec sa pastille (ce qui attend le joueur) ou, a defaut, le compteur de
     * l'onglet qu'elle remplace.
     */
    private void pages(UiGraphics g, Paint p, List<Nav.Item> pages, boolean member, float x, float y,
                       float width, double mouseX, double mouseY) {
        float lineX = x + 7.6f;
        p.rect(lineX, y + 1.0f, 0.34f, pages.size() * PAGE_HEIGHT - 2.0f, 0xFF2E3035);
        float left = x + 11.3f;
        float rowWidth = x + width - 1.3f - left;
        for (int index = 0; index < pages.size(); index++) {
            Nav.Item item = pages.get(index);
            float rowY = y + index * PAGE_HEIGHT;
            boolean on = item == active;
            boolean over = mouseX >= left && mouseY >= rowY && mouseX < left + rowWidth
                    && mouseY < rowY + PAGE_HEIGHT;
            float hover = hover("page:" + item.key(), over);
            if (on) {
                p.round(left, rowY + 0.6f, rowWidth, PAGE_HEIGHT - 1.2f, 2.7f, Paint.alpha(Ui.Theme.RED, 0.17f));
                p.gradientH(left + 2.7f, rowY + 0.6f, rowWidth * 0.55f, PAGE_HEIGHT - 1.2f,
                        Paint.alpha(Ui.Theme.RED, 0.12f), 0x00EF3926);
                p.glow(lineX + 0.17f, rowY + PAGE_HEIGHT / 2.0f, 5.0f, Paint.alpha(Ui.Theme.RED, 0.5f));
                p.round(lineX - 0.5f, rowY + 2.2f, 1.34f, PAGE_HEIGHT - 4.4f, 0.67f, Ui.Theme.RED);
            } else if (hover > 0.01f) {
                p.round(left, rowY + 0.6f, rowWidth, PAGE_HEIGHT - 1.2f, 2.7f,
                        Paint.alpha(0xFFFFFFFF, 0.05f * hover));
            }
            float right = left + rowWidth - 2.0f;
            float room = rowWidth - 6.0f;
            String badge = Nav.badge(item.key());
            MenuView.Tab tab = lifted.get(item.tab());
            String count = tab == null ? "" : tab.count();
            if (!badge.isEmpty()) {
                room -= pill(g, p, badge, right, rowY + 1.2f, Nav.badgeColor(item.key()), true) + 2.0f;
            } else if (!count.isEmpty()) {
                String shown = shorten(g, count, room * 0.45f);
                if (!shown.isEmpty()) {
                    g.right(Ui.CAPTION, shown, right, rowY + 3.7f, Ui.CAPTION_SIZE, on ? 0xCCFFFFFF : Ui.Theme.MUTED);
                    room -= g.width(Ui.CAPTION, shown, Ui.CAPTION_SIZE) + 2.7f;
                }
            }
            FontDescription face = on ? Ui.BOLD : Ui.BODY;
            int color = on ? Ui.Theme.TEXT : Paint.mix(Ui.Theme.TEXT2, Ui.Theme.TEXT, hover);
            g.text(face, g.fit(face, Nav.label(item, member), 5.0f, room), left + 4.0f, rowY + 2.9f, 5.0f, color);
            hits.add(new Hit(left, rowY, rowWidth, PAGE_HEIGHT, () -> {
                if (!on) {
                    UiScreen.click(1.0f);
                    UiClient.send(view, "nav", item.target(), 0);
                }
            }));
        }
    }

    /** Un compteur qui tient dans {@code room} : entier, sinon son premier mot, sinon rien. */
    private static String shorten(UiGraphics g, String count, float room) {
        if (g.width(Ui.CAPTION, count, Ui.CAPTION_SIZE) <= room) {
            return count;
        }
        int space = count.indexOf(' ');
        String first = space > 0 ? count.substring(0, space) : count;
        return g.width(Ui.CAPTION, first, Ui.CAPTION_SIZE) <= room ? first : "";
    }

    private float hover(String key, boolean over) {
        return hovers.computeIfAbsent(key, name -> new Anim.Value(0.0f, 16.0f)).toward(over ? 1.0f : 0.0f);
    }

    private void footer(UiGraphics g, Paint p) {
        float x = 5.3f;
        float y = HEIGHT - 6.0f - 19.3f;
        float width = SIDE - 10.6f;
        p.framed(x, y, width, 19.3f, 4.0f, 0xFF18191C, 0xFF26282C, 1);
        g.item(new ItemStack(Items.PLAYER_HEAD), x + 4.0f, y + 4.0f, 11.33f, false);
        Minecraft minecraft = Minecraft.getInstance();
        String name = minecraft.player == null ? "Joueur" : minecraft.player.getName().getString();
        g.text(Ui.BOLD, g.fit(Ui.BOLD, name, 5.0f, 42.0f), x + 18.7f, y + 4.6f, 5.0f, Ui.Theme.TEXT);
        if (Nav.level() >= 0) {
            g.text(Ui.CAPTION, "NIVEAU GLOBAL " + Nav.level(), x + 18.7f, y + 11.5f, 3.7f, Ui.Theme.MUTED);
        }
        g.right(Ui.CAPTION, "ECHAP", x + width - 4.0f, y + 5.3f, 3.7f, Ui.Theme.HINT);
        g.right(Ui.CAPTION, "FERMER", x + width - 4.0f, y + 10.5f, 3.7f, Ui.Theme.HINT);
    }

    /** Le fil d'Ariane : Accueil, la rubrique, la page. */
    private List<String> crumbs() {
        List<String> out = new ArrayList<>();
        if (active == null || section == null) {
            return out;
        }
        if (section.single()) {
            out.add("Berskar");
            return out;
        }
        out.add("Accueil");
        out.add(section.label());
        out.add(Nav.label(active, member()));
        return out;
    }

    private void header(UiGraphics g, Paint p, double mouseX, double mouseY) {
        float x = mainLeft();
        float y = TOP;
        List<String> crumbs = crumbs();
        if (!crumbs.isEmpty()) {
            float cursor = x;
            for (int index = 0; index < crumbs.size(); index++) {
                String part = crumbs.get(index);
                boolean last = index == crumbs.size() - 1;
                float partWidth = g.width(Ui.BODY, part, 5.0f);
                boolean link = !last && index == 0 && part.equals("Accueil");
                boolean backLink = !last && index > 0 && back;
                boolean over = (link || backLink) && mouseX >= cursor && mouseX < cursor + partWidth
                        && mouseY >= y - 1 && mouseY < y + 6;
                g.text(Ui.BODY, part, cursor, y, 5.0f, last ? Ui.Theme.TEXT2 : over ? Ui.Theme.TEXT : Ui.Theme.MUTED);
                if (link) {
                    hits.add(new Hit(cursor, y - 1, partWidth, 7, () -> {
                        UiScreen.click(1.0f);
                        UiClient.send(view, "nav", "hub", 0);
                    }));
                } else if (backLink) {
                    hits.add(new Hit(cursor, y - 1, partWidth, 7, () -> {
                        UiScreen.click(1.0f);
                        UiClient.send(view, "back", "", 0);
                    }));
                }
                cursor += partWidth;
                if (!last) {
                    g.text(Ui.BODY, "›", cursor + 2.3f, y, 5.0f, Ui.Theme.DIM);
                    cursor += 7.0f;
                }
            }
            y += 8.3f;
        }
        // Le bouton de fermeture et les chiffres, a droite.
        float right = mainRight();
        float closeX = right - CLOSE;
        boolean overClose = mouseX >= closeX && mouseY >= TOP && mouseX < right && mouseY < TOP + CLOSE;
        float hover = closeHover.toward(overClose ? 1.0f : 0.0f);
        p.framed(closeX, TOP, CLOSE, CLOSE, 4.7f, Paint.mix(Ui.Theme.CARD, Ui.Theme.RED, hover),
                Paint.mix(0xFF2E3035, Ui.Theme.RED, hover), 1);
        if (hover > 0.05f) {
            p.glow(closeX + CLOSE / 2, TOP + CLOSE / 2, 16, Paint.alpha(Ui.Theme.RED, 0.35f * hover));
        }
        g.texture(Ui.CLOSE, Math.round(closeX + CLOSE / 2 - 3.5f), Math.round(TOP + CLOSE / 2 - 3.5f), 7, 7, 32, 32);
        hits.add(new Hit(closeX, TOP, CLOSE, CLOSE, () -> {
            UiScreen.click(1.0f);
            Minecraft.getInstance().gui.setScreen(null);
        }));
        float chipRight = closeX - 4.0f;
        if (stats != null) {
            for (int index = stats.size() - 1; index >= 0; index--) {
                MenuView.Stat stat = stats.get(index);
                float valueWidth = g.width(Ui.WIDE, stat.value(), 7.0f);
                float labelWidth = g.width(Ui.CAPTION, stat.label(), Ui.CAPTION_SIZE);
                float chipWidth = Math.max(valueWidth, labelWidth) + 13.4f;
                float chipX = chipRight - chipWidth;
                p.framed(chipX, TOP - 2.0f, chipWidth, 21.3f, 4.7f, Ui.Theme.CARD, 0xFF2E3035, 1);
                g.text(Ui.CAPTION, stat.label(), chipX + 6.7f, TOP + 3.5f, Ui.CAPTION_SIZE, Ui.Theme.MUTED);
                g.text(Ui.WIDE, stat.value(), chipX + 6.7f, TOP + 9.4f, 7.0f,
                        stat.color() == 0xFFFFFFFF ? Ui.Theme.TEXT : stat.color());
                chipRight = chipX - 4.0f;
            }
        }
        // Le titre, retreci s'il deborde jusqu'aux chiffres.
        String upper = title == null ? "" : title.toUpperCase(Locale.ROOT);
        float room = chipRight - x - 6.0f;
        float size = 19.3f;
        while (size > 11.0f && g.width(Ui.TITLE, upper, size) > room) {
            size -= 0.3f;
        }
        g.textShaded(Ui.TITLE, g.fit(Ui.TITLE, upper, size, room), x, y + (19.3f - size) * 0.6f, size, Ui.Theme.RED,
                Ui.Theme.RED_DD, 1.67f);
        y += 19.3f;
        if (subtitle != null && !subtitle.isEmpty()) {
            g.text(Ui.BODY, g.fit(Ui.BODY, subtitle, 5.33f, room), x, y + 3.3f, 5.33f, Ui.Theme.MUTED);
            y += 8.6f;
        }
        if (tabs != null && !tabs.isEmpty()) {
            tabs(g, p, x, y + 7.3f, mouseX, mouseY);
        }
    }

    private void tabs(UiGraphics g, Paint p, float x, float y, double mouseX, double mouseY) {
        // Trop d'onglets pour la largeur : on resserre, puis on laisse les compteurs.
        float size = 5.33f;
        float pad = 13.4f;
        boolean counts = true;
        float available = mainRight() - x;
        float cursor = x + 2.0f;
        List<float[]> boxes = new ArrayList<>();
        for (int attempt = 0; attempt < 3; attempt++) {
            cursor = x + 2.0f;
            boxes.clear();
            for (MenuView.Tab tab : tabs) {
                float labelWidth = g.width(Ui.BOLD, tab.label(), size);
                float countWidth = !counts || tab.count().isEmpty() ? 0.0f
                        : g.width(Ui.CAPTION, tab.count(), Ui.CAPTION_SIZE) + 3.3f;
                float tabWidth = labelWidth + countWidth + pad;
                boxes.add(new float[] {cursor, tabWidth});
                cursor += tabWidth + 2.7f;
            }
            if (cursor - x <= available) {
                break;
            }
            if (attempt == 0) {
                size = 4.8f;
                pad = 9.0f;
            } else {
                counts = false;
            }
        }
        float labelSize = size;
        float labelPad = pad / 2.0f;
        boolean showCounts = counts;
        float containerWidth = cursor - x - 0.7f;
        p.framed(x, y, containerWidth, 19.3f, 5.3f, Ui.Theme.INSET, 0xFF24262A, 1);
        for (int index = 0; index < tabs.size(); index++) {
            MenuView.Tab tab = tabs.get(index);
            float tabX = boxes.get(index)[0];
            float tabWidth = boxes.get(index)[1];
            float tabY = y + 2.0f;
            boolean over = mouseX >= tabX && mouseY >= tabY && mouseX < tabX + tabWidth && mouseY < tabY + 15.3f;
            float hover = hovers.computeIfAbsent("tab:" + index, key -> new Anim.Value(0.0f, 16.0f))
                    .toward(over ? 1.0f : 0.0f);
            if (tab.active()) {
                p.shadow(tabX + 2, tabY + 4, tabWidth - 4, 11.3f, 5.0f, Paint.alpha(Ui.Theme.RED, 0.28f));
                p.roundGradient(tabX, tabY, tabWidth, 15.3f, 3.7f, Ui.Theme.RED_LIGHT, Ui.Theme.RED_D);
                p.rect(tabX + 3.7f, tabY + 0.34f, tabWidth - 7.4f, 0.34f, 0x38FFFFFF);
            } else if (hover > 0.01f) {
                p.round(tabX, tabY, tabWidth, 15.3f, 3.7f, Paint.alpha(0xFFFFFFFF, 0.05f * hover));
            }
            int color = tab.active() ? Ui.Theme.TEXT : Paint.mix(Ui.Theme.TEXT2, Ui.Theme.TEXT, hover);
            g.text(Ui.BOLD, tab.label(), tabX + labelPad, tabY + 5.0f + (5.33f - labelSize) / 2.0f, labelSize,
                    color);
            if (showCounts && !tab.count().isEmpty()) {
                float labelWidth = g.width(Ui.BOLD, tab.label(), labelSize);
                g.text(Ui.CAPTION, tab.count(), tabX + labelPad + labelWidth + 3.3f, tabY + 5.7f, Ui.CAPTION_SIZE,
                        tab.active() ? 0xCCFFFFFF : Ui.Theme.MUTED);
            }
            if (!tab.active()) {
                hits.add(new Hit(tabX, tabY, tabWidth, 15.3f, () -> {
                    UiScreen.click(1.0f);
                    UiClient.send(view, "card", tab.action(), 0);
                }));
            }
        }
    }

    /**
     * Un intertitre de section, comme dans les menus : le losange, le titre en police
     * large, un compteur, puis un filet qui s'efface vers la droite.
     */
    public static void section(UiGraphics g, Paint p, float x, float y, float width, String icon, String title,
                               String count) {
        float cursor = x;
        if (!icon.isEmpty()) {
            g.texture(Ui.texture("section_" + icon), Math.round(cursor), Math.round(y), 9, 9, 56, 56);
            cursor += 12.7f;
        }
        g.text(Ui.WIDE, title, cursor, y + 1.7f, 6.3f, Ui.Theme.TEXT);
        cursor += g.width(Ui.WIDE, title, 6.3f) + 4.0f;
        if (!count.isEmpty()) {
            g.text(Ui.CAPTION, count, cursor, y + 3.0f, Ui.CAPTION_SIZE, Ui.Theme.MUTED);
            cursor += g.width(Ui.CAPTION, count, Ui.CAPTION_SIZE) + 4.0f;
        }
        if (x + width - cursor > 4) {
            p.gradientH(cursor, y + 4.2f, x + width - cursor, 0.34f, 0xFF34363C, 0x0034363C);
        }
    }

    /**
     * Une pastille : fond de couleur, texte en legende, halo. {@code right} est son bord
     * droit. Une pastille neutre ({@link Ui.Theme#NEUTRAL}) n'a ni halo ni texte blanc :
     * c'est une etiquette, elle ne reclame rien.
     */
    public static float pill(UiGraphics g, Paint p, String text, float right, float y, int color, boolean glow) {
        float textWidth = g.width(Ui.CAPTION, text, Ui.CAPTION_SIZE);
        float width = pillWidth(g, text);
        float x = right - width;
        boolean neutral = color == Ui.Theme.NEUTRAL;
        if (glow && !neutral) {
            p.glow(x + width / 2, y + 4.0f, width / 2 + 5.0f, Paint.alpha(color, 0.45f));
        }
        p.round(x, y, width, 8.0f, 4.0f, color);
        boolean dark = color == Ui.Theme.YELLOW;
        g.text(Ui.CAPTION, text, x + (width - textWidth) / 2.0f, y + 1.9f, Ui.CAPTION_SIZE,
                dark ? 0xFF2A1E00 : neutral ? Ui.Theme.TEXT2 : Ui.Theme.TEXT);
        return width;
    }

    /** La largeur d'une pastille, pour placer ce qui l'entoure. */
    public static float pillWidth(UiGraphics g, String text) {
        return Math.max(8.0f, g.width(Ui.CAPTION, text, Ui.CAPTION_SIZE) + 5.4f);
    }

    // -- Clics --------------------------------------------------------------------------

    /** Un clic sur la coque ; rend {@code true} s'il est consomme. */
    public boolean click(double mouseX, double mouseY) {
        for (Hit hit : hits) {
            if (hit.contains(mouseX, mouseY)) {
                hit.action().run();
                return true;
            }
        }
        return false;
    }
}
