package fr.atraxterra.dohy.client.helios.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Un widget de texte ({@code TextHudWidget} du jar) : une ou plusieurs lignes (separees par un saut
 * de ligne), de 10 pixels de haut, alignees selon l'apparence, dans une marge de 4.
 */
public class TextWidget extends HudWidget {

    private final Supplier<String> text;
    private Supplier<String> preview;
    private final List<String> lines = new ArrayList<>();
    private final List<String> previewLines = new ArrayList<>();
    private HudPainter measurer;

    public TextWidget(Supplier<String> text) {
        this.text = text;
        exclude(HudStyles.Part.ICON);
    }

    public static TextWidget create(Supplier<String> text) {
        return new TextWidget(text);
    }

    public TextWidget preview(Supplier<String> value) {
        this.preview = value;
        return this;
    }

    private List<String> lines(boolean previewing) {
        List<String> target = previewing ? previewLines : lines;
        target.clear();
        String value = previewing && preview != null ? preview.get() : text.get();
        if (value != null && !value.isEmpty()) {
            for (String line : value.split("\n", -1)) {
                target.add(line);
            }
        }
        return target;
    }

    @Override
    protected boolean hasContent() {
        String value = text.get();
        return value != null && !value.isEmpty();
    }

    @Override
    public double contentWidth(boolean previewing) {
        float widest = 0.0f;
        HudStyles.Font face = appearance().fontValue();
        for (String line : lines(previewing)) {
            widest = Math.max(widest, HeliosHud.measure(face, line));
        }
        return Math.ceil(widest) + HudPainter.PAD * 2.0f;
    }

    @Override
    public double contentHeight(boolean previewing) {
        return 4.0d + Math.max(1, lines(previewing).size()) * HudPainter.LINE;
    }

    @Override
    protected void drawContent(HudPainter painter, float alpha, boolean previewing) {
        HudAppearance look = appearance();
        HudStyles.Align align = look.alignValue();
        float width = painter.boundsWidth();
        float x = switch (align) {
            case LEFT -> HudPainter.PAD;
            case CENTER -> width / 2.0f;
            case RIGHT -> width - HudPainter.PAD;
        };
        List<String> drawn = lines(previewing);
        for (int index = 0; index < drawn.size(); index++) {
            painter.text(look.fontValue(), drawn.get(index), x, 2.0f + index * HudPainter.LINE, look.text(alpha),
                    look.shadowOn(), align);
        }
    }
}
