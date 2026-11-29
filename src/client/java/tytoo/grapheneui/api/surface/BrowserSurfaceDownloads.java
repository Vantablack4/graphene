package tytoo.grapheneui.api.surface;

/**
 * Which downloads a surface's page may start.
 */
public enum BrowserSurfaceDownloads {
    /**
     * Only downloads from origins Graphene serves ({@code app://}, {@code *.graphene.invalid}, the local HTTP
     * server), including {@code blob:} URLs those pages create. Each download is capped at 32 MiB.
     */
    OWNED_ORIGINS,
    /**
     * Downloads from any origin, still capped at 32 MiB.
     */
    ANY,
    /**
     * No downloads.
     */
    NONE
}
