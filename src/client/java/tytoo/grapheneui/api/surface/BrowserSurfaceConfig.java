package tytoo.grapheneui.api.surface;

import org.cef.CefBrowserSettings;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Configuration class for browser surface settings, including frame rate and custom browser settings.
 * Provides a builder for easy configuration and immutability.
 */
public final class BrowserSurfaceConfig {
    private static final int DEFAULT_MAX_FPS = 60;
    private static final boolean DEFAULT_ZOOM_ALLOWED = false;
    private static final boolean DEFAULT_ALT_F4_CLOSE_ALLOWED = false;
    private static final Consumer<CefBrowserSettings> NO_OP_SETTINGS_CUSTOMIZER = ignoredSettings -> {
    };
    private static final BrowserSurfaceConfig DEFAULT = new Builder().build();
    private static final String SETTINGS_CUSTOMIZER = "settingsCustomizer";

    private final Integer windowlessFrameRate;
    private final boolean windowlessFrameRateExplicit;
    private final Boolean textSelectionAllowed;
    private final boolean zoomAllowed;
    private final boolean altF4CloseAllowed;
    private final Consumer<CefBrowserSettings> settingsCustomizer;
    private final BrowserSurfaceFrameScheduling frameScheduling;
    private final boolean performanceMetricsEnabled;
    private final boolean acceleratedPaintPreferred;
    private final double cssPixelsPerSurfacePixel;
    private final boolean dialogsAllowed;
    private final BrowserSurfaceDownloads downloads;
    private final boolean deviceScale;
    private final BrowserSurfaceMedia media;

    private BrowserSurfaceConfig(Builder builder) {
        this.windowlessFrameRate = builder.windowlessFrameRate;
        this.windowlessFrameRateExplicit = builder.windowlessFrameRateExplicit;
        this.textSelectionAllowed = builder.textSelectionAllowed;
        this.zoomAllowed = builder.zoomAllowed;
        this.altF4CloseAllowed = builder.altF4CloseAllowed;
        this.settingsCustomizer = Objects.requireNonNullElse(builder.settingsCustomizer, NO_OP_SETTINGS_CUSTOMIZER);
        this.frameScheduling = Objects.requireNonNull(builder.frameScheduling, "frameScheduling");
        this.performanceMetricsEnabled = builder.performanceMetricsEnabled;
        this.acceleratedPaintPreferred = builder.acceleratedPaintPreferred;
        this.cssPixelsPerSurfacePixel = builder.cssPixelsPerSurfacePixel;
        this.dialogsAllowed = builder.dialogsAllowed;
        this.downloads = Objects.requireNonNull(builder.downloads, "downloads");
        this.deviceScale = builder.deviceScale;
        this.media = builder.media;
    }

    public static BrowserSurfaceConfig defaults() {
        return DEFAULT;
    }

    public static Builder builder() {
        return new Builder();
    }

    private static void validateFrameRate(int maxFps) {
        if (maxFps <= 0) {
            throw new IllegalArgumentException("maxFps must be > 0");
        }
    }

    private static double validateCssPixelRatio(double ratio) {
        if (!Double.isFinite(ratio) || ratio < 0.0) {
            throw new IllegalArgumentException("cssPixelsPerSurfacePixel must be finite and >= 0");
        }

        return ratio;
    }

    /**
     * Returns a builder holding every setting of this config, so a caller can change one setting and keep the rest.
     */
    public Builder toBuilder() {
        Builder builder = new Builder();
        builder.windowlessFrameRate = windowlessFrameRate == null ? DEFAULT_MAX_FPS : windowlessFrameRate;
        builder.windowlessFrameRateExplicit = windowlessFrameRateExplicit;
        builder.textSelectionAllowed = textSelectionAllowed;
        builder.zoomAllowed = zoomAllowed;
        builder.altF4CloseAllowed = altF4CloseAllowed;
        builder.settingsCustomizer = settingsCustomizer;
        builder.frameScheduling = frameScheduling;
        builder.performanceMetricsEnabled = performanceMetricsEnabled;
        builder.acceleratedPaintPreferred = acceleratedPaintPreferred;
        builder.cssPixelsPerSurfacePixel = cssPixelsPerSurfacePixel;
        builder.dialogsAllowed = dialogsAllowed;
        builder.downloads = downloads;
        builder.deviceScale = deviceScale;
        builder.media = media;
        return builder;
    }

    public BrowserSurfaceConfig withMaxFps(int maxFps) {
        return toBuilder().maxFps(maxFps).build();
    }

    public BrowserSurfaceConfig withMaxFpsOverride(int maxFps) {
        validateFrameRate(maxFps);
        Builder builder = toBuilder();
        builder.windowlessFrameRate = maxFps;
        builder.windowlessFrameRateExplicit = true;
        return builder.build();
    }

