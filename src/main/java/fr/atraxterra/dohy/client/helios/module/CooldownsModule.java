package fr.atraxterra.dohy.client.helios.module;

import fr.atraxterra.dohy.DoHy;
import fr.atraxterra.dohy.client.helios.HeliosCategory;
import fr.atraxterra.dohy.client.helios.HeliosModule;
import fr.atraxterra.dohy.client.helios.hud.HudAnchor;
import fr.atraxterra.dohy.client.helios.hud.HudAppearance;
import fr.atraxterra.dohy.client.helios.hud.HudPainter;
import fr.atraxterra.dohy.client.helios.hud.HudRow;
import fr.atraxterra.dohy.client.helios.hud.HudStyles;
import fr.atraxterra.dohy.client.helios.hud.ListWidget;
import fr.atraxterra.dohy.client.helios.setting.BoolSetting;
import fr.atraxterra.dohy.client.helios.setting.Choice;
import fr.atraxterra.dohy.client.helios.setting.ChoiceSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Recharges ({@code ModuleCooldowns} du jar) : les objets en recharge (sticks, gadgets, tout ce
 * qui a une recharge du jeu), en anneaux qui se vident autour de l'objet ou en liste avec le temps
 * restant ; l'anneau passe au rouge la derniere seconde.
 */
public final class CooldownsModule extends HeliosModule {

    public static final CooldownsModule INSTANCE = new CooldownsModule();
    private static final int LAST_SECOND = 0xFFE74C3C;

    public enum Style implements Choice {
        RING("Anneaux"),
        LIST("Liste");

        private final String label;

        Style(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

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

    /** Une recharge : l'objet, le temps restant et la part restante (1 au debut, 0 a la fin). */
    record Cooldown(ItemStack item, String name, long remaining, float left) {
    }

    private final ChoiceSetting<Style> style;
    private final ChoiceSetting<Layout> layout;
    private final BoolSetting showTime;

    private static Field mapField;
    private static Field tickField;
    private static boolean failed;

    private CooldownsModule() {
        super("cooldowns");
        style = setting(ChoiceSetting.create("style", Style.RING).name("Style")
                .description("Anneau autour de chaque objet, ou liste avec le nom et le temps restant."));
        layout = setting(ChoiceSetting.create("layout", Layout.VERTICAL).name("Disposition")
                .description("Empile les anneaux en colonne ou les aligne en ligne.")
                .visibleWhen(() -> style.is(Style.RING)));
        showTime = setting(BoolSetting.create("showTime", true).name("Temps restant")
                .description("Affiche le temps restant sous chaque anneau.").visibleWhen(() -> style.is(Style.RING)));
        name("Recharges");
        description("Affiche le temps de recharge de tes objets et capacites.");
        category(HeliosCategory.OBJECTS);
        widget(new Rings()).anchor(HudAnchor.RIGHT).hiddenReason("Aucune recharge en cours.")
                .exclude(HudStyles.Part.ICON);
    }

    /** Les recharges du joueur, de la plus courte a la plus longue. */
    static List<Cooldown> current() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || failed) {
            return List.of();
        }
        try {
            ItemCooldowns cooldowns = player.getCooldowns();
            resolve();
            @SuppressWarnings("unchecked")
            Map<Identifier, Object> map = (Map<Identifier, Object>) mapField.get(cooldowns);
            int now = tickField.getInt(cooldowns);
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            List<Cooldown> list = new ArrayList<>();
            for (Map.Entry<Identifier, Object> entry : map.entrySet()) {
                Object instance = entry.getValue();
                int start = field(instance, "startTime");
                int end = field(instance, "endTime");
                float total = Math.max(1, end - start);
                float left = (end - now - partial) / total;
                if (left <= 0.0f) {
                    continue;
                }
                ItemStack stack = icon(player, cooldowns, entry.getKey());
                long remaining = (long) ((end - now - partial) * 50.0f);
                list.add(new Cooldown(stack, stack.isEmpty() ? entry.getKey().getPath()
                        : stack.getHoverName().getString(), remaining, Math.min(1.0f, left)));
            }
            list.sort(Comparator.comparingLong(Cooldown::remaining));
            return list;
        } catch (ReflectiveOperationException | RuntimeException error) {
            failed = true;
            DoHy.LOGGER.warn("Helios : recharges du jeu illisibles, le widget reste vide", error);
            return List.of();
        }
    }

    private static void resolve() throws ReflectiveOperationException {
        if (mapField != null) {
            return;
        }
        for (Field field : ItemCooldowns.class.getDeclaredFields()) {
            if (Map.class.isAssignableFrom(field.getType())) {
                field.setAccessible(true);
                mapField = field;
            } else if (field.getType() == int.class && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                field.setAccessible(true);
                tickField = field;
            }
        }
        if (mapField == null || tickField == null) {
            throw new NoSuchFieldException("ItemCooldowns");
        }
    }

