package tytoo.grapheneui.internal.bundle;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.browser.CefRequestContext;
import org.cef.callback.CefCallback;
import org.cef.handler.CefRequestContextHandler;
import org.cef.handler.CefResourceHandler;
import org.cef.handler.CefResourceHandlerAdapter;
import org.cef.handler.CefResourceRequestHandler;
import org.cef.handler.CefResourceRequestHandlerAdapter;
import org.cef.misc.BoolRef;
import org.cef.misc.IntRef;
import org.cef.misc.StringRef;
import org.cef.network.CefRequest;
import org.cef.network.CefResponse;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;
import tytoo.grapheneui.internal.resource.GrapheneMimeTypes;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fail-closed navigation and resource rules for server bundle browsers. Each bundle browser gets its own ephemeral
 * request context; its mount is looked up by that context. A bundle browser whose context has no mount gets nothing.
 * <p>
 * Called from Graphene's shared CEF request handler for browsers whose policy is
 * {@link tytoo.grapheneui.internal.browser.GrapheneBrowserPolicy#serverBundle()}, and from the bundle context's own
 * handler.
 */
public final class GrapheneBundleBrowsers {
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneBundleBrowsers.class);
    private static final String FILE_SYSTEM_READ_GUARD_PREFERENCE =
            "profile.default_content_setting_values.file_system_read_guard";
    private static final String FILE_SYSTEM_WRITE_GUARD_PREFERENCE =
            "profile.default_content_setting_values.file_system_write_guard";
    private static final String FILE_SYSTEM_EXTENDED_PERMISSION_PREFERENCE =
            "profile.default_content_setting_values.file_system_access_extended_permission";
    private static final int CONTENT_SETTING_BLOCK = 2;
    private static final String ABOUT_BLANK = "about:blank";
    private static final String CONTENT_SECURITY_POLICY = "default-src 'self'; style-src 'self' 'nonce-%s'; "
            + "connect-src 'none'; frame-src 'none'; worker-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Map<CefRequestContext, MountState> MOUNTS = new ConcurrentHashMap<>();

    private GrapheneBundleBrowsers() {
    }

    /**
     * Creates the ephemeral request context for one bundle browser, with file system access blocked and every
     * request off the mount denied. Release it with {@link #release(CefRequestContext)} once the browser is closed.
     */
    static CefRequestContext createContext(GrapheneBundleMount mount) {
        CefRequestContext context = CefRequestContext.createContext(new ContextHandler());
        if (context == null) {
            throw new IllegalStateException("CEF did not create a request context");
        }
        MOUNTS.put(context, new MountState(mount));
        blockFileSystemAccess(context);
        return context;
    }

    static void release(CefRequestContext context) {
        if (context == null) {
            return;
        }
        MOUNTS.remove(context);
        try {
            context.dispose();
        } catch (RuntimeException exception) {
            DEBUG_LOGGER.debug("Disposing a bundle request context failed", exception);
        }
    }

    /** {@code onBeforeBrowse}: returns {@code true} to cancel. */
    public static boolean onBeforeBrowse(CefBrowser browser, CefFrame frame, CefRequest request, boolean isRedirect) {
        MountState state = state(browser);
        String url = request == null ? null : request.getURL();
        if (state == null || frame == null || !frame.isMain() || url == null) {
            DEBUG_LOGGER.debug("Bundle browser navigation denied url={}", url);
            return true;
        }

        synchronized (state) {
            if (ABOUT_BLANK.equals(url) && !state.entryNavigated) {
                return false;
            }
            if (!isRedirect && !state.entryNavigated && url.equals(state.mount.entryUrl())) {
                state.entryNavigated = true;
                return false;
            }
        }

        DEBUG_LOGGER.debug("Bundle browser navigation denied url={}", url);
        return true;
    }

    /** {@code onOpenURLFromTab}: always cancelled. */
    public static boolean onOpenURLFromTab() {
        return true;
    }

    /** {@code getResourceRequestHandler}: serves the mount, cancels everything else. Never returns {@code null}. */
    public static CefResourceRequestHandler resourceRequestHandler(CefBrowser browser, CefRequest request, BoolRef disableDefaultHandling) {
        if (disableDefaultHandling != null) {
            disableDefaultHandling.set(true);
        }
        MountState state = state(browser);
        String url = request == null ? null : request.getURL();
        if (state == null || url == null || !state.mount.ownsUrl(url)) {
            DEBUG_LOGGER.debug("Bundle browser request cancelled url={}", url);
            return CancelHandler.INSTANCE;
        }
        return new MountRequestHandler(state.mount);
    }

    private static MountState state(CefBrowser browser) {
        if (browser == null) {
            return null;
        }
        CefRequestContext context = browser.getRequestContext();
        return context == null ? null : MOUNTS.get(context);
    }

    private static void blockFileSystemAccess(CefRequestContext context) {
        for (String preference : new String[]{
                FILE_SYSTEM_READ_GUARD_PREFERENCE,
                FILE_SYSTEM_WRITE_GUARD_PREFERENCE,
                FILE_SYSTEM_EXTENDED_PERMISSION_PREFERENCE
        }) {
            String error = context.setPreference(preference, CONTENT_SETTING_BLOCK);
            if (error != null && !error.isEmpty()) {
                DEBUG_LOGGER.debug("Could not set {} on a bundle context: {}", preference, error);
            }
        }
    }

    static String newNonce() {
        byte[] bytes = new byte[18];
        RANDOM.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    /** Puts {@code <meta property="csp-nonce">} first in the document's head, or before everything if it has none. */
    static byte[] withNonceMeta(byte[] html, String nonce) {
        String text = new String(html, StandardCharsets.UTF_8);
        String meta = "<meta property=\"csp-nonce\" content=\"" + nonce + "\">";
        String lower = text.toLowerCase(Locale.ROOT);
        int head = lower.indexOf("<head");
        while (head >= 0) {
            char after = head + 5 < lower.length() ? lower.charAt(head + 5) : '>';
            if (after == '>' || Character.isWhitespace(after)) {
                break;
            }
            head = lower.indexOf("<head", head + 5);
        }
        int insertAt;
        if (head >= 0 && lower.indexOf('>', head) >= 0) {
            insertAt = lower.indexOf('>', head) + 1;
        } else {
            int doctype = lower.startsWith("<!doctype") ? lower.indexOf('>') + 1 : 0;
            insertAt = Math.max(0, doctype);
        }
        return (text.substring(0, insertAt) + meta + text.substring(insertAt)).getBytes(StandardCharsets.UTF_8);
    }

    private static final class MountState {
        private final GrapheneBundleMount mount;
        private boolean entryNavigated;

        private MountState(GrapheneBundleMount mount) {
            this.mount = mount;
        }
    }

    private static final class ContextHandler implements CefRequestContextHandler {
        @Override
        public CefResourceRequestHandler getResourceRequestHandler(
                CefBrowser browser,
                CefFrame frame,
                CefRequest request,
                boolean isNavigation,
                boolean isDownload,
                String requestInitiator,
                BoolRef disableDefaultHandling
        ) {
            if (isDownload) {
                if (disableDefaultHandling != null) {
                    disableDefaultHandling.set(true);
                }
                return CancelHandler.INSTANCE;
            }
            return resourceRequestHandler(browser, request, disableDefaultHandling);
        }
    }

    private static final class CancelHandler extends CefResourceRequestHandlerAdapter {
        private static final CancelHandler INSTANCE = new CancelHandler();

        @Override
        public boolean onBeforeResourceLoad(CefBrowser browser, CefFrame frame, CefRequest request) {
            return true;
        }

        @Override
        public CefResourceHandler getResourceHandler(CefBrowser browser, CefFrame frame, CefRequest request) {
            return new MountResourceHandler(null, null);
        }
    }

    private static final class MountRequestHandler extends CefResourceRequestHandlerAdapter {
        private final GrapheneBundleMount mount;

        private MountRequestHandler(GrapheneBundleMount mount) {
            this.mount = mount;
        }

        @Override
        public boolean onBeforeResourceLoad(CefBrowser browser, CefFrame frame, CefRequest request) {
            return request == null || !mount.ownsUrl(request.getURL()) || !"GET".equalsIgnoreCase(request.getMethod());
        }

        @Override
        public CefResourceHandler getResourceHandler(CefBrowser browser, CefFrame frame, CefRequest request) {
            return new MountResourceHandler(mount, request == null ? null : request.getURL());
        }
    }

    /** Serves one mount entry with Graphene's CSP header, a fresh style nonce and no caching; 404 otherwise. */
    private static final class MountResourceHandler extends CefResourceHandlerAdapter {
        private static final byte[] EMPTY = new byte[0];
        private final GrapheneBundleMount mount;
        private final String url;
        private byte[] body = EMPTY;
        private boolean found;
        private String mimeType = "text/plain";
        private String nonce;
        private int offset;

        private MountResourceHandler(GrapheneBundleMount mount, String url) {
            this.mount = mount;
            this.url = url;
        }

        @Override
        public boolean processRequest(CefRequest request, CefCallback callback) {
            byte[] bytes = mount == null ? null : mount.resolve(url);
            nonce = newNonce();
            if (bytes != null) {
                String path = mount.pathOf(url);
                mimeType = GrapheneMimeTypes.resolve(path);
                body = mimeType.startsWith("text/html") ? withNonceMeta(bytes, nonce) : bytes;
                found = true;
            }
            callback.Continue();
            return true;
        }

        @Override
        public void getResponseHeaders(CefResponse response, IntRef responseLength, StringRef redirectUrl) {
            response.setMimeType(mimeType);
            response.setStatus(found ? 200 : 404);
            response.setHeaderByName("Content-Security-Policy", String.format(CONTENT_SECURITY_POLICY, nonce), true);
            response.setHeaderByName("Cache-Control", "no-store", true);
            response.setHeaderByName("X-Content-Type-Options", "nosniff", true);
            response.setHeaderByName("Referrer-Policy", "no-referrer", true);
            responseLength.set(found ? body.length : 0);
        }

        @Override
        public boolean readResponse(byte[] dataOut, int bytesToRead, IntRef bytesRead, CefCallback callback) {
            int remaining = found ? body.length - offset : 0;
            if (remaining <= 0) {
                bytesRead.set(0);
                return false;
            }
            int count = Math.min(bytesToRead, remaining);
            System.arraycopy(body, offset, dataOut, 0, count);
            offset += count;
            bytesRead.set(count);
            return true;
        }

        @Override
        public void cancel() {
            body = EMPTY;
            found = false;
            offset = 0;
        }
    }
}
