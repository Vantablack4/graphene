package tytoo.grapheneui.api.radial;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The hub's lines. The hub is an octagon, so a line far from the middle is narrower than one in it; each is broken to
 * the width the hub has at its own height. All in font pixels from the menu's centre.
 */
final class HubText {
    static final int LINE = 10;
    static final int MOST_LINES = 4;
    private static final int INSET = 1;
    private static final String ELLIPSIS = "…";

    /** Text in one colour taking at most {@code most} lines; a line break in it starts a line. */
    record Part(String text, int color, int most) {
    }

    record Line(String text, int color, int y, int width) {
    }

    private HubText() {
    }

    /** The parts one under the other, centred on the hub. Their {@code most} add up to {@link #MOST_LINES} or less. */
    static List<Line> of(List<Part> parts, ToIntFunction<String> width) {
        // Whole before cut, and in both the fewest lines that hold it, so the block is centred.
        for (boolean cut : new boolean[] {false, true}) {
            for (int count = 1; count <= MOST_LINES; count++) {
                List<Line> lines = flow(parts, count, width, cut, false);
                if (lines != null) return lines;
            }
        }
        return flow(parts, MOST_LINES, width, true, true);
    }

    /** Lays the parts into {@code count} lines; null when that is not how many they take, unless {@code last}. */
    private static List<Line> flow(List<Part> parts, int count, ToIntFunction<String> width, boolean cut, boolean last) {
        int top = -count * LINE / 2;
        List<Line> lines = new ArrayList<>(count);
        for (Part part : parts) {
            int used = 0;
            String[] paragraphs = part.text().split("\n");
            for (int p = 0; p < paragraphs.length; p++) {
                String rest = paragraphs[p].strip();
                while (!rest.isEmpty() && used < part.most()) {
                    if (lines.size() == count) return last ? lines : null;
                    int y = top + lines.size() * LINE;
                    int wide = 2 * RadialGeometry.hubHalfWidth(y, y + LINE - 1, INSET);
                    int end = TileText.fits(rest, wide, width, true);
                    if (end == 0) return last ? lines : null;
                    String text = rest.substring(0, end).stripTrailing();
                    rest = rest.substring(end).stripLeading();
                    used++;
                    if (used == part.most() && (!rest.isEmpty() || p < paragraphs.length - 1)) {
                        if (!cut) return null;
                        while (!text.isEmpty() && width.applyAsInt(text + ELLIPSIS) > wide) text = TileText.withoutLast(text);
                        text = text.stripTrailing() + ELLIPSIS;
                    }
                    lines.add(new Line(text, part.color(), y, width.applyAsInt(text)));
                }
            }
        }
        // Fewer lines than asked for would sit off centre; a smaller count takes them.
        return last || lines.size() == count ? lines : null;
    }
}
