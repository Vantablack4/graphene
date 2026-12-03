package tytoo.grapheneui.api.hud;

import java.util.ArrayList;
import java.util.List;

/**
 * A panel: a frame with rows in it. Build one each frame, give it a place and draw it.
 *
 * <pre>{@code
 * HudPanel panel = HudPanel.look()
 *     .row(HudRows.title(name))
 *     .row(HudRows.state(text, HudColors.STATUS, HudColors.LABEL, false, HudBar.smooth(0.4F)))
 *     .row(HudRows.group(2, HudRows.bad(heat, cooling), HudRows.fact(side, front, HudColors.TEXT)))
 *     .build();
 * HudFrame.of(gui).panel("mod_x:machine", HudSpot.LOOK, panel);
 * }</pre>
 */
public final class HudPanel {
    /** The width of the panel beside the crosshair. */
    public static final int LOOK_WIDTH = 334;
    /** Between the rows of the panel beside the crosshair. */
    public static final int GAP = 6;
    public static final int BORDER = 2;
    public static final int PAD_X = 14;
    public static final int PAD_TOP = 10;
    public static final int PAD_BOTTOM = 12;
    public static final int ARROW_HEIGHT = 16;
    /** From the panel's top to its arrow's, and the arrow's least distance from both ends. */
    public static final int ARROW_INSET = 14;

    private final List<HudRow> rows;
    private final int gap;
    private final int fixedWidth;
    private final int leastWidth;
    private final int ring;
    private final boolean arrow;

    private HudPanel(Builder builder) {
        rows = List.copyOf(builder.rows);
        gap = builder.gap;
        fixedWidth = builder.width;
        leastWidth = builder.leastWidth;
        ring = builder.ring;
        arrow = builder.arrow;
    }

    /** The panel beside the crosshair: 334 px, with the arrow. */
    public static Builder look() {
        return new Builder().width(LOOK_WIDTH).gap(GAP).arrow(true);
    }

    /** A panel in a corner: no arrow. */
    public static Builder corner(int width, int gap) {
        return new Builder().width(width).gap(gap);
    }

    public static final class Builder {
        private final List<HudRow> rows = new ArrayList<>();
        private int gap = GAP;
        private int width;
        private int leastWidth;
        private int ring;
        private boolean arrow;

        /** Adds a row; null adds nothing. */
        public Builder row(HudRow row) {
            if (row != null) rows.add(row);
            return this;
        }

        /** The outer width. */
        public Builder width(int value) {
            width = value;
            return this;
        }

        /** As wide as its widest row. */
        public Builder hug() {
            return hug(0);
        }

        /** As wide as its widest row, but at least so wide. */
        public Builder hug(int least) {
            width = 0;
            leastWidth = least;
            return this;
        }

        public Builder gap(int value) {
            gap = value;
            return this;
        }

        /** A second edge round the panel, such as {@link HudColors#GOLD} or {@link HudColors#RED}; 0 for none. */
        public Builder ring(int argb) {
            ring = argb;
            return this;
        }

        public Builder arrow(boolean value) {
            arrow = value;
            return this;
        }

        public HudPanel build() {
            return new HudPanel(this);
        }
    }

    public boolean hasArrow() {
        return arrow;
    }

    /** The outer width, at most {@code widest}. */
    public int width(HudCanvas canvas, int widest) {
        int wide = fixedWidth;
        if (wide == 0) {
            for (HudRow row : rows) wide = Math.max(wide, row.width(canvas));
            wide = Math.max(leastWidth, wide + 2 * (PAD_X + BORDER));
        }
        return Math.min(wide, widest);
    }

    /** The outer height at this outer width. */
    public int height(HudCanvas canvas, int width) {
        int inner = width - 2 * (PAD_X + BORDER);
        int tall = 2 * BORDER + PAD_TOP + PAD_BOTTOM - gap;
        for (HudRow row : rows) tall += gap + row.height(canvas, inner);
        return tall;
    }

    /** Draws it with its outer corner at (x, y), its arrow level with the crosshair. */
    public void draw(HudCanvas canvas, HudArea area) {
        int x = area.x();
        int y = area.y();
        if (ring != 0) canvas.ring(x, y, area.width(), area.height(), 0, 2, ring);
        frame(canvas, x, y, area.width(), area.height());
        if (arrow) canvas.icon(HudIcon.PANEL_ARROW, x + BORDER - 8, y + arrowTop(canvas.height(), y, area.height()), HudColors.PANEL);
        int left = x + BORDER + PAD_X;
        int inner = area.width() - 2 * (PAD_X + BORDER);
        int at = y + BORDER + PAD_TOP;
        for (HudRow row : rows) {
            row.draw(canvas, left, at, inner);
            at += row.height(canvas, inner) + gap;
        }
    }

    /** The arrow's top inside the panel. */
    static int arrowTop(int windowHeight, int panelTop, int panelHeight) {
        int lowest = Math.max(ARROW_INSET, panelHeight - ARROW_HEIGHT - ARROW_INSET);
        return Math.clamp(windowHeight / 2 - ARROW_HEIGHT / 2 - panelTop, ARROW_INSET, lowest);
    }

    /** An empty panel: its edge, its ground and the light and dark lines inside it. */
    public static void frame(HudCanvas canvas, int x, int y, int width, int height) {
        canvas.frame(x, y, width, height, BORDER, HudColors.OUTLINE);
        int left = x + BORDER;
        int top = y + BORDER;
        int innerWidth = width - 2 * BORDER;
        int innerHeight = height - 2 * BORDER;
        canvas.fill(left, top, innerWidth, innerHeight, HudColors.PANEL);
        canvas.fill(left, top + innerHeight - 2, innerWidth, 2, HudColors.PANEL_DARK);
        canvas.fill(left + innerWidth - 2, top, 2, innerHeight - 2, HudColors.PANEL_DARK);
        canvas.fill(left, top, innerWidth, 2, HudColors.PANEL_LIGHT);
        canvas.fill(left, top + 2, 2, innerHeight - 2, HudColors.PANEL_LIGHT);
    }

    /** What it says, line by line. */
    public List<String> describe() {
        List<String> lines = new ArrayList<>();
        for (HudRow row : rows) row.describe(lines::add);
        return lines;
    }
}
