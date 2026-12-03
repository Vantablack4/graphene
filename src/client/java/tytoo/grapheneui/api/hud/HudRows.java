package tytoo.grapheneui.api.hud;

import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The rows the set's panels are made of. Long words wrap and the row grows; nothing is ever cut. */
public final class HudRows {
    private static final int DOT_GAP = 8;
    private static final int BESIDE_GAP = 10;
    private static final int BETWEEN = 16;
    private static final int ICON_GAP = 6;
    /** Above and under a bar on its own line under its state. */
    private static final int BAR_ROOM = 2;
    private static final int MARK_ROOM = 4;
    private static final int BIG_GAP = 8;
    private static final int BOX_X = 12;
    private static final int BOX_TOP = 10;
    private static final int BOX_BOTTOM = 8;

    private HudRows() {
    }

    /** A heading in the heading font, 14 px high. */
    public static HudRow heading(Component text) {
        return new Heading(text);
    }

    /** What the panel is about. */
    public static HudRow title(Component text) {
        return new Words(text, HudColors.TEXT);
    }

    /** A paragraph. */
    public static HudRow text(Component text, int color) {
        return new Words(text, color);
    }

    /** A note in the quiet colour. */
    public static HudRow note(Component text) {
        return new Words(text, HudColors.LABEL);
    }

    /** A state: its square, its words and, if not null, a bar that shares the line when there is room for it. */
    public static HudRow state(Component text, int color, int squareColor, boolean pulsing, HudBar bar) {
        return new State(text, color, squareColor, pulsing, bar);
    }

    public static HudRow state(Component text, int color, int squareColor, boolean pulsing) {
        return new State(text, color, squareColor, pulsing, null);
    }

    /** A bar as wide as the panel. */
    public static HudRow bar(HudBar bar) {
        return new WideBar(bar, 0);
    }

    /** {@link #bar(HudBar)} with the room a mark needs above and under it. */
    public static HudRow roomyBar(HudBar bar) {
        return new WideBar(bar, bar.isMarked() ? MARK_ROOM : BAR_ROOM);
    }

    /** A bar whose inside is as wide as the panel's rows, so its edge stands 4 px out at the right. */
    public static HudRow flushBar(HudBar bar) {
        return new FlushBar(bar);
    }

    /** A name and its bar. */
    public static HudRow bar(Component name, HudBar bar) {
        return HudLine.of().left(HudPart.text(name, HudColors.LABEL)).right(HudPart.bar(bar));
    }

    /** A name, a value and its bar. */
    public static HudRow bar(Component name, Component value, int valueColor, HudBar bar) {
        return HudLine.of().left(HudPart.text(name, HudColors.LABEL)).rightGap(BESIDE_GAP)
                .right(HudPart.text(value, valueColor), HudPart.bar(bar));
    }

    /** A name on the left and its value on the right. */
    public static HudRow fact(Component name, Component value, int valueColor) {
        return new Fact(name, HudColors.LABEL, value, valueColor, null);
    }

    /** A name on the left and its value on the right with an icon before it, such as {@link HudIcon#TICK}. */
    public static HudRow fact(Component name, Component value, int valueColor, HudIcon icon) {
        return new Fact(name, HudColors.LABEL, value, valueColor, icon);
    }

    /** Good news: green, with a tick. */
    public static HudRow good(Component name, Component value) {
        return fact(name, value, HudColors.GREEN, HudIcon.TICK);
    }

    /** Bad news: red, with an exclamation mark. */
    public static HudRow bad(Component name, Component value) {
        return fact(name, value, HudColors.RED, HudIcon.WARNING);
    }

    /** Two texts, one at each end of the line. */
    public static HudRow ends(Component left, int leftColor, Component right, int rightColor) {
        return new Fact(left, leftColor, right, rightColor, null);
    }

    /** A big number and the word beside it, such as a price. */
    public static HudRow price(Component number, Component unit) {
        return new Price(number, unit);
    }

    /** Words in a sunken box. */
    public static HudRow box(Component text) {
        return new Box(text);
    }

    /** A thin line across the panel, with 4 px above it and 2 px under it. */
    public static HudRow divider() {
        return new Divider();
    }

