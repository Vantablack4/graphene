package tytoo.grapheneuitest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import org.cef.CefApp;
import tytoo.grapheneui.api.GrapheneCore;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * With real CEF: only the main frame of the page Java opened may call the bridge. A same-origin iframe, a data: iframe
 * and their window.open popups are refused, and the popups never load into the bridged browser. A page served from
 * the jar on a Graphene-owned origin gets the bridge, reads a proxied catalog and draws a proxied image on a canvas it
 * can export; disallowed proxy paths, types and methods get local errors, and nothing on the origin reaches the network.
 * A page on Graphene's local HTTP server has the bridge before its own first script, every time it opens. A load event
 * tells the client thread which frame loaded, and every page that leaves text selection to Graphene gets its rule.
 */
@SuppressWarnings("UnstableApiUsage")
public final class BridgeCallerClientGameTest implements FabricClientGameTest {
    private static final String CALLERS_PAGE = "web/bridge-callers/index.html";
    private static final int PAGE_TIMEOUT_TICKS = 600;
    private static final int POPUP_SETTLE_TICKS = 60;
    private static final int REFUSED = 403;
    private static final int HTTP_PAGE_OPENS = 5;
    private static final int LOAD_EVENT_OPENS = 5;
    private static final String HAS_SELECTION_RULE = "return !!document.getElementById(\"graphene-default-text-selection\");";

    @Override
    public void runTest(ClientGameTestContext context) {
        context.waitFor(client -> GrapheneCore.isInitialized(), 2400);
        checkFramesAndPopupsAreRefused(context);
        checkLoadEventsKnowTheirFrame(context);
        checkBundledPageKeepsItsOriginAndBridge(context);
        checkHttpServerPageStartsWithTheBridge(context);
    }

    private static void checkHttpServerPageStartsWithTheBridge(ClientGameTestContext context) {
        String pageUrl = GrapheneCore.runtime().httpServer().baseUrl() + "/assets/graphene_gametest/web/http/index.html?mode=test";
        List<String> reports = new ArrayList<>();
        for (int opened = 0; opened < HTTP_PAGE_OPENS; opened++) {
            context.setScreen(() -> new BridgeCallerScreen(pageUrl));
            waitForCall(context, "test:http", "the page on the local HTTP server never reached the bridge");
            reports.add(screen(context).payload("test:http"));
            context.setScreen(() -> null);
            context.waitTicks(5);
        }

        System.out.println("BRIDGE_HTTP " + reports);
        for (String report : reports) {
            JsonObject result = JsonParser.parseString(report).getAsJsonObject();
            check(result.get("head").getAsBoolean(), "the page's first script ran before the bridge was there: " + reports);
            check(result.get("module").getAsBoolean(), "the page's module script ran before the bridge was there: " + reports);
        }
    }

    private static void checkLoadEventsKnowTheirFrame(ClientGameTestContext context) {
        String pageUrl = GrapheneCore.handle(GrapheneGameTestClient.class).appAssets().asset(CALLERS_PAGE);
        List<String> failures = new ArrayList<>();
        for (int opened = 0; opened < LOAD_EVENT_OPENS; opened++) {
            context.setScreen(() -> new BridgeCallerScreen(pageUrl));
            waitForCall(context, "test:report", "the page never reported its frames' results");
            context.waitTicks(POPUP_SETTLE_TICKS);
            List<BridgeCallerScreen.Load> loads = context.computeOnClient(client -> ((BridgeCallerScreen) client.gui.screen()).loads());
            CompletableFuture<String> rule = context.computeOnClient(client -> ((BridgeCallerScreen) client.gui.screen()).evaluate(HAS_SELECTION_RULE));
            context.waitFor(client -> rule.isDone(), PAGE_TIMEOUT_TICKS);
            System.out.println("LOAD_EVENTS rule=" + rule.join() + " " + loads);
            for (String event : List.of("start", "end")) {
                List<BridgeCallerScreen.Load> pages = loads.stream().filter(load -> load.event().equals(event) && load.main()).toList();
                expect(failures, pages.stream().anyMatch(load -> load.valid() && pageUrl.equals(load.url())), "open " + opened + ": no load " + event + " of the page itself in " + loads);
                expect(failures, loads.stream().anyMatch(load -> load.event().equals(event) && !load.main() && load.url().endsWith("/frame.html")), "open " + opened + ": no load " + event + " of its frame in " + loads);
            }
            expect(failures, "true".equals(rule.join()), "open " + opened + ": the page has no text selection rule: " + rule.join());
            context.setScreen(() -> null);
            context.waitTicks(5);
        }

        check(failures.isEmpty(), String.join("\n", failures));
    }

    private static void checkFramesAndPopupsAreRefused(ClientGameTestContext context) {
        String pageUrl = GrapheneCore.handle(GrapheneGameTestClient.class).appAssets().asset(CALLERS_PAGE);
        context.setScreen(() -> new BridgeCallerScreen(pageUrl));
        waitForCall(context, "test:report", "the page never reported its frames' results");
        context.waitTicks(POPUP_SETTLE_TICKS);

        BridgeCallerScreen screen = screen(context);
        JsonObject report = JsonParser.parseString(screen.payload("test:report")).getAsJsonObject();
        for (String frame : new String[]{"same", "foreign"}) {
            JsonObject result = report.getAsJsonObject(frame);
            if (result.get("ok").getAsBoolean() || result.get("code").getAsInt() != REFUSED) {
                throw new AssertionError("The " + frame + " frame's bridge call was not refused: " + result);
            }
        }

        check(screen.calls("test:main") == 1, "the main frame's request reached Java " + screen.calls("test:main") + " times");
        check(screen.calls("test:frame") == 0, "a frame's event reached Java " + screen.calls("test:frame") + " times");
        check(screen.calls("test:popup") == 0, "a popup page called the bridge " + screen.calls("test:popup") + " times");
        check(pageUrl.equals(screen.currentUrl()), "a popup replaced the bridged page: " + screen.currentUrl());
        System.out.println("BRIDGE_CALLERS " + report);
        context.setScreen(() -> null);
        context.waitTicks(20);
    }

