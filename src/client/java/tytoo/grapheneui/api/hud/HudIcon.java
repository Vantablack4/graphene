package tytoo.grapheneui.api.hud;

import java.util.ArrayList;
import java.util.List;

/**
 * A picture made of squares, as the design's SVG paths have it: every layer is a path of rectangles
 * ({@code M4 0h3v1H4z}) on a small grid, and one cell of the grid is {@code cell} design pixels. A layer without its
 * own colour takes the one it is drawn in.
 */
public final class HudIcon {
    /** A layer drawn in the colour the icon is drawn in. */
    public static final int CURRENT = 0;

    private static final String ALERT_PATH = "M3 0h5v1H3zM3 1h5v1H3zM3 2h5v1H3zM3 3h5v1H3zM3 4h5v1H3zM3 5h5v1H3zM3 6h5v1H3zM3 7h5v1H3zM3 8h5v1H3zM3 9h5v1H3zM3 10h5v1H3z";

    /** A small tick, 14 px, beside good news. */
    public static final HudIcon TICK = of(2, 7, 7,
            layer("M6 1h1v1H6zM5 2h1v1H5zM4 3h1v1H4zM3 4h1v1H3zM2 5h1v1H2zM1 4h1v1H1zM0 3h1v1H0z"));
    /** A small exclamation mark, 14 px, beside bad news. */
    public static final HudIcon WARNING = of(2, 7, 7, layer("M3 1h1v3H3zM3 5h1v1H3z"));
    /** A tick with an outline, 22 px. */
    public static final HudIcon DONE = of(2, 11, 11,
            layer("M8 1h3v1H8zM7 2h4v1H7zM0 3h3v1H0zM6 3h5v1H6zM0 4h4v1H0zM5 4h6v1H5zM0 5h10v1H0zM0 6h9v1H0zM1 7h7v1H1zM2 8h5v1H2zM3 9h3v1H3z", HudColors.OUTLINE),
            layer("M9 2h1v1H9zM8 3h2v1H8zM1 4h1v1H1zM7 4h2v1H7zM1 5h2v1H1zM6 5h2v1H6zM2 6h2v1H2zM5 6h2v1H5zM3 7h3v1H3zM4 8h1v1H4z"));
    /** An exclamation mark with an outline, 22 px. */
    public static final HudIcon ALERT = of(2, 11, 11, layer(ALERT_PATH, HudColors.OUTLINE),
            layer("M4 1h3v1H4zM4 2h3v1H4zM4 3h3v1H4zM4 4h3v1H4zM4 5h3v1H4zM5 6h1v1H5zM4 8h3v1H4zM4 9h3v1H4z"));
    /** An arrow up with an outline, 22 px: where the wind blows. Turn it with {@link #turned}. */
    public static final HudIcon ARROW = of(2, 11, 11,
            layer("M4 0h3v1H4zM3 1h5v1H3zM2 2h7v1H2zM1 3h9v1H1zM1 4h9v1H1zM1 5h9v1H1zM4 6h3v1H4zM4 7h3v1H4zM4 8h3v1H4zM4 9h3v1H4zM4 10h3v1H4z", HudColors.OUTLINE),
            layer("M5 1h1v1H5zM4 2h3v1H4zM3 3h5v1H3zM2 4h7v1H2zM5 5h1v1H5zM5 6h1v1H5zM5 7h1v1H5zM5 8h1v1H5zM5 9h1v1H5z"));
    /** An arrow into a tray, 22 px: something downloads. */
    public static final HudIcon DOWNLOAD = of(2, 11, 11,
            layer("M4 0h3v1H4zM4 1h3v1H4zM4 2h3v1H4zM1 3h9v1H1zM1 4h9v1H1zM1 5h9v1H1zM2 6h7v1H2zM0 7h11v1H0zM0 8h11v1H0zM0 9h11v1H0zM0 10h11v1H0z", HudColors.OUTLINE),
            layer("M5 1h1v1H5zM5 2h1v1H5zM5 3h1v1H5zM2 4h1v1H2zM5 4h1v1H5zM8 4h1v1H8zM3 5h1v1H3zM5 5h1v1H5zM7 5h1v1H7zM4 6h3v1H4zM5 7h1v1H5zM1 8h1v1H1zM9 8h1v1H9zM1 9h9v1H1z"));
    /** A four-pointed star with an outline, 22 px: the agent. */
    public static final HudIcon STAR = of(2, 11, 11,
            layer("M4 0h3v1H4zM4 1h3v1H4zM3 2h5v1H3zM1 3h9v1H1zM0 4h11v1H0zM0 5h11v1H0zM0 6h11v1H0zM1 7h9v1H1zM3 8h5v1H3zM4 9h3v1H4zM4 10h3v1H4z", HudColors.OUTLINE),
            layer("M5 1h1v1H5zM5 2h1v1H5zM4 3h3v1H4zM2 4h7v1H2zM1 5h9v1H1zM2 6h7v1H2zM4 7h3v1H4zM5 8h1v1H5zM5 9h1v1H5z"));
    /** The road editor's tools, 36 px. */
    public static final HudIcon TOOL_SELECT = of(3, 12, 12,
            layer("M1 0h1v1H1zM1 1h2v1H1zM1 2h3v1H1zM1 3h4v1H1zM1 4h5v1H1zM1 5h6v1H1zM1 6h7v1H1zM1 7h4v1H1zM1 8h1v1H1zM4 8h2v1H4zM5 9h2v1H5zM5 10h2v1H5z"));
    public static final HudIcon TOOL_ROAD = of(3, 12, 12,
            layer("M2 0h1v12H2zM9 0h1v12H9zM5 1h2v2H5zM5 4h2v2H5zM5 7h2v2H5zM5 10h2v2H5z"));
    public static final HudIcon TOOL_PATH = of(3, 12, 12, layer("M9 1h2v2H9zM6 4h2v2H6zM3 7h2v2H3zM0 10h2v2H0z"));
    public static final HudIcon TOOL_AREA = of(3, 12, 12,
            layer("M2 1h8v1H2zM1 2h1v7H1zM10 2h1v3H10zM9 5h1v1H9zM8 6h1v1H8zM7 7h1v1H7zM6 8h1v1H6zM1 9h5v1H1z"));
    public static final HudIcon TOOL_ERASE = of(3, 12, 12,
            layer("M6 1h4v1H6zM5 2h6v1H5zM4 3h6v1H4zM3 4h6v1H3zM2 5h1v1H2zM4 5h4v1H4zM1 6h1v1H1zM5 6h2v1H5zM1 7h1v1H1zM6 7h1v1H6zM2 8h1v1H2zM5 8h1v1H5zM3 9h2v1H3zM1 10h10v1H1z"));
    /** The arrow at a panel's left edge. */
    static final HudIcon PANEL_ARROW = of(2, 4, 8,
            layer("M3 0h1v1H3zM2 1h1v1H2zM1 2h1v1H1zM0 3h1v2H0zM1 5h1v1H1zM2 6h1v1H2zM3 7h1v1H3z", HudColors.OUTLINE),
            layer("M3 1h1v6H3zM2 2h1v4H2zM1 3h1v2H1z", HudColors.PANEL));
    private static final String MOUSE_BODY = "M2 1h7v1H2zM1 2h1v10H1zM9 2h1v10H9zM2 12h7v1H2zM2 6h7v1H2zM5 2h1v4H5z";
    private static final String MOUSE_LEFT_BUTTON = "M2 2h3v4H2z";
    private static final String MOUSE_RIGHT_BUTTON = "M6 2h3v4H6z";
    private static final String MOUSE_WHEEL = "M5 2h1v4H5z";
    private static final String MOUSE_PALM = "M2 7h7v5H2z";
    static final HudIcon MOUSE_LEFT = mouse(MOUSE_LEFT_BUTTON, MOUSE_RIGHT_BUTTON);
    static final HudIcon MOUSE_RIGHT = mouse(MOUSE_RIGHT_BUTTON, MOUSE_LEFT_BUTTON);
    static final HudIcon MOUSE_MIDDLE = of(2, 11, 14, layer("M1 0h9v1H1zM0 1h11v12H0zM1 13h9v1H1z", HudColors.OUTLINE),
            layer(MOUSE_BODY, HudColors.CAP), layer(MOUSE_LEFT_BUTTON, HudColors.PANEL),
            layer(MOUSE_RIGHT_BUTTON, HudColors.PANEL), layer(MOUSE_WHEEL, HudColors.GOLD), layer(MOUSE_PALM, HudColors.PANEL));

