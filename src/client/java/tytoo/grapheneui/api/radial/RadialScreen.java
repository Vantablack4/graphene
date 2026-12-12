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
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import tytoo.grapheneui.api.hud.HudArea;
import tytoo.grapheneui.api.hud.HudCanvas;
import tytoo.grapheneui.api.hud.HudColors;
import tytoo.grapheneui.api.hud.HudKey;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * An angular radial menu drawn with the HUD set: up to eight tiles round a hub, chosen by the direction of the mouse, so
 * there is no small thing to hit. A click takes the lit tile; so does letting go of {@link #holdKey the key that opened
 * it}, a number key, or Enter. A {@link RadialMenu#quiet quiet} menu shows nothing as chosen until one of these points at
 * it. The screen only reports what was chosen: the caller decides what that means, and a server
 * checks it. It neither closes nor changes by itself; call {@link #update} or {@link #onClose}. The same choice is not
 * reported twice within a second unless {@link #update} answers it first.
 */
public class RadialScreen extends Screen {
    private static final int UNIT = HudCanvas.UNIT;
    private static final long ANSWER_WAIT_MILLIS = 1000L;
    private static final int STATUS_LINE = 10;
    private static final int BUTTON_TALL = 18;
    /** A click this far past the ring still counts; further out it takes nothing. */
    private static final int CLICK_SPARE = 4;
    /** Font pixels kept beside the ring for the status line and the buttons. */
    private static final int SIDE = 86;
    /** The wheel is dark glass with a thin gold rim: the game shows through, and the words still read. */
    private static final int SHADE = 0x22000000;
    private static final int GLASS = HudColors.faded(HudColors.OUTLINE, 0.6D);
    private static final int GLASS_LIT = HudColors.faded(HudColors.SLOT_LIGHT, 0.8D);
    // Nearly solid: the game's crosshair lies right under the hub's words.
    private static final int GLASS_HUB = HudColors.faded(HudColors.OUTLINE, 0.94D);
    private static final int RIM = HudColors.faded(HudColors.GOLD, 0.4D);
    private static final int RIM_HUB = HudColors.faded(HudColors.GOLD, 0.8D);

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
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, SHADE);
    }

    // ----- drawing -----

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        HudCanvas canvas = HudCanvas.of(graphics);
        Dial dial = dial(canvas.width(), canvas.height());
        layWords(canvas, dial.ring());
        for (int slot = 0; slot < RadialGeometry.SLOTS; slot++) tile(canvas, dial, slot);
        hub(canvas, dial);
        title(canvas, dial);
        side(canvas, dial);
    }

    /** The ring as large as the window holds it, and where its middle is, in design pixels. */
    private record Dial(RadialGeometry ring, double cx, double cy) {
    }

    private static Dial dial(double canvasWidth, double canvasHeight) {
        int wide = (int) canvasWidth / UNIT;
        int tall = (int) canvasHeight / UNIT;
        RadialGeometry ring = RadialGeometry.of(Math.min((tall - 4) / 2, wide / 2 - SIDE));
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
            if (entry == null) continue;
            RadialEntry.Picture picture = entry.picture();
            String name = menu.quiet() && picture != null ? "" : entry.label().getString();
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
        RadialGeometry.Shape shape = dial.ring().tile(slot);
        double cx = dial.cx();
        double cy = dial.cy();
        RadialEntry entry = entryAt(slot);
        if (entry == null) {
            HudCanvas dim = canvas.faded(0.5D);
            dim.rects(shape.edge(), cx, cy, RIM);
            dim.rects(shape.body(), cx, cy, GLASS);
            return;
        }
        boolean lit = lit(slot);
        canvas.rects(shape.edge(), cx, cy, lit ? HudColors.GOLD : RIM);
        canvas.rects(shape.body(), cx, cy, lit ? GLASS_LIT : GLASS);
        if (lit) {
            // A second, softer gold line inside the edge.
            HudCanvas rim = canvas.faded(0.6D);
            rim.rects(shape.light(), cx, cy, HudColors.GOLD);
            rim.rects(shape.shade(), cx, cy, HudColors.GOLD);
        }
        words(canvas, dial, slot, entry);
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

    /** The icon or picture with its number, the state's square, and the name, all inside the tile. */
    private void words(HudCanvas canvas, Dial dial, int slot, RadialEntry entry) {
        TileText text = words[slot];
        double x = dial.cx() + text.iconX() * UNIT;
        double y = dial.cy() + text.iconY() * UNIT;
        Component number = Component.literal(Integer.toString(slot + 1));
        if (entry.picture() != null) {
            double right = x + text.iconWide() * UNIT;
            double bottom = y + text.iconTall() * UNIT;
            int scale = Minecraft.getInstance().getWindow().getGuiScale();
            entry.picture().painter().paint(canvas.gui(), canvas.window(x) / scale, canvas.window(y) / scale,
                    canvas.window(right) / scale, canvas.window(bottom) / scale, lit(slot));
            canvas.outlinedText(number, right - canvas.textWidth(number), bottom - 9 * UNIT, HudColors.LABEL);
        } else if (entry.icon().isEmpty()) {
            canvas.text(number, even(x + 8 * UNIT - canvas.textWidth(number) / 2.0D), y + 3 * UNIT, HudColors.LABEL);
        } else {
            canvas.item(entry.icon(), x, y);
            // Like the count on a stack, over the icon's corner.
            canvas.outlinedText(number, x + 16 * UNIT - canvas.textWidth(number), y + 7 * UNIT, HudColors.LABEL);
        }
        if (entry.mark() != RadialEntry.Mark.NONE) {
            canvas.fill(x - UNIT, y, 5 * UNIT, 5 * UNIT, HudColors.OUTLINE);
            canvas.fill(x, y + UNIT, 3 * UNIT, 3 * UNIT,
                    entry.mark() == RadialEntry.Mark.LIVE ? HudColors.GREEN : HudColors.GOLD);
        }
        int color = !entry.enabled() ? HudColors.LABEL : lit(slot) ? HudColors.GOLD : HudColors.TEXT;
        for (TileText.Line line : text.lines()) {
            canvas.text(Component.literal(line.text()), dial.cx() + line.x() * UNIT, dial.cy() + (line.y() - 1) * UNIT, color);
        }
    }

    private void hub(HudCanvas canvas, Dial dial) {
        RadialGeometry.Shape shape = RadialGeometry.hub();
        double cx = dial.cx();
        double cy = dial.cy();
        canvas.rects(shape.edge(), cx, cy, RIM_HUB);
        canvas.rects(shape.body(), cx, cy, GLASS_HUB);
        RadialEntry entry = entryAt(focused);
        RadialMenu.Action centre = menu.centre();
        boolean over = centre != null && overHub(cursorX(), cursorY(), dial);
        if (centre != null && (over || entry == null || menu.quiet() && !lit(focused))) {
            say(canvas, dial, List.of(new HubText.Part(centre.label().getString(), over ? HudColors.GOLD : HudColors.LABEL, 3)));
            return;
        }
        if (entry == null || menu.quiet() && !lit(focused)) return;
        // The tile already names it, unless the name was too long for it or the menu is quiet.
        boolean unnamed = menu.quiet() && entry.picture() != null || words[focused].cut();
        List<HubText.Part> parts = new ArrayList<>();
        if (unnamed) parts.add(new HubText.Part(entry.label().getString(), HudColors.TEXT, 2));
        if (!entry.detail().getString().isEmpty()) {
            parts.add(new HubText.Part(entry.detail().getString(), entry.enabled() ? HudColors.STATUS : HudColors.RED,
                    unnamed ? 1 : 3));
        }
        if (!entry.hint().getString().isEmpty()) parts.add(new HubText.Part(entry.hint().getString(), HudColors.GOLD, 2));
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

    /** Over the ring, where the window has room for it. */
    private void title(HudCanvas canvas, Dial dial) {
        double y = dial.cy() - (dial.ring().outer() + 14) * UNIT;
        if (y < 0) return;
        Component text = HudCanvas.headingText(menu.title());
        canvas.outlinedText(text, even(dial.cx() - canvas.textWidth(text) / 2.0D), y, HudColors.HEADING);
    }

    /** Beside the ring: the status line, the actions one under the other, and the pager. */
    private void side(HudCanvas canvas, Dial dial) {
        double left = dial.cx() + (dial.ring().outer() + 6) * UNIT;
        List<HudKey> keys = new ArrayList<>();
        int widest = 0;
        for (RadialMenu.Action action : menu.actions()) {
            HudKey key = action.key() == 0 ? null
                    : HudKey.label(InputConstants.Type.KEYSYM.getOrCreate(action.key()).getDisplayName());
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
        return canvas.textWidth(label) + (key == null ? 10 * UNIT : key.width(canvas) + 11 * UNIT);
    }

    /** Draws one button, with the key that does the same as a key cap, and says where it is. */
    private static Button button(HudCanvas canvas, HudKey key, Component label, String action, int pageStep, double x, double y,
            double mouseX, double mouseY) {
        HudArea area = new HudArea((int) x, (int) y, buttonWide(canvas, key, label), BUTTON_TALL * UNIT);
        boolean over = contains(area, mouseX, mouseY);
        plate(canvas, area, over);
        double textX = area.x() + 5 * UNIT;
        if (key != null) {
            key.draw(canvas, area.x() + 2 * UNIT, area.y() + 2 * UNIT);
            textX = area.x() + 2 * UNIT + key.width(canvas) + 4 * UNIT;
        }
        canvas.text(label, textX, area.y() + 4 * UNIT, over ? HudColors.GOLD : HudColors.TEXT);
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

    /** A plate with its corners cut off. */
    private static void plate(HudCanvas canvas, HudArea area, boolean over) {
        int edge = over ? HudColors.GOLD : RIM;
        // Four edges and the inside, none over another, as they are all see-through.
        canvas.fill(area.x() + UNIT, area.y(), area.width() - 2 * UNIT, UNIT, edge);
        canvas.fill(area.x() + UNIT, area.bottom() - UNIT, area.width() - 2 * UNIT, UNIT, edge);
        canvas.fill(area.x(), area.y() + UNIT, UNIT, area.height() - 2 * UNIT, edge);
        canvas.fill(area.right() - UNIT, area.y() + UNIT, UNIT, area.height() - 2 * UNIT, edge);
        canvas.fill(area.x() + UNIT, area.y() + UNIT, area.width() - 2 * UNIT, area.height() - 2 * UNIT,
                over ? GLASS_LIT : GLASS);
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
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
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
