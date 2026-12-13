package tytoo.grapheneui.api;

import tytoo.grapheneui.api.hud.HidesGameHud;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tytoo.grapheneui.api.config.*;
import tytoo.grapheneui.api.runtime.GrapheneRuntime;
import tytoo.grapheneui.internal.cef.GrapheneCefRuntime;
import tytoo.grapheneui.internal.core.GrapheneCoreServices;
import tytoo.grapheneui.internal.core.GrapheneStartupPolicy;
import tytoo.grapheneui.internal.mc.McClient;
import tytoo.grapheneui.internal.nativeui.GrapheneFrontLitEntityRenderer;
import tytoo.grapheneui.internal.url.GrapheneBundledPages;
import tytoo.grapheneui.internal.url.GrapheneSites;
import tytoo.grapheneui.internal.world.GrapheneWorldSurfaceManager;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * The core class of the Graphene library.
 * Each consumer mod must register once from its {@code onInitializeClient()} entrypoint, either
 * with an anchor class that belongs to the mod or with an explicit Fabric mod id.
 * Graphene closes registration before the first client tick and initializes lazily on first use,
 * or automatically after the Minecraft client startup has finished.
 */
public final class GrapheneCore implements ClientModInitializer {
    public static final String ID = "graphene-ui";
    private static final String ANCHOR_CLASS = "anchorClass";
    private static final Logger LOGGER = LoggerFactory.getLogger(GrapheneCore.class);
    private static final GrapheneCoreServices SERVICES = GrapheneCoreServices.get();
    private static final Map<Class<?>, String> RESOLVED_MOD_IDS_BY_ANCHOR_CLASS = new IdentityHashMap<>();
    private static final Map<String, GrapheneConfig> CONSUMER_CONFIGS = new LinkedHashMap<>();
    private static final Map<String, GrapheneMod> CONSUMERS = new LinkedHashMap<>();
    private static volatile boolean registrationClosed;

    public static synchronized GrapheneHandle register(Class<?> anchorClass) {
        return register(anchorClass, GrapheneConfig.defaults());
    }

    public static synchronized GrapheneHandle register(Class<?> anchorClass, GrapheneConfig config) {
        ensureRegistrationOpen();
        Class<?> validatedAnchorClass = Objects.requireNonNull(anchorClass, ANCHOR_CLASS);
        String modId = resolveModId(validatedAnchorClass);
        GrapheneConfig validatedConfig = Objects.requireNonNull(config, "config");
        return registerConsumer(modId, validatedConfig);
    }

    public static synchronized GrapheneHandle register(String modId) {
        return register(modId, GrapheneConfig.defaults());
    }

    public static synchronized GrapheneHandle register(String modId, GrapheneConfig config) {
        ensureRegistrationOpen();
        String validatedModId = validateRegisteredModId(modId);
        GrapheneConfig validatedConfig = Objects.requireNonNull(config, "config");
        return registerConsumer(validatedModId, validatedConfig);
    }

    public static synchronized GrapheneHandle handle(Class<?> anchorClass) {
        Class<?> validatedAnchorClass = Objects.requireNonNull(anchorClass, ANCHOR_CLASS);
        String modId = resolveModId(validatedAnchorClass);
        GrapheneMod consumer = CONSUMERS.get(modId);
        if (consumer != null) {
            return consumer;
        }

        throw new IllegalStateException(
                "No Graphene consumer registered for anchor class "
                        + validatedAnchorClass.getName()
                        + ". Call GrapheneCore.register(anchorClass, config) or GrapheneCore.register(modId, config)"
                        + " from onInitializeClient() before requesting its handle"
        );
    }

    public static synchronized GrapheneHandle handle(String modId) {
        String normalizedModId = normalizeModId(modId);
        GrapheneMod consumer = CONSUMERS.get(normalizedModId);
        if (consumer != null) {
            return consumer;
        }

        throw new IllegalStateException(
                "No Graphene consumer registered for mod id "
                        + normalizedModId
                        + ". Call GrapheneCore.register(modId, config) from onInitializeClient() before requesting its handle"
        );
    }

