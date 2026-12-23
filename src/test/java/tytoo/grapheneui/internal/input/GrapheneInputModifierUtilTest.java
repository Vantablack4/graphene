package tytoo.grapheneui.internal.input;

import com.mojang.blaze3d.platform.InputConstants;
import org.cef.misc.EventFlags;
import org.junit.jupiter.api.Test;
import org.lwjgl.sdl.SDLKeycode;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GrapheneInputModifierUtilTest {
    /** AltGr+Q ("@" on Turkish Q): Windows holds Ctrl down with the right Alt, and pages have always seen both. */
    @Test
    void altGrIsControlAndAlt() {
        int modifiers = GrapheneInputModifierUtil.withSystemControl(SDLKeycode.SDL_KMOD_RALT, () -> true);

        assertEquals(
                EventFlags.EVENTFLAG_CONTROL_DOWN | EventFlags.EVENTFLAG_ALT_DOWN,
                GrapheneInputModifierUtil.toCefCommonModifiers(modifiers)
        );
    }

    @Test
    void rightAltOnALayoutWithoutAltGrIsAlt() {
        assertEquals(
                SDLKeycode.SDL_KMOD_RALT,
                GrapheneInputModifierUtil.withSystemControl(SDLKeycode.SDL_KMOD_RALT, () -> false)
        );
    }

    @Test
    void leftAltNeverGainsControl() {
        assertEquals(
                SDLKeycode.SDL_KMOD_LALT,
                GrapheneInputModifierUtil.withSystemControl(SDLKeycode.SDL_KMOD_LALT, () -> true)
        );
    }

    @Test
    void eitherSideOfAModifierCounts() {
        for (int control : new int[]{SDLKeycode.SDL_KMOD_LCTRL, SDLKeycode.SDL_KMOD_RCTRL}) {
            assertEquals(EventFlags.EVENTFLAG_CONTROL_DOWN, GrapheneInputModifierUtil.toCefCommonModifiers(control));
        }
        for (int shift : new int[]{SDLKeycode.SDL_KMOD_LSHIFT, SDLKeycode.SDL_KMOD_RSHIFT}) {
            assertEquals(EventFlags.EVENTFLAG_SHIFT_DOWN, GrapheneInputModifierUtil.toCefCommonModifiers(shift));
        }
        assertEquals(EventFlags.EVENTFLAG_ALT_DOWN, GrapheneInputModifierUtil.toCefCommonModifiers(InputConstants.MOD_ALT));
        assertEquals(EventFlags.EVENTFLAG_COMMAND_DOWN, GrapheneInputModifierUtil.toCefCommonModifiers(InputConstants.MOD_SUPER));
    }
}
