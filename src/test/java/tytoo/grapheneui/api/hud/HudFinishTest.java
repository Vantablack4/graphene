package tytoo.grapheneui.api.hud;

import org.junit.jupiter.api.Test;
import tytoo.grapheneui.api.theme.VantablackTheme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The theme file as Java reads it, and the finishes drawn from it. */
class HudFinishTest {
    @Test
    void javaReadsTheStylesheetOfThePages() {
        assertEquals(0xFF050505, VantablackTheme.OUTLINE);
        assertEquals(0xFF2F2E2D, HudColors.PANEL);
        assertEquals(0xFFDCAD57, HudColors.GOLD);
        assertEquals(0x38070707, HudColors.PANEL_DARK);
        assertThrows(IllegalArgumentException.class, () -> VantablackTheme.color("no-such-role"));
    }

    @Test
    void theBandsEndOnWholeFontPixels() {
        for (int tall = 8; tall <= 60; tall += HudCanvas.UNIT) {
            for (int band = 0; band < 3; band++) assertEquals(0, HudFinish.end(tall, band) % HudCanvas.UNIT);
        }
        assertEquals(10, HudFinish.end(40, 0));
        assertEquals(22, HudFinish.end(40, 1));
        assertEquals(32, HudFinish.end(40, 2));
    }

    @Test
    void theLightOfThePointerMixesTheTwoFaces() {
        assertEquals(0xFFF2D488, HudFinish.mix(0xFFF2D488, 0xFFFBE6A6, 0));
        assertEquals(0xFFFBE6A6, HudFinish.mix(0xFFF2D488, 0xFFFBE6A6, 1));
    }
}
