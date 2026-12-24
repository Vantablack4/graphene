package tytoo.grapheneuitest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLKeycode;
import org.lwjgl.sdl.SDLMouse;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.api.bridge.GrapheneBridge;
import tytoo.grapheneui.api.screen.GraphenePageBackground;
import tytoo.grapheneui.api.screen.GraphenePageScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * What a player types and clicks reaches a page: every key as the browser names it, typed characters of the Turkish
 * keyboard, the editing shortcuts, and the mouse buttons. Keys enter where Minecraft hands over what SDL reported.
 */
@SuppressWarnings("UnstableApiUsage")
public final class TypingClientGameTest implements FabricClientGameTest {
    private static final String PAGE = "web/typing/index.html";
    private static final String TURKISH = "abcçdefgğhıijklmnoöprsştuüvyz ABCÇDEFGĞHIİJKLMNOÖPRSŞTUÜVYZ 0123456789 éâîû\"!'^+%&/()=?_-*.,:;<>";
    private static final String ALT_GR = "@#€₺${[]}\\|~";

    /** A key, what the browser calls it on this US keyboard, and its number there. */
    private record Key(int key, String name, int keyCode) {
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        context.waitFor(client -> GrapheneCore.isInitialized(), 1200);
        TypingScreen[] opened = new TypingScreen[1];
        context.runOnClient(client -> client.gui.setScreen(opened[0] = new TypingScreen()));
        TypingScreen screen = opened[0];
        await(context, screen, "the page is up", () -> screen.seen != null);

        click(context, 0.25D, InputConstants.MOUSE_BUTTON_LEFT);
        await(context, screen, "a click puts the caret in the text field", () -> screen.active().equals("text"));
        check(textInputActive(context), "a focused page turns the window's text input on");
        typing(context, screen);
        shortcuts(context, screen);

        click(context, 0.75D, InputConstants.MOUSE_BUTTON_LEFT);
        await(context, screen, "a click moves the focus", () -> screen.active().equals("pad"));
        buttons(context, screen);
        keys(context, screen);

        context.setScreen(() -> null);
        context.waitTicks(2);
        check(!textInputActive(context), "closing the page turns the window's text input off");
        System.out.println("GRAPHENE_TYPING_PASS");
    }

    private static void typing(ClientGameTestContext context, TypingScreen screen) {
        TURKISH.codePoints().forEach(letter -> text(context, Character.toString(letter)));
        awaitValue(context, screen, "Turkish letters", TURKISH);
        // AltGr is held and the letter's key goes down and up around the character, as SDL reports it.
        ALT_GR.codePoints().forEach(letter -> {
            send(context, InputConstants.PRESS, InputConstants.KEY_RALT, SDLKeycode.SDL_KMOD_RALT);
            send(context, InputConstants.PRESS, InputConstants.KEY_Q, SDLKeycode.SDL_KMOD_RALT);
            text(context, Character.toString(letter));
            send(context, InputConstants.RELEASE, InputConstants.KEY_Q, SDLKeycode.SDL_KMOD_RALT);
            send(context, InputConstants.RELEASE, InputConstants.KEY_RALT, 0);
        });
        awaitValue(context, screen, "characters typed with AltGr", TURKISH + ALT_GR);
    }

    private static void shortcuts(ClientGameTestContext context, TypingScreen screen) {
        String all = TURKISH + ALT_GR;
        control(context, InputConstants.KEY_A);
        control(context, InputConstants.KEY_C);
        awaitEvent(context, screen, "copy " + all);
        press(context, InputConstants.KEY_RIGHT);
        press(context, InputConstants.KEY_RETURN);
        control(context, InputConstants.KEY_V);
        awaitValue(context, screen, "Ctrl+A, Ctrl+C, an arrow, Enter and Ctrl+V", all + "\n" + all);
        control(context, InputConstants.KEY_A);
        press(context, InputConstants.KEY_BACKSPACE);
        awaitValue(context, screen, "Ctrl+A and Backspace", "");
        control(context, InputConstants.KEY_Z);
        awaitValue(context, screen, "Ctrl+Z", all + "\n" + all);
        control(context, InputConstants.KEY_A);
        text(context, "ğ1");
        awaitValue(context, screen, "typing over a selection", "ğ1");
        press(context, InputConstants.KEY_RETURN);
        text(context, "ı2");
        press(context, InputConstants.KEY_HOME);
        press(context, InputConstants.KEY_DELETE);
        press(context, InputConstants.KEY_UP);
        press(context, InputConstants.KEY_RIGHT);
        text(context, "ş");
        awaitValue(context, screen, "Enter, Home, Delete and arrows", "ğş1\n2");
        // What Chromium puts on the test machine's clipboard after its first copy cannot be read back there.
        control(context, InputConstants.KEY_A);
        control(context, InputConstants.KEY_X);
        awaitEvent(context, screen, "cut ğş1\n2");
        awaitValue(context, screen, "Ctrl+X", "");
    }

