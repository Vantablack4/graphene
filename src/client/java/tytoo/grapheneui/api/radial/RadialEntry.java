package tytoo.grapheneui.api.radial;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/**
 * One choice on the wheel. Its icon (or picture) and name stand in its tile; the detail and the hint (what to do with it)
 * show in the hub while the entry is lit.
 *
 * @param picture drawn in place of the icon, or null
 * @param vacant  an empty place: a sunk tile with a plus and no words, which can still be taken
 */
public record RadialEntry(String id, Component label, ItemStack icon, Component detail, Component hint, Mark mark,
        boolean enabled, Picture picture, boolean vacant) {
    /**
     * The small sign before the name: the one the player has picked, one something is going on with right now, or, for
     * music, one that is being played.
     */
    public enum Mark {
        NONE, CHOSEN, LIVE, NOTE
    }

    /**
     * Something the caller draws in the tile, larger than an item. The tile gives it {@code width} by {@code height} font
     * pixels, or less of both in the same shape where it has no room for that.
     */
    public record Picture(int width, int height, Painter painter) {
        @FunctionalInterface
        public interface Painter {
            /** Draws inside the box, in GUI pixels, every frame; {@code lit} while this tile is the chosen one. */
            void paint(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, boolean lit);
        }

        public Picture {
            Objects.requireNonNull(painter, "painter");
            if (width < 16 || height < 16) throw new IllegalArgumentException("A picture is at least 16 by 16");
        }
    }

    public RadialEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(icon, "icon");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(hint, "hint");
        Objects.requireNonNull(mark, "mark");
    }

    public RadialEntry(String id, Component label, ItemStack icon, Component detail, Component hint, Mark mark,
            boolean enabled) {
        this(id, label, icon, detail, hint, mark, enabled, null, false);
    }

    /** An empty place on the wheel; {@code label} is what the narrator says of it. */
    public static RadialEntry empty(String id, Component label) {
        return new RadialEntry(id, label, ItemStack.EMPTY, Component.empty(), Component.empty(), Mark.NONE, true, null, true);
    }

    public static RadialEntry of(String id, Component label) {
        return new RadialEntry(id, label, ItemStack.EMPTY, Component.empty(), Component.empty(), Mark.NONE, true);
    }

    public RadialEntry withIcon(ItemStack stack) {
        return new RadialEntry(id, label, stack, detail, hint, mark, enabled, picture, vacant);
    }

    public RadialEntry withDetail(Component text) {
        return new RadialEntry(id, label, icon, text, hint, mark, enabled, picture, vacant);
    }

    public RadialEntry withHint(Component text) {
        return new RadialEntry(id, label, icon, detail, text, mark, enabled, picture, vacant);
    }

    public RadialEntry withMark(Mark value) {
        return new RadialEntry(id, label, icon, detail, hint, value, enabled, picture, vacant);
    }

    /** Shown, lit when pointed at, but not to be taken; {@code reason} takes the detail's place. */
    public RadialEntry disabled(Component reason) {
        return new RadialEntry(id, label, icon, reason, Component.empty(), mark, false, picture, vacant);
    }

    public RadialEntry withPicture(Picture drawn) {
        return new RadialEntry(id, label, icon, detail, hint, mark, enabled, drawn, vacant);
    }
}
