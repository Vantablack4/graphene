package tytoo.grapheneui.internal.bridge;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GrapheneBridgeOutboundQueueTest {
    @Test
    void queuesBeforeReadyAndFlushesInOrder() {
        List<String> dispatchedMessages = new ArrayList<>();
        GrapheneBridgeOutboundQueue queue = GrapheneBridgeOutboundQueue.stamped(
                (json, nonce) -> dispatchedMessages.add(json),
                nonce -> true,
                16,
                GrapheneBridgeQueueOverflowPolicy.DROP_OLDEST,
                GrapheneBridgeDiagnostics.noOp()
        );

        queue.queueOrDispatch("first", null);
        queue.queueOrDispatch("second", null);
        assertTrue(dispatchedMessages.isEmpty());

        queue.markReadyAndFlush(null);
        assertEquals(List.of("first", "second"), dispatchedMessages);

        queue.queueOrDispatch("third", null);
        assertEquals(List.of("first", "second", "third"), dispatchedMessages);
    }

    @Test
    void clearDropsQueuedMessages() {
        List<String> dispatchedMessages = new ArrayList<>();
        GrapheneBridgeOutboundQueue queue = GrapheneBridgeOutboundQueue.stamped(
                (json, nonce) -> dispatchedMessages.add(json),
                nonce -> true,
                16,
                GrapheneBridgeQueueOverflowPolicy.DROP_OLDEST,
                GrapheneBridgeDiagnostics.noOp()
        );

        queue.queueOrDispatch("queued", null);
        queue.clear();
        queue.markReadyAndFlush(null);

        assertTrue(dispatchedMessages.isEmpty());
    }

    @Test
    void latestQueuedMessagesReplaceOlderPayloadsBeforeReady() {
        List<String> dispatchedMessages = new ArrayList<>();
        GrapheneBridgeOutboundQueue queue = GrapheneBridgeOutboundQueue.stamped(
                (json, nonce) -> dispatchedMessages.add(json),
                nonce -> true,
                16,
                GrapheneBridgeQueueOverflowPolicy.DROP_OLDEST,
                GrapheneBridgeDiagnostics.noOp()
        );

        queue.queueOrDispatch("first", null);
        queue.queueLatestOrDispatch("surface-a", "old", null);
        queue.queueLatestOrDispatch("surface-a", "new", null);
        queue.queueLatestOrDispatch("surface-b", "other", null);

        queue.markReadyAndFlush(null);

        assertEquals(List.of("first", "new", "other"), dispatchedMessages);
    }
}