    private static void checkBundledPageKeepsItsOriginAndBridge(ClientGameTestContext context) {
        NetworkStandInSchemeHandlerFactory network = new NetworkStandInSchemeHandlerFactory();
        CefApp.getInstance().registerSchemeHandlerFactory("https", NetworkStandInSchemeHandlerFactory.HOST, network);
        String pageUrl = GrapheneGameTestClient.BUNDLED_PAGE_PREFIX + "index.html?mode=test";
        context.setScreen(() -> new BridgeCallerScreen(pageUrl));
        waitForCall(context, "test:bundled", "the page on the owned origin never reached the bridge");

        JsonObject report = JsonParser.parseString(screen(context).payload("test:bundled")).getAsJsonObject();
        List<String> upstream = GrapheneGameTestClient.UPSTREAM.requests();
        System.out.println("BRIDGE_BUNDLED " + report + " upstream=" + upstream + " network=" + network.requestedPaths());
        List<String> failures = new ArrayList<>();
        expect(failures, report.get("origin").getAsString().equals(GrapheneGameTestClient.OWNED_SITE), "the page lost its origin");
        expect(failures, report.get("catalogStatus").getAsInt() == 200, "the proxied catalog did not load");
        expect(failures, "application/json".equals(string(report, "catalogType")), "the proxy forwarded or lost the type: " + string(report, "catalogType"));
        expect(failures, "nosniff".equals(string(report, "catalogNosniff")), "no nosniff on a proxied asset");
        expect(failures, "sandbox".equals(string(report, "catalogCsp")), "no sandbox CSP on a proxied asset");
        expect(
                failures,
                report.has("catalog") && !report.get("catalog").isJsonNull()
                        && report.get("catalog").toString().equals(UpstreamAssetServer.CATALOG_JSON),
                "the catalog body changed"
        );
        expect(failures, report.has("exported") && report.get("exported").getAsBoolean(), "a proxied image tainted the canvas");
        expect(failures, report.has("pixel") && report.get("pixel").toString().equals("[255,0,0,255]"), "the proxied image did not draw");

        expect(failures, "loaded".equals(string(report, "fontStatus")), "a proxied font did not load: " + string(report, "fontError"));
        expect(failures, report.has("fontUsable") && report.get("fontUsable").getAsBoolean(), "a proxied font cannot be used");
        expect(failures, "font/ttf".equals(string(report, "fontType")), "a proxied font had the wrong type: " + string(report, "fontType"));
        expect(failures, "sandbox".equals(string(report, "fontCsp")), "a proxied font came without the sandbox CSP");

        JsonObject statuses = report.getAsJsonObject("statuses");
        for (String refusedLocally : List.of("disallowedExtension", "query", "encodedBackslash", "refusedBundledPath", "outsideMounts")) {
            expect(failures, statuses.get(refusedLocally).getAsInt() == 404, refusedLocally + " was not refused locally");
        }
        expect(failures, statuses.get("upstreamError").getAsInt() == 502, "an upstream error was not a local 502");
        expect(failures, statuses.get("upstreamRedirect").getAsInt() == 502, "an upstream redirect was followed or passed on");
        expect(failures, statuses.get("post").getAsInt() == 405, "a POST was proxied");

        expect(failures, network.requestedPaths().isEmpty(), "a request on the owned origin reached the network: " + network.requestedPaths());
        expect(
                failures,
                upstream.stream().allMatch(request -> request.startsWith("GET ") && !request.contains("?") && !request.contains("cookie=")),
                "the proxy sent something other than a plain GET upstream: " + upstream
        );
        expect(
                failures,
                upstream.stream().noneMatch(request -> request.contains("page.html") || request.contains("a%5C") || request.contains("a\\")),
                "a refused path reached the upstream: " + upstream
        );
        expect(
                failures,
                upstream.contains("GET catalog.json") && upstream.contains("GET pixel.png") && upstream.contains("GET probe.ttf"),
                "the proxy never fetched the catalog, image and font"
        );
        if (!failures.isEmpty()) {
            throw new AssertionError(String.join("; ", failures));
        }

        context.setScreen(() -> null);
        context.waitTicks(20);
    }

    private static String string(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : null;
    }

    private static void waitForCall(ClientGameTestContext context, String channel, String failure) {
        try {
            context.waitFor(client -> client.gui.screen() instanceof BridgeCallerScreen screen && screen.calls(channel) > 0, PAGE_TIMEOUT_TICKS);
        } catch (AssertionError timeout) {
            BridgeCallerScreen screen = screen(context);
            throw new AssertionError(failure + "; url=" + (screen == null ? null : screen.currentUrl()), timeout);
        }
    }

    private static BridgeCallerScreen screen(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.gui.screen() instanceof BridgeCallerScreen screen ? screen : null);
    }

    private static void expect(List<String> failures, boolean condition, String failure) {
        if (!condition) {
            failures.add(failure);
        }
    }

    private static void check(boolean condition, String failure) {
        if (!condition) {
            throw new AssertionError(failure);
        }
    }
}
