package tytoo.grapheneui.internal.browser;

import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import tytoo.grapheneui.api.surface.BrowserSurfaceAccelerationStatus;
import tytoo.grapheneui.api.surface.BrowserSurfaceFrameScheduling;
import tytoo.grapheneui.api.surface.BrowserSurfacePerformanceSnapshot;
import tytoo.grapheneui.api.surface.BrowserSurfaceTextureFrame;
import org.cef.CefBrowserSettings;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefBrowserWindowless;
import org.cef.browser.CefPaintEvent;
import org.cef.browser.CefRequestContext;
import org.cef.callback.CefDragData;
import org.cef.handler.CefRenderHandler;
import org.cef.handler.CefScreenInfo;
import org.cef.input.CefKeyEvent;
import org.cef.input.CefMouseEvent;
import org.cef.input.CefMouseWheelEvent;
import tytoo.grapheneui.internal.mc.McClient;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

public class GrapheneBrowser extends CefBrowserWindowless implements CefRenderHandler, AutoCloseable {
    private static final long RESIZE_RECOVERY_INTERVAL_NANOS = 100_000_000L;
    private static final long RESIZE_HOLD_TIMEOUT_NANOS = 2_000_000_000L;

    private final GrapheneBrowserGpuRenderer renderer;
    private final GrapheneBrowserPerformanceMetrics performanceMetrics;
    private final BrowserSurfaceFrameScheduling frameScheduling;
    private final boolean transparent;
    private final GrapheneInputBridge inputBridge = new GrapheneInputBridge();
    private final GraphenePaintBuffer paintBuffer;
    private final GrapheneFocusUtil focusUtil = new GrapheneFocusUtil(this::setNativeFocus);
    private final Object dragSessionLock = new Object();
    // CEF reads the view on its own thread, so the whole view is swapped as one immutable value, never mutated.
    private volatile ViewState viewState = ViewState.of(GrapheneBrowserViewGeometry.physical(1, 1));
    private final Point screenPoint = new Point(0, 0);
    private volatile int cursorType = Cursor.DEFAULT_CURSOR;
    private boolean resizeInFlight;
    private long inFlightBaseVersion;
    private long inFlightSinceNanos;
    private long lastResizeRecoveryNanos;
    private GrapheneBrowserViewGeometry requestedGeometry = GrapheneBrowserViewGeometry.physical(1, 1);
    private boolean resizeRequested;
    private CefDragData activeDragData;
    private int activeDragMask = CefDragData.DragOperations.DRAG_OPERATION_NONE;
    private boolean dragTargetEntered;
    private boolean closed = false;
    private volatile GrapheneBrowserPolicy policy = GrapheneBrowserPolicy.DEFAULT;
    private volatile tytoo.grapheneui.api.surface.BrowserSurfaceMedia mediaPin;


    @SuppressWarnings("unused") // Util constructor for simple browser creation with default settings.
    public GrapheneBrowser(CefClient client, String url, boolean transparent, CefRequestContext context) {
        this(
                client,
                url,
                transparent,
                context,
                new CefBrowserSettings(),
                BrowserSurfaceFrameScheduling.AUTOMATIC,
                false
        );
    }

    public GrapheneBrowser(
            CefClient client,
            String url,
            boolean transparent,
            CefRequestContext context,
            CefBrowserSettings browserSettings
    ) {
        this(
                client,
                url,
                transparent,
                context,
                browserSettings,
                browserSettings != null && browserSettings.external_begin_frame_enabled
                        ? BrowserSurfaceFrameScheduling.RENDER_DRIVEN
                        : BrowserSurfaceFrameScheduling.AUTOMATIC,
                false
        );
    }

    public GrapheneBrowser(
            CefClient client,
            String url,
            boolean transparent,
            CefRequestContext context,
            CefBrowserSettings browserSettings,
            BrowserSurfaceFrameScheduling frameScheduling,
            boolean performanceMetricsEnabled
    ) {
        this(
                client,
                url,
                transparent,
                context,
                browserSettings,
                frameScheduling,
                performanceMetricsEnabled,
                null,
                null
        );
    }

