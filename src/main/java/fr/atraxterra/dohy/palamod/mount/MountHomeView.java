package fr.atraxterra.dohy.palamod.mount;

import fr.atraxterra.dohy.ui.view.UiNet;
import fr.atraxterra.dohy.ui.view.UiView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * L'accueil de la monture, calcule par le serveur, pour l'ecran de Paladium ({@code UIMountHome} du
 * jar Mount 6.1.0, dessine par {@code MountHomeScreen}).
 *
 * @param name       le nom de la monture
 * @param species    son espece ({@link MountSpecies#id()}), pour son portrait
 * @param level      son niveau
 * @param xpPercent  l'XP vers le niveau suivant, en pour cent (100 au maximum)
 * @param hpPercent  sa vie, en pour cent
 * @param food       son energie, et son maximum
 * @param shared     la part de l'XP du joueur qui lui revient, en pour cent
 * @param summoned   invoquee : son inventaire s'ouvre
 * @param summonable assez haut niveau pour etre invoquee
 * @param croquettes les croquettes que porte le joueur
 * @param sheet      sa fiche, pour la bulle de son portrait
 * @param skills     les competences de son espece
 */
public record MountHomeView(String name, String species, int level, int xpPercent, int hpPercent, int food,
                            int maxFood, int shared, boolean summoned, boolean summonable, int croquettes,
                            List<String> sheet, List<Skill> skills) implements UiView {

    public static final Identifier ID = UiNet.id("mount_home_paladium");

    /** Une competence de l'espece : son nom et ce qu'elle fait. */
    public record Skill(String title, String description) {
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, MountHomeView> STREAM_CODEC =
            StreamCodec.of(MountHomeView::write, MountHomeView::read);

    private static void write(RegistryFriendlyByteBuf buffer, MountHomeView view) {
        buffer.writeUtf(view.name);
        buffer.writeUtf(view.species);
        buffer.writeVarInt(view.level);
        buffer.writeVarInt(view.xpPercent);
        buffer.writeVarInt(view.hpPercent);
        buffer.writeVarInt(view.food);
        buffer.writeVarInt(view.maxFood);
        buffer.writeVarInt(view.shared);
        buffer.writeBoolean(view.summoned);
        buffer.writeBoolean(view.summonable);
        buffer.writeVarInt(view.croquettes);
        buffer.writeVarInt(view.sheet.size());
        view.sheet.forEach(buffer::writeUtf);
        buffer.writeVarInt(view.skills.size());
        for (Skill skill : view.skills) {
            buffer.writeUtf(skill.title());
            buffer.writeUtf(skill.description());
        }
    }

    private static MountHomeView read(RegistryFriendlyByteBuf buffer) {
        String name = buffer.readUtf();
        String species = buffer.readUtf();
        int level = buffer.readVarInt();
        int xp = buffer.readVarInt();
        int hp = buffer.readVarInt();
        int food = buffer.readVarInt();
        int maxFood = buffer.readVarInt();
        int shared = buffer.readVarInt();
        boolean summoned = buffer.readBoolean();
        boolean summonable = buffer.readBoolean();
        int croquettes = buffer.readVarInt();
        int lines = Math.min(buffer.readVarInt(), 32);
        List<String> sheet = new ArrayList<>(lines);
        for (int index = 0; index < lines; index++) {
            sheet.add(buffer.readUtf());
        }
        int count = Math.min(buffer.readVarInt(), 16);
        List<Skill> skills = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            skills.add(new Skill(buffer.readUtf(), buffer.readUtf()));
        }
        return new MountHomeView(name, species, level, xp, hp, food, maxFood, shared, summoned, summonable,
                croquettes, sheet, skills);
    }

    @Override
    public Identifier viewId() {
        return ID;
    }
}
