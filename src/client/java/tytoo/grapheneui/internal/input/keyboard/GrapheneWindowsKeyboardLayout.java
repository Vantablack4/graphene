package tytoo.grapheneui.internal.input.keyboard;

import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinUser;

/**
 * The Windows keyboard layout of the calling thread (the one that owns the game window). Only loaded on Windows; JNA
 * comes with Minecraft.
 */
public final class GrapheneWindowsKeyboardLayout {
    private static final int KEY_DOWN = 0x8000;

    private GrapheneWindowsKeyboardLayout() {
    }

    /** Whether Windows counts Ctrl as held, which it also does while AltGr is. */
    public static boolean isControlDown() {
        return (User32.INSTANCE.GetAsyncKeyState(WinUser.VK_CONTROL) & KEY_DOWN) != 0;
    }

    /** The virtual key the layout gives the key at {@code scanCode}; 0 when it has none. */
    static int virtualKey(int scanCode) {
        return User32.INSTANCE.MapVirtualKeyEx(
                scanCode,
                WinUser.MAPVK_VSC_TO_VK,
                User32.INSTANCE.GetKeyboardLayout(0)
        );
    }
}
