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
 *
 * <p>A {@code quiet} menu lights and names nothing until the mouse or the keys point at it: a picture tile carries no
 * name until it is lit. {@code centre}, when not null, is what a click on the hub takes: the hub is then a button with a
 * magnifying glass that says nothing else, the click is reported as an action, and the label is only narrated.
 */
public record RadialMenu(Component title, List<RadialEntry> entries, List<Action> actions, Component status,
        boolean statusBad, String focus, boolean quiet, Action centre) {
    /** A button under the wheel. {@code key} is an {@code InputConstants.KEY_} number that does the same, or 0 for none. */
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

    public RadialMenu(Component title, List<RadialEntry> entries, List<Action> actions, Component status,
            boolean statusBad, String focus) {
        this(title, entries, actions, status, statusBad, focus, false, null);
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
        private boolean quiet;
        private Action centre;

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

        public Builder quiet() {
            quiet = true;
            return this;
        }

        public Builder centre(String id, Component label) {
            centre = new Action(id, label, 0);
            return this;
        }

        public RadialMenu build() {
            return new RadialMenu(title, entries, actions, status, statusBad, focus, quiet, centre);
        }
    }
}
