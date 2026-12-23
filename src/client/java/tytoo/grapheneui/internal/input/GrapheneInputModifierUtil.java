package tytoo.grapheneui.internal.input;

import com.mojang.blaze3d.platform.InputConstants;
import org.cef.misc.EventFlags;
import org.lwjgl.sdl.SDLKeycode;
import org.lwjgl.sdl.SDLScancode;
import tytoo.grapheneui.internal.input.keyboard.GrapheneWindowsKeyboardLayout;
import tytoo.grapheneui.internal.platform.GraphenePlatform;

import java.util.function.BooleanSupplier;

public final class GrapheneInputModifierUtil {
    private GrapheneInputModifierUtil() {
    }

    public static int toCefCommonModifiers(int modifiers) {
        int cefModifiers = EventFlags.EVENTFLAG_NONE;
        if ((modifiers & InputConstants.MOD_SHIFT) != 0) {
            cefModifiers |= EventFlags.EVENTFLAG_SHIFT_DOWN;
        }

        if ((modifiers & InputConstants.MOD_CONTROL) != 0) {
            cefModifiers |= EventFlags.EVENTFLAG_CONTROL_DOWN;
        }

        if ((modifiers & InputConstants.MOD_ALT) != 0) {
            cefModifiers |= EventFlags.EVENTFLAG_ALT_DOWN;
        }

        if ((modifiers & InputConstants.MOD_SUPER) != 0) {
            cefModifiers |= EventFlags.EVENTFLAG_COMMAND_DOWN;
        }

        return cefModifiers;
    }

    public static int currentModifiers() {
        int modifiers = 0;
        if (isEitherKeyDown(SDLScancode.SDL_SCANCODE_LSHIFT, SDLScancode.SDL_SCANCODE_RSHIFT)) {
            modifiers |= InputConstants.MOD_SHIFT;
        }

        if (isEitherKeyDown(SDLScancode.SDL_SCANCODE_LCTRL, SDLScancode.SDL_SCANCODE_RCTRL)) {
            modifiers |= InputConstants.MOD_CONTROL;
        }

        if (isEitherKeyDown(SDLScancode.SDL_SCANCODE_LALT, SDLScancode.SDL_SCANCODE_RALT)) {
            modifiers |= InputConstants.MOD_ALT;
        }

        if (isEitherKeyDown(SDLScancode.SDL_SCANCODE_LGUI, SDLScancode.SDL_SCANCODE_RGUI)) {
            modifiers |= InputConstants.MOD_SUPER;
        }

        return modifiers;
    }

    /**
     * Windows' AltGr is Ctrl and Alt together, and that is how pages have always got it. SDL hides the Ctrl, so a key
     * event that carries the right Alt asks Windows for it; a layout without AltGr has none.
     */
    public static int withSystemControl(int modifiers) {
        return GraphenePlatform.isWindows()
                ? withSystemControl(modifiers, GrapheneWindowsKeyboardLayout::isControlDown)
                : modifiers;
    }

    static int withSystemControl(int modifiers, BooleanSupplier controlDown) {
        boolean rightAlt = (modifiers & SDLKeycode.SDL_KMOD_RALT) != 0;
        return rightAlt && controlDown.getAsBoolean() ? modifiers | InputConstants.MOD_CONTROL : modifiers;
    }

    public static int mergeWithCurrentModifiers(int modifiers) {
        return modifiers | currentModifiers();
    }

    public static boolean isEditShortcutModifierDown(int modifiers) {
        if (GraphenePlatform.isMac()) {
            return (modifiers & InputConstants.MOD_SUPER) != 0;
        }

        return (modifiers & InputConstants.MOD_CONTROL) != 0;
    }

    private static boolean isEitherKeyDown(int leftKey, int rightKey) {
        return InputConstants.isKeyDown(leftKey) || InputConstants.isKeyDown(rightKey);
    }
}
