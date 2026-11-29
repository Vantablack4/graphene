package tytoo.grapheneui.internal.bundle;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.cef.browser.CefRequestContext;
import tytoo.grapheneui.api.bridge.GrapheneBridge;
import tytoo.grapheneui.api.bridge.GrapheneBridgeSubscription;
import tytoo.grapheneui.api.surface.BrowserSurface;
import tytoo.grapheneui.api.widget.GrapheneWebViewWidget;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Full-screen page for one server bundle session. The browser is a server bundle surface (fail-closed policy) in its
 * own ephemeral request context, released when the screen goes away.
 * <p>
 * Page protocol, all JSON:
 * <ul>
 *     <li>{@code graphene:open}: request (any payload) answers {@code {"session","data"}}; the same is emitted once
 *     when the bridge is ready. The page must then send {@code {"type":"initialized","session":<id>}} on
 *     {@code graphene:open} (event or request) before the deadline.</li>
 *     <li>{@code graphene:event}: server events, emitted as the server sent them.</li>
 *     <li>{@code graphene:action}: page to server, a JSON object of at most 8 KiB (event or request).</li>
 *     <li>{@code graphene:close}: the page asks to close.</li>
 * </ul>
 */
final class GrapheneBundleScreen extends Screen {
    static final String OPEN_CHANNEL = "graphene:open";
    static final String EVENT_CHANNEL = "graphene:event";
    static final String ACTION_CHANNEL = "graphene:action";
    static final String CLOSE_CHANNEL = "graphene:close";

    private final GrapheneBundleClient.ClientSession session;
    private final List<GrapheneBridgeSubscription> subscriptions = new ArrayList<>();
    private CefRequestContext requestContext;
    private BrowserSurface surface;
    private GrapheneWebViewWidget webView;
    private boolean released;

    GrapheneBundleScreen(GrapheneBundleClient.ClientSession session) {
        super(Component.empty());
        this.session = session;
    }

    @Override
    protected void init() {
        clearWidgets();
        if (released) {
            return;
        }
        if (webView == null) {
            try {
                createPage();
            } catch (RuntimeException exception) {
                release();
                GrapheneBundleClient.onScreenFailed(session, this, exception);
                return;
            }
        } else {
            webView.setPosition(0, 0);
            webView.setSize(Math.max(1, width), Math.max(1, height));
        }
        addRenderableWidget(webView);
    }

    private void createPage() {
        requestContext = GrapheneBundleBrowsers.createContext(session.mount);
        surface = BrowserSurface.builder()
                .url(session.mount.entryUrl())
                .serverBundle()
                .requestContext(requestContext)
                .surfaceSize(Math.max(1, width), Math.max(1, height))
                .build();
        GrapheneBundleEntityHandles.open(surface.nativeSlots());
        GrapheneBundleEntityHandles.add(surface.nativeSlots(), session.handles);
        webView = new GrapheneWebViewWidget(this, 0, 0, Math.max(1, width), Math.max(1, height), Component.empty(), surface);
        bindBridge(surface.bridge());
        session.attach(this);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        release();
        GrapheneBundleClient.onScreenRemoved(session);
        super.removed();
    }

    void emitEvent(String json) {
        if (surface != null && !released) {
            surface.bridge().emit(EVENT_CHANNEL, json);
        }
    }

    void addHandles(java.util.Map<String, java.util.UUID> handles) {
        if (surface != null && !released) {
            GrapheneBundleEntityHandles.add(surface.nativeSlots(), handles);
        }
    }

    private void bindBridge(GrapheneBridge bridge) {
        subscriptions.add(bridge.onReady(() -> bridge.emit(OPEN_CHANNEL, openPayload())));
        subscriptions.add(bridge.onEvent(OPEN_CHANNEL, (channel, payload) -> onOpenMessage(payload)));
        subscriptions.add(bridge.onRequest(OPEN_CHANNEL, (channel, payload) -> {
            if (onOpenMessage(payload)) {
                return CompletableFuture.completedFuture("{\"ok\":true}");
            }
            return CompletableFuture.completedFuture(openPayload());
        }));
        subscriptions.add(bridge.onEvent(ACTION_CHANNEL, (channel, payload) -> GrapheneBundleClient.onPageAction(session, payload)));
        subscriptions.add(bridge.onRequest(ACTION_CHANNEL, (channel, payload) -> CompletableFuture.completedFuture(
                GrapheneBundleClient.onPageAction(session, payload) ? "{\"ok\":true}" : "{\"ok\":false}"
        )));
        subscriptions.add(bridge.onEvent(CLOSE_CHANNEL, (channel, payload) -> requestClose()));
        subscriptions.add(bridge.onRequest(CLOSE_CHANNEL, (channel, payload) -> {
            requestClose();
            return CompletableFuture.completedFuture("{\"ok\":true}");
        }));
    }

    /** Handles an {@code initialized} confirmation; returns whether the payload was one. */
    private boolean onOpenMessage(String payload) {
        try {
            JsonElement element = payload == null ? null : JsonParser.parseString(payload);
            if (element == null || !element.isJsonObject()) {
                return false;
            }
            JsonObject object = element.getAsJsonObject();
            JsonElement type = object.get("type");
            if (type == null || !type.isJsonPrimitive() || !"initialized".equals(type.getAsString())) {
                return false;
            }
            JsonElement sessionId = object.get("session");
            boolean matches = sessionId != null && sessionId.isJsonPrimitive() && session.sessionId.equals(sessionId.getAsString());
            if (matches) {
                GrapheneBundleClient.onPageInitialized(session);
            }
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private String openPayload() {
        JsonObject payload = new JsonObject();
        payload.addProperty("session", session.sessionId);
        JsonElement data;
        try {
            data = session.dataJson == null ? new JsonObject() : JsonParser.parseString(session.dataJson);
        } catch (RuntimeException exception) {
            data = new JsonObject();
        }
        payload.add("data", data);
        return payload.toString();
    }

    private void requestClose() {
        tytoo.grapheneui.internal.mc.McClient.runOnMainThread(() -> {
            if (tytoo.grapheneui.internal.mc.McClient.currentScreen() == this) {
                onClose();
            }
        });
    }

    private void release() {
        if (released) {
            return;
        }
        released = true;
        subscriptions.forEach(GrapheneBridgeSubscription::unsubscribe);
        subscriptions.clear();
        if (surface != null) {
            GrapheneBundleEntityHandles.close(surface.nativeSlots());
        }
        if (webView != null) {
            webView.close();
            webView = null;
        }
        if (surface != null) {
            surface.close();
            surface = null;
        }
        GrapheneBundleBrowsers.release(requestContext);
        requestContext = null;
    }
}
