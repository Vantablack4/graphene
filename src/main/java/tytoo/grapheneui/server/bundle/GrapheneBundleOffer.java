package tytoo.grapheneui.server.bundle;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * One offer of a bundle to a player, built with {@link GrapheneServerBundles#offer(ServerPlayer, GrapheneServerBundle)}.
 * A fallback is required: it runs once, on the server thread, when the player cannot or does not show the page in
 * time (no Graphene, refused, failed verification or platform check, deadline passed, bundle expired).
 */
public final class GrapheneBundleOffer {
    public static final Duration DEFAULT_DEADLINE = Duration.ofSeconds(30);
    public static final Duration MAX_DEADLINE = Duration.ofMinutes(5);

    final ServerPlayer player;
    final GrapheneServerBundle bundle;
    String dataJson = "{}";
    Duration deadline = DEFAULT_DEADLINE;
    Consumer<ServerPlayer> fallback;
    GrapheneBundleActionHandler actionHandler = (session, json) -> {
    };
    Consumer<GrapheneBundleSession> closeHandler = session -> {
    };
    final Map<String, UUID> handles = new LinkedHashMap<>();

    GrapheneBundleOffer(ServerPlayer player, GrapheneServerBundle bundle) {
        this.player = Objects.requireNonNull(player, "player");
        this.bundle = Objects.requireNonNull(bundle, "bundle");
    }

    /** The page's initial data: valid JSON, at most 256 KiB of UTF-8. Defaults to {@code {}}. */
    public GrapheneBundleOffer data(String json) {
        String validated = GrapheneServerBundles.requireJson(json, "data");
        if (validated.getBytes(StandardCharsets.UTF_8).length > GrapheneServerBundles.MAX_DATA_BYTES) {
            throw new IllegalArgumentException("Bundle data exceeds 256 KiB");
        }
        this.dataJson = validated;
        return this;
    }

    /** How long the whole open may take, counted from the offer: transfer, verification, mount and confirmation. */
    public GrapheneBundleOffer deadline(Duration deadline) {
        Objects.requireNonNull(deadline, "deadline");
        if (deadline.isNegative() || deadline.isZero() || deadline.compareTo(MAX_DEADLINE) > 0) {
            throw new IllegalArgumentException("deadline must be between 0 and " + MAX_DEADLINE);
        }
        this.deadline = deadline;
        return this;
    }

    public GrapheneBundleOffer fallback(Consumer<ServerPlayer> fallback) {
        this.fallback = Objects.requireNonNull(fallback, "fallback");
        return this;
    }

    public GrapheneBundleOffer fallback(Runnable fallback) {
        Objects.requireNonNull(fallback, "fallback");
        this.fallback = ignored -> fallback.run();
        return this;
    }

    public GrapheneBundleOffer onAction(GrapheneBundleActionHandler handler) {
        this.actionHandler = Objects.requireNonNull(handler, "handler");
        return this;
    }

    /** Runs once when a session that opened ends (player closed it, server closed it, disconnect). */
    public GrapheneBundleOffer onClose(Consumer<GrapheneBundleSession> handler) {
        this.closeHandler = Objects.requireNonNull(handler, "handler");
        return this;
    }

    /**
     * Lets the page show {@code entity} in a native entity slot as {@code {"kind":"entity","handle":"<handle>"}}.
     * Pages cannot name entities by UUID.
     */
    public GrapheneBundleOffer entityHandle(String handle, Entity entity) {
        GrapheneServerBundles.requireHandle(handle);
        Objects.requireNonNull(entity, "entity");
        if (handles.size() >= GrapheneServerBundles.MAX_HANDLES && !handles.containsKey(handle)) {
            throw new IllegalStateException("Too many entity handles");
        }
        handles.put(handle, entity.getUUID());
        return this;
    }

    /**
     * Sends the offer. Returns the session, or empty when the fallback already ran (no Graphene on the client, the
     * bundle expired). Any session the player already has is closed first. Call on the server thread.
     */
    public Optional<GrapheneBundleSession> open() {
        if (fallback == null) {
            throw new IllegalStateException("A bundle offer needs a fallback");
        }
        return GrapheneServerBundles.open(this);
    }
}
