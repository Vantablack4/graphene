package tytoo.grapheneui.internal.input.keyboard;

import org.lwjgl.sdl.SDLScancode;

import java.util.HashMap;
import java.util.Map;

/**
 * The scan code the operating system gives each key. Minecraft names a key by its SDL scancode, which is its place on a
 * US keyboard and the same on every system, and no longer passes on the system's own code, which Chromium wants.
 */
final class GrapheneNativeScanCodes {
    private static final int X11_KEYCODE_OFFSET = 8;

    /** SDL scancode, Windows set 1 scan code (0x100 marks an extended key), Linux evdev code. */
    private static final int[][] SCAN_CODES = {
            {SDLScancode.SDL_SCANCODE_A, 0x1E, 30},
            {SDLScancode.SDL_SCANCODE_B, 0x30, 48},
            {SDLScancode.SDL_SCANCODE_C, 0x2E, 46},
            {SDLScancode.SDL_SCANCODE_D, 0x20, 32},
            {SDLScancode.SDL_SCANCODE_E, 0x12, 18},
            {SDLScancode.SDL_SCANCODE_F, 0x21, 33},
            {SDLScancode.SDL_SCANCODE_G, 0x22, 34},
            {SDLScancode.SDL_SCANCODE_H, 0x23, 35},
            {SDLScancode.SDL_SCANCODE_I, 0x17, 23},
            {SDLScancode.SDL_SCANCODE_J, 0x24, 36},
            {SDLScancode.SDL_SCANCODE_K, 0x25, 37},
            {SDLScancode.SDL_SCANCODE_L, 0x26, 38},
            {SDLScancode.SDL_SCANCODE_M, 0x32, 50},
            {SDLScancode.SDL_SCANCODE_N, 0x31, 49},
            {SDLScancode.SDL_SCANCODE_O, 0x18, 24},
            {SDLScancode.SDL_SCANCODE_P, 0x19, 25},
            {SDLScancode.SDL_SCANCODE_Q, 0x10, 16},
            {SDLScancode.SDL_SCANCODE_R, 0x13, 19},
            {SDLScancode.SDL_SCANCODE_S, 0x1F, 31},
            {SDLScancode.SDL_SCANCODE_T, 0x14, 20},
            {SDLScancode.SDL_SCANCODE_U, 0x16, 22},
            {SDLScancode.SDL_SCANCODE_V, 0x2F, 47},
            {SDLScancode.SDL_SCANCODE_W, 0x11, 17},
            {SDLScancode.SDL_SCANCODE_X, 0x2D, 45},
            {SDLScancode.SDL_SCANCODE_Y, 0x15, 21},
            {SDLScancode.SDL_SCANCODE_Z, 0x2C, 44},
            {SDLScancode.SDL_SCANCODE_1, 0x02, 2},
            {SDLScancode.SDL_SCANCODE_2, 0x03, 3},
            {SDLScancode.SDL_SCANCODE_3, 0x04, 4},
            {SDLScancode.SDL_SCANCODE_4, 0x05, 5},
            {SDLScancode.SDL_SCANCODE_5, 0x06, 6},
            {SDLScancode.SDL_SCANCODE_6, 0x07, 7},
            {SDLScancode.SDL_SCANCODE_7, 0x08, 8},
            {SDLScancode.SDL_SCANCODE_8, 0x09, 9},
            {SDLScancode.SDL_SCANCODE_9, 0x0A, 10},
            {SDLScancode.SDL_SCANCODE_0, 0x0B, 11},
            {SDLScancode.SDL_SCANCODE_RETURN, 0x1C, 28},
            {SDLScancode.SDL_SCANCODE_ESCAPE, 0x01, 1},
            {SDLScancode.SDL_SCANCODE_BACKSPACE, 0x0E, 14},
            {SDLScancode.SDL_SCANCODE_TAB, 0x0F, 15},
            {SDLScancode.SDL_SCANCODE_SPACE, 0x39, 57},
            {SDLScancode.SDL_SCANCODE_MINUS, 0x0C, 12},
            {SDLScancode.SDL_SCANCODE_EQUALS, 0x0D, 13},
            {SDLScancode.SDL_SCANCODE_LEFTBRACKET, 0x1A, 26},
            {SDLScancode.SDL_SCANCODE_RIGHTBRACKET, 0x1B, 27},
            {SDLScancode.SDL_SCANCODE_BACKSLASH, 0x2B, 43},
            {SDLScancode.SDL_SCANCODE_NONUSHASH, 0x2B, 43},
            {SDLScancode.SDL_SCANCODE_SEMICOLON, 0x27, 39},
            {SDLScancode.SDL_SCANCODE_APOSTROPHE, 0x28, 40},
            {SDLScancode.SDL_SCANCODE_GRAVE, 0x29, 41},
            {SDLScancode.SDL_SCANCODE_COMMA, 0x33, 51},
            {SDLScancode.SDL_SCANCODE_PERIOD, 0x34, 52},
            {SDLScancode.SDL_SCANCODE_SLASH, 0x35, 53},
            {SDLScancode.SDL_SCANCODE_CAPSLOCK, 0x3A, 58},
            {SDLScancode.SDL_SCANCODE_F1, 0x3B, 59},
            {SDLScancode.SDL_SCANCODE_F2, 0x3C, 60},
            {SDLScancode.SDL_SCANCODE_F3, 0x3D, 61},
            {SDLScancode.SDL_SCANCODE_F4, 0x3E, 62},
            {SDLScancode.SDL_SCANCODE_F5, 0x3F, 63},
            {SDLScancode.SDL_SCANCODE_F6, 0x40, 64},
            {SDLScancode.SDL_SCANCODE_F7, 0x41, 65},
            {SDLScancode.SDL_SCANCODE_F8, 0x42, 66},
            {SDLScancode.SDL_SCANCODE_F9, 0x43, 67},
            {SDLScancode.SDL_SCANCODE_F10, 0x44, 68},
            {SDLScancode.SDL_SCANCODE_F11, 0x57, 87},
            {SDLScancode.SDL_SCANCODE_F12, 0x58, 88},
            {SDLScancode.SDL_SCANCODE_PRINTSCREEN, 0x137, 99},
            {SDLScancode.SDL_SCANCODE_SCROLLLOCK, 0x46, 70},
            {SDLScancode.SDL_SCANCODE_PAUSE, 0x45, 119},
            {SDLScancode.SDL_SCANCODE_INSERT, 0x152, 110},
            {SDLScancode.SDL_SCANCODE_HOME, 0x147, 102},
            {SDLScancode.SDL_SCANCODE_PAGEUP, 0x149, 104},
            {SDLScancode.SDL_SCANCODE_DELETE, 0x153, 111},
            {SDLScancode.SDL_SCANCODE_END, 0x14F, 107},
            {SDLScancode.SDL_SCANCODE_PAGEDOWN, 0x151, 109},
            {SDLScancode.SDL_SCANCODE_RIGHT, 0x14D, 106},
            {SDLScancode.SDL_SCANCODE_LEFT, 0x14B, 105},
            {SDLScancode.SDL_SCANCODE_DOWN, 0x150, 108},
            {SDLScancode.SDL_SCANCODE_UP, 0x148, 103},
            {SDLScancode.SDL_SCANCODE_NUMLOCKCLEAR, 0x145, 69},
            {SDLScancode.SDL_SCANCODE_KP_DIVIDE, 0x135, 98},
            {SDLScancode.SDL_SCANCODE_KP_MULTIPLY, 0x37, 55},
            {SDLScancode.SDL_SCANCODE_KP_MINUS, 0x4A, 74},
            {SDLScancode.SDL_SCANCODE_KP_PLUS, 0x4E, 78},
            {SDLScancode.SDL_SCANCODE_KP_ENTER, 0x11C, 96},
            {SDLScancode.SDL_SCANCODE_KP_1, 0x4F, 79},
            {SDLScancode.SDL_SCANCODE_KP_2, 0x50, 80},
            {SDLScancode.SDL_SCANCODE_KP_3, 0x51, 81},
            {SDLScancode.SDL_SCANCODE_KP_4, 0x4B, 75},
            {SDLScancode.SDL_SCANCODE_KP_5, 0x4C, 76},
            {SDLScancode.SDL_SCANCODE_KP_6, 0x4D, 77},
            {SDLScancode.SDL_SCANCODE_KP_7, 0x47, 71},
            {SDLScancode.SDL_SCANCODE_KP_8, 0x48, 72},
            {SDLScancode.SDL_SCANCODE_KP_9, 0x49, 73},
            {SDLScancode.SDL_SCANCODE_KP_0, 0x52, 82},
            {SDLScancode.SDL_SCANCODE_KP_PERIOD, 0x53, 83},
            {SDLScancode.SDL_SCANCODE_NONUSBACKSLASH, 0x56, 86},
            {SDLScancode.SDL_SCANCODE_APPLICATION, 0x15D, 127},
            {SDLScancode.SDL_SCANCODE_KP_EQUALS, 0x59, 117},
            {SDLScancode.SDL_SCANCODE_F13, 0x64, 183},
            {SDLScancode.SDL_SCANCODE_F14, 0x65, 184},
            {SDLScancode.SDL_SCANCODE_F15, 0x66, 185},
            {SDLScancode.SDL_SCANCODE_F16, 0x67, 186},
            {SDLScancode.SDL_SCANCODE_F17, 0x68, 187},
            {SDLScancode.SDL_SCANCODE_F18, 0x69, 188},
            {SDLScancode.SDL_SCANCODE_F19, 0x6A, 189},
            {SDLScancode.SDL_SCANCODE_F20, 0x6B, 190},
            {SDLScancode.SDL_SCANCODE_F21, 0x6C, 191},
            {SDLScancode.SDL_SCANCODE_F22, 0x6D, 192},
            {SDLScancode.SDL_SCANCODE_F23, 0x6E, 193},
            {SDLScancode.SDL_SCANCODE_F24, 0x76, 194},
            {SDLScancode.SDL_SCANCODE_LCTRL, 0x1D, 29},
            {SDLScancode.SDL_SCANCODE_LSHIFT, 0x2A, 42},
            {SDLScancode.SDL_SCANCODE_LALT, 0x38, 56},
            {SDLScancode.SDL_SCANCODE_LGUI, 0x15B, 125},
            {SDLScancode.SDL_SCANCODE_RCTRL, 0x11D, 97},
            {SDLScancode.SDL_SCANCODE_RSHIFT, 0x36, 54},
            {SDLScancode.SDL_SCANCODE_RALT, 0x138, 100},
            {SDLScancode.SDL_SCANCODE_RGUI, 0x15C, 126}
    };
    private static final Map<Integer, Integer> WINDOWS_BY_KEY = createByFirstColumn(1);
    private static final Map<Integer, Integer> EVDEV_BY_KEY = createByFirstColumn(2);

    private GrapheneNativeScanCodes() {
    }

    /** The Windows scan code of {@code keyCode}, with 0x100 for an extended key; 0 when it has none. */
    static int windows(int keyCode) {
        return WINDOWS_BY_KEY.getOrDefault(keyCode, 0);
    }

    /** The X11 keycode of {@code keyCode}; 0 when it has none. */
    static int x11(int keyCode) {
        Integer evdevCode = EVDEV_BY_KEY.get(keyCode);
        return evdevCode == null ? 0 : evdevCode + X11_KEYCODE_OFFSET;
    }

    private static Map<Integer, Integer> createByFirstColumn(int valueColumnIndex) {
        Map<Integer, Integer> mappings = new HashMap<>();
        for (int[] row : SCAN_CODES) {
            mappings.put(row[0], row[valueColumnIndex]);
        }

        return Map.copyOf(mappings);
    }
}
