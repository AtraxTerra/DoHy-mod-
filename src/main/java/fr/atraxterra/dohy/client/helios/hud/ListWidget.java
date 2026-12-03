package fr.atraxterra.dohy.client.helios.hud;

import fr.atraxterra.dohy.client.helios.setting.NumberSetting;
import fr.atraxterra.dohy.client.helios.setting.Setting;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Un widget en liste ({@code ListHudWidget} du jar) : des lignes avec un objet a gauche (a droite si
 * le widget est ancre a droite), qui entrent et sortent en glissant de 3 pixels en 120 ms ; au-dela
 * du nombre maximum de lignes, une derniere ligne « +N ».
 */
public class ListWidget extends HudWidget {

    private static final long FADE = 120L;

    private final Supplier<List<HudRow>> rows;
    private Supplier<List<HudRow>> preview;
    private final NumberSetting maxRows = NumberSetting.create("maxRows", 5.0d).range(1.0d, 20.0d, 1.0d)
            .name("Nombre maximum de lignes").section("Affichage");
    private boolean adjustable;
    /** Les lignes a l'ecran et leur presence (0 a 1), dans l'ordre. */
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    private static final class Entry {
        HudRow row;
        float presence;
        boolean leaving;
    }

    public ListWidget(Supplier<List<HudRow>> rows) {
        this.rows = rows;
        exclude(HudStyles.Part.ALIGN);
    }

    public static ListWidget create(Supplier<List<HudRow>> rows) {
        return new ListWidget(rows);
    }

    public ListWidget preview(Supplier<List<HudRow>> value) {
        this.preview = value;
        return this;
    }

    public ListWidget maxRows(int value) {
        maxRows.set((double) value);
        return this;
    }

    public ListWidget adjustableRows(boolean value) {
        this.adjustable = value;
        return this;
    }

    public int maxRowCount() {
        return maxRows.intValue();
    }

    @Override
    public List<Setting<?, ?>> ownSettings() {
        return adjustable ? List.of(maxRows) : List.of();
    }

    protected List<HudRow> currentRows(boolean previewing) {
        List<HudRow> list = previewing && preview != null ? preview.get() : rows.get();
        return limit(list == null ? List.of() : list);
    }

    private List<HudRow> limit(List<HudRow> list) {
        int max = maxRowCount();
        if (list.size() <= max) {
            return list;
        }
        List<HudRow> cut = new ArrayList<>(list.subList(0, Math.max(0, max - 1)));
        cut.add(HudRow.overflow(list.size() - max + 1));
        return cut;
    }

    @Override
    protected boolean hasContent() {
        List<HudRow> list = rows.get();
        return list != null && !list.isEmpty();
    }

    /** Met a jour la presence des lignes (une fois par image). */
    private List<Entry> update(boolean previewing) {
        List<HudRow> list = currentRows(previewing);
        if (previewing) {
            List<Entry> fixed = new ArrayList<>();
            for (HudRow row : list) {
                Entry entry = new Entry();
                entry.row = row;
                entry.presence = 1.0f;
                fixed.add(entry);
            }
            return fixed;
        }
        float step = Math.min(1.0f, HeliosHud.frameMillis() / (float) FADE);
        Map<String, HudRow> wanted = new HashMap<>();
        for (HudRow row : list) {
            wanted.put(row.key(), row);
        }
        for (Entry entry : entries.values()) {
            entry.leaving = !wanted.containsKey(entry.row.key());
        }
        Map<String, Entry> next = new LinkedHashMap<>();
        for (HudRow row : list) {
            Entry entry = entries.get(row.key());
            if (entry == null) {
                entry = new Entry();
                entry.presence = 0.0f;
            }
            entry.row = row;
            entry.leaving = false;
            next.put(row.key(), entry);
        }
        // les lignes qui s'en vont restent le temps de glisser
        for (Map.Entry<String, Entry> old : entries.entrySet()) {
            if (old.getValue().leaving && !next.containsKey(old.getKey())) {
                next.put(old.getKey(), old.getValue());
            }
        }
        entries.clear();
        for (Map.Entry<String, Entry> item : next.entrySet()) {
            Entry entry = item.getValue();
            entry.presence = entry.leaving ? Math.max(0.0f, entry.presence - step)
                    : Math.min(1.0f, entry.presence + step);
            if (!entry.leaving || entry.presence > 0.0f) {
                entries.put(item.getKey(), entry);
            }
        }
        return new ArrayList<>(entries.values());
    }

