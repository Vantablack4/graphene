package tytoo.grapheneui.internal.cef;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GrapheneBridgeBootstrapTest {
    /** Lower-casing a capital dotted I makes two characters of it, so positions in a lower-cased copy are not the page's. */
    @Test
    void theScriptGoesRightAfterTheHeadTagWhateverStandsBeforeIt() {
        assertEquals(
                "<!doctype html><!-- \u0130K\u0130 --><html><HEAD lang=\"tr\">[S]<meta charset=\"utf-8\">",
                splice("<!doctype html><!-- \u0130K\u0130 --><html><HEAD lang=\"tr\"><meta charset=\"utf-8\">")
        );
    }

    @Test
    void aPageWithoutAHeadTagGetsTheScriptAfterItsHtmlTag() {
        assertEquals("<html>[S]<header>\u0130</header>", splice("<html><header>\u0130</header>"));
        assertEquals("<header></header>", splice("<header></header>"));
    }

    private static String splice(String html) {
        return new String(GrapheneBridgeBootstrap.splice(html.getBytes(StandardCharsets.UTF_8), "[S]"), StandardCharsets.UTF_8);
    }
}