    private GrapheneBrowser(
            CefClient client,
            String url,
            boolean transparent,
            CefRequestContext context,
            CefBrowserSettings browserSettings,
            BrowserSurfaceFrameScheduling frameScheduling,
            boolean performanceMetricsEnabled,
            CefBrowserWindowless parent,
            Point inspectAt
    ) {
        super(
                client,
                url,
                context,
                parent,
                inspectAt,
                requireSupportedSettings(browserSettings, frameScheduling)
        );
        this.transparent = transparent;
        this.frameScheduling = Objects.requireNonNull(frameScheduling, "frameScheduling");
        this.performanceMetrics = performanceMetricsEnabled ? new GrapheneBrowserPerformanceMetrics() : null;
        this.paintBuffer = new GraphenePaintBuffer(performanceMetrics, transparent);
        this.renderer = new GrapheneBrowserGpuRenderer(transparent, performanceMetrics);
    }

    private static int preferredDragOperation(int mask) {
        if ((mask & CefDragData.DragOperations.DRAG_OPERATION_MOVE) != 0) {
            return CefDragData.DragOperations.DRAG_OPERATION_MOVE;
        }

        if ((mask & CefDragData.DragOperations.DRAG_OPERATION_COPY) != 0) {
            return CefDragData.DragOperations.DRAG_OPERATION_COPY;
        }

        if ((mask & CefDragData.DragOperations.DRAG_OPERATION_LINK) != 0) {
            return CefDragData.DragOperations.DRAG_OPERATION_LINK;
        }

        return CefDragData.DragOperations.DRAG_OPERATION_NONE;
    }

    private static CefBrowserSettings requireSupportedSettings(
            CefBrowserSettings browserSettings,
            BrowserSurfaceFrameScheduling frameScheduling
    ) {
        CefBrowserSettings settings = Objects.requireNonNull(browserSettings, "browserSettings");
        BrowserSurfaceFrameScheduling scheduling = Objects.requireNonNull(frameScheduling, "frameScheduling");
        if (settings.shared_texture_enabled) {
            throw new IllegalArgumentException(BrowserSurfaceAccelerationStatus.SHARED_TEXTURE_UNAVAILABLE_REASON);
        }
        settings.external_begin_frame_enabled = scheduling == BrowserSurfaceFrameScheduling.RENDER_DRIVEN;
        return settings;
    }

    public GrapheneBrowserPolicy policy() {
        return policy;
    }

    /**
     * Sets what this browser's page may do. Call it before {@link #createImmediately()}.
     */
    public void setPolicy(GrapheneBrowserPolicy policy) {
        this.policy = Objects.requireNonNull(policy, "policy");
    }

    /**
     * The media features this browser's pages see instead of the operating system's. Call it before
     * {@link #createImmediately()}; {@link #applyMediaPin()} sends them once the browser exists.
     */
    public void setMediaPin(tytoo.grapheneui.api.surface.BrowserSurfaceMedia media) {
        this.mediaPin = media;
    }

