package tytoo.grapheneui.internal.surface;

import com.google.gson.JsonObject;

/**
 * The game settings a page may adapt to, sent in every surface state snapshot and resync as {@code env}.
 */
public final class GrapheneEnvironment {
    private GrapheneEnvironment() {
    }

    /**
     * The current environment. Called on the render thread.
     */
    public static JsonObject current() {
        return new JsonObject();
    }
}
