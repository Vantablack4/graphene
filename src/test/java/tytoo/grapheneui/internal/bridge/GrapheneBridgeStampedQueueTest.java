package tytoo.grapheneui.internal.bridge;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

final class GrapheneBridgeStampedQueueTest {
    @Test
    void flushSendsUnstampedAndMatchingMessagesInOrderAndDropsOthers() {
        List<String> sent = new ArrayList<>();
        GrapheneBridgeOutboundQueue queue = queue(sent);

        queue.queueOrDispatch("early", null);
        queue.queueOrDispatch("for-a", "a");
        queue.queueLatestOrDispatch("state", "old", "b");
        queue.queueOrDispatch("for-b", "b");
        queue.queueLatestOrDispatch("state", "new", "b");
        queue.markReadyAndFlush("b");

        assertEquals(List.of("early@b", "new@b", "for-b@b"), sent);
    }

    @Test
    void readyQueueDropsMessagesStampedForAnotherDocument() {
        List<String> sent = new ArrayList<>();
        GrapheneBridgeOutboundQueue queue = queue(sent);
        queue.markReadyAndFlush("a");

        queue.queueOrDispatch("current", "a");
        queue.queueOrDispatch("stale", "z");
        queue.queueOrDispatch("unstamped", null);

        assertEquals(List.of("current@a", "unstamped@a"), sent);
    }

    @Test
    void aNewDocumentWaitsForItsOwnLock() {
        List<String> sent = new ArrayList<>();
        GrapheneBridgeOutboundQueue queue = queue(sent);
        queue.markReadyAndFlush("a");
        queue.markNotReady();

        queue.queueOrDispatch("for-b", "b");
        assertEquals(List.of(), sent);

        queue.markReadyAndFlush("b");
        assertEquals(List.of("for-b@b"), sent);
    }

    @Test
    void aDocumentReplacedDuringItsFlushDoesNotMakeTheQueueReady() {
        List<String> sent = new ArrayList<>();
        GrapheneBridgeOutboundQueue[] holder = new GrapheneBridgeOutboundQueue[1];
        holder[0] = GrapheneBridgeOutboundQueue.stamped(
                (json, nonce) -> {
                    sent.add(json + "@" + nonce);
                    if (nonce.equals("a")) {
                        holder[0].markNotReady();
                    }
                },
                16,
                GrapheneBridgeQueueOverflowPolicy.DROP_OLDEST,
                GrapheneBridgeDiagnostics.noOp()
        );
        GrapheneBridgeOutboundQueue queue = holder[0];
        queue.queueOrDispatch("for-a", "a");
        queue.markReadyAndFlush("a");
        assertFalse(queue.isReady());

        queue.queueOrDispatch("for-b", "b");
        queue.markReadyAndFlush("b");
        assertEquals(List.of("for-a@a", "for-b@b"), sent);
    }

    private static GrapheneBridgeOutboundQueue queue(List<String> sent) {
        return GrapheneBridgeOutboundQueue.stamped(
                (json, nonce) -> sent.add(json + "@" + nonce),
                16,
                GrapheneBridgeQueueOverflowPolicy.DROP_OLDEST,
                GrapheneBridgeDiagnostics.noOp()
        );
    }
}
