package fr.atraxterra.dohy.ui.menu;

import fr.atraxterra.dohy.boost.Boosters;
import fr.atraxterra.dohy.contract.ActiveContract;
import fr.atraxterra.dohy.contract.ContractApi;
import fr.atraxterra.dohy.contract.ContractData;
import fr.atraxterra.dohy.economy.Bank;
import fr.atraxterra.dohy.economy.Economy;
import fr.atraxterra.dohy.job.Job;
import fr.atraxterra.dohy.job.JobApi;
import fr.atraxterra.dohy.job.JobConfig;
import fr.atraxterra.dohy.job.JobGate;
import fr.atraxterra.dohy.job.JobsController;
import fr.atraxterra.dohy.museum.MuseumApi;
import fr.atraxterra.dohy.palamod.PalaItems;
import fr.atraxterra.dohy.palamod.achievement.AchievementMenu;
import fr.atraxterra.dohy.palamod.achievement.Achievements;
import fr.atraxterra.dohy.palamod.dungeon.Rpg;
import fr.atraxterra.dohy.palamod.dungeon.RpgMenu;
import fr.atraxterra.dohy.palamod.trixium.TrixiumContest;
import fr.atraxterra.dohy.palamod.trixium.TrixiumData;
import fr.atraxterra.dohy.palamod.trixium.TrixiumMenu;
import fr.atraxterra.dohy.palamod.trixium.TrixiumRivals;
import fr.atraxterra.dohy.shop.ShopController;
import fr.atraxterra.dohy.ui.Shortcuts;
import fr.atraxterra.dohy.ui.view.MenuView.Card;
import fr.atraxterra.dohy.ui.view.MenuView;
import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.upgrade.UpgradeApi;
import fr.atraxterra.dohy.upgrade.UpgradeConfig;
import fr.atraxterra.dohy.util.MoneyFormat;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * Le menu principal : une carte par systeme, avec le chiffre qui dit s'il faut
 * y aller (contrats restants, epargne, pieces manquantes au musee).
 */
public final class HubController extends MenuController {

    public static final HubController INSTANCE = new HubController();

    private HubController() {
        super("hub");
    }

