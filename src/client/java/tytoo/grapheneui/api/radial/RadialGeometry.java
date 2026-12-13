package tytoo.grapheneui.api.radial;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The shape of the radial menu, in font pixels from its centre: an octagon ring, a fifth wider than tall, cut into eight
 * tiles round a small hub, slot 0 at the top and on clockwise. The ring is as large as the window has room for. Drawing
 * and pointing both go by this, so the tile under the cursor is the one that lights. Shapes are cached, so use it on the
 * render thread only.
 */
public final class RadialGeometry {
    public static final int SLOTS = 8;
    /** The least and the most half height of the ring. */
    public static final int SMALLEST = 96;
    public static final int LARGEST = 121;
    /** Half the height of the hole in the ring. */
    public static final int INNER = 24;
    /** How much wider than tall the wheel is. */
    public static final double STRETCH = 1.2D;
    /** How far the gold rim and its two dark lines reach past the ring. */
    public static final int RIM = 3;
    /** Half the height of the hub's dark seat, and of its face. */
    private static final int HUB = 25;
    private static final int HUB_FACE = 22;
    /** The cuts between tiles run through the octagon's corners: 5 across for 12 along. */
    private static final int CUT_ACROSS = 5;
    private static final int CUT_ALONG = 12;
    /** Font pixels the words keep clear of a tile's edge. */
    private static final int WORDS_INSET = 3;
    /** How far a centre of a tile's words lies from the middle, against the ring's half height. */
    private static final double WORDS_AT = 0.69D;
    private static final Map<Integer, RadialGeometry> SIZES = new HashMap<>();
    private static Hub hub;

    private final int outer;
    private final Tile[] tiles = new Tile[SLOTS];
    private final int[][][] rows = new int[SLOTS][][];
    private Rim rim;

    private RadialGeometry(int outer) {
        this.outer = outer;
    }

    /** The ring whose half height is {@code outer}, kept between {@link #SMALLEST} and {@link #LARGEST}. */
    public static RadialGeometry of(int outer) {
        return SIZES.computeIfAbsent(Math.clamp(outer, SMALLEST, LARGEST), RadialGeometry::new);
    }

    /** A point, in font pixels from the menu's centre unless said otherwise. */
    public record Point(int x, int y) {
    }

    /**
     * A tile, each part as rectangles of x, y, wide, tall: the dark edge and the inside, then what goes over the inside.
     * At rest that is the bevel, lit from above ({@code light}, {@code shade}, and {@code faint} on the right side); an
     * empty tile is {@code sunk} all round, and a chosen one has a {@code ring} inside its edge.
     */
    record Tile(int[] edge, int[] body, int[] light, int[] shade, int[] faint, int[] sunk, int[] ring) {
    }

    /** The hub: its dark seat, the face's edge and inside, the face's bevel, and the ring it shows under the mouse. */
    record Hub(int[] seat, int[] edge, int[] face, int[] light, int[] shade, int[] ring) {
    }

    /** Round the whole ring: dark, gold, dark. */
    record Rim(int[] dark, int[] gold) {
    }

    /** Half the height of the ring. */
    public int outer() {
        return outer;
    }

