package tytoo.grapheneui.server.bundle;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tytoo.grapheneui.server.net.GrapheneBundlePayloads;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Server API for signed Graphene server bundles: static web pages a server mod sends to players who have Graphene.
 * <p>
 * The team signs each bundle version offline ({@code GrapheneBundleTool sign}); the client refuses anything that is
 * not signed by a key Graphene trusts, is expired or revoked. A server mod registers the zip with its
 * {@code .sig.json}, then offers it to a player with initial data and a required fallback (chat or a vanilla menu).
 *
 * <pre>{@code
 * GrapheneServerBundle board = GrapheneServerBundles.register(zipPath, zipPath.resolveSibling("board.zip.sig.json"));
 * GrapheneServerBundles.offer(player, board)
 *         .data("{\"title\":\"Notices\"}")
 *         .onAction((session, json) -> handleBoardAction(session, json))
 *         .fallback(p -> p.sendSystemMessage(Component.literal("Notices: ...")))
 *         .open()
 *         .ifPresent(session -> session.sendEvent("{\"type\":\"refresh\"}"));
 * }</pre>
 * Everything runs on the server thread.
 */
public final class GrapheneServerBundles {
    public static final int CHUNK_BYTES = GrapheneBundlePayloads.CHUNK_BYTES;
    public static final int MAX_DATA_BYTES = GrapheneBundlePayloads.MAX_DATA_BYTES;
    public static final int MAX_ACTION_BYTES = GrapheneBundlePayloads.MAX_ACTION_BYTES;
    public static final int MAX_HANDLES = GrapheneBundlePayloads.MAX_HANDLES;
    /** Extra time the server waits past the client's deadline, for the confirmation to travel. */
    private static final long SERVER_GRACE_NANOS = Duration.ofSeconds(2).toNanos();
    private static final Duration EXPIRY_WARNING = Duration.ofDays(7);
    private static final Duration EXPIRY_WARNING_REPEAT = Duration.ofHours(6);
    private static final Pattern HANDLE = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Logger LOGGER = LoggerFactory.getLogger(GrapheneServerBundles.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Map<UUID, GrapheneBundleSession> SESSIONS_BY_PLAYER = new HashMap<>();
    private static final Map<String, Instant> LAST_EXPIRY_WARNING = new HashMap<>();
    private static boolean initialized;

    private GrapheneServerBundles() {
    }

    /**
     * Registers a bundle zip with its detached signature (the {@code .sig.json} the signing tool writes). Checks the
     * hash, the archive layout and the signature's dates; the cryptographic check happens on the client, against the
     * keys Graphene ships.
     */
    public static GrapheneServerBundle register(byte[] zipBytes, String signatureJson) {
        Objects.requireNonNull(zipBytes, "zipBytes");
        Objects.requireNonNull(signatureJson, "signatureJson");
        byte[] bytes = zipBytes.clone();
        GrapheneBundleSignature signature = GrapheneBundleSignature.parse(signatureJson);
        String sha256 = GrapheneBundleSignature.sha256Hex(bytes);
        if (!sha256.equals(signature.sha256())) {
            throw new IllegalArgumentException("Bundle " + signature.bundleId() + " does not match its signature (sha256 " + sha256 + ")");
        }
        if (!signature.validityWithinLimit()) {
            throw new IllegalArgumentException("Bundle " + signature.bundleId() + " is signed for more than 30 days; clients refuse it");
        }
        try {
            GrapheneBundleArchive.read(bytes);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Bundle " + signature.bundleId() + " is not a valid bundle: " + exception.getMessage(), exception);
        }

        GrapheneServerBundle bundle = new GrapheneServerBundle(bytes, signature, signatureJson);
        if (bundle.isExpired()) {
            LOGGER.warn("Registered Graphene bundle {} {} has expired ({}); players get the fallback until it is re-signed",
                    bundle.id(), bundle.version(), bundle.expiry());
        }
        return bundle;
    }

    public static GrapheneServerBundle register(Path zip, Path signatureJson) throws IOException {
        return register(Files.readAllBytes(zip), Files.readString(signatureJson, StandardCharsets.UTF_8));
    }

    /** Starts an offer of {@code bundle} to {@code player}; finish it with {@link GrapheneBundleOffer#open()}. */
    public static GrapheneBundleOffer offer(ServerPlayer player, GrapheneServerBundle bundle) {
        return new GrapheneBundleOffer(player, bundle);
    }

    /** Whether the player's client has Graphene's bundle channel (it may still refuse, e.g. on Linux). */
    public static boolean canReceive(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, GrapheneBundlePayloads.Offer.TYPE);
    }