    /** Rows with their own gap. Null rows are left out. */
    public static HudRow group(int gap, HudRow... rows) {
        return new Group(gap, rows(rows));
    }

    public static HudRow group(int gap, List<HudRow> rows) {
        return new Group(gap, rows(rows.toArray(HudRow[]::new)));
    }

    /** A row with more room above it. */
    public static HudRow lower(int by, HudRow row) {
        return new Lower(by, row);
    }

    private static HudRow[] rows(HudRow[] rows) {
        List<HudRow> kept = new ArrayList<>();
        for (HudRow row : rows) {
            if (row != null) kept.add(row);
        }
        return kept.toArray(HudRow[]::new);
    }

    /** Words wrapped to a width, kept for the second time they are asked for. */
    private static final class Wrapped {
        private final Component text;
        private int width = -1;
        private List<FormattedCharSequence> lines;

        Wrapped(Component text) {
            this.text = text;
        }

        List<FormattedCharSequence> to(HudCanvas canvas, int wide) {
            if (width != wide) {
                lines = canvas.wrap(text, wide);
                width = wide;
            }
            return lines;
        }

        int height(HudCanvas canvas, int wide) {
            return Math.max(1, to(canvas, wide).size()) * HudCanvas.LINE;
        }
    }

    private record Heading(Component text) implements HudRow {
        @Override
        public int width(HudCanvas canvas) {
            return canvas.headingWidth(text);
        }

        @Override
        public int height(HudCanvas canvas, int width) {
            return lines(canvas, width).size() * HudCanvas.HEADING_LINE;
        }

        private List<FormattedCharSequence> lines(HudCanvas canvas, int width) {
            return canvas.wrap(HudCanvas.headingText(text), width - 1);
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y, int width) {
            int at = y;
            for (FormattedCharSequence line : lines(canvas, width)) {
                canvas.headingLine(line, x, at, HudColors.HEADING);
                at += HudCanvas.HEADING_LINE;
            }
        }

        @Override
        public void describe(Consumer<String> lines) {
            lines.accept(text.getString());
        }
    }

    private static final class Words implements HudRow {
        private final Component text;
        private final int color;
        private final Wrapped wrapped;

        Words(Component text, int color) {
            this.text = text;
            this.color = color;
            wrapped = new Wrapped(text);
        }

        @Override
        public int width(HudCanvas canvas) {
            return canvas.textWidth(text);
        }

        @Override
        public int height(HudCanvas canvas, int width) {
            return wrapped.height(canvas, width);
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y, int width) {
            int at = y;
            for (FormattedCharSequence line : wrapped.to(canvas, width)) {
                canvas.text(line, x, at, color);
                at += HudCanvas.LINE;
            }
        }

        @Override
        public void describe(Consumer<String> lines) {
            lines.accept(text.getString());
        }
    }

    private static final class State implements HudRow {
        private final Component text;
        private final int color;
        private final int squareColor;
        private final boolean pulsing;
        private final HudBar bar;
        private final Wrapped wrapped;

        State(Component text, int color, int squareColor, boolean pulsing, HudBar bar) {
            this.text = text;
            this.color = color;
            this.squareColor = squareColor;
            this.pulsing = pulsing;
            this.bar = bar;
            wrapped = new Wrapped(text);
        }

        @Override
        public int width(HudCanvas canvas) {
            return HudPart.SQUARE + DOT_GAP + canvas.textWidth(text) + (bar == null ? 0 : BESIDE_GAP + bar.outerWidth());
        }

        private boolean beside(HudCanvas canvas, int width) {
            return bar != null && width(canvas) <= width;
        }

        private HudRow under() {
            return roomyBar(bar);
        }

