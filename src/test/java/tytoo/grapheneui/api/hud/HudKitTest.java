package tytoo.grapheneui.api.hud;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The HUD kit's numbers: the design's own, and what gives way when something stands in the way. */
class HudKitTest {
    @Test
    void aFontPixelIsTheGuiScaleWhereTheWindowHoldsTheHud() {
        assertEquals(1, HudCanvas.pixelFor(1280, 720, 1));
        assertEquals(2, HudCanvas.pixelFor(1280, 720, 2));
        assertEquals(3, HudCanvas.pixelFor(1280, 720, 3));
        assertEquals(3, HudCanvas.pixelFor(1366, 768, 3));
        assertEquals(2, HudCanvas.pixelFor(1920, 1080, 2));
        assertEquals(4, HudCanvas.pixelFor(1920, 1080, 4));
        assertEquals(5, HudCanvas.pixelFor(2560, 1440, 5));
        assertEquals(4, HudCanvas.pixelFor(3440, 1440, 4));
        assertEquals(8, HudCanvas.pixelFor(3840, 2160, 8));
        assertEquals(2, HudCanvas.pixelFor(854, 480, 2));
        assertEquals(1, HudCanvas.pixelFor(854, 480, 1));
        assertEquals(2, HudCanvas.pixelFor(1024, 768, 3));
        assertEquals(1, HudCanvas.pixelFor(640, 480, 2));
        assertEquals(1, HudCanvas.pixelFor(320, 240, 1));
    }

    @Test
    void edgesLandOnWholeWindowPixels() {
        assertEquals(223, HudCanvas.window(223, 2));
        assertEquals(335, HudCanvas.window(223, 3));
        assertEquals(446, HudCanvas.window(223, 4));
    }

    @Test
    void barsFillAndMarkAsTheDesignDoes() {
        assertEquals(52, HudBar.filled(0.44F, 118));
        assertEquals(168, HudBar.filled(0.64F, 264));
        assertEquals(92, HudBar.mark(0.8F, 118));
        assertEquals(78, HudBar.stepMark(4, 6, 118));
        assertEquals(25.0D, HudBar.step(1, 12, 298));
    }

    @Test
    void barsStayInTheirBounds() {
        assertEquals(0.0F, HudBar.smooth(Float.NaN).fraction());
        assertEquals(1.0F, HudBar.smooth(2).fraction());
        assertFalse(HudBar.steps(30, 60).counted());
        assertFalse(HudBar.steps(0, 0).counted());
        assertTrue(HudBar.steps(9, 5).counted());
    }

    @Test
    void iconsReadTheDesignsPathsAndTurn() {
        assertArrayEquals(new int[][] {{3, 1, 1, 3}, {3, 5, 1, 1}}, HudIcon.rectangles("M3 1h1v3H3zM3 5h1v1H3z"));
        assertThrows(IllegalArgumentException.class, () -> HudIcon.rectangles("M3 1h1v3H4z"));
        HudIcon tall = HudIcon.of(2, 4, 8, HudIcon.layer("M0 0h1v1H0z"));
        assertEquals(16, tall.turned(1).width());
        assertEquals(8, tall.turned(2).width());
        assertEquals(8, tall.turned(4).width());
    }

    @Test
    void theArrowStaysLevelWithTheCrosshair() {
        assertEquals(14, HudPanel.arrowTop(720, 338, 142));
        assertEquals(360, 200 + HudPanel.arrowTop(720, 200, 300) + 8);
        assertEquals(22, HudPanel.arrowTop(720, 100, 52));
    }

