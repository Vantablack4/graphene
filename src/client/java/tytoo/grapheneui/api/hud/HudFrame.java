package tytoo.grapheneui.api.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * One frame of the HUD set, shared by every mod that draws in it. It decides where each HUD stands, so that none covers
 * another, the crosshair, the hotbar and what is round it, chat, the scoreboard, boss bars, effects, pop-up notices or
 * subtitles, and who may stand at a place that only holds one. Where there is no room, a panel gets narrower and its text
 * wraps; text never gets smaller. Only as a last resort it covers something: first what comes and goes, such as chat.
 *
 * <pre>{@code
 * HudFrame frame = HudFrame.of(gui);
 * if (HudFrame.visible(client)) frame.panel(OWNER, HudSpot.LOOK, 0, panel, List.of(HudPrompt.of(text, HudKey.USE)));
 * }</pre>
 */
public final class HudFrame {
    /** From the window's edges to what stands at them. */
    public static final int EDGE = 32;
    /** The least of that when something has to move. */
    public static final int LEAST_EDGE = 8;
    /** Between two HUDs, and between a HUD and the game's own. */
    public static final int BETWEEN = 16;
    /** The least of that when there is no more room. */
    private static final int LEAST_BETWEEN = 4;
    /** From the crosshair up to the top of the panel beside it. */
    static final int LOOK_RISE = 22;
    /** From the crosshair to the left edge of a full card beside it. */
    static final int LOOK_LEFT = 274;
    /** The panel beside the crosshair stays so far from it. */
    static final int CROSSHAIR = 24;
    private static final int WIDEST_PROMPT = 300;
    private static final int LEAST_PROMPT = 120;
    private static final int LEAST_WIDTH = 120;
    private static final int NARROWER = 6;
    private static final long FRESH_NANOS = 250_000_000L;
    private static final double HOTBAR_HALF = 91;

    private static final Map<String, Drawn> DRAWN = new ConcurrentHashMap<>();
    private static WeakReference<GuiGraphicsExtractor> lastGui = new WeakReference<>(null);
    private static HudFrame last;

    private final HudCanvas canvas;
    private final long since = System.nanoTime();
    /** Who asked for a place that holds one, in this frame and the one before: the highest priority has it. */
    private final Map<HudSpot, Wish> wishes = new EnumMap<>(HudSpot.class);
    private final Map<HudSpot, Wish> lastWishes;
    private final Map<HudSpot, String> holders = new EnumMap<>(HudSpot.class);
    /** The hotbar and what is round it, and the crosshair. */
    private final List<HudArea> fixed = new ArrayList<>();
    /** The game's displays that come and go. */
    private final List<HudArea> passing = new ArrayList<>();
    private final List<Taken> taken = new ArrayList<>();
    /** What was drawn in the frame before and not yet in this one, so that the order does not matter. */
    private final List<Taken> expected = new ArrayList<>();
    private boolean measured;
    private boolean hotbarGone;
    private int promptsTop;

    private record Wish(String owner, int priority) {
    }

    /** A rectangle in window pixels. */
    private record Taken(String owner, HudSpot spot, HudArea area) {
    }

    private record Drawn(String owner, HudSpot spot, HudArea area, Supplier<List<String>> lines, long nanos) {
    }

    /** A place to draw at, and the canvas to draw on. */
    public record Place(HudCanvas canvas, HudArea area) {
    }

    private HudFrame(GuiGraphicsExtractor gui, HudFrame before) {
        canvas = HudCanvas.of(gui);
        boolean fresh = before != null && since - before.since <= FRESH_NANOS;
        lastWishes = fresh ? before.wishes : Map.of();
        if (!fresh) return;
        for (Taken was : before.taken) {
            if (was.spot() == HudSpot.PROMPTS || was.spot() == null) expected.add(was);
        }
    }

    /** The frame being drawn. Render thread. */
    public static HudFrame of(GuiGraphicsExtractor gui) {
        if (lastGui.get() == gui && last != null) return last;
        last = new HudFrame(gui, last);
        lastGui = new WeakReference<>(gui);
        return last;
    }

    /** Whether the player can see a HUD now: not with F1, as a spectator or with a screen open. */
    public static boolean visible(Minecraft client) {
        return client.level != null && client.player != null && client.gui.screen() == null
                && !client.gui.hud.isHidden() && !client.player.isSpectator();
    }

    /** What the set has on screen right now. Any thread. */
    public static List<HudShown> onScreen() {
        long now = System.nanoTime();
        List<HudShown> shown = new ArrayList<>();
        for (Drawn drawn : DRAWN.values()) {
            if (now - drawn.nanos() <= FRESH_NANOS) {
                shown.add(new HudShown(drawn.owner(), drawn.spot(), drawn.area(), List.copyOf(drawn.lines().get())));
            }
        }
        return List.copyOf(shown);
    }

