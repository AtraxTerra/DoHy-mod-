package fr.atraxterra.dohy.ui.view;

import com.mojang.serialization.JsonOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Un ecran de menu generique : un titre, des chiffres en haut a droite, et des
 * sections de cartes.
 *
 * <p>Le menu principal, la banque, les contrats, la boutique, les collections,
 * le musee et les ameliorations n'ont pas de maquette Paladium : ils partagent
 * cette vue, dessinee dans le style des autres (cartes sombres, liseré de
 * couleur, titres en police large). Chaque controleur l'enregistre sous son
 * propre identifiant, ce qui suffit a router ses actions.
 *
 * @param back l'hexagone de gauche renvoie l'action « back »
 */
public record MenuView(Identifier view, String title, String subtitle, List<Stat> stats, List<Section> sections,
                       boolean back, List<Tab> tabs, Hero hero, int flags) implements UiView {

    /** Une vue sans onglets : la forme de tous les menus d'avant les onglets. */
    public MenuView(Identifier view, String title, String subtitle, List<Stat> stats, List<Section> sections,
                    boolean back) {
        this(view, title, subtitle, stats, sections, back, List.of(), null, 0);
    }

    public MenuView(Identifier view, String title, String subtitle, List<Stat> stats, List<Section> sections,
                    boolean back, List<Tab> tabs) {
        this(view, title, subtitle, stats, sections, back, tabs, null, 0);
    }

    /** La meme vue avec une rangee d'onglets (un seul niveau). */
    public MenuView withTabs(List<Tab> value) {
        return new MenuView(view, title, subtitle, stats, sections, back, List.copyOf(value), hero, flags);
    }

    /** La meme vue avec un panneau a gauche du contenu (la fiche d'un metier). */
    public MenuView withHero(Hero value) {
        return new MenuView(view, title, subtitle, stats, sections, back, tabs, value, flags);
    }

    /** La meme vue avec des drapeaux d'affichage ({@link #ANCHORS}). */
    public MenuView withFlags(int value) {
        return new MenuView(view, title, subtitle, stats, sections, back, tabs, hero, value);
    }

    /**
     * Drapeau : une rangee « Aller a » au-dessus du contenu, une pastille par section
     * qui porte une ancre ({@link Section#anchor()}) ; un clic y fait defiler la page.
     * C'est ainsi qu'une longue page se parcourt sans onglets dans les onglets.
     */
    public static final int ANCHORS = 1;

    /** Cartes larges, quatre par rangee. */
    public static final int GRID = 0;
    /** Lignes sur toute la largeur. */
    public static final int ROWS = 1;
    /** Petites vignettes d'objet, treize par rangee. */
    public static final int TILES = 2;
    /**
     * Du texte sur toute la largeur : le titre de la carte en intertitre (vide
     * pour aucun), chacune de ses lignes en paragraphe, coupe a la largeur. Une
     * ligne qui commence par « - » est une puce, par « / » une commande, par
     * « ! » une astuce. L'encyclopedie s'en sert pour ses fiches.
     */
    public static final int TEXT = 3;
    /** Les lignes d'un agenda : la pastille de la carte devient l'heure, a gauche. */
    public static final int AGENDA = 4;
    /**
     * Une courbe de prix sur toute la largeur, comme a la bourse : le titre et les
     * lignes de la carte en tete, sa courbe ({@link Card#chart()}) dessous, avec les
     * volumes, les reperes et un reticule sous la souris.
     */
    public static final int CHART = 5;
    /**
     * De grandes icones, comme le menu de Paladium : l'image du menu que la carte
     * ouvre ({@code Shortcuts}, par son action), son nom dessous, sa pastille en
     * haut a droite ; les lignes de la bulle disent ce qu'on y trouve.
     */
    public static final int ICONS = 6;
    /**
     * Ajoute a une disposition : la section prend une demi-largeur, et la section
     * demi-largeur suivante se place a cote d'elle.
     */
    public static final int HALF = 0x10;

    public static final int NORMAL = 0;
    /** Grise : pas assez d'argent, deja actif, verrouille. */
    public static final int DISABLED = 1;
    /** Vert : termine, acquis, expose. */
    public static final int DONE = 2;

    /** Un chiffre du cartouche : « LIQUIDE 3.3K ». */
    /** Marque un texte a traduire par le client : le reste est le composant en JSON. */
    public static final char TRANSLATED = '\u0001';

    /**
     * Un texte que le client traduit dans sa langue (nom d'objet, enchantement,
     * cle de traduction). Un serveur dedie ne connait que l'anglais : traduit
     * chez lui, le nom arriverait en anglais a un joueur francais.
     */
    public static String text(Component component) {
        return ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, component).result()
                .map(json -> TRANSLATED + json.toString())
                .orElseGet(component::getString);
    }

    /** La meme vue, chaque texte affiche passe par {@code text}. */
    public MenuView map(UnaryOperator<String> text) {
        List<Stat> mappedStats = new ArrayList<>();
        for (Stat stat : stats) {
            mappedStats.add(new Stat(text.apply(stat.label()), text.apply(stat.value()), stat.color()));
        }
        List<Section> mappedSections = new ArrayList<>();
        for (Section section : sections) {
            List<Card> cards = new ArrayList<>();
            for (Card card : section.cards()) {
                cards.add(new Card(card.icon(), text.apply(card.title()), mapAll(card.lines(), text),
                        text.apply(card.badge()), card.accent(), card.state(), card.action(), card.rightAction(),
                        card.progress(), mapAll(card.tooltip(), text), text.apply(card.confirm()), card.chart()));
            }
            mappedSections.add(new Section(text.apply(section.title()), section.icon(), section.layout(), cards,
                    text.apply(section.anchor())));
        }
        List<Tab> mappedTabs = new ArrayList<>();
        for (Tab tab : tabs) {
            mappedTabs.add(new Tab(text.apply(tab.label()), tab.action(), tab.active(), text.apply(tab.count())));
        }
        Hero mappedHero = null;
        if (hero != null) {
            List<Stat> heroStats = new ArrayList<>();
            for (Stat stat : hero.stats()) {
                heroStats.add(new Stat(text.apply(stat.label()), text.apply(stat.value()), stat.color()));
            }
            mappedHero = new Hero(hero.icon(), hero.image(), text.apply(hero.title()), text.apply(hero.badge()),
                    hero.accent(), hero.progress(), text.apply(hero.legend()), heroStats, mapAll(hero.lines(), text));
        }
        return new MenuView(view, text.apply(title), text.apply(subtitle), mappedStats, mappedSections, back,
                mappedTabs, mappedHero, flags);
    }

    private static List<String> mapAll(List<String> values, UnaryOperator<String> text) {
        List<String> mapped = new ArrayList<>(values.size());
        for (String value : values) {
            mapped.add(text.apply(value));
        }
        return mapped;
    }

    /** La couleur d'un code de formatage, opaque ; gris pour un style sans couleur. */
    public static int color(net.minecraft.ChatFormatting format) {
        int rgb = switch (format) {
            case BLACK -> 0x000000;
            case DARK_BLUE -> 0x0000AA;
            case DARK_GREEN -> 0x00AA00;
            case DARK_AQUA -> 0x00AAAA;
            case DARK_RED -> 0xAA0000;
            case DARK_PURPLE -> 0xAA00AA;
            case GOLD -> 0xFFAA00;
            case GRAY -> 0xAAAAAA;
            case DARK_GRAY -> 0x555555;
            case BLUE -> 0x5555FF;
            case GREEN -> 0x55FF55;
            case AQUA -> 0x55FFFF;
            case RED -> 0xFF5555;
            case LIGHT_PURPLE -> 0xFF55FF;
            case YELLOW -> 0xFFFF55;
            case WHITE -> 0xFFFFFF;
            default -> 0x55545C;
        };
        return 0xFF000000 | rgb;
    }

    /**
     * Un onglet de la rangee unique : son libelle, l'action envoyee comme un clic de
     * carte, s'il est actif, et un petit compteur (vide pour aucun).
     */
    public record Tab(String label, String action, boolean active, String count) {
        static final StreamCodec<RegistryFriendlyByteBuf, Tab> STREAM_CODEC = StreamCodec.of(
                (buffer, tab) -> {
                    buffer.writeUtf(tab.label());
                    buffer.writeUtf(tab.action());
                    buffer.writeBoolean(tab.active());
                    buffer.writeUtf(tab.count());
                },
                buffer -> new Tab(buffer.readUtf(), buffer.readUtf(), buffer.readBoolean(), buffer.readUtf()));
    }

    public record Stat(String label, String value, int color) {
        static final StreamCodec<RegistryFriendlyByteBuf, Stat> STREAM_CODEC = StreamCodec.of(
                (buffer, stat) -> {
                    buffer.writeUtf(stat.label());
                    buffer.writeUtf(stat.value());
                    buffer.writeInt(stat.color());
                },
                buffer -> new Stat(buffer.readUtf(), buffer.readUtf(), buffer.readInt()));
    }

    /**
     * Une section.
     *
     * @param icon   losange de l'intertitre ({@code section_*}), vide pour aucun
     * @param anchor libelle de sa pastille « Aller a » (« Primes|0/20 »), vide pour aucune
     */
    public record Section(String title, String icon, int layout, List<Card> cards, String anchor) {

        public Section(String title, String icon, int layout, List<Card> cards) {
            this(title, icon, layout, cards, "");
        }

        /** La meme section, avec une pastille dans la rangee « Aller a ». */
        public Section anchor(String value) {
            return new Section(title, icon, layout, cards, value);
        }

        static final StreamCodec<RegistryFriendlyByteBuf, Section> STREAM_CODEC = StreamCodec.of(
                (buffer, section) -> {
                    buffer.writeUtf(section.title());
                    buffer.writeUtf(section.icon());
                    buffer.writeVarInt(section.layout());
                    Card.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buffer, section.cards());
                    buffer.writeUtf(section.anchor());
                },
                buffer -> new Section(buffer.readUtf(), buffer.readUtf(), buffer.readVarInt(),
                        Card.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buffer), buffer.readUtf()));
    }

    /**
     * Le panneau a gauche du contenu : un embleme, un titre, une pastille, une barre
     * et sa legende, des chiffres et quelques lignes.
     *
     * @param icon     objet affiche si {@code image} est vide
     * @param image    texture du kit (« jobs/miner »), vide pour l'objet
     * @param accent   couleur de la pastille, de la barre et du halo
     * @param progress barre en pour mille, -1 pour aucune
     * @param legend   sous la barre : « gauche|droite »
     */
    public record Hero(ItemStack icon, String image, String title, String badge, int accent, int progress,
                       String legend, List<Stat> stats, List<String> lines) {
        static final StreamCodec<RegistryFriendlyByteBuf, Hero> STREAM_CODEC = StreamCodec.of(
                (buffer, hero) -> {
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, hero.icon());
                    buffer.writeUtf(hero.image());
                    buffer.writeUtf(hero.title());
                    buffer.writeUtf(hero.badge());
                    buffer.writeInt(hero.accent());
                    buffer.writeVarInt(hero.progress() + 1);
                    buffer.writeUtf(hero.legend());
                    Stat.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buffer, hero.stats());
                    strings(buffer, hero.lines());
                },
                buffer -> new Hero(ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer), buffer.readUtf(), buffer.readUtf(),
                        buffer.readUtf(), buffer.readInt(), buffer.readVarInt() - 1, buffer.readUtf(),
                        Stat.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buffer), strings(buffer)));
    }

    /**
     * Une carte.
     *
     * @param lines       lignes visibles sur la carte (deux ou trois)
     * @param badge       pastille en haut a droite, vide pour aucune
     * @param accent      couleur du liseré
     * @param action      action du clic gauche, vide pour aucune
     * @param rightAction action du clic droit, vide pour aucune
     * @param progress    barre en pour mille, -1 pour aucune
     * @param tooltip     lignes de la bulle, en plus du titre et des lignes
     * @param confirm     question posee dans une fenetre avant l'action (« Question|Detail »), vide pour aucune
     */
    public record Card(ItemStack icon, String title, List<String> lines, String badge, int accent, int state,
                       String action, String rightAction, int progress, List<String> tooltip, String confirm,
                       PriceChart chart) {

        public static Card of(ItemStack icon, String title, List<String> lines) {
            return new Card(icon, title, lines, "", 0xFF55545C, NORMAL, "", "", -1, List.of(), "", null);
        }

        /**
         * La meme carte avec une courbe de prix : une courbe miniature sous le texte
         * d'une carte de grille, la courbe complete dans une section {@link #CHART}.
         */
        public Card chart(PriceChart value) {
            return new Card(icon, title, lines, badge, accent, state, action, rightAction, progress, tooltip, confirm,
                    value);
        }

        public Card badge(String value) {
            return new Card(icon, title, lines, value, accent, state, action, rightAction, progress, tooltip, confirm,
                    chart);
        }

        public Card accent(int color) {
            return new Card(icon, title, lines, badge, color, state, action, rightAction, progress, tooltip, confirm,
                    chart);
        }

        public Card state(int value) {
            return new Card(icon, title, lines, badge, accent, value, action, rightAction, progress, tooltip, confirm,
                    chart);
        }

        public Card action(String left) {
            return new Card(icon, title, lines, badge, accent, state, left, rightAction, progress, tooltip, confirm,
                    chart);
        }

        public Card right(String value) {
            return new Card(icon, title, lines, badge, accent, state, action, value, progress, tooltip, confirm, chart);
        }

        public Card progress(long done, long total) {
            int permille = total <= 0 ? 1000 : (int) Math.max(0, Math.min(1000, done * 1000 / total));
            return new Card(icon, title, lines, badge, accent, state, action, rightAction, permille, tooltip, confirm,
                    chart);
        }

        public Card tooltip(List<String> value) {
            return new Card(icon, title, lines, badge, accent, state, action, rightAction, progress, value, confirm,
                    chart);
        }

        /**
         * Une question posee avant l'action du clic gauche : « Question » ou
         * « Question|Detail » ; un « ! » en tete pour une action qui detruit.
         */
        public Card confirm(String question) {
            return new Card(icon, title, lines, badge, accent, state, action, rightAction, progress, tooltip, question,
                    chart);
        }

        static final StreamCodec<RegistryFriendlyByteBuf, Card> STREAM_CODEC = StreamCodec.of(
                (buffer, card) -> {
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, card.icon());
                    buffer.writeUtf(card.title());
                    strings(buffer, card.lines());
                    buffer.writeUtf(card.badge());
                    buffer.writeInt(card.accent());
                    buffer.writeVarInt(card.state());
                    buffer.writeUtf(card.action());
                    buffer.writeUtf(card.rightAction());
                    buffer.writeVarInt(card.progress() + 1);
                    strings(buffer, card.tooltip());
                    buffer.writeUtf(card.confirm());
                    PriceChart.OPTIONAL_STREAM_CODEC.encode(buffer, card.chart());
                },
                buffer -> new Card(ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer), buffer.readUtf(), strings(buffer),
                        buffer.readUtf(), buffer.readInt(), buffer.readVarInt(), buffer.readUtf(), buffer.readUtf(),
                        buffer.readVarInt() - 1, strings(buffer), buffer.readUtf(),
                        PriceChart.OPTIONAL_STREAM_CODEC.decode(buffer)));
    }

    private static void strings(RegistryFriendlyByteBuf buffer, List<String> values) {
        buffer.writeVarInt(values.size());
        for (String value : values) {
            buffer.writeUtf(value);
        }
    }

    private static List<String> strings(RegistryFriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        List<String> values = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            values.add(buffer.readUtf());
        }
        return values;
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, MenuView> STREAM_CODEC = StreamCodec.of(
            (buffer, view) -> {
                Identifier.STREAM_CODEC.encode(buffer, view.view());
                buffer.writeUtf(view.title());
                buffer.writeUtf(view.subtitle());
                Stat.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buffer, view.stats());
                Section.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buffer, view.sections());
                buffer.writeBoolean(view.back());
                Tab.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buffer, view.tabs());
                buffer.writeBoolean(view.hero() != null);
                if (view.hero() != null) {
                    Hero.STREAM_CODEC.encode(buffer, view.hero());
                }
                buffer.writeVarInt(view.flags());
            },
            buffer -> new MenuView(Identifier.STREAM_CODEC.decode(buffer), buffer.readUtf(), buffer.readUtf(),
                    Stat.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buffer),
                    Section.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buffer), buffer.readBoolean(),
                    Tab.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buffer),
                    buffer.readBoolean() ? Hero.STREAM_CODEC.decode(buffer) : null, buffer.readVarInt()));

    @Override
    public Identifier viewId() {
        return view;
    }
}
