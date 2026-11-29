package tytoo.grapheneui.internal.surface;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.sounds.SoundSource;

import java.util.Locale;

/**
 * The game settings a page may adapt to, sent in every surface state snapshot and resync as {@code env}:
 * {@code guiScale} (the scale in use), {@code uiVolume} (master × UI category, 0..1) and {@code locale}
 * (the game's language code).
 */
public final class GrapheneEnvironment {
    private static final String DEFAULT_LOCALE = "en_us";
    private static final Object LOCK = new Object();
    private static Snapshot lastSnapshot;
    private static long revision;

    private GrapheneEnvironment() {
    }

    /**
     * The current environment. Called on the render thread.
     */
    public static JsonObject current() {
        Snapshot snapshot = observe();
        JsonObject environment = new JsonObject();
        environment.addProperty("guiScale", snapshot.guiScale());
        environment.addProperty("uiVolume", snapshot.uiVolume());
        environment.addProperty("locale", snapshot.locale());
        return environment;
    }

    /**
     * A number that grows whenever the GUI scale, the UI volume or the locale changes. It polls the game's
     * settings, so call it on the render thread (once a frame is fine).
     */
    public static long revision() {
        observe();
        synchronized (LOCK) {
            return revision;
        }
    }

    private static Snapshot observe() {
        Snapshot snapshot = read();
        synchronized (LOCK) {
            if (!snapshot.equals(lastSnapshot)) {
                if (lastSnapshot != null) {
                    revision++;
                }

                lastSnapshot = snapshot;
            }
        }

        return snapshot;
    }

    private static Snapshot read() {
        Minecraft minecraft;
        try {
            minecraft = Minecraft.getInstance();
        } catch (RuntimeException | LinkageError exception) {
            minecraft = null;
        }

        if (minecraft == null) {
            return new Snapshot(1, 1.0F, DEFAULT_LOCALE);
        }

        int guiScale = 1;
        if (minecraft.getWindow() != null) {
            guiScale = Math.max(1, minecraft.getWindow().getGuiScale());
        }

        float uiVolume = 1.0F;
        Options options = minecraft.options;
        if (options != null) {
            uiVolume = clampUnit(options.getFinalSoundSourceVolume(SoundSource.UI));
        }

        String locale = null;
        if (minecraft.getLanguageManager() != null) {
            locale = minecraft.getLanguageManager().getSelected();
        }

        if ((locale == null || locale.isBlank()) && options != null) {
            locale = options.languageCode;
        }

        return new Snapshot(
                guiScale,
                uiVolume,
                locale == null || locale.isBlank() ? DEFAULT_LOCALE : locale.toLowerCase(Locale.ROOT)
        );
    }

    private static float clampUnit(float value) {
        if (!Float.isFinite(value)) {
            return 1.0F;
        }

        return Math.clamp(value, 0.0F, 1.0F);
    }

    private record Snapshot(int guiScale, float uiVolume, String locale) {
    }
}
