package tytoo.grapheneui.api.hud;

import tytoo.grapheneui.api.theme.VantablackTheme;

/** The colours of the HUD set, as ARGB, taken from {@link VantablackTheme}. */
public final class HudColors {
    /** Titles, values and the text of prompts. */
    public static final int TEXT = VantablackTheme.TEXT;
    /** A calm state. */
    public static final int STATUS = VantablackTheme.TEXT_2;
    /** Names, notes and the square of a calm state. */
    public static final int LABEL = VantablackTheme.TEXT_MUTED;
    /** Headings in the heading font. */
    public static final int HEADING = VantablackTheme.LABEL;
    public static final int GOLD = VantablackTheme.GOLD;
    public static final int GREEN = 0xFF9DDF77;
    public static final int RED = VantablackTheme.DANGER_TEXT;
    /** Every outer edge and the outline of text that stands on the game. */
    public static final int OUTLINE = VantablackTheme.OUTLINE;
    public static final int PANEL = VantablackTheme.STRIP;
    /** The inside of a panel's top and left edges. */
    public static final int PANEL_LIGHT = 0x14FFFFFF;
    /** The inside of a panel's bottom and right edges. */
    public static final int PANEL_DARK = VantablackTheme.alpha(VantablackTheme.SHADE, 0x38);
    public static final int DIVIDER = VantablackTheme.alpha(VantablackTheme.SHADE, 0x73);
    /** The inside of bars, boxes and seats. */
    public static final int TRACK = VantablackTheme.WELL;
    public static final int TRACK_EDGE = VantablackTheme.THUMB;
    /** The upper two pixels of a bar's fill. */
    public static final int SHINE = 0x59FFFFFF;
    /** The shade inside the top and left edges of boxes and seats. */
    public static final int INSET = VantablackTheme.alpha(VantablackTheme.SHADE, 0x99);
    /** The inside of a hold bar, and of a tool slot. */
    public static final int HOLLOW = VantablackTheme.WINDOW;
    public static final int SLOT_LIGHT = VantablackTheme.BEVEL;
    public static final int CAP = VantablackTheme.TEXT;
    public static final int CAP_SHINE = 0x99FFFFFF;
    public static final int CAP_TEXT = VantablackTheme.ON_GOLD;
    /** The part of a hold bar in which to let go. */
    public static final int ZONE_GOOD = 0xFF2F5A2A;
    /** The part of a hold bar that is too far. */
    public static final int ZONE_BAD = VantablackTheme.color("danger-far");

    private HudColors() {
    }

    /** The same colour with its opacity multiplied by {@code alpha}, from 0 to 1. */
    public static int faded(int argb, double alpha) {
        return (int) Math.round((argb >>> 24) * Math.clamp(alpha, 0.0D, 1.0D)) << 24 | argb & 0xFFFFFF;
    }
}