    /**
     * Pins the media features through DevTools. Core features go in one call; {@code pointer} and {@code hover}
     * follow in a second call that also carries the core ones, so if Chromium refuses those two the core pin stays.
     */
    public void applyMediaPin() {
        tytoo.grapheneui.api.surface.BrowserSurfaceMedia media = mediaPin;
        if (media == null) {
            return;
        }

        try {
            org.cef.browser.CefDevToolsClient client = getDevToolsClient();
            if (client == null || client.isClosed()) {
                return;
            }

            String core = "{\"name\":\"prefers-color-scheme\",\"value\":\"" + media.colorScheme() + "\"},"
                    + "{\"name\":\"prefers-reduced-motion\",\"value\":\"" + media.reducedMotion() + "\"},"
                    + "{\"name\":\"forced-colors\",\"value\":\"" + media.forcedColors() + "\"},"
                    + "{\"name\":\"prefers-contrast\",\"value\":\"" + media.contrast() + "\"}";
            String input = ",{\"name\":\"pointer\",\"value\":\"" + media.pointer() + "\"},"
                    + "{\"name\":\"hover\",\"value\":\"" + media.hover() + "\"}";
            client.executeDevToolsMethod("Emulation.setEmulatedMedia", "{\"features\":[" + core + "]}")
                    .thenCompose(ignored -> client.executeDevToolsMethod("Emulation.setEmulatedMedia", "{\"features\":[" + core + input + "]}"))
                    .exceptionally(ignored -> null);
        } catch (RuntimeException | LinkageError ignored) {
            // DevTools is unavailable: pages see the system's media features.
        }
    }

    @Override
    public void createImmediately() {
        setCloseAllowed();
        createBrowserIfRequired();
    }

    @Override
    public synchronized void onBeforeClose() {
        super.onBeforeClose();
        renderer.close();
    }

    @Override
    public Component getUIComponent() {
        return inputBridge.uiComponent();
    }

    @Override
    public CefRenderHandler getRenderHandler() {
        return this;
    }

    @Override
    public Rectangle getViewRect(CefBrowser browser) {
        // A copy, so nothing outside can change the shared view rect.
        return viewState.viewRect().getBounds();
    }

    @Override
    public boolean getScreenInfo(CefBrowser browser, CefScreenInfo screenInfo) {
        ViewState state = viewState;
        screenInfo.Set(
                state.geometry().deviceScaleFactor(),
                32,
                8,
                false,
                state.viewRect().getBounds(),
                state.viewRect().getBounds()
        );
        return true;
    }

    /** The view the browser currently lays out in, with its physical size and device scale factor. */
    public GrapheneBrowserViewGeometry viewGeometry() {
        return viewState.geometry();
    }

    @Override
    public Point getScreenPoint(CefBrowser browser, Point viewPoint) {
        Point point = new Point(screenPoint);
        point.translate(viewPoint.x, viewPoint.y);
        return point;
    }

    @Override
    public void onPopupShow(CefBrowser browser, boolean show) {
        if (!show) {
            paintBuffer.onPopupClosed();
            invalidate();
        }
    }

    @Override
    public void onPopupSize(CefBrowser browser, Rectangle size) {
        // CEF gives the popup rect in view (DIP) coordinates but paints it in physical pixels.
        GrapheneBrowserViewGeometry geometry = viewState.geometry();
        if (size == null || !geometry.scaled()) {
            paintBuffer.onPopupSize(size);
            return;
        }

        paintBuffer.onPopupSize(new Rectangle(
                geometry.toPhysical(size.x),
                geometry.toPhysical(size.y),
                geometry.toPhysical(size.width),
                geometry.toPhysical(size.height)
        ));
    }

    @Override
    public void onPaint(CefBrowser browser, boolean popup, Rectangle[] dirtyRects, ByteBuffer buffer, int width, int height) {
        paintBuffer.capture(popup, dirtyRects, buffer, width, height);
        if (!popup && GrapheneOpenTrace.isActive()) {
            GrapheneOpenTrace.paint(this, paintBuffer.hasVisibleContent(), width, height, paintBuffer.latestMainFrameInfo().version());
        }
    }

    @Override
    public void addOnPaintListener(Consumer<CefPaintEvent> ignoredListener) {
        // Graphene consumes paint frames directly in onPaint() and does not expose a secondary listener pipeline here.
    }

    @Override
    public void setOnPaintListener(Consumer<CefPaintEvent> ignoredListener) {
        // Graphene consumes paint frames directly in onPaint() and does not replace that flow with listener-based rendering.
    }

    @Override
    public void removeOnPaintListener(Consumer<CefPaintEvent> ignoredListener) {
        // No listener state is stored because Graphene uses direct frame capture in onPaint().
    }

