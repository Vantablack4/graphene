package tytoo.grapheneui.server.bundle;

/**
 * Receives the page's actions on the server thread. {@code json} is a JSON object of at most 8 KiB of UTF-8, already
 * parsed once to check it; it comes from the client, so validate every field before acting on it.
 */
@FunctionalInterface
public interface GrapheneBundleActionHandler {
    void onAction(GrapheneBundleSession session, String json);
}
