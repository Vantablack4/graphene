package tytoo.grapheneui.internal.browser;

import java.awt.*;

public final class BrowserSurfaceSizingState {
    private static final int MIN_SIZE = 1;

    private final Rectangle viewBox = new Rectangle(0, 0, MIN_SIZE, MIN_SIZE);
    private final boolean integerPixelScale;
    private final double deviceScaleCssPixelsPerSurfacePixel;
    private int surfaceWidth;
    private int surfaceHeight;
    private int resolutionWidth;
    private int resolutionHeight;
    private boolean autoResolution;
    private double guiPixelScale;
    private boolean customViewBox;

    public BrowserSurfaceSizingState(
            int surfaceWidth,
            int surfaceHeight,
            boolean autoResolution,
            int resolutionWidth,
            int resolutionHeight,
            Rectangle initialViewBox,
            double initialScaleX,
            double initialScaleY
    ) {
        this(surfaceWidth, surfaceHeight, autoResolution, resolutionWidth, resolutionHeight, initialViewBox, initialScaleX, initialScaleY, false);
    }

    public BrowserSurfaceSizingState(
            int surfaceWidth,
            int surfaceHeight,
            boolean autoResolution,
            int resolutionWidth,
            int resolutionHeight,
            Rectangle initialViewBox,
            double initialScaleX,
            double initialScaleY,
            boolean integerPixelScale
    ) {
        this(surfaceWidth, surfaceHeight, autoResolution, resolutionWidth, resolutionHeight, initialViewBox, initialScaleX, initialScaleY, integerPixelScale, 0.0);
    }

    /**
     * @param deviceScaleCssPixelsPerSurfacePixel when above 0, the browser lays out at the surface size times this
     *                                            ratio (in DIPs) and Chromium's device scale factor carries the
     *                                            rest of the scale to the physical resolution; 0 keeps the browser
     *                                            laying out at its physical resolution
     */
    public BrowserSurfaceSizingState(
            int surfaceWidth,
            int surfaceHeight,
            boolean autoResolution,
            int resolutionWidth,
            int resolutionHeight,
            Rectangle initialViewBox,
            double initialScaleX,
            double initialScaleY,
            boolean integerPixelScale,
            double deviceScaleCssPixelsPerSurfacePixel
    ) {
        this.integerPixelScale = integerPixelScale;
        this.deviceScaleCssPixelsPerSurfacePixel = Double.isFinite(deviceScaleCssPixelsPerSurfacePixel)
                && deviceScaleCssPixelsPerSurfacePixel > 0.0
                ? deviceScaleCssPixelsPerSurfacePixel
                : 0.0;
        this.surfaceWidth = requirePositive(surfaceWidth, "surfaceWidth");
        this.surfaceHeight = requirePositive(surfaceHeight, "surfaceHeight");
        this.autoResolution = autoResolution;

        if (autoResolution) {
            updateResolutionFromSurface(initialScaleX, initialScaleY);
        } else {
            setResolutionInternal(resolutionWidth, resolutionHeight);
        }

        if (initialViewBox != null) {
            customViewBox = true;
            setViewBoxInternal(initialViewBox);
        } else {
            syncViewBoxToResolution();
        }
    }

    private static int requirePositive(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be > 0");
        }

