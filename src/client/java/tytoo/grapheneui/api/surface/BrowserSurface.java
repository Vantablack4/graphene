package tytoo.grapheneui.api.surface;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.cursor.CursorType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import org.cef.CefBrowserSettings;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.browser.CefRequestContext;
import org.cef.network.CefRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.api.bridge.GrapheneBridge;
import tytoo.grapheneui.api.nativeui.GrapheneNativeSlots;
import tytoo.grapheneui.internal.bridge.GrapheneBridgeEndpoint;
import tytoo.grapheneui.internal.browser.BrowserSurfaceLoadListenerScope;
import tytoo.grapheneui.internal.browser.BrowserSurfaceSizingState;
import tytoo.grapheneui.internal.browser.GrapheneBrowser;
import tytoo.grapheneui.internal.browser.GrapheneOpenTrace;
import tytoo.grapheneui.internal.browser.GraphenePageDefaults;
import tytoo.grapheneui.internal.browser.GrapheneBrowserPolicy;
import tytoo.grapheneui.internal.surface.GrapheneBuiltinChannels;
import tytoo.grapheneui.internal.surface.GrapheneEnvironment;
import tytoo.grapheneui.internal.url.GrapheneSites;
import tytoo.grapheneui.internal.cef.GrapheneCefRuntime;
import tytoo.grapheneui.internal.core.GrapheneCoreServices;
import tytoo.grapheneui.internal.core.GrapheneStartupPolicy;
import tytoo.grapheneui.internal.input.keyboard.GrapheneTextInput;
import tytoo.grapheneui.internal.mc.McWindowScale;
import tytoo.grapheneui.internal.nativeui.GrapheneNativeSlotRegistry;