    public BrowserSurfaceConfig withTextSelectionAllowed(boolean allowed) {
        return toBuilder().allowTextSelection(allowed).build();
    }

    public BrowserSurfaceConfig withZoomAllowed(boolean allowed) {
        return toBuilder().allowZoom(allowed).build();
    }

    public BrowserSurfaceConfig withAltF4CloseAllowed(boolean allowed) {
        return toBuilder().allowAltF4Close(allowed).build();
    }

    public BrowserSurfaceConfig withSettingsCustomizer(Consumer<CefBrowserSettings> settingsCustomizer) {
        return toBuilder().settingsCustomizer(settingsCustomizer).build();
    }

    public BrowserSurfaceConfig withFrameScheduling(BrowserSurfaceFrameScheduling frameScheduling) {
        return toBuilder().frameScheduling(frameScheduling).build();
    }

    public BrowserSurfaceConfig withPerformanceMetrics(boolean enabled) {
        return toBuilder().performanceMetrics(enabled).build();
    }

    public BrowserSurfaceConfig withAcceleratedPaintPreference(boolean preferred) {
        return toBuilder().preferAcceleratedPaint(preferred).build();
    }

    /**
     * Lays the page out in surface pixels instead of browser pixels.
     * <p>
     * When positive, Graphene zooms the page root so one surface pixel spans {@code ratio} CSS pixels while the
     * browser keeps rendering at full window resolution. For a widget sized in Minecraft GUI pixels, {@code 1.0}
     * makes one CSS pixel one GUI pixel and {@code 2.0} matches a 2x pixel-art design grid, so the page follows the
     * player's GUI Scale. Root zoom does not affect media queries or viewport units, so responsive pages should
     * query a full-size container ({@code container-type: size}) and use container units instead. Graphene marks
     * the root with {@code data-graphene-surface}, sets {@code --graphene-surface-width} and
     * {@code --graphene-surface-height}, exposes {@code globalThis.grapheneSurface} and dispatches a
     * {@code graphene:surface} event whenever the surface changes. Zero keeps one CSS pixel per browser pixel.
     * <p>
     * With {@link Builder#deviceScale(boolean)} the same ratio is applied as Chromium's device scale factor instead
     * of a root zoom, so media queries and viewport units see the scaled size too.
     */
    public BrowserSurfaceConfig withCssPixelsPerSurfacePixel(double ratio) {
        return toBuilder().cssPixelsPerSurfacePixel(ratio).build();
    }

    public BrowserSurfaceConfig withDialogsAllowed(boolean allowed) {
        return toBuilder().allowDialogs(allowed).build();
    }

    public BrowserSurfaceConfig withDownloads(BrowserSurfaceDownloads downloads) {
        return toBuilder().downloads(downloads).build();
    }

    public BrowserSurfaceConfig withDeviceScale(boolean enabled) {
        return toBuilder().deviceScale(enabled).build();
    }

    public BrowserSurfaceConfig withMedia(BrowserSurfaceMedia media) {
        return toBuilder().media(media).build();
    }

    /**
     * Whether Graphene leaves text selectable. When the surface never set it, this is {@code false}, which keeps
     * the selection rule older pages rely on. Use {@link #textSelectionSetting()} to tell "not set" from
     * {@code false}.
     */
    public boolean allowsTextSelection() {
        return textSelectionAllowed != null && textSelectionAllowed;
    }

    /**
     * The explicit text selection choice, or empty when the surface never set one. Graphene then injects its
     * selection rule only on legacy pages; pages on a {@code site()} origin, base page screens and server bundles
     * get no rule.
     */
    public Optional<Boolean> textSelectionSetting() {
        return Optional.ofNullable(textSelectionAllowed);
    }

    public boolean allowsZoom() {
        return zoomAllowed;
    }

    public boolean allowsAltF4Close() {
        return altF4CloseAllowed;
    }

    /**
     * Whether the page may open JavaScript dialogs ({@code alert}, {@code confirm}, {@code prompt}) and file
     * pickers. Off by default: dialogs are cancelled and before-unload prompts continue on their own.
     */
    public boolean allowsDialogs() {
        return dialogsAllowed;
    }

    public BrowserSurfaceDownloads downloads() {
        return downloads;
    }

    /**
     * Whether {@link #cssPixelsPerSurfacePixel()} is applied as Chromium's device scale factor instead of a root
     * zoom.
     */
    public boolean usesDeviceScale() {
        return deviceScale;
    }

    /**
     * The media features pinned for this surface, or empty to use {@link BrowserSurfaceMedia#defaults()}.
     * The player's operating system never decides them.
     */
    public Optional<BrowserSurfaceMedia> media() {
        return Optional.ofNullable(media);
    }

