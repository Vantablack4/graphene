package tytoo.grapheneui.api.theme;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The colours of every Vantablack screen, by role, as ARGB. They are read from {@code theme/vantablack.css}, the file the
 * web pages use, so there is one place to change them. None is a compile-time constant: a mod built against an older
 * Graphene still draws with the colours of the one it runs with.
 */
public final class VantablackTheme {
    /** The stylesheet on the class path. */
    public static final String RESOURCE = "assets/graphene-ui/theme/vantablack.css";
    private static final Map<String, Integer> COLORS = load();

    /** Every outer edge, and the outline of text that stands on the game. */
    public static final int OUTLINE = color("outline");
    public static final int WELL_SHADE = color("well-shade");
    public static final int ROW_EDGE = color("row-edge");
    /** The inside of inputs, bars, boxes and seats. */
    public static final int WELL = color("well");
    public static final int LEDGE = color("ledge");
    public static final int CARD = color("card");
    public static final int WINDOW = color("window");
    public static final int PLATE = color("plate");
    public static final int TRACK = color("track");
    public static final int OFF_FRAME = color("off-frame");
    /** Title bars, HUD panels and dark buttons. */
    public static final int STRIP = color("strip");
    public static final int EDGE = color("edge");
    /** A row the pointer is over, or the chosen one. */
    public static final int ROW_LIT = color("row-lit");
    public static final int BEVEL = color("bevel");
    public static final int SIDE = color("side");
    public static final int BEVEL_LIGHT = color("bevel-light");
    public static final int SIDE_LIGHT = color("side-light");
    public static final int THUMB = color("thumb");
    public static final int FIELD_EDGE = color("field-edge");
    public static final int BAR_FRAME = color("bar-frame");

    public static final int TEXT = color("text");
    public static final int TEXT_2 = color("text-2");
    public static final int TEXT_MUTED = color("text-muted");
    /** Disabled text only; too weak for a title bar or a highlighted row. */
    public static final int TEXT_OFF = color("text-off");
    public static final int LABEL = color("label");

    public static final int GOLD = color("gold");
    public static final int GOLD_LIGHT = color("gold-light");
    public static final int GOLD_SHINE = color("gold-shine");
    public static final int GOLD_MID = color("gold-mid");
    public static final int GOLD_DIM = color("gold-dim");
    public static final int GOLD_SHADE = color("gold-shade");
    public static final int GOLD_LEDGE = color("gold-ledge");
    public static final int ON_GOLD = color("on-gold");

    public static final int DANGER_TEXT = color("danger-text");
    public static final int DANGER_LIGHT = color("danger-light");
    public static final int DANGER = color("danger");
    public static final int DANGER_LEDGE = color("danger-ledge");
    public static final int DANGER_DEEP = color("danger-deep");

    public static final int WHEEL_TILE = color("wheel-tile");
    public static final int WHEEL_GROUND = color("wheel-ground");
    public static final int WHEEL_SHADE = color("wheel-shade");
    public static final int WHEEL_LIT = color("wheel-lit");

    /** The ground of see-through shades; give it an opacity with {@link #alpha}. */
    public static final int SHADE = color("shade-rgb");
    public static final int SHADE_DEEP = color("shade-deep-rgb");
    public static final int GLASS = color("glass-rgb");
    public static final int PANE = color("pane-rgb");

    private VantablackTheme() {
    }

    /** The colour of a role as the stylesheet names it, without its {@code --vb-}; opaque. */
    public static int color(String role) {
        Integer color = COLORS.get(role);
        if (color == null) throw new IllegalArgumentException("No colour " + role + " in " + RESOURCE);
        return color;
    }

    /** {@code argb} with this opacity, from 0 to 255. */
    public static int alpha(int argb, int opacity) {
        return Math.clamp(opacity, 0, 255) << 24 | argb & 0xFFFFFF;
    }

    static Map<String, Integer> parse(String css) {
        Map<String, Integer> colors = new HashMap<>();
        Matcher solid = Pattern.compile("(?m)^\\s*--vb-([a-z0-9-]+):\\s*#([0-9a-fA-F]{6});").matcher(css);
        while (solid.find()) colors.put(solid.group(1), 0xFF000000 | Integer.parseInt(solid.group(2), 16));
        Matcher parts = Pattern.compile("(?m)^\\s*--vb-([a-z0-9-]+-rgb):\\s*(\\d+),\\s*(\\d+),\\s*(\\d+);").matcher(css);
        while (parts.find()) {
            colors.put(parts.group(1), 0xFF000000 | Integer.parseInt(parts.group(2)) << 16
                    | Integer.parseInt(parts.group(3)) << 8 | Integer.parseInt(parts.group(4)));
        }
        return Map.copyOf(colors);
    }

    private static Map<String, Integer> load() {
        try (InputStream stream = VantablackTheme.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (stream == null) throw new IllegalStateException("Missing " + RESOURCE);
            return parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
