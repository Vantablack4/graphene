package tytoo.grapheneui.internal.bridge;

import org.cef.browser.CefBrowser;
import org.cef.callback.CefQueryCallback;
import tytoo.grapheneui.api.bridge.GrapheneBridge;
import tytoo.grapheneui.internal.browser.GrapheneBrowser;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;

import java.util.*;

public final class GrapheneBridgeRuntime {
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneBridgeRuntime.class);

    private static final String BROWSER_NAME = "browser";
    private static final int MIN_BROWSER_IDENTIFIER = 1;

    private final Object lock = new Object();
    private final GrapheneBridgeOptions options;
    private final Map<CefBrowser, GrapheneBridgeEndpoint> endpointsByBrowser = new IdentityHashMap<>();
    private final Map<Integer, GrapheneBridgeEndpoint> endpointsByBrowserId = new HashMap<>();

    public GrapheneBridgeRuntime() {
        this(GrapheneBridgeOptions.defaults());
    }

    public GrapheneBridgeRuntime(GrapheneBridgeOptions options) {
        this.options = Objects.requireNonNull(options, "options");
    }

    private static int browserIdentifier(CefBrowser browser) {
        try {
            return browser.getIdentifier();
        } catch (RuntimeException ignored) {
            return -1;
        }
    }

    public GrapheneBridgeEndpoint createEndpoint() {
        return new GrapheneBridgeEndpoint(options);
    }

    public GrapheneBridge attach(GrapheneBrowser browser) {
        Objects.requireNonNull(browser, BROWSER_NAME);
        return attach(browser, new GrapheneBridgeEndpoint(browser, options));
    }

    public GrapheneBridgeEndpoint attach(GrapheneBrowser browser, GrapheneBridgeEndpoint newEndpoint) {
        Objects.requireNonNull(browser, BROWSER_NAME);
        Objects.requireNonNull(newEndpoint, "endpoint");
        newEndpoint.bindBrowser(browser);
        if (newEndpoint.isClosed()) {
            return newEndpoint;
        }

        GrapheneBridgeEndpoint previousEndpoint;
        synchronized (lock) {
            previousEndpoint = endpointsByBrowser.put(browser, newEndpoint);
            if (previousEndpoint == newEndpoint) {
                previousEndpoint = null;
            }
            if (previousEndpoint != null) {
                removeEndpointMappingsLocked(previousEndpoint);
            }
            cacheEndpointByIdentifierLocked(browser, newEndpoint);

            DEBUG_LOGGER.debug(
                    "Attached bridge endpoint browserId={} replaced={} trackedBrowsers={}",
                    browserIdentifier(browser),
                    previousEndpoint != null,
                    endpointsByBrowser.size()
            );
        }

        if (previousEndpoint != null) {
            previousEndpoint.close();
        }

        return newEndpoint;
    }

    public void detach(CefBrowser browser) {
        Objects.requireNonNull(browser, BROWSER_NAME);

        GrapheneBridgeEndpoint endpoint;
        synchronized (lock) {
            endpoint = endpointLocked(browser);
            if (endpoint != null) {
                removeEndpointMappingsLocked(endpoint);
            }

            DEBUG_LOGGER.debug(
                    "Detaching bridge endpoint browserId={} found={} trackedBrowsers={}",
                    browserIdentifier(browser),
                    endpoint != null,
                    endpointsByBrowser.size()
            );
        }

        if (endpoint != null) {
            endpoint.close();
        }
    }

    /**
     * The main frame committed {@code url}. Runs on the CEF UI thread.
     */
    public void onMainFrameCommit(CefBrowser browser, String url) {
        GrapheneBridgeEndpoint endpoint = endpoint(browser);
        if (endpoint != null) {
            endpoint.onMainFrameCommit(url);
        }
    }

    /**
     * The main frame finished loading. Runs on the CEF UI thread.
     */
    public void onMainFrameLoadEnd(CefBrowser browser) {
        GrapheneBridgeEndpoint endpoint = endpoint(browser);
        if (endpoint != null) {
            endpoint.onMainFrameLoadEnd();
        }
    }

    /**
     * The browser's renderer terminated. Runs on the CEF UI thread.
     */
    public void onRenderProcessTerminated(CefBrowser browser) {
        GrapheneBridgeEndpoint endpoint = endpoint(browser);
        if (endpoint != null) {
            endpoint.onRenderProcessTerminated();
        }
    }

    public void onNavigationRequested(CefBrowser browser) {
        GrapheneBridgeEndpoint endpoint = endpoint(browser);
        if (endpoint != null) {
            endpoint.onNavigationRequested();
        }
    }

    /**
     * The endpoint bound to {@code browser}, or {@code null}.
     */
    public GrapheneBridgeEndpoint endpointFor(CefBrowser browser) {
        return browser == null ? null : endpoint(browser);
    }

    public void ensureBootstrap(CefBrowser browser) {
        GrapheneBridgeEndpoint endpoint = endpoint(browser);
        if (endpoint == null) {
            return;
        }

        endpoint.tryBootstrapFallback();
        DEBUG_LOGGER.debug("Bridge ensureBootstrap browserId={}", browserIdentifier(browser));
    }

    public boolean onQuery(CefBrowser browser, boolean mainFrame, String frameUrl, String request, CefQueryCallback callback) {
        GrapheneBridgeEndpoint endpoint = endpoint(browser);
        if (endpoint == null) {
            DEBUG_LOGGER.debug("Bridge query ignored because endpoint is missing browserId={}", browserIdentifier(browser));
            return false;
        }

        boolean handled = endpoint.handleQuery(request, callback, mainFrame, frameUrl);
        DEBUG_LOGGER.debugIfEnabled(logger -> {
            int requestSize = request == null ? 0 : request.length();
            logger.debug(
                    "Bridge query routed browserId={} requestSize={} handled={}",
                    browserIdentifier(browser),
                    requestSize,
                    handled
            );
        });

        return handled;
    }

    /**
     * @param browser {@code null} when CEF cancels the query of a browser that is already gone
     */
    public void onQueryCanceled(CefBrowser browser) {
        GrapheneBridgeEndpoint endpoint = endpointFor(browser);
        if (endpoint != null) {
            endpoint.onQueryCanceled();
            DEBUG_LOGGER.debug("Bridge query canceled browserId={}", browserIdentifier(browser));
        }
    }

    public void shutdown() {
        List<GrapheneBridgeEndpoint> endpoints;
        synchronized (lock) {
            endpoints = new ArrayList<>(endpointsByBrowser.values());
            endpointsByBrowser.clear();
            endpointsByBrowserId.clear();

            DEBUG_LOGGER.debug("Shutting down bridge runtime endpointCount={}", endpoints.size());
        }

        for (GrapheneBridgeEndpoint endpoint : endpoints) {
            endpoint.close();
        }
    }

    private GrapheneBridgeEndpoint endpoint(CefBrowser browser) {
        Objects.requireNonNull(browser, BROWSER_NAME);

        synchronized (lock) {
            return endpointLocked(browser);
        }
    }

    private GrapheneBridgeEndpoint endpointLocked(CefBrowser browser) {
        GrapheneBridgeEndpoint endpoint = endpointsByBrowser.get(browser);
        if (endpoint != null) {
            cacheEndpointByIdentifierLocked(browser, endpoint);
            return endpoint;
        }

        int browserIdentifier = browserIdentifier(browser);
        if (browserIdentifier < MIN_BROWSER_IDENTIFIER) {
            return null;
        }

        endpoint = endpointsByBrowserId.get(browserIdentifier);
        if (endpoint != null) {
            return endpoint;
        }

        for (Map.Entry<CefBrowser, GrapheneBridgeEndpoint> entry : endpointsByBrowser.entrySet()) {
            if (browserIdentifier(entry.getKey()) != browserIdentifier) {
                continue;
            }

            GrapheneBridgeEndpoint matchedEndpoint = entry.getValue();
            endpointsByBrowserId.put(browserIdentifier, matchedEndpoint);
            return matchedEndpoint;
        }

        return null;
    }

    private void cacheEndpointByIdentifierLocked(CefBrowser browser, GrapheneBridgeEndpoint endpoint) {
        int browserIdentifier = browserIdentifier(browser);
        if (browserIdentifier >= MIN_BROWSER_IDENTIFIER) {
            endpointsByBrowserId.put(browserIdentifier, endpoint);
        }
    }

    private void removeEndpointMappingsLocked(GrapheneBridgeEndpoint endpoint) {
        endpointsByBrowser.values().removeIf(existingEndpoint -> existingEndpoint == endpoint);
        endpointsByBrowserId.values().removeIf(existingEndpoint -> existingEndpoint == endpoint);
    }
}