    private static void buttons(ClientGameTestContext context, TypingScreen screen) {
        screen.skipEvents();
        click(context, 0.75D, InputConstants.MOUSE_BUTTON_LEFT);
        click(context, 0.75D, InputConstants.MOUSE_BUTTON_MIDDLE);
        click(context, 0.75D, InputConstants.MOUSE_BUTTON_RIGHT);
        List<String> wanted = List.of("mousedown 0", "mouseup 0", "mousedown 1", "mouseup 1", "mousedown 2", "mouseup 2");
        await(context, screen, "mouse buttons " + wanted, () -> screen.newEvents().equals(wanted));
    }

    private static void keys(ClientGameTestContext context, TypingScreen screen) {
        List<String> wrong = new ArrayList<>();
        for (Key key : everyKey()) {
            screen.skipEvents();
            press(context, key.key());
            List<String> wanted = List.of("keydown " + key.keyCode() + " " + key.name(), "keyup " + key.keyCode() + " " + key.name());
            for (int waited = 0; waited < 40 && screen.newEvents().size() < 2; waited++) context.waitTick();
            if (!screen.newEvents().equals(wanted)) wrong.add(wanted + " came as " + screen.newEvents());
        }
        // The page also names a pointer that leaves it: no key may do that, nor hide the pointer.
        check(wrong.isEmpty(), "every key reaches the page " + wrong);
        for (int key : new int[]{InputConstants.KEY_TAB, InputConstants.KEY_RETURN, InputConstants.KEY_SPACE, InputConstants.KEY_LEFT}) {
            press(context, key);
            context.waitTicks(2);
            check(context.computeOnClient(client -> SDLMouse.SDL_CursorVisible()), "the pointer stays after key " + key);
        }
        check(!screen.newEvents().contains("mouseleave"), "the pointer never leaves the page while keys are pressed");
    }

    private static List<Key> everyKey() {
        List<Key> keys = new ArrayList<>();
        for (int i = 0; i < 26; i++) keys.add(new Key(InputConstants.KEY_A + i, Character.toString('a' + i), 'A' + i));
        for (int i = 0; i < 10; i++) {
            int digit = (i + 1) % 10;
            keys.add(new Key(InputConstants.KEY_1 + i, Integer.toString(digit), '0' + digit));
        }
        for (int i = 1; i <= 12; i++) {
            // Minecraft keeps F2 (picture) and F11 (full screen) for itself on every screen.
            if (i != 2 && i != 11) keys.add(new Key(InputConstants.KEY_F1 + i - 1, "F" + i, 111 + i));
        }
        keys.add(new Key(InputConstants.KEY_RETURN, "Enter", 13));
        keys.add(new Key(InputConstants.KEY_BACKSPACE, "Backspace", 8));
        keys.add(new Key(InputConstants.KEY_TAB, "Tab", 9));
        keys.add(new Key(InputConstants.KEY_SPACE, " ", 32));
        keys.add(new Key(InputConstants.KEY_PAGEUP, "PageUp", 33));
        keys.add(new Key(InputConstants.KEY_PAGEDOWN, "PageDown", 34));
        keys.add(new Key(InputConstants.KEY_END, "End", 35));
        keys.add(new Key(InputConstants.KEY_HOME, "Home", 36));
        keys.add(new Key(InputConstants.KEY_LEFT, "ArrowLeft", 37));
        keys.add(new Key(InputConstants.KEY_UP, "ArrowUp", 38));
        keys.add(new Key(InputConstants.KEY_RIGHT, "ArrowRight", 39));
        keys.add(new Key(InputConstants.KEY_DOWN, "ArrowDown", 40));
        keys.add(new Key(InputConstants.KEY_INSERT, "Insert", 45));
        keys.add(new Key(InputConstants.KEY_DELETE, "Delete", 46));
        keys.add(new Key(InputConstants.KEY_SEMICOLON, ";", 186));
        keys.add(new Key(InputConstants.KEY_EQUALS, "=", 187));
        keys.add(new Key(InputConstants.KEY_COMMA, ",", 188));
        keys.add(new Key(InputConstants.KEY_MINUS, "-", 189));
        keys.add(new Key(InputConstants.KEY_PERIOD, ".", 190));
        keys.add(new Key(InputConstants.KEY_SLASH, "/", 191));
        keys.add(new Key(InputConstants.KEY_GRAVE, "`", 192));
        keys.add(new Key(InputConstants.KEY_LBRACKET, "[", 219));
        keys.add(new Key(InputConstants.KEY_BACKSLASH, "\\", 220));
        keys.add(new Key(InputConstants.KEY_RBRACKET, "]", 221));
        keys.add(new Key(InputConstants.KEY_APOSTROPHE, "'", 222));
        keys.add(new Key(InputConstants.KEY_MULTIPLY, "*", 106));
        keys.add(new Key(InputConstants.KEY_ADD, "+", 107));
        keys.add(new Key(InputConstants.KEY_NUMPADENTER, "Enter", 13));
        return keys;
    }

