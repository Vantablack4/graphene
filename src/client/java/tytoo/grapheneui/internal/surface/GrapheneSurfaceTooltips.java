package tytoo.grapheneui.internal.surface;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import tytoo.grapheneui.api.surface.BrowserSurface;
import tytoo.grapheneui.api.surface.BrowserSurfaceConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * The game-drawn tooltip a page asked for over {@code graphene:tooltip}, at most one per surface. The page gives its
 * position in CSS pixels of its viewport; the widget maps it to GUI pixels and the game draws the vanilla tooltip
 * on top of everything. Cleared when the page navigates and when the widget closes.
 */
public final class GrapheneSurfaceTooltips {
    static final int MAX_LINES = 32;
    static final int MAX_LINE_LENGTH = 256;
    private static final int MAX_STACK_COUNT = 99;
    private static final Map<BrowserSurface, Tooltip> ACTIVE = Collections.synchronizedMap(new WeakHashMap<>());

    private GrapheneSurfaceTooltips() {
    }

    static void handle(BrowserSurface surface, JsonElement payload) {
        Tooltip tooltip = parse(payload);
        if (tooltip == null) {
            ACTIVE.remove(surface);
        } else {
            ACTIVE.put(surface, tooltip);
        }
    }

    public static void clear(BrowserSurface surface) {
        if (surface != null) {
            ACTIVE.remove(surface);
        }
    }

    /**
     * Queues the surface's tooltip, if it has one, for this frame. {@code x}, {@code y}, {@code width} and
     * {@code height} are where the surface is drawn, in GUI pixels.
     */
    public static void draw(GuiGraphicsExtractor graphics, BrowserSurface surface, int x, int y, int width, int height) {
        Tooltip tooltip = ACTIVE.get(surface);
        if (tooltip == null || width <= 0 || height <= 0) {
            return;
        }

        Font font = Minecraft.getInstance().font;
        int guiX = x + (int) Math.round(toGuiX(surface, tooltip.cssX(), width));
        int guiY = y + (int) Math.round(toGuiY(surface, tooltip.cssY(), height));
        if (tooltip.stack() != null) {
            graphics.setTooltipForNextFrame(font, tooltip.stack(), guiX, guiY);
        } else if (!tooltip.lines().isEmpty()) {
            graphics.setComponentTooltipForNextFrame(font, tooltip.lines(), guiX, guiY);
        }
    }

    private static double toGuiX(BrowserSurface surface, double cssX, int renderedWidth) {
        BrowserSurfaceConfig config = surface.config();
        if (config.cssPixelsPerSurfacePixel() > 0.0D) {
            // The CSS viewport is the surface size times the ratio, drawn over the rendered width.
            return cssX / config.cssPixelsPerSurfacePixel() * renderedWidth / Math.max(1, surface.getSurfaceWidth());
        }

        return surface.toSurfaceX(cssX, renderedWidth);
    }

    private static double toGuiY(BrowserSurface surface, double cssY, int renderedHeight) {
        BrowserSurfaceConfig config = surface.config();
        if (config.cssPixelsPerSurfacePixel() > 0.0D) {
            return cssY / config.cssPixelsPerSurfacePixel() * renderedHeight / Math.max(1, surface.getSurfaceHeight());
        }

        return surface.toSurfaceY(cssY, renderedHeight);
    }

    private static Tooltip parse(JsonElement payload) {
        if (payload == null || !payload.isJsonObject()) {
            return null;
        }

        JsonObject object = payload.getAsJsonObject();
        double cssX = GrapheneBuiltinChannels.number(object, "x", Double.NaN);
        double cssY = GrapheneBuiltinChannels.number(object, "y", Double.NaN);
        if (!Double.isFinite(cssX) || !Double.isFinite(cssY)) {
            return null;
        }

        String kind = GrapheneBuiltinChannels.string(object, "kind");
        if ("item".equals(kind)) {
            ItemStack stack = parseItem(object.get("item"));
            return stack == null ? null : new Tooltip(cssX, cssY, List.of(), stack);
        }

        if ("text".equals(kind)) {
            List<Component> lines = parseLines(object.get("lines"));
            return lines.isEmpty() ? null : new Tooltip(cssX, cssY, lines, null);
        }

        return null;
    }

    private static ItemStack parseItem(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return null;
        }

        JsonObject item = element.getAsJsonObject();
        String id = GrapheneBuiltinChannels.string(item, "id");
        Identifier identifier = id == null ? null : Identifier.tryParse(id);
        if (identifier == null) {
            return null;
        }

        Optional<Item> found = BuiltInRegistries.ITEM.getOptional(identifier);
        if (found.isEmpty() || found.get() == Items.AIR) {
            return null;
        }

        double count = GrapheneBuiltinChannels.number(item, "count", 1.0D);
        int stackCount = Double.isFinite(count) ? (int) Math.clamp(Math.round(count), 1L, MAX_STACK_COUNT) : 1;
        ItemStack stack = new ItemStack(found.get(), stackCount);
        return stack.isEmpty() ? null : stack;
    }

    private static List<Component> parseLines(JsonElement element) {
        if (element == null || !element.isJsonArray()) {
            return List.of();
        }

        JsonArray array = element.getAsJsonArray();
        List<Component> lines = new ArrayList<>(Math.min(array.size(), MAX_LINES));
        for (JsonElement line : array) {
            if (lines.size() >= MAX_LINES) {
                break;
            }

            if (line == null || !line.isJsonPrimitive()) {
                continue;
            }

            String text = line.getAsString();
            if (text.length() > MAX_LINE_LENGTH) {
                text = text.substring(0, MAX_LINE_LENGTH);
            }

            lines.add(Component.literal(text));
        }

        return List.copyOf(lines);
    }

    private record Tooltip(double cssX, double cssY, List<Component> lines, ItemStack stack) {
    }
}
