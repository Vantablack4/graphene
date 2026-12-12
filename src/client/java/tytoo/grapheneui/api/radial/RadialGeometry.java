package tytoo.grapheneui.api.radial;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The shape of the radial menu, in font pixels from its centre: a regular octagon ring cut into eight tiles round a small
 * hub, slot 0 at the top and on clockwise. The ring is as wide as the window has room for. Drawing and pointing both go
 * by this, so the tile under the cursor is the one that lights. Shapes are cached, so use it on the render thread only.
 */
public final class RadialGeometry {
    public static final int SLOTS = 8;
    /** The least and the most half width of the ring. */
    public static final int SMALLEST = 96;
    public static final int LARGEST = 128;
    /** Half the width of the hole in the ring. */
    public static final int INNER = 40;
    private static final int HUB = 36;
    /** The cuts between tiles run through the octagon's corners: 5 across for 12 along. */
    private static final int CUT_ACROSS = 5;
    private static final int CUT_ALONG = 12;
    private static final double CUT_LENGTH = 13.0D;
    /** Font pixels each tile keeps clear of a cut. */
    private static final double CUT_GAP = 1.0D;
    /** Font pixels the words keep clear of a tile's edge. */
    private static final int WORDS_INSET = 2;
    private static final Map<Integer, RadialGeometry> SIZES = new HashMap<>();
    private static Shape hub;

    private final int outer;
    private final Shape[] tiles = new Shape[SLOTS];
    private final int[][][] rows = new int[SLOTS][][];

    private RadialGeometry(int outer) {
        this.outer = outer;
    }

    /** The ring whose half width is {@code outer}, kept between {@link #SMALLEST} and {@link #LARGEST}. */
    public static RadialGeometry of(int outer) {
        return SIZES.computeIfAbsent(Math.clamp(outer, SMALLEST, LARGEST), RadialGeometry::new);
    }

    /** A point, in font pixels from the menu's centre unless said otherwise. */
    public record Point(int x, int y) {
    }

    /** Rectangles as x, y, wide, tall: the dark edge, the inside, and the inside's lit and shaded rims. */
    record Shape(int[] edge, int[] body, int[] light, int[] shade) {
    }

    /** Half the width of the ring. */
    public int outer() {
        return outer;
    }

    /** The slot that lies in this direction from the centre. */
    public static int slotAt(double dx, double dy) {
        double across = Math.abs(dx);
        double down = Math.abs(dy);
        if (CUT_ALONG * across <= CUT_ACROSS * down) return dy < 0 ? 0 : 4;
        if (CUT_ALONG * down <= CUT_ACROSS * across) return dx > 0 ? 2 : 6;
        if (dx > 0) return dy < 0 ? 1 : 3;
        return dy < 0 ? 7 : 5;
    }

    /** The slot the cursor points at, or -1 while it is in the hole. Past the ring still points. */
    public static int pointedAt(double dx, double dy) {
        return inOctagon(dx, dy, INNER) ? -1 : slotAt(dx, dy);
    }

    /** Whether a point is on the ring or its hole, {@code spare} font pixels of slack allowed around it. */
    boolean onWheel(double dx, double dy, int spare) {
        return inOctagon(dx, dy, outer + spare);
    }

    /** Whether a point is inside the hub, {@code inset} font pixels in from its rim. */
    static boolean inHub(double dx, double dy, int inset) {
        return inOctagon(dx, dy, HUB - inset);
    }

    /** How far to each side of the middle the hub has room between these two heights. */
    static int hubHalfWidth(int top, int bottom, int inset) {
        int far = Math.max(Math.abs(top), Math.abs(bottom));
        int half = HUB - inset;
        return Math.max(0, Math.min(half, half + corner(half) - far));
    }

    /** The middle of a slot's tile. */
    public Point centre(int slot) {
        double straight = (outer + INNER) / 2.0D;
        // A slanted side's middle lies this far along each axis: half of the half width and its corner together.
        double slant = (outer + corner(outer) + INNER + corner(INNER)) / 4.0D;
        double x = switch (slot) {
            case 2 -> straight;
            case 6 -> -straight;
            case 1, 3 -> slant;
            case 5, 7 -> -slant;
            default -> 0;
        };
        double y = switch (slot) {
            case 0 -> -straight;
            case 4 -> straight;
            case 3, 5 -> slant;
            case 1, 7 -> -slant;
            default -> 0;
        };
        return new Point((int) Math.round(x), (int) Math.round(y));
    }