    @Override
    public MenuView view(ServerPlayer player) {
        List<MenuView.Stat> stats = List.of(
                new MenuView.Stat("LIQUIDE", MoneyFormat.shortForm(Economy.balance(player)), 0xFFFFFFFF),
                new MenuView.Stat("PATRIMOINE", MoneyFormat.shortForm(Economy.of(player).netWorth()), 0xFFFFFFFF),
                new MenuView.Stat("NIVEAU GLOBAL", String.valueOf(ContractApi.globalLevel(player)), 0xFF22E558));

        // A faire maintenant : ce qui attend une action du joueur.
        ContractData contracts = ContractApi.data(player);
        int left = 0;
        int dailies = contracts.daily().size();
        for (ActiveContract contract : contracts.daily()) {
            if (!contract.done()) {
                left++;
            }
        }
        Card contractCard = Card.of(new ItemStack(Items.WRITABLE_BOOK), "Contrats du jour", List.of(
                        left == 0 ? "Tout est fait" : left + (left > 1 ? " restants" : " restant"), "",
                        (dailies - left) + " / " + dailies))
                .accent(0xFF2F5BEA).action("contracts").progress(dailies - left, dailies)
                .badge(left == 0 ? "" : String.valueOf(left)).state(left == 0 ? MenuView.DONE : MenuView.NORMAL);
        int rpgLevel = Rpg.level(Rpg.data(player).xp());
        long rpgInto = Rpg.xpInLevel(Rpg.data(player).xp());
        long rpgNeed = Rpg.xpToNext(rpgLevel);
        int points = Rpg.available(player);
        Card rpgCard = Card.of(new ItemStack(Items.TOTEM_OF_UNDYING), "Profil RPG", List.of("Niveau " + rpgLevel, "",
                        MoneyFormat.shortForm(rpgInto) + " / " + MoneyFormat.shortForm(rpgNeed) + " XP"))
                .accent(0xFFF3445D).action("rpg").progress(rpgInto, Math.max(1, rpgNeed))
                .badge(points > 0 ? "+" + points : "");
        List<Card> todo = List.of(contractCard, passCard(player), luckyCard(player), altarCard(player),
                loyaltyCard(player), rpgCard, fr.atraxterra.dohy.teammate.BotMenu.hubCard(player));
        int actionable = (left > 0 ? 1 : 0) + (points > 0 ? 1 : 0);
        for (Card card : todo) {
            if (card != contractCard && card != rpgCard && !card.badge().isEmpty()) {
                actionable++;
            }
        }

        // Les metiers : le niveau, la barre, le prochain deblocage.
        List<Card> jobs = new java.util.ArrayList<>();
        for (Job job : Job.values()) {
            int level = JobApi.progressLevel(player, job);
            String rank = fr.atraxterra.dohy.job.JobRebirth.rank(player, job);
            JobConfig.Unlock next = fr.atraxterra.dohy.job.JobGate.next(player, job);
            String line;
            if (next == null) {
                line = "Tout est debloque";
            } else {
                Component name = next.label().<Component>map(Component::literal).orElseGet(() ->
                        fr.atraxterra.dohy.ui.Gui.displayName(net.minecraft.resources.Identifier.parse(next.id())));
                // « Au niv. 15 : » dit ce que c'est : le prochain deblocage du metier, et quand.
                line = MenuView.text(Component.literal("Au niv. " + next.level() + " : ").append(name));
            }
            double progress = level >= JobApi.maxLevel() ? 1.0d : JobApi.progress(player, job);
            jobs.add(Card.of(new ItemStack(jobIcon(job)), job.display(), List.of(line))
                    .accent(jobColor(job)).badge((rank.isEmpty() ? "" : rank + " \u00B7 ") + "NIV. " + level)
                    .action("jobs:" + job.name())
                    .progress(Math.round(progress * 1000.0d), 1000));
        }

        // L'agenda : les prochaines heures qui comptent.
        List<Card> agenda = new java.util.ArrayList<>();
        java.time.ZonedDateTime now = java.time.ZonedDateTime.now(fr.atraxterra.dohy.util.RealClock.zone());
        long mineMinutes = fr.atraxterra.dohy.mine.Landes.minutesUntilReset();
        agenda.add(Card.of(new ItemStack(Items.OAK_SAPLING), "Remise des Landes", List.of("Dans " + until(mineMinutes)))
                .badge(hour(now.plusMinutes(mineMinutes))).accent(0xFF2BC4C4));
        java.time.ZonedDateTime eventNow = fr.atraxterra.dohy.faction.event.FactionEvents.now();
        fr.atraxterra.dohy.faction.event.FactionEventKind soonest = null;
        java.time.ZonedDateTime soonestTime = null;
        for (fr.atraxterra.dohy.faction.event.FactionEventKind kind
                : fr.atraxterra.dohy.faction.event.FactionEventKind.values()) {
            if (!kind.ready()) {
                continue;
            }
            java.time.ZonedDateTime at = kind.next(eventNow);
            if (soonestTime == null || at.isBefore(soonestTime)) {
                soonest = kind;
                soonestTime = at;
            }
        }
        if (soonest != null) {
            agenda.add(Card.of(new ItemStack(soonest.icon()), soonest.label(),
                            List.of(MoneyFormat.shortForm(soonest.elo()) + " ELO"))
                    .badge(day(soonestTime, eventNow).isEmpty() ? hour(soonestTime)
                            : day(soonestTime, eventNow) + soonestTime.getHour() + " H").accent(0xFFFAC400));
        }
        long contractMinutes = ContractApi.minutesUntilDailyReset();
        agenda.add(Card.of(new ItemStack(Items.WRITABLE_BOOK), "Nouveaux contrats", List.of())
                .badge(hour(now.plusMinutes(contractMinutes))).accent(0xFF2F5BEA));
        agenda.add(crystalCard(player));
        TrixiumContest.catchUp(player);
        TrixiumData trixium = TrixiumContest.data(player);
        long daysLeft = daysLeftInMonth();
        agenda.add(Card.of(new ItemStack(PalaItems.TRIXIUM.get()), "Fin du concours Trixium", List.of(
                        trixium.deposited() > 0 ? TrixiumContest.rank(player) + "e / " + (TrixiumRivals.COUNT + 1)
                                : "Pas encore de depot"))
                .badge(daysLeft + " J").accent(0xFFEC4FB5));

        // L'economie : l'argent qui travaille.
        double booster = Boosters.active(player);
        long boosterLeft = Boosters.remaining(player);
        // L'hotel des ventes : ce que le joueur a en vente, et ce qui l'attend.
        int selling = 0;
        int waiting = fr.atraxterra.dohy.auction.AuctionSales.unsold(player);
        for (fr.atraxterra.dohy.auction.AuctionData.Sale sale : fr.atraxterra.dohy.auction.AuctionSales.sales(player)) {
            if (sale.state() == fr.atraxterra.dohy.auction.AuctionData.Sale.ACTIVE) {
                selling++;
            }
        }
        List<Card> economy = List.of(
                Card.of(new ItemStack(Items.CHEST_MINECART), "Banque", Bank.banked(player) > 0 ? List.of(
                                MoneyFormat.shortForm(Bank.banked(player)) + " $",
                                "+" + MoneyFormat.shortForm(Bank.perDay(player)) + " / jour")
                                : List.of("Rien de depose"))
                        .accent(0xFFFAC400).action("bank"),
                Card.of(new ItemStack(Items.GOLD_BLOCK), booster > 1 ? "Booster x" + (long) booster : "Boutique",
                                List.of(booster > 1 ? "Encore " + until(boosterLeft) : "Aucun booster actif"))
                        .accent(0xFFFAC400).action("boutique").badge(booster > 1 ? "ACTIF" : "")
                        .state(booster > 1 ? MenuView.DONE : MenuView.NORMAL),
                Card.of(new ItemStack(Items.NAME_TAG), "Hotel des ventes", List.of(waiting > 0
                                ? waiting + (waiting > 1 ? " invendus a recuperer" : " invendu a recuperer")
                                : selling > 0 ? selling + (selling > 1 ? " objets en vente" : " objet en vente")
                                : "Raretes du jour, tes ventes"))
                        .accent(0xFFFAC400).action("market").badge(waiting > 0 ? String.valueOf(waiting) : ""),
                clickerCard(player));

        // Les menus en icones, comme sur Paladium : un clic l'ouvre, la pastille dit qu'il
        // attend le joueur. Le tableau de bord suit, en dessous.
        java.util.Map<String, String> badges = menuBadges(player, todo, economy);
        List<Card> menus = new java.util.ArrayList<>();
        for (Shortcuts.Entry entry : Shortcuts.all()) {
            menus.add(Card.of(ItemStack.EMPTY, entry.label(), List.of()).action(entry.target())
                    .accent(entry.accent()).tooltip(List.of(entry.hint()))
                    .badge(badges.getOrDefault(entry.target(), "")));
        }

        return new MenuView(id(), "Accueil", "", stats, List.of(
                new MenuView.Section("MENUS", "craft", MenuView.ICONS, menus),
                new MenuView.Section("A FAIRE|" + actionable, "upgrade", MenuView.GRID, todo),
                new MenuView.Section("TES METIERS", "resources", MenuView.ROWS | MenuView.HALF, jobs),
                new MenuView.Section("AGENDA", "craft", MenuView.AGENDA | MenuView.HALF, agenda),
                new MenuView.Section("ECONOMIE", "resources", MenuView.GRID, economy)), false);
    }

