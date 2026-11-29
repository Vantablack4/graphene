package tytoo.grapheneui.internal.browser;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Objects;

public final class GraphenePageDefaults {
    private static final String TEXT_SELECTION_STYLE_ID = "graphene-default-text-selection";
    private static final String DISABLE_TEXT_SELECTION_SCRIPT = """
            (() => {
                const styleId = "%s";
                if (document.getElementById(styleId)) {
                    return;
                }

                const style = document.createElement("style");
                style.id = styleId;
                style.textContent = `
                    :where(html, body, body *) {
                        -webkit-user-select: none;
                        user-select: none;
                    }

                    :where(input, textarea, [contenteditable]:not([contenteditable="false"]),
                           [contenteditable]:not([contenteditable="false"]) *) {
                        -webkit-user-select: text;
                        user-select: text;
                    }
                `;
                (document.head || document.documentElement).appendChild(style);
            })();
            """.formatted(TEXT_SELECTION_STYLE_ID);

    /**
     * Applies a surface state record {@code {rev, width, height, zoom, css, env}} to the page. The newest revision wins:
     * an older record never overwrites a newer one. With {@code css} the page gets the zoom, the size variables,
     * {@code data-graphene-surface} and a frozen {@code grapheneSurface}; {@code graphene:surface} fires when the size or
     * zoom changed, or when forced. {@code grapheneEnvironment} and {@code graphene:environment} follow the env record.
     */
    public static final String SURFACE_APPLY_FUNCTION = """
            function (state, force) {
                if (!state || typeof state !== "object" || typeof state.rev !== "number") {
                    return;
                }

                var slot = globalThis.__grapheneSurfaceState;
                var previous = slot && typeof slot === "object" && typeof slot.rev === "number" ? slot : null;
                if (previous && state.rev < previous.rev) {
                    return;
                }

                var next = {
                    rev: state.rev,
                    width: state.width,
                    height: state.height,
                    zoom: state.zoom,
                    css: state.css === true,
                    env: state.env && typeof state.env === "object" ? state.env : null,
                    applied: previous ? previous.applied : null,
                    appliedEnv: previous ? previous.appliedEnv : null
                };
                globalThis.__grapheneSurfaceState = next;

                if (next.css) {
                    var root = document.documentElement;
                    if (root) {
                        root.style.zoom = String(next.zoom);
                        root.style.setProperty("--graphene-surface-width", next.width + "px");
                        root.style.setProperty("--graphene-surface-height", next.height + "px");
                        root.setAttribute("data-graphene-surface", next.width + "x" + next.height);
                    }

                    var surface = Object.freeze({width: next.width, height: next.height, zoom: next.zoom, rev: next.rev});
                    globalThis.grapheneSurface = surface;
                    var key = next.width + "x" + next.height + "@" + next.zoom;
                    if (force === true || key !== next.applied) {
                        next.applied = key;
                        globalThis.dispatchEvent(new CustomEvent("graphene:surface", {detail: surface}));
                    }
                }

                if (next.env) {
                    var envKey = JSON.stringify(next.env);
                    if (envKey !== next.appliedEnv) {
                        next.appliedEnv = envKey;
                        var environment = Object.freeze(Object.assign({}, next.env));
                        globalThis.grapheneEnvironment = environment;
                        globalThis.dispatchEvent(new CustomEvent("graphene:environment", {detail: environment}));
                    }
                }
            }""";

    private static final String LITERAL_SURFACE_SCRIPT = """
            if (!globalThis.__grapheneSurfaceState) {
                var __grapheneCurrent = globalThis.grapheneSurface;
                if (!(__grapheneCurrent && typeof __grapheneCurrent.rev === "number" && __grapheneCurrent.rev >= %1$d)) {
                    var __grapheneRoot = document.documentElement;
                    if (__grapheneRoot) {
                        __grapheneRoot.style.zoom = "%4$s";
                        __grapheneRoot.style.setProperty("--graphene-surface-width", "%2$dpx");
                        __grapheneRoot.style.setProperty("--graphene-surface-height", "%3$dpx");
                        __grapheneRoot.setAttribute("data-graphene-surface", "%2$dx%3$d");
                    }

                    var __grapheneSurface = Object.freeze({width: %2$d, height: %3$d, zoom: %4$s, rev: %1$d});
                    globalThis.grapheneSurface = __grapheneSurface;
                    globalThis.dispatchEvent(new CustomEvent("graphene:surface", {detail: __grapheneSurface}));
                }
            }""";

    private GraphenePageDefaults() {
    }

    /**
     * The CSS-size part of a surface state record written straight into a page that has no bridge, or {@code null}
     * when the surface does not use CSS pixels. It never touches a page that has the bridge's state slot and never
     * goes back to an older revision.
     */
    public static String literalSurfaceScript(JsonObject state) {
        if (state == null || !isTrue(state.get("css"))) {
            return null;
        }

        long rev = number(state.get("rev"));
        long width = number(state.get("width"));
        long height = number(state.get("height"));
        double zoom = state.has("zoom") && state.get("zoom").isJsonPrimitive() ? state.get("zoom").getAsDouble() : 1.0D;
        if (!Double.isFinite(zoom) || zoom <= 0.0D) {
            zoom = 1.0D;
        }

        return LITERAL_SURFACE_SCRIPT.formatted(rev, width, height, Double.toString(zoom));
    }

    private static boolean isTrue(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean() && element.getAsBoolean();
    }

    private static long number(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return 0L;
        }

        return element.getAsLong();
    }

    public static void disableTextSelection(CefBrowser browser, CefFrame frame) {
        CefFrame targetFrame = frame == null ? browser.getMainFrame() : frame;
        if (targetFrame == null || !targetFrame.isValid()) {
            return;
        }

        String frameUrl = Objects.requireNonNullElse(targetFrame.getURL(), "about:blank");
        targetFrame.executeJavaScript(DISABLE_TEXT_SELECTION_SCRIPT, frameUrl, 0);
    }
}
