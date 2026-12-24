package tytoo.grapheneui.internal.http;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tytoo.grapheneui.api.config.GrapheneHttpConfig;
import tytoo.grapheneui.internal.cef.GrapheneBridgeBootstrap;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GrapheneHttpServerRuntimeTest {
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(2);
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(REQUEST_TIMEOUT)
            .build();

    @TempDir
    Path tempDir;

    private static TestHttpResponse sendRequest(String method, String url) throws IOException {
        return sendRequest(method, url, Map.of());
    }

    private static TestHttpResponse sendRequest(String method, String url, Map<String, String> headers) throws IOException {
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(URI.create(url))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .timeout(REQUEST_TIMEOUT);
        headers.forEach(requestBuilder::header);
        try {
            HttpResponse<String> response = HTTP_CLIENT.send(
                    requestBuilder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
            );
            return new TestHttpResponse(response.statusCode(), response.body(), response.headers());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while performing HTTP request", exception);
        }
    }

    private static TestHttpResponse sendGet(String url) throws IOException {
        return sendRequest("GET", url);
    }

    private static TestHttpResponse sendPost(String url) throws IOException {
        return sendRequest("POST", url);
    }

    private static TestHttpResponse sendHead(String url) throws IOException {
        return sendRequest("HEAD", url);
    }

    private static boolean tryCreateSymbolicLink(Path linkPath, Path targetPath) {
        try {
            Files.createSymbolicLink(linkPath, targetPath);
            return true;
        } catch (UnsupportedOperationException | SecurityException | IOException ignored) {
            return false;
        }
    }

    @Test
    void servesMountedFileSystemResourceWhenConsumerFileRootConfigured() throws IOException {
        Path scriptPath = tempDir.resolve("web/live.js");
        Files.createDirectories(scriptPath.getParent());
        String scriptBody = "console.log('live reload');";
        Files.writeString(scriptPath, scriptBody, StandardCharsets.UTF_8);

        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir)
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            TestHttpResponse response = sendGet(server.baseUrl() + "/mods/my-mod-id/web/live.js");

            assertEquals(200, response.statusCode());
            assertEquals(scriptBody, response.body());
        }
    }

    @Test
    void putsTheBridgeBeforeThePagesOwnScriptsOnlyForItsBrowser() throws IOException {
        String token = "0123456789abcdef0123456789abcdef";
        String page = "<!doctype html><html><head><title>Sayfa ğüş</title><script>first()</script></head></html>";
        Files.writeString(tempDir.resolve("index.html"), page, StandardCharsets.UTF_8);
        Files.writeString(tempDir.resolve("page.js"), "'<head>'", StandardCharsets.UTF_8);
        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir)
                .spaFallback("/index.html")
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            String root = server.baseUrl() + "/mods/my-mod-id/";
            Map<String, String> asked = Map.of(GrapheneBridgeBootstrap.TOKEN_HEADER, token);
            String expected = page.replace("<head>", "<head><script src=\"/__graphene/bootstrap.js?r=" + token + "\"></script>");
            for (String path : new String[]{"index.html", "index.html?mode=test", "some/route"}) {
                TestHttpResponse response = sendRequest("GET", root + path, asked);
                assertEquals(200, response.statusCode(), path);
                assertEquals(expected, response.body(), path);
                assertEquals("no-store", response.header("Cache-Control"), path);
            }

            TestHttpResponse plain = sendGet(root + "index.html");
            assertEquals(page, plain.body());
            assertEquals("", plain.header("Cache-Control"));
            assertEquals("'<head>'", sendRequest("GET", root + "page.js", asked).body());
            assertEquals(206, sendRequest("GET", root + "index.html",
                    Map.of(GrapheneBridgeBootstrap.TOKEN_HEADER, token, "Range", "bytes=0-8")).statusCode());
            for (String wrong : new String[]{"\"></script><script>x()</script>", token + "0", token.toUpperCase(java.util.Locale.ROOT)}) {
                assertEquals(page, sendRequest("GET", root + "index.html", Map.of(GrapheneBridgeBootstrap.TOKEN_HEADER, wrong)).body(), wrong);
            }
        }
    }

    @Test
    void servesSingleByteRangeForMountedMedia() throws IOException {
        Path videoPath = tempDir.resolve("web/menu.webm");
        Files.createDirectories(videoPath.getParent());
        Files.writeString(videoPath, "0123456789", StandardCharsets.UTF_8);

        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir)
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            TestHttpResponse response = sendRequest(
                    "GET",
                    server.baseUrl() + "/mods/my-mod-id/web/menu.webm",
                    Map.of("Range", "bytes=2-5")
            );

            assertEquals(206, response.statusCode());
            assertEquals("2345", response.body());
            assertEquals("video/webm", response.header("Content-Type"));
            assertEquals("bytes", response.header("Accept-Ranges"));
            assertEquals("bytes 2-5/10", response.header("Content-Range"));
        }
    }

    @Test
    void supportsOpenAndSuffixByteRanges() throws IOException {
        Path videoPath = tempDir.resolve("web/menu.mp4");
        Files.createDirectories(videoPath.getParent());
        Files.writeString(videoPath, "0123456789", StandardCharsets.UTF_8);

        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir)
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            String url = server.baseUrl() + "/mods/my-mod-id/web/menu.mp4";
            TestHttpResponse openRange = sendRequest("GET", url, Map.of("Range", "bytes=7-"));
            TestHttpResponse suffixRange = sendRequest("GET", url, Map.of("Range", "bytes=-3"));

            assertEquals(206, openRange.statusCode());
            assertEquals("789", openRange.body());
            assertEquals(206, suffixRange.statusCode());
            assertEquals("789", suffixRange.body());
        }
    }

    @Test
    void rejectsUnsatisfiableAndMultipleRanges() throws IOException {
        Path videoPath = tempDir.resolve("web/menu.webm");
        Files.createDirectories(videoPath.getParent());
        Files.writeString(videoPath, "0123456789", StandardCharsets.UTF_8);

        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir)
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            String url = server.baseUrl() + "/mods/my-mod-id/web/menu.webm";
            TestHttpResponse beyondEnd = sendRequest("GET", url, Map.of("Range", "bytes=10-12"));
            TestHttpResponse multiple = sendRequest("GET", url, Map.of("Range", "bytes=0-1,4-5"));

            assertEquals(416, beyondEnd.statusCode());
            assertEquals("bytes */10", beyondEnd.header("Content-Range"));
            assertEquals(416, multiple.statusCode());
        }
    }

    @Test
    void mountedFileSystemResourceDoesNotOverrideClasspathAssets() throws IOException {
        Path overridePath = tempDir.resolve("assets/graphene-ui/example.html");
        Files.createDirectories(overridePath.getParent());
        String overrideBody = "<html><body>filesystem override</body></html>";
        Files.writeString(overridePath, overrideBody, StandardCharsets.UTF_8);

        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir)
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            TestHttpResponse response = sendGet(server.baseUrl() + "/assets/graphene-ui/example.html");

            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("<title>Graphene Widget Example</title>"));
        }
    }

    @Test
    void mountedAssetsPathServesMountedFileSystemResourceBeforeSpaFallback() throws IOException {
        Path stylesheetPath = tempDir.resolve("assets/index.css");
        Files.createDirectories(stylesheetPath.getParent());
        String stylesheetBody = "body { color: red; }";
        Files.writeString(stylesheetPath, stylesheetBody, StandardCharsets.UTF_8);

        Path fallbackPath = tempDir.resolve("index.html");
        Files.writeString(fallbackPath, "<html><body>fallback</body></html>", StandardCharsets.UTF_8);

        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir)
                .spaFallback("/index.html")
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            TestHttpResponse response = sendGet(server.baseUrl() + "/mods/my-mod-id/assets/index.css");

            assertEquals(200, response.statusCode());
            assertEquals(stylesheetBody, response.body());
        }
    }

    @Test
    void servesClasspathResourceWhenRequestedFromAssetsRoute() throws IOException {
        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir)
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            TestHttpResponse response = sendGet(server.baseUrl() + "/assets/graphene-ui/example.html");

            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("<title>Graphene Widget Example</title>"));
        }
    }

    @Test
    void servesMountedFileSystemResourceForPostRequests() throws IOException {
        Path htmlPath = tempDir.resolve("submit-target.html");
        Files.createDirectories(htmlPath.getParent());
        String htmlBody = "<html><body>ok</body></html>";
        Files.writeString(htmlPath, htmlBody, StandardCharsets.UTF_8);

        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir)
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            TestHttpResponse response = sendPost(server.baseUrl() + "/mods/my-mod-id/submit-target.html");

            assertEquals(200, response.statusCode());
            assertEquals(htmlBody, response.body());
        }
    }

    @Test
    void servesMountedClasspathResourceFromConsumerNamespaceWhenFileIsMissing() throws IOException {
        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("graphene-ui", config))) {
            TestHttpResponse response = sendGet(server.baseUrl() + "/mods/graphene-ui/example.html");

            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("<title>Graphene Widget Example</title>"));
        }
    }

    @Test
    void isolatesMountedFileRootsPerConsumerMod() throws IOException {
        Path modAPath = tempDir.resolve("mod-a/index.html");
        Files.createDirectories(modAPath.getParent());
        Files.writeString(modAPath, "mod-a", StandardCharsets.UTF_8);

        Path modBPath = tempDir.resolve("mod-b/index.html");
        Files.createDirectories(modBPath.getParent());
        Files.writeString(modBPath, "mod-b", StandardCharsets.UTF_8);

        GrapheneHttpConfig modAConfig = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir.resolve("mod-a"))
                .build();
        GrapheneHttpConfig modBConfig = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir.resolve("mod-b"))
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of(
                "mod-a", modAConfig,
                "mod-b", modBConfig
        ))) {
            TestHttpResponse modAResponse = sendGet(server.baseUrl() + "/mods/mod-a/index.html");
            TestHttpResponse modBResponse = sendGet(server.baseUrl() + "/mods/mod-b/index.html");

            assertEquals(200, modAResponse.statusCode());
            assertEquals("mod-a", modAResponse.body());
            assertEquals(200, modBResponse.statusCode());
            assertEquals("mod-b", modBResponse.body());
        }
    }

    @Test
    void appliesMountedSpaFallbackForPostRequests() throws IOException {
        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .spaFallback("/assets/graphene-ui/example.html")
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            TestHttpResponse response = sendPost(server.baseUrl() + "/mods/my-mod-id/signin");

            assertEquals(200, response.statusCode());
            assertTrue(response.body().contains("<title>Graphene Widget Example</title>"));
        }
    }

    @Test
    void appliesMountedSpaFallbackForHeadRequests() throws IOException {
        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .spaFallback("/assets/graphene-ui/example.html")
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            TestHttpResponse response = sendHead(server.baseUrl() + "/mods/my-mod-id/signin");

            assertEquals(200, response.statusCode());
        }
    }

    @Test
    void rejectsUnsupportedMethods() throws IOException {
        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            TestHttpResponse response = sendRequest("PUT", server.baseUrl() + "/assets/graphene-ui/example.html");

            assertEquals(405, response.statusCode());
            assertEquals("Method Not Allowed", response.body());
        }
    }

    @Test
    void rejectsParentTraversalRequestPaths() throws IOException {
        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(tempDir)
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            TestHttpResponse response = sendGet(server.baseUrl() + "/mods/my-mod-id/%2e%2e/%2e%2e/outside.txt");

            assertEquals(400, response.statusCode());
            assertEquals("Invalid path", response.body());
        }
    }

    @Test
    void doesNotServeSymlinkEscapingMountedFileRoot() throws IOException {
        Path fileRoot = tempDir.resolve("root");
        Files.createDirectories(fileRoot.resolve("web"));

        Path outsideFile = tempDir.resolve("outside.txt");
        Files.writeString(outsideFile, "outside", StandardCharsets.UTF_8);

        Path linkPath = fileRoot.resolve("web/escape.txt");
        boolean symlinkCreated = tryCreateSymbolicLink(linkPath, outsideFile);
        Assumptions.assumeTrue(symlinkCreated, "symbolic links are not available in this environment");

        GrapheneHttpConfig config = GrapheneHttpConfig.builder()
                .randomPortInRange(30_000, 60_000)
                .fileRoot(fileRoot)
                .build();

        try (GrapheneHttpServerRuntime server = GrapheneHttpServerRuntime.start(Map.of("my-mod-id", config))) {
            TestHttpResponse response = sendGet(server.baseUrl() + "/mods/my-mod-id/web/escape.txt");

            assertEquals(404, response.statusCode());
        }
    }

    private record TestHttpResponse(int statusCode, String body, HttpHeaders headers) {
        private String header(String name) {
            return headers.firstValue(name).orElse("");
        }
    }
}
