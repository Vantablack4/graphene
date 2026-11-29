package tytoo.grapheneui.internal.resource;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * An in-memory cache of classpath resources read from mod jars, so a page that loads the same scripts, styles and
 * fonts again (reopening a screen, a second surface) skips the jar inflate. Jar contents never change at runtime.
 * Resources from a plain directory ({@code file:} URLs, a development run whose web build may be rebuilt) are read
 * fresh every time. Least recently used entries go first once the total passes {@link #MAX_TOTAL_BYTES}; a single
 * resource over {@link #MAX_ENTRY_BYTES} is never cached. The cached arrays are shared: callers must not modify them.
 */
public final class GrapheneJarResourceCache {
    public static final long MAX_TOTAL_BYTES = 32L * 1024L * 1024L;
    public static final int MAX_ENTRY_BYTES = 4 * 1024 * 1024;
    private static final GrapheneJarResourceCache SHARED = new GrapheneJarResourceCache(MAX_TOTAL_BYTES, MAX_ENTRY_BYTES);

    private final long maxTotalBytes;
    private final int maxEntryBytes;
    private final Map<Key, byte[]> entries = new LinkedHashMap<>(64, 0.75F, true);
    private long totalBytes;

    GrapheneJarResourceCache(long maxTotalBytes, int maxEntryBytes) {
        this.maxTotalBytes = maxTotalBytes;
        this.maxEntryBytes = maxEntryBytes;
    }

    public static GrapheneJarResourceCache shared() {
        return SHARED;
    }

    /**
     * Returns the bytes of {@code path} from {@code classLoader}, or {@code null} when there is no such resource.
     */
    public byte[] read(ClassLoader classLoader, String path) throws IOException {
        Objects.requireNonNull(classLoader, "classLoader");
        Objects.requireNonNull(path, "path");
        Key key = new Key(classLoader, path);
        byte[] cached = get(key);
        if (cached != null) {
            return cached;
        }

        URL url = classLoader.getResource(path);
        if (url == null) {
            return null;
        }

        byte[] bytes;
        try (InputStream inputStream = url.openStream()) {
            bytes = inputStream.readAllBytes();
        }

        if (!"file".equalsIgnoreCase(url.getProtocol())) {
            put(key, bytes);
        }

        return bytes;
    }

    synchronized long totalBytes() {
        return totalBytes;
    }

    synchronized int size() {
        return entries.size();
    }

    private synchronized byte[] get(Key key) {
        return entries.get(key);
    }

    synchronized void put(Key key, byte[] bytes) {
        if (bytes.length > maxEntryBytes || bytes.length > maxTotalBytes) {
            return;
        }

        byte[] previous = entries.put(key, bytes);
        if (previous != null) {
            totalBytes -= previous.length;
        }
        totalBytes += bytes.length;

        Iterator<Map.Entry<Key, byte[]>> iterator = entries.entrySet().iterator();
        while (totalBytes > maxTotalBytes && iterator.hasNext()) {
            Map.Entry<Key, byte[]> eldest = iterator.next();
            totalBytes -= eldest.getValue().length;
            iterator.remove();
        }
    }

    record Key(ClassLoader classLoader, String path) {
    }
}
