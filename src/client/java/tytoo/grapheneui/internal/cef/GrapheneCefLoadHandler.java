package tytoo.grapheneui.internal.cef;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefLoadHandler;
import org.cef.handler.CefLoadHandlerAdapter;
import org.cef.network.CefRequest;
import tytoo.grapheneui.internal.bridge.GrapheneBridgeRuntime;
import tytoo.grapheneui.internal.browser.GrapheneOpenTrace;
import tytoo.grapheneui.internal.event.GrapheneLoadEventBus;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;
import tytoo.grapheneui.internal.mc.McClient;

import java.util.Objects;

final class GrapheneCefLoadHandler extends CefLoadHandlerAdapter {
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneCefLoadHandler.class);

    private final GrapheneLoadEventBus loadEventBus;
    private final GrapheneBridgeRuntime bridgeRuntime;

    GrapheneCefLoadHandler(GrapheneLoadEventBus loadEventBus, GrapheneBridgeRuntime bridgeRuntime) {
        this.loadEventBus = Objects.requireNonNull(loadEventBus, "loadEventBus");
        this.bridgeRuntime = Objects.requireNonNull(bridgeRuntime, "bridgeRuntime");
    }

    private static boolean isMainFrame(CefFrame frame) {
        return frame == null || frame.isMain();
    }

    private static String frameUrl(CefBrowser browser, CefFrame frame) {
        try {
            return frame != null ? frame.getURL() : browser.getURL();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static int browserIdentifier(CefBrowser browser) {
        try {
            return browser.getIdentifier();
        } catch (RuntimeException ignored) {
            return -1;
        }
    }

    private static void traceMainFrame(CefBrowser browser, CefFrame frame, String name) {
        if (GrapheneOpenTrace.isActive() && isMainFrame(frame)) {
            GrapheneOpenTrace.mark(browser, name, frame == null ? "" : frame.getURL());
        }
    }

    @Override
    public void onLoadingStateChange(CefBrowser browser, boolean isLoading, boolean canGoBack, boolean canGoForward) {
        DEBUG_LOGGER.debug(
                "CEF loading state changed browserId={} isLoading={} canGoBack={} canGoForward={}",
                browserIdentifier(browser),
                isLoading,
                canGoBack,
                canGoForward
        );

        McClient.runOnMainThread(() ->
                loadEventBus.onLoadingStateChange(browser, isLoading, canGoBack, canGoForward)
        );
    }

    @Override
    public void onLoadStart(CefBrowser browser, CefFrame frame, CefRequest.TransitionType transitionType) {
        DEBUG_LOGGER.debug(
                "CEF load start browserId={} mainFrame={} transitionType={}",
                browserIdentifier(browser),
                isMainFrame(frame),
                transitionType
        );
        traceMainFrame(browser, frame, "load.start.cef");
        if (isMainFrame(frame)) {
            // The commit is where the bridge's per-document contract starts; it runs here, on the CEF thread, so the
            // installer reaches the new document before anything on the render thread could talk to it.
            bridgeRuntime.onMainFrameCommit(browser, frameUrl(browser, frame));
        }

        CefFrame loadedFrame = GrapheneLoadedFrame.of(browser, frame);
        McClient.runOnMainThread(() -> {
            traceMainFrame(browser, loadedFrame, "load.start.main");
            loadEventBus.onLoadStart(browser, loadedFrame, transitionType);
        });
    }

    @Override
    public void onLoadEnd(CefBrowser browser, CefFrame frame, int httpStatusCode) {
        DEBUG_LOGGER.debug(
                "CEF load end browserId={} mainFrame={} status={}",
                browserIdentifier(browser),
                isMainFrame(frame),
                httpStatusCode
        );
        traceMainFrame(browser, frame, "load.end.cef");
        if (isMainFrame(frame)) {
            bridgeRuntime.onMainFrameLoadEnd(browser);
        }

        CefFrame loadedFrame = GrapheneLoadedFrame.of(browser, frame);
        McClient.runOnMainThread(() -> {
            traceMainFrame(browser, loadedFrame, "load.end.main");
            loadEventBus.onLoadEnd(browser, loadedFrame, httpStatusCode);
        });
    }

    @Override
    public void onLoadError(CefBrowser browser, CefFrame frame, CefLoadHandler.ErrorCode errorCode, String errorText, String failedUrl) {
        DEBUG_LOGGER.debug(
                "CEF load error browserId={} mainFrame={} code={} failedUrl={} message={}",
                browserIdentifier(browser),
                isMainFrame(frame),
                errorCode,
                failedUrl,
                errorText
        );

        CefFrame loadedFrame = GrapheneLoadedFrame.of(browser, frame);
        McClient.runOnMainThread(() ->
                loadEventBus.onLoadError(browser, loadedFrame, errorCode, errorText, failedUrl)
        );
    }
}
