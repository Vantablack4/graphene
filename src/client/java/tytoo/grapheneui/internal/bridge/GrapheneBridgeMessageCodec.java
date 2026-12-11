package tytoo.grapheneui.internal.bridge;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;

import java.io.IOException;
import java.io.StringReader;
import java.util.Objects;

final class GrapheneBridgeMessageCodec {
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneBridgeMessageCodec.class);
    private static final String FIELD_BRIDGE = "bridge";
    private static final String FIELD_PAYLOAD = "payload";
    private final Gson gson;

    GrapheneBridgeMessageCodec(Gson gson) {
        this.gson = Objects.requireNonNull(gson, "gson");
    }

    GrapheneBridgePacket parsePacket(String requestJson) {
        if (requestJson == null || requestJson.isBlank()) {
            return null;
        }

        try {
            JsonObject jsonObject = JsonParser.parseString(requestJson).getAsJsonObject();
            JsonElement bridgeElement = jsonObject.get(FIELD_BRIDGE);
            if (bridgeElement == null || !bridgeElement.isJsonPrimitive()) {
                return null;
            }

            GrapheneBridgePacket packet = gson.fromJson(jsonObject, GrapheneBridgePacket.class);
            if (!GrapheneBridgeProtocol.NAME.equals(packet.bridge)) {
                return null;
            }

            return packet;
        } catch (RuntimeException exception) {
            int requestSize = requestJson.length();
            DEBUG_LOGGER.debugIfEnabled(logger -> {
                logger.debug("Failed to parse bridge packet JSON requestSize={}", requestSize);
                logger.debug("Bridge packet parse failure stack trace", exception);
            });
            return null;
        }
    }

    JsonElement parsePayloadJson(String payloadJson) {
        String value = payloadJson == null ? "null" : payloadJson;
        try {
            return JsonParser.parseString(value);
        } catch (JsonSyntaxException exception) {
            throw new IllegalArgumentException("payloadJson must be a valid JSON value", exception);
        }
    }

    String payloadToJson(JsonElement payload) {
        if (payload == null || payload.isJsonNull()) {
            return "null";
        }

        return gson.toJson(payload);
    }

    String createOutboundPacketJson(String kind, String id, String channel, JsonElement payload) {
        return createOutboundPacketJson(kind, id, channel, payload, null);
    }

    String createOutboundPacketJson(String kind, String id, String channel, JsonElement payload, String coalesce) {
        JsonObject packet = new JsonObject();
        packet.addProperty(FIELD_BRIDGE, GrapheneBridgeProtocol.NAME);
        packet.addProperty("version", GrapheneBridgeProtocol.VERSION);
        packet.addProperty("kind", kind);
        if (id != null) {
            packet.addProperty("id", id);
        }
        packet.addProperty("channel", channel);
        if (coalesce != null) {
            packet.addProperty("coalesce", coalesce);
        }
        packet.add(FIELD_PAYLOAD, payload == null ? JsonNull.INSTANCE : payload);
        return gson.toJson(packet);
    }

    /**
     * The packet for an event whose payload is already JSON text, with the payload placed in it as it is. Parsing a
     * page's view into a tree and writing the tree out again cost the render thread 1-2 ms for each 10-20 KB view
     * (reports/panel-performance-runtime.md); checking the text with a streaming reader allocates almost nothing.
     * Returns {@code null} when the payload is not one strict JSON value, so the caller takes the parsing path, which
     * also accepts Gson's lenient forms and writes them out as strict JSON.
     */
    String createOutboundEventJsonVerbatim(String kind, String channel, String payloadJson, String coalesce) {
        if (payloadJson == null || !isStrictJsonValue(payloadJson)) {
            return null;
        }

        StringBuilder packet = new StringBuilder(payloadJson.length() + channel.length() + 128);
        packet.append("{\"").append(FIELD_BRIDGE).append("\":").append(gson.toJson(GrapheneBridgeProtocol.NAME))
                .append(",\"version\":").append(gson.toJson(GrapheneBridgeProtocol.VERSION))
                .append(",\"kind\":").append(gson.toJson(kind))
                .append(",\"channel\":").append(gson.toJson(channel));
        if (coalesce != null) {
            packet.append(",\"coalesce\":").append(gson.toJson(coalesce));
        }
        return packet.append(",\"").append(FIELD_PAYLOAD).append("\":").append(payloadJson).append('}').toString();
    }

    static boolean isStrictJsonValue(String json) {
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.setStrictness(Strictness.STRICT);
            reader.skipValue();
            return reader.peek() == JsonToken.END_DOCUMENT;
        } catch (IOException | RuntimeException notStrict) {
            return false;
        }
    }

    String createStatePacketJson(JsonObject state, boolean force) {
        JsonObject packet = new JsonObject();
        packet.addProperty(FIELD_BRIDGE, GrapheneBridgeProtocol.NAME);
        packet.addProperty("version", GrapheneBridgeProtocol.VERSION);
        packet.addProperty("kind", GrapheneBridgeProtocol.KIND_STATE);
        packet.addProperty("force", force);
        packet.add(FIELD_PAYLOAD, state == null ? JsonNull.INSTANCE : state);
        return gson.toJson(packet);
    }

    String createPingJson(String id) {
        JsonObject packet = new JsonObject();
        packet.addProperty(FIELD_BRIDGE, GrapheneBridgeProtocol.NAME);
        packet.addProperty("version", GrapheneBridgeProtocol.VERSION);
        packet.addProperty("kind", GrapheneBridgeProtocol.KIND_PING);
        packet.addProperty("id", id);
        return gson.toJson(packet);
    }

    String toJson(JsonElement element) {
        return gson.toJson(element);
    }

    String createSuccessResponseJson(String requestId, String channel, JsonElement payload) {
        JsonObject response = createResponseBase(requestId, channel);
        response.addProperty("ok", true);
        response.add(FIELD_PAYLOAD, payload == null ? JsonNull.INSTANCE : payload);
        return gson.toJson(response);
    }

    String createErrorResponseJson(String requestId, String channel, String errorCode, String errorMessage) {
        JsonObject response = createResponseBase(requestId, channel);
        response.addProperty("ok", false);
        response.add(FIELD_PAYLOAD, JsonNull.INSTANCE);

        JsonObject error = new JsonObject();
        error.addProperty("code", errorCode == null ? "bridge_error" : errorCode);
        error.addProperty("message", errorMessage == null ? "Bridge request failed" : errorMessage);
        response.add("error", error);
        return gson.toJson(response);
    }

    String quoteJsString(String value) {
        return gson.toJson(value);
    }

    private JsonObject createResponseBase(String requestId, String channel) {
        JsonObject response = new JsonObject();
        response.addProperty(FIELD_BRIDGE, GrapheneBridgeProtocol.NAME);
        response.addProperty("version", GrapheneBridgeProtocol.VERSION);
        response.addProperty("kind", GrapheneBridgeProtocol.KIND_RESPONSE);
        if (requestId != null) {
            response.addProperty("id", requestId);
        }
        if (channel != null) {
            response.addProperty("channel", channel);
        }
        return response;
    }
}