    private static int field(Object instance, String name) throws ReflectiveOperationException {
        Field field = instance.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.getInt(instance);
    }

    /** L'objet de la recharge : celui du meme nom, ou un objet de l'inventaire du meme groupe. */
    private static ItemStack icon(LocalPlayer player, ItemCooldowns cooldowns, Identifier group) {
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (!stack.isEmpty() && group.equals(cooldowns.getCooldownGroup(stack))) {
                return stack.copyWithCount(1);
            }
        }
        return BuiltInRegistries.ITEM.getOptional(group).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    private List<HudRow> rows(List<Cooldown> list) {
        List<HudRow> rows = new ArrayList<>();
        for (Cooldown cooldown : list) {
            rows.add(HudRow.create(cooldown.name()).detail("§7" + HudModule.INSTANCE.duration(cooldown.remaining()))
                    .item(cooldown.item()).key(cooldown.name()));
        }
        return rows;
    }

    private static List<Cooldown> previewList() {
        return List.of(new Cooldown(new ItemStack(Items.BLAZE_ROD), "Stick de soin", 12400L, 0.62f),
                new Cooldown(new ItemStack(Items.FEATHER), "Dash", 800L, 0.16f),
                new Cooldown(new ItemStack(Items.AMETHYST_SHARD), "Pierre legendaire", 754000L, 0.9f));
    }

    /** Les recharges en anneaux, ou en liste (le widget du jar, {@code CooldownsHudWidget}). */
    final class Rings extends ListWidget {

        /** Une case d'anneau : 36 pixels de large, 46 de haut avec le temps, 34 sans. */
        private static final float CELL = 36.0f;

        Rings() {
            super(() -> INSTANCE.rows(current()));
            preview(() -> INSTANCE.rows(previewList()));
            adjustableRows(true);
            maxRows(5);
        }

        private List<Cooldown> list(boolean preview) {
            return preview ? previewList() : current();
        }

        @Override
        protected boolean hasContent() {
            return !current().isEmpty();
        }

        private float cellHeight() {
            return showTime.on() ? 46.0f : 34.0f;
        }

        private int count(boolean preview) {
            return Math.min(list(preview).size(), maxRowCount());
        }

        @Override
        public double contentWidth(boolean preview) {
            if (style.is(Style.LIST)) {
                return super.contentWidth(preview);
            }
            int count = count(preview);
            if (count <= 0) {
                return 0.0d;
            }
            return layout.is(Layout.HORIZONTAL) ? 4.0d + count * (CELL + 2.0d) : 4.0d + CELL;
        }

        @Override
        public double contentHeight(boolean preview) {
            if (style.is(Style.LIST)) {
                return super.contentHeight(preview);
            }
            int count = count(preview);
            if (count <= 0) {
                return 0.0d;
            }
            return layout.is(Layout.HORIZONTAL) ? 4.0d + cellHeight() : 2.0d + count * cellHeight();
        }

        @Override
        protected void drawContent(HudPainter painter, float alpha, boolean preview) {
            if (style.is(Style.LIST)) {
                super.drawContent(painter, alpha, preview);
                return;
            }
            List<Cooldown> list = list(preview);
            int max = maxRowCount();
            boolean horizontal = layout.is(Layout.HORIZONTAL);
            float x = 2.0f;
            float y = 2.0f;
            for (int index = 0; index < Math.min(list.size(), max); index++) {
                if (index == max - 1 && list.size() > max) {
                    HudAppearance look = appearance();
                    painter.text(look.fontValue(), "+" + (list.size() - max + 1), x + CELL / 2.0f,
                            y + cellHeight() / 2.0f - 5.0f, look.text(alpha * 0.7f), look.shadowOn(),
                            HudStyles.Align.CENTER);
                    break;
                }
                ring(painter, list.get(index), x, y, alpha);
                if (horizontal) {
                    x += CELL + 2.0f;
                } else {
                    y += cellHeight();
                }
            }
        }

        private void ring(HudPainter painter, Cooldown cooldown, float x, float y, float alpha) {
            HudAppearance look = appearance();
            boolean ending = cooldown.remaining() < 1000L;
            int color = ending ? HudAppearance.multiply(LAST_SECOND, alpha) : look.accent(alpha);
            float cx = x + CELL / 2.0f;
            float cy = y + 16.0f;
            painter.ring(cx, cy, 15.0f, 13.5f, 0.0f, 1.0f, HudAppearance.multiply(0xFF646464, alpha));
            painter.ring(cx, cy, 15.0f, 13.5f, 0.0f, cooldown.left(), color);
            painter.item(cooldown.item(), cx - 8.0f, cy - 8.0f, 16.0f, false);
            if (showTime.on()) {
                String time = (ending ? "§c" : "") + HudModule.INSTANCE.duration(cooldown.remaining());
                painter.text(look.fontValue(), time, cx, y + 33.0f, look.text(alpha), look.shadowOn(),
                        HudStyles.Align.CENTER);
            }
        }
    }
}
