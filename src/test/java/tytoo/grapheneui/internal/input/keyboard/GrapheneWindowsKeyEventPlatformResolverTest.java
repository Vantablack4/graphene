package tytoo.grapheneui.internal.input.keyboard;

import org.cef.input.CefKeyEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.lwjgl.glfw.GLFW;

import java.awt.event.KeyEvent;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GrapheneWindowsKeyEventPlatformResolverTest {
    private static final int WINDOWS_VK_DELETE = 0x2E;
    private static final int GLFW_WINDOWS_DELETE_SCAN_CODE = 0x153;
    private static final int WINDOWS_DELETE_SCAN_CODE = 83;

    private static final Map<Integer, Integer> TURKISH_Q_VIRTUAL_KEYS =
            Map.of(13, 0xBD, 12, 0xDF, 40, 0xDE, 23, 0x49, 30, 0x41);

    private final GrapheneWindowsKeyEventPlatformResolver resolver = new GrapheneWindowsKeyEventPlatformResolver();

    @Test
    void deleteKeyDownUsesWindowsDeleteVirtualKey() {
        CefKeyEvent keyEvent = createDeleteKeyEvent(true);

        assertEquals(CefKeyEvent.KEYEVENT_RAWKEYDOWN, keyEvent.type);
        assertEquals(WINDOWS_VK_DELETE, keyEvent.windows_key_code);
        assertEquals(WINDOWS_DELETE_SCAN_CODE, keyEvent.scan_code);
        assertEquals(
                CefKeyEvent.buildWindowsNativeKeyCode(WINDOWS_DELETE_SCAN_CODE, true, false),
                keyEvent.native_key_code
        );
    }

    @Test
    void deleteKeyUpUsesWindowsDeleteVirtualKey() {
        CefKeyEvent keyEvent = createDeleteKeyEvent(false);

        assertEquals(CefKeyEvent.KEYEVENT_KEYUP, keyEvent.type);
        assertEquals(WINDOWS_VK_DELETE, keyEvent.windows_key_code);
        assertEquals(
                CefKeyEvent.buildWindowsNativeKeyCode(WINDOWS_DELETE_SCAN_CODE, true, true),
                keyEvent.native_key_code
        );
    }

    /**
     * Turkish Q: the key GLFW calls "=" is "-", "-" is "*", "." is "ç" and the US apostrophe is "i". The page has to get
     * the layout's virtual key, whatever key stands there on a US keyboard.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "minus, 61, 13, 0xBD",
            "asterisk, 45, 12, 0xDF",
            "dotted i, 39, 40, 0xDE",
            "dotless i, 73, 23, 0x49",
            "a, 65, 30, 0x41"
    })
    void aCharacterKeyUsesTheLayoutsVirtualKey(String key, int glfwKey, int scanCode, String virtualKey) {
        GrapheneWindowsKeyEventPlatformResolver turkish =
                new GrapheneWindowsKeyEventPlatformResolver(TURKISH_Q_VIRTUAL_KEYS::get);

        assertEquals(Integer.decode(virtualKey), createKeyEvent(turkish, glfwKey, scanCode, true).windows_key_code);
        assertEquals(Integer.decode(virtualKey), createKeyEvent(turkish, glfwKey, scanCode, false).windows_key_code);
    }

    @Test
    void aKeyTheLayoutDoesNotKnowFallsBackOnTheUsPlace() {
        GrapheneWindowsKeyEventPlatformResolver unknown = new GrapheneWindowsKeyEventPlatformResolver(scanCode -> 0);

        assertEquals(0xBB, createKeyEvent(unknown, GLFW.GLFW_KEY_EQUAL, 13, true).windows_key_code);
    }

    @Test
    void theNumpadIsNotAskedOfTheLayout() {
        GrapheneWindowsKeyEventPlatformResolver wrong = new GrapheneWindowsKeyEventPlatformResolver(scanCode -> 0x7F);

        assertEquals(0x6B, createKeyEvent(wrong, GLFW.GLFW_KEY_KP_ADD, 78, true).windows_key_code);
        assertEquals(WINDOWS_VK_DELETE, createKeyEvent(wrong, GLFW.GLFW_KEY_DELETE, GLFW_WINDOWS_DELETE_SCAN_CODE, true)
                .windows_key_code);
    }

    private static CefKeyEvent createKeyEvent(
            GrapheneWindowsKeyEventPlatformResolver resolver,
            int glfwKey,
            int scanCode,
            boolean pressed
    ) {
        return GrapheneKeyboardInputBridge.createRawKeyEvent(
                resolver, glfwKey, scanCode, 0, pressed, KeyEvent.CHAR_UNDEFINED, false);
    }

    private CefKeyEvent createDeleteKeyEvent(boolean pressed) {
        return GrapheneKeyboardInputBridge.createRawKeyEvent(
                resolver,
                GLFW.GLFW_KEY_DELETE,
                GLFW_WINDOWS_DELETE_SCAN_CODE,
                0,
                pressed,
                KeyEvent.CHAR_UNDEFINED,
                false
        );
    }
}
