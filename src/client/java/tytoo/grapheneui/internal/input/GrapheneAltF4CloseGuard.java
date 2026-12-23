package tytoo.grapheneui.internal.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.sdl.SDLScancode;
import tytoo.grapheneui.api.widget.GrapheneWebViewWidget;
import tytoo.grapheneui.internal.mc.McClient;
import tytoo.grapheneui.internal.screen.GrapheneScreenBridge;

public final class GrapheneAltF4CloseGuard {
    private GrapheneAltF4CloseGuard() {
    }

    public static boolean shouldBlock() {
        if (!isAltF4Down()) {
            return false;
        }

        try {
            Screen screen = McClient.currentScreen();
            if (!(screen instanceof GrapheneScreenBridge screenBridge)) {
                return false;
            }

            for (GrapheneWebViewWidget webViewWidget : screenBridge.graphene$webViewWidgets()) {
                if (!webViewWidget.getSurface().allowsAltF4Close()) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
            // Preserve normal close behavior if the current screen is unavailable.
            return false;
        }

        return false;
    }

    private static boolean isAltF4Down() {
        return InputConstants.isKeyDown(SDLScancode.SDL_SCANCODE_F4)
                && (InputConstants.isKeyDown(SDLScancode.SDL_SCANCODE_LALT)
                    || InputConstants.isKeyDown(SDLScancode.SDL_SCANCODE_RALT));
    }
}
