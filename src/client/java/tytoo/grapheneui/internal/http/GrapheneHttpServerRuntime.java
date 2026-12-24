package tytoo.grapheneui.internal.http;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.jspecify.annotations.NonNull;
import tytoo.grapheneui.api.config.GrapheneHttpConfig;
import tytoo.grapheneui.api.runtime.GrapheneHttpServer;
import tytoo.grapheneui.internal.cef.GrapheneBridgeBootstrap;
import tytoo.grapheneui.internal.resource.GrapheneJarResourceCache;
import tytoo.grapheneui.internal.resource.GrapheneMimeTypes;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

public final class GrapheneHttpServerRuntime implements GrapheneHttpServer, AutoCloseable {
    private static final String PATH_DELIMITER = "/";
    private static final String ASSETS_PREFIX = "assets" + PATH_DELIMITER;
    private static final String MODS_PREFIX = "mods" + PATH_DELIMITER;
    private static final String ALLOW_METHODS = "GET, HEAD, POST";
    private static final String HEADER_CONTENT_TYPE = "Content-Type";
    private static final String HEADER_ALLOW = "Allow";
    private static final String HEADER_ACCEPT_RANGES = "Accept-Ranges";
    private static final String HEADER_CONTENT_RANGE = "Content-Range";
    private static final String HEADER_RANGE = "Range";
    private static final String HEADER_CACHE_CONTROL = "Cache-Control";
    private static final String CONTENT_TYPE_TEXT_HTML = "text/html";
    private static final String HEADER_HOST = "Host";
    private static final String CONTENT_TYPE_TEXT_PLAIN = "text/plain";
    private static final byte[] EMPTY_BYTES = new byte[0];
    private static final GrapheneHttpServerRuntime DISABLED = new GrapheneHttpServerRuntime("", -1, "", null, false);

    private final String host;
    private final int port;
    private final String baseUrl;
    private final HttpServer server;
    private volatile boolean running;

    private GrapheneHttpServerRuntime(
            String host,
            int port,
            String baseUrl,
            HttpServer server,
            boolean running
    ) {
        this.host = host;
        this.port = port;
        this.baseUrl = baseUrl;
        this.server = server;
        this.running = running;
    }

    public static GrapheneHttpServerRuntime disabled() {
        return DISABLED;
    }

    public static GrapheneHttpServerRuntime start(Map<String, GrapheneHttpConfig> consumerConfigs) {
        Map<String, GrapheneHttpConfig> validatedConsumerConfigs = Map.copyOf(
                Objects.requireNonNull(consumerConfigs, "consumerConfigs")
        );
        if (validatedConsumerConfigs.isEmpty()) {
            throw new IllegalArgumentException("consumerConfigs must not be empty");
        }

        MergedHttpServerConfig mergedConfig = mergeServerConfig(validatedConsumerConfigs);
        InetAddress bindAddress = resolveLoopbackAddress(mergedConfig.bindHost());
        HttpServer server = createServer(mergedConfig, bindAddress);
        Map<String, HttpMount> mounts = createMounts(validatedConsumerConfigs);
        int boundPort = server.getAddress().getPort();
        server.createContext(PATH_DELIMITER, new RoutingHttpHandler(mounts, bindAddress, boundPort));
        server.start();

        String baseUrl = buildBaseUrl(mergedConfig.baseUrlScheme(), bindAddress.getHostAddress(), boundPort);
        return new GrapheneHttpServerRuntime(
                bindAddress.getHostAddress(),
                boundPort,
                baseUrl,
                server,
                true
        );
    }

