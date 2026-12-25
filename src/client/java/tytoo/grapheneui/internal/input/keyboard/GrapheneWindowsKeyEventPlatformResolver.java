package tytoo.grapheneui.internal.input.keyboard;

import com.mojang.blaze3d.platform.InputConstants;
import org.cef.input.CefKeyEvent;
import org.lwjgl.sdl.SDLScancode;

import java.util.function.IntUnaryOperator;

final class GrapheneWindowsKeyEventPlatformResolver implements GrapheneKeyEventPlatformResolver {
    private static final int EXTENDED_KEY = 0x100;

    private final IntUnaryOperator layoutKeyCodeByScanCode;

    GrapheneWindowsKeyEventPlatformResolver() {
        this(GrapheneWindowsKeyboardLayout::virtualKey);
    }

    GrapheneWindowsKeyEventPlatformResolver(IntUnaryOperator layoutKeyCodeByScanCode) {
        this.layoutKeyCodeByScanCode = layoutKeyCodeByScanCode;
    }

    @Override
    public int resolveScanCode(int keyCode) {
        return GrapheneNativeScanCodes.windows(keyCode);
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

        return CefKeyEvent.buildWindowsNativeKeyCode(scanCode, (scanCode & EXTENDED_KEY) != 0, !pressed);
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