    /** Les pages de la barre laterale ({@code NavBadges}) dont la pastille va sur une icone. */
    private static final java.util.Map<String, String> NAV_TARGETS = java.util.Map.of(
            "contrats", "contracts", "pass", "pass", "boss", "altar", "metiers", "jobs", "rpg", "rpg",
            "encyclopedie", "encyclopedia", "trixium", "trixium", "hdv", "market", "kits", "kits");

    /**
     * Les pastilles des icones : celles des cartes de l'accueil qui demandent une action
     * (pas « ACTIF », pas une carte terminee), puis celles de la barre laterale pour le
     * reste (jetons de metier, fiches nouvelles, kits prets).
     */
    private static java.util.Map<String, String> menuBadges(ServerPlayer player, List<Card> todo,
                                                           List<Card> economy) {
        java.util.Map<String, String> badges = new java.util.HashMap<>();
        for (List<Card> cards : List.of(todo, economy)) {
            for (Card card : cards) {
                if (!card.badge().isEmpty() && card.state() != MenuView.DONE
                        && Shortcuts.find(card.action()) != null) {
                    badges.putIfAbsent(card.action(), card.badge());
                }
            }
        }
        for (java.util.Map.Entry<String, String> nav : fr.atraxterra.dohy.ui.NavBadges.of(player).badges()
                .entrySet()) {
            String target = NAV_TARGETS.get(nav.getKey());
            if (target != null) {
                badges.putIfAbsent(target, nav.getValue());
            }
        }
        return badges;
    }

