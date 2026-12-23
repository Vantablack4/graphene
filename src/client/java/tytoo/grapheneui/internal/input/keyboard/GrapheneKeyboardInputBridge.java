package tytoo.grapheneui.internal.input.keyboard;

import org.cef.input.CefKeyEvent;
import org.lwjgl.sdl.SDLScancode;
import tytoo.grapheneui.internal.input.GrapheneInputModifierUtil;

import java.awt.event.KeyEvent;
import java.util.function.Consumer;

public final class GrapheneKeyboardInputBridge {
    private static final long SYNTHETIC_TYPED_DUPLICATE_WINDOW_MS = 250L;
    private static final char CEF_CHAR_UNDEFINED = 0;

    private final GrapheneInputLockState lockState = new GrapheneInputLockState();
    private final GrapheneKeyEventPlatformResolver platformStrategy = GrapheneKeyEventPlatformResolver.create();

    private char pendingSyntheticCharacter = CEF_CHAR_UNDEFINED;
    private long pendingSyntheticCharacterTimestamp;
    private boolean rightAltPressed;

    private static char normalizeCefCharacter(char character) {
        return character == KeyEvent.CHAR_UNDEFINED ? CEF_CHAR_UNDEFINED : character;
    }

    /**
     * The UTF-16 units to type for {@code codePoint}: one for the Basic Multilingual Plane, a surrogate pair for
     * anything above it (emoji), so Chromium receives the character intact. Invalid code points give nothing.
     */
    public static char[] typedChars(int codePoint) {
        if (!Character.isValidCodePoint(codePoint)) {
            return new char[0];
        }

        return Character.toChars(codePoint);
    }

    public void keyTyped(Consumer<CefKeyEvent> keyEventSink, char character, int modifiers) {
        int resolvedModifiers = GrapheneInputModifierUtil.mergeWithCurrentModifiers(modifiers);

        char normalizedCharacter = GrapheneKeyboardSharedUtil.normalizeTypedCharacter(character);

        if (isDuplicateSyntheticTypedCharacter(normalizedCharacter)) {
            return;
        }

        if (normalizedCharacter == KeyEvent.CHAR_UNDEFINED || normalizedCharacter == CEF_CHAR_UNDEFINED) {
            return;
        }

        int charEventModifiers = platformStrategy.sanitizeCharEventModifiers(resolvedModifiers, rightAltPressed);
        boolean numLockEnabled = lockState.isNumLockEnabled(resolvedModifiers);

        CefKeyEvent cefEvent = createCharEvent(
                SDLScancode.SDL_SCANCODE_UNKNOWN,
                normalizedCharacter,
                charEventModifiers,
                numLockEnabled
        );
        keyEventSink.accept(cefEvent);
    }

    /**
     * @param keyCode       the key's SDL scancode, its place on a US keyboard ({@code KeyEvent.key()})
     * @param layoutKeyCode the SDL keycode the layout gives it ({@code KeyEvent.keycode()}), 0 when unknown
     */
    public void keyEventByKeyCode(
            Consumer<CefKeyEvent> keyEventSink,
            int keyCode,
            int layoutKeyCode,
            int modifiers,
            boolean pressed
    ) {
        int resolvedModifiers = GrapheneInputModifierUtil.mergeWithCurrentModifiers(modifiers);
        if (keyCode == SDLScancode.SDL_SCANCODE_RALT) {
            rightAltPressed = pressed;
        }

        lockState.updateCachedNumLockState(keyCode, pressed);

        char layoutCharacter = GrapheneKeyboardSharedUtil.resolveLayoutCharacter(keyCode, layoutKeyCode, resolvedModifiers);
        char character = platformStrategy.resolveRawKeyCharacter(keyCode, layoutCharacter);

        boolean numLockEnabled = lockState.isNumLockEnabled(resolvedModifiers);
        boolean treatNumpadAsText = GrapheneKeyboardMappings.isNumpadTextKey(keyCode)
                && isNumpadTextModeEnabled(keyCode, numLockEnabled);

        if (treatNumpadAsText) {
            dispatchNumpadTextKeyEvent(keyEventSink, keyCode, pressed, resolvedModifiers, numLockEnabled);
            if (pressed) {
                dispatchSyntheticTypedCharacter(keyEventSink, keyCode, character, resolvedModifiers, numLockEnabled);
            }
            return;
        }

        CefKeyEvent cefEvent = createRawKeyEvent(
                platformStrategy,
                keyCode,
                resolvedModifiers,
                pressed,
                character,
                numLockEnabled
        );
        keyEventSink.accept(cefEvent);

        if (pressed && keyCode == SDLScancode.SDL_SCANCODE_BACKSPACE) {
            dispatchSyntheticTypedCharacter(keyEventSink, keyCode, '\b', resolvedModifiers, numLockEnabled);
        }

        if (pressed && (keyCode == SDLScancode.SDL_SCANCODE_RETURN || keyCode == SDLScancode.SDL_SCANCODE_KP_ENTER)) {
            dispatchSyntheticTypedCharacter(keyEventSink, keyCode, '\r', resolvedModifiers, numLockEnabled);
        }
    }