        @Override
        public int height(HudCanvas canvas, int width) {
            int words = wrapped.height(canvas, width - HudPart.SQUARE - DOT_GAP);
            return bar == null || beside(canvas, width) ? words : words + HudPanel.GAP + under().height(canvas, width);
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y, int width) {
            HudPart.square(squareColor, pulsing).draw(canvas, x, y + (HudCanvas.LINE - HudPart.SQUARE) / 2);
            int at = y;
            for (FormattedCharSequence line : wrapped.to(canvas, width - HudPart.SQUARE - DOT_GAP)) {
                canvas.text(line, x + HudPart.SQUARE + DOT_GAP, at, color);
                at += HudCanvas.LINE;
            }
            if (bar == null) return;
            if (beside(canvas, width)) {
                bar.draw(canvas, x + width - bar.outerWidth(), y + (HudCanvas.LINE - bar.outerHeight()) / 2.0D);
            } else {
                under().draw(canvas, x, at + HudPanel.GAP, width);
            }
        }

        @Override
        public void describe(Consumer<String> lines) {
            lines.accept(text.getString() + (bar == null ? "" : " " + bar.describe()));
        }
    }

    private record WideBar(HudBar bar, int room) implements HudRow {
        @Override
        public int width(HudCanvas canvas) {
            return bar.outerWidth();
        }

        @Override
        public int height(HudCanvas canvas, int width) {
            return bar.outerHeight() + 2 * room;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y, int width) {
            bar.size(width - 2 * HudBar.EDGE, bar.outerHeight() - 2 * HudBar.EDGE).draw(canvas, x, y + room);
        }

        @Override
        public void describe(Consumer<String> lines) {
            lines.accept(bar.describe());
        }
    }

    private record FlushBar(HudBar bar) implements HudRow {
        @Override
        public int width(HudCanvas canvas) {
            return 0;
        }

        @Override
        public int height(HudCanvas canvas, int width) {
            return bar.outerHeight();
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y, int width) {
            bar.size(width, bar.outerHeight() - 2 * HudBar.EDGE).draw(canvas, x, y);
        }

        @Override
        public void describe(Consumer<String> lines) {
            lines.accept(bar.describe());
        }
    }

    private static final class Fact implements HudRow {
        private final Component name;
        private final int nameColor;
        private final Component value;
        private final int color;
        private final HudIcon icon;
        private final Wrapped names;
        private final Wrapped values;

        Fact(Component name, int nameColor, Component value, int color, HudIcon icon) {
            this.name = name;
            this.nameColor = nameColor;
            this.value = value;
            this.color = color;
            this.icon = icon;
            names = new Wrapped(name);
            values = new Wrapped(value);
        }

        private int iconRoom() {
            return icon == null ? 0 : icon.width() + ICON_GAP;
        }

        /** A value with an icon stands on the icon's foot, a pixel above its name. */
        private int nameDrop() {
            return icon == null ? 0 : 1;
        }

        @Override
        public int width(HudCanvas canvas) {
            return canvas.textWidth(name) + BETWEEN + iconRoom() + canvas.textWidth(value);
        }

        /** The room for the value beside its name, or -1 when it stands under the name. */
        private int besideRoom(HudCanvas canvas, int width) {
            int room = width - canvas.textWidth(name) - BETWEEN - iconRoom();
            boolean fits = canvas.textWidth(value) <= room || room >= width / 2;
            return fits ? room : -1;
        }

        @Override
        public int height(HudCanvas canvas, int width) {
            int beside = besideRoom(canvas, width);
            if (beside >= 0) return values.height(canvas, beside) + nameDrop();
            return names.height(canvas, width) + values.height(canvas, width - iconRoom());
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y, int width) {
            int beside = besideRoom(canvas, width);
            int at = y + (beside >= 0 ? nameDrop() : 0);
            for (FormattedCharSequence line : names.to(canvas, width)) {
                canvas.text(line, x, at, nameColor);
                at += HudCanvas.LINE;
            }
            if (beside >= 0) at = y;
            boolean first = true;
            for (FormattedCharSequence line : values.to(canvas, beside >= 0 ? beside : width - iconRoom())) {
                int left = x + width - canvas.textWidth(line);
                if (first && icon != null) canvas.icon(icon, left - iconRoom(), at + (HudCanvas.LINE - icon.height()) / 2.0D, color);
                first = false;
                canvas.text(line, left, at, color);
                at += HudCanvas.LINE;
            }
        }

        @Override
        public void describe(Consumer<String> lines) {
            lines.accept(name.getString() + ": " + value.getString());
        }
    }

