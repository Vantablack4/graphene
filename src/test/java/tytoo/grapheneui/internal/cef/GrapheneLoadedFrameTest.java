package tytoo.grapheneui.internal.cef;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GrapheneLoadedFrameTest {
    private static final String URL = "app://assets/mod_manuscript/web/manuscript/index.html";

    private final List<String> calls = new ArrayList<>();
    private boolean callbackOver;
    private boolean frameLives = true;

    @Test
    void theFrameOfTheCallbackIsNeverTouchedAfterTheCallback() {
        CefFrame loaded = GrapheneLoadedFrame.of(browser(), frame("callback"));
        callbackOver = true;

        assertTrue(loaded.isMain());
        assertEquals("main-1", loaded.getIdentifier());
        assertEquals(URL, loaded.getURL());
        assertEquals("", loaded.getName());
        assertTrue(loaded.isValid());
        loaded.executeJavaScript("rule()", URL, 0);
        loaded.dispose();

        assertEquals(List.of(
                "browser.find main-1", "live.isValid", "live.dispose",
                "browser.find main-1", "live.executeJavaScript", "live.dispose"
        ), calls);
    }

    @Test
    void aFrameThatIsGoneIsNotValidAndRunsNothing() {
        CefFrame loaded = GrapheneLoadedFrame.of(browser(), frame("callback"));
        callbackOver = true;
        frameLives = false;

        assertTrue(loaded.isMain());
        assertFalse(loaded.isValid());
        assertFalse(loaded.isFocused());
        assertNull(loaded.getParent());
        loaded.executeJavaScript("rule()", URL, 0);
        assertTrue(calls.stream().allMatch("browser.find main-1"::equals), calls.toString());
    }

    @Test
    void anEventWithoutFrameStaysWithoutFrame() {
        assertNull(GrapheneLoadedFrame.of(browser(), null));
    }

    private CefBrowser browser() {
        return (CefBrowser) Proxy.newProxyInstance(
                GrapheneLoadedFrameTest.class.getClassLoader(),
                new Class<?>[]{CefBrowser.class},
                (proxy, method, args) -> {
                    assertEquals("getFrameByIdentifier", method.getName());
                    calls.add("browser.find " + args[0]);
                    return frameLives ? frame("live") : null;
                }
        );
    }

    private CefFrame frame(String kind) {
        return (CefFrame) Proxy.newProxyInstance(
                GrapheneLoadedFrameTest.class.getClassLoader(),
                new Class<?>[]{CefFrame.class},
                (proxy, method, args) -> {
                    if (kind.equals("callback")) {
                        assertFalse(callbackOver, method.getName() + " on a frame CEF has freed");
                    } else {
                        calls.add(kind + "." + method.getName());
                    }

                    return switch (method.getName()) {
                        case "isMain", "isValid" -> true;
                        case "isFocused" -> false;
                        case "getIdentifier" -> "main-1";
                        case "getURL" -> URL;
                        case "getName" -> "";
                        default -> null;
                    };
                }
        );
    }
}