    private static net.minecraft.world.item.Item jobIcon(Job job) {
        return switch (job) {
            case MINER -> Items.IRON_PICKAXE;
            case FARMER -> Items.WHEAT;
            case HUNTER -> Items.BOW;
            case ALCHEMIST -> Items.BLAZE_POWDER;
        };
    }

    private static int jobColor(Job job) {
        return switch (job) {
            case MINER -> 0xFFEF3926;
            case FARMER -> 0xFFFAC400;
            case HUNTER -> 0xFF2F5BEA;
            case ALCHEMIST -> 0xFFEC4FB5;
        };
    }

    /** « 1 h 36 », « 25 min », « 2 j 4 h ». */
    private static String until(long minutes) {
        long days = minutes / 1440L;
        long hours = minutes / 60L % 24L;
        if (days > 0) {
            return days + " j " + hours + " h";
        }
        if (hours > 0) {
            return hours + " h " + String.format(java.util.Locale.ROOT, "%02d", minutes % 60L);
        }
        return Math.max(1L, minutes) + " min";
    }

    /** L'heure d'un rendez-vous : « 16 H », « 16 H 30 », « MINUIT », « MIDI ». */
    private static String hour(java.time.ZonedDateTime at) {
        // Les minutes restantes sont arrondies : 23 h 59 annonce minuit.
        java.time.ZonedDateTime rounded = at.plusSeconds(90).withSecond(0).withNano(0);
        int minute = rounded.getMinute() / 5 * 5;
        String suffix = minute == 0 ? "" : " " + String.format(java.util.Locale.ROOT, "%02d", minute);
        if (minute == 0 && rounded.getHour() == 0) {
            return "MINUIT";
        }
        if (minute == 0 && rounded.getHour() == 12) {
            return "MIDI";
        }
        return rounded.getHour() + " H" + suffix;
    }

    /** Le jour en trois lettres s'il n'est pas aujourd'hui (« MAR »). */
    private static String day(java.time.ZonedDateTime at, java.time.ZonedDateTime now) {
        if (at.toLocalDate().equals(now.toLocalDate())) {
            return "";
        }
        return switch (at.getDayOfWeek()) {
            case MONDAY -> "LUN ";
            case TUESDAY -> "MAR ";
            case WEDNESDAY -> "MER ";
            case THURSDAY -> "JEU ";
            case FRIDAY -> "VEN ";
            case SATURDAY -> "SAM ";
            case SUNDAY -> "DIM ";
        };
    }

    /** Les jours restants avant la fin du mois (pass, concours). */
    private static long daysLeftInMonth() {
        java.time.ZonedDateTime now = fr.atraxterra.dohy.pass.PassSeason.now();
        java.time.ZonedDateTime end = now.withDayOfMonth(1).toLocalDate().plusMonths(1).atStartOfDay(now.getZone());
        return Math.max(0L, java.time.Duration.between(now, end).toDays());
    }

