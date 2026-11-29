package tytoo.grapheneui.internal.browser;

import org.cef.browser.CefBrowser;
import tytoo.grapheneui.api.surface.BrowserSurfaceDownloads;

import java.util.Objects;

/**
 * What one browser's page may do. CEF's handlers are shared by every browser of a client, so each handler looks the
 * calling browser's policy up here.
 *
 * @param dialogsAllowed whether JavaScript dialogs and file pickers may open
 * @param downloads      which downloads may start
 * @param serverBundle   whether the browser shows a signed server bundle, which fails closed everywhere
 */
public record GrapheneBrowserPolicy(boolean dialogsAllowed, BrowserSurfaceDownloads downloads, boolean serverBundle) {
    public static final GrapheneBrowserPolicy DEFAULT = new GrapheneBrowserPolicy(false, BrowserSurfaceDownloads.OWNED_ORIGINS, false);
    public static final GrapheneBrowserPolicy SERVER_BUNDLE = new GrapheneBrowserPolicy(false, BrowserSurfaceDownloads.NONE, true);

    public GrapheneBrowserPolicy {
        Objects.requireNonNull(downloads, "downloads");
    }

    /**
     * The policy of {@code browser}. Browsers Graphene did not create (DevTools windows) get {@link #DEFAULT}.
     */
    public static GrapheneBrowserPolicy of(CefBrowser browser) {
        if (browser instanceof GrapheneBrowser grapheneBrowser) {
            return grapheneBrowser.policy();
        }

        return DEFAULT;
    }
}