    public static synchronized GrapheneGlobalConfig globalConfig() {
        return mergeGlobalConfig();
    }

    public static boolean isInitialized() {
        return SERVICES.runtimeInternal().isInitialized();
    }

    public static void closeOwnedSurfaces(Object owner) {
        Object validatedOwner = Objects.requireNonNull(owner, "owner");
        GrapheneWorldSurfaceManager.closeOwned(validatedOwner);
        SERVICES.surfaceManager().closeOwner(validatedOwner);
    }

    /**
     * Returns the Graphene runtime, starting it first if needed.
     * <p>
     * Off the render thread (and in Fabric client GameTests) this blocks until Graphene is ready, which takes
     * minutes while the CEF natives download on first launch. On the render thread it never blocks: while Graphene
     * is still starting it starts it in the background and throws. Check {@link #isInitialized()} first; browser
     * surfaces and web view widgets already start lazily without blocking.
     *
     * @throws IllegalStateException on the render thread while Graphene is starting or after a failed startup
     */
    public static GrapheneRuntime runtime() {
        GrapheneCefRuntime runtime = SERVICES.runtimeInternal();
        GrapheneGlobalConfig globalConfig;
        Map<String, GrapheneContainerConfig> containerConfigs;
        int consumerCount;
        synchronized (GrapheneCore.class) {
            if (runtime.isInitialized()) {
                return SERVICES.runtime();
            }

            requireConsumers();
            registrationClosed = true;
            if (runtime.hasFailedStartup() && McClient.isOnMainThread()) {
                runtime.initializeAsync(mergeGlobalConfig(), snapshotContainerConfigs());
                throw new IllegalStateException("Graphene failed to start; retrying in the background");
            }

            if (!GrapheneStartupPolicy.awaitsStartupOnCurrentThread()) {
                runtime.initializeAsync(mergeGlobalConfig(), snapshotContainerConfigs());
                throw new IllegalStateException(
                        "Graphene is still starting; check GrapheneCore.isInitialized() before using the runtime on the render thread"
                );
            }

            globalConfig = mergeGlobalConfig();
            containerConfigs = snapshotContainerConfigs();
            consumerCount = CONSUMERS.size();
        }

        runtime.initialize(globalConfig, containerConfigs);
        LOGGER.info("Graphene initialized with {} registered consumer(s)", consumerCount);
        return SERVICES.runtime();
    }

    /**
     * Starts Graphene in the background if it is not running yet and returns without waiting.
     * <p>
     * The returned future completes once Graphene is ready. Calling this after a failed startup starts a new
     * attempt. Never join the future on the render thread: CEF startup needs that thread on some platforms.
     * Client GameTests should wait with {@code context.waitFor(client -> GrapheneCore.isInitialized(), ticks)}.
     *
     * @throws IllegalStateException if no Graphene consumer is registered
     */
    public static CompletableFuture<Void> startup() {
        synchronized (GrapheneCore.class) {
            GrapheneCefRuntime runtime = SERVICES.runtimeInternal();
            if (runtime.isInitialized()) {
                return CompletableFuture.completedFuture(null);
            }

            requireConsumers();
            registrationClosed = true;
            return runtime.initializeAsync(mergeGlobalConfig(), snapshotContainerConfigs());
        }
    }

    private static GrapheneHandle registerConsumer(String modId, GrapheneConfig config) {
        GrapheneMod existingConsumer = CONSUMERS.get(modId);
        if (existingConsumer != null) {
            GrapheneConfig existingConfig = CONSUMER_CONFIGS.get(modId);
            if (!Objects.equals(existingConfig, config)) {
                throw new IllegalStateException(
                        "Graphene consumer "
                                + modId
                                + " is already registered with a different config"
                );
            }

            return existingConsumer;
        }

        if (SERVICES.runtimeInternal().isInitialized()) {
            throw new IllegalStateException(
                    "Graphene runtime is already initialized; register all consumers before Graphene starts"
            );
        }

        List<String> siteOrigins = checkMounts(modId, config.container());
        GrapheneMod consumer = new GrapheneMod(modId, config);
        CONSUMERS.put(modId, consumer);
        CONSUMER_CONFIGS.put(modId, config);
        GrapheneSites.register(siteOrigins);
        LOGGER.info("Registered Graphene consumer {}", modId);
        return consumer;
    }

