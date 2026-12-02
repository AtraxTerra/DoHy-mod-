package fr.atraxterra.dohy.guide.ariane;

import fr.atraxterra.dohy.ui.view.UiNet;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

/**
 * Les messages du didacticiel ({@code SCPacketArianeOpenDialog}, {@code CSPacketArianeCloseDialog},
 * {@code CSPacketArianeSkipDialog} et la synchronisation d'{@code ArianePlayer}) : le dialogue
 * d'Arty, l'etape affichee en haut de l'ecran, et la reponse du joueur.
 *
 * <p>A part du kit d'interface : un dialogue peut attendre qu'un autre ecran se ferme, et ne doit
 * pas prendre la place de la vue que le serveur croit ouverte.
 */
@EventBusSubscriber
public final class ArianeNet {

    /** Ce que repond le joueur : la page lue jusqu'au bout (sans choix). */
    public static final int READ = -1;
    /** « Passer le didacticiel ». */
    public static final int SKIP = -2;

    private ArianeNet() {
    }

    /**
     * Un dialogue : ses pages, et sur la derniere deux choix (« oui », « non ») ou aucun.
     *
     * @param step    l'etape qui l'ouvre (la reponse la cite)
     * @param canSkip le lien « passer le didacticiel » est la
     */
    public record Dialog(String step, List<ArianeStep.Page> pages, List<String> options, boolean canSkip)
            implements CustomPacketPayload {
        public static final Type<Dialog> TYPE = new Type<>(UiNet.id("ariane_dialog"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Dialog> STREAM_CODEC = StreamCodec.of(
                (buffer, dialog) -> {
                    buffer.writeUtf(dialog.step());
                    buffer.writeVarInt(dialog.pages().size());
                    for (ArianeStep.Page page : dialog.pages()) {
                        buffer.writeVarInt(page.expression().ordinal());
                        buffer.writeUtf(page.text());
                    }
                    buffer.writeVarInt(dialog.options().size());
                    for (String option : dialog.options()) {
                        buffer.writeUtf(option);
                    }
                    buffer.writeBoolean(dialog.canSkip());
                },
                buffer -> {
                    String step = buffer.readUtf();
                    int count = Math.min(16, buffer.readVarInt());
                    List<ArianeStep.Page> pages = new ArrayList<>();
                    for (int index = 0; index < count; index++) {
                        pages.add(new ArianeStep.Page(ArianeExpression.of(buffer.readVarInt()), buffer.readUtf()));
                    }
                    int options = Math.min(2, buffer.readVarInt());
                    List<String> choices = new ArrayList<>();
                    for (int index = 0; index < options; index++) {
                        choices.add(buffer.readUtf());
                    }
                    return new Dialog(step, List.copyOf(pages), List.copyOf(choices), buffer.readBoolean());
                });

        @Override
        public Type<Dialog> type() {
            return TYPE;
        }
    }

    /**
     * L'etape en cours, pour le haut de l'ecran : son rang sur le total, son nom, sa consigne ; un
     * rang de 0 pour rien.
     */
    public record Overlay(int index, int total, String title, String description) implements CustomPacketPayload {
        public static final Overlay NONE = new Overlay(0, 0, "", "");
        public static final Type<Overlay> TYPE = new Type<>(UiNet.id("ariane_overlay"));
        public static final StreamCodec<ByteBuf, Overlay> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Overlay::index,
                ByteBufCodecs.VAR_INT, Overlay::total,
                ByteBufCodecs.stringUtf8(256), Overlay::title,
                ByteBufCodecs.stringUtf8(512), Overlay::description,
                Overlay::new);

        @Override
        public Type<Overlay> type() {
            return TYPE;
        }
    }

    /** La reponse du joueur a un dialogue : lu ({@link #READ}), un choix (0, 1), ou passer ({@link #SKIP}). */
    public record Reply(String step, int choice) implements CustomPacketPayload {
        public static final Type<Reply> TYPE = new Type<>(UiNet.id("ariane_reply"));
        public static final StreamCodec<ByteBuf, Reply> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), Reply::step,
                ByteBufCodecs.VAR_INT, Reply::choice,
                Reply::new);

        @Override
        public Type<Reply> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void onRegister(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(Dialog.TYPE, Dialog.STREAM_CODEC);
        registrar.playToClient(Overlay.TYPE, Overlay.STREAM_CODEC);
        registrar.playToServer(Reply.TYPE, Reply.STREAM_CODEC, (reply, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                Ariane.reply(player, reply.step(), reply.choice());
            }
        });
    }
}
