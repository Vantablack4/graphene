package tytoo.grapheneui.internal.nativeui;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import org.joml.Matrix3x2fStack;
import tytoo.grapheneui.api.nativeui.GrapheneNativeSlots;
import tytoo.grapheneui.internal.mc.McClient;

final class GrapheneNativeSlotRenderContext {
    private final GuiGraphicsExtractor graphics;
    private final GrapheneNativeSlot slot;
    private final GrapheneNativeSlotScreenRect bounds;
    private final double[] centre;
    private final GrapheneNativeSlotScreenRect visibleBounds;
    private final GrapheneNativeSlotPointer pointer;
    private final GrapheneNativeSlots owner;

    GrapheneNativeSlotRenderContext(
            GuiGraphicsExtractor graphics,
            GrapheneNativeSlot slot,
            GrapheneNativeSlotScreenRect bounds,
            double[] centre,
            GrapheneNativeSlotScreenRect visibleBounds,
            GrapheneNativeSlotPointer pointer,
            GrapheneNativeSlots owner
    ) {
        this.graphics = graphics;
        this.slot = slot;
        this.bounds = bounds;
        this.centre = centre;
        this.visibleBounds = visibleBounds;
        this.pointer = pointer;
        this.owner = owner;
    }

    /** The surface's slot registry this slot belongs to (server bundle surfaces resolve entities by session handle). */
    GrapheneNativeSlots owner() {
        return owner;
    }

    GuiGraphicsExtractor graphics() {
        return graphics;
    }

    Font font() {
        return McClient.mc().font;
    }

    GrapheneNativeSlotScreenRect bounds() {
        return bounds;
    }

    /** The slot's exact middle, which is between screen pixels when its box is not on them ({@link #bounds()} is whole). */
    double centreX() {
        return centre[0];
    }

    double centreY() {
        return centre[1];
    }

    String slotId() {
        return slot.id();
    }

    JsonObject payload() {
        return slot.payload();
    }

    JsonObject renderOptions() {
        return slot.renderOptions();
    }

    JsonObject handoffOptions() {
        return slot.handoffOptions();
    }

    /** The part of {@link #bounds()} the page shows: smaller when a scrolling ancestor cuts the slot. */
    GrapheneNativeSlotScreenRect visibleBounds() {
        return visibleBounds;
    }

    boolean hasPointerInside() {
        return pointer.available() && visibleBounds.contains(pointer.x(), pointer.y());
    }

    boolean pointerAvailable() {
        return pointer.available();
    }

    int pointerX() {
        return pointer.x();
    }

    int pointerY() {
        return pointer.y();
    }

    void withScissor(Runnable renderAction) {
        graphics.enableScissor(visibleBounds.x(), visibleBounds.y(), visibleBounds.right(), visibleBounds.bottom());
        try {
            renderAction.run();
        } finally {
            graphics.disableScissor();
        }
    }

    void withPose(float x, float y, float scaleX, float scaleY, Runnable renderAction) {
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(x, y);
            pose.scale(scaleX, scaleY);
            renderAction.run();
        } finally {
            pose.popMatrix();
        }
    }
}