    @Override
    public boolean onCursorChange(CefBrowser browser, int cursorType) {
        this.cursorType = cursorType;
        return true;
    }

    @Override
    public boolean startDragging(CefBrowser browser, CefDragData dragData, int mask, int x, int y) {
        if (dragData == null) {
            return false;
        }

        synchronized (dragSessionLock) {
            closeActiveDragSessionLocked();
            activeDragData = dragData.clone();
            activeDragMask = mask;
            dragTargetEntered = false;
        }
        return true;
    }

    @Override
    public void updateDragCursor(CefBrowser browser, int operation) {
        // No-op: Minecraft cursor handling is managed outside CEF drag operations.
    }

    // Note: in graphene we don't use nativeResolution
    @Override
    public CompletableFuture<BufferedImage> createScreenshot(boolean ignoredNativeResolution) {
        return renderer.createScreenshot(paintBuffer.snapshot());
    }

    @Override
    public void close() {
        this.close(true);
    }

    @Override
    public void close(boolean force) {
        if (closed) {
            return;
        }

        cancelActiveDrag();
        closed = true;
        renderer.close();
        super.close(force);
    }

    @Override
    public void setFocus(boolean enable) {
        focusUtil.setFocused(enable);
    }

    @Override
    protected CefBrowserWindowless createDevToolsBrowserWindowless(
            CefClient client,
            String url,
            CefRequestContext context,
            CefBrowserWindowless parent,
            Point inspectAt
    ) {
        return new GrapheneBrowser(
                client,
                url == null ? "about:blank" : url,
                false,
                context,
                new CefBrowserSettings(),
                BrowserSurfaceFrameScheduling.AUTOMATIC,
                false,
                parent,
                inspectAt
        );
    }

    public void render(
            GuiGraphicsExtractor graphics,
            int x,
            int y,
            int width,
            int height,
            int sourceX,
            int sourceY,
            int sourceWidth,
            int sourceHeight
    ) {
        requestRenderDrivenFrame();
        syncRequestedSize();
        renderer.render(
                graphics,
                paintBuffer.snapshot(renderer.mainUploadedVersion(), renderer.popupUploadedVersion()),
                x,
                y,
                width,
                height,
                sourceX,
                sourceY,
                sourceWidth,
                sourceHeight
        );
        if (GrapheneOpenTrace.isActive()) {
            GrapheneOpenTrace.drawn(this, renderer.mainUploadedVersion());
        }
    }

    public BrowserSurfaceTextureFrame prepareMainFrameTexture(
            int sourceX,
            int sourceY,
            int sourceWidth,
            int sourceHeight
    ) {
        requestRenderDrivenFrame();
        syncRequestedSize();
        return renderer.prepareMainFrameTexture(
                paintBuffer.snapshot(renderer.mainUploadedVersion(), renderer.popupUploadedVersion()),
                sourceX,
                sourceY,
                sourceWidth,
                sourceHeight
        );
    }

    /** Resizes the browser to lay out at its physical size, with a device scale factor of 1. */
    public void wasResizedTo(int width, int height) {
        wasResizedTo(GrapheneBrowserViewGeometry.physical(width, height));
    }

    /**
     * Resizes the browser to a view: it lays out at the view (DIP) size and paints at the physical size. A change of
     * only the device scale factor counts as a resize too, since CEF re-reads the screen info when it is resized.
     */
    public void wasResizedTo(GrapheneBrowserViewGeometry geometry) {
        Objects.requireNonNull(geometry, "geometry");
        if (frameScheduling == BrowserSurfaceFrameScheduling.RENDER_DRIVEN) {
            viewState = ViewState.of(geometry);
            super.wasResized(geometry.viewWidth(), geometry.viewHeight());
            return;
        }

        requestedGeometry = geometry;
        resizeRequested = true;
        if (!resizeInFlight) {
            syncRequestedSize();
        }
    }