    private final int cell;
    private final int columns;
    private final int rows;
    private final int[] colors;
    private final int[][][] rectangles;

    /** One colour of an icon. */
    public record Layer(String path, int color) {
    }

    private HudIcon(int cell, int columns, int rows, int[] colors, int[][][] rectangles) {
        this.cell = cell;
        this.columns = columns;
        this.rows = rows;
        this.colors = colors;
        this.rectangles = rectangles;
    }

    /** A layer in the colour the icon is drawn in. */
    public static Layer layer(String path) {
        return new Layer(path, CURRENT);
    }

    public static Layer layer(String path, int argb) {
        return new Layer(path, argb);
    }

    /** The layers from back to front. */
    public static HudIcon of(int cell, int columns, int rows, Layer... layers) {
        int[] colors = new int[layers.length];
        int[][][] rectangles = new int[layers.length][][];
        for (int i = 0; i < layers.length; i++) {
            colors[i] = layers[i].color();
            rectangles[i] = rectangles(layers[i].path());
        }
        return new HudIcon(cell, columns, rows, colors, rectangles);
    }

    private static HudIcon mouse(String lit, String other) {
        return of(2, 11, 14, layer("M1 0h9v1H1zM0 1h11v12H0zM1 13h9v1H1z", HudColors.OUTLINE),
                layer(MOUSE_BODY, HudColors.CAP), layer(lit, HudColors.GOLD), layer(other, HudColors.PANEL),
                layer(MOUSE_PALM, HudColors.PANEL));
    }

