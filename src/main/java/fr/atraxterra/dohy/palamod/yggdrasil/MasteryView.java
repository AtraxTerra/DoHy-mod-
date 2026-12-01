package fr.atraxterra.dohy.palamod.yggdrasil;

import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.ui.view.UiView;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * L'Atelier des maitrises ({@code YggdrasilScreen}) : l'arbre entier, ou en est le joueur, et s'il
 * peut debloquer (ouvert a un atelier) ou seulement regarder ({@code /maitrises}, le menu).
 *
 * @param atelier    ouvert a un atelier : on peut debloquer et reinitialiser
 * @param gems       les gemmes a depenser
 * @param spent      les gemmes dans l'arbre
 * @param resets     les reinitialisations faites ; {@code resetLimit}, permises (0 : sans limite)
 * @param resetPrice le prix de la prochaine (0 : gratuite)
 * @param bonuses    les bonus actifs, en clair
 */
public record MasteryView(boolean atelier, int gems, int spent, int resets, int resetLimit, long resetPrice,
                          String coreName, ItemStack coreIcon, List<String> bonuses, List<Branch> branches)
        implements UiView {

    public static final Identifier ID = UiNet.id("masteries");

    /** Le noeud est debloque. */
    public static final int UNLOCKED = 1;
    /** Un de ses parents est debloque (ou il part du coeur). */
    public static final int PARENTS = 2;
    /** Ses prerequis de metier sont remplis. */
    public static final int REQUIREMENTS = 4;

    /** Une voie : sa couleur, son icone, ses noeuds. */
    public record Branch(String id, String name, int color, ItemStack icon, List<Node> nodes) {
    }

    /** Un noeud, et ce qu'en sait le joueur ({@link #UNLOCKED}, {@link #PARENTS}, {@link #REQUIREMENTS}). */
    public record Node(String id, String name, String description, ItemStack icon, int tier, int x, int y, int price,
                       List<String> parents, List<String> requirements, int flags) {

        public boolean unlocked() {
            return (flags & UNLOCKED) != 0;
        }

        public boolean parentsMet() {
            return (flags & PARENTS) != 0;
        }

        public boolean requirementsMet() {
            return (flags & REQUIREMENTS) != 0;
        }
    }

    @Override
    public Identifier viewId() {
        return ID;
    }

    /** Le noeud de cet identifiant, ou {@code null}. */
    public Node node(String id) {
        for (Branch branch : branches) {
            for (Node node : branch.nodes()) {
                if (node.id().equals(id)) {
                    return node;
                }
            }
        }
        return null;
    }

    /** La voie d'un noeud, ou {@code null}. */
    public Branch branchOf(String id) {
        for (Branch branch : branches) {
            for (Node node : branch.nodes()) {
                if (node.id().equals(id)) {
                    return branch;
                }
            }
        }
        return null;
    }

    public int unlockedCount() {
        int count = 0;
        for (Branch branch : branches) {
            for (Node node : branch.nodes()) {
                if (node.unlocked()) {
                    count++;
                }
            }
        }
        return count;
    }

    public int total() {
        int count = 0;
        for (Branch branch : branches) {
            count += branch.nodes().size();
        }
        return count;
    }

    /** Les listes ont un plafond, le meme a l'ecriture et a la lecture : rien ne se decale. */
    private static final int MAX_BRANCHES = 16;
    private static final int MAX_NODES = 64;
    private static final int MAX_LINES = 32;
    private static final int MAX_PARENTS = 8;

    private static void writeStrings(RegistryFriendlyByteBuf buffer, List<String> values, int max, int count) {
        int size = Math.min(count, values.size());
        buffer.writeVarInt(size);
        for (int index = 0; index < size; index++) {
            buffer.writeUtf(values.get(index), max);
        }
    }

    private static List<String> readStrings(RegistryFriendlyByteBuf buffer, int max, int count) {
        int size = buffer.readVarInt();
        if (size < 0 || size > count) {
            throw new IllegalStateException("liste trop longue : " + size);
        }
        List<String> values = new ArrayList<>();
        for (int index = 0; index < size; index++) {
            values.add(buffer.readUtf(max));
        }
        return List.copyOf(values);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, MasteryView> STREAM_CODEC = StreamCodec.of(
            (buffer, view) -> {
                buffer.writeBoolean(view.atelier);
                buffer.writeVarInt(view.gems);
                buffer.writeVarInt(view.spent);
                buffer.writeVarInt(view.resets);
                buffer.writeVarInt(view.resetLimit);
                buffer.writeVarLong(view.resetPrice);
                buffer.writeUtf(view.coreName, 128);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, view.coreIcon);
                writeStrings(buffer, view.bonuses, 256, MAX_LINES);
                List<Branch> written = view.branches.subList(0, Math.min(MAX_BRANCHES, view.branches.size()));
                buffer.writeVarInt(written.size());
                for (Branch branch : written) {
                    buffer.writeUtf(branch.id(), 64);
                    buffer.writeUtf(branch.name(), 128);
                    buffer.writeInt(branch.color());
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, branch.icon());
                    List<Node> nodes = branch.nodes().subList(0, Math.min(MAX_NODES, branch.nodes().size()));
                    buffer.writeVarInt(nodes.size());
                    for (Node node : nodes) {
                        buffer.writeUtf(node.id(), 64);
                        buffer.writeUtf(node.name(), 128);
                        buffer.writeUtf(node.description(), 512);
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, node.icon());
                        buffer.writeVarInt(node.tier());
                        buffer.writeInt(node.x());
                        buffer.writeInt(node.y());
                        buffer.writeVarInt(node.price());
                        writeStrings(buffer, node.parents(), 64, MAX_PARENTS);
                        writeStrings(buffer, node.requirements(), 128, MAX_PARENTS);
                        buffer.writeVarInt(node.flags());
                    }
                }
            },
            buffer -> {
                boolean atelier = buffer.readBoolean();
                int gems = buffer.readVarInt();
                int spent = buffer.readVarInt();
                int resets = buffer.readVarInt();
                int limit = buffer.readVarInt();
                long price = buffer.readVarLong();
                String coreName = buffer.readUtf(128);
                ItemStack coreIcon = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
                List<String> bonuses = readStrings(buffer, 256, MAX_LINES);
                int branchCount = buffer.readVarInt();
                if (branchCount < 0 || branchCount > MAX_BRANCHES) {
                    throw new IllegalStateException("trop de voies : " + branchCount);
                }
                List<Branch> branches = new ArrayList<>();
                for (int index = 0; index < branchCount; index++) {
                    String id = buffer.readUtf(64);
                    String name = buffer.readUtf(128);
                    int color = buffer.readInt();
                    ItemStack icon = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
                    int nodeCount = buffer.readVarInt();
                    if (nodeCount < 0 || nodeCount > MAX_NODES) {
                        throw new IllegalStateException("trop de noeuds : " + nodeCount);
                    }
                    List<Node> nodes = new ArrayList<>();
                    for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) {
                        String nodeId = buffer.readUtf(64);
                        String nodeName = buffer.readUtf(128);
                        String description = buffer.readUtf(512);
                        ItemStack nodeIcon = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
                        int tier = buffer.readVarInt();
                        int x = buffer.readInt();
                        int y = buffer.readInt();
                        int nodePrice = buffer.readVarInt();
                        List<String> parents = readStrings(buffer, 64, MAX_PARENTS);
                        List<String> requirements = readStrings(buffer, 128, MAX_PARENTS);
                        int flags = buffer.readVarInt();
                        nodes.add(new Node(nodeId, nodeName, description, nodeIcon, tier, x, y, nodePrice, parents,
                                requirements, flags));
                    }
                    branches.add(new Branch(id, name, color, icon, List.copyOf(nodes)));
                }
                return new MasteryView(atelier, gems, spent, resets, limit, price, coreName, coreIcon, bonuses,
                        List.copyOf(branches));
            });
}