import java.awt.*;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Represents a browser surface that can be rendered onto Minecraft's GUI.
 * <p>
 * The surface size and resolution can be configured independently, allowing for flexible rendering options.
 * The surface can also have an optional view box to control the portion of the browser content that is rendered.
 * <p>
 * The browser surface provides methods for navigation, loading URLs, and subscribing to load events.
 * It also manages its own lifecycle and should be closed when no longer needed to free resources.
 * <p>
 * A surface built on the render thread while Graphene is still starting (for example while the CEF natives
 * download on first launch) does not wait for it. It stays {@linkplain #isStarting() starting}, renders nothing,
 * queues bridge traffic and remembers the latest URL and size, then creates its browser on the first render or
 * texture request after Graphene is ready. Set the system property {@value #AWAIT_STARTUP_PROPERTY} to
 * {@code true} to restore the blocking behaviour; Fabric client GameTest runs use it by default.
 */

@SuppressWarnings("unused") // Public API
public final class BrowserSurface implements AutoCloseable {
    public static final String AWAIT_STARTUP_PROPERTY = GrapheneStartupPolicy.AWAIT_STARTUP_PROPERTY;
    private static final Logger LOGGER = LoggerFactory.getLogger(BrowserSurface.class);
    private static final int MIN_SIZE = 1;
    private static final String OWNER_NAME = "owner";
    private static final String SURFACE_WIDTH_NAME = "surfaceWidth";
    private static final String SURFACE_HEIGHT_NAME = "surfaceHeight";
    private static final long LOAD_STUCK_NANOS = java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
    private static final Consumer<CefRequestContext> NO_OP_REQUEST_CONTEXT_CUSTOMIZER = ignoredRequestContext -> {
    };

    private final GrapheneBridgeEndpoint bridge;
    private final GrapheneNativeSlotRegistry nativeSlots;
    private final BrowserSurfaceSizingState sizingState;
    private final BrowserSurfaceLoadListenerScope loadListenerScope;
    private final GrapheneCoreServices services;
    private final BrowserSurfaceConfig config;
    private final BrowserSurfaceAccelerationStatus accelerationStatus;
    private final CefClient explicitClient;
    private final CefRequestContext explicitRequestContext;
    private final Consumer<CefRequestContext> requestContextCustomizer;
    private final boolean transparent;
    private final boolean serverBundle;
    private final CopyOnWriteArrayList<Consumer<BrowserSurfaceHealth>> healthListeners = new CopyOnWriteArrayList<>();
    private volatile BrowserSurfaceHealth health = BrowserSurfaceHealth.STARTING;
    private volatile GrapheneBrowser browser;
    private volatile BrowserSurfaceInputAdapter typingAdapter;
    private String pendingUrl;
    private BrowserSurfaceSizingState.CssViewport appliedCssViewport;
    private String appliedPlainSizeKey;
    private long surfaceRevision;
    private long appliedEnvironmentRevision = Long.MIN_VALUE;
    private long loadStuckDeadlineNanos;
    private boolean loadStuckReloaded;
    private boolean activationFailed;
    private boolean closed;

    private BrowserSurface(Builder builder) {
        this.services = GrapheneCoreServices.get();
        this.sizingState = new BrowserSurfaceSizingState(
                builder.surfaceWidth,
                builder.surfaceHeight,
                builder.autoResolution,
                builder.resolutionWidth,
                builder.resolutionHeight,
                builder.viewBox,
                McWindowScale.getScaleX(),
                McWindowScale.getScaleY(),
                builder.config != null && builder.config.usesSurfaceCssPixels(),
                builder.config != null && builder.config.usesDeviceScale() ? builder.config.cssPixelsPerSurfacePixel() : 0.0
        );

        this.config = builder.config != null ? builder.config : BrowserSurfaceConfig.defaults();
        this.accelerationStatus = BrowserSurfaceAccelerationStatus.softwareFallback(
                this.config.acceleratedPaintPreferred()
        );
        this.explicitClient = builder.client;
        this.explicitRequestContext = builder.requestContext;
        this.requestContextCustomizer = builder.requestContextCustomizer;
        this.transparent = builder.transparent;
        this.serverBundle = builder.serverBundle;
        this.pendingUrl = builder.url;

        if (GrapheneStartupPolicy.awaitsStartupOnCurrentThread()) {
            GrapheneCore.runtime();
        } else {
            GrapheneCore.startup();
        }

        GrapheneCefRuntime runtime = services.runtimeInternal();
        this.bridge = runtime.createBridge();
        this.bridge.trustPage(builder.url);
        this.bridge.setLifecycle(new GrapheneBridgeEndpoint.Lifecycle() {
            @Override
            public void onCommit(boolean bridgeAllowed) {
                onDocumentCommitted(bridgeAllowed);
            }

            @Override
            public void onLocked() {
                onDocumentLocked();
            }

            @Override
            public void onCrashed() {
                onRendererCrashed();
            }
        });
        this.nativeSlots = new GrapheneNativeSlotRegistry(this.bridge);
        this.loadListenerScope = new BrowserSurfaceLoadListenerScope(runtime.getLoadEventBus());
        this.loadListenerScope.add(new GrapheneLoadListener() {
            @Override
            public void onLoadStart(CefBrowser browser, CefFrame frame, CefRequest.TransitionType transitionType) {
                if (frame == null || frame.isMain()) {
                    nativeSlots.clearPageSlots();
                }
            }

            @Override
            public void onLoadEnd(CefBrowser browser, CefFrame frame, int httpStatusCode) {
                if (injectsTextSelectionRule(browser)) {
                    GraphenePageDefaults.disableTextSelection(browser, frame);
                }
            }
        });
        GrapheneBuiltinChannels.install(this);
        if (builder.owner != null) {
            services.surfaceManager().register(builder.owner, this);
        }

        if (runtime.isInitialized()) {
            try {
                createBrowser();
            } catch (RuntimeException exception) {
                close();
                throw exception;
            }
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    GrapheneBrowser internalBrowser() {
        return browser;
    }

    void takesTyping(BrowserSurfaceInputAdapter adapter, boolean typing) {
        if (typing) {
            typingAdapter = adapter;
        } else if (typingAdapter == adapter) {
            typingAdapter = null;
        }
    }

    public GrapheneBridge bridge() {
        return bridge;
    }

    /**
     * Runs {@code script} in the current page as the body of an async function and completes with its
     * {@code return} value as JSON. The page's bridge must be ready; the future fails if it is not, if the
     * script throws, if the page navigates away, or after {@code timeout}.
     */
    public CompletableFuture<String> evaluate(String script, Duration timeout) {
        return bridge.evaluate(script, timeout);
    }

    public CompletableFuture<String> evaluate(String script) {
        return evaluate(script, GrapheneBridge.DEFAULT_REQUEST_TIMEOUT);
    }

    public GrapheneNativeSlots nativeSlots() {
        return nativeSlots;
    }

    /**
     * Returns whether this surface is still waiting for Graphene to start before it can create its browser.
     * A starting surface renders nothing; {@link tytoo.grapheneui.api.widget.GrapheneWebViewWidget} draws a
     * native placeholder in its place.
     */
    public boolean isStarting() {
        return browser == null && !closed && !activationFailed;
    }

    /**
     * Returns whether Graphene started but this surface could not create its browser. Such a surface never renders.
     */
    public boolean hasFailed() {
        return activationFailed;
    }

    /**
     * The page's state as Graphene sees it from Chromium's side: starting, loading, ready, crashed, unresponsive or
     * failed.
     */
    public BrowserSurfaceHealth health() {
        if (activationFailed) {
            return BrowserSurfaceHealth.FAILED;
        }

        if (browser == null) {
            return BrowserSurfaceHealth.STARTING;
        }

        return health;
    }

    /**
     * Calls {@code listener} on the render thread whenever {@link #health()} changes.
     */
    public Subscription subscribeHealth(Consumer<BrowserSurfaceHealth> listener) {
        Consumer<BrowserSurfaceHealth> validatedListener = Objects.requireNonNull(listener, "listener");
        healthListeners.add(validatedListener);
        return () -> healthListeners.remove(validatedListener);
    }

    /**
     * Reloads a page whose renderer crashed. Does nothing for a page that has not crashed.
     */
    public void recoverFromCrash() {
        if (health() == BrowserSurfaceHealth.CRASHED) {
            reload();
        }
    }

    /**
     * Whether this surface shows a signed server bundle.
     */
    public boolean isServerBundle() {
        return serverBundle;
    }

    public BrowserSurfaceConfig config() {
        return config;
    }

    void setHealth(BrowserSurfaceHealth newHealth) {
        BrowserSurfaceHealth previous = health;
        if (previous == newHealth) {
            return;
        }

        health = newHealth;
        for (Consumer<BrowserSurfaceHealth> listener : healthListeners) {
            try {
                listener.accept(newHealth);
            } catch (RuntimeException exception) {
                LOGGER.warn("Graphene surface health listener failed", exception);
            }
        }
    }

    /**
     * Hands {@code payloadJson} to the page before its own scripts run, as {@code grapheneBridge.init()}, for every
     * page this surface loads from now on. {@code null} clears it.
     */
    public void initPayload(String payloadJson) {
        bridge.setInitPayload(payloadJson);
    }

    private boolean injectsTextSelectionRule(CefBrowser cefBrowser) {
        Optional<Boolean> setting = config.textSelectionSetting();
        if (setting.isPresent()) {
            return !setting.get();
        }

        if (serverBundle) {
            return false;
        }

        String url = null;
        try {
            url = cefBrowser == null ? null : cefBrowser.getURL();
        } catch (RuntimeException ignored) {
            // The browser is closing.
        }

        return !GrapheneSites.isSiteUrl(url);
    }

    private void onDocumentCommitted(boolean bridgeAllowed) {
        if (closed) {
            return;
        }

        GrapheneBrowser activeBrowser = browser;
        if (health == BrowserSurfaceHealth.CRASHED && activeBrowser != null) {
            // A new renderer: pin the media features again.
            activeBrowser.applyMediaPin();
        }

        if (bridgeAllowed) {
            if (health != BrowserSurfaceHealth.FAILED) {
                setHealth(BrowserSurfaceHealth.LOADING);
            }
            return;
        }

        // A page the bridge does not serve: nothing to wait for.
        loadStuckDeadlineNanos = 0L;
        setHealth(BrowserSurfaceHealth.READY);
    }

    private void onDocumentLocked() {
        if (closed) {
            return;
        }

        loadStuckDeadlineNanos = 0L;
        loadStuckReloaded = false;
        setHealth(BrowserSurfaceHealth.READY);
    }

    private void onRendererCrashed() {
        if (closed) {
            return;
        }

        loadStuckDeadlineNanos = 0L;
        setHealth(BrowserSurfaceHealth.CRASHED);
    }

    private void armLoadStuck() {
        loadStuckDeadlineNanos = System.nanoTime() + LOAD_STUCK_NANOS;
        loadStuckReloaded = false;
        if (health == BrowserSurfaceHealth.CRASHED || health == BrowserSurfaceHealth.UNRESPONSIVE) {
            setHealth(BrowserSurfaceHealth.LOADING);
        }
    }

    private void runWatchdog() {
        long now = System.nanoTime();
        long deadline = loadStuckDeadlineNanos;
        if (deadline != 0L && now - deadline > 0L && !bridge.isLocked()) {
            if (!loadStuckReloaded) {
                loadStuckReloaded = true;
                loadStuckDeadlineNanos = now + LOAD_STUCK_NANOS;
                LOGGER.warn("Graphene page did not get its bridge within 10 s; reloading it once url={}", currentUrl());
                GrapheneBrowser activeBrowser = browser;
                if (activeBrowser != null) {
                    activeBrowser.reload();
                }
            } else {
                loadStuckDeadlineNanos = 0L;
                LOGGER.warn("Graphene page still has no bridge after a reload url={}", currentUrl());
                setHealth(BrowserSurfaceHealth.FAILED);
            }
        }

        boolean unresponsive = bridge.heartbeat(now);
        if (unresponsive && health == BrowserSurfaceHealth.READY) {
            setHealth(BrowserSurfaceHealth.UNRESPONSIVE);
        } else if (!unresponsive && health == BrowserSurfaceHealth.UNRESPONSIVE) {
            setHealth(BrowserSurfaceHealth.READY);
        }

        long environmentRevision = GrapheneEnvironment.revision();
        if (environmentRevision != appliedEnvironmentRevision) {
            appliedEnvironmentRevision = environmentRevision;
            pushSurfaceState(true);
        }
    }

    /**
     * Creates the browser now if Graphene has finished starting. Rendering does this automatically.
     *
     * @return {@code true} once the surface has a browser, {@code false} while Graphene is still starting
     */
    public boolean tryCreateBrowser() {
        return !closed && ensureBrowser();
    }

    /**
     * Returns whether the browser has painted anything but fully transparent pixels yet. Stays {@code true} afterwards.
     */
    public boolean hasVisibleContent() {
        GrapheneBrowser activeBrowser = browser;
        return activeBrowser != null && activeBrowser.hasVisibleContent();
    }

    public boolean canGoBack() {
        GrapheneBrowser activeBrowser = browser;
        return activeBrowser != null && activeBrowser.canGoBack();
    }

    public boolean canGoForward() {
        GrapheneBrowser activeBrowser = browser;
        return activeBrowser != null && activeBrowser.canGoForward();
    }

    public boolean isLoading() {
        GrapheneBrowser activeBrowser = browser;
        return activeBrowser == null ? isStarting() : activeBrowser.isLoading();
    }

    public CursorType getRequestedCursor() {
        GrapheneBrowser activeBrowser = browser;
        return activeBrowser == null ? CursorType.DEFAULT : activeBrowser.getRequestedCursor();
    }

    public String currentUrl() {
        GrapheneBrowser activeBrowser = browser;
        return activeBrowser == null ? pendingUrl : activeBrowser.currentUrl();
    }

    public Optional<BrowserSurfacePerformanceSnapshot> performanceSnapshot() {
        GrapheneBrowser activeBrowser = browser;
        return activeBrowser == null ? Optional.empty() : activeBrowser.performanceSnapshot();
    }

    public BrowserSurfaceAccelerationStatus accelerationStatus() {
        return accelerationStatus;
    }

    public void loadUrl(String url) {
        String validatedUrl = Objects.requireNonNull(url, "url");
        bridge.trustPage(validatedUrl);
        GrapheneBrowser activeBrowser = browser;
        if (activeBrowser == null) {
            pendingUrl = validatedUrl;
            return;
        }

        // The page's slots and bridge readiness reset when the new document commits, not here: the old page stays
        // live until then.
        armLoadStuck();
        activeBrowser.loadURL(validatedUrl);
    }

    public void goBack() {
        GrapheneBrowser activeBrowser = browser;
        if (activeBrowser == null) {
            return;
        }

        armLoadStuck();
        activeBrowser.goBack();
    }

    public void goForward() {
        GrapheneBrowser activeBrowser = browser;
        if (activeBrowser == null) {
            return;
        }

        armLoadStuck();
        activeBrowser.goForward();
    }

    public void reload() {
        GrapheneBrowser activeBrowser = browser;
        if (activeBrowser == null) {
            return;
        }

        armLoadStuck();
        activeBrowser.reload();
    }

    public int getSurfaceWidth() {
        return sizingState.surfaceWidth();
    }

    public int getSurfaceHeight() {
        return sizingState.surfaceHeight();
    }

    public int getResolutionWidth() {
        return sizingState.resolutionWidth();
    }

    public int getResolutionHeight() {
        return sizingState.resolutionHeight();
    }

    public Rectangle getViewBox() {
        return sizingState.viewBox();
    }

    public boolean isAutoResolution() {
        return sizingState.isAutoResolution();
    }

    public boolean allowsTextSelection() {
        return config.allowsTextSelection();
    }

    public boolean allowsZoom() {
        return config.allowsZoom();
    }

    public boolean allowsAltF4Close() {
        return config.allowsAltF4Close();
    }

    public void setOwner(Object owner) {
        ensureOpen();
        services.surfaceManager().register(Objects.requireNonNull(owner, OWNER_NAME), this);
    }

    public void clearOwner() {
        services.surfaceManager().unregister(this);
    }

    public Subscription subscribeLoadListener(GrapheneLoadListener loadListener) {
        return loadListenerScope.subscribe(loadListener);
    }

    public void addLoadListener(GrapheneLoadListener loadListener) {
        loadListenerScope.add(loadListener);
    }

    public void removeLoadListener(GrapheneLoadListener loadListener) {
        loadListenerScope.remove(loadListener);
    }

    public void setSurfaceSize(int width, int height) {
        BrowserSurfaceSizingState.ResizeInstruction resizeInstruction = sizingState.setSurfaceSize(
                width,
                height,
                McWindowScale.getScaleX(),
                McWindowScale.getScaleY()
        );
        applyResizeInstruction(resizeInstruction);
    }

    public void setResolution(int width, int height) {
        BrowserSurfaceSizingState.ResizeInstruction resizeInstruction = sizingState.setResolution(width, height);
        applyResizeInstruction(resizeInstruction);
    }

    public void useAutoResolution() {
        BrowserSurfaceSizingState.ResizeInstruction resizeInstruction = sizingState.useAutoResolution(
                McWindowScale.getScaleX(),
                McWindowScale.getScaleY()
        );
        applyResizeInstruction(resizeInstruction);
    }

    public void setViewBox(int x, int y, int width, int height) {
        sizingState.setViewBox(x, y, width, height);
    }

    public void resetViewBox() {
        sizingState.resetViewBox();
    }

    public Point toBrowserPoint(double surfaceX, double surfaceY, int renderedWidth, int renderedHeight) {
        return sizingState.toBrowserPoint(surfaceX, surfaceY, renderedWidth, renderedHeight);
    }

    public int toBrowserX(double surfaceX, int renderedWidth) {
        return sizingState.toBrowserX(surfaceX, renderedWidth);
    }

    public int toBrowserY(double surfaceY, int renderedHeight) {
        return sizingState.toBrowserY(surfaceY, renderedHeight);
    }

    public double toSurfaceX(double browserX, int renderedWidth) {
        return sizingState.toSurfaceX(browserX, renderedWidth);
    }

    public double toSurfaceY(double browserY, int renderedHeight) {
        return sizingState.toSurfaceY(browserY, renderedHeight);
    }

    public void render(GuiGraphicsExtractor graphics, int x, int y) {
        render(graphics, x, y, sizingState.surfaceWidth(), sizingState.surfaceHeight());
    }

    public void render(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        if (closed || !ensureBrowser()) {
            return;
        }

        BrowserSurfaceInputAdapter typing = typingAdapter;
        if (typing != null) {
            GrapheneTextInput.start(typing);
        }

        ProfilerFiller profiler = Profiler.get();
        profiler.push("graphene");
        try {
            pushBootstrap(profiler);
            pushRender(profiler, graphics, x, y, width, height);
        } finally {
            profiler.pop();
        }
    }

    public BrowserSurfaceTextureFrame prepareTextureFrame() {
        if (closed || !ensureBrowser()) {
            return null;
        }

        ProfilerFiller profiler = Profiler.get();
        profiler.push("graphene");
        try {
            pushBootstrap(profiler);
            return pushPrepareTextureFrame(profiler);
        } finally {
            profiler.pop();
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }

        closed = true;
        BrowserSurfaceInputAdapter typing = typingAdapter;
        if (typing != null) {
            typingAdapter = null;
            GrapheneTextInput.stop(typing);
        }
        services.surfaceManager().unregister(this);
        nativeSlots.close();
        loadListenerScope.close();
        GrapheneBrowser activeBrowser = browser;
        if (activeBrowser == null) {
            bridge.close();
            return;
        }

        services.runtimeInternal().detachBridge(activeBrowser);
        activeBrowser.close();
    }

    private boolean ensureBrowser() {
        if (browser != null) {
            return true;
        }

        if (activationFailed) {
            return false;
        }

        GrapheneCefRuntime runtime = services.runtimeInternal();
        if (!runtime.isInitialized()) {
            if (runtime.isStartupRetryDue()) {
                GrapheneCore.startup();
            }

            return false;
        }

        try {
            createBrowser();
            return true;
        } catch (RuntimeException exception) {
            activationFailed = true;
            LOGGER.error("Failed to create the browser for a Graphene surface after startup", exception);
            return false;
        }
    }

    private void createBrowser() {
        GrapheneOpenTrace.mark(null, "surface.create.start", pendingUrl);
        GrapheneCefRuntime runtime = services.runtimeInternal();
        CefClient cefClient = explicitClient != null ? explicitClient : runtime.requireClient();
        CefRequestContext requestContext = explicitRequestContext != null
                ? explicitRequestContext
                : CefRequestContext.getGlobalContext();
        requestContextCustomizer.accept(requestContext);

        GrapheneBrowser createdBrowser = new GrapheneBrowser(
                cefClient,
                pendingUrl,
                transparent,
                requestContext,
                config.toCefBrowserSettings(),
                config.frameScheduling(),
                config.performanceMetricsEnabled()
        );
        try {
            loadListenerScope.bindBrowser(createdBrowser);
            runtime.attachBridge(createdBrowser, bridge);
        } catch (RuntimeException exception) {
            createdBrowser.close();
            throw exception;
        }

        browser = createdBrowser;
        createdBrowser.setPolicy(serverBundle
                ? GrapheneBrowserPolicy.SERVER_BUNDLE
                : new GrapheneBrowserPolicy(config.allowsDialogs(), config.downloads(), false));
        createdBrowser.setMediaPin(config.effectiveMedia());
        appliedCssViewport = null;
        appliedPlainSizeKey = null;
        pushSurfaceState(true);
        if (pendingUrl != null && !pendingUrl.isBlank()) {
            armLoadStuck();
        }
        setHealth(BrowserSurfaceHealth.LOADING);
        createdBrowser.createImmediately();
        createdBrowser.wasResizedTo(sizingState.browserViewGeometry());
        GrapheneOpenTrace.mark(createdBrowser, "surface.create.end", "");
    }

    private void applyResizeInstruction(BrowserSurfaceSizingState.ResizeInstruction resizeInstruction) {
        applySurfaceCssPixels();
        GrapheneBrowser activeBrowser = browser;
        if (activeBrowser == null || !resizeInstruction.shouldResizeBrowser()) {
            return;
        }

        activeBrowser.wasResizedTo(sizingState.browserViewGeometry());
    }

    private void applySurfaceCssPixels() {
        pushSurfaceState(false);
    }

    /**
     * Sends the page the surface's state when it changed (or always, with {@code environmentChanged}): a new revision
     * with the CSS size and zoom, whether the surface uses CSS pixels, and the environment record.
     */
    private void pushSurfaceState(boolean environmentChanged) {
        if (closed) {
            return;
        }

        boolean css = config.usesSurfaceCssPixels();
        int width;
        int height;
        double zoom;
        if (css) {
            BrowserSurfaceSizingState.CssViewport viewport = sizingState.cssViewport(config.cssPixelsPerSurfacePixel());
            if (!environmentChanged && viewport.equals(appliedCssViewport)) {
                return;
            }

            appliedCssViewport = viewport;
            width = viewport.width();
            height = viewport.height();
            zoom = viewport.zoom();
        } else {
            String key = sizingState.resolutionWidth() + "x" + sizingState.resolutionHeight();
            if (!environmentChanged && key.equals(appliedPlainSizeKey)) {
                return;
            }

            appliedPlainSizeKey = key;
            width = sizingState.resolutionWidth();
            height = sizingState.resolutionHeight();
            zoom = 1.0D;
        }

        surfaceRevision++;
        JsonObject state = new JsonObject();
        state.addProperty("rev", surfaceRevision);
        state.addProperty("width", width);
        state.addProperty("height", height);
        state.addProperty("zoom", zoom);
        state.addProperty("css", css);
        try {
            state.add("env", GrapheneEnvironment.current());
        } catch (RuntimeException exception) {
            state.add("env", new JsonObject());
        }

        GrapheneOpenTrace.mark(browser, "surface.css", "");
        bridge.updateSurfaceState(state);
    }

    private void pushBootstrap(ProfilerFiller profiler) {
        profiler.push("bootstrap");
        try {
            services.runtimeInternal().ensureBootstrap(browser);
            runWatchdog();
        } finally {
            profiler.pop();
        }
    }

    private void pushRender(ProfilerFiller profiler, GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        profiler.push("render");
        // A frame within one GUI pixel of its slot is drawn at one browser pixel per window pixel (see
        // BrowserSurfaceSizingState.drawnWidth), not stretched across the slot.
        sizingState.setGuiPixelScale(McWindowScale.guiScale());
        float scaleX = (float) (sizingState.drawnWidth(width) / width);
        float scaleY = (float) (sizingState.drawnHeight(height) / height);
        boolean pixelExact = scaleX != 1.0F || scaleY != 1.0F;
        if (pixelExact) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(x, y);
            graphics.pose().scale(scaleX, scaleY);
            graphics.pose().translate(-x, -y);
        }
        try {
            browser.render(
                    graphics,
                    x,
                    y,
                    width,
                    height,
                    sizingState.viewBoxX(),
                    sizingState.viewBoxY(),
                    sizingState.viewBoxWidth(),
                    sizingState.viewBoxHeight()
            );
            nativeSlots.render(
                    profiler,
                    graphics,
                    x,
                    y,
                    width,
                    height,
                    sizingState.resolutionWidth(),
                    sizingState.resolutionHeight(),
                    sizingState.viewBoxX(),
                    sizingState.viewBoxY(),
                    sizingState.viewBoxWidth(),
                    sizingState.viewBoxHeight()
            );
        } finally {
            if (pixelExact) {
                graphics.pose().popMatrix();
            }
            profiler.pop();
        }
    }

    private BrowserSurfaceTextureFrame pushPrepareTextureFrame(ProfilerFiller profiler) {
        profiler.push("prepareTextureFrame");
        try {
            return browser.prepareMainFrameTexture(
                    sizingState.viewBoxX(),
                    sizingState.viewBoxY(),
                    sizingState.viewBoxWidth(),
                    sizingState.viewBoxHeight()
            );
        } finally {
            profiler.pop();
        }
    }

    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("BrowserSurface is closed");
        }
    }

    @FunctionalInterface
    public interface Subscription extends AutoCloseable {
        void unsubscribe();

        @Override
        default void close() {
            unsubscribe();
        }
    }

    public static final class Builder {
        private String url = "about:blank";
        private boolean transparent = true;
        private int surfaceWidth = MIN_SIZE;
        private int surfaceHeight = MIN_SIZE;
        private boolean autoResolution = true;
        private int resolutionWidth = MIN_SIZE;
        private int resolutionHeight = MIN_SIZE;
        private Rectangle viewBox;
        private CefClient client;
        private CefRequestContext requestContext;
        private Consumer<CefRequestContext> requestContextCustomizer = NO_OP_REQUEST_CONTEXT_CUSTOMIZER;
        private BrowserSurfaceConfig config = BrowserSurfaceConfig.defaults();
        private Object owner;
        private boolean serverBundle;

        private Builder() {
        }

        private static int requirePositive(int value, String name) {
            if (value <= 0) {
                throw new IllegalArgumentException(name + " must be > 0");
            }

            return value;
        }

        public Builder url(String url) {
            this.url = Objects.requireNonNull(url, "url");
            return this;
        }

        public Builder transparent(boolean transparent) {
            this.transparent = transparent;
            return this;
        }

        public Builder surfaceSize(int width, int height) {
            this.surfaceWidth = requirePositive(width, SURFACE_WIDTH_NAME);
            this.surfaceHeight = requirePositive(height, SURFACE_HEIGHT_NAME);
            return this;
        }

        public Builder resolution(int width, int height) {
            this.autoResolution = false;
            this.resolutionWidth = requirePositive(width, "resolutionWidth");
            this.resolutionHeight = requirePositive(height, "resolutionHeight");
            return this;
        }

        public Builder autoResolution() {
            this.autoResolution = true;
            return this;
        }

        public Builder viewBox(int x, int y, int width, int height) {
            this.viewBox = new Rectangle(x, y, width, height);
            return this;
        }

        public Builder client(CefClient client) {
            this.client = Objects.requireNonNull(client, "client");
            return this;
        }

        public Builder requestContext(CefRequestContext requestContext) {
            this.requestContext = Objects.requireNonNull(requestContext, "requestContext");
            return this;
        }

        public Builder requestContextCustomizer(Consumer<CefRequestContext> requestContextCustomizer) {
            this.requestContextCustomizer = this.requestContextCustomizer.andThen(
                    Objects.requireNonNull(requestContextCustomizer, "requestContextCustomizer")
            );
            return this;
        }

        public Builder owner(Object owner) {
            this.owner = Objects.requireNonNull(owner, OWNER_NAME);
            return this;
        }

        public Builder config(BrowserSurfaceConfig config) {
            this.config = Objects.requireNonNull(config, "config");
            return this;
        }

        public Builder maxFps(int maxFps) {
            this.config = this.config.withMaxFps(maxFps);
            return this;
        }

        public Builder allowTextSelection(boolean allowed) {
            this.config = this.config.withTextSelectionAllowed(allowed);
            return this;
        }

        public Builder allowZoom(boolean allowed) {
            this.config = this.config.withZoomAllowed(allowed);
            return this;
        }

        public Builder allowAltF4Close(boolean allowed) {
            this.config = this.config.withAltF4CloseAllowed(allowed);
            return this;
        }

        public Builder settingsCustomizer(Consumer<CefBrowserSettings> settingsCustomizer) {
            this.config = this.config.withSettingsCustomizer(settingsCustomizer);
            return this;
        }

        public Builder frameScheduling(BrowserSurfaceFrameScheduling frameScheduling) {
            this.config = this.config.withFrameScheduling(frameScheduling);
            return this;
        }

        public Builder performanceMetrics(boolean enabled) {
            this.config = this.config.withPerformanceMetrics(enabled);
            return this;
        }

        public Builder cssPixelsPerSurfacePixel(double ratio) {
            this.config = this.config.withCssPixelsPerSurfacePixel(ratio);
            return this;
        }

        public Builder preferAcceleratedPaint(boolean preferred) {
            this.config = this.config.withAcceleratedPaintPreference(preferred);
            return this;
        }

        /**
         * Marks the surface as showing a signed server bundle. Graphene uses this for its own server-sent pages;
         * such a browser fails closed in every handler (no dialogs, downloads, popups or foreign navigation).
         */
        public Builder serverBundle() {
            this.serverBundle = true;
            return this;
        }

        public BrowserSurface build() {
            return new BrowserSurface(this);
        }
    }
}
