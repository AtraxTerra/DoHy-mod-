package fr.atraxterra.dohy.client;

import com.mojang.logging.LogUtils;
import fr.atraxterra.dohy.client.atlas.AtlasClient;
import fr.atraxterra.dohy.client.ui.UiClient;
import fr.atraxterra.dohy.earth.EarthData;
import fr.atraxterra.dohy.earth.EarthNations;
import fr.atraxterra.dohy.earth.NationMenu;
import fr.atraxterra.dohy.faction.ClaimShop;
import fr.atraxterra.dohy.faction.FactionApi;
import fr.atraxterra.dohy.faction.FactionBranch;
import fr.atraxterra.dohy.faction.FactionMenus;
import fr.atraxterra.dohy.faction.FactionPerks;
import fr.atraxterra.dohy.faction.FactionTree;
import fr.atraxterra.dohy.guide.ariane.Ariane;
import fr.atraxterra.dohy.spawn.SpawnApi;
import fr.atraxterra.dohy.ui.view.UiNet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.slf4j.Logger;

/** Temporaire : claims doubles et achetes, achat de pays (2026-12-12). */
public final class ShotSamples {
    private static final Logger LOG = LogUtils.getLogger();
    private static long bank;
    private static int cap;
    private static int france;
    private static int neighbour;
    private static int third;

    private ShotSamples() {
    }

