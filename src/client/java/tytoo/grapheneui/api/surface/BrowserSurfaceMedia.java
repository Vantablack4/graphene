package tytoo.grapheneui.api.surface;

import java.util.Objects;
import java.util.Set;

/**
 * The CSS media features a surface's page sees. Graphene pins them through Chromium's emulation before the page's
 * first script runs, so the player's operating system settings (dark mode, high contrast, reduced motion, a touch
 * screen) never change how a page looks. Pages read them with ordinary media queries, {@code matchMedia} and
 * {@code light-dark()}.
 *
 * @param colorScheme   {@code prefers-color-scheme}: {@code light} or {@code dark}
 * @param reducedMotion {@code prefers-reduced-motion}: {@code no-preference} or {@code reduce}
 * @param forcedColors  {@code forced-colors}: {@code none} or {@code active}
 * @param contrast      {@code prefers-contrast}: {@code no-preference}, {@code more}, {@code less} or {@code custom}
 * @param pointer       {@code pointer}: {@code fine}, {@code coarse} or {@code none}
 * @param hover         {@code hover}: {@code hover} or {@code none}
 */
public record BrowserSurfaceMedia(
        String colorScheme,
        String reducedMotion,
        String forcedColors,
        String contrast,
        String pointer,
        String hover
) {
    private static final BrowserSurfaceMedia DEFAULTS = new BrowserSurfaceMedia(
            "light",
            "no-preference",
            "none",
            "no-preference",
            "fine",
            "hover"
    );

    public BrowserSurfaceMedia {
        colorScheme = require(colorScheme, "colorScheme", Set.of("light", "dark"));
        reducedMotion = require(reducedMotion, "reducedMotion", Set.of("no-preference", "reduce"));
        forcedColors = require(forcedColors, "forcedColors", Set.of("none", "active"));
        contrast = require(contrast, "contrast", Set.of("no-preference", "more", "less", "custom"));
        pointer = require(pointer, "pointer", Set.of("fine", "coarse", "none"));
        hover = require(hover, "hover", Set.of("hover", "none"));
    }

    /**
     * Light colours, motion allowed, no forced colours, no contrast preference, a fine pointer that can hover.
     */
    public static BrowserSurfaceMedia defaults() {
        return DEFAULTS;
    }

    public BrowserSurfaceMedia withColorScheme(String value) {
        return new BrowserSurfaceMedia(value, reducedMotion, forcedColors, contrast, pointer, hover);
    }

    public BrowserSurfaceMedia withReducedMotion(String value) {
        return new BrowserSurfaceMedia(colorScheme, value, forcedColors, contrast, pointer, hover);
    }

    public BrowserSurfaceMedia withForcedColors(String value) {
        return new BrowserSurfaceMedia(colorScheme, reducedMotion, value, contrast, pointer, hover);
    }

    public BrowserSurfaceMedia withContrast(String value) {
        return new BrowserSurfaceMedia(colorScheme, reducedMotion, forcedColors, value, pointer, hover);
    }

    public BrowserSurfaceMedia withPointer(String value) {
        return new BrowserSurfaceMedia(colorScheme, reducedMotion, forcedColors, contrast, value, hover);
    }

    public BrowserSurfaceMedia withHover(String value) {
        return new BrowserSurfaceMedia(colorScheme, reducedMotion, forcedColors, contrast, pointer, value);
    }

    private static String require(String value, String name, Set<String> allowed) {
        Objects.requireNonNull(value, name);
        if (!allowed.contains(value)) {
            throw new IllegalArgumentException(name + " must be one of " + allowed + ", got " + value);
        }

        return value;
    }
}
