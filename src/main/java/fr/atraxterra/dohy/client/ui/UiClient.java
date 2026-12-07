package fr.atraxterra.dohy.client.ui;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.atraxterra.dohy.client.ui.screen.CrateScreen;
import fr.atraxterra.dohy.client.ui.screen.MenuScreen;
import fr.atraxterra.dohy.client.ui.screen.ShopScreen;
import fr.atraxterra.dohy.ui.view.CrateView;
import fr.atraxterra.dohy.ui.view.MenuView;
import fr.atraxterra.dohy.ui.view.ShopView;
import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.ui.view.UiView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** Le cote client du kit : ouvrir l'ecran d'une vue, envoyer une action. */
@EventBusSubscriber(value = Dist.CLIENT)
public final class UiClient {

    private static final Map<Identifier, Function<UiView, Screen>> SCREENS = new HashMap<>();

    static {
        SCREENS.put(ShopView.ID, view -> new ShopScreen((ShopView) view));
        SCREENS.put(CrateView.ID, view -> new CrateScreen((CrateView) view));
        SCREENS.put(fr.atraxterra.dohy.palamod.clicker.ClickerView.ID,
                view -> new fr.atraxterra.dohy.client.ui.screen.ClickerScreen(
                        (fr.atraxterra.dohy.palamod.clicker.ClickerView) view));
        SCREENS.put(fr.atraxterra.dohy.palamod.fishing.FishingView.ID,
                view -> new fr.atraxterra.dohy.client.ui.screen.FishingScreen(
                        (fr.atraxterra.dohy.palamod.fishing.FishingView) view));
        // Fallendor : l'ecran des strates de la V13.
        SCREENS.put(fr.atraxterra.dohy.fallendor.StrataView.ID,
                view -> new fr.atraxterra.dohy.client.fallendor.StrataScreen(
                        (fr.atraxterra.dohy.fallendor.StrataView) view));
        // La fidelite (PalaLoyalty) : le calendrier de sept jours.
        SCREENS.put(fr.atraxterra.dohy.palamod.loyalty.LoyaltyView.ID,
                view -> new fr.atraxterra.dohy.client.loyalty.DailyRewardScreen(
                        (fr.atraxterra.dohy.palamod.loyalty.LoyaltyView) view));
        // Yggdrasil : l'Atelier des maitrises.
        SCREENS.put(fr.atraxterra.dohy.palamod.yggdrasil.MasteryView.ID,
                view -> new fr.atraxterra.dohy.client.yggdrasil.MasteryScreen(
                        (fr.atraxterra.dohy.palamod.yggdrasil.MasteryView) view));
        // PalaCommunityEvent : l'ecran d'un evenement communautaire.
        SCREENS.put(fr.atraxterra.dohy.communaute.CommunityView.ID,
                view -> new fr.atraxterra.dohy.client.communaute.CommunityScreen(
                        (fr.atraxterra.dohy.communaute.CommunityView) view));
        // PalaFoundry : la Fonderie ancestrale.
        SCREENS.put(fr.atraxterra.dohy.palamod.foundry.FoundryView.ID,
                view -> new fr.atraxterra.dohy.client.foundry.FoundryScreen(
                        (fr.atraxterra.dohy.palamod.foundry.FoundryView) view));
        // Les familiers : le menu, la roue des actives et l'apprivoisement.
        SCREENS.put(fr.atraxterra.dohy.palamod.pet.PetView.ID,
                view -> new fr.atraxterra.dohy.client.pet.PetScreen((fr.atraxterra.dohy.palamod.pet.PetView) view));
        SCREENS.put(fr.atraxterra.dohy.palamod.pet.PetWheelView.ID,
                view -> new fr.atraxterra.dohy.client.pet.PetWheelScreen(
                        (fr.atraxterra.dohy.palamod.pet.PetWheelView) view));
        SCREENS.put(fr.atraxterra.dohy.palamod.pet.TamingView.ID,
                view -> new fr.atraxterra.dohy.client.pet.TamingScreen(
                        (fr.atraxterra.dohy.palamod.pet.TamingView) view));
        SCREENS.put(fr.atraxterra.dohy.faction.FactionEditView.ID,
                view -> new fr.atraxterra.dohy.client.ui.screen.FactionEditScreen(
                        (fr.atraxterra.dohy.faction.FactionEditView) view));
        SCREENS.put(fr.atraxterra.dohy.palamod.lucky.LuckyBlockView.ID,
                view -> new fr.atraxterra.dohy.client.lucky.LuckyBlockScreen(
                        (fr.atraxterra.dohy.palamod.lucky.LuckyBlockView) view));
        SCREENS.put(fr.atraxterra.dohy.palamod.lucky.LuckyPassView.ID,
                view -> new fr.atraxterra.dohy.client.lucky.LuckyPassScreen(
                        (fr.atraxterra.dohy.palamod.lucky.LuckyPassView) view));
        SCREENS.put(fr.atraxterra.dohy.palamod.dungeon.RpgView.ID,
                view -> new fr.atraxterra.dohy.client.rpg.RpgProfileScreen(
                        (fr.atraxterra.dohy.palamod.dungeon.RpgView) view));
        // ProfileMod : le profil et la vitrine.
        SCREENS.put(fr.atraxterra.dohy.profile.ProfileView.ID,
                view -> new fr.atraxterra.dohy.client.profile.ProfileScreen(
                        (fr.atraxterra.dohy.profile.ProfileView) view));
        // L'arbre du golem : la page du kit, dessinee comme l'arbre de GuardianGolem.
        SCREENS.put(fr.atraxterra.dohy.ui.view.UiNet.id("golem_tree"),
                view -> new fr.atraxterra.dohy.client.ui.screen.GolemTreeScreen((MenuView) view));
        // Le menu des choix du golem : la page du kit, dessinee comme le « Menu Choix » de GuardianGolem.
        SCREENS.put(fr.atraxterra.dohy.ui.view.UiNet.id("golem_choices"),
                view -> new fr.atraxterra.dohy.client.ui.screen.GolemChoiceScreen((MenuView) view));
        // La monture : l'accueil de Mount 6.1.0.
        SCREENS.put(fr.atraxterra.dohy.palamod.mount.MountHomeView.ID,
                view -> new fr.atraxterra.dohy.client.ui.screen.MountHomeScreen(
                        (fr.atraxterra.dohy.palamod.mount.MountHomeView) view));
        // Et l'enclos (l'ETABLE du jar).
        SCREENS.put(fr.atraxterra.dohy.palamod.mount.MountBarnView.ID,
                view -> new fr.atraxterra.dohy.client.ui.screen.MountBarnScreen(
                        (fr.atraxterra.dohy.palamod.mount.MountBarnView) view));
        SCREENS.put(fr.atraxterra.dohy.palamod.lucky.OneMillionView.ID,
                view -> new fr.atraxterra.dohy.client.lucky.OneMillionScreen(
                        (fr.atraxterra.dohy.palamod.lucky.OneMillionView) view));
    }

