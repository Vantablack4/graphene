package tytoo.grapheneui.internal.input.keyboard;

import org.cef.input.CefKeyEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.lwjgl.sdl.SDLScancode;

import java.awt.event.KeyEvent;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GrapheneNativeScanCodesTest {
    /** Key, SDL scancode, Windows virtual key, Windows scan code, whether Windows marks it extended, X11 keycode. */
    private static Stream<Arguments> keysThatTypeNothing() {
        return Stream.of(
                Arguments.of("Enter", SDLScancode.SDL_SCANCODE_RETURN, 0x0D, 0x1C, false, 36),
                Arguments.of("NumpadEnter", SDLScancode.SDL_SCANCODE_KP_ENTER, 0x0D, 0x1C, true, 104),
                Arguments.of("Tab", SDLScancode.SDL_SCANCODE_TAB, 0x09, 0x0F, false, 23),
                Arguments.of("Escape", SDLScancode.SDL_SCANCODE_ESCAPE, 0x1B, 0x01, false, 9),
                Arguments.of("Backspace", SDLScancode.SDL_SCANCODE_BACKSPACE, 0x08, 0x0E, false, 22),
                Arguments.of("Left", SDLScancode.SDL_SCANCODE_LEFT, 0x25, 0x4B, true, 113),
                Arguments.of("Up", SDLScancode.SDL_SCANCODE_UP, 0x26, 0x48, true, 111),
                Arguments.of("Right", SDLScancode.SDL_SCANCODE_RIGHT, 0x27, 0x4D, true, 114),
                Arguments.of("Down", SDLScancode.SDL_SCANCODE_DOWN, 0x28, 0x50, true, 116),
                Arguments.of("Home", SDLScancode.SDL_SCANCODE_HOME, 0x24, 0x47, true, 110),
                Arguments.of("End", SDLScancode.SDL_SCANCODE_END, 0x23, 0x4F, true, 115),
                Arguments.of("PageUp", SDLScancode.SDL_SCANCODE_PAGEUP, 0x21, 0x49, true, 112),
                Arguments.of("PageDown", SDLScancode.SDL_SCANCODE_PAGEDOWN, 0x22, 0x51, true, 117),
                Arguments.of("Insert", SDLScancode.SDL_SCANCODE_INSERT, 0x2D, 0x52, true, 118),
                Arguments.of("Delete", SDLScancode.SDL_SCANCODE_DELETE, 0x2E, 0x53, true, 119),
                Arguments.of("F1", SDLScancode.SDL_SCANCODE_F1, 0x70, 0x3B, false, 67),
                Arguments.of("F2", SDLScancode.SDL_SCANCODE_F2, 0x71, 0x3C, false, 68),
                Arguments.of("F3", SDLScancode.SDL_SCANCODE_F3, 0x72, 0x3D, false, 69),
                Arguments.of("F4", SDLScancode.SDL_SCANCODE_F4, 0x73, 0x3E, false, 70),
                Arguments.of("F5", SDLScancode.SDL_SCANCODE_F5, 0x74, 0x3F, false, 71),
                Arguments.of("F6", SDLScancode.SDL_SCANCODE_F6, 0x75, 0x40, false, 72),
                Arguments.of("F7", SDLScancode.SDL_SCANCODE_F7, 0x76, 0x41, false, 73),
                Arguments.of("F8", SDLScancode.SDL_SCANCODE_F8, 0x77, 0x42, false, 74),
                Arguments.of("F9", SDLScancode.SDL_SCANCODE_F9, 0x78, 0x43, false, 75),
                Arguments.of("F10", SDLScancode.SDL_SCANCODE_F10, 0x79, 0x44, false, 76),
                Arguments.of("F11", SDLScancode.SDL_SCANCODE_F11, 0x7A, 0x57, false, 95),
                Arguments.of("F12", SDLScancode.SDL_SCANCODE_F12, 0x7B, 0x58, false, 96),
                Arguments.of("LeftShift", SDLScancode.SDL_SCANCODE_LSHIFT, 0x10, 0x2A, false, 50),
                Arguments.of("RightShift", SDLScancode.SDL_SCANCODE_RSHIFT, 0x10, 0x36, false, 62),
                Arguments.of("LeftControl", SDLScancode.SDL_SCANCODE_LCTRL, 0x11, 0x1D, false, 37),
                Arguments.of("RightControl", SDLScancode.SDL_SCANCODE_RCTRL, 0x11, 0x1D, true, 105),
                Arguments.of("LeftAlt", SDLScancode.SDL_SCANCODE_LALT, 0x12, 0x38, false, 64),
                Arguments.of("RightAlt", SDLScancode.SDL_SCANCODE_RALT, 0x12, 0x38, true, 108)
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("keysThatTypeNothing")
    void windowsGetsTheKeysOwnCodes(String name, int keyCode, int virtualKey, int scanCode, boolean extended, int x11KeyCode) {
        GrapheneWindowsKeyEventPlatformResolver resolver = new GrapheneWindowsKeyEventPlatformResolver(ignored -> 0);

        for (boolean pressed : new boolean[]{true, false}) {
            CefKeyEvent event = GrapheneKeyboardInputBridge.createRawKeyEvent(
                    resolver, keyCode, 0, pressed, KeyEvent.CHAR_UNDEFINED, false);

            assertEquals(virtualKey, event.windows_key_code);
            assertEquals(scanCode, event.scan_code);
            assertEquals(CefKeyEvent.buildWindowsNativeKeyCode(scanCode, extended, !pressed), event.native_key_code);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("keysThatTypeNothing")
    void linuxGetsTheX11KeyCode(String name, int keyCode, int virtualKey, int scanCode, boolean extended, int x11KeyCode) {
        assertEquals(x11KeyCode, new GrapheneLinuxKeyEventPlatformResolver().resolveScanCode(keyCode));
    }

    @Test
    void aKeyWithoutACodeGivesNone() {
        assertEquals(0, GrapheneNativeScanCodes.windows(SDLScancode.SDL_SCANCODE_UNKNOWN));
        assertEquals(0, GrapheneNativeScanCodes.x11(SDLScancode.SDL_SCANCODE_UNKNOWN));
    }
}
