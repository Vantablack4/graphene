package tytoo.grapheneui.internal.bridge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Messages from Java to the page. Until the page's document is locked they wait here in the order they were sent
 * (a coalesced message keeps its first place and its latest value). Each one may carry the nonce of the document it
 * was meant for: a stamped message only ever reaches that document, and an unstamped one goes to the next document
 * that locks.
 */
final class GrapheneBridgeOutboundQueue {
    private static final Logger LOGGER = LoggerFactory.getLogger(GrapheneBridgeOutboundQueue.class);
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneBridgeOutboundQueue.class);

    private final Object lock = new Object();
    private final LinkedHashMap<Object, Entry> queued = new LinkedHashMap<>();
    private final Dispatcher dispatcher;
    private final Predicate<String> activeDocument;
    private final int maxQueuedMessages;
    private final GrapheneBridgeQueueOverflowPolicy overflowPolicy;
    private final GrapheneBridgeDiagnostics diagnostics;
    private State state = State.NOT_READY;
    private String readyNonce;

    private GrapheneBridgeOutboundQueue(
            Dispatcher dispatcher,
            Predicate<String> activeDocument,
            int maxQueuedMessages,
            GrapheneBridgeQueueOverflowPolicy overflowPolicy,
            GrapheneBridgeDiagnostics diagnostics
    ) {
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
        this.activeDocument = Objects.requireNonNull(activeDocument, "activeDocument");
        if (maxQueuedMessages < 1) {
            throw new IllegalArgumentException("maxQueuedMessages must be >= 1");
        }
        this.maxQueuedMessages = maxQueuedMessages;
        this.overflowPolicy = Objects.requireNonNull(overflowPolicy, "overflowPolicy");
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
    }

    /**
     * A queue whose dispatcher also receives the nonce of the document each message goes to. {@code activeDocument}
     * tells whether a nonce is the current document's. It is asked under the queue's lock, so the owner must change
     * the document before it calls {@link #markNotReady()}, and never call the queue under its own lock.
     */
    static GrapheneBridgeOutboundQueue stamped(
            Dispatcher dispatcher,
            Predicate<String> activeDocument,
            int maxQueuedMessages,
            GrapheneBridgeQueueOverflowPolicy overflowPolicy,
            GrapheneBridgeDiagnostics diagnostics
    ) {
        return new GrapheneBridgeOutboundQueue(dispatcher, activeDocument, maxQueuedMessages, overflowPolicy, diagnostics);
    }

    boolean isReady() {
        synchronized (lock) {
            return state == State.READY;
        }
    }

    void markNotReady() {
        synchronized (lock) {
            state = State.NOT_READY;
            readyNonce = null;
            DEBUG_LOGGER.debug("Bridge outbound queue marked NOT_READY queued={}", queued.size());
        }
    }

    /**
     * Sends everything waiting to the document locked under {@code nonce}, in order. Messages stamped for another
     * document are dropped. Does nothing when that document has been replaced.
     */
    void markReadyAndFlush(String nonce) {
        synchronized (lock) {
            if (state == State.READY && Objects.equals(readyNonce, nonce)) {
                return;
            }

            if (!activeDocument.test(nonce)) {
                return;
            }

            state = State.FLUSHING;
            readyNonce = nonce;
        }

        while (true) {
            List<Entry> toDispatch;
            synchronized (lock) {
                // Messages go out without the lock, and the page may have been replaced meanwhile.
                if (state != State.FLUSHING || !Objects.equals(readyNonce, nonce) || !activeDocument.test(nonce)) {
                    return;
                }

                if (queued.isEmpty()) {
                    state = State.READY;
                    return;
                }

                toDispatch = new ArrayList<>(queued.values());
                queued.clear();
            }

            int sent = 0;
            for (Entry entry : toDispatch) {
                if (entry.stamp != null && !entry.stamp.equals(nonce)) {
                    DEBUG_LOGGER.debug("Dropped a bridge message meant for an earlier document size={}", entry.json.length());
                    continue;
                }

                dispatchSafely(entry.json, nonce);
                sent++;
            }

            DEBUG_LOGGER.debug("Flushed {} queued bridge outbound message(s)", sent);
        }
    }

    void queueOrDispatch(String outboundPacketJson, String stamp) {
        Objects.requireNonNull(outboundPacketJson, "outboundPacketJson");
        enqueue(new Object(), outboundPacketJson, stamp);
    }

    void queueLatestOrDispatch(String coalescingKey, String outboundPacketJson, String stamp) {
        Objects.requireNonNull(coalescingKey, "coalescingKey");
        Objects.requireNonNull(outboundPacketJson, "outboundPacketJson");
        enqueue(new CoalescingKey(coalescingKey), outboundPacketJson, stamp);
    }

    void clear() {
        synchronized (lock) {
            queued.clear();
        }
    }

    private void enqueue(Object key, String json, String stamp) {
        synchronized (lock) {
            boolean forOtherDocument = stamp != null && !stamp.equals(readyNonce);
            // A message for a document that has just replaced the ready one waits for that document's lock.
            if (state == State.READY && !(forOtherDocument && activeDocument.test(stamp))) {
                if (forOtherDocument) {
                    DEBUG_LOGGER.debug("Dropped a bridge message stamped for another document size={}", json.length());
                    return;
                }

                dispatchSafely(json, readyNonce);
                return;
            }

            Entry entry = new Entry(json, stamp);
            if (queued.containsKey(key)) {
                queued.put(key, entry);
                return;
            }

            if (queued.size() < maxQueuedMessages) {
                queued.put(key, entry);
                DEBUG_LOGGER.debug("Queued bridge outbound message size={} queued={}", json.length(), queued.size());
                return;
            }

            handleOverflowLocked(key, entry);
        }
    }

    private void handleOverflowLocked(Object key, Entry entry) {
        if (overflowPolicy == GrapheneBridgeQueueOverflowPolicy.DROP_NEWEST) {
            diagnostics.onOutboundMessageDropped(entry.json, overflowPolicy, maxQueuedMessages);
            DEBUG_LOGGER.debug("Dropped newest bridge outbound message size={} maxQueued={}", entry.json.length(), maxQueuedMessages);
            return;
        }

        if (overflowPolicy == GrapheneBridgeQueueOverflowPolicy.DROP_OLDEST) {
            Iterator<Map.Entry<Object, Entry>> iterator = queued.entrySet().iterator();
            Entry dropped = iterator.next().getValue();
            iterator.remove();
            queued.put(key, entry);
            diagnostics.onOutboundMessageDropped(dropped.json, overflowPolicy, maxQueuedMessages);
            DEBUG_LOGGER.debug("Dropped oldest bridge outbound message droppedSize={} maxQueued={}", dropped.json.length(), maxQueuedMessages);
            return;
        }

        throw new IllegalStateException("Bridge outbound queue reached max size " + maxQueuedMessages);
    }

    private void dispatchSafely(String json, String nonce) {
        try {
            dispatcher.dispatch(json, nonce);
        } catch (RuntimeException exception) {
            LOGGER.warn("Failed to dispatch Graphene bridge message", exception);
        }
    }

    @FunctionalInterface
    interface Dispatcher {
        void dispatch(String outboundPacketJson, String nonce);
    }

    private record Entry(String json, String stamp) {
    }

    private record CoalescingKey(String key) {
    }

    private enum State {
        NOT_READY,
        FLUSHING,
        READY
    }
}
