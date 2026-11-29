package tytoo.grapheneui.internal.bundle;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import tytoo.grapheneui.api.nativeui.GrapheneNativeSlots;
import tytoo.grapheneui.internal.mc.McClient;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Live entities a server bundle page may show in native entity slots: only those the session issued a handle for,
 * plus {@code "self"} for the local player. Page-supplied UUIDs, player names and entity types are refused.
 */
public final class GrapheneBundleEntityHandles {
    private static final String SELF = "self";
    private static final Map<GrapheneNativeSlots, Map<String, UUID>> HANDLES_BY_SLOTS =
            Collections.synchronizedMap(new IdentityHashMap<>());

    private GrapheneBundleEntityHandles() {
    }

    /** Whether {@code slots} belong to a server bundle surface, whose entity slots resolve only session handles. */
    public static boolean governs(GrapheneNativeSlots slots) {
        return slots != null && HANDLES_BY_SLOTS.containsKey(slots);
    }

    /** The live entity the slot payload's {@code "handle"} names, or {@code null}. */
    public static Entity entity(GrapheneNativeSlots slots, JsonObject payload) {
        ClientLevel level = McClient.mc().level;
        if (level == null || payload == null) {
            return null;
        }
        JsonElement handleElement = payload.get("handle");
        if (handleElement == null || !handleElement.isJsonPrimitive() || !handleElement.getAsJsonPrimitive().isString()) {
            return null;
        }
        String handle = handleElement.getAsString();
        if (SELF.equals(handle)) {
            return McClient.mc().player;
        }
        Map<String, UUID> handles = HANDLES_BY_SLOTS.get(slots);
        UUID uuid = handles == null ? null : handles.get(handle);
        return uuid == null ? null : level.getEntity(uuid);
    }

    static void open(GrapheneNativeSlots slots) {
        HANDLES_BY_SLOTS.put(slots, Collections.synchronizedMap(new HashMap<>()));
    }

    static void add(GrapheneNativeSlots slots, Map<String, UUID> handles) {
        Map<String, UUID> existing = HANDLES_BY_SLOTS.get(slots);
        if (existing != null && handles != null) {
            existing.putAll(handles);
        }
    }

    static void close(GrapheneNativeSlots slots) {
        HANDLES_BY_SLOTS.remove(slots);
    }
}