    private static Map<String, HttpMount> createMounts(Map<String, GrapheneHttpConfig> consumerConfigs) {
        LinkedHashMap<String, HttpMount> mounts = new LinkedHashMap<>();
        for (Map.Entry<String, GrapheneHttpConfig> consumerConfigEntry : consumerConfigs.entrySet()) {
            GrapheneHttpConfig httpConfig = consumerConfigEntry.getValue();
            mounts.put(
                    consumerConfigEntry.getKey(),
                    new HttpMount(
                            httpConfig.fileRoot().map(path -> path.toAbsolutePath().normalize()).orElse(null),
                            httpConfig.spaFallback().map(AbstractGrapheneHttpHandler::normalizeRequestPath).orElse(null)
                    )
            );
        }

        return Map.copyOf(mounts);
    }

    private static MergedHttpServerConfig mergeServerConfig(Map<String, GrapheneHttpConfig> consumerConfigs) {
        OwnedValue<String> selectedBaseUrlScheme = null;
        OwnedValue<String> selectedBindHost = null;
        OwnedValue<HttpPortBinding> selectedPortBinding = null;

        for (Map.Entry<String, GrapheneHttpConfig> consumerConfigEntry : consumerConfigs.entrySet()) {
            String consumerId = consumerConfigEntry.getKey();
            GrapheneHttpConfig httpConfig = consumerConfigEntry.getValue();

            selectedBaseUrlScheme = mergeOwnedValue(
                    selectedBaseUrlScheme,
                    httpConfig.baseUrlScheme(),
                    consumerId,
                    "HTTP baseUrlScheme"
            );
            selectedBindHost = mergeOwnedValue(
                    selectedBindHost,
                    httpConfig.bindHost(),
                    consumerId,
                    "HTTP bindHost"
            );
            selectedPortBinding = mergeOwnedValue(
                    selectedPortBinding,
                    HttpPortBinding.of(httpConfig),
                    consumerId,
                    "HTTP port binding"
            );
        }

        String baseUrlScheme = selectedBaseUrlScheme == null ? "http" : selectedBaseUrlScheme.value();
        String bindHost = selectedBindHost == null ? "127.0.0.1" : selectedBindHost.value();
        HttpPortBinding portBinding = selectedPortBinding == null
                ? HttpPortBinding.of(GrapheneHttpConfig.builder().build())
                : selectedPortBinding.value();
        return new MergedHttpServerConfig(baseUrlScheme, bindHost, portBinding.fixedPort(), portBinding.randomPortRange());
    }

    private static <T> OwnedValue<T> mergeOwnedValue(
            OwnedValue<T> selectedValue,
            T candidateValue,
            String candidateOwner,
            String settingName
    ) {
        if (selectedValue == null) {
            return new OwnedValue<>(candidateValue, candidateOwner);
        }

        if (Objects.equals(selectedValue.value(), candidateValue)) {
            return selectedValue;
        }

        throw new IllegalStateException(
                "Conflicting Graphene "
                        + settingName
                        + " between consumers "
                        + selectedValue.owner()
                        + " and "
                        + candidateOwner
        );
    }

    /**
     * Whether a request's {@code Host} header names the bound loopback literal and port, so a page on another host
     * name that a DNS rebinding points at loopback cannot read from the server. Only IP literals are accepted (no
     * name is ever resolved); {@code [::1]} and its long form both match an IPv6 bind. A missing header is refused.
     */
    static boolean isBoundLoopbackHost(String hostHeader, InetAddress bindAddress, int boundPort) {
        if (hostHeader == null || bindAddress == null) {
            return false;
        }

        String value = hostHeader.strip();
        String hostPart;
        String portPart;
        if (value.startsWith("[")) {
            int close = value.indexOf(']');
            if (close < 0) {
                return false;
            }

            hostPart = value.substring(1, close);
            String rest = value.substring(close + 1);
            if (!rest.startsWith(":")) {
                return false;
            }
            portPart = rest.substring(1);
        } else {
            int colon = value.lastIndexOf(':');
            if (colon < 0 || value.indexOf(':') != colon) {
                return false;
            }

            hostPart = value.substring(0, colon);
            portPart = value.substring(colon + 1);
        }

        if (!portPart.equals(Integer.toString(boundPort))) {
            return false;
        }

        if (bindAddress instanceof Inet6Address) {
            if (!value.startsWith("[") || !hostPart.matches("[0-9A-Fa-f:.]+")) {
                return false;
            }

            try {
                return InetAddress.getByName(hostPart).equals(bindAddress);
            } catch (UnknownHostException exception) {
                return false;
            }
        }

        return hostPart.equals(bindAddress.getHostAddress());
    }

