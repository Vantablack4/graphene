package tytoo.grapheneui.internal.browser;

import com.mojang.blaze3d.platform.InputConstants;
import org.cef.input.CefMouseEvent;
import org.cef.input.CefMouseWheelEvent;
import org.cef.misc.EventFlags;
import tytoo.grapheneui.internal.input.GrapheneInputModifierUtil;
import tytoo.grapheneui.internal.input.keyboard.GrapheneKeyboardInputBridge;

import java.awt.*;

final class GrapheneInputBridge {
    private final Component uiComponent = new Component() {
    };
    private final GrapheneKeyboardInputBridge keyboardInputBridge = new GrapheneKeyboardInputBridge();
    private boolean leftButtonDown;

    static int remapMouseCode(int button) {
        return switch (button) {
            case InputConstants.MOUSE_BUTTON_LEFT -> CefMouseEvent.BUTTON_LEFT;
            case InputConstants.MOUSE_BUTTON_RIGHT -> CefMouseEvent.BUTTON_RIGHT;
            case InputConstants.MOUSE_BUTTON_MIDDLE -> CefMouseEvent.BUTTON_MIDDLE;
            default -> CefMouseEvent.BUTTON_NONE;
        };
    }

    private static int toCefMouseModifiers(int modifiers) {
        return GrapheneInputModifierUtil.toCefCommonModifiers(modifiers);
    }

    private static int toCefButtonDownModifier(int button) {
        return switch (remapMouseCode(button)) {
            case CefMouseEvent.BUTTON_LEFT -> EventFlags.EVENTFLAG_LEFT_MOUSE_BUTTON;
            case CefMouseEvent.BUTTON_MIDDLE -> EventFlags.EVENTFLAG_MIDDLE_MOUSE_BUTTON;
            case CefMouseEvent.BUTTON_RIGHT -> EventFlags.EVENTFLAG_RIGHT_MOUSE_BUTTON;
            default -> EventFlags.EVENTFLAG_NONE;
        };
    }

    Component uiComponent() {
        return uiComponent;
    }

    void releaseLeftButton() {
        leftButtonDown = false;
    }

    /** Pages end a drag at the first event that does not name the left button. */
    private int withLeftButton(int cefModifiers) {
        return leftButtonDown ? cefModifiers | EventFlags.EVENTFLAG_LEFT_MOUSE_BUTTON : cefModifiers;
    }

    void mouseMoved(GrapheneBrowser browser, int x, int y, int modifiers) {
        int cefModifiers = withLeftButton(toCefMouseModifiers(modifiers));
        CefMouseEvent event = new CefMouseEvent(
                CefMouseEvent.MOUSEEVENT_MOVED,
                x,
                y,
                cefModifiers,
                CefMouseEvent.BUTTON_NONE,
                1
        );
        browser.dispatchMouseEvent(event);
    }

    void mouseExited(GrapheneBrowser browser, int x, int y, int modifiers) {
        int cefModifiers = withLeftButton(toCefMouseModifiers(modifiers));
        CefMouseEvent event = new CefMouseEvent(
                CefMouseEvent.MOUSEEVENT_EXITED,
                x,
                y,
                cefModifiers,
                CefMouseEvent.BUTTON_NONE,
                1
        );
        browser.dispatchMouseEvent(event);
    }

    void mouseDragged(GrapheneBrowser browser, double x, double y, int button) {
        int cefModifiers = withLeftButton(toCefButtonDownModifier(button));
        CefMouseEvent event = new CefMouseEvent(
                CefMouseEvent.MOUSEEVENT_DRAGGED,
                (int) x,
                (int) y,
                cefModifiers,
                CefMouseEvent.BUTTON_NONE,
                1
        );
        browser.dispatchMouseEvent(event);
    }

    void mouseInteracted(GrapheneBrowser browser, int x, int y, int modifiers, int button, boolean pressed, int clickCount) {
        int cefButton = remapMouseCode(button);
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            leftButtonDown = pressed;
        }

        int cefModifiers = withLeftButton(toCefMouseModifiers(modifiers));
        if (pressed) {
            cefModifiers |= toCefButtonDownModifier(button);
        }

        CefMouseEvent event = new CefMouseEvent(
                pressed ? CefMouseEvent.MOUSEEVENT_PRESSED : CefMouseEvent.MOUSEEVENT_RELEASED,
                x,
                y,
                cefModifiers,
                cefButton,
                clickCount
        );
        browser.dispatchMouseEvent(event);
    }

    void mouseScrolled(GrapheneBrowser browser, int x, int y, int modifiers, int amount, int rotation) {
        int cefModifiers = toCefMouseModifiers(modifiers);
        int delta = amount * rotation;
        int deltaX;
        int deltaY;
        if ((cefModifiers & EventFlags.EVENTFLAG_SHIFT_DOWN) != 0) {
            deltaX = delta;
            deltaY = 0;
        } else {
            deltaX = 0;
            deltaY = delta;
        }

        CefMouseWheelEvent event = new CefMouseWheelEvent(
                x,
                y,
                cefModifiers,
                deltaX,
                deltaY
        );
        browser.dispatchMouseWheelEvent(event);
    }

    /**
     * Dispatches a wheel event with explicit deltas in both axes (CEF units, 120 per step).
     */
    static void mouseWheel(GrapheneBrowser browser, int x, int y, int modifiers, int deltaX, int deltaY) {
        browser.dispatchMouseWheelEvent(new CefMouseWheelEvent(x, y, toCefMouseModifiers(modifiers), deltaX, deltaY));
    }

    void keyTyped(GrapheneBrowser browser, char character, int modifiers) {
        keyboardInputBridge.keyTyped(browser::dispatchCefKeyEvent, character, modifiers);
    }

    void keyEventByKeyCode(GrapheneBrowser browser, int keyCode, int layoutKeyCode, int modifiers, boolean pressed) {
        keyboardInputBridge.keyEventByKeyCode(browser::dispatchCefKeyEvent, keyCode, layoutKeyCode, modifiers, pressed);
    }
}
