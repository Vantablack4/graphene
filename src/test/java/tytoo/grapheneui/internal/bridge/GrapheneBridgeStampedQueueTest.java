package tytoo.grapheneui.internal.bridge;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

final class GrapheneBridgeStampedQueueTest {
    private String activeDocument = "a";

    @Test
    void flushSendsUnstampedAndMatchingMessagesInOrderAndDropsOthers() {
        List<String> sent = new ArrayList<>();
        GrapheneBridgeOutboundQueue queue = queue(sent);

        queue.queueOrDispatch("early", null);
        queue.queueOrDispatch("for-a", "a");
        queue.queueLatestOrDispatch("state", "old", "b");
        queue.queueOrDispatch("for-b", "b");
        queue.queueLatestOrDispatch("state", "new", "b");
        activeDocument = "b";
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

        activeDocument = "b";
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
                        activeDocument = "b";
                        holder[0].markNotReady();
                    }
                },
                nonce -> nonce.equals(activeDocument),
                16,
                GrapheneBridgeQueueOverflowPolicy.DROP_OLDEST,
                GrapheneBridgeDiagnostics.noOp()
        );
        GrapheneBridgeOutboundQueue queue = holder[0];
        queue.queueOrDispatch("for-a", "a");
        queue.markReadyAndFlush("a");
        assertFalse(queue.isReady());

        queue.queueOrDispatch("for-b", "b");
        activeDocument = "b";
        queue.markReadyAndFlush("b");
        assertEquals(List.of("for-a@a", "for-b@b"), sent);
    }

    @Test
    void aDocumentReplacedBeforeItsFlushDoesNotMakeTheQueueReady() {
        List<String> sent = new ArrayList<>();
        GrapheneBridgeOutboundQueue queue = queue(sent);
        activeDocument = "b";
        queue.markNotReady();

        queue.markReadyAndFlush("a");
        assertFalse(queue.isReady());

        queue.queueOrDispatch("for-b", "b");
        queue.markReadyAndFlush("b");
        assertEquals(List.of("for-b@b"), sent);
    }

    @Test
    void aMessageForTheNewDocumentWaitsWhileTheQueueIsStillReadyForTheOldOne() {
        List<String> sent = new ArrayList<>();
        GrapheneBridgeOutboundQueue queue = queue(sent);
        queue.markReadyAndFlush("a");

        activeDocument = "b";
        queue.queueOrDispatch("for-b", "b");
        queue.markNotReady();
        queue.markReadyAndFlush("b");
        assertEquals(List.of("for-b@b"), sent);
    }

    @Test
    void aMessageForTheNewDocumentQueuedDuringTheOldFlushWaits() {
        List<String> sent = new ArrayList<>();
        GrapheneBridgeOutboundQueue[] holder = new GrapheneBridgeOutboundQueue[1];
        holder[0] = GrapheneBridgeOutboundQueue.stamped(
                (json, nonce) -> {
                    sent.add(json + "@" + nonce);
                    if (nonce.equals("a")) {
                        activeDocument = "b";
                        holder[0].queueOrDispatch("for-b", "b");
                    }
                },
                nonce -> nonce.equals(activeDocument),
                16,
                GrapheneBridgeQueueOverflowPolicy.DROP_OLDEST,
                GrapheneBridgeDiagnostics.noOp()
        );
        GrapheneBridgeOutboundQueue queue = holder[0];
        queue.queueOrDispatch("for-a", "a");
        queue.markReadyAndFlush("a");
        queue.markNotReady();
        queue.markReadyAndFlush("b");
        assertEquals(List.of("for-a@a", "for-b@b"), sent);
    }

    private GrapheneBridgeOutboundQueue queue(List<String> sent) {
        return GrapheneBridgeOutboundQueue.stamped(
                (json, nonce) -> sent.add(json + "@" + nonce),
                nonce -> nonce.equals(activeDocument),
                16,
                GrapheneBridgeQueueOverflowPolicy.DROP_OLDEST,
                GrapheneBridgeDiagnostics.noOp()
        );
    }
}