    // ----- input, as SDL's events arrive -----

    private static void send(ClientGameTestContext context, int action, int key, int modifiers) {
        context.runOnClient(client -> client.keyboardHandler.keyPress(client.getWindow().handle(), action,
                new KeyEvent(key, SDLKeyboard.SDL_GetKeyFromScancode(key, (short) 0, false), modifiers, false)));
    }

    private static void press(ClientGameTestContext context, int key) {
        send(context, InputConstants.PRESS, key, 0);
        send(context, InputConstants.RELEASE, key, 0);
    }

    private static void control(ClientGameTestContext context, int key) {
        send(context, InputConstants.PRESS, InputConstants.KEY_LCONTROL, SDLKeycode.SDL_KMOD_LCTRL);
        send(context, InputConstants.PRESS, key, SDLKeycode.SDL_KMOD_LCTRL);
        send(context, InputConstants.RELEASE, key, SDLKeycode.SDL_KMOD_LCTRL);
        send(context, InputConstants.RELEASE, InputConstants.KEY_LCONTROL, 0);
    }

    private static void text(ClientGameTestContext context, String typed) {
        context.runOnClient(client -> client.keyboardHandler.textInput(client.getWindow().handle(), typed));
    }

    private static void click(ClientGameTestContext context, double down, int button) {
        context.getInput().setCursorPos(context.computeOnClient(client -> client.getWindow().getScreenWidth()) / 2.0D,
                context.computeOnClient(client -> client.getWindow().getScreenHeight()) * down);
        context.waitTick();
        context.getInput().pressMouse(button);
    }

    private static boolean textInputActive(ClientGameTestContext context) {
        return context.computeOnClient(client -> SDLKeyboard.SDL_TextInputActive(client.getWindow().handle()));
    }

    // ----- checks -----

    private static void awaitValue(ClientGameTestContext context, TypingScreen screen, String what, String wanted) {
        await(context, screen, what, () -> screen.seen.get("value").getAsString().equals(wanted));
    }

    private static void awaitEvent(ClientGameTestContext context, TypingScreen screen, String wanted) {
        await(context, screen, wanted, () -> screen.newEvents().contains(wanted));
    }

    private static void await(ClientGameTestContext context, TypingScreen screen, String what, BooleanSupplier met) {
        for (int waited = 0; waited < 200 && !met.getAsBoolean(); waited++) context.waitTick();
        check(met.getAsBoolean(), what + (met.getAsBoolean() ? "" : ": " + screen.seen));
    }

    private static void check(boolean passed, String what) {
        System.out.println("GRAPHENE_TYPING " + (passed ? "ok " : "FAIL ") + what);
        if (!passed) throw new AssertionError(what);
    }

    private static final class TypingScreen extends GraphenePageScreen {
        private volatile JsonObject seen;
        private int skipped;

        TypingScreen() {
            super(GraphenePageScreen.builder(GrapheneCore.handle(GrapheneGameTestClient.class).appAssets().asset(PAGE))
                    .title(Component.literal("Typing"))
                    .background(GraphenePageBackground.NONE));
        }

        @Override
        protected void configureBridge(GrapheneBridge bridge) {
            track(bridge.onEvent("test:typing", (channel, payload) -> seen = JsonParser.parseString(payload).getAsJsonObject()));
        }

        String active() {
            return seen.get("active").getAsString();
        }

        void skipEvents() {
            skipped = seen.getAsJsonArray("events").size();
        }

        List<String> newEvents() {
            List<String> events = new ArrayList<>();
            for (JsonElement event : seen.getAsJsonArray("events")) events.add(event.getAsString());
            return events.subList(skipped, events.size());
        }
    }
}
