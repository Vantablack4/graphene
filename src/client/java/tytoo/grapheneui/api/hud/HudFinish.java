package tytoo.grapheneui.api.hud;

import tytoo.grapheneui.api.theme.VantablackTheme;

/** The finishes of {@code theme/vantablack.css} for what the game draws itself: flat bands on whole font pixels. */
public final class HudFinish {
    private static final int BANDS = 4;
    private static final double[] ENDS = {0.25D, 0.55D, 0.8D, 1.0D};
    private static final int[] BRUSHED = bands("brushed-");
    private static final int[] BRUSHED_OVER = bands("brushed-over-");
    private static final int TOP = VantablackTheme.color("brushed-top");
    private static final int BOTTOM = VantablackTheme.color("brushed-bottom");

    private HudFinish() {
    }

    /**
     * Brushed gold, for the face of a screen's main gold button.
     *
     * @param lit how far the pointer has lit it, from 0 to 1
     */
    public static void brushedGold(HudCanvas canvas, double x, double y, double wide, double tall, double lit) {
        double from = 0;
        for (int band = 0; band < BANDS; band++) {
            double to = band == BANDS - 1 ? tall : end(tall, band);
            canvas.fill(x, y + from, wide, to - from, mix(BRUSHED[band], BRUSHED_OVER[band], lit));
            from = to;
        }
        canvas.fill(x, y, wide, HudCanvas.UNIT, TOP);
        canvas.fill(x, y + tall - HudCanvas.UNIT, wide, HudCanvas.UNIT, BOTTOM);
    }

    /** Where a band ends, on a whole font pixel. */
    static double end(double tall, int band) {
        return Math.round(tall * ENDS[band] / HudCanvas.UNIT) * HudCanvas.UNIT;
    }

    static int mix(int from, int to, double part) {
        double share = Math.clamp(part, 0.0D, 1.0D);
        int mixed = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = from >>> shift & 0xFF;
            int b = to >>> shift & 0xFF;
            mixed |= (int) Math.round(a + (b - a) * share) << shift;
        }
        return mixed;
    }

    private static int[] bands(String role) {
        int[] colors = new int[BANDS];
        for (int band = 0; band < BANDS; band++) colors[band] = VantablackTheme.color(role + (band + 1));
        return colors;
    }
}
