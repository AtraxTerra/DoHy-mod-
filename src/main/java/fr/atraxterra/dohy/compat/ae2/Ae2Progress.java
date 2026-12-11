package fr.atraxterra.dohy.compat.ae2;

import appeng.api.parts.IPart;
import appeng.helpers.WirelessTerminalMenuHost;
import appeng.menu.me.common.MEStorageMenu;
import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.palamod.achievement.Achievements;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Ce que seul AE2 peut dire aux succes de DoHy : le joueur a ouvert une borne ME branchee sur un
 * reseau en ligne (alimente, son canal attribue). Une borne posee sur un cable ou une borne sans
 * fil ; pas le coffre ME ni la cellule portable, qui ne voient que leur propre disque.
 *
 * <p>Ecoute seulement si AE2 est charge ({@link Ae2Compat}). AE2 est en alpha : si une mise a jour
 * deplace ses classes, l'erreur est notee une fois et la verification s'arrete, au lieu de faire
 * tomber le serveur chaque seconde.
 */
public final class Ae2Progress {

    private static volatile boolean broken;

    private Ae2Progress() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(Ae2Progress::onTick);
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (broken || !(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0) {
            return;
        }
        try {
            if (player.containerMenu instanceof MEStorageMenu menu
                    && (menu.getHost() instanceof IPart || menu.getHost() instanceof WirelessTerminalMenuHost<?>)
                    && menu.getLinkStatus().connected()) {
                Achievements.reached(player, Achievements.AE2_ONLINE_TERMINAL, 1L);
            }
        } catch (LinkageError error) {
            broken = true;
            DoHy.LOGGER.warn("AE2 : borne ME illisible, le succes du reseau ne se verifie plus ({})",
                    error.toString());
        }
    }
}
