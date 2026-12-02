package fr.atraxterra.dohy.profile;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Le profil d'un joueur ({@code PlayerProfile} et {@code PlayerShowcase} de ProfileMod) : sa
 * description, sa banniere, ses badges mis en avant et sa vitrine, et le jour de sa premiere
 * connexion vue par le mod.
 *
 * @param description le texte libre du profil, quatre lignes au plus
 * @param banner      la banniere choisie ({@link ProfileBanner}), vide : celle par defaut
 * @param badges      les badges mis en avant, un par case ({@value #SLOTS}), vide : case libre
 * @param items       les objets de la vitrine, chacun dans sa case
 * @param firstSeen   la premiere connexion vue par le mod (millisecondes), 0 : pas encore
 */
public record ProfileData(String description, String banner, List<String> badges, List<Shown> items,
                          long firstSeen) {

    /** Six badges mis en avant et six objets en vitrine, comme le jar. */
    public static final int SLOTS = 6;
    public static final int DESCRIPTION_MAX = 200;
    public static final int DESCRIPTION_LINES = 5;

    public static final ProfileData NONE = new ProfileData("", "", List.of(), List.of(), 0L);

    /** Un objet de la vitrine : sa case et une copie de l'objet (le joueur le garde). */
    public record Shown(int slot, ItemStack stack) {
        public static final Codec<Shown> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("slot").forGetter(Shown::slot),
                ItemStack.CODEC.fieldOf("item").forGetter(Shown::stack)
        ).apply(instance, Shown::new));
    }

    public static final Codec<ProfileData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("description", "").forGetter(ProfileData::description),
            Codec.STRING.optionalFieldOf("banner", "").forGetter(ProfileData::banner),
            Codec.STRING.listOf().optionalFieldOf("badges", List.of()).forGetter(ProfileData::badges),
            Shown.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(ProfileData::items),
            Codec.LONG.optionalFieldOf("first_seen", 0L).forGetter(ProfileData::firstSeen)
    ).apply(instance, ProfileData::new));

    public boolean isEmpty() {
        return description.isEmpty() && banner.isEmpty() && badges.isEmpty() && items.isEmpty() && firstSeen == 0L;
    }

    /** Le badge d'une case, vide si la case est libre. */
    public String badge(int slot) {
        return slot >= 0 && slot < badges.size() ? badges.get(slot) : "";
    }

    /** L'objet d'une case, vide si la case est libre. */
    public ItemStack item(int slot) {
        for (Shown shown : items) {
            if (shown.slot() == slot) {
                return shown.stack();
            }
        }
        return ItemStack.EMPTY;
    }

    public ProfileData withDescription(String value) {
        return new ProfileData(value, banner, badges, items, firstSeen);
    }

    public ProfileData withBanner(String value) {
        return new ProfileData(description, value, badges, items, firstSeen);
    }

    public ProfileData withFirstSeen(long value) {
        return new ProfileData(description, banner, badges, items, value);
    }

    /** Le badge d'une case ; un badge deja mis en avant ailleurs quitte son ancienne case. */
    public ProfileData withBadge(int slot, String id) {
        List<String> next = new ArrayList<>();
        for (int index = 0; index < SLOTS; index++) {
            String current = badge(index);
            next.add(!id.isEmpty() && current.equals(id) ? "" : current);
        }
        next.set(slot, id);
        while (!next.isEmpty() && next.get(next.size() - 1).isEmpty()) {
            next.remove(next.size() - 1);
        }
        return new ProfileData(description, banner, List.copyOf(next), items, firstSeen);
    }

    public ProfileData withItem(int slot, ItemStack stack) {
        List<Shown> next = new ArrayList<>();
        for (Shown shown : items) {
            if (shown.slot() != slot) {
                next.add(shown);
            }
        }
        if (!stack.isEmpty()) {
            next.add(new Shown(slot, stack.copyWithCount(1)));
        }
        next.sort((a, b) -> Integer.compare(a.slot(), b.slot()));
        return new ProfileData(description, banner, badges, List.copyOf(next), firstSeen);
    }
}
