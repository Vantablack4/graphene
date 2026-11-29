package tytoo.grapheneui.internal.cef;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.callback.CefCallback;
import org.cef.handler.CefResourceHandler;
import org.cef.handler.CefResourceHandlerAdapter;
import org.cef.misc.IntRef;
import org.cef.misc.StringRef;
import org.cef.network.CefRequest;
import org.cef.network.CefResponse;
import tytoo.grapheneui.internal.bridge.GrapheneBridgeEndpoint;
import tytoo.grapheneui.internal.bridge.GrapheneBridgeRuntime;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * S1: the bridge bootstrap runs before a Graphene-served page's own scripts. When such a page loads as the main frame
 * of a surface whose bridge trusts it, its HTML gets {@code <script src="<origin>/__graphene/bootstrap.js?r=<token>">}
 * as the first element of its head. The script is served once, to the same browser, for thirty seconds. Anything that
 * goes wrong leaves the page as it was: the installer sent at commit still sets the bridge up.
 */
final class GrapheneBridgeBootstrap {
    static final String BOOTSTRAP_PATH = "/__graphene/bootstrap.js";
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneBridgeBootstrap.class);
    private static final String TOKEN_PARAMETER = "r=";
    private static final int MAX_SPLICE_BYTES = 8 * 1024 * 1024;
    private static volatile GrapheneBridgeRuntime runtime;

    private GrapheneBridgeBootstrap() {
    }

    static void bind(GrapheneBridgeRuntime bridgeRuntime) {
        runtime = bridgeRuntime;
    }

    /**
     * Whether {@code url} is on a host only Graphene can answer: an https host under {@code .invalid}.
     */
    static boolean isOwnedHost(String url) {
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            return "https".equalsIgnoreCase(uri.getScheme()) && host != null && host.toLowerCase(Locale.ROOT).endsWith(".invalid");
        } catch (IllegalArgumentException | NullPointerException ignored) {
            return false;
        }
    }

    static boolean isBootstrapRequest(String url) {
        String path = path(url);
        return BOOTSTRAP_PATH.equals(path);
    }

    /**
     * The script tag to splice into the HTML of {@code request}, or {@code null} when the page gets none.
     */
    static String scriptTagFor(CefBrowser browser, CefFrame frame, CefRequest request) {
        GrapheneBridgeRuntime bridgeRuntime = runtime;
        if (bridgeRuntime == null || browser == null || request == null) {
            return null;
        }

        try {
            if (frame != null && !frame.isMain()) {
                return null;
            }

            if (request.getResourceType() != CefRequest.ResourceType.RT_MAIN_FRAME || !"GET".equalsIgnoreCase(request.getMethod())) {
                return null;
            }

            String url = request.getURL();
            String origin = origin(url);
            if (origin == null) {
                return null;
            }

            GrapheneBridgeEndpoint endpoint = bridgeRuntime.endpointFor(browser);
            if (endpoint == null) {
                return null;
            }

            String token = endpoint.issueBootstrapToken(url);
            if (token == null) {
                return null;
            }

            return "<script src=\"" + origin + BOOTSTRAP_PATH + "?" + TOKEN_PARAMETER + token + "\"></script>";
        } catch (RuntimeException exception) {
            DEBUG_LOGGER.debug("Bridge bootstrap splice skipped: {}", exception.getMessage());
            return null;
        }
    }

    /**
     * Puts {@code scriptTag} right after the {@code <head>} tag, or before the first tag after the doctype when the
     * page has no head tag. Returns {@code html} unchanged when it does not look like an HTML document.
     */
    static byte[] splice(byte[] html, String scriptTag) {
        if (html == null || scriptTag == null || html.length == 0 || html.length > MAX_SPLICE_BYTES) {
            return html;
        }

        String text = new String(html, StandardCharsets.UTF_8);
        String lower = text.toLowerCase(Locale.ROOT);
        int insertAt = -1;
        int head = tagStart(lower, "<head");
        if (head >= 0) {
            int close = lower.indexOf('>', head);
            if (close > head) {
                insertAt = close + 1;
            }
        }

        if (insertAt < 0) {
            int html0 = tagStart(lower, "<html");
            if (html0 >= 0) {
                int close = lower.indexOf('>', html0);
                if (close > html0) {
                    insertAt = close + 1;
                }
            }
        }

        if (insertAt < 0) {
            return html;
        }

        return (text.substring(0, insertAt) + scriptTag + text.substring(insertAt)).getBytes(StandardCharsets.UTF_8);
    }

    private static int tagStart(String lowerText, String tag) {
        int from = 0;
        while (true) {
            int index = lowerText.indexOf(tag, from);
            if (index < 0 || index + tag.length() >= lowerText.length()) {
                return -1;
            }

            char next = lowerText.charAt(index + tag.length());
            if (next == '>' || Character.isWhitespace(next)) {
                return index;
            }

            from = index + tag.length();
        }
    }

    static CefResourceHandler bootstrapResource(CefBrowser browser, String url) {
        GrapheneBridgeRuntime bridgeRuntime = runtime;
        String script = null;
        if (bridgeRuntime != null && browser != null) {
            GrapheneBridgeEndpoint endpoint = bridgeRuntime.endpointFor(browser);
            if (endpoint != null) {
                script = endpoint.takeBootstrapScript(token(url));
            }
        }

        return new ScriptResourceHandler(script);
    }

    private static String token(String url) {
        if (url == null) {
            return null;
        }

        int query = url.indexOf('?');
        if (query < 0) {
            return null;
        }

        int fragment = url.indexOf('#', query);
        String queryText = fragment >= 0 ? url.substring(query + 1, fragment) : url.substring(query + 1);
        for (String part : queryText.split("&")) {
            if (part.startsWith(TOKEN_PARAMETER)) {
                return part.substring(TOKEN_PARAMETER.length());
            }
        }

        return null;
    }

    private static String path(String url) {
        if (url == null) {
            return null;
        }

        try {
            return URI.create(url).getRawPath();
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static String origin(String url) {
        if (url == null) {
            return null;
        }

        int schemeEnd = url.indexOf("://");
        if (schemeEnd <= 0) {
            return null;
        }

        int pathStart = url.indexOf('/', schemeEnd + 3);
        int queryStart = url.indexOf('?', schemeEnd + 3);
        int end = pathStart < 0 ? url.length() : pathStart;
        if (queryStart >= 0 && queryStart < end) {
            end = queryStart;
        }

        return url.substring(0, end);
    }

    private static final class ScriptResourceHandler extends CefResourceHandlerAdapter {
        private final byte[] bytes;
        private int offset;

        private ScriptResourceHandler(String script) {
            this.bytes = script == null ? null : script.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public boolean processRequest(CefRequest request, CefCallback callback) {
            callback.Continue();
            return true;
        }

        @Override
        public void getResponseHeaders(CefResponse response, IntRef responseLength, StringRef redirectUrl) {
            response.setHeaderByName("Cache-Control", "no-store", true);
            if (bytes == null) {
                response.setStatus(404);
                response.setMimeType("text/plain");
                responseLength.set(0);
                return;
            }

            response.setStatus(200);
            response.setMimeType("text/javascript");
            responseLength.set(bytes.length);
        }

        @Override
        public boolean readResponse(byte[] dataOut, int bytesToRead, IntRef bytesRead, CefCallback callback) {
            if (bytes == null || offset >= bytes.length) {
                bytesRead.set(0);
                return false;
            }

            int count = Math.min(bytesToRead, bytes.length - offset);
            System.arraycopy(bytes, offset, dataOut, 0, count);
            offset += count;
            bytesRead.set(count);
            return true;
        }

        @Override
        public void cancel() {
            offset = bytes == null ? 0 : bytes.length;
        }
    }
}
