package tytoo.grapheneui.internal.input.keyboard;

import com.mojang.blaze3d.platform.InputConstants;
import org.cef.input.CefKeyEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.lwjgl.sdl.SDLScancode;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GrapheneNumpadTest {
    /** The decimal key types a comma on a Turkish or German layout, and only the system knows that. */
    @Test
    void aNumpadKeyTypesOnlyTheCharacterTheSystemSends() {
        GrapheneKeyboardInputBridge bridge = new GrapheneKeyboardInputBridge();
        List<CefKeyEvent> events = new ArrayList<>();

        bridge.keyEventByKeyCode(events::add, SDLScancode.SDL_SCANCODE_KP_PERIOD, 0, InputConstants.MOD_NUM_LOCK, true);
        bridge.keyTyped(events::add, ',', 0);
        bridge.keyEventByKeyCode(events::add, SDLScancode.SDL_SCANCODE_KP_5, 0, InputConstants.MOD_NUM_LOCK, true);
        bridge.keyTyped(events::add, '5', 0);

        List<Character> typed = events.stream()
                .filter(event -> event.type == CefKeyEvent.KEYEVENT_CHAR)
                .map(event -> event.character)
                .toList();
        assertEquals(List.of(',', '5'), typed);
    }

    @ParameterizedTest
    @CsvSource({"KP_0,0x2D", "KP_1,0x23", "KP_2,0x28", "KP_3,0x22", "KP_4,0x25", "KP_5,0x0C", "KP_6,0x27", "KP_7,0x24",
            "KP_8,0x26", "KP_9,0x21", "KP_PERIOD,0x2E"})
    void withoutNumLockTheNumpadMovesAndDeletes(String key, String win32VirtualKey) throws ReflectiveOperationException {
        int keyCode = SDLScancode.class.getField("SDL_SCANCODE_" + key).getInt(null);

        assertEquals(
                Integer.decode(win32VirtualKey),
                GrapheneKeyboardSharedUtil.resolveDomKeyCode(keyCode, KeyEvent.CHAR_UNDEFINED, false)
        );
    }
}