    private void dispatchNumpadTextKeyEvent(
            Consumer<CefKeyEvent> keyEventSink,
            int keyCode,
            boolean pressed,
            int modifiers,
            boolean numLockEnabled
    ) {
        CefKeyEvent cefEvent = createRawKeyEvent(
                platformStrategy,
                keyCode,
                modifiers,
                pressed,
                KeyEvent.CHAR_UNDEFINED,
                numLockEnabled
        );
        keyEventSink.accept(cefEvent);
    }

    private void dispatchSyntheticTypedCharacter(
            Consumer<CefKeyEvent> keyEventSink,
            int keyCode,
            char character,
            int modifiers,
            boolean numLockEnabled
    ) {
        char normalizedCharacter = GrapheneKeyboardSharedUtil.normalizeTypedCharacter(character);
        if (normalizedCharacter == KeyEvent.CHAR_UNDEFINED || normalizedCharacter == CEF_CHAR_UNDEFINED) {
            return;
        }

        rememberSyntheticTypedCharacter(normalizedCharacter);
        int charEventModifiers = platformStrategy.sanitizeCharEventModifiers(modifiers, rightAltPressed);
        CefKeyEvent cefEvent = createCharEvent(keyCode, normalizedCharacter, charEventModifiers, numLockEnabled);
        keyEventSink.accept(cefEvent);
    }

    static CefKeyEvent createRawKeyEvent(
            GrapheneKeyEventPlatformResolver platformStrategy,
            int keyCode,
            int modifiers,
            boolean pressed,
            char character,
            boolean numLockEnabled
    ) {
        char normalizedCharacter = normalizeCefCharacter(character);
        int scanCode = platformStrategy.resolveScanCode(keyCode);
        char rawEventUnmodifiedCharacter = platformStrategy.getRawEventUnmodifiedCharacter(
                keyCode,
                normalizedCharacter,
                modifiers
        );
        char rawEventCharacter = platformStrategy.getRawEventCharacter(keyCode, rawEventUnmodifiedCharacter, modifiers);
        int layoutKeyCode = platformStrategy.resolveLayoutKeyCode(keyCode, scanCode);
        return new CefKeyEvent(
                platformStrategy.getRawEventType(pressed, keyCode, rawEventCharacter),
                GrapheneKeyboardSharedUtil.toCefKeyboardModifiers(modifiers, keyCode, numLockEnabled),
                layoutKeyCode != 0
                        ? layoutKeyCode
                        : GrapheneKeyboardSharedUtil.resolveDomKeyCode(keyCode, normalizedCharacter, numLockEnabled),
                platformStrategy.getNativeKeyCode(keyCode, scanCode, normalizedCharacter, pressed),
                platformStrategy.isSystemKey(modifiers),
                rawEventCharacter,
                rawEventUnmodifiedCharacter,
                platformStrategy.getScanCode(scanCode)
        );
    }

    private CefKeyEvent createCharEvent(int keyCode, char character, int modifiers, boolean numLockEnabled) {
        char normalizedCharacter = normalizeCefCharacter(character);
        return new CefKeyEvent(
                CefKeyEvent.KEYEVENT_CHAR,
                GrapheneKeyboardSharedUtil.toCefKeyboardModifiers(modifiers, keyCode, numLockEnabled),
                normalizedCharacter,
                platformStrategy.getCharNativeKeyCode(normalizedCharacter),
                platformStrategy.isSystemKey(modifiers),
                normalizedCharacter,
                normalizedCharacter
        );
    }

    private void rememberSyntheticTypedCharacter(char character) {
        pendingSyntheticCharacter = character;
        pendingSyntheticCharacterTimestamp = System.currentTimeMillis();
    }

    private boolean isDuplicateSyntheticTypedCharacter(char character) {
        if (pendingSyntheticCharacter == CEF_CHAR_UNDEFINED) {
            return false;
        }

        long now = System.currentTimeMillis();
        boolean duplicate = now - pendingSyntheticCharacterTimestamp <= SYNTHETIC_TYPED_DUPLICATE_WINDOW_MS
                && pendingSyntheticCharacter == character;
        pendingSyntheticCharacter = CEF_CHAR_UNDEFINED;
        pendingSyntheticCharacterTimestamp = 0L;
        return duplicate;
    }

    private boolean isNumpadTextModeEnabled(int keyCode, boolean numLockEnabled) {
        return !GrapheneKeyboardMappings.requiresNumLockForText(keyCode) || numLockEnabled;
    }
}
