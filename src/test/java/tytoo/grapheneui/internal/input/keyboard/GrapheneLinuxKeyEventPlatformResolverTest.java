package tytoo.grapheneui.internal.input.keyboard;

import com.mojang.blaze3d.platform.InputConstants;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GrapheneLinuxKeyEventPlatformResolverTest {
    private final GrapheneLinuxKeyEventPlatformResolver resolver = new GrapheneLinuxKeyEventPlatformResolver();

    @Test
    void sanitizeCharEventModifiersLeavesModifiersWhenRightAltIsNotPressed() {
        int modifiers = InputConstants.MOD_SHIFT | InputConstants.MOD_ALT;

        int sanitizedModifiers = resolver.sanitizeCharEventModifiers(modifiers, false);

        assertEquals(modifiers, sanitizedModifiers);
    }

    @Test
    void sanitizeCharEventModifiersClearsAltGrControlAndAltModifiers() {
        int modifiers = InputConstants.MOD_SHIFT | InputConstants.MOD_CONTROL | InputConstants.MOD_ALT;

        int sanitizedModifiers = resolver.sanitizeCharEventModifiers(modifiers, true);

        assertEquals(InputConstants.MOD_SHIFT, sanitizedModifiers);
    }

    @Test
    void sanitizeCharEventModifiersClearsAltWhenAltGrReportsNoControlModifier() {
        int modifiers = InputConstants.MOD_SHIFT | InputConstants.MOD_ALT;

        int sanitizedModifiers = resolver.sanitizeCharEventModifiers(modifiers, true);

        assertEquals(InputConstants.MOD_SHIFT, sanitizedModifiers);
    }
}