    private static ShotHarness.Shot server(String name, int extra, Consumer<ServerPlayer> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> {
                try {
                    action.accept(server.getPlayerList().getPlayers().get(0));
                } catch (Throwable t) {
                    LOG.error("dohy-shots: ECHEC serveur " + name, t);
                }
            });
            return null;
        });
    }

    private static ShotHarness.Shot client(String name, int extra, Function<Minecraft, Screen> action) {
        return new ShotHarness.Shot(name, () -> {
            ShotHarness.extraWait = extra;
            try {
                return action.apply(Minecraft.getInstance());
            } catch (Throwable t) {
                LOG.error("dohy-shots: ECHEC client " + name, t);
                return null;
            }
        });
    }

    /** Un clic sur une carte, envoye comme le client l'envoie (la confirmation est cote client). */
    private static ShotHarness.Shot click(String name, int extra, String view, String key) {
        return client(name, extra, minecraft -> {
            UiClient.send(UiNet.id(view), "card", key, 0);
            return null;
        });
    }

    private static void command(ServerPlayer player, String command) {
        MinecraftServer server = player.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static void check(String what, long expected, long actual) {
        LOG.info("dohy-shots: ATTENDU {} : {} (vu {}) -> {}", what, expected, actual,
                expected == actual ? "OK" : "ECHEC");
    }

    private static void check(String what, boolean ok, String detail) {
        LOG.info("dohy-shots: ATTENDU {} : {} -> {}", what, detail, ok ? "OK" : "ECHEC");
    }

    private static long bank(ServerPlayer player) {
        return FactionApi.data(player).bank();
    }

    /** Le prix attendu des claims n..n+k-1 : 10 000 + 2 000 n chacun. */
    private static long claimsPrice(long first, int count) {
        long sum = 0L;
        for (long n = first; n < first + count; n++) {
            sum += 10_000L + 2_000L * n;
        }
        return sum;
    }

    private static int id(String name) {
        EarthData.Country country = EarthNations.lookup(name);
        return country == null ? 0 : country.id();
    }

    static void register() {
        ShotHarness.SHOTS.add(server("c_depart", 60, player -> {
            Ariane.skip(player);
            command(player, "time set noon");
            command(player, "weather clear 1000000");
            command(player, "gamerule advance_time false");
            Minecraft.getInstance().execute(() -> AtlasClient.options().minimap = false);
            LOG.info("dohy-shots: carte de la Terre active : {}", EarthNations.active());
            SpawnApi.leave(player);
        }));
        // 1. une nation : 10 claims de base (5 avant), l'arbre double
        ShotHarness.SHOTS.add(server("s01_nation", 40, player -> {
            player.setGameMode(GameType.CREATIVE);
            String refusal = FactionApi.create(player, "Testeurs", "", List.of(), 14);
            player.setGameMode(GameType.SURVIVAL);
            check("fondation", refusal == null, refusal == null ? "fondee" : refusal);
            check("base", 10L, FactionPerks.BASE_CLAIMS);
            check("claims permis sans arbre", 10L, FactionApi.claimCap(player));
            String global = FactionTree.tiers(FactionBranch.GLOBAL).get(0).rewards().stream()
                    .map(FactionTree.Reward::label).filter(label -> label.contains("claims")).findFirst().orElse("");
            String defense = "";
            for (FactionTree.Tier tier : FactionTree.tiers(FactionBranch.DEFENSE)) {
                for (FactionTree.Reward reward : tier.rewards()) {
                    if (defense.isEmpty() && reward.label().contains("claims")) {
                        defense = reward.label();
                    }
                }
            }
            check("arbre, Globale palier 1 (2 emplacements)", global.equals("+8 claims"), global);
            check("arbre, premiere recompense de la Defense", defense.equals("+20 claims"), defense);
            FactionApi.creditBank(player, 50_000_000L, "essai");
            bank = bank(player);
            cap = FactionApi.claimCap(player);
        }));
        // 2. l'onglet Territoire : CLAIMS EN PLUS
        ShotHarness.SHOTS.add(server("s02_territoire", 80, player -> FactionMenus.Claims.INSTANCE.open(player)));
        // 3. +1 claim : 10 000 $
        ShotHarness.SHOTS.add(click("s03_achat_1", 40, "faction_claims", "buyclaims:1"));
        ShotHarness.SHOTS.add(server("s03b_verif", 10, player -> {
            check("prix du premier claim", claimsPrice(0, 1), bank - bank(player));
            check("claims permis", cap + 1L, FactionApi.claimCap(player));
            check("claims achetes", 1L, ClaimShop.bought(FactionApi.data(player)));
            bank = bank(player);
            cap = FactionApi.claimCap(player);
        }));
        // 4. +5 claims : 12 000 + 14 000 + 16 000 + 18 000 + 20 000
        ShotHarness.SHOTS.add(click("s04_achat_5", 60, "faction_claims", "buyclaims:5"));
        ShotHarness.SHOTS.add(server("s04b_verif", 10, player -> {
            check("prix de cinq claims", claimsPrice(1, 5), bank - bank(player));
            check("claims permis", cap + 5L, FactionApi.claimCap(player));
            bank = bank(player);
            cap = FactionApi.claimCap(player);
        }));
        // 5. /f claim acheter 10
        ShotHarness.SHOTS.add(server("s05_commande", 40, player -> {
            MinecraftServer server = player.level().getServer();
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "f claim acheter 10");
        }));
        ShotHarness.SHOTS.add(server("s05b_verif", 20, player -> {
            check("prix de dix claims par la commande", claimsPrice(6, 10), bank - bank(player));
            check("claims permis", cap + 10L, FactionApi.claimCap(player));
            check("claims achetes", 16L, ClaimShop.bought(FactionApi.data(player)));
            FactionMenus.Claims.INSTANCE.open(player);
        }));
        // 6. sur la Terre : la capitale en France, dans un claim
        ShotHarness.SHOTS.add(server("s06_france", 80, player -> {
            player.closeContainer();
            france = id("France");
            int[] heart = EarthNations.heart(player.level().getServer(), france);
            check("France trouvee", france != 0 && heart != null, "id " + france);
            command(player, "execute in minecraft:overworld run tp " + player.getScoreboardName() + " "
                    + heart[0] + " -60 " + heart[1]);
        }));
        ShotHarness.SHOTS.add(server("s06b_capitale", 40, player -> {
            String claim = FactionApi.claim(player);
            String capital = EarthNations.setCapital(player);
            check("claim et capitale", claim == null && capital == null, claim + " / " + capital);
            bank = bank(player);
            cap = FactionApi.claimCap(player);
            NationMenu.INSTANCE.open(player);
        }));
        // 7. acheter la France : 1 000 $ le point
        ShotHarness.SHOTS.add(server("s07_prix", 10, player -> {
            long cost = EarthNations.cost(player.level().getServer(), france);
            check("prix de la France", cost * 1_000L, EarthNations.buyPrice(player, france));
            String far = EarthNations.buyRefusal(player, id("Japon"));
            check("le Japon avant la France", far != null && far.contains("capitale"), String.valueOf(far));
        }));
        // l'id de la France n'est connu qu'en jeu : le clic se compose au moment de partir
        ShotHarness.SHOTS.add(client("s07d_clic_france", 60, minecraft -> {
            UiClient.send(UiNet.id("faction_nations"), "card", "buy:" + france, 0);
            return null;
        }));
        ShotHarness.SHOTS.add(server("s07e_verif", 20, player -> {
            long cost = EarthNations.cost(player.level().getServer(), france);
            check("France a la faction", EarthNations.heldBy(player).contains(france),
                    String.valueOf(EarthNations.heldBy(player)));
            check("paye pour la France", cost * 1_000L, bank - bank(player));
            check("claim du pays", cap + 1L, FactionApi.claimCap(player));
            List<Integer> targets = EarthNations.targets(player);
            neighbour = targets.isEmpty() ? 0 : targets.get(0);
            third = targets.size() > 1 ? targets.get(1) : 0;
            LOG.info("dohy-shots: voisins achetables : {} (le premier {}, puis {})", targets.size(),
                    EarthNations.countryName(neighbour), EarthNations.countryName(third));
            String far = EarthNations.buyRefusal(player, id("Japon"));
            check("le Japon, trop loin", far != null && far.contains("Trop loin"), String.valueOf(far));
            String again = EarthNations.buyRefusal(player, france);
            check("la France, deja a toi", again != null && again.contains("deja a toi"), String.valueOf(again));
            bank = bank(player);
            cap = FactionApi.claimCap(player);
            NationMenu.INSTANCE.open(player);
        }));
        // 8. un voisin, d'affilee
        ShotHarness.SHOTS.add(client("s08_voisin", 60, minecraft -> {
            UiClient.send(UiNet.id("faction_nations"), "card", "buy:" + neighbour, 0);
            return null;
        }));
        ShotHarness.SHOTS.add(server("s08b_verif", 20, player -> {
            long cost = EarthNations.cost(player.level().getServer(), neighbour);
            check("voisin a la faction", EarthNations.heldBy(player).contains(neighbour),
                    EarthNations.countryName(neighbour));
            check("paye pour le voisin", cost * 1_000L, bank - bank(player));
            check("claims permis", cap + 1L, FactionApi.claimCap(player));
            bank = bank(player);
            NationMenu.INSTANCE.open(player);
        }));
        // 9. par la commande, avec le nom
        ShotHarness.SHOTS.add(server("s09_commande", 40, player -> {
            MinecraftServer server = player.level().getServer();
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "f pays acheter "
                    + EarthNations.countryName(third));
        }));
        ShotHarness.SHOTS.add(server("s09b_verif", 20, player -> {
            check("troisieme pays par la commande", EarthNations.heldBy(player).contains(third),
                    EarthNations.countryName(third) + " ; tenus : " + EarthNations.heldBy(player).size());
            check("paye pour le troisieme", EarthNations.cost(player.level().getServer(), third) * 1_000L,
                    bank - bank(player));
            NationMenu.INSTANCE.open(player);
        }));
        // 10. une banque vide : les cartes ACHETER grisees, l'achat refuse
        ShotHarness.SHOTS.add(server("s10_banque_vide", 60, player -> {
            long all = bank(player);
            FactionApi.payFromBank(player, all, "essai");
            List<Integer> targets = EarthNations.targets(player);
            int next = targets.isEmpty() ? 0 : targets.get(0);
            String refusal = EarthNations.buyRefusal(player, next);
            check("banque vide", refusal != null && refusal.contains("banque"), String.valueOf(refusal));
            List<Integer> before = new ArrayList<>(EarthNations.heldBy(player));
            String bought = EarthNations.buy(player, next);
            check("rien n'est achete", bought != null && EarthNations.heldBy(player).equals(before),
                    String.valueOf(bought));
            NationMenu.INSTANCE.open(player);
        }));
        ShotHarness.SHOTS.add(server("fin", 20, player -> player.closeContainer()));
    }
}