    public void mouseMoved(int x, int y, int modifiers) {
        inputBridge.mouseMoved(this, x, y, modifiers);
    }

    public void mouseExited(int x, int y, int modifiers) {
        inputBridge.mouseExited(this, x, y, modifiers);
    }

    public void mouseDragged(double x, double y, int button) {
        inputBridge.mouseDragged(this, x, y, button);
    }

    void dragUpdated(int x, int y, int modifiers) {
        synchronized (dragSessionLock) {
            if (activeDragData == null) {
                return;
            }

            Point point = new Point(x, y);
            if (!dragTargetEntered) {
                dragTargetDragEnter(activeDragData, point, modifiers, activeDragMask);
                dragTargetEntered = true;
                return;
            }

            dragTargetDragOver(point, modifiers, activeDragMask);
        }
    }

    void dragCompleted(int x, int y, int modifiers) {
        synchronized (dragSessionLock) {
            if (activeDragData == null) {
                return;
            }

            Point point = new Point(x, y);
            if (!dragTargetEntered) {
                dragTargetDragEnter(activeDragData, point, modifiers, activeDragMask);
                dragTargetEntered = true;
            }

            dragTargetDrop(point, modifiers);
            dragSourceEndedAt(point, preferredDragOperation(activeDragMask));
            dragSourceSystemDragEnded();
            clearActiveDragSessionLocked();
        }
    }

    void cancelActiveDrag() {
        synchronized (dragSessionLock) {
            closeActiveDragSessionLocked();
        }
    }

    public void mouseInteracted(int x, int y, int modifiers, int button, boolean pressed, int clickCount) {
        inputBridge.mouseInteracted(this, x, y, modifiers, button, pressed, clickCount);
    }

    public void mouseScrolled(int x, int y, int modifiers, int amount, int rotation) {
        inputBridge.mouseScrolled(this, x, y, modifiers, amount, rotation);
    }

    public void keyTyped(char character, int modifiers) {
        inputBridge.keyTyped(this, character, modifiers);
    }

    public void keyEventByKeyCode(int keyCode, int scanCode, int modifiers, boolean pressed) {
        inputBridge.keyEventByKeyCode(this, keyCode, scanCode, modifiers, pressed);
    }

    void dispatchMouseEvent(CefMouseEvent event) {
        sendCefMouseEvent(event);
    }

    void dispatchMouseWheelEvent(CefMouseWheelEvent event) {
        sendCefMouseWheelEvent(event);
    }

    void dispatchCefKeyEvent(CefKeyEvent event) {
        sendCefKeyEvent(event);
    }

    public void onTitleChange(String ignoredTitle) {
        // Title changes are currently not surfaced through Graphene's browser surface API.
    }

    public CursorType getRequestedCursor() {
        return switch (cursorType) {
            case Cursor.CROSSHAIR_CURSOR -> CursorTypes.CROSSHAIR;
            case Cursor.TEXT_CURSOR -> CursorTypes.IBEAM;
            case Cursor.HAND_CURSOR -> CursorTypes.POINTING_HAND;
            case Cursor.N_RESIZE_CURSOR,
                 Cursor.S_RESIZE_CURSOR -> CursorTypes.RESIZE_NS;
            case Cursor.E_RESIZE_CURSOR,
                 Cursor.W_RESIZE_CURSOR -> CursorTypes.RESIZE_EW;
            case Cursor.NE_RESIZE_CURSOR,
                 Cursor.NW_RESIZE_CURSOR,
                 Cursor.SE_RESIZE_CURSOR,
                 Cursor.SW_RESIZE_CURSOR,
                 Cursor.MOVE_CURSOR -> CursorTypes.RESIZE_ALL;
            default -> CursorTypes.ARROW;
        };
    }

    public void executeScript(String script) {
        Objects.requireNonNull(script, "script");
        executeJavaScript(script, currentUrl(), 0);
    }

