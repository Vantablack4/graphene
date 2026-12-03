package tytoo.grapheneui.api.hud;

import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;

/**
 * A key as the set draws it, 28 px high: a mouse with one button lit, or a key cap with the key's name on it.
 * Name it by its game control wherever there is one, so the player sees the key they really have it on.
 */
public final class HudKey {
    public static final int HEIGHT = 28;
    public static final HudKey USE = control("key.use");
    public static final HudKey ATTACK = control("key.attack");
    public static final HudKey SNEAK = control("key.sneak");
    private static final String MOUSE_LEFT = "key.mouse.left";
    private static final String MOUSE_RIGHT = "key.mouse.right";
    private static final String MOUSE_MIDDLE = "key.mouse.middle";
    private static final int CAP_PADDING = 8;
    private static final int CAP_FOOT = 4;

    private final String control;
    private final KeyMapping mapping;
    private final Component label;
    // The last binding drawn, so a frame builds no text of its own.
    private String shownBinding;
    private Component shownName;

    private HudKey(String control, KeyMapping mapping, Component label) {
        this.control = control;
        this.mapping = mapping;
        this.label = label;
    }

    /** The key the player has this game control on, such as {@code key.use}. */
    public static HudKey control(String name) {
        return new HudKey(name, null, null);
    }

    public static HudKey of(KeyMapping mapping) {
        return new HudKey(mapping.getName(), mapping, null);
    }

    /** A fixed key that is no game control. */
    public static HudKey label(Component name) {
        return new HudKey("", null, name);
    }

    public int width(HudCanvas canvas) {
        HudIcon mouse = mouse();
        return mouse != null ? mouse.width() : Math.max(HEIGHT, canvas.textWidth(name()) + 2 * CAP_PADDING);
    }

    public void draw(HudCanvas canvas, double x, double y) {
        HudIcon mouse = mouse();
        if (mouse != null) {
            mouse.draw(canvas, x, y, HudColors.TEXT);
            return;
        }
        int wide = width(canvas);
        Component name = name();
        canvas.fill(x, y, wide, HEIGHT, HudColors.OUTLINE);
        // The foot covers the lower edge, as in the design.
        int capHeight = HEIGHT - 2 - CAP_FOOT;
        canvas.fill(x + 2, y + 2, wide - 4, capHeight, HudColors.CAP);
        canvas.fill(x + 2, y + 2, wide - 4, 2, HudColors.CAP_SHINE);
        canvas.fill(x + 2, y + 4, 2, capHeight - 2, HudColors.CAP_SHINE);
        canvas.fill(x + 2, y + HEIGHT - CAP_FOOT, wide - 4, CAP_FOOT, HudColors.LABEL);
        canvas.text(name, x + (wide - canvas.textWidth(name)) / 2.0D, y + 4, HudColors.CAP_TEXT);
    }

    /** The key's name as the player knows it. */
    public Component name() {
        if (label != null) return label;
        KeyMapping bound = bound();
        if (bound == null) return Component.literal("?");
        String binding = bound.saveString();
        if (!binding.equals(shownBinding)) {
            shownBinding = binding;
            shownName = shortName(binding, bound);
        }
        return shownName;
    }

    private HudIcon mouse() {
        KeyMapping bound = label == null ? bound() : null;
        if (bound == null) return null;
        return switch (bound.saveString()) {
            case MOUSE_LEFT -> HudIcon.MOUSE_LEFT;
            case MOUSE_RIGHT -> HudIcon.MOUSE_RIGHT;
            case MOUSE_MIDDLE -> HudIcon.MOUSE_MIDDLE;
            default -> null;
        };
    }

    private KeyMapping bound() {
        return mapping != null ? mapping : KeyMapping.get(control);
    }

    /** "Shift", not "Sol Shift": which of the two it is bound to does not matter here. */
    private static Component shortName(String binding, KeyMapping mapping) {
        if (binding.endsWith(".shift")) return Component.literal("Shift");
        if (binding.endsWith(".control")) return Component.literal("Ctrl");
        if (binding.endsWith(".alt")) return Component.literal("Alt");
        return mapping.getTranslatedKeyMessage();
    }
}
