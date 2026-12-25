package tytoo.grapheneui.internal.cef;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import io.github.trethore.jcefgithub.CefAppBuilder;
import io.github.trethore.jcefgithub.EnumPlatform;
import io.github.trethore.jcefgithub.UnsupportedPlatformException;
import org.cef.CefSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tytoo.grapheneui.api.config.GrapheneGlobalConfig;
import tytoo.grapheneui.api.config.GrapheneRemoteDebugConfig;
import tytoo.grapheneui.internal.core.GrapheneStartupPolicy;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;
import tytoo.grapheneui.internal.platform.GraphenePlatform;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

public final class GrapheneCefInstaller {
    private static final Logger LOGGER = LoggerFactory.getLogger(GrapheneCefInstaller.class);
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(GrapheneCefInstaller.class);
    private static final Gson GSON = new Gson();
    private static final String JCEFGITHUB_BUILD_META_RESOURCE_PATH = "/jcefgithub_build_meta.json";
    private static final String JCEFGITHUB_VERSION_FIELD = "version";
    private static final String ALLOW_UNSAFE_SOFTWARE_WEBGL_PROPERTY =
            "graphene.cef.allowUnsafeSoftwareWebGl";
    static final String INSTALL_DIR_PROPERTY = "graphene.cef.installDir";
    private static final List<String> DISABLED_CHROME_FEATURES = List.of(
            "AutofillServerCommunication",
            "BackForwardCache",
            "MediaRouter",
            "OptimizationHints",
            "OptimizationTargetPrediction"
    );
    private static final List<String> BACKGROUND_SERVICE_ARGS = List.of(
            "--disable-background-networking",
            "--disable-component-update",
            "--disable-default-apps",
            "--disable-domain-reliability",
            "--disable-sync",
            "--metrics-recording-only",
            "--no-default-browser-check",
            "--no-first-run",
            "--no-pings",
            "--disable-features=" + String.join(",", DISABLED_CHROME_FEATURES)
    );
    // Pages are composited over the game, so subpixel (LCD) antialiasing only adds colour
    // fringes to pixel fonts; grayscale antialiasing keeps glyph edges neutral.
    private static final List<String> RENDERING_ARGS = List.of(
            "--disable-lcd-text"
    );

    private GrapheneCefInstaller() {
    }

    public static CefAppBuilder createBuilder(GrapheneGlobalConfig config) {
        GrapheneGlobalConfig validatedConfig = Objects.requireNonNull(config, "config");
        Path installPath = resolveInstallPath(validatedConfig);
        Path runPath = resolveRunPath(validatedConfig);
        File installDir = installPath.toFile();

        CefAppBuilder cefAppBuilder = new CefAppBuilder();
        cefAppBuilder.setInstallDir(installDir);
        configureRuntimePaths(cefAppBuilder, installDir);
        configureExtensionLoading(cefAppBuilder, validatedConfig);
        configureRemoteDebugging(cefAppBuilder, validatedConfig);
        configurePlatformCompatibility(cefAppBuilder);
        cefAppBuilder.addJcefArgs(BACKGROUND_SERVICE_ARGS.toArray(String[]::new));
        cefAppBuilder.addJcefArgs(RENDERING_ARGS.toArray(String[]::new));

        try {
            Path cacheDirectory = Files.createDirectories(runPath.resolve("cache"));
            GrapheneCefComponentCache.prune(cacheDirectory);
            String cachePath = cacheDirectory.toAbsolutePath().toString();
            cefAppBuilder.getCefSettings().cache_path = cachePath;
            cefAppBuilder.getCefSettings().root_cache_path = cachePath;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to create Graphene CEF cache directory", exception);
        }

        cefAppBuilder.getCefSettings().log_file = runPath.resolve("logs.txt").toAbsolutePath().toString();
        cefAppBuilder.getCefSettings().log_severity = CefSettings.LogSeverity.LOGSEVERITY_WARNING;
        cefAppBuilder.getCefSettings().windowless_rendering_enabled = true;

        DEBUG_LOGGER.debug(
                "Configured CEF installDir={} cachePath={} logFile={} remoteDebugPort={}",
                installDir.getAbsolutePath(),
                cefAppBuilder.getCefSettings().cache_path,
                cefAppBuilder.getCefSettings().log_file,
                cefAppBuilder.getCefSettings().remote_debugging_port
        );

        return cefAppBuilder;
    }

    public static String currentPlatformIdentifier() {
        return resolvePlatformIdentifier();
    }

    /** Where the browser's program files are; {@link #resolveRunPath} is where one game keeps its cache and log. */
    static Path resolveInstallPath(GrapheneGlobalConfig config) {
        return versionedPath(sharedBase().orElseGet(config::resolvedJcefDownloadPath));
    }