    /** The canvas of the whole window. */
    public HudCanvas canvas() {
        return canvas;
    }

    /** Says that no hotbar, hearts and so on are drawn this frame, so their room is free. */
    public void hotbarGone() {
        hotbarGone = true;
        measured = false;
    }

    /** {@link #panel(String, HudSpot, int, HudPanel)} with the usual priority, 0. */
    public Place panel(String owner, HudSpot spot, HudPanel panel) {
        return panel(owner, spot, 0, panel);
    }

    /** A panel and its owner's moves, when the spot is the owner's. The panel keeps clear of the moves from the start. */
    public Place panel(String owner, HudSpot spot, int priority, HudPanel panel, List<HudPrompt> prompts) {
        if (!claim(owner, spot, priority)) return null;
        prompts(owner, prompts);
        return stand(owner, spot, panel);
    }

    /**
     * Draws a panel where it belongs.
     *
     * @param owner    who draws, such as {@code mod_engineering:readout}; one panel for each owner and spot in a frame
     * @param priority who wins a spot that holds one: the highest; between equals, the first
     * @return where it stands, or null when it was not drawn because another HUD has the spot
     */
    public Place panel(String owner, HudSpot spot, int priority, HudPanel panel) {
        return claim(owner, spot, priority) ? stand(owner, spot, panel) : null;
    }

    private Place stand(String owner, HudSpot spot, HudPanel panel) {
        int wide = panel.width(canvas, Math.max(LEAST_WIDTH, spot.widest(canvas.width())));
        int least = Math.max(LEAST_WIDTH, wide * 2 / 3);
        Place place = null;
        for (int step = 0; step <= NARROWER && place == null; step++) {
            // Narrower, so its text keeps its size and wraps.
            int narrow = wide - Math.max(0, wide - least) * step / NARROWER;
            place = find(spot, narrow, panel.height(canvas, narrow), true);
        }
        if (place == null) place = find(spot, wide, panel.height(canvas, wide), false);
        if (place == null) place = find(spot, least, panel.height(canvas, least), false);
        if (place == null && spot != HudSpot.BESIDE_TOP_LEFT) place = inside(spot, wide, panel.height(canvas, wide));
        if (place == null) return null;
        take(owner, spot, place, panel::describe);
        panel.draw(place.canvas(), place.area());
        return place;
    }

    /**
     * A place for something a mod draws itself, in the pixels of the place's own canvas.
     *
     * @param lines what it says, for tools
     * @return null when another HUD has the spot or there is no room at all
     */
    public Place place(String owner, HudSpot spot, int priority, int width, int height, Supplier<List<String>> lines) {
        if (!claim(owner, spot, priority)) return null;
        Place place = find(spot, width, height, true);
        if (place == null) place = find(spot, width, height, false);
        if (place != null) take(owner, spot, place, lines);
        return place;
    }

    /** Keeps the other HUDs away from something a mod draws at a place of its own, in this canvas's pixels. */
    public void reserve(String owner, HudArea area, Supplier<List<String>> lines) {
        take(owner, null, new Place(canvas, area), lines);
    }

    /**
     * Draws an owner's moves in the bottom right corner, the next step on top. A second owner's stand above the first's.
     * Call it only when the HUD they belong to was drawn.
     */
    public void prompts(String owner, List<HudPrompt> prompts) {
        if (prompts.isEmpty() || !claim(owner, HudSpot.PROMPTS, 0)) return;
        HudPrompt.Stack stack = new HudPrompt.Stack(canvas, prompts, widestPrompt());
        HudArea wish = HudSpot.PROMPTS.wish(canvas.width(), canvas.height(), stack.width(), stack.height());
        if (promptsTop > 0) wish = new HudArea(wish.x(), promptsTop - HudPrompt.ROW_GAP - stack.height(), wish.width(), wish.height());
        HudArea room = HudSpot.PROMPTS.room(canvas.width(), canvas.height(), wish, LEAST_EDGE);
        HudArea area = HudPlaces.nearest(wish, room, gameAreas(true), BETWEEN);
        if (area == null) area = HudPlaces.nearest(wish, room, gameAreas(false), BETWEEN);
        if (area == null) area = wish;
        promptsTop = area.y();
        take(owner, HudSpot.PROMPTS, new Place(canvas, area), () -> lines(prompts));
        stack.draw(canvas, area.right(), area.y());
    }

    /** They wrap rather than reach the hotbar. */
    private int widestPrompt() {
        int corner = (int) (canvas.width() / 2 - canvas.fromGui(HOTBAR_HALF)) - BETWEEN - EDGE;
        return Math.clamp(corner, LEAST_PROMPT, WIDEST_PROMPT);
    }

