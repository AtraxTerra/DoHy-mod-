package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HudAnchor;
import fr.atraxterra.dohy.client.helios.hud.TextWidget;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.Choice;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.level.biome.Biome;

/**
 * Coordonnees ({@code ModuleCoordinates} du jar) : x, y et z, au besoin le chunk entre parentheses
 * et le biome. Une coordonnee negative a son signe en rouge.
 */
public final class CoordinatesModule extends HeliosModule {

    public static final CoordinatesModule INSTANCE = new CoordinatesModule();

    public enum Layout implements Choice {
        VERTICAL("Vertical"),
        HORIZONTAL("Horizontal");

        private final String label;

        Layout(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    private final ChoiceSetting<Layout> layout;
    private final BoolSetting names;
    private final BoolSetting negativeColor;
    private final BoolSetting chunk;
    private final BoolSetting biome;

    private CoordinatesModule() {
        super("coordinates");
        layout = setting(ChoiceSetting.create("alignment", Layout.VERTICAL).name("Disposition")
                .description("Range les valeurs les unes sous les autres ou sur une ligne."));
        names = setting(BoolSetting.create("showCoordinateName", true).name("Axes")
                .description("Montre le nom de l'axe devant chaque coordonnee."));
        negativeColor = setting(BoolSetting.create("showNegativeCoordinateColor", true).name("Negatifs en rouge")
                .description("Colore en rouge les coordonnees negatives."));
        chunk = setting(BoolSetting.create("showChunkCoordinate", false).name("Chunk")
                .description("Montre le chunk dans lequel tu te trouves."));
        biome = setting(BoolSetting.create("showBiomeName", false).name("Biome")
                .description("Montre le biome dans lequel tu te trouves."));
        name("Coordonnees");
        description("Affiche ta position dans le monde, et au besoin ton chunk et ton biome actuels.");
        category(HeliosCategory.INFORMATION);
        widget(TextWidget.create(this::current).preview(() -> format(-1250, 64, 830, "Plaines")))
                .anchor(HudAnchor.TOP_LEFT);
    }

    private String current() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return "";
        }
        BlockPos pos = minecraft.player.blockPosition();
        String biomeName = "";
        if (biome.on()) {
            Holder<Biome> holder = minecraft.level.getBiome(pos);
            biomeName = holder.unwrapKey().map(key -> Component.translatable(Util.makeDescriptionId("biome",
                    key.identifier())).getString()).orElse("?");
        }
        return format(pos.getX(), pos.getY(), pos.getZ(), biomeName);
    }

    String format(int x, int y, int z, String biomeName) {
        String separator = layout.is(Layout.VERTICAL) ? "\n" : "  ";
        String text = axis("x", x, true) + separator + axis("y", y, false) + separator + axis("z", z, true);
        if (biome.on()) {
            text += "\n" + biomeName;
        }
        return text;
    }

    private String axis(String name, int value, boolean hasChunk) {
        String number = value < 0 && negativeColor.on() ? "§c-§r" + Math.abs(value)
                : String.valueOf(value);
        String text = (names.on() ? name + " : " : "") + number;
        if (hasChunk && chunk.on()) {
            text += " §e(" + (value >> 4) + ")§r";
        }
        return text;
    }
}