    private record Price(Component number, Component unit) implements HudRow {
        private static final int TOP = 2;
        private static final int UNIT_DROP = 14;

        private int numberWidth(HudCanvas canvas) {
            return 2 * canvas.textWidth(number);
        }

        private boolean beside(HudCanvas canvas, int width) {
            return width(canvas) <= width;
        }

        @Override
        public int width(HudCanvas canvas) {
            return numberWidth(canvas) + BIG_GAP + canvas.textWidth(unit);
        }

        @Override
        public int height(HudCanvas canvas, int width) {
            return TOP + HudCanvas.BIG_LINE + (beside(canvas, width) ? 0 : HudCanvas.LINE);
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y, int width) {
            canvas.bigText(number, x, y + TOP, HudColors.TEXT);
            if (beside(canvas, width)) canvas.text(unit, x + numberWidth(canvas) + BIG_GAP, y + TOP + UNIT_DROP, HudColors.LABEL);
            else canvas.text(unit, x, y + TOP + HudCanvas.BIG_LINE, HudColors.LABEL);
        }

        @Override
        public void describe(Consumer<String> lines) {
            lines.accept(number.getString() + " " + unit.getString());
        }
    }

    private static final class Box implements HudRow {
        private final Component text;
        private final Wrapped wrapped;

        Box(Component text) {
            this.text = text;
            wrapped = new Wrapped(text);
        }

        @Override
        public int width(HudCanvas canvas) {
            return canvas.textWidth(text) + 2 * BOX_X;
        }

        @Override
        public int height(HudCanvas canvas, int width) {
            return BOX_TOP + wrapped.height(canvas, width - 2 * BOX_X) + BOX_BOTTOM;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y, int width) {
            sunken(canvas, x, y, width, height(canvas, width));
            int at = y + BOX_TOP;
            for (FormattedCharSequence line : wrapped.to(canvas, width - 2 * BOX_X)) {
                canvas.text(line, x + BOX_X, at, HudColors.TEXT);
                at += HudCanvas.LINE;
            }
        }

        @Override
        public void describe(Consumer<String> lines) {
            lines.accept(text.getString());
        }
    }

    /** A sunken box, such as the one a request's words stand in. */
    public static void sunken(HudCanvas canvas, int x, int y, int width, int height) {
        canvas.fill(x, y, width, height, HudColors.OUTLINE);
        canvas.fill(x + 2, y + 2, width - 4, height - 4, HudColors.TRACK);
        canvas.fill(x + 2, y + 2, width - 4, 2, HudColors.INSET);
        canvas.fill(x + 2, y + 4, 2, height - 6, HudColors.INSET);
    }

    private record Divider() implements HudRow {
        @Override
        public int width(HudCanvas canvas) {
            return 0;
        }

        @Override
        public int height(HudCanvas canvas, int width) {
            return 8;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y, int width) {
            canvas.fill(x, y + 4, width, 2, HudColors.DIVIDER);
        }
    }

    private record Group(int gap, HudRow[] rows) implements HudRow {
        @Override
        public int width(HudCanvas canvas) {
            int widest = 0;
            for (HudRow row : rows) widest = Math.max(widest, row.width(canvas));
            return widest;
        }

        @Override
        public int height(HudCanvas canvas, int width) {
            int tall = rows.length == 0 ? 0 : -gap;
            for (HudRow row : rows) tall += gap + row.height(canvas, width);
            return tall;
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y, int width) {
            int at = y;
            for (HudRow row : rows) {
                row.draw(canvas, x, at, width);
                at += row.height(canvas, width) + gap;
            }
        }

        @Override
        public void describe(Consumer<String> lines) {
            for (HudRow row : rows) row.describe(lines);
        }
    }

    private record Lower(int by, HudRow row) implements HudRow {
        @Override
        public int width(HudCanvas canvas) {
            return row.width(canvas);
        }

        @Override
        public int height(HudCanvas canvas, int width) {
            return by + row.height(canvas, width);
        }

        @Override
        public void draw(HudCanvas canvas, int x, int y, int width) {
            row.draw(canvas, x, y + by, width);
        }

        @Override
        public void describe(Consumer<String> lines) {
            row.describe(lines);
        }
    }
}
