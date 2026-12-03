package tytoo.grapheneui.api.hud;

/** Where a HUD of the set stands. */
public enum HudSpot {
    /** At the right, its first line level with the crosshair. One HUD at a time. */
    LOOK(true),
    /** In the top left corner; a second one stands clear of the first. */
    TOP_LEFT(false),
    /** Right of what stands in the top left corner. */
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
    HudArea wish(int windowWidth, int windowHeight, int width, int height, HudArea topLeft) {
        int right = windowWidth - HudFrame.EDGE - width;
        int low = windowHeight - HudFrame.EDGE - height;
        return switch (this) {
            case LOOK -> new HudArea(right, windowHeight / 2 - HudFrame.LOOK_RISE, width, height);
            case TOP_LEFT -> new HudArea(HudFrame.EDGE, HudFrame.EDGE, width, height);
            case BESIDE_TOP_LEFT -> new HudArea(topLeft == null ? HudFrame.EDGE : topLeft.right() + HudFrame.BESIDE,
                    HudFrame.EDGE, width, height);
            case TOP_RIGHT -> new HudArea(right, HudFrame.EDGE, width, height);
            case BOTTOM_LEFT -> new HudArea(HudFrame.EDGE, low, width, height);
            case BOTTOM_CENTRE -> new HudArea((windowWidth - width) / 2, windowHeight - HudFrame.LOW_EDGE - height, width, height);
            case PROMPTS -> new HudArea(right, low, width, height);
        };
    }

    /** Where something standing here may go when its own place is taken. */
    HudArea room(int windowWidth, int windowHeight, HudArea wish) {
        int edge = HudFrame.LEAST_EDGE;
        return switch (this) {
            case LOOK -> new HudArea(windowWidth / 2 + HudFrame.CROSSHAIR, edge,
                    widest(windowWidth), windowHeight - edge - HudFrame.EDGE);
            case BOTTOM_CENTRE, PROMPTS -> new HudArea(wish.x(), edge, wish.width(), wish.bottom() - edge);
            default -> new HudArea(edge, edge, windowWidth - 2 * edge, windowHeight - 2 * edge);
        };
    }

    /** The widest something standing here may be. */
    int widest(int windowWidth) {
        return this == LOOK ? windowWidth / 2 - HudFrame.CROSSHAIR - HudFrame.EDGE : windowWidth - 2 * HudFrame.EDGE;
    }
}
