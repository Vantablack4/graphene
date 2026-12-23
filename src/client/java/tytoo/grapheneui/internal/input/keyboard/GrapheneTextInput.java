package tytoo.grapheneui.internal.input.keyboard;

import com.mojang.blaze3d.platform.TextInputManager;
import net.minecraft.client.Minecraft;

/**
 * Turns the window's text input on for a focused page. Without it SDL reports keys but no typed characters. Opening
 * another screen turns it off again, so a page that is still focused asks for it every time it is drawn.
 */
public final class GrapheneTextInput {
    private GrapheneTextInput() {
    }

    /** Does nothing in the game itself, where a focused page in the world must not take the keys. */
    public static void start(Object owner) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || !client.isSameThread() || client.gui == null || client.gui.screen() == null) {
            return;
        }

        client.textInputManager().startTextInput(owner);
    }

    /** Leaves text input on when a text field has taken it over since. */
    public static void stop(Object owner) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }

        if (client.isSameThread()) {
            stop(client, owner);
        } else {
            client.execute(() -> stop(client, owner));
        }
    }

    private static void stop(Minecraft client, Object owner) {
        TextInputManager textInput = client.textInputManager();
        if (textInput != null) {
            textInput.stopTextInput(owner);
        }
    }
}
