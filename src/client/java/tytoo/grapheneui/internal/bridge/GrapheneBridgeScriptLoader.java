package tytoo.grapheneui.internal.bridge;

import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Builds the page-side scripts: bridge.js runs as the body of a function that receives the install record and the
 * surface-state apply function; native-slots.js, mouse.js and pixel-text.js each run in their own function, so running the whole
 * set again in one document is harmless.
 */
final class GrapheneBridgeScriptLoader {
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneBridgeScriptLoader.class);

    private static final String BRIDGE_SCRIPT = load("assets/graphene-ui/bridge/bridge.js");
    private static final String NATIVE_SLOTS_SCRIPT = load("assets/graphene-ui/bridge/native-slots.js");
    private static final String MOUSE_SCRIPT = load("assets/graphene-ui/bridge/mouse.js");
    private static final String PIXEL_TEXT_SCRIPT = load("assets/graphene-ui/bridge/pixel-text.js");

    private GrapheneBridgeScriptLoader() {
    }

    /**
     * The scripts with {@code installJson} as the install record (a JSON object literal) and {@code applySurfaceSource}
     * (a JavaScript function expression) as the surface-state apply function.
     */
    static String bundle(String installJson, String applySurfaceSource) {
        StringBuilder builder = new StringBuilder(BRIDGE_SCRIPT.length() + NATIVE_SLOTS_SCRIPT.length() + MOUSE_SCRIPT.length()
                + PIXEL_TEXT_SCRIPT.length() + 512);
        builder.append("(function (__grapheneInstall, __grapheneApplySurface) {\n")
                .append(BRIDGE_SCRIPT)
                .append("\n})(")
                .append(installJson)
                .append(", ")
                .append(applySurfaceSource == null ? "null" : applySurfaceSource)
                .append(");\n")
                .append("(function () {\n")
                .append(NATIVE_SLOTS_SCRIPT)
                .append("\n})();\n")
                .append("(function () {\n")
                .append(MOUSE_SCRIPT)
                .append("\n})();\n")
                .append("(function () {\n")
                .append(PIXEL_TEXT_SCRIPT)
                .append("\n})();\n");
        return builder.toString();
    }

    private static String load(String scriptResourcePath) {
        ClassLoader classLoader = GrapheneBridgeScriptLoader.class.getClassLoader();
        try (InputStream inputStream = classLoader.getResourceAsStream(scriptResourcePath)) {
            if (inputStream == null) {
                throw new IllegalStateException("Missing bridge script resource: " + scriptResourcePath);
            }

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            DEBUG_LOGGER.debug("Failed to read bridge script resource {}", scriptResourcePath, exception);
            throw new IllegalStateException("Failed to read bridge script resource: " + scriptResourcePath, exception);
        }
    }
}
