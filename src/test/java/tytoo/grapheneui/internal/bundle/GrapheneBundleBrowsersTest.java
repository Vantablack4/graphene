package tytoo.grapheneui.internal.bundle;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GrapheneBundleBrowsersTest {
    private static final String META = "<meta property=\"csp-nonce\" content=\"n\">";

    @Test
    void theNonceGoesRightAfterTheHeadTagWhateverStandsBeforeIt() {
        assertEquals(
                "<!-- \u0130K\u0130 --><html><Head>" + META + "<title>x</title>",
                withNonce("<!-- \u0130K\u0130 --><html><Head><title>x</title>")
        );
    }

    @Test
    void aPageWithoutAHeadTagGetsTheNonceAfterItsDoctype() {
        assertEquals("<!DOCTYPE html>" + META + "<header></header>", withNonce("<!DOCTYPE html><header></header>"));
        assertEquals(META + "<p>x</p>", withNonce("<p>x</p>"));
    }

    private static String withNonce(String html) {
        return new String(GrapheneBundleBrowsers.withNonceMeta(html.getBytes(StandardCharsets.UTF_8), "n"), StandardCharsets.UTF_8);
    }
}
