package tytoo.grapheneui.api.radial;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * What a radial menu shows. Entries beyond eight go on further pages. {@code focus} is the entry lit before the mouse
 * moves (empty for the first), and {@code status} a line under the wheel, such as an answer from the server.
 */
public record RadialMenu(Component title, List<RadialEntry> entries, List<Action> actions, Component status,
        boolean statusBad, String focus) {
    /** A button under the wheel. {@code key} is a GLFW key code that does the same, or 0 for none. */
    public record Action(String id, Component label, int key) {
        public Action {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(label, "label");
        }
    }

    public RadialMenu {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(focus, "focus");
        entries = List.copyOf(entries);
        actions = List.copyOf(actions);
        Set<String> seen = new HashSet<>();
        for (RadialEntry entry : entries) {
            if (!seen.add(entry.id())) throw new IllegalArgumentException("Two entries are called " + entry.id());
        }
    }

    public static Builder builder(Component title) {
        return new Builder(title);
    }

    public static final class Builder {
        private final Component title;
        private final List<RadialEntry> entries = new ArrayList<>();
        private final List<Action> actions = new ArrayList<>();
        private Component status = Component.empty();
        private boolean statusBad;
        private String focus = "";

        private Builder(Component title) {
            this.title = title;
        }

        public Builder entry(RadialEntry entry) {
            entries.add(entry);
            return this;
        }

        public Builder action(String id, Component label, int key) {
            actions.add(new Action(id, label, key));
            return this;
        }

        public Builder status(Component text, boolean bad) {
            status = text;
            statusBad = bad;
            return this;
        }

        public Builder focus(String entryId) {
            focus = entryId;
            return this;
        }

        public RadialMenu build() {
            return new RadialMenu(title, entries, actions, status, statusBad, focus);
        }
    }
}
