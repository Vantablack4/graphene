package tytoo.grapheneui.internal.bundle;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.internal.mc.McClient;
import tytoo.grapheneui.internal.platform.GraphenePlatform;
import tytoo.grapheneui.server.bundle.GrapheneBundleArchive;
import tytoo.grapheneui.server.bundle.GrapheneBundleSignature;
import tytoo.grapheneui.server.net.GrapheneBundlePayloads;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Client side of server bundle sessions. Everything runs on the client thread. One session at a time; the deadline
 * from the offer covers transfer, verification, mount and the page's {@code initialized} confirmation. Any failure
 * tells the server (which shows its fallback once) and closes; late chunks and confirmations are ignored.
 */
final class GrapheneBundleClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(GrapheneBundleClient.class);
    private static final long MAX_DEADLINE_MILLIS = 5L * 60L * 1000L;
    private static final int MAX_QUEUED_EVENTS = 64;
    private static final int ACTION_BURST = 40;
    private static final double ACTIONS_PER_SECOND = 20.0D;

    private static ClientSession current;

    private GrapheneBundleClient() {
    }

    static void onOffer(GrapheneBundlePayloads.Offer offer) {
        if (current != null) {
            closeLocally(current);
        }

        String refusal = refusalBeforeTransfer(offer);
        if (refusal != null) {
            LOGGER.info("Refused Graphene server bundle {} {}: {}", offer.bundleId(), offer.version(), refusal);
            sendClose(offer.sessionId(), true, refusal);
            return;
        }

        ClientSession session = new ClientSession(offer);
        current = session;
        byte[] cached = GrapheneBundleCache.read(offer.sha256());
        if (cached != null) {
            complete(session, cached, false);
            return;
        }
        session.state = State.TRANSFER;
        session.chunkCount = Math.max(1, (offer.size() + GrapheneBundlePayloads.CHUNK_BYTES - 1) / GrapheneBundlePayloads.CHUNK_BYTES);
        session.buffer = new ByteArrayOutputStream(offer.size());
        ClientPlayNetworking.send(new GrapheneBundlePayloads.ChunkRequest(offer.sessionId(), 0));
    }

    static void onChunk(GrapheneBundlePayloads.Chunk chunk) {
        ClientSession session = live(chunk.sessionId());
        if (session == null || session.state != State.TRANSFER) {
            return;
        }
        if (chunk.index() != session.nextChunk || chunk.count() != session.chunkCount
                || session.buffer.size() + chunk.data().length > session.offer.size()
                || (chunk.index() < chunk.count() - 1 && chunk.data().length != GrapheneBundlePayloads.CHUNK_BYTES)) {
            fail(session, "bad chunk");
            return;
        }
        session.buffer.writeBytes(chunk.data());
        session.nextChunk++;
        if (session.nextChunk < session.chunkCount) {
            ClientPlayNetworking.send(new GrapheneBundlePayloads.ChunkRequest(session.sessionId, session.nextChunk));
            return;
        }
        byte[] bytes = session.buffer.toByteArray();
        session.buffer = null;
        if (bytes.length != session.offer.size()) {
            fail(session, "size mismatch");
            return;
        }
        complete(session, bytes, true);
    }

    static void onServerOpen(GrapheneBundlePayloads.Open open) {
        ClientSession session = live(open.sessionId());
        if (session == null || session.dataJson != null) {
            return;
        }
        String json = new String(open.json(), StandardCharsets.UTF_8);
        if (!isJson(json)) {
            fail(session, "bad data");
            return;
        }
        session.dataJson = json;
        session.handles.putAll(open.handles());
        if (session.screen != null) {
            session.screen.addHandles(open.handles());
        }
        tryShow(session);
    }

    static void onServerEvent(GrapheneBundlePayloads.Event event) {
        ClientSession session = live(event.sessionId());
        if (session == null) {
            return;
        }
        if (!event.handles().isEmpty()) {
            session.handles.putAll(event.handles());
            if (session.screen != null) {
                session.screen.addHandles(event.handles());
            }
        }
        if (event.json().length == 0) {
            return;
        }
        String json = new String(event.json(), StandardCharsets.UTF_8);
        if (!isJson(json)) {
            return;
        }
        if (session.state == State.OPEN && session.screen != null) {
            session.screen.emitEvent(json);
            return;
        }
        if (session.queuedEvents.size() >= MAX_QUEUED_EVENTS) {
            fail(session, "too many events before the page opened");
            return;
        }
        session.queuedEvents.add(json);
    }

    static void onServerClose(GrapheneBundlePayloads.Close close) {
        ClientSession session = live(close.sessionId());
        if (session != null) {
            closeLocally(session);
        }
    }

    static void tick() {
        ClientSession session = current;
        if (session != null && session.state != State.OPEN && System.nanoTime() > session.deadlineAtNanos) {
            fail(session, "deadline");
        }
    }

    static void onDisconnect() {
        if (current != null) {
            closeLocally(current);
        }
        current = null;
    }

    static void onPageInitialized(ClientSession session) {
        McClient.runOnMainThread(() -> {
            if (current != session || session.state != State.OPENING) {
                return;
            }
            if (System.nanoTime() > session.deadlineAtNanos) {
                fail(session, "deadline");
                return;
            }
            session.state = State.OPEN;
            ClientPlayNetworking.send(new GrapheneBundlePayloads.Open(
                    session.sessionId,
                    "{\"type\":\"initialized\"}".getBytes(StandardCharsets.UTF_8),
                    Map.of()
            ));
            while (!session.queuedEvents.isEmpty() && session.screen != null) {
                session.screen.emitEvent(session.queuedEvents.poll());
            }
        });
    }

    /** Validates and forwards a page action. Returns whether it was accepted (callable from any thread). */
    static boolean onPageAction(ClientSession session, String payload) {
        if (payload == null || payload.getBytes(StandardCharsets.UTF_8).length > GrapheneBundlePayloads.MAX_ACTION_BYTES) {
            return false;
        }
        JsonElement element;
        try {
            element = JsonParser.parseString(payload);
        } catch (RuntimeException exception) {
            return false;
        }
        if (element == null || !element.isJsonObject()) {
            return false;
        }
        byte[] bytes = element.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > GrapheneBundlePayloads.MAX_ACTION_BYTES) {
            return false;
        }
        synchronized (session) {
            if (session.state != State.OPEN || !session.tryConsumeActionToken()) {
                return false;
            }
        }
        McClient.runOnMainThread(() -> {
            if (current == session && session.state == State.OPEN) {
                ClientPlayNetworking.send(new GrapheneBundlePayloads.Action(session.sessionId, bytes));
            }
        });
        return true;
    }

    /** The page could not be created (CEF refused the context or the browser): fail closed and leave the screen. */
    static void onScreenFailed(ClientSession session, GrapheneBundleScreen screen, RuntimeException exception) {
        LOGGER.error("Could not create the page for Graphene server bundle {}", session.offer.bundleId(), exception);
        fail(session, "open failed");
        McClient.runOnMainThread(() -> {
            if (McClient.currentScreen() == screen) {
                McClient.setScreen(null);
            }
        });
    }

    static void onScreenRemoved(ClientSession session) {
        if (session.state == State.CLOSED) {
            return;
        }
        boolean opened = session.state == State.OPEN;
        session.state = State.CLOSED;
        if (current == session) {
            current = null;
        }
        sendClose(session.sessionId, !opened, opened ? "closed" : "closed before the page opened");
    }

    private static String refusalBeforeTransfer(GrapheneBundlePayloads.Offer offer) {
        if (offer.protocolVersion() != GrapheneBundlePayloads.PROTOCOL_VERSION) {
            return "protocol " + offer.protocolVersion();
        }
        if (!GraphenePlatform.isWindows()) {
            // Linux runs Chromium with --no-sandbox (GrapheneCefInstaller); bundles stay off there.
            return "platform";
        }
        if (!GrapheneCore.isInitialized()) {
            return "graphene not ready";
        }
        if (offer.size() <= 0 || offer.size() > GrapheneBundleArchive.MAX_ZIP_BYTES) {
            return "size";
        }
        if (offer.deadlineMillis() <= 0 || offer.deadlineMillis() > MAX_DEADLINE_MILLIS) {
            return "deadline";
        }
        if (!GrapheneBundleSignature.isSha256Hex(offer.sha256())) {
            return "hash";
        }
        GrapheneBundleSignature signature;
        try {
            signature = GrapheneBundleSignature.parse(offer.signatureJson());
        } catch (RuntimeException exception) {
            return "malformed signature";
        }
        return GrapheneBundleTrust.get().refusal(signature, offer.bundleId(), offer.version(), offer.sha256(), Instant.now().getEpochSecond());
    }

    /** Verifies hash then signature, then mounts; nothing is mounted before both pass. */
    private static void complete(ClientSession session, byte[] bytes, boolean fromNetwork) {
        if (!session.offer.sha256().equals(GrapheneBundleSignature.sha256Hex(bytes))) {
            fail(session, "hash mismatch");
            return;
        }
        String refusal;
        try {
            refusal = GrapheneBundleTrust.get().refusal(
                    GrapheneBundleSignature.parse(session.offer.signatureJson()),
                    session.offer.bundleId(),
                    session.offer.version(),
                    session.offer.sha256(),
                    Instant.now().getEpochSecond()
            );
        } catch (RuntimeException exception) {
            refusal = "malformed signature";
        }
        if (refusal != null) {
            fail(session, refusal);
            return;
        }
        GrapheneBundleArchive archive;
        try {
            archive = GrapheneBundleArchive.read(bytes);
        } catch (IOException exception) {
            fail(session, "bad archive");
            return;
        }
        if (fromNetwork) {
            GrapheneBundleCache.write(session.offer.sha256(), bytes);
        }
        session.mount = new GrapheneBundleMount(session.offer.sha256(), archive);
        session.state = State.OPENING;
        tryShow(session);
    }

    private static void tryShow(ClientSession session) {
        if (session.state != State.OPENING || session.mount == null || session.dataJson == null || session.screen != null
                || session.screenRequested) {
            return;
        }
        session.screenRequested = true;
        try {
            McClient.setScreen(new GrapheneBundleScreen(session));
        } catch (RuntimeException exception) {
            LOGGER.error("Could not open Graphene server bundle {}", session.offer.bundleId(), exception);
            fail(session, "open failed");
        }
    }

    private static void fail(ClientSession session, String reason) {
        if (session.state == State.CLOSED) {
            return;
        }
        LOGGER.info("Graphene server bundle {} {} failed: {}", session.offer.bundleId(), session.offer.version(), reason);
        session.state = State.CLOSED;
        if (current == session) {
            current = null;
        }
        sendClose(session.sessionId, true, reason);
        closeScreen(session);
    }

    private static void closeLocally(ClientSession session) {
        session.state = State.CLOSED;
        if (current == session) {
            current = null;
        }
        closeScreen(session);
    }

    private static void closeScreen(ClientSession session) {
        GrapheneBundleScreen screen = session.screen;
        if (screen != null && McClient.currentScreen() == screen) {
            McClient.setScreen(null);
        }
    }

    private static ClientSession live(String sessionId) {
        ClientSession session = current;
        if (session == null || session.state == State.CLOSED || !session.sessionId.equals(sessionId)) {
            return null;
        }
        return session;
    }

    private static void sendClose(String sessionId, boolean failed, String reason) {
        if (ClientPlayNetworking.canSend(GrapheneBundlePayloads.Close.TYPE)) {
            ClientPlayNetworking.send(new GrapheneBundlePayloads.Close(sessionId, failed, reason));
        }
    }

    private static boolean isJson(String json) {
        try {
            JsonParser.parseString(json);
            return true;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    enum State {
        RECEIVED,
        TRANSFER,
        OPENING,
        OPEN,
        CLOSED
    }

    static final class ClientSession {
        final GrapheneBundlePayloads.Offer offer;
        final String sessionId;
        final long deadlineAtNanos;
        final Map<String, UUID> handles = new HashMap<>();
        final Deque<String> queuedEvents = new ArrayDeque<>();
        volatile State state = State.RECEIVED;
        int chunkCount;
        int nextChunk;
        ByteArrayOutputStream buffer;
        GrapheneBundleMount mount;
        String dataJson;
        GrapheneBundleScreen screen;
        boolean screenRequested;
        private double actionTokens = ACTION_BURST;
        private long lastActionNanos = System.nanoTime();

        private ClientSession(GrapheneBundlePayloads.Offer offer) {
            this.offer = offer;
            this.sessionId = offer.sessionId();
            this.deadlineAtNanos = System.nanoTime() + offer.deadlineMillis() * 1_000_000L;
        }

        void attach(GrapheneBundleScreen screen) {
            this.screen = screen;
        }

        private boolean tryConsumeActionToken() {
            long now = System.nanoTime();
            actionTokens = Math.min(ACTION_BURST, actionTokens + (now - lastActionNanos) / 1_000_000_000.0D * ACTIONS_PER_SECOND);
            lastActionNanos = now;
            if (actionTokens < 1.0D) {
                return false;
            }
            actionTokens -= 1.0D;
            return true;
        }
    }
}