    /** The slot that lies in this direction from the centre. */
    public static int slotAt(double dx, double dy) {
        double across = Math.abs(dx) / STRETCH;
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

    /** Whether a point is inside the hub's face, {@code inset} font pixels in from its rim. */
    static boolean inHub(double dx, double dy, int inset) {
        return inOctagon(dx, dy, HUB_FACE - inset);
    }

    /** How far to each side of the middle the hub has room between these two heights. */
    static int hubHalfWidth(int top, int bottom, int inset) {
        int far = Math.max(Math.abs(top), Math.abs(bottom));
        int half = HUB_FACE - inset;
        if (far > half) return 0;
        return (int) (Math.min(half, half + corner(half) - far) * STRETCH);
    }

    /** Where a slot's words are centred: toward the wide end of its tile. */
    public Point centre(int slot) {
        double straight = outer * WORDS_AT;
        // A slanted side's middle lies this far along each axis: half of the half height and its corner together.
        double slant = (straight + corner(straight)) / 2.0D;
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
        return new Point((int) Math.round(x * STRETCH), (int) Math.round(y));
    }

    /** Half the width of the ring, without its rim. */
    public int halfWidth() {
        return (int) Math.ceil(outer * STRETCH);
    }

    /** Whether the font pixel at this column and row, counted from the centre, is part of the slot's tile. */
    boolean inTile(int slot, int column, int row) {
        double x = column + 0.5D;
        double y = row + 0.5D;
        return inOctagon(x, y, outer) && !inOctagon(x, y, INNER) && slotAt(x, y) == slot;
    }

    Tile tile(int slot) {
        if (tiles[slot] == null) tiles[slot] = cut(slot);
        return tiles[slot];
    }

    private Tile cut(int slot) {
        double[][] far = corners(outer);
        double[][] near = corners(INNER);
        int before = (slot + SLOTS - 1) % SLOTS;
        Side[] sides = sides(far[before], far[slot], near[slot], near[before]);
        Runs edge = new Runs();
        Runs body = new Runs();
        Runs light = new Runs();
        Runs shade = new Runs();
        Runs faint = new Runs();
        Runs sunk = new Runs();
        Runs ring = new Runs();
        for (int row = -outer; row < outer; row++) {
            for (int column = -halfWidth(); column < halfWidth(); column++) {
                if (!inTile(slot, column, row)) continue;
                Side side = nearest(sides, column + 0.5D, row + 0.5D);
                double in = -side.past(column + 0.5D, row + 0.5D);
                if (in < 1.0D) {
                    edge.add(column, row);
                    continue;
                }
                body.add(column, row);
                if (in < 2.0D) sunk.add(column, row);
                if (in >= 2.0D && in < 4.0D) ring.add(column, row);
                // Light falls from above, a little from the left.
                if (-(0.3D * side.nx() + 0.95D * side.ny()) > 0.05D) {
                    if (in < 2.0D) light.add(column, row);
                } else if (side.nx() > 0.9D) {
                    if (in < 2.0D) faint.add(column, row);
                } else if (in < 3.0D) {
                    shade.add(column, row);
                }
            }
        }
        return new Tile(edge.toArray(), body.toArray(), light.toArray(), shade.toArray(), faint.toArray(), sunk.toArray(),
                ring.toArray());
    }

    Rim rim() {
        if (rim != null) return rim;
        double[][] far = corners(outer);
        Side[] sides = sides(far);
        Runs dark = new Runs();
        Runs gold = new Runs();
        int tall = outer + RIM;
        int wide = halfWidth() + RIM;
        for (int row = -tall; row < tall; row++) {
            for (int column = -wide; column < wide; column++) {
                double x = column + 0.5D;
                double y = row + 0.5D;
                if (inOctagon(x, y, outer)) continue;
                double past = nearest(sides, x, y).past(x, y);
                if (past > RIM) continue;
                (past > 1.0D && past <= 2.0D ? gold : dark).add(column, row);
            }
        }
        rim = new Rim(dark.toArray(), gold.toArray());
        return rim;
    }

    static Hub hub() {
        if (hub != null) return hub;
        Side[] sides = sides(corners(HUB_FACE));
        Runs seat = new Runs();
        Runs edge = new Runs();
        Runs face = new Runs();
        Runs light = new Runs();
        Runs shade = new Runs();
        Runs ring = new Runs();
        int wide = (int) Math.ceil(HUB * STRETCH);
        for (int row = -HUB; row < HUB; row++) {
            for (int column = -wide; column < wide; column++) {
                double x = column + 0.5D;
                double y = row + 0.5D;
                if (!inOctagon(x, y, HUB)) continue;
                if (!inOctagon(x, y, HUB_FACE)) {
                    seat.add(column, row);
                    continue;
                }
                Side side = nearest(sides, x, y);
                double in = -side.past(x, y);
                if (in < 1.0D) {
                    edge.add(column, row);
                    continue;
                }
                face.add(column, row);
                if (in < 2.0D) (side.nx() < -0.05D || side.ny() < -0.99D ? light : shade).add(column, row);
                else if (in < 3.0D) ring.add(column, row);
            }
        }
        hub = new Hub(seat.toArray(), edge.toArray(), face.toArray(), light.toArray(), shade.toArray(), ring.toArray());
        return hub;
    }

    /** One straight side of a shape: a point on it and the direction that leaves the shape. */
    private record Side(double x, double y, double nx, double ny) {
        /** How far past this side a point lies; negative inside. */
        double past(double px, double py) {
            return (px - x) * nx + (py - y) * ny;
        }
    }

    /** The octagon's corners clockwise, the first one the right end of the top side. */
    private static double[][] corners(int half) {
        double wide = half * STRETCH;
        double turn = corner(half);
        double along = turn * STRETCH;
        return new double[][] {{along, -half}, {wide, -turn}, {wide, turn}, {along, half}, {-along, half}, {-wide, turn},
            {-wide, -turn}, {-along, -half}};
    }

    /** The sides of a shape whose corners are given clockwise. */
    private static Side[] sides(double[]... corners) {
        Side[] sides = new Side[corners.length];
        for (int i = 0; i < corners.length; i++) {
            double[] from = corners[i];
            double[] to = corners[(i + 1) % corners.length];
            double long_ = Math.hypot(to[0] - from[0], to[1] - from[1]);
            sides[i] = new Side(from[0], from[1], (to[1] - from[1]) / long_, (from[0] - to[0]) / long_);
        }
        return sides;
    }

    /** The side a point inside the shape is closest to. */
    private static Side nearest(Side[] sides, double x, double y) {
        Side nearest = sides[0];
        for (Side side : sides) {
            if (side.past(x, y) > nearest.past(x, y)) nearest = side;
        }
        return nearest;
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
            for (int column = -halfWidth(); column < halfWidth(); column++) {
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

    private static int corner(double half) {
        return (int) Math.round(half * CUT_ACROSS / CUT_ALONG);
    }

    private static boolean inOctagon(double x, double y, int half) {
        double across = Math.abs(x) / STRETCH;
        double down = Math.abs(y);
        return across <= half && down <= half && across + down <= half + corner(half);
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
