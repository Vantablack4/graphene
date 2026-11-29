package tytoo.grapheneui.api.screen;

/**
 * What a {@link GraphenePageScreen} draws behind its page. There is no default: the background is a look, so every
 * page screen chooses one.
 */
public enum GraphenePageBackground {
    /**
     * The vanilla screen background: the blurred, dimmed world in game, the panorama in the menus.
     */
    VANILLA,
    /**
     * Nothing. Whatever the page leaves transparent shows the world (or the previous frame's contents) unchanged.
     */
    NONE
}