    /** Whether the font pixel at this column and row, counted from the centre, is part of the slot's tile. */
    boolean inTile(int slot, int column, int row) {
        double x = column + 0.5D;
        double y = row + 0.5D;
        if (!inOctagon(x, y, outer) || inOctagon(x, y, INNER) || slotAt(x, y) != slot) return false;
        double across = Math.abs(x);
        double down = Math.abs(y);
        return Math.abs(CUT_ALONG * across - CUT_ACROSS * down) / CUT_LENGTH >= CUT_GAP
                && Math.abs(CUT_ALONG * down - CUT_ACROSS * across) / CUT_LENGTH >= CUT_GAP;
    }

    Shape tile(int slot) {
        if (tiles[slot] == null) tiles[slot] = shape((column, row) -> inTile(slot, column, row), outer);
        return tiles[slot];
    }

    /**
     * The room for words in a slot's tile: for each row, counted from {@code -outer}, the first column and the one past
     * the last, both zero where the tile has none.
     */
    int[][] rows(int slot) {
        if (rows[slot] != null) return rows[slot];
        int[][] found = new int[2 * outer][2];
        for (int row = -outer; row < outer; row++) {
            int first = 0;
            int end = 0;
            boolean any = false;
            for (int column = -outer; column < outer; column++) {
                if (!clearOfEdge(slot, column, row)) continue;
                if (!any) first = column;
                any = true;
                end = column + 1;
            }
            found[row + outer][0] = first;
            found[row + outer][1] = end;
        }
        rows[slot] = found;
        return found;
    }

    private boolean clearOfEdge(int slot, int column, int row) {
        for (int step = -WORDS_INSET; step <= WORDS_INSET; step++) {
            if (!inTile(slot, column + step, row) || !inTile(slot, column, row + step)) return false;
        }
        return true;
    }

    static Shape hub() {
        if (hub == null) hub = shape((column, row) -> inOctagon(column + 0.5D, row + 0.5D, HUB), HUB);
        return hub;
    }

    private static int corner(int half) {
        return (int) Math.round(half * (double) CUT_ACROSS / CUT_ALONG);
    }

    private static boolean inOctagon(double x, double y, int half) {
        double across = Math.abs(x);
        double down = Math.abs(y);
        return across <= half && down <= half && across + down <= half + corner(half);
    }

    @FunctionalInterface
    private interface Mask {
        boolean has(int column, int row);
    }

    private static Shape shape(Mask mask, int half) {
        Runs edge = new Runs();
        Runs body = new Runs();
        Runs light = new Runs();
        Runs shade = new Runs();
        for (int row = -half; row < half; row++) {
            for (int column = -half; column < half; column++) {
                if (!mask.has(column, row)) continue;
                if (isEdge(mask, column, row)) {
                    edge.add(column, row);
                    continue;
                }
                body.add(column, row);
                if (isEdge(mask, column - 1, row) || isEdge(mask, column, row - 1)) light.add(column, row);
                else if (isEdge(mask, column + 1, row) || isEdge(mask, column, row + 1)) shade.add(column, row);
            }
        }
        return new Shape(edge.toArray(), body.toArray(), light.toArray(), shade.toArray());
    }

    private static boolean isEdge(Mask mask, int column, int row) {
        return mask.has(column, row) && !(mask.has(column - 1, row) && mask.has(column + 1, row)
                && mask.has(column, row - 1) && mask.has(column, row + 1));
    }

    /** Pixels added row by row, left to right, joined into rows and the rows into rectangles. */
    private static final class Runs {
        private final List<int[]> rectangles = new ArrayList<>();
        /** The rectangle last ended at each start and width, to grow where the next row is the same. */
        private final Map<Long, int[]> open = new HashMap<>();
        private int column;
        private int row;
        private int length;

        void add(int nextColumn, int nextRow) {
            if (length > 0 && nextRow == row && nextColumn == column + length) {
                length++;
                return;
            }
            end();
            column = nextColumn;
            row = nextRow;
            length = 1;
        }

        private void end() {
            if (length == 0) return;
            long key = (long) column << 32 | length;
            int[] above = open.get(key);
            if (above != null && above[1] + above[3] == row) {
                above[3]++;
            } else {
                int[] rectangle = {column, row, length, 1};
                rectangles.add(rectangle);
                open.put(key, rectangle);
            }
            length = 0;
        }

        int[] toArray() {
            end();
            int[] values = new int[rectangles.size() * 4];
            for (int i = 0; i < rectangles.size(); i++) System.arraycopy(rectangles.get(i), 0, values, i * 4, 4);
            return values;
        }
    }
}
