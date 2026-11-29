package tytoo.grapheneui.internal.bundle;

import tytoo.grapheneui.server.bundle.GrapheneBundleArchive;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * A verified bundle's files, served in memory at its own origin
 * {@code https://b-<first 16 hex of sha256>.bundle.graphene.invalid/}. Only exact entries resolve: no directory
 * indexes, no decoding beyond the raw path, nothing outside the archive.
 */
final class GrapheneBundleMount {
    private static final String HOST_SUFFIX = ".bundle.graphene.invalid";

    private final String origin;
    private final String entryUrl;
    private final Map<String, byte[]> files;

    GrapheneBundleMount(String sha256, GrapheneBundleArchive archive) {
        Objects.requireNonNull(sha256, "sha256");
        this.origin = "https://b-" + sha256.substring(0, 16).toLowerCase(Locale.ROOT) + HOST_SUFFIX;
        this.entryUrl = origin + "/" + GrapheneBundleArchive.ENTRY_PATH;
        this.files = archive.files();
    }

    String origin() {
        return origin;
    }

    String entryUrl() {
        return entryUrl;
    }

    /** Whether {@code url} is on this mount's origin (whether or not the file exists). */
    boolean ownsUrl(String url) {
        return url != null && url.startsWith(origin + "/");
    }

    /** The archive path {@code url} names, or {@code null} when it is off the mount. Query and fragment are ignored. */
    String pathOf(String url) {
        if (!ownsUrl(url)) {
            return null;
        }
        String path = url.substring(origin.length() + 1);
        int cut = indexOfAny(path);
        if (cut >= 0) {
            path = path.substring(0, cut);
        }
        return path;
    }

    /** The bytes of {@code url}'s exact entry, or {@code null}. */
    byte[] resolve(String url) {
        String path = pathOf(url);
        if (path == null || !GrapheneBundleArchive.isSafePath(path)) {
            return null;
        }
        return files.get(path);
    }

    private static int indexOfAny(String path) {
        int query = path.indexOf('?');
        int fragment = path.indexOf('#');
        if (query < 0) {
            return fragment;
        }
        if (fragment < 0) {
            return query;
        }
        return Math.min(query, fragment);
    }
}
