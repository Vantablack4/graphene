package tytoo.grapheneui.api.hud;

/** The colours of the HUD set, as ARGB. */
public final class HudColors {
    /** Titles, values and the text of prompts. */
    public static final int TEXT = 0xFFFBF9DE;
    /** A calm state. */
    public static final int STATUS = 0xFFDCD1BC;
    /** Names, notes and the square of a calm state. */
    public static final int LABEL = 0xFFABA092;
    /** Headings in the heading font. */
    public static final int HEADING = 0xFFBE9A6E;
    public static final int GOLD = 0xFFE1BE7B;
    public static final int GREEN = 0xFF9DDF77;
    public static final int RED = 0xFFFF8A8A;
    /** Every outer edge and the outline of text that stands on the game. */
    public static final int OUTLINE = 0xFF120C10;
    public static final int PANEL = 0xFF392A32;
    /** The inside of a panel's top and left edges. */
    public static final int PANEL_LIGHT = 0x14FFFFFF;
    /** The inside of a panel's bottom and right edges. */
    public static final int PANEL_DARK = 0x380A0709;
    public static final int DIVIDER = 0x730A0709;
    /** The inside of bars, boxes and seats. */
    public static final int TRACK = 0xFF1A1216;
    public static final int TRACK_EDGE = 0xFF6E5C66;
    /** The upper two pixels of a bar's fill. */
    public static final int SHINE = 0x59FFFFFF;
    /** The shade inside the top and left edges of boxes and seats. */
    public static final int INSET = 0x990A0709;
    /** The inside of a hold bar, and of a tool slot. */
    public static final int HOLLOW = 0xFF2A1D24;
    public static final int SLOT_LIGHT = 0xFF45343D;
    public static final int CAP = 0xFFF3EED5;
    public static final int CAP_SHINE = 0x99FFFFFF;
    public static final int CAP_TEXT = 0xFF1E1418;
    /** The part of a hold bar in which to let go. */
    public static final int ZONE_GOOD = 0xFF2F5A2A;
    /** The part of a hold bar that is too far. */
    public static final int ZONE_BAD = 0xFF5A2630;

    private HudColors() {
    }

    /** The same colour with its opacity multiplied by {@code alpha}, from 0 to 1. */
    public static int faded(int argb, double alpha) {
        return (int) Math.round((argb >>> 24) * Math.clamp(alpha, 0.0D, 1.0D)) << 24 | argb & 0xFFFFFF;
    }
}