    /**
     * Le Grand cristal d'arcanium (Yggdrasil) : sa charge, sa surcharge ou l'evenement eveille. Un clic
     * ouvre l'arbre des maitrises (lecture seule : on debloque a l'Atelier).
     */
    private static Card crystalCard(ServerPlayer player) {
        net.minecraft.server.MinecraftServer server = player.level().getServer();
        fr.atraxterra.dohy.palamod.yggdrasil.Crystal.Data data = fr.atraxterra.dohy.palamod.yggdrasil.Crystal.data(server);
        long left = Math.max(0L, data.until() - System.currentTimeMillis());
        ItemStack icon = new ItemStack(fr.atraxterra.dohy.palamod.yggdrasil.PalaYggdrasil.CRYSTAL_ITEM.get());
        Card card = switch (data.phase()) {
            case fr.atraxterra.dohy.palamod.yggdrasil.Crystal.ACTIVE -> {
                fr.atraxterra.dohy.palamod.yggdrasil.MasteryConfig.Event event =
                        fr.atraxterra.dohy.palamod.yggdrasil.MasteryConfig.crystal().event(data.event());
                yield Card.of(icon, event == null ? "Eveil du cristal" : event.name(),
                                List.of("Fin dans " + until(Math.max(1L, left / 60_000L))))
                        .badge("EVEIL").accent(event == null ? 0xFFC38BFF : event.color())
                        .state(MenuView.DONE);
            }
            case fr.atraxterra.dohy.palamod.yggdrasil.Crystal.OVERCHARGE -> Card.of(icon, "Surcharge du cristal",
                    List.of("Eveil dans " + Math.max(1L, left / 1000L) + " s")).badge("IMMINENT").accent(0xFFC38BFF);
            case fr.atraxterra.dohy.palamod.yggdrasil.Crystal.COOLDOWN -> Card.of(icon, "Grand cristal",
                    List.of("Au repos, encore " + until(Math.max(1L, left / 60_000L)))).accent(0xFF8A7FA8);
            default -> {
                int target = fr.atraxterra.dohy.palamod.yggdrasil.Crystal.target(server);
                int percent = (int) Math.min(100L, Math.round(data.charge() * 100.0d / Math.max(1, target)));
                yield Card.of(icon, "Grand cristal", List.of("Charge " + (int) Math.min(target, data.charge())
                                + " / " + target)).badge(percent + " %").accent(0xFFC38BFF);
            }
        };
        return card.action("masteries");
    }

    /** Le clicker : ses ClicCoins et sa production, s'il a deja servi. */
    private static Card clickerCard(ServerPlayer player) {
        var data = player.getExistingDataOrNull(fr.atraxterra.dohy.DoHyAttachments.CLICKER.get());
        boolean started = data != null && !data.isEmpty();
        return Card.of(new ItemStack(Items.COOKIE), "Clicker", started ? List.of(
                        fr.atraxterra.dohy.palamod.clicker.ClickerFormat.compact(data.points()) + " ClicCoins",
                        "+" + fr.atraxterra.dohy.palamod.clicker.ClickerFormat.rate(data.rps()) + " / s")
                        : List.of("Nourris les namuus"))
                .accent(0xFFFAC400).action("clicker");
    }

    /** Les succes : combien sont valides. */
    private static Card achievementCard(ServerPlayer player) {
        int done = Achievements.data(player).doneCount();
        int total = Achievements.total();
        return Card.of(new ItemStack(Items.GOLDEN_APPLE), "Succes", List.of(done + " / " + total + " valides",
                        "Une prime par succes"))
                .accent(0xFFFAC400).action("achievements").progress(done, total);
    }

