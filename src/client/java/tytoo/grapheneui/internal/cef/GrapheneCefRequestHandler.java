package tytoo.grapheneui.internal.cef;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefRequestHandlerAdapter;
import org.cef.handler.CefResourceHandler;
import org.cef.handler.CefResourceRequestHandler;
import org.cef.handler.CefResourceRequestHandlerAdapter;
import org.cef.misc.BoolRef;
import org.cef.network.CefRequest;
import org.cef.handler.CefRequestHandler;
import tytoo.grapheneui.internal.bridge.GrapheneBridgeRuntime;
import tytoo.grapheneui.internal.browser.GrapheneBrowserPolicy;
import tytoo.grapheneui.internal.bundle.GrapheneBundleBrowsers;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;
import tytoo.grapheneui.internal.mc.McClient;
import tytoo.grapheneui.internal.url.GrapheneBundledPages;

import java.util.Objects;

final class GrapheneCefRequestHandler extends CefRequestHandlerAdapter {
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneCefRequestHandler.class);

    private final GrapheneBundledPages bundledPages;
    private final GrapheneBridgeRuntime bridgeRuntime;

    GrapheneCefRequestHandler() {
        this(GrapheneBundledPages.empty());
    }

    GrapheneCefRequestHandler(GrapheneBundledPages bundledPages) {
        this(bundledPages, null);
    }

    GrapheneCefRequestHandler(GrapheneBundledPages bundledPages, GrapheneBridgeRuntime bridgeRuntime) {
        this.bundledPages = Objects.requireNonNull(bundledPages, "bundledPages");
        this.bridgeRuntime = bridgeRuntime;
    }

    @Override
    public void onRenderProcessTerminated(CefBrowser browser, CefRequestHandler.TerminationStatus status, int errorCode, String errorString) {
        DEBUG_LOGGER.debug("Render process terminated status={} code={} message={}", status, errorCode, errorString);
        if (bridgeRuntime != null && browser != null) {
            bridgeRuntime.onRenderProcessTerminated(browser);
        }
    }

    static boolean redirectsTabOpenIntoBrowser(boolean fromMainFrame, String targetUrl) {
        return fromMainFrame && targetUrl != null && !targetUrl.isBlank();
    }

    @Override
    public boolean onBeforeBrowse(CefBrowser browser, CefFrame frame, CefRequest request, boolean userGesture, boolean isRedirect) {
        if (GrapheneBrowserPolicy.of(browser).serverBundle()) {
            return GrapheneBundleBrowsers.onBeforeBrowse(browser, frame, request, isRedirect);
        }

        return super.onBeforeBrowse(browser, frame, request, userGesture, isRedirect);
    }

    @Override
    public boolean onOpenURLFromTab(CefBrowser browser, CefFrame frame, String targetUrl, boolean userGesture) {
        if (GrapheneBrowserPolicy.of(browser).serverBundle()) {
            return GrapheneBundleBrowsers.onOpenURLFromTab();
        }

        if (browser == null || !redirectsTabOpenIntoBrowser(frame != null && frame.isMain(), targetUrl)) {
            DEBUG_LOGGER.debug("Blocked tab-open navigation targetUrl={} userGesture={}", targetUrl, userGesture);
            return true;
        }

        McClient.runOnMainThread(() -> browser.loadURL(targetUrl));
        DEBUG_LOGGER.debug("Redirected tab-open navigation into current browser targetUrl={} userGesture={}", targetUrl, userGesture);
        return true;
    }

    @Override
    public CefResourceRequestHandler getResourceRequestHandler(
            CefBrowser browser,
            CefFrame frame,
            CefRequest request,
            boolean isNavigation,
            boolean isDownload,
            String requestInitiator,
            BoolRef disableDefaultHandling
    ) {
        if (GrapheneBrowserPolicy.of(browser).serverBundle()) {
            return GrapheneBundleBrowsers.resourceRequestHandler(browser, request, disableDefaultHandling);
        }

        if (request == null) {
            return null;
        }

        GrapheneBundledPages.Resolution resolution = bundledPages.resolve(request.getURL());
        boolean httpServerPage = GrapheneBridgeBootstrap.isHttpServerUrl(request.getURL());
        if (GrapheneBridgeBootstrap.isBootstrapRequest(request.getURL())
                && (httpServerPage || GrapheneBridgeBootstrap.isOwnedHost(request.getURL()))) {
            return new BootstrapRequestHandler();
        }

        if (!resolution.owned()) {
            String token = httpServerPage ? GrapheneBridgeBootstrap.tokenFor(browser, frame, request) : null;
            return token == null ? null : new HttpServerPageRequestHandler(token);
        }

        String bootstrapScriptTag = resolution.upstreamUrl() == null && !resolution.refused()
                ? GrapheneBridgeBootstrap.scriptTagFor(browser, frame, request)
                : null;
        DEBUG_LOGGER.debug(
                "Answering request on a Graphene-owned origin url={} resource={} upstream={}",
                request.getURL(),
                resolution.resourcePath(),
                resolution.upstreamUrl()
        );
        return new BundledPageRequestHandler(resolution, bootstrapScriptTag);
    }

    static CefResourceHandler bundledResponse(GrapheneBundledPages.Resolution resolution) {
        return bundledResponse(resolution, null);
    }

    static CefResourceHandler bundledResponse(GrapheneBundledPages.Resolution resolution, String bootstrapScriptTag) {
        if (resolution.upstreamUrl() != null) {
            return new GrapheneProxiedAssetHandler(resolution.upstreamUrl());
        }

        return resolution.refused()
                ? GrapheneClasspathSchemeHandlerFactory.refusedResource()
                : GrapheneClasspathSchemeHandlerFactory.bundledResource(resolution.resourcePath(), bootstrapScriptTag);
    }

    private static final class BundledPageRequestHandler extends CefResourceRequestHandlerAdapter {
        private final GrapheneBundledPages.Resolution resolution;
        private final String bootstrapScriptTag;

        private BundledPageRequestHandler(GrapheneBundledPages.Resolution resolution, String bootstrapScriptTag) {
            this.resolution = resolution;
            this.bootstrapScriptTag = bootstrapScriptTag;
        }

        @Override
        public CefResourceHandler getResourceHandler(CefBrowser browser, CefFrame frame, CefRequest request) {
            return bundledResponse(resolution, bootstrapScriptTag);
        }
    }

    /**
     * Lets the request go to Graphene's local HTTP server, with the token for the page's bootstrap script.
     */
    private static final class HttpServerPageRequestHandler extends CefResourceRequestHandlerAdapter {
        private final String bootstrapToken;

        private HttpServerPageRequestHandler(String bootstrapToken) {
            this.bootstrapToken = bootstrapToken;
        }

        @Override
        public boolean onBeforeResourceLoad(CefBrowser browser, CefFrame frame, CefRequest request) {
            if (request != null) {
                request.setHeaderByName(GrapheneBridgeBootstrap.TOKEN_HEADER, bootstrapToken, true);
            }
            return false;
        }
    }

    private static final class BootstrapRequestHandler extends CefResourceRequestHandlerAdapter {
        @Override
        public CefResourceHandler getResourceHandler(CefBrowser browser, CefFrame frame, CefRequest request) {
            return GrapheneBridgeBootstrap.bootstrapResource(browser, request == null ? null : request.getURL());
        }
    }
}
