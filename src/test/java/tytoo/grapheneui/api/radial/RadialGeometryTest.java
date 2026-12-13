package tytoo.grapheneui.api.radial;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadialGeometryTest {
    private static final int[] RINGS = {RadialGeometry.SMALLEST, 105, RadialGeometry.LARGEST};

    @Test
    void theEightSlotsRunClockwiseFromTheTop() {
        for (int size : RINGS) {
            RadialGeometry ring = RadialGeometry.of(size);
            for (int slot = 0; slot < RadialGeometry.SLOTS; slot++) {
                RadialGeometry.Point centre = ring.centre(slot);
                assertEquals(slot, RadialGeometry.slotAt(centre.x(), centre.y()));
                assertEquals(slot, RadialGeometry.pointedAt(centre.x(), centre.y()));
                assertTrue(ring.inTile(slot, centre.x(), centre.y()));
            }
        }
    }

    @Test
    void theHolePointsAtNothingAndBeyondTheRingStillPoints() {
        assertEquals(-1, RadialGeometry.pointedAt(0, 0));
        assertEquals(-1, RadialGeometry.pointedAt(0, -RadialGeometry.INNER));
        assertEquals(0, RadialGeometry.pointedAt(0, -RadialGeometry.INNER - 1));
        assertEquals(2, RadialGeometry.pointedAt(400, 0));
        assertEquals(-1, RadialGeometry.pointedAt(RadialGeometry.INNER * RadialGeometry.STRETCH - 1, 0));
        assertEquals(5, RadialGeometry.pointedAt(-300, 300));
    }

    @Test
    void theRingKeepsBetweenItsLeastAndMost() {
        assertEquals(RadialGeometry.SMALLEST, RadialGeometry.of(10).outer());
        assertEquals(RadialGeometry.LARGEST, RadialGeometry.of(900).outer());
    }

    @Test
    void everyDrawnPixelPointsAtItsOwnTileAndNoPixelBelongsToTwo() {
        for (int size : RINGS) {
            RadialGeometry ring = RadialGeometry.of(size);
            int[] pixels = new int[RadialGeometry.SLOTS];
            for (int row = -size; row < size; row++) {
                for (int column = -ring.halfWidth(); column < ring.halfWidth(); column++) {
                    int owners = 0;
                    for (int slot = 0; slot < RadialGeometry.SLOTS; slot++) {
                        if (!ring.inTile(slot, column, row)) continue;
                        owners++;
                        pixels[slot]++;
                        assertEquals(slot, RadialGeometry.pointedAt(column + 0.5D, row + 0.5D));
                    }
                    assertTrue(owners <= 1);
                }
            }
            // Mirrored tiles are alike, and the drawn runs cover the tile exactly once.
            for (int slot = 0; slot < RadialGeometry.SLOTS; slot++) {
                // Wider than tall, so the tiles at the sides are not the ones at top and bottom turned round.
                int like = slot % 2 == 1 ? 1 : slot % 4;
                assertEquals(pixels[like], pixels[slot], "slot " + slot + " at " + size);
                RadialGeometry.Tile shape = ring.tile(slot);
                assertEquals(pixels[slot], area(shape.edge()) + area(shape.body()));
            }
        }
    }

    /** Whatever the name, the icon and every line stay inside their tile. */
    @Test
    void wordsNeverLeaveTheirTile() {
        String[] names = {"Gece", "Greensleeves", "Yeşil Kollar", "Kale Kapısında Uzun Bir Bekleyiş",
            "Birarayagelinceboşluksuzyazılmışupuzunbirad", "x ".repeat(60)};
        for (int size : RINGS) {
            RadialGeometry ring = RadialGeometry.of(size);
            for (int slot = 0; slot < RadialGeometry.SLOTS; slot++) {
                for (String name : names) {
                    TileText text = TileText.of(ring.rows(slot), size, ring.centre(slot), name, value -> 6 * value.length());
                    String where = name + " in slot " + slot + " at " + size;
                    assertInside(ring, slot, text.iconX(), text.iconY(), TileText.ICON, TileText.ICON, where);
                    assertTrue(!text.lines().isEmpty(), where);
                    for (TileText.Line line : text.lines()) {
                        assertEquals(6 * line.text().length(), line.width());
                        assertInside(ring, slot, line.x(), line.y(), line.width(), TileText.LINE, where);
                        boolean underIcon = line.y() + TileText.LINE > text.iconY() && line.y() < text.iconY() + TileText.ICON;
                        assertTrue(!underIcon, where);
                    }
                    String shown = String.join("", text.lines().stream().map(TileText.Line::text).toList()).replace(" ", "");
                    if (!text.cut()) assertEquals(name.replace(" ", ""), shown, where);
                    else assertTrue(shown.endsWith("…"), where);
                }
            }
        }
    }

    /** A picture shrinks to what its tile holds, and it and the name stay inside. */
    @Test
    void picturesNeverLeaveTheirTile() {
        for (int size : RINGS) {
            RadialGeometry ring = RadialGeometry.of(size);
            for (int slot = 0; slot < RadialGeometry.SLOTS; slot++) {
                TileText text = TileText.picture(ring.rows(slot), size, ring.centre(slot), "El salla",
                        value -> 6 * value.length(), 32, 48);
                String where = "slot " + slot + " at " + size + ": " + text.iconWide() + "x" + text.iconTall();
                assertInside(ring, slot, text.iconX(), text.iconY(), text.iconWide(), text.iconTall(), where);
                assertTrue(!text.cut(), where);
                assertTrue(text.iconTall() >= 24, where);
                for (TileText.Line line : text.lines()) {
                    assertInside(ring, slot, line.x(), line.y(), line.width(), TileText.LINE, where);
                    assertTrue(line.y() >= text.iconY() + text.iconTall() || line.y() + TileText.LINE <= text.iconY(), where);
                }
            }
        }
    }

    @Test
    void anOrdinaryNameIsWholeInEveryTileOfTheLargeRing() {
        RadialGeometry ring = RadialGeometry.of(RadialGeometry.LARGEST);
        for (int slot = 0; slot < RadialGeometry.SLOTS; slot++) {
            TileText text = TileText.of(ring.rows(slot), ring.outer(), ring.centre(slot), "Greensleeves",
                    value -> 6 * value.length());
            assertEquals(1, text.lines().size(), "slot " + slot);
            assertTrue(!text.cut());
        }
    }

    private static void assertInside(RadialGeometry ring, int slot, int x, int y, int wide, int tall, String where) {
        for (int row = y; row < y + tall; row++) {
            for (int column = x; column < x + wide; column++) {
                assertTrue(ring.inTile(slot, column, row), where);
            }
        }
    }

    /** The hub's lines stay inside its rim however long the words are. */
    @Test
    void hubLinesNeverLeaveTheHub() {
        String[] words = {"", "2:14", "Sen\nMinstrel", "★ Uzunbiroyuncuadı_16\nBirDahaUzunAdlıOyuncu\n+3 kişi",
            "Kale Kapısında Uzun Bir Bekleyiş"};
        for (String name : words) {
            for (String detail : words) {
                for (String hint : words) {
                    List<HubText.Line> lines = HubText.of(List.of(new HubText.Part(name, 1, 2), new HubText.Part(detail, 2, 1),
                            new HubText.Part(hint, 3, 2)), value -> 6 * value.length());
                    for (HubText.Line line : lines) {
                        double half = line.width() / 2.0D;
                        for (int y : new int[] {line.y(), line.y() + 9}) {
                            assertTrue(RadialGeometry.inHub(half, y, 1), line.text());
                            assertTrue(RadialGeometry.inHub(-half, y, 1), line.text());
                        }
                    }
                    if (!lines.isEmpty()) {
                        assertEquals(0, lines.getFirst().y() + lines.getLast().y() + HubText.LINE, "the block is centred");
                    }
                    if (!hint.isEmpty()) assertTrue(lines.stream().anyMatch(line -> line.color() == 3), "the hint is shown");
                }
            }
        }
    }

    @Test
    void aShortDetailAndHintAreNotBrokenApart() {
        List<HubText.Line> lines = HubText.of(List.of(new HubText.Part("2:14", 1, 2), new HubText.Part("Tıkla: seç", 2, 2)),
                value -> value.equals("2:14") ? 20 : 5 * value.length() - 4);
        assertEquals(List.of("2:14", "Tıkla: seç"), lines.stream().map(HubText.Line::text).toList());
    }

    private static int area(int[] rects) {
        int total = 0;
        for (int i = 0; i + 3 < rects.length; i += 4) total += rects[i + 2] * rects[i + 3];
        return total;
    }
}
