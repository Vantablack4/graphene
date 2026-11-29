package tytoo.grapheneui.api.config;

import tytoo.grapheneui.internal.url.GrapheneBundledPages;
import tytoo.grapheneui.internal.url.GrapheneSites;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@SuppressWarnings("unused")
public final class GrapheneContainerConfig {
    private static final GrapheneContainerConfig DEFAULT = builder().build();
    private static final String HTTP_CONFIG_NAME = "httpConfig";

    private final GrapheneHttpConfig httpConfig;
    private final Map<String, String> bundledPages;
    private final Map<String, GrapheneProxiedAssets> proxiedAssets;
    private final Map<String, String> sites;

    private GrapheneContainerConfig(Builder builder) {
        this.httpConfig = builder.httpConfig;
        this.bundledPages = Map.copyOf(builder.bundledPages);
        this.proxiedAssets = Map.copyOf(builder.proxiedAssets);
        this.sites = Map.copyOf(builder.sites);
    }

    public static GrapheneContainerConfig defaults() {
        return DEFAULT;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Optional<GrapheneHttpConfig> http() {
        return Optional.ofNullable(httpConfig);
    }

    /**
     * The jar directories that serve web URL prefixes, by prefix. See {@link Builder#bundledPages(String, String)}.
     */
    public Map<String, String> bundledPages() {
        return bundledPages;
    }

    /**
     * The read-only proxy mounts, by URL prefix. See {@link Builder#proxiedAssets(String, String, Set)}.
     */
    public Map<String, GrapheneProxiedAssets> proxiedAssets() {
        return proxiedAssets;
    }

    /**
     * The site jar directories, by site name. See {@link Builder#site(String, String)}.
     */
    public Map<String, String> sites() {
        return sites;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }

        if (!(object instanceof GrapheneContainerConfig other)) {
            return false;
        }

        return Objects.equals(httpConfig, other.httpConfig)
                && bundledPages.equals(other.bundledPages)
                && proxiedAssets.equals(other.proxiedAssets)
                && sites.equals(other.sites);
    }

    @Override
    public int hashCode() {
        return Objects.hash(httpConfig, bundledPages, proxiedAssets, sites);
    }

    public static final class Builder {
        private final Map<String, String> bundledPages = new LinkedHashMap<>();
        private final Map<String, GrapheneProxiedAssets> proxiedAssets = new LinkedHashMap<>();
        private final Map<String, String> sites = new LinkedHashMap<>();
        private GrapheneHttpConfig httpConfig;

        private Builder() {
        }

        public Builder http(GrapheneHttpConfig httpConfig) {
            this.httpConfig = Objects.requireNonNull(httpConfig, HTTP_CONFIG_NAME);
            return this;
        }

        /**
         * Serves every request under {@code urlPrefix} (for example {@code https://my-mod.graphene.invalid/page/})
         * from the jar directory {@code resourceDirectory} (for example {@code assets/my_mod/web/page/}). Graphene
         * then owns the prefix's whole origin: every request on it is answered by a bundled or proxied mount or with
         * a local error, and none reaches the network. The prefix must be https on a reserved host ending in
         * {@code .invalid} (RFC 6761), with no port; any other host is refused.
         */
        public Builder bundledPages(String urlPrefix, String resourceDirectory) {
            bundledPages.put(
                    GrapheneBundledPages.validateUrlPrefix(urlPrefix),
                    GrapheneBundledPages.validateResourceDirectory(resourceDirectory)
            );
            return this;
        }

        /**
         * Fetches requests under {@code urlPrefix} on a Graphene-owned origin from {@code upstreamBase} plus the same
         * relative path, so a bundled page on that origin reads remote data (JSON, images, fonts) as same-origin
         * files. Only GET requests for the listed extensions with a plain path (letters, digits, {@code . _ -}, no
         * dot segments, no percent escapes, no query) are fetched; the response type comes from the extension, never
         * from upstream, and any other request or upstream failure is a local error. The prefix follows the same
         * {@code .invalid} rule as {@link #bundledPages(String, String)}.
         */
        public Builder proxiedAssets(String urlPrefix, String upstreamBase, Set<String> extensions) {
            proxiedAssets.put(
                    GrapheneBundledPages.validateUrlPrefix(urlPrefix),
                    new GrapheneProxiedAssets(upstreamBase, extensions)
            );
            return this;
        }

/**
 * Serves the jar directory {@code jarDirectory} (for example {@code assets/my_mod/web/dist/}) from the root of
 * {@code https://<modid>-<name>.graphene.invalid/}, so a bundler's default absolute paths such as
 * {@code /assets/index.js} work. The host is built when the mod registers: the mod ID becomes one DNS label
 * ({@code _} and {@code .} become {@code -}), and registration fails if the label is longer than 63 characters
 * or collides with another site or with any mod's bundled or proxied prefix. Open it with
 * {@code GrapheneHandle.siteUrl(name, path)}. Names are lower-case letters and digits, optionally joined by
 * single {@code -}; each name may be used once.
 */
public Builder site(String name, String jarDirectory) {
    String validatedName = GrapheneSites.validateName(name);
    String validatedDirectory = GrapheneBundledPages.validateResourceDirectory(jarDirectory);
    if (sites.containsKey(validatedName)) {
        throw new IllegalArgumentException("Site " + validatedName + " is already configured");
    }

    sites.put(validatedName, validatedDirectory);
    return this;
}

public Builder disableHttp() {
            this.httpConfig = null;
            return this;
        }

        public GrapheneContainerConfig build() {
            return new GrapheneContainerConfig(this);
        }
    }
}