    public int width() {
        return columns * cell;
    }

    public int height() {
        return rows * cell;
    }

    /** The icon turned clockwise by so many quarters. Only a square icon keeps its size. */
    public HudIcon turned(int quarters) {
        HudIcon icon = this;
        for (int i = Math.floorMod(quarters, 4); i > 0; i--) icon = icon.turnedOnce();
        return icon;
    }

    private HudIcon turnedOnce() {
        int[][][] turned = new int[rectangles.length][][];
        for (int layer = 0; layer < rectangles.length; layer++) {
            turned[layer] = new int[rectangles[layer].length][];
            for (int i = 0; i < turned[layer].length; i++) {
                int[] rect = rectangles[layer][i];
                turned[layer][i] = new int[] {rows - rect[1] - rect[3], rect[0], rect[3], rect[2]};
            }
        }
        return new HudIcon(cell, rows, columns, colors, turned);
    }

    void draw(HudCanvas canvas, double x, double y, int color) {
        for (int layer = 0; layer < rectangles.length; layer++) {
            int argb = colors[layer] == CURRENT ? color : colors[layer];
            for (int[] rect : rectangles[layer]) {
                canvas.fill(x + rect[0] * cell, y + rect[1] * cell, rect[2] * cell, rect[3] * cell, argb);
            }
        }
    }

    /** Reads {@code M<x> <y>h<width>v<height>H<x>z} pieces. */
    static int[][] rectangles(String path) {
        List<int[]> read = new ArrayList<>();
        for (String piece : path.split("z")) {
            if (piece.isBlank()) continue;
            int h = piece.indexOf('h');
            int v = piece.indexOf('v');
            int back = piece.indexOf('H');
            if (!piece.startsWith("M") || h < 0 || v < h || back < v) throw new IllegalArgumentException("Not a rectangle: " + piece);
            String[] corner = piece.substring(1, h).trim().split(" ");
            int x = Integer.parseInt(corner[0]);
            if (Integer.parseInt(piece.substring(back + 1)) != x) throw new IllegalArgumentException("Not a rectangle: " + piece);
            read.add(new int[] {x, Integer.parseInt(corner[1]), Integer.parseInt(piece.substring(h + 1, v)),
                Integer.parseInt(piece.substring(v + 1, back))});
        }
        return read.toArray(int[][]::new);
    }
}
