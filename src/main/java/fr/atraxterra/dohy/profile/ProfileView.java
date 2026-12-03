package fr.atraxterra.dohy.profile;

import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.ui.view.UiView;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Le profil d'un joueur a l'ecran ({@code UIProfile} de ProfileMod) : l'onglet « Profil » (la
 * banniere, la tete, le grade, la nation, le temps de jeu, les metiers, la description) et l'onglet
 * « Vitrine » (le taux de completion des succes, les badges mis en avant, les objets en vitrine).
 *
 * @param self       le joueur regarde son propre profil : il peut le modifier
 * @param tab        l'onglet ouvert, 0 : profil, 1 : vitrine
 * @param place      ou il est (« au spawn », « dans le Nether »)
 * @param playTicks  son temps de jeu, en ticks
 * @param done       ses succes valides, sur {@code total}
 * @param steps      les etapes remplies de tous les succes, sur {@code stepsTotal}
 * @param jobs       le niveau de chaque metier, dans l'ordre de {@code Job}
 * @param featured   les badges mis en avant, une entree par case (vide : case libre)
 * @param badges     tous les succes, valides ou non
 * @param showcase   les objets de la vitrine, une entree par case (vide : case libre)
 * @param inventory  son inventaire, pour choisir un objet a mettre en vitrine (son profil seulement)
 */
public record ProfileView(String name, UUID uuid, boolean self, int tab, String grade, int gradeColor,
                          String nation, int nationColor, String place, long playTicks, String description,
                          String banner, int done, int total, long steps, long stepsTotal, int[] jobs,
                          List<Badge> featured, List<Badge> badges, List<ItemStack> showcase,
                          List<Slot> inventory) implements UiView {

    public static final Identifier ID = UiNet.id("profile");

    /** Un succes vu comme un badge : son icone, son nom, sa categorie, valide ou non. */
    public record Badge(String id, String name, String description, String category, ItemStack icon,
                        boolean done) {

        public static final Badge EMPTY = new Badge("", "", "", "", ItemStack.EMPTY, false);

        public boolean isEmpty() {
            return id.isEmpty();
        }
    }

    /** Une case de l'inventaire et ce qu'elle tient. */
    public record Slot(int slot, ItemStack stack) {
    }

    @Override
    public Identifier viewId() {
        return ID;
    }

    private static void badges(RegistryFriendlyByteBuf buffer, List<Badge> list) {
        buffer.writeVarInt(list.size());
        for (Badge badge : list) {
            buffer.writeUtf(badge.id());
            buffer.writeUtf(badge.name());
            buffer.writeUtf(badge.description());
            buffer.writeUtf(badge.category());
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, badge.icon());
            buffer.writeBoolean(badge.done());
        }
    }

    private static List<Badge> badges(RegistryFriendlyByteBuf buffer) {
        int count = Math.min(512, buffer.readVarInt());
        List<Badge> list = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            list.add(new Badge(buffer.readUtf(), buffer.readUtf(), buffer.readUtf(), buffer.readUtf(),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer), buffer.readBoolean()));
        }
        return list;
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ProfileView> STREAM_CODEC = StreamCodec.of(
            (buffer, view) -> {
                buffer.writeUtf(view.name());
                buffer.writeUUID(view.uuid());
                buffer.writeBoolean(view.self());
                buffer.writeVarInt(view.tab());
                buffer.writeUtf(view.grade());
                buffer.writeInt(view.gradeColor());
                buffer.writeUtf(view.nation());
                buffer.writeInt(view.nationColor());
                buffer.writeUtf(view.place());
                buffer.writeVarLong(view.playTicks());
                buffer.writeUtf(view.description());
                buffer.writeUtf(view.banner());
                buffer.writeVarInt(view.done());
                buffer.writeVarInt(view.total());
                buffer.writeVarLong(view.steps());
                buffer.writeVarLong(view.stepsTotal());
                buffer.writeVarInt(view.jobs().length);
                for (int level : view.jobs()) {
                    buffer.writeVarInt(level);
                }
                badges(buffer, view.featured());
                badges(buffer, view.badges());
                buffer.writeVarInt(view.showcase().size());
                for (ItemStack stack : view.showcase()) {
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, stack);
                }
                buffer.writeVarInt(view.inventory().size());
                for (Slot slot : view.inventory()) {
                    buffer.writeVarInt(slot.slot());
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, slot.stack());
                }
            },
            buffer -> {
                String name = buffer.readUtf();
                UUID uuid = buffer.readUUID();
                boolean self = buffer.readBoolean();
                int tab = buffer.readVarInt();
                String grade = buffer.readUtf();
                int gradeColor = buffer.readInt();
                String nation = buffer.readUtf();
                int nationColor = buffer.readInt();
                String place = buffer.readUtf();
                long playTicks = buffer.readVarLong();
                String description = buffer.readUtf();
                String banner = buffer.readUtf();
                int done = buffer.readVarInt();
                int total = buffer.readVarInt();
                long steps = buffer.readVarLong();
                long stepsTotal = buffer.readVarLong();
                int[] jobs = new int[Math.min(16, buffer.readVarInt())];
                for (int index = 0; index < jobs.length; index++) {
                    jobs[index] = buffer.readVarInt();
                }
                List<Badge> featured = badges(buffer);
                List<Badge> all = badges(buffer);
                int shown = Math.min(ProfileData.SLOTS, buffer.readVarInt());
                List<ItemStack> showcase = new ArrayList<>();
                for (int index = 0; index < shown; index++) {
                    showcase.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer));
                }
                int slots = Math.min(64, buffer.readVarInt());
                List<Slot> inventory = new ArrayList<>();
                for (int index = 0; index < slots; index++) {
                    inventory.add(new Slot(buffer.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer)));
                }
                return new ProfileView(name, uuid, self, tab, grade, gradeColor, nation, nationColor, place,
                        playTicks, description, banner, done, total, steps, stepsTotal, jobs, featured, all,
                        showcase, inventory);
            });
}
