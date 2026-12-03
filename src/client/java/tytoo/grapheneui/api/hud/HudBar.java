package tytoo.grapheneui.api.hud;

import java.util.List;

/**
 * A bar: smooth or counted in steps, sometimes with a mark to reach or with zones behind the fill. Sizes are of the
 * inside; the edge adds 2 px on every side. Immutable; every method returns a changed copy.
 *
 * <pre>{@code
 * HudBar.smooth(0.44F).marked(0.8F)
 * HudBar.steps(2, 6).marked(4)
 * HudBar.smooth(0.4F).size(160, 8).edge(HudColors.OUTLINE).fill(HudColors.TEXT)
 *     .zones(new HudBar.Zone(0.7F, 0.8625F, HudColors.ZONE_GOOD), new HudBar.Zone(0.8625F, 1, HudColors.ZONE_BAD))
 * }</pre>
 */
public final class HudBar {
    /** The inside of a bar in a panel's line. */
    public static final int WIDTH = 118;
    public static final int HEIGHT = 8;
    public static final int EDGE = 2;
    /** More steps than this are too thin to count, so they fill as one bar. */
    public static final int MAX_STEPS = 24;
    private static final int STEP_GAP = 2;
    private static final int SHINE = 2;

    /** A part of the track in its own colour, from 0 to 1. */
    public record Zone(float from, float to, int color) {
    }

    private final float fraction;
    private final int done;
    private final int total;
    private final float mark;
    private final int width;
    private final int height;
    private final int edge;
    private final int fill;
    private final boolean shine;
    private final List<Zone> zones;

    private HudBar(float fraction, int done, int total, float mark, int width, int height, int edge, int fill,
            boolean shine, List<Zone> zones) {
        this.fraction = fraction;
        this.done = done;
        this.total = total;
        this.mark = mark;
        this.width = width;
        this.height = height;
        this.edge = edge;
        this.fill = fill;
        this.shine = shine;
        this.zones = zones;
    }

    /** A bar filled from 0 to 1. */
    public static HudBar smooth(float fraction) {
        float full = Float.isFinite(fraction) ? Math.clamp(fraction, 0.0F, 1.0F) : 0.0F;
        return new HudBar(full, 0, 0, -1.0F, WIDTH, HEIGHT, HudColors.TRACK_EDGE, HudColors.GREEN, true, List.of());
    }

    /** A bar counted in steps; steps too many to tell apart fill as one smooth bar. */
    public static HudBar steps(int done, int total) {
        if (total <= 0) return smooth(0.0F);
        int counted = Math.clamp(done, 0, total);
        HudBar bar = smooth(counted / (float) total);
        return total > MAX_STEPS ? bar : new HudBar(bar.fraction, counted, total, -1.0F, bar.width, bar.height, bar.edge,
                bar.fill, true, List.of());
    }

    /** The mark to reach: 0 to 1 on a smooth bar, a number of steps on a counted one, negative for none. */
    public HudBar marked(float value) {
        return new HudBar(fraction, done, total, value, width, height, edge, fill, shine, zones);
    }

    /** The size of the inside. */
    public HudBar size(int wide, int tall) {
        return new HudBar(fraction, done, total, mark, wide, tall, edge, fill, shine, zones);
    }

    public HudBar fill(int argb) {
        return new HudBar(fraction, done, total, mark, width, height, edge, argb, shine, zones);
    }

    public HudBar edge(int argb) {
        return new HudBar(fraction, done, total, mark, width, height, argb, fill, shine, zones);
    }

    /** Without the lighter line along the top of the fill. */
    public HudBar flat() {
        return new HudBar(fraction, done, total, mark, width, height, edge, fill, false, zones);
    }

    public HudBar zones(Zone... values) {
        return new HudBar(fraction, done, total, mark, width, height, edge, fill, shine, List.of(values));
    }

    public boolean counted() {
        return total > 0;
    }

    public boolean isMarked() {
        return mark >= 0;
    }

    public float fraction() {
        return fraction;
    }

    /** With its edge. */
    public int outerWidth() {
        return width + 2 * EDGE;
    }

    /** With its edge. */
    public int outerHeight() {
        return height + 2 * EDGE;
    }

    /** Draws the bar with the top left corner of its edge at (x, y). A mark stands out above and below it. */
    public void draw(HudCanvas canvas, double x, double y) {
        canvas.frame(x, y, outerWidth(), outerHeight(), EDGE, edge);
        double left = x + EDGE;
        double top = y + EDGE;
        if (counted()) {
            canvas.fill(left, top, width, height, edge);
            for (int step = 0; step < total; step++) {
                double from = step(step, total, width);
                fillPart(canvas, left + from, top, step(step + 1, total, width) - STEP_GAP - from,
                        step < done ? fill : HudColors.TRACK, shine && step < done);
            }
        } else {
            canvas.fill(left, top, width, height, HudColors.TRACK);
            for (Zone zone : zones) {
                int from = even(zone.from() * width);
                canvas.fill(left + from, top, even(zone.to() * width) - from, height, zone.color());
            }
            fillPart(canvas, left, top, filled(fraction, width), fill, shine);
        }
        if (!isMarked()) return;
        double at = left + (counted() ? stepMark(mark, total, width) : mark(mark, width));
        canvas.outlinedFill(at, top - 6, 2, height + 12, HudColors.TEXT);
    }

    private void fillPart(HudCanvas canvas, double x, double y, double wide, int color, boolean shiny) {
        canvas.fill(x, y, wide, height, color);
        if (shiny) canvas.fill(x, y, wide, SHINE, HudColors.SHINE);
    }

    /** The smooth fill's width in a bar this wide inside. */
    static int filled(float fraction, int barWidth) {
        return even(fraction * barWidth);
    }

    /** The mark's left edge inside a smooth bar. */
    static int mark(float mark, int barWidth) {
        return Math.max(0, even(Math.clamp(mark, 0.0F, 1.0F) * barWidth) - 2);
    }

    /** The mark's left edge inside a counted bar: the gap after {@code mark} steps. */
    static int stepMark(float mark, int total, int barWidth) {
        return (int) Math.round(Math.min(mark, total) * (barWidth + (double) STEP_GAP) / total) - STEP_GAP;
    }

    /** The left edge of a step; its right edge is the next one's left less the 2 px gap. */
    static double step(int index, int total, int barWidth) {
        return index * (barWidth + (double) STEP_GAP) / total;
    }

    private static int even(double value) {
        return (int) Math.round(value / 2) * 2;
    }

    /** The bar in words, for tools. */
    String describe() {
        return counted() ? done + "/" + total : "%" + Math.round(fraction * 100);
    }
}