    private static synchronized void startIfConsumersRegistered() {
        if (registrationClosed) {
            return;
        }

        registrationClosed = true;
        if (CONSUMERS.isEmpty()) {
            LOGGER.info("Graphene is loaded but no consumers are registered; skipping initialization.");
            return;
        }

        SERVICES.runtimeInternal().initializeAsync(mergeGlobalConfig(), snapshotContainerConfigs());
    }

    private static void ensureRegistrationOpen() {
        if (!registrationClosed) {
            return;
        }

        throw new IllegalStateException(
                "Graphene consumer registration is closed; register from onInitializeClient() before the first client tick"
        );
    }

    private static String resolveModId(Class<?> anchorClass) {
        String cachedModId = RESOLVED_MOD_IDS_BY_ANCHOR_CLASS.get(anchorClass);
        if (cachedModId != null) {
            return cachedModId;
        }

        String classFilePath = anchorClass.getName().replace('.', '/') + ".class";
        String resolvedModId = null;

        for (ModContainer modContainer : FabricLoader.getInstance().getAllMods()) {
            if (modContainer.findPath(classFilePath).isPresent()) {
                String candidateModId = normalizeModId(modContainer.getMetadata().getId());
                if (resolvedModId == null) {
                    resolvedModId = candidateModId;
                } else if (!resolvedModId.equals(candidateModId)) {
                    throw new IllegalStateException(
                            "Graphene anchor class "
                                    + anchorClass.getName()
                                    + " resolved to multiple mod containers: "
                                    + resolvedModId
                                    + " and "
                                    + candidateModId
                    );
                }
            }
        }

        if (resolvedModId == null) {
            throw new IllegalArgumentException(
                    "Failed to resolve Graphene consumer mod id for anchor class " + anchorClass.getName()
            );
        }

        RESOLVED_MOD_IDS_BY_ANCHOR_CLASS.put(anchorClass, resolvedModId);
        return resolvedModId;
    }

    private static String validateRegisteredModId(String modId) {
        String validatedModId = normalizeModId(modId);
        if (FabricLoader.getInstance().getModContainer(validatedModId).isEmpty()) {
            throw new IllegalArgumentException(
                    "No loaded Fabric mod with id " + validatedModId + " is available for Graphene registration"
            );
        }

        return validatedModId;
    }

    private static String normalizeModId(String modId) {
        String normalizedModId = Objects.requireNonNull(modId, "modId").trim();
        if (normalizedModId.isBlank()) {
            throw new IllegalArgumentException("modId must not be blank");
        }

        if (!Identifier.isValidNamespace(normalizedModId)) {
            throw new IllegalArgumentException(
                    "modId must be a valid namespace using lowercase letters, digits, '.', '_' or '-'"
            );
        }

        return normalizedModId;
    }

    private static void requireConsumers() {
        if (CONSUMERS.isEmpty()) {
            throw new IllegalStateException(
                    "No Graphene consumer registered. Call GrapheneCore.register(...) before Graphene is used"
            );
        }
    }

