package tytoo.grapheneui.api.hud;

/** A rectangle in design pixels. */
public record HudArea(int x, int y, int width, int height) {
    public int right() {
        return x + width;
    }

    public int bottom() {
        return y + height;
    }

    public boolean empty() {
        return width <= 0 || height <= 0;
    }

    /** Whether the two come nearer to each other than {@code gap}. */
    public boolean touches(HudArea other, int gap) {
        return !empty() && !other.empty() && x < other.right() + gap && other.x < right() + gap
                && y < other.bottom() + gap && other.y < bottom() + gap;
    }

    public HudArea grown(int by) {
        return new HudArea(x - by, y - by, width + 2 * by, height + 2 * by);
    }
}
