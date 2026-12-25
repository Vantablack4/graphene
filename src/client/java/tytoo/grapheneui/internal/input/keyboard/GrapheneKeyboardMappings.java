package tytoo.grapheneui.internal.input.keyboard;

import org.lwjgl.sdl.SDLScancode;

import java.awt.event.KeyEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class GrapheneKeyboardMappings {
    private static final int AWT_VK_RETURN = 0x0D;
    private static final int WINDOWS_VK_OEM_1 = 0xBA;
    private static final int WINDOWS_VK_OEM_PLUS = 0xBB;
    private static final int WINDOWS_VK_OEM_COMMA = 0xBC;
    private static final int WINDOWS_VK_OEM_MINUS = 0xBD;
    private static final int WINDOWS_VK_OEM_PERIOD = 0xBE;
    private static final int WINDOWS_VK_OEM_2 = 0xBF;
    private static final int WINDOWS_VK_OEM_3 = 0xC0;
    private static final int WINDOWS_VK_OEM_4 = 0xDB;
    private static final int WINDOWS_VK_OEM_5 = 0xDC;
    private static final int WINDOWS_VK_OEM_6 = 0xDD;
    private static final int WINDOWS_VK_OEM_7 = 0xDE;
    private static final int WINDOWS_VK_OEM_8 = 0xDF;
    private static final int WINDOWS_VK_OEM_102 = 0xE2;
    private static final int WINDOWS_VK_LWIN = 0x5B;
    private static final int WINDOWS_VK_RWIN = 0x5C;
    private static final int WINDOWS_VK_SNAPSHOT = 0x2C;
    private static final int WINDOWS_VK_INSERT = 0x2D;
    private static final int WINDOWS_VK_DELETE = 0x2E;
    private static final int WINDOWS_VK_OEM_NEC_EQUAL = 0x92;

    private static final int[][] WINDOWS_VK_FROM_KEY = {
            {SDLScancode.SDL_SCANCODE_BACKSPACE, KeyEvent.VK_BACK_SPACE},
            {SDLScancode.SDL_SCANCODE_TAB, KeyEvent.VK_TAB},
            {SDLScancode.SDL_SCANCODE_RETURN, AWT_VK_RETURN},
            {SDLScancode.SDL_SCANCODE_KP_ENTER, AWT_VK_RETURN},
            {SDLScancode.SDL_SCANCODE_0, KeyEvent.VK_0},
            {SDLScancode.SDL_SCANCODE_1, KeyEvent.VK_1},
            {SDLScancode.SDL_SCANCODE_2, KeyEvent.VK_2},
            {SDLScancode.SDL_SCANCODE_3, KeyEvent.VK_3},
            {SDLScancode.SDL_SCANCODE_4, KeyEvent.VK_4},
            {SDLScancode.SDL_SCANCODE_5, KeyEvent.VK_5},
            {SDLScancode.SDL_SCANCODE_6, KeyEvent.VK_6},
            {SDLScancode.SDL_SCANCODE_7, KeyEvent.VK_7},
            {SDLScancode.SDL_SCANCODE_8, KeyEvent.VK_8},
            {SDLScancode.SDL_SCANCODE_9, KeyEvent.VK_9},
            {SDLScancode.SDL_SCANCODE_LSHIFT, KeyEvent.VK_SHIFT},
            {SDLScancode.SDL_SCANCODE_RSHIFT, KeyEvent.VK_SHIFT},
            {SDLScancode.SDL_SCANCODE_LCTRL, KeyEvent.VK_CONTROL},
            {SDLScancode.SDL_SCANCODE_RCTRL, KeyEvent.VK_CONTROL},
            {SDLScancode.SDL_SCANCODE_LALT, KeyEvent.VK_ALT},
            {SDLScancode.SDL_SCANCODE_RALT, KeyEvent.VK_ALT},
            {SDLScancode.SDL_SCANCODE_LGUI, WINDOWS_VK_LWIN},
            {SDLScancode.SDL_SCANCODE_RGUI, WINDOWS_VK_RWIN},
            {SDLScancode.SDL_SCANCODE_GRAVE, WINDOWS_VK_OEM_3},
            {SDLScancode.SDL_SCANCODE_MINUS, WINDOWS_VK_OEM_MINUS},
            {SDLScancode.SDL_SCANCODE_EQUALS, WINDOWS_VK_OEM_PLUS},
            {SDLScancode.SDL_SCANCODE_LEFTBRACKET, WINDOWS_VK_OEM_4},
            {SDLScancode.SDL_SCANCODE_RIGHTBRACKET, WINDOWS_VK_OEM_6},
            {SDLScancode.SDL_SCANCODE_BACKSLASH, WINDOWS_VK_OEM_5},
            {SDLScancode.SDL_SCANCODE_SEMICOLON, WINDOWS_VK_OEM_1},
            {SDLScancode.SDL_SCANCODE_APOSTROPHE, WINDOWS_VK_OEM_7},
            {SDLScancode.SDL_SCANCODE_COMMA, WINDOWS_VK_OEM_COMMA},
            {SDLScancode.SDL_SCANCODE_PERIOD, WINDOWS_VK_OEM_PERIOD},
            {SDLScancode.SDL_SCANCODE_SLASH, WINDOWS_VK_OEM_2},
            {SDLScancode.SDL_SCANCODE_NONUSHASH, WINDOWS_VK_OEM_102},
            {SDLScancode.SDL_SCANCODE_NONUSBACKSLASH, WINDOWS_VK_OEM_102},
            {SDLScancode.SDL_SCANCODE_ESCAPE, KeyEvent.VK_ESCAPE},
            {SDLScancode.SDL_SCANCODE_SPACE, KeyEvent.VK_SPACE},
            {SDLScancode.SDL_SCANCODE_INSERT, WINDOWS_VK_INSERT},
            {SDLScancode.SDL_SCANCODE_LEFT, KeyEvent.VK_LEFT},
            {SDLScancode.SDL_SCANCODE_RIGHT, KeyEvent.VK_RIGHT},
            {SDLScancode.SDL_SCANCODE_UP, KeyEvent.VK_UP},
            {SDLScancode.SDL_SCANCODE_DOWN, KeyEvent.VK_DOWN},
            {SDLScancode.SDL_SCANCODE_CAPSLOCK, KeyEvent.VK_CAPS_LOCK},
            {SDLScancode.SDL_SCANCODE_SCROLLLOCK, KeyEvent.VK_SCROLL_LOCK},
            {SDLScancode.SDL_SCANCODE_NUMLOCKCLEAR, KeyEvent.VK_NUM_LOCK},
            {SDLScancode.SDL_SCANCODE_PRINTSCREEN, WINDOWS_VK_SNAPSHOT},
            {SDLScancode.SDL_SCANCODE_PAUSE, KeyEvent.VK_PAUSE},
            {SDLScancode.SDL_SCANCODE_DELETE, WINDOWS_VK_DELETE},
            {SDLScancode.SDL_SCANCODE_HOME, KeyEvent.VK_HOME},
            {SDLScancode.SDL_SCANCODE_END, KeyEvent.VK_END},
            {SDLScancode.SDL_SCANCODE_PAGEUP, KeyEvent.VK_PAGE_UP},
            {SDLScancode.SDL_SCANCODE_PAGEDOWN, KeyEvent.VK_PAGE_DOWN},
            {SDLScancode.SDL_SCANCODE_F1, KeyEvent.VK_F1},
            {SDLScancode.SDL_SCANCODE_F2, KeyEvent.VK_F2},
            {SDLScancode.SDL_SCANCODE_F3, KeyEvent.VK_F3},
            {SDLScancode.SDL_SCANCODE_F4, KeyEvent.VK_F4},
            {SDLScancode.SDL_SCANCODE_F5, KeyEvent.VK_F5},
            {SDLScancode.SDL_SCANCODE_F6, KeyEvent.VK_F6},
            {SDLScancode.SDL_SCANCODE_F7, KeyEvent.VK_F7},
            {SDLScancode.SDL_SCANCODE_F8, KeyEvent.VK_F8},
            {SDLScancode.SDL_SCANCODE_F9, KeyEvent.VK_F9},
            {SDLScancode.SDL_SCANCODE_F10, KeyEvent.VK_F10},
            {SDLScancode.SDL_SCANCODE_F11, KeyEvent.VK_F11},
            {SDLScancode.SDL_SCANCODE_F12, KeyEvent.VK_F12},
            {SDLScancode.SDL_SCANCODE_KP_0, KeyEvent.VK_NUMPAD0},
            {SDLScancode.SDL_SCANCODE_KP_1, KeyEvent.VK_NUMPAD1},
            {SDLScancode.SDL_SCANCODE_KP_2, KeyEvent.VK_NUMPAD2},
            {SDLScancode.SDL_SCANCODE_KP_3, KeyEvent.VK_NUMPAD3},
            {SDLScancode.SDL_SCANCODE_KP_4, KeyEvent.VK_NUMPAD4},
            {SDLScancode.SDL_SCANCODE_KP_5, KeyEvent.VK_NUMPAD5},
            {SDLScancode.SDL_SCANCODE_KP_6, KeyEvent.VK_NUMPAD6},
            {SDLScancode.SDL_SCANCODE_KP_7, KeyEvent.VK_NUMPAD7},
            {SDLScancode.SDL_SCANCODE_KP_8, KeyEvent.VK_NUMPAD8},
            {SDLScancode.SDL_SCANCODE_KP_9, KeyEvent.VK_NUMPAD9},
            {SDLScancode.SDL_SCANCODE_KP_PERIOD, KeyEvent.VK_DECIMAL},
            {SDLScancode.SDL_SCANCODE_KP_DIVIDE, KeyEvent.VK_DIVIDE},
            {SDLScancode.SDL_SCANCODE_KP_MULTIPLY, KeyEvent.VK_MULTIPLY},
            {SDLScancode.SDL_SCANCODE_KP_MINUS, KeyEvent.VK_SUBTRACT},
            {SDLScancode.SDL_SCANCODE_KP_PLUS, KeyEvent.VK_ADD},
            {SDLScancode.SDL_SCANCODE_KP_EQUALS, WINDOWS_VK_OEM_NEC_EQUAL}
    };
    private static final Map<Integer, Integer> WINDOWS_VK_BY_KEY = createByFirstColumn(WINDOWS_VK_FROM_KEY, 1);
    private static final int[][] WINDOWS_VK_FROM_CHARACTER = {
            {'0', KeyEvent.VK_0},
            {')', KeyEvent.VK_0},
            {'1', KeyEvent.VK_1},
            {'!', KeyEvent.VK_1},
            {'2', KeyEvent.VK_2},
            {'@', KeyEvent.VK_2},
            {'3', KeyEvent.VK_3},
            {'#', KeyEvent.VK_3},
            {'4', KeyEvent.VK_4},
            {'$', KeyEvent.VK_4},
            {'5', KeyEvent.VK_5},
            {'%', KeyEvent.VK_5},
            {'6', KeyEvent.VK_6},
            {'^', KeyEvent.VK_6},
            {'7', KeyEvent.VK_7},
            {'&', KeyEvent.VK_7},
            {'8', KeyEvent.VK_8},
            {'*', KeyEvent.VK_8},
            {'9', KeyEvent.VK_9},
            {'(', KeyEvent.VK_9},
            {'`', WINDOWS_VK_OEM_3},
            {'~', WINDOWS_VK_OEM_3},
            {'-', WINDOWS_VK_OEM_MINUS},
            {'_', WINDOWS_VK_OEM_MINUS},
            {'=', WINDOWS_VK_OEM_PLUS},
            {'+', WINDOWS_VK_OEM_PLUS},
            {'[', WINDOWS_VK_OEM_4},
            {'{', WINDOWS_VK_OEM_4},
            {']', WINDOWS_VK_OEM_6},
            {'}', WINDOWS_VK_OEM_6},
            {'\\', WINDOWS_VK_OEM_5},
            {'|', WINDOWS_VK_OEM_5},
            {';', WINDOWS_VK_OEM_1},
            {':', WINDOWS_VK_OEM_1},
            {'\'', WINDOWS_VK_OEM_7},
            {'"', WINDOWS_VK_OEM_7},
            {',', WINDOWS_VK_OEM_COMMA},
            {'<', WINDOWS_VK_OEM_COMMA},
            {'.', WINDOWS_VK_OEM_PERIOD},
            {'>', WINDOWS_VK_OEM_PERIOD},
            {'/', WINDOWS_VK_OEM_2},
            {'?', WINDOWS_VK_OEM_2},
            {'\u00E9', KeyEvent.VK_2},
            {'\u00C9', KeyEvent.VK_2},
            {'\u00E8', KeyEvent.VK_7},
            {'\u00C8', KeyEvent.VK_7},
            {'\u00E7', KeyEvent.VK_9},
            {'\u00C7', KeyEvent.VK_9},
            {'\u00E0', KeyEvent.VK_0},
            {'\u00C0', KeyEvent.VK_0},
            {'\u00F9', WINDOWS_VK_OEM_3},
            {'\u00D9', WINDOWS_VK_OEM_3},
            {'\u00B2', WINDOWS_VK_OEM_7}
    };
    private static final Map<Integer, Integer> WINDOWS_VK_BY_CHARACTER = createByFirstColumn(WINDOWS_VK_FROM_CHARACTER, 1);
    private static final int[][] WINDOWS_VK_LAYOUT_OVERRIDES = {
            {SDLScancode.SDL_SCANCODE_COMMA, ';', WINDOWS_VK_OEM_PERIOD},
            {SDLScancode.SDL_SCANCODE_PERIOD, ':', WINDOWS_VK_OEM_2},
            {SDLScancode.SDL_SCANCODE_SLASH, '!', WINDOWS_VK_OEM_8},
            {SDLScancode.SDL_SCANCODE_APOSTROPHE, '%', WINDOWS_VK_OEM_3},
            {SDLScancode.SDL_SCANCODE_APOSTROPHE, '\u00F9', WINDOWS_VK_OEM_3},
            {SDLScancode.SDL_SCANCODE_APOSTROPHE, '\u00D9', WINDOWS_VK_OEM_3},
            {SDLScancode.SDL_SCANCODE_RIGHTBRACKET, '$', WINDOWS_VK_OEM_1},
            {SDLScancode.SDL_SCANCODE_LEFTBRACKET, '^', WINDOWS_VK_OEM_6},
            {SDLScancode.SDL_SCANCODE_GRAVE, '\u00B2', WINDOWS_VK_OEM_7}
    };
    private static final Map<Long, Integer> WINDOWS_VK_LAYOUT_OVERRIDES_BY_PAIR = createByKeyAndCharacter(WINDOWS_VK_LAYOUT_OVERRIDES);
    private static final int[][] KEY_TO_CHARACTER = {
            {SDLScancode.SDL_SCANCODE_A, 'a', 'A'},
            {SDLScancode.SDL_SCANCODE_B, 'b', 'B'},
            {SDLScancode.SDL_SCANCODE_C, 'c', 'C'},
            {SDLScancode.SDL_SCANCODE_D, 'd', 'D'},
            {SDLScancode.SDL_SCANCODE_E, 'e', 'E'},
            {SDLScancode.SDL_SCANCODE_F, 'f', 'F'},
            {SDLScancode.SDL_SCANCODE_G, 'g', 'G'},
            {SDLScancode.SDL_SCANCODE_H, 'h', 'H'},
            {SDLScancode.SDL_SCANCODE_I, 'i', 'I'},
            {SDLScancode.SDL_SCANCODE_J, 'j', 'J'},
            {SDLScancode.SDL_SCANCODE_K, 'k', 'K'},
            {SDLScancode.SDL_SCANCODE_L, 'l', 'L'},
            {SDLScancode.SDL_SCANCODE_M, 'm', 'M'},
            {SDLScancode.SDL_SCANCODE_N, 'n', 'N'},
            {SDLScancode.SDL_SCANCODE_O, 'o', 'O'},
            {SDLScancode.SDL_SCANCODE_P, 'p', 'P'},
            {SDLScancode.SDL_SCANCODE_Q, 'q', 'Q'},
            {SDLScancode.SDL_SCANCODE_R, 'r', 'R'},
            {SDLScancode.SDL_SCANCODE_S, 's', 'S'},
            {SDLScancode.SDL_SCANCODE_T, 't', 'T'},
            {SDLScancode.SDL_SCANCODE_U, 'u', 'U'},
            {SDLScancode.SDL_SCANCODE_V, 'v', 'V'},
            {SDLScancode.SDL_SCANCODE_W, 'w', 'W'},
            {SDLScancode.SDL_SCANCODE_X, 'x', 'X'},
            {SDLScancode.SDL_SCANCODE_Y, 'y', 'Y'},
            {SDLScancode.SDL_SCANCODE_Z, 'z', 'Z'},
            {SDLScancode.SDL_SCANCODE_0, '0', ')'},
            {SDLScancode.SDL_SCANCODE_1, '1', '!'},
            {SDLScancode.SDL_SCANCODE_2, '2', '@'},
            {SDLScancode.SDL_SCANCODE_3, '3', '#'},
            {SDLScancode.SDL_SCANCODE_4, '4', '$'},
            {SDLScancode.SDL_SCANCODE_5, '5', '%'},
            {SDLScancode.SDL_SCANCODE_6, '6', '^'},
            {SDLScancode.SDL_SCANCODE_7, '7', '&'},
            {SDLScancode.SDL_SCANCODE_8, '8', '*'},
            {SDLScancode.SDL_SCANCODE_9, '9', '('},
            {SDLScancode.SDL_SCANCODE_KP_0, '0', '0'},
            {SDLScancode.SDL_SCANCODE_KP_1, '1', '1'},
            {SDLScancode.SDL_SCANCODE_KP_2, '2', '2'},
            {SDLScancode.SDL_SCANCODE_KP_3, '3', '3'},
            {SDLScancode.SDL_SCANCODE_KP_4, '4', '4'},
            {SDLScancode.SDL_SCANCODE_KP_5, '5', '5'},
            {SDLScancode.SDL_SCANCODE_KP_6, '6', '6'},
            {SDLScancode.SDL_SCANCODE_KP_7, '7', '7'},
            {SDLScancode.SDL_SCANCODE_KP_8, '8', '8'},
            {SDLScancode.SDL_SCANCODE_KP_9, '9', '9'},
            {SDLScancode.SDL_SCANCODE_MINUS, '-', '_'},
            {SDLScancode.SDL_SCANCODE_EQUALS, '=', '+'},
            {SDLScancode.SDL_SCANCODE_KP_PERIOD, '.', '.'},
            {SDLScancode.SDL_SCANCODE_KP_DIVIDE, '/', '/'},
            {SDLScancode.SDL_SCANCODE_KP_MULTIPLY, '*', '*'},
            {SDLScancode.SDL_SCANCODE_KP_MINUS, '-', '-'},
            {SDLScancode.SDL_SCANCODE_KP_PLUS, '+', '+'},
            {SDLScancode.SDL_SCANCODE_KP_EQUALS, '=', '='},
            {SDLScancode.SDL_SCANCODE_BACKSLASH, '\\', '|'},
            {SDLScancode.SDL_SCANCODE_SLASH, '/', '?'},
            {SDLScancode.SDL_SCANCODE_SEMICOLON, ';', ':'},
            {SDLScancode.SDL_SCANCODE_COMMA, ',', '<'},
            {SDLScancode.SDL_SCANCODE_PERIOD, '.', '>'},
            {SDLScancode.SDL_SCANCODE_APOSTROPHE, '\'', '"'},
            {SDLScancode.SDL_SCANCODE_LEFTBRACKET, '[', '{'},
            {SDLScancode.SDL_SCANCODE_RIGHTBRACKET, ']', '}'},
            {SDLScancode.SDL_SCANCODE_TAB, '\t', '\t'},
            {SDLScancode.SDL_SCANCODE_RETURN, '\r', '\r'},
            {SDLScancode.SDL_SCANCODE_KP_ENTER, '\r', '\r'},
            {SDLScancode.SDL_SCANCODE_BACKSPACE, '\b', '\b'},
            {SDLScancode.SDL_SCANCODE_SPACE, ' ', ' '}
    };
    private static final int[][] NUMPAD_KEYS = {
            {SDLScancode.SDL_SCANCODE_KP_0},
            {SDLScancode.SDL_SCANCODE_KP_1},
            {SDLScancode.SDL_SCANCODE_KP_2},
            {SDLScancode.SDL_SCANCODE_KP_3},
            {SDLScancode.SDL_SCANCODE_KP_4},
            {SDLScancode.SDL_SCANCODE_KP_5},
            {SDLScancode.SDL_SCANCODE_KP_6},
            {SDLScancode.SDL_SCANCODE_KP_7},
            {SDLScancode.SDL_SCANCODE_KP_8},
            {SDLScancode.SDL_SCANCODE_KP_9},
            {SDLScancode.SDL_SCANCODE_KP_PERIOD},
            {SDLScancode.SDL_SCANCODE_KP_DIVIDE},
            {SDLScancode.SDL_SCANCODE_KP_MULTIPLY},
            {SDLScancode.SDL_SCANCODE_KP_MINUS},
            {SDLScancode.SDL_SCANCODE_KP_PLUS},
            {SDLScancode.SDL_SCANCODE_KP_ENTER},
            {SDLScancode.SDL_SCANCODE_KP_EQUALS}
    };
    private static final int[][] NUMPAD_TEXT_KEYS = {
            {SDLScancode.SDL_SCANCODE_KP_0},
            {SDLScancode.SDL_SCANCODE_KP_1},
            {SDLScancode.SDL_SCANCODE_KP_2},
            {SDLScancode.SDL_SCANCODE_KP_3},
            {SDLScancode.SDL_SCANCODE_KP_4},
            {SDLScancode.SDL_SCANCODE_KP_5},
            {SDLScancode.SDL_SCANCODE_KP_6},
            {SDLScancode.SDL_SCANCODE_KP_7},
            {SDLScancode.SDL_SCANCODE_KP_8},
            {SDLScancode.SDL_SCANCODE_KP_9},
            {SDLScancode.SDL_SCANCODE_KP_PERIOD},
            {SDLScancode.SDL_SCANCODE_KP_DIVIDE},
            {SDLScancode.SDL_SCANCODE_KP_MULTIPLY},
            {SDLScancode.SDL_SCANCODE_KP_MINUS},
            {SDLScancode.SDL_SCANCODE_KP_PLUS},
            {SDLScancode.SDL_SCANCODE_KP_EQUALS}
    };
    /** With the Win32 virtual key each one is while Num Lock is off. */
    private static final int[][] NUMPAD_TEXT_REQUIRING_NUM_LOCK = {
            {SDLScancode.SDL_SCANCODE_KP_0, WINDOWS_VK_INSERT},
            {SDLScancode.SDL_SCANCODE_KP_1, KeyEvent.VK_END},
            {SDLScancode.SDL_SCANCODE_KP_2, KeyEvent.VK_DOWN},
            {SDLScancode.SDL_SCANCODE_KP_3, KeyEvent.VK_PAGE_DOWN},
            {SDLScancode.SDL_SCANCODE_KP_4, KeyEvent.VK_LEFT},
            {SDLScancode.SDL_SCANCODE_KP_5, KeyEvent.VK_CLEAR},
            {SDLScancode.SDL_SCANCODE_KP_6, KeyEvent.VK_RIGHT},
            {SDLScancode.SDL_SCANCODE_KP_7, KeyEvent.VK_HOME},
            {SDLScancode.SDL_SCANCODE_KP_8, KeyEvent.VK_UP},
            {SDLScancode.SDL_SCANCODE_KP_9, KeyEvent.VK_PAGE_UP},
            {SDLScancode.SDL_SCANCODE_KP_PERIOD, WINDOWS_VK_DELETE}
    };
    private static final int[][] LAYOUT_DEPENDENT_KEYS = {
            {SDLScancode.SDL_SCANCODE_A},
            {SDLScancode.SDL_SCANCODE_B},
            {SDLScancode.SDL_SCANCODE_C},
            {SDLScancode.SDL_SCANCODE_D},
            {SDLScancode.SDL_SCANCODE_E},
            {SDLScancode.SDL_SCANCODE_F},
            {SDLScancode.SDL_SCANCODE_G},
            {SDLScancode.SDL_SCANCODE_H},
            {SDLScancode.SDL_SCANCODE_I},
            {SDLScancode.SDL_SCANCODE_J},
            {SDLScancode.SDL_SCANCODE_K},
            {SDLScancode.SDL_SCANCODE_L},
            {SDLScancode.SDL_SCANCODE_M},
            {SDLScancode.SDL_SCANCODE_N},
            {SDLScancode.SDL_SCANCODE_O},
            {SDLScancode.SDL_SCANCODE_P},
            {SDLScancode.SDL_SCANCODE_Q},
            {SDLScancode.SDL_SCANCODE_R},
            {SDLScancode.SDL_SCANCODE_S},
            {SDLScancode.SDL_SCANCODE_T},
            {SDLScancode.SDL_SCANCODE_U},
            {SDLScancode.SDL_SCANCODE_V},
            {SDLScancode.SDL_SCANCODE_W},
            {SDLScancode.SDL_SCANCODE_X},
            {SDLScancode.SDL_SCANCODE_Y},
            {SDLScancode.SDL_SCANCODE_Z},
            {SDLScancode.SDL_SCANCODE_0},
            {SDLScancode.SDL_SCANCODE_1},
            {SDLScancode.SDL_SCANCODE_2},
            {SDLScancode.SDL_SCANCODE_3},
            {SDLScancode.SDL_SCANCODE_4},
            {SDLScancode.SDL_SCANCODE_5},
            {SDLScancode.SDL_SCANCODE_6},
            {SDLScancode.SDL_SCANCODE_7},
            {SDLScancode.SDL_SCANCODE_8},
            {SDLScancode.SDL_SCANCODE_9},
            {SDLScancode.SDL_SCANCODE_GRAVE},
            {SDLScancode.SDL_SCANCODE_MINUS},
            {SDLScancode.SDL_SCANCODE_EQUALS},
            {SDLScancode.SDL_SCANCODE_LEFTBRACKET},
            {SDLScancode.SDL_SCANCODE_RIGHTBRACKET},
            {SDLScancode.SDL_SCANCODE_BACKSLASH},
            {SDLScancode.SDL_SCANCODE_SEMICOLON},
            {SDLScancode.SDL_SCANCODE_APOSTROPHE},
            {SDLScancode.SDL_SCANCODE_COMMA},
            {SDLScancode.SDL_SCANCODE_PERIOD},
            {SDLScancode.SDL_SCANCODE_SLASH},
            {SDLScancode.SDL_SCANCODE_NONUSHASH},
            {SDLScancode.SDL_SCANCODE_NONUSBACKSLASH}
    };
    private static final int[][] MAC_NATIVE_FROM_KEY = {
            {SDLScancode.SDL_SCANCODE_A, 0x00},
            {SDLScancode.SDL_SCANCODE_S, 0x01},
            {SDLScancode.SDL_SCANCODE_D, 0x02},
            {SDLScancode.SDL_SCANCODE_F, 0x03},
            {SDLScancode.SDL_SCANCODE_H, 0x04},
            {SDLScancode.SDL_SCANCODE_G, 0x05},
            {SDLScancode.SDL_SCANCODE_Z, 0x06},
            {SDLScancode.SDL_SCANCODE_X, 0x07},
            {SDLScancode.SDL_SCANCODE_C, 0x08},
            {SDLScancode.SDL_SCANCODE_V, 0x09},
            {SDLScancode.SDL_SCANCODE_B, 0x0B},
            {SDLScancode.SDL_SCANCODE_Q, 0x0C},
            {SDLScancode.SDL_SCANCODE_W, 0x0D},
            {SDLScancode.SDL_SCANCODE_E, 0x0E},
            {SDLScancode.SDL_SCANCODE_R, 0x0F},
            {SDLScancode.SDL_SCANCODE_Y, 0x10},
            {SDLScancode.SDL_SCANCODE_T, 0x11},
            {SDLScancode.SDL_SCANCODE_1, 0x12},
            {SDLScancode.SDL_SCANCODE_2, 0x13},
            {SDLScancode.SDL_SCANCODE_3, 0x14},
            {SDLScancode.SDL_SCANCODE_4, 0x15},
            {SDLScancode.SDL_SCANCODE_6, 0x16},
            {SDLScancode.SDL_SCANCODE_5, 0x17},
            {SDLScancode.SDL_SCANCODE_EQUALS, 0x18},
            {SDLScancode.SDL_SCANCODE_9, 0x19},
            {SDLScancode.SDL_SCANCODE_7, 0x1A},
            {SDLScancode.SDL_SCANCODE_MINUS, 0x1B},
            {SDLScancode.SDL_SCANCODE_8, 0x1C},
            {SDLScancode.SDL_SCANCODE_0, 0x1D},
            {SDLScancode.SDL_SCANCODE_RIGHTBRACKET, 0x1E},
            {SDLScancode.SDL_SCANCODE_O, 0x1F},
            {SDLScancode.SDL_SCANCODE_U, 0x20},
            {SDLScancode.SDL_SCANCODE_LEFTBRACKET, 0x21},
            {SDLScancode.SDL_SCANCODE_I, 0x22},
            {SDLScancode.SDL_SCANCODE_P, 0x23},
            {SDLScancode.SDL_SCANCODE_RETURN, 0x24},
            {SDLScancode.SDL_SCANCODE_L, 0x25},
            {SDLScancode.SDL_SCANCODE_J, 0x26},
            {SDLScancode.SDL_SCANCODE_APOSTROPHE, 0x27},
            {SDLScancode.SDL_SCANCODE_K, 0x28},
            {SDLScancode.SDL_SCANCODE_SEMICOLON, 0x29},
            {SDLScancode.SDL_SCANCODE_BACKSLASH, 0x2A},
            {SDLScancode.SDL_SCANCODE_COMMA, 0x2B},
            {SDLScancode.SDL_SCANCODE_SLASH, 0x2C},
            {SDLScancode.SDL_SCANCODE_N, 0x2D},
            {SDLScancode.SDL_SCANCODE_M, 0x2E},
            {SDLScancode.SDL_SCANCODE_PERIOD, 0x2F},
            {SDLScancode.SDL_SCANCODE_TAB, 0x30},
            {SDLScancode.SDL_SCANCODE_SPACE, 0x31},
            {SDLScancode.SDL_SCANCODE_GRAVE, 0x32},
            {SDLScancode.SDL_SCANCODE_BACKSPACE, 0x33},
            {SDLScancode.SDL_SCANCODE_ESCAPE, 0x35},
            {SDLScancode.SDL_SCANCODE_RGUI, 0x36},
            {SDLScancode.SDL_SCANCODE_LGUI, 0x37},
            {SDLScancode.SDL_SCANCODE_LSHIFT, 0x38},
            {SDLScancode.SDL_SCANCODE_CAPSLOCK, 0x39},
            {SDLScancode.SDL_SCANCODE_LALT, 0x3A},
            {SDLScancode.SDL_SCANCODE_LCTRL, 0x3B},
            {SDLScancode.SDL_SCANCODE_RSHIFT, 0x3C},
            {SDLScancode.SDL_SCANCODE_RALT, 0x3D},
            {SDLScancode.SDL_SCANCODE_RCTRL, 0x3E},
            {SDLScancode.SDL_SCANCODE_F17, 0x40},
            {SDLScancode.SDL_SCANCODE_KP_PERIOD, 0x41},
            {SDLScancode.SDL_SCANCODE_KP_MULTIPLY, 0x43},
            {SDLScancode.SDL_SCANCODE_KP_PLUS, 0x45},
            {SDLScancode.SDL_SCANCODE_KP_DIVIDE, 0x4B},
            {SDLScancode.SDL_SCANCODE_KP_ENTER, 0x4C},
            {SDLScancode.SDL_SCANCODE_KP_MINUS, 0x4E},
            {SDLScancode.SDL_SCANCODE_F18, 0x4F},
            {SDLScancode.SDL_SCANCODE_F19, 0x50},
            {SDLScancode.SDL_SCANCODE_KP_EQUALS, 0x51},
            {SDLScancode.SDL_SCANCODE_KP_0, 0x52},
            {SDLScancode.SDL_SCANCODE_KP_1, 0x53},
            {SDLScancode.SDL_SCANCODE_KP_2, 0x54},
            {SDLScancode.SDL_SCANCODE_KP_3, 0x55},
            {SDLScancode.SDL_SCANCODE_KP_4, 0x56},
            {SDLScancode.SDL_SCANCODE_KP_5, 0x57},
            {SDLScancode.SDL_SCANCODE_KP_6, 0x58},
            {SDLScancode.SDL_SCANCODE_KP_7, 0x59},
            {SDLScancode.SDL_SCANCODE_F20, 0x5A},
            {SDLScancode.SDL_SCANCODE_KP_8, 0x5B},
            {SDLScancode.SDL_SCANCODE_KP_9, 0x5C},
            {SDLScancode.SDL_SCANCODE_F5, 0x60},
            {SDLScancode.SDL_SCANCODE_F6, 0x61},
            {SDLScancode.SDL_SCANCODE_F7, 0x62},
            {SDLScancode.SDL_SCANCODE_F3, 0x63},
            {SDLScancode.SDL_SCANCODE_F8, 0x64},
            {SDLScancode.SDL_SCANCODE_F9, 0x65},
            {SDLScancode.SDL_SCANCODE_F11, 0x67},
            {SDLScancode.SDL_SCANCODE_F13, 0x69},
            {SDLScancode.SDL_SCANCODE_F16, 0x6A},
            {SDLScancode.SDL_SCANCODE_F14, 0x6B},
            {SDLScancode.SDL_SCANCODE_F10, 0x6D},
            {SDLScancode.SDL_SCANCODE_F12, 0x6F},
            {SDLScancode.SDL_SCANCODE_F15, 0x71},
            {SDLScancode.SDL_SCANCODE_INSERT, 0x72},
            {SDLScancode.SDL_SCANCODE_HOME, 0x73},
            {SDLScancode.SDL_SCANCODE_PAGEUP, 0x74},
            {SDLScancode.SDL_SCANCODE_DELETE, 0x75},
            {SDLScancode.SDL_SCANCODE_F4, 0x76},
            {SDLScancode.SDL_SCANCODE_END, 0x77},
            {SDLScancode.SDL_SCANCODE_F2, 0x78},
            {SDLScancode.SDL_SCANCODE_PAGEDOWN, 0x79},
            {SDLScancode.SDL_SCANCODE_F1, 0x7A},
            {SDLScancode.SDL_SCANCODE_LEFT, 0x7B},
            {SDLScancode.SDL_SCANCODE_RIGHT, 0x7C},
            {SDLScancode.SDL_SCANCODE_DOWN, 0x7D},
            {SDLScancode.SDL_SCANCODE_UP, 0x7E}
    };
    private static final int[][] MAC_NATIVE_FROM_CHARACTER = {
            {' ', 0x31},
            {'0', 0x1D},
            {')', 0x1D},
            {'1', 0x12},
            {'!', 0x12},
            {'2', 0x13},
            {'@', 0x13},
            {'3', 0x14},
            {'#', 0x14},
            {'4', 0x15},
            {'$', 0x15},
            {'5', 0x17},
            {'%', 0x17},
            {'6', 0x16},
            {'^', 0x16},
            {'7', 0x1A},
            {'&', 0x1A},
            {'8', 0x1C},
            {'*', 0x1C},
            {'9', 0x19},
            {'(', 0x19},
            {'a', 0x00},
            {'A', 0x00},
            {'b', 0x0B},
            {'B', 0x0B},
            {'c', 0x08},
            {'C', 0x08},
            {'d', 0x02},
            {'D', 0x02},
            {'e', 0x0E},
            {'E', 0x0E},
            {'f', 0x03},
            {'F', 0x03},
            {'g', 0x05},
            {'G', 0x05},
            {'h', 0x04},
            {'H', 0x04},
            {'i', 0x22},
            {'I', 0x22},
            {'j', 0x26},
            {'J', 0x26},
            {'k', 0x28},
            {'K', 0x28},
            {'l', 0x25},
            {'L', 0x25},
            {'m', 0x2E},
            {'M', 0x2E},
            {'n', 0x2D},
            {'N', 0x2D},
            {'o', 0x1F},
            {'O', 0x1F},
            {'p', 0x23},
            {'P', 0x23},
            {'q', 0x0C},
            {'Q', 0x0C},
            {'r', 0x0F},
            {'R', 0x0F},
            {'s', 0x01},
            {'S', 0x01},
            {'t', 0x11},
            {'T', 0x11},
            {'u', 0x20},
            {'U', 0x20},
            {'v', 0x09},
            {'V', 0x09},
            {'w', 0x0D},
            {'W', 0x0D},
            {'x', 0x07},
            {'X', 0x07},
            {'y', 0x10},
            {'Y', 0x10},
            {'z', 0x06},
            {'Z', 0x06},
            {';', 0x29},
            {':', 0x29},
            {'=', 0x18},
            {'+', 0x18},
            {',', 0x2B},
            {'<', 0x2B},
            {'-', 0x1B},
            {'_', 0x1B},
            {'.', 0x2F},
            {'>', 0x2F},
            {'/', 0x2C},
            {'?', 0x2C},
            {'`', 0x32},
            {'~', 0x32},
            {'[', 0x21},
            {'{', 0x21},
            {'\\', 0x2A},
            {'|', 0x2A},
            {']', 0x1E},
            {'}', 0x1E},
            {'\'', 0x27},
            {'"', 0x27},
            {'\b', 0x33},
            {'\t', 0x30},
            {'\r', 0x24},
            {0x1B, 0x35}
    };
    private static final Map<Integer, Integer> UNSHIFTED_CHARACTER_BY_KEY = createByFirstColumn(KEY_TO_CHARACTER, 1);
    private static final Map<Integer, Integer> SHIFTED_CHARACTER_BY_KEY = createByFirstColumn(KEY_TO_CHARACTER, 2);
    private static final Set<Integer> NUMPAD_KEYS_SET = createSetByFirstColumn(NUMPAD_KEYS);
    private static final Set<Integer> NUMPAD_TEXT_KEYS_SET = createSetByFirstColumn(NUMPAD_TEXT_KEYS);
    private static final Map<Integer, Integer> WINDOWS_VK_WITHOUT_NUM_LOCK = createByFirstColumn(NUMPAD_TEXT_REQUIRING_NUM_LOCK, 1);
    private static final Set<Integer> LAYOUT_DEPENDENT_KEYS_SET = createSetByFirstColumn(LAYOUT_DEPENDENT_KEYS);
    private static final Map<Integer, Integer> MAC_NATIVE_KEY_CODES_BY_KEY = createByFirstColumn(MAC_NATIVE_FROM_KEY, 1);
    private static final Map<Integer, Integer> MAC_NATIVE_KEY_CODES_BY_CHARACTER = createByFirstColumn(MAC_NATIVE_FROM_CHARACTER, 1);

    private GrapheneKeyboardMappings() {
    }

    static int windowsVkFromKey(int keyCode) {
        return WINDOWS_VK_BY_KEY.getOrDefault(keyCode, 0);
    }

    static int windowsVkFromCharacter(char character) {
        return WINDOWS_VK_BY_CHARACTER.getOrDefault((int) character, 0);
    }

    static int windowsVkFromLayoutPair(int keyCode, char character) {
        return WINDOWS_VK_LAYOUT_OVERRIDES_BY_PAIR.getOrDefault(pairKey(keyCode, character), 0);
    }

    static int macNativeFromKey(int keyCode) {
        return MAC_NATIVE_KEY_CODES_BY_KEY.getOrDefault(keyCode, 0);
    }

    static boolean hasMacNativeFromKey(int keyCode) {
        return MAC_NATIVE_KEY_CODES_BY_KEY.containsKey(keyCode);
    }

    static int macNativeFromCharacter(char character) {
        return MAC_NATIVE_KEY_CODES_BY_CHARACTER.getOrDefault((int) character, 0);
    }

    static boolean hasMacNativeFromCharacter(char character) {
        return MAC_NATIVE_KEY_CODES_BY_CHARACTER.containsKey((int) character);
    }

    static boolean isNumpadKey(int keyCode) {
        return NUMPAD_KEYS_SET.contains(keyCode);
    }

    static boolean isNumpadTextKey(int keyCode) {
        return NUMPAD_TEXT_KEYS_SET.contains(keyCode);
    }

    static boolean requiresNumLockForText(int keyCode) {
        return WINDOWS_VK_WITHOUT_NUM_LOCK.containsKey(keyCode);
    }

    static int windowsVkWithoutNumLock(int keyCode) {
        return WINDOWS_VK_WITHOUT_NUM_LOCK.getOrDefault(keyCode, 0);
    }

    static boolean isLayoutDependentKey(int keyCode) {
        return LAYOUT_DEPENDENT_KEYS_SET.contains(keyCode);
    }

    static char charFromKeyCode(int keyCode, boolean shift) {
        Map<Integer, Integer> charMap = shift ? SHIFTED_CHARACTER_BY_KEY : UNSHIFTED_CHARACTER_BY_KEY;
        Integer mappedCharacter = charMap.get(keyCode);
        if (mappedCharacter == null) {
            return KeyEvent.CHAR_UNDEFINED;
        }

        return (char) mappedCharacter.intValue();
    }

    static Map<Integer, Integer> createByFirstColumn(int[][] mappingRows, int valueColumnIndex) {
        Map<Integer, Integer> mappings = new HashMap<>();
        for (int[] mappingRow : mappingRows) {
            mappings.put(mappingRow[0], mappingRow[valueColumnIndex]);
        }

        return Map.copyOf(mappings);
    }

    private static Set<Integer> createSetByFirstColumn(int[][] rows) {
        Set<Integer> values = new HashSet<>();
        for (int[] row : rows) {
            values.add(row[0]);
        }

        return Set.copyOf(values);
    }

    private static Map<Long, Integer> createByKeyAndCharacter(int[][] rows) {
        Map<Long, Integer> mappings = new HashMap<>();
        for (int[] row : rows) {
            mappings.put(pairKey(row[0], (char) row[1]), row[2]);
        }

        return Map.copyOf(mappings);
    }

    private static long pairKey(int keyCode, char character) {
        return ((long) keyCode << 32) | (character & 0xFFFFL);
    }
}
