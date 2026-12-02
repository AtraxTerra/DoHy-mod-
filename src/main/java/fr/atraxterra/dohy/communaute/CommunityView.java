package fr.atraxterra.dohy.communaute;

import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.ui.view.UiView;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * L'ecran d'un evenement communautaire ({@code UICommunityEvent}, envoye par
 * {@code SCOpenCommunityEventHomePacket}) : l'evenement, ses deux progressions et leurs paliers,
 * ce qu'il demande et ce que le joueur en a sur lui. Les objets partent tels quels : le client
 * ecrit leurs noms dans la langue du joueur.
 *
 * @param npc       le PNJ dans une phrase ({@code la boulangere})
 * @param village   la part du village dans la progression de la communaute
 * @param community la progression de la communaute (le village et les depots de tous), plafonnee
 * @param daysLeft  les jours qui restent, celui-ci compris
 * @param atSpawn   le joueur est au spawn : il peut deposer et reclamer
 */
public record CommunityView(String id, String name, String npc, String instructions, String theme, int color,
                            int titleColor, int titleShadow, String dates, int daysLeft, int perPlayer, int total,
                            int progress, int village, int community, boolean atSpawn, List<Target> targets,
                            List<Step> playerSteps, List<Step> commonSteps) implements UiView {

    public static final Identifier ID = UiNet.id("community_event");

    /** Un objet demande : son icone, ce qu'il compte, combien le joueur en porte. */
    public record Target(ItemStack icon, int points, int carried) {
    }

    /**
     * Un palier : ou il se place, ce qu'il demande du joueur (paliers communs), ce qu'il donne, et
     * s'il est deja donne ou reclame.
     */
    public record Step(String id, int percent, int required, long money, List<ItemStack> items, boolean done) {
    }

    @Override
    public Identifier viewId() {
        return ID;
    }

    /** La part de l'objectif du joueur, en pour cent (plafonnee a 100). */
    public double personalPercent() {
        return perPlayer <= 0 ? 0.0d : Math.min(100.0d, progress * 100.0d / perPlayer);
    }

    /** La part de l'objectif de la communaute, en pour cent. */
    public double communityPercent() {
        return total <= 0 ? 0.0d : Math.min(100.0d, community * 100.0d / total);
    }

    private static void writeStep(RegistryFriendlyByteBuf buffer, Step step) {
        buffer.writeUtf(step.id());
        buffer.writeVarInt(step.percent());
        buffer.writeVarInt(step.required());
        buffer.writeVarLong(step.money());
        buffer.writeVarInt(step.items().size());
        for (ItemStack stack : step.items()) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, stack);
        }
        buffer.writeBoolean(step.done());
    }

    private static Step readStep(RegistryFriendlyByteBuf buffer) {
        String id = buffer.readUtf();
        int percent = buffer.readVarInt();
        int required = buffer.readVarInt();
        long money = buffer.readVarLong();
        int count = Math.min(16, buffer.readVarInt());
        List<ItemStack> items = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            items.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer));
        }
        return new Step(id, percent, required, money, List.copyOf(items), buffer.readBoolean());
    }

    private static List<Step> readSteps(RegistryFriendlyByteBuf buffer) {
        int count = Math.min(24, buffer.readVarInt());
        List<Step> steps = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            steps.add(readStep(buffer));
        }
        return List.copyOf(steps);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, CommunityView> STREAM_CODEC = StreamCodec.of(
            (buffer, view) -> {
                buffer.writeUtf(view.id);
                buffer.writeUtf(view.name);
                buffer.writeUtf(view.npc);
                buffer.writeUtf(view.instructions);
                buffer.writeUtf(view.theme);
                buffer.writeInt(view.color);
                buffer.writeInt(view.titleColor);
                buffer.writeInt(view.titleShadow);
                buffer.writeUtf(view.dates);
                buffer.writeVarInt(view.daysLeft);
                buffer.writeVarInt(view.perPlayer);
                buffer.writeVarInt(view.total);
                buffer.writeVarInt(view.progress);
                buffer.writeVarInt(view.village);
                buffer.writeVarInt(view.community);
                buffer.writeBoolean(view.atSpawn);
                buffer.writeVarInt(view.targets.size());
                for (Target target : view.targets) {
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, target.icon());
                    buffer.writeVarInt(target.points());
                    buffer.writeVarInt(target.carried());
                }
                buffer.writeVarInt(view.playerSteps.size());
                for (Step step : view.playerSteps) {
                    writeStep(buffer, step);
                }
                buffer.writeVarInt(view.commonSteps.size());
                for (Step step : view.commonSteps) {
                    writeStep(buffer, step);
                }
            },
            buffer -> {
                String id = buffer.readUtf();
                String name = buffer.readUtf();
                String npc = buffer.readUtf();
                String instructions = buffer.readUtf();
                String theme = buffer.readUtf();
                int color = buffer.readInt();
                int titleColor = buffer.readInt();
                int titleShadow = buffer.readInt();
                String dates = buffer.readUtf();
                int daysLeft = buffer.readVarInt();
                int perPlayer = buffer.readVarInt();
                int total = buffer.readVarInt();
                int progress = buffer.readVarInt();
                int village = buffer.readVarInt();
                int community = buffer.readVarInt();
                boolean atSpawn = buffer.readBoolean();
                int targetCount = Math.min(16, buffer.readVarInt());
                List<Target> targets = new ArrayList<>();
                for (int index = 0; index < targetCount; index++) {
                    targets.add(new Target(ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer), buffer.readVarInt(),
                            buffer.readVarInt()));
                }
                List<Step> playerSteps = readSteps(buffer);
                List<Step> commonSteps = readSteps(buffer);
                return new CommunityView(id, name, npc, instructions, theme, color, titleColor, titleShadow, dates,
                        daysLeft, perPlayer, total, progress, village, community, atSpawn, List.copyOf(targets),
                        playerSteps, commonSteps);
            });
}
