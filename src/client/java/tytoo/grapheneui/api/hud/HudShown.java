package tytoo.grapheneui.api.hud;

import java.util.List;

/**
 * Something of the set on screen, as data.
 *
 * @param owner who drew it
 * @param spot  where it stands; null for something a mod drew at a place of its own
 * @param area  its rectangle in window pixels
 * @param lines what it says
 */
public record HudShown(String owner, HudSpot spot, HudArea area, List<String> lines) {
}
