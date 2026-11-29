package tytoo.grapheneui.internal.bridge;

import com.google.gson.JsonElement;

final class GrapheneBridgePacket {
    String bridge;
    String kind;
    String nonce;
    String id;
    String channel;
    JsonElement payload;
    Boolean ok;
    GrapheneBridgePacketError error;
}