    private static float rowWidth(HudStyles.Font face, HudRow row) {
        float text = HeliosHud.measure(face, row.text());
        if (row.detail() != null) {
            text = Math.max(text, HeliosHud.measure(face, row.detail()));
        }
        if (row.isOverflow()) {
            return text + 10.0f;
        }
        return row.hasIcon() ? 12.0f + row.iconSize() + text : 10.0f + text;
    }

    @Override
    public double contentWidth(boolean previewing) {
        HudStyles.Font face = appearance().fontValue();
        float widest = 0.0f;
        for (HudRow row : currentRows(previewing)) {
            widest = Math.max(widest, rowWidth(face, row));
        }
        return Math.ceil(widest);
    }

    @Override
    public double contentHeight(boolean previewing) {
        float height = 0.0f;
        for (HudRow row : currentRows(previewing)) {
            height += row.height() + 2.0f;
        }
        return height < 0.01f ? 0.0d : height + 4.0f;
    }

    @Override
    protected void drawContent(HudPainter painter, float alpha, boolean previewing) {
        boolean right = placementAnchor().x() >= 1.0d;
        float y = 3.0f;
        for (Entry entry : update(previewing)) {
            float presence = entry.presence;
            if (presence <= 0.01f) {
                continue;
            }
            drawRow(painter, entry.row, right, y, alpha * presence, (1.0f - presence) * 3.0f);
            y += (entry.row.height() + 2.0f) * presence;
        }
    }

    /** L'ancre de la place actuelle (celle par defaut tant qu'il est en attente). */
    protected HudAnchor placementAnchor() {
        HudPlacement placement = placement();
        return placement != null ? placement.anchor() : defaultAnchor();
    }

    protected void drawRow(HudPainter painter, HudRow row, boolean right, float y, float alpha, float slide) {
        HudAppearance look = appearance();
        HudStyles.Font face = look.fontValue();
        float width = painter.boundsWidth();
        float icon = row.iconSize();
        int color = look.text(alpha);
        if (row.isOverflow()) {
            float x = right ? width - 5.0f + slide : 5.0f - slide;
            painter.text(face, row.text(), x, y - 1.0f, HudAppearance.multiply(color, 0.7f), look.shadowOn(),
                    right ? HudStyles.Align.RIGHT : HudStyles.Align.LEFT);
            return;
        }
        float iconX = right ? width - 5.0f - icon + slide : 5.0f - slide;
        if (row.hasIcon()) {
            painter.item(row.item(), iconX, y + (row.height() - icon) / 2.0f, icon, row.durabilityBarOn());
        }
        float textX = right ? (row.hasIcon() ? iconX - 2.0f : width - 5.0f + slide)
                : (row.hasIcon() ? iconX + icon + 2.0f : 5.0f - slide);
        HudStyles.Align align = right ? HudStyles.Align.RIGHT : HudStyles.Align.LEFT;
        float textY = row.detail() == null ? y : y;
        painter.text(face, row.text(), textX, textY, color, look.shadowOn(), align);
        if (row.detail() != null) {
            painter.text(face, row.detail(), textX, y + 8.0f, HudAppearance.multiply(color, 0.7f), look.shadowOn(),
                    align);
        }
    }

    /** Pour les widgets qui comptent le temps : le temps depuis la derniere image. */
    protected static long now() {
        return Util.getMillis();
    }
}
