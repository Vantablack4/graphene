package tytoo.grapheneui.internal.input.keyboard;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.lwjgl.sdl.SDLScancode;

import java.awt.event.KeyEvent;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GrapheneKeyboardMappingsTest {
    private static Stream<Arguments> win32VirtualKeysByKey() {
        return Stream.of(
                Arguments.of("Backspace", SDLScancode.SDL_SCANCODE_BACKSPACE, 0x08),
                Arguments.of("Tab", SDLScancode.SDL_SCANCODE_TAB, 0x09),
                Arguments.of("Enter", SDLScancode.SDL_SCANCODE_RETURN, 0x0D),
                Arguments.of("NumpadEnter", SDLScancode.SDL_SCANCODE_KP_ENTER, 0x0D),
                Arguments.of("LeftShift", SDLScancode.SDL_SCANCODE_LSHIFT, 0x10),
                Arguments.of("RightShift", SDLScancode.SDL_SCANCODE_RSHIFT, 0x10),
                Arguments.of("LeftControl", SDLScancode.SDL_SCANCODE_LCTRL, 0x11),
                Arguments.of("RightControl", SDLScancode.SDL_SCANCODE_RCTRL, 0x11),
                Arguments.of("LeftAlt", SDLScancode.SDL_SCANCODE_LALT, 0x12),
                Arguments.of("RightAlt", SDLScancode.SDL_SCANCODE_RALT, 0x12),
                Arguments.of("Pause", SDLScancode.SDL_SCANCODE_PAUSE, 0x13),
                Arguments.of("CapsLock", SDLScancode.SDL_SCANCODE_CAPSLOCK, 0x14),
                Arguments.of("Escape", SDLScancode.SDL_SCANCODE_ESCAPE, 0x1B),
                Arguments.of("Space", SDLScancode.SDL_SCANCODE_SPACE, 0x20),
                Arguments.of("PageUp", SDLScancode.SDL_SCANCODE_PAGEUP, 0x21),
                Arguments.of("PageDown", SDLScancode.SDL_SCANCODE_PAGEDOWN, 0x22),
                Arguments.of("End", SDLScancode.SDL_SCANCODE_END, 0x23),
                Arguments.of("Home", SDLScancode.SDL_SCANCODE_HOME, 0x24),
                Arguments.of("Left", SDLScancode.SDL_SCANCODE_LEFT, 0x25),
                Arguments.of("Up", SDLScancode.SDL_SCANCODE_UP, 0x26),
                Arguments.of("Right", SDLScancode.SDL_SCANCODE_RIGHT, 0x27),
                Arguments.of("Down", SDLScancode.SDL_SCANCODE_DOWN, 0x28),
                Arguments.of("PrintScreen", SDLScancode.SDL_SCANCODE_PRINTSCREEN, 0x2C),
                Arguments.of("Insert", SDLScancode.SDL_SCANCODE_INSERT, 0x2D),
                Arguments.of("Delete", SDLScancode.SDL_SCANCODE_DELETE, 0x2E),
                Arguments.of("Digit0", SDLScancode.SDL_SCANCODE_0, 0x30),
                Arguments.of("Digit9", SDLScancode.SDL_SCANCODE_9, 0x39),
                Arguments.of("LeftSuper", SDLScancode.SDL_SCANCODE_LGUI, 0x5B),
                Arguments.of("RightSuper", SDLScancode.SDL_SCANCODE_RGUI, 0x5C),
                Arguments.of("Numpad0", SDLScancode.SDL_SCANCODE_KP_0, 0x60),
                Arguments.of("Numpad1", SDLScancode.SDL_SCANCODE_KP_1, 0x61),
                Arguments.of("Numpad2", SDLScancode.SDL_SCANCODE_KP_2, 0x62),
                Arguments.of("Numpad3", SDLScancode.SDL_SCANCODE_KP_3, 0x63),
                Arguments.of("Numpad4", SDLScancode.SDL_SCANCODE_KP_4, 0x64),
                Arguments.of("Numpad5", SDLScancode.SDL_SCANCODE_KP_5, 0x65),
                Arguments.of("Numpad6", SDLScancode.SDL_SCANCODE_KP_6, 0x66),
                Arguments.of("Numpad7", SDLScancode.SDL_SCANCODE_KP_7, 0x67),
                Arguments.of("Numpad8", SDLScancode.SDL_SCANCODE_KP_8, 0x68),
                Arguments.of("Numpad9", SDLScancode.SDL_SCANCODE_KP_9, 0x69),
                Arguments.of("NumpadMultiply", SDLScancode.SDL_SCANCODE_KP_MULTIPLY, 0x6A),
                Arguments.of("NumpadAdd", SDLScancode.SDL_SCANCODE_KP_PLUS, 0x6B),
                Arguments.of("NumpadSubtract", SDLScancode.SDL_SCANCODE_KP_MINUS, 0x6D),
                Arguments.of("NumpadDecimal", SDLScancode.SDL_SCANCODE_KP_PERIOD, 0x6E),
                Arguments.of("NumpadDivide", SDLScancode.SDL_SCANCODE_KP_DIVIDE, 0x6F),
                Arguments.of("NumpadEqual", SDLScancode.SDL_SCANCODE_KP_EQUALS, 0x92),
                Arguments.of("F1", SDLScancode.SDL_SCANCODE_F1, 0x70),
                Arguments.of("F12", SDLScancode.SDL_SCANCODE_F12, 0x7B),
                Arguments.of("NumLock", SDLScancode.SDL_SCANCODE_NUMLOCKCLEAR, 0x90),
                Arguments.of("ScrollLock", SDLScancode.SDL_SCANCODE_SCROLLLOCK, 0x91),
                Arguments.of("Semicolon", SDLScancode.SDL_SCANCODE_SEMICOLON, 0xBA),
                Arguments.of("Equal", SDLScancode.SDL_SCANCODE_EQUALS, 0xBB),
                Arguments.of("Comma", SDLScancode.SDL_SCANCODE_COMMA, 0xBC),
                Arguments.of("Minus", SDLScancode.SDL_SCANCODE_MINUS, 0xBD),
                Arguments.of("Period", SDLScancode.SDL_SCANCODE_PERIOD, 0xBE),
                Arguments.of("Slash", SDLScancode.SDL_SCANCODE_SLASH, 0xBF),
                Arguments.of("Backquote", SDLScancode.SDL_SCANCODE_GRAVE, 0xC0),
                Arguments.of("BracketLeft", SDLScancode.SDL_SCANCODE_LEFTBRACKET, 0xDB),
                Arguments.of("Backslash", SDLScancode.SDL_SCANCODE_BACKSLASH, 0xDC),
                Arguments.of("BracketRight", SDLScancode.SDL_SCANCODE_RIGHTBRACKET, 0xDD),
                Arguments.of("Quote", SDLScancode.SDL_SCANCODE_APOSTROPHE, 0xDE),
                Arguments.of("IntlBackslash", SDLScancode.SDL_SCANCODE_NONUSHASH, 0xE2)
        );
    }

    private static Stream<Arguments> nonCharacterWin32VirtualKeys() {
        return Stream.of(
                Arguments.of("Delete", SDLScancode.SDL_SCANCODE_DELETE, 0x2E),
                Arguments.of("Insert", SDLScancode.SDL_SCANCODE_INSERT, 0x2D),
                Arguments.of("Home", SDLScancode.SDL_SCANCODE_HOME, 0x24),
                Arguments.of("End", SDLScancode.SDL_SCANCODE_END, 0x23),
                Arguments.of("PageUp", SDLScancode.SDL_SCANCODE_PAGEUP, 0x21),
                Arguments.of("PageDown", SDLScancode.SDL_SCANCODE_PAGEDOWN, 0x22),
                Arguments.of("PrintScreen", SDLScancode.SDL_SCANCODE_PRINTSCREEN, 0x2C),
                Arguments.of("Escape", SDLScancode.SDL_SCANCODE_ESCAPE, 0x1B),
                Arguments.of("Left", SDLScancode.SDL_SCANCODE_LEFT, 0x25)
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("win32VirtualKeysByKey")
    void windowsVkFromKeyMatchesWin32VirtualKey(String keyName, int keyCode, int win32VirtualKey) {
        assertEquals(win32VirtualKey, GrapheneKeyboardMappings.windowsVkFromKey(keyCode), keyName);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nonCharacterWin32VirtualKeys")
    void resolveDomKeyCodeUsesWin32VirtualKeyForNonCharacterKeys(String keyName, int keyCode, int win32VirtualKey) {
        int domKeyCode = GrapheneKeyboardSharedUtil.resolveDomKeyCode(keyCode, KeyEvent.CHAR_UNDEFINED, false);

        assertEquals(win32VirtualKey, domKeyCode, keyName);
    }
}
