package tytoo.grapheneui.internal.screen;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import tytoo.grapheneui.api.surface.BrowserSurface;
import tytoo.grapheneui.api.widget.GrapheneWebViewWidget;

import java.util.List;

/**
 * Escape must always get the player out of a page that cannot answer it. A screen closes on Escape when every web
 * view is still starting or failed to start (and the screen closes on Escape at all), or when any page crashed, hangs
 * or never got its bridge, whatever the screen's own Escape rule says.
 */
public final class GrapheneStartupEscape {
    private GrapheneStartupEscape() {
    }

    public static boolean closeIfStarting(Screen screen, KeyEvent event) {
        if (!event.isEscape() || !(screen instanceof GrapheneScreenBridge screenBridge)) {
            return false;
        }

        List<GrapheneWebViewWidget> webViews = screenBridge.graphene$webViewWidgets();
        if (webViews.isEmpty()) {
            return false;
        }

        for (GrapheneWebViewWidget webView : webViews) {
            BrowserSurface surface = webView.getSurface();
            if (surface != null && surface.health().overridesEscape()) {
                screen.onClose();
                return true;
            }
        }

        if (!screen.shouldCloseOnEsc()) {
            return false;
        }

        for (GrapheneWebViewWidget webView : webViews) {
            if (!webView.isStarting() && !webView.hasFailed()) {
                return false;
            }
        }

        screen.onClose();
        return true;
    }
}
