package tytoo.grapheneui.api.screen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import tytoo.grapheneui.api.bridge.GrapheneBridge;
import tytoo.grapheneui.api.bridge.GrapheneBridgeSubscription;
import tytoo.grapheneui.api.surface.BrowserSurface;
import tytoo.grapheneui.api.surface.BrowserSurfaceConfig;
import tytoo.grapheneui.api.surface.BrowserSurfaceHealth;
import tytoo.grapheneui.api.surface.BrowserSurfaceTextureFrame;
import tytoo.grapheneui.api.widget.GrapheneWebViewWidget;
import tytoo.grapheneui.internal.browser.GrapheneOpenTrace;
import tytoo.grapheneui.internal.screen.GraphenePageHandoff;
import tytoo.grapheneui.internal.screen.GraphenePageUnderlay;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * An optional base for a screen that is one full-screen page. It owns one {@link GrapheneWebViewWidget} and handles
 * what every page screen otherwise copies:
 *
 * <ul>
 *     <li>Lifecycle: the page is closed in {@link #removed()}, unless it is retained for a hand-off.</li>
 *     <li>Background: {@link GraphenePageBackground#VANILLA} or {@link GraphenePageBackground#NONE}, chosen
 *     explicitly; building a screen without a choice fails.</li>
 *     <li>Escape: the page declares its mode with the event {@value #ESCAPE_CHANNEL}
 *     ({@code {"mode": "close"}} or {@code {"mode": "page"}}). {@code close} (the default) closes the screen on
 *     Escape; {@code page} sends Escape to the page. A crashed, unresponsive or failed page always closes.</li>
 *     <li>Crash recovery: a page whose renderer crashed is reloaded once, and again only after it was ready
 *     since.</li>
 *     <li>Init payload: when one is given, it is emitted on {@value #INIT_CHANNEL} when the bridge is ready and
 *     answered on the request {@value #INIT_CHANNEL}.</li>
 *     <li>Hand-off: {@link #openWhenReady(Screen)} keeps this page on screen until the next screen's page is ready,
 *     then draws this page's last texture under the next one until it has painted.</li>
 *     <li>Text selection: allowed unless the config says otherwise.</li>
 *     <li>Guests: a page screen that answers {@link #acceptsGuest} with true is a host. A page screen opened while its
 *     host is on screen does not replace it: the host's page shows it in an iframe, and the two share one web view and
 *     one bridge. See {@link #enterHost(Minecraft, Screen)}.</li>
 * </ul>
 *
 * <p>Graphene ships no look: the page brings its own styles. Subclasses register bridge handlers in
 * {@link #configureBridge(GrapheneBridge)} and add other widgets in {@link #initPage()}.</p>
 */
public class GraphenePageScreen extends Screen {
    public static final String ESCAPE_CHANNEL = "graphene:escape";
    public static final String INIT_CHANNEL = "graphene:init";
    /**
     * To a host's page: {@code {"id": n, "url": "...", "title": "..."}} when a guest came, {@code {"id": 0}} when it
     * left. The page may also request it, after a reload.
     */
    public static final String GUEST_CHANNEL = "graphene:guest";
    /**
     * From a host's page: {@code {"id": n}}, the guest with that id is no longer shown.
     */
    public static final String GUEST_LEAVE_CHANNEL = "graphene:guest-leave";

    private final String url;
    private final BrowserSurfaceConfig config;
    private final String initPayload;
    private final GraphenePageBackground background;
    private final boolean pauses;
    private final List<GrapheneBridgeSubscription> bridgeSubscriptions = new ArrayList<>();
    private Screen parent;
    private GrapheneWebViewWidget webView;
    private BrowserSurface.Subscription healthSubscription;
    private EscapeMode escapeMode = EscapeMode.CLOSE;
    private boolean crashRecoveryArmed = true;
    private boolean retainedForHandoff;
    private GraphenePageHandoff pendingHandoff;
    private GraphenePageUnderlay underlay;
    private static int lastGuestId;
    private GraphenePageScreen host;
    private GraphenePageScreen guest;
    private int guestId;

    protected GraphenePageScreen(Builder builder) {
        super(Objects.requireNonNull(builder, "builder").title);
        builder.requireBackground();
        this.url = builder.url;
        this.background = builder.background;
        BrowserSurfaceConfig requestedConfig = builder.config != null ? builder.config : BrowserSurfaceConfig.defaults();
        this.config = requestedConfig.textSelectionSetting().isEmpty()
                ? requestedConfig.toBuilder().allowTextSelection(true).build()
                : requestedConfig;
        this.parent = builder.parent;
        this.initPayload = builder.initPayload;
        this.pauses = builder.pauses;
    }

    public static Builder builder(String url) {
        return new Builder(url);
    }

    /**
     * Opens {@code next} with a hand-off when the current screen is a page screen, otherwise at once.
     */
    public static void openWhenReady(Minecraft minecraft, Screen next) {
        Objects.requireNonNull(minecraft, "minecraft");
        if (enterHost(minecraft, next)) {
            return;
        }

        if (minecraft.screen instanceof GraphenePageScreen current) {
            current.openWhenReady(next);
            return;
        }

        minecraft.setScreen(next);
    }

    /**
     * Opens {@code next} in place of this screen without a blank frame. This page stays on screen while
     * {@code next} is built off screen; {@code next} goes up once its page is ready (bridge ready or first visible
     * content) or after 1.5 s, and this page's last texture is drawn under it until it has painted.
     *
     * <p>A page screen {@code next} whose parent is this screen closes to this screen's parent instead, so pages
     * that replace each other never stack. The hand-off is dropped (and {@code next} discarded) when this screen
     * leaves the screen first, the connection changes, or a newer hand-off begins.</p>
     */
    public void openWhenReady(Screen next) {
        Objects.requireNonNull(next, "next");
        if (enterHost(minecraft, next)) {
            return;
        }

        if (minecraft.screen != this || webView == null) {
            minecraft.setScreen(next);
            return;
        }

        if (next instanceof GraphenePageScreen nextPage && nextPage.parent == this) {
            nextPage.parent = parent;
        }

        GraphenePageHandoff handoff = GraphenePageHandoff.begin(minecraft, this, next, () -> completeHandoff(next));
        pendingHandoff = handoff.isDone() ? null : handoff;
    }

    /**
     * Makes {@code next} a guest of the screen on screen, when that one takes it. Client thread.
     * {@link Minecraft#setScreen} asks this first, so a mod's own opening code needs no change; only code that builds a
     * page screen off screen (a hand-off of its own) asks it before it begins.
     *
     * @return false when {@code next} has to be a screen of its own; nothing was done then
     */
    public static boolean enterHost(Minecraft minecraft, Screen next) {
        if (!(next instanceof GraphenePageScreen page) || page.webView != null
                || !(minecraft.screen instanceof GraphenePageScreen current) || current == page
                || current.webView == null || !current.acceptsGuest(page)) {
            return false;
        }

        current.admit(page);
        return true;
    }

    /**
     * The page of type {@code type} the player sees: the screen itself, or the guest in it; else {@code null}. Use it in
     * place of {@code minecraft.screen instanceof X}.
     */
    public static <T> T shown(Minecraft minecraft, Class<T> type) {
        Screen screen = minecraft.screen;
        if (screen instanceof GraphenePageScreen page && type.isInstance(page.guest)) {
            return type.cast(page.guest);
        }

        return type.isInstance(screen) ? type.cast(screen) : null;
    }

    /**
     * Whether the player sees this page, as the screen or as a guest in it. Use it in place of
     * {@code minecraft.screen == this}.
     */
    public boolean isOnScreen() {
        return minecraft.screen == (host != null ? host : this);
    }

    /**
     * Whether this page stands inside another page's window, which then draws the frame, the title and the cross.
     */
    public boolean isGuest() {
        return host != null;
    }

    /**
     * The guest this host shows now, or {@code null}.
     */
    public GraphenePageScreen guest() {
        return guest;
    }

    /**
     * Whether this page shows {@code page} inside its own window. A host's page listens on {@value #GUEST_CHANNEL}.
     */
    protected boolean acceptsGuest(GraphenePageScreen page) {
        return false;
    }

    private void admit(GraphenePageScreen page) {
        dismissGuest();
        lastGuestId = lastGuestId == Integer.MAX_VALUE ? 1 : lastGuestId + 1;
        guest = page;
        page.host = this;
        page.parent = null;
        page.guestId = lastGuestId;
        page.webView = webView;
        GrapheneBridge bridge = webView.bridge();
        if (page.initPayload != null) {
            page.track(bridge.onRequest(INIT_CHANNEL, (channel, payload) -> CompletableFuture.completedFuture(page.initPayload)));
        }

        page.configureBridge(bridge);
        page.initPage();
        bridge.emit(GUEST_CHANNEL, guestJson());
    }

    /**
     * Takes the guest out of this host; the host stays. The guest is {@link #removed()}, as a screen that was replaced.
     */
    public void dismissGuest() {
        GraphenePageScreen leaving = guest;
        if (leaving == null) {
            return;
        }

        guest = null;
        leaving.removed();
        if (webView != null && minecraft.screen == this) {
            webView.bridge().emit(GUEST_CHANNEL, guestJson());
        }
    }

    private String guestJson() {
        JsonObject json = new JsonObject();
        json.addProperty("id", guest == null ? 0 : guest.guestId);
        if (guest != null) {
            json.addProperty("url", guest.url);
            json.addProperty("title", guest.getTitle().getString());
        }

        return json.toString();
    }

    private void onGuestLeft(String payload) {
        minecraft.execute(() -> {
            try {
                JsonObject left = JsonParser.parseString(payload).getAsJsonObject();
                if (guest != null && left.get("id").getAsInt() == guest.guestId) {
                    dismissGuest();
                }
            } catch (RuntimeException ignored) {
                // Not a message a host's page sends; the guest stays.
            }
        });
    }

    private void completeHandoff(Screen next) {
        pendingHandoff = null;
        GrapheneWebViewWidget outgoing = webView;
        if (next instanceof GraphenePageScreen nextPage && outgoing != null) {
            BrowserSurfaceTextureFrame lastFrame;
            try {
                lastFrame = outgoing.getSurface().prepareTextureFrame();
            } catch (RuntimeException exception) {
                lastFrame = null;
            }

            retainedForHandoff = true;
            nextPage.setUnderlay(new GraphenePageUnderlay(outgoing, lastFrame));
        }

        minecraft.setScreen(next);
    }

    private void setUnderlay(GraphenePageUnderlay newUnderlay) {
        if (underlay != null) {
            underlay.close();
        }

        underlay = newUnderlay;
    }

    @Override
    protected void init() {
        clearWidgets();
        int pageWidth = Math.max(1, width);
        int pageHeight = Math.max(1, height);
        if (webView == null) {
            webView = new GrapheneWebViewWidget(this, 0, 0, pageWidth, pageHeight, Component.empty(), url, config);
            installPage(webView);
        } else {
            webView.setPosition(0, 0);
            webView.setSize(pageWidth, pageHeight);
        }

        addRenderableWidget(webView);
        webView.requestKeyboardFocus();
        initPage();
    }

    private void installPage(GrapheneWebViewWidget view) {
        escapeMode = EscapeMode.CLOSE;
        crashRecoveryArmed = true;
        GrapheneBridge bridge = view.bridge();
        track(bridge.onEvent(ESCAPE_CHANNEL, (channel, payload) -> escapeMode = EscapeMode.parse(payload, escapeMode)));
        track(bridge.onRequest(GUEST_CHANNEL, (channel, payload) -> {
            CompletableFuture<String> answer = new CompletableFuture<>();
            minecraft.execute(() -> answer.complete(guestJson()));
            return answer;
        }));
        track(bridge.onEvent(GUEST_LEAVE_CHANNEL, (channel, payload) -> onGuestLeft(payload)));
        if (initPayload != null) {
            track(bridge.onReady(() -> bridge.emit(INIT_CHANNEL, initPayload)));
            track(bridge.onRequest(INIT_CHANNEL, (channel, payload) -> CompletableFuture.completedFuture(initPayload)));
        }

        BrowserSurface surface = view.getSurface();
        healthSubscription = surface.subscribeHealth(health -> onHealthChanged(surface, health));
        configureBridge(bridge);
    }

    private void onHealthChanged(BrowserSurface surface, BrowserSurfaceHealth health) {
        if (health == BrowserSurfaceHealth.READY) {
            crashRecoveryArmed = true;
            return;
        }

        if (health == BrowserSurfaceHealth.CRASHED && crashRecoveryArmed) {
            crashRecoveryArmed = false;
            minecraft.execute(() -> {
                if (webView != null && webView.getSurface() == surface) {
                    surface.recoverFromCrash();
                }
            });
        }
    }

    /**
     * Called once per page, when the web view is created, to register the screen's bridge handlers. Pass each
     * subscription to {@link #track} so it is released with the page.
     */
    protected void configureBridge(GrapheneBridge bridge) {
        // Intentionally empty: subclasses register their own handlers.
    }

    /**
     * Called at the end of every {@link #init()}, after the web view was added, for subclasses that add widgets.
     */
    protected void initPage() {
        // Intentionally empty: subclasses can add widgets here.
    }

    /**
     * Keeps a bridge subscription until the page closes.
     */
    protected final <T extends GrapheneBridgeSubscription> T track(T subscription) {
        bridgeSubscriptions.add(Objects.requireNonNull(subscription, "subscription"));
        return subscription;
    }

    /**
     * The page's web view, or {@code null} before {@link #init()} and after the page closed. A guest's is its host's.
     */
    public GrapheneWebViewWidget webView() {
        return webView;
    }

    public GrapheneBridge bridge() {
        return webView == null ? null : webView.bridge();
    }

    public Screen parent() {
        return parent;
    }

    public String url() {
        return url;
    }

    public BrowserSurfaceConfig config() {
        return config;
    }

    public String initPayload() {
        return initPayload;
    }

    public GraphenePageBackground background() {
        return background;
    }

    /**
     * Whether Escape currently closes the screen (the page declared {@code close}, or never declared anything).
     */
    public boolean escapeClosesScreen() {
        return escapeMode == EscapeMode.CLOSE;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        if (escapeMode == EscapeMode.CLOSE) {
            return true;
        }

        return webView == null || webView.getSurface().health().overridesEscape();
    }

    @Override
    public boolean isPauseScreen() {
        return pauses;
    }

    /**
     * Closes the page. A guest closes the window it stands in, as the player sees only one; a host that wants to show
     * something else in its place calls {@link #dismissGuest()}.
     */
    @Override
    public void onClose() {
        if (host != null) {
            if (minecraft.screen == host) {
                host.onClose();
            }

            return;
        }

        minecraft.setScreen(parent);
    }

    @Override
    public void tick() {
        super.tick();
        GraphenePageHandoff handoff = pendingHandoff;
        if (handoff != null) {
            handoff.poll();
        }

        if (guest != null) {
            guest.tick();
        }
    }

    @Override
    public void extractBackground(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (background == GraphenePageBackground.VANILLA) {
            super.extractBackground(graphics, mouseX, mouseY, partialTick);
            return;
        }

        if (GrapheneOpenTrace.isActive()) {
            GrapheneOpenTrace.mark(null, "background.first", "none");
        }
    }

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        GraphenePageUnderlay activeUnderlay = underlay;
        if (activeUnderlay != null
                && !activeUnderlay.draw(graphics, webView == null ? null : webView.getSurface())) {
            underlay = null;
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void removed() {
        if (host != null) {
            GraphenePageScreen left = host;
            host = null;
            releaseSubscriptions();
            webView = null;
            if (left.guest == this) {
                left.guest = null;
            }

            super.removed();
            return;
        }

        if (guest != null) {
            GraphenePageScreen leaving = guest;
            guest = null;
            leaving.removed();
        }

        GraphenePageHandoff handoff = pendingHandoff;
        pendingHandoff = null;
        if (handoff != null) {
            handoff.cancel();
        }

        if (underlay != null) {
            underlay.close();
            underlay = null;
        }

        releaseSubscriptions();
        if (webView != null) {
            if (!retainedForHandoff) {
                webView.close();
            }

            webView = null;
        }

        retainedForHandoff = false;
        super.removed();
    }

    private void releaseSubscriptions() {
        for (GrapheneBridgeSubscription subscription : bridgeSubscriptions) {
            subscription.unsubscribe();
        }

        bridgeSubscriptions.clear();
        if (healthSubscription != null) {
            healthSubscription.unsubscribe();
            healthSubscription = null;
        }
    }

    private enum EscapeMode {
        CLOSE,
        PAGE;

        static EscapeMode parse(String payload, EscapeMode fallback) {
            try {
                JsonElement element = JsonParser.parseString(payload == null ? "null" : payload);
                String mode = null;
                if (element.isJsonObject()) {
                    JsonObject object = element.getAsJsonObject();
                    JsonElement value = object.get("mode");
                    mode = value != null && value.isJsonPrimitive() ? value.getAsString() : null;
                } else if (element.isJsonPrimitive()) {
                    mode = element.getAsString();
                }

                if ("close".equals(mode)) {
                    return CLOSE;
                }

                if ("page".equals(mode)) {
                    return PAGE;
                }
            } catch (RuntimeException ignored) {
                // A malformed declaration keeps the current mode.
            }

            return fallback;
        }
    }

    /**
     * Builds a plain {@link GraphenePageScreen}, or carries the settings into a subclass's constructor. The
     * background has no default: {@link #build()} fails until {@link #background} is set.
     */
    public static final class Builder {
        private final String url;
        private Component title = Component.empty();
        private BrowserSurfaceConfig config;
        private Screen parent;
        private String initPayload;
        private GraphenePageBackground background;
        private boolean pauses = true;

        private Builder(String url) {
            Objects.requireNonNull(url, "url");
            if (url.isBlank()) {
                throw new IllegalArgumentException("url must not be blank");
            }

            this.url = url;
        }

        public Builder title(Component title) {
            this.title = Objects.requireNonNull(title, "title");
            return this;
        }

        public Builder config(BrowserSurfaceConfig config) {
            this.config = Objects.requireNonNull(config, "config");
            return this;
        }

        /**
         * The screen {@link GraphenePageScreen#onClose()} returns to; {@code null} returns to the game.
         */
        public Builder parent(Screen parent) {
            this.parent = parent;
            return this;
        }

        /**
         * JSON sent to the page on {@value GraphenePageScreen#INIT_CHANNEL}; {@code null} sends nothing.
         */
        public Builder initPayload(String initPayloadJson) {
            this.initPayload = initPayloadJson;
            return this;
        }

        /**
         * Required: what the screen draws behind the page.
         */
        public Builder background(GraphenePageBackground background) {
            this.background = Objects.requireNonNull(background, "background");
            return this;
        }

        /**
         * Whether the screen pauses a single-player game, as {@link Screen#isPauseScreen()}. Defaults to
         * {@code true}, like any screen.
         */
        public Builder pauses(boolean pauses) {
            this.pauses = pauses;
            return this;
        }

        public GraphenePageScreen build() {
            requireBackground();
            return new GraphenePageScreen(this);
        }

        void requireBackground() {
            if (background == null) {
                throw new IllegalStateException(
                        "GraphenePageScreen needs an explicit background: GraphenePageBackground.VANILLA or NONE"
                );
            }
        }
    }
}
