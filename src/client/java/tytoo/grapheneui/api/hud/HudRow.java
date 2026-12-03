package tytoo.grapheneui.api.hud;

import java.util.function.Consumer;

/** A row of a {@link HudPanel}. {@link HudRows} and {@link HudLine} make every row the set has. */
public interface HudRow {
    /** How wide it would like to be, with nothing wrapped. */
    int width(HudCanvas canvas);

    int height(HudCanvas canvas, int width);

    void draw(HudCanvas canvas, int x, int y, int width);

    /** What it says, for tools: one call for each line. */
    default void describe(Consumer<String> lines) {
    }
}
