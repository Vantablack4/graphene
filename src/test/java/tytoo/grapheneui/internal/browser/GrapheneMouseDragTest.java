package tytoo.grapheneui.internal.browser;

import com.mojang.blaze3d.platform.InputConstants;
import org.cef.input.CefMouseEvent;
import org.cef.misc.EventFlags;
import org.junit.jupiter.api.Test;
import tytoo.grapheneui.api.bridge.GrapheneBridge;

import java.awt.Point;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pages end a drag when an event says the left button is up. */
final class GrapheneMouseDragTest {
    private static final int LEFT = EventFlags.EVENTFLAG_LEFT_MOUSE_BUTTON;
    private static final int RIGHT = EventFlags.EVENTFLAG_RIGHT_MOUSE_BUTTON;

    private final RecordingBrowser browser = new RecordingBrowser();
    private final GrapheneFocusUtil focus = new GrapheneFocusUtil(focused -> {
    });
    private final GrapheneWebViewInputController controller = new GrapheneWebViewInputController(
            browser,
            focus,
            (GrapheneBridge) Proxy.newProxyInstance(
                    GrapheneMouseDragTest.class.getClassLoader(), new Class<?>[]{GrapheneBridge.class}, (proxy, method, args) -> null),
            false,
            false
    );

    @Test
    void anotherButtonDoesNotLetGoOfTheLeftOne() {
        focus.setFocused(true);
        controller.onMouseClicked(InputConstants.MOUSE_BUTTON_LEFT, false, new Point(1, 1));
        controller.onMouseClicked(InputConstants.MOUSE_BUTTON_RIGHT, false, new Point(2, 2));
        controller.updateMousePosition(new Point(3, 3));
        controller.onMouseReleased(InputConstants.MOUSE_BUTTON_RIGHT, new Point(4, 4));
        controller.onMouseReleased(InputConstants.MOUSE_BUTTON_LEFT, new Point(5, 5));
        controller.updateMousePosition(new Point(6, 6));

        assertEquals(List.of(LEFT, LEFT | RIGHT, LEFT, LEFT, 0, 0), browser.buttons);
    }

    @Test
    void aViewThatLosesFocusLetsGoOfTheButton() {
        focus.setFocused(true);
        controller.onMouseClicked(InputConstants.MOUSE_BUTTON_LEFT, false, new Point(1, 1));
        focus.setFocused(false);
        controller.onFocusChanged(false);
        controller.updateMousePosition(new Point(2, 2));

        assertEquals(List.of(LEFT, 0), browser.buttons);
    }

    private static final class RecordingBrowser extends GrapheneBrowser {
        private final List<Integer> buttons = new ArrayList<>();

        private RecordingBrowser() {
            super(null, "about:blank", false, null);
        }

        @Override
        void dispatchMouseEvent(CefMouseEvent event) {
            buttons.add(event.modifiers & (LEFT | RIGHT));
        }
    }
}
