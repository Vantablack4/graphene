package tytoo.grapheneui.internal.input.keyboard;

import com.mojang.blaze3d.platform.InputConstants;
import org.cef.input.CefKeyEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.lwjgl.sdl.SDLScancode;

import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Every key of a Turkish Q keyboard under Windows, as its layout reports it: SDL scancode in, Chromium's codes out. */
final class GrapheneTurkishKeyboardTest {
    private static final Map<Integer, Integer> VIRTUAL_KEYS = keys()
            .collect(Collectors.toUnmodifiableMap(key -> (Integer) key.get()[2], key -> (Integer) key.get()[3]));
    private static final Map<Integer, Integer> KEY_CODES = keys()
            .collect(Collectors.toUnmodifiableMap(key -> (Integer) key.get()[1], key -> (int) (char) key.get()[0]));

    private final GrapheneWindowsKeyEventPlatformResolver resolver =
            new GrapheneWindowsKeyEventPlatformResolver(scanCode -> VIRTUAL_KEYS.getOrDefault(scanCode, 0));

    private static Stream<Arguments> keys() {
        return Stream.of(
                Arguments.of('"', SDLScancode.SDL_SCANCODE_GRAVE, 0x29, 0xC0),
                Arguments.of('1', SDLScancode.SDL_SCANCODE_1, 0x02, 0x31),
                Arguments.of('2', SDLScancode.SDL_SCANCODE_2, 0x03, 0x32),
                Arguments.of('3', SDLScancode.SDL_SCANCODE_3, 0x04, 0x33),
                Arguments.of('4', SDLScancode.SDL_SCANCODE_4, 0x05, 0x34),
                Arguments.of('5', SDLScancode.SDL_SCANCODE_5, 0x06, 0x35),
                Arguments.of('6', SDLScancode.SDL_SCANCODE_6, 0x07, 0x36),
                Arguments.of('7', SDLScancode.SDL_SCANCODE_7, 0x08, 0x37),
                Arguments.of('8', SDLScancode.SDL_SCANCODE_8, 0x09, 0x38),
                Arguments.of('9', SDLScancode.SDL_SCANCODE_9, 0x0A, 0x39),
                Arguments.of('0', SDLScancode.SDL_SCANCODE_0, 0x0B, 0x30),
                Arguments.of('*', SDLScancode.SDL_SCANCODE_MINUS, 0x0C, 0xDF),
                Arguments.of('-', SDLScancode.SDL_SCANCODE_EQUALS, 0x0D, 0xBD),
                Arguments.of('q', SDLScancode.SDL_SCANCODE_Q, 0x10, 0x51),
                Arguments.of('w', SDLScancode.SDL_SCANCODE_W, 0x11, 0x57),
                Arguments.of('e', SDLScancode.SDL_SCANCODE_E, 0x12, 0x45),
                Arguments.of('r', SDLScancode.SDL_SCANCODE_R, 0x13, 0x52),
                Arguments.of('t', SDLScancode.SDL_SCANCODE_T, 0x14, 0x54),
                Arguments.of('y', SDLScancode.SDL_SCANCODE_Y, 0x15, 0x59),
                Arguments.of('u', SDLScancode.SDL_SCANCODE_U, 0x16, 0x55),
                Arguments.of('ı', SDLScancode.SDL_SCANCODE_I, 0x17, 0x49),
                Arguments.of('o', SDLScancode.SDL_SCANCODE_O, 0x18, 0x4F),
                Arguments.of('p', SDLScancode.SDL_SCANCODE_P, 0x19, 0x50),
                Arguments.of('ğ', SDLScancode.SDL_SCANCODE_LEFTBRACKET, 0x1A, 0xDB),
                Arguments.of('ü', SDLScancode.SDL_SCANCODE_RIGHTBRACKET, 0x1B, 0xDD),
                Arguments.of('a', SDLScancode.SDL_SCANCODE_A, 0x1E, 0x41),
                Arguments.of('s', SDLScancode.SDL_SCANCODE_S, 0x1F, 0x53),
                Arguments.of('d', SDLScancode.SDL_SCANCODE_D, 0x20, 0x44),
                Arguments.of('f', SDLScancode.SDL_SCANCODE_F, 0x21, 0x46),
                Arguments.of('g', SDLScancode.SDL_SCANCODE_G, 0x22, 0x47),
                Arguments.of('h', SDLScancode.SDL_SCANCODE_H, 0x23, 0x48),
                Arguments.of('j', SDLScancode.SDL_SCANCODE_J, 0x24, 0x4A),
                Arguments.of('k', SDLScancode.SDL_SCANCODE_K, 0x25, 0x4B),
                Arguments.of('l', SDLScancode.SDL_SCANCODE_L, 0x26, 0x4C),
                Arguments.of('ş', SDLScancode.SDL_SCANCODE_SEMICOLON, 0x27, 0xBA),
                Arguments.of('i', SDLScancode.SDL_SCANCODE_APOSTROPHE, 0x28, 0xDE),
                Arguments.of(',', SDLScancode.SDL_SCANCODE_BACKSLASH, 0x2B, 0xBC),
                Arguments.of('<', SDLScancode.SDL_SCANCODE_NONUSBACKSLASH, 0x56, 0xE2),
                Arguments.of('z', SDLScancode.SDL_SCANCODE_Z, 0x2C, 0x5A),
                Arguments.of('x', SDLScancode.SDL_SCANCODE_X, 0x2D, 0x58),
                Arguments.of('c', SDLScancode.SDL_SCANCODE_C, 0x2E, 0x43),
                Arguments.of('v', SDLScancode.SDL_SCANCODE_V, 0x2F, 0x56),
                Arguments.of('b', SDLScancode.SDL_SCANCODE_B, 0x30, 0x42),
                Arguments.of('n', SDLScancode.SDL_SCANCODE_N, 0x31, 0x4E),
                Arguments.of('m', SDLScancode.SDL_SCANCODE_M, 0x32, 0x4D),
                Arguments.of('ö', SDLScancode.SDL_SCANCODE_COMMA, 0x33, 0xBF),
                Arguments.of('ç', SDLScancode.SDL_SCANCODE_PERIOD, 0x34, 0xDC),
                Arguments.of('.', SDLScancode.SDL_SCANCODE_SLASH, 0x35, 0xBE)
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("keys")
    void aKeyReachesThePageAsTheLayoutsKey(char character, int keyCode, int scanCode, int virtualKey) {
        for (boolean pressed : new boolean[]{true, false}) {
            CefKeyEvent event = GrapheneKeyboardInputBridge.createRawKeyEvent(resolver, keyCode, 0, pressed, character, false);

            assertEquals(virtualKey, event.windows_key_code);
            assertEquals(scanCode, event.scan_code);
            assertEquals(CefKeyEvent.buildWindowsNativeKeyCode(scanCode, false, !pressed), event.native_key_code);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("keys")
    void aKeysCharacterComesFromTheLayout(char character, int keyCode, int scanCode, int virtualKey) {
        assertEquals(character, layoutCharacter(keyCode, 0));
        assertEquals(
                Character.isLetter(character) ? Character.toUpperCase(character) : character,
                layoutCharacter(keyCode, InputConstants.MOD_SHIFT)
        );
    }

    @Test
    void aKeyThatTypesNothingKeepsItsUsCharacter() {
        assertEquals(
                GrapheneKeyboardMappings.charFromKeyCode(SDLScancode.SDL_SCANCODE_SPACE, false),
                layoutCharacter(SDLScancode.SDL_SCANCODE_SPACE, 0)
        );
        assertEquals(
                GrapheneKeyboardMappings.charFromKeyCode(SDLScancode.SDL_SCANCODE_F5, false),
                layoutCharacter(SDLScancode.SDL_SCANCODE_F5, 0)
        );
    }

    /** SDL gives a key without a character its scancode with this bit. */
    private static char layoutCharacter(int keyCode, int modifiers) {
        return GrapheneKeyboardSharedUtil.resolveLayoutCharacter(
                keyCode, 0, modifiers, key -> KEY_CODES.getOrDefault(key, key | 1 << 30));
    }
}
