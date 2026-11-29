package tytoo.grapheneui.server.net;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Wire format of Graphene server bundles. Every packet stays far below Minecraft's 1 MiB custom payload limit:
 * chunks carry at most {@link #CHUNK_BYTES}, session JSON at most {@link #MAX_DATA_BYTES}.
 * <p>
 * Flow: the server sends an {@link Offer}; a client without the bundle in its cache asks for each {@link Chunk}
 * with a {@link ChunkRequest}; the server sends the page's initial data as an {@link Open}; the page confirms with an
 * {@link Open} back ({"type":"initialized"}); then {@link Event}s flow to the page, {@link Action}s to the server, and
 * either side ends the session with a {@link Close}.
 */
public final class GrapheneBundlePayloads {
    public static final int PROTOCOL_VERSION = 1;
    public static final int CHUNK_BYTES = 256 * 1024;
    public static final int MAX_DATA_BYTES = 256 * 1024;
    public static final int MAX_ACTION_BYTES = 8 * 1024;
    public static final int MAX_HANDLES = 256;
    private static final String NAMESPACE = "graphene-ui";
    private static final int MAX_SESSION_ID = 64;
    private static final int MAX_SHORT_TEXT = 256;
    private static final int MAX_SIGNATURE_JSON = 4096;
    private static final int MAX_HANDLE_LENGTH = 64;

    private static boolean registered;

    private GrapheneBundlePayloads() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.clientboundPlay().register(Offer.TYPE, Offer.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ChunkRequest.TYPE, ChunkRequest.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Chunk.TYPE, Chunk.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Open.TYPE, Open.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Open.TYPE, Open.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Event.TYPE, Event.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Action.TYPE, Action.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Close.TYPE, Close.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Close.TYPE, Close.CODEC);
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String path) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(NAMESPACE, path));
    }

    private static void writeHandles(FriendlyByteBuf buffer, Map<String, UUID> handles) {
        if (handles.size() > MAX_HANDLES) {
            throw new IllegalArgumentException("Too many entity handles");
        }
        buffer.writeVarInt(handles.size());
        handles.forEach((handle, uuid) -> {
            buffer.writeUtf(handle, MAX_HANDLE_LENGTH);
            buffer.writeUUID(uuid);
        });
    }

    private static Map<String, UUID> readHandles(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_HANDLES) {
            throw new IllegalArgumentException("Too many entity handles");
        }
        Map<String, UUID> handles = new LinkedHashMap<>();
        for (int index = 0; index < count; index++) {
            handles.put(buffer.readUtf(MAX_HANDLE_LENGTH), buffer.readUUID());
        }
        return Map.copyOf(handles);
    }

    private static void writeBytes(FriendlyByteBuf buffer, byte[] bytes, int max) {
        if (bytes.length > max) {
            throw new IllegalArgumentException("Payload of " + bytes.length + " bytes exceeds " + max);
        }
        buffer.writeByteArray(bytes);
    }

    /** Server → client: a bundle is offered. {@code deadlineMillis} counts from receipt and covers the whole open. */
    public record Offer(
            String sessionId,
            String bundleId,
            String version,
            String sha256,
            int size,
            int protocolVersion,
            long deadlineMillis,
            String signatureJson
    ) implements CustomPacketPayload {
        public static final Type<Offer> TYPE = payloadType("bundle_offer");
        public static final StreamCodec<FriendlyByteBuf, Offer> CODEC = StreamCodec.of(
                (buffer, offer) -> {
                    buffer.writeVarInt(offer.protocolVersion);
                    buffer.writeUtf(offer.sessionId, MAX_SESSION_ID);
                    buffer.writeUtf(offer.bundleId, MAX_SHORT_TEXT);
                    buffer.writeUtf(offer.version, MAX_SHORT_TEXT);
                    buffer.writeUtf(offer.sha256, MAX_SHORT_TEXT);
                    buffer.writeVarInt(offer.size);
                    buffer.writeVarLong(offer.deadlineMillis);
                    buffer.writeUtf(offer.signatureJson, MAX_SIGNATURE_JSON);
                },
                buffer -> {
                    int protocolVersion = buffer.readVarInt();
                    return new Offer(
                            buffer.readUtf(MAX_SESSION_ID),
                            buffer.readUtf(MAX_SHORT_TEXT),
                            buffer.readUtf(MAX_SHORT_TEXT),
                            buffer.readUtf(MAX_SHORT_TEXT),
                            buffer.readVarInt(),
                            protocolVersion,
                            buffer.readVarLong(),
                            buffer.readUtf(MAX_SIGNATURE_JSON)
                    );
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client → server: send chunk {@code index} of the offered bundle. */
    public record ChunkRequest(String sessionId, int index) implements CustomPacketPayload {
        public static final Type<ChunkRequest> TYPE = payloadType("bundle_chunk_request");
        public static final StreamCodec<FriendlyByteBuf, ChunkRequest> CODEC = StreamCodec.of(
                (buffer, request) -> {
                    buffer.writeUtf(request.sessionId, MAX_SESSION_ID);
                    buffer.writeVarInt(request.index);
                },
                buffer -> new ChunkRequest(buffer.readUtf(MAX_SESSION_ID), buffer.readVarInt())
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server → client: one chunk of at most {@link #CHUNK_BYTES} bytes. */
    public record Chunk(String sessionId, int index, int count, byte[] data) implements CustomPacketPayload {
        public static final Type<Chunk> TYPE = payloadType("bundle_chunk");
        public static final StreamCodec<FriendlyByteBuf, Chunk> CODEC = StreamCodec.of(
                (buffer, chunk) -> {
                    buffer.writeUtf(chunk.sessionId, MAX_SESSION_ID);
                    buffer.writeVarInt(chunk.index);
                    buffer.writeVarInt(chunk.count);
                    writeBytes(buffer, chunk.data, CHUNK_BYTES);
                },
                buffer -> new Chunk(buffer.readUtf(MAX_SESSION_ID), buffer.readVarInt(), buffer.readVarInt(), buffer.readByteArray(CHUNK_BYTES))
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server → client: the page's initial JSON data and the entity handles the session issued.
     * Client → server: the page's confirmation, {@code {"type":"initialized"}} (no handles).
     */
    public record Open(String sessionId, byte[] json, Map<String, UUID> handles) implements CustomPacketPayload {
        public static final Type<Open> TYPE = payloadType("session_open");
        public static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.of(
                (buffer, open) -> {
                    buffer.writeUtf(open.sessionId, MAX_SESSION_ID);
                    writeBytes(buffer, open.json, MAX_DATA_BYTES);
                    writeHandles(buffer, open.handles);
                },
                buffer -> new Open(buffer.readUtf(MAX_SESSION_ID), buffer.readByteArray(MAX_DATA_BYTES), readHandles(buffer))
        );

        public Open {
            handles = handles == null ? Map.of() : Map.copyOf(handles);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server → client: an event for the page. Empty {@code json} carries only new entity handles. */
    public record Event(String sessionId, byte[] json, Map<String, UUID> handles) implements CustomPacketPayload {
        public static final Type<Event> TYPE = payloadType("session_event");
        public static final StreamCodec<FriendlyByteBuf, Event> CODEC = StreamCodec.of(
                (buffer, event) -> {
                    buffer.writeUtf(event.sessionId, MAX_SESSION_ID);
                    writeBytes(buffer, event.json, MAX_DATA_BYTES);
                    writeHandles(buffer, event.handles);
                },
                buffer -> new Event(buffer.readUtf(MAX_SESSION_ID), buffer.readByteArray(MAX_DATA_BYTES), readHandles(buffer))
        );

        public Event {
            handles = handles == null ? Map.of() : Map.copyOf(handles);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client → server: an action from the page, at most {@link #MAX_ACTION_BYTES} of UTF-8 JSON. */
    public record Action(String sessionId, byte[] json) implements CustomPacketPayload {
        public static final Type<Action> TYPE = payloadType("session_action");
        public static final StreamCodec<FriendlyByteBuf, Action> CODEC = StreamCodec.of(
                (buffer, action) -> {
                    buffer.writeUtf(action.sessionId, MAX_SESSION_ID);
                    writeBytes(buffer, action.json, MAX_ACTION_BYTES);
                },
                buffer -> new Action(buffer.readUtf(MAX_SESSION_ID), buffer.readByteArray(MAX_ACTION_BYTES))
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Either direction: the session ends. {@code failed} from the client means the open failed (refused, verification,
     * platform, deadline) and the server shows its fallback.
     */
    public record Close(String sessionId, boolean failed, String reason) implements CustomPacketPayload {
        public static final Type<Close> TYPE = payloadType("session_close");
        public static final StreamCodec<FriendlyByteBuf, Close> CODEC = StreamCodec.of(
                (buffer, close) -> {
                    buffer.writeUtf(close.sessionId, MAX_SESSION_ID);
                    buffer.writeBoolean(close.failed);
                    buffer.writeUtf(truncate(close.reason), MAX_SHORT_TEXT);
                },
                buffer -> new Close(buffer.readUtf(MAX_SESSION_ID), buffer.readBoolean(), buffer.readUtf(MAX_SHORT_TEXT))
        );

        public Close {
            reason = reason == null ? "" : reason;
        }

        private static String truncate(String reason) {
            return reason.length() <= MAX_SHORT_TEXT ? reason : reason.substring(0, MAX_SHORT_TEXT);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
