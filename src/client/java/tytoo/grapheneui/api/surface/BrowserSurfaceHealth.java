package tytoo.grapheneui.api.surface;

/**
 * What state a surface's page is in, as Graphene sees it from Chromium's side.
 */
public enum BrowserSurfaceHealth {
    /**
     * Graphene is still starting, or the browser has not been created yet.
     */
    STARTING,
    /**
     * A page is loading and has not finished its bridge handshake yet.
     */
    LOADING,
    /**
     * The page is loaded and answering. Also used for pages that never run the bridge, such as a foreign page the
     * surface's page navigated to on its own.
     */
    READY,
    /**
     * The page's renderer process died. {@link BrowserSurface#recoverFromCrash()} reloads it.
     */
    CRASHED,
    /**
     * The page has not answered a heartbeat for five seconds, for example because a script is stuck in a loop.
     */
    UNRESPONSIVE,
    /**
     * The surface could not create its browser, or its page never finished loading within ten seconds.
     */
    FAILED;

    /**
     * Whether Escape should close the screen even when the page would normally handle it.
     */
    public boolean overridesEscape() {
        return this == CRASHED || this == UNRESPONSIVE || this == FAILED;
    }
}
