package tytoo.grapheneui.api.widget;

import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.api.bridge.GrapheneBridge;
import tytoo.grapheneui.api.nativeui.GrapheneNativeSlots;
import tytoo.grapheneui.api.surface.BrowserSurface;
import tytoo.grapheneui.api.surface.BrowserSurfaceConfig;
import tytoo.grapheneui.api.surface.BrowserSurfaceInputAdapter;
import tytoo.grapheneui.api.surface.GrapheneLoadListener;
import tytoo.grapheneui.internal.cef.startup.GrapheneStartupPlaceholder;
import tytoo.grapheneui.internal.screen.GrapheneScreenBridge;
import tytoo.grapheneui.internal.surface.GrapheneSurfaceTooltips;

import java.io.Closeable;
import java.util.Objects;

/**
 * A widget that displays a web view using a {@link BrowserSurface}.
 * The widget handles rendering the surface and forwarding input events to it.
 * While Graphene is still starting, the widget draws a native placeholder and ignores input; its bridge already
 * accepts handlers and queues events, which reach the page once it loads.
 */
public class GrapheneWebViewWidget extends AbstractWidget implements Closeable {
    private static final String DEFAULT_URL = "about:blank";

    private final Screen screen;
    private final BrowserSurface surface;
    private final BrowserSurfaceInputAdapter inputAdapter;

    @SuppressWarnings("unused")
    public GrapheneWebViewWidget(Screen screen, int x, int y, int width, int height, Component message) {
        this(screen, x, y, width, height, message, DEFAULT_URL);
    }

    public GrapheneWebViewWidget(Screen screen, int x, int y, int width, int height, Component message, String url) {
        this(screen, x, y, width, height, message, url, BrowserSurfaceConfig.defaults());
    }

    public GrapheneWebViewWidget(
            Screen screen,
            int x,
            int y,
            int width,
            int height,
            Component message,
            String url,
            BrowserSurfaceConfig config
    ) {
        this(
                screen,
                x,
                y,
                width,
                height,
                message,
                BrowserSurface.builder()
                        .url(url)
                        .surfaceSize(width, height)
                        .config(Objects.requireNonNull(config, "config"))
                        .build()
        );
    }

    public GrapheneWebViewWidget(Screen screen, int x, int y, int width, int height, Component message, BrowserSurface surface) {
        super(x, y, width, height, message);
        this.screen = screen;
        this.surface = Objects.requireNonNull(surface, "surface");
        this.inputAdapter = new BrowserSurfaceInputAdapter(this.surface);

        if (!(screen instanceof GrapheneScreenBridge screenBridge)) {
            throw new IllegalStateException("Screen does not implement GrapheneScreenBridge: " + screen.getClass().getName());
        }

        screenBridge.graphene$addWebViewWidget(this);
        this.surface.setOwner(this);
        this.surface.setSurfaceSize(width, height);
    }

    public BrowserSurface getSurface() {
        return surface;
    }

    public GrapheneBridge bridge() {
        return surface.bridge();
    }

    public GrapheneNativeSlots nativeSlots() {
        return surface.nativeSlots();
    }

    @SuppressWarnings("unused")
    public void addLoadListener(GrapheneLoadListener loadListener) {
        surface.addLoadListener(loadListener);
    }

    public BrowserSurface.Subscription subscribeLoadListener(GrapheneLoadListener loadListener) {
        return surface.subscribeLoadListener(loadListener);
    }

    public void removeLoadListener(GrapheneLoadListener loadListener) {
        surface.removeLoadListener(loadListener);
    }

    public void loadUrl(String url) {
        surface.loadUrl(url);
    }

    public void goBack() {
        surface.goBack();
    }

    public void goForward() {
        surface.goForward();
    }

    public void reload() {
        surface.reload();
    }

    public void requestKeyboardFocus() {
        // Screen#setFocused only updates the child when the focused widget changes.
        // If this web view is already the screen's focused widget, clicking an input inside it
        // still needs to reassert native CEF focus or some pages stop painting the caret.
        if (screen.getFocused() == this) {
            setFocused(true);
            return;
        }

        screen.setFocused(this);
    }

    public String currentUrl() {
        return surface.currentUrl();
    }

    public boolean canGoBack() {
        return surface.canGoBack();
    }

    public boolean canGoForward() {
        return surface.canGoForward();
    }

    public boolean isStarting() {
        return surface.isStarting();
    }

    public boolean hasFailed() {
        return surface.hasFailed();
    }

    @Override
    protected void extractWidgetRenderState(@NonNull GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        if (!surface.tryCreateBrowser()) {
            if (surface.isStarting() || surface.hasFailed()) {
                drawStartupPlaceholder(graphics);
            }

            return;
        }

        if (!inputAdapter.isPrimaryPointerButtonDown() && isMouseOver(mouseX, mouseY)) {
            inputAdapter.mouseMoved(localX(mouseX), localY(mouseY), getWidth(), getHeight());
        } else if (!inputAdapter.isPrimaryPointerButtonDown()) {
            inputAdapter.mouseExited();
        }

        if (surface.isLoading()) {
            drawLoadingOverlay(graphics);
        }

        if (isMouseOver(mouseX, mouseY)) {
            surface.nativeSlots().setPointer(mouseX, mouseY);
        } else {
            surface.nativeSlots().clearPointer();
        }

        surface.render(graphics, getX(), getY(), getWidth(), getHeight());
        GrapheneSurfaceTooltips.draw(graphics, surface, getX(), getY(), getWidth(), getHeight());

        if (isMouseOver(mouseX, mouseY)) {
            graphics.requestCursor(surface.getRequestedCursor());
        }
    }

