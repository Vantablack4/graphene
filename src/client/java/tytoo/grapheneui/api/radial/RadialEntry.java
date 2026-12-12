package tytoo.grapheneui.api.radial;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/**
 * One choice on the wheel. The name stands outside its tile, the icon in it; the detail and the hint (what a click does)
 * show in the hub while the entry is lit.
 */
public record RadialEntry(String id, Component label, ItemStack icon, Component detail, Component hint, Mark mark,
        boolean enabled) {
    /** The small square before the name: the one the player has picked, or one something is going on with right now. */
    public enum Mark {
        NONE, CHOSEN, LIVE
    }

    public RadialEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(icon, "icon");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(hint, "hint");
        Objects.requireNonNull(mark, "mark");
    }

    public static RadialEntry of(String id, Component label) {
        return new RadialEntry(id, label, ItemStack.EMPTY, Component.empty(), Component.empty(), Mark.NONE, true);
    }

    public RadialEntry withIcon(ItemStack stack) {
        return new RadialEntry(id, label, stack, detail, hint, mark, enabled);
    }

    public RadialEntry withDetail(Component text) {
        return new RadialEntry(id, label, icon, text, hint, mark, enabled);
    }

    public RadialEntry withHint(Component text) {
        return new RadialEntry(id, label, icon, detail, text, mark, enabled);
    }

    public RadialEntry withMark(Mark value) {
        return new RadialEntry(id, label, icon, detail, hint, value, enabled);
    }

    /** Shown, lit when pointed at, but not to be taken; {@code reason} takes the detail's place. */
    public RadialEntry disabled(Component reason) {
        return new RadialEntry(id, label, icon, reason, Component.empty(), mark, false);
    }
}
