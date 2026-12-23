package tytoo.grapheneui.internal.browser;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLScancode;
import tytoo.grapheneui.internal.input.GrapheneInputModifierUtil;

public final class GrapheneWebViewShortcutPolicy {
    private GrapheneWebViewShortcutPolicy() {
    }

    public static boolean isZoomShortcut(int keyCode, int modifiers) {
        if (!GrapheneInputModifierUtil.isEditShortcutModifierDown(modifiers)) {
            return false;
        }

        return switch (keyCode) {
            case SDLScancode.SDL_SCANCODE_EQUALS,
                 SDLScancode.SDL_SCANCODE_MINUS,
                 SDLScancode.SDL_SCANCODE_0,
                 SDLScancode.SDL_SCANCODE_KP_PLUS,
                 SDLScancode.SDL_SCANCODE_KP_MINUS,
                 SDLScancode.SDL_SCANCODE_KP_0 -> true;
            default -> false;
        };
    }

    public static boolean isAltF4Shortcut(int keyCode, int modifiers) {
        return keyCode == SDLScancode.SDL_SCANCODE_F4 && (modifiers & InputConstants.MOD_ALT) != 0;
    }
}
