package fr.atraxterra.dohy.guide.ariane;

import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.kits.DoHyKits;
import fr.atraxterra.dohy.kits.PlayerKits;
import fr.atraxterra.dohy.palamod.achievement.Achievements;
import fr.atraxterra.dohy.spawn.SpawnApi;
import fr.atraxterra.dohy.ui.view.UiNet;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Les etapes du didacticiel ({@code ArianeStep} d'Ariane, ici celles de DoHy) : un nom et une
 * consigne, affiches en haut de l'ecran tant que l'etape court ({@code OverlayCurrentStep}) ; ce
 * qu'Arty dit en l'ouvrant ; et ce qui la termine ({@code IArianeController}), lu deux fois par
 * seconde. Elles s'enchainent dans l'ordre : chacune ne s'ouvre qu'apres la precedente
 * ({@code startAfter}).
 */
public enum ArianeStep {

    WELCOME("bienvenue", "Bienvenue", "Ecoute Arty", Goal.DIALOG, null, List.of(
            page(ArianeExpression.BASE, "Salut ! Moi, c'est Arty. Je vais te faire visiter le coin."),
            page(ArianeExpression.HAPPY, "Ici, tu montes tes metiers, tu vends ce que tu produis et tu fais "
                    + "fortune. Enfin, on y travaille !"),
            page(ArianeExpression.WHAT, "On fait le tour ensemble ? Quelques minutes, et un cadeau a la fin."))),
    SPAWN("spawn", "Le spawn", "Rejoins le spawn : /spawn", Goal.SPAWN, null, List.of(
            page(ArianeExpression.SHOW, "Tout commence au spawn : le marchand, la banque, les contrats, les "
                    + "box... Tape /spawn pour y aller."))),
    KIT("kit", "Ton kit de depart", "Recupere ton kit aupres de l'intendant, a l'arrivee", Goal.KIT, null,
            List.of(page(ArianeExpression.SHOW, "Va voir l'intendant des kits, pres de l'arrivee : ton kit de "
                    + "depart t'attend. Des outils, a manger, de quoi demarrer."))),
    MENU("menu", "Le menu", "Ouvre le menu : /menu, ou depuis ton inventaire", Goal.VIEW, UiNet.id("hub"),
            List.of(page(ArianeExpression.HAPPY, "Le menu, c'est ton tableau de bord : tes metiers, tes "
                    + "contrats, ta banque, tout est la. Ouvre-le avec /menu, ou depuis ton inventaire."))),
    JOB("metier", "Un metier", "Gagne de l'XP : mine, cultive, chasse ou fais des potions", Goal.JOB_XP, null,
            List.of(page(ArianeExpression.CLING, "Tu as quatre metiers : mineur, fermier, chasseur et alchimiste. "
                    + "Chaque bloc mine, chaque recolte te fait monter."),
                    page(ArianeExpression.HAPPY, "Chaque niveau rapporte de l'argent, et en ouvre d'autres. Va "
                            + "gagner un peu d'XP !"))),
    SELL("vendre", "Le marchand", "Vends quelque chose au marchand du spawn", Goal.SALES, null, List.of(
            page(ArianeExpression.SHOW, "Ce que tu produis se vend au marchand du spawn. Attention, les prix "
                    + "bougent : plus tu vends d'un objet, moins il paie."))),
    CONTRACT("contrat", "Un contrat", "Termine un contrat du jour : /contrats", Goal.CONTRACT, null, List.of(
            page(ArianeExpression.LOVE, "Chaque jour, de nouveaux contrats : livre ce qu'on te demande et "
                    + "touche une prime. C'est le meilleur moyen de demarrer !"))),
    ENCYCLOPEDIA("encyclopedie", "L'encyclopedie", "Ouvre l'encyclopedie : touche J", Goal.VIEW,
            UiNet.id("encyclopedie"), List.of(page(ArianeExpression.WHAT, "Une question ? L'encyclopedie repond "
                    + "a tout, ou presque. Appuie sur J pour l'ouvrir."))),
    END("fin", "C'est parti !", "Recupere ton cadeau", Goal.DIALOG, null, List.of(
            page(ArianeExpression.SUPER_HAPPY, "Bravo, tu connais l'essentiel ! Voila un petit cadeau pour la "
                    + "route : 10 000 $ et une cle de box Amethyste."),
            page(ArianeExpression.BASE, "Le reste, tu le decouvriras en jouant : les grottes de Fallendor, les "
                    + "donjons, ta nation... Je ne suis jamais loin : /didacticiel.")));

    /** Ce qui termine une etape. */
    public enum Goal {
        /** Le dialogue d'Arty, lu jusqu'au bout (et, pour l'accueil, un oui). */
        DIALOG,
        /** Etre au spawn. */
        SPAWN,
        /** Prendre un kit. */
        KIT,
        /** Ouvrir un ecran du kit d'interface. */
        VIEW,
        /** Gagner de l'XP de metier. */
        JOB_XP,
        /** Vendre au marchand. */
        SALES,
        /** Terminer un contrat (il donne de l'XP globale). */
        CONTRACT
    }

    /** Une page de dialogue : ce que dit Arty, et son visage. */
    public record Page(ArianeExpression expression, String text) {
    }

    private static Page page(ArianeExpression expression, String text) {
        return new Page(expression, text);
    }

    private final String id;
    private final String title;
    private final String description;
    private final Goal goal;
    private final Identifier view;
    private final List<Page> pages;

    ArianeStep(String id, String title, String description, Goal goal, Identifier view, List<Page> pages) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.goal = goal;
        this.view = view;
        this.pages = pages;
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public Goal goal() {
        return goal;
    }

    /** L'ecran a ouvrir, pour une etape {@link Goal#VIEW}. */
    public Identifier view() {
        return view;
    }

    public List<Page> pages() {
        return pages;
    }

    /** L'etape suivante, {@code null} apres la derniere. */
    public ArianeStep next() {
        ArianeStep[] steps = values();
        return ordinal() + 1 < steps.length ? steps[ordinal() + 1] : null;
    }

    public static ArianeStep byId(String id) {
        for (ArianeStep step : values()) {
            if (step.id.equals(id)) {
                return step;
            }
        }
        return null;
    }

    /**
     * Ou en est le joueur pour ce qui termine l'etape, quand elle s'ouvre puis tant qu'elle court :
     * l'XP de ses metiers, ses ventes, l'XP de ses contrats, son dernier kit pris, sa presence au
     * spawn. L'etape se termine quand le compte depasse celui de son ouverture.
     */
    long measure(ServerPlayer player) {
        return switch (goal) {
            case SPAWN -> SpawnApi.inSpawn(player) ? 1L : 0L;
            case KIT -> player.getData(DoHyKits.CLAIMS.get()).taken().values().stream()
                    .mapToLong(Long::longValue).max().orElse(0L);
            case JOB_XP -> {
                long total = 0L;
                for (Job job : Job.values()) {
                    total += JobApi.xp(player, job);
                }
                yield total;
            }
            case SALES -> Achievements.data(player).counter(Achievements.SALES);
            case CONTRACT -> ContractApi.data(player).globalXp();
            case DIALOG, VIEW -> 0L;
        };
    }

    /**
     * L'etape est-elle deja faite en s'ouvrant ? Le joueur est deja au spawn, ou il a deja pris son
     * kit de depart (il ne se prend qu'une fois : l'etape ne finirait jamais). Elle passe alors sans
     * dialogue.
     */
    boolean alreadyDone(ServerPlayer player) {
        return switch (goal) {
            case SPAWN -> SpawnApi.inSpawn(player);
            case KIT -> {
                PlayerKits.Kit starter = PlayerKits.find(STARTER_KIT);
                yield starter != null && PlayerKits.spent(player, starter);
            }
            default -> false;
        };
    }

    /** Le kit de depart ({@code data/kits.json}), qui ne se prend qu'une fois. */
    private static final String STARTER_KIT = "depart";

    /** L'etape est-elle faite ? ({@code baseline} : le compte a son ouverture ; {@code seen} : l'ecran vu.) */
    boolean reached(ServerPlayer player, long baseline, boolean seen) {
        return switch (goal) {
            case DIALOG -> false;
            case VIEW -> seen;
            case SPAWN -> measure(player) > 0L;
            default -> measure(player) > baseline;
        };
    }
}
