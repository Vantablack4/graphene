package tytoo.grapheneui.internal.url;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Per-mod sites: a jar directory served from the root of {@code https://<modid>-<name>.graphene.invalid/}. The mod
 * ID is sanitised into one DNS label ({@code _} and {@code .} become {@code -}). Registered site origins are kept here
 * so other parts of Graphene can tell a site URL from any other URL.
 */
public final class GrapheneSites {
    public static final String HOST_SUFFIX = ".graphene.invalid";
    private static final String SCHEME_PREFIX = "https://";
    private static final int MAX_LABEL_LENGTH = 63;
    private static final Pattern NAME = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");
    private static final Pattern LABEL = Pattern.compile("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?");

    private static volatile Set<String> registeredOrigins = Set.of();

    private GrapheneSites() {
    }

    /**
     * Checks a site name: lower-case letters and digits, optionally joined by single {@code -}.
     */
    public static String validateName(String name) {
        String value = Objects.requireNonNull(name, "name").strip();
        if (!NAME.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "Site name must be lower-case letters and digits, optionally joined by single '-': " + name
            );
        }

        return value;
    }

    /**
     * Returns the host label {@code <sanitised-modid>-<name>}, or throws when it is not a valid DNS label (at most 63
     * characters, letters, digits and {@code -}, no leading or trailing {@code -}, no {@code --} at positions 3-4).
     */
    public static String label(String modId, String name) {
        String sanitisedModId = Objects.requireNonNull(modId, "modId").toLowerCase(Locale.ROOT)
                .replace('_', '-')
                .replace('.', '-');
        String label = sanitisedModId + "-" + validateName(name);
        if (label.length() > MAX_LABEL_LENGTH
                || !LABEL.matcher(label).matches()
                || (label.length() >= 4 && label.startsWith("--", 2))) {
            throw new IllegalArgumentException(
                    "Site host label " + label + " for mod " + modId + " and site " + name
                            + " is not a valid DNS label (at most 63 characters, no leading or trailing '-')"
            );
        }

        return label;
    }

    /**
     * Returns the site origin, {@code https://<label>.graphene.invalid}, with no trailing slash.
     */
    public static String origin(String modId, String name) {
        return SCHEME_PREFIX + label(modId, name) + HOST_SUFFIX;
    }

    /**
     * Returns the mount prefix of a site: its origin followed by {@code /}.
     */
    public static String urlPrefix(String modId, String name) {
        return origin(modId, name) + "/";
    }

    /**
     * Returns the URL of {@code path} on the site; leading slashes on {@code path} are ignored.
     */
    public static String url(String modId, String name, String path) {
        String value = Objects.requireNonNull(path, "path");
        int start = 0;
        while (start < value.length() && value.charAt(start) == '/') {
            start++;
        }

        String relative = value.substring(start);
        if (relative.indexOf('\\') >= 0) {
            throw new IllegalArgumentException("Site path must not contain '\\': " + path);
        }

        return urlPrefix(modId, name) + relative;
    }

    /**
     * Adds site origins; called at consumer registration.
     */
    public static synchronized void register(Collection<String> origins) {
        if (origins.isEmpty()) {
            return;
        }

        Set<String> updated = new HashSet<>(registeredOrigins);
        for (String origin : origins) {
            updated.add(Objects.requireNonNull(GrapheneOrigins.of(origin), "site origin"));
        }

        registeredOrigins = Set.copyOf(updated);
    }

    /**
     * Returns whether {@code url}'s origin is a registered site origin. Thread-safe.
     */
    public static boolean isSiteUrl(String url) {
        String origin = GrapheneOrigins.of(url);
        return origin != null && registeredOrigins.contains(origin);
    }
}
