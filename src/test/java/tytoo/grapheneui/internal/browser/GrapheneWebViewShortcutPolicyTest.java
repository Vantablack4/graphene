package tytoo.grapheneui.internal.browser;

import com.mojang.blaze3d.platform.InputConstants;
import org.junit.jupiter.api.Test;
import org.lwjgl.sdl.SDLScancode;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GrapheneWebViewShortcutPolicyTest {
    private static final int EDIT_SHORTCUT_MODIFIERS = InputConstants.MOD_CONTROL | InputConstants.MOD_SUPER;

    @Test
    void recognizesKeyboardZoomShortcuts() {
        assertTrue(GrapheneWebViewShortcutPolicy.isZoomShortcut(SDLScancode.SDL_SCANCODE_EQUALS, EDIT_SHORTCUT_MODIFIERS));
        assertTrue(GrapheneWebViewShortcutPolicy.isZoomShortcut(SDLScancode.SDL_SCANCODE_MINUS, EDIT_SHORTCUT_MODIFIERS));
        assertTrue(GrapheneWebViewShortcutPolicy.isZoomShortcut(SDLScancode.SDL_SCANCODE_0, EDIT_SHORTCUT_MODIFIERS));
        assertTrue(GrapheneWebViewShortcutPolicy.isZoomShortcut(SDLScancode.SDL_SCANCODE_KP_PLUS, EDIT_SHORTCUT_MODIFIERS));
        assertTrue(GrapheneWebViewShortcutPolicy.isZoomShortcut(SDLScancode.SDL_SCANCODE_KP_MINUS, EDIT_SHORTCUT_MODIFIERS));
    }

    @Test
    void leavesOrdinaryKeyboardInputAvailable() {
        assertFalse(GrapheneWebViewShortcutPolicy.isZoomShortcut(SDLScancode.SDL_SCANCODE_EQUALS, 0));
        assertFalse(GrapheneWebViewShortcutPolicy.isZoomShortcut(SDLScancode.SDL_SCANCODE_A, EDIT_SHORTCUT_MODIFIERS));
    }

    @Test
    void recognizesAltF4OnlyWithAltModifier() {
        assertTrue(GrapheneWebViewShortcutPolicy.isAltF4Shortcut(SDLScancode.SDL_SCANCODE_F4, InputConstants.MOD_ALT));
        assertFalse(GrapheneWebViewShortcutPolicy.isAltF4Shortcut(SDLScancode.SDL_SCANCODE_F4, 0));
        assertFalse(GrapheneWebViewShortcutPolicy.isAltF4Shortcut(SDLScancode.SDL_SCANCODE_F5, InputConstants.MOD_ALT));
    }
}
