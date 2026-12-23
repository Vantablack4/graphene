package tytoo.grapheneui.internal.surface;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.network.CefRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tytoo.grapheneui.api.surface.BrowserSurface;
import tytoo.grapheneui.api.surface.GrapheneLoadListener;

/**
 * Bridge channels Graphene itself answers on every surface (sound, tooltips, environment). Installed once per
 * surface when it is built.
 *
 * <ul>
 *     <li>{@code graphene:sound}: {@code {"sound": "namespace:path", "volume": 0..1, "pitch": 0.5..2}} plays a UI
 *     sound through the game's sound manager, so the volume sliders and resource packs apply. Unknown sounds are
 *     ignored.</li>
 *     <li>{@code graphene:tooltip}: {@code {"kind": "text", "lines": [...], "x", "y"}},
 *     {@code {"kind": "item", "item": {"id", "count"}, "x", "y"}} or {@code null} shows or hides a game-drawn
 *     tooltip at a point given in CSS pixels of the page viewport.</li>
 * </ul>
 */
public final class GrapheneBuiltinChannels {
    public static final String SOUND_CHANNEL = "graphene:sound";
    public static final String TOOLTIP_CHANNEL = "graphene:tooltip";
    private static final Logger LOGGER = LoggerFactory.getLogger(GrapheneBuiltinChannels.class);
    private static final float MIN_PITCH = 0.5F;
    private static final float MAX_PITCH = 2.0F;

    private GrapheneBuiltinChannels() {
    }

    public static void install(BrowserSurface surface) {
        surface.bridge().onEvent(SOUND_CHANNEL, (channel, payload) -> playSound(parse(payload)));
        surface.bridge().onEvent(TOOLTIP_CHANNEL, (channel, payload) -> GrapheneSurfaceTooltips.handle(surface, parse(payload)));
        surface.subscribeLoadListener(new GrapheneLoadListener() {
            @Override
            public void onLoadStart(CefBrowser browser, CefFrame frame, CefRequest.TransitionType transitionType) {
                if (frame == null || frame.isMain()) {
                    GrapheneSurfaceTooltips.clear(surface);
                }
            }
        });
    }

    static void playSound(JsonElement payload) {
        if (payload == null || !payload.isJsonObject()) {
            return;
        }

        JsonObject object = payload.getAsJsonObject();
        String sound = string(object, "sound");
        Identifier identifier = sound == null ? null : Identifier.tryParse(sound);
        if (identifier == null) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getSoundManager() == null) {
            return;
        }

        if (minecraft.getSoundManager().getSoundEvent(identifier) == null) {
            return;
        }

        float volume = clamp(number(object, "volume", 1.0D), 0.0F, 1.0F, 1.0F);
        float pitch = clamp(number(object, "pitch", 1.0D), MIN_PITCH, MAX_PITCH, 1.0F);
        if (volume <= 0.0F) {
            return;
        }

        try {
            minecraft.getSoundManager().play(
                    SimpleSoundInstance.forUI(
                            Holder.direct(SoundEvent.createVariableRangeEvent(identifier)),
                            pitch,
                            volume
                    )
            );
        } catch (RuntimeException exception) {
            LOGGER.debug("Graphene could not play page sound {}", identifier, exception);
        }
    }

    static JsonElement parse(String payload) {
        if (payload == null || payload.isBlank()) {
            return null;
        }

        try {
            return JsonParser.parseString(payload);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    static double number(JsonObject object, String key, double fallback) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() ? value.getAsDouble() : fallback;
    }

    private static float clamp(double value, float min, float max, float fallback) {
        if (!Double.isFinite(value)) {
            return fallback;
        }

        return (float) Math.clamp(value, min, max);
    }
}