    /** The player's live session, if any. */
    public static Optional<GrapheneBundleSession> session(ServerPlayer player) {
        GrapheneBundleSession session = SESSIONS_BY_PLAYER.get(player.getUUID());
        return session != null && session.isLive() ? Optional.of(session) : Optional.empty();
    }

    /** Called from Graphene's main entrypoint. */
    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        GrapheneBundlePayloads.register();
        ServerPlayNetworking.registerGlobalReceiver(GrapheneBundlePayloads.ChunkRequest.TYPE,
                (payload, context) -> onChunkRequest(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(GrapheneBundlePayloads.Open.TYPE,
                (payload, context) -> onClientOpen(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(GrapheneBundlePayloads.Action.TYPE,
                (payload, context) -> onAction(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(GrapheneBundlePayloads.Close.TYPE,
                (payload, context) -> onClientClose(context.player(), payload));
        ServerTickEvents.END_SERVER_TICK.register(server -> checkDeadlines());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            GrapheneBundleSession session = SESSIONS_BY_PLAYER.remove(handler.getPlayer().getUUID());
            if (session != null && session.state == GrapheneBundleSession.State.OPEN) {
                session.state = GrapheneBundleSession.State.CLOSED;
                runCloseHandler(session);
            } else if (session != null) {
                session.state = GrapheneBundleSession.State.CLOSED;
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SESSIONS_BY_PLAYER.clear());
    }

    static Optional<GrapheneBundleSession> open(GrapheneBundleOffer offer) {
        ServerPlayer player = offer.player;
        GrapheneServerBundle bundle = offer.bundle;
        GrapheneBundleSession previous = SESSIONS_BY_PLAYER.get(player.getUUID());
        if (previous != null && previous.isLive()) {
            closeFromServer(previous, "replaced");
        }

        if (bundle.isExpired()) {
            LOGGER.warn("Not offering expired Graphene bundle {} {} (expired {}) to {}; using the fallback",
                    bundle.id(), bundle.version(), bundle.expiry(), player.getName().getString());
            warnStaff(player.level().getServer(), bundle, true);
            runFallback(offer, "expired");
            return Optional.empty();
        }
        if (!canReceive(player)) {
            runFallback(offer, "no graphene");
            return Optional.empty();
        }
        if (Instant.now().plus(EXPIRY_WARNING).isAfter(bundle.expiry())) {
            warnStaff(player.level().getServer(), bundle, false);
        }

        String sessionId = newSessionId();
        long deadlineMillis = offer.deadline.toMillis();
        GrapheneBundleSession session = new GrapheneBundleSession(
                sessionId,
                offer,
                System.nanoTime() + offer.deadline.toNanos() + SERVER_GRACE_NANOS
        );
        SESSIONS_BY_PLAYER.put(player.getUUID(), session);
        ServerPlayNetworking.send(player, new GrapheneBundlePayloads.Offer(
                sessionId,
                bundle.id(),
                bundle.version(),
                bundle.sha256(),
                bundle.size(),
                GrapheneBundlePayloads.PROTOCOL_VERSION,
                deadlineMillis,
                bundle.signatureJson()
        ));
        ServerPlayNetworking.send(player, new GrapheneBundlePayloads.Open(
                sessionId,
                offer.dataJson.getBytes(StandardCharsets.UTF_8),
                session.handles()
        ));
        return Optional.of(session);
    }

    static void sendEvent(GrapheneBundleSession session, String json, Map<String, UUID> newHandles) {
        if (!session.isLive()) {
            return;
        }
        byte[] bytes = json.isEmpty() ? new byte[0] : requireJson(json, "event").getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_DATA_BYTES) {
            throw new IllegalArgumentException("Bundle event exceeds 256 KiB");
        }
        ServerPlayNetworking.send(session.player(), new GrapheneBundlePayloads.Event(session.id, bytes, newHandles));
    }

    static void closeFromServer(GrapheneBundleSession session, String reason) {
        if (!session.isLive()) {
            return;
        }
        boolean wasOpen = session.state == GrapheneBundleSession.State.OPEN;
        session.state = GrapheneBundleSession.State.CLOSED;
        SESSIONS_BY_PLAYER.remove(session.player().getUUID(), session);
        if (ServerPlayNetworking.canSend(session.player(), GrapheneBundlePayloads.Close.TYPE)) {
            ServerPlayNetworking.send(session.player(), new GrapheneBundlePayloads.Close(session.id, false, reason));
        }
        if (wasOpen) {
            runCloseHandler(session);
        }
    }

    private static void onChunkRequest(ServerPlayer player, GrapheneBundlePayloads.ChunkRequest request) {
        GrapheneBundleSession session = liveSession(player, request.sessionId());
        if (session == null || session.state != GrapheneBundleSession.State.PENDING) {
            return;
        }
        int index = request.index();
        if (index < 0 || index >= session.chunkCount || ++session.chunkRequests > session.chunkCount * 2) {
            fail(session, "bad chunk request");
            return;
        }

        byte[] bytes = session.bundle().bytes();
        int start = index * CHUNK_BYTES;
        int end = Math.min(bytes.length, start + CHUNK_BYTES);
        byte[] chunk = java.util.Arrays.copyOfRange(bytes, start, end);
        ServerPlayNetworking.send(player, new GrapheneBundlePayloads.Chunk(session.id, index, session.chunkCount, chunk));
    }

    private static void onClientOpen(ServerPlayer player, GrapheneBundlePayloads.Open open) {
        GrapheneBundleSession session = liveSession(player, open.sessionId());
        if (session == null || session.state != GrapheneBundleSession.State.PENDING) {
            return;
        }
        if (System.nanoTime() > session.deadlineAtNanos) {
            fail(session, "deadline");
            return;
        }

        String type = null;
        try {
            JsonElement element = JsonParser.parseString(new String(open.json(), StandardCharsets.UTF_8));
            if (element.isJsonObject() && element.getAsJsonObject().get("type") != null
                    && element.getAsJsonObject().get("type").isJsonPrimitive()) {
                type = element.getAsJsonObject().get("type").getAsString();
            }
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException ignored) {
            // Falls through to the refusal below.
        }
        if (!"initialized".equals(type)) {
            fail(session, "bad confirmation");
            return;
        }
        session.state = GrapheneBundleSession.State.OPEN;
    }

    private static void onAction(ServerPlayer player, GrapheneBundlePayloads.Action action) {
        GrapheneBundleSession session = liveSession(player, action.sessionId());
        if (session == null || session.state != GrapheneBundleSession.State.OPEN) {
            return;
        }
        if (action.json().length > MAX_ACTION_BYTES) {
            return;
        }
        if (!session.tryConsumeActionToken()) {
            LOGGER.debug("Dropped a bundle action from {}: rate limit", player.getName().getString());
            return;
        }

        String json = new String(action.json(), StandardCharsets.UTF_8);
        JsonElement element;
        try {
            element = parseStrict(json);
        } catch (JsonParseException | IOException exception) {
            return;
        }
        if (!element.isJsonObject()) {
            return;
        }
        try {
            session.offer.actionHandler.onAction(session, json);
        } catch (RuntimeException exception) {
            LOGGER.error("Graphene bundle {} action handler failed", session.bundle().id(), exception);
        }
    }

    private static void onClientClose(ServerPlayer player, GrapheneBundlePayloads.Close close) {
        GrapheneBundleSession session = liveSession(player, close.sessionId());
        if (session == null) {
            return;
        }
        if (session.state == GrapheneBundleSession.State.PENDING) {
            LOGGER.info("{} could not open Graphene bundle {} {}: {}", player.getName().getString(),
                    session.bundle().id(), session.bundle().version(), close.reason());
            failWithoutNotice(session, close.reason());
            return;
        }
        session.state = GrapheneBundleSession.State.CLOSED;
        SESSIONS_BY_PLAYER.remove(player.getUUID(), session);
        runCloseHandler(session);
    }

    private static void checkDeadlines() {
        if (SESSIONS_BY_PLAYER.isEmpty()) {
            return;
        }
        long now = System.nanoTime();
        List<GrapheneBundleSession> late = new ArrayList<>();
        for (GrapheneBundleSession session : SESSIONS_BY_PLAYER.values()) {
            if (session.state == GrapheneBundleSession.State.PENDING && now > session.deadlineAtNanos) {
                late.add(session);
            }
        }
        late.forEach(session -> fail(session, "deadline"));
    }

    private static GrapheneBundleSession liveSession(ServerPlayer player, String sessionId) {
        GrapheneBundleSession session = SESSIONS_BY_PLAYER.get(player.getUUID());
        if (session == null || !session.id.equals(sessionId) || !session.isLive()) {
            return null;
        }
        return session;
    }

    /** Invalidates a pending session, tells the client to close, and shows the fallback once. */
    private static void fail(GrapheneBundleSession session, String reason) {
        if (session.state != GrapheneBundleSession.State.PENDING) {
            return;
        }
        if (ServerPlayNetworking.canSend(session.player(), GrapheneBundlePayloads.Close.TYPE)) {
            ServerPlayNetworking.send(session.player(), new GrapheneBundlePayloads.Close(session.id, true, reason));
        }
        failWithoutNotice(session, reason);
    }

    private static void failWithoutNotice(GrapheneBundleSession session, String reason) {
        session.state = GrapheneBundleSession.State.CLOSED;
        SESSIONS_BY_PLAYER.remove(session.player().getUUID(), session);
        runFallback(session.offer, reason);
    }

    private static void runFallback(GrapheneBundleOffer offer, String reason) {
        LOGGER.debug("Graphene bundle {} fallback for {}: {}", offer.bundle.id(), offer.player.getName().getString(), reason);
        try {
            offer.fallback.accept(offer.player);
        } catch (RuntimeException exception) {
            LOGGER.error("Graphene bundle {} fallback failed", offer.bundle.id(), exception);
        }
    }

    private static void runCloseHandler(GrapheneBundleSession session) {
        try {
            session.offer.closeHandler.accept(session);
        } catch (RuntimeException exception) {
            LOGGER.error("Graphene bundle {} close handler failed", session.bundle().id(), exception);
        }
    }

    private static void warnStaff(MinecraftServer server, GrapheneServerBundle bundle, boolean expired) {
        String key = bundle.sha256() + (expired ? ":expired" : ":soon");
        Instant now = Instant.now();
        Instant last = LAST_EXPIRY_WARNING.get(key);
        if (last != null && last.plus(EXPIRY_WARNING_REPEAT).isAfter(now)) {
            return;
        }
        LAST_EXPIRY_WARNING.put(key, now);

        String message = expired
                ? "Graphene bundle " + bundle.id() + " " + bundle.version() + " has expired (" + bundle.expiry()
                + "); players get the fallback. Re-sign it."
                : "Graphene bundle " + bundle.id() + " " + bundle.version() + " expires " + bundle.expiry()
                + "; re-sign it within 7 days.";
        LOGGER.warn(message);
        if (server == null) {
            return;
        }
        Component chat = Component.literal("[Graphene] " + message).withStyle(ChatFormatting.GOLD);
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            if (server.getPlayerList().isOp(online.nameAndId())) {
                online.sendSystemMessage(chat);
            }
        }
    }

    static String requireJson(String json, String what) {
        Objects.requireNonNull(json, what);
        try {
            parseStrict(json);
        } catch (JsonParseException | IOException exception) {
            throw new IllegalArgumentException("Bundle " + what + " is not valid JSON", exception);
        }
        return json;
    }

    static void requireHandle(String handle) {
        if (handle == null || !HANDLE.matcher(handle).matches()) {
            throw new IllegalArgumentException("Entity handle must match " + HANDLE.pattern());
        }
    }

    private static JsonElement parseStrict(String json) throws IOException {
        JsonReader reader = new JsonReader(new StringReader(json));
        reader.setStrictness(Strictness.STRICT);
        JsonElement element = JsonParser.parseReader(reader);
        if (reader.peek() != JsonToken.END_DOCUMENT) {
            throw new JsonParseException("Trailing data");
        }
        return element;
    }

    private static String newSessionId() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
