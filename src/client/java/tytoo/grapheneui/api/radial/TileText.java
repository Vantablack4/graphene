package tytoo.grapheneui.api.radial;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Where an icon and a name go inside one tile. A tile is no rectangle, so every line has the width the tile has at its
 * own height; nothing is drawn outside it. All in font pixels from the menu's centre.
 *
 * @param iconX where the icon's box starts; it is {@code iconWide} by {@code iconTall}, 16 square for an item
 * @param cut   whether the name did not fit and ends in an ellipsis
 */
record TileText(int iconX, int iconY, int iconWide, int iconTall, List<Line> lines, boolean cut) {
    static final int ICON = 16;
    static final int LINE = 9;
    private static final int GAP = 1;
    private static final int MOST_LINES = 3;
    private static final String ELLIPSIS = "…";
    /** The icon goes under the name only where that puts the two this much nearer the tile's middle. */
    private static final int ICON_UNDER_COSTS = 24;

    /** One line of the name; {@code y} is the top of its {@link #LINE} rows. */
    record Line(String text, int x, int y, int width) {
    }

    /**
     * @param rows  the tile's room, as {@link RadialGeometry#rows} gives it
     * @param outer half the width of the ring, which is what row 0 of {@code rows} is above the centre
     * @param width the width of a text
     */
    static TileText of(int[][] rows, int outer, RadialGeometry.Point centre, String name, ToIntFunction<String> width) {
        return of(rows, outer, centre, name, width, ICON, ICON);
    }

    /**
     * As large a picture of this shape as leaves the name whole, {@code wide} by {@code tall} at most; where even 16
     * rows of it do not, the picture gets the room and the name is cut.
     */
    static TileText picture(int[][] rows, int outer, RadialGeometry.Point centre, String name, ToIntFunction<String> width,
            int wide, int tall) {
        TileText smallest = null;
        for (int high = tall; high >= ICON; high -= 4) {
            TileText text = of(rows, outer, centre, name, width, Math.max(ICON, wide * high / tall), high);
            if (!text.cut()) return text;
            if (!text.lines().isEmpty()) smallest = text;
        }
        return smallest != null ? smallest : of(rows, outer, centre, name, width);
    }

    private static TileText of(int[][] rows, int outer, RadialGeometry.Point centre, String name,
            ToIntFunction<String> width, int iconWide, int iconTall) {
        // Whole words first, then words broken, and only then a cut name.
        for (Fit fit : Fit.values()) {
            for (int lines = 1; lines <= MOST_LINES; lines++) {
                int count = fit == Fit.CUT ? MOST_LINES + 1 - lines : lines;
                TileText best = null;
                int bestAway = Integer.MAX_VALUE;
                int tall = iconTall + GAP + count * LINE;
                for (int top = -outer; top + tall <= outer; top++) {
                    for (boolean iconFirst : new boolean[] {true, false}) {
                        int away = Math.abs(top + tall / 2 - centre.y()) + (iconFirst ? 0 : ICON_UNDER_COSTS);
                        if (away >= bestAway) continue;
                        TileText placed = place(rows, outer, centre.x(), name, width, fit, count, top, iconFirst, iconWide, iconTall);
                        if (placed == null) continue;
                        best = placed;
                        bestAway = away;
                    }
                }
                if (best != null) return best;
            }
        }
        return new TileText(centre.x() - iconWide / 2, centre.y() - iconTall / 2, iconWide, iconTall, List.of(),
                !name.isEmpty());
    }

    private enum Fit {
        WORDS, BROKEN, CUT
    }

    private static TileText place(int[][] rows, int outer, int middle, String name, ToIntFunction<String> width, Fit fit,
            int count, int top, boolean iconFirst, int iconWide, int iconTall) {
        int iconY = iconFirst ? top : top + count * LINE + GAP;
        int textY = iconFirst ? top + iconTall + GAP : top;
        int[] icon = room(rows, outer, iconY, iconTall);
        if (icon[1] - icon[0] < iconWide) return null;
        List<Line> lines = new ArrayList<>(count);
        String rest = name;
        boolean cut = false;
        for (int i = 0; i < count && !rest.isEmpty(); i++) {
            int y = textY + i * LINE;
            int[] room = room(rows, outer, y, LINE);
            int wide = room[1] - room[0];
            boolean last = i == count - 1;
            int end = fits(rest, wide, width, fit != Fit.WORDS);
            if (end == 0) return null;
            String text = rest.substring(0, end).stripTrailing();
            rest = rest.substring(end).stripLeading();
            if (last && !rest.isEmpty()) {
                if (fit != Fit.CUT) return null;
                while (!text.isEmpty() && width.applyAsInt(text + ELLIPSIS) > wide) text = withoutLast(text);
                if (text.isEmpty()) return null;
                text = text.stripTrailing() + ELLIPSIS;
                cut = true;
            }
            int textWide = width.applyAsInt(text);
            int x = Math.clamp(middle - textWide / 2, room[0], Math.max(room[0], room[1] - textWide));
            lines.add(new Line(text, x, y, textWide));
        }
        if (!rest.isEmpty() && !cut) return null;
        return new TileText(Math.clamp(middle - iconWide / 2, icon[0], icon[1] - iconWide), iconY, iconWide, iconTall, lines,
                cut);
    }

    /** The columns every one of these rows has. */
    private static int[] room(int[][] rows, int outer, int top, int tall) {
        int first = Integer.MIN_VALUE;
        int end = Integer.MAX_VALUE;
        for (int row = top; row < top + tall; row++) {
            int index = row + outer;
            if (index < 0 || index >= rows.length || rows[index][1] <= rows[index][0]) return new int[] {0, 0};
            first = Math.max(first, rows[index][0]);
            end = Math.min(end, rows[index][1]);
        }
        return end > first ? new int[] {first, end} : new int[] {0, 0};
    }

    static String withoutLast(String text) {
        return text.substring(0, text.offsetByCodePoints(text.length(), -1));
    }

    /** How many characters of {@code text} go on a line this wide; 0 when not even a word or a letter does. */
    static int fits(String text, int wide, ToIntFunction<String> width, boolean mayBreak) {
        if (width.applyAsInt(text) <= wide) return text.length();
        int space = 0;
        for (int i = text.indexOf(' '); i >= 0; i = text.indexOf(' ', i + 1)) {
            if (width.applyAsInt(text.substring(0, i)) > wide) break;
            space = i;
        }
        if (space > 0 || !mayBreak) return space;
        int end = 0;
        while (end < text.length()) {
            int next = text.offsetByCodePoints(end, 1);
            if (width.applyAsInt(text.substring(0, next)) > wide) break;
            end = next;
        }
        return end;
    }
}
