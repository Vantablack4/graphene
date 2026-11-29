package tytoo.grapheneui.internal.browser;

/**
 * What a browser is told about its view: the physical pixel size Graphene renders, the view size Chromium lays out
 * in (DIPs, which are CSS pixels at page zoom 1), and the device scale factor between them.
 *
 * <p>Without a device scale the view size equals the physical size and the factor is 1.</p>
 */
public record GrapheneBrowserViewGeometry(
        int physicalWidth,
        int physicalHeight,
        int viewWidth,
        int viewHeight,
        double deviceScaleFactor
) {
    private static final int MIN_SIZE = 1;

    public GrapheneBrowserViewGeometry {
        physicalWidth = Math.max(MIN_SIZE, physicalWidth);
        physicalHeight = Math.max(MIN_SIZE, physicalHeight);
        viewWidth = Math.max(MIN_SIZE, viewWidth);
        viewHeight = Math.max(MIN_SIZE, viewHeight);
        if (!Double.isFinite(deviceScaleFactor) || deviceScaleFactor <= 0.0) {
            throw new IllegalArgumentException("deviceScaleFactor must be finite and > 0");
        }
    }

    /** A view that lays out at its physical size, with a device scale factor of 1. */
    public static GrapheneBrowserViewGeometry physical(int width, int height) {
        return new GrapheneBrowserViewGeometry(width, height, width, height, 1.0);
    }

    /** Whether the view lays out at another size than it paints, so view and physical coordinates differ. */
    public boolean scaled() {
        return viewWidth != physicalWidth || viewHeight != physicalHeight || deviceScaleFactor != 1.0;
    }

    /** The width of the frames Chromium paints for this view, as Chromium rounds it. */
    public int paintedWidth() {
        return paintedSize(viewWidth);
    }

    /** The height of the frames Chromium paints for this view, as Chromium rounds it. */
    public int paintedHeight() {
        return paintedSize(viewHeight);
    }

    /** Whether a painted main frame has this view's size, allowing a pixel of rounding when scaled. */
    public boolean matchesPaintedFrame(int width, int height) {
        if (!scaled()) {
            return width == physicalWidth && height == physicalHeight;
        }

        return Math.abs(width - paintedWidth()) <= 1 && Math.abs(height - paintedHeight()) <= 1;
    }

    /** Converts a view (DIP) length or coordinate to physical pixels, flooring like Chromium's OSR examples. */
    public int toPhysical(int viewValue) {
        if (!scaled()) {
            return viewValue;
        }

        return (int) Math.floor(viewValue * deviceScaleFactor);
    }

    private int paintedSize(int viewSize) {
        if (!scaled()) {
            return viewSize;
        }

        // Chromium scales in float and rounds up; the small slack keeps exact products from rounding past them.
        return Math.max(MIN_SIZE, (int) Math.ceil((float) (viewSize * deviceScaleFactor) - 1.0e-3));
    }
}
