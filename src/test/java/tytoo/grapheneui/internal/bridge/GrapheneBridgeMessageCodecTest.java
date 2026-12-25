package tytoo.grapheneui.internal.bridge;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class GrapheneBridgeMessageCodecTest {
    private static GrapheneBridgeMessageCodec createCodec() {
        return new GrapheneBridgeMessageCodec(new Gson());
    }

    @Test
    void parsePacketReturnsPacketForValidMessage() {
        GrapheneBridgeMessageCodec codec = createCodec();

        GrapheneBridgePacket packet = codec.parsePacket(
                """
                        {
                          "bridge":"graphene-ui",
                          "version":1,
                          "kind":"event",
                          "channel":"debug:event",
                          "payload":{"ok":true}
                        }
                        """
        );

        assertNotNull(packet);
        assertEquals(GrapheneBridgeProtocol.NAME, packet.bridge);
        assertEquals(GrapheneBridgeProtocol.KIND_EVENT, packet.kind);
        assertEquals("debug:event", packet.channel);
        assertNotNull(packet.payload);
        assertTrue(packet.payload.getAsJsonObject().get("ok").getAsBoolean());
    }

    @Test
    void parsePacketReturnsNullForBlankOrWrongBridge() {
        GrapheneBridgeMessageCodec codec = createCodec();

        assertNull(codec.parsePacket(""));
        assertNull(codec.parsePacket("   "));
        assertNull(codec.parsePacket("{\"bridge\":\"other\",\"kind\":\"event\"}"));
    }

    @Test
    void parsePayloadJsonThrowsForInvalidJson() {
        GrapheneBridgeMessageCodec codec = createCodec();

        assertThrows(IllegalArgumentException.class, () -> codec.parsePayloadJson("{"));
    }

    @Test
    void createSuccessResponseJsonContainsExpectedFields() {
        GrapheneBridgeMessageCodec codec = createCodec();
        JsonElement payload = codec.parsePayloadJson("{\"sum\":12}");

        String responseJson = codec.createSuccessResponseJson("id-1", "debug:sum", payload);
        JsonObject response = JsonParser.parseString(responseJson).getAsJsonObject();

        assertEquals(GrapheneBridgeProtocol.NAME, response.get("bridge").getAsString());
        assertEquals(GrapheneBridgeProtocol.KIND_RESPONSE, response.get("kind").getAsString());
        assertTrue(response.get("ok").getAsBoolean());
        assertEquals(12, response.getAsJsonObject("payload").get("sum").getAsInt());
    }

    @Test
    void verbatimEventPacketEqualsTheParsedOne() {
        GrapheneBridgeMessageCodec codec = createCodec();
        String payload = "{\"type\":\"snapshot\",\"view\":{\"name\":\"Şehir <Kışla>\",\"n\":1.5e3,\"list\":[1,null,true,\"a\\\"b\"],\"t\":\"\u2028\"}}";

        String verbatim = codec.createOutboundEventJsonVerbatim(GrapheneBridgeProtocol.KIND_EVENT, "vb:admin:server-event", payload, null);
        String parsed = codec.createOutboundPacketJson(
                GrapheneBridgeProtocol.KIND_EVENT, null, "vb:admin:server-event", codec.parsePayloadJson(payload));

        assertNotNull(verbatim);
        assertEquals(JsonParser.parseString(parsed), JsonParser.parseString(verbatim));
    }

    @Test
    void verbatimEventPacketCarriesTheCoalescingKey() {
        GrapheneBridgeMessageCodec codec = createCodec();

        String verbatim = codec.createOutboundEventJsonVerbatim(GrapheneBridgeProtocol.KIND_EVENT, "c", "[1,2]", "k");
        String parsed = codec.createOutboundPacketJson(GrapheneBridgeProtocol.KIND_EVENT, null, "c", codec.parsePayloadJson("[1,2]"), "k");

        assertEquals(JsonParser.parseString(parsed), JsonParser.parseString(verbatim));
    }

    @Test
    void verbatimEventPacketRefusesWhatIsNotOneStrictJsonValue() {
        GrapheneBridgeMessageCodec codec = createCodec();

        for (String payload : new String[] {"{'a':1}", "{a:1}", "NaN", "1 2", "{\"a\":1", "", "  ", "[1,]"}) {
            assertNull(codec.createOutboundEventJsonVerbatim(GrapheneBridgeProtocol.KIND_EVENT, "c", payload, null), payload);
        }
        assertNull(codec.createOutboundEventJsonVerbatim(GrapheneBridgeProtocol.KIND_EVENT, "c", null, null));
        assertNotNull(codec.createOutboundEventJsonVerbatim(GrapheneBridgeProtocol.KIND_EVENT, "c", " \"text\" ", null));
    }
}