        return value;
    }

    public int surfaceWidth() {
        return surfaceWidth;
    }

    public int surfaceHeight() {
        return surfaceHeight;
    }

    public int resolutionWidth() {
        return resolutionWidth;
    }

    public int resolutionHeight() {
        return resolutionHeight;
    }

    public Rectangle viewBox() {
        return new Rectangle(viewBox);
    }

    public int viewBoxX() {
        return viewBox.x;
    }

    public int viewBoxY() {
        return viewBox.y;
    }

    public int viewBoxWidth() {
        return viewBox.width;
    }

    public int viewBoxHeight() {
        return viewBox.height;
    }

    public boolean isAutoResolution() {
        return autoResolution;
    }

    /** Whether the browser lays out in DIPs with a device scale factor instead of at its physical resolution. */
    public boolean usesDeviceScale() {
        return deviceScaleCssPixelsPerSurfacePixel > 0.0;
    }

    /**
     * The view the browser should be given now: with a device scale, the CSS size the page lays out in and the
     * factor up to the physical resolution; otherwise the physical resolution at a factor of 1.
     */
    public GrapheneBrowserViewGeometry browserViewGeometry() {
        if (!usesDeviceScale()) {
            return GrapheneBrowserViewGeometry.physical(resolutionWidth, resolutionHeight);
        }

        int viewWidth = cssSize(surfaceWidth, deviceScaleCssPixelsPerSurfacePixel);
        int viewHeight = cssSize(surfaceHeight, deviceScaleCssPixelsPerSurfacePixel);
        return new GrapheneBrowserViewGeometry(
                resolutionWidth,
                resolutionHeight,
                viewWidth,
                viewHeight,
                (double) resolutionWidth / viewWidth
        );
    }

    public ResizeInstruction setSurfaceSize(int width, int height, double scaleX, double scaleY) {
        GrapheneBrowserViewGeometry previousGeometry = usesDeviceScale() ? browserViewGeometry() : null;
        this.surfaceWidth = requirePositive(width, "surfaceWidth");
        this.surfaceHeight = requirePositive(height, "surfaceHeight");

        if (!autoResolution) {
            return viewGeometryChangedSince(previousGeometry);
        }

        int nextResolutionWidth = calculateAutoResolutionWidth(scaleX);
        int nextResolutionHeight = calculateAutoResolutionHeight(scaleY);
        if (nextResolutionWidth == resolutionWidth && nextResolutionHeight == resolutionHeight) {
            return viewGeometryChangedSince(previousGeometry);
        }

        setResolutionInternal(nextResolutionWidth, nextResolutionHeight);
        return ResizeInstruction.resizeTo(resolutionWidth, resolutionHeight);
    }

    public ResizeInstruction setResolution(int width, int height) {
        int nextResolutionWidth = requirePositive(width, "resolutionWidth");
        int nextResolutionHeight = requirePositive(height, "resolutionHeight");
        autoResolution = false;
        if (nextResolutionWidth == resolutionWidth && nextResolutionHeight == resolutionHeight) {
            return ResizeInstruction.noResize();
        }

        setResolutionInternal(nextResolutionWidth, nextResolutionHeight);
        return ResizeInstruction.resizeTo(resolutionWidth, resolutionHeight);
    }

    public ResizeInstruction useAutoResolution(double scaleX, double scaleY) {
        autoResolution = true;
        int nextResolutionWidth = calculateAutoResolutionWidth(scaleX);
        int nextResolutionHeight = calculateAutoResolutionHeight(scaleY);
        if (nextResolutionWidth == resolutionWidth && nextResolutionHeight == resolutionHeight) {
            return ResizeInstruction.noResize();
        }

        setResolutionInternal(nextResolutionWidth, nextResolutionHeight);
        return ResizeInstruction.resizeTo(resolutionWidth, resolutionHeight);
    }

    public void setViewBox(int x, int y, int width, int height) {
        customViewBox = true;
        setViewBoxInternal(new Rectangle(x, y, width, height));
    }

    public void resetViewBox() {
        customViewBox = false;
        syncViewBoxToResolution();
    }

    /**
     * The CSS viewport the page should see and the root zoom that fits it to the browser. With a device scale the
     * browser itself lays out at this size, so the zoom is 1.
     */
    public CssViewport cssViewport(double cssPixelsPerSurfacePixel) {
        int viewWidth = cssSize(surfaceWidth, cssPixelsPerSurfacePixel);
        int viewHeight = cssSize(surfaceHeight, cssPixelsPerSurfacePixel);
        if (usesDeviceScale()) {
            return new CssViewport(viewWidth, viewHeight, 1.0);
        }

        return new CssViewport(viewWidth, viewHeight, (double) resolutionWidth / viewWidth);
    }

    /** Maps a surface point to the browser's input coordinates: physical pixels, or DIPs with a device scale. */
    public Point toBrowserPoint(double surfaceX, double surfaceY, int renderedWidth, int renderedHeight) {
        int browserX = toBrowserX(surfaceX, renderedWidth);
        int browserY = toBrowserY(surfaceY, renderedHeight);
        return new Point(browserX, browserY);
    }

    public int toBrowserX(double surfaceX, int renderedWidth) {
        if (usesDeviceScale()) {
            GrapheneBrowserViewGeometry geometry = browserViewGeometry();
            return BrowserSurfaceViewportMapper.mapCoordinateToView(
                    surfaceX, renderedWidth, viewBox.x, viewBox.width, geometry.deviceScaleFactor(), geometry.viewWidth()
            );
        }

        return BrowserSurfaceViewportMapper.mapCoordinate(surfaceX, renderedWidth, viewBox.x, viewBox.width);
    }

    public int toBrowserY(double surfaceY, int renderedHeight) {
        if (usesDeviceScale()) {
            GrapheneBrowserViewGeometry geometry = browserViewGeometry();
            return BrowserSurfaceViewportMapper.mapCoordinateToView(
                    surfaceY, renderedHeight, viewBox.y, viewBox.height, geometry.deviceScaleFactor(), geometry.viewHeight()
            );
        }

        return BrowserSurfaceViewportMapper.mapCoordinate(surfaceY, renderedHeight, viewBox.y, viewBox.height);
    }

    /** Maps a browser input coordinate (physical pixels, or DIPs with a device scale) back to the surface. */
    public double toSurfaceX(double browserX, int renderedWidth) {
        double physicalX = usesDeviceScale() ? browserX * browserViewGeometry().deviceScaleFactor() : browserX;
        return BrowserSurfaceViewportMapper.unmapCoordinate(physicalX, drawnWidth(renderedWidth), viewBox.x, viewBox.width);
    }

    public double toSurfaceY(double browserY, int renderedHeight) {
        double physicalY = usesDeviceScale() ? browserY * browserViewGeometry().deviceScaleFactor() : browserY;
        return BrowserSurfaceViewportMapper.unmapCoordinate(physicalY, drawnHeight(renderedHeight), viewBox.y, viewBox.height);
    }

    /**
     * The window pixels per GUI pixel the surface is drawn at, or 0 when it is not drawn in the GUI (a world surface).
     * With it, a frame within one GUI pixel of its slot is drawn at one browser pixel per window pixel, see
     * {@link #drawnWidth(int)}.
     */
    public void setGuiPixelScale(double guiPixelScale) {
        this.guiPixelScale = Double.isFinite(guiPixelScale) && guiPixelScale > 0.0 ? guiPixelScale : 0.0;
    }

    /**
     * The width, in GUI pixels, the view box is drawn at in a slot {@code renderedWidth} GUI pixels wide. A GUI that is
     * not a whole number of GUI pixels wide (a 1280 px window at GUI Scale 3 is 427 GUI px, 1281 window px) gives the
     * browser the window's own width, so the slot is up to one GUI pixel wider than the frame; stretching the frame
     * across it would double one column of pixels and shift everything right of it. Such a frame is drawn at its own
     * size instead, one browser pixel per window pixel. Any other difference (a deliberately scaled surface) keeps the
     * frame stretched to the slot. The pointer needs no such correction: Minecraft maps the window onto the GUI by the
     * same ratio ({@code 427 / 1280}) that {@link #toBrowserX} undoes.
     */
    public double drawnWidth(int renderedWidth) {
        return drawnExtent(renderedWidth, viewBox.width);
    }

    public double drawnHeight(int renderedHeight) {
        return drawnExtent(renderedHeight, viewBox.height);
    }

    private double drawnExtent(int renderedSize, int sourceSize) {
        if (guiPixelScale <= 0.0 || renderedSize <= 0 || sourceSize <= 0) {
            return renderedSize;
        }

        double exact = sourceSize / guiPixelScale;
        return Math.abs(exact - renderedSize) < 1.0 ? exact : renderedSize;
    }

    private static int cssSize(int surfaceSize, double cssPixelsPerSurfacePixel) {
        return Math.max(MIN_SIZE, (int) Math.round(surfaceSize * cssPixelsPerSurfacePixel));
    }

    private ResizeInstruction viewGeometryChangedSince(GrapheneBrowserViewGeometry previousGeometry) {
        if (previousGeometry == null || previousGeometry.equals(browserViewGeometry())) {
            return ResizeInstruction.noResize();
        }

        // Same physical resolution, but the DIP size or device scale factor moved: the browser must still be told.
        return ResizeInstruction.resizeTo(resolutionWidth, resolutionHeight);
    }

    private void setResolutionInternal(int width, int height) {
        this.resolutionWidth = requirePositive(width, "resolutionWidth");
        this.resolutionHeight = requirePositive(height, "resolutionHeight");

        if (customViewBox) {
            clampViewBoxToResolution();
        } else {
            syncViewBoxToResolution();
        }
    }

    private void updateResolutionFromSurface(double scaleX, double scaleY) {
        setResolutionInternal(calculateAutoResolutionWidth(scaleX), calculateAutoResolutionHeight(scaleY));
    }

    private int calculateAutoResolutionWidth(double scaleX) {
        if (integerPixelScale) {
            return surfaceWidth * integerScale(scaleX);
        }

        return (int) Math.max(MIN_SIZE, Math.round(surfaceWidth * scaleX));
    }

    private int calculateAutoResolutionHeight(double scaleY) {
        if (integerPixelScale) {
            return surfaceHeight * integerScale(scaleY);
        }

        return (int) Math.max(MIN_SIZE, Math.round(surfaceHeight * scaleY));
    }

    private static int integerScale(double scale) {
        return (int) Math.max(1L, Math.round(scale));
    }

    private void syncViewBoxToResolution() {
        viewBox.setBounds(0, 0, resolutionWidth, resolutionHeight);
    }

    private void setViewBoxInternal(Rectangle requestedViewBox) {
        int validatedWidth = requirePositive(requestedViewBox.width, "viewBoxWidth");
        int validatedHeight = requirePositive(requestedViewBox.height, "viewBoxHeight");

        int clampedX = Math.clamp(requestedViewBox.x, 0, Math.max(0, resolutionWidth - 1));
        int clampedY = Math.clamp(requestedViewBox.y, 0, Math.max(0, resolutionHeight - 1));
        int clampedWidth = Math.clamp(validatedWidth, MIN_SIZE, resolutionWidth - clampedX);
        int clampedHeight = Math.clamp(validatedHeight, MIN_SIZE, resolutionHeight - clampedY);
        viewBox.setBounds(clampedX, clampedY, clampedWidth, clampedHeight);
    }

    private void clampViewBoxToResolution() {
        setViewBoxInternal(viewBox);
    }

    public record CssViewport(int width, int height, double zoom) {
    }

    public record ResizeInstruction(boolean shouldResizeBrowser, int width, int height) {
        private static ResizeInstruction noResize() {
            return new ResizeInstruction(false, MIN_SIZE, MIN_SIZE);
        }

        private static ResizeInstruction resizeTo(int width, int height) {
            return new ResizeInstruction(true, width, height);
        }
    }
}
