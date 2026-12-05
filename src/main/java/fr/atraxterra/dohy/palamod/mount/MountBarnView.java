package fr.atraxterra.dohy.palamod.mount;

import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.ui.view.UiView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * L'enclos, calcule par le serveur, pour l'ecran de Paladium ({@code UIBarn} du jar Mount 6.1.0,
 * dessine par {@code MountBarnScreen}).
 *
 * @param capacity   les montures que l'enclos garde au plus (4 a 30 selon sa taille)
 * @param incubator  une couveuse sur le foin : les soins sont possibles
 * @param inCare     les montures en soin, et le maximum
 * @param careMs     la duree d'un bandage, en millisecondes
 * @param bandages   les bandages que porte le joueur
 * @param mounts     les montures de l'enclos, dans l'ordre de l'enclos
 * @param equipped   la monture equipee, ou rien ({@link Mount#index()} -1)
 */
public record MountBarnView(int capacity, boolean incubator, int inCare, int maxInCare, long careMs, int bandages,
                            List<Mount> mounts, List<Mount> equipped) implements UiView {

    public static final Identifier ID = UiNet.id("mount_barn_paladium");

    /**
     * Une monture : celle d'une gemme de l'enclos, ou l'equipee.
     *
     * @param index      sa place dans l'enclos, -1 pour l'equipee
     * @param id         l'identifiant de la monture, pour la garder choisie d'une vue a l'autre
     * @param health     sa vie, et son maximum, en points
     * @param owned      au joueur : lui seul la recupere, l'equipe ou la soigne
     * @param careLeft   en soin : ce qu'il reste, en millisecondes ; -1 sinon
     * @param sheet      sa fiche, pour les bulles
     * @param skills     les competences de son espece
     */
    public record Mount(int index, String id, String name, String species, int level, int xpPercent, int hpPercent,
                        int health, int maxHealth, boolean owned, long careLeft, boolean dead, boolean expired,
                        List<String> sheet, List<MountHomeView.Skill> skills) {

        public boolean inCare() {
            return careLeft >= 0;
        }

        /** {@code MountUtils.getDamageIcon} : la tete selon la vie, par quart. */
        public int state() {
            return hpPercent > 75 ? 100 : hpPercent > 50 ? 75 : hpPercent > 25 ? 50 : 25;
        }
    }

    /** La monture equipee, ou null. */
    public Mount equippedMount() {
        return equipped.isEmpty() ? null : equipped.getFirst();
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, MountBarnView> STREAM_CODEC =
            StreamCodec.of(MountBarnView::write, MountBarnView::read);

    private static void write(RegistryFriendlyByteBuf buffer, MountBarnView view) {
        buffer.writeVarInt(view.capacity);
        buffer.writeBoolean(view.incubator);
        buffer.writeVarInt(view.inCare);
        buffer.writeVarInt(view.maxInCare);
        buffer.writeVarLong(view.careMs);
        buffer.writeVarInt(view.bandages);
        buffer.writeVarInt(view.mounts.size());
        view.mounts.forEach(mount -> writeMount(buffer, mount));
        buffer.writeVarInt(view.equipped.size());
        view.equipped.forEach(mount -> writeMount(buffer, mount));
    }

    private static void writeMount(RegistryFriendlyByteBuf buffer, Mount mount) {
        buffer.writeVarInt(mount.index() + 1);
        buffer.writeUtf(mount.id());
        buffer.writeUtf(mount.name());
        buffer.writeUtf(mount.species());
        buffer.writeVarInt(mount.level());
        buffer.writeVarInt(mount.xpPercent());
        buffer.writeVarInt(mount.hpPercent());
        buffer.writeVarInt(mount.health());
        buffer.writeVarInt(mount.maxHealth());
        buffer.writeBoolean(mount.owned());
        buffer.writeVarLong(mount.careLeft() + 1);
        buffer.writeBoolean(mount.dead());
        buffer.writeBoolean(mount.expired());
        buffer.writeVarInt(mount.sheet().size());
        mount.sheet().forEach(buffer::writeUtf);
        buffer.writeVarInt(mount.skills().size());
        for (MountHomeView.Skill skill : mount.skills()) {
            buffer.writeUtf(skill.title());
            buffer.writeUtf(skill.description());
        }
    }

    private static MountBarnView read(RegistryFriendlyByteBuf buffer) {
        int capacity = buffer.readVarInt();
        boolean incubator = buffer.readBoolean();
        int inCare = buffer.readVarInt();
        int maxInCare = buffer.readVarInt();
        long careMs = buffer.readVarLong();
        int bandages = buffer.readVarInt();
        int count = Math.min(buffer.readVarInt(), 64);
        List<Mount> mounts = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            mounts.add(readMount(buffer));
        }
        int equippedCount = Math.min(buffer.readVarInt(), 1);
        List<Mount> equipped = new ArrayList<>(equippedCount);
        for (int index = 0; index < equippedCount; index++) {
            equipped.add(readMount(buffer));
        }
        return new MountBarnView(capacity, incubator, inCare, maxInCare, careMs, bandages, mounts, equipped);
    }

    private static Mount readMount(RegistryFriendlyByteBuf buffer) {
        int index = buffer.readVarInt() - 1;
        String id = buffer.readUtf();
        String name = buffer.readUtf();
        String species = buffer.readUtf();
        int level = buffer.readVarInt();
        int xp = buffer.readVarInt();
        int hp = buffer.readVarInt();
        int health = buffer.readVarInt();
        int maxHealth = buffer.readVarInt();
        boolean owned = buffer.readBoolean();
        long careLeft = buffer.readVarLong() - 1;
        boolean dead = buffer.readBoolean();
        boolean expired = buffer.readBoolean();
        int lines = Math.min(buffer.readVarInt(), 32);
        List<String> sheet = new ArrayList<>(lines);
        for (int line = 0; line < lines; line++) {
            sheet.add(buffer.readUtf());
        }
        int skillCount = Math.min(buffer.readVarInt(), 16);
        List<MountHomeView.Skill> skills = new ArrayList<>(skillCount);
        for (int skill = 0; skill < skillCount; skill++) {
            skills.add(new MountHomeView.Skill(buffer.readUtf(), buffer.readUtf()));
        }
        return new Mount(index, id, name, species, level, xp, hp, health, maxHealth, owned, careLeft, dead, expired,
                sheet, skills);
    }

    @Override
    public Identifier viewId() {
        return ID;
    }
}