    public BrowserSurfaceMedia effectiveMedia() {
        return media == null ? BrowserSurfaceMedia.defaults() : media;
    }

    public BrowserSurfaceFrameScheduling frameScheduling() {
        return frameScheduling;
    }

    public boolean performanceMetricsEnabled() {
        return performanceMetricsEnabled;
    }

    public boolean acceleratedPaintPreferred() {
        return acceleratedPaintPreferred;
    }

    public double cssPixelsPerSurfacePixel() {
        return cssPixelsPerSurfacePixel;
    }

    public boolean usesSurfaceCssPixels() {
        return cssPixelsPerSurfacePixel > 0.0;
    }

    public CefBrowserSettings toCefBrowserSettings() {
        CefBrowserSettings cefBrowserSettings = new CefBrowserSettings();
        if (windowlessFrameRate != null) {
            cefBrowserSettings.windowless_frame_rate = windowlessFrameRate;
        }

        settingsCustomizer.accept(cefBrowserSettings);
        if (cefBrowserSettings.shared_texture_enabled) {
            throw new IllegalArgumentException(BrowserSurfaceAccelerationStatus.SHARED_TEXTURE_UNAVAILABLE_REASON);
        }
        cefBrowserSettings.external_begin_frame_enabled = frameScheduling == BrowserSurfaceFrameScheduling.RENDER_DRIVEN;
        return cefBrowserSettings;
    }

    public static final class Builder {
        private int windowlessFrameRate = DEFAULT_MAX_FPS;
        private boolean windowlessFrameRateExplicit;
        private Boolean textSelectionAllowed;
        private boolean zoomAllowed = DEFAULT_ZOOM_ALLOWED;
        private boolean altF4CloseAllowed = DEFAULT_ALT_F4_CLOSE_ALLOWED;
        private Consumer<CefBrowserSettings> settingsCustomizer = NO_OP_SETTINGS_CUSTOMIZER;
        private BrowserSurfaceFrameScheduling frameScheduling = BrowserSurfaceFrameScheduling.AUTOMATIC;
        private boolean performanceMetricsEnabled;
        private boolean acceleratedPaintPreferred;
        private double cssPixelsPerSurfacePixel;
        private boolean dialogsAllowed;
        private BrowserSurfaceDownloads downloads = BrowserSurfaceDownloads.OWNED_ORIGINS;
        private boolean deviceScale;
        private BrowserSurfaceMedia media;

        private Builder() {
        }

        public Builder maxFps(int maxFps) {
            validateFrameRate(maxFps);
            this.windowlessFrameRate = windowlessFrameRateExplicit
                    ? Math.max(this.windowlessFrameRate, maxFps)
                    : maxFps;
            this.windowlessFrameRateExplicit = true;
            return this;
        }

        public Builder allowTextSelection(boolean allowed) {
            this.textSelectionAllowed = allowed;
            return this;
        }

        public Builder allowZoom(boolean allowed) {
            this.zoomAllowed = allowed;
            return this;
        }

        public Builder allowAltF4Close(boolean allowed) {
            this.altF4CloseAllowed = allowed;
            return this;
        }

        public Builder allowDialogs(boolean allowed) {
            this.dialogsAllowed = allowed;
            return this;
        }

        public Builder downloads(BrowserSurfaceDownloads downloads) {
            this.downloads = Objects.requireNonNull(downloads, "downloads");
            return this;
        }

        public Builder deviceScale(boolean enabled) {
            this.deviceScale = enabled;
            return this;
        }

        public Builder media(BrowserSurfaceMedia media) {
            this.media = Objects.requireNonNull(media, "media");
            return this;
        }

        public Builder settingsCustomizer(Consumer<CefBrowserSettings> settingsCustomizer) {
            this.settingsCustomizer = this.settingsCustomizer.andThen(
                    Objects.requireNonNull(settingsCustomizer, SETTINGS_CUSTOMIZER)
            );
            return this;
        }

        public Builder frameScheduling(BrowserSurfaceFrameScheduling frameScheduling) {
            this.frameScheduling = Objects.requireNonNull(frameScheduling, "frameScheduling");
            return this;
        }

        public Builder performanceMetrics(boolean enabled) {
            this.performanceMetricsEnabled = enabled;
            return this;
        }

        public Builder preferAcceleratedPaint(boolean preferred) {
            this.acceleratedPaintPreferred = preferred;
            return this;
        }

        public Builder cssPixelsPerSurfacePixel(double ratio) {
            this.cssPixelsPerSurfacePixel = validateCssPixelRatio(ratio);
            return this;
        }

        public BrowserSurfaceConfig build() {
            return new BrowserSurfaceConfig(this);
        }
    }
}
