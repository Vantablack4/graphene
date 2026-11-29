package tytoo.grapheneui.server.bundle;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One player's open (or opening) bundle page. All methods run on the server thread.
 */
public final class GrapheneBundleSession {
    enum State {
        PENDING,
        OPEN,
        CLOSED
    }

    private static final int ACTION_BURST = 40;
    private static final double ACTIONS_PER_SECOND = 20.0D;

    final String id;
    final GrapheneBundleOffer offer;
    final long deadlineAtNanos;
    final int chunkCount;
    State state = State.PENDING;
    int chunkRequests;
    private double actionTokens = ACTION_BURST;
    private long lastActionNanos = System.nanoTime();
    private int handleCounter;

    GrapheneBundleSession(String id, GrapheneBundleOffer offer, long deadlineAtNanos) {
        this.id = Objects.requireNonNull(id, "id");
        this.offer = Objects.requireNonNull(offer, "offer");
        this.deadlineAtNanos = deadlineAtNanos;
        int size = offer.bundle.size();
        this.chunkCount = Math.max(1, (size + GrapheneServerBundles.CHUNK_BYTES - 1) / GrapheneServerBundles.CHUNK_BYTES);
    }

    public String id() {
        return id;
    }

    public ServerPlayer player() {
        return offer.player;
    }

    public GrapheneServerBundle bundle() {
        return offer.bundle;
    }

    /** Whether the page confirmed it is ready and the session is still live. */
    public boolean isOpen() {
        return state == State.OPEN;
    }

    /** Whether the session can still open or is open. */
    public boolean isLive() {
        return state != State.CLOSED;
    }

    /** Sends {@code json} (valid JSON, at most 256 KiB) to the page on the {@code graphene:event} channel. */
    public void sendEvent(String json) {
        GrapheneServerBundles.sendEvent(this, json, Map.of());
    }

    /**
     * Issues a handle the page can use to show {@code entity} in a native entity slot. The handle reaches the client
     * at once; pass it to the page in your own event or data.
     */
    public String issueEntityHandle(Entity entity) {
        Objects.requireNonNull(entity, "entity");
        String handle = "e" + (++handleCounter);
        while (offer.handles.containsKey(handle)) {
            handle = "e" + (++handleCounter);
        }
        if (offer.handles.size() >= GrapheneServerBundles.MAX_HANDLES) {
            throw new IllegalStateException("Too many entity handles");
        }
        offer.handles.put(handle, entity.getUUID());
        GrapheneServerBundles.sendEvent(this, "", Map.of(handle, entity.getUUID()));
        return handle;
    }

    /** Closes the page. A session that had not opened yet ends without its fallback. */
    public void close() {
        GrapheneServerBundles.closeFromServer(this, "closed by server");
    }

    boolean tryConsumeActionToken() {
        long now = System.nanoTime();
        actionTokens = Math.min(ACTION_BURST, actionTokens + (now - lastActionNanos) / 1_000_000_000.0D * ACTIONS_PER_SECOND);
        lastActionNanos = now;
        if (actionTokens < 1.0D) {
            return false;
        }
        actionTokens -= 1.0D;
        return true;
    }

    Map<String, UUID> handles() {
        return Map.copyOf(offer.handles);
    }

    @Override
    public String toString() {
        return "GrapheneBundleSession[" + id + " " + offer.bundle.id() + " " + offer.player.getName().getString() + " " + state + "]";
    }
}