    /** Le calendrier de fidelite (PalaLoyalty) : le jour du cycle, et ce qui attend d'etre reclame. */
    private static Card loyaltyCard(ServerPlayer player) {
        fr.atraxterra.dohy.palamod.loyalty.DailyRewards.State state =
                fr.atraxterra.dohy.palamod.loyalty.DailyRewards.refresh(player);
        int days = fr.atraxterra.dohy.palamod.loyalty.LoyaltyConfig.calendar().cycleDays();
        int waiting = state.claimableCount();
        int claimed = Integer.bitCount(state.claimed());
        return Card.of(new ItemStack(fr.atraxterra.dohy.palamod.loyalty.PalaLoyalty.GOLD_TOKEN.get()), "Fidelite",
                        List.of(waiting > 0 ? waiting + (waiting > 1 ? " jours a reclamer" : " jour a reclamer")
                                : "Reviens demain", "", claimed + " / " + days))
                .accent(0xFFFAC400).action("loyalty").progress(claimed, Math.max(1, days))
                .badge(waiting > 0 ? String.valueOf(waiting) : "")
                .state(claimed >= days ? MenuView.DONE : MenuView.NORMAL);
    }

    /** Le pass du mois : le niveau, et les recompenses a recuperer. */
    /** Les boss de metier : combien attendent dans l'arene, combien sont en route. */
    private static Card altarCard(ServerPlayer player) {
        int ready = 0;
        int coming = 0;
        for (fr.atraxterra.dohy.job.Job job : fr.atraxterra.dohy.job.Job.values()) {
            switch (fr.atraxterra.dohy.jobboss.JobBossApi.state(player, job)) {
                case READY -> ready++;
                case COMING -> coming++;
                default -> {
                }
            }
        }
        String readyJob = "";
        for (fr.atraxterra.dohy.job.Job job : fr.atraxterra.dohy.job.Job.values()) {
            if (fr.atraxterra.dohy.jobboss.JobBossApi.state(player, job)
                    == fr.atraxterra.dohy.jobboss.JobBossApi.State.READY) {
                readyJob = job.display();
                break;
            }
        }
        return Card.of(new ItemStack(Items.IRON_SWORD), "Boss de metier", List.of(
                        ready > 0 ? "Gardien du " + readyJob : coming > 0 ? coming + " en route" : "Une offrande a l'autel"))
                .accent(0xFFFF6F00).action("altar").badge(ready > 0 ? "PRET" : "");
    }

    /** Le Lucky Pass : le lancer gratuit du jour, ou l'heure du prochain. */
    private static Card luckyCard(ServerPlayer player) {
        boolean ready = fr.atraxterra.dohy.palamod.lucky.LuckyPass.available(player);
        return Card.of(fr.atraxterra.dohy.palamod.lucky.LuckyType.PALADIUM.stack(1), "Lucky Pass", List.of(
                        ready ? "Un lancer gratuit" : "Prochain lancer dans " + until(ContractApi.minutesUntilDailyReset())))
                .accent(0xFF22E558).action("lucky").badge(ready ? "PRET" : "")
                .state(ready ? MenuView.NORMAL : MenuView.DONE);
    }

    private static Card passCard(ServerPlayer player) {
        fr.atraxterra.dohy.pass.PassApi.rollIfDue(player);
        fr.atraxterra.dohy.pass.PassData data = fr.atraxterra.dohy.pass.PassApi.data(player);
        int season = data.isEmpty() ? fr.atraxterra.dohy.pass.PassSeason.current() : data.season();
        int level = fr.atraxterra.dohy.pass.PassApi.level(data);
        int levels = fr.atraxterra.dohy.pass.PassConfig.config().levels();
        int claimable = fr.atraxterra.dohy.pass.PassApi.claimable(player);
        fr.atraxterra.dohy.pass.Relic relic = fr.atraxterra.dohy.pass.PassApi.relic(season);
        return Card.of(fr.atraxterra.dohy.pass.DoHyPass.relic(relic, season),
                        "Pass " + fr.atraxterra.dohy.pass.PassSeason.ofMonth(season), List.of(
                        claimable > 0 ? claimable + (claimable > 1 ? " recompenses" : " recompense") : "Niveau " + level,
                        "", "NIVEAU " + level + " / " + levels + "|" + daysLeftInMonth() + " J"))
                .accent(0xFFEC4FB5).action("pass").progress(level, levels)
                .badge(claimable > 0 ? "+" + claimable : "");
    }

