package tytoo.grapheneui.internal.input.keyboard;

import org.cef.input.CefKeyEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.lwjgl.sdl.SDLScancode;

import java.awt.event.KeyEvent;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GrapheneWindowsKeyEventPlatformResolverTest {
    private static final int WINDOWS_VK_DELETE = 0x2E;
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
     * Turkish Q: the key in the place of a US "=" is "-", "-" is "*", "." is "ç" and the US apostrophe is "i". The page has to get
     * the layout's virtual key, whatever key stands there on a US keyboard.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "minus, 46, 13, 0xBD",
            "asterisk, 45, 12, 0xDF",
            "dotted i, 52, 40, 0xDE",
            "dotless i, 12, 23, 0x49",
            "a, 4, 30, 0x41"
    })
    void aCharacterKeyUsesTheLayoutsVirtualKey(String key, int keyCode, int scanCode, String virtualKey) {
        GrapheneWindowsKeyEventPlatformResolver turkish =
                new GrapheneWindowsKeyEventPlatformResolver(TURKISH_Q_VIRTUAL_KEYS::get);

        assertEquals(scanCode, createKeyEvent(turkish, keyCode, true).scan_code);
        assertEquals(Integer.decode(virtualKey), createKeyEvent(turkish, keyCode, true).windows_key_code);
        assertEquals(Integer.decode(virtualKey), createKeyEvent(turkish, keyCode, false).windows_key_code);
    }

    @Test
    void aKeyTheLayoutDoesNotKnowFallsBackOnTheUsPlace() {
        GrapheneWindowsKeyEventPlatformResolver unknown = new GrapheneWindowsKeyEventPlatformResolver(scanCode -> 0);

        assertEquals(0xBB, createKeyEvent(unknown, SDLScancode.SDL_SCANCODE_EQUALS, true).windows_key_code);
    }

    @Test
    void theNumpadIsNotAskedOfTheLayout() {
        GrapheneWindowsKeyEventPlatformResolver wrong = new GrapheneWindowsKeyEventPlatformResolver(scanCode -> 0x7F);

        assertEquals(0x6B, createKeyEvent(wrong, SDLScancode.SDL_SCANCODE_KP_PLUS, true).windows_key_code);
        assertEquals(WINDOWS_VK_DELETE, createKeyEvent(wrong, SDLScancode.SDL_SCANCODE_DELETE, true).windows_key_code);
    }

    private static CefKeyEvent createKeyEvent(
            GrapheneWindowsKeyEventPlatformResolver resolver,
            int keyCode,
            boolean pressed
    ) {
        return GrapheneKeyboardInputBridge.createRawKeyEvent(
                resolver, keyCode, 0, pressed, KeyEvent.CHAR_UNDEFINED, false);
    }

    private CefKeyEvent createDeleteKeyEvent(boolean pressed) {
        return GrapheneKeyboardInputBridge.createRawKeyEvent(
                resolver,
                SDLScancode.SDL_SCANCODE_DELETE,
                0,
                pressed,
                KeyEvent.CHAR_UNDEFINED,
                false
        );
    }
}