    static Path resolveRunPath(GrapheneGlobalConfig config) {
        return versionedPath(config.resolvedJcefDownloadPath());
    }

    /** True when other games may use the same program files, so that only one of them may install. */
    static boolean sharesInstallPath() {
        return sharedBase().isPresent();
    }

    private static Optional<Path> sharedBase() {
        return sharedBase(
                System.getProperty(INSTALL_DIR_PROPERTY),
                GrapheneStartupPolicy.isClientGameTest(),
                Path.of(System.getProperty("user.home"))
        );
    }

    /**
     * Every client GameTest run has a run folder of its own, and each used to download and unpack its own 350 MB
     * browser. They share one per user now. Players' games keep theirs in the game folder.
     */
    static Optional<Path> sharedBase(String configured, boolean clientGameTest, Path home) {
        if (configured != null && !configured.isBlank()) {
            return Optional.of(Path.of(configured));
        }
        if (!clientGameTest) {
            return Optional.empty();
        }

        Path shared = home.resolve(".cache").resolve("graphene-cef");
        try {
            Files.createDirectories(shared);
        } catch (IOException exception) {
            LOGGER.warn("Cannot share the browser between test games in {}; this run gets its own", shared, exception);
            return Optional.empty();
        }
        return Files.isWritable(shared) ? Optional.of(shared) : Optional.empty();
    }

    private static Path versionedPath(Path base) {
        Path basePath = base.toAbsolutePath().normalize();
        String jcefMavenVersion = resolveJcefMavenVersion();
        String platformIdentifier = resolvePlatformIdentifier();
        return basePath.resolve(jcefMavenVersion).resolve(platformIdentifier).normalize();
    }

    static String resolveJcefMavenVersion() {
        try {
            return readJcefMavenVersion();
        } catch (IOException | JsonParseException exception) {
            return resolveFallbackJcefMavenVersion(exception);
        }
    }

    private static String readJcefMavenVersion() throws IOException {
        try (InputStream in = GrapheneCefInstaller.class.getResourceAsStream(JCEFGITHUB_BUILD_META_RESOURCE_PATH)) {
            if (in == null) {
                throw new IOException(JCEFGITHUB_BUILD_META_RESOURCE_PATH + " is missing from the classpath");
            }

            JsonObject metadata = GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
            return requireJcefMavenVersion(metadata);
        }
    }

    private static String requireJcefMavenVersion(JsonObject metadata) throws IOException {
        if (metadata == null || !metadata.has(JCEFGITHUB_VERSION_FIELD)) {
            throw new IOException("Missing version field in " + JCEFGITHUB_BUILD_META_RESOURCE_PATH);
        }

        String version = metadata.get(JCEFGITHUB_VERSION_FIELD).getAsString();
        if (version == null || version.isBlank()) {
            throw new IOException("Blank version field in " + JCEFGITHUB_BUILD_META_RESOURCE_PATH);
        }

        return version;
    }

    private static String resolveFallbackJcefMavenVersion(Exception exception) {
        String implementationVersion = CefAppBuilder.class.getPackage().getImplementationVersion();
        if (implementationVersion == null || implementationVersion.isBlank()) {
            throw new IllegalStateException("Failed to resolve jcefgithub Maven version", exception);
        }

        LOGGER.warn(
                "Failed to resolve jcefgithub Maven version from {}, falling back to implementation version {}",
                JCEFGITHUB_BUILD_META_RESOURCE_PATH,
                implementationVersion,
                exception
        );
        return implementationVersion;
    }

    private static String resolvePlatformIdentifier() {
        try {
            return EnumPlatform.getCurrentPlatform().getIdentifier();
        } catch (UnsupportedPlatformException exception) {
            throw new IllegalStateException("Failed to resolve current jcefgithub platform", exception);
        }
    }

    private static void configureRuntimePaths(CefAppBuilder cefAppBuilder, File installDir) {
        String installPath = installDir.getAbsolutePath();

        if (GraphenePlatform.isMac()) {
            return;
        }

        cefAppBuilder.getCefSettings().resources_dir_path = installPath;
        cefAppBuilder.getCefSettings().locales_dir_path = installPath + File.separator + "locales";

        if (!GraphenePlatform.isLinux()) {
            return;
        }

        cefAppBuilder.getCefSettings().browser_subprocess_path = installPath + File.separator + "jcef_helper";
    }