    /** Le concours Trixium : le rang du mois, et les paliers a recuperer. */
    private static Card trixiumCard(ServerPlayer player) {
        TrixiumContest.catchUp(player);
        TrixiumData data = TrixiumContest.data(player);
        int claimable = TrixiumContest.claimable(player);
        return Card.of(new ItemStack(PalaItems.TRIXIUM.get()), "Concours Trixium", List.of(
                        data.deposited() > 0 ? "Rang " + TrixiumContest.rank(player) + " / "
                                + (TrixiumRivals.COUNT + 1) : "Pas encore de depot",
                        MoneyFormat.shortForm(data.deposited()) + " trixium ce mois"))
                .accent(0xFF2BC4C4).action("trixium").badge(claimable > 0 ? "+" + claimable : "");
    }

    /** Ta nation : son rang et ses terres, sa ligue ; sans nation, l'invitation a la fonder. */
    private static Card factionCard(ServerPlayer player) {
        fr.atraxterra.dohy.faction.Nation nation = fr.atraxterra.dohy.faction.Nation.of(player);
        if (!nation.exists()) {
            return Card.of(new ItemStack(Items.BANNER.pick(net.minecraft.world.item.DyeColor.WHITE)), "Ma nation",
                            List.of("Fonde la tienne", fr.atraxterra.dohy.faction.FactionApi.CREATION_COST
                                    + " lingots de paladium"))
                    .accent(0xFFEC4FB5).action("faction");
        }
        fr.atraxterra.dohy.faction.NationRank rank = nation.rank();
        String lands = nation.earth() ? nation.countries().size() + " pays" : nation.claims() + " claims";
        return Card.of(nation.banner(), nation.name(), List.of(rank.label() + " · " + lands,
                        "Ligue " + nation.league().label() + " · " + MoneyFormat.shortForm(nation.elo()) + " ELO"))
                .accent(rank.color()).action("faction");
    }

    /**
     * Les menus que les boutons de l'inventaire et la barre laterale peuvent ouvrir : ceux
     * du catalogue des raccourcis, les memes que les icones de ce menu.
     */
    private static final java.util.Set<String> INVENTORY_TARGETS = Shortcuts.targets();

    /**
     * Ouvre le menu demande par un bouton de l'inventaire ({@code InventoryNav}) ou par
     * la barre laterale (verbe {@code nav}).
     *
     * <p>{@code hub} ouvre ce menu-ci ; une page de la nation passe par ses onglets ; les
     * autres passent par les memes cartes que le menu principal, donc par les memes
     * regles. Un nom hors de la liste ne fait rien : il vient du client.
     */
    public static void openTarget(ServerPlayer player, String target) {
        if ("hub".equals(target)) {
            INSTANCE.open(player);
        } else if (NATION_PAGES.contains(target)) {
            openNationPage(player, target);
        } else if (INVENTORY_TARGETS.contains(target)) {
            INSTANCE.card(player, target, 0);
        }
    }

    /** Les pages de la nation que la barre laterale ouvre : celles de sa rangee d'onglets. */
    private static final java.util.Set<String> NATION_PAGES = java.util.Set.of(
            fr.atraxterra.dohy.faction.FactionMenus.TERRITORY, fr.atraxterra.dohy.faction.FactionMenus.ORGANISATION,
            fr.atraxterra.dohy.faction.FactionMenus.DIPLOMACY, fr.atraxterra.dohy.faction.FactionMenus.TECHNOLOGY,
            fr.atraxterra.dohy.faction.FactionMenus.ENTERPRISES, fr.atraxterra.dohy.faction.FactionMenus.ECONOMY,
            fr.atraxterra.dohy.faction.FactionMenus.EVENTS, fr.atraxterra.dohy.faction.FactionMenus.RANKING);

