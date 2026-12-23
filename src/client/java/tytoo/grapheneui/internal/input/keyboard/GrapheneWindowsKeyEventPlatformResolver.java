package tytoo.grapheneui.internal.input.keyboard;

import com.mojang.blaze3d.platform.InputConstants;
import org.cef.input.CefKeyEvent;
import org.lwjgl.sdl.SDLScancode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;

final class GrapheneWindowsKeyEventPlatformResolver implements GrapheneKeyEventPlatformResolver {
    private static final int[][] REMAPPED_WINDOWS_SCAN_CODES = {
            {SDLScancode.SDL_SCANCODE_LCTRL, 29},
            {SDLScancode.SDL_SCANCODE_RCTRL, 29},
            {SDLScancode.SDL_SCANCODE_DELETE, 83},
            {SDLScancode.SDL_SCANCODE_LEFT, 75},
            {SDLScancode.SDL_SCANCODE_DOWN, 80},
            {SDLScancode.SDL_SCANCODE_UP, 72},
            {SDLScancode.SDL_SCANCODE_RIGHT, 77},
            {SDLScancode.SDL_SCANCODE_PAGEDOWN, 81},
            {SDLScancode.SDL_SCANCODE_PAGEUP, 73},
            {SDLScancode.SDL_SCANCODE_END, 79},
            {SDLScancode.SDL_SCANCODE_HOME, 71},
            {SDLScancode.SDL_SCANCODE_RETURN, 28},
            {SDLScancode.SDL_SCANCODE_KP_ENTER, 28}
    };

    private static final int[][] WINDOWS_EXTENDED_KEYS = {
            {SDLScancode.SDL_SCANCODE_RALT},
            {SDLScancode.SDL_SCANCODE_RCTRL},
            {SDLScancode.SDL_SCANCODE_INSERT},
            {SDLScancode.SDL_SCANCODE_DELETE},
            {SDLScancode.SDL_SCANCODE_HOME},
            {SDLScancode.SDL_SCANCODE_END},
            {SDLScancode.SDL_SCANCODE_PAGEUP},
            {SDLScancode.SDL_SCANCODE_PAGEDOWN},
            {SDLScancode.SDL_SCANCODE_UP},
            {SDLScancode.SDL_SCANCODE_DOWN},
            {SDLScancode.SDL_SCANCODE_LEFT},
            {SDLScancode.SDL_SCANCODE_RIGHT},
            {SDLScancode.SDL_SCANCODE_KP_ENTER},
            {SDLScancode.SDL_SCANCODE_KP_DIVIDE},
            {SDLScancode.SDL_SCANCODE_NUMLOCKCLEAR},
            {SDLScancode.SDL_SCANCODE_PRINTSCREEN}
    };

    private static final Map<Integer, Integer> REMAPPED_WINDOWS_SCAN_CODE_BY_KEY = createByFirstColumn(REMAPPED_WINDOWS_SCAN_CODES);
    private static final Set<Integer> WINDOWS_EXTENDED_KEY_SET = createSetByFirstColumn(WINDOWS_EXTENDED_KEYS);

    private final IntUnaryOperator layoutKeyCodeByScanCode;

    GrapheneWindowsKeyEventPlatformResolver() {
        this(GrapheneWindowsKeyboardLayout::virtualKey);
    }

    GrapheneWindowsKeyEventPlatformResolver(IntUnaryOperator layoutKeyCodeByScanCode) {
        this.layoutKeyCodeByScanCode = layoutKeyCodeByScanCode;
    }

    private static int remapWindowsScanCode(int keyCode) {
        return REMAPPED_WINDOWS_SCAN_CODE_BY_KEY.getOrDefault(keyCode, 0);
    }

    private static boolean isWindowsExtendedKey(int keyCode) {
        return WINDOWS_EXTENDED_KEY_SET.contains(keyCode);
    }

    private static Map<Integer, Integer> createByFirstColumn(int[][] rows) {
        Map<Integer, Integer> mappings = new HashMap<>();
        for (int[] row : rows) {
            mappings.put(row[0], row[1]);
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

    @Override
    public int resolveScanCode(int keyCode) {
        int remappedScanCode = remapWindowsScanCode(keyCode);
        return remappedScanCode != 0 ? remappedScanCode : GrapheneNativeScanCodes.windows(keyCode);
    }

    /**
     * SDL names a key after its place on a US keyboard, but Windows virtual keys follow the layout: on a Turkish Q
     * keyboard SDL's "=" key is VK_OEM_MINUS. Chromium turns the virtual key back into {@code KeyboardEvent.key} with
     * the layout, so one taken from the US place reached a page as another key, or as "Unidentified".
     */
    @Override
    public int resolveLayoutKeyCode(int keyCode, int scanCode) {
        boolean typesCharacter = keyCode == SDLScancode.SDL_SCANCODE_SPACE || GrapheneKeyboardMappings.isLayoutDependentKey(keyCode);
        return typesCharacter && scanCode > 0 ? layoutKeyCodeByScanCode.applyAsInt(scanCode) : 0;
    }

    @Override
    public int getNativeKeyCode(int keyCode, int scanCode, char character, boolean pressed) {
        if (scanCode <= 0) {
            return 0;
        }

        return CefKeyEvent.buildWindowsNativeKeyCode(scanCode, isWindowsExtendedKey(keyCode), !pressed);
    }

    @Override
    public long getScanCode(int scanCode) {
        if (scanCode <= 0) {
            return 0L;
        }

        return scanCode & 0xFFL;
    }

    @Override
    public int getCharNativeKeyCode(char character) {
        return 0;
    }

    @Override
    public int sanitizeCharEventModifiers(int modifiers, boolean rightAltPressed) {
        boolean hasControlModifier = (modifiers & InputConstants.MOD_CONTROL) != 0;
        boolean hasAltModifier = (modifiers & InputConstants.MOD_ALT) != 0;
        if (rightAltPressed && hasControlModifier && hasAltModifier) {
            return modifiers & ~(InputConstants.MOD_CONTROL | InputConstants.MOD_ALT);
        }

        return modifiers;
    }
}
