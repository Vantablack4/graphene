package tytoo.grapheneui.internal.cef;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.callback.CefCallback;
import org.cef.callback.CefSchemeHandlerFactory;
import org.cef.handler.CefResourceHandler;
import org.cef.handler.CefResourceHandlerAdapter;
import org.cef.misc.IntRef;
import org.cef.misc.StringRef;
import org.cef.network.CefRequest;
import org.cef.network.CefResponse;
import org.jspecify.annotations.NonNull;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.api.url.GrapheneClasspathUrls;
import tytoo.grapheneui.internal.browser.GrapheneOpenTrace;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;
import tytoo.grapheneui.internal.resource.GrapheneJarResourceCache;
import tytoo.grapheneui.internal.resource.GrapheneMimeTypes;
import tytoo.grapheneui.internal.url.GrapheneAppUrls;

import java.io.IOException;
import java.util.Arrays;

public final class GrapheneClasspathSchemeHandlerFactory implements CefSchemeHandlerFactory {
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneClasspathSchemeHandlerFactory.class);

    private static final String MIME_TEXT_PLAIN = "text/plain";
    private static final String PATH_DELIMITER = "/";
    private static final String ASSETS_PREFIX = "assets" + PATH_DELIMITER;
    private static final String OPAQUE_ORIGIN = "null";
    private static final String REFUSED_RESOURCE_PATH = "";

    static String opaqueCorsOriginFor(String requestUrl, boolean resourceFound) {
        if (!resourceFound || GrapheneAppUrls.normalizeResourcePath(requestUrl).isBlank()) {
            return null;
        }

        return OPAQUE_ORIGIN;
    }

    static CefResourceHandler bundledResource(String resourcePath) {
        return new ClasspathResourceHandler(resourcePath, null);
    }

    static CefResourceHandler bundledResource(String resourcePath, String bootstrapScriptTag) {
        return new ClasspathResourceHandler(resourcePath, bootstrapScriptTag);
    }

    static CefResourceHandler refusedResource() {
        return new ClasspathResourceHandler(REFUSED_RESOURCE_PATH, null);
    }

    @Override
    public CefResourceHandler create(CefBrowser browser, CefFrame frame, String schemeName, CefRequest request) {
        String url = request == null ? null : request.getURL();
        if (GrapheneBridgeBootstrap.isBootstrapRequest(url)) {
            return GrapheneBridgeBootstrap.bootstrapResource(browser, url);
        }

        return new ClasspathResourceHandler(null, GrapheneBridgeBootstrap.scriptTagFor(browser, frame, request));
    }

    private static final class ClasspathResourceHandler extends CefResourceHandlerAdapter {
        private static final String ASSETS_FALLBACK_PREFIX = ASSETS_PREFIX + GrapheneCore.ID + PATH_DELIMITER;
        private static final String ACCESS_CONTROL_ALLOW_ORIGIN = "Access-Control-Allow-Origin";
        private static final byte[] EMPTY_RESPONSE_BYTES = new byte[0];
        private final String fixedResourcePath;
        private final String bootstrapScriptTag;
        private boolean spliced;
        private byte[] responseBytes = EMPTY_RESPONSE_BYTES;
        private int readOffset;
        private boolean resourceFound;
        private String corsAllowOrigin;
        private String mimeType = MIME_TEXT_PLAIN;

        private ClasspathResourceHandler(String fixedResourcePath, String bootstrapScriptTag) {
            this.fixedResourcePath = fixedResourcePath;
            this.bootstrapScriptTag = bootstrapScriptTag;
        }

        private static String resolveMimeType(String path) {
            return GrapheneMimeTypes.resolve(path);
        }

        private static String normalizeResourcePath(String url) {
            String resourcePath = GrapheneAppUrls.normalizeResourcePath(url);
            if (!resourcePath.isBlank()) {
                return resourcePath;
            }

            return GrapheneClasspathUrls.normalizeResourcePath(url);
        }

        private static byte[] readResource(String path) throws IOException {
            ClassLoader classLoader = GrapheneClasspathSchemeHandlerFactory.class.getClassLoader();
            GrapheneJarResourceCache cache = GrapheneJarResourceCache.shared();
            byte[] bytes = cache.read(classLoader, path);
            if (bytes != null || path.startsWith(ASSETS_PREFIX)) {
                return bytes;
            }

            return cache.read(classLoader, ASSETS_FALLBACK_PREFIX + path);
        }

        private static ResourceBytesResult readResourceBytes(String path) {
            try {
                byte[] bytes = readResource(path);
                if (bytes == null) {
                    return ResourceBytesResult.notFound();
                }

                return ResourceBytesResult.found(bytes);
            } catch (IOException exception) {
                DEBUG_LOGGER.debug("Failed to read classpath resource {}", path, exception);
                return ResourceBytesResult.notFound();
            }
        }

        @Override
        public boolean processRequest(CefRequest request, CefCallback callback) {
            String requestUrl = request.getURL();
            String resourcePath = fixedResourcePath != null ? fixedResourcePath : normalizeResourcePath(requestUrl);
            long startedAt = System.nanoTime();
            ResourceBytesResult resourceBytesResult = REFUSED_RESOURCE_PATH.equals(fixedResourcePath)
                    ? ResourceBytesResult.notFound()
                    : readResourceBytes(resourcePath);
            if (GrapheneOpenTrace.isActive()) {
                GrapheneOpenTrace.mark(null, "resource.read", resourcePath + " " + (System.nanoTime() - startedAt) / 1_000_000.0D + "ms");
            }
            responseBytes = resourceBytesResult.bytes();
            resourceFound = resourceBytesResult.found();
            corsAllowOrigin = fixedResourcePath != null ? null : opaqueCorsOriginFor(requestUrl, resourceFound);
            readOffset = 0;
            if (!resourceFound) {
                DEBUG_LOGGER.debug("Classpath resource not found: {}", resourcePath);
            }
            if (resourceFound) {
                mimeType = resolveMimeType(resourcePath);
            } else {
                mimeType = MIME_TEXT_PLAIN;
            }
            spliced = false;
            if (resourceFound && bootstrapScriptTag != null && mimeType != null && mimeType.startsWith("text/html")) {
                byte[] splicedBytes = GrapheneBridgeBootstrap.splice(responseBytes, bootstrapScriptTag);
                spliced = splicedBytes != responseBytes;
                responseBytes = splicedBytes;
            }
            DEBUG_LOGGER.debug(
                    "Classpath request url={} resource={} found={} mimeType={} bytes={}",
                    requestUrl,
                    resourcePath,
                    resourceFound,
                    mimeType,
                    responseBytes.length
            );

            callback.Continue();
            return true;
        }

        @Override
        public void getResponseHeaders(CefResponse response, IntRef responseLength, StringRef redirectUrl) {
            response.setMimeType(mimeType);
            if (!resourceFound) {
                response.setStatus(404);
                responseLength.set(0);
                return;
            }

            response.setStatus(200);
            if (spliced) {
                response.setHeaderByName("Cache-Control", "no-store", true);
            }
            if (corsAllowOrigin != null) {
                // Linux CEF cannot register app: as a standard scheme, so its
                // documents have an opaque `null` origin. Allow that exact
                // origin to load the embedded module, font, and fetch assets
                // served by this handler without opening them to web origins.
                response.setHeaderByName(ACCESS_CONTROL_ALLOW_ORIGIN, corsAllowOrigin, true);
            }
            responseLength.set(responseBytes.length);
        }

        @Override
        public boolean readResponse(byte[] dataOut, int bytesToRead, IntRef bytesRead, CefCallback callback) {
            if (!resourceFound) {
                bytesRead.set(0);
                return false;
            }

            int remainingBytes = responseBytes.length - readOffset;
            if (remainingBytes <= 0) {
                bytesRead.set(0);
                return false;
            }

            int bytesToCopy = Math.min(bytesToRead, remainingBytes);
            System.arraycopy(responseBytes, readOffset, dataOut, 0, bytesToCopy);
            readOffset += bytesToCopy;
            bytesRead.set(bytesToCopy);
            return true;
        }

        @Override
        public void cancel() {
            responseBytes = EMPTY_RESPONSE_BYTES;
            readOffset = 0;
            resourceFound = false;
            corsAllowOrigin = null;
        }

        private record ResourceBytesResult(boolean found, byte[] bytes) {
            private ResourceBytesResult {
                bytes = bytes == null ? EMPTY_RESPONSE_BYTES : bytes;
            }

            private static ResourceBytesResult found(byte[] bytes) {
                return new ResourceBytesResult(true, bytes);
            }

            private static ResourceBytesResult notFound() {
                return new ResourceBytesResult(false, EMPTY_RESPONSE_BYTES);
            }

            @Override
            public boolean equals(Object object) {
                if (this == object) {
                    return true;
                }

                if (!(object instanceof ResourceBytesResult(boolean otherFound, byte[] otherBytes))) {
                    return false;
                }

                return found == otherFound && Arrays.equals(bytes, otherBytes);
            }

            @Override
            public int hashCode() {
                int result = Boolean.hashCode(found);
                result = 31 * result + Arrays.hashCode(bytes);
                return result;
            }

            @Override
            public @NonNull String toString() {
                return "ResourceBytesResult[found=" + found + ", bytes=" + Arrays.toString(bytes) + "]";
            }
        }
    }
}