    /**
     * Draws the placeholder shown while Graphene is still starting, for example while the CEF natives download
     * on first launch, or when the surface could not create its browser.
     *
     * <p>The default implementation dims the widget and shows the startup status. Override this method to
     * provide a custom placeholder.</p>
     */
    protected void drawStartupPlaceholder(@NonNull GuiGraphicsExtractor graphics) {
        GrapheneStartupPlaceholder.draw(graphics, getX(), getY(), getWidth(), getHeight(), surface.hasFailed());
    }

    /**
     * Draws a loading overlay while the browser surface is loading.
     *
     * <p>The default implementation is a no-op. Override this method to provide a custom loading
     * indicator.</p>
     */
    protected void drawLoadingOverlay(@SuppressWarnings("unused") @NonNull GuiGraphicsExtractor graphics) {
        // Intentionally empty: subclasses can override this hook to draw custom loading UI.
    }

    @Override
    protected void updateWidgetNarration(@NonNull NarrationElementOutput narrationElementOutput) {
        // No narration for web view widget
    }

    /**
     * A page stays under the pointer while keys are pressed. Vanilla widgets let go of it after Enter, Space, Tab or an
     * arrow until the mouse has moved a little, which would end the page's hover and tooltips.
     */
    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return isActive() && areCoordinatesInRectangle(mouseX, mouseY);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX, mouseY);
        inputAdapter.mouseMoved(localX(mouseX), localY(mouseY), getWidth(), getHeight());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent mouseButtonEvent, boolean isDoubleClick) {
        if (!isMouseOver(mouseButtonEvent.x(), mouseButtonEvent.y())) {
            return super.mouseClicked(mouseButtonEvent, isDoubleClick);
        }

        requestKeyboardFocus();
        inputAdapter.mouseClicked(
                mouseButtonEvent.button(),
                isDoubleClick,
                localX(mouseButtonEvent.x()),
                localY(mouseButtonEvent.y()),
                getWidth(),
                getHeight()
        );
        return true;
    }

    @Override
    public void setFocused(boolean focused) {
        super.setFocused(focused);
        inputAdapter.setFocused(focused);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent mouseButtonEvent) {
        return inputAdapter.mouseReleased(
                mouseButtonEvent.button(),
                localX(mouseButtonEvent.x()),
                localY(mouseButtonEvent.y()),
                getWidth(),
                getHeight()
        );
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent mouseButtonEvent, double dragX, double dragY) {
        return inputAdapter.mouseDragged(
                mouseButtonEvent.button(),
                localX(mouseButtonEvent.x()),
                localY(mouseButtonEvent.y()),
                getWidth(),
                getHeight()
        );
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!isMouseOver(mouseX, mouseY)) {
            return false;
        }

        inputAdapter.mouseScrolled(localX(mouseX), localY(mouseY), scrollX, scrollY, getWidth(), getHeight());
        return true;
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent keyEvent) {
        keepPointer();
        return inputAdapter.keyPressed(keyEvent);
    }

    @Override
    public boolean keyReleased(@NonNull KeyEvent keyEvent) {
        keepPointer();
        return inputAdapter.keyReleased(keyEvent);
    }

    /**
     * The game hides the pointer when Tab, Enter, Space or an arrow moves through its own widgets. In a page those keys
     * belong to the page, and the pointer stays.
     */
    private static void keepPointer() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.getLastInputType().isMouse()) {
            minecraft.setLastInputType(InputType.MOUSE);
        }
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent characterEvent) {
        return inputAdapter.charTyped(characterEvent);
    }

    @Override
    public void setSize(int width, int height) {
        super.setSize(width, height);
        surface.setSurfaceSize(width, height);
    }

    @Override
    public void setWidth(int width) {
        super.setWidth(width);
        surface.setSurfaceSize(width, getHeight());
    }

    @Override
    public void setHeight(int height) {
        super.setHeight(height);
        surface.setSurfaceSize(getWidth(), height);
    }

    public void handleScreenResize() {
        surface.setSurfaceSize(getWidth(), getHeight());
    }

    @Override
    public void close() {
        if (screen instanceof GrapheneScreenBridge screenBridge) {
            screenBridge.graphene$removeWebViewWidget(this);
        }

        GrapheneSurfaceTooltips.clear(surface);
        GrapheneCore.closeOwnedSurfaces(this);
    }

    private double localX(double mouseX) {
        return mouseX - getX();
    }

    private double localY(double mouseY) {
        return mouseY - getY();
    }
}
