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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * An angular radial menu drawn with the HUD set: up to eight tiles round a hub, chosen by the direction of the mouse, so
 * there is no small thing to hit. A click takes the lit tile; so does letting go of {@link #holdKey the key that opened
 * it}, a number key, or Enter. The screen only reports what was chosen: the caller decides what that means, and a server
 * checks it. It neither closes nor changes by itself; call {@link #update} or {@link #onClose}.
 */
public class RadialScreen extends Screen {
    private static final int UNIT = HudCanvas.UNIT;
    private static final long ANSWER_WAIT_MILLIS = 1000L;
    private static final int HUB_LINE = 10;
    private static final int HUB_WIDE = 62;
    private static final int BUTTON_TALL = 14;
    /** Font pixels kept beside the ring for the status line and the buttons. */
    private static final int SIDE = 86;
    /** The wheel is dark glass with a thin gold rim: the game shows through, and the words still read. */
    private static final int SHADE = 0x22000000;
    private static final int GLASS = 0x99150E12;
    private static final int GLASS_LIT = 0xCC45343D;
    private static final int GLASS_HUB = 0xCC150E12;
    private static final int RIM = HudColors.faded(HudColors.GOLD, 0.4D);
    private static final int RIM_HUB = HudColors.faded(HudColors.GOLD, 0.8D);

    private final Consumer<String> onEntry;
    private final Consumer<String> onAction;
    private RadialMenu menu;
    private KeyMapping holdKey;
    private boolean holding;
    private int page;
    /** The slot the keys or the mouse last lit. */
    private int focused;
    /** The slot the mouse points at right now, or -1. */
    private int pointed = -1;
    private long waitingUntil;
    private List<Button> buttons = List.of();
    /** The words of the eight tiles, laid out once for a page and a size. */
    private final TileText[] words = new TileText[RadialGeometry.SLOTS];
    private String wordsOf = "";

    private record Button(String action, int pageStep, HudArea area) {
    }

    public RadialScreen(RadialMenu menu, Consumer<String> onEntry, Consumer<String> onAction) {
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

    /** New content, keeping the lit entry. A tile that changed under the cursor must be pointed at again. */
    public void update(RadialMenu next) {
        RadialEntry under = pointed < 0 ? null : entryAt(pointed);
        String lit = litEntry();
        menu = next;
        wordsOf = "";
        waitingUntil = 0L;
        light(lit.isEmpty() ? next.focus() : lit);
        if (pointed < 0) return;
        RadialEntry now = entryAt(pointed);
        if (under == null || now == null || !under.id().equals(now.id()) || !under.hint().equals(now.hint())) pointed = -1;
        else focused = pointed;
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

    private void layWords(HudCanvas canvas, RadialGeometry ring) {
        String of = page + "/" + ring.outer();
        if (of.equals(wordsOf)) return;
        wordsOf = of;
        for (int slot = 0; slot < RadialGeometry.SLOTS; slot++) {
            RadialEntry entry = entryAt(slot);
            words[slot] = entry == null ? null : TileText.of(ring.rows(slot), ring.outer(), ring.centre(slot),
                    entry.label().getString(), canvas.font()::width);
        }
    }

    private void tile(HudCanvas canvas, Dial dial, int slot) {
        RadialGeometry.Shape shape = dial.ring().tile(slot);
        double cx = dial.cx();
        double cy = dial.cy();
        RadialEntry entry = entryAt(slot);
        if (entry == null) {
            HudCanvas dim = canvas.faded(0.5D);
            dim.runs(shape.edge(), cx, cy, RIM);
            dim.runs(shape.body(), cx, cy, GLASS);
            return;
        }
        boolean lit = slot == focused;
        canvas.runs(shape.edge(), cx, cy, lit ? HudColors.GOLD : RIM);
        canvas.runs(shape.body(), cx, cy, lit ? GLASS_LIT : GLASS);
        if (lit) {
            // A second, softer gold line inside the edge.
            HudCanvas rim = canvas.faded(0.6D);
            rim.runs(shape.light(), cx, cy, HudColors.GOLD);
            rim.runs(shape.shade(), cx, cy, HudColors.GOLD);
        }
        words(canvas, dial, slot, entry);
    }

    /** The icon with its number, the state's square, and the name, all inside the tile. */
    private void words(HudCanvas canvas, Dial dial, int slot, RadialEntry entry) {
        TileText text = words[slot];
        double x = dial.cx() + text.iconX() * UNIT;
        double y = dial.cy() + text.iconY() * UNIT;
        Component number = Component.literal(Integer.toString(slot + 1));
        if (entry.icon().isEmpty()) {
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
        int color = !entry.enabled() ? HudColors.LABEL : slot == focused ? HudColors.GOLD : HudColors.TEXT;
        for (TileText.Line line : text.lines()) {
            canvas.text(Component.literal(line.text()), dial.cx() + line.x() * UNIT, dial.cy() + (line.y() - 1) * UNIT, color);
        }
    }

    private void hub(HudCanvas canvas, Dial dial) {
        RadialGeometry.Shape shape = RadialGeometry.hub();
        double cx = dial.cx();
        double cy = dial.cy();
        canvas.runs(shape.edge(), cx, cy, RIM_HUB);
        canvas.runs(shape.body(), cx, cy, GLASS_HUB);
        RadialEntry entry = entryAt(focused);
        if (entry == null) return;
        List<FormattedCharSequence> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        // The tile already names it, unless the name was too long for it.
        if (words[focused].cut()) add(canvas, lines, colors, entry.label(), 2, HudColors.TEXT);
        add(canvas, lines, colors, entry.detail(), words[focused].cut() ? 1 : 3,
                entry.enabled() ? HudColors.STATUS : HudColors.RED);
        add(canvas, lines, colors, entry.hint(), 2, HudColors.GOLD);
        int count = Math.min(5, lines.size());
        double y = even(cy - count * HUB_LINE * UNIT / 2.0D);
        for (int i = 0; i < count; i++) {
            FormattedCharSequence line = lines.get(i);
            canvas.text(line, even(cx - canvas.textWidth(line) / 2.0D), y, colors.get(i));
            y += HUB_LINE * UNIT;
        }
    }

    private static void add(HudCanvas canvas, List<FormattedCharSequence> lines, List<Integer> colors, Component text,
            int most, int color) {
        if (text.getString().isEmpty()) return;
        List<FormattedCharSequence> wrapped = canvas.wrap(text, HUB_WIDE * UNIT);
        for (int i = 0; i < Math.min(most, wrapped.size()); i++) {
            lines.add(wrapped.get(i));
            colors.add(color);
        }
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
        int room = (int) (canvas.width() - left) - 4 * UNIT;
        List<FormattedCharSequence> status = menu.status().getString().isEmpty() ? List.of() : canvas.wrap(menu.status(), room);
        boolean paged = pages() > 1;
        int statusTall = status.isEmpty() ? 0 : status.size() * HUB_LINE + 4;
        int tall = statusTall + menu.actions().size() * (BUTTON_TALL + 2) + (paged ? BUTTON_TALL : 0);
        double y = even(dial.cy() - tall * UNIT / 2.0D);
        for (FormattedCharSequence line : status) {
            canvas.outlinedText(line, left, y, menu.statusBad() ? HudColors.RED : HudColors.GREEN);
            y += HUB_LINE * UNIT;
        }
        if (!status.isEmpty()) y += 4 * UNIT;
        double mouseX = toDesign(minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()));
        double mouseY = toDesign(minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()));
        List<Button> drawn = new ArrayList<>();
        for (RadialMenu.Action action : menu.actions()) {
            Component label = action.key() == 0 ? action.label() : Component.empty()
                    .append(InputConstants.Type.KEYSYM.getOrCreate(action.key()).getDisplayName())
                    .append(" · ").append(action.label());
            drawn.add(button(canvas, label, action.id(), 0, left, y, mouseX, mouseY));
            y += (BUTTON_TALL + 2) * UNIT;
        }
        if (paged) {
            Button back = button(canvas, Component.literal("‹"), "", -1, left, y, mouseX, mouseY);
            Component number = Component.literal((page + 1) + "/" + pages());
            double x = back.area().right() + 4 * UNIT;
            canvas.outlinedText(number, x, y + 2 * UNIT, HudColors.LABEL);
            x += canvas.textWidth(number) + 4 * UNIT;
            drawn.add(back);
            drawn.add(button(canvas, Component.literal("›"), "", 1, x, y, mouseX, mouseY));
        }
        buttons = drawn;
    }

    /** Draws one button and says where it is. */
    private static Button button(HudCanvas canvas, Component label, String action, int pageStep, double x, double y,
            double mouseX, double mouseY) {
        HudArea area = new HudArea((int) x, (int) y, canvas.textWidth(label) + 10 * UNIT, BUTTON_TALL * UNIT);
        boolean over = contains(area, mouseX, mouseY);
        plate(canvas, area, over);
        canvas.text(label, area.x() + 5 * UNIT, area.y() + 2 * UNIT, over ? HudColors.GOLD : HudColors.TEXT);
        return new Button(action, pageStep, area);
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
        int slot = buttonAt(x, y) != null ? -1 : RadialGeometry.pointedAt((x - dial.cx()) / UNIT, (y - dial.cy()) / UNIT);
        pointed = entryAt(slot) == null ? -1 : slot;
        if (pointed >= 0) focus(pointed);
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
        triggerImmediateNarration(false);
    }

    /** Reports the entry in a slot, once until the caller answers with {@link #update}. */
    private void take(int slot) {
        RadialEntry entry = entryAt(slot);
        if (entry == null || !entry.enabled() || waiting()) return;
        onEntry.accept(entry.id());
    }

    private void act(String action) {
        if (waiting()) return;
        onAction.accept(action);
    }

    /** Whether a choice is still unanswered; if not, this one now is, and clicks. */
    private boolean waiting() {
        if (Util.getMillis() < waitingUntil) return true;
        waitingUntil = Util.getMillis() + ANSWER_WAIT_MILLIS;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        return false;
    }

    @Override
    public void mouseMoved(double x, double y) {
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
        if (pointed >= 0) take(pointed);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!holding || !holdKey.matchesMouse(event)) return false;
        holding = false;
        point(event.x(), event.y());
        if (pointed >= 0) take(pointed);
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (!holding || !holdKey.matches(event)) return false;
        holding = false;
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
        for (RadialMenu.Action action : menu.actions()) {
            if (action.key() != 0 && action.key() == key) {
                act(action.id());
                return true;
            }
        }
        if (key >= InputConstants.KEY_1 && key < InputConstants.KEY_1 + RadialGeometry.SLOTS) {
            int slot = key - InputConstants.KEY_1;
            if (entryAt(slot) != null) {
                focus(slot);
                take(slot);
            }
            return true;
        }
        switch (key) {
            case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> take(focused);
            case InputConstants.KEY_RIGHT, InputConstants.KEY_DOWN, InputConstants.KEY_TAB -> step(1);
            case InputConstants.KEY_LEFT, InputConstants.KEY_UP -> step(-1);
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
