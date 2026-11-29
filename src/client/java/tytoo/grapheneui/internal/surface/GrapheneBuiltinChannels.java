package tytoo.grapheneui.internal.surface;

import tytoo.grapheneui.api.surface.BrowserSurface;

/**
 * Bridge channels Graphene itself answers on every surface (sound, tooltips, environment). Installed once per
 * surface when it is built.
 */
public final class GrapheneBuiltinChannels {
    private GrapheneBuiltinChannels() {
    }

    public static void install(BrowserSurface surface) {
        // Filled in by the host-services work (graphene:sound, graphene:tooltip).
    }
}
