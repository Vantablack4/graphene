package tytoo.grapheneui.api.hud;

import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * One line of {@link HudPart}s, some at its left and some at its right, all centred on it. Where both sides do not fit,
 * the right side moves under the left one, and the left side's last words wrap; nothing is cut. Also draws by itself, outside a panel.
 *
 * <pre>{@code
 * HudLine.of().left(HudPart.text(name, HudColors.LABEL)).right(HudPart.bar(HudBar.smooth(0.7F)))
 * HudLine.of().height(22).left(HudPart.icon(HudIcon.STAR, HudColors.GOLD), HudPart.text(title, HudColors.TEXT))
 * }</pre>
 */
public final class HudLine implements HudRow {
    /** The least room between the two sides. */
    private static final int BETWEEN = 16;
    private final List<HudPart> left = new ArrayList<>();
    private final List<HudPart> right = new ArrayList<>();
    private int height = HudCanvas.LINE;
    private int gap = 8;
    private int rightGap = 8;

    private HudLine() {
    }

    /** A 20 px line with 8 px between its parts. */
    public static HudLine of() {
        return new HudLine();
    }

    public HudLine left(HudPart... parts) {
        left.addAll(List.of(parts));
        return this;
    }

    public HudLine right(HudPart... parts) {
        right.addAll(List.of(parts));
        return this;
    }

    /** The least height; a taller part makes the line taller. */
    public HudLine height(int value) {
        height = value;
        return this;
    }

    /** Between the parts of the left side. */
    public HudLine gap(int value) {
        gap = value;
        return this;
    }

    /** Between the parts of the right side. */
    public HudLine rightGap(int value) {
        rightGap = value;
        return this;
    }

    private int side(HudCanvas canvas, List<HudPart> parts, int between) {
        int wide = -between;
        for (HudPart part : parts) wide += between + part.width(canvas);
        return parts.isEmpty() ? 0 : wide;
    }

    private boolean together(HudCanvas canvas, int width) {
        return left.isEmpty() || right.isEmpty() || width(canvas) <= width;
    }

    /** The left side's last part, when it is words that have to wrap into this width. */
    private HudParts.Text wrapping(HudCanvas canvas, int width) {
        return !left.isEmpty() && left.getLast() instanceof HudParts.Text words && side(canvas, left, gap) > width ? words : null;
    }

    private int wrapRoom(HudCanvas canvas, HudParts.Text words, int width) {
        return Math.max(1, width - side(canvas, left, gap) + words.width(canvas));
    }

    /** How much taller wrapped words make it. */
    private int extra(HudCanvas canvas, int width) {
        HudParts.Text words = wrapping(canvas, width);
        return words == null ? 0 : (canvas.wrap(words.text(), wrapRoom(canvas, words, width)).size() - 1) * HudCanvas.LINE;
    }

    private int tall() {
        int tall = height;
        for (HudPart part : left) tall = Math.max(tall, part.height());
        for (HudPart part : right) tall = Math.max(tall, part.height());
        return tall;
    }

    @Override
    public int width(HudCanvas canvas) {
        int sides = side(canvas, left, gap) + side(canvas, right, rightGap);
        return left.isEmpty() || right.isEmpty() ? sides : sides + BETWEEN;
    }

    @Override
    public int height(HudCanvas canvas, int width) {
        return extra(canvas, width) + (together(canvas, width) ? tall() : 2 * tall());
    }

    @Override
    public void draw(HudCanvas canvas, int x, int y, int width) {
        int tall = tall();
        HudParts.Text words = wrapping(canvas, width);
        if (words == null) {
            side(canvas, left, gap, x, y, tall);
        } else {
            int room = wrapRoom(canvas, words, width);
            side(canvas, left.subList(0, left.size() - 1), gap, x, y, tall);
            int at = y + (tall - HudCanvas.LINE) / 2;
            for (FormattedCharSequence line : canvas.wrap(words.text(), room)) {
                words.drawLine(canvas, line, x + width - room, at);
                at += HudCanvas.LINE;
            }
        }
        int top = together(canvas, width) ? y : y + tall + extra(canvas, width);
        side(canvas, right, rightGap, x + width - side(canvas, right, rightGap), top, tall);
    }

    private static void side(HudCanvas canvas, List<HudPart> parts, int between, int x, int y, int tall) {
        int at = x;
        for (HudPart part : parts) {
            part.draw(canvas, at, y + Math.floorDiv(tall - part.height(), 2));
            at += part.width(canvas) + between;
        }
    }

    @Override
    public void describe(Consumer<String> lines) {
        StringBuilder words = new StringBuilder();
        for (List<HudPart> side : List.of(left, right)) {
            for (HudPart part : side) {
                String said = part.describe();
                if (!said.isBlank()) words.append(words.isEmpty() ? "" : " ").append(said.trim());
            }
            if (side == left && !words.isEmpty() && !right.isEmpty()) words.append(':');
        }
        if (!words.isEmpty()) lines.accept(words.toString());
    }
}