    private static Map<String, GrapheneContainerConfig> snapshotContainerConfigs() {
        LinkedHashMap<String, GrapheneContainerConfig> containerConfigs = new LinkedHashMap<>();
        for (Map.Entry<String, GrapheneConfig> consumerConfigEntry : CONSUMER_CONFIGS.entrySet()) {
            String consumerId = consumerConfigEntry.getKey();
            containerConfigs.put(consumerId, withSiteMounts(consumerId, consumerConfigEntry.getValue().container()));
        }

        return Map.copyOf(containerConfigs);
    }

/**
 * Returns the config the runtime sees: the mod's sites joined to its bundled pages, each at its site's origin
 * root. Bundled pages freeze when the runtime starts.
 */
private static GrapheneContainerConfig withSiteMounts(String modId, GrapheneContainerConfig containerConfig) {
    if (containerConfig.sites().isEmpty()) {
        return containerConfig;
    }

    GrapheneContainerConfig.Builder builder = GrapheneContainerConfig.builder();
    containerConfig.http().ifPresentOrElse(builder::http, builder::disableHttp);
    containerConfig.bundledPages().forEach(builder::bundledPages);
    containerConfig.proxiedAssets().forEach((urlPrefix, proxy) ->
            builder.proxiedAssets(urlPrefix, proxy.upstreamBase(), proxy.extensions()));
    containerConfig.sites().forEach((name, jarDirectory) ->
            builder.bundledPages(GrapheneSites.urlPrefix(modId, name), jarDirectory));
    return builder.build();
}

/**
 * Checks a new consumer's mounts against its own and every registered consumer's, and returns its site origins.
 * Fails on a site label that is not a valid DNS label, on a duplicate prefix (bundled, proxied or site), on two
 * sites with one host, and on any other mod's mount on a site's origin.
 */
private static List<String> checkMounts(String modId, GrapheneContainerConfig containerConfig) {
    List<OwnedMount> newMounts = mounts(modId, containerConfig);
    List<OwnedMount> existingMounts = new ArrayList<>();
    for (Map.Entry<String, GrapheneConfig> consumerConfigEntry : CONSUMER_CONFIGS.entrySet()) {
        existingMounts.addAll(mounts(consumerConfigEntry.getKey(), consumerConfigEntry.getValue().container()));
    }

    List<OwnedMount> checked = new ArrayList<>(existingMounts);
    List<String> siteOrigins = new ArrayList<>();
    for (OwnedMount mount : newMounts) {
        for (OwnedMount other : checked) {
            boolean samePrefix = mount.key().equals(other.key());
            boolean siteOriginTaken = mount.origin().equals(other.origin())
                    && (mount.site() || other.site())
                    && (!mount.owner().equals(other.owner()) || mount.site() == other.site());
            if (samePrefix || siteOriginTaken) {
                throw new IllegalStateException(
                        "Graphene consumer " + modId + " " + mount.description() + " collides with "
                                + other.owner() + " " + other.description()
                );
            }
        }

        checked.add(mount);
        if (mount.site()) {
            siteOrigins.add(mount.origin());
        }
    }

    return siteOrigins;
}

private static List<OwnedMount> mounts(String modId, GrapheneContainerConfig containerConfig) {
    List<OwnedMount> mounts = new ArrayList<>();
    for (String urlPrefix : containerConfig.bundledPages().keySet()) {
        mounts.add(new OwnedMount(
                modId,
                GrapheneBundledPages.mountKey(urlPrefix),
                GrapheneBundledPages.mountOrigin(urlPrefix),
                false,
                "bundled pages " + urlPrefix
        ));
    }

    for (String urlPrefix : containerConfig.proxiedAssets().keySet()) {
        mounts.add(new OwnedMount(
                modId,
                GrapheneBundledPages.mountKey(urlPrefix),
                GrapheneBundledPages.mountOrigin(urlPrefix),
                false,
                "proxied assets " + urlPrefix
        ));
    }

    for (String name : containerConfig.sites().keySet()) {
        String urlPrefix = GrapheneSites.urlPrefix(modId, name);
        mounts.add(new OwnedMount(
                modId,
                GrapheneBundledPages.mountKey(urlPrefix),
                GrapheneBundledPages.mountOrigin(urlPrefix),
                true,
                "site " + name + " (" + urlPrefix + ")"
        ));
    }

    return mounts;
}

private static GrapheneGlobalConfig mergeGlobalConfig() {
        GrapheneGlobalConfig.Builder mergedConfigBuilder = GrapheneGlobalConfig.builder();
        OwnedValue<Path> selectedJcefPath = null;
        OwnedValue<GrapheneRemoteDebugConfig> selectedRemoteDebugConfig = null;
        GrapheneFileSystemAccessMode mergedFileSystemAccessMode = GrapheneFileSystemAccessMode.DENY;

        for (Map.Entry<String, GrapheneConfig> consumerConfigEntry : CONSUMER_CONFIGS.entrySet()) {
            String consumerId = consumerConfigEntry.getKey();
            GrapheneGlobalConfig consumerGlobalConfig = consumerConfigEntry.getValue().global();

            selectedJcefPath = mergeOwnedValue(
                    selectedJcefPath,
                    normalizeConfiguredJcefPath(consumerGlobalConfig),
                    consumerId,
                    "jcefDownloadPath"
            );
            mergeExtensionFolders(mergedConfigBuilder, consumerGlobalConfig);
            selectedRemoteDebugConfig = mergeOwnedValue(
                    selectedRemoteDebugConfig,
                    consumerGlobalConfig.remoteDebugging().orElse(null),
                    consumerId,
                    "remote debugging config"
            );
            mergedFileSystemAccessMode = mergeFileSystemAccessMode(
                    mergedFileSystemAccessMode,
                    consumerGlobalConfig.fileSystemAccessMode()
            );
        }

        if (selectedJcefPath != null) {
            mergedConfigBuilder.jcefDownloadPath(selectedJcefPath.value());
        }

        if (selectedRemoteDebugConfig != null) {
            mergedConfigBuilder.remoteDebugging(selectedRemoteDebugConfig.value());
        }

        mergedConfigBuilder.fileSystemAccessMode(mergedFileSystemAccessMode);

        return mergedConfigBuilder.build();
    }