    private static InetAddress resolveLoopbackAddress(String host) {
        try {
            InetAddress address = InetAddress.getByName(host);
            if (!address.isLoopbackAddress()) {
                throw new IllegalArgumentException("Graphene HTTP bindHost must resolve to loopback: " + host);
            }

            return address;
        } catch (UnknownHostException exception) {
            throw new IllegalArgumentException("Failed to resolve Graphene HTTP bindHost: " + host, exception);
        }
    }

    private static HttpServer createServer(MergedHttpServerConfig config, InetAddress bindAddress) {
        if (config.fixedPort() != null) {
            int port = config.fixedPort();
            try {
                return HttpServer.create(new InetSocketAddress(bindAddress, port), 0);
            } catch (IOException exception) {
                throw new IllegalStateException("Failed to bind Graphene HTTP server on port " + port, exception);
            }
        }

        GrapheneHttpConfig.PortRange portRange = Objects.requireNonNull(config.randomPortRange(), "randomPortRange");
        int minPort = portRange.minPort();
        int maxPort = portRange.maxPort();
        int candidateCount = maxPort - minPort + 1;
        int randomOffset = ThreadLocalRandom.current().nextInt(candidateCount);
        for (int attempt = 0; attempt < candidateCount; attempt++) {
            int candidatePort = minPort + Math.floorMod(randomOffset + attempt, candidateCount);
            try {
                return HttpServer.create(new InetSocketAddress(bindAddress, candidatePort), 0);
            } catch (IOException ignored) {
                // Try the next candidate port in range.
            }
        }

        throw new IllegalStateException("No available port in range " + minPort + "-" + maxPort + " for Graphene HTTP server");
    }

    private static String buildBaseUrl(String scheme, String host, int port) {
        try {
            return new URI(scheme, null, host, port, null, null, null).toASCIIString();
        } catch (URISyntaxException exception) {
            throw new IllegalStateException("Failed to build Graphene HTTP base URL", exception);
        }
    }

