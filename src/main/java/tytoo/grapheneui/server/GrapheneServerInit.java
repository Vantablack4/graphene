package tytoo.grapheneui.server;

import net.fabricmc.api.ModInitializer;
import tytoo.grapheneui.server.bundle.GrapheneServerBundles;

/**
 * Graphene's common entrypoint: registers the server bundle payloads and the server side of bundle sessions. Runs on
 * clients and dedicated servers; loads nothing client-only.
 */
public final class GrapheneServerInit implements ModInitializer {
    @Override
    public void onInitialize() {
        GrapheneServerBundles.init();
    }
}