    private static Path normalizeConfiguredJcefPath(GrapheneGlobalConfig consumerGlobalConfig) {
        return consumerGlobalConfig.jcefDownloadPath()
                .map(path -> path.toAbsolutePath().normalize())
                .orElse(null);
    }

    private static void mergeExtensionFolders(
            GrapheneGlobalConfig.Builder mergedConfigBuilder,
            GrapheneGlobalConfig consumerGlobalConfig
    ) {
        for (Path extensionFolder : consumerGlobalConfig.extensionFolders()) {
            mergedConfigBuilder.extensionFolder(extensionFolder);
        }
    }

    private static <T> OwnedValue<T> mergeOwnedValue(
            OwnedValue<T> selectedValue,
            T candidateValue,
            String candidateOwner,
            String settingName
    ) {
        if (candidateValue == null) {
            return selectedValue;
        }

        if (selectedValue == null) {
            return new OwnedValue<>(candidateValue, candidateOwner);
        }

        if (Objects.equals(selectedValue.value(), candidateValue)) {
            return selectedValue;
        }

        throw new IllegalStateException(
                "Conflicting Graphene "
                        + settingName
                        + " between consumers "
                        + selectedValue.owner()
                        + " and "
                        + candidateOwner
        );
    }

    private static GrapheneFileSystemAccessMode mergeFileSystemAccessMode(
            GrapheneFileSystemAccessMode mergedMode,
            GrapheneFileSystemAccessMode candidateMode
    ) {
        if (mergedMode == GrapheneFileSystemAccessMode.ALLOW || candidateMode == GrapheneFileSystemAccessMode.ALLOW) {
            return GrapheneFileSystemAccessMode.ALLOW;
        }

        return GrapheneFileSystemAccessMode.DENY;
    }

    @Override
    public void onInitializeClient() {
        PictureInPictureRendererRegistry.register(context -> new GrapheneFrontLitEntityRenderer(context.bufferSource()));
        hideGameHudUnder();
        ClientLifecycleEvents.CLIENT_STARTED.register(ignoredClient -> startIfConsumersRegistered());
    }

    private static void hideGameHudUnder() {
        for (Identifier element : List.of(VanillaHudElements.CROSSHAIR, VanillaHudElements.HOTBAR,
                VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR,
                VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR,
                VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.HELD_ITEM_TOOLTIP)) {
            HudElementRegistry.replaceElement(element, vanilla -> (graphics, delta) -> {
                if (!(Minecraft.getInstance().screen instanceof HidesGameHud)) vanilla.extractRenderState(graphics, delta);
            });
        }
    }

    private record OwnedValue<T>(T value, String owner) {
    }

    private record OwnedMount(String owner, String key, String origin, boolean site, String description) {
    }
}
