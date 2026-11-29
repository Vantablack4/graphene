package tytoo.grapheneui.internal.cef;

import org.cef.browser.CefBrowser;
import org.cef.callback.CefBeforeDownloadCallback;
import org.cef.callback.CefDownloadItem;
import org.cef.callback.CefDownloadItemCallback;
import org.cef.handler.CefDownloadHandlerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.api.runtime.GrapheneHttpServer;
import tytoo.grapheneui.api.surface.BrowserSurfaceDownloads;
import tytoo.grapheneui.internal.browser.GrapheneBrowserPolicy;
import tytoo.grapheneui.internal.core.GrapheneCoreServices;
import tytoo.grapheneui.internal.url.GrapheneAppUrls;
import tytoo.grapheneui.internal.url.GrapheneOrigins;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

final class GrapheneCefDownloadHandler extends CefDownloadHandlerAdapter {
    private static final Logger LOGGER = LoggerFactory.getLogger(GrapheneCefDownloadHandler.class);
    private static final String FALLBACK_FILENAME = "download";
    static final long MAX_DOWNLOAD_BYTES = 32L * 1024L * 1024L;
    private static final String BLOB_PREFIX = "blob:";
    private static final String OPAQUE_ORIGIN = "null";
    private static final String RESERVED_HOST_SUFFIX = ".invalid";
    private static final Path PRIMARY_DOWNLOAD_DIRECTORY = Path.of(
            System.getProperty("user.home", "."),
            "Downloads",
            GrapheneCore.ID
    );

    private final Object activeDownloadsLock = new Object();
    private final Map<Integer, Path> activeDownloads = new ConcurrentHashMap<>();
    private final Set<Integer> refusedDownloads = ConcurrentHashMap.newKeySet();

    private static String downloadUrl(CefDownloadItem downloadItem) {
        if (downloadItem == null || downloadItem.getURL() == null || downloadItem.getURL().isBlank()) {
            return "unknown";
        }

        return downloadItem.getURL();
    }

    private static String firstNonBlank(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }

        return value;
    }

    private static String sanitizeFileName(String suggestedName) {
        String sanitized = firstNonBlank(suggestedName, FALLBACK_FILENAME)
                .replaceAll("[\\x00-\\x1F<>:\"/\\\\|?*]", "_")
                .replaceAll("[. ]+$", "")
                .trim();

        if (sanitized.isBlank()) {
            return FALLBACK_FILENAME;
        }

        int dotIndex = sanitized.indexOf('.');
        String baseName = dotIndex > 0 ? sanitized.substring(0, dotIndex) : sanitized;
        String normalizedBaseName = baseName.toUpperCase(Locale.ROOT);
        if (
                normalizedBaseName.equals("CON")
                        || normalizedBaseName.equals("PRN")
                        || normalizedBaseName.equals("AUX")
                        || normalizedBaseName.equals("NUL")
                        || normalizedBaseName.matches("COM[1-9]")
                        || normalizedBaseName.matches("LPT[1-9]")
        ) {
            return "_" + sanitized;
        }

        return sanitized;
    }

    private static Path ensureDownloadDirectory() {
        try {
            return Files.createDirectories(PRIMARY_DOWNLOAD_DIRECTORY.toAbsolutePath().normalize());
        } catch (Exception exception) {
            LOGGER.warn("Failed to prepare default download directory {}", PRIMARY_DOWNLOAD_DIRECTORY, exception);
            Path fallbackDirectory = Path.of(System.getProperty("java.io.tmpdir", ".")).toAbsolutePath().normalize();
            try {
                return Files.createDirectories(fallbackDirectory);
            } catch (Exception fallbackException) {
                LOGGER.warn("Failed to prepare fallback download directory {}", fallbackDirectory, fallbackException);
                return fallbackDirectory;
            }
        }
    }

    static Path uniqueDownloadPath(Path downloadDirectory, String fileName, Set<Path> reservedPaths) {
        Objects.requireNonNull(downloadDirectory, "downloadDirectory");
        Objects.requireNonNull(reservedPaths, "reservedPaths");
        String normalizedName = sanitizeFileName(fileName);

        int extensionIndex = normalizedName.lastIndexOf('.');
        String baseName = extensionIndex > 0 ? normalizedName.substring(0, extensionIndex) : normalizedName;
        String extension = extensionIndex > 0 ? normalizedName.substring(extensionIndex) : "";

        Path candidate = downloadDirectory.resolve(normalizedName);
        int suffix = 1;
        while (Files.exists(candidate) || reservedPaths.contains(candidate)) {
            candidate = downloadDirectory.resolve(baseName + " (" + suffix + ")" + extension);
            suffix++;
        }

        return candidate;
    }

    /**
     * Whether a download from {@code url} may start under {@code mode}. Owned origins are the ones only Graphene can
     * answer: {@code app://}, {@code classpath://}, any https host under the reserved {@code .invalid} TLD (bundled
     * pages; nothing else can resolve there) and the local HTTP server. A {@code blob:} URL counts as its inner
     * origin; an opaque inner origin ({@code blob:null/...}, what Linux {@code app://} documents create) counts as the
     * downloading browser's committed main-frame URL.
     */
    static boolean allowsDownload(BrowserSurfaceDownloads mode, String url, String mainFrameUrl, String httpOrigin) {
        return switch (mode) {
            case NONE -> false;
            case ANY -> true;
            case OWNED_ORIGINS -> isOwnedDownloadUrl(url, mainFrameUrl, httpOrigin);
        };
    }

    static boolean isOwnedDownloadUrl(String url, String mainFrameUrl, String httpOrigin) {
        if (url == null) {
            return false;
        }

        String value = url.strip();
        if (value.regionMatches(true, 0, BLOB_PREFIX, 0, BLOB_PREFIX.length())) {
            String inner = value.substring(BLOB_PREFIX.length());
            boolean opaque = inner.regionMatches(true, 0, OPAQUE_ORIGIN, 0, OPAQUE_ORIGIN.length())
                    && (inner.length() == OPAQUE_ORIGIN.length() || inner.charAt(OPAQUE_ORIGIN.length()) == '/');
            if (opaque) {
                return isOwnedOrigin(GrapheneOrigins.of(mainFrameUrl), httpOrigin);
            }

            return isOwnedOrigin(GrapheneOrigins.of(inner), httpOrigin);
        }

        return isOwnedOrigin(GrapheneOrigins.of(value), httpOrigin);
    }

    private static boolean isOwnedOrigin(String origin, String httpOrigin) {
        if (origin == null) {
            return false;
        }

        if (origin.startsWith(GrapheneAppUrls.SCHEME + "://") || origin.equals("classpath://")) {
            return true;
        }

        if (origin.startsWith("https://")) {
            String host = origin.substring("https://".length());
            if (host.indexOf(':') < 0 && host.endsWith(RESERVED_HOST_SUFFIX) && host.length() > RESERVED_HOST_SUFFIX.length()) {
                return true;
            }
        }

        return httpOrigin != null && httpOrigin.equals(origin);
    }

    private static String localHttpOrigin() {
        try {
            GrapheneHttpServer server = GrapheneCoreServices.get().runtime().httpServer();
            return server != null && server.isRunning() ? GrapheneOrigins.of(server.baseUrl()) : null;
        } catch (RuntimeException exception) {
            LOGGER.debug("Could not read the local HTTP server origin", exception);
            return null;
        }
    }

    private static String mainFrameUrl(CefBrowser browser) {
        if (browser == null) {
            return null;
        }

        try {
            return browser.getURL();
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static boolean overCap(long bytes) {
        return bytes > MAX_DOWNLOAD_BYTES;
    }

    private void refuse(CefDownloadItem downloadItem) {
        if (downloadItem != null) {
            refusedDownloads.add(downloadItem.getId());
        }
    }

    @Override
    public boolean onBeforeDownload(
            CefBrowser browser,
            CefDownloadItem downloadItem,
            String suggestedName,
            CefBeforeDownloadCallback callback
    ) {
        if (callback == null) {
            if (LOGGER.isWarnEnabled()) {
                LOGGER.warn("Suppressed download without callback (url={})", downloadUrl(downloadItem));
            }
            return false;
        }

        GrapheneBrowserPolicy policy = GrapheneBrowserPolicy.of(browser);
        BrowserSurfaceDownloads mode = policy.serverBundle() ? BrowserSurfaceDownloads.NONE : policy.downloads();
        String url = downloadItem == null ? null : downloadItem.getURL();
        String pageUrl = mainFrameUrl(browser);
        if (!allowsDownload(mode, url, pageUrl, localHttpOrigin())) {
            // Returning false without continuing cancels the download in windowless (Alloy) browsers;
            // onDownloadUpdated also cancels any download that was never approved here.
            if (LOGGER.isWarnEnabled()) {
                LOGGER.warn("Refused download {} (policy={}, page={})", downloadUrl(downloadItem), mode, pageUrl);
            }
            refuse(downloadItem);
            return false;
        }

        if (downloadItem != null && overCap(downloadItem.getTotalBytes())) {
            refuse(downloadItem);
            if (LOGGER.isWarnEnabled()) {
                LOGGER.warn(
                        "Refused download {}: {} bytes is over the {} byte cap",
                        downloadUrl(downloadItem),
                        downloadItem.getTotalBytes(),
                        MAX_DOWNLOAD_BYTES
                );
            }
            return false;
        }

        Path downloadDirectory = ensureDownloadDirectory();
        String fileName = firstNonBlank(suggestedName, downloadItem == null ? null : downloadItem.getSuggestedFileName());
        Path targetPath;
        synchronized (activeDownloadsLock) {
            Set<Path> reservedPaths = new HashSet<>(activeDownloads.values());
            targetPath = uniqueDownloadPath(downloadDirectory, fileName, reservedPaths).toAbsolutePath().normalize();

            if (downloadItem != null) {
                activeDownloads.put(downloadItem.getId(), targetPath);
            }
        }
        callback.Continue(targetPath.toString(), false);
        if (LOGGER.isInfoEnabled()) {
            LOGGER.info("Starting download {} -> {}", downloadUrl(downloadItem), targetPath);
        }
        return true;
    }

    @Override
    public void onDownloadUpdated(
            CefBrowser ignoredBrowser,
            CefDownloadItem downloadItem,
            CefDownloadItemCallback callback
    ) {
        if (downloadItem == null) {
            return;
        }

        int downloadId = downloadItem.getId();
        if (downloadItem.isInProgress()) {
            boolean refused = refusedDownloads.contains(downloadId);
            boolean tooLarge = overCap(downloadItem.getReceivedBytes()) || overCap(downloadItem.getTotalBytes());
            if ((refused || tooLarge) && callback != null) {
                if (LOGGER.isWarnEnabled()) {
                    LOGGER.warn(
                            "Cancelling download {} ({})",
                            downloadUrl(downloadItem),
                            refused ? "refused by policy" : "passed the " + MAX_DOWNLOAD_BYTES + " byte cap"
                    );
                }
                callback.cancel();
            }
            return;
        }

        refusedDownloads.remove(downloadId);
        Path expectedPath;
        synchronized (activeDownloadsLock) {
            expectedPath = activeDownloads.remove(downloadId);
        }
        String resolvedPath = expectedPath == null ? downloadItem.getFullPath() : expectedPath.toString();
        if (downloadItem.isComplete()) {
            if (LOGGER.isInfoEnabled()) {
                LOGGER.info("Completed download {} -> {}", downloadUrl(downloadItem), resolvedPath);
            }
            return;
        }

        if (downloadItem.isCanceled()) {
            if (LOGGER.isWarnEnabled()) {
                LOGGER.warn("Canceled download {}", downloadUrl(downloadItem));
            }
            return;
        }

        if (LOGGER.isWarnEnabled()) {
            LOGGER.warn("Interrupted download {}", downloadUrl(downloadItem));
        }
    }
}
