package tytoo.grapheneui.api.hud;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.List;

/**
 * Draws in the design's own pixels: its window is 1280x720, and two of its pixels make one pixel of Minecraft's font.
 * How many window pixels that is follows the player's GUI scale, stepped down only where the window has less room than
 * the HUD needs; every edge lands on a whole window pixel, so nothing is ever blurred. Draws only; it never touches the
 * web engine.
 */
public final class HudCanvas {
    /** Design pixels in one pixel of the font. */
    public static final int UNIT = 2;
    /** The height of a line of text. */
    public static final int LINE = 20;
    /** The height of a line in the heading font. */
    public static final int HEADING_LINE = 14;
    /** The height of a line of big text. */
    public static final int BIG_LINE = 36;
    private static final Identifier HEADING_ID = Identifier.fromNamespaceAndPath("graphene-ui", "hud_heading");
    private static final FontDescription HEADING_FONT = new FontDescription.Resource(HEADING_ID);
    private static final int[][] AROUND = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2}};
    /** The room the HUD needs, in pixels of the font. */
    private static final int LEAST_WIDTH = 400;
    private static final int LEAST_HEIGHT = 240;
    private static final int FAINTEST_TEXT = 4;

    private final GuiGraphicsExtractor gui;
    private final Font font;
    private final int guiScale;
    private final int pixel;
    private final int windowWidth;
    private final int windowHeight;
    private final int width;
    private final int height;
    private final double alpha;

    private HudCanvas(GuiGraphicsExtractor gui, Font font, int guiScale, int pixel, int windowWidth, int windowHeight, double alpha) {
        this.gui = gui;
        this.font = font;
        this.guiScale = guiScale;
        this.pixel = pixel;
        this.windowWidth = windowWidth;
        this.windowHeight = windowHeight;
        width = windowWidth * UNIT / pixel;
        height = windowHeight * UNIT / pixel;
        this.alpha = alpha;
    }

    /** The whole window. */
    public static HudCanvas of(GuiGraphicsExtractor gui) {
        Minecraft client = Minecraft.getInstance();
        Window window = client.getWindow();
        return of(gui, client.font, window.getWidth(), window.getHeight(), window.getGuiScale());
    }

    static HudCanvas of(GuiGraphicsExtractor gui, Font font, int windowWidth, int windowHeight, int guiScale) {
        int pixel = pixelFor(windowWidth, windowHeight, guiScale);
        return new HudCanvas(gui, font, guiScale, pixel, windowWidth, windowHeight, 1.0D);
    }

    /** Window pixels in one pixel of the font: the GUI scale, or less where the window would not hold 400x240 of them. */
    public static int pixelFor(int windowWidth, int windowHeight, int guiScale) {
        return Math.max(1, Math.min(guiScale, Math.min(windowWidth / LEAST_WIDTH, windowHeight / LEAST_HEIGHT)));
    }

    /** The same canvas, drawing everything fainter. */
    public HudCanvas faded(double factor) {
        return new HudCanvas(gui, font, guiScale, pixel, windowWidth, windowHeight, alpha * factor);
    }

    public GuiGraphicsExtractor gui() {
        return gui;
    }

    public Font font() {
        return font;
    }

    /** The window's width in design pixels. */
    public int width() {
        return width;
    }

    /** The window's height in design pixels. */
    public int height() {
        return height;
    }

    /** Window pixels in one pixel of the font. */
    public int pixel() {
        return pixel;
    }

    /** GUI pixels (vanilla's own HUD) as design pixels. */
    public double fromGui(double guiPixels) {
        return guiPixels * guiScale * UNIT / pixel;
    }

    HudArea guiToWindow(double left, double top, double wide, double tall) {
        int x = (int) Math.floor(left * guiScale);
        int y = (int) Math.floor(top * guiScale);
        return new HudArea(x, y, (int) Math.ceil((left + wide) * guiScale) - x, (int) Math.ceil((top + tall) * guiScale) - y);
    }

    /** A rectangle in window pixels as design pixels, rounded outward. */
    public HudArea fromWindow(HudArea area) {
        int x = Math.floorDiv(area.x() * UNIT, pixel);
        int y = Math.floorDiv(area.y() * UNIT, pixel);
        return new HudArea(x, y, Math.ceilDiv(area.right() * UNIT, pixel) - x, Math.ceilDiv(area.bottom() * UNIT, pixel) - y);
    }

    /** A rectangle in design pixels as window pixels. */
    public HudArea toWindow(HudArea area) {
        int x = window(area.x());
        int y = window(area.y());
        return new HudArea(x, y, window(area.right()) - x, window(area.bottom()) - y);
    }

    /** The window pixel a design pixel's edge lands on. */
    public int window(double designPixels) {
        return window(designPixels, pixel);
    }

    static int window(double designPixels, int pixel) {
        return (int) Math.round(designPixels * pixel / UNIT);
    }

    /** {@code argb} carries its own opacity. */
    public void fill(double x, double y, double wide, double tall, int argb) {
        int color = HudColors.faded(argb, alpha);
        if (color >>> 24 == 0 || wide <= 0 || tall <= 0) return;
        gui.pose().pushMatrix();
        gui.pose().scale(1.0F / guiScale, 1.0F / guiScale);
        gui.fill(window(x), window(y), window(x + wide), window(y + tall), color);
        gui.pose().popMatrix();
    }

    /**
     * Many rectangles, as x, y, wide, tall in font pixels from ({@code x}, {@code y}): a shape that is no rectangle,
     * drawn under one transform.
     */
    public void rects(int[] rects, double x, double y, int argb) {
        int color = HudColors.faded(argb, alpha);
        if (color >>> 24 == 0) return;
        gui.pose().pushMatrix();
        gui.pose().scale(1.0F / guiScale, 1.0F / guiScale);
        for (int i = 0; i + 3 < rects.length; i += 4) {
            double left = x + rects[i] * UNIT;
            double top = y + rects[i + 1] * UNIT;
            gui.fill(window(left), window(top), window(left + rects[i + 2] * UNIT), window(top + rects[i + 3] * UNIT), color);
        }
        gui.pose().popMatrix();
    }

    /** An item's icon, 16 font pixels square. The game draws items opaque, also on a {@link #faded} canvas. */
    public void item(ItemStack stack, double x, double y) {
        gui.pose().pushMatrix();
        gui.pose().translate(window(x) / (float) guiScale, window(y) / (float) guiScale);
        gui.pose().scale(pixel / (float) guiScale, pixel / (float) guiScale);
        gui.fakeItem(stack, 0, 0);
        gui.pose().popMatrix();
    }

    /** The edge just inside a rectangle. */
    public void frame(double x, double y, double wide, double tall, double edge, int argb) {
        fill(x, y, wide, edge, argb);
        fill(x, y + tall - edge, wide, edge, argb);
        fill(x, y + edge, edge, tall - 2 * edge, argb);
        fill(x + wide - edge, y + edge, edge, tall - 2 * edge, argb);
    }

    /** The edge just outside a rectangle, {@code from} pixels away from it. */
    public void ring(double x, double y, double wide, double tall, double from, double edge, int argb) {
        double out = from + edge;
        frame(x - out, y - out, wide + 2 * out, tall + 2 * out, edge, argb);
    }

    /** A filled rectangle with the set's 2 px dark edge round it. */
    public void outlinedFill(double x, double y, double wide, double tall, int argb) {
        fill(x - 2, y - 2, wide + 4, tall + 4, HudColors.OUTLINE);
        fill(x, y, wide, tall, argb);
    }

    public void icon(HudIcon icon, double x, double y, int argb) {
        icon.draw(this, x, y, argb);
    }

    /** One line whose 20 px line box starts at {@code y}. */
    public void text(FormattedCharSequence line, double x, double y, int argb) {
        glyphs(line, x, y + 2, 1, argb);
    }

    public void text(Component line, double x, double y, int argb) {
        text(line.getVisualOrderText(), x, y, argb);
    }

    /** One line that stands on the game, with the set's dark outline. */
    public void outlinedText(FormattedCharSequence line, double x, double y, int argb) {
        // Words with a colour of their own keep it, but their outline is dark.
        FormattedCharSequence plain = sink -> line.accept((index, style, letter) -> sink.accept(index, style.withColor((TextColor) null), letter));
        for (int[] around : AROUND) glyphs(plain, x + around[0], y + 2 + around[1], 1, HudColors.OUTLINE);
        glyphs(line, x, y + 2, 1, argb);
    }

    public void outlinedText(Component line, double x, double y, int argb) {
        outlinedText(line.getVisualOrderText(), x, y, argb);
    }

    /** One line twice as large; its line box is {@link #BIG_LINE} high. */
    public void bigText(Component line, double x, double y, int argb) {
        glyphs(line.getVisualOrderText(), x, y + 2, 2, argb);
    }

    /** One line in the heading font; its line box is {@link #HEADING_LINE} high. */
    public void heading(Component line, double x, double y, int argb) {
        headingLine(headingText(line).getVisualOrderText(), x, y, argb);
    }

    void headingLine(FormattedCharSequence line, double x, double y, int argb) {
        glyphs(line, x + 1, y - 1, 1, argb);
    }

    /** {@code line} in the heading font. */
    public static Component headingText(Component line) {
        return line.copy().withStyle(style -> style.withFont(HEADING_FONT));
    }

    public int textWidth(FormattedCharSequence line) {
        return font.width(line) * UNIT;
    }

    public int textWidth(FormattedText line) {
        return font.width(line) * UNIT;
    }

    public int headingWidth(Component line) {
        return 1 + textWidth(headingText(line));
    }

    /** The text as lines no wider than {@code wide}. A word too wide for a line is broken, never cut. */
    public List<FormattedCharSequence> wrap(FormattedText text, int wide) {
        return font.split(text, Math.max(1, wide / UNIT));
    }

    /** A player's face with their hat, square. */
    public void face(PlayerSkin skin, double x, double y, int size) {
        int color = HudColors.faded(0xFFFFFFFF, alpha);
        if (color >>> 24 == 0) return;
        gui.pose().pushMatrix();
        gui.pose().scale(1.0F / guiScale, 1.0F / guiScale);
        PlayerFaceExtractor.extractRenderState(gui, skin, window(x), window(y), window(x + size) - window(x), color);
        gui.pose().popMatrix();
    }

    /** A whole texture stretched over a rectangle, nearest neighbour. */
    public void image(Identifier texture, double x, double y, double wide, double tall) {
        int color = HudColors.faded(0xFFFFFFFF, alpha);
        if (color >>> 24 == 0) return;
        int left = window(x);
        int top = window(y);
        int across = window(x + wide) - left;
        int down = window(y + tall) - top;
        gui.pose().pushMatrix();
        gui.pose().scale(1.0F / guiScale, 1.0F / guiScale);
        gui.blit(RenderPipelines.GUI_TEXTURED, texture, left, top, 0.0F, 0.0F, across, down, across, down, color);
        gui.pose().popMatrix();
    }

    private void glyphs(FormattedCharSequence line, double x, double y, int scale, int argb) {
        int color = HudColors.faded(argb, alpha);
        // The font renderer takes a nearly clear colour for an opaque one.
        if (color >>> 24 < FAINTEST_TEXT) return;
        gui.pose().pushMatrix();
        gui.pose().translate(window(x) / (float) guiScale, window(y) / (float) guiScale);
        gui.pose().scale(scale * pixel / (float) guiScale, scale * pixel / (float) guiScale);
        gui.text(font, line, 0, 0, color, false);
        gui.pose().popMatrix();
    }
}
