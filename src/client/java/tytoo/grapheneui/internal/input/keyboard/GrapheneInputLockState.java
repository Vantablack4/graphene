package tytoo.grapheneui.internal.input.keyboard;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLScancode;

import java.awt.*;
import java.awt.event.KeyEvent;
import java.util.Optional;

final class GrapheneInputLockState {
    private boolean cachedNumLockState;
    private boolean cachedNumLockStateKnown;

    GrapheneInputLockState() {
        Optional<Boolean> toolkitNumLockState = readToolkitNumLockState();
        if (toolkitNumLockState.isPresent()) {
            cachedNumLockState = toolkitNumLockState.get();
            cachedNumLockStateKnown = true;
        }
    }

    private static Optional<Boolean> readToolkitNumLockState() {
        try {
            return Optional.of(Toolkit.getDefaultToolkit().getLockingKeyState(KeyEvent.VK_NUM_LOCK));
        } catch (Exception ignored) {
            // Toolkit lock state is not available on all platforms/toolkits.
            return Optional.empty();
        }
    }

    boolean isNumLockEnabled(int modifiers) {
        boolean numLockModifierSet = (modifiers & InputConstants.MOD_NUM_LOCK) != 0;
        if (numLockModifierSet) {
            cachedNumLockState = true;
            cachedNumLockStateKnown = true;
            return true;
        }

        Optional<Boolean> toolkitNumLockState = readToolkitNumLockState();
        if (toolkitNumLockState.isPresent()) {
            cachedNumLockState = toolkitNumLockState.get();
            cachedNumLockStateKnown = true;
            return cachedNumLockState;
        }

        if (cachedNumLockStateKnown) {
            return cachedNumLockState;
        }

        return false;
    }

    void updateCachedNumLockState(int keyCode, boolean pressed) {
        if (!pressed || keyCode != SDLScancode.SDL_SCANCODE_NUMLOCKCLEAR) {
            return;
        }

        cachedNumLockState = !cachedNumLockState;
        cachedNumLockStateKnown = true;
    }
}
