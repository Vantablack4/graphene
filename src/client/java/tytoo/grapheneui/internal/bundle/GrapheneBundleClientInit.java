package tytoo.grapheneui.internal.bundle;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import tytoo.grapheneui.server.net.GrapheneBundlePayloads;

/**
 * Client entrypoint for server bundles. The payload types are registered by the common entrypoint, which Fabric runs
 * first; registering again here is a no-op guard.
 */
public final class GrapheneBundleClientInit implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        GrapheneBundlePayloads.register();
        ClientPlayNetworking.registerGlobalReceiver(GrapheneBundlePayloads.Offer.TYPE,
                (payload, context) -> GrapheneBundleClient.onOffer(payload));
        ClientPlayNetworking.registerGlobalReceiver(GrapheneBundlePayloads.Chunk.TYPE,
                (payload, context) -> GrapheneBundleClient.onChunk(payload));
        ClientPlayNetworking.registerGlobalReceiver(GrapheneBundlePayloads.Open.TYPE,
                (payload, context) -> GrapheneBundleClient.onServerOpen(payload));
        ClientPlayNetworking.registerGlobalReceiver(GrapheneBundlePayloads.Event.TYPE,
                (payload, context) -> GrapheneBundleClient.onServerEvent(payload));
        ClientPlayNetworking.registerGlobalReceiver(GrapheneBundlePayloads.Close.TYPE,
                (payload, context) -> GrapheneBundleClient.onServerClose(payload));
        ClientTickEvents.END_CLIENT_TICK.register(client -> GrapheneBundleClient.tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(GrapheneBundleClient::onDisconnect));
    }
}
