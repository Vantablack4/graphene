package tytoo.grapheneui.internal.browser;

final class BrowserSurfaceViewportMapper {
    private BrowserSurfaceViewportMapper() {
    }

    static int mapCoordinate(double coordinate, double renderedSize, int sourceStart, int sourceSize) {
        if (renderedSize <= 0 || sourceSize <= 0) {
            return sourceStart;
        }

        double scaledCoordinate = coordinate * sourceSize / renderedSize;
        int mappedCoordinate = sourceStart + (int) scaledCoordinate;
        int maxCoordinate = sourceStart + sourceSize - 1;
        return Math.clamp(mappedCoordinate, sourceStart, maxCoordinate);
    }

    /**
     * Maps a rendered coordinate through the physical view box, then down by the device scale factor into the
     * browser's DIP view coordinates, clamped to the view.
     */
    static int mapCoordinateToView(
            double coordinate,
            double renderedSize,
            int sourceStart,
            int sourceSize,
            double deviceScaleFactor,
            int viewSize
    ) {
        if (renderedSize <= 0 || sourceSize <= 0 || viewSize <= 0 || !(deviceScaleFactor > 0.0)) {
            return 0;
        }

        double physicalCoordinate = sourceStart + coordinate * sourceSize / renderedSize;
        double clampedPhysical = Math.clamp(physicalCoordinate, sourceStart, sourceStart + sourceSize - 1.0e-6);
        int viewCoordinate = (int) Math.floor(clampedPhysical / deviceScaleFactor);
        return Math.clamp(viewCoordinate, 0, viewSize - 1);
    }

    static double unmapCoordinate(double coordinate, double renderedSize, int sourceStart, int sourceSize) {
        if (renderedSize <= 0 || sourceSize <= 0) {
            return 0.0;
        }

        return (coordinate - sourceStart) * renderedSize / sourceSize;
    }
}