    private static ResourceResponse loadClasspathResource(String normalizedPath) {
        try {
            byte[] payload = GrapheneJarResourceCache.shared().read(GrapheneHttpServerRuntime.class.getClassLoader(), normalizedPath);
            if (payload == null) {
                return new ResourceResponse(404, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
            }

            String contentType = GrapheneMimeTypes.resolve(normalizedPath);
            return new ResourceResponse(200, contentType, payload);
        } catch (IOException ignored) {
            // Failed to read classpath resource payload.
            return new ResourceResponse(404, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public String host() {
        return host;
    }

    @Override
    public int port() {
        return port;
    }

    @Override
    public String baseUrl() {
        return baseUrl;
    }

    @Override
    public void close() {
        if (!running || server == null) {
            return;
        }

        running = false;
        server.stop(0);
    }

    private record ResourceResponse(int statusCode, String contentType, byte[] payload) {
        private ResourceResponse {
            payload = payload == null ? EMPTY_BYTES : payload;
        }

        @Override
        public boolean equals(Object object) {
            if (this == object) {
                return true;
            }

            if (!(object instanceof ResourceResponse(
                    int otherStatusCode, String otherContentType, byte[] otherPayload
            ))) {
                return false;
            }

            return statusCode == otherStatusCode
                    && Objects.equals(contentType, otherContentType)
                    && Arrays.equals(payload, otherPayload);
        }

        @Override
        public int hashCode() {
            int result = Integer.hashCode(statusCode);
            result = 31 * result + Objects.hashCode(contentType);
            result = 31 * result + Arrays.hashCode(payload);
            return result;
        }

        @Override
        public @NonNull String toString() {
            return "ResourceResponse[statusCode="
                    + statusCode
                    + ", contentType="
                    + contentType
                    + ", payload="
                    + Arrays.toString(payload)
                    + "]";
        }
    }

    private abstract static class AbstractGrapheneHttpHandler implements HttpHandler {
        protected static String normalizeRequestPath(String requestPath) {
            String normalizedPath = requestPath == null ? "" : requestPath.trim();
            while (normalizedPath.startsWith(PATH_DELIMITER)) {
                normalizedPath = normalizedPath.substring(1);
            }

            return normalizedPath;
        }

        private static void send(
                HttpExchange exchange,
                int statusCode,
                String contentType,
                byte[] payload,
                boolean headRequest
        ) throws IOException {
            send(exchange, statusCode, contentType, payload, headRequest, null, false);
        }

        private static void send(
                HttpExchange exchange,
                int statusCode,
                String contentType,
                byte[] payload,
                boolean headRequest,
                String contentRange,
                boolean acceptsRanges
        ) throws IOException {
            Headers responseHeaders = exchange.getResponseHeaders();
            responseHeaders.set(HEADER_CONTENT_TYPE, contentType == null ? CONTENT_TYPE_TEXT_PLAIN : contentType);
            if (acceptsRanges) {
                responseHeaders.set(HEADER_ACCEPT_RANGES, "bytes");
            }
            if (contentRange != null) {
                responseHeaders.set(HEADER_CONTENT_RANGE, contentRange);
            }

            byte[] responsePayload = payload == null ? EMPTY_BYTES : payload;
            if (headRequest) {
                exchange.sendResponseHeaders(statusCode, responsePayload.length);
                return;
            }

            exchange.sendResponseHeaders(statusCode, responsePayload.length);
            try (OutputStream outputStream = exchange.getResponseBody()) {
                outputStream.write(responsePayload);
            }
        }

        protected boolean acceptsHost(String hostHeader) {
            return true;
        }

        @Override
        public final void handle(HttpExchange exchange) throws IOException {
            if (exchange == null) {
                return;
            }

            try (exchange) {
                if (!acceptsHost(exchange.getRequestHeaders().getFirst(HEADER_HOST))) {
                    // DNS rebinding: a page on another name that resolves to loopback must not read these resources.
                    send(exchange, 421, CONTENT_TYPE_TEXT_PLAIN, "Misdirected Request".getBytes(StandardCharsets.UTF_8), false);
                    return;
                }

                String method = exchange.getRequestMethod();
                boolean isHeadRequest = "HEAD".equalsIgnoreCase(method);
                boolean isGetRequest = "GET".equalsIgnoreCase(method);
                boolean isPostRequest = "POST".equalsIgnoreCase(method);
                if (!isGetRequest && !isHeadRequest && !isPostRequest) {
                    Headers responseHeaders = exchange.getResponseHeaders();
                    responseHeaders.set(HEADER_ALLOW, ALLOW_METHODS);
                    responseHeaders.set(HEADER_CONTENT_TYPE, CONTENT_TYPE_TEXT_PLAIN);
                    byte[] payload = "Method Not Allowed".getBytes(StandardCharsets.UTF_8);
                    send(exchange, 405, CONTENT_TYPE_TEXT_PLAIN, payload, false);
                    return;
                }

                String requestPath = normalizeRequestPath(exchange.getRequestURI().getPath());
                if (requestPath.contains("..")) {
                    send(exchange, 400, CONTENT_TYPE_TEXT_PLAIN, "Invalid path".getBytes(StandardCharsets.UTF_8), isHeadRequest);
                    return;
                }

                ResourceResponse response = loadResourceResponse(requestPath, true);
                if (isGetRequest) {
                    response = withBridgeBootstrap(exchange, response);
                }
                RangeResponse rangeResponse = applyRange(
                        response,
                        exchange.getRequestHeaders().getFirst(HEADER_RANGE),
                        isGetRequest || isHeadRequest
                );
                send(
                        exchange,
                        rangeResponse.statusCode(),
                        rangeResponse.contentType(),
                        rangeResponse.payload(),
                        isHeadRequest,
                        rangeResponse.contentRange(),
                        rangeResponse.acceptsRanges()
                );
            }
        }

        /**
         * Puts the bridge's bootstrap script before the page's own scripts when the request came with a token for it.
         * The token works once, so such a page must not be kept.
         */
        private static ResourceResponse withBridgeBootstrap(HttpExchange exchange, ResourceResponse response) {
            String token = exchange.getRequestHeaders().getFirst(GrapheneBridgeBootstrap.TOKEN_HEADER);
            if (token == null
                    || response.statusCode() != 200
                    || response.contentType() == null
                    || !response.contentType().startsWith(CONTENT_TYPE_TEXT_HTML)
                    || exchange.getRequestHeaders().containsKey(HEADER_RANGE)) {
                return response;
            }

            byte[] page = GrapheneBridgeBootstrap.spliceToken(response.payload(), token);
            if (page == response.payload()) {
                return response;
            }

            exchange.getResponseHeaders().set(HEADER_CACHE_CONTROL, "no-store");
            return new ResourceResponse(response.statusCode(), response.contentType(), page);
        }

        private static RangeResponse applyRange(ResourceResponse response, String rangeHeader, boolean rangeEligible) {
            boolean successfulAsset = response.statusCode() == 200;
            if (!rangeEligible || !successfulAsset || rangeHeader == null || rangeHeader.isBlank()) {
                return RangeResponse.full(response, rangeEligible && successfulAsset);
            }

            byte[] payload = response.payload();
            ByteRange byteRange = ByteRange.parse(rangeHeader, payload.length);
            if (byteRange == null) {
                return new RangeResponse(
                        416,
                        response.contentType(),
                        EMPTY_BYTES,
                        "bytes */" + payload.length,
                        true
                );
            }

            byte[] partialPayload = Arrays.copyOfRange(payload, byteRange.start(), byteRange.endInclusive() + 1);
            return new RangeResponse(
                    206,
                    response.contentType(),
                    partialPayload,
                    "bytes " + byteRange.start() + "-" + byteRange.endInclusive() + "/" + payload.length,
                    true
            );
        }

        protected abstract ResourceResponse loadResourceResponse(String requestPath, boolean allowSpaFallback);
    }

    private record RangeResponse(
            int statusCode,
            String contentType,
            byte[] payload,
            String contentRange,
            boolean acceptsRanges
    ) {
        private static RangeResponse full(ResourceResponse response, boolean acceptsRanges) {
            return new RangeResponse(
                    response.statusCode(),
                    response.contentType(),
                    response.payload(),
                    null,
                    acceptsRanges
            );
        }
    }

    private record ByteRange(int start, int endInclusive) {
        private static ByteRange parse(String header, int payloadLength) {
            if (payloadLength <= 0 || header == null || !header.regionMatches(true, 0, "bytes=", 0, "bytes=".length())) {
                return null;
            }

            String value = header.substring("bytes=".length()).trim();
            if (value.isBlank() || value.contains(",")) {
                return null;
            }

            int delimiter = value.indexOf('-');
            if (delimiter < 0 || delimiter != value.lastIndexOf('-')) {
                return null;
            }

            try {
                String startValue = value.substring(0, delimiter).trim();
                String endValue = value.substring(delimiter + 1).trim();
                if (startValue.isBlank()) {
                    long suffixLength = Long.parseLong(endValue);
                    if (suffixLength <= 0) {
                        return null;
                    }
                    int selectedLength = (int) Math.min(suffixLength, payloadLength);
                    return new ByteRange(payloadLength - selectedLength, payloadLength - 1);
                }

                long requestedStart = Long.parseLong(startValue);
                if (requestedStart < 0 || requestedStart >= payloadLength) {
                    return null;
                }

                long requestedEnd = endValue.isBlank()
                        ? payloadLength - 1L
                        : Long.parseLong(endValue);
                if (requestedEnd < requestedStart) {
                    return null;
                }

                int start = (int) requestedStart;
                int endInclusive = (int) Math.min(requestedEnd, payloadLength - 1L);
                return new ByteRange(start, endInclusive);
            } catch (NumberFormatException exception) {
                return null;
            }
        }
    }

    private static final class RoutingHttpHandler extends AbstractGrapheneHttpHandler {
        private final AssetHttpHandler assetHttpHandler = new AssetHttpHandler();
        private final ModHttpHandler modHttpHandler;

        private final InetAddress bindAddress;
        private final int boundPort;

        private RoutingHttpHandler(Map<String, HttpMount> mounts, InetAddress bindAddress, int boundPort) {
            this.modHttpHandler = new ModHttpHandler(mounts);
            this.bindAddress = Objects.requireNonNull(bindAddress, "bindAddress");
            this.boundPort = boundPort;
        }

        @Override
        protected boolean acceptsHost(String hostHeader) {
            return isBoundLoopbackHost(hostHeader, bindAddress, boundPort);
        }

        @Override
        protected ResourceResponse loadResourceResponse(String requestPath, boolean allowSpaFallback) {
            if (requestPath.startsWith(ASSETS_PREFIX)) {
                return assetHttpHandler.loadResourceResponse(requestPath, allowSpaFallback);
            }

            if (requestPath.startsWith(MODS_PREFIX)) {
                return modHttpHandler.loadResourceResponse(requestPath, allowSpaFallback);
            }

            return new ResourceResponse(404, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
        }
    }

    private static final class AssetHttpHandler extends AbstractGrapheneHttpHandler {
        @Override
        protected ResourceResponse loadResourceResponse(String requestPath, boolean allowSpaFallback) {
            return loadClasspathResource(requestPath);
        }
    }

    private static final class ModHttpHandler extends AbstractGrapheneHttpHandler {
        private final Map<String, HttpMount> mounts;

        private ModHttpHandler(Map<String, HttpMount> mounts) {
            this.mounts = Objects.requireNonNull(mounts, "mounts");
        }

        private ResourceResponse loadFileResource(Path fileRoot, String normalizedPath) {
            if (fileRoot == null) {
                return new ResourceResponse(404, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
            }

            Path normalizedRoot = fileRoot.toAbsolutePath().normalize();
            Path normalizedResolvedPath = normalizedRoot.resolve(normalizedPath).normalize();
            if (!normalizedResolvedPath.startsWith(normalizedRoot) || !Files.exists(normalizedResolvedPath)) {
                return new ResourceResponse(404, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
            }

            Path realRoot;
            Path realResolvedPath;
            try {
                realRoot = normalizedRoot.toRealPath();
                realResolvedPath = normalizedResolvedPath.toRealPath();
            } catch (IOException ignored) {
                // Failed to resolve real filesystem path.
                return new ResourceResponse(500, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
            }

            if (!realResolvedPath.startsWith(realRoot)
                    || !Files.isRegularFile(realResolvedPath)
                    || !Files.isReadable(realResolvedPath)) {
                return new ResourceResponse(404, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
            }

            try {
                byte[] payload = Files.readAllBytes(realResolvedPath);
                String contentType = GrapheneMimeTypes.resolve(normalizedPath);
                return new ResourceResponse(200, contentType, payload);
            } catch (IOException ignored) {
                // Failed to read filesystem resource payload.
                return new ResourceResponse(500, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
            }
        }

        private ResourceResponse loadMountedResource(String modId, HttpMount mount, String resourcePath) {
            String normalizedPath = normalizeRequestPath(resourcePath);
            if (normalizedPath.isBlank()) {
                return new ResourceResponse(404, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
            }

            ResourceResponse fileSystemResponse = loadFileResource(mount.fileRoot(), normalizedPath);
            if (fileSystemResponse.statusCode() != 404) {
                return fileSystemResponse;
            }

            return loadClasspathResource(toMountedClasspathPath(modId, normalizedPath));
        }

        private String toMountedClasspathPath(String modId, String normalizedPath) {
            return ASSETS_PREFIX + modId + PATH_DELIMITER + normalizedPath;
        }

        private ResourceResponse loadSpaFallbackResource(String modId, HttpMount mount, String resourcePath) {
            String normalizedPath = normalizeRequestPath(resourcePath);
            if (normalizedPath.isBlank()) {
                return new ResourceResponse(404, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
            }

            if (normalizedPath.startsWith(ASSETS_PREFIX)) {
                return loadClasspathResource(normalizedPath);
            }

            if (normalizedPath.startsWith(MODS_PREFIX)) {
                return loadResourceResponse(normalizedPath, false);
            }

            return loadMountedResource(modId, mount, normalizedPath);
        }

        @Override
        protected ResourceResponse loadResourceResponse(String requestPath, boolean allowSpaFallback) {
            ModRequestPath modRequestPath = parseRequestPath(requestPath);
            if (modRequestPath == null) {
                return new ResourceResponse(404, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
            }

            HttpMount mount = mounts.get(modRequestPath.modId());
            if (mount == null) {
                return new ResourceResponse(404, CONTENT_TYPE_TEXT_PLAIN, EMPTY_BYTES);
            }

            ResourceResponse directResponse = loadMountedResource(modRequestPath.modId(), mount, modRequestPath.resourcePath());
            if (directResponse.statusCode() != 404) {
                return directResponse;
            }

            String spaFallbackResourcePath = mount.spaFallbackResourcePath();
            if (!allowSpaFallback || spaFallbackResourcePath == null || spaFallbackResourcePath.isBlank()) {
                return directResponse;
            }

            return loadSpaFallbackResource(modRequestPath.modId(), mount, spaFallbackResourcePath);
        }

        private ModRequestPath parseRequestPath(String requestPath) {
            if (!requestPath.startsWith(MODS_PREFIX)) {
                return null;
            }

            String pathWithinMods = requestPath.substring(MODS_PREFIX.length());
            if (pathWithinMods.isBlank()) {
                return null;
            }

            int separatorIndex = pathWithinMods.indexOf(PATH_DELIMITER);
            if (separatorIndex < 0) {
                return new ModRequestPath(pathWithinMods, "");
            }

            String modId = pathWithinMods.substring(0, separatorIndex);
            String resourcePath = pathWithinMods.substring(separatorIndex + 1);
            return new ModRequestPath(modId, resourcePath);
        }
    }

    private record OwnedValue<T>(T value, String owner) {
    }

    private record HttpPortBinding(Integer fixedPort, GrapheneHttpConfig.PortRange randomPortRange) {
        private static HttpPortBinding of(GrapheneHttpConfig httpConfig) {
            return new HttpPortBinding(
                    httpConfig.fixedPort().orElse(null),
                    httpConfig.randomPortRange().orElse(null)
            );
        }
    }

    private record MergedHttpServerConfig(
            String baseUrlScheme,
            String bindHost,
            Integer fixedPort,
            GrapheneHttpConfig.PortRange randomPortRange
    ) {
    }

    private record HttpMount(Path fileRoot, String spaFallbackResourcePath) {
    }

    private record ModRequestPath(String modId, String resourcePath) {
    }
}
