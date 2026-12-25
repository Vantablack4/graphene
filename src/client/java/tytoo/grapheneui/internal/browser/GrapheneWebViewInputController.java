package tytoo.grapheneui.internal.browser;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import tytoo.grapheneui.api.bridge.GrapheneBridge;
import tytoo.grapheneui.internal.input.GrapheneInputModifierUtil;
import tytoo.grapheneui.internal.input.keyboard.GrapheneKeyboardInputBridge;

import java.awt.*;
import java.util.Objects;

public final class GrapheneWebViewInputController {
    private static final int MAX_CLICK_COUNT = 3;
    private static final int WHEEL_DELTA_PER_STEP = 120;
    private static final double ZOOM_LEVEL_STEP = 0.2D;
    private static final double MIN_ZOOM_LEVEL = -10.0D;
    private static final double MAX_ZOOM_LEVEL = 10.0D;
    private static final int FIRST_SIDE_MOUSE_BUTTON = InputConstants.MOUSE_BUTTON_4;
    private static final int LAST_SIDE_MOUSE_BUTTON = InputConstants.MOUSE_BUTTON_8;
    private static final String MOUSE_SIDE_BUTTON_CHANNEL = "graphene:mouse:button";

    private final GrapheneBrowser browser;
    private final GrapheneFocusUtil focusUtil;
    private final GrapheneBridge bridge;
    private final boolean zoomAllowed;
    private final boolean altF4CloseAllowed;
    private int lastBrowserMouseX = Integer.MIN_VALUE;
    private int lastBrowserMouseY = Integer.MIN_VALUE;
    private int lastMouseModifiers = Integer.MIN_VALUE;
    private boolean primaryPointerButtonDown;
    private int lastClickButton = -1;
    private int clickCount;
    private int pressedButton = -1;
    private int pressedClickCount = 1;

    public GrapheneWebViewInputController(
            GrapheneBrowser browser,
            GrapheneFocusUtil focusUtil,
            GrapheneBridge bridge,
            boolean zoomAllowed,
            boolean altF4CloseAllowed
    ) {
        this.browser = Objects.requireNonNull(browser, "browser");
        this.focusUtil = Objects.requireNonNull(focusUtil, "focusUtil");
        this.bridge = Objects.requireNonNull(bridge, "bridge");
        this.zoomAllowed = zoomAllowed;
        this.altF4CloseAllowed = altF4CloseAllowed;
    }

    public boolean isPrimaryPointerButtonDown() {
        return primaryPointerButtonDown;
    }

    public void updateMousePosition(Point browserPoint) {
        int modifiers = GrapheneInputModifierUtil.currentModifiers();
        if (browserPoint.x == lastBrowserMouseX && browserPoint.y == lastBrowserMouseY && modifiers == lastMouseModifiers) {
            return;
        }

        lastBrowserMouseX = browserPoint.x;
        lastBrowserMouseY = browserPoint.y;
        lastMouseModifiers = modifiers;
        browser.mouseMoved(browserPoint.x, browserPoint.y, modifiers);
    }

    /**
     * Tells the page the pointer left the view, so hover state clears. Does nothing when the pointer is not inside,
     * so callers may call it every frame the pointer is outside.
     */
    public void onMouseExited() {
        if (lastBrowserMouseX == Integer.MIN_VALUE && lastBrowserMouseY == Integer.MIN_VALUE) {
            return;
        }

        lastMouseModifiers = Integer.MIN_VALUE;
        int browserMouseX = lastBrowserMouseX == Integer.MIN_VALUE ? 0 : lastBrowserMouseX;
        int browserMouseY = lastBrowserMouseY == Integer.MIN_VALUE ? 0 : lastBrowserMouseY;
        lastBrowserMouseX = Integer.MIN_VALUE;
        lastBrowserMouseY = Integer.MIN_VALUE;
        browser.mouseExited(browserMouseX, browserMouseY, GrapheneInputModifierUtil.currentModifiers());
    }

    public void onMouseClicked(int button, boolean isDoubleClick, Point browserPoint) {
        // After another button the game no longer reports the left one's drag, so the view has to follow the pointer itself.
        primaryPointerButtonDown = button == InputConstants.MOUSE_BUTTON_LEFT;
        int currentClickCount = resolveClickCount(button, isDoubleClick);
        pressedButton = button;
        pressedClickCount = currentClickCount;
        int modifiers = GrapheneInputModifierUtil.currentModifiers();
        browser.mouseInteracted(browserPoint.x, browserPoint.y, modifiers, button, true, currentClickCount);
        emitSideMouseButtonEvent(button, true);
    }

    public boolean onMouseReleased(int button, Point browserPoint) {
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            primaryPointerButtonDown = false;
        }

        int modifiers = GrapheneInputModifierUtil.currentModifiers();
        int cefModifiers = GrapheneInputModifierUtil.toCefCommonModifiers(modifiers);

