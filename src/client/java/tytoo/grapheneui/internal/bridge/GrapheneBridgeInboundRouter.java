package tytoo.grapheneui.internal.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import org.cef.callback.CefQueryCallback;
import tytoo.grapheneui.api.bridge.GrapheneBridgeRequestHandler;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;
import tytoo.grapheneui.internal.mc.McClient;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Predicate;

/**
 * Routes the page's events, requests and responses. The endpoint has already checked the packet's nonce on the CEF
 * thread; the router checks it again on the render thread before it dispatches anything, and once more before it
 * answers a request whose handler finished later.
 */
final class GrapheneBridgeInboundRouter {
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneBridgeInboundRouter.class);

    private final GrapheneBridgeMessageCodec codec;
    private final GrapheneBridgeHandlerRegistry handlers;
    private final GrapheneBridgeRequestLifecycle requestLifecycle;
    private final Predicate<String> activeNonce;

    GrapheneBridgeInboundRouter(
            GrapheneBridgeMessageCodec codec,
            GrapheneBridgeHandlerRegistry handlers,
            GrapheneBridgeRequestLifecycle requestLifecycle,
            Predicate<String> activeNonce
    ) {
        this.codec = Objects.requireNonNull(codec, "codec");
        this.handlers = Objects.requireNonNull(handlers, "handlers");
        this.requestLifecycle = Objects.requireNonNull(requestLifecycle, "requestLifecycle");
        this.activeNonce = Objects.requireNonNull(activeNonce, "activeNonce");
    }

    private static void onMainThread(Runnable task) {
        if (!GrapheneBridgeEndpoint.minecraftAvailable()) {
            task.run();
            return;
        }

        McClient.runOnMainThread(task);
    }

    boolean route(GrapheneBridgePacket packet, CefQueryCallback callback) {
        DEBUG_LOGGER.debug("Routing inbound bridge packet kind={} id={} channel={}", packet.kind, packet.id, packet.channel);

        if (packet.kind == null || packet.kind.isBlank()) {
            callback.failure(400, "Bridge message is missing kind");
            return true;
        }

        switch (packet.kind) {
            case GrapheneBridgeProtocol.KIND_EVENT -> handleEvent(packet, callback);
            case GrapheneBridgeProtocol.KIND_REQUEST -> handleRequest(packet, callback);
            case GrapheneBridgeProtocol.KIND_RESPONSE -> {
                callback.success(GrapheneBridgeProtocol.EMPTY_RESPONSE_JSON);
                onMainThread(() -> {
                    if (!activeNonce.test(packet.nonce)) {
                        DEBUG_LOGGER.debug("Dropped a late bridge response from an earlier document id={}", packet.id);
                        return;
                    }

                    requestLifecycle.handleResponse(packet);
                });
            }
            default -> callback.failure(400, "Unknown bridge message kind: " + packet.kind);
        }

        return true;
    }

    private void handleEvent(GrapheneBridgePacket packet, CefQueryCallback callback) {
        if (packet.channel == null || packet.channel.isBlank()) {
            callback.failure(400, "Bridge event is missing channel");
            return;
        }

        callback.success(GrapheneBridgeProtocol.EMPTY_RESPONSE_JSON);
        String payloadJson = codec.payloadToJson(packet.payload);
        DEBUG_LOGGER.debugIfEnabled(logger -> {
            int payloadSize = payloadJson == null ? 0 : payloadJson.length();
            logger.debug("Dispatching inbound bridge event channel={} payloadSize={}", packet.channel, payloadSize);
        });
        onMainThread(() -> {
            if (activeNonce.test(packet.nonce)) {
                handlers.dispatchEvent(packet.channel, payloadJson);
            }
        });
    }

    private void handleRequest(GrapheneBridgePacket packet, CefQueryCallback callback) {
        if (packet.id == null || packet.id.isBlank()) {
            callback.success(codec.createErrorResponseJson(null, packet.channel, "invalid_request", "Bridge request is missing id"));
            return;
        }

        if (packet.channel == null || packet.channel.isBlank()) {
            callback.success(codec.createErrorResponseJson(packet.id, null, "invalid_request", "Bridge request is missing channel"));
            return;
        }

        GrapheneBridgeRequestHandler requestHandler = handlers.requestHandler(packet.channel);
        if (requestHandler == null) {
            callback.success(codec.createErrorResponseJson(
                    packet.id,
                    packet.channel,
                    "handler_not_found",
                    "No Java bridge handler for channel '" + packet.channel + "'"
            ));
            return;
        }

        String requestPayloadJson = codec.payloadToJson(packet.payload);
        DEBUG_LOGGER.debugIfEnabled(logger -> {
            int payloadSize = requestPayloadJson == null ? 0 : requestPayloadJson.length();
            logger.debug("Dispatching inbound bridge request id={} channel={} payloadSize={}", packet.id, packet.channel, payloadSize);
        });
        onMainThread(() -> {
            if (!activeNonce.test(packet.nonce)) {
                callback.failure(GrapheneBridgeProtocol.STALE_DOCUMENT_ERROR_CODE, "Graphene bridge: not the current document");
                return;
            }

            CompletableFuture<String> responseFuture;
            try {
                responseFuture = requestHandler.handle(packet.channel, requestPayloadJson);
            } catch (RuntimeException exception) {
                DEBUG_LOGGER.debug("Bridge request handler failed id={} channel={} message={}", packet.id, packet.channel, exception.getMessage());
                callback.success(codec.createErrorResponseJson(packet.id, packet.channel, "java_handler_error", exception.getMessage()));
                return;
            }

            handleRequestResponse(packet, callback, responseFuture);
        });
    }

    private void handleRequestResponse(GrapheneBridgePacket packet, CefQueryCallback callback, CompletableFuture<String> responseFuture) {
        if (responseFuture == null) {
            callback.success(codec.createSuccessResponseJson(packet.id, packet.channel, JsonNull.INSTANCE));
            return;
        }

        responseFuture.whenComplete((responsePayloadJson, throwable) -> {
            if (!activeNonce.test(packet.nonce)) {
                callback.failure(GrapheneBridgeProtocol.STALE_DOCUMENT_ERROR_CODE, "Graphene bridge: not the current document");
                return;
            }

            if (throwable != null) {
                Throwable rootCause = unwrap(throwable);
                DEBUG_LOGGER.debug("Bridge request future failed id={} channel={} message={}", packet.id, packet.channel, rootCause.getMessage());
                callback.success(codec.createErrorResponseJson(packet.id, packet.channel, "java_handler_error", rootCause.getMessage()));
                return;
            }

            JsonElement responsePayload;
            try {
                responsePayload = codec.parsePayloadJson(responsePayloadJson);
            } catch (IllegalArgumentException exception) {
                callback.success(codec.createErrorResponseJson(packet.id, packet.channel, "invalid_response", exception.getMessage()));
                return;
            }

            callback.success(codec.createSuccessResponseJson(packet.id, packet.channel, responsePayload));
        });
    }

    private Throwable unwrap(Throwable throwable) {
        if (throwable instanceof CompletionException completionException && completionException.getCause() != null) {
            return completionException.getCause();
        }

        return throwable;
    }
}
