package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HudAnchor;
import fr.atraxterra.dohy.client.helios.hud.TextWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;

/**
 * Latence ({@code ModulePing} du jar) : le temps de reponse du serveur, en vert sous 80 ms, en
 * jaune sous 150, en rouge au-dela.
 */
public final class PingModule extends HeliosModule {

    public static final PingModule INSTANCE = new PingModule();

    private PingModule() {
        super("ping");
        name("Latence");
        description("Affiche le temps de reponse du serveur, en vert, jaune ou rouge selon sa valeur.");
        category(HeliosCategory.INFORMATION);
        widget(TextWidget.create(() -> format(ping())).preview(() -> format(42)))
                .anchor(HudAnchor.TOP_LEFT)
                .visibleWhen(() -> ping() >= 0)
                .hiddenReason("Latence inconnue sur ce serveur.");
    }

    static String format(int ping) {
        String color = ping < 80 ? "§a" : ping < 150 ? "§e" : "§c";
        return color + ping + "§r ms";
    }

    static int ping() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener connection = minecraft.getConnection();
        if (connection == null || minecraft.player == null) {
            return -1;
        }
        PlayerInfo info = connection.getPlayerInfo(minecraft.player.getUUID());
        return info == null ? -1 : info.getLatency();
    }
}