    @Test
    void everySpotIsWhereTheDesignHasIt() {
        assertEquals(new HudArea(914, 338, 334, 142), HudSpot.LOOK.wish(1280, 720, 334, 142));
        assertEquals(new HudArea(32, 32, 320, 236), HudSpot.TOP_LEFT.wish(1280, 720, 320, 236));
        assertEquals(390, HudSpot.BESIDE_TOP_LEFT.wish(1280, 720, 500, 150).x());
        assertEquals(new HudArea(948, 32, 300, 68), HudSpot.TOP_RIGHT.wish(1280, 720, 300, 68));
        assertEquals(new HudArea(1128, 660, 120, 28), HudSpot.PROMPTS.wish(1280, 720, 120, 28));
        assertEquals(new HudArea(534, 592, 212, 96), HudSpot.BOTTOM_CENTRE.wish(1280, 720, 212, 96));
    }

    @Test
    void theCardStands137UnitsRightOfTheCrosshairOnAnyWindow() {
        assertEquals(new HudArea(960 + 274, 518, 334, 142), HudSpot.LOOK.wish(1920, 1080, 334, 142));
        assertEquals(new HudArea(1280 + 274 + 34, 698, 300, 142), HudSpot.LOOK.wish(2560, 1440, 300, 142));
        assertEquals(new HudArea(853 - 32 - 334, 218, 334, 142), HudSpot.LOOK.wish(853, 480, 334, 142));
        assertEquals(new HudArea(664, 32, 584, 656), HudSpot.LOOK.room(1280, 720, HudSpot.LOOK.wish(1280, 720, 334, 142), 32));
    }

    @Test
    void whatIsFreeStaysWhereItIs() {
        HudArea wish = new HudArea(914, 338, 334, 142);
        assertEquals(wish, HudPlaces.nearest(wish, new HudArea(0, 0, 1280, 720), List.of(new HudArea(100, 100, 50, 50)), 16));
    }

    @Test
    void whatIsInTheWayMovesItTheLeast() {
        HudArea room = new HudArea(664, 8, 584, 680);
        HudArea wish = new HudArea(914, 338, 334, 142);
        HudArea prompts = new HudArea(1000, 450, 248, 100);
        assertEquals(new HudArea(914, 292, 334, 142), HudPlaces.nearest(wish, room, List.of(prompts), 16));
        HudArea scoreboard = new HudArea(1150, 200, 130, 300);
        HudArea beside = HudPlaces.nearest(wish, room, List.of(scoreboard), 16);
        assertNotNull(beside);
        assertEquals(1150 - 16, beside.right());
        assertEquals(338, beside.y());
    }

    @Test
    void noRoomIsNoPlace() {
        assertNull(HudPlaces.nearest(new HudArea(10, 10, 80, 80), new HudArea(0, 0, 100, 100), List.of(new HudArea(40, 40, 20, 20)), 16));
        assertNull(HudPlaces.nearest(new HudArea(0, 0, 200, 80), new HudArea(0, 0, 100, 100), List.of(), 16));
    }

    @Test
    void promptsOnlyMoveUp() {
        HudArea wish = HudSpot.PROMPTS.wish(854, 480, 300, 28);
        HudArea hotbar = new HudArea(245, 360, 364, 120);
        HudArea place = HudPlaces.nearest(wish, HudSpot.PROMPTS.room(854, 480, wish, 8), List.of(hotbar), 16);
        assertNotNull(place);
        assertEquals(wish.x(), place.x());
        assertEquals(360 - 16, place.bottom());
    }

    @Test
    void theAnimationsAreTheDesigns() {
        long quarter = 250_000_000L;
        assertEquals(1.0D, HudMotion.pulseAt(0));
        assertEquals(0.675D, HudMotion.pulseAt(quarter));
        assertEquals(0.35D, HudMotion.pulseAt(2 * quarter));
        assertEquals(1.0D, HudMotion.pulseAt(4 * quarter));
        assertEquals(0.25D, HudMotion.typingAt(100_000_000L, 0));
        assertEquals(1.0D, HudMotion.typingAt(100_000_000L, 1));
        assertEquals(0.25D, HudMotion.typingAt(350_000_000L, 1));
        assertEquals(1.0D, HudMotion.typingAt(500_000_000L, 0));
    }
}
