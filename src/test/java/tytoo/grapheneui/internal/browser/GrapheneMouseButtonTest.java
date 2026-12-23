package tytoo.grapheneui.internal.browser;

import com.mojang.blaze3d.platform.InputConstants;
import org.cef.input.CefMouseEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GrapheneMouseButtonTest {
    @Test
    void theThreeButtonsReachThePage() {
        assertEquals(CefMouseEvent.BUTTON_LEFT, GrapheneInputBridge.remapMouseCode(InputConstants.MOUSE_BUTTON_LEFT));
        assertEquals(CefMouseEvent.BUTTON_MIDDLE, GrapheneInputBridge.remapMouseCode(InputConstants.MOUSE_BUTTON_MIDDLE));
        assertEquals(CefMouseEvent.BUTTON_RIGHT, GrapheneInputBridge.remapMouseCode(InputConstants.MOUSE_BUTTON_RIGHT));
        assertEquals(CefMouseEvent.BUTTON_NONE, GrapheneInputBridge.remapMouseCode(InputConstants.MOUSE_BUTTON_4));
        assertEquals(CefMouseEvent.BUTTON_NONE, GrapheneInputBridge.remapMouseCode(0));
    }

    /** Pages were written for GLFW's numbers: 3 is back, 4 is forward. */
    @Test
    void pagesKeepTheNumbersOfTheSideButtons() {
        assertEquals(
                "{\"button\":3,\"pressed\":true}",
                GrapheneWebViewInputController.sideMouseButtonPayload(InputConstants.MOUSE_BUTTON_4, true)
        );
        assertEquals(
                "{\"button\":4,\"pressed\":false}",
                GrapheneWebViewInputController.sideMouseButtonPayload(InputConstants.MOUSE_BUTTON_5, false)
        );
    }
}
