package tytoo.grapheneui.api.radial;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import tytoo.grapheneui.api.hud.HidesGameHud;
import tytoo.grapheneui.api.hud.HudArea;
import tytoo.grapheneui.api.hud.HudButton;
import tytoo.grapheneui.api.hud.HudCanvas;
import tytoo.grapheneui.api.hud.HudColors;
import tytoo.grapheneui.api.hud.HudKey;
import tytoo.grapheneui.api.theme.VantablackTheme;
import tytoo.grapheneui.internal.mixin.MouseHandlerAccessor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * An angular radial menu drawn with the HUD set: up to eight plum tiles round a hub, inside a gold rim, chosen by the direction of the mouse, so
 * there is no small thing to hit. A click takes the lit tile; so does letting go of {@link #holdKey the key that opened
 * it}, a number key, or Enter. A {@link RadialMenu#quiet quiet} menu shows nothing as chosen until one of these points at
 * it. The screen only reports what was chosen: the caller decides what that means, and a server
 * checks it. It neither closes nor changes by itself; call {@link #update} or {@link #onClose}. The same choice is not
 * reported twice within a second unless {@link #update} answers it first.
 */
public class RadialScreen extends Screen implements HidesGameHud {
    private static final int UNIT = HudCanvas.UNIT;
    private static final long ANSWER_WAIT_MILLIS = 1000L;
    private static final int STATUS_LINE = 10;
    private static final int BUTTON_TALL = 22;
    /** A click this far past the ring still counts; further out it takes nothing. */
    private static final int CLICK_SPARE = 4;
    /** Font pixels kept beside the ring for the status line and the buttons. */
    private static final int SIDE = 50;
    private static final int SHADE = VantablackTheme.alpha(VantablackTheme.OUTLINE, 0x57);
    private static final int TILE = HudColors.faded(HudColors.HOLLOW, 0.92D);
    private static final int TILE_EMPTY = HudColors.faded(HudColors.TRACK, 0.96D);
    private static final int BEVEL_LIGHT = VantablackTheme.THUMB;
    private static final int BEVEL_DARK = VantablackTheme.WHEEL_SHADE;
    private static final int BEVEL_FAINT = VantablackTheme.ROW_EDGE;
    private static final int RIM_GOLD = VantablackTheme.GOLD_DIM;
    private static final int HUB_BEVEL_LIGHT = VantablackTheme.SIDE;
    private static final int LENS_PRESSED = VantablackTheme.GOLD_LIGHT;
    /** The plus of an empty tile and the magnifying glass of the hub, in squares of 3 design pixels. */
    private static final int ART = 3;
    private static final String[] PLUS = {"..#..", "..#..", "#####", "..#..", "..#.."};
    private static final String[] LENS = {"..###....", ".#...#...", "#.....#..", "#.....#..", "#.....#..", ".#...##..",
        "..###.##.", ".......##", "........#"};
    /** The small triangle of something going on right now. */
    private static final String[] LIVE = {"#....", "##...", "###..", "####.", "###..", "##...", "#...."};

    private final BiConsumer<RadialScreen, String> onEntry;
    private final BiConsumer<RadialScreen, String> onAction;
    private RadialMenu menu;
    private KeyMapping holdKey;
    private boolean holding;
    private int page;
    /** The slot the keys or the mouse last lit. */
    private int focused;
    /** The slot the mouse points at right now, or -1. */
    private int pointed = -1;
    /** Whether the keys chose the lit slot since the mouse last moved, which a quiet menu shows like pointing. */
    private boolean steering;
    /** The choice reported last, and until when it is not reported again. */
    private String asked = "";
    private long askedUntil;
    /** Keys that are down, so a key's own repeats take nothing. */
    private final Set<Integer> down = new HashSet<>();
    /** Whether the opening key has not been let go yet; until then its presses are its own repeats. */
    private boolean openerDown;
    private List<Button> buttons = List.of();
    /** The column the status line and the buttons stand in, where the mouse points at no tile. */
    private HudArea beside;
    /** The words of the eight tiles, laid out once for a page and a size. */
    private final TileText[] words = new TileText[RadialGeometry.SLOTS];
    private final String[] wordsOf = new String[RadialGeometry.SLOTS];

    private record Button(String action, int pageStep, HudArea area) {
    }

    /** {@code onEntry} and {@code onAction} get this screen and the id of what was chosen. */
    public RadialScreen(RadialMenu menu, BiConsumer<RadialScreen, String> onEntry, BiConsumer<RadialScreen, String> onAction) {
        super(menu.title());
        this.menu = menu;
        this.onEntry = onEntry;
        this.onAction = onAction;
        light(menu.focus());
    }

    /**
     * Letting this key go while a tile is pointed at takes it. Call before the screen is shown: opening a screen lets
     * every key go, so only now is it known whether the player still holds it. A tap leaves the menu open.
     */
    public RadialScreen holdKey(KeyMapping key) {
        holdKey = key;
        holding = key.isDown();
        openerDown = holding;
        return this;
    }

    public RadialMenu menu() {
        return menu;
    }

    /** The id of the lit entry, or empty. */
    public String litEntry() {
        RadialEntry entry = entryAt(focused);
        return entry == null ? "" : entry.id();
    }

    public int page() {
        return page;
    }

    public int pages() {
        return Math.max(1, Math.ceilDiv(menu.entries().size(), RadialGeometry.SLOTS));
    }

    /**
     * New content, keeping the lit entry. If what the tile under the cursor stands for changed (its id, detail or hint),
     * a held key takes nothing anymore.
     */
    public void update(RadialMenu next) {
        // While a key is held, what letting go would take is what lies under the cursor, whether or not it has moved.
        if (holding) pointAtCursor();
        RadialEntry under = pointed < 0 ? null : entryAt(pointed);
        String lit = litEntry();
        // Beside the ring the cursor takes by direction once a button is gone, so a hold there ends with any new content.
        if (holding && aside(cursorX(), cursorY())) holding = false;
        menu = next;
        asked = "";
        buttons = List.of();
        light(lit.isEmpty() ? next.focus() : lit);
        if (holding) pointAtCursor();
        if (!sameChoice(under, pointed < 0 ? null : entryAt(pointed))) {
            pointed = -1;
            holding = false;
        }
    }

    private static boolean sameChoice(RadialEntry one, RadialEntry other) {
        if (one == null || other == null) return one == other;
        return one.id().equals(other.id()) && one.detail().equals(other.detail()) && one.hint().equals(other.hint());
    }

    @Override
    protected void init() {
        // A new window size moves the buttons; the next frame says where they are.
        buttons = List.of();
        beside = null;
    }

    private void light(String id) {
        page = Math.min(page, pages() - 1);
        for (int i = 0; i < menu.entries().size(); i++) {
            if (menu.entries().get(i).id().equals(id)) {
                page = i / RadialGeometry.SLOTS;
                focused = i % RadialGeometry.SLOTS;
                return;
            }
        }
        if (entryAt(focused) == null) focused = 0;
    }

    private RadialEntry entryAt(int slot) {
        int index = page * RadialGeometry.SLOTS + slot;
        return slot >= 0 && index < menu.entries().size() ? menu.entries().get(index) : null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, width, height, SHADE);
    }

    // ----- drawing -----

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        HudCanvas canvas = HudCanvas.of(graphics);
        Dial dial = dial(canvas.width(), canvas.height());
        layWords(canvas, dial.ring());
        for (int slot = 0; slot < RadialGeometry.SLOTS; slot++) tile(canvas, dial, slot);
        RadialGeometry.Rim rim = dial.ring().rim();
        canvas.rects(rim.dark(), dial.cx(), dial.cy(), HudColors.OUTLINE);
        canvas.rects(rim.gold(), dial.cx(), dial.cy(), RIM_GOLD);
        hub(canvas, dial);
        side(canvas, dial);
    }

    /** The ring as large as the window holds it, and where its middle is, in design pixels. */
    private record Dial(RadialGeometry ring, double cx, double cy) {
    }

    private static Dial dial(double canvasWidth, double canvasHeight) {
        int wide = (int) canvasWidth / UNIT;
        int tall = (int) canvasHeight / UNIT;
        int across = (int) ((wide / 2 - SIDE) / RadialGeometry.STRETCH);
        RadialGeometry ring = RadialGeometry.of(Math.min((tall - 8) / 2, across));
        return new Dial(ring, even(canvasWidth / 2.0D), even(canvasHeight / 2.0D));
    }

    private static Dial dial(Window window) {
        int pixel = pixel(window);
        return dial(window.getWidth() * UNIT / pixel, window.getHeight() * UNIT / pixel);
    }

    /** The middle of a slot's tile, in window pixels. */
    public RadialGeometry.Point tileCentre(int slot) {
        Window window = Minecraft.getInstance().getWindow();
        int pixel = pixel(window);
        Dial dial = dial(window);
        RadialGeometry.Point tile = dial.ring().centre(slot);
        return new RadialGeometry.Point((int) Math.round((dial.cx() + tile.x() * UNIT) * pixel / UNIT),
                (int) Math.round((dial.cy() + tile.y() * UNIT) * pixel / UNIT));
    }

    /** A design pixel on the font's grid. */
    private static double even(double designPixels) {
        return Math.floor(designPixels / UNIT) * UNIT;
    }

    /** Lays a tile's words out again only when its name or the ring's size changed. */
    private void layWords(HudCanvas canvas, RadialGeometry ring) {
        for (int slot = 0; slot < RadialGeometry.SLOTS; slot++) {
            RadialEntry entry = entryAt(slot);
            if (entry == null || entry.vacant()) continue;
            RadialEntry.Picture picture = entry.picture();
            String name = entry.label().getString();
            String of = ring.outer() + "/" + (picture == null ? "" : picture.width() + "x" + picture.height()) + "/" + name;
            if (of.equals(wordsOf[slot])) continue;
            wordsOf[slot] = of;
            words[slot] = picture == null
                    ? TileText.of(ring.rows(slot), ring.outer(), ring.centre(slot), name, canvas.font()::width)
                    : TileText.picture(ring.rows(slot), ring.outer(), ring.centre(slot), name, canvas.font()::width,
                            picture.width(), picture.height());
        }
    }

    private void tile(HudCanvas canvas, Dial dial, int slot) {
        RadialGeometry.Tile shape = dial.ring().tile(slot);
        double cx = dial.cx();
        double cy = dial.cy();
        RadialEntry entry = entryAt(slot);
        boolean empty = entry == null || entry.vacant();
        boolean lit = entry != null && lit(slot);
        canvas.rects(shape.edge(), cx, cy, HudColors.OUTLINE);
        if (lit) {
            canvas.rects(shape.body(), cx, cy, HudColors.SLOT_LIGHT);
            canvas.rects(shape.ring(), cx, cy, HudColors.GOLD);
        } else if (empty) {
            canvas.rects(shape.body(), cx, cy, TILE_EMPTY);
            canvas.rects(shape.sunk(), cx, cy, BEVEL_DARK);
        } else {
            canvas.rects(shape.body(), cx, cy, TILE);
            canvas.rects(shape.light(), cx, cy, BEVEL_LIGHT);
            canvas.rects(shape.shade(), cx, cy, BEVEL_DARK);
            canvas.rects(shape.faint(), cx, cy, BEVEL_FAINT);
        }
        if (entry == null) return;
        if (!entry.vacant()) {
            words(canvas, dial, slot, entry);
            return;
        }
        RadialGeometry.Point middle = dial.ring().centre(slot);
        double half = PLUS.length * ART / 2.0D;
        canvas.bitmap(cx + middle.x() * UNIT - half, cy + middle.y() * UNIT - half, ART, HudColors.LABEL, PLUS);
    }

    /**
     * Whether a slot is drawn as chosen. While the opening key is held, only what letting go would take is, and a quiet
     * menu never lights what nothing points at.
     */
    private boolean lit(int slot) {
        if (slot != focused) return false;
        if (menu.quiet()) return pointed >= 0 || steering;
        return !(holding && pointed < 0);
    }

    /** The icon or picture, the state's mark, and the name, all inside the tile. A quiet picture is named only when lit. */
    private void words(HudCanvas canvas, Dial dial, int slot, RadialEntry entry) {
        TileText text = words[slot];
        double x = dial.cx() + text.iconX() * UNIT;
        double y = dial.cy() + text.iconY() * UNIT;
        if (entry.picture() != null) {
            double right = x + text.iconWide() * UNIT;
            double bottom = y + text.iconTall() * UNIT;
            int scale = Minecraft.getInstance().getWindow().getGuiScale();
            entry.picture().painter().paint(canvas.gui(), canvas.window(x) / scale, canvas.window(y) / scale,
                    canvas.window(right) / scale, canvas.window(bottom) / scale, lit(slot));
        } else if (!entry.icon().isEmpty()) {
            canvas.item(entry.icon(), x, y);
        }
        if (entry.mark() == RadialEntry.Mark.LIVE) {
            canvas.bitmap(x - 3 * UNIT, y, UNIT, HudColors.GREEN, LIVE);
        } else if (entry.mark() == RadialEntry.Mark.CHOSEN) {
            canvas.fill(x - UNIT, y, 5 * UNIT, 5 * UNIT, HudColors.OUTLINE);
            canvas.fill(x, y + UNIT, 3 * UNIT, 3 * UNIT, HudColors.GOLD);
        }
        if (menu.quiet() && entry.picture() != null && !lit(slot)) return;
        int color = !entry.enabled() ? HudColors.LABEL
                : entry.mark() == RadialEntry.Mark.LIVE ? HudColors.GREEN : lit(slot) ? HudColors.GOLD : HudColors.TEXT;
        for (TileText.Line line : text.lines()) {
            canvas.text(Component.literal(line.text()), dial.cx() + line.x() * UNIT, dial.cy() + (line.y() - 1) * UNIT, color);
        }
    }

    /** With a centre choice the hub is a button with a magnifying glass; without one it says what the lit tile is. */
    private void hub(HudCanvas canvas, Dial dial) {
        RadialGeometry.Hub shape = RadialGeometry.hub();
        double cx = dial.cx();
        double cy = dial.cy();
        boolean button = menu.centre() != null;
        boolean over = button && overHub(cursorX(), cursorY(), dial);
        boolean down = over && leftPressed();
        canvas.rects(shape.seat(), cx, cy, HudColors.OUTLINE);
        canvas.rects(shape.edge(), cx, cy, HudColors.OUTLINE);
        canvas.rects(shape.face(), cx, cy, down ? HudColors.TRACK : over ? HudColors.PANEL : HudColors.HOLLOW);
        if (over) {
            canvas.rects(shape.ring(), cx, cy, down ? RIM_GOLD : HudColors.GOLD);
        } else {
            canvas.rects(shape.light(), cx, cy, HUB_BEVEL_LIGHT);
            canvas.rects(shape.shade(), cx, cy, HudColors.PANEL);
        }
        if (button) {
            double top = cy - 12 + (down ? UNIT : 0);
            canvas.bitmap(cx - 12, top, ART, down ? LENS_PRESSED : over ? HudColors.GOLD : HudColors.STATUS, LENS);
            return;
        }
        RadialEntry entry = entryAt(focused);
        if (entry == null || menu.quiet() && !lit(focused)) return;
        // The tile already names it, unless the name was too long for it.
        boolean unnamed = words[focused] != null && words[focused].cut();
        List<HubText.Part> parts = new ArrayList<>();
        if (unnamed) parts.add(new HubText.Part(entry.label().getString(), HudColors.TEXT, 2));
        if (!entry.detail().getString().isEmpty()) {
            parts.add(new HubText.Part(entry.detail().getString(), entry.enabled() ? HudColors.STATUS : HudColors.RED,
                    unnamed ? 1 : 2));
        }
        if (!entry.hint().getString().isEmpty()) {
            parts.add(new HubText.Part(entry.hint().getString(), HudColors.GOLD, unnamed ? 1 : 2));
        }
        say(canvas, dial, parts);
    }

    private static void say(HudCanvas canvas, Dial dial, List<HubText.Part> parts) {
        for (HubText.Line line : HubText.of(parts, canvas.font()::width)) {
            canvas.text(Component.literal(line.text()), even(dial.cx() - line.width() * UNIT / 2.0D),
                    dial.cy() + (line.y() - 1) * UNIT, line.color());
        }
    }

    /** Whether a point, in design pixels, is on the hub. */
    private static boolean overHub(double x, double y, Dial dial) {
        return RadialGeometry.inHub((x - dial.cx()) / UNIT, (y - dial.cy()) / UNIT, 0);
    }

    /** Beside the ring: the status line, the actions one under the other, and the pager. */
    private void side(HudCanvas canvas, Dial dial) {
        double left = dial.cx() + (dial.ring().halfWidth() + RadialGeometry.RIM + 4) * UNIT;
        List<HudKey> keys = new ArrayList<>();
        int widest = 0;
        for (RadialMenu.Action action : menu.actions()) {
            HudKey key = action.key() == 0 ? null
                    : HudKey.label(InputConstants.Type.KEYBOARD.getOrCreate(action.key()).getDisplayName());
            keys.add(key);
            widest = Math.max(widest, buttonWide(canvas, key, action.label()));
        }
        boolean paged = pages() > 1;
        Component number = Component.literal((page + 1) + "/" + pages());
        if (paged) {
            widest = Math.max(widest, buttonWide(canvas, null, Component.literal("\u2039"))
                    + buttonWide(canvas, null, Component.literal("\u203a")) + canvas.textWidth(number) + 8 * UNIT);
        }
        // In a window too narrow for them beside the ring, the buttons come in over its edge.
        left = Math.max(2 * UNIT, Math.min(left, even(canvas.width() - widest - 2 * UNIT)));
        int room = (int) (canvas.width() - left) - 2 * UNIT;
        List<FormattedCharSequence> status = menu.status().getString().isEmpty() ? List.of() : canvas.wrap(menu.status(), room);
        int statusTall = status.isEmpty() ? 0 : status.size() * STATUS_LINE + 4;
        int tall = statusTall + keys.size() * (BUTTON_TALL + 2) + (paged ? BUTTON_TALL : 0);
        double top = even(dial.cy() - tall * UNIT / 2.0D);
        double y = top;
        double right = left;
        for (FormattedCharSequence line : status) {
            canvas.outlinedText(line, left, y, menu.statusBad() ? HudColors.RED : HudColors.GREEN);
            right = Math.max(right, left + canvas.textWidth(line));
            y += STATUS_LINE * UNIT;
        }
        if (!status.isEmpty()) y += 4 * UNIT;
        double mouseX = toDesign(minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()));
        double mouseY = toDesign(minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()));
        List<Button> drawn = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            RadialMenu.Action action = menu.actions().get(i);
            drawn.add(button(canvas, keys.get(i), action.label(), action.id(), 0, left, y, mouseX, mouseY));
            y += (BUTTON_TALL + 2) * UNIT;
        }
        if (paged) {
            Button back = button(canvas, null, Component.literal("‹"), "", -1, left, y, mouseX, mouseY);
            double x = back.area().right() + 4 * UNIT;
            canvas.outlinedText(number, x, y + 4 * UNIT, HudColors.LABEL);
            x += canvas.textWidth(number) + 4 * UNIT;
            drawn.add(back);
            drawn.add(button(canvas, null, Component.literal("›"), "", 1, x, y, mouseX, mouseY));
        }
        for (Button button : drawn) right = Math.max(right, button.area().right());
        buttons = drawn;
        beside = tall == 0 ? null : new HudArea((int) left, (int) top, (int) (right - left), tall * UNIT);
    }

    private static int buttonWide(HudCanvas canvas, HudKey key, Component label) {
        return canvas.textWidth(label) + (key == null ? 10 * UNIT : key.width(canvas) + 12 * UNIT);
    }

    /** Draws one button, with the key that does the same as a key cap, and says where it is. */
    private static Button button(HudCanvas canvas, HudKey key, Component label, String action, int pageStep, double x, double y,
            double mouseX, double mouseY) {
        HudArea area = new HudArea((int) x, (int) y, buttonWide(canvas, key, label), BUTTON_TALL * UNIT);
        boolean over = contains(area, mouseX, mouseY);
        int sunk = HudButton.draw(canvas, area, over, over && leftPressed());
        double textX = area.x() + 5 * UNIT;
        if (key != null) {
            key.draw(canvas, area.x() + 3 * UNIT, area.y() + 3 * UNIT + sunk);
            textX = area.x() + 3 * UNIT + key.width(canvas) + 4 * UNIT;
        }
        canvas.text(label, textX, area.y() + 5 * UNIT + sunk, over ? HudColors.GOLD : HudColors.TEXT);
        return new Button(action, pageStep, area);
    }

    /** The middle of an action's button in window pixels, or null before it has been drawn. */
    public RadialGeometry.Point actionCentre(String id) {
        int pixel = pixel(Minecraft.getInstance().getWindow());
        for (Button button : buttons) {
            if (button.pageStep() != 0 || !button.action().equals(id)) continue;
            HudArea area = button.area();
            return new RadialGeometry.Point((area.x() + area.width() / 2) * pixel / UNIT, (area.y() + area.height() / 2) * pixel / UNIT);
        }
        return null;
    }

    // ----- input -----

    private static int pixel(Window window) {
        return HudCanvas.pixelFor(window.getWidth(), window.getHeight(), window.getGuiScale());
    }

    private static double toDesign(double guiPixels) {
        Window window = Minecraft.getInstance().getWindow();
        return guiPixels * window.getGuiScale() * UNIT / pixel(window);
    }

    private static boolean contains(HudArea area, double x, double y) {
        return x >= area.x() && y >= area.y() && x < area.right() && y < area.bottom();
    }

    private Button buttonAt(double designX, double designY) {
        for (Button button : buttons) {
            if (contains(button.area(), designX, designY)) return button;
        }
        return null;
    }

    private void point(double guiX, double guiY) {
        double x = toDesign(guiX);
        double y = toDesign(guiY);
        Dial dial = dial(Minecraft.getInstance().getWindow());
        int slot = aside(x, y) ? -1 : RadialGeometry.pointedAt((x - dial.cx()) / UNIT, (y - dial.cy()) / UNIT);
        pointed = entryAt(slot) == null ? -1 : slot;
        if (pointed >= 0) focus(pointed);
    }

    private void pointAtCursor() {
        Minecraft client = Minecraft.getInstance();
        Window window = client.getWindow();
        point(client.mouseHandler.getScaledXPos(window), client.mouseHandler.getScaledYPos(window));
    }

    /** Whether a point is on the column beside the ring, in design pixels. */
    private boolean aside(double x, double y) {
        return buttonAt(x, y) != null || beside != null && contains(beside.grown(2 * UNIT), x, y);
    }

    private static double cursorX() {
        Minecraft client = Minecraft.getInstance();
        return toDesign(client.mouseHandler.getScaledXPos(client.getWindow()));
    }

    private static double cursorY() {
        Minecraft client = Minecraft.getInstance();
        return toDesign(client.mouseHandler.getScaledYPos(client.getWindow()));
    }

    private static boolean leftPressed() {
        MouseButtonInfo held = ((MouseHandlerAccessor) Minecraft.getInstance().mouseHandler).graphene$activeButton();
        return held != null && held.button() == InputConstants.MOUSE_BUTTON_LEFT;
    }

    private void focus(int slot) {
        if (focused == slot) return;
        focused = slot;
        triggerImmediateNarration(false);
    }

    private void turnPage(int step) {
        if (pages() < 2) return;
        page = Math.floorMod(page + step, pages());
        focused = 0;
        pointed = -1;
        // Light what the resting cursor is on in the new page: letting a held key go would take it.
        pointAtCursor();
        triggerImmediateNarration(false);
    }

    /** Reports the entry in a slot. */
    private void take(int slot) {
        RadialEntry entry = entryAt(slot);
        if (entry == null || !entry.enabled() || !ask("entry " + entry.id())) return;
        // One hold takes one entry: a click or a number while holding leaves nothing for letting go.
        holding = false;
        onEntry.accept(this, entry.id());
    }

    private void act(String action) {
        if (ask("action " + action)) onAction.accept(this, action);
    }

    /** Whether this choice is to be reported: not while the same one still waits for its answer. If so, it clicks. */
    private boolean ask(String choice) {
        if (choice.equals(asked) && Util.getMillis() < askedUntil) return false;
        asked = choice;
        askedUntil = Util.getMillis() + ANSWER_WAIT_MILLIS;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
        return true;
    }

    @Override
    public void mouseMoved(double x, double y) {
        steering = false;
        point(x, y);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT && event.button() != InputConstants.MOUSE_BUTTON_RIGHT) return false;
        Button button = buttonAt(toDesign(event.x()), toDesign(event.y()));
        if (button != null) {
            if (button.pageStep() != 0) turnPage(button.pageStep());
            else act(button.action());
            return true;
        }
        point(event.x(), event.y());
        Dial dial = dial(Minecraft.getInstance().getWindow());
        // A click that misses a button beside the wheel must not take whatever lies in that direction.
        double dx = (toDesign(event.x()) - dial.cx()) / UNIT;
        double dy = (toDesign(event.y()) - dial.cy()) / UNIT;
        if (pointed >= 0 && dial.ring().onWheel(dx, dy, CLICK_SPARE)) take(pointed);
        else if (pointed < 0 && menu.centre() != null && RadialGeometry.inHub(dx, dy, 0)) act(menu.centre().id());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (holdKey != null && holdKey.matchesMouse(event)) openerDown = false;
        if (!holding || !holdKey.matchesMouse(event)) return false;
        holding = false;
        // A window that loses focus lets go of every button: that is not the player's choice.
        if (!minecraft.isWindowActive()) return true;
        point(event.x(), event.y());
        if (pointed >= 0) take(pointed);
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        down.remove(event.key());
        if (holdKey != null && holdKey.matches(event)) openerDown = false;
        if (!holding || !holdKey.matches(event)) return false;
        holding = false;
        // As for a button: a release the window sends on losing focus takes nothing.
        if (!minecraft.isWindowActive()) return true;
        // As for a held button: what is under the cursor now, also when no movement was reported for it.
        pointAtCursor();
        if (pointed >= 0) take(pointed);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (scrollY == 0) return false;
        turnPage(scrollY < 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE) return super.keyPressed(event);
        boolean repeat = !down.add(key);
        // The held opening key repeats; it takes only when let go, and never as a number or an action.
        if (openerDown && holdKey.matches(event)) return true;
        for (RadialMenu.Action action : menu.actions()) {
            if (action.key() != 0 && action.key() == key) {
                if (!repeat) act(action.id());
                return true;
            }
        }
        if (key >= InputConstants.KEY_1 && key < InputConstants.KEY_1 + RadialGeometry.SLOTS) {
            int slot = key - InputConstants.KEY_1;
            if (!repeat && entryAt(slot) != null) {
                steering = true;
                focus(slot);
                take(slot);
            }
            return true;
        }
        switch (key) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> {
                // Only what is shown as chosen.
                if (!repeat && lit(focused)) take(focused);
            }
            // Steering with keys replaces the hold-and-let-go gesture, so what they light is shown and Enter takes it.
            case InputConstants.KEY_RIGHT, InputConstants.KEY_DOWN, InputConstants.KEY_TAB -> {
                holding = false;
                step(1);
            }
            case InputConstants.KEY_LEFT, InputConstants.KEY_UP -> {
                holding = false;
                step(-1);
            }
            case InputConstants.KEY_PAGEDOWN -> turnPage(1);
            case InputConstants.KEY_PAGEUP -> turnPage(-1);
            default -> {
                return super.keyPressed(event);
            }
        }
        return true;
    }

    /** The next filled slot round the wheel. */
    private void step(int direction) {
        // In a quiet menu with nothing lit, the first key lights where it stands.
        boolean light = menu.quiet() && !lit(focused) && entryAt(focused) != null;
        steering = true;
        if (light) return;
        for (int i = 1; i < RadialGeometry.SLOTS; i++) {
            int slot = Math.floorMod(focused + direction * i, RadialGeometry.SLOTS);
            if (entryAt(slot) != null) {
                focus(slot);
                return;
            }
        }
    }

    @Override
    protected void updateNarrationState(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, menu.title());
        RadialEntry entry = entryAt(focused);
        if (entry == null) return;
        output.add(NarratedElementType.POSITION, Component.literal(Integer.toString(focused + 1)));
        output.add(NarratedElementType.HINT, Component.empty().append(entry.label()).append(". ")
                .append(entry.detail()).append(". ").append(entry.hint()));
    }
}