    /**
     * Une page de la nation, depuis la barre laterale : comme un clic sur son onglet, elle
     * ne s'ouvre que si la nation du joueur la lui propose ; sinon la page de la nation, qui
     * mene a sa fondation.
     */
    private static void openNationPage(ServerPlayer player, String path) {
        if (fr.atraxterra.dohy.faction.FactionApi.has(player)) {
            for (MenuView.Tab tab : fr.atraxterra.dohy.faction.FactionMenus.tabs(player, path)) {
                if (!tab.action().equals("tab:" + path)) {
                    continue;
                }
                net.minecraft.resources.Identifier id = UiNet.id(path);
                for (MenuController menu : Menus.all()) {
                    if (menu.id().equals(id)) {
                        menu.open(player);
                        return;
                    }
                }
            }
        }
        fr.atraxterra.dohy.faction.FactionMenus.Overview.INSTANCE.open(player);
    }

    @Override
    protected void card(ServerPlayer player, String key, int button) {
        if (key.startsWith("jobs:")) {
            try {
                JobsController.openDetail(player, Job.valueOf(key.substring(5)));
            } catch (IllegalArgumentException unknown) {
                JobsController.open(player);
            }
            return;
        }
        switch (key) {
            case "serveurs" -> fr.atraxterra.dohy.spawn.ServerSelector.INSTANCE.open(player);
            case "encyclopedia" -> fr.atraxterra.dohy.guide.EncyclopediaMenu.openIndex(player);
            case "teammate" -> fr.atraxterra.dohy.teammate.BotMenu.INSTANCE.open(player);
            case "pass" -> fr.atraxterra.dohy.pass.PassMenu.INSTANCE.open(player);
            case "lucky" -> fr.atraxterra.dohy.palamod.lucky.LuckyPass.open(player);
            case "altar" -> fr.atraxterra.dohy.jobboss.JobBossMenu.INSTANCE.openFromAfar(player);
            case "plans" -> fr.atraxterra.dohy.guide.EncyclopediaMenu.openEntry(player, "plans");
            case "faction" -> fr.atraxterra.dohy.faction.FactionMenus.Overview.INSTANCE.open(player);
            case "trixium" -> TrixiumMenu.INSTANCE.open(player);
            case "achievements" -> AchievementMenu.INSTANCE.open(player);
            case "spawn" -> {
                UiNet.close(player);
                fr.atraxterra.dohy.spawn.SpawnApi.toggle(player);
            }
            case "shop" -> ShopController.open(player);
            case "sell" -> fr.atraxterra.dohy.shop.SellController.INSTANCE.open(player);
            case "boutique" -> BoutiqueController.INSTANCE.open(player);
            case "market" -> fr.atraxterra.dohy.auction.AuctionController.INSTANCE.open(player);
            case "bank" -> BankController.INSTANCE.open(player);
            case "clicker" -> fr.atraxterra.dohy.palamod.clicker.Clicker.open(player);
            case "contracts" -> ContractsController.INSTANCE.open(player);
            case "jobs" -> JobsController.open(player);
            case "collections" -> CollectionsController.INSTANCE.open(player);
            case "museum" -> MuseumController.INSTANCE.open(player);
            case "upgrades" -> UpgradesController.INSTANCE.open(player);
            case "grades" -> fr.atraxterra.dohy.grade.GradesController.INSTANCE.open(player);
            case "kits" -> fr.atraxterra.dohy.kits.PlayerKitsMenu.INSTANCE.open(player);
            case "loyalty" -> fr.atraxterra.dohy.palamod.loyalty.DailyRewards.open(player);
            case "masteries" -> fr.atraxterra.dohy.palamod.yggdrasil.Mastery.openReadOnly(player);
            case "pet" -> fr.atraxterra.dohy.palamod.pet.PetMenu.open(player);
            case "rpg" -> {
                UiNet.forget(player);
                RpgMenu.INSTANCE.open(player);
            }
            default -> {
            }
        }
    }
}
