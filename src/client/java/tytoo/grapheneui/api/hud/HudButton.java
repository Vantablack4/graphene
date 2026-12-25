package tytoo.grapheneui.api.hud;

import tytoo.grapheneui.api.theme.VantablackTheme;

/**
 * The button of the Vantablack library in the HUD's pixels: a dark outline, a lit and a shaded side, and a ledge the face
 * sinks onto while pressed.
 */
public final class HudButton {
    private static final int LINE = HudCanvas.UNIT;
    /** The ledge under the face, which a press takes up. */
    private static final int LEDGE = 4;
    private static final int LEDGE_COLOR = VantablackTheme.LEDGE;
    private static final int FACE = VantablackTheme.STRIP;
    private static final int FACE_OVER = VantablackTheme.BEVEL;
    private static final int FACE_DOWN = VantablackTheme.WINDOW;
    private static final int SIDE = VantablackTheme.SIDE;
    private static final int SIDE_OVER = VantablackTheme.THUMB;
    private static final int SHINE = 0x33FFFFFF;
    private static final int SHINE_OVER = 0x4DFFFFFF;

    private HudButton() {
    }

    /**
     * Draws a button filling {@code area}, and says how far down its face sits: 0, or the design pixels a press sinks it.
     * What stands on it goes that much lower too.
     */
    public static int draw(HudCanvas canvas, HudArea area, boolean over, boolean down) {
        int sunk = down ? LEDGE : 0;
        int ledge = LEDGE - sunk;
        double x = area.x();
        double y = area.y() + sunk;
        double wide = area.width();
        double bottom = area.bottom();
        double tall = bottom - y;
        canvas.fill(x, y, wide, LINE, HudColors.OUTLINE);
        canvas.fill(x, bottom - LINE, wide, LINE, HudColors.OUTLINE);
        canvas.fill(x, y + LINE, LINE, tall - 2 * LINE, HudColors.OUTLINE);
        canvas.fill(x + wide - LINE, y + LINE, LINE, tall - 2 * LINE, HudColors.OUTLINE);
        double inside = x + LINE;
        double across = wide - 2 * LINE;
        double face = tall - 2 * LINE - ledge;
        canvas.fill(inside, y + LINE, across, face, down ? FACE_DOWN : over ? FACE_OVER : FACE);
        canvas.fill(inside, y + LINE, across - LINE, LINE, over || down ? SHINE_OVER : SHINE);
        canvas.fill(inside, y + 2 * LINE, LINE, face - 2 * LINE, over || down ? SHINE_OVER : SHINE);
        canvas.fill(x + wide - 2 * LINE, y + LINE, LINE, face, over || down ? SIDE_OVER : SIDE);
        canvas.fill(inside, y + face, across, LINE, over || down ? SIDE_OVER : SIDE);
        canvas.fill(inside, bottom - LINE - ledge, across, ledge, LEDGE_COLOR);
        return sunk;
    }
}
