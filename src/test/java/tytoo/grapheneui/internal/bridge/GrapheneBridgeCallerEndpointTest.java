package tytoo.grapheneui.internal.bridge;

import org.cef.callback.CefQueryCallback;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GrapheneBridgeCallerEndpointTest {
    private static final String PAGE = "app://assets/mod_manuscript/web/manuscript/index.html?mode=editor";
    private static final String CHANNEL = "vb:manuscript:action";
    private static final String REFUSED = "failure 403";
    private static final String STALE = "failure 409";

    private static String saveRequest(String nonce) {
        return "{\"bridge\":\"graphene-ui\",\"version\":2,\"kind\":\"request\",\"nonce\":" + quote(nonce)
                + ",\"id\":\"js-1\",\"channel\":\"vb:manuscript:action\",\"payload\":{\"type\":\"saveBook\"}}";
    }

    private static String saveEvent(String nonce) {
        return "{\"bridge\":\"graphene-ui\",\"version\":2,\"kind\":\"event\",\"nonce\":" + quote(nonce)
                + ",\"channel\":\"vb:manuscript:action\",\"payload\":{\"type\":\"savePage\"}}";
    }

    private static String ready(String nonce) {
        return "{\"bridge\":\"graphene-ui\",\"version\":2,\"kind\":\"ready\",\"nonce\":" + quote(nonce) + "}";
    }

    private static String unknownChannelRequest(String nonce) {
        return "{\"bridge\":\"graphene-ui\",\"version\":2,\"kind\":\"request\",\"nonce\":" + quote(nonce)
                + ",\"id\":\"js-2\",\"channel\":\"vb:unknown\",\"payload\":null}";
    }

    private static String quote(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    @Test
    void ignoresACanceledQueryOfABrowserThatIsGone() {
        assertDoesNotThrow(() -> new GrapheneBridgeRuntime().onQueryCanceled(null));
    }

    @Test
    void aSubframeOfThePageCannotCallTheBridge() {
        GrapheneBridgeEndpoint endpoint = committedEndpoint();
        String nonce = endpoint.activeNonce();
        AtomicInteger handled = new AtomicInteger();
        endpoint.onRequest(CHANNEL, (ignoredChannel, ignoredPayload) -> {
            handled.incrementAndGet();
            return CompletableFuture.completedFuture("{}");
        });
        endpoint.onEvent(CHANNEL, (ignoredChannel, ignoredPayload) -> handled.incrementAndGet());

        for (String message : List.of(saveRequest(nonce), saveEvent(nonce), ready(nonce))) {
            RecordingCallback callback = new RecordingCallback();
            assertTrue(endpoint.handleQuery(message, callback, false, PAGE));
            assertEquals(List.of(REFUSED), callback.results, message);
        }

        assertEquals(0, handled.get());
        assertFalse(endpoint.isReady());
        endpoint.close();
    }

    @Test
    void framesAndPopupsFromAnotherOriginCannotCallTheBridge() {
        GrapheneBridgeEndpoint endpoint = committedEndpoint();
        String nonce = endpoint.activeNonce();
        AtomicInteger handled = new AtomicInteger();
        endpoint.onRequest(CHANNEL, (ignoredChannel, ignoredPayload) -> {
            handled.incrementAndGet();
            return CompletableFuture.completedFuture("{}");
        });

        RecordingCallback subframe = new RecordingCallback();
        endpoint.handleQuery(saveRequest(nonce), subframe, false, "https://evil.example/frame.html");
        RecordingCallback popupInMainFrame = new RecordingCallback();
        endpoint.handleQuery(saveRequest(nonce), popupInMainFrame, true, "https://evil.example/popup.html");
        RecordingCallback blankPopup = new RecordingCallback();
        endpoint.handleQuery(saveRequest(nonce), blankPopup, true, "about:blank");

        assertEquals(List.of(REFUSED), subframe.results);
        assertEquals(List.of(REFUSED), popupInMainFrame.results);
        assertEquals(List.of(REFUSED), blankPopup.results);
        assertEquals(0, handled.get());
        endpoint.close();
    }

    @Test
    void theMainFrameOfTheCommittedDocumentReachesTheRouter() {
        GrapheneBridgeEndpoint endpoint = committedEndpoint();
        RecordingCallback callback = new RecordingCallback();

        assertTrue(endpoint.handleQuery(unknownChannelRequest(endpoint.activeNonce()), callback, true, PAGE));

        assertEquals(1, callback.results.size());
        String result = callback.results.getFirst();
        assertTrue(result.startsWith("success ") && result.contains("handler_not_found"), result);
        endpoint.close();
    }

    @Test
    void packetsWithoutTheDocumentNonceAreRefused() {
        GrapheneBridgeEndpoint endpoint = committedEndpoint();
        String nonce = endpoint.activeNonce();

        RecordingCallback missing = new RecordingCallback();
        endpoint.handleQuery(unknownChannelRequest(null), missing, true, PAGE);
        RecordingCallback forged = new RecordingCallback();
        endpoint.handleQuery(unknownChannelRequest("0123456789abcdef0123456789abcdef"), forged, true, PAGE);

        endpoint.onMainFrameCommit(PAGE);
        RecordingCallback previousDocument = new RecordingCallback();
        endpoint.handleQuery(unknownChannelRequest(nonce), previousDocument, true, PAGE);

        assertEquals(List.of(STALE), missing.results);
        assertEquals(List.of(STALE), forged.results);
        assertEquals(List.of(STALE), previousDocument.results);
        assertNotEquals(nonce, endpoint.activeNonce());
        endpoint.close();
    }

    @Test
    void readyIsConfirmedOnlyForTheActiveNonce() {
        GrapheneBridgeEndpoint endpoint = committedEndpoint();
        String nonce = endpoint.activeNonce();

        RecordingCallback confirmed = new RecordingCallback();
        endpoint.handleQuery(ready(nonce), confirmed, true, PAGE);

        assertEquals(List.of("success {\"confirmed\":\"" + nonce + "\"}"), confirmed.results);
        assertFalse(endpoint.isLocked(), "ready alone must not lock the document");
        endpoint.close();
    }

    @Test
    void aRefusedCommitLeavesNoBridgeDocument() {
        GrapheneBridgeEndpoint endpoint = committedEndpoint();
        assertNotNull(endpoint.activeNonce());

        endpoint.onMainFrameCommit("https://elsewhere.example/page.html");

        assertNull(endpoint.activeNonce());
        assertFalse(endpoint.hasBridgeDocument());
        endpoint.close();
    }

    @Test
    void guardPrefixKeepsSchemeAndAuthority() {
        assertEquals("app://assets/", GrapheneBridgeEndpoint.guardPrefix(PAGE));
        assertEquals("https://mod-site.graphene.invalid/", GrapheneBridgeEndpoint.guardPrefix("https://mod-site.graphene.invalid/index.html#top"));
        assertEquals("https://mod-site.graphene.invalid/", GrapheneBridgeEndpoint.guardPrefix("https://mod-site.graphene.invalid"));
        assertEquals("data:text/html,hi", GrapheneBridgeEndpoint.guardPrefix("data:text/html,hi#x"));
    }

    private static GrapheneBridgeEndpoint committedEndpoint() {
        GrapheneBridgeEndpoint endpoint = new GrapheneBridgeRuntime().createEndpoint();
        endpoint.trustPage(PAGE);
        endpoint.onMainFrameCommit(PAGE);
        return endpoint;
    }

    private static final class RecordingCallback implements CefQueryCallback {
        private final List<String> results = new ArrayList<>();

        @Override
        public void success(String response) {
            results.add("success " + response);
        }

        @Override
        public void failure(int errorCode, String errorMessage) {
            results.add("failure " + errorCode);
        }
    }
}
