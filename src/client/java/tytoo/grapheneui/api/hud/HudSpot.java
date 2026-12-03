package tytoo.grapheneui.api.hud;

/** Where a HUD of the set stands. */
public enum HudSpot {
    /** Right of the crosshair, its first line level with it. One HUD at a time. */
    LOOK(true),
    /** In the top left corner; a second one stands clear of the first. */
    TOP_LEFT(false),
    /** At the top, centred; beside what stands in the top left corner where both do not fit. */
    BESIDE_TOP_LEFT(false),
    /** In the top right corner. */
    TOP_RIGHT(false),
    /** In the bottom left corner. */
    BOTTOM_LEFT(false),
    /** Above the hotbar, or in its place when a mod has taken it away. One HUD at a time. */
    BOTTOM_CENTRE(true),
    /** The keys in the bottom right corner. */
    PROMPTS(false);

    private final boolean single;

    HudSpot(boolean single) {
        this.single = single;
    }

    /** Whether only one HUD may stand here in a frame. */
    public boolean single() {
        return single;
    }

    /** The place the design has for something this large, before anything stands in its way. */
    HudArea wish(int windowWidth, int windowHeight, int width, int height) {
        int right = windowWidth - HudFrame.EDGE - width;
        int low = windowHeight - HudFrame.EDGE - height;
        return switch (this) {
            case LOOK -> new HudArea(lookRight(windowWidth) - width, windowHeight / 2 - HudFrame.LOOK_RISE, width, height);
            case TOP_LEFT -> new HudArea(HudFrame.EDGE, HudFrame.EDGE, width, height);
            case BESIDE_TOP_LEFT -> new HudArea((windowWidth - width) / 2, HudFrame.EDGE, width, height);
            case TOP_RIGHT -> new HudArea(right, HudFrame.EDGE, width, height);
            case BOTTOM_LEFT -> new HudArea(HudFrame.EDGE, low, width, height);
            case BOTTOM_CENTRE -> new HudArea((windowWidth - width) / 2, low, width, height);
            case PROMPTS -> new HudArea(right, low, width, height);
        };
    }

    /** Where something standing here may go when its own place is taken, so far from the window's edges. */
    HudArea room(int windowWidth, int windowHeight, HudArea wish, int edge) {
        return switch (this) {
            case LOOK -> new HudArea(windowWidth / 2 + HudFrame.CROSSHAIR, HudFrame.EDGE,
                    widest(windowWidth), windowHeight - 2 * HudFrame.EDGE);
            case BOTTOM_CENTRE, PROMPTS -> new HudArea(wish.x(), edge, wish.width(), wish.bottom() - edge);
            default -> new HudArea(edge, edge, windowWidth - 2 * edge, windowHeight - 2 * edge);
        };
    }

    /** The widest something standing here may be. */
    int widest(int windowWidth) {
        return this == LOOK ? lookRight(windowWidth) - windowWidth / 2 - HudFrame.CROSSHAIR : windowWidth - 2 * HudFrame.EDGE;
    }

    /** A full card's left edge stands 137 pixels of the font right of the crosshair, unless the window ends before that. */
    private static int lookRight(int windowWidth) {
        return Math.min(windowWidth / 2 + HudFrame.LOOK_LEFT + HudPanel.LOOK_WIDTH, windowWidth - HudFrame.EDGE);
    }
}