    private static List<String> lines(List<HudPrompt> prompts) {
        List<String> lines = new ArrayList<>();
        for (HudPrompt prompt : prompts) {
            StringBuilder line = new StringBuilder(prompt.text().getString());
            for (HudKey key : prompt.keys()) line.append(" [").append(key.name().getString()).append(']');
            if (prompt.hold()) line.append(" %").append(Math.round(prompt.held() * 100));
            lines.add(line.toString());
        }
        return lines;
    }

    /** One HUD for each spot that holds one, and one for each owner at the others. */
    private boolean claim(String owner, HudSpot spot, int priority) {
        if (!spot.single()) {
            for (Taken one : taken) {
                if (one.spot() == spot && one.owner().equals(owner)) return false;
            }
            return true;
        }
        Wish best = wishes.get(spot);
        if (best == null || priority > best.priority()) wishes.put(spot, new Wish(owner, priority));
        if (holders.containsKey(spot)) return false;
        Wish before = lastWishes.get(spot);
        if (before != null && before.priority() > priority && !before.owner().equals(owner)) return false;
        holders.put(spot, owner);
        return true;
    }

    /** @param clearOfPassing whether to keep clear of what comes and goes, such as chat */
    private Place find(HudSpot spot, int width, int height, boolean clearOfPassing) {
        HudArea wish = spot.wish(canvas.width(), canvas.height(), width, height);
        List<HudArea> obstacles = gameAreas(clearOfPassing);
        for (Taken one : taken) obstacles.add(canvas.fromWindow(one.area()));
        for (Taken one : expected) obstacles.add(canvas.fromWindow(one.area()));
        HudArea area = HudPlaces.nearest(wish, spot.room(canvas.width(), canvas.height(), wish, EDGE), obstacles, BETWEEN);
        HudArea room = spot.room(canvas.width(), canvas.height(), wish, LEAST_EDGE);
        if (area == null) area = HudPlaces.nearest(wish, room, obstacles, BETWEEN);
        if (area == null) area = HudPlaces.nearest(wish, room, obstacles, LEAST_BETWEEN);
        return area == null ? null : new Place(canvas, area);
    }

    /** No room at all: it stays in the window, as near its own place as it can, rather than out of sight. */
    private Place inside(HudSpot spot, int width, int height) {
        HudArea wish = spot.wish(canvas.width(), canvas.height(), width, height);
        int foot = canvas.height() - LEAST_EDGE;
        for (HudArea still : gameAreas(false)) {
            if (still.y() - height - LEAST_BETWEEN >= LEAST_EDGE && still.y() > canvas.height() / 2) foot = Math.min(foot, still.y() - LEAST_BETWEEN);
        }
        int lowest = Math.max(LEAST_EDGE, foot - height);
        int rightmost = Math.max(LEAST_EDGE, canvas.width() - LEAST_EDGE - width);
        return new Place(canvas, new HudArea(Math.clamp(wish.x(), LEAST_EDGE, rightmost), Math.clamp(wish.y(), LEAST_EDGE, lowest), width, height));
    }

    private void take(String owner, HudSpot spot, Place place, Supplier<List<String>> lines) {
        HudArea window = place.canvas().toWindow(place.area());
        expected.removeIf(was -> was.owner().equals(owner) && was.spot() == spot);
        taken.add(new Taken(owner, spot, window));
        DRAWN.values().removeIf(old -> since - old.nanos() > FRESH_NANOS);
        DRAWN.put(owner + '@' + spot, new Drawn(owner, spot, window, lines, System.nanoTime()));
    }

    /** The game's own displays, in the canvas's pixels. */
    private List<HudArea> gameAreas(boolean withPassing) {
        if (!measured) {
            measured = true;
            fixed.clear();
            passing.clear();
            GuiGraphicsExtractor gui = canvas.gui();
            HudGame.Sink still = (left, top, width, height) -> fixed.add(canvas.guiToWindow(left, top, width, height));
            if (!hotbarGone) HudGame.hotbar(gui.guiWidth(), gui.guiHeight(), still);
            HudGame.crosshair(gui.guiWidth(), gui.guiHeight(), still);
            HudGame.others(Minecraft.getInstance(), gui.guiWidth(), gui.guiHeight(),
                    (left, top, width, height) -> passing.add(canvas.guiToWindow(left, top, width, height)));
        }
        List<HudArea> areas = new ArrayList<>(fixed.size() + passing.size() + taken.size() + expected.size());
        for (HudArea area : fixed) areas.add(canvas.fromWindow(area));
        if (withPassing) for (HudArea area : passing) areas.add(canvas.fromWindow(area));
        return areas;
    }
}
