package tytoo.grapheneui.internal.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;
import tytoo.grapheneui.internal.logging.GrapheneDebugLogger;
import tytoo.grapheneui.internal.platform.GraphenePlatform;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

@SuppressWarnings({"resource", "java:S2095", "unused"})
public final class McClient {
    private static final long NO_WINDOW_HANDLE = 0L;
    private static final GrapheneDebugLogger DEBUG_LOGGER = GrapheneDebugLogger.of(McClient.class);

    private McClient() {
    }

    public static Minecraft mc() {
        return Objects.requireNonNull(Minecraft.getInstance(), "Minecraft client is not available");
    }

    public static void execute(Runnable runnable) {
        mc().execute(Objects.requireNonNull(runnable, "runnable"));
    }

    public static boolean isOnMainThread() {
        return mc().isSameThread();
    }

    public static void runOnMainThread(Runnable runnable) {
        Runnable task = Objects.requireNonNull(runnable, "runnable");
        Minecraft minecraft = mc();
        if (minecraft.isSameThread()) {
            task.run();
            return;
        }

        minecraft.execute(task);
    }

    public static <T> CompletableFuture<T> supplyOnMainThread(Supplier<T> supplier) {
        Supplier<T> task = Objects.requireNonNull(supplier, "supplier");
        CompletableFuture<T> future = new CompletableFuture<>();
        runOnMainThread(() -> {
            try {
                future.complete(task.get());
            } catch (RuntimeException exception) {
                future.completeExceptionally(exception);
            }
        });
        return future;
    }

    public static Screen currentScreen() {
        return mc().gui.screen();
    }

    public static void setScreen(Screen screen) {
        mc().gui.setScreen(screen);
    }

    public static Overlay currentOverlay() {
        return mc().gui.overlay();
    }

    public static void setOverlay(Overlay overlay) {
        mc().gui.setOverlay(overlay);
    }

    public static int windowWidth() {
        return mc().getWindow().getWidth();
    }

    public static int windowHeight() {
        return mc().getWindow().getHeight();
    }

    public static int guiScaledWidth() {
        return mc().getWindow().getGuiScaledWidth();
    }

    public static int guiScaledHeight() {
        return mc().getWindow().getGuiScaledHeight();
    }

    public static long nativeWindowHandle() {
        long windowHandle = mc().getWindow().handle();

        try {
            if (GraphenePlatform.isWindows()) {
                return nativeWindowPointer(windowHandle, SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER);
            }

            if (GraphenePlatform.isMac()) {
                return nativeWindowPointer(windowHandle, SDLVideo.SDL_PROP_WINDOW_COCOA_WINDOW_POINTER);
            }

            if (GraphenePlatform.isLinux()) {
                return SDLProperties.SDL_GetNumberProperty(
                        SDLVideo.SDL_GetWindowProperties(windowHandle),
                        SDLVideo.SDL_PROP_WINDOW_X11_WINDOW_NUMBER,
                        NO_WINDOW_HANDLE
                );
            }
        } catch (RuntimeException | UnsatisfiedLinkError exception) {
            DEBUG_LOGGER.debugIfEnabled(logger -> logger.debug(
                    "Failed to resolve native platform window handle from SDL window {}",
                    windowHandle,
                    exception
            ));
        }

        return NO_WINDOW_HANDLE;
    }

    private static long nativeWindowPointer(long windowHandle, String property) {
        return SDLProperties.SDL_GetPointerProperty(SDLVideo.SDL_GetWindowProperties(windowHandle), property, NO_WINDOW_HANDLE);
    }

    /** Makes {@code texture} drawable by its id. The caller keeps it open and closes it. */
    public static void registerTexture(Identifier textureId, TextureHandle texture) {
        mc().getTextureManager().registerProvider(textureId, new ExternalTextureProvider(texture, (identifier, directory) -> {
        }));
    }

    public static void releaseTexture(Identifier textureId) {
        mc().getTextureManager().release(textureId);
    }
}