    private UiClient() {
    }

    @SubscribeEvent
    public static void onRegister(RegisterClientPayloadHandlersEvent event) {
        event.register(UiNet.Show.TYPE, (payload, context) -> show(payload.view()));
        event.register(UiNet.Close.TYPE, (payload, context) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.gui.screen() instanceof UiScreen) {
                minecraft.gui.setScreen(null);
            }
        });
        event.register(UiNet.Nav.TYPE, (payload, context) ->
                fr.atraxterra.dohy.client.ui.shell.Nav.accept(payload.badges(), payload.level()));
        event.register(UiNet.Toast.TYPE, (payload, context) -> ToastLayer.push(payload));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void show(UiView received) {
        Minecraft minecraft = Minecraft.getInstance();
        UiView view = received instanceof MenuView menu ? menu.map(UiClient::translate)
                : received instanceof CrateView crate ? crate.map(UiClient::translate) : received;
        Screen current = minecraft.gui.screen();
        if (current instanceof ViewScreen screen && current instanceof UiScreen ui && ui.viewId().equals(view.viewId())) {
            screen.accept(view);
            return;
        }
        Function<UiView, Screen> factory = SCREENS.get(view.viewId());
        if (view instanceof MenuView menu && factory == null) {
            minecraft.gui.setScreen(new MenuScreen(menu));
            return;
        }
        if (factory != null) {
            minecraft.gui.setScreen(factory.apply(view));
        }
    }

    /** Un texte marque par {@code MenuView.text}, traduit dans la langue du joueur. */
    static String translate(String text) {
        if (text.isEmpty() || text.charAt(0) != MenuView.TRANSLATED) {
            return text;
        }
        try {
            return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(text.substring(1)))
                    .result().map(Component::getString).orElse("");
        } catch (RuntimeException malformed) {
            return "";
        }
    }

    /** Envoie une action au serveur ; sans connexion (captures d'ecran), ne fait rien. */
    public static void send(Identifier view, String verb, String argument, int amount) {
        if (Minecraft.getInstance().getConnection() != null) {
            ClientPacketDistributor.sendToServer(new UiNet.Action(view, verb, argument, amount));
        }
    }
}