    private static void configureExtensionLoading(CefAppBuilder cefAppBuilder, GrapheneGlobalConfig config) {
        List<Path> configuredExtensionFolders = config.extensionFolders();
        if (configuredExtensionFolders.isEmpty()) {
            cefAppBuilder.addJcefArgs("--disable-extensions");
            return;
        }

        LinkedHashSet<Path> extensionDirectories = new LinkedHashSet<>();
        for (Path extensionFolder : configuredExtensionFolders) {
            Path normalizedExtensionFolder = extensionFolder.toAbsolutePath().normalize();
            extensionDirectories.addAll(collectExtensionDirectories(normalizedExtensionFolder));
        }

        if (extensionDirectories.isEmpty()) {
            LOGGER.warn("No unpacked extensions found in configured extension folders {}, disabling extensions", configuredExtensionFolders);
            cefAppBuilder.addJcefArgs("--disable-extensions");
            return;
        }

        String extensionPaths = toExtensionArgument(extensionDirectories.stream().toList());
        cefAppBuilder.addJcefArgs("--disable-extensions-except=" + extensionPaths);
        cefAppBuilder.addJcefArgs("--load-extension=" + extensionPaths);
        LOGGER.info(
                "Configured {} unpacked extension(s) from {} extension folder(s)",
                extensionDirectories.size(),
                configuredExtensionFolders.size()
        );
    }

    private static void configureRemoteDebugging(CefAppBuilder cefAppBuilder, GrapheneGlobalConfig config) {
        GrapheneRemoteDebugConfig remoteDebugConfig = config.remoteDebugging().orElse(GrapheneRemoteDebugConfig.disabled());
        if (!remoteDebugConfig.enabled()) {
            cefAppBuilder.getCefSettings().remote_debugging_port = 0;
            return;
        }

        cefAppBuilder.getCefSettings().remote_debugging_port = remoteDebugConfig.fixedPort().orElseGet(GrapheneCefInstaller::findRandomPort);
        remoteDebugConfig.allowedOrigins().ifPresent(origins -> cefAppBuilder.addJcefArgs("--remote-allow-origins=" + origins));
    }

    private static List<Path> collectExtensionDirectories(Path extensionFolder) {
        if (!Files.exists(extensionFolder)) {
            LOGGER.warn("Extension folder {} does not exist", extensionFolder);
            return List.of();
        }

        if (!Files.isDirectory(extensionFolder)) {
            LOGGER.warn("Extension folder {} is not a directory", extensionFolder);
            return List.of();
        }

        if (hasManifest(extensionFolder)) {
            return List.of(extensionFolder);
        }

        try (Stream<Path> children = Files.list(extensionFolder)) {
            return children
                    .filter(Files::isDirectory)
                    .filter(GrapheneCefInstaller::hasManifest)
                    .sorted()
                    .toList();
        } catch (IOException exception) {
            LOGGER.warn("Failed to list extension folder {}", extensionFolder, exception);
            return List.of();
        }
    }

    private static boolean hasManifest(Path extensionDirectory) {
        return Files.isRegularFile(extensionDirectory.resolve("manifest.json"));
    }

    private static String toExtensionArgument(List<Path> extensionDirectories) {
        List<String> absolutePaths = extensionDirectories.stream()
                .map(path -> path.toAbsolutePath().normalize().toString())
                .toList();
        return String.join(",", absolutePaths);
    }

    private static void configurePlatformCompatibility(CefAppBuilder cefAppBuilder) {
        List<String> compatibilityArgs = platformCompatibilityArgs(
                GraphenePlatform.isMac(),
                GraphenePlatform.isLinux(),
                GraphenePlatform.isWaylandSession(),
                Boolean.getBoolean(ALLOW_UNSAFE_SOFTWARE_WEBGL_PROPERTY)
        );
        if (!compatibilityArgs.isEmpty()) {
            cefAppBuilder.addJcefArgs(compatibilityArgs.toArray(String[]::new));
        }

        if (GraphenePlatform.isLinux() && GraphenePlatform.isWaylandSession()) {
            LOGGER.info("Detected Wayland session, forcing CEF to X11 compatibility mode");
        }
    }

    static List<String> platformCompatibilityArgs(boolean mac, boolean linux, boolean waylandSession) {
        return platformCompatibilityArgs(mac, linux, waylandSession, false);
    }

    static List<String> platformCompatibilityArgs(
            boolean mac,
            boolean linux,
            boolean waylandSession,
            boolean allowUnsafeSoftwareWebGl
    ) {
        if (mac) {
            return List.of("--in-process-gpu");
        }

        if (!linux) {
            return List.of();
        }

        List<String> args = new ArrayList<>(List.of(
                "--no-sandbox",
                "--password-store=basic"
        ));

        if (waylandSession) {
            args.add("--ozone-platform=x11");
        }
        if (allowUnsafeSoftwareWebGl) {
            args.add("--use-gl=angle");
            args.add("--use-angle=swiftshader-webgl");
            args.add("--enable-unsafe-swiftshader");
        }

        return args;
    }

    static List<String> backgroundServiceArgs() {
        return BACKGROUND_SERVICE_ARGS;
    }

    private static int findRandomPort() {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            return serverSocket.getLocalPort();
        } catch (IOException ignored) {
            return 9222;
        }
    }
}