        if (!focusUtil.isFocused()) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                browser.cancelActiveDrag();
            }
            return false;
        }

        emitSideMouseButtonEvent(button, false);
        int releaseClickCount = button == pressedButton ? pressedClickCount : 1;
        browser.mouseInteracted(browserPoint.x, browserPoint.y, modifiers, button, false, releaseClickCount);
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            browser.dragCompleted(browserPoint.x, browserPoint.y, cefModifiers);
        }
        if (button == pressedButton) {
            pressedButton = -1;
            pressedClickCount = 1;
        }

        return true;
    }

    public boolean onMouseDragged(int button, Point browserPoint) {
        if (!focusUtil.isFocused()) {
            return false;
        }

        lastBrowserMouseX = browserPoint.x;
        lastBrowserMouseY = browserPoint.y;
        browser.mouseDragged(browserPoint.x, browserPoint.y, button);
        browser.dragUpdated(browserPoint.x, browserPoint.y, currentCefModifiers());
        return true;
    }

    public void onMouseScrolled(Point browserPoint, int delta, int rotation) {
        int modifiers = GrapheneInputModifierUtil.currentModifiers();
        int wheelDelta = delta * rotation;
        if (GrapheneInputModifierUtil.isEditShortcutModifierDown(modifiers) && wheelDelta != 0) {
            if (zoomAllowed) {
                applyZoomDelta(wheelDelta);
            }
            return;
        }

        browser.mouseScrolled(browserPoint.x, browserPoint.y, modifiers, delta, rotation);
    }

    /**
     * Scrolls both axes at once, in CEF wheel units (120 per step; positive {@code deltaX} scrolls left, positive
     * {@code deltaY} scrolls up). Ctrl with a vertical delta still zooms, as {@link #onMouseScrolled} does.
     */
    public void onMouseScrolledXY(Point browserPoint, int deltaX, int deltaY) {
        int modifiers = GrapheneInputModifierUtil.currentModifiers();
        if (GrapheneInputModifierUtil.isEditShortcutModifierDown(modifiers) && deltaY != 0) {
            if (zoomAllowed) {
                applyZoomDelta(deltaY);
            }
            return;
        }

        GrapheneInputBridge.mouseWheel(browser, browserPoint.x, browserPoint.y, modifiers, deltaX, deltaY);
    }

    public void onKeyPressed(KeyEvent keyEvent) {
        onKeyPressed(keyEvent.key(), keyEvent.keycode(), keyEvent.modifiers());
    }

    public void onKeyReleased(KeyEvent keyEvent) {
        onKeyReleased(keyEvent.key(), keyEvent.keycode(), keyEvent.modifiers());
    }

    public void onKeyPressed(int keyCode, int layoutKeyCode, int modifiers) {
        onKeyEvent(keyCode, layoutKeyCode, modifiers, true);
    }

    public void onKeyReleased(int keyCode, int layoutKeyCode, int modifiers) {
        onKeyEvent(keyCode, layoutKeyCode, modifiers, false);
    }

    private void onKeyEvent(int keyCode, int layoutKeyCode, int modifiers, boolean pressed) {
        int systemModifiers = GrapheneInputModifierUtil.withSystemControl(modifiers);
        if (shouldBlockShortcut(keyCode, systemModifiers)) {
            return;
        }

        browser.keyEventByKeyCode(keyCode, layoutKeyCode, systemModifiers, pressed);
    }

    public void onCharacterTyped(CharacterEvent characterEvent) {
        int modifiers = GrapheneInputModifierUtil.currentModifiers();
        for (char character : GrapheneKeyboardInputBridge.typedChars(characterEvent.codepoint())) {
            browser.keyTyped(character, modifiers);
        }
    }

    public void onFocusChanged(boolean focused) {
        if (focused) {
            return;
        }

        browser.cancelActiveDrag();
        primaryPointerButtonDown = false;
        pressedButton = -1;
        pressedClickCount = 1;
    }

    private int resolveClickCount(int button, boolean isDoubleClick) {
        if (!isDoubleClick || button != lastClickButton) {
            clickCount = 1;
        } else {
            clickCount = Math.min(clickCount + 1, MAX_CLICK_COUNT);
        }

        lastClickButton = button;
        return clickCount;
    }

    private void applyZoomDelta(int wheelDelta) {
        int stepCount = Math.max(1, Math.abs(wheelDelta) / WHEEL_DELTA_PER_STEP);
        double direction = Math.signum(wheelDelta);
        double currentZoomLevel = browser.getZoomLevel();
        double nextZoomLevel = clampZoomLevel(currentZoomLevel + direction * ZOOM_LEVEL_STEP * stepCount);
        if (Double.compare(nextZoomLevel, currentZoomLevel) == 0) {
            return;
        }

        browser.setZoomLevel(nextZoomLevel);
    }

    private double clampZoomLevel(double zoomLevel) {
        return Math.clamp(zoomLevel, MIN_ZOOM_LEVEL, MAX_ZOOM_LEVEL);
    }

    private boolean shouldBlockShortcut(int keyCode, int modifiers) {
        if (!zoomAllowed && GrapheneWebViewShortcutPolicy.isZoomShortcut(keyCode, modifiers)) {
            return true;
        }

        return !altF4CloseAllowed && GrapheneWebViewShortcutPolicy.isAltF4Shortcut(keyCode, modifiers);
    }

    private void emitSideMouseButtonEvent(int button, boolean pressed) {
        if (!isSideMouseButton(button)) {
            return;
        }

        try {
            bridge.emit(MOUSE_SIDE_BUTTON_CHANNEL, sideMouseButtonPayload(button, pressed));
        } catch (IllegalStateException ignored) {
            // Ignore events while the bridge is shutting down.
        }
    }

    private boolean isSideMouseButton(int button) {
        return button >= FIRST_SIDE_MOUSE_BUTTON && button <= LAST_SIDE_MOUSE_BUTTON;
    }

    /** Pages know the side buttons as 3 (back), 4 (forward) and up; Minecraft counts from 1, so there they are 4 and up. */
    static String sideMouseButtonPayload(int button, boolean pressed) {
        return "{\"button\":" + (button - 1) + ",\"pressed\":" + pressed + "}";
    }

    private int currentCefModifiers() {
        return GrapheneInputModifierUtil.toCefCommonModifiers(GrapheneInputModifierUtil.currentModifiers());
    }
}
