package tytoo.grapheneui.internal.cef.alert;

import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.system.MemoryUtil;
import tytoo.grapheneui.internal.mc.McClient;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** The system's folder chooser. SDL opens it on the game's thread and answers from a thread of its own. */
final class GrapheneNativeFolderChooser {
    private static final Map<Long, CompletableFuture<String>> WAITING = new ConcurrentHashMap<>();
    private static final AtomicLong LAST_ID = new AtomicLong();
    // Never freed: SDL is still inside it when it answers.
    private static SDL_DialogFileCallback callback;

    private GrapheneNativeFolderChooser() {
    }

    /** Completes with the chosen folder, or with null when the player cancels. */
    static CompletableFuture<String> choose(String title, String defaultDirectory) {
        return McClient.supplyOnMainThread(() -> open(title, defaultDirectory)).thenCompose(answer -> answer);
    }

    private static CompletableFuture<String> open(String title, String defaultDirectory) {
        if (callback == null) {
            callback = SDL_DialogFileCallback.create(GrapheneNativeFolderChooser::answer);
        }

        long id = LAST_ID.incrementAndGet();
        CompletableFuture<String> answer = new CompletableFuture<>();
        WAITING.put(id, answer);
        int properties = SDLProperties.SDL_CreateProperties();
        try {
            SDLProperties.SDL_SetPointerProperty(
                    properties,
                    SDLDialog.SDL_PROP_FILE_DIALOG_WINDOW_POINTER,
                    McClient.mc().getWindow().handle()
            );
            SDLProperties.SDL_SetStringProperty(properties, SDLDialog.SDL_PROP_FILE_DIALOG_TITLE_STRING, title);
            if (defaultDirectory != null) {
                SDLProperties.SDL_SetStringProperty(
                        properties,
                        SDLDialog.SDL_PROP_FILE_DIALOG_LOCATION_STRING,
                        defaultDirectory
                );
            }

            SDLDialog.SDL_ShowFileDialogWithProperties(SDLDialog.SDL_FILEDIALOG_OPENFOLDER, callback, id, properties);
        } catch (RuntimeException | UnsatisfiedLinkError exception) {
            WAITING.remove(id);
            answer.completeExceptionally(exception);
        } finally {
            SDLProperties.SDL_DestroyProperties(properties);
        }
        return answer;
    }

    private static void answer(long id, long paths, int filter) {
        CompletableFuture<String> answer = WAITING.remove(id);
        if (answer == null) {
            return;
        }

        if (paths == MemoryUtil.NULL) {
            answer.completeExceptionally(new IllegalStateException(SDLError.SDL_GetError()));
            return;
        }

        long path = MemoryUtil.memGetAddress(paths);
        answer.complete(path == MemoryUtil.NULL ? null : MemoryUtil.memUTF8(path));
    }
}
