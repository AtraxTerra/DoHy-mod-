package fr.atraxterra.dohy.ui.view;

import fr.atraxterra.dohy.DoHy;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Le transport des vues et des actions du kit d'interface.
 *
 * <p>Deux messages : {@link Show} (serveur vers client) porte une vue, codee
 * par le codec enregistre pour son identifiant ; {@link Action} (client vers
 * serveur) porte un verbe, un argument texte et un nombre. Le serveur n'accepte
 * une action que pour la vue qu'il a lui-meme ouverte a ce joueur.
 */
@EventBusSubscriber
public final class UiNet {

    private static final Map<Identifier, StreamCodec<RegistryFriendlyByteBuf, ? extends UiView>> CODECS =
            new HashMap<>();
    private static final Map<Identifier, ActionHandler> HANDLERS = new HashMap<>();
    private static final Map<UUID, Identifier> OPEN = new ConcurrentHashMap<>();

    /** Traite une action d'un joueur sur une vue. */
    @FunctionalInterface
    public interface ActionHandler {
        void handle(ServerPlayer player, Action action);
    }

    private UiNet() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(DoHy.MOD_ID, path);
    }

    /** A appeler une fois par vue, dans un initialiseur statique cote commun. */
    public static synchronized void register(Identifier id, StreamCodec<RegistryFriendlyByteBuf, ? extends UiView> codec,
                                             ActionHandler handler) {
        CODECS.put(id, codec);
        if (handler != null) {
            HANDLERS.put(id, handler);
        }
    }

    /** Ouvre ou met a jour la vue chez le joueur. */
    public static void show(ServerPlayer player, UiView view) {
        OPEN.put(player.getUUID(), view.viewId());
        // Les pastilles de la barre laterale d'abord : l'ecran les a des sa premiere image.
        Nav nav = fr.atraxterra.dohy.ui.NavBadges.of(player);
        if (!nav.equals(NAV_SENT.get(player.getUUID()))) {
            NAV_SENT.put(player.getUUID(), nav);
            PacketDistributor.sendToPlayer(player, nav);
        }
        PacketDistributor.sendToPlayer(player, new Show(view));
        fr.atraxterra.dohy.guide.EncyclopediaEvents.viewed(player, view.viewId());
        fr.atraxterra.dohy.guide.ariane.Ariane.viewed(player, view.viewId());
    }

    private static final Map<UUID, Nav> NAV_SENT = new ConcurrentHashMap<>();

    /** Oublie les pastilles envoyees : le prochain ecran les renverra. */
    public static void forgetNav(ServerPlayer player) {
        NAV_SENT.remove(player.getUUID());
    }

    /** Une notification en bas a droite de l'ecran du joueur. */
    public static void toast(ServerPlayer player, Toast toast) {
        PacketDistributor.sendToPlayer(player, toast);
    }

    /** Le joueur regarde-t-il encore cette vue ? */
    public static boolean isOpen(ServerPlayer player, Identifier view) {
        return view.equals(OPEN.get(player.getUUID()));
    }

    public static void forget(ServerPlayer player) {
        OPEN.remove(player.getUUID());
    }

    /** Ferme l'ecran du kit chez le joueur : avant une teleportation, une invocation. */
    public static void close(ServerPlayer player) {
        if (OPEN.remove(player.getUUID()) != null) {
            PacketDistributor.sendToPlayer(player, new Close());
        }
    }

    /**
     * L'etat de la barre laterale : les pastilles par entree (« contrats » -> « 2 »)
     * et le niveau global du joueur.
     */
    public record Nav(Map<String, String> badges, int level) implements CustomPacketPayload {
        public static final Type<Nav> TYPE = new Type<>(id("ui_nav"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Nav> STREAM_CODEC = StreamCodec.of(
                (buffer, nav) -> {
                    buffer.writeVarInt(nav.badges().size());
                    for (Map.Entry<String, String> entry : nav.badges().entrySet()) {
                        buffer.writeUtf(entry.getKey());
                        buffer.writeUtf(entry.getValue());
                    }
                    buffer.writeVarInt(nav.level());
                },
                buffer -> {
                    int count = Math.min(64, buffer.readVarInt());
                    Map<String, String> badges = new HashMap<>();
                    for (int index = 0; index < count; index++) {
                        badges.put(buffer.readUtf(), buffer.readUtf());
                    }
                    return new Nav(badges, buffer.readVarInt());
                });

        @Override
        public Type<Nav> type() {
            return TYPE;
        }
    }

    /**
     * Une notification : l'icone, la cle en petites capitales (« CONTRAT TERMINE »),
     * le titre, une ligne, la couleur, la duree, et un groupe : une notification du
     * meme groupe remplace la precedente au lieu de s'empiler (l'XP d'un metier).
     */
    public record Toast(net.minecraft.world.item.ItemStack icon, String key, String title, String line, int accent,
                        int millis, String group) implements CustomPacketPayload {
        public static final Type<Toast> TYPE = new Type<>(id("ui_toast"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Toast> STREAM_CODEC = StreamCodec.of(
                (buffer, toast) -> {
                    net.minecraft.world.item.ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, toast.icon());
                    buffer.writeUtf(toast.key());
                    buffer.writeUtf(toast.title());
                    buffer.writeUtf(toast.line());
                    buffer.writeInt(toast.accent());
                    buffer.writeVarInt(toast.millis());
                    buffer.writeUtf(toast.group());
                },
                buffer -> new Toast(net.minecraft.world.item.ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer),
                        buffer.readUtf(), buffer.readUtf(), buffer.readUtf(), buffer.readInt(), buffer.readVarInt(),
                        buffer.readUtf()));

        @Override
        public Type<Toast> type() {
            return TYPE;
        }
    }

    /** Ferme l'ecran du kit ouvert, s'il y en a un. */
    public record Close() implements CustomPacketPayload {
        public static final Type<Close> TYPE = new Type<>(id("ui_close"));
        public static final StreamCodec<ByteBuf, Close> STREAM_CODEC = StreamCodec.unit(new Close());

        @Override
        public Type<Close> type() {
            return TYPE;
        }
    }

    // -- Messages --------------------------------------------------------------

    public record Show(UiView view) implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(id("ui_show"));

        @SuppressWarnings({"unchecked", "rawtypes"})
        public static final StreamCodec<RegistryFriendlyByteBuf, Show> STREAM_CODEC = StreamCodec.of(
                (buffer, show) -> {
                    Identifier viewId = show.view().viewId();
                    Identifier.STREAM_CODEC.encode(buffer, viewId);
                    ((StreamCodec) CODECS.get(viewId)).encode(buffer, show.view());
                },
                buffer -> {
                    Identifier viewId = Identifier.STREAM_CODEC.decode(buffer);
                    StreamCodec<RegistryFriendlyByteBuf, ? extends UiView> codec = CODECS.get(viewId);
                    if (codec == null) {
                        throw new IllegalStateException("vue inconnue : " + viewId);
                    }
                    return new Show(codec.decode(buffer));
                });

        @Override
        public Type<Show> type() {
            return TYPE;
        }
    }

    /**
     * Une action : {@code verb} (« buy », « open »...), un argument texte (un
     * identifiant d'objet, un metier) et un nombre (une quantite).
     */
    public record Action(Identifier view, String verb, String argument, int amount) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(id("ui_action"));

        public static final StreamCodec<ByteBuf, Action> STREAM_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, Action::view,
                ByteBufCodecs.stringUtf8(64), Action::verb,
                ByteBufCodecs.stringUtf8(256), Action::argument,
                ByteBufCodecs.VAR_INT, Action::amount,
                Action::new);

        @Override
        public Type<Action> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void onRegister(RegisterPayloadHandlersEvent event) {
        register(ShopView.ID, ShopView.STREAM_CODEC, fr.atraxterra.dohy.shop.ShopController::handle);
        register(CrateView.ID, CrateView.STREAM_CODEC, fr.atraxterra.dohy.ui.menu.BoutiqueController::handleCrate);
        register(fr.atraxterra.dohy.fallendor.StrataView.ID, fr.atraxterra.dohy.fallendor.StrataView.STREAM_CODEC,
                fr.atraxterra.dohy.fallendor.StrataScreens::handle);
        register(fr.atraxterra.dohy.palamod.clicker.ClickerView.ID,
                fr.atraxterra.dohy.palamod.clicker.ClickerView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.clicker.Clicker::handle);
        register(fr.atraxterra.dohy.palamod.fishing.FishingView.ID,
                fr.atraxterra.dohy.palamod.fishing.FishingView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.fishing.FishingGame::handle);
        register(fr.atraxterra.dohy.faction.FactionEditView.ID, fr.atraxterra.dohy.faction.FactionEditView.STREAM_CODEC,
                fr.atraxterra.dohy.faction.FactionEdit::handle);
        register(fr.atraxterra.dohy.palamod.lucky.LuckyBlockView.ID,
                fr.atraxterra.dohy.palamod.lucky.LuckyBlockView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.lucky.LuckySession::handle);
        register(fr.atraxterra.dohy.palamod.lucky.LuckyPassView.ID,
                fr.atraxterra.dohy.palamod.lucky.LuckyPassView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.lucky.LuckyPass::handle);
        register(fr.atraxterra.dohy.palamod.lucky.OneMillionView.ID,
                fr.atraxterra.dohy.palamod.lucky.OneMillionView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.lucky.OneMillionView::handle);
        register(fr.atraxterra.dohy.palamod.dungeon.RpgView.ID, fr.atraxterra.dohy.palamod.dungeon.RpgView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.dungeon.RpgMenu::handle);
        register(fr.atraxterra.dohy.palamod.pet.PetView.ID, fr.atraxterra.dohy.palamod.pet.PetView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.pet.PetMenu::handle);
        register(fr.atraxterra.dohy.palamod.pet.PetWheelView.ID,
                fr.atraxterra.dohy.palamod.pet.PetWheelView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.pet.PetMenu::handleWheel);
        register(fr.atraxterra.dohy.palamod.loyalty.LoyaltyView.ID,
                fr.atraxterra.dohy.palamod.loyalty.LoyaltyView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.loyalty.DailyRewards::handle);
        register(fr.atraxterra.dohy.palamod.yggdrasil.MasteryView.ID,
                fr.atraxterra.dohy.palamod.yggdrasil.MasteryView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.yggdrasil.Mastery::handle);
        register(fr.atraxterra.dohy.palamod.foundry.FoundryView.ID,
                fr.atraxterra.dohy.palamod.foundry.FoundryView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.foundry.Foundry::handle);
        register(fr.atraxterra.dohy.palamod.pet.TamingView.ID, fr.atraxterra.dohy.palamod.pet.TamingView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.pet.PetTaming::handle);
        register(fr.atraxterra.dohy.profile.ProfileView.ID, fr.atraxterra.dohy.profile.ProfileView.STREAM_CODEC,
                fr.atraxterra.dohy.profile.Profiles::handle);
        register(fr.atraxterra.dohy.palamod.mount.MountHomeView.ID,
                fr.atraxterra.dohy.palamod.mount.MountHomeView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.mount.MountMenus::handleHome);
        register(fr.atraxterra.dohy.palamod.mount.MountBarnView.ID,
                fr.atraxterra.dohy.palamod.mount.MountBarnView.STREAM_CODEC,
                fr.atraxterra.dohy.palamod.mount.MountMenus::handleBarn);
        register(fr.atraxterra.dohy.communaute.CommunityView.ID,
                fr.atraxterra.dohy.communaute.CommunityView.STREAM_CODEC,
                fr.atraxterra.dohy.communaute.CommunityScreens::handle);
        for (fr.atraxterra.dohy.ui.menu.MenuController menu : fr.atraxterra.dohy.ui.menu.Menus.all()) {
            register(menu.id(), MenuView.STREAM_CODEC, menu::handle);
        }
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(Show.TYPE, Show.STREAM_CODEC);
        registrar.playToClient(Close.TYPE, Close.STREAM_CODEC);
        registrar.playToClient(Nav.TYPE, Nav.STREAM_CODEC);
        registrar.playToClient(Toast.TYPE, Toast.STREAM_CODEC);
        registrar.playToServer(Action.TYPE, Action.STREAM_CODEC, (action, context) -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if ("close".equals(action.verb())) {
                // Seulement si c'est bien la vue ouverte : un « close » en retard
                // ne doit pas fermer la vue suivante.
                OPEN.remove(player.getUUID(), action.view());
                return;
            }
            if ("nav".equals(action.verb())) {
                // La barre laterale : le nom du menu est verifie contre la liste du serveur.
                if (OPEN.containsKey(player.getUUID())) {
                    fr.atraxterra.dohy.ui.menu.HubController.openTarget(player, action.argument());
                }
                return;
            }
            if (!action.view().equals(OPEN.get(player.getUUID()))) {
                return;
            }
            ActionHandler handler = HANDLERS.get(action.view());
            if (handler != null) {
                handler.handle(player, action);
            }
        });
    }
}
