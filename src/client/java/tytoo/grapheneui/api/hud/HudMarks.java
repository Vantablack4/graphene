package tytoo.grapheneui.api.hud;

import net.minecraft.network.chat.Component;

import java.util.List;

/** What the set draws in the middle of the window, round the crosshair, and above the hotbar. */
public final class HudMarks {
    /** The size of a tool slot. */
    public static final int SLOT = 44;
    private static final int SLOT_STEP = SLOT - 2;
    private static final int SLOT_NUMBER = 16;
    private static final int SLOT_NUMBER_GAP = 6;
    private static final int BRACKETS = 40;
    private static final int BRACKET = 8;
    private static final int LABEL_DROP = 36;
    /** The inside of the bar the hand holds on. */
    public static final int HOLD_WIDTH = 160;
    private static final int BAR_DROP = 64;
    private static final int BAR_GAP = 6;
    private static final int WAIT_DROP = 24;
    private static final int WAIT_WIDTH = 40;
    private static final int WAIT_HEIGHT = 4;

    /** A tool and the key it is on. */
    public record Slot(HudIcon icon, Component key, boolean inHand) {
    }

    private HudMarks() {
    }

    /** The room of the brackets, the label and, if {@code hold}, the bar and its words: for {@link HudFrame#reserve}. */
    public static HudArea area(HudCanvas canvas, Component label, boolean hold) {
        int half = Math.max(BRACKETS / 2 + 2, label == null ? 0 : canvas.textWidth(label) / 2 + 2);
        if (hold) half = Math.max(half, HOLD_WIDTH / 2 + HudBar.EDGE);
        int top = canvas.height() / 2 - BRACKETS / 2 - 2;
        int foot = hold ? BAR_DROP + HudBar.HEIGHT + 2 * HudBar.EDGE + BAR_GAP + HudCanvas.LINE
                : label != null ? LABEL_DROP + HudCanvas.LINE : BRACKETS / 2 + 2;
        return new HudArea(canvas.width() / 2 - half, top, 2 * half, canvas.height() / 2 + foot - top);
    }

    /** Four corners round the crosshair. */
    public static void brackets(HudCanvas canvas, int color) {
        int left = canvas.width() / 2 - BRACKETS / 2;
        int top = canvas.height() / 2 - BRACKETS / 2;
        for (int right = 0; right < 2; right++) {
            for (int low = 0; low < 2; low++) {
                canvas.outlinedFill(left + right * (BRACKETS - BRACKET), top + low * (BRACKETS - 2), BRACKET, 2, color);
                canvas.outlinedFill(left + right * (BRACKETS - 2), top + low * (BRACKETS - BRACKET), 2, BRACKET, color);
            }
        }
    }

    /** Words under the brackets. */
    public static void label(HudCanvas canvas, Component text, int color) {
        centred(canvas, text, canvas.height() / 2 + LABEL_DROP, color);
    }

    /** A bar under the label and, if not null, words under the bar. */
    public static void hold(HudCanvas canvas, HudBar bar, Component text, int color) {
        int top = canvas.height() / 2 + BAR_DROP;
        bar.draw(canvas, (canvas.width() - bar.outerWidth()) / 2.0D, top);
        if (text != null) centred(canvas, text, top + bar.outerHeight() + BAR_GAP, color);
    }

    /** Where {@link #wait} stands: for {@link HudFrame#reserve}. */
    public static HudArea waitArea(HudCanvas canvas, int below) {
        int wide = WAIT_WIDTH + 2 * HudBar.EDGE;
        return new HudArea((canvas.width() - wide) / 2, canvas.height() / 2 + Math.max(WAIT_DROP, below), wide,
                WAIT_HEIGHT + 2 * HudBar.EDGE);
    }

    /**
     * The small bar close under the crosshair: how far a short wait has come.
     *
     * @param below how far below the crosshair something else ends that it must stay clear of, or 0
     */
    public static void wait(HudCanvas canvas, float fraction, int below) {
        HudArea area = waitArea(canvas, below);
        HudBar.smooth(fraction).size(WAIT_WIDTH, WAIT_HEIGHT).edge(HudColors.OUTLINE).fill(HudColors.TEXT).flat()
                .draw(canvas, area.x(), area.y());
    }

    /** One outlined line centred in the window; longer text wraps downwards. */
    public static void centred(HudCanvas canvas, Component text, int top, int color) {
        int y = top;
        for (var line : canvas.wrap(text, canvas.width() - 2 * HudFrame.EDGE)) {
            canvas.outlinedText(line, (canvas.width() - canvas.textWidth(line)) / 2.0D, y, color);
            y += HudCanvas.LINE;
        }
    }

    public static int slotsWidth(int count) {
        return count * SLOT_STEP + 2;
    }

    /** The slots and the keys under them. */
    public static int slotsHeight() {
        return SLOT + SLOT_NUMBER_GAP + SLOT_NUMBER;
    }

    /** Tool slots in a row with the key of each under it; the one in hand has a gold ring. */
    public static void slots(HudCanvas canvas, List<Slot> slots, int x, int y) {
        for (int i = 0; i < slots.size(); i++) {
            if (!slots.get(i).inHand()) slot(canvas, slots.get(i), x + i * SLOT_STEP, y);
        }
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (slot.inHand()) slot(canvas, slot, x + i * SLOT_STEP, y);
            canvas.outlinedText(slot.key(), x + i * SLOT_STEP + (SLOT - canvas.textWidth(slot.key())) / 2.0D,
                    y + SLOT + SLOT_NUMBER_GAP - 2, slot.inHand() ? HudColors.GOLD : HudColors.STATUS);
        }
    }

    private static void slot(HudCanvas canvas, Slot slot, int x, int y) {
        if (slot.inHand()) {
            canvas.ring(x, y, SLOT, SLOT, 2, 2, HudColors.OUTLINE);
            canvas.ring(x, y, SLOT, SLOT, 0, 2, HudColors.GOLD);
        }
        canvas.fill(x, y, SLOT, SLOT, HudColors.OUTLINE);
        int inside = SLOT - 4;
        canvas.fill(x + 2, y + 2, inside, inside, HudColors.HOLLOW);
        canvas.fill(x + 2, y + inside, inside, 2, HudColors.SLOT_LIGHT);
        canvas.fill(x + inside, y + 2, 2, inside, HudColors.SLOT_LIGHT);
        canvas.fill(x + 2, y + 2, inside, 2, HudColors.TRACK);
        canvas.fill(x + 2, y + 2, 2, inside, HudColors.TRACK);
        canvas.icon(slot.icon(), x + 4, y + 4, slot.inHand() ? HudColors.TEXT : HudColors.LABEL);
    }
}
