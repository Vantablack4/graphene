package tytoo.grapheneui.internal.browser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class BrowserSurfaceSizingStatePixelExactTest {
    /** A 1280 x 720 window at GUI Scale 3: the GUI is 427 x 240, the browser 1280 x 720. */
    private static BrowserSurfaceSizingState oddGui() {
        return new BrowserSurfaceSizingState(427, 240, true, 1, 1, null, 1280.0 / 427.0, 3.0, false, 0.0);
    }

    @Test
    void aFrameWithinOneGuiPixelOfItsSlotIsDrawnAtItsOwnSize() {
        BrowserSurfaceSizingState sizing = oddGui();
        sizing.setGuiPixelScale(3.0);

        assertEquals(1280, sizing.resolutionWidth());
        assertEquals(1280.0 / 3.0, sizing.drawnWidth(427), 1.0E-9);
        assertEquals(240.0, sizing.drawnHeight(240), 1.0E-9);
    }

    /** Minecraft's own pointer mapping: a window pixel times 427 / 1280. The browser gets that window pixel back. */
    @Test
    void thePointerReachesTheBrowserPixelUnderIt() {
        BrowserSurfaceSizingState sizing = oddGui();
        sizing.setGuiPixelScale(3.0);

        for (int windowX : new int[]{0, 10, 640, 1255, 1279}) {
            double guiX = (windowX + 0.5) * 427 / 1280;
            assertEquals(windowX, sizing.toBrowserX(guiX, 427));
        }
    }

    @Test
    void aPageCoordinateIsPlacedWhereItIsDrawn() {
        BrowserSurfaceSizingState sizing = oddGui();
        sizing.setGuiPixelScale(3.0);

        // Browser pixel 1255 is drawn at window pixel 1255, which is GUI 418.33 at 3 window pixels each.
        assertEquals(1255.0, sizing.toSurfaceX(1255, 427) * 3.0, 1.0E-9);
    }

    @Test
    void withoutAGuiScaleTheFrameStillStretchesToTheSlot() {
        BrowserSurfaceSizingState sizing = oddGui();

        assertEquals(427.0, sizing.drawnWidth(427), 1.0E-9);
    }

    @Test
    void aDeliberatelyScaledSurfaceKeepsStretching() {
        // A 320 x 180 browser shown in a 427 x 240 GUI slot at GUI Scale 3: far more than a GUI pixel apart.
        BrowserSurfaceSizingState sizing = new BrowserSurfaceSizingState(427, 240, false, 320, 180, null, 3.0, 3.0, false, 0.0);
        sizing.setGuiPixelScale(3.0);

        assertEquals(427.0, sizing.drawnWidth(427), 1.0E-9);
        assertEquals(240.0, sizing.drawnHeight(240), 1.0E-9);
    }
}
