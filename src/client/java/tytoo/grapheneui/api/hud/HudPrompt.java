package tytoo.grapheneui.api.hud;

import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * One move the player can make now: what it does and the keys to press for it.
 *
 * @param held how far along the hold is, 0 to 1, when the key is held down; negative when it is not held
 */
public record HudPrompt(Component text, List<HudKey> keys, float held) {
    public static final int ROW_GAP = 8;
    private static final int TEXT_GAP = 10;
    private static final int KEY_GAP = 4;
    private static final int HOLD_ROOM = 12;
    private static final int HOLD_TOP = HudKey.HEIGHT + 6;
    private static final int HOLD_HEIGHT = 4;

    public HudPrompt {
        keys = List.copyOf(keys);
        held = Float.isFinite(held) ? Math.min(held, 1.0F) : -1.0F;
    }

    public static HudPrompt of(Component text, HudKey... keys) {
        return new HudPrompt(text, List.of(keys), -1.0F);
    }

    /** A move whose key is held down until {@code held} reaches 1. */
    public static HudPrompt held(Component text, float held, HudKey... keys) {
        return new HudPrompt(text, List.of(keys), Float.isFinite(held) ? Math.clamp(held, 0.0F, 1.0F) : 0.0F);
    }

    public boolean hold() {
        return held >= 0 && !keys.isEmpty();
    }

    /** The prompts under each other, right edges in line, wrapped so that none is wider than {@code widest}. */
    static final class Stack {
        private final List<Row> rows = new ArrayList<>();
        private final int width;
        private final int height;

        Stack(HudCanvas canvas, List<HudPrompt> prompts, int widest) {
            int wide = 0;
            int tall = -ROW_GAP;
            for (HudPrompt prompt : prompts) {
                Row row = new Row(canvas, prompt, widest);
                rows.add(row);
                wide = Math.max(wide, row.width);
                tall += ROW_GAP + row.height;
            }
            width = wide;
            height = Math.max(0, tall);
        }

        int width() {
            return width;
        }

        int height() {
            return height;
        }

        void draw(HudCanvas canvas, int right, int top) {
            int y = top;
            for (Row row : rows) {
                row.draw(canvas, right, y);
                y += row.height + ROW_GAP;
            }
        }
    }

    private static final class Row {
        private final HudPrompt prompt;
        private final List<FormattedCharSequence> lines;
        private final int keysWidth;
        private final int width;
        private final int height;

        Row(HudCanvas canvas, HudPrompt prompt, int widest) {
            this.prompt = prompt;
            int keys = -KEY_GAP;
            for (HudKey key : prompt.keys()) keys += KEY_GAP + key.width(canvas);
            keysWidth = Math.max(0, keys);
            int keysRoom = keysWidth == 0 ? 0 : TEXT_GAP + keysWidth;
            lines = canvas.wrap(prompt.text(), widest - keysRoom);
            int words = 0;
            for (FormattedCharSequence line : lines) words = Math.max(words, canvas.textWidth(line));
            width = words + keysRoom;
            height = Math.max(HudKey.HEIGHT + (prompt.hold() ? HOLD_ROOM : 0),
                    HudKey.HEIGHT + (lines.size() - 1) * HudCanvas.LINE);
        }

        void draw(HudCanvas canvas, int right, int top) {
            int left = right - keysWidth;
            int wordsRight = keysWidth == 0 ? right : left - TEXT_GAP;
            int y = top + (HudKey.HEIGHT - HudCanvas.LINE) / 2;
            for (FormattedCharSequence line : lines) {
                canvas.outlinedText(line, wordsRight - canvas.textWidth(line), y, HudColors.TEXT);
                y += HudCanvas.LINE;
            }
            int x = left;
            for (HudKey key : prompt.keys()) {
                key.draw(canvas, x, top);
                x += key.width(canvas) + KEY_GAP;
            }
            if (!prompt.hold()) return;
            int track = keysWidth - 4;
            canvas.outlinedFill(left + 2, top + HOLD_TOP, track, HOLD_HEIGHT, HudColors.HOLLOW);
            canvas.fill(left + 2, top + HOLD_TOP, Math.round(prompt.held() * 100) * track / 100.0D, HOLD_HEIGHT, HudColors.GOLD);
        }
    }
}
