package tytoo.grapheneui.internal.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import org.cef.callback.CefQueryCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tytoo.grapheneui.api.bridge.GrapheneBridge;
import tytoo.grapheneui.api.bridge.GrapheneBridgeEventListener;
import tytoo.grapheneui.api.bridge.GrapheneBridgeRequestHandler;
import tytoo.grapheneui.api.bridge.GrapheneBridgeSubscription;
import tytoo.grapheneui.internal.browser.GrapheneBrowser;
import tytoo.grapheneui.internal.browser.GrapheneOpenTrace;
import tytoo.grapheneui.internal.browser.GraphenePageDefaults;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;
import tytoo.grapheneui.internal.mc.McClient;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One surface's bridge. The contract is per committed document: when the main frame commits a page that the caller
 * policy allows, Graphene mints a nonce for that document and sends it the installer. The page announces the nonce,
 * Java confirms it while it is still the active one, and the page locks it. From then on every packet in either
 * direction carries the nonce, and both sides drop packets for any other document.
 */
public final class GrapheneBridgeEndpoint implements GrapheneBridge {
    private static final Logger LOGGER = LoggerFactory.getLogger(GrapheneBridgeEndpoint.class);
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneBridgeEndpoint.class);

    /** Off switch for the verbatim event payload ({@code -Dgraphene.bridge.reencode=true}: parse and write it out again, as before). */
    static final String REENCODE_PROPERTY = "graphene.bridge.reencode";
    private static final String CHANNEL_NAME = "channel";
    private static final String COALESCING_KEY_NAME = "coalescingKey";
    private static final String TIMEOUT_NAME = "timeout";
    private static final String SCRIPT_NAME = "script";
    private static final long INSTALLER_RETRY_NANOS = TimeUnit.MILLISECONDS.toNanos(500);
    private static final long PING_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1);
    private static final long UNRESPONSIVE_AFTER_NANOS = TimeUnit.SECONDS.toNanos(5);
    private static final long HEARTBEAT_GAP_NANOS = TimeUnit.SECONDS.toNanos(2);
    private static final long BOOTSTRAP_TOKEN_LIFETIME_NANOS = TimeUnit.SECONDS.toNanos(30);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Lifecycle NO_LIFECYCLE = new Lifecycle() {
    };

    private final GrapheneBridgeOptions options;
    private final GrapheneBridgeMessageCodec codec;
    private final GrapheneBridgeHandlerRegistry handlers;
    private final GrapheneBridgeOutboundQueue outboundQueue;
    private final GrapheneBridgeRequestLifecycle requestLifecycle;
    private final GrapheneBridgeInboundRouter inboundRouter;
    private final GrapheneBridgeCallerPolicy callerPolicy = new GrapheneBridgeCallerPolicy();
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicLong pingSequence = new AtomicLong();
    private final Object stateLock = new Object();
    private volatile GrapheneBrowser browser;
    private volatile Lifecycle lifecycle = NO_LIFECYCLE;

    // Document state, guarded by stateLock. Written on the CEF thread at commit, read everywhere.
    private long commitGeneration;
    private String activeNonce;
    private String committedPrefix;
    private String lockedNonce;
    private boolean firstLockDone;
    private long lastInstallerNanos;

    // Heartbeat state. The pong arrives on the CEF thread; the rest runs on the render thread.
    private volatile long pingOutstandingSinceNanos;
    private volatile String pingOutstandingId;
    private long lastHeartbeatNanos;
    private long lastPingSentNanos;

    private volatile JsonObject surfaceState;
    private volatile String initPayloadJson;
    private String bootstrapToken;
    private long bootstrapTokenIssuedNanos;

    public GrapheneBridgeEndpoint(GrapheneBrowser browser) {
        this(browser, GrapheneBridgeOptions.defaults());
    }

    GrapheneBridgeEndpoint(GrapheneBrowser browser, GrapheneBridgeOptions options) {
        this(options);
        this.browser = Objects.requireNonNull(browser, "browser");
    }

    GrapheneBridgeEndpoint(GrapheneBridgeOptions options) {
        this.options = Objects.requireNonNull(options, "options");
        this.codec = new GrapheneBridgeMessageCodec(this.options.gson());
        this.handlers = new GrapheneBridgeHandlerRegistry(this.options.diagnostics());
        this.outboundQueue = GrapheneBridgeOutboundQueue.stamped(
                this::dispatchToDom,
                this.options.maxQueuedOutboundMessages(),
                this.options.queueOverflowPolicy(),
                this.options.diagnostics()
        );
        this.requestLifecycle = new GrapheneBridgeRequestLifecycle(codec, outboundQueue);
        this.inboundRouter = new GrapheneBridgeInboundRouter(codec, handlers, requestLifecycle, this::isActiveNonce);

        DEBUG_LOGGER.debug(
                "Created bridge endpoint browserId={} maxQueuedMessages={} overflowPolicy={} defaultTimeoutMs={}",
                browserIdentifier(),
                this.options.maxQueuedOutboundMessages(),
                this.options.queueOverflowPolicy(),
                this.options.defaultRequestTimeout().toMillis()
        );
    }

    static String newNonce() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /**
     * The part of {@code url} that the page's {@code location.href} must start with for a script meant for this
     * document to run: scheme and authority up to the first path slash, or the whole URL without its fragment.
     */
    static String guardPrefix(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }

        int fragment = url.indexOf('#');
        String withoutFragment = fragment >= 0 ? url.substring(0, fragment) : url;
        int schemeEnd = withoutFragment.indexOf("://");
        if (schemeEnd < 0) {
            return withoutFragment;
        }

        int pathStart = withoutFragment.indexOf('/', schemeEnd + 3);
        return pathStart < 0 ? withoutFragment + "/" : withoutFragment.substring(0, pathStart + 1);
    }

    /**
     * Wraps {@code body} so it runs only in a document whose {@code location.href} starts with {@code prefix}. The
     * check reads the location once and compares it character by character without calling any method the page could
     * replace.
     */
    static String guard(String prefix, String body, GrapheneBridgeMessageCodec codec) {
        return "(function () {\n"
                + "var __graphenePrefix = " + codec.quoteJsString(prefix) + ";\n"
                + "var __grapheneHref = location.href;\n"
                + "if (typeof __grapheneHref !== \"string\" || __grapheneHref.length < __graphenePrefix.length) { return; }\n"
                + "for (var __grapheneIndex = 0; __grapheneIndex < __graphenePrefix.length; __grapheneIndex++) {\n"
                + "if (__grapheneHref[__grapheneIndex] !== __graphenePrefix[__grapheneIndex]) { return; }\n"
                + "}\n"
                + body
                + "\n})();";
    }

    private static boolean isBlankDocument(String url) {
        return url == null || url.isBlank() || url.startsWith("about:blank") || url.startsWith("about:srcdoc");
    }

    private static void onMainThread(Runnable task) {
        if (!minecraftAvailable()) {
            task.run();
            return;
        }

        McClient.runOnMainThread(task);
    }

    /**
     * Whether a game client is running. Unit tests have none; there the render-thread work runs inline.
     */
    static boolean minecraftAvailable() {
        try {
            return Minecraft.getInstance() != null;
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    String activeNonce() {
        synchronized (stateLock) {
            return activeNonce;
        }
    }

    // ------------------------------------------------------------------ public bridge API

    @Override
    public boolean isReady() {
        return outboundQueue.isReady() && !closed.get();
    }

    @Override
    public GrapheneBridgeSubscription onReady(Runnable listener) {
        Objects.requireNonNull(listener, "listener");
        ensureOpen();
        return handlers.onReady(listener, isReady());
    }

    @Override
    public GrapheneBridgeSubscription onEvent(String channel, GrapheneBridgeEventListener listener) {
        Objects.requireNonNull(listener, "listener");
        String validatedChannel = validateChannel(channel);
        ensureOpen();
        return handlers.onEvent(validatedChannel, listener);
    }

    @Override
    public GrapheneBridgeSubscription onRequest(String channel, GrapheneBridgeRequestHandler handler) {
        Objects.requireNonNull(handler, "handler");
        String validatedChannel = validateChannel(channel);
        ensureOpen();
        return handlers.onRequest(validatedChannel, handler);
    }

    @Override
    public void emit(String channel, String payloadJson) {
        String validatedChannel = validateChannel(channel);
        String outboundJson = verbatimEvent(validatedChannel, payloadJson, null);
        if (outboundJson == null) {
            JsonElement payload = codec.parsePayloadJson(payloadJson);
            outboundJson = codec.createOutboundPacketJson(GrapheneBridgeProtocol.KIND_EVENT, null, validatedChannel, payload);
        }
        ensureOpen();

        outboundQueue.queueOrDispatch(outboundJson, stampForNewMessage());
        DEBUG_LOGGER.debugIfEnabled(logger -> {
            int payloadSize = payloadJson == null ? 0 : payloadJson.length();
            logger.debug("Queued bridge event channel={} payloadSize={}", validatedChannel, payloadSize);
        });
    }

    @Override
    public void emitLatest(String channel, String coalescingKey, String payloadJson) {
        String validatedChannel = validateChannel(channel);
        String validatedCoalescingKey = validateCoalescingKey(coalescingKey);
        String outboundJson = verbatimEvent(validatedChannel, payloadJson, validatedCoalescingKey);
        if (outboundJson == null) {
            JsonElement payload = codec.parsePayloadJson(payloadJson);
            outboundJson = codec.createOutboundPacketJson(
                    GrapheneBridgeProtocol.KIND_EVENT,
                    null,
                    validatedChannel,
                    payload,
                    validatedCoalescingKey
            );
        }
        ensureOpen();

        outboundQueue.queueLatestOrDispatch(validatedChannel + '\u0000' + validatedCoalescingKey, outboundJson, stampForNewMessage());
        DEBUG_LOGGER.debugIfEnabled(logger -> {
            int payloadSize = payloadJson == null ? 0 : payloadJson.length();
            logger.debug("Queued latest bridge event channel={} key={} payloadSize={}", validatedChannel, validatedCoalescingKey, payloadSize);
        });
    }

    /** The event packet with the payload text as it is, or {@code null} to build it from a parsed tree. */
    private String verbatimEvent(String channel, String payloadJson, String coalescingKey) {
        if (Boolean.getBoolean(REENCODE_PROPERTY)) {
            return null;
        }

        return codec.createOutboundEventJsonVerbatim(GrapheneBridgeProtocol.KIND_EVENT, channel, payloadJson, coalescingKey);
    }

    @Override
    public CompletableFuture<String> request(String channel, String payloadJson) {
        return request(channel, payloadJson, options.defaultRequestTimeout());
    }

    @Override
    public <T> CompletableFuture<T> requestJson(String channel, Object payload, Class<T> responseType) {
        return requestJson(channel, payload, options.defaultRequestTimeout(), responseType);
    }

    @Override
    public CompletableFuture<String> request(String channel, String payloadJson, Duration timeout) {
        String validatedChannel = validateChannel(channel);
        Duration validatedTimeout = validateTimeout(timeout);
        ensureOpen();
        synchronized (stateLock) {
            if (firstLockDone && activeNonce == null) {
                return CompletableFuture.failedFuture(new IllegalStateException("The surface shows no bridge document"));
            }
        }

        DEBUG_LOGGER.debugIfEnabled(logger -> {
            int payloadSize = payloadJson == null ? 0 : payloadJson.length();
            logger.debug("Queued bridge request channel={} timeoutMs={} payloadSize={}", validatedChannel, validatedTimeout.toMillis(), payloadSize);
        });
        return requestLifecycle.request(validatedChannel, payloadJson, validatedTimeout, this::stampForNewMessage);
    }

    public CompletableFuture<String> evaluate(String script, Duration timeout) {
        Objects.requireNonNull(script, SCRIPT_NAME);
        Duration validatedTimeout = validateTimeout(timeout);
        ensureOpen();
        GrapheneBrowser boundBrowser = browser;
        String nonce;
        String prefix;
        long generation;
        synchronized (stateLock) {
            nonce = lockedNonce;
            prefix = committedPrefix;
            generation = commitGeneration;
        }

        if (boundBrowser == null || !isReady() || nonce == null || prefix == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Bridge is not ready"));
        }

        return requestLifecycle.evaluate(
                script,
                validatedTimeout,
                nonce,
                evaluationScript -> sendScript(boundBrowser, guard(prefix, evaluationScript, codec), generation)
        );
    }

    public boolean isClosed() {
        return closed.get();
    }

    /**
     * Whether the page's current document has finished the lock.
     */
    public boolean isLocked() {
        synchronized (stateLock) {
            return lockedNonce != null && lockedNonce.equals(activeNonce);
        }
    }

    /**
     * Whether the main frame shows a document the bridge may talk to (locked or not yet).
     */
    public boolean hasBridgeDocument() {
        synchronized (stateLock) {
            return activeNonce != null;
        }
    }

    public void setLifecycle(Lifecycle lifecycle) {
        this.lifecycle = lifecycle == null ? NO_LIFECYCLE : lifecycle;
    }

    /**
     * Lets pages from the origin of {@code pageUrl} call this bridge. Only URLs that Java loads into the surface are
     * trusted; where the page navigates on its own does not count.
     */
    public void trustPage(String pageUrl) {
        callerPolicy.trust(pageUrl);
    }

    public boolean trusts(String pageUrl) {
        return callerPolicy.decide(true, pageUrl).allowed();
    }

    /**
     * The init payload handed to pages in the bootstrap record ({@code grapheneBridge.init()}), or {@code null}.
     */
    public void setInitPayload(String payloadJson) {
        if (payloadJson == null) {
            initPayloadJson = null;
            return;
        }

        initPayloadJson = codec.toJson(codec.parsePayloadJson(payloadJson));
    }

    // ------------------------------------------------------------------ document lifecycle (CEF thread)

    /**
     * The main frame committed {@code url}. Runs on the CEF UI thread, before anything else hears about the commit.
     */
    public void onMainFrameCommit(String url) {
        if (closed.get() || isBlankDocument(url)) {
            return;
        }

        boolean allowed = callerPolicy.decide(true, url).allowed();
        String nonce = allowed ? newNonce() : null;
        String prefix = guardPrefix(url);
        long generation;
        boolean failPending;
        synchronized (stateLock) {
            commitGeneration++;
            generation = commitGeneration;
            activeNonce = nonce;
            committedPrefix = prefix;
            lockedNonce = null;
            lastInstallerNanos = System.nanoTime();
            failPending = firstLockDone;
        }

        pingOutstandingSinceNanos = 0L;
        pingOutstandingId = null;
        outboundQueue.markNotReady();
        if (failPending) {
            var detached = requestLifecycle.detachAllPending();
            onMainThread(() -> requestLifecycle.failDetached(detached, new IllegalStateException("Bridge page changed before a response was received")));
        }

        GrapheneBrowser boundBrowser = browser;
        GrapheneOpenTrace.mark(boundBrowser, "bridge.commit", allowed ? "allowed" : "refused");
        if (allowed && boundBrowser != null && prefix != null) {
            sendInstaller(boundBrowser, nonce, prefix, generation);
        }

        Lifecycle currentLifecycle = lifecycle;
        onMainThread(() -> {
            if (!closed.get()) {
                currentLifecycle.onCommit(allowed);
            }
        });
        DEBUG_LOGGER.debug("Bridge document committed browserId={} allowed={} url={}", browserIdentifier(), allowed, url);
    }

    /**
     * The main frame finished loading. Runs on the CEF UI thread: sends the installer once more for a document that
     * has not locked yet, and re-applies the surface state to the page.
     */
    public void onMainFrameLoadEnd() {
        if (closed.get()) {
            return;
        }

        GrapheneBrowser boundBrowser = browser;
        if (boundBrowser == null) {
            return;
        }

        String nonce;
        String prefix;
        String locked;
        long generation;
        synchronized (stateLock) {
            nonce = activeNonce;
            prefix = committedPrefix;
            locked = lockedNonce;
            generation = commitGeneration;
            if (nonce != null && locked == null) {
                lastInstallerNanos = System.nanoTime();
            }
        }

        if (prefix == null) {
            return;
        }

        if (nonce != null && locked == null) {
            sendInstaller(boundBrowser, nonce, prefix, generation);
        }

        pushSurfaceStateTo(boundBrowser, nonce, locked, prefix, generation, true);
    }

    /**
     * The page's renderer is gone. Runs on the CEF UI thread.
     */
    public void onRenderProcessTerminated() {
        if (closed.get()) {
            return;
        }

        synchronized (stateLock) {
            commitGeneration++;
            activeNonce = null;
            lockedNonce = null;
            committedPrefix = null;
        }

        pingOutstandingSinceNanos = 0L;
        pingOutstandingId = null;
        outboundQueue.markNotReady();
        var detached = requestLifecycle.detachAllPending();
        Lifecycle currentLifecycle = lifecycle;
        onMainThread(() -> {
            requestLifecycle.failDetached(detached, new IllegalStateException("The page's renderer terminated"));
            if (!closed.get()) {
                currentLifecycle.onCrashed();
            }
        });
        LOGGER.warn("Graphene page renderer terminated browserId={}", browserIdentifier());
    }

    /**
     * Kept for callers from before the per-document contract: a navigation request changes nothing until the main
     * frame commits.
     */
    public void onNavigationRequested() {
        // The commit decides; see onMainFrameCommit.
    }

    /**
     * Called from the render path: sends the installer again to a document that has not locked after half a second,
     * in case the one sent at commit was lost.
     */
    void tryBootstrapFallback() {
        if (closed.get()) {
            return;
        }

        GrapheneBrowser boundBrowser = browser;
        if (boundBrowser == null) {
            return;
        }

        String nonce;
        String prefix;
        long generation;
        long now = System.nanoTime();
        synchronized (stateLock) {
            if (activeNonce == null || lockedNonce != null || committedPrefix == null) {
                return;
            }

            if (now - lastInstallerNanos < INSTALLER_RETRY_NANOS) {
                return;
            }

            lastInstallerNanos = now;
            nonce = activeNonce;
            prefix = committedPrefix;
            generation = commitGeneration;
        }

        sendInstaller(boundBrowser, nonce, prefix, generation);
    }

    // ------------------------------------------------------------------ queries from the page (CEF thread)

    public boolean handleQuery(String requestJson, CefQueryCallback callback, boolean mainFrame, String frameUrl) {
        if (closed.get()) {
            return false;
        }

        GrapheneBridgeCallerPolicy.Decision decision = callerPolicy.decide(mainFrame, frameUrl);
        if (!decision.allowed()) {
            callback.failure(GrapheneBridgeProtocol.REFUSED_CALLER_ERROR_CODE, "Graphene bridge refused the call: " + decision);
            DEBUG_LOGGER.debug("Refused bridge query browserId={} decision={} frameUrl={}", browserIdentifier(), decision, frameUrl);
            return true;
        }

        GrapheneBridgePacket packet = codec.parsePacket(requestJson);
        if (packet == null) {
            return false;
        }

        if (!isActiveNonce(packet.nonce)) {
            callback.failure(GrapheneBridgeProtocol.STALE_DOCUMENT_ERROR_CODE, "Graphene bridge: not the current document");
            DEBUG_LOGGER.debug("Refused bridge packet from another document browserId={} kind={}", browserIdentifier(), packet.kind);
            return true;
        }

        if (GrapheneBridgeProtocol.KIND_READY.equals(packet.kind)) {
            JsonObject confirmation = new JsonObject();
            confirmation.addProperty("confirmed", packet.nonce);
            callback.success(codec.toJson(confirmation));
            return true;
        }

        if (GrapheneBridgeProtocol.KIND_LOCKED.equals(packet.kind)) {
            callback.success(GrapheneBridgeProtocol.EMPTY_RESPONSE_JSON);
            onLocked(packet.nonce);
            return true;
        }

        if (GrapheneBridgeProtocol.KIND_PONG.equals(packet.kind)) {
            callback.success(GrapheneBridgeProtocol.EMPTY_RESPONSE_JSON);
            String outstanding = pingOutstandingId;
            if (outstanding != null && outstanding.equals(packet.id)) {
                pingOutstandingId = null;
                pingOutstandingSinceNanos = 0L;
            }
            return true;
        }

        boolean handled = inboundRouter.route(packet, callback);
        DEBUG_LOGGER.debugIfEnabled(logger -> {
            int requestSize = requestJson == null ? 0 : requestJson.length();
            logger.debug("Bridge endpoint handled query browserId={} requestSize={} handled={}", browserIdentifier(), requestSize, handled);
        });
        return handled;
    }

    public void onQueryCanceled() {
        // no-op
    }

    private void onLocked(String nonce) {
        synchronized (stateLock) {
            if (!nonce.equals(activeNonce)) {
                return;
            }

            lockedNonce = nonce;
        }

        onMainThread(() -> {
            if (closed.get() || !isActiveNonce(nonce)) {
                return;
            }

            GrapheneOpenTrace.mark(browser, "bridge.ready", "");
            synchronized (stateLock) {
                firstLockDone = true;
            }

            GrapheneBrowser boundBrowser = browser;
            JsonObject state = surfaceState;
            if (boundBrowser != null && state != null) {
                dispatchToDom(codec.createStatePacketJson(state, false), nonce);
            }

            outboundQueue.markReadyAndFlush(nonce);
            handlers.notifyReady();
            lifecycle.onLocked();
            DEBUG_LOGGER.debug("Bridge endpoint locked browserId={}", browserIdentifier());
        });
    }

    // ------------------------------------------------------------------ surface state and heartbeat (render thread)

    /**
     * The surface's state ({@code rev}, size, zoom, CSS-pixel mode and environment) changed. Locked documents get it
     * as a packet; a page without a bridge gets only its CSS size, written directly.
     */
    public void updateSurfaceState(JsonObject state) {
        if (state == null) {
            return;
        }

        JsonObject copy = state.deepCopy();
        surfaceState = copy;
        GrapheneBrowser boundBrowser = browser;
        if (closed.get() || boundBrowser == null) {
            return;
        }

        String nonce;
        String locked;
        String prefix;
        long generation;
        synchronized (stateLock) {
            nonce = activeNonce;
            locked = lockedNonce;
            prefix = committedPrefix;
            generation = commitGeneration;
        }

        if (prefix != null) {
            pushSurfaceStateTo(boundBrowser, nonce, locked, prefix, generation, false);
        }
    }

    private void pushSurfaceStateTo(GrapheneBrowser boundBrowser, String nonce, String locked, String prefix, long generation, boolean force) {
        JsonObject state = surfaceState;
        if (state == null) {
            return;
        }

        if (nonce != null) {
            if (locked != null && locked.equals(nonce)) {
                dispatchToDom(codec.createStatePacketJson(state, force), nonce);
            }
            return;
        }

        String literal = GraphenePageDefaults.literalSurfaceScript(state);
        if (literal != null) {
            sendScript(boundBrowser, guard(prefix, literal, codec), generation);
        }
    }

    /**
     * One beat of the page watchdog, called while the surface renders. Pings a locked page about once a second and
     * reports whether the page has left a ping unanswered for five seconds.
     */
    public boolean heartbeat(long nowNanos) {
        if (closed.get()) {
            return false;
        }

        String nonce;
        synchronized (stateLock) {
            nonce = lockedNonce != null && lockedNonce.equals(activeNonce) ? lockedNonce : null;
        }

        if (nonce == null) {
            pingOutstandingSinceNanos = 0L;
            pingOutstandingId = null;
            lastHeartbeatNanos = nowNanos;
            return false;
        }

        if (lastHeartbeatNanos != 0L && nowNanos - lastHeartbeatNanos > HEARTBEAT_GAP_NANOS) {
            // The surface was not drawn for a while (hidden, or the game stalled): start counting afresh.
            pingOutstandingSinceNanos = 0L;
            pingOutstandingId = null;
        }

        lastHeartbeatNanos = nowNanos;
        long outstandingSince = pingOutstandingSinceNanos;
        if (outstandingSince == 0L) {
            if (nowNanos - lastPingSentNanos >= PING_INTERVAL_NANOS) {
                String id = Long.toString(pingSequence.incrementAndGet());
                pingOutstandingId = id;
                pingOutstandingSinceNanos = nowNanos;
                lastPingSentNanos = nowNanos;
                dispatchToDom(codec.createPingJson(id), nonce);
            }
            return false;
        }

        return nowNanos - outstandingSince > UNRESPONSIVE_AFTER_NANOS;
    }

    // ------------------------------------------------------------------ S1 bootstrap

    /**
     * A one-use token for the bootstrap script of a page about to load, or {@code null} when the page gets no bridge.
     */
    public String issueBootstrapToken(String pageUrl) {
        if (closed.get() || !callerPolicy.decide(true, pageUrl).allowed()) {
            return null;
        }

        String token = newNonce();
        synchronized (stateLock) {
            bootstrapToken = token;
            bootstrapTokenIssuedNanos = System.nanoTime();
        }

        return token;
    }

    /**
     * The bootstrap script for {@code token}, once, within thirty seconds of the token being issued.
     */
    public String takeBootstrapScript(String token) {
        if (token == null || closed.get()) {
            return null;
        }

        synchronized (stateLock) {
            if (!token.equals(bootstrapToken) || System.nanoTime() - bootstrapTokenIssuedNanos > BOOTSTRAP_TOKEN_LIFETIME_NANOS) {
                return null;
            }

            bootstrapToken = null;
        }

        JsonObject install = new JsonObject();
        install.add("nonce", com.google.gson.JsonNull.INSTANCE);
        install.addProperty("source", "bootstrap");
        JsonObject state = surfaceState;
        if (state != null) {
            install.add("surface", state);
        }

        String init = initPayloadJson;
        if (init != null) {
            install.add("init", JsonParser.parseString(init));
        }

        return GrapheneBridgeScriptLoader.bundle(codec.toJson(install), GraphenePageDefaults.SURFACE_APPLY_FUNCTION);
    }

    // ------------------------------------------------------------------ teardown

    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }

        synchronized (stateLock) {
            commitGeneration++;
            activeNonce = null;
            lockedNonce = null;
            committedPrefix = null;
        }

        outboundQueue.markNotReady();
        outboundQueue.clear();
        requestLifecycle.failAllForClose();
        handlers.clear();
        DEBUG_LOGGER.debug("Closed bridge endpoint browserId={}", browserIdentifier());
    }

    void bindBrowser(GrapheneBrowser browser) {
        GrapheneBrowser validatedBrowser = Objects.requireNonNull(browser, "browser");
        if (this.browser != null && this.browser != validatedBrowser) {
            throw new IllegalStateException("Bridge endpoint is already bound to another browser");
        }

        this.browser = validatedBrowser;
    }

    // ------------------------------------------------------------------ internals

    boolean isActiveNonce(String nonce) {
        if (nonce == null) {
            return false;
        }

        synchronized (stateLock) {
            return nonce.equals(activeNonce);
        }
    }

    private String stampForNewMessage() {
        synchronized (stateLock) {
            return firstLockDone ? activeNonce : null;
        }
    }

    private void sendInstaller(GrapheneBrowser boundBrowser, String nonce, String prefix, long generation) {
        JsonObject install = new JsonObject();
        install.addProperty("nonce", nonce);
        install.addProperty("source", "installer");
        String script = guard(prefix, GrapheneBridgeScriptLoader.bundle(codec.toJson(install), GraphenePageDefaults.SURFACE_APPLY_FUNCTION), codec);
        GrapheneOpenTrace.mark(boundBrowser, "bridge.inject", prefix);
        sendScript(boundBrowser, script, generation);
    }

    private void dispatchToDom(String outboundPacketJson, String nonce) {
        GrapheneBrowser boundBrowser = browser;
        if (boundBrowser == null || nonce == null) {
            return;
        }

        String prefix;
        long generation;
        synchronized (stateLock) {
            if (!nonce.equals(activeNonce)) {
                return;
            }

            prefix = committedPrefix;
            generation = commitGeneration;
        }

        if (prefix == null) {
            return;
        }

        String body = "var __grapheneReceive = globalThis." + GrapheneBridgeProtocol.RECEIVE_FUNCTION_NAME + ";\n"
                + "if (typeof __grapheneReceive === \"function\") { __grapheneReceive("
                + codec.quoteJsString(nonce) + ", " + codec.quoteJsString(outboundPacketJson) + "); }";
        sendScript(boundBrowser, guard(prefix, body, codec), generation);
    }

    private void sendScript(GrapheneBrowser boundBrowser, String script, long generation) {
        String url;
        synchronized (stateLock) {
            if (generation != commitGeneration) {
                return;
            }

            url = committedPrefix;
        }

        try {
            boundBrowser.executeScript(script, url == null ? "about:blank" : url);
        } catch (RuntimeException exception) {
            DEBUG_LOGGER.debug("Bridge script send failed browserId={} reason={}", browserIdentifier(), exception.getMessage());
        }
    }

    private void ensureOpen() {
        if (closed.get()) {
            throw new IllegalStateException("Bridge is closed");
        }
    }

    private String validateChannel(String channel) {
        Objects.requireNonNull(channel, CHANNEL_NAME);
        if (channel.isBlank()) {
            throw new IllegalArgumentException(CHANNEL_NAME + " must not be blank");
        }

        return channel;
    }

    private String validateCoalescingKey(String coalescingKey) {
        Objects.requireNonNull(coalescingKey, COALESCING_KEY_NAME);
        if (coalescingKey.isBlank()) {
            throw new IllegalArgumentException(COALESCING_KEY_NAME + " must not be blank");
        }

        return coalescingKey;
    }

    private Duration validateTimeout(Duration timeout) {
        Objects.requireNonNull(timeout, TIMEOUT_NAME);
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException(TIMEOUT_NAME + " must be > 0");
        }

        return timeout;
    }

    private int browserIdentifier() {
        GrapheneBrowser boundBrowser = browser;
        if (boundBrowser == null) {
            return -1;
        }

        try {
            return boundBrowser.getIdentifier();
        } catch (RuntimeException ignored) {
            return -1;
        }
    }

    /**
     * What the surface hears about its page's document. Every method runs on the render thread.
     */
    public interface Lifecycle {
        default void onCommit(boolean bridgeAllowed) {
        }

        default void onLocked() {
        }

        default void onCrashed() {
        }
    }
}