    public void executeScript(String script, String url) {
        Objects.requireNonNull(script, "script");
        Objects.requireNonNull(url, "url");
        executeJavaScript(script, url, 0);
    }

    public boolean hasVisibleContent() {
        return paintBuffer.hasVisibleContent();
    }

    public Optional<BrowserSurfacePerformanceSnapshot> performanceSnapshot() {
        return performanceMetrics == null
                ? Optional.empty()
                : Optional.of(performanceMetrics.snapshot());
    }

    public String currentUrl() {
        String currentUrl = getURL();
        if (currentUrl == null || currentUrl.isBlank()) {
            return "about:blank";
        }

        return currentUrl;
    }

    private void setNativeFocus(boolean enable) {
        super.setFocus(enable);
    }

    private void syncRequestedSize() {
        if (closed || (resizeInFlight && !resizeFrameArrived()) || !resizeRequested) {
            return;
        }

        resizeRequested = false;
        GrapheneBrowserViewGeometry geometry = requestedGeometry;
        if (viewState.geometry().equals(geometry)) {
            return;
        }

        viewState = ViewState.of(geometry);
        GraphenePaintBuffer.MainFrameInfo latestFrame = paintBuffer.latestMainFrameInfo();
        inFlightBaseVersion = latestFrame == null ? -1L : latestFrame.version();
        resizeInFlight = true;
        inFlightSinceNanos = System.nanoTime();
        lastResizeRecoveryNanos = inFlightSinceNanos;
        super.wasResized(geometry.viewWidth(), geometry.viewHeight());
    }

    private boolean resizeFrameArrived() {
        GraphenePaintBuffer.MainFrameInfo latestFrame = paintBuffer.latestMainFrameInfo();
        // Painted frames are physical pixels; the view rect is in DIPs when a device scale is set.
        if (latestFrame != null
                && latestFrame.version() > inFlightBaseVersion
                && viewState.geometry().matchesPaintedFrame(latestFrame.width(), latestFrame.height())) {
            resizeInFlight = false;
            return true;
        }

        long now = System.nanoTime();
        if (now - inFlightSinceNanos >= RESIZE_HOLD_TIMEOUT_NANOS) {
            resizeInFlight = false;
            return true;
        }

        if (now - lastResizeRecoveryNanos >= RESIZE_RECOVERY_INTERVAL_NANOS) {
            lastResizeRecoveryNanos = now;
            invalidate();
        }
        return false;
    }

    private void requestRenderDrivenFrame() {
        if (frameScheduling != BrowserSurfaceFrameScheduling.RENDER_DRIVEN || closed) {
            return;
        }

        sendExternalBeginFrame();
        if (performanceMetrics != null) {
            performanceMetrics.recordExternalBeginFrame();
        }
    }

    private void createBrowserIfRequired() {
        if (getNativeRef("CefBrowser") != 0L) {
            return;
        }

        if (getParentBrowser() == null) {
            createBrowser(getClient(), McClient.nativeWindowHandle(), getUrl(), true, transparent, null, getRequestContext());
        }
    }

    private void closeActiveDragSessionLocked() {
        if (activeDragData == null) {
            return;
        }

        if (dragTargetEntered) {
            dragTargetDragLeave();
        }

        dragSourceSystemDragEnded();
        clearActiveDragSessionLocked();
    }

    private void clearActiveDragSessionLocked() {
        if (activeDragData != null) {
            activeDragData.dispose();
            activeDragData = null;
        }

        activeDragMask = CefDragData.DragOperations.DRAG_OPERATION_NONE;
        dragTargetEntered = false;
    }

    /** The view geometry and its DIP rect, swapped together; the rect is never mutated after construction. */
    private record ViewState(GrapheneBrowserViewGeometry geometry, Rectangle viewRect) {
        private static ViewState of(GrapheneBrowserViewGeometry geometry) {
            return new ViewState(geometry, new Rectangle(0, 0, geometry.viewWidth(), geometry.viewHeight()));
        }
    }

}
